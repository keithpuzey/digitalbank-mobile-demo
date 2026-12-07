package xyz.digitalbank.demo.Services;

import android.content.Context;
import android.util.Log;

import com.google.gson.Gson;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.logging.HttpLoggingInterceptor;
import retrofit2.Callback;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;
import xyz.digitalbank.demo.BuildConfig;
import xyz.digitalbank.demo.Constants.ConstantsManager;
import xyz.digitalbank.demo.data.BankApi;
import xyz.digitalbank.demo.Extras.SessionStore;
import xyz.digitalbank.demo.Model.DepositRequest;

public class RetrofitClient {

    private static final long CONNECT_TIMEOUT_SECONDS = 15;
    private static final long READ_TIMEOUT_SECONDS = 30;
    private static final long WRITE_TIMEOUT_SECONDS = 30;

    private static final Gson GSON = new Gson();

    private static OkHttpClient baseHttpClient;
    private static Retrofit retrofit;
    private static String retrofitBaseUrl;
    private static BankApi bankApi;
    private static Retrofit bankApiRetrofit;

    private RetrofitClient() {
        // Private constructor to prevent instantiation
    }

    /**
     * Shared client with the standard timeouts (and debug-only header logging) but WITHOUT the bank auth
     * interceptor. Safe for third-party hosts such as the ATM mock service; never carries the bank token.
     */
    public static synchronized OkHttpClient getBaseHttpClient() {
        if (baseHttpClient == null) {
            OkHttpClient.Builder builder = new OkHttpClient.Builder()
                    .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                    .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                    .writeTimeout(WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            if (BuildConfig.DEBUG) {
                // Headers only: never log bodies (passwords, tokens, PII).
                HttpLoggingInterceptor logging = new HttpLoggingInterceptor();
                logging.setLevel(HttpLoggingInterceptor.Level.HEADERS);
                logging.redactHeader("Authorization");
                logging.redactHeader("Cookie");
                logging.redactHeader("Set-Cookie");
                builder.addInterceptor(logging);
            }
            baseHttpClient = builder.build();
        }
        return baseHttpClient;
    }

    /** Bank API Retrofit instance; rebuilt automatically when the configured base URL changes. */
    public static synchronized Retrofit getRetrofitInstance(Context context) {
        String BASE_URL = ConstantsManager.getBaseUrl(context);
        if (retrofit == null || !BASE_URL.equals(retrofitBaseUrl)) {
            Log.d("RetrofitClient", "BASE URL before RetroFit is = " + BASE_URL);

            HttpUrl baseUrl = HttpUrl.get(BASE_URL);
            OkHttpClient base = getBaseHttpClient();
            OkHttpClient.Builder bankBuilder = base.newBuilder();
            // Auth runs before logging, so logged requests show the (redacted) Authorization header.
            bankBuilder.interceptors().add(0,
                    new AuthInterceptor(SessionStore.get(context), baseUrl, base, GSON));

            retrofit = new Retrofit.Builder()
                    .baseUrl(baseUrl)
                    .client(bankBuilder.build())
                    .addConverterFactory(GsonConverterFactory.create(GSON))
                    .build();
            retrofitBaseUrl = BASE_URL;
        }
        return retrofit;
    }

    public static ServiceApi getServiceApi(Context context) {
        return getRetrofitInstance(context).create(ServiceApi.class);
    }

    /**
     * Kotlin {@link BankApi} (suspend functions for all v1 features) on the same Retrofit instance, so it shares
     * the OkHttp client, auth/client-id interceptors and Gson. Follows base-URL changes like {@link #getServiceApi}.
     */
    public static synchronized BankApi bankApi(Context context) {
        Retrofit current = getRetrofitInstance(context);
        if (bankApi == null || bankApiRetrofit != current) {
            bankApi = current.create(BankApi.class);
            bankApiRetrofit = current;
        }
        return bankApi;
    }

    /** Deposit (isCredit) or withdrawal on the caller's own account via POST api/v1/account/{id}/transaction. */
    public static void transferFunds(int toAccountId, DepositRequest depositRequest, boolean isCredit, Callback<Void> callback, Context context) {
        String action = isCredit ? "CREDIT" : "DEBIT";
        depositRequest.setTransactionTypeCode(isCredit ? "RFD" : "DBT");

        getServiceApi(context)
                .postTransaction(toAccountId, action, UUID.randomUUID().toString(), depositRequest)
                .enqueue(callback);
    }

}
