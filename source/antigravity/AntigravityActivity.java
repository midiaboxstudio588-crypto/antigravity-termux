package com.termux.antigravity;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.termux.app.TermuxActivity;
import com.termux.app.activities.SettingsActivity;
import com.termux.shared.termux.TermuxConstants;

import io.noties.markwon.Markwon;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Main Antigravity Android IDE & AI Agent Activity built on top of Termux.
 */
public final class AntigravityActivity extends AppCompatActivity {

    public static final String EXTRA_PROMPT = "antigravity_prompt";

    private static final int TAB_CHAT = 0;
    private static final int TAB_FILES = 1;
    private static final int TAB_TERM = 2;
    private static final int TAB_TOOLS = 3;
    private static final int TAB_SETTINGS = 4;

    private ApiConfig apiConfig;
    private ChatModels.Store chatStore;
    private AgentEngine agentEngine;
    private Markwon markwon;

    private ChatModels.Conversation currentChat;
    private File currentDir;
    private int activeTab = TAB_CHAT;

    private LinearLayout contentContainer;
    private LinearLayout[] tabButtons = new LinearLayout[5];
    private TextView[] tabLabels = new TextView[5];
    private TextView[] tabIcons = new TextView[5];

    // Chat views
    private LinearLayout chatMessagesBox;
    private ScrollView chatScroll;
    private LinearLayout planCard;
    private TextView chatStatusText;
    private TextView providerPill;
    private EditText chatInput;
    private Button sendBtn;

    // Terminal quick console views
    private TextView termOutputView;
    private EditText termInput;

    // Tools live badges
    private TextView overlayBadge;
    private Button overlayToggleBtn;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(UiKit.BG_DARK);
        getWindow().setNavigationBarColor(UiKit.SURFACE);

        apiConfig = new ApiConfig(this);
        chatStore = new ChatModels.Store(this);
        agentEngine = new AgentEngine(this, apiConfig);
        markwon = Markwon.create(this);

        List<ChatModels.Conversation> all = chatStore.listAll();
        currentChat = all.isEmpty() ? new ChatModels.Conversation("Nova conversa") : all.get(0);
        currentDir = new File(apiConfig.getWorkspaceDir());
        if (!currentDir.exists() || StorageGuard.isFileBlocked(currentDir)) {
            currentDir = StorageGuard.getPrimaryStorageRoot();
        }

