package com.sentinel.app.data;

import android.app.Activity;
import android.widget.Toast;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sentinel.app.R;
import com.sentinel.app.ui.BaseActivity;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Retrofit callback bound to a screen: ignores late results after the screen closed, sends the
 * user to sign-in on 401, and shows the backend's {"message": ...} on errors.
 */
public abstract class ApiCallback<T> implements Callback<T> {
    protected final Activity activity;

    protected ApiCallback(Activity activity) { this.activity = activity; }

    public abstract void onSuccess(T body);

    /** code = -1 when the server could not be reached. */
    public void onError(int code, String message) {
        Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
    }

    public void onFinally() {}

    @Override
    public void onResponse(Call<T> call, Response<T> response) {
        if (gone()) return;
        try {
            if (response.isSuccessful()) {
                onSuccess(response.body());
            } else if (response.code() == 401 && !call.request().url().encodedPath().contains("/auth/")) {
                new SessionManager(activity).clear();
                Toast.makeText(activity, R.string.session_expired, Toast.LENGTH_LONG).show();
                if (activity instanceof BaseActivity) ((BaseActivity) activity).goToLogin();
            } else {
                onError(response.code(), message(response));
            }
        } finally {
            onFinally();
        }
    }

    @Override
    public void onFailure(Call<T> call, Throwable t) {
        if (gone()) return;
        onError(-1, activity.getString(R.string.server_unreachable));
        onFinally();
    }

    private boolean gone() { return activity.isFinishing() || activity.isDestroyed(); }

    private static String message(Response<?> r) {
        try {
            if (r.errorBody() != null) {
                JsonObject o = JsonParser.parseString(r.errorBody().string()).getAsJsonObject();
                if (o.has("message") && !o.get("message").isJsonNull()) return o.get("message").getAsString();
            }
        } catch (Exception ignored) {
            // fall through
        }
        return "Request failed (HTTP " + r.code() + ")";
    }
}
