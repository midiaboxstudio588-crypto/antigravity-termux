package com.termux.antigravity;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Autonomous multi-step agent loop executing tool calls via Termux + Android APIs.
 */
public final class AgentEngine {

    public interface Callback {
        void onStatus(String status);
        void onMessageAdded(ChatModels.ChatMessage message);
        void onMessageUpdated(ChatModels.ChatMessage message);
        void onPlanUpdated(List<ChatModels.PlanStep> steps);
        void onError(String error);
        void onFinished();
    }

    private final ApiConfig config;
    private final LlmClient client = new LlmClient();
    private final AgentTools tools;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final AtomicBoolean cancelled = new AtomicBoolean(false);
    private volatile boolean running = false;

    public AgentEngine(Context context, ApiConfig config) {
        this.config = config;
        this.tools = new AgentTools(context, config);
    }

    public AgentTools getTools() {
        return tools;
    }

    public boolean isRunning() {
        return running;
    }

    public void cancel() {
        cancelled.set(true);
    }

    public void runTurn(ChatModels.Conversation conversation, String userText, Callback callback) {
        if (running) return;
        running = true;
        cancelled.set(false);

        ChatModels.ChatMessage userMsg = new ChatModels.ChatMessage(ChatModels.ChatMessage.ROLE_USER, userText);
        conversation.messages.add(userMsg);
        if (conversation.messages.size() == 1 && (conversation.title == null || conversation.title.equals("Nova conversa"))) {
            String t = userText.trim().replace('\n', ' ');
            conversation.title = t.length() > 36 ? t.substring(0, 36) + "…" : t;
        }
        callback.onMessageAdded(userMsg);

        tools.setPlanListener(steps -> mainHandler.post(() -> {
            conversation.planSteps = steps;
            callback.onPlanUpdated(steps);
        }));

        executor.execute(() -> {
            try {
                LlmProvider provider = config.getActiveProvider();
                String baseUrl = config.getBaseUrl(provider);
                String apiKey = config.getApiKey(provider);
                String model = config.getModel(provider);
                float temp = config.getTemperature();
                int maxSteps = config.getMaxSteps();
                boolean useTools = config.isToolsEnabled();

                JSONArray toolSchemas = useTools ? tools.getToolSchemas() : null;

                for (int step = 0; step < maxSteps; step++) {
                    if (cancelled.get()) {
                        post(() -> callback.onStatus("Execução interrompida."));
                        break;
                    }

                    final int currentStep = step + 1;
                    post(() -> callback.onStatus("Pensando com " + provider.displayName + " (" + model + ") · passo " + currentStep + "..."));

                    JSONArray apiMessages = buildApiMessages(conversation);
                    LlmClient.LlmResponse response = client.chat(provider, baseUrl, apiKey, model, temp, apiMessages, toolSchemas);

                    if (cancelled.get()) break;

                    ChatModels.ChatMessage assistantMsg = new ChatModels.ChatMessage(
                            ChatModels.ChatMessage.ROLE_ASSISTANT,
                            response.content == null ? "" : response.content
                    );
                    assistantMsg.toolCalls.addAll(response.toolCalls);
                    conversation.messages.add(assistantMsg);
                    post(() -> callback.onMessageAdded(assistantMsg));

                    if (response.toolCalls.isEmpty()) {
                        break;
                    }

                    for (ChatModels.ToolCall tc : assistantMsg.toolCalls) {
                        if (cancelled.get()) break;
                        post(() -> callback.onStatus("Executando ferramenta: " + tc.name + "..."));
                        AgentTools.ToolResult result = tools.execute(tc.name, tc.argumentsJson);
                        tc.resultText = result.output;
                        tc.isError = result.isError;
                        tc.isDone = true;

                        ChatModels.ChatMessage toolMsg = new ChatModels.ChatMessage(
                                ChatModels.ChatMessage.ROLE_TOOL,
                                result.output
                        );
                        toolMsg.toolCallId = tc.id;
                        toolMsg.toolName = tc.name;
                        toolMsg.isError = result.isError;
                        conversation.messages.add(toolMsg);

                        post(() -> callback.onMessageUpdated(assistantMsg));
                    }
                }
            } catch (Exception e) {
                final String errMsg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                ChatModels.ChatMessage err = new ChatModels.ChatMessage(ChatModels.ChatMessage.ROLE_ASSISTANT, "Erro: " + errMsg);
                err.isError = true;
                conversation.messages.add(err);
                post(() -> {
                    callback.onMessageAdded(err);
                    callback.onError(errMsg);
                });
            } finally {
                running = false;
                post(callback::onFinished);
            }
        });
    }

    private JSONArray buildApiMessages(ChatModels.Conversation conversation) throws Exception {
        JSONArray arr = new JSONArray();
        JSONObject sys = new JSONObject();
        sys.put("role", "system");
        sys.put("content", config.getSystemPrompt() +
                "\n\nWorkspace atual: " + config.getWorkspaceDir() +
                "\nArmazenamento principal: " + StorageGuard.getPrimaryStorageRoot().getAbsolutePath());
        arr.put(sys);

        // Keep last 40 messages to avoid hitting token limits
        int start = Math.max(0, conversation.messages.size() - 40);
        // Make sure we don't start in the middle of tool responses
        while (start < conversation.messages.size()
                && ChatModels.ChatMessage.ROLE_TOOL.equals(conversation.messages.get(start).role)) {
            start++;
        }

        for (int i = start; i < conversation.messages.size(); i++) {
            ChatModels.ChatMessage m = conversation.messages.get(i);
            if (m.isError && ChatModels.ChatMessage.ROLE_ASSISTANT.equals(m.role)) continue;

            JSONObject o = new JSONObject();
            if (ChatModels.ChatMessage.ROLE_TOOL.equals(m.role)) {
                o.put("role", "tool");
                o.put("tool_call_id", m.toolCallId == null ? "call_0" : m.toolCallId);
                o.put("name", m.toolName == null ? "tool" : m.toolName);
                o.put("content", m.content == null ? "" : m.content);
            } else if (ChatModels.ChatMessage.ROLE_ASSISTANT.equals(m.role) && !m.toolCalls.isEmpty()) {
                o.put("role", "assistant");
                o.put("content", m.content == null ? JSONObject.NULL : m.content);
                JSONArray tcs = new JSONArray();
                for (ChatModels.ToolCall tc : m.toolCalls) {
                    JSONObject t = new JSONObject();
                    t.put("id", tc.id);
                    t.put("type", "function");
                    JSONObject fn = new JSONObject();
                    fn.put("name", tc.name);
                    fn.put("arguments", tc.argumentsJson);
                    t.put("function", fn);
                    tcs.put(t);
                }
                o.put("tool_calls", tcs);
            } else {
                o.put("role", m.role);
                o.put("content", m.content == null ? "" : m.content);
            }
            arr.put(o);
        }
        return arr;
    }

    private void post(Runnable r) {
        mainHandler.post(r);
    }
}
