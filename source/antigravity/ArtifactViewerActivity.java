package com.termux.antigravity;

import android.annotation.SuppressLint;
import android.os.Bundle;
import android.view.ViewGroup;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import io.noties.markwon.Markwon;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

public final class ArtifactViewerActivity extends AppCompatActivity {

    public static final String EXTRA_PATH = "artifact_path";

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(UiKit.BG_DARK);
        getWindow().setNavigationBarColor(UiKit.SURFACE);

        String path = getIntent().getStringExtra(EXTRA_PATH);
        File file;
        try {
            file = StorageGuard.requireAllowed(path);
        } catch (SecurityException se) {
            Toast.makeText(this, se.getMessage(), Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(UiKit.BG_DARK);
        root.setFitsSystemWindows(true);

        LinearLayout top = UiKit.row(this);
        top.setBackgroundColor(UiKit.SURFACE);
        top.setPadding(UiKit.dp(this, 10), UiKit.dp(this, 10), UiKit.dp(this, 10), UiKit.dp(this, 10));
        Button back = UiKit.secondaryButton(this, "←");
        back.setOnClickListener(v -> finish());
        top.addView(back, UiKit.lp(UiKit.dp(this, 44), UiKit.dp(this, 38), 0, 0, UiKit.dp(this, 10), 0));
        top.addView(UiKit.label(this, file.getName(), 15.5f, UiKit.TEXT_PRIMARY, true));
        root.addView(top);
        root.addView(UiKit.divider(this));

        String content = "";
        try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line).append('\n');
            content = sb.toString();
        } catch (Exception e) {
            Toast.makeText(this, "Erro ao ler artefato: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }

        String lower = file.getName().toLowerCase(Locale.ROOT);
        if (lower.endsWith(".html") || lower.endsWith(".htm")) {
            WebView wv = new WebView(this);
            WebSettings ws = wv.getSettings();
            ws.setJavaScriptEnabled(true);
            ws.setDomStorageEnabled(true);
            ws.setAllowFileAccess(false);
            wv.loadDataWithBaseURL("about:blank", content, "text/html", "UTF-8", null);
            root.addView(wv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        } else {
            ScrollView scroll = new ScrollView(this);
            TextView tv = UiKit.label(this, "", 14f, UiKit.TEXT_PRIMARY, false);
            int p = UiKit.dp(this, 16);
            tv.setPadding(p, p, p, p);
            tv.setTextIsSelectable(true);
            Markwon.create(this).setMarkdown(tv, content);
            scroll.addView(tv);
            root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        }

        setContentView(root);
    }
}
