package xyz.digitalbank.demo.Fragments;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.AsyncTask;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.Log;
import android.util.Pair;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.PopupWindow;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.gson.Gson;
import com.googlecode.tesseract.android.TessBaseAPI;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;
import xyz.digitalbank.demo.Activity.MainActivity;
import xyz.digitalbank.demo.Model.AccountInfo;
import xyz.digitalbank.demo.Model.DepositRequest;
import xyz.digitalbank.demo.Model.UserAccountResponse;
import xyz.digitalbank.demo.R;
import xyz.digitalbank.demo.Services.RetrofitClient;

public class TransferFragment extends Fragment {

    private ArrayAdapter<AccountInfo> adapter;

    private final List<UserAccountResponse> userAccounts = new ArrayList<>();
    private final List<AccountInfo> accountInfoList = new ArrayList<>();

    private Spinner accountSpinner;
    private EditText descriptionEditText;
    private EditText amountEditText;

    private String authToken;
    private int loggedinuserId;

    private TessBaseAPI tessBaseAPI;
    private TesseractOCRAsyncTask ocrAsyncTask;
    private Context context;
    private boolean isOCRInitialized = false;

    private static final int REQUEST_IMAGE_CAPTURE = 1;
    private static final int REQUEST_CAMERA_PERMISSION = 2;
    private static final String TAG = TransferFragment.class.getSimpleName();

    // New transaction buttons
    private Button creditBtn;
    private Button debitBtn;
    private boolean isCredit = true;

    // Popup
    private PopupWindow popupWindow;
    private TextView logoutLinkTextView;

    private boolean isValidAmount(String amountStr) {
        try {
            double amount = Double.parseDouble(amountStr);
            return amount >= 0;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        context = getContext();

        setTesseractDebugLevel(3);
        redirectTesseractLogging();
        new InitOCRAsyncTask().execute();
    }

    private void setTesseractDebugLevel(int level) {
        try {
            Process process = Runtime.getRuntime().exec("setprop TESSDATA_DEBUG " + level);
            process.waitFor();
        } catch (Exception e) {
            Log.e(TAG, "Error setting Tesseract debug level: " + e.getMessage());
        }
    }

    private void redirectTesseractLogging() {
        try {
            File logFile = new File(requireContext().getFilesDir(), "tesseract.log");
            OutputStream outputStream = new FileOutputStream(logFile);
            System.setOut(new PrintStream(outputStream));
            System.setErr(new PrintStream(outputStream));
        } catch (IOException e) {
            Log.e(TAG, "Error redirecting Tesseract logging: " + e.getMessage());
        }
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.your_transfer_screen_layout, container, false);

        amountEditText = view.findViewById(R.id.amountEditText);
        accountSpinner = view.findViewById(R.id.accountSpinner);
        descriptionEditText = view.findViewById(R.id.descriptionEditText);

        Button submitButton = view.findViewById(R.id.submitButton);
        ImageView cameraIcon = view.findViewById(R.id.cameraIcon);
        Button loansButton = view.findViewById(R.id.btnLoans);

        creditBtn = view.findViewById(R.id.creditBtn);
        debitBtn = view.findViewById(R.id.debitBtn);

        // default transaction type = credit
        setTransactionType(true);

        creditBtn.setOnClickListener(v -> setTransactionType(true));
        debitBtn.setOnClickListener(v -> setTransactionType(false));

        loansButton.setOnClickListener(v ->
                ((MainActivity) requireActivity())
                        .switchFragmentWithAnimation(new LoanDashboardFragment())
        );

        View rootLayout = view.findViewById(R.id.transfer_root_layout);
        rootLayout.setOnTouchListener((v, event) -> {
            if (popupWindow != null && popupWindow.isShowing()) {
                popupWindow.dismiss();
                return true;
            }
            return false;
        });

        setupAccountSpinner(accountSpinner);

        amountEditText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                // no-op
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                // no-op
            }

