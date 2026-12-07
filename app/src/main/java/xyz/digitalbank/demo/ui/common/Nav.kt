package xyz.digitalbank.demo.ui.common

import android.os.Bundle
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import xyz.digitalbank.demo.Fragments.AboutFragment
import xyz.digitalbank.demo.Fragments.AtmSearchFragment
import xyz.digitalbank.demo.Fragments.DashboardFragment
import xyz.digitalbank.demo.Fragments.ProfileFragment
import xyz.digitalbank.demo.Fragments.TransferFragment
import xyz.digitalbank.demo.R
import xyz.digitalbank.demo.ui.home.HomeFragment
import xyz.digitalbank.demo.ui.more.CardsFragment
import xyz.digitalbank.demo.ui.more.DisputesFragment
import xyz.digitalbank.demo.ui.more.LoansFragment
import xyz.digitalbank.demo.ui.notifications.NotificationsFragment
import xyz.digitalbank.demo.ui.pay.BillPayFragment
import xyz.digitalbank.demo.ui.pay.PayHubFragment
import xyz.digitalbank.demo.ui.pay.SendMoneyFragment
import xyz.digitalbank.demo.ui.pay.TransferBetweenAccountsFragment
import xyz.digitalbank.demo.ui.plan.BudgetsFragment
import xyz.digitalbank.demo.ui.plan.GoalsFragment
import xyz.digitalbank.demo.ui.plan.PlanHubFragment
import xyz.digitalbank.demo.ui.plan.RecurringFragment
import xyz.digitalbank.demo.ui.plan.StatementsFragment
import xyz.digitalbank.demo.ui.settings.SettingsFragment

/** Implemented by the host activity (MainActivity): owns the bottom navigation and top app bar. */
interface ShellHost {
    /** Clears the back stack and shows [tab] with [root] (default root when null). */
    fun showTab(tab: Tab, root: Fragment?)
    fun currentTab(): Tab
    /** Re-reads GET api/v1/notifications/count for the bell badge. */
    fun refreshNotificationBadge()
    fun setNotificationBadge(count: Int)
}

/** Screens that provide the top app bar title. */
interface TitledScreen {
    val screenTitle: CharSequence
}

/**
 * The single navigation helper. All screens live in MainActivity's `fragment_container`.
 *
 * - Sub-screen / detail: `Nav.open(this, GoalDetailFragment())` (added to the back stack; the top bar shows ←).
 * - Back: `Nav.back(this)` (same as the system back button).
 * - Switch tab: `Nav.openTab(requireActivity(), Tab.PLAN)` (clears the back stack).
 * - Any app screen (tiles, menus, notification links): `Nav.go(requireActivity(), Destination.BILL_PAY)`.
 */
object Nav {

    /** Optional String argument telling a screen which section to show first (e.g. [SECTION_HISTORY]). */
    const val ARG_SECTION = "nav_section"
    const val SECTION_HISTORY = "history"

    /** Optional title override for a fragment that doesn't implement [TitledScreen]. */
    const val ARG_TITLE = "nav_title"

    /** ProfileFragment (Accounts) argument: account to select initially. */
    const val ARG_ACCOUNT_ID = "accountId"

    @JvmStatic
    @JvmOverloads
    fun open(activity: FragmentActivity, fragment: Fragment, addToBackStack: Boolean = true) {
        val fm = activity.supportFragmentManager
        if (fm.isStateSaved) return
        val transaction = fm.beginTransaction()
            .setReorderingAllowed(true)
            .setCustomAnimations(R.anim.nav_enter, R.anim.nav_exit, R.anim.nav_pop_enter, R.anim.nav_pop_exit)
            .replace(R.id.fragment_container, fragment)
        if (addToBackStack) transaction.addToBackStack(fragment.javaClass.simpleName)
        transaction.commit()
    }

    /** Opens [fragment] as a sub-screen of [from]'s screen. */
    @JvmStatic
    fun open(from: Fragment, fragment: Fragment) = open(from.requireActivity(), fragment)

