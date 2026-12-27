package com.termux.antigravity;

public enum LlmProvider {
    GOOGLE_AI_STUDIO(
            "google",
            "Google AI Studio",
            "Gemini (OpenAI-compat)",
            "https://generativelanguage.googleapis.com/v1beta/openai",
            "gemini-2.5-flash",
            new String[]{
                    "gemini-2.5-flash",
                    "gemini-2.5-pro",
                    "gemini-2.0-flash",
                    "gemini-2.5-flash-lite"
            },
            "AIza..."
    ),
    GROQ(
            "groq",
            "Groq",
            "Inferência ultrarrápida",
            "https://api.groq.com/openai/v1",
            "llama-3.3-70b-versatile",
            new String[]{
                    "llama-3.3-70b-versatile",
                    "llama-3.1-8b-instant",
                    "meta-llama/llama-4-scout-17b-16e-instruct",
                    "qwen/qwen3-32b"
            },
            "gsk_..."
    ),
    AGNES(
            "agnes",
            "Agnes AI",
            "Agnes API Gateway",
            "https://apihub.agnes-ai.com/v1",
            "agnes-3.0-flash",
            new String[]{
                    "agnes-3.0-flash",
                    "agnes-3.0-pro",
                    "agnes-2.5-pro",
                    "agnes-2.0-flash"
            },
            "sk-..."
    ),
    OPENROUTER(
            "openrouter",
            "OpenRouter",
            "Múltiplos modelos e rotas",
            "https://openrouter.ai/api/v1",
            "google/gemini-2.5-flash",
            new String[]{
                    "google/gemini-2.5-flash",
                    "anthropic/claude-sonnet-4",
                    "openai/gpt-4.1-mini",
                    "deepseek/deepseek-chat-v3-0324:free"
            },
            "sk-or-v1-..."
    );

    public final String id;
    public final String displayName;
    public final String subtitle;
    public final String defaultBaseUrl;
    public final String defaultModel;
    public final String[] suggestedModels;
    public final String keyHint;

    LlmProvider(String id, String displayName, String subtitle, String defaultBaseUrl,
                String defaultModel, String[] suggestedModels, String keyHint) {
        this.id = id;
        this.displayName = displayName;
        this.subtitle = subtitle;
        this.defaultBaseUrl = defaultBaseUrl;
        this.defaultModel = defaultModel;
        this.suggestedModels = suggestedModels;
        this.keyHint = keyHint;
    }

    public static LlmProvider fromId(String id) {
        for (LlmProvider p : values()) {
            if (p.id.equalsIgnoreCase(id)) return p;
        }
        return GOOGLE_AI_STUDIO;
    }
}
