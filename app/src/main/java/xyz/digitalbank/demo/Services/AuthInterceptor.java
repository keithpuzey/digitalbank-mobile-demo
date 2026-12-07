package xyz.digitalbank.demo.Services;

import android.util.Log;

import androidx.annotation.NonNull;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;

import java.io.IOException;

import okhttp3.HttpUrl;
import okhttp3.Interceptor;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import xyz.digitalbank.demo.BuildConfig;
import xyz.digitalbank.demo.Extras.SessionStore;
import xyz.digitalbank.demo.Model.AuthResponse;

/**
 * Adds {@code Authorization: Bearer <token>} to bank API calls (except the public login/registration calls),
 * refreshes the token when it expires within 5 minutes, and on HTTP 401 (only) clears the session and raises
 * {@link SessionEvents#sessionExpired()} so the UI can return to the login screen.
 * Every bank API request (public ones included) also carries {@code X-Client-Platform} / {@code X-Client-Version}
 * for the backend audit log.
 */
final class AuthInterceptor implements Interceptor {

    private static final String TAG = "AuthInterceptor";
    private static final long REFRESH_WINDOW_MS = 5 * 60 * 1000L;
    private static final String AUTH_PATH = "api/v1/auth";
    private static final String REFRESH_PATH = "api/v1/auth/refresh";
    private static final String REGISTER_PATH = "api/v1/register";
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
    static final String HEADER_CLIENT_PLATFORM = "X-Client-Platform";
    static final String HEADER_CLIENT_VERSION = "X-Client-Version";
    static final String CLIENT_PLATFORM = "android";

    private final SessionStore session;
    private final HttpUrl baseUrl;
    /** Client without this interceptor, used for the refresh call itself. */
    private final OkHttpClient refreshClient;
    private final Gson gson;
    private final Object refreshLock = new Object();

    AuthInterceptor(SessionStore session, HttpUrl baseUrl, OkHttpClient refreshClient, Gson gson) {
        this.session = session;
        this.baseUrl = baseUrl;
        this.refreshClient = refreshClient;
        this.gson = gson;
    }

    @NonNull
    @Override
    public Response intercept(@NonNull Chain chain) throws IOException {
        Request request = withClientHeaders(chain.request().newBuilder()).build();
        // Public calls, and calls that carry an explicit token (e.g. a just-registered user), are left untouched.
        if (isPublic(request.url()) || request.header("Authorization") != null) {
            return chain.proceed(request);
        }

        String token = session.getToken();
        if (token == null) {
            return chain.proceed(request);
        }
        if (!isPath(request.url(), REFRESH_PATH)) {
            token = refreshIfExpiringSoon(token);
        }

        Response response = chain.proceed(request.newBuilder()
                .header("Authorization", "Bearer " + token)
                .build());

        if (ApiErrors.isSessionError(response.code())) {
            expireSession(token);
        }
        return response;
    }

    static Request.Builder withClientHeaders(Request.Builder builder) {
        return builder
                .header(HEADER_CLIENT_PLATFORM, CLIENT_PLATFORM)
                .header(HEADER_CLIENT_VERSION, BuildConfig.VERSION_NAME);
    }

    private boolean isPublic(HttpUrl url) {
        return isPath(url, AUTH_PATH) || isPath(url, REGISTER_PATH);
    }

    private boolean isPath(HttpUrl url, String relativePath) {
        HttpUrl target = baseUrl.resolve(relativePath);
        return target != null && target.encodedPath().equals(url.encodedPath());
    }

    private String refreshIfExpiringSoon(String token) {
        synchronized (refreshLock) {
            // Another thread may already have refreshed while we waited for the lock.
            String current = session.getToken();
            if (current == null) {
                return token;
            }
            long expiresAt = session.getExpiresAtMillis();
            if (expiresAt <= 0 || expiresAt - System.currentTimeMillis() > REFRESH_WINDOW_MS) {
                return current;
            }

            HttpUrl refreshUrl = baseUrl.resolve(REFRESH_PATH);
            if (refreshUrl == null) {
                return current;
            }
            Request refreshRequest = withClientHeaders(new Request.Builder())
                    .url(refreshUrl)
                    .header("Authorization", "Bearer " + current)
                    .post(RequestBody.create("", JSON))
                    .build();
            try (Response response = refreshClient.newCall(refreshRequest).execute()) {
                if (response.isSuccessful()) {
                    ResponseBody body = response.body();
                    AuthResponse auth = body != null ? gson.fromJson(body.charStream(), AuthResponse.class) : null;
                    if (AuthTokens.store(session, auth)) {
                        return session.getToken();
                    }
                    Log.w(TAG, "Token refresh returned no token");
                } else if (ApiErrors.isSessionError(response.code())) {
                    expireSession(current);
                } else {
                    Log.w(TAG, "Token refresh failed: HTTP " + response.code());
                }
            } catch (IOException | JsonParseException e) {
                Log.w(TAG, "Token refresh failed: " + e.getClass().getSimpleName());
            }
            return current;
        }
    }

    private void expireSession(String rejectedToken) {
        synchronized (refreshLock) {
            // Ignore 401s for a token that has already been replaced (e.g. by a new login).
            String current = session.getToken();
            if (current == null || !current.equals(rejectedToken)) {
                return;
            }
            session.clear();
        }
        SessionEvents.notifySessionExpired();
    }
}
