package xyz.digitalbank.demo.Fragments;

import android.content.Context;
import android.graphics.Color;
import android.os.Bundle;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import android.widget.DatePicker;
import android.text.Editable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.text.style.StyleSpan;
import android.util.Log;
import android.util.Patterns;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.textfield.TextInputLayout;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;
import xyz.digitalbank.demo.Activity.MainActivity;
import xyz.digitalbank.demo.Model.AuthRequest;
import xyz.digitalbank.demo.Model.AuthResponse;
import xyz.digitalbank.demo.Model.RegisterResponse;
import xyz.digitalbank.demo.Model.UserRequest;
import xyz.digitalbank.demo.R;
import xyz.digitalbank.demo.Services.ApiErrors;
import xyz.digitalbank.demo.Services.RetrofitClient;

/**
 * Two-step registration that mirrors the web flow:
 *   Step 1 - "Tell us about yourself": personal details + sign-in details
 *   Step 2 - "How can we reach you?":  home address, phone numbers, terms
 */
public class RegistrationFragment extends Fragment {

    private static final String STATE_STEP = "registration_step";

    // Same rules the server enforces (see the web app's Patterns class).
    private static final Pattern SSN_PATTERN = Pattern.compile("^\\d{3}-?\\d{2}-?\\d{4}$");
    private static final Pattern PASSWORD_PATTERN = Pattern.compile("(?=.*\\d)(?=.*[a-z])(?=.*[A-Z]).{8,}");
    private static final Pattern PHONE_CHARS = Pattern.compile("^[+]?[0-9().\\s-]+$");

    private int step = 1;

    private ScrollView scrollView;
    private TextView stepLabel, titleText, subtitleText, titleError, genderError;
    private LinearProgressIndicator progress, strengthBar;
    private View stepOneContainer, stepTwoContainer, termsContainer;
    private TextView ruleLength, ruleUpper, ruleLower, ruleNumber;

    private Spinner titleSpinner;
    private MaterialButtonToggleGroup genderGroup;
    private EditText FnameInput, LnameInput, dobInput, ssnInput, emailInput, passwordInput, confirmPasswordInput;
    private EditText addressInput, localityInput, regionInput, zipCodeInput, countryInput;
    private EditText homephoneInput, mobilephoneInput, workphoneInput;
    private CheckBox agreeCheckBox;
    private OnBackPressedCallback backCallback;

    public RegistrationFragment() {
        // Required empty public constructor
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_registration, container, false);

        scrollView = view.findViewById(R.id.registration_root);
        stepLabel = view.findViewById(R.id.regStepLabel);
        titleText = view.findViewById(R.id.regTitle);
        subtitleText = view.findViewById(R.id.regSubtitle);
        progress = view.findViewById(R.id.regProgress);
        stepOneContainer = view.findViewById(R.id.stepOneContainer);
        stepTwoContainer = view.findViewById(R.id.stepTwoContainer);
        termsContainer = view.findViewById(R.id.termsContainer);

        titleSpinner = view.findViewById(R.id.titleSpinner);
        titleError = view.findViewById(R.id.titleError);
        genderGroup = view.findViewById(R.id.genderToggleGroup);
        genderError = view.findViewById(R.id.genderError);
        FnameInput = view.findViewById(R.id.FnameInput);
        LnameInput = view.findViewById(R.id.LnameInput);
        dobInput = view.findViewById(R.id.dobInput);
        ssnInput = view.findViewById(R.id.ssnInput);
        emailInput = view.findViewById(R.id.emailInput);
        passwordInput = view.findViewById(R.id.passwordInput);
        confirmPasswordInput = view.findViewById(R.id.confirmPasswordInput);
        strengthBar = view.findViewById(R.id.strengthBar);
        ruleLength = view.findViewById(R.id.ruleLength);
        ruleUpper = view.findViewById(R.id.ruleUpper);
        ruleLower = view.findViewById(R.id.ruleLower);
        ruleNumber = view.findViewById(R.id.ruleNumber);