        buildShell();
        switchTab(TAB_CHAT);
        handleIncomingPrompt(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIncomingPrompt(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (activeTab == TAB_TOOLS) {
            renderToolsTab();
        } else if (activeTab == TAB_CHAT && providerPill != null) {
            updateProviderPill();
        }
    }

    private void handleIncomingPrompt(Intent intent) {
        if (intent == null) return;
        String prompt = intent.getStringExtra(EXTRA_PROMPT);
        if (prompt != null && !prompt.trim().isEmpty()) {
            intent.removeExtra(EXTRA_PROMPT);
            switchTab(TAB_CHAT);
            if (chatInput != null) chatInput.setText(prompt);
        }
    }

    private void buildShell() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(UiKit.BG_DARK);
        root.setFitsSystemWindows(true);

        contentContainer = new LinearLayout(this);
        contentContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(contentContainer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        root.addView(UiKit.divider(this));
        root.addView(buildBottomNav());
        setContentView(root);
    }

    private View buildBottomNav() {
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setBackgroundColor(UiKit.SURFACE);
        nav.setPadding(UiKit.dp(this, 4), UiKit.dp(this, 6), UiKit.dp(this, 4), UiKit.dp(this, 6));

        String[] icons = {"✦", "📁", ">_", "🧰", "⚙"};
        String[] names = {"Agente", "Arquivos", "Terminal", "Ferramentas", "Config"};

        for (int i = 0; i < 5; i++) {
            final int idx = i;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setPadding(UiKit.dp(this, 4), UiKit.dp(this, 6), UiKit.dp(this, 4), UiKit.dp(this, 6));

            TextView icon = UiKit.label(this, icons[i], 15, UiKit.TEXT_MUTED, true);
            icon.setGravity(Gravity.CENTER);
            if (i == 2) icon.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);

            TextView lbl = UiKit.label(this, names[i], 10.5f, UiKit.TEXT_MUTED, true);
            lbl.setGravity(Gravity.CENTER);
            lbl.setSingleLine(true);

            item.addView(icon);
            item.addView(lbl);
            item.setOnClickListener(v -> switchTab(idx));

            tabButtons[i] = item;
            tabIcons[i] = icon;
            tabLabels[i] = lbl;
            nav.addView(item, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        return nav;
    }

    private void switchTab(int tab) {
        activeTab = tab;
        for (int i = 0; i < 5; i++) {
            boolean sel = (i == tab);
            tabIcons[i].setTextColor(sel ? UiKit.ACCENT_CYAN : UiKit.TEXT_MUTED);
            tabLabels[i].setTextColor(sel ? UiKit.ACCENT_CYAN : UiKit.TEXT_MUTED);
            tabButtons[i].setBackground(sel
                    ? UiKit.roundRect(Color.parseColor("#132638"), Color.TRANSPARENT, 0, UiKit.dp(this, 10))
                    : null);
        }
        contentContainer.removeAllViews();
        switch (tab) {
            case TAB_CHAT:
                renderChatTab();
                break;
            case TAB_FILES:
                renderFilesTab();
                break;
            case TAB_TERM:
                renderTermTab();
                break;
            case TAB_TOOLS:
                renderToolsTab();
                break;
            case TAB_SETTINGS:
                renderSettingsTab();
                break;
        }
    }

    // ==================== TAB 1: AI AGENT CHAT ====================

    private void renderChatTab() {
        // Header
        LinearLayout top = UiKit.row(this);
        top.setBackgroundColor(UiKit.SURFACE);
        top.setPadding(UiKit.dp(this, 14), UiKit.dp(this, 10), UiKit.dp(this, 10), UiKit.dp(this, 10));

        TextView logo = UiKit.label(this, "Λ", 20, UiKit.ACCENT_CYAN, true);
        top.addView(logo, UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                0, 0, UiKit.dp(this, 8), 0));

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.addView(UiKit.label(this, "Antigravity", 16.5f, UiKit.TEXT_PRIMARY, true));
        providerPill = UiKit.label(this, "", 10.5f, UiKit.ACCENT_CYAN, false);
        providerPill.setSingleLine(true);
        updateProviderPill();
        titleCol.addView(providerPill);
        titleCol.setOnClickListener(v -> showQuickProviderPicker());
        top.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button histBtn = UiKit.secondaryButton(this, "Chats");
        histBtn.setTextSize(11.5f);
        histBtn.setOnClickListener(v -> showHistoryDialog());
        top.addView(histBtn, UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, UiKit.dp(this, 34), 4, 0, 4, 0));

        Button newBtn = UiKit.secondaryButton(this, "+");
        newBtn.setTextSize(15f);
        newBtn.setOnClickListener(v -> {
            if (agentEngine.isRunning()) agentEngine.cancel();
            currentChat = new ChatModels.Conversation("Nova conversa");
            refreshChatMessages();
        });
        top.addView(newBtn, UiKit.lp(UiKit.dp(this, 38), UiKit.dp(this, 34), 0, 0, 4, 0));

        Button floatBtn = UiKit.secondaryButton(this, "◱");
        floatBtn.setTextSize(14f);
        floatBtn.setOnClickListener(v -> toggleOverlayFromUi());
        top.addView(floatBtn, UiKit.lp(UiKit.dp(this, 38), UiKit.dp(this, 34), 0, 0, 0, 0));

        contentContainer.addView(top);
        contentContainer.addView(UiKit.divider(this));

        // API key warning banner if missing
        if (!apiConfig.hasActiveKey()) {
            LinearLayout warn = UiKit.row(this);
            warn.setBackgroundColor(Color.parseColor("#2B1F0B"));
            warn.setPadding(UiKit.dp(this, 12), UiKit.dp(this, 8), UiKit.dp(this, 12), UiKit.dp(this, 8));
            TextView wt = UiKit.label(this,
                    "⚠ Configure sua API Key (" + apiConfig.getActiveProvider().displayName + ") para iniciar.",
                    12, UiKit.ACCENT_AMBER, true);
            warn.addView(wt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            Button goCfg = UiKit.secondaryButton(this, "Configurar");
            goCfg.setTextSize(11.5f);
            goCfg.setOnClickListener(v -> switchTab(TAB_SETTINGS));
            warn.addView(goCfg, UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, UiKit.dp(this, 32), 6, 0, 0, 0));
            contentContainer.addView(warn);
        }

        // Scrollable conversation
        chatScroll = new ScrollView(this);
        chatScroll.setFillViewport(true);
        LinearLayout scrollInner = new LinearLayout(this);
        scrollInner.setOrientation(LinearLayout.VERTICAL);
        scrollInner.setPadding(UiKit.dp(this, 12), UiKit.dp(this, 12), UiKit.dp(this, 12), UiKit.dp(this, 12));

        planCard = UiKit.card(this);
        planCard.setVisibility(View.GONE);
        scrollInner.addView(planCard, UiKit.lp(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                0, 0, 0, UiKit.dp(this, 10)));

        chatMessagesBox = new LinearLayout(this);
        chatMessagesBox.setOrientation(LinearLayout.VERTICAL);
        scrollInner.addView(chatMessagesBox, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        chatScroll.addView(scrollInner);
        contentContainer.addView(chatScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Status strip
        chatStatusText = UiKit.label(this, "", 11.5f, UiKit.ACCENT_CYAN, false);
        chatStatusText.setPadding(UiKit.dp(this, 14), UiKit.dp(this, 4), UiKit.dp(this, 14), UiKit.dp(this, 4));
        chatStatusText.setBackgroundColor(UiKit.SURFACE);
        chatStatusText.setVisibility(View.GONE);
        contentContainer.addView(chatStatusText);

        // Composer
        contentContainer.addView(UiKit.divider(this));
        LinearLayout composer = UiKit.row(this);
        composer.setBackgroundColor(UiKit.SURFACE);
        composer.setPadding(UiKit.dp(this, 10), UiKit.dp(this, 8), UiKit.dp(this, 10), UiKit.dp(this, 8));

        chatInput = UiKit.darkInput(this, "Peça qualquer tarefa ao Antigravity...");
        chatInput.setMaxLines(4);
        chatInput.setMinLines(1);
        composer.addView(chatInput, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        sendBtn = UiKit.primaryButton(this, agentEngine.isRunning() ? "Parar" : "Enviar");
        sendBtn.setOnClickListener(v -> onSendClicked());
        composer.addView(sendBtn, UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, UiKit.dp(this, 42),
                UiKit.dp(this, 8), 0, 0, 0));

        contentContainer.addView(composer);

        refreshPlanCard();
        refreshChatMessages();
    }

    private void updateProviderPill() {
        LlmProvider p = apiConfig.getActiveProvider();
        providerPill.setText(p.displayName + " · " + apiConfig.getModel(p) + " ▾");
    }

    private void showQuickProviderPicker() {
        LlmProvider[] all = LlmProvider.values();
        String[] labels = new String[all.length];
        int current = 0;
        for (int i = 0; i < all.length; i++) {
            boolean hasKey = !apiConfig.getApiKey(all[i]).isEmpty();
            labels[i] = all[i].displayName + " (" + apiConfig.getModel(all[i]) + ")" + (hasKey ? "  ✓" : "  — sem chave");
            if (all[i] == apiConfig.getActiveProvider()) current = i;
        }
        new AlertDialog.Builder(this)
                .setTitle("Selecionar Provedor / Modelo")
                .setSingleChoiceItems(labels, current, (d, which) -> {
                    apiConfig.setActiveProvider(all[which]);
                    updateProviderPill();
                    d.dismiss();
                    if (activeTab == TAB_CHAT) renderChatTab();
                })
                .setNeutralButton("Editar APIs", (d, w) -> switchTab(TAB_SETTINGS))
                .setNegativeButton("Fechar", null)
                .show();
    }

    private void showHistoryDialog() {
        List<ChatModels.Conversation> list = chatStore.listAll();
        if (list.isEmpty()) {
            Toast.makeText(this, "Nenhuma conversa salva ainda.", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] titles = new String[list.size()];
        for (int i = 0; i < list.size(); i++) {
            titles[i] = list.get(i).title + " (" + list.get(i).messages.size() + " msgs)";
        }
        new AlertDialog.Builder(this)
                .setTitle("Conversas salvas")
                .setItems(titles, (d, which) -> {
                    currentChat = list.get(which);
                    refreshPlanCard();
                    refreshChatMessages();
                })
                .setNeutralButton("Apagar atual", (d, w) -> {
                    chatStore.delete(currentChat.id);
                    currentChat = new ChatModels.Conversation("Nova conversa");
                    refreshPlanCard();
                    refreshChatMessages();
                })
                .setNegativeButton("Fechar", null)
                .show();
    }

    private void onSendClicked() {
        if (agentEngine.isRunning()) {
            agentEngine.cancel();
            sendBtn.setText("Enviar");
            chatStatusText.setText("Interrompendo...");
            return;
        }
        String text = chatInput.getText().toString().trim();
        if (text.isEmpty()) return;
        if (!apiConfig.hasActiveKey()) {
            Toast.makeText(this, "Configure sua chave API em Configurações primeiro.", Toast.LENGTH_LONG).show();
            switchTab(TAB_SETTINGS);
            return;
        }

        chatInput.setText("");
        sendBtn.setText("Parar");
        chatStatusText.setVisibility(View.VISIBLE);
        chatStatusText.setText("Iniciando agente...");

        agentEngine.runTurn(currentChat, text, new AgentEngine.Callback() {
            @Override
            public void onStatus(String status) {
                if (chatStatusText != null) {
                    chatStatusText.setVisibility(View.VISIBLE);
                    chatStatusText.setText("⟳ " + status);
                }
            }

            @Override
            public void onMessageAdded(ChatModels.ChatMessage message) {
                chatStore.save(currentChat);
                refreshChatMessages();
            }

            @Override
            public void onMessageUpdated(ChatModels.ChatMessage message) {
                chatStore.save(currentChat);
                refreshChatMessages();
            }

            @Override
            public void onPlanUpdated(List<ChatModels.PlanStep> steps) {
                chatStore.save(currentChat);
                refreshPlanCard();
            }

            @Override
            public void onError(String error) {
                Toast.makeText(AntigravityActivity.this, "Erro: " + error, Toast.LENGTH_LONG).show();
            }

            @Override
            public void onFinished() {
                chatStore.save(currentChat);
                if (sendBtn != null) sendBtn.setText("Enviar");
                if (chatStatusText != null) chatStatusText.setVisibility(View.GONE);
            }
        });
    }

    private void refreshPlanCard() {
        if (planCard == null) return;
        planCard.removeAllViews();
        if (currentChat.planSteps == null || currentChat.planSteps.isEmpty()) {
            planCard.setVisibility(View.GONE);
            return;
        }
        planCard.setVisibility(View.VISIBLE);
        planCard.addView(UiKit.label(this, "📋 Plano de Execução", 12.5f, UiKit.ACCENT_CYAN, true));
        for (ChatModels.PlanStep step : currentChat.planSteps) {
            String icon;
            int color;
            switch (step.status) {
                case "done": icon = "✓ "; color = UiKit.ACCENT_GREEN; break;
                case "in_progress": icon = "◉ "; color = UiKit.ACCENT_CYAN; break;
                case "failed": icon = "✗ "; color = UiKit.ACCENT_RED; break;
                default: icon = "○ "; color = UiKit.TEXT_SECONDARY; break;
            }
            TextView tv = UiKit.label(this, icon + step.title, 12.5f, color, "in_progress".equals(step.status));
            planCard.addView(tv, UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    0, UiKit.dp(this, 4), 0, 0));
        }
    }

    private void refreshChatMessages() {
        if (chatMessagesBox == null) return;
        chatMessagesBox.removeAllViews();

        if (currentChat.messages.isEmpty()) {
            LinearLayout hero = UiKit.card(this);
            hero.setGravity(Gravity.CENTER_HORIZONTAL);
            hero.addView(UiKit.label(this, "Λ Antigravity Mobile", 20, UiKit.TEXT_PRIMARY, true));
            TextView sub = UiKit.label(this,
                    "IDE & Agente autônomo completo sobre Termux.\nSuporte a Google AI Studio, Groq, Agnes AI e OpenRouter.",
                    12.5f, UiKit.TEXT_SECONDARY, false);
            sub.setGravity(Gravity.CENTER);
            hero.addView(sub, UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    0, UiKit.dp(this, 6), 0, UiKit.dp(this, 10)));

            TextView guardNote = UiKit.chip(this, "🔒 Pastas protegidas: Android e data",
                    Color.parseColor("#1D1B2F"), UiKit.ACCENT_INDIGO, UiKit.ACCENT_INDIGO);
            hero.addView(guardNote, UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    0, 0, 0, UiKit.dp(this, 12)));

            String[] starters = {
                    "Ver informações do dispositivo e Termux",
                    "Listar arquivos da pasta Download",
                    "Pesquisar na web novidades de IA em 2026",
                    "Criar um arquivo HTML de exemplo em Antigravity/artifacts"
            };
            for (String s : starters) {
                Button b = UiKit.secondaryButton(this, "✦ " + s);
                b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                b.setTextSize(12.5f);
                b.setOnClickListener(v -> {
                    chatInput.setText(s);
                    onSendClicked();
                });
                hero.addView(b, UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                        0, UiKit.dp(this, 6), 0, 0));
            }
            chatMessagesBox.addView(hero);
            return;
        }

