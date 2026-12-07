package xyz.digitalbank.demo.Model;

import com.google.gson.annotations.SerializedName;

/** 201 response of POST api/v1/register. */
public class RegisterResponse {

    @SerializedName("id")
    private Integer id;

    @SerializedName("username")
    private String username;

    public Integer getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }
}
