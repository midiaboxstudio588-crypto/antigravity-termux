package com.termux.antigravity;

import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

public final class FileEditorActivity extends AppCompatActivity {

    public static final String EXTRA_PATH = "path";

    private File targetFile;
    private EditText editor;
    private TextView metaView;
    private boolean dirty = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(UiKit.BG_DARK);
        getWindow().setNavigationBarColor(UiKit.SURFACE);

        String path = getIntent().getStringExtra(EXTRA_PATH);
        try {
            targetFile = StorageGuard.requireAllowed(path);
        } catch (SecurityException se) {
            Toast.makeText(this, se.getMessage(), Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(UiKit.BG_DARK);
        root.setFitsSystemWindows(true);

        // Top bar
        LinearLayout top = UiKit.row(this);
        top.setBackgroundColor(UiKit.SURFACE);
        top.setPadding(UiKit.dp(this, 10), UiKit.dp(this, 10), UiKit.dp(this, 10), UiKit.dp(this, 10));

        Button backBtn = UiKit.secondaryButton(this, "←");
        backBtn.setOnClickListener(v -> finish());
        top.addView(backBtn, UiKit.lp(UiKit.dp(this, 44), UiKit.dp(this, 38), 0, 0, UiKit.dp(this, 8), 0));

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.addView(UiKit.label(this, targetFile.getName(), 15, UiKit.TEXT_PRIMARY, true));
        metaView = UiKit.label(this, targetFile.getAbsolutePath(), 10.5f, UiKit.TEXT_MUTED, false);
        metaView.setSingleLine(true);
        titleCol.addView(metaView);
        top.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button saveBtn = UiKit.primaryButton(this, "Salvar");
        saveBtn.setOnClickListener(v -> saveFile());
        top.addView(saveBtn, UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, UiKit.dp(this, 38), UiKit.dp(this, 8), 0, 0, 0));

        root.addView(top);
        root.addView(UiKit.divider(this));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        editor = new EditText(this);
        editor.setTypeface(Typeface.MONOSPACE);
        editor.setTextSize(13f);
        editor.setTextColor(UiKit.TEXT_PRIMARY);
        editor.setHintTextColor(UiKit.TEXT_MUTED);
        editor.setHint("// Arquivo vazio");
        editor.setBackgroundColor(UiKit.BG_DARK);
        editor.setPadding(UiKit.dp(this, 14), UiKit.dp(this, 14), UiKit.dp(this, 14), UiKit.dp(this, 14));
        editor.setGravity(android.view.Gravity.TOP | android.view.Gravity.START);
        editor.setHorizontallyScrolling(false);
        scroll.addView(editor);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        root.addView(UiKit.divider(this));
        LinearLayout bottom = UiKit.row(this);
        bottom.setBackgroundColor(UiKit.SURFACE);
        bottom.setPadding(UiKit.dp(this, 12), UiKit.dp(this, 8), UiKit.dp(this, 12), UiKit.dp(this, 8));

        Button askAgentBtn = UiKit.secondaryButton(this, "Enviar para o Agente");
        askAgentBtn.setOnClickListener(v -> {
            Intent i = new Intent(this, AntigravityActivity.class);
            i.putExtra(AntigravityActivity.EXTRA_PROMPT,
                    "Analise o arquivo `" + targetFile.getAbsolutePath() + "` e me ajude com ele.");
            i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(i);
            finish();
        });
        bottom.addView(askAgentBtn, new LinearLayout.LayoutParams(0, UiKit.dp(this, 40), 1f));

        Button reloadBtn = UiKit.secondaryButton(this, "Recarregar");
        reloadBtn.setOnClickListener(v -> loadFile());
        bottom.addView(reloadBtn, UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, UiKit.dp(this, 40), UiKit.dp(this, 8), 0, 0, 0));

        root.addView(bottom);
        setContentView(root);

        loadFile();
        editor.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                dirty = true;
                metaView.setText("● Modificado · " + s.length() + " chars");
            }
        });
    }

    private void loadFile() {
        if (!targetFile.exists()) {
            editor.setText("");
            dirty = false;
            return;
        }
        try {
            if (targetFile.length() > 2 * 1024 * 1024) {
                Toast.makeText(this, "Arquivo maior que 2MB — abertura limitada.", Toast.LENGTH_LONG).show();
                finish();
                return;
            }
            StringBuilder sb = new StringBuilder();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(targetFile), StandardCharsets.UTF_8))) {
                char[] buf = new char[4096];
                int r;
                while ((r = br.read(buf)) != -1) sb.append(buf, 0, r);
            }
            editor.setText(sb.toString());
            dirty = false;
            metaView.setText(targetFile.getAbsolutePath() + " (" + AgentTools.formatSize(targetFile.length()) + ")");
        } catch (Exception e) {
            Toast.makeText(this, "Erro ao abrir: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void saveFile() {
        try {
            StorageGuard.requireAllowed(targetFile.getAbsolutePath());
            String content = editor.getText().toString();
            try (FileOutputStream fos = new FileOutputStream(targetFile)) {
                fos.write(content.getBytes(StandardCharsets.UTF_8));
            }
            dirty = false;
            metaView.setText("✓ Salvo · " + AgentTools.formatSize(targetFile.length()));
            Toast.makeText(this, "Arquivo salvo!", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "Erro ao salvar: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }
}
