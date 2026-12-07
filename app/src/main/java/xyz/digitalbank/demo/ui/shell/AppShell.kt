package xyz.digitalbank.demo.ui.shell

import android.view.View
import android.view.ViewGroup
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.lifecycleScope
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.bottomsheet.BottomSheetDialog
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import xyz.digitalbank.demo.Extras.SessionStore
import xyz.digitalbank.demo.Fragments.AboutFlowFragment
import xyz.digitalbank.demo.Fragments.AboutFragment
import xyz.digitalbank.demo.Fragments.AboutThankYouFragment
import xyz.digitalbank.demo.Fragments.AtmSearchFragment
import xyz.digitalbank.demo.Fragments.DashboardFragment
import xyz.digitalbank.demo.Fragments.LoanCalculatorFragment
import xyz.digitalbank.demo.Fragments.LoanDashboardFragment
import xyz.digitalbank.demo.Fragments.LoginFragment
import xyz.digitalbank.demo.Fragments.PinSetupFragment
import xyz.digitalbank.demo.Fragments.ProfileFragment
import xyz.digitalbank.demo.Fragments.RegistrationFragment
import xyz.digitalbank.demo.Fragments.TransferFragment
import xyz.digitalbank.demo.R
import xyz.digitalbank.demo.data.BankRepository
import xyz.digitalbank.demo.databinding.SheetProfileMenuBinding
import xyz.digitalbank.demo.ui.common.Destination
import xyz.digitalbank.demo.ui.common.MoneyFormat
import xyz.digitalbank.demo.ui.common.Nav
import xyz.digitalbank.demo.ui.common.Tab
import xyz.digitalbank.demo.ui.common.TitledScreen
import xyz.digitalbank.demo.ui.common.refresh

/**
 * Signed-in chrome of MainActivity: top app bar (title, ← on sub-screens, notification bell + badge, profile menu),
 * bottom navigation (5 tabs), tab switching and back behaviour. Signed-out screens (login, registration, PIN)
 * hide the chrome.
 */
