package com.sentinel.app.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.sentinel.app.R;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Formatting and colour helpers used across screens. */
public final class Ui {
    private Ui() {}

    public static final String[] DAYS = {"Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"};
    private static final DateTimeFormatter SHOW = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.US);

    public static int levelColor(Context c, String level) {
        if (level == null) return ContextCompat.getColor(c, R.color.risk_unknown);
        switch (level) {
            case "HIGH": return ContextCompat.getColor(c, R.color.risk_high);
            case "ELEVATED": return ContextCompat.getColor(c, R.color.risk_elevated);
            case "MODERATE": return ContextCompat.getColor(c, R.color.risk_moderate);
            case "LOW": return ContextCompat.getColor(c, R.color.risk_low);
            default: return ContextCompat.getColor(c, R.color.risk_unknown);
        }
    }

    public static int priorityColor(Context c, String p) {
        if (p == null) return ContextCompat.getColor(c, R.color.risk_unknown);
        switch (p) {
            case "CRITICAL": return ContextCompat.getColor(c, R.color.prio_critical);
            case "HIGH": return ContextCompat.getColor(c, R.color.prio_high);
            case "MEDIUM": return ContextCompat.getColor(c, R.color.prio_medium);
            default: return ContextCompat.getColor(c, R.color.prio_low);
        }
    }

    public static int statusColor(Context c, String s) {
        if (s == null) return ContextCompat.getColor(c, R.color.risk_unknown);
        switch (s) {
            case "SUBMITTED": case "OPEN": return ContextCompat.getColor(c, R.color.risk_moderate);
            case "ASSIGNED": case "IN_PROGRESS": return ContextCompat.getColor(c, R.color.cyan_400);
            case "VERIFIED": case "CLOSED_SOLVED": return ContextCompat.getColor(c, R.color.risk_low);
            case "REJECTED": case "CLOSED_UNSOLVED": return ContextCompat.getColor(c, R.color.risk_high);
            default: return ContextCompat.getColor(c, R.color.risk_unknown);
        }
    }

    /** "CLOSED_SOLVED" → "Closed solved", "MOTOR VEHICLE THEFT" → "Motor vehicle theft". */
    public static String pretty(String s) {
        if (s == null || s.isEmpty()) return "";
        String t = s.replace('_', ' ').toLowerCase(Locale.ROOT);
        return Character.toUpperCase(t.charAt(0)) + t.substring(1);
    }

    public static String time(String iso) {
        if (iso == null) return "";
        try {
            return LocalDateTime.parse(iso).format(SHOW);
        } catch (Exception e) {
            return iso.replace('T', ' ');
        }
    }

    public static String hour(int h) { return String.format(Locale.US, "%02d:00", h); }

    public static String ordinal(double pct) {
        long n = Math.round(pct);
        String suf = (n % 100 >= 11 && n % 100 <= 13) ? "th" : n % 10 == 1 ? "st" : n % 10 == 2 ? "nd" : n % 10 == 3 ? "rd" : "th";
        return n + suf;
    }

    /** Applies the pill background tinted with the given colour; text stays dark for contrast. */
    public static void pill(TextView v, String text, int color) {
        v.setText(text);
        v.setBackgroundResource(R.drawable.bg_pill);
        v.setBackgroundTintList(ColorStateList.valueOf(color));
        v.setTextColor(0xFF061019);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        v.setGravity(Gravity.CENTER);
        int ph = dp(v.getContext(), 10), pv = dp(v.getContext(), 3);
        v.setPadding(ph, pv, ph, pv);
    }

    public static int dp(Context c, float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics());
    }
}
