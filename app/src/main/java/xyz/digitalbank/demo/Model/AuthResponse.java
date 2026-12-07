package xyz.digitalbank.demo.Model;

import com.google.gson.annotations.SerializedName;

/** Response of POST api/v1/auth and POST api/v1/auth/refresh. */
public class AuthResponse {

    @SerializedName("authToken")
    private String authToken;

    @SerializedName("tokenType")
    private String tokenType;

    @SerializedName("expiresIn")
    private Long expiresIn;

    @SerializedName("expiresAt")
    private String expiresAt;

    public String getAuthToken() {
        return authToken;
    }

    public String getTokenType() {
        return tokenType;
    }

    /** Token lifetime in seconds, or null if the server did not send it. */
    public Long getExpiresIn() {
        return expiresIn;
    }

    public String getExpiresAt() {
        return expiresAt;
    }
}
