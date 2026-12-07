package xyz.digitalbank.demo.Model;

import com.google.gson.annotations.SerializedName;

import java.math.BigDecimal;

/** Item of GET api/v1/currencies. */
public class CurrencyInfo {

    @SerializedName("code")
    private String code;

    @SerializedName("symbol")
    private String symbol;

    @SerializedName("label")
    private String label;

    @SerializedName("flag")
    private String flag;

    @SerializedName("decimals")
    private Integer decimals;

    @SerializedName("unitsPerUsd")
    private BigDecimal unitsPerUsd;

    public String getCode() {
        return code;
    }

    public String getSymbol() {
        return symbol;
    }

    public String getLabel() {
        return label;
    }

    public String getFlag() {
        return flag;
    }

    public Integer getDecimals() {
        return decimals;
    }

    public BigDecimal getUnitsPerUsd() {
        return unitsPerUsd;
    }
}
