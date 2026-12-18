package xyz.digitalbank.demo.Activity;

import androidx.appcompat.app.AppCompatActivity;
import android.os.Bundle;
import xyz.digitalbank.demo.Extras.AppPreference;
import xyz.digitalbank.demo.Fragments.DashboardFragment;
import xyz.digitalbank.demo.Fragments.LoginFragment;
import xyz.digitalbank.demo.Fragments.ProfileFragment;
import xyz.digitalbank.demo.Fragments.RegistrationFragment;
import xyz.digitalbank.demo.R;
import xyz.digitalbank.demo.Services.MyInterface;
import androidx.appcompat.app.AlertDialog;
import android.content.Context;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.view.View;
import androidx.coordinatorlayout.widget.CoordinatorLayout;
import androidx.fragment.app.Fragment;

import android.view.MenuItem;
import android.view.Menu;
import android.content.Intent;
import android.widget.Toast;


import com.google.android.material.bottomnavigation.BottomNavigationView;

import xyz.digitalbank.demo.Services.ServiceApi;
import xyz.digitalbank.demo.Services.RetrofitClient;
import xyz.digitalbank.demo.Services.SessionEvents;
import xyz.digitalbank.demo.Fragments.AtmSearchFragment;
import xyz.digitalbank.demo.Fragments.TransferFragment;
import androidx.fragment.app.FragmentManager;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import xyz.digitalbank.demo.ui.common.Destination;
import xyz.digitalbank.demo.ui.common.Nav;
import xyz.digitalbank.demo.ui.common.ShellHost;
import xyz.digitalbank.demo.ui.common.Tab;
import xyz.digitalbank.demo.ui.shell.AppShell;

public class MainActivity extends AppCompatActivity implements MyInterface, ShellHost {

    private BottomNavigationView bottomNavigationView;
    public static AppPreference appPreference;
    private ServiceApi serviceApi;

    private String email;
    private int loggedinuserId;

    private Context context;
    private AppShell shell;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        context = this;
        appPreference = new AppPreference(this);
        appPreference.setLoginStatus(false);

        serviceApi = RetrofitClient.getRetrofitInstance(this).create(ServiceApi.class);

        bottomNavigationView = findViewById(R.id.bottomNavigationView);

        // Top app bar, bottom navigation (Home / Accounts / Pay / Plan / ATMs), back handling, notification badge.
        shell = new AppShell(this, () -> {
            logout();
            return kotlin.Unit.INSTANCE;
        });
        shell.setUp();

        // The networking layer clears the session on HTTP 401; send the user back to the login screen.
        SessionEvents.sessionExpired().observe(this, event -> {
            if (event != null && event.markHandled()) {
                onSessionExpired();
            }
        });

        // Show initial fragment (not on the back stack, so back on the login screen leaves the app)
        if (savedInstanceState == null) {
            Nav.open(this, new LoginFragment(), false);
        }
        captureSignInCallback(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        captureSignInCallback(intent);
    }

