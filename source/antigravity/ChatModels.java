package com.termux.antigravity;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class ChatModels {

    private ChatModels() {}

    public static final class ToolCall {
        public String id;
        public String name;
        public String argumentsJson;
        public String resultText;
        public boolean isError;
        public boolean isDone;
        public boolean expanded;

        public ToolCall(String id, String name, String argumentsJson) {
            this.id = id == null || id.isEmpty() ? "call_" + UUID.randomUUID().toString().substring(0, 8) : id;
            this.name = name == null ? "" : name;
            this.argumentsJson = argumentsJson == null ? "{}" : argumentsJson;
        }

        public JSONObject toJson() throws JSONException {
            JSONObject o = new JSONObject();
            o.put("id", id);
            o.put("name", name);
            o.put("argumentsJson", argumentsJson);
            o.put("resultText", resultText == null ? "" : resultText);
            o.put("isError", isError);
            o.put("isDone", isDone);
            return o;
        }

        public static ToolCall fromJson(JSONObject o) {
            ToolCall tc = new ToolCall(
                    o.optString("id"),
                    o.optString("name"),
                    o.optString("argumentsJson", "{}")
            );
            tc.resultText = o.optString("resultText", "");
            tc.isError = o.optBoolean("isError", false);
            tc.isDone = o.optBoolean("isDone", false);
            return tc;
        }
    }

    public static final class PlanStep {
        public String title;
        public String status; // pending, in_progress, done, failed, skipped

        public PlanStep(String title, String status) {
            this.title = title == null ? "" : title;
            this.status = status == null ? "pending" : status;
        }

        public JSONObject toJson() throws JSONException {
            JSONObject o = new JSONObject();
            o.put("title", title);
            o.put("status", status);
            return o;
        }

        public static PlanStep fromJson(JSONObject o) {
            return new PlanStep(o.optString("title"), o.optString("status", "pending"));
        }
    }

    public static final class ChatMessage {
        public static final String ROLE_USER = "user";
        public static final String ROLE_ASSISTANT = "assistant";
        public static final String ROLE_TOOL = "tool";
        public static final String ROLE_SYSTEM = "system";

        public String id;
        public String role;
        public String content;
        public String toolCallId;
        public String toolName;
        public long timestamp;
        public boolean isError;
        public List<ToolCall> toolCalls = new ArrayList<>();

        public ChatMessage(String role, String content) {
            this.id = UUID.randomUUID().toString();
            this.role = role;
            this.content = content == null ? "" : content;
            this.timestamp = System.currentTimeMillis();
        }

        public JSONObject toJson() throws JSONException {
            JSONObject o = new JSONObject();
            o.put("id", id);
            o.put("role", role);
            o.put("content", content);
            o.put("toolCallId", toolCallId == null ? "" : toolCallId);
            o.put("toolName", toolName == null ? "" : toolName);
            o.put("timestamp", timestamp);
            o.put("isError", isError);
            JSONArray tcs = new JSONArray();
            for (ToolCall tc : toolCalls) tcs.put(tc.toJson());
            o.put("toolCalls", tcs);
            return o;
        }

        public static ChatMessage fromJson(JSONObject o) {
            ChatMessage m = new ChatMessage(o.optString("role", ROLE_USER), o.optString("content", ""));
            m.id = o.optString("id", m.id);
            m.toolCallId = o.optString("toolCallId", null);
            if (m.toolCallId != null && m.toolCallId.isEmpty()) m.toolCallId = null;
            m.toolName = o.optString("toolName", null);
            if (m.toolName != null && m.toolName.isEmpty()) m.toolName = null;
            m.timestamp = o.optLong("timestamp", System.currentTimeMillis());
            m.isError = o.optBoolean("isError", false);
            JSONArray tcs = o.optJSONArray("toolCalls");
            if (tcs != null) {
                for (int i = 0; i < tcs.length(); i++) {
                    JSONObject t = tcs.optJSONObject(i);
                    if (t != null) m.toolCalls.add(ToolCall.fromJson(t));
                }
            }
            return m;
        }
    }

    public static final class Conversation {
        public String id;
        public String title;
        public long updatedAt;
        public List<ChatMessage> messages = new ArrayList<>();
        public List<PlanStep> planSteps = new ArrayList<>();

        public Conversation(String title) {
            this.id = UUID.randomUUID().toString();
            this.title = title == null || title.isEmpty() ? "Nova conversa" : title;
            this.updatedAt = System.currentTimeMillis();
        }

        public JSONObject toJson() throws JSONException {
            JSONObject o = new JSONObject();
            o.put("id", id);
            o.put("title", title);
            o.put("updatedAt", updatedAt);
            JSONArray msgs = new JSONArray();
            for (ChatMessage m : messages) msgs.put(m.toJson());
            o.put("messages", msgs);
            JSONArray steps = new JSONArray();
            for (PlanStep s : planSteps) steps.put(s.toJson());
            o.put("planSteps", steps);
            return o;
        }

        public static Conversation fromJson(JSONObject o) {
            Conversation c = new Conversation(o.optString("title", "Conversa"));
            c.id = o.optString("id", c.id);
            c.updatedAt = o.optLong("updatedAt", System.currentTimeMillis());
            JSONArray msgs = o.optJSONArray("messages");
            if (msgs != null) {
                for (int i = 0; i < msgs.length(); i++) {
                    JSONObject m = msgs.optJSONObject(i);
                    if (m != null) c.messages.add(ChatMessage.fromJson(m));
                }
            }
            JSONArray steps = o.optJSONArray("planSteps");
            if (steps != null) {
                for (int i = 0; i < steps.length(); i++) {
                    JSONObject s = steps.optJSONObject(i);
                    if (s != null) c.planSteps.add(PlanStep.fromJson(s));
                }
            }
            return c;
        }
    }

    public static final class Store {
        private final File storeDir;

        public Store(Context context) {
            this.storeDir = new File(context.getFilesDir(), "antigravity_chats");
            if (!storeDir.exists()) //noinspection ResultOfMethodCallIgnored
                storeDir.mkdirs();
        }

        public void save(Conversation conversation) {
            if (conversation == null) return;
            conversation.updatedAt = System.currentTimeMillis();
            File f = new File(storeDir, conversation.id + ".json");
            try (FileOutputStream fos = new FileOutputStream(f)) {
                fos.write(conversation.toJson().toString().getBytes(StandardCharsets.UTF_8));
            } catch (Exception ignored) {
            }
        }

        public void delete(String id) {
            File f = new File(storeDir, id + ".json");
            if (f.exists()) //noinspection ResultOfMethodCallIgnored
                f.delete();
        }

        public List<Conversation> listAll() {
            List<Conversation> result = new ArrayList<>();
            File[] files = storeDir.listFiles();
            if (files == null) return result;
            for (File f : files) {
                if (!f.getName().endsWith(".json")) continue;
                try (BufferedReader br = new BufferedReader(
                        new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = br.readLine()) != null) sb.append(line);
                    result.add(Conversation.fromJson(new JSONObject(sb.toString())));
                } catch (Exception ignored) {
                }
            }
            result.sort((a, b) -> Long.compare(b.updatedAt, a.updatedAt));
            return result;
        }
    }
}