    /** Same as pressing back: pops the current sub-screen (or goes to Home / exits at a tab root). */
    @JvmStatic
    fun back(activity: FragmentActivity) = activity.onBackPressedDispatcher.onBackPressed()

    @JvmStatic
    fun back(from: Fragment) = back(from.requireActivity())

    @JvmStatic
    @JvmOverloads
    fun openTab(activity: FragmentActivity, tab: Tab, root: Fragment? = null) {
        (activity as? ShellHost)?.showTab(tab, root) ?: open(activity, root ?: rootFor(tab), addToBackStack = false)
    }

    /** Opens [destination] under its tab (tab root first, so back returns to the hub); null-tab screens stack on top. */
    @JvmStatic
    fun go(activity: FragmentActivity, destination: Destination) {
        val tab = destination.tab
        if (tab == null) {
            open(activity, fragmentFor(destination))
            return
        }
        if (destination == rootDestination(tab)) {
            openTab(activity, tab)
        } else {
            openTab(activity, tab)
            open(activity, fragmentFor(destination))
        }
    }

    /** Opens the screen for a notification `link`; returns false when it has no app equivalent. */
    @JvmStatic
    fun openLink(activity: FragmentActivity, link: String?): Boolean {
        val destination = NotificationLinks.destinationFor(link) ?: return false
        go(activity, destination)
        return true
    }

    /** Accounts tab with [accountId] selected. */
    @JvmStatic
    fun openAccount(activity: FragmentActivity, accountId: Long) {
        val fragment = ProfileFragment().apply {
            arguments = Bundle().apply { putInt(ARG_ACCOUNT_ID, accountId.toInt()) }
        }
        openTab(activity, Tab.ACCOUNTS, fragment)
    }

    @JvmStatic
    fun refreshNotificationBadge(activity: FragmentActivity?) {
        (activity as? ShellHost)?.refreshNotificationBadge()
    }

    @JvmStatic
    fun rootFor(tab: Tab): Fragment = fragmentFor(rootDestination(tab))

    private fun rootDestination(tab: Tab): Destination = when (tab) {
        Tab.HOME -> Destination.HOME
        Tab.ACCOUNTS -> Destination.ACCOUNTS
        Tab.PAY -> Destination.PAY_HUB
        Tab.PLAN -> Destination.PLAN_HUB
        Tab.ATMS -> Destination.ATMS
    }

    @JvmStatic
    fun fragmentFor(destination: Destination): Fragment = when (destination) {
        Destination.HOME -> HomeFragment()
        Destination.ACCOUNTS -> ProfileFragment()
        Destination.ATMS -> AtmSearchFragment()
        Destination.PAY_HUB -> PayHubFragment()
        Destination.PLAN_HUB -> PlanHubFragment()
        Destination.SEND_MONEY -> SendMoneyFragment()
        Destination.SEND_MONEY_HISTORY -> SendMoneyFragment().withSection(SECTION_HISTORY)
        Destination.BILL_PAY -> BillPayFragment()
        Destination.TRANSFER -> TransferBetweenAccountsFragment()
        Destination.DEPOSIT_WITHDRAW -> TransferFragment()
        Destination.GOALS -> GoalsFragment()
        Destination.BUDGETS -> BudgetsFragment()
        Destination.RECURRING -> RecurringFragment()
        Destination.STATEMENTS -> StatementsFragment()
        Destination.FINANCIAL_DASHBOARD -> DashboardFragment()
        Destination.CARDS -> CardsFragment()
        Destination.LOANS -> LoansFragment()
        Destination.DISPUTES -> DisputesFragment()
        Destination.NOTIFICATIONS -> NotificationsFragment()
        Destination.SETTINGS -> SettingsFragment()
        Destination.ABOUT -> AboutFragment()
    }

    private fun Fragment.withSection(section: String): Fragment = apply {
        arguments = (arguments ?: Bundle()).apply { putString(ARG_SECTION, section) }
    }
}
