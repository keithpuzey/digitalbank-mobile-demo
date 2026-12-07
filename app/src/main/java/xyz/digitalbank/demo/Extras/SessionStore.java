package xyz.digitalbank.demo.Extras;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKey;

import java.io.IOException;
import java.security.GeneralSecurityException;

/**
 * Encrypted storage for the bank API session (auth token, expiry, username, user id).
 * The password is never stored.
 */
public final class SessionStore {

    private static final String TAG = "SessionStore";
    private static final String PREFS_NAME = "secure_session";
    private static final String KEY_AUTH_TOKEN = "auth_token";
    private static final String KEY_EXPIRES_AT = "expires_at_millis";
    private static final String KEY_USERNAME = "username";
    private static final String KEY_USER_ID = "user_id";

    private static volatile SessionStore instance;

    private final SharedPreferences prefs;

    private SessionStore(Context appContext) {
        this.prefs = createEncryptedPrefs(appContext);
    }

    public static SessionStore get(Context context) {
        if (instance == null) {
            synchronized (SessionStore.class) {
                if (instance == null) {
                    instance = new SessionStore(context.getApplicationContext());
                }
            }
        }
        return instance;
    }

    private static SharedPreferences createEncryptedPrefs(Context context) {
        try {
            return openEncryptedPrefs(context);
        } catch (GeneralSecurityException | IOException e) {
            // Keystore key lost/corrupted (e.g. after a restore): drop the unreadable session and start over.
            Log.w(TAG, "Resetting unreadable session store", e);
            context.deleteSharedPreferences(PREFS_NAME);
            try {
                return openEncryptedPrefs(context);
            } catch (GeneralSecurityException | IOException again) {
                throw new IllegalStateException("Unable to create encrypted session storage", again);
            }
        }
    }

    private static SharedPreferences openEncryptedPrefs(Context context) throws GeneralSecurityException, IOException {
        MasterKey masterKey = new MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build();
        return EncryptedSharedPreferences.create(
                context,
                PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM);
    }

    public synchronized void saveToken(String authToken, long expiresAtMillis) {
        prefs.edit()
                .putString(KEY_AUTH_TOKEN, authToken)
                .putLong(KEY_EXPIRES_AT, expiresAtMillis)
                .apply();
    }

    /** Raw token (without the "Bearer " prefix) or null when logged out. */
    public synchronized String getToken() {
        String token = prefs.getString(KEY_AUTH_TOKEN, null);
        return (token == null || token.isEmpty()) ? null : token;
    }

    /** Epoch millis when the token expires, or 0 if unknown. */
    public synchronized long getExpiresAtMillis() {
        return prefs.getLong(KEY_EXPIRES_AT, 0L);
    }

    public synchronized void saveUser(int userId, String username) {
        prefs.edit()
                .putInt(KEY_USER_ID, userId)
                .putString(KEY_USERNAME, username)
                .apply();
    }

    public synchronized void saveUsername(String username) {
        prefs.edit().putString(KEY_USERNAME, username).apply();
    }

    public synchronized void saveUserId(int userId) {
        prefs.edit().putInt(KEY_USER_ID, userId).apply();
    }

    public synchronized String getUsername() {
        return prefs.getString(KEY_USERNAME, null);
    }

    /** Logged-in user id, or -1 if unknown. */
    public synchronized int getUserId() {
        return prefs.getInt(KEY_USER_ID, -1);
    }

    public synchronized boolean hasSession() {
        return getToken() != null;
    }

    public synchronized void clear() {
        prefs.edit().clear().apply();
    }
}
