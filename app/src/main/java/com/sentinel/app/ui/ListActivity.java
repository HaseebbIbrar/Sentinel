package com.sentinel.app.ui;

import android.os.Bundle;
import android.widget.TextView;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.sentinel.app.R;

import java.util.List;

/** Base for the list screens: toolbar, pull-to-refresh, empty message, optional button. */
public abstract class ListActivity<T> extends BaseActivity {
    protected RowAdapter<T> adapter;
    protected SwipeRefreshLayout refresh;
    protected TextView empty;
    protected ExtendedFloatingActionButton fab;

    protected abstract String title();

    protected abstract String emptyText();

    protected abstract void bind(RowAdapter.Holder h, T item);

    protected abstract void open(T item);

    /** Load data and call {@link #showItems} (and stop the refresh indicator). */
    protected abstract void load();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (isFinishing()) return;
        setContentView(R.layout.activity_list);
        setupToolbar(findViewById(R.id.toolbar), title(), true);
        refresh = findViewById(R.id.refresh);
        empty = findViewById(R.id.empty);
        fab = findViewById(R.id.fab);
        RecyclerView list = findViewById(R.id.list);
        list.setLayoutManager(new LinearLayoutManager(this));
        adapter = new RowAdapter<>(this::bind, this::open);
        list.setAdapter(adapter);
        refresh.setOnRefreshListener(this::load);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!isFinishing() && adapter != null) {
            refresh.setRefreshing(true);
            load();
        }
    }

    protected void showItems(List<T> items) {
        adapter.submit(items);
        empty.setText(emptyText());
        show(empty, items == null || items.isEmpty());
    }
}
