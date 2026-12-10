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

    /** Last four digits of the account number (left-padded with zeros if shorter). */
    public String getLastFourDigits() {
        String digits = String.valueOf(Math.abs(accountNumber));
        if (digits.length() >= 4) {
            return digits.substring(digits.length() - 4);
        }
        return String.format(java.util.Locale.ROOT, "%4s", digits).replace(' ', '0');
    }

    /** Dropdown label: account name, last four digits of the account number, then balance. */
    public String getDisplayName() {
        return accountName + " (*** " + getLastFourDigits() + ") - " + MoneyFormat.format(currentBalance);
    }
    @Override
    public String toString() {
        return getDisplayName();
    }
}