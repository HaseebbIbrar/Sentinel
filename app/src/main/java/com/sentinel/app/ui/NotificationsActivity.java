package com.sentinel.app.ui;

import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import com.sentinel.app.R;
import com.sentinel.app.data.ApiCallback;
import com.sentinel.app.data.Models;

import java.util.List;
import java.util.Locale;

/** The bell: report and case updates, reports waiting, SOS alerts. Tapping one opens what it is about. */
public class NotificationsActivity extends ListActivity<Models.Notification> {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (isFinishing()) return;
        fab.setText(R.string.mark_all_read);
        fab.setIconResource(R.drawable.ic_check);
        fab.setOnClickListener(v -> api().markAllRead().enqueue(new ApiCallback<Models.UnreadCount>(this) {
            @Override public void onSuccess(Models.UnreadCount c) { load(); }
        }));
    }

    @Override protected String title() { return getString(R.string.notifications); }

    @Override protected String emptyText() { return getString(R.string.notifications_empty); }

    @Override
    protected void bind(RowAdapter.Holder h, Models.Notification n) {
        h.title.setText(n.title);
        h.title.setTypeface(null, n.read ? Typeface.NORMAL : Typeface.BOLD);
        Ui.pill(h.pill, typeLabel(n.type), typeColor(n.type));
        h.subtitle.setText(n.body);
        h.subtitle.setMaxLines(4);
        h.meta.setText(Ui.time(n.createdAt));
        if (!n.read) {
            h.pill2.setVisibility(android.view.View.VISIBLE);
            Ui.pill(h.pill2, getString(R.string.notification_new), getColor(R.color.cyan_400));
        }
        h.itemView.setAlpha(n.read ? 0.75f : 1f);
    }

    @Override
    protected void open(Models.Notification n) {
        if (!n.read) {
            n.read = true;
            adapter.notifyDataSetChanged();
            api().markRead(n.id).enqueue(new ApiCallback<Models.Notification>(this) {
                @Override public void onSuccess(Models.Notification body) { }
                @Override public void onError(int code, String message) { }
            });
        }
        if ("SOS".equals(n.type) && n.latitude != null && n.longitude != null) {
            String where = String.format(Locale.US, "%.6f,%.6f", n.latitude, n.longitude);
            Intent map = new Intent(Intent.ACTION_VIEW, Uri.parse("geo:" + where + "?q=" + where + "(SOS)"));
            try {
                startActivity(map);
            } catch (android.content.ActivityNotFoundException e) {
                Toast.makeText(this, getString(R.string.no_maps_app, where), Toast.LENGTH_LONG).show();
            }
        } else if ("REPORT".equals(n.refType) && n.refId != null) {
            ReportDetailActivity.start(this, n.refId);
        } else if ("CASE".equals(n.refType) && n.refId != null) {
            CaseDetailActivity.start(this, n.refId);
        }
    }

    @Override
    protected void load() {
        api().notifications().enqueue(new ApiCallback<List<Models.Notification>>(this) {
            @Override public void onSuccess(List<Models.Notification> body) {
                showItems(body);
                boolean anyUnread = false;
                if (body != null) for (Models.Notification n : body) anyUnread |= !n.read;
                show(fab, anyUnread);
            }
            @Override public void onFinally() { refresh.setRefreshing(false); }
        });
    }

    private String typeLabel(String type) {
        switch (type) {
            case "CASE": return getString(R.string.type_case);
            case "SOS": return getString(R.string.type_sos);
            case "ACCOUNT": return getString(R.string.type_account);
            default: return getString(R.string.type_report);
        }
    }

    private int typeColor(String type) {
        switch (type) {
            case "CASE": return getColor(R.color.risk_moderate);
            case "SOS": return getColor(R.color.rose_500);
            case "ACCOUNT": return getColor(R.color.text_secondary);
            default: return getColor(R.color.cyan_400);
        }
    }
}
