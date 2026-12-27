package com.termux.antigravity;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Unified OpenAI-compatible HTTP client supporting:
 * - Google AI Studio (Gemini OpenAI-compatible endpoint)
 * - Groq
 * - Agnes AI (https://apihub.agnes-ai.com/v1)
 * - OpenRouter
 */
public final class LlmClient {

    public static final class LlmResponse {
        public String content = "";
        public List<ChatModels.ToolCall> toolCalls = new ArrayList<>();
        public String rawError;
        public String modelUsed;
        public int totalTokens;
    }

    public static final class ApiException extends Exception {
        public final int statusCode;

        public ApiException(int statusCode, String message) {
            super(message);
            this.statusCode = statusCode;
        }
    }

    private static final int CONNECT_TIMEOUT_MS = 20000;
    private static final int READ_TIMEOUT_MS = 120000;

    public LlmResponse chat(
            LlmProvider provider,
            String baseUrl,
            String apiKey,
            String model,
            float temperature,
            JSONArray messages,
            JSONArray tools
    ) throws Exception {
        if (apiKey == null || apiKey.trim().isEmpty()) {
            throw new ApiException(401, "Chave de API não configurada para " + provider.displayName +
                    ". Abra Configurações e adicione sua chave.");
        }

        String endpoint = trimSlash(baseUrl) + "/chat/completions";
        JSONObject body = new JSONObject();
        body.put("model", model);
        body.put("messages", messages);
        body.put("temperature", temperature);
        if (tools != null && tools.length() > 0) {
            body.put("tools", tools);
            body.put("tool_choice", "auto");
        }

        String responseStr = executePost(endpoint, provider, apiKey, body.toString());
        JSONObject root = new JSONObject(responseStr);

        if (root.has("error") && !root.isNull("error")) {
            JSONObject err = root.optJSONObject("error");
            String msg = err != null ? err.optString("message", err.toString()) : root.optString("error");
            throw new ApiException(500, provider.displayName + " erro: " + msg);
        }

        LlmResponse res = new LlmResponse();
        res.modelUsed = root.optString("model", model);
        JSONObject usage = root.optJSONObject("usage");
        if (usage != null) res.totalTokens = usage.optInt("total_tokens", 0);

        JSONArray choices = root.optJSONArray("choices");
        if (choices == null || choices.length() == 0) {
            throw new ApiException(500, "Resposta vazia da API (" + provider.displayName + ").");
        }

        JSONObject msg = choices.getJSONObject(0).optJSONObject("message");
        if (msg == null) {
            throw new ApiException(500, "Formato inesperado na resposta da API.");
        }

        Object contentObj = msg.opt("content");
        if (contentObj instanceof String) {
            res.content = (String) contentObj;
        } else if (contentObj instanceof JSONArray) {
            StringBuilder sb = new StringBuilder();
            JSONArray parts = (JSONArray) contentObj;
            for (int i = 0; i < parts.length(); i++) {
                JSONObject part = parts.optJSONObject(i);
                if (part != null && part.has("text")) sb.append(part.optString("text"));
            }
            res.content = sb.toString();
        }

        JSONArray tcs = msg.optJSONArray("tool_calls");
        if (tcs != null) {
            for (int i = 0; i < tcs.length(); i++) {
                JSONObject tc = tcs.optJSONObject(i);
                if (tc == null) continue;
                String id = tc.optString("id");
                JSONObject fn = tc.optJSONObject("function");
                if (fn == null) continue;
                String name = fn.optString("name");
                String args = fn.optString("arguments", "{}");
                if (name != null && !name.isEmpty()) {
                    res.toolCalls.add(new ChatModels.ToolCall(id, name, args));
                }
            }
        }

        return res;
    }

    public List<String> listModels(LlmProvider provider, String baseUrl, String apiKey) throws Exception {
        if (apiKey == null || apiKey.trim().isEmpty()) {
            throw new ApiException(401, "Informe a chave de API antes de buscar os modelos.");
        }
        String endpoint = trimSlash(baseUrl) + "/models";
        String responseStr = executeGet(endpoint, provider, apiKey);
        JSONObject root = new JSONObject(responseStr);
        JSONArray data = root.optJSONArray("data");
        List<String> models = new ArrayList<>();
        if (data != null) {
            for (int i = 0; i < data.length(); i++) {
                JSONObject item = data.optJSONObject(i);
                if (item == null) continue;
                String id = item.optString("id", "");
                if (id.startsWith("models/")) id = id.substring("models/".length());
                if (!id.isEmpty()) models.add(id);
            }
        }
        Collections.sort(models);
        return models;
    }

    public String testConnection(LlmProvider provider, String baseUrl, String apiKey, String model) throws Exception {
        JSONArray messages = new JSONArray();
        JSONObject userMsg = new JSONObject();
        userMsg.put("role", "user");
        userMsg.put("content", "Responda apenas com: OK");
        messages.put(userMsg);
        LlmResponse res = chat(provider, baseUrl, apiKey, model, 0f, messages, null);
        return res.content.trim().isEmpty() ? "Conectado!" : res.content.trim();
    }

    private String executePost(String urlStr, LlmProvider provider, String apiKey, String jsonBody) throws Exception {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setDoOutput(true);
            applyHeaders(conn, provider, apiKey, true);

            byte[] payload = jsonBody.getBytes(StandardCharsets.UTF_8);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(payload);
            }

            int code = conn.getResponseCode();
            String body = readStream(code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream());
            if (code < 200 || code >= 300) {
                throw new ApiException(code, formatHttpError(provider, code, body));
            }
            return body;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private String executeGet(String urlStr, LlmProvider provider, String apiKey) throws Exception {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(30000);
            applyHeaders(conn, provider, apiKey, false);

            int code = conn.getResponseCode();
            String body = readStream(code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream());
            if (code < 200 || code >= 300) {
                throw new ApiException(code, formatHttpError(provider, code, body));
            }
            return body;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private void applyHeaders(HttpURLConnection conn, LlmProvider provider, String apiKey, boolean isPost) {
        conn.setRequestProperty("Authorization", "Bearer " + apiKey.trim());
        conn.setRequestProperty("Accept", "application/json");
        conn.setRequestProperty("User-Agent", "Antigravity-Android/1.0");
        if (isPost) {
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        }
        if (provider == LlmProvider.OPENROUTER) {
            conn.setRequestProperty("HTTP-Referer", "https://antigravity.local");
            conn.setRequestProperty("X-Title", "Antigravity Android");
        }
    }

    private String formatHttpError(LlmProvider provider, int code, String body) {
        try {
            JSONObject o = new JSONObject(body);
            JSONObject err = o.optJSONObject("error");
            if (err != null) {
                return provider.displayName + " HTTP " + code + ": " + err.optString("message", body);
            }
            if (o.has("message")) {
                return provider.displayName + " HTTP " + code + ": " + o.optString("message");
            }
        } catch (JSONException ignored) {
        }
        String snippet = body == null ? "" : body.trim();
        if (snippet.length() > 300) snippet = snippet.substring(0, 300) + "...";
        return provider.displayName + " HTTP " + code + (snippet.isEmpty() ? "" : ": " + snippet);
    }

    private String readStream(InputStream is) throws Exception {
        if (is == null) return "";
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line).append('\n');
            }
        }
        return sb.toString();
    }

    private String trimSlash(String url) {
        String s = url == null ? "" : url.trim();
        while (s.endsWith("/")) s = s.substring(0, s.length() - 1);
        return s;
    }
}
