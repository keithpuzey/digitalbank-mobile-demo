package xyz.digitalbank.demo.Model;

import com.google.gson.annotations.SerializedName;

import java.math.BigDecimal;

/** Body for POST api/v1/account/{id}/transfer (both accounts must belong to the caller). */
public class TransferRequest {

    @SerializedName("toAccountId")
    private final int toAccountId;

    @SerializedName("amount")
    private final BigDecimal amount;

    public TransferRequest(int toAccountId, BigDecimal amount) {
        this.toAccountId = toAccountId;
        this.amount = amount;
    }

    public int getToAccountId() {
        return toAccountId;
    }

    public BigDecimal getAmount() {
        return amount;
    }
}
