package com.termux.antigravity;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.IBinder;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import com.termux.R;
import com.termux.app.TermuxActivity;

import java.util.List;

/**
 * Foreground overlay service providing a draggable Antigravity floating bubble
 * and expandable AI agent + quick Termux shell panel over any Android app.
 */
public final class FloatingOverlayService extends Service {

    public static final String ACTION_STOP = "com.termux.antigravity.OVERLAY_STOP";
    private static final String CHANNEL_ID = "antigravity_overlay_channel";
    private static final int NOTIFICATION_ID = 9410;

    public static volatile boolean isRunning = false;

    private WindowManager windowManager;
    private View bubbleView;
    private View panelView;
    private WindowManager.LayoutParams bubbleParams;
    private WindowManager.LayoutParams panelParams;
    private boolean panelOpen = false;

    private ApiConfig apiConfig;
    private AgentEngine agentEngine;
    private ChatModels.Conversation overlayChat = new ChatModels.Conversation("Overlay");
    private TextView outputView;
    private EditText promptInput;
    private TextView statusLabel;

    public static void start(Context context) {
        Intent intent = new Intent(context, FloatingOverlayService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent);
        } else {
            context.startService(intent);
        }
    }

    public static void stop(Context context) {
        context.stopService(new Intent(context, FloatingOverlayService.class));
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        if (!PermissionHelper.canDrawOverlays(this)) {
            Toast.makeText(this, "Conceda a permissão de sobreposição primeiro.", Toast.LENGTH_LONG).show();
            stopSelf();
            return;
        }
        isRunning = true;
        apiConfig = new ApiConfig(this);
        agentEngine = new AgentEngine(this, apiConfig);
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);

        startForeground(NOTIFICATION_ID, buildNotification());
        createBubble();
        createPanel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        isRunning = false;
        removeViewSafe(bubbleView);
        removeViewSafe(panelView);
        if (agentEngine != null) agentEngine.cancel();
    }

    private Notification buildNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID, "Antigravity Overlay", NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("Janela flutuante do Antigravity sobre outros apps");
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) nm.createNotificationChannel(ch);
        }

        Intent openIntent = new Intent(this, AntigravityActivity.class);
        PendingIntent openPi = PendingIntent.getActivity(this, 0, openIntent,
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ? PendingIntent.FLAG_IMMUTABLE : 0);

        Intent stopIntent = new Intent(this, FloatingOverlayService.class);
        stopIntent.setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, 1, stopIntent,
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ? PendingIntent.FLAG_IMMUTABLE : 0);

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_service_notification)
                .setContentTitle("Antigravity flutuante ativo")
                .setContentText("Toque na bolha flutuante para abrir o agente sobre qualquer app.")
                .setContentIntent(openPi)
                .setOngoing(true)
                .addAction(0, "Fechar", stopPi)
                .build();
    }

    private int overlayType() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
    }

    private void createBubble() {
        int size = UiKit.dp(this, 56);
        TextView bubble = new TextView(this);
        bubble.setText("Λ");
        bubble.setTextSize(24);
        bubble.setTextColor(Color.WHITE);
        bubble.setGravity(Gravity.CENTER);
        bubble.setBackground(UiKit.gradientPill(UiKit.ACCENT_CYAN, UiKit.ACCENT_INDIGO, size / 2f));
        bubble.setElevation(UiKit.dp(this, 8));

        bubbleParams = new WindowManager.LayoutParams(
                size, size,
                overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
        );
        bubbleParams.gravity = Gravity.TOP | Gravity.START;
        bubbleParams.x = UiKit.dp(this, 16);
        bubbleParams.y = UiKit.dp(this, 220);

        bubble.setOnTouchListener(new View.OnTouchListener() {
            int initX, initY;
            float touchX, touchY;
            boolean moved;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        initX = bubbleParams.x;
                        initY = bubbleParams.y;
                        touchX = e.getRawX();
                        touchY = e.getRawY();
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        int dx = Math.round(e.getRawX() - touchX);
                        int dy = Math.round(e.getRawY() - touchY);
                        if (Math.abs(dx) > 8 || Math.abs(dy) > 8) moved = true;
                        bubbleParams.x = initX + dx;
                        bubbleParams.y = initY + dy;
                        try {
                            windowManager.updateViewLayout(bubbleView, bubbleParams);
                        } catch (Exception ignored) {
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!moved) togglePanel();
                        return true;
                }
                return false;
            }
        });

        bubbleView = bubble;
        windowManager.addView(bubbleView, bubbleParams);
    }

    private void createPanel() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(UiKit.roundRect(UiKit.SURFACE, UiKit.ACCENT_CYAN, UiKit.dp(this, 1.5f), UiKit.dp(this, 18)));
        int pad = UiKit.dp(this, 12);
        root.setPadding(pad, pad, pad, pad);
        root.setElevation(UiKit.dp(this, 12));

        // Header
        LinearLayout header = UiKit.row(this);
        TextView title = UiKit.label(this, "Λ Antigravity", 15, UiKit.TEXT_PRIMARY, true);
        header.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        Button openAppBtn = UiKit.secondaryButton(this, "App");
        openAppBtn.setOnClickListener(v -> {
            hidePanel();
            Intent i = new Intent(this, AntigravityActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        });
        header.addView(openAppBtn, UiKit.lp(UiKit.dp(this, 56), UiKit.dp(this, 32), 4, 0, 4, 0));

        Button termBtn = UiKit.secondaryButton(this, "Term");
        termBtn.setOnClickListener(v -> {
            hidePanel();
            Intent i = new Intent(this, TermuxActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        });
        header.addView(termBtn, UiKit.lp(UiKit.dp(this, 60), UiKit.dp(this, 32), 0, 0, 4, 0));

        Button minBtn = UiKit.secondaryButton(this, "—");
        minBtn.setOnClickListener(v -> hidePanel());
        header.addView(minBtn, UiKit.lp(UiKit.dp(this, 38), UiKit.dp(this, 32), 0, 0, 0, 0));

        root.addView(header);

        statusLabel = UiKit.label(this,
                apiConfig.getActiveProvider().displayName + " · " + apiConfig.getModel(apiConfig.getActiveProvider()),
                11, UiKit.ACCENT_CYAN, false);
        root.addView(statusLabel, UiKit.lp(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT,
                0, UiKit.dp(this, 4), 0, UiKit.dp(this, 6)));

        ScrollView scroll = new ScrollView(this);
        scroll.setBackground(UiKit.roundRect(UiKit.BG_DARK, UiKit.BORDER, UiKit.dp(this, 1), UiKit.dp(this, 12)));
        outputView = UiKit.label(this,
                "Pronto! Digite um comando para o Agente ou use o prefixo /sh para rodar direto no Termux.",
                12.5f, UiKit.TEXT_PRIMARY, false);
        outputView.setPadding(UiKit.dp(this, 10), UiKit.dp(this, 10), UiKit.dp(this, 10), UiKit.dp(this, 10));
        outputView.setTextIsSelectable(true);
        scroll.addView(outputView);
        root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, UiKit.dp(this, 210)));

        LinearLayout inputRow = UiKit.row(this);
        promptInput = UiKit.darkInput(this, "Pergunte ou /sh ls...");
        promptInput.setTextSize(13f);
        inputRow.addView(promptInput, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        Button sendBtn = UiKit.primaryButton(this, "Ir");
        sendBtn.setOnClickListener(v -> handleSend());
        inputRow.addView(sendBtn, UiKit.lp(UiKit.dp(this, 56), UiKit.dp(this, 42), UiKit.dp(this, 6), 0, 0, 0));

        root.addView(inputRow, UiKit.lp(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT,
                0, UiKit.dp(this, 8), 0, 0));

        panelParams = new WindowManager.LayoutParams(
                UiKit.dp(this, 330),
                WindowManager.LayoutParams.WRAP_CONTENT,
                overlayType(),
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT
        );
        panelParams.gravity = Gravity.CENTER;
        panelView = root;
    }

    private void handleSend() {
        String text = promptInput.getText().toString().trim();
        if (text.isEmpty()) return;
        promptInput.setText("");

        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(promptInput.getWindowToken(), 0);

        if (text.startsWith("/sh ")) {
            String cmd = text.substring(4).trim();
            statusLabel.setText("Executando shell: " + cmd);
            new Thread(() -> {
                AgentTools.ToolResult res = agentEngine.getTools().runShellDirect(cmd, apiConfig.getWorkspaceDir(), 45);
                outputView.post(() -> {
                    outputView.setText("$ " + cmd + "\n\n" + res.output);
                    statusLabel.setText(res.isError ? "Erro no comando" : "Comando concluído");
                });
            }).start();
            return;
        }

        if (agentEngine.isRunning()) {
            agentEngine.cancel();
            statusLabel.setText("Cancelando execução anterior...");
            return;
        }

        statusLabel.setText("Agente pensando...");
        outputView.setText("Você: " + text + "\n\nProcessando...");
        agentEngine.runTurn(overlayChat, text, new AgentEngine.Callback() {
            @Override
            public void onStatus(String status) {
                statusLabel.setText(status);
            }

            @Override
            public void onMessageAdded(ChatModels.ChatMessage message) {
                renderLatest();
            }

            @Override
            public void onMessageUpdated(ChatModels.ChatMessage message) {
                renderLatest();
            }

            @Override
            public void onPlanUpdated(List<ChatModels.PlanStep> steps) {}

            @Override
            public void onError(String error) {
                outputView.setText("Erro: " + error);
            }

            @Override
            public void onFinished() {
                statusLabel.setText(apiConfig.getActiveProvider().displayName + " · " + apiConfig.getModel(apiConfig.getActiveProvider()));
            }
        });
    }

    private void renderLatest() {
        StringBuilder sb = new StringBuilder();
        int start = Math.max(0, overlayChat.messages.size() - 4);
        for (int i = start; i < overlayChat.messages.size(); i++) {
            ChatModels.ChatMessage m = overlayChat.messages.get(i);
            if (ChatModels.ChatMessage.ROLE_TOOL.equals(m.role)) continue;
            if (ChatModels.ChatMessage.ROLE_USER.equals(m.role)) {
                sb.append("Você: ").append(m.content).append("\n\n");
            } else {
                if (!m.content.isEmpty()) sb.append("Antigravity: ").append(m.content).append("\n");
                for (ChatModels.ToolCall tc : m.toolCalls) {
                    sb.append("  ⚙ ").append(tc.name).append(tc.isDone ? (tc.isError ? " (erro)" : " (ok)") : "...").append('\n');
                }
                sb.append('\n');
            }
        }
        outputView.setText(sb.toString().trim());
    }

    private void togglePanel() {
        if (panelOpen) hidePanel();
        else showPanel();
    }

    private void showPanel() {
        if (panelOpen || panelView == null) return;
        try {
            windowManager.addView(panelView, panelParams);
            panelOpen = true;
            statusLabel.setText(apiConfig.getActiveProvider().displayName + " · " + apiConfig.getModel(apiConfig.getActiveProvider()));
        } catch (Exception ignored) {
        }
    }

    private void hidePanel() {
        if (!panelOpen || panelView == null) return;
        removeViewSafe(panelView);
        panelOpen = false;
    }

    private void removeViewSafe(View v) {
        if (v == null || windowManager == null) return;
        try {
            windowManager.removeView(v);
        } catch (Exception ignored) {
        }
    }
}
