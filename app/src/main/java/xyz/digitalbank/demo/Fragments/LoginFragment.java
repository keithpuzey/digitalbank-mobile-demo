package xyz.digitalbank.demo.Fragments;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.util.Patterns;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.RequiresApi;
import androidx.biometric.BiometricPrompt;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import java.util.concurrent.Executor;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;
import xyz.digitalbank.demo.Activity.MainActivity;
import xyz.digitalbank.demo.Constants.ConstantsManager;
import xyz.digitalbank.demo.Extras.SessionStore;
import xyz.digitalbank.demo.Model.AuthRequest;
import xyz.digitalbank.demo.Model.AuthResponse;
import xyz.digitalbank.demo.Model.UserResponse;
import xyz.digitalbank.demo.R;
import xyz.digitalbank.demo.Services.ApiErrors;
import xyz.digitalbank.demo.Services.AuthTokens;
import xyz.digitalbank.demo.Services.MobileSignIn;
import xyz.digitalbank.demo.Services.MyInterface;
import xyz.digitalbank.demo.Activity.WebSignInActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import xyz.digitalbank.demo.Services.RetrofitClient;
import xyz.digitalbank.demo.Services.ServiceApi;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;



@RequiresApi(api = Build.VERSION_CODES.P)

public class LoginFragment extends Fragment {
    private MyInterface myInterface;
    private TextView registerTV;
    private EditText emailInput, passwordInput;
    private Button loginBtn ;
    private ImageButton biometricBtn ;
    private ServiceApi serviceApi;
    private static final int REQUEST_BIOMETRIC_PERMISSION = 1;
    private Context context; // Declare the context variable
    public LoginFragment() {
        // Required empty public constructor
    }

    private TextView versionTextView;
    private MobileSignIn.Options signInOptions;
    private Button oauthBtn, ssoBtn, webSignInBtn;
    private TextView signInOrText;
    /** Shared result handler: store the bank token like a normal login, then load the user. */
    private final MobileSignIn.Result signInResult = new MobileSignIn.Result() {
        @Override public void onToken(@NonNull AuthResponse auth) {
            if (!isAdded()) return;
            SessionStore session = SessionStore.get(requireContext());
            if (AuthTokens.store(session, auth)) {
                loadCurrentUser(null);
            } else {
                setSignInBusy(false);
                showToast("The server did not return a sign-in token.");
            }
        }
        @Override public void onError(@NonNull String message) {
            if (!isAdded()) return;
            setSignInBusy(false);
            showToast(message);
        }
    };

