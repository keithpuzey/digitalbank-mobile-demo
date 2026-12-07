package xyz.digitalbank.demo.Services;

import java.util.List;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.Header;
import retrofit2.http.POST;
import retrofit2.http.PUT;
import retrofit2.http.Path;
import retrofit2.http.Query;
import xyz.digitalbank.demo.Model.AuthRequest;
import xyz.digitalbank.demo.Model.AuthResponse;
import xyz.digitalbank.demo.Model.CurrencyInfo;
import xyz.digitalbank.demo.Model.CurrencyPreference;
import xyz.digitalbank.demo.Model.DepositRequest;
import xyz.digitalbank.demo.Model.MeSummaryResponse;
import xyz.digitalbank.demo.Model.RegisterResponse;
import xyz.digitalbank.demo.Model.TransactionResponse;
import xyz.digitalbank.demo.Model.TransferRequest;
import xyz.digitalbank.demo.Model.UserAccountResponse;
import xyz.digitalbank.demo.Model.UserProfileResponse;
import xyz.digitalbank.demo.Model.UserRequest;
import xyz.digitalbank.demo.Model.UserResponse;

/**
 * Bank mobile API (v1). The Authorization header is added by {@link AuthInterceptor}; callers never pass tokens.
 */
public interface ServiceApi {

    // ---- Session ----

    /** Public. Bad credentials → 400 {"message": ...}. */
    @POST("api/v1/auth")
    Call<AuthResponse> login(@Body AuthRequest request);

    @POST("api/v1/auth/refresh")
    Call<AuthResponse> refreshToken();

    /** Public self-registration → 201 {id, username}; 406 if email/SSN already registered. */
    @POST("api/v1/register")
    Call<RegisterResponse> register(@Body UserRequest request);

    @GET("api/v1/user")
    Call<UserResponse> getCurrentUser();

    @GET("api/v1/user/profile")
    Call<UserProfileResponse> getMyProfile();

    /** Rebuilds the demo data set for the current user. 204. */
    @POST("api/v1/user/data/create")
    Call<Void> createMyData();

    /**
     * Same as {@link #createMyData()} but for a user that is not the stored session (e.g. right after
     * registration). {@code authorization} is the full header value: "Bearer &lt;token&gt;".
     */
    @POST("api/v1/user/data/create")
    Call<Void> createMyData(@Header("Authorization") String authorization);

    /** Deletes the current user's accounts and feature data. 204. */
    @POST("api/v1/user/data/delete")
    Call<Void> deleteMyData();

    @GET("api/v1/me/summary")
    Call<MeSummaryResponse> getMySummary();

    // ---- Accounts ----

    @GET("api/v1/user/account")
    Call<List<UserAccountResponse>> getMyAccounts();

    @GET("api/v1/user/account/checking")
    Call<List<UserAccountResponse>> getMyCheckingAccounts();

    @GET("api/v1/user/account/savings")
    Call<List<UserAccountResponse>> getMySavingsAccounts();

    /** Newest first. Pass null page/size for the full list; size must be 1-200. */
    @GET("api/v1/account/{accountId}/transaction")
    Call<List<TransactionResponse>> getAccountTransactions(
            @Path("accountId") int accountId,
            @Query("page") Integer page,
            @Query("size") Integer size
    );

    /** Deposit (action=CREDIT) or withdrawal (action=DEBIT). */
    @POST("api/v1/account/{accountId}/transaction")
    Call<Void> postTransaction(
            @Path("accountId") int accountId,
            @Query("action") String action,
            @Header("Idempotency-Key") String idempotencyKey,
            @Body DepositRequest depositRequest
    );

    /** Transfer between two of the caller's own accounts. */
    @POST("api/v1/account/{accountId}/transfer")
    Call<Void> transfer(
            @Path("accountId") int fromAccountId,
            @Header("Idempotency-Key") String idempotencyKey,
            @Body TransferRequest request
    );

    // ---- Currency ----

    @GET("api/v1/currencies")
    Call<List<CurrencyInfo>> getCurrencies();

    @GET("api/v1/user/currency")
    Call<CurrencyPreference> getMyCurrency();

    @PUT("api/v1/user/currency")
    Call<CurrencyPreference> setMyCurrency(@Body CurrencyPreference preference);
}