    /** OAuth 2 / SSO: the system browser returns here with digitalbank://oauth/callback?code=...; LoginFragment finishes the sign-in. */
    private void captureSignInCallback(Intent intent) {
        if (intent != null && intent.getData() != null && "digitalbank".equals(intent.getData().getScheme())) {
            xyz.digitalbank.demo.Services.MobileSignIn.setCallback(intent.getData());
            intent.setData(null);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        shell.refreshBadge();
    }

    // Shared handler for navigation item ids (new tab ids, plus the former bottom-nav ids mapped to their new home)
    public void handleMenuItem(int itemId) {
        Tab tab = Tab.fromMenuId(itemId);
        if (tab != null) {
            showTab(tab, null);
        } else if (itemId == R.id.action_check_accounts) {
            showTab(Tab.ACCOUNTS, null);
        } else if (itemId == R.id.action_dashboard) {
            switchToDashboardFragment();
        } else if (itemId == R.id.action_transfer) {
            switchToTransferFragment();
        } else if (itemId == R.id.action_atm_search) {
            showTab(Tab.ATMS, null);
        } else if (itemId == R.id.action_logout) {
            logout();
        }
    }

    // ---- ShellHost (used by ui.common.Nav) ----

    @Override
    public void showTab(@NonNull Tab tab, @Nullable Fragment root) {
        shell.showTab(tab, root);
    }

    @NonNull
    @Override
    public Tab currentTab() {
        return shell.getCurrentTab();
    }

    @Override
    public void refreshNotificationBadge() {
        shell.refreshBadge();
    }

    @Override
    public void setNotificationBadge(int count) {
        shell.setBadge(count);
    }

    private Fragment getCurrentFragment() {
        return getSupportFragmentManager().findFragmentById(R.id.fragment_container);
    }

    public void switchToTransferFragment() {
        Nav.go(this, Destination.DEPOSIT_WITHDRAW);
    }

    private void switchToDashboardFragment() {
        Nav.go(this, Destination.FINANCIAL_DASHBOARD);
    }

    // Opens a sub-screen on the back stack (same as ui.common.Nav.open, used by the legacy fragments)
    public void switchFragmentWithAnimation(Fragment fragment) {
        Nav.open(this, fragment, true);
    }

    @Override
    public void register() {
        switchFragmentWithAnimation(new RegistrationFragment());
    }

    @Override
    public void login(String authToken, String Email) {
        // The token itself is already persisted in the encrypted SessionStore by LoginFragment.
        email = Email;

        // Signed in: Home tab (clears login/registration from the back stack), display currency, badge.
        shell.onSignedIn();
    }

    public void showLoginFragment() {
        shell.onSignedOut();
        getSupportFragmentManager().popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE);
        Nav.open(this, new LoginFragment(), false);
    }

    public int getLoggedinuserId() {
        return loggedinuserId > 0 ? loggedinuserId : appPreference.getLoggedinuserId();
    }

    private void onSessionExpired() {
        appPreference.setLoginStatus(false);
        loggedinuserId = 0;
        Toast.makeText(this, "Your session has expired. Please log in again.", Toast.LENGTH_LONG).show();

        shell.onSignedOut();
        if (getSupportFragmentManager().isStateSaved()) {
            return;
        }
        getSupportFragmentManager().popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE);
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.fragment_container, new LoginFragment())
                .commit();
    }

    public void setEmailInProfileFragment(String email) {
        Fragment currentFragment = getCurrentFragment();
        if (currentFragment instanceof ProfileFragment) {
            ((ProfileFragment) currentFragment).setEmail(email);
        }
    }

    public String getEmail() {
        return email;
    }

    public void logout() {
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle("Sign out")
                .setMessage("Are you sure you want to sign out?")
                .setPositiveButton("Sign out", (dialog, which) -> {
                    // Perform actual logout
                    appPreference.setLoginStatus(false);
                    appPreference.setDisplayName("Name");
                    appPreference.setDisplayEmail("Email");
                    appPreference.setCreDate("DATE");
                    appPreference.clearSession();
                    loggedinuserId = 0;

                    shell.onSignedOut();

                    // Clear the back stack
                    getSupportFragmentManager().popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE);

                    // Switch to LoginFragment with no animation
                    getSupportFragmentManager()
                            .beginTransaction()
                            .replace(R.id.fragment_container, new LoginFragment())
                            .commit();
                })
                .setNegativeButton("Cancel", (dialog, which) -> dialog.dismiss())
                .show();
    }




    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.main_menu, menu);
        return true;
    }




    public ServiceApi getServiceApi() {
        // Always resolve through RetrofitClient so a changed base URL takes effect.
        serviceApi = RetrofitClient.getServiceApi(this);
        return serviceApi;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public void setLoggedinuserId(int userId) {
        loggedinuserId = userId;
    }
}