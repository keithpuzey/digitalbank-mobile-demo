package xyz.digitalbank.demo.Model;

import com.google.gson.annotations.SerializedName;

/** Body/response of GET/PUT api/v1/user/currency (display preference only; API amounts stay USD). */
public class CurrencyPreference {

    @SerializedName("code")
    private String code;

    public CurrencyPreference() {
    }

    public CurrencyPreference(String code) {
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
