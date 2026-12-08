package com.sentinel.app.data;

import com.sentinel.app.data.Models.*;

import java.util.List;

import retrofit2.Call;
import okhttp3.MultipartBody;
import okhttp3.ResponseBody;
import retrofit2.http.Body;
import retrofit2.http.Multipart;
import retrofit2.http.Part;
import retrofit2.http.GET;
import retrofit2.http.POST;
import retrofit2.http.Path;
import retrofit2.http.Query;

/** The Sentinel backend REST API. All model training and inference happens on the backend. */
public interface ApiService {

    @POST("api/auth/login")
    Call<AuthResponse> login(@Body LoginRequest body);

    @POST("api/auth/register")
    Call<AuthResponse> register(@Body RegisterRequest body);

    @GET("api/auth/me")
    Call<User> me();

    @GET("api/stations")
    Call<List<Station>> stations();

    // ---- reports
    @GET("api/categories")
    Call<List<String>> categories();

    @POST("api/reports")
    Call<Report> createReport(@Body CreateReport body);

    @GET("api/reports/mine")
    Call<List<Report>> myReports();

    @GET("api/reports/queue")
    Call<List<Report>> reviewQueue();

    @GET("api/reports/{id}")
    Call<Report> report(@Path("id") long id);

    @POST("api/reports/{id}/verify")
    Call<Report> verify(@Path("id") long id, @Body Review body);

    @POST("api/reports/{id}/reject")
    Call<Report> reject(@Path("id") long id, @Body Review body);

    // ---- cases
    @GET("api/cases")
    Call<List<Case>> cases(@Query("status") String status);

    @GET("api/cases/{id}")
    Call<Case> caseById(@Path("id") long id);

    @POST("api/cases/{id}/assign")
    Call<Case> assign(@Path("id") long id, @Body Assign body);

    @POST("api/cases/{id}/status")
    Call<Case> setStatus(@Path("id") long id, @Body StatusChange body);

    @GET("api/cases/{id}/notes")
    Call<List<Note>> notes(@Path("id") long id);

    @POST("api/cases/{id}/notes")
    Call<Note> addNote(@Path("id") long id, @Body NoteRequest body);

    @GET("api/cases/{id}/similar")
    Call<SimilarResult> similar(@Path("id") long id);

    @GET("api/officers")
    Call<List<User>> officers(@Query("stationId") Long stationId);

    // ---- models
    @GET("api/hotspots")
    Call<HotspotMap> hotspots();

    @GET("api/risk")
    Call<RiskNow> risk(@Query("lat") double lat, @Query("lon") double lon);

    @GET("api/patrol-plan")
    Call<PatrolPlan> patrolPlan(@Query("stationId") Long stationId, @Query("day") Integer day,
                                @Query("startHour") Integer startHour, @Query("hours") Integer hours,
                                @Query("stops") Integer stops);

    @GET("api/analytics/overview")
    Call<Overview> overview();

    @POST("api/model/train")
    Call<ModelSummary> train();

    @GET("api/model/runs")
    Call<List<ModelSummary>> modelRuns();

    // ---- admin
    @GET("api/admin/users")
    Call<List<User>> users();

    @POST("api/admin/users")
    Call<User> createUser(@Body CreateUser body);

    @POST("api/admin/users/{id}/active")
    Call<User> setActive(@Path("id") long id, @Body Active body);

    // ---------------------------------------------------------------- support chat
    @POST("api/chat")
    Call<ChatReply> chat(@Body ChatRequest body);

    @GET("api/chat/info")
    Call<ChatInfo> chatInfo();

    // ------------------------------------------------------- notifications
    @GET("api/notifications")
    Call<List<Notification>> notifications();

    @GET("api/notifications/unread-count")
    Call<UnreadCount> unreadCount();

    @POST("api/notifications/{id}/read")
    Call<Notification> markRead(@Path("id") long id);

    @POST("api/notifications/read-all")
    Call<UnreadCount> markAllRead();

    // -------------------------------------------------------------- photos
    @Multipart
    @POST("api/reports/{id}/photos")
    Call<Photo> addReportPhoto(@Path("id") long id, @Part MultipartBody.Part file);

    @Multipart
    @POST("api/cases/{id}/photos")
    Call<Photo> addCasePhoto(@Path("id") long id, @Part MultipartBody.Part file);

    @GET("api/reports/{id}/photos")
    Call<List<Photo>> reportPhotos(@Path("id") long id);

    @GET("api/cases/{id}/photos")
    Call<List<Photo>> casePhotos(@Path("id") long id);

    @GET("api/photos/{id}")
    Call<ResponseBody> photo(@Path("id") long id);

    // ----------------------------------------------------------------- SOS
    @POST("api/sos")
    Call<SosResponse> sos(@Body SosRequest body);

    // ----------------------------------------------------------- passwords
    @POST("api/auth/password")
    Call<User> changePassword(@Body ChangePassword body);

    @POST("api/admin/users/{id}/password")
    Call<User> resetPassword(@Path("id") long id, @Body ResetPassword body);
}
