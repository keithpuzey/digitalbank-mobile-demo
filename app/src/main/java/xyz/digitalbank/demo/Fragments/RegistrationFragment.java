package xyz.digitalbank.demo.Fragments;


import android.os.Bundle;
import androidx.fragment.app.Fragment;
import android.text.TextUtils;
import android.util.Log;
import android.util.Patterns;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import xyz.digitalbank.demo.Activity.MainActivity;
import xyz.digitalbank.demo.R;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.app.DatePickerDialog;
import java.util.Calendar;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;
import xyz.digitalbank.demo.Model.AuthRequest;
import xyz.digitalbank.demo.Model.AuthResponse;
import xyz.digitalbank.demo.Model.RegisterResponse;
import xyz.digitalbank.demo.Services.ApiErrors;
import xyz.digitalbank.demo.Services.RetrofitClient;
import xyz.digitalbank.demo.Model.UserRequest;
import java.util.Locale;
import android.widget.RadioButton;
import android.widget.CheckBox;
import androidx.appcompat.app.AlertDialog;
import android.content.Context;




public class RegistrationFragment extends Fragment {

    private EditText FnameInput, LnameInput,  emailInput,  passwordInput ;

    private RadioButton maleRadioButton, femaleRadioButton;

    private Context context;

    private Spinner titleSpinner;
    private EditText dobInput, ssnInput, addressInput, zipCodeInput , countryInput , localityInput , regionInput , homephoneInput, mobilephoneInput, workphoneInput ;
    private Button regBtn, cancelBtn;

    public RegistrationFragment() {
        // Required empty public constructor
    }


    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        // Initialize the context variable with the fragment's context
        context = getContext();
        View view = inflater.inflate(R.layout.fragment_registration, container, false);
        titleSpinner = view.findViewById(R.id.titleSpinner);
        FnameInput = view.findViewById(R.id.FnameInput);
        LnameInput = view.findViewById(R.id.LnameInput);
        maleRadioButton = view.findViewById(R.id.maleRadioButton);
        femaleRadioButton = view.findViewById(R.id.femaleRadioButton);
        dobInput = view.findViewById(R.id.dobInput);
        ssnInput = view.findViewById(R.id.ssnInput);
        emailInput = view.findViewById(R.id.emailInput);
        passwordInput = view.findViewById(R.id.passwordInput);
        addressInput = view.findViewById(R.id.addressInput);
        localityInput = view.findViewById(R.id.localityInput);
        regionInput = view.findViewById(R.id.regionInput);
        zipCodeInput = view.findViewById(R.id.zipCodeInput);
        countryInput = view.findViewById(R.id.countryInput);
        homephoneInput = view.findViewById(R.id.homephoneInput);
        mobilephoneInput = view.findViewById(R.id.mobilephoneInput);
        workphoneInput = view.findViewById(R.id.workphoneInput);
        cancelBtn = view.findViewById(R.id.cancelBtn);
        CheckBox agreeCheckBox = view.findViewById(R.id.agreeCheckBox);
        Button regBtn = view.findViewById(R.id.regBtn);


        // Populate title dropdown
        ArrayAdapter<CharSequence> adapter = ArrayAdapter.createFromResource(
                getActivity(), R.array.title_array, android.R.layout.simple_spinner_item);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        titleSpinner.setAdapter(adapter);

        // Initialize the titleSpinner and dobInput
        titleSpinner = view.findViewById(R.id.titleSpinner);
        dobInput = view.findViewById(R.id.dobInput);

