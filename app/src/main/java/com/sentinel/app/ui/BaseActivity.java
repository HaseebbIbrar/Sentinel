package com.sentinel.app.ui;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ScrollView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.widget.NestedScrollView;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.sentinel.app.R;
import com.sentinel.app.data.ApiClient;
import com.sentinel.app.data.ApiService;
import com.sentinel.app.data.Models;
import com.sentinel.app.data.SessionManager;

/** Session check, API access and toolbar set-up shared by every signed-in screen. */
public abstract class BaseActivity extends AppCompatActivity {
    /** Android 17 "local network protection": the backend runs on the local network (PC / 10.0.2.2). */
    private static final String LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK";
    private static final int ANDROID_17 = 37;

    protected SessionManager session;
    private ActivityResultLauncher<String> localNetworkRequest;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.attach(this);
        localNetworkRequest = registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
            if (!granted) {
                android.widget.Toast.makeText(this,
                        getString(R.string.need_local_network), android.widget.Toast.LENGTH_LONG).show();
            }
        });
        session = new SessionManager(this);
        if (requiresLogin() && !session.isLoggedIn()) goToLogin();
    }

    @Override
    protected void onResume() {
        super.onResume();
        Ui.attach(this);
        if (requiresLogin() && !session.isLoggedIn() && !isFinishing()) goToLogin();
    }

    protected boolean requiresLogin() { return true; }

    // ------------------------------------------------------------- support chat button

    /** The floating support-chat button, bottom right on every signed-in screen (not on the chat itself). */
    protected boolean showChatButton() { return requiresLogin(); }

    /** Expanded with its label at first (the home screen), then shrinks to just the icon. */
    protected boolean introduceChatButton() { return false; }

    private ExtendedFloatingActionButton chatButton;
    private int bottomInset, rightInset, appliedBottom = -1, appliedRight = -1;

    @Override
    protected void onPostCreate(@Nullable Bundle savedInstanceState) {
        super.onPostCreate(savedInstanceState);
        if (showChatButton() && session != null && session.isLoggedIn() && !isFinishing()) addChatButton();
    }

    private void addChatButton() {
        FrameLayout content = findViewById(android.R.id.content);
        if (content == null) return;
        ExtendedFloatingActionButton b = new ExtendedFloatingActionButton(this);
        b.setText(R.string.chat_fab);
        b.setIconResource(R.drawable.ic_chat);
        b.setContentDescription(getString(R.string.chat_title));
        b.setBackgroundTintList(ColorStateList.valueOf(getColor(R.color.cyan_400)));
        b.setIconTint(ColorStateList.valueOf(getColor(R.color.navy_950)));
        b.setTextColor(getColor(R.color.navy_950));
        b.setOnClickListener(v -> startActivity(new Intent(this, ChatActivity.class)));
        content.addView(b, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.END));
        chatButton = b;
        if (introduceChatButton()) b.postDelayed(() -> { if (!isFinishing()) b.shrink(); }, 4000);
        else b.shrink();

        ViewCompat.setOnApplyWindowInsetsListener(b, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            bottomInset = bars.bottom;
            rightInset = bars.right;
            // out of the way while typing, so it never covers a text box or its send button
            v.setVisibility(insets.isVisible(WindowInsetsCompat.Type.ime()) ? View.GONE : View.VISIBLE);
            placeChatButton();
            return insets;
        });
        // keep it above other bottom-right buttons, which some screens show or hide later
        content.getViewTreeObserver().addOnGlobalLayoutListener(this::placeChatButton);
        padScrollingContent(content);
        ViewCompat.requestApplyInsets(b);
    }

    private void placeChatButton() {
        if (chatButton == null) return;
        int m = Ui.dp(this, 16);
        int raise = 0;
        for (int id : new int[]{R.id.fab, R.id.fab_location}) {
            View other = findViewById(id);
            if (other != null && other.getVisibility() == View.VISIBLE && other.isShown()) {
                raise = Math.max(raise, other.getHeight() + Ui.dp(this, 12));
            }
        }
        int bottom = m + bottomInset + raise;
        int right = m + rightInset;
        if (bottom == appliedBottom && right == appliedRight) return;
        appliedBottom = bottom;
        appliedRight = right;
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) chatButton.getLayoutParams();
        lp.setMargins(m, m, right, bottom);
        chatButton.setLayoutParams(lp);
    }

    /** Extra space at the end of scrolling content, so the button never hides the last item or button. */
    private void padScrollingContent(View v) {
        boolean vertical = v instanceof ScrollView || v instanceof NestedScrollView
                || (v instanceof RecyclerView && ((RecyclerView) v).getLayoutManager() != null
                    && ((RecyclerView) v).getLayoutManager().canScrollVertically());
        if (vertical) {
            int need = Ui.dp(this, 88);
            if (v.getPaddingBottom() < need) {
                v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), need);
                ((ViewGroup) v).setClipToPadding(false);
            }
            return;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) padScrollingContent(g.getChildAt(i));
        }
    }

    /** Asks once for local-network access on Android 17+ when the backend is on the local network. */
    protected void ensureLocalNetworkAccess() {
        if (Build.VERSION.SDK_INT >= ANDROID_17 && session.isLocalServer()
                && checkSelfPermission(LOCAL_NETWORK) != PackageManager.PERMISSION_GRANTED) {
            localNetworkRequest.launch(LOCAL_NETWORK);
        }
    }

    protected ApiService api() { return ApiClient.get(this); }

    protected Models.User me() { return session.user(); }

    protected boolean hasRole(String... roles) {
        String r = session.role();
        for (String x : roles) if (x.equals(r)) return true;
        return false;
    }

    public void goToLogin() {
        Intent i = new Intent(this, LoginActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(i);
        finish();
    }

    protected void setupToolbar(MaterialToolbar toolbar, CharSequence title, boolean back) {
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle(title);
            getSupportActionBar().setDisplayHomeAsUpEnabled(back);
        }
        if (back) toolbar.setNavigationOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());
    }

    protected static void show(View v, boolean visible) {
        v.setVisibility(visible ? View.VISIBLE : View.GONE);
    }
}
