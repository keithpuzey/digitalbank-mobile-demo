package xyz.digitalbank.demo.Model;

import java.math.BigDecimal;

import xyz.digitalbank.demo.ui.common.MoneyFormat;



public class AccountInfo {
    private int id;
    private String accountName;
    private BigDecimal currentBalance;
    private String accountTypeName;
    private int accountNumber;


    public AccountInfo(int id, String accountName, BigDecimal currentBalance, String accountTypeName, int accountNumber) {
        this.id = id;
        this.accountName = accountName;
        this.currentBalance = currentBalance;
        this.accountTypeName = accountTypeName;
        this.accountNumber = accountNumber;
    }

    // Add getters for the new field
    public String getAccountTypeName() {
        return accountTypeName;
    }
    public String getAccountName() {
        return accountName;
    }

    public int getAccountNumber() {
        return accountNumber;
    }

    public BigDecimal getCurrentBalance() {
        return currentBalance;
    }

    public int getId() {
        return id;
    }

    public String getDisplayName() {
        return accountName + " - " + MoneyFormat.format(currentBalance);
    }
    @Override
    public String toString() {
        return getDisplayName();
    }
}