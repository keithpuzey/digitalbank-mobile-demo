package xyz.digitalbank.demo.Activity;

import static androidx.test.espresso.Espresso.onData;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.instanceOf;
import static org.hamcrest.Matchers.is;

import androidx.test.ext.junit.rules.ActivityScenarioRule;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.LargeTest;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import xyz.digitalbank.demo.R;

/**
 * Registration flow (two steps, same as the web app):
 * step 1 = About you (title, name, gender, DOB, SSN, email, password),
 * step 2 = Contact details (address, phone numbers, terms) and Register.
 */
@LargeTest
@RunWith(AndroidJUnit4.class)
public class Registrationtest {

    @Rule
    public ActivityScenarioRule<MainActivity> mActivityScenarioRule =
            new ActivityScenarioRule<>(MainActivity.class);

    @Test
    public void registration() {
        // Login screen -> registration
        onView(allOf(withId(R.id.registerTV), isDisplayed())).perform(click());

        // ---- Step 1: About you ----
        onView(withId(R.id.titleSpinner)).perform(scrollTo(), click());
        onData(allOf(is(instanceOf(String.class)), is("Mr."))).perform(click());

        type(R.id.FnameInput, "Demo");
        type(R.id.LnameInput, "User");
        onView(withId(R.id.maleButton)).perform(scrollTo(), click());
        type(R.id.dobInput, "01/01/1990");          // auto-formatted as MM/DD/YYYY
        type(R.id.ssnInput, "545436456");          // auto-formatted as 123-45-6789
        type(R.id.emailInput, "john.smith@user.com");
        type(R.id.passwordInput, "Passw0rd01");
        type(R.id.confirmPasswordInput, "Passw0rd01");
        onView(withId(R.id.nextBtn)).perform(scrollTo(), click());

        // ---- Step 2: Contact details ----
        type(R.id.addressInput, "123 Main Street");
        type(R.id.localityInput, "New York");
        type(R.id.regionInput, "NY");
        type(R.id.zipCodeInput, "54326");
        type(R.id.countryInput, "US");
        type(R.id.homephoneInput, "7654321234");
        type(R.id.mobilephoneInput, "6598655465");
        type(R.id.workphoneInput, "8763454354");
        onView(withId(R.id.agreeCheckBox)).perform(scrollTo(), click());
        // Go back without submitting (does not create an account)
        onView(withId(R.id.startOverBtn)).perform(scrollTo(), click());
    }

    private static void type(int viewId, String value) {
        onView(withId(viewId)).perform(scrollTo(), replaceText(value), closeSoftKeyboard());
    }
}
