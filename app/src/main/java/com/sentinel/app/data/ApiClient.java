package com.sentinel.app.data;

import android.content.Context;

import com.sentinel.app.BuildConfig;

import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.logging.HttpLoggingInterceptor;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

/** One Retrofit client for the Sentinel backend; adds the login token to every call. */
public final class ApiClient {
    private static ApiService service;

    private ApiClient() {}

    public static synchronized ApiService get(Context context) {
        if (service == null) {
            SessionManager session = new SessionManager(context);
            HttpLoggingInterceptor log = new HttpLoggingInterceptor();
            log.setLevel(BuildConfig.DEBUG ? HttpLoggingInterceptor.Level.BASIC : HttpLoggingInterceptor.Level.NONE);
            OkHttpClient client = new OkHttpClient.Builder()
                    .addInterceptor(chain -> {
                        Request.Builder b = chain.request().newBuilder();
                        String token = session.token();
                        if (token != null) b.header("Authorization", "Bearer " + token);
                        return chain.proceed(b.build());
                    })
                    .addInterceptor(log)
                    .connectTimeout(10, TimeUnit.SECONDS)
                    .readTimeout(180, TimeUnit.SECONDS) // retraining the models can take a while
                    .build();
            service = new Retrofit.Builder()
                    .baseUrl(session.serverUrl())
                    .client(client)
                    .addConverterFactory(GsonConverterFactory.create())
                    .build()
                    .create(ApiService.class);
        }
        return service;
    }

    /** Call after the server address changes. */
    public static synchronized void reset() { service = null; }
}