        // Set up the date picker when the dobInput is clicked
        dobInput.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showDatePicker();
            }
        });




        cancelBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                // Implement cancel functionality here
                Log.e("cancel button", "clicked");

                // Assuming that MainActivity has a method showLoginFragment() to switch to the login fragment
                ((MainActivity) requireActivity()).showLoginFragment();
            }
        });

        regBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                try {
                //  Log.d("RegistrationFragment", "Register button clicked");
                    if (agreeCheckBox.isChecked()) {
                        // The user has agreed to the Terms and Conditions, proceed with registration
               //       Log.d("RegistrationFragment", "Agree checkbox is checked");
                        registerUser();
                    } else {
                        // Display a message indicating that the user needs to agree to the Terms and Conditions
               //         Log.d("RegistrationFragment", "Agree checkbox is not checked");
                        MainActivity.appPreference.showToast("Please agree to the Terms and Conditions.");
                    }
                } catch (Exception e) {
               //     Log.e("RegistrationFragment", "Exception in onClick: " + e.getMessage());
                }
            }
        });

        return view;
    }


        private void showDatePicker() {
            final Calendar calendar = Calendar.getInstance();
            int year = calendar.get(Calendar.YEAR);
            int month = calendar.get(Calendar.MONTH);
            int day = calendar.get(Calendar.DAY_OF_MONTH);

            DatePickerDialog datePickerDialog = new DatePickerDialog(
                    requireActivity(),
                    new DatePickerDialog.OnDateSetListener() {
                        @Override
                        public void onDateSet(android.widget.DatePicker view, int year, int month, int dayOfMonth) {
                            // Handle the selected date
                            // The API expects MM/dd/yyyy
                            String formattedDate = String.format(Locale.US, "%02d/%02d/%04d", month + 1, dayOfMonth, year);
                            dobInput.setText(formattedDate);
                        }
                    },
                    year, month, day);

            datePickerDialog.show();
        }

    public void registerUser() {
        String title = titleSpinner.getSelectedItem().toString();
        String Fname = FnameInput.getText().toString();
        String Lname = LnameInput.getText().toString();
        String gender;
        if (maleRadioButton.isChecked()) {
            gender = "M";
        } else if (femaleRadioButton.isChecked()) {
            gender = "F";
        } else {
            // Handle the case where neither radio button is checked (optional)
            gender = ""; // or set a default value
        }
//         String gender = reggender.getText().toString();
        String dob = dobInput.getText().toString();
        String ssn = ssnInput.getText().toString();
        String formattedSSN = formatSSN(ssn);
        String email = emailInput.getText().toString();
        String password = passwordInput.getText().toString();
        String address = addressInput.getText().toString();
        String locality = localityInput.getText().toString();
        String region = regionInput.getText().toString();
        String zipCode = zipCodeInput.getText().toString();
        String country = countryInput.getText().toString();
        String homephone = homephoneInput.getText().toString();
        String mobilephone = mobilephoneInput.getText().toString();
        String workphone = workphoneInput.getText().toString();

        if (TextUtils.isEmpty(Fname)) {
            MainActivity.appPreference.showToast("Your First name is required.");
        } else if (TextUtils.isEmpty(Lname)) {
            MainActivity.appPreference.showToast("Your Last name is required.");
        } else if (TextUtils.isEmpty(email)) {
            MainActivity.appPreference.showToast("Your email is required.");
        } else if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            MainActivity.appPreference.showToast("Invalid email");
        } else if (TextUtils.isEmpty(password)) {
            MainActivity.appPreference.showToast("Password required");
        } else if (password.length() < 8) {
            MainActivity.appPreference.showToast("Create a password at least 8 characters long.");
        } else if (TextUtils.isEmpty(dob)) {
            MainActivity.appPreference.showToast("Your Date Of Birth is Required");
        } else if (TextUtils.isEmpty(address)) {
            MainActivity.appPreference.showToast("Your Address is Required");
        } else if (TextUtils.isEmpty(locality)) {
            MainActivity.appPreference.showToast("Your Locality is Required");
        } else if (TextUtils.isEmpty(region)) {
            MainActivity.appPreference.showToast("Your Region is Required");
        } else if (TextUtils.isEmpty(zipCode)) {
            MainActivity.appPreference.showToast("Your Post Code is Required");
        } else if (TextUtils.isEmpty(country)) {
            MainActivity.appPreference.showToast("Your Country is Required");
        } else if (TextUtils.isEmpty(homephone)) {
            MainActivity.appPreference.showToast("Your Home Phone is Required");
        } else if (TextUtils.isEmpty(mobilephone)) {
            MainActivity.appPreference.showToast("Your Mobile Phone is Required");
        } else if (TextUtils.isEmpty(workphone) ) {
            MainActivity.appPreference.showToast("Your Work Phone is Required");
        } else {
            registerApiCall(title, Fname, Lname, gender , dob, formattedSSN, email, password, address, locality, region, zipCode, country, homephone, mobilephone, workphone );
        }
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
