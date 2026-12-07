package com.sentinel.app.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.materialswitch.MaterialSwitch;
import com.sentinel.app.R;

import java.util.ArrayList;
import java.util.List;

/** One adapter for every list screen; each screen supplies how to fill a row. */
public class RowAdapter<T> extends RecyclerView.Adapter<RowAdapter.Holder> {
    public interface Binder<T> { void bind(Holder h, T item); }

    public interface Click<T> { void open(T item); }

    private final List<T> items = new ArrayList<>();
    private final Binder<T> binder;
    private final Click<T> click;

    public RowAdapter(Binder<T> binder, Click<T> click) {
        this.binder = binder;
        this.click = click;
    }

    public void submit(List<T> data) {
        items.clear();
        if (data != null) items.addAll(data);
        notifyDataSetChanged();
    }

    @NonNull @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_row, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder h, int position) {
        T item = items.get(position);
        h.pill2.setVisibility(View.GONE);
        h.toggle.setVisibility(View.GONE);
        h.toggle.setOnCheckedChangeListener(null);
        binder.bind(h, item);
        h.itemView.setOnClickListener(click == null ? null : v -> click.open(item));
    }

    @Override
    public int getItemCount() { return items.size(); }

    public static class Holder extends RecyclerView.ViewHolder {
        public final TextView title, pill, subtitle, meta, pill2;
        public final MaterialSwitch toggle;

        Holder(View v) {
            super(v);
            title = v.findViewById(R.id.title);
            pill = v.findViewById(R.id.pill);
            subtitle = v.findViewById(R.id.subtitle);
            meta = v.findViewById(R.id.meta);
            pill2 = v.findViewById(R.id.pill2);
            toggle = v.findViewById(R.id.toggle);
        }
    }
}
