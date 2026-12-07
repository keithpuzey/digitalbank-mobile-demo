package xyz.digitalbank.demo.Services;

import android.util.Log;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import okhttp3.ResponseBody;
import retrofit2.Response;

/** Turns backend error responses into user-facing messages for Toasts/snackbars. */
public final class ApiErrors {

    private static final String TAG = "ApiErrors";

    private ApiErrors() {
    }

    /**
     * Extracts {@code {"message": "..."}} (400/409 on new endpoints) or joins a JSON array of messages
     * (bean-validation on legacy endpoints). Falls back to {@code fallback} when nothing usable is found.
     * Consumes the error body.
     */
    public static String message(Response<?> response, String fallback) {
        if (response == null) {
            return fallback;
        }
        ResponseBody errorBody = response.errorBody();
        if (errorBody == null) {
            return fallback;
        }
        try {
            String parsed = fromBody(errorBody.string());
            return parsed != null ? parsed : fallback;
        } catch (IOException e) {
            Log.w(TAG, "Unable to read error body (HTTP " + response.code() + ")");
            return fallback;
        } finally {
            errorBody.close();
        }
    }

    /**
     * True for HTTP 401 (token missing/invalid/expired). This is handled globally by the networking layer
     * (session cleared, user sent to login), so screens should not toast it. 403 ("signed in but not allowed")
     * is a normal error: show {@link #message(Response, String)}.
     */
    public static boolean isSessionError(int httpCode) {
        return httpCode == 401;
    }

    /** Message for a transport failure (no HTTP response). */
    public static String message(Throwable t, String fallback) {
        if (t instanceof IOException) {
            return "Server is not available. Please check your internet connection.";
        }
        return fallback;
    }

    /** Parses an error body; returns null if it carries no message. */
    public static String fromBody(String body) {
        if (body == null || body.trim().isEmpty()) {
            return null;
        }
        try {
            JsonElement root = JsonParser.parseString(body);
            if (root.isJsonObject()) {
                JsonObject obj = root.getAsJsonObject();
                JsonElement message = obj.get("message");
                if (message != null && !message.isJsonNull()) {
                    return message.isJsonArray() ? join(message.getAsJsonArray()) : message.getAsString();
                }
                return null;
            }
            if (root.isJsonArray()) {
                return join(root.getAsJsonArray());
            }
            if (root.isJsonPrimitive()) {
                return root.getAsString();
            }
        } catch (JsonParseException | IllegalStateException | UnsupportedOperationException e) {
            // Not JSON (e.g. an HTML error page).
        }
        return null;
    }

    private static String join(JsonArray array) {
        List<String> messages = new ArrayList<>();
        for (JsonElement element : array) {
            if (element == null || element.isJsonNull()) {
                continue;
            }
            if (element.isJsonPrimitive()) {
                messages.add(element.getAsString());
            } else if (element.isJsonObject() && element.getAsJsonObject().has("message")) {
                messages.add(element.getAsJsonObject().get("message").getAsString());
            }
        }
        return messages.isEmpty() ? null : String.join("\n", messages);
    }
}