class AppShell(
    private val activity: AppCompatActivity,
    private val onSignOut: () -> Unit,
) {

    private val root: ViewGroup = activity.findViewById(R.id.main_root)
    private val toolbar: MaterialToolbar = activity.findViewById(R.id.main_toolbar)
    private val toolbarDivider: View = activity.findViewById(R.id.main_toolbar_divider)
    private val bottomNav: BottomNavigationView = activity.findViewById(R.id.bottomNavigationView)
    private val bell: View = activity.findViewById(R.id.toolbar_notifications)
    private val badge: android.widget.TextView = activity.findViewById(R.id.toolbar_notifications_badge)
    private val profileButton: View = activity.findViewById(R.id.toolbar_profile_menu)
    private val fragmentManager: FragmentManager get() = activity.supportFragmentManager
    private val repository = BankRepository(activity)

    private var chromeVisible = false
    private var imeVisible = false
    private var suppressTabListener = false
    private var badgeJob: Job? = null

    /** Back at a tab root (other than Home) goes to Home instead of leaving the app. */
    private val backToHome = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = showTab(Tab.HOME, null)
    }

    val currentTab: Tab get() = Tab.fromMenuId(bottomNav.selectedItemId) ?: Tab.HOME

    fun setUp() {
        WindowCompat.setDecorFitsSystemWindows(activity.window, false)
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            view.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, ime.bottom))
            val imeNowVisible = insets.isVisible(WindowInsetsCompat.Type.ime())
            if (imeNowVisible != imeVisible) {
                imeVisible = imeNowVisible
                applyChromeVisibility()
            }
            WindowInsetsCompat.CONSUMED
        }

        toolbar.setNavigationOnClickListener { Nav.back(activity) }
        bell.setOnClickListener { Nav.go(activity, Destination.NOTIFICATIONS) }
        profileButton.setOnClickListener { showProfileMenu() }

        bottomNav.setOnItemSelectedListener { item ->
            if (!suppressTabListener) {
                Tab.fromMenuId(item.itemId)?.let { showTab(it, null) }
            }
            true
        }
        // Re-selecting the current tab returns to its root screen.
        bottomNav.setOnItemReselectedListener { item -> Tab.fromMenuId(item.itemId)?.let { showTab(it, null) } }

        activity.onBackPressedDispatcher.addCallback(activity, backToHome)
        fragmentManager.addOnBackStackChangedListener { updateBackState() }
        fragmentManager.registerFragmentLifecycleCallbacks(object : FragmentManager.FragmentLifecycleCallbacks() {
            override fun onFragmentResumed(fm: FragmentManager, f: Fragment) {
                if (f.id == R.id.fragment_container) onScreenShown(f)
            }
        }, false)
    }

    /** Clears the back stack and shows [tab] (with [root] or the tab's default root screen). */
    fun showTab(tab: Tab, root: Fragment?) {
        val fm = fragmentManager
        if (fm.isStateSaved) return
        if (fm.backStackEntryCount > 0) {
            // Not "immediate": executed together with the replace below, so the screens in between aren't recreated.
            fm.popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
        }
        if (bottomNav.selectedItemId != tab.menuId) {
            suppressTabListener = true
            bottomNav.selectedItemId = tab.menuId
            suppressTabListener = false
        }
        fm.beginTransaction()
            .setReorderingAllowed(true)
            .setCustomAnimations(R.anim.nav_pop_enter, R.anim.nav_exit)
            .replace(R.id.fragment_container, root ?: Nav.rootFor(tab))
            .commit()
        updateBackState()
    }

    /** Called after a successful login: Home tab, display currency and badge. */
    fun onSignedIn() {
        showTab(Tab.HOME, null)
        activity.lifecycleScope.launch { MoneyFormat.refresh(repository, force = true) }
        refreshBadge()
    }

    /** Called after logout / session expiry (the caller shows the login screen). */
    fun onSignedOut() {
        badgeJob?.cancel()
        setBadge(0)
        MoneyFormat.reset()
        setChromeVisible(false)
    }

    fun refreshBadge() {
        if (!SessionStore.get(activity).hasSession()) return
        badgeJob?.cancel()
        badgeJob = activity.lifecycleScope.launch {
            repository.unreadNotificationCount().onSuccess { setBadge(it) }
        }
    }

    fun setBadge(count: Int) {
        badge.isVisible = count > 0
        badge.text = if (count > 99) "99+" else count.toString()
        bell.contentDescription = if (count > 0) {
            activity.resources.getQuantityString(R.plurals.toolbar_notifications_unread, count, count)
        } else {
            activity.getString(R.string.toolbar_notifications)
        }
    }

    private fun onScreenShown(fragment: Fragment) {
        val signedOutScreen = fragment is LoginFragment || fragment is RegistrationFragment || fragment is PinSetupFragment
        setChromeVisible(!signedOutScreen)
        if (!signedOutScreen) {
            toolbar.title = titleFor(fragment)
            Tab.values().firstOrNull { isTabRoot(it, fragment) }?.let { tab ->
                if (fragmentManager.backStackEntryCount == 0 && bottomNav.selectedItemId != tab.menuId) {
                    suppressTabListener = true
                    bottomNav.selectedItemId = tab.menuId
                    suppressTabListener = false
                }
            }
        }
        updateBackState()
    }

    private fun isTabRoot(tab: Tab, fragment: Fragment): Boolean = when (tab) {
        Tab.HOME -> fragment is xyz.digitalbank.demo.ui.home.HomeFragment
        Tab.ACCOUNTS -> fragment is ProfileFragment
        Tab.PAY -> fragment is xyz.digitalbank.demo.ui.pay.PayHubFragment
        Tab.PLAN -> fragment is xyz.digitalbank.demo.ui.plan.PlanHubFragment
        Tab.ATMS -> fragment is AtmSearchFragment
    }

    private fun titleFor(fragment: Fragment): CharSequence {
        (fragment as? TitledScreen)?.let { return it.screenTitle }
        fragment.arguments?.getCharSequence(Nav.ARG_TITLE)?.let { return it }
        val res = when (fragment) {
            is ProfileFragment -> R.string.title_accounts
            is TransferFragment -> R.string.title_deposit_withdraw
            is AtmSearchFragment -> R.string.title_atms
            is DashboardFragment -> R.string.title_financial_dashboard
            is LoanDashboardFragment -> R.string.title_loans
            is LoanCalculatorFragment -> R.string.title_loan_calculator
            is AboutFlowFragment -> R.string.title_loan_application
            is AboutThankYouFragment -> R.string.title_loan_application
            is AboutFragment -> R.string.title_about
            else -> R.string.app_name
        }
        return activity.getString(res)
    }

    private fun setChromeVisible(visible: Boolean) {
        if (chromeVisible == visible && toolbar.isVisible == visible) return
        chromeVisible = visible
        applyChromeVisibility()
    }

    private fun applyChromeVisibility() {
        toolbar.isVisible = chromeVisible
        toolbarDivider.isVisible = chromeVisible
        bottomNav.isVisible = chromeVisible && !imeVisible
        // Status bar strip matches the top bar when it is shown, the page background otherwise.
        root.setBackgroundColor(
            ContextCompat.getColor(activity, if (chromeVisible) R.color.db_surface else R.color.db_background),
        )
        updateBackState()
    }

    private fun updateBackState() {
        val hasBackStack = fragmentManager.backStackEntryCount > 0
        toolbar.navigationIcon = if (chromeVisible && hasBackStack) {
            ContextCompat.getDrawable(activity, R.drawable.baseline_arrow_back_24)
        } else {
            null
        }
        toolbar.navigationContentDescription = activity.getString(R.string.action_back)
        backToHome.isEnabled = chromeVisible && !hasBackStack && currentTab != Tab.HOME
    }

    private fun showProfileMenu() {
        val dialog = BottomSheetDialog(activity)
        val sheet = SheetProfileMenuBinding.inflate(activity.layoutInflater)
        sheet.profileMenuUsername.text = SessionStore.get(activity).username.orEmpty()
        fun item(view: View, action: () -> Unit) = view.setOnClickListener {
            dialog.dismiss()
            action()
        }
        item(sheet.profileMenuCards) { Nav.go(activity, Destination.CARDS) }
        item(sheet.profileMenuLoans) { Nav.go(activity, Destination.LOANS) }
        item(sheet.profileMenuStatements) { Nav.go(activity, Destination.STATEMENTS) }
        item(sheet.profileMenuDisputes) { Nav.go(activity, Destination.DISPUTES) }
        item(sheet.profileMenuSettings) { Nav.go(activity, Destination.SETTINGS) }
        item(sheet.profileMenuAbout) { Nav.go(activity, Destination.ABOUT) }
        item(sheet.logoutButton) { onSignOut() }
        dialog.setContentView(sheet.root)
        dialog.show()
    }
}
