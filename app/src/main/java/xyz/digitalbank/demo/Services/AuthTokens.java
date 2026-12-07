package xyz.digitalbank.demo.Services;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;

import xyz.digitalbank.demo.Extras.SessionStore;
import xyz.digitalbank.demo.Model.AuthResponse;

/** Persists auth responses (login / refresh) into the encrypted {@link SessionStore}. */
public final class AuthTokens {

    private AuthTokens() {
    }

    /** Stores the token from a login/refresh response. Returns false if the response has no token. */
    public static boolean store(SessionStore store, AuthResponse auth) {
        if (auth == null || auth.getAuthToken() == null || auth.getAuthToken().isEmpty()) {
            return false;
        }
        store.saveToken(auth.getAuthToken(), expiresAtMillis(auth, System.currentTimeMillis()));
        return true;
    }

    /** Prefers the relative expiresIn (immune to device clock skew), then the absolute expiresAt; 0 if unknown. */
    static long expiresAtMillis(AuthResponse auth, long nowMillis) {
        Long expiresIn = auth.getExpiresIn();
        if (expiresIn != null && expiresIn > 0) {
            return nowMillis + expiresIn * 1000L;
        }
        String expiresAt = auth.getExpiresAt();
        if (expiresAt != null && !expiresAt.isEmpty()) {
            try {
                return OffsetDateTime.parse(expiresAt).toInstant().toEpochMilli();
            } catch (DateTimeParseException ignored) {
                // fall through
            }
            try {
                return Instant.parse(expiresAt).toEpochMilli();
            } catch (DateTimeParseException ignored) {
                // unknown format
            }
        }
        return 0L;
    }
}
