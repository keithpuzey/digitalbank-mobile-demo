package xyz.digitalbank.demo.Model;

import com.google.gson.annotations.SerializedName;

/** Body for POST api/v1/auth. */
public class AuthRequest {

    @SerializedName("username")
    private final String username;

    @SerializedName("password")
    private final String password;

    public AuthRequest(String username, String password) {
        this.username = username;
        this.password = password;
    }

    public String getUsername() {
        return username;
    }

    // No toString(): this object carries a password and must never end up in logs.
}