        addressInput = view.findViewById(R.id.addressInput);
        localityInput = view.findViewById(R.id.localityInput);
        regionInput = view.findViewById(R.id.regionInput);
        zipCodeInput = view.findViewById(R.id.zipCodeInput);
        countryInput = view.findViewById(R.id.countryInput);
        homephoneInput = view.findViewById(R.id.homephoneInput);
        mobilephoneInput = view.findViewById(R.id.mobilephoneInput);
        workphoneInput = view.findViewById(R.id.workphoneInput);
        agreeCheckBox = view.findViewById(R.id.agreeCheckBox);

        // Title dropdown: "Select" prompt first, then the values the server accepts (Mr.|Mrs.|Ms.)
        List<String> titles = new ArrayList<>();
        titles.add("Select");
        for (CharSequence t : getResources().getStringArray(R.array.title_array)) {
            titles.add(t.toString());
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_item, titles);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        titleSpinner.setAdapter(adapter);

        // Auto-formatting, exactly like the web placeholders: 123-45-6789, MM/DD/YYYY, (547) 392-5436
        ssnInput.addTextChangedListener(new FormatWatcher() {
            @Override String format(String raw) { return formatSsnInput(raw); }
        });
        dobInput.addTextChangedListener(new FormatWatcher() {
            @Override String format(String raw) { return formatDobInput(raw); }
        });
        FormatWatcher phoneWatcher = new FormatWatcher() {
            @Override String format(String raw) { return formatPhoneInput(raw); }
        };
        homephoneInput.addTextChangedListener(phoneWatcher);
        mobilephoneInput.addTextChangedListener(new FormatWatcher() {
            @Override String format(String raw) { return formatPhoneInput(raw); }
        });
        workphoneInput.addTextChangedListener(new FormatWatcher() {
            @Override String format(String raw) { return formatPhoneInput(raw); }
        });

        // Calendar icon in the date-of-birth field
        TextInputLayout dobLayout = layoutOf(dobInput);
        if (dobLayout != null) {
            dobLayout.setEndIconOnClickListener(v -> showDatePicker());
        }

        // Live password rule checklist + strength bar
        passwordInput.addTextChangedListener(new SimpleWatcher() {
            @Override public void afterTextChanged(Editable s) { updatePasswordRules(s.toString()); }
        });
        updatePasswordRules("");

        // Clear a field's error as soon as the user edits it
        EditText[] all = {FnameInput, LnameInput, dobInput, ssnInput, emailInput, passwordInput, confirmPasswordInput,
                addressInput, localityInput, regionInput, zipCodeInput, countryInput,
                homephoneInput, mobilephoneInput, workphoneInput};
        for (EditText e : all) {
            clearErrorOnEdit(e);
        }
        genderGroup.addOnButtonCheckedListener((group, checkedId, isChecked) -> genderError.setVisibility(View.GONE));

        confirmPasswordInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                goToStepTwo();
                return true;
            }
            return false;
        });

        view.findViewById(R.id.nextBtn).setOnClickListener(v -> goToStepTwo());
        view.findViewById(R.id.startOverBtn).setOnClickListener(v -> showStep(1));
        view.findViewById(R.id.regBtn).setOnClickListener(v -> submit());
        termsContainer.setOnClickListener(v -> agreeCheckBox.toggle());

        // System back on step 2 returns to step 1 instead of leaving registration
        backCallback = new OnBackPressedCallback(false) {
            @Override public void handleOnBackPressed() { showStep(1); }
        };
        requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(), backCallback);

        if (savedInstanceState != null) {
            step = savedInstanceState.getInt(STATE_STEP, 1);
        }
        showStep(step);
        return view;
    }

    @Override
    public void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_STEP, step);
    }

    // ---------------------------------------------------------------- steps

    private void showStep(int newStep) {
        step = newStep;
        boolean one = (step == 1);
        stepOneContainer.setVisibility(one ? View.VISIBLE : View.GONE);
        stepTwoContainer.setVisibility(one ? View.GONE : View.VISIBLE);
        stepLabel.setVisibility(one ? View.GONE : View.VISIBLE);
        progress.setProgressCompat(one ? 50 : 100, true);
        backCallback.setEnabled(!one);

        if (one) {
            titleText.setText("Tell us about yourself");
            setSignInSubtitle();
        } else {
            titleText.setText("How can we reach you?");
            String first = FnameInput.getText().toString().trim();
            subtitleText.setMovementMethod(null);
            subtitleText.setText("Almost done" + (first.isEmpty() ? "" : ", " + first)
                    + ". Add your address and phone numbers to finish opening your account.");
        }
        scrollView.post(() -> scrollView.scrollTo(0, 0));
    }

    private void setSignInSubtitle() {
        String full = "Already have an account? Sign in";
        SpannableString span = new SpannableString(full);
        int start = full.indexOf("Sign in");
        span.setSpan(new ClickableSpan() {
            @Override public void onClick(View widget) {
                ((MainActivity) requireActivity()).showLoginFragment();
            }
            @Override public void updateDrawState(TextPaint ds) {
                ds.setColor(MaterialColors.getColor(subtitleText, com.google.android.material.R.attr.colorPrimary));
                ds.setUnderlineText(false);
                ds.setFakeBoldText(true);
            }
        }, start, full.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        subtitleText.setText(span);
        subtitleText.setMovementMethod(LinkMovementMethod.getInstance());
        subtitleText.setHighlightColor(Color.TRANSPARENT);
    }

    private void goToStepTwo() {
        if (validateStepOne()) {
            showStep(2);
        }
    }

    private void submit() {
        if (!validateStepTwo()) {
            return;
        }
        if (!agreeCheckBox.isChecked()) {
            MainActivity.appPreference.showToast("Please agree to the Terms and Conditions.");
            return;
        }
        registerUser();
    }

    // ----------------------------------------------------------- validation

    private boolean validateStepOne() {
        View firstBad = null;

        if (titleSpinner.getSelectedItemPosition() <= 0) {
            titleError.setText("Please select a title");
            titleError.setVisibility(View.VISIBLE);
            firstBad = titleSpinner;
        } else {
            titleError.setVisibility(View.GONE);
        }
        firstBad = pick(firstBad, require(FnameInput, "Your first name is required"));
        firstBad = pick(firstBad, require(LnameInput, "Your last name is required"));

        if (genderGroup.getCheckedButtonId() == View.NO_ID) {
            genderError.setText("Please select a gender");
            genderError.setVisibility(View.VISIBLE);
            firstBad = pick(firstBad, genderGroup);
        } else {
            genderError.setVisibility(View.GONE);
        }

        String dob = text(dobInput);
        if (dob.isEmpty()) {
            firstBad = pick(firstBad, fail(dobInput, "Your date of birth is required"));
        } else if (!isValidDob(dob)) {
            firstBad = pick(firstBad, fail(dobInput, "Enter a valid date as MM/DD/YYYY"));
        } else {
            clear(dobInput);
        }

        String ssn = text(ssnInput);
        if (ssn.isEmpty()) {
            firstBad = pick(firstBad, fail(ssnInput, "Your Social Security Number is required"));
        } else if (!SSN_PATTERN.matcher(ssn).matches()) {
            firstBad = pick(firstBad, fail(ssnInput, "Enter a valid SSN, e.g. 123-45-6789"));
        } else {
            clear(ssnInput);
        }

        String email = text(emailInput);
        if (email.isEmpty()) {
            firstBad = pick(firstBad, fail(emailInput, "Your email is required"));
        } else if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            firstBad = pick(firstBad, fail(emailInput, "Enter a valid email address"));
        } else {
            clear(emailInput);
        }

        String password = passwordInput.getText().toString();
        if (password.isEmpty()) {
            firstBad = pick(firstBad, fail(passwordInput, "A password is required"));
        } else if (!PASSWORD_PATTERN.matcher(password).matches()) {
            firstBad = pick(firstBad, fail(passwordInput, "Use 8+ characters with upper, lower case and a number"));
        } else {
            clear(passwordInput);
        }

        if (!password.equals(confirmPasswordInput.getText().toString())) {
            firstBad = pick(firstBad, fail(confirmPasswordInput, "Passwords do not match"));
        } else {
            clear(confirmPasswordInput);
        }

        if (firstBad != null) {
            focusAndReveal(firstBad);
            return false;
        }
        return true;
    }

    private boolean validateStepTwo() {
        View firstBad = null;
        firstBad = pick(firstBad, require(addressInput, "Your address is required"));
        firstBad = pick(firstBad, require(localityInput, "Your locality is required"));
        firstBad = pick(firstBad, require(regionInput, "Your region is required"));
        firstBad = pick(firstBad, require(zipCodeInput, "Your postal code is required"));
        firstBad = pick(firstBad, require(countryInput, "Your country is required"));

        String home = text(homephoneInput);
        if (home.isEmpty()) {
            firstBad = pick(firstBad, fail(homephoneInput, "Your home phone is required"));
        } else if (!isValidPhone(home)) {
            firstBad = pick(firstBad, fail(homephoneInput, "Enter a valid phone, e.g. (547) 392-5436"));
        } else {
            clear(homephoneInput);
        }
        // Mobile and work phone are optional (as on the web)
        for (EditText optional : new EditText[]{mobilephoneInput, workphoneInput}) {
            String v = text(optional);
            if (!v.isEmpty() && !isValidPhone(v)) {
                firstBad = pick(firstBad, fail(optional, "Enter a valid phone, e.g. (547) 392-5436"));
            } else {
                clear(optional);
            }
        }

        if (firstBad != null) {
            focusAndReveal(firstBad);
            return false;
        }
        return true;
    }

    private View require(EditText e, String message) {
        if (text(e).isEmpty()) {
            return fail(e, message);
        }
        clear(e);
        return null;
    }

    private View fail(EditText e, String message) {
        TextInputLayout l = layoutOf(e);
        if (l != null) {
            l.setError(message);
        } else {
            e.setError(message);
        }
        return e;
    }

    private void clear(EditText e) {
        TextInputLayout l = layoutOf(e);
        if (l != null) {
            l.setError(null);
        }
    }

    private static View pick(View current, View candidate) {
        return current != null ? current : candidate;
    }

    private void focusAndReveal(View v) {
        v.requestFocus();
        scrollView.post(() -> {
            View target = v;
            // scroll so the offending field (or its label) is visible
            int top = 0;
            View cur = target;
            while (cur != null && cur != scrollView) {
                top += cur.getTop();
                cur = (View) cur.getParent();
            }
            scrollView.smoothScrollTo(0, Math.max(0, top - 160));
        });
    }

    private static boolean isValidPhone(String p) {
        if (!PHONE_CHARS.matcher(p).matches()) {
            return false;
        }
        int digits = p.replaceAll("\\D", "").length();
        return digits >= 7 && digits <= 15;
    }

    private static boolean isValidDob(String dob) {
        SimpleDateFormat f = new SimpleDateFormat("MM/dd/yyyy", Locale.US);
        f.setLenient(false);
        try {
            Date d = f.parse(dob);
            Calendar c = Calendar.getInstance();
            c.setTime(d);
            return dob.length() == 10 && c.get(Calendar.YEAR) >= 1900 && !d.after(new Date());
        } catch (ParseException e) {
            return false;
        }
    }

    // --------------------------------------------------- password checklist

    private void updatePasswordRules(String pw) {
        boolean len = pw.length() >= 8;
        boolean up = pw.matches(".*[A-Z].*");
        boolean low = pw.matches(".*[a-z].*");
        boolean num = pw.matches(".*\\d.*");
        setRule(ruleLength, "8+ characters", len);
        setRule(ruleUpper, "Uppercase", up);
        setRule(ruleLower, "Lowercase", low);
        setRule(ruleNumber, "Number", num);

        int met = (len ? 1 : 0) + (up ? 1 : 0) + (low ? 1 : 0) + (num ? 1 : 0);
        int color = met == 4 ? ContextCompat.getColor(requireContext(), R.color.brand_success)
                : met >= 2 ? ContextCompat.getColor(requireContext(), R.color.brand_warning)
                : ContextCompat.getColor(requireContext(), R.color.brand_danger);
        strengthBar.setIndicatorColor(color);
        strengthBar.setProgressCompat(met * 25, true);
    }

    private void setRule(TextView tv, String label, boolean met) {
        tv.setText((met ? "✓ " : "○ ") + label);
        tv.setTextColor(met
                ? ContextCompat.getColor(requireContext(), R.color.brand_success)
                : MaterialColors.getColor(tv, com.google.android.material.R.attr.colorOnSurfaceVariant));
    }

    // ------------------------------------------------------------- picker

    private void showDatePicker() {
        final Calendar calendar = Calendar.getInstance();
        String current = text(dobInput);
        if (isValidDob(current)) {
            try {
                calendar.setTime(new SimpleDateFormat("MM/dd/yyyy", Locale.US).parse(current));
            } catch (ParseException ignored) { }
        } else {
            calendar.add(Calendar.YEAR, -25);
        }

        View content = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_dob_picker, null);
        final DatePicker picker = content.findViewById(R.id.dobDatePicker);
        picker.setMaxDate(System.currentTimeMillis());
        picker.init(calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH), null);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Date of birth")
                .setView(content)
                .setPositiveButton(android.R.string.ok, (d, which) ->
                        dobInput.setText(String.format(Locale.US, "%02d/%02d/%04d",
                                picker.getMonth() + 1, picker.getDayOfMonth(), picker.getYear())))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    // --------------------------------------------------------- formatting

    /** 123456789 -> 123-45-6789 */
    static String formatSsnInput(String raw) {
        String d = raw.replaceAll("\\D", "");
        if (d.length() > 9) d = d.substring(0, 9);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < d.length(); i++) {
            if (i == 3 || i == 5) sb.append('-');
            sb.append(d.charAt(i));
        }
        return sb.toString();
    }

    /** 12312000 -> 12/31/2000 */
    static String formatDobInput(String raw) {
        String d = raw.replaceAll("\\D", "");
        if (d.length() > 8) d = d.substring(0, 8);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < d.length(); i++) {
            if (i == 2 || i == 4) sb.append('/');
            sb.append(d.charAt(i));
        }
        return sb.toString();
    }

    /** 5473925436 -> (547) 392-5436. Numbers starting with + (international) are left alone. */
    static String formatPhoneInput(String raw) {
        if (raw.trim().startsWith("+")) {
            return raw;
        }
        String d = raw.replaceAll("\\D", "");
        if (d.length() > 10) d = d.substring(0, 10);
        if (d.isEmpty()) return "";
        if (d.length() <= 3) return "(" + d;
        if (d.length() <= 6) return "(" + d.substring(0, 3) + ") " + d.substring(3);
        return "(" + d.substring(0, 3) + ") " + d.substring(3, 6) + "-" + d.substring(6);
    }

    private abstract static class FormatWatcher extends SimpleWatcher {
        private boolean editing;

        abstract String format(String raw);

        @Override
        public void afterTextChanged(Editable s) {
            if (editing) return;
            editing = true;
            String formatted = format(s.toString());
            if (!formatted.contentEquals(s)) {
                s.replace(0, s.length(), formatted);
            }
            editing = false;
        }
    }

    private abstract static class SimpleWatcher implements TextWatcher {
        @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
        @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
    }

    // ------------------------------------------------------------ helpers

    private void clearErrorOnEdit(EditText e) {
        e.addTextChangedListener(new SimpleWatcher() {
            @Override public void afterTextChanged(Editable s) { clear(e); }
        });
    }

    private static TextInputLayout layoutOf(EditText e) {
        View p = e;
        while (p.getParent() instanceof View) {
            p = (View) p.getParent();
            if (p instanceof TextInputLayout) {
                return (TextInputLayout) p;
            }
        }
        return null;
    }

    private static String text(EditText e) {
        return e.getText().toString().trim();
    }

    // --------------------------------------------------------------- submit

    public void registerUser() {
        String title = titleSpinner.getSelectedItem().toString();
        String gender = genderGroup.getCheckedButtonId() == R.id.maleButton ? "M" : "F";

        String ssn = formatSSN(text(ssnInput));

        registerApiCall(title, text(FnameInput), text(LnameInput), gender, text(dobInput), ssn,
                text(emailInput), passwordInput.getText().toString(),
                text(addressInput), text(localityInput), text(regionInput), text(zipCodeInput), text(countryInput),
                text(homephoneInput), text(mobilephoneInput), text(workphoneInput));
    }

    private String formatSSN(String ssn) {
        // Remove any non-digit characters from the original SSN
        String cleanedSSN = ssn.replaceAll("\\D", "");

        // Ensure the SSN is 9 digits long
        if (cleanedSSN.length() == 9) {
            // Format the SSN as "xxx-xx-xxxx"
            return String.format("%s-%s-%s",
                    cleanedSSN.substring(0, 3),
                    cleanedSSN.substring(3, 5),
                    cleanedSSN.substring(5));
        } else {
            // Return the original SSN if it doesn't have 9 digits
            return ssn;
        }
    }

    private void registerApiCall(String title, String Fname, String Lname, String gender, String dob, String ssn, String email, String password, String address, String locality, String region, String zipCode, String country, String homephone, String mobilephone, String workphone) {
        UserRequest userRequest = new UserRequest();
        userRequest.setTitle(title);
        userRequest.setFirstName(Fname);
        userRequest.setLastName(Lname);
        userRequest.setGender(gender);
        userRequest.setDob(dob);
        userRequest.setSsn(ssn);
        userRequest.setEmailAddress(email);
        userRequest.setPassword(password);
        userRequest.setAddress(address);
        userRequest.setLocality(locality);
        userRequest.setRegion(region);
        userRequest.setzipcode(zipCode);
        userRequest.setCountry(country);
        userRequest.setHomePhone(homephone);
        userRequest.setMobilePhone(mobilephone);
        userRequest.setWorkPhone(workphone);

        // Public self-registration; no admin account involved.
        RetrofitClient.getServiceApi(requireContext()).register(userRequest)
                .enqueue(new Callback<RegisterResponse>() {
                    @Override
                    public void onResponse(Call<RegisterResponse> call, Response<RegisterResponse> response) {
                        if (!isAdded()) {
                            return;
                        }
                        if (response.isSuccessful()) {
                            // Build the new user's demo data in the background as that user.
                            loginAndCreateUserData(requireContext().getApplicationContext(), email, password);

                            MainActivity.appPreference.showToast("Registration successful");
                            MainActivity.appPreference.setLoginStatus(true);
                            ((MainActivity) requireActivity()).showLoginFragment();
                        } else {
                            handleRegistrationError(response);
                        }
                    }

                    @Override
                    public void onFailure(Call<RegisterResponse> call, Throwable t) {
                        Log.e("API", "Registration call failed: " + t.getClass().getSimpleName());
                        MainActivity.appPreference.showToast(ApiErrors.message(t, "Registration failed"));
                    }
                });
    }

    private void showErrorDialog(String errorMessage) {
        AlertDialog.Builder builder = new AlertDialog.Builder(requireContext());
        builder.setTitle("Error");
        builder.setMessage(errorMessage);
        builder.setPositiveButton("OK", null);
        builder.create().show();
    }

    private void handleRegistrationError(Response<?> response) {
        String fallback = response.code() == 406
                ? "An account with this email address or SSN already exists."
                : "Registration failed";
        String message = ApiErrors.message(response, fallback);
        if (isAdded()) {
            showErrorDialog(message);
        } else {
            MainActivity.appPreference.showToast(message);
        }
    }

    /**
     * Logs in as the newly registered user and calls POST api/v1/user/data/create with that user's token.
     * The token is only held in memory for this call; the stored session is not touched.
     */
    private static void loginAndCreateUserData(Context appContext, String email, String password) {
        RetrofitClient.getServiceApi(appContext).login(new AuthRequest(email, password))
                .enqueue(new Callback<AuthResponse>() {
                    @Override
                    public void onResponse(Call<AuthResponse> call, Response<AuthResponse> response) {
                        AuthResponse auth = response.body();
                        if (response.isSuccessful() && auth != null && auth.getAuthToken() != null) {
                            createUserData(appContext, "Bearer " + auth.getAuthToken());
                        } else {
                            MainActivity.appPreference.showToast(ApiErrors.message(response, "Data creation failed"));
                        }
                    }

                    @Override
                    public void onFailure(Call<AuthResponse> call, Throwable t) {
                        MainActivity.appPreference.showToast(ApiErrors.message(t, "Data creation failed"));
                    }
                });
    }

    private static void createUserData(Context appContext, String authorization) {
        RetrofitClient.getServiceApi(appContext).createMyData(authorization)
                .enqueue(new Callback<Void>() {
                    @Override
                    public void onResponse(Call<Void> call, Response<Void> response) {
                        if (response.isSuccessful()) {
                            MainActivity.appPreference.showToast("Data creation successful");
                        } else {
                            MainActivity.appPreference.showToast(ApiErrors.message(response, "Data creation failed"));
                        }
                    }

                    @Override
                    public void onFailure(Call<Void> call, Throwable t) {
                        MainActivity.appPreference.showToast(ApiErrors.message(t, "Data creation failed"));
                    }
                });
    }
}
