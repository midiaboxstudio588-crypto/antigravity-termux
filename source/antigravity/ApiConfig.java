package com.termux.antigravity;

import android.content.Context;
import android.content.SharedPreferences;

public final class ApiConfig {

    private static final String PREFS_NAME = "antigravity_api_config";
    private static final String KEY_ACTIVE_PROVIDER = "active_provider";
    private static final String KEY_API_KEY_PREFIX = "api_key_";
    private static final String KEY_MODEL_PREFIX = "model_";
    private static final String KEY_BASE_URL_PREFIX = "base_url_";
    private static final String KEY_TEMPERATURE = "temperature";
    private static final String KEY_MAX_STEPS = "max_steps";
    private static final String KEY_AUTO_TOOLS = "auto_tools";
    private static final String KEY_SYSTEM_PROMPT = "system_prompt";
    private static final String KEY_WORKSPACE_DIR = "workspace_dir";
    private static final String KEY_ENABLE_TOOLS = "enable_tools";

    public static final String DEFAULT_SYSTEM_PROMPT =
            "Você é o Antigravity, um agente de programação e automação autônomo rodando nativamente no Android sobre o ambiente Termux. " +
            "Responda sempre em português do Brasil, de forma clara e objetiva. " +
            "Você tem ferramentas reais para explorar/ler/editar arquivos no Android, buscar conteúdo, executar comandos no shell Linux do Termux, " +
            "pesquisar na web, buscar URLs, atualizar planos de execução e salvar artefatos. " +
            "REGRA DE SEGURANÇA INVIOLÁVEL: você nunca deve acessar, listar, ler, criar, editar ou apagar nada dentro das pastas \"Android\" ou \"data\" " +
            "(ex.: /sdcard/Android, /storage/emulated/0/Android, /data). Se o usuário pedir, explique educadamente que essas pastas estão bloqueadas. " +
            "Quando uma tarefa tiver múltiplos passos, use update_plan para mostrar o progresso ao usuário.";

    private final SharedPreferences prefs;

    public ApiConfig(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public LlmProvider getActiveProvider() {
        return LlmProvider.fromId(prefs.getString(KEY_ACTIVE_PROVIDER, LlmProvider.GOOGLE_AI_STUDIO.id));
    }

    public void setActiveProvider(LlmProvider provider) {
        prefs.edit().putString(KEY_ACTIVE_PROVIDER, provider.id).apply();
    }

    public String getApiKey(LlmProvider provider) {
        return prefs.getString(KEY_API_KEY_PREFIX + provider.id, "").trim();
    }

    public void setApiKey(LlmProvider provider, String apiKey) {
        prefs.edit().putString(KEY_API_KEY_PREFIX + provider.id, apiKey == null ? "" : apiKey.trim()).apply();
    }

    public String getModel(LlmProvider provider) {
        String val = prefs.getString(KEY_MODEL_PREFIX + provider.id, provider.defaultModel).trim();
        return val.isEmpty() ? provider.defaultModel : val;
    }

    public void setModel(LlmProvider provider, String model) {
        prefs.edit().putString(KEY_MODEL_PREFIX + provider.id, model == null ? "" : model.trim()).apply();
    }

    public String getBaseUrl(LlmProvider provider) {
        String val = prefs.getString(KEY_BASE_URL_PREFIX + provider.id, "").trim();
        if (val.isEmpty()) return provider.defaultBaseUrl;
        while (val.endsWith("/")) val = val.substring(0, val.length() - 1);
        return val;
    }

    public String getCustomBaseUrl(LlmProvider provider) {
        return prefs.getString(KEY_BASE_URL_PREFIX + provider.id, "").trim();
    }

    public void setCustomBaseUrl(LlmProvider provider, String baseUrl) {
        prefs.edit().putString(KEY_BASE_URL_PREFIX + provider.id, baseUrl == null ? "" : baseUrl.trim()).apply();
    }

    public float getTemperature() {
        return prefs.getFloat(KEY_TEMPERATURE, 0.3f);
    }

    public void setTemperature(float temp) {
        prefs.edit().putFloat(KEY_TEMPERATURE, Math.max(0f, Math.min(2f, temp))).apply();
    }

    public int getMaxSteps() {
        return prefs.getInt(KEY_MAX_STEPS, 10);
    }

    public void setMaxSteps(int steps) {
        prefs.edit().putInt(KEY_MAX_STEPS, Math.max(1, Math.min(30, steps))).apply();
    }

    public boolean isAutoToolsEnabled() {
        return prefs.getBoolean(KEY_AUTO_TOOLS, true);
    }

    public void setAutoToolsEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_AUTO_TOOLS, enabled).apply();
    }

    public boolean isToolsEnabled() {
        return prefs.getBoolean(KEY_ENABLE_TOOLS, true);
    }

    public void setToolsEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_ENABLE_TOOLS, enabled).apply();
    }

    public String getSystemPrompt() {
        String val = prefs.getString(KEY_SYSTEM_PROMPT, "").trim();
        return val.isEmpty() ? DEFAULT_SYSTEM_PROMPT : val;
    }

    public void setSystemPrompt(String prompt) {
        prefs.edit().putString(KEY_SYSTEM_PROMPT, prompt == null ? "" : prompt.trim()).apply();
    }

    public String getWorkspaceDir() {
        String saved = prefs.getString(KEY_WORKSPACE_DIR, "").trim();
        if (!saved.isEmpty() && !StorageGuard.isPathBlocked(saved)) {
            return saved;
        }
        return StorageGuard.getPrimaryStorageRoot().getAbsolutePath();
    }

    public void setWorkspaceDir(String path) {
        if (path != null && !StorageGuard.isPathBlocked(path)) {
            prefs.edit().putString(KEY_WORKSPACE_DIR, path).apply();
        }
    }

    public boolean hasActiveKey() {
        return !getApiKey(getActiveProvider()).isEmpty();
    }

    public int countConfiguredProviders() {
        int count = 0;
        for (LlmProvider p : LlmProvider.values()) {
            if (!getApiKey(p).isEmpty()) count++;
        }
        return count;
    }
}
