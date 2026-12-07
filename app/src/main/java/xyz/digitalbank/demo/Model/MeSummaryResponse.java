package xyz.digitalbank.demo.Model;

import com.google.gson.annotations.SerializedName;

import java.math.BigDecimal;
import java.util.List;

/** Response of GET api/v1/me/summary (home screen in one call). */
public class MeSummaryResponse {

    @SerializedName("firstName")
    private String firstName;

    @SerializedName("totalBalance")
    private BigDecimal totalBalance;

    @SerializedName("accounts")
    private List<SummaryAccount> accounts;

    @SerializedName("unreadNotifications")
    private Integer unreadNotifications;

    @SerializedName("displayCurrency")
    private String displayCurrency;

    @SerializedName("recentTransactions")
    private List<SummaryTransaction> recentTransactions;

    public String getFirstName() {
        return firstName;
    }

    public BigDecimal getTotalBalance() {
        return totalBalance;
    }

    public List<SummaryAccount> getAccounts() {
        return accounts;
    }

    public Integer getUnreadNotifications() {
        return unreadNotifications;
    }

    /** User's display-currency code (e.g. "EUR"); amounts in this response are still USD. */
    public String getDisplayCurrency() {
        return displayCurrency;
    }

    public List<SummaryTransaction> getRecentTransactions() {
        return recentTransactions;
    }

    public static class SummaryAccount {

        @SerializedName("id")
        private int id;

        @SerializedName("name")
        private String name;

        // String so that both numeric and formatted account numbers deserialize.
        @SerializedName("accountNumber")
        private String accountNumber;

        @SerializedName("type")
        private String type;

        /** "CHK", "SAV" or "LON". */
        @SerializedName("category")
        private String category;

        /** "Individual" or "Joint". */
        @SerializedName("ownership")
        private String ownership;

        @SerializedName("balance")
        private BigDecimal balance;

        public int getId() {
            return id;
        }

        public String getName() {
            return name;
        }

        public String getAccountNumber() {
            return accountNumber;
        }

        public String getType() {
            return type;
        }

        public String getCategory() {
            return category;
        }

        public String getOwnership() {
            return ownership;
        }

        public BigDecimal getBalance() {
            return balance;
        }
    }

    /** Flattened transaction used by the summary (differs from the account transaction entity). */
    public static class SummaryTransaction {

        @SerializedName("id")
        private int id;

        @SerializedName("transactionNumber")
        private String transactionNumber;

        @SerializedName("description")
        private String description;

        @SerializedName("amount")
        private BigDecimal amount;

        @SerializedName("runningBalance")
        private BigDecimal runningBalance;

        @SerializedName("transactionDate")
        private String transactionDate;

        @SerializedName("accountId")
        private Integer accountId;

        @SerializedName("accountName")
        private String accountName;

        @SerializedName("typeCode")
        private String typeCode;

        @SerializedName("categoryCode")
        private String categoryCode;

        @SerializedName("categoryName")
        private String categoryName;

        public int getId() {
            return id;
        }

        public String getTransactionNumber() {
            return transactionNumber;
        }

        public String getDescription() {
            return description;
        }

        public BigDecimal getAmount() {
            return amount;
        }

        public BigDecimal getRunningBalance() {
            return runningBalance;
        }

        public String getTransactionDate() {
            return transactionDate;
        }

        public Integer getAccountId() {
            return accountId;
        }

        public String getAccountName() {
            return accountName;
        }

        public String getTypeCode() {
            return typeCode;
        }

        public String getCategoryCode() {
            return categoryCode;
        }

        public String getCategoryName() {
            return categoryName;
        }
    }
}
