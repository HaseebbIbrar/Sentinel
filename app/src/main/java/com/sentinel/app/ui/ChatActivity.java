package com.sentinel.app.ui;

import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.sentinel.app.R;
import com.sentinel.app.data.ApiCallback;
import com.sentinel.app.data.Models;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Support chat with Sentinel's own assistant. The server's intent model (trained from scratch, no AI API)
 * works out what is being asked and answers from the app's live data where it can.
 */
public class ChatActivity extends BaseActivity {

    private static final class Msg {
        final boolean mine;
        final String text;
        final String meta;
        Msg(boolean mine, String text, String meta) {
            this.mine = mine;
            this.text = text;
            this.meta = meta;
        }
    }

    @Override
    protected boolean showChatButton() { return false; }

    private final List<Msg> messages = new ArrayList<>();
    private MessageAdapter adapter;
    private RecyclerView list;
    private ChipGroup chips;
    private EditText input;
    private View send;
    private boolean waiting;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (isFinishing()) return;
        setContentView(R.layout.activity_chat);
        setupToolbar(findViewById(R.id.toolbar), getString(R.string.chat_title), true);

        list = findViewById(R.id.messages);
        LinearLayoutManager lm = new LinearLayoutManager(this);
        lm.setStackFromEnd(true);
        list.setLayoutManager(lm);
        adapter = new MessageAdapter();
        list.setAdapter(adapter);
        chips = findViewById(R.id.suggestions);
        input = findViewById(R.id.input);
        send = findViewById(R.id.send);

        send.setOnClickListener(v -> sendTyped());
        input.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                sendTyped();
                return true;
            }
            return false;
        });

        String first = firstName(me().fullName);
        add(new Msg(false, "Hi " + first + "! I'm Sentinel's support assistant. Ask me about your reports, cases, "
                + "the risk where you are, or safety tips. You can also tap a suggestion below.", null));
        showSuggestions(defaults(me().role));
        loadModelInfo();
    }

    private void loadModelInfo() {
        TextView info = findViewById(R.id.model_info);
        api().chatInfo().enqueue(new ApiCallback<Models.ChatInfo>(this) {
            @Override public void onSuccess(Models.ChatInfo i) {
                info.setText(String.format(Locale.US,
                        "Own model, trained from scratch · %d topics · %,d example questions · %.0f%% right on questions it never saw",
                        i.intents, i.examples, i.heldOutAccuracy));
            }
            @Override public void onError(int code, String message) { /* keep the default line */ }
        });
    }

    private void sendTyped() {
        String text = input.getText().toString().trim();
        if (text.isEmpty() || waiting) return;
        input.setText("");
        ask(text);
    }

    private void ask(String text) {
        waiting = true;
        send.setEnabled(false);
        add(new Msg(true, text, null));
        Msg typing = new Msg(false, "Thinking…", null);
        add(typing);
        double[] p = session.lastPoint(); // the place last used on the radar / report screens
        api().chat(new Models.ChatRequest(text, p[0], p[1])).enqueue(new ApiCallback<Models.ChatReply>(this) {
            @Override public void onSuccess(Models.ChatReply r) {
                String meta = "unknown".equals(r.intent) ? "not sure what you meant"
                        : Ui.pretty(r.intent).toLowerCase(Locale.US) + " · " + Math.round(r.confidence * 100) + "% sure";
                replace(typing, new Msg(false, r.reply, meta));
                if (r.suggestions != null && !r.suggestions.isEmpty()) showSuggestions(r.suggestions);
            }
            @Override public void onError(int code, String message) {
                replace(typing, new Msg(false, message, null));
            }
            @Override public void onFinally() {
                waiting = false;
                send.setEnabled(true);
            }
        });
    }

    private void add(Msg m) {
        messages.add(m);
        adapter.notifyItemInserted(messages.size() - 1);
        list.scrollToPosition(messages.size() - 1);
    }

    private void replace(Msg old, Msg m) {
        int i = messages.indexOf(old);
        if (i < 0) {
            add(m);
            return;
        }
        messages.set(i, m);
        adapter.notifyItemChanged(i);
        list.scrollToPosition(messages.size() - 1);
    }

    private void showSuggestions(List<String> items) {
        chips.removeAllViews();
        for (String s : items) {
            Chip c = new Chip(this);
            c.setText(s);
            c.setOnClickListener(v -> {
                if (!waiting) ask(s);
            });
            chips.addView(c);
        }
    }

    static List<String> defaults(String role) {
        switch (role) {
            case "OFFICER": return Arrays.asList("My cases", "Where should we patrol now?", "How do I update a case?",
                    "What is the crime-series check?");
            case "SUPERVISOR": return Arrays.asList("Pending reports", "My cases", "Where should we patrol now?",
                    "How do I assign an officer?");
            case "HEAD": return Arrays.asList("Give me the stats", "Pending reports", "How accurate is the model?",
                    "How do I retrain the model?");
            case "ADMIN": return Arrays.asList("How do officers get accounts?", "Give me the stats", "Who can see my data?");
            default: return Arrays.asList("Status of my report", "Is it safe here now?", "Safest time today",
                    "How do I report a crime?", "Safety tips at night");
        }
    }

    static String firstName(String full) {
        if (full == null || full.trim().isEmpty()) return "there";
        String[] parts = full.trim().split("\\s+");
        for (String p : parts) if (!p.endsWith(".")) return p; // skip titles such as "Det."
        return parts[parts.length - 1];
    }

    private class MessageAdapter extends RecyclerView.Adapter<MessageAdapter.Holder> {
        @NonNull @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new Holder(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_chat_message, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull Holder h, int position) {
            Msg m = messages.get(position);
            h.row.setGravity(m.mine ? Gravity.END : Gravity.START);
            h.bubble.setText(m.text);
            h.bubble.setBackgroundResource(m.mine ? R.drawable.bg_bubble_user : R.drawable.bg_bubble_bot);
            h.meta.setText(m.meta == null ? "" : m.meta);
            show(h.meta, m.meta != null);
        }

        @Override
        public int getItemCount() { return messages.size(); }

        class Holder extends RecyclerView.ViewHolder {
            final LinearLayout row;
            final TextView bubble, meta;
            Holder(View v) {
                super(v);
                row = v.findViewById(R.id.row);
                bubble = v.findViewById(R.id.bubble);
                meta = v.findViewById(R.id.meta);
            }
        }
    }
}