        for (ChatModels.ChatMessage msg : currentChat.messages) {
            if (ChatModels.ChatMessage.ROLE_TOOL.equals(msg.role)) continue;

            if (ChatModels.ChatMessage.ROLE_USER.equals(msg.role)) {
                LinearLayout row = UiKit.row(this);
                row.setGravity(Gravity.END);
                TextView bubble = UiKit.label(this, msg.content, 13.5f, Color.WHITE, false);
                bubble.setTextIsSelectable(true);
                bubble.setPadding(UiKit.dp(this, 14), UiKit.dp(this, 10), UiKit.dp(this, 14), UiKit.dp(this, 10));
                bubble.setBackground(UiKit.roundRect(Color.parseColor("#1E3A5F"), UiKit.ACCENT_CYAN,
                        UiKit.dp(this, 1), UiKit.dp(this, 14)));
                bubble.setMaxWidth(UiKit.dp(this, 300));
                row.addView(bubble);
                chatMessagesBox.addView(row, UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 0, 0, 0, UiKit.dp(this, 10)));
            } else {
                LinearLayout box = UiKit.card(this);
                if (msg.isError) {
                    box.setBackground(UiKit.roundRect(Color.parseColor("#2A1215"), UiKit.ACCENT_RED,
                            UiKit.dp(this, 1), UiKit.dp(this, 14)));
                }
                box.addView(UiKit.label(this, msg.isError ? "⚠ Erro" : "Λ Antigravity",
                        11, msg.isError ? UiKit.ACCENT_RED : UiKit.ACCENT_CYAN, true));

                if (!msg.content.isEmpty()) {
                    TextView md = UiKit.label(this, "", 13.5f, UiKit.TEXT_PRIMARY, false);
                    md.setTextIsSelectable(true);
                    markwon.setMarkdown(md, msg.content);
                    box.addView(md, UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT, 0, UiKit.dp(this, 6), 0, 0));
                }

