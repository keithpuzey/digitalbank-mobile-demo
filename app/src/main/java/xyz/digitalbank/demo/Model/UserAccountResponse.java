package xyz.digitalbank.demo.Model;

import java.math.BigDecimal;
import com.google.gson.annotations.SerializedName;

public class UserAccountResponse {

    private int id;
    private String name;
    @SerializedName("accountNumber")
    private int accountNumber;
    @SerializedName("currentBalance")
    private BigDecimal currentBalance;
    @SerializedName("openingBalance")
    private BigDecimal openingBalance;
    @SerializedName("interestRate")
    private double interestRate;
    @SerializedName("paymentAmount")
    private BigDecimal paymentAmount;
    @SerializedName("paymentTerm")
    private int paymentTerm;
    private AccountType accountType;
    private OwnershipType ownershipType;
    private AccountStanding accountStanding;
    @SerializedName("dateOpened")
    private String dateOpened;
    @SerializedName("dateClosed")
    private String dateClosed;
    private String paymentDue;

    // Getters and setters for all fields

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public int getAccountNumber() {
        return accountNumber;
    }

    public void setAccountNumber(int accountNumber) {
        this.accountNumber = accountNumber;
    }

    public BigDecimal getCurrentBalance() {
        return currentBalance;
    }

    public void setCurrentBalance(BigDecimal currentBalance) {
        this.currentBalance = currentBalance;
    }

    public BigDecimal getOpeningBalance() {
        return openingBalance;
    }

    public void setOpeningBalance(BigDecimal openingBalance) {
        this.openingBalance = openingBalance;
    }

    public double getInterestRate() {
        return interestRate;
    }

    public void setInterestRate(double interestRate) {
        this.interestRate = interestRate;
    }

    public BigDecimal getPaymentAmount() {
        return paymentAmount;
    }

    public void setPaymentAmount(BigDecimal paymentAmount) {
        this.paymentAmount = paymentAmount;
    }

    public int getPaymentTerm() {
        return paymentTerm;
    }

    public void setPaymentTerm(int paymentTerm) {
        this.paymentTerm = paymentTerm;
    }

    public AccountType getAccountType() {
        return accountType;
    }

    public void setAccountType(AccountType accountType) {
        this.accountType = accountType;
    }

    public OwnershipType getOwnershipType() {
        return ownershipType;
    }

    public void setOwnershipType(OwnershipType ownershipType) {
        this.ownershipType = ownershipType;
    }

    public AccountStanding getAccountStanding() {
        return accountStanding;
    }

    public void setAccountStanding(AccountStanding accountStanding) {
        this.accountStanding = accountStanding;
    }

    public String getDateOpened() {
        return dateOpened;
    }

    public void setDateOpened(String dateOpened) {
        this.dateOpened = dateOpened;
    }

    public String getDateClosed() {
        return dateClosed;
    }

    public void setDateClosed(String dateClosed) {
        this.dateClosed = dateClosed;
    }

    public String getPaymentDue() {
        return paymentDue;
    }

    public void setPaymentDue(String paymentDue) {
        this.paymentDue = paymentDue;
    }

    // Nested classes representing objects within UserAccountResponse

    public static class AccountType {
        private int id;
        private String code;
        private String category;
        private String name;
        @SerializedName("interestRate")
        private double interestRate;
        @SerializedName("minDeposit")
        private BigDecimal minDeposit;
        @SerializedName("overdraftLimit")
        private BigDecimal overdraftLimit;
        @SerializedName("overdraftFee")
        private BigDecimal overdraftFee;
        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }
    }

    public static class OwnershipType {
        private int id;
        private String code;
        private String name;

        // Getters and setters for all fields
    }

    public static class AccountStanding {
        private int id;
        private String code;
        private String name;

        // Getters and setters for all fields
    }
}