    private final ActivityResultLauncher<Intent> webSignIn = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                String code = result.getData() == null ? null : result.getData().getStringExtra(WebSignInActivity.EXTRA_CODE);
                if (result.getResultCode() == android.app.Activity.RESULT_OK && code != null && isAdded()) {
                    setSignInBusy(true);
                    MobileSignIn.completeWeb(requireContext(), code, signInResult);
                }
            });

    private void setSignInBusy(boolean busy) {
        if (loginBtn != null) loginBtn.setEnabled(!busy);
        if (oauthBtn != null) oauthBtn.setEnabled(!busy);
        if (ssoBtn != null) ssoBtn.setEnabled(!busy);
        if (webSignInBtn != null) webSignInBtn.setEnabled(!busy);
    }

    private void startBrowserSignIn(String method) {
        if (signInOptions == null) { showToast("Sign-in options are not available from this server."); return; }
        try {
            MobileSignIn.start(requireContext(), method, signInOptions);
        } catch (Exception e) {
            showToast("Could not start the sign-in.");
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        // The system browser returned with digitalbank://oauth/callback
        android.net.Uri callback = MobileSignIn.takeCallback();
        if (callback != null) {
            setSignInBusy(true);
            MobileSignIn.complete(requireContext(), callback, signInResult);
        }
    }

    @Override
    public void onAttach(Context context) {
        super.onAttach(context);

        // Check if the hosting activity implements MyInterface
        if (context instanceof MyInterface) {
            myInterface = (MyInterface) context;
        } else {
            throw new ClassCastException(context.toString() + " must implement MyInterface");
        }
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        context = getContext();
        if (context == null) {
            // Log an error or handle the null context appropriately
            Log.e("YourFragment", "getContext() returned null in onCreateView()");
            return null; // Return early or handle the null context case
        }

        String BASE_URL = ConstantsManager.getBaseUrl(context);

        // Logging the value of BASE_URL after retrieving it from SharedPreferences
        Log.d("SharedPreferences", "BASE_URL: " + BASE_URL);

// Logging the value of MOCK_URL after retrieving it from SharedPreferences
        String MOCK_URL = ConstantsManager.getMockUrl(context);
        Log.d("SharedPreferences", "MOCK_URL: " + MOCK_URL);


        // Inflate the layout for this fragment
        View view = inflater.inflate(R.layout.fragment_login, container, false);

        String buildNumber = getString(R.string.app_version);
        Toolbar toolbar = view.findViewById(R.id.toolbar);
        AppCompatActivity activity = (AppCompatActivity) getActivity();
        if (activity != null) {
            activity.setSupportActionBar(toolbar);
            if (activity.getSupportActionBar() != null) {
                activity.getSupportActionBar().setDisplayShowTitleEnabled(false); // hides the title completely
            }
        }

        // Find the TextView for version number
        versionTextView = view.findViewById(R.id.versionTextView);

        // Set version number dynamically
        versionTextView.setText("Version :" + buildNumber);

        // Initialize the ServiceApi instance
        serviceApi = RetrofitClient.getRetrofitInstance(context).create(ServiceApi.class);

        // for login
        emailInput = view.findViewById(R.id.emailInput);
        passwordInput = view.findViewById(R.id.passwordInput);
        loginBtn = view.findViewById(R.id.loginBtn);
        loginBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                Log.d("LoginFragment", "Login button clicked");
                Log.e("LoginFragment", "BASE URL is = " + BASE_URL);
                Log.d("SharedPreferences", "BASE_URL: " + BASE_URL);
                loginUser();
            }
        });
        biometricBtn = view.findViewById(R.id.biometricBtn);

        // Extra sign-in methods offered by the server
        oauthBtn = view.findViewById(R.id.oauthBtn);
        ssoBtn = view.findViewById(R.id.ssoBtn);
        webSignInBtn = view.findViewById(R.id.webSignInBtn);
        signInOrText = view.findViewById(R.id.signInOrText);
        oauthBtn.setOnClickListener(v -> startBrowserSignIn(MobileSignIn.METHOD_OAUTH2));
        ssoBtn.setOnClickListener(v -> startBrowserSignIn(MobileSignIn.METHOD_SSO));
        webSignInBtn.setOnClickListener(v -> {
            if (signInOptions == null || signInOptions.web == null || signInOptions.web.url == null) {
                showToast("More sign-in options are not available from this server.");
                return;
            }
            webSignIn.launch(new Intent(requireContext(), WebSignInActivity.class)
                    .putExtra(WebSignInActivity.EXTRA_URL, signInOptions.web.url));
        });
        MobileSignIn.loadOptions(requireContext(), options -> {
            if (!isAdded()) return;
            signInOptions = options;
            boolean any = options != null;
            // An older server has no options: hide the extra methods instead of showing buttons that cannot work.
            oauthBtn.setVisibility(any && options.oauth2 != null && options.oauth2.enabled ? View.VISIBLE : View.GONE);
            ssoBtn.setVisibility(any && options.sso != null && options.sso.enabled ? View.VISIBLE : View.GONE);
            webSignInBtn.setVisibility(any && options.web != null && options.web.enabled ? View.VISIBLE : View.GONE);
            if (any && options.sso != null && options.sso.label != null) ssoBtn.setText(options.sso.label);
            signInOrText.setVisibility(oauthBtn.getVisibility() == View.VISIBLE || ssoBtn.getVisibility() == View.VISIBLE
                    || webSignInBtn.getVisibility() == View.VISIBLE ? View.VISIBLE : View.GONE);
        });

        // Prepopulate the username and password fields
        emailInput.setText("jsmith@demo.io");
        passwordInput.setText("Demo123!");


        registerTV = view.findViewById(R.id.registerTV);
        registerTV.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                myInterface.register(); // Corrected method name
            }
        });

        TextView enablePinText = view.findViewById(R.id.enablePinText);

        enablePinText.setOnClickListener(v -> {
            ((MainActivity) requireActivity())
                    .switchFragmentWithAnimation(new PinSetupFragment());
        });


        biometricBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                // Handle biometric authentication
                if (isBiometricPromptEnabled()) {
                    checkBiometricPermission();
                }
            }
        });


        ImageView cogIcon = view.findViewById(R.id.cogIcon);
        cogIcon.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                String dataPath = getActivity().getFilesDir().getAbsolutePath();

                Log.d("TesseractOCR", "Data Path: " + dataPath);
                // Open the new page for editing constants
                openConstantsPage();
            }
        });

        return view;
    }
    private void openConstantsPage() {
        // Here, you should navigate to the new page for editing constants.
        // You can use Intent to start a new activity or FragmentTransaction to replace the current fragment.

        // For example, if using Intent:
        Intent intent = new Intent(getActivity(), ConstantsEditActivity.class);
        startActivity(intent);
    }

    private boolean isBiometricPromptEnabled() {
        // Check if biometric authentication is available on the device
        return (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                && ContextCompat.checkSelfPermission(requireContext(),
                android.Manifest.permission.USE_BIOMETRIC) == PackageManager.PERMISSION_GRANTED);
    }

    private void checkBiometricPermission() {
        if (ContextCompat.checkSelfPermission(requireContext(),
                android.Manifest.permission.USE_BIOMETRIC) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(requireActivity(),
                    new String[]{android.Manifest.permission.USE_BIOMETRIC},
                    REQUEST_BIOMETRIC_PERMISSION);
        } else {
            showBiometricPrompt();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        if (requestCode == REQUEST_BIOMETRIC_PERMISSION) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                // Permission granted, show biometric prompt
                showBiometricPrompt();
            } else {
                // Permission not granted, show a Toast
                showToast("Biometric authentication is not available.");
            }
        }
    }

    private void showToast(String message) {
        Context context = getContext();
        if (context != null) {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show();
        }
    }
    private void showBiometricPrompt() {
        Executor executor = ContextCompat.getMainExecutor(requireContext());
        BiometricPrompt biometricPrompt = new BiometricPrompt(this, executor,
                new BiometricPrompt.AuthenticationCallback() {
                    @Override
                    public void onAuthenticationError(int errorCode, @NonNull CharSequence errString) {
                        super.onAuthenticationError(errorCode, errString);

                        if (errorCode == BiometricPrompt.ERROR_NO_BIOMETRICS) {
                            showToast("No fingerprints enrolled. Please enroll a fingerprint in your device settings.");
                        } else {
                            Log.e("Biometric", "Authentication error: " + errString);
                        }
                    }
                    @Override
                    public void onAuthenticationSucceeded(@NonNull BiometricPrompt.AuthenticationResult result) {
                        super.onAuthenticationSucceeded(result);
                        Log.d("Biometric", "Authentication succeeded");

                        try {
                            // Handle successful authentication
                            loginUserWithBiometric();
                        } catch (Exception e) {
                            // Log any exceptions that might occur during authentication
                            Log.e("Biometric", "Exception during authentication: " + e.getMessage(), e);
                        }
                    }


                    @Override
                    public void onAuthenticationFailed() {
                        super.onAuthenticationFailed();
                        Log.e("Biometric", "Authentication failed");
                    }
                });

        BiometricPrompt.PromptInfo promptInfo = new BiometricPrompt.PromptInfo.Builder()
                .setTitle("Finger Print  Login")
                .setNegativeButtonText("Cancel")
                .setDescription("Place your fingerprint on the sensor to log in.")
                .setNegativeButtonText("Biometric authentication failed. Try again.")
                .build();

        biometricPrompt.authenticate(promptInfo);
    }

    private void loginUserWithBiometric() {

        emailInput.setText("nsmith@demo.io");
        passwordInput.setText("Demo123!");

        // Perform login with the predefined user credentials
        loginUser();

    }

    private void loginUser() {
        String Email = emailInput.getText().toString();
        String Password = passwordInput.getText().toString();

        if (TextUtils.isEmpty(Email)) {
            MainActivity.appPreference.showToast("Your email is required.");
        } else if (!Patterns.EMAIL_ADDRESS.matcher(Email).matches()) {
            MainActivity.appPreference.showToast("Invalid email");
        } else if (TextUtils.isEmpty(Password)) {
            MainActivity.appPreference.showToast("Password required");
        } else if (Password.length() < 8) {
            MainActivity.appPreference.showToast("Password must be at least 8 characters long.");
        } else {
            loginBtn.setEnabled(false);
            RetrofitClient.getServiceApi(requireContext()).login(new AuthRequest(Email, Password)).enqueue(new Callback<AuthResponse>() {
                @Override
                public void onResponse(Call<AuthResponse> call, Response<AuthResponse> response) {
                    if (!isAdded()) {
                        return;
                    }
                    SessionStore session = SessionStore.get(requireContext());
                    if (response.isSuccessful() && AuthTokens.store(session, response.body())) {
                        session.saveUsername(Email);
                        loadCurrentUser(Email);
                    } else {
                        loginBtn.setEnabled(true);
                        // Login failed: bad credentials come back as 400 {"message": ...}
                        String message = ApiErrors.message(response, "Error. Login Failed");
                        MainActivity.appPreference.showToast(message);
                        emailInput.setText("");
                        passwordInput.setText("");
                    }
                }

                @Override
                public void onFailure(Call<AuthResponse> call, Throwable t) {
                    Log.e("Login", "Login API call failed: " + t.getClass().getSimpleName());
                    if (!isAdded()) {
                        return;
                    }
                    loginBtn.setEnabled(true);
                    showToast(ApiErrors.message(t, "Error during login. Please try again."));
                }
            });
        }
    }

    /** Loads the logged-in user (GET api/v1/user) with the user's own token, then opens the profile. */
    private void loadCurrentUser(String Email) {
        RetrofitClient.getServiceApi(requireContext()).getCurrentUser().enqueue(new Callback<UserResponse>() {
            @Override
            public void onResponse(Call<UserResponse> call, Response<UserResponse> response) {
                if (!isAdded()) {
                    return;
                }
                setSignInBusy(false);
                UserResponse user = response.body();
                if (response.isSuccessful() && user != null) {
                    String username = user.getUsername() != null ? user.getUsername() : Email;
                    if (username == null) username = "";
                    SessionStore.get(requireContext()).saveUser(user.getId(), username);

                    MainActivity mainActivity = (MainActivity) requireActivity();
                    mainActivity.setEmail(username);
                    mainActivity.setLoggedinuserId(user.getId());

                    MainActivity.appPreference.setLoginStatus(true);
                    Log.d("Login", " Login API Being Called");

                    myInterface.login(SessionStore.get(requireContext()).getToken(), username);
                } else if (!ApiErrors.isSessionError(response.code())) {
                    // 401 is handled globally (session cleared, back to login).
                    SessionStore.get(requireContext()).clear();
                    MainActivity.appPreference.showToast(ApiErrors.message(response, "Error. Login Failed"));
                }
            }

            @Override
            public void onFailure(Call<UserResponse> call, Throwable t) {
                if (!isAdded()) {
                    return;
                }
                loginBtn.setEnabled(true);
                SessionStore.get(requireContext()).clear();
                showToast(ApiErrors.message(t, "Error during login. Please try again."));
            }
        });
    }
}