            @Override
            public void afterTextChanged(Editable s) {
                String amountStr = s.toString().trim();
                if (!TextUtils.isEmpty(amountStr) && !isValidAmount(amountStr)) {
                    Toast.makeText(requireContext(), "Please enter a valid amount", Toast.LENGTH_SHORT).show();
                }
            }
        });

        submitButton.setOnClickListener(v -> {
            AccountInfo selectedAccount = (AccountInfo) accountSpinner.getSelectedItem();

            if (selectedAccount == null) {
                Toast.makeText(requireContext(), "Please select an account", Toast.LENGTH_SHORT).show();
                return;
            }

            int selectedAccountId = selectedAccount.getId();
            loggedinuserId = ((MainActivity) requireActivity()).getLoggedinuserId();
            authToken = MainActivity.appPreference.getauthToken();

            String amountStr = amountEditText.getText().toString().trim();
            String description = descriptionEditText.getText().toString().trim();

            if (!TextUtils.isEmpty(amountStr) && isValidAmount(amountStr)) {
                double amount = Double.parseDouble(amountStr);
                transferFunds(loggedinuserId, authToken, amount, selectedAccountId, isCredit, description);
            } else {
                Toast.makeText(requireContext(), "Please enter a valid amount", Toast.LENGTH_SHORT).show();
            }
        });

        cameraIcon.setOnClickListener(v -> {
            if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CAMERA)
                    == PackageManager.PERMISSION_GRANTED) {
                dispatchTakePictureIntent();
            } else {
                ActivityCompat.requestPermissions(
                        requireActivity(),
                        new String[]{Manifest.permission.CAMERA},
                        REQUEST_CAMERA_PERMISSION
                );
            }
        });

        return view;
    }

    private void setTransactionType(boolean creditSelected) {
        isCredit = creditSelected;

        if (creditBtn != null && debitBtn != null) {
            if (creditSelected) {
                creditBtn.setBackgroundResource(R.drawable.toggle_selected);
                creditBtn.setTextColor(android.graphics.Color.parseColor("#1254C5"));

                debitBtn.setBackgroundResource(R.drawable.toggle_default);
                debitBtn.setTextColor(android.graphics.Color.parseColor("#24314F"));
            } else {
                debitBtn.setBackgroundResource(R.drawable.toggle_selected);
                debitBtn.setTextColor(android.graphics.Color.parseColor("#1254C5"));

                creditBtn.setBackgroundResource(R.drawable.toggle_default);
                creditBtn.setTextColor(android.graphics.Color.parseColor("#24314F"));
            }
        }
    }

    private void dispatchTakePictureIntent() {
        Intent takePictureIntent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        if (takePictureIntent.resolveActivity(requireContext().getPackageManager()) != null) {
            startActivityForResult(takePictureIntent, REQUEST_IMAGE_CAPTURE);
        } else {
            Toast.makeText(requireContext(), "Cheque Not Found", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == REQUEST_IMAGE_CAPTURE && resultCode == Activity.RESULT_OK) {
            if (data == null || data.getExtras() == null) return;

            Bundle extras = data.getExtras();
            Bitmap imageBitmap = (Bitmap) extras.get("data");
            if (imageBitmap != null) {
                performOCR(imageBitmap);
            }
        }
    }

    private void performOCR(Bitmap imageBitmap) {
        if (isOCRInitialized) {
            ocrAsyncTask = new TesseractOCRAsyncTask(requireContext());
            ocrAsyncTask.execute(imageBitmap);
        } else {
            Toast.makeText(context, "OCR engine is not initialized", Toast.LENGTH_SHORT).show();
        }
    }

    private void showPopupMenu(View anchorView) {
        if (popupWindow == null) {
            View popupView = getLayoutInflater().inflate(R.layout.popup_user_info, null);

            logoutLinkTextView = popupView.findViewById(R.id.link_logout);
            logoutLinkTextView.setOnClickListener(v -> {
                MainActivity mainActivity = (MainActivity) requireActivity();
                if (popupWindow != null && popupWindow.isShowing()) {
                    popupWindow.dismiss();
                }
                mainActivity.logout();
            });

            popupWindow = new PopupWindow(
                    popupView,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    true
            );
        }

        popupWindow.showAsDropDown(anchorView);
    }

    private void initializeOCR() {
        tessBaseAPI = new TessBaseAPI();
        String dataPath = requireActivity().getFilesDir().getAbsolutePath();
        String lang = "eng";
        String tessDataPath = dataPath + "/tessdata/";
        File tessDataFolder = new File(tessDataPath);

        if (!tessDataFolder.exists()) {
            tessDataFolder.mkdirs();
        }

        AssetManager assetManager = context.getAssets();
        try {
            InputStream inputStream = assetManager.open("tessdata/eng.traineddata");
            OutputStream outputStream = new FileOutputStream(
                    new File(context.getFilesDir() + "/tessdata/", "eng.traineddata")
            );

            byte[] buffer = new byte[1024];
            int length;
            while ((length = inputStream.read(buffer)) > 0) {
                outputStream.write(buffer, 0, length);
            }

            outputStream.flush();
            outputStream.close();
            inputStream.close();
        } catch (IOException e) {
            e.printStackTrace();
        }

        tessBaseAPI.init(dataPath, lang);
        isOCRInitialized = true;
    }

    private void setupAccountSpinner(Spinner accountSpinner) {
        Log.d(TAG, "Entering setupAccountSpinner");

        accountInfoList.clear();

        authToken = MainActivity.appPreference.getauthToken();
        loggedinuserId = ((MainActivity) requireActivity()).getLoggedinuserId();

        getUserAccounts(authToken, loggedinuserId);
    }

    private void getUserAccounts(String authToken, int loggedinuserId) {
        RetrofitClient.getServiceApi(context)
                .getUserAccounts(loggedinuserId, authToken)
                .enqueue(new Callback<List<UserAccountResponse>>() {
                    @Override
                    public void onResponse(Call<List<UserAccountResponse>> call, Response<List<UserAccountResponse>> response) {
                        if (response.isSuccessful() && response.body() != null) {
                            displayUserAccounts(response.body(), accountSpinner);
                        } else {
                            MainActivity.appPreference.showToast("Failed to retrieve user accounts");
                        }
                    }

                    @Override
                    public void onFailure(Call<List<UserAccountResponse>> call, Throwable t) {
                        MainActivity.appPreference.showToast("API call failed: " + t.getMessage());
                    }
                });
    }

    private void displayUserAccounts(List<UserAccountResponse> userAccounts, Spinner accountSpinner) {
        accountInfoList.clear();

        for (UserAccountResponse account : userAccounts) {
            int accountId = account.getId();
            String accountName = account.getName();
            double currentBalance = Double.parseDouble(String.valueOf(account.getCurrentBalance()));
            int accountNumber = account.getAccountNumber();

            AccountInfo accountInfo = new AccountInfo(
                    accountId,
                    accountName,
                    currentBalance,
                    "SomeDefaultValue",
                    accountNumber
            );
            accountInfoList.add(accountInfo);
        }

        adapter = new ArrayAdapter<>(
                requireContext(),
                android.R.layout.simple_spinner_item,
                accountInfoList
        );

        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        accountSpinner.setAdapter(adapter);
    }

    private void transferFunds(int userId, String authToken, double amount, int toAccountId, boolean isCredit, String description) {
        DepositRequest depositRequest = new DepositRequest();
        depositRequest.setAmount(amount);
        depositRequest.setToAccountId(toAccountId);
        depositRequest.setTransactionTypeCode(isCredit ? "RFD" : "DBT");
        depositRequest.setDescription(description);

        Gson gson = new Gson();
        String jsonBody = gson.toJson(depositRequest);
        Log.d(TAG, "JSON Request Body: " + jsonBody);

        Context context = getContext();

        RetrofitClient.transferFunds(
                toAccountId,
                authToken,
                "application/json",
                depositRequest,
                isCredit,
                new Callback<Void>() {
                    @Override
                    public void onResponse(Call<Void> call, Response<Void> response) {
                        if (response.isSuccessful()) {
                            Toast.makeText(requireContext(), "Update successful", Toast.LENGTH_SHORT).show();
                        } else {
                            MainActivity.appPreference.showToast("Update failed");
                        }
                    }

                    @Override
                    public void onFailure(Call<Void> call, Throwable t) {
                        MainActivity.appPreference.showToast("API call failed: " + t.getMessage());
                    }
                },
                context
        );
    }

    public void updateUserAccounts(List<UserAccountResponse> accounts) {
        userAccounts.clear();
        userAccounts.addAll(accounts);
    }

    private class InitOCRAsyncTask extends AsyncTask<Void, Void, Void> {
        @Override
        protected Void doInBackground(Void... voids) {
            copyTrainedData();
            initializeOCR();
            return null;
        }

        @Override
        protected void onPostExecute(Void unused) {
            super.onPostExecute(unused);
        }
    }

    private void copyTrainedData() {
        AssetManager assetManager = context.getAssets();
        try {
            InputStream inputStream = assetManager.open("tessdata/eng.traineddata");
            OutputStream outputStream = new FileOutputStream(
                    new File(context.getFilesDir() + "/tessdata/", "eng.traineddata")
            );

            byte[] buffer = new byte[1024];
            int length;
            while ((length = inputStream.read(buffer)) > 0) {
                outputStream.write(buffer, 0, length);
            }

            outputStream.flush();
            outputStream.close();
            inputStream.close();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private class TesseractOCRAsyncTask extends AsyncTask<Bitmap, Void, Pair<String, String>> {

        private final Context context;

        public TesseractOCRAsyncTask(Context context) {
            this.context = context;
        }

        @Override
        protected Pair<String, String> doInBackground(Bitmap... bitmaps) {
            Bitmap imageBitmap = bitmaps[0];

            int width = imageBitmap.getWidth();
            int height = imageBitmap.getHeight();

            Rect amountROI = new Rect((int) (width * 2 / 3), 0, width, height);
            Rect descriptionROI = new Rect(0, 0, (int) (width / 3), height);

            Bitmap amountBitmap = Bitmap.createBitmap(
                    imageBitmap,
                    amountROI.left,
                    amountROI.top,
                    amountROI.width(),
                    amountROI.height()
            );

            Bitmap descriptionBitmap = Bitmap.createBitmap(
                    imageBitmap,
                    descriptionROI.left,
                    descriptionROI.top,
                    descriptionROI.width(),
                    descriptionROI.height()
            );

            TessBaseAPI amountTessBaseAPI = new TessBaseAPI();
            TessBaseAPI descriptionTessBaseAPI = new TessBaseAPI();

            amountTessBaseAPI.init(context.getFilesDir().getAbsolutePath(), "eng");
            descriptionTessBaseAPI.init(context.getFilesDir().getAbsolutePath(), "eng");

            amountTessBaseAPI.setImage(amountBitmap);
            descriptionTessBaseAPI.setImage(descriptionBitmap);

            String amountText = amountTessBaseAPI.getUTF8Text();
            String descriptionText = descriptionTessBaseAPI.getUTF8Text();

            amountTessBaseAPI.end();
            descriptionTessBaseAPI.end();

            return new Pair<>(amountText, descriptionText);
        }

        @Override
        protected void onPostExecute(Pair<String, String> result) {
            super.onPostExecute(result);

            String amountText = result.first;
            String descriptionText = result.second;

            if (!TextUtils.isEmpty(amountText) && !TextUtils.isEmpty(descriptionText)) {
                amountEditText.setText(amountText.trim());
                descriptionEditText.setText(descriptionText.trim());
            } else {
                Toast.makeText(context, "Cheque Not Found", Toast.LENGTH_SHORT).show();
            }
        }
    }
}
