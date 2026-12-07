package xyz.digitalbank.demo.ui.common

import androidx.annotation.IdRes
import xyz.digitalbank.demo.R
import java.util.Locale

/** Bottom navigation tabs; [menuId] is the stable view id of the tab (nav_home, nav_accounts, …). */
enum class Tab(@IdRes val menuId: Int) {
    HOME(R.id.nav_home),
    ACCOUNTS(R.id.nav_accounts),
    PAY(R.id.nav_pay),
    PLAN(R.id.nav_plan),
    ATMS(R.id.nav_atms);

    companion object {
        @JvmStatic
        fun fromMenuId(@IdRes id: Int): Tab? = values().firstOrNull { it.menuId == id }
    }
}

/**
 * Every screen reachable from tiles, menus and notification links. [tab] is the tab it lives under
 * (null = opened on top of the current tab, e.g. profile-menu screens). See [Nav.go].
 */
enum class Destination(val tab: Tab?) {
    HOME(Tab.HOME),
    ACCOUNTS(Tab.ACCOUNTS),
    ATMS(Tab.ATMS),
    PAY_HUB(Tab.PAY),
    PLAN_HUB(Tab.PLAN),
    SEND_MONEY(Tab.PAY),
    SEND_MONEY_HISTORY(Tab.PAY),
    BILL_PAY(Tab.PAY),
    TRANSFER(Tab.PAY),
    DEPOSIT_WITHDRAW(Tab.PAY),
    GOALS(Tab.PLAN),
    BUDGETS(Tab.PLAN),
    RECURRING(Tab.PLAN),
    STATEMENTS(Tab.PLAN),
    FINANCIAL_DASHBOARD(Tab.PLAN),
    CARDS(null),
    LOANS(null),
    DISPUTES(null),
    NOTIFICATIONS(null),
    SETTINGS(null),
    ABOUT(null),
}

/** Maps the web `link` of a notification (e.g. "/billpay", "/account/checking-view") to an app [Destination]. */
object NotificationLinks {

    /** Null when the link is empty or has no app equivalent. */
    @JvmStatic
    fun destinationFor(link: String?): Destination? {
        var path = link?.trim() ?: return null
        if (path.isEmpty()) return null
        path = path.substringBefore('#').substringBefore('?')
        val schemeIndex = path.indexOf("://")
        if (schemeIndex >= 0) {
            val afterHost = path.substring(schemeIndex + 3)
            path = afterHost.substring(afterHost.indexOf('/').let { if (it < 0) afterHost.length else it })
        }
        val segments = path.lowercase(Locale.ROOT).split('/').filter { it.isNotBlank() }.toMutableList()
        if (segments.firstOrNull() == "bank") segments.removeAt(0)
        val first = segments.firstOrNull() ?: return Destination.HOME
        return when (first) {
            "home", "index", "dashboard" -> Destination.HOME
            "account", "accounts", "checking", "savings" -> Destination.ACCOUNTS
            "billpay", "bill-pay", "bills" -> Destination.BILL_PAY
            "p2p", "payments", "send-money", "zelle" -> Destination.SEND_MONEY_HISTORY
            "goals" -> Destination.GOALS
            "budgets", "insights" -> Destination.BUDGETS
            "recurring", "subscriptions" -> Destination.RECURRING
            "statements" -> Destination.STATEMENTS
            "disputes" -> Destination.DISPUTES
            "loans", "loan" -> Destination.LOANS
            "cards", "card" -> Destination.CARDS
            "notifications" -> Destination.NOTIFICATIONS
            "atm", "atms" -> Destination.ATMS
            "settings", "user" -> Destination.SETTINGS
            else -> null
        }
    }
}
