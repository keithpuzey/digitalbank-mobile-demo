package xyz.digitalbank.demo.Fragments;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.GridLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.fragment.app.Fragment;

import java.util.ArrayList;
import java.util.List;

import xyz.digitalbank.demo.Activity.MainActivity;
import xyz.digitalbank.demo.R;

public class PinSetupFragment extends Fragment {

    private LinearLayout pinDots;
    private TextView titleText;
    private ProgressBar progressBar;

    private final List<View> dots = new ArrayList<>();
    private final StringBuilder currentPin = new StringBuilder();

    private String firstPin = null;
    private boolean confirmMode = false;

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {

        View view = inflater.inflate(R.layout.fragment_pin_setup, container, false);

        titleText = view.findViewById(R.id.titleText);
        pinDots = view.findViewById(R.id.pinDots);
        progressBar = view.findViewById(R.id.progressBar);

        ImageButton backBtn = view.findViewById(R.id.backBtn);
        GridLayout keypad = view.findViewById(R.id.keypad);

        // ✅ collect dots
        dots.clear();
        for (int i = 0; i < pinDots.getChildCount(); i++) {
            dots.add(pinDots.getChildAt(i));
        }

        // ✅ back to login
        backBtn.setOnClickListener(v ->
                ((MainActivity) requireActivity())
                        .switchFragmentWithAnimation(new LoginFragment())
        );

        // ✅ keypad logic
        for (int i = 0; i < keypad.getChildCount(); i++) {
            View child = keypad.getChildAt(i);

            if (child instanceof Button) {
                Button key = (Button) child;

                key.setOnClickListener(v -> {
                    String val = key.getText().toString();

                    if ("⌫".equals(val)) {
                        removeDigit();
                    } else {
                        addDigit(val);
                    }
                });
            }
        }

        resetEntry();

        return view;
    }

    private void addDigit(String digit) {

        if (currentPin.length() >= 6) return;

        currentPin.append(digit);

        updateDots(currentPin.length());
        progressBar.setProgress(currentPin.length());

        if (currentPin.length() == 6) {
            handlePin(currentPin.toString());
        }
    }

    private void removeDigit() {

        if (currentPin.length() == 0) return;

        currentPin.deleteCharAt(currentPin.length() - 1);

        updateDots(currentPin.length());
        progressBar.setProgress(currentPin.length());
    }

    private void updateDots(int length) {

        for (int i = 0; i < dots.size(); i++) {
            if (i < length) {
                dots.get(i).setBackgroundResource(R.drawable.pin_dot_filled);
            } else {
                dots.get(i).setBackgroundResource(R.drawable.pin_dot_empty);
            }
        }
    }

    private void handlePin(String pin) {

        if (!confirmMode) {

            firstPin = pin;
            confirmMode = true;

            titleText.setText("Confirm your PIN");

            resetEntry();

        } else {

            if (pin.equals(firstPin)) {

                SharedPreferences prefs = requireContext()
                        .getSharedPreferences("secure", Context.MODE_PRIVATE);

                prefs.edit().putString("user_pin", pin).apply();

                Toast.makeText(requireContext(), "PIN Enabled ✅", Toast.LENGTH_LONG).show();

                // ✅ RETURN TO LOGIN
                if (isAdded()) {
                    ((MainActivity) requireActivity())
                            .switchFragmentWithAnimation(new LoginFragment());
                }

            } else {

                Toast.makeText(requireContext(), "PINs do not match", Toast.LENGTH_LONG).show();
                resetFlow();
            }
        }
    }

    private void resetEntry() {
        currentPin.setLength(0);
        updateDots(0);
        progressBar.setProgress(0);
    }

    private void resetFlow() {

        confirmMode = false;
        firstPin = null;

        titleText.setText("Create your PIN");

        resetEntry();
    }
}