                for (ChatModels.ToolCall tc : msg.toolCalls) {
                    box.addView(buildToolCard(tc), UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT, 0, UiKit.dp(this, 8), 0, 0));
                }

                chatMessagesBox.addView(box, UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 0, 0, 0, UiKit.dp(this, 10)));
            }
        }

        chatScroll.post(() -> chatScroll.fullScroll(View.FOCUS_DOWN));
    }

    private View buildToolCard(ChatModels.ToolCall tc) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        int border = !tc.isDone ? UiKit.ACCENT_CYAN : (tc.isError ? UiKit.ACCENT_RED : UiKit.ACCENT_GREEN);
        card.setBackground(UiKit.roundRect(UiKit.BG_DARK, border, UiKit.dp(this, 1), UiKit.dp(this, 10)));
        card.setPadding(UiKit.dp(this, 10), UiKit.dp(this, 8), UiKit.dp(this, 10), UiKit.dp(this, 8));

        String statusBadge = !tc.isDone ? "⟳ executando" : (tc.isError ? "✗ erro" : "✓ ok");
        LinearLayout header = UiKit.row(this);
        header.addView(UiKit.monoLabel(this, "⚙ " + tc.name, 12f, UiKit.TEXT_PRIMARY),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        header.addView(UiKit.label(this, statusBadge, 11f, border, true));
        card.addView(header);

        TextView details = UiKit.monoLabel(this,
                "args: " + tc.argumentsJson + (tc.isDone ? "\n\n" + trimLong(tc.resultText, 2500) : ""),
                10.5f, UiKit.TEXT_SECONDARY);
        details.setTextIsSelectable(true);
        details.setVisibility(tc.expanded ? View.VISIBLE : View.GONE);
        card.addView(details, UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0, UiKit.dp(this, 6), 0, 0));

        card.setOnClickListener(v -> {
            tc.expanded = !tc.expanded;
            details.setVisibility(tc.expanded ? View.VISIBLE : View.GONE);
        });
        return card;
    }

    // ==================== TAB 2: FILE EXPLORER ====================

    private void renderFilesTab() {
        LinearLayout top = UiKit.row(this);
        top.setBackgroundColor(UiKit.SURFACE);
        top.setPadding(UiKit.dp(this, 12), UiKit.dp(this, 10), UiKit.dp(this, 12), UiKit.dp(this, 10));

        Button upBtn = UiKit.secondaryButton(this, "↑");
        upBtn.setOnClickListener(v -> {
            File parent = currentDir.getParentFile();
            if (parent != null && !StorageGuard.isFileBlocked(parent)) {
                currentDir = parent;
                renderFilesTab();
            } else {
                Toast.makeText(this, "Pasta raiz atingida ou protegida.", Toast.LENGTH_SHORT).show();
            }
        });
        top.addView(upBtn, UiKit.lp(UiKit.dp(this, 40), UiKit.dp(this, 36), 0, 0, UiKit.dp(this, 8), 0));

        LinearLayout pathCol = new LinearLayout(this);
        pathCol.setOrientation(LinearLayout.VERTICAL);
        pathCol.addView(UiKit.label(this, "Explorador de Arquivos", 15, UiKit.TEXT_PRIMARY, true));
        TextView pathTv = UiKit.monoLabel(this, currentDir.getAbsolutePath(), 10.5f, UiKit.ACCENT_CYAN);
        pathTv.setSingleLine(true);
        pathCol.addView(pathTv);
        top.addView(pathCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button newFileBtn = UiKit.primaryButton(this, "+");
        newFileBtn.setOnClickListener(v -> showCreateEntryDialog());
        top.addView(newFileBtn, UiKit.lp(UiKit.dp(this, 40), UiKit.dp(this, 36), UiKit.dp(this, 8), 0, 0, 0));

        contentContainer.addView(top);
        contentContainer.addView(UiKit.divider(this));

        // Guard banner
        LinearLayout guard = UiKit.row(this);
        guard.setBackgroundColor(Color.parseColor("#161B2E"));
        guard.setPadding(UiKit.dp(this, 12), UiKit.dp(this, 7), UiKit.dp(this, 12), UiKit.dp(this, 7));
        guard.addView(UiKit.label(this, "🔒 Pastas bloqueadas pela política: Android e data",
                11.5f, UiKit.ACCENT_INDIGO, true));
        contentContainer.addView(guard);

        // Quick shortcuts
        HorizontalScrollView chipsScroll = new HorizontalScrollView(this);
        chipsScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = UiKit.row(this);
        chips.setPadding(UiKit.dp(this, 10), UiKit.dp(this, 8), UiKit.dp(this, 10), UiKit.dp(this, 6));
        File root = StorageGuard.getPrimaryStorageRoot();
        addFolderShortcut(chips, "Raiz", root);
        addFolderShortcut(chips, "Download", new File(root, "Download"));
        addFolderShortcut(chips, "Documentos", new File(root, "Documents"));
        addFolderShortcut(chips, "DCIM", new File(root, "DCIM"));
        addFolderShortcut(chips, "Antigravity", new File(root, "Antigravity"));
        chipsScroll.addView(chips);
        contentContainer.addView(chipsScroll);

        if (!PermissionHelper.hasAllFilesAccess(this)) {
            LinearLayout permBar = UiKit.row(this);
            permBar.setBackgroundColor(Color.parseColor("#2B1F0B"));
            permBar.setPadding(UiKit.dp(this, 12), UiKit.dp(this, 8), UiKit.dp(this, 12), UiKit.dp(this, 8));
            permBar.addView(UiKit.label(this, "Conceda acesso a Todos os Arquivos para ver todas as pastas.",
                    11.5f, UiKit.ACCENT_AMBER, true), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            Button grant = UiKit.secondaryButton(this, "Permitir");
            grant.setOnClickListener(v -> PermissionHelper.requestAllFilesAccess(this));
            permBar.addView(grant, UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, UiKit.dp(this, 32), 6, 0, 0, 0));
            contentContainer.addView(permBar);
        }

        ScrollView scroll = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(UiKit.dp(this, 10), UiKit.dp(this, 4), UiKit.dp(this, 10), UiKit.dp(this, 12));

        if (StorageGuard.isFileBlocked(currentDir)) {
            currentDir = root;
        }

        File[] files = currentDir.listFiles();
        if (files == null) {
            LinearLayout empty = UiKit.card(this);
            empty.addView(UiKit.label(this,
                    "Não foi possível listar esta pasta.\nVerifique se a permissão 'Acesso a todos os arquivos' está ativada.",
                    13, UiKit.TEXT_SECONDARY, false));
            list.addView(empty);
        } else {
            Arrays.sort(files, (a, b) -> {
                if (a.isDirectory() != b.isDirectory()) return a.isDirectory() ? -1 : 1;
                return a.getName().compareToIgnoreCase(b.getName());
            });
            for (File f : files) {
                boolean blocked = StorageGuard.isBlockedEntryName(currentDir, f.getName()) || StorageGuard.isFileBlocked(f);
                LinearLayout row = UiKit.row(this);
                row.setBackground(UiKit.roundRect(blocked ? Color.parseColor("#1B1419") : UiKit.CARD,
                        blocked ? Color.parseColor("#4B2029") : UiKit.BORDER, UiKit.dp(this, 1), UiKit.dp(this, 10)));
                row.setPadding(UiKit.dp(this, 12), UiKit.dp(this, 10), UiKit.dp(this, 12), UiKit.dp(this, 10));

                TextView ico = UiKit.label(this, blocked ? "🔒" : (f.isDirectory() ? "📁" : "📄"), 17, UiKit.TEXT_PRIMARY, false);
                row.addView(ico, UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                        0, 0, UiKit.dp(this, 10), 0));

                LinearLayout col = new LinearLayout(this);
                col.setOrientation(LinearLayout.VERTICAL);
                col.addView(UiKit.label(this, f.getName(), 13.5f,
                        blocked ? UiKit.ACCENT_RED : UiKit.TEXT_PRIMARY, f.isDirectory()));
                String sub = blocked ? "Bloqueado pela política (Android/data)"
                        : (f.isDirectory() ? "Pasta" : AgentTools.formatSize(f.length()));
                col.addView(UiKit.label(this, sub, 11, UiKit.TEXT_MUTED, false));
                row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                if (!blocked) {
                    row.setOnClickListener(v -> {
                        if (f.isDirectory()) {
                            currentDir = f;
                            renderFilesTab();
                        } else {
                            Intent i = new Intent(this, FileEditorActivity.class);
                            i.putExtra(FileEditorActivity.EXTRA_PATH, f.getAbsolutePath());
                            startActivity(i);
                        }
                    });
                    row.setOnLongClickListener(v -> {
                        showFileActionsDialog(f);
                        return true;
                    });
                } else {
                    row.setOnClickListener(v -> Toast.makeText(this,
                            "Acesso bloqueado: pastas 'Android' e 'data' não podem ser abertas.", Toast.LENGTH_SHORT).show());
                }

                list.addView(row, UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                        0, 0, 0, UiKit.dp(this, 6)));
            }
            if (files.length == 0) {
                list.addView(UiKit.label(this, "(Pasta vazia)", 13, UiKit.TEXT_MUTED, false));
            }
        }

        scroll.addView(list);
        contentContainer.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
    }

    private void addFolderShortcut(LinearLayout container, String name, File dir) {
        TextView c = UiKit.chip(this, name, UiKit.CARD_ALT, UiKit.TEXT_PRIMARY, UiKit.BORDER);
        c.setOnClickListener(v -> {
            if (!dir.exists()) //noinspection ResultOfMethodCallIgnored
                dir.mkdirs();
            if (!StorageGuard.isFileBlocked(dir)) {
                currentDir = dir;
                renderFilesTab();
            }
        });
        container.addView(c, UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                0, 0, UiKit.dp(this, 6), 0));
    }

    private void showCreateEntryDialog() {
        EditText input = UiKit.darkInput(this, "nome.txt ou nova_pasta");
        new AlertDialog.Builder(this)
                .setTitle("Criar em " + currentDir.getName())
                .setView(input)
                .setPositiveButton("Arquivo", (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty()) return;
                    try {
                        File f = StorageGuard.requireAllowed(new File(currentDir, name).getAbsolutePath());
                        if (f.createNewFile()) {
                            Intent i = new Intent(this, FileEditorActivity.class);
                            i.putExtra(FileEditorActivity.EXTRA_PATH, f.getAbsolutePath());
                            startActivity(i);
                        }
                        renderFilesTab();
                    } catch (Exception e) {
                        Toast.makeText(this, "Erro: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    }
                })
                .setNeutralButton("Pasta", (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty()) return;
                    try {
                        File f = StorageGuard.requireAllowed(new File(currentDir, name).getAbsolutePath());
                        if (!f.mkdirs()) Toast.makeText(this, "Não foi possível criar pasta.", Toast.LENGTH_SHORT).show();
                        renderFilesTab();
                    } catch (Exception e) {
                        Toast.makeText(this, "Erro: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void showFileActionsDialog(File f) {
        String[] actions = f.isDirectory()
                ? new String[]{"Usar como Workspace do Agente", "Enviar caminho ao Agente", "Excluir pasta vazia"}
                : new String[]{"Editar arquivo", "Abrir como Artefato (Markdown/HTML)", "Enviar caminho ao Agente", "Excluir arquivo"};
        new AlertDialog.Builder(this)
                .setTitle(f.getName())
                .setItems(actions, (d, which) -> {
                    if (f.isDirectory()) {
                        if (which == 0) {
                            apiConfig.setWorkspaceDir(f.getAbsolutePath());
                            Toast.makeText(this, "Workspace definido!", Toast.LENGTH_SHORT).show();
                        } else if (which == 1) {
                            sendPathToChat(f);
                        } else if (which == 2) {
                            if (f.delete()) renderFilesTab();
                            else Toast.makeText(this, "A pasta precisa estar vazia.", Toast.LENGTH_SHORT).show();
                        }
                    } else {
                        if (which == 0) {
                            Intent i = new Intent(this, FileEditorActivity.class);
                            i.putExtra(FileEditorActivity.EXTRA_PATH, f.getAbsolutePath());
                            startActivity(i);
                        } else if (which == 1) {
                            Intent i = new Intent(this, ArtifactViewerActivity.class);
                            i.putExtra(ArtifactViewerActivity.EXTRA_PATH, f.getAbsolutePath());
                            startActivity(i);
                        } else if (which == 2) {
                            sendPathToChat(f);
                        } else if (which == 3) {
                            if (f.delete()) renderFilesTab();
                            else Toast.makeText(this, "Erro ao excluir.", Toast.LENGTH_SHORT).show();
                        }
                    }
                })
                .show();
    }

    private void sendPathToChat(File f) {
        switchTab(TAB_CHAT);
        chatInput.setText("Analise `" + f.getAbsolutePath() + "`");
    }

    // ==================== TAB 3: TERMUX TERMINAL ====================

    private void renderTermTab() {
        LinearLayout top = UiKit.row(this);
        top.setBackgroundColor(UiKit.SURFACE);
        top.setPadding(UiKit.dp(this, 14), UiKit.dp(this, 12), UiKit.dp(this, 14), UiKit.dp(this, 12));
        top.addView(UiKit.label(this, ">_ Terminal Termux", 16, UiKit.TEXT_PRIMARY, true));
        contentContainer.addView(top);
        contentContainer.addView(UiKit.divider(this));

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(UiKit.dp(this, 12), UiKit.dp(this, 12), UiKit.dp(this, 12), UiKit.dp(this, 12));

        boolean bashInstalled = new File(TermuxConstants.TERMUX_PREFIX_DIR_PATH, "bin/bash").exists();
        LinearLayout statusCard = UiKit.card(this);
        statusCard.addView(UiKit.label(this,
                bashInstalled ? "● Bootstrap Linux do Termux PRONTO" : "○ Bootstrap Termux pendente (1ª abertura)",
                13.5f, bashInstalled ? UiKit.ACCENT_GREEN : UiKit.ACCENT_AMBER, true));
        statusCard.addView(UiKit.monoLabel(this,
                "PREFIX: " + TermuxConstants.TERMUX_PREFIX_DIR_PATH + "\nHOME:   " + TermuxConstants.TERMUX_HOME_DIR_PATH,
                10.5f, UiKit.TEXT_SECONDARY), UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0, UiKit.dp(this, 6), 0, UiKit.dp(this, 10)));

        Button openFull = UiKit.primaryButton(this, "Abrir Terminal Termux Completo");
        openFull.setOnClickListener(v -> startActivity(new Intent(this, TermuxActivity.class)));
        statusCard.addView(openFull, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 44)));
        body.addView(statusCard, UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                0, 0, 0, UiKit.dp(this, 12)));

        // Quick console
        body.addView(UiKit.label(this, "Console Rápido (usa bash do Termux)", 12.5f, UiKit.TEXT_SECONDARY, true));
        ScrollView consoleScroll = new ScrollView(this);
        consoleScroll.setBackground(UiKit.roundRect(Color.parseColor("#05080D"), UiKit.BORDER,
                UiKit.dp(this, 1), UiKit.dp(this, 12)));
        termOutputView = UiKit.monoLabel(this,
                "Antigravity Termux Quick Console\nDigite um comando abaixo (ex: ls -la, uname -a, pkg update).\n",
                12f, Color.parseColor("#A7F3D0"));
        termOutputView.setPadding(UiKit.dp(this, 12), UiKit.dp(this, 12), UiKit.dp(this, 12), UiKit.dp(this, 12));
        termOutputView.setTextIsSelectable(true);
        consoleScroll.addView(termOutputView);
        body.addView(consoleScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout cmdRow = UiKit.row(this);
        termInput = UiKit.darkInput(this, "ls -la");
        termInput.setTypeface(Typeface.MONOSPACE);
        cmdRow.addView(termInput, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button runBtn = UiKit.primaryButton(this, "Run");
        runBtn.setOnClickListener(v -> {
            String cmd = termInput.getText().toString().trim();
            if (cmd.isEmpty()) return;
            termInput.setText("");
            termOutputView.append("\n$ " + cmd + "\n");
            new Thread(() -> {
                AgentTools.ToolResult res = agentEngine.getTools().runShellDirect(cmd, apiConfig.getWorkspaceDir(), 60);
                termOutputView.post(() -> {
                    termOutputView.append(res.output + "\n");
                    consoleScroll.post(() -> consoleScroll.fullScroll(View.FOCUS_DOWN));
                });
            }).start();
        });
        cmdRow.addView(runBtn, UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, UiKit.dp(this, 42),
                UiKit.dp(this, 8), 0, 0, 0));
        body.addView(cmdRow, UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                0, UiKit.dp(this, 8), 0, 0));

        contentContainer.addView(body, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
    }

    // ==================== TAB 4: TOOLS, OVERLAY & PERMISSIONS ====================

    private void renderToolsTab() {
        LinearLayout top = UiKit.row(this);
        top.setBackgroundColor(UiKit.SURFACE);
        top.setPadding(UiKit.dp(this, 14), UiKit.dp(this, 12), UiKit.dp(this, 14), UiKit.dp(this, 12));
        top.addView(UiKit.label(this, "🧰 Ferramentas & Permissões", 16, UiKit.TEXT_PRIMARY, true));
        contentContainer.addView(top);
        contentContainer.addView(UiKit.divider(this));

        ScrollView scroll = new ScrollView(this);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(UiKit.dp(this, 12), UiKit.dp(this, 12), UiKit.dp(this, 12), UiKit.dp(this, 16));

        // Floating Overlay Card
        LinearLayout ovCard = UiKit.card(this);
        ovCard.addView(UiKit.label(this, "◱ Janela Flutuante (Overlay)", 15, UiKit.TEXT_PRIMARY, true));
        ovCard.addView(UiKit.label(this,
                "Exibe a bolha do Antigravity por cima de qualquer aplicativo Android com chat AI e console shell rápido.",
                12, UiKit.TEXT_SECONDARY, false),
                UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 4, 0, 10));
        overlayBadge = UiKit.label(this,
                FloatingOverlayService.isRunning ? "● Ativo sobre outros apps" : "○ Desativado",
                12, FloatingOverlayService.isRunning ? UiKit.ACCENT_GREEN : UiKit.TEXT_MUTED, true);
        ovCard.addView(overlayBadge, UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                0, 0, 0, UiKit.dp(this, 8)));

        overlayToggleBtn = UiKit.primaryButton(this,
                FloatingOverlayService.isRunning ? "Parar Bolha Flutuante" : "Ativar Bolha Flutuante");
        overlayToggleBtn.setOnClickListener(v -> toggleOverlayFromUi());
        ovCard.addView(overlayToggleBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 42)));
        body.addView(ovCard, UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                0, 0, 0, UiKit.dp(this, 12)));

        // Permissions Card
        LinearLayout permCard = UiKit.card(this);
        permCard.addView(UiKit.label(this, "🛡 Central de Permissões do Android", 15, UiKit.TEXT_PRIMARY, true));
        permCard.addView(UiKit.label(this,
                "Por segurança do Android, permissões especiais precisam ser confirmadas nas configurações do sistema. Toque em 'Conceder' em cada item:",
                11.5f, UiKit.TEXT_SECONDARY, false),
                UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 4, 0, 10));

        addPermRow(permCard, "Sobrepor sobre outros apps", PermissionHelper.canDrawOverlays(this),
                () -> PermissionHelper.requestOverlayPermission(this));
        addPermRow(permCard, "Todos os arquivos (exceto Android/data)", PermissionHelper.hasAllFilesAccess(this),
                () -> PermissionHelper.requestAllFilesAccess(this));
        addPermRow(permCard, "Notificações (serviço em 2º plano)", PermissionHelper.hasNotificationsPermission(this),
                () -> PermissionHelper.requestRuntimePermissions(this));
        addPermRow(permCard, "Ignorar otimização de bateria", PermissionHelper.isIgnoringBatteryOptimizations(this),
                () -> PermissionHelper.requestBatteryOptimizationExemption(this));
        addPermRow(permCard, "Armazenamento / Mídia", PermissionHelper.hasStoragePermissions(this),
                () -> PermissionHelper.requestRuntimePermissions(this));

        Button appSettingsBtn = UiKit.secondaryButton(this, "Abrir Permissões do App no Sistema");
        appSettingsBtn.setOnClickListener(v -> PermissionHelper.openAppDetailsSettings(this));
        permCard.addView(appSettingsBtn, UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 40),
                0, UiKit.dp(this, 8), 0, 0));
        body.addView(permCard, UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                0, 0, 0, UiKit.dp(this, 12)));

        // Artifacts Card
        LinearLayout artCard = UiKit.card(this);
        artCard.addView(UiKit.label(this, "📄 Artefatos Salvos", 15, UiKit.TEXT_PRIMARY, true));
        File artDir = agentEngine.getTools().getArtifactsDir();
        File[] arts = artDir.listFiles();
        if (arts == null || arts.length == 0) {
            artCard.addView(UiKit.label(this, "Nenhum artefato ainda. Peça ao Agente para salvar um .md ou .html!",
                    12, UiKit.TEXT_MUTED, false), UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 0, 6, 0, 0));
        } else {
            for (File f : arts) {
                Button b = UiKit.secondaryButton(this, "📄 " + f.getName() + " (" + AgentTools.formatSize(f.length()) + ")");
                b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                b.setOnClickListener(v -> {
                    Intent i = new Intent(this, ArtifactViewerActivity.class);
                    i.putExtra(ArtifactViewerActivity.EXTRA_PATH, f.getAbsolutePath());
                    startActivity(i);
                });
                artCard.addView(b, UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 40),
                        0, UiKit.dp(this, 6), 0, 0));
            }
        }
        body.addView(artCard, UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                0, 0, 0, UiKit.dp(this, 12)));

        // Quick Termux scripts
        LinearLayout quickCard = UiKit.card(this);
        quickCard.addView(UiKit.label(this, "⚡ Ações Rápidas Termux", 15, UiKit.TEXT_PRIMARY, true));
        String[][] scripts = {
                {"Atualizar pacotes (pkg update)", "pkg update -y"},
                {"Instalar Python + Git + Curl", "pkg install -y python git curl"},
                {"Instalar Node.js LTS", "pkg install -y nodejs-lts"},
                {"Ver espaço em disco", "df -h /storage/emulated/0"}
        };
        for (String[] sc : scripts) {
            Button b = UiKit.secondaryButton(this, sc[0]);
            b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            b.setOnClickListener(v -> {
                switchTab(TAB_TERM);
                termInput.setText(sc[1]);
                Toast.makeText(this, "Toque em Run para executar!", Toast.LENGTH_SHORT).show();
            });
            quickCard.addView(b, UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 40),
                    0, UiKit.dp(this, 6), 0, 0));
        }
        body.addView(quickCard);

        scroll.addView(body);
        contentContainer.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
    }

    private void addPermRow(LinearLayout parent, String title, boolean granted, Runnable onGrant) {
        LinearLayout r = UiKit.row(this);
        r.setPadding(0, UiKit.dp(this, 6), 0, UiKit.dp(this, 6));
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.addView(UiKit.label(this, title, 13, UiKit.TEXT_PRIMARY, true));
        left.addView(UiKit.label(this, granted ? "● Concedida" : "○ Pendente", 11,
                granted ? UiKit.ACCENT_GREEN : UiKit.ACCENT_AMBER, false));
        r.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button btn = UiKit.secondaryButton(this, granted ? "OK" : "Conceder");
        btn.setTextSize(11.5f);
        btn.setOnClickListener(v -> onGrant.run());
        r.addView(btn, UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, UiKit.dp(this, 34), 8, 0, 0, 0));
        parent.addView(r);
    }

    private void toggleOverlayFromUi() {
        if (!PermissionHelper.canDrawOverlays(this)) {
            new AlertDialog.Builder(this)
                    .setTitle("Permissão de Sobreposição")
                    .setMessage("Ative 'Exibir sobre outros apps' para usar a bolha flutuante do Antigravity sobre qualquer aplicativo.")
                    .setPositiveButton("Ativar agora", (d, w) -> PermissionHelper.requestOverlayPermission(this))
                    .setNegativeButton("Cancelar", null)
                    .show();
            return;
        }
        if (FloatingOverlayService.isRunning) {
            FloatingOverlayService.stop(this);
            Toast.makeText(this, "Overlay desativado.", Toast.LENGTH_SHORT).show();
        } else {
            FloatingOverlayService.start(this);
            Toast.makeText(this, "Bolha flutuante ativada!", Toast.LENGTH_SHORT).show();
        }
        contentContainer.postDelayed(() -> {
            if (activeTab == TAB_TOOLS) renderToolsTab();
        }, 350);
    }

    // ==================== TAB 5: EXTERNAL API SETTINGS ====================

    private void renderSettingsTab() {
        LinearLayout top = UiKit.row(this);
        top.setBackgroundColor(UiKit.SURFACE);
        top.setPadding(UiKit.dp(this, 14), UiKit.dp(this, 12), UiKit.dp(this, 14), UiKit.dp(this, 12));
        top.addView(UiKit.label(this, "⚙ Configurações & APIs Externas", 16, UiKit.TEXT_PRIMARY, true));
        contentContainer.addView(top);
        contentContainer.addView(UiKit.divider(this));

        ScrollView scroll = new ScrollView(this);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(UiKit.dp(this, 12), UiKit.dp(this, 12), UiKit.dp(this, 12), UiKit.dp(this, 24));

        // Active provider selector card
        LinearLayout activeCard = UiKit.card(this);
        activeCard.addView(UiKit.label(this, "Provedor de IA Ativo", 14.5f, UiKit.TEXT_PRIMARY, true));
        LlmProvider active = apiConfig.getActiveProvider();
        LinearLayout chipWrap = UiKit.row(this);
        HorizontalScrollView h = new HorizontalScrollView(this);
        h.setHorizontalScrollBarEnabled(false);
        for (LlmProvider p : LlmProvider.values()) {
            boolean sel = (p == active);
            TextView c = UiKit.chip(this, (sel ? "✓ " : "") + p.displayName,
                    sel ? Color.parseColor("#132D3F") : UiKit.BG_DARK,
                    sel ? UiKit.ACCENT_CYAN : UiKit.TEXT_SECONDARY,
                    sel ? UiKit.ACCENT_CYAN : UiKit.BORDER);
            c.setOnClickListener(v -> {
                apiConfig.setActiveProvider(p);
                renderSettingsTab();
            });
            chipWrap.addView(c, UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    0, 0, UiKit.dp(this, 6), 0));
        }
        h.addView(chipWrap);
        activeCard.addView(h, UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                0, UiKit.dp(this, 10), 0, 0));
        body.addView(activeCard, UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                0, 0, 0, UiKit.dp(this, 12)));

        // Individual Provider Cards: Google AI Studio, Groq, Agnes AI, OpenRouter
        for (LlmProvider p : LlmProvider.values()) {
            body.addView(buildProviderCard(p), UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 0, 0, 0, UiKit.dp(this, 12)));
        }

        // Agent behavior settings
        LinearLayout agentCard = UiKit.card(this);
        agentCard.addView(UiKit.label(this, "🤖 Comportamento do Agente", 14.5f, UiKit.TEXT_PRIMARY, true));

        Switch toolsSwitch = new Switch(this);
        toolsSwitch.setText("Habilitar ferramentas (arquivos, Termux, web)");
        toolsSwitch.setTextColor(UiKit.TEXT_PRIMARY);
        toolsSwitch.setChecked(apiConfig.isToolsEnabled());
        toolsSwitch.setOnCheckedChangeListener((b, c) -> apiConfig.setToolsEnabled(c));
        agentCard.addView(toolsSwitch, UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                0, UiKit.dp(this, 8), 0, UiKit.dp(this, 8)));

        agentCard.addView(UiKit.label(this, "Temperatura (0.0 – 2.0)", 12, UiKit.TEXT_SECONDARY, false));
        EditText tempEt = UiKit.darkInput(this, "0.3");
        tempEt.setText(String.valueOf(apiConfig.getTemperature()));
        tempEt.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        agentCard.addView(tempEt, UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                0, 4, 0, UiKit.dp(this, 8)));

        agentCard.addView(UiKit.label(this, "Máximo de passos autônomos", 12, UiKit.TEXT_SECONDARY, false));
        EditText stepsEt = UiKit.darkInput(this, "10");
        stepsEt.setText(String.valueOf(apiConfig.getMaxSteps()));
        stepsEt.setInputType(InputType.TYPE_CLASS_NUMBER);
        agentCard.addView(stepsEt, UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                0, 4, 0, UiKit.dp(this, 8)));

        agentCard.addView(UiKit.label(this, "System Prompt", 12, UiKit.TEXT_SECONDARY, false));
        EditText sysEt = UiKit.darkInput(this, "Instruções do agente");
        sysEt.setText(apiConfig.getSystemPrompt());
        sysEt.setMinLines(3);
        sysEt.setMaxLines(6);
        agentCard.addView(sysEt, UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                0, 4, 0, UiKit.dp(this, 10)));

        Button saveAgentBtn = UiKit.primaryButton(this, "Salvar Configurações do Agente");
        saveAgentBtn.setOnClickListener(v -> {
            try {
                apiConfig.setTemperature(Float.parseFloat(tempEt.getText().toString().trim()));
            } catch (Exception ignored) {
            }
            try {
                apiConfig.setMaxSteps(Integer.parseInt(stepsEt.getText().toString().trim()));
            } catch (Exception ignored) {
            }
            apiConfig.setSystemPrompt(sysEt.getText().toString());
            Toast.makeText(this, "Configurações salvas!", Toast.LENGTH_SHORT).show();
        });
        agentCard.addView(saveAgentBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 42)));

        body.addView(agentCard, UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                0, 0, 0, UiKit.dp(this, 12)));

        Button termuxSettings = UiKit.secondaryButton(this, "Abrir Configurações Nativas do Termux");
        termuxSettings.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        body.addView(termuxSettings, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 42)));

        scroll.addView(body);
        contentContainer.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
    }

    private View buildProviderCard(LlmProvider p) {
        LinearLayout card = UiKit.card(this);
        boolean isActive = (p == apiConfig.getActiveProvider());
        if (isActive) {
            card.setBackground(UiKit.roundRect(UiKit.CARD, UiKit.ACCENT_CYAN, UiKit.dp(this, 1.5f), UiKit.dp(this, 14)));
        }

        LinearLayout header = UiKit.row(this);
        LinearLayout hCol = new LinearLayout(this);
        hCol.setOrientation(LinearLayout.VERTICAL);
        hCol.addView(UiKit.label(this, p.displayName + (isActive ? "  ★ ATIVO" : ""),
                15, isActive ? UiKit.ACCENT_CYAN : UiKit.TEXT_PRIMARY, true));
        hCol.addView(UiKit.label(this, p.subtitle, 11, UiKit.TEXT_MUTED, false));
        header.addView(hCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        boolean configured = !apiConfig.getApiKey(p).isEmpty();
        header.addView(UiKit.chip(this, configured ? "Configurado" : "Sem chave",
                configured ? Color.parseColor("#0D2B22") : UiKit.BG_DARK,
                configured ? UiKit.ACCENT_GREEN : UiKit.TEXT_MUTED,
                configured ? UiKit.ACCENT_GREEN : UiKit.BORDER));
        card.addView(header);

        card.addView(UiKit.label(this, "API Key", 11.5f, UiKit.TEXT_SECONDARY, false),
                UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, UiKit.dp(this, 10), 0, 4));
        LinearLayout keyRow = UiKit.row(this);
        EditText keyInput = UiKit.darkInput(this, p.keyHint);
        keyInput.setText(apiConfig.getApiKey(p));
        keyInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        keyRow.addView(keyInput, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final boolean[] visible = {false};
        Button eyeBtn = UiKit.secondaryButton(this, "👁");
        eyeBtn.setOnClickListener(v -> {
            visible[0] = !visible[0];
            keyInput.setInputType(visible[0]
                    ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                    : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            keyInput.setSelection(keyInput.getText().length());
        });
        keyRow.addView(eyeBtn, UiKit.lp(UiKit.dp(this, 44), UiKit.dp(this, 40), UiKit.dp(this, 6), 0, 0, 0));
        card.addView(keyRow);

        card.addView(UiKit.label(this, "Modelo", 11.5f, UiKit.TEXT_SECONDARY, false),
                UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, UiKit.dp(this, 8), 0, 4));
        LinearLayout modelRow = UiKit.row(this);
        EditText modelInput = UiKit.darkInput(this, p.defaultModel);
        modelInput.setText(apiConfig.getModel(p));
        modelRow.addView(modelInput, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button pickModel = UiKit.secondaryButton(this, "Lista");
        pickModel.setOnClickListener(v -> {
            String key = keyInput.getText().toString().trim();
            if (key.isEmpty()) {
                new AlertDialog.Builder(this)
                        .setTitle("Modelos sugeridos — " + p.displayName)
                        .setItems(p.suggestedModels, (d, i) -> modelInput.setText(p.suggestedModels[i]))
                        .show();
                return;
            }
            String url = apiConfig.getBaseUrl(p);
            Toast.makeText(this, "Buscando modelos em " + p.displayName + "...", Toast.LENGTH_SHORT).show();
            new Thread(() -> {
                try {
                    List<String> models = new LlmClient().listModels(p, url, key);
                    runOnUiThread(() -> {
                        String[] arr = models.isEmpty() ? p.suggestedModels : models.toArray(new String[0]);
                        new AlertDialog.Builder(this)
                                .setTitle("Modelos — " + p.displayName + " (" + arr.length + ")")
                                .setItems(arr, (d, i) -> modelInput.setText(arr[i]))
                                .show();
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> new AlertDialog.Builder(this)
                            .setTitle("Modelos sugeridos (" + p.displayName + ")")
                            .setItems(p.suggestedModels, (d, i) -> modelInput.setText(p.suggestedModels[i]))
                            .show());
                }
            }).start();
        });
        modelRow.addView(pickModel, UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, UiKit.dp(this, 40), UiKit.dp(this, 6), 0, 0, 0));
        card.addView(modelRow);

        card.addView(UiKit.label(this, "Base URL (opcional — padrão: " + p.defaultBaseUrl + ")",
                        11f, UiKit.TEXT_MUTED, false),
                UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, UiKit.dp(this, 8), 0, 4));
        EditText urlInput = UiKit.darkInput(this, p.defaultBaseUrl);
        urlInput.setText(apiConfig.getCustomBaseUrl(p));
        urlInput.setTextSize(12f);
        card.addView(urlInput);

        LinearLayout btnRow = UiKit.row(this);
        Button saveBtn = UiKit.primaryButton(this, "Salvar");
        saveBtn.setOnClickListener(v -> {
            apiConfig.setApiKey(p, keyInput.getText().toString());
            apiConfig.setModel(p, modelInput.getText().toString());
            apiConfig.setCustomBaseUrl(p, urlInput.getText().toString());
            apiConfig.setActiveProvider(p);
            Toast.makeText(this, p.displayName + " salvo e ativado!", Toast.LENGTH_SHORT).show();
            renderSettingsTab();
        });
        btnRow.addView(saveBtn, new LinearLayout.LayoutParams(0, UiKit.dp(this, 40), 1f));

        Button testBtn = UiKit.secondaryButton(this, "Testar API");
        testBtn.setOnClickListener(v -> {
            String key = keyInput.getText().toString().trim();
            String model = modelInput.getText().toString().trim();
            if (model.isEmpty()) model = p.defaultModel;
            String base = urlInput.getText().toString().trim();
            if (base.isEmpty()) base = p.defaultBaseUrl;
            final String fModel = model;
            final String fBase = base;
            testBtn.setText("Testando...");
            testBtn.setEnabled(false);
            new Thread(() -> {
                try {
                    String reply = new LlmClient().testConnection(p, fBase, key, fModel);
                    runOnUiThread(() -> {
                        testBtn.setText("Testar API");
                        testBtn.setEnabled(true);
                        new AlertDialog.Builder(this)
                                .setTitle("✓ " + p.displayName + " conectado!")
                                .setMessage("Modelo: " + fModel + "\nResposta: " + reply)
                                .setPositiveButton("OK", null)
                                .show();
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> {
                        testBtn.setText("Testar API");
                        testBtn.setEnabled(true);
                        new AlertDialog.Builder(this)
                                .setTitle("✗ Falha — " + p.displayName)
                                .setMessage(e.getMessage())
                                .setPositiveButton("OK", null)
                                .show();
                    });
                }
            }).start();
        });
        btnRow.addView(testBtn, UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, UiKit.dp(this, 40),
                UiKit.dp(this, 8), 0, 0, 0));

        card.addView(btnRow, UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                0, UiKit.dp(this, 10), 0, 0));
        return card;
    }

    private String trimLong(String s, int max) {
        if (s == null) return "";
        if (s.length() <= max) return s;
        return s.substring(0, max) + "\n... (truncado)";
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (activeTab == TAB_TOOLS) renderToolsTab();
        else if (activeTab == TAB_FILES) renderFilesTab();
    }
}
