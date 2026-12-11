package xyz.digitalbank.demo.Extras;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import xyz.digitalbank.demo.R;

// Shared Preference METHODS

public class AppPreference {
    private SharedPreferences sharedPreferences;
    private SharedPreferences.Editor editor;
    private Context context;

    // Legacy plaintext token key; only used to purge tokens written by older app versions.
    private static final String LEGACY_KEY_AUTH_TOKEN = "auth_Token";

    private final SessionStore sessionStore;

    public AppPreference(Context context){
        // Application context: avoids leaking an Activity through the static MainActivity.appPreference.
        this.context = context.getApplicationContext();
        sharedPreferences = context.getSharedPreferences(String.valueOf(R.string.s_pref_file), Context.MODE_PRIVATE);
        editor = sharedPreferences.edit();
        sessionStore = SessionStore.get(context);
        if (sharedPreferences.contains(LEGACY_KEY_AUTH_TOKEN)
                || sharedPreferences.contains(String.valueOf(R.string.s_pref_loggedin_user_id))) {
            editor.remove(LEGACY_KEY_AUTH_TOKEN)
                    .remove(String.valueOf(R.string.s_pref_loggedin_user_id))
                    .apply();
        }
    }


    //Setting login status
    public void setLoginStatus(boolean status){
        // Using a default value of false if the status is not provided
        boolean defaultStatus = true;
        editor.putBoolean(String.valueOf(R.string.s_pref_login_status), status);
        editor.commit();
    }
    public boolean getLoginStatus(){
        return sharedPreferences.getBoolean(String.valueOf(R.string.s_pref_login_status), true);
    }

    // For Name
    public void setDisplayName(String name){
        editor.putString(String.valueOf(R.string.s_pref_name), name);
        editor.commit();
    }
    public String getDisplayName(){
        return sharedPreferences.getString(String.valueOf(R.string.s_pref_name), "Name");
    }

    //For email
    public void setDisplayEmail(String email){
        editor.putString(String.valueOf(R.string.s_pref_email), email);
        editor.commit();
    }
    public String getDisplayEmail(){
        return sharedPreferences.getString(String.valueOf(R.string.s_pref_email), "email");
    }

    // For logged-in user ID (kept in the encrypted session store)
    public void setLoggedinuserId(int userId) {
        sessionStore.saveUserId(userId);
    }

    public int getLoggedinuserId() {
        // -1 is a default value in case the key is not found
        return sessionStore.getUserId();
    }

    //For email
    public void setCreDate(String date){
        editor.putString(String.valueOf(R.string.s_pref_date), date);
        editor.commit();
    }
     public String getCreDate(){
        return sharedPreferences.getString(String.valueOf(R.string.s_pref_date), "date");
    }
    /** Raw bank API token from the encrypted session store ("" when logged out). */
    public String getauthToken() {
        String token = sessionStore.getToken();
        return token != null ? token : "";
    }

    /** Clears the encrypted API session (token, expiry, username, user id). */
    public void clearSession() {
        sessionStore.clear();
    }

    // For TOAST Message for response
    public void showToast(String message){
        if (message == null) {
            return;
        }
        // Toasts must be shown from a Looper thread; hop to main if called from a worker.
        new Handler(Looper.getMainLooper()).post(
                () -> Toast.makeText(context, message, Toast.LENGTH_LONG).show());
    }

}