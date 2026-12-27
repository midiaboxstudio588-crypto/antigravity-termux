package com.termux.antigravity;

import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.StatFs;
import android.text.Html;

import com.termux.app.TermuxActivity;
import com.termux.shared.termux.TermuxConstants;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Full Antigravity toolset executed natively on Android + Termux.
 * Every file operation and shell command is guarded by StorageGuard so the
 * Android and data folders can never be accessed.
 */
public final class AgentTools {

    public interface PlanListener {
        void onPlanUpdated(List<ChatModels.PlanStep> steps);
    }

    public static final class ToolResult {
        public final String output;
        public final boolean isError;

        public ToolResult(String output, boolean isError) {
            this.output = output == null ? "" : output;
            this.isError = isError;
        }
    }

    private final Context context;
    private final ApiConfig config;
    private PlanListener planListener;

    public AgentTools(Context context, ApiConfig config) {
        this.context = context.getApplicationContext();
        this.config = config;
    }

    public void setPlanListener(PlanListener listener) {
        this.planListener = listener;
    }

    public File getArtifactsDir() {
        File dir = new File(StorageGuard.getPrimaryStorageRoot(), "Antigravity/artifacts");
        if (!dir.exists()) //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        return dir;
    }

    public JSONArray getToolSchemas() {
        JSONArray tools = new JSONArray();
        try {
            tools.put(schema("list_dir",
                    "Lista arquivos e pastas de um diretório no Android. Pastas 'Android' e 'data' são bloqueadas.",
                    props(
                            prop("path", "string", "Caminho absoluto do diretório (ex: /storage/emulated/0/Download)")
                    ), req("path")));

            tools.put(schema("view_file",
                    "Lê o conteúdo de um arquivo de texto com numeração de linhas. Pastas 'Android' e 'data' são bloqueadas.",
                    props(
                            prop("path", "string", "Caminho absoluto do arquivo"),
                            prop("start_line", "integer", "Linha inicial (1-indexada, opcional)"),
                            prop("end_line", "integer", "Linha final (inclusiva, opcional)")
                    ), req("path")));

            tools.put(schema("write_file",
                    "Cria ou sobrescreve um arquivo de texto no Android. Pastas 'Android' e 'data' são bloqueadas.",
                    props(
                            prop("path", "string", "Caminho absoluto do arquivo"),
                            prop("content", "string", "Conteúdo completo a gravar"),
                            prop("overwrite", "boolean", "Permitir sobrescrever se já existir (padrão true)")
                    ), req("path", "content")));

            tools.put(schema("replace_file_content",
                    "Substitui um trecho exato de texto dentro de um arquivo existente.",
                    props(
                            prop("path", "string", "Caminho absoluto do arquivo"),
                            prop("target", "string", "Trecho exato atual a substituir"),
                            prop("replacement", "string", "Novo conteúdo")
                    ), req("path", "target", "replacement")));

            tools.put(schema("delete_file",
                    "Remove um arquivo ou pasta vazia (bloqueado em Android/data).",
                    props(
                            prop("path", "string", "Caminho absoluto do arquivo ou pasta")
                    ), req("path")));

            tools.put(schema("search_files",
                    "Busca arquivos por nome e conteúdo de texto dentro de uma pasta (ignora Android e data).",
                    props(
                            prop("directory", "string", "Pasta raiz para busca"),
                            prop("query", "string", "Texto ou termo de busca"),
                            prop("max_results", "integer", "Máximo de resultados (padrão 40)")
                    ), req("directory", "query")));

            tools.put(schema("run_command",
                    "Executa um comando shell no ambiente Linux real do Termux ($PREFIX/bin/bash) e retorna stdout, stderr e código de saída.",
                    props(
                            prop("command", "string", "Comando bash a executar"),
                            prop("cwd", "string", "Diretório de trabalho (opcional)"),
                            prop("timeout_sec", "integer", "Tempo limite em segundos (padrão 60)")
                    ), req("command")));

            tools.put(schema("open_in_terminal",
                    "Abre o terminal interativo real do Termux (útil para comandos interativos ou servidores).",
                    props(
                            prop("command", "string", "Comando sugerido para exibir ao usuário (opcional)")
                    ), new JSONArray()));

            tools.put(schema("web_search",
                    "Pesquisa na web e retorna títulos, URLs e trechos relevantes.",
                    props(
                            prop("query", "string", "Termo de pesquisa")
                    ), req("query")));

            tools.put(schema("fetch_url",
                    "Faz download de uma URL HTTP/HTTPS e extrai o texto legível da página ou JSON.",
                    props(
                            prop("url", "string", "URL completa iniciando com http:// ou https://")
                    ), req("url")));

            JSONObject stepsProp = new JSONObject();
            stepsProp.put("type", "array");
            stepsProp.put("description", "Lista ordenada de etapas com title e status (pending, in_progress, done, failed)");
            JSONObject stepItem = new JSONObject();
            stepItem.put("type", "object");
            stepItem.put("properties", props(
                    prop("title", "string", "Descrição curta da etapa"),
                    prop("status", "string", "pending, in_progress, done, skipped ou failed")
            ));
            stepsProp.put("items", stepItem);
            JSONObject planProps = new JSONObject();
            planProps.put("steps", stepsProp);
            tools.put(schema("update_plan",
                    "Atualiza a lista visual de etapas/plano de execução exibida no chat.",
                    planProps, req("steps")));

            tools.put(schema("save_artifact",
                    "Salva um relatório Markdown (.md) ou app/widget HTML (.html) na pasta Antigravity/artifacts.",
                    props(
                            prop("filename", "string", "Nome do arquivo (ex: relatorio.md ou app.html)"),
                            prop("content", "string", "Conteúdo completo do artefato")
                    ), req("filename", "content")));

            tools.put(schema("get_device_info",
                    "Retorna informações do dispositivo Android, armazenamento livre, status do Termux e permissões.",
                    new JSONObject(), new JSONArray()));
        } catch (JSONException ignored) {
        }
        return tools;
    }

    public ToolResult execute(String name, String argsJson) {
        try {
            JSONObject args = (argsJson == null || argsJson.trim().isEmpty())
                    ? new JSONObject()
                    : new JSONObject(argsJson);
            switch (name) {
                case "list_dir":
                    return toolListDir(args);
                case "view_file":
                    return toolViewFile(args);
                case "write_file":
                    return toolWriteFile(args);
                case "replace_file_content":
                    return toolReplaceFile(args);
                case "delete_file":
                    return toolDeleteFile(args);
                case "search_files":
                    return toolSearchFiles(args);
                case "run_command":
                    return toolRunCommand(args);
                case "open_in_terminal":
                    return toolOpenInTerminal(args);
                case "web_search":
                    return toolWebSearch(args);
                case "fetch_url":
                    return toolFetchUrl(args);
                case "update_plan":
                    return toolUpdatePlan(args);
                case "save_artifact":
                    return toolSaveArtifact(args);
                case "get_device_info":
                    return toolDeviceInfo();
                default:
                    return new ToolResult("Ferramenta desconhecida: " + name, true);
            }
        } catch (SecurityException se) {
            return new ToolResult(se.getMessage(), true);
        } catch (Exception e) {
            return new ToolResult("Erro ao executar " + name + ": " + e.getMessage(), true);
        }
    }

    private ToolResult toolListDir(JSONObject args) {
        String path = args.optString("path", config.getWorkspaceDir());
        File dir = StorageGuard.requireAllowed(resolveRelative(path));
        if (!dir.exists()) return new ToolResult("Diretório não encontrado: " + dir.getAbsolutePath(), true);
        if (!dir.isDirectory()) return new ToolResult("O caminho não é um diretório: " + dir.getAbsolutePath(), true);

        File[] files = dir.listFiles();
        if (files == null) {
            return new ToolResult("Não foi possível listar (verifique a permissão de Todos os Arquivos): " + dir.getAbsolutePath(), true);
        }
        StringBuilder sb = new StringBuilder();
        sb.append("Conteúdo de ").append(dir.getAbsolutePath()).append(":\n");
        int shown = 0;
        int blocked = 0;
        java.util.Arrays.sort(files, (a, b) -> {
            if (a.isDirectory() != b.isDirectory()) return a.isDirectory() ? -1 : 1;
            return a.getName().compareToIgnoreCase(b.getName());
        });
        for (File f : files) {
            if (StorageGuard.isBlockedEntryName(dir, f.getName()) || StorageGuard.isFileBlocked(f)) {
                blocked++;
                continue;
            }
            sb.append(f.isDirectory() ? "[DIR]  " : "[ARQ]  ")
                    .append(f.getName());
            if (f.isFile()) {
                sb.append(" (").append(formatSize(f.length())).append(")");
            }
            sb.append('\n');
            shown++;
            if (shown >= 300) {
                sb.append("... (truncado em 300 itens)\n");
                break;
            }
        }
        if (shown == 0) sb.append("(pasta vazia)\n");
        if (blocked > 0) sb.append("(").append(blocked).append(" pasta(s) protegida(s) oculta(s): Android/data)\n");
        return new ToolResult(sb.toString(), false);
    }

    private ToolResult toolViewFile(JSONObject args) throws Exception {
        String path = args.optString("path", "");
        File file = StorageGuard.requireAllowed(resolveRelative(path));
        if (!file.exists() || !file.isFile()) {
            return new ToolResult("Arquivo não encontrado: " + file.getAbsolutePath(), true);
        }
        int start = Math.max(1, args.optInt("start_line", 1));
        int end = args.optInt("end_line", start + 399);
        if (end < start) end = start + 399;

        StringBuilder sb = new StringBuilder();
        sb.append("Arquivo: ").append(file.getAbsolutePath()).append("\n");
        int lineNo = 0;
        int chars = 0;
        try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                lineNo++;
                if (lineNo < start) continue;
                if (lineNo > end) break;
                String entry = lineNo + ": " + line + "\n";
                if (chars + entry.length() > 32000) {
                    sb.append("... (saída truncada em 32KB)\n");
                    break;
                }
                sb.append(entry);
                chars += entry.length();
            }
        }
        return new ToolResult(sb.toString(), false);
    }

    private ToolResult toolWriteFile(JSONObject args) throws Exception {
        String path = args.optString("path", "");
        String content = args.optString("content", "");
        boolean overwrite = args.optBoolean("overwrite", true);
        File file = StorageGuard.requireAllowed(resolveRelative(path));
        if (file.exists() && !overwrite) {
            return new ToolResult("Arquivo já existe e overwrite=false: " + file.getAbsolutePath(), true);
        }
        File parent = file.getParentFile();
        if (parent != null && !parent.exists()) {
            StorageGuard.requireAllowed(parent.getAbsolutePath());
            //noinspection ResultOfMethodCallIgnored
            parent.mkdirs();
        }
        try (FileOutputStream fos = new FileOutputStream(file)) {
            fos.write(content.getBytes(StandardCharsets.UTF_8));
        }
        return new ToolResult("Arquivo gravado com sucesso: " + file.getAbsolutePath() +
                " (" + content.getBytes(StandardCharsets.UTF_8).length + " bytes)", false);
    }

    private ToolResult toolReplaceFile(JSONObject args) throws Exception {
        String path = args.optString("path", "");
        String target = args.optString("target", "");
        String replacement = args.optString("replacement", "");
        File file = StorageGuard.requireAllowed(resolveRelative(path));
        if (!file.exists() || !file.isFile()) {
            return new ToolResult("Arquivo não encontrado: " + file.getAbsolutePath(), true);
        }
        String content = readFileFully(file);
        int idx = content.indexOf(target);
        if (idx < 0) {
            return new ToolResult("Trecho alvo não encontrado em " + file.getAbsolutePath(), true);
        }
        String updated = content.substring(0, idx) + replacement + content.substring(idx + target.length());
        try (FileOutputStream fos = new FileOutputStream(file)) {
            fos.write(updated.getBytes(StandardCharsets.UTF_8));
        }
        return new ToolResult("Arquivo atualizado: " + file.getAbsolutePath(), false);
    }

    private ToolResult toolDeleteFile(JSONObject args) {
        String path = args.optString("path", "");
        File file = StorageGuard.requireAllowed(resolveRelative(path));
        if (!file.exists()) return new ToolResult("Caminho não existe: " + file.getAbsolutePath(), true);
        boolean ok = file.delete();
        return new ToolResult(ok ? "Removido: " + file.getAbsolutePath()
                : "Não foi possível remover (se for pasta, ela deve estar vazia): " + file.getAbsolutePath(), !ok);
    }

    private ToolResult toolSearchFiles(JSONObject args) {
        String dirPath = args.optString("directory", config.getWorkspaceDir());
        String query = args.optString("query", "").trim().toLowerCase(Locale.ROOT);
        int maxResults = Math.max(1, Math.min(200, args.optInt("max_results", 40)));
        if (query.isEmpty()) return new ToolResult("query não pode ser vazio.", true);

        File root = StorageGuard.requireAllowed(resolveRelative(dirPath));
        if (!root.exists() || !root.isDirectory()) {
            return new ToolResult("Diretório inválido: " + root.getAbsolutePath(), true);
        }
        List<String> hits = new ArrayList<>();
        searchRecursive(root, query, maxResults, 0, hits);
        if (hits.isEmpty()) {
            return new ToolResult("Nenhum resultado para '" + query + "' em " + root.getAbsolutePath(), false);
        }
        StringBuilder sb = new StringBuilder();
        for (String h : hits) sb.append(h).append('\n');
        return new ToolResult(sb.toString(), false);
    }

    private void searchRecursive(File dir, String query, int max, int depth, List<String> hits) {
        if (depth > 6 || hits.size() >= max) return;
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (hits.size() >= max) return;
            if (StorageGuard.isBlockedEntryName(dir, f.getName()) || StorageGuard.isFileBlocked(f)) continue;
            if (f.getName().toLowerCase(Locale.ROOT).contains(query)) {
                hits.add("[NOME] " + f.getAbsolutePath());
            }
            if (f.isDirectory()) {
                searchRecursive(f, query, max, depth + 1, hits);
            } else if (f.length() < 512 * 1024 && isLikelyText(f.getName())) {
                try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
                    String line;
                    int ln = 0;
                    while ((line = br.readLine()) != null) {
                        ln++;
                        if (line.toLowerCase(Locale.ROOT).contains(query)) {
                            String trimmed = line.trim();
                            if (trimmed.length() > 120) trimmed = trimmed.substring(0, 120) + "...";
                            hits.add(f.getAbsolutePath() + ":" + ln + ": " + trimmed);
                            if (hits.size() >= max) return;
                            break;
                        }
                    }
                } catch (Exception ignored) {
                }
            }
        }
    }

    public ToolResult runShellDirect(String command, String cwd, int timeoutSec) {
        String blocked = StorageGuard.validateCommand(command);
        if (blocked != null) return new ToolResult(blocked, true);

        String workDirPath = (cwd == null || cwd.trim().isEmpty()) ? config.getWorkspaceDir() : resolveRelative(cwd);
        File workDir = new File(workDirPath);
        if (StorageGuard.isPathBlocked(workDirPath)) {
            return new ToolResult("Diretório de trabalho bloqueado pela política (Android/data): " + workDirPath, true);
        }
        if (!workDir.exists() || !workDir.isDirectory()) {
            workDir = StorageGuard.getPrimaryStorageRoot();
        }

        String prefix = TermuxConstants.TERMUX_PREFIX_DIR_PATH;
        String home = TermuxConstants.TERMUX_HOME_DIR_PATH;
        String tmp = TermuxConstants.TERMUX_TMP_PREFIX_DIR_PATH;
        File bashFile = new File(prefix, "bin/bash");
        File shFile = new File(prefix, "bin/sh");
        String shellPath = bashFile.exists() ? bashFile.getAbsolutePath()
                : (shFile.exists() ? shFile.getAbsolutePath() : "/system/bin/sh");

        try {
            ProcessBuilder pb = new ProcessBuilder(shellPath, "-c", command);
            pb.directory(workDir);
            pb.redirectErrorStream(true);
            Map<String, String> env = pb.environment();
            env.put("HOME", new File(home).exists() ? home : context.getFilesDir().getAbsolutePath());
            env.put("PREFIX", prefix);
            env.put("TMPDIR", new File(tmp).exists() ? tmp : context.getCacheDir().getAbsolutePath());
            env.put("PATH", prefix + "/bin:" + prefix + "/bin/applets:/system/bin:/system/xbin");
            if (new File(prefix, "lib").exists()) {
                env.put("LD_LIBRARY_PATH", prefix + "/lib");
            }
            env.put("LANG", "en_US.UTF-8");
            env.put("TERM", "xterm-256color");

            Process p = pb.start();
            StringBuilder out = new StringBuilder();
            Thread reader = new Thread(() -> {
                try (BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = br.readLine()) != null) {
                        if (out.length() < 24000) {
                            out.append(line).append('\n');
                        }
                    }
                } catch (Exception ignored) {
                }
            });
            reader.start();

            boolean finished = p.waitFor(Math.max(5, Math.min(300, timeoutSec)), TimeUnit.SECONDS);
            if (!finished) {
                p.destroyForcibly();
                reader.join(2000);
                return new ToolResult("Tempo limite excedido (" + timeoutSec + "s).\nSaída parcial:\n" + out, true);
            }
            reader.join(2000);
            int code = p.exitValue();
            String text = out.toString().trim();
            String header = "Shell: " + (bashFile.exists() ? "Termux bash" : "Android sh") +
                    " | Exit code: " + code + "\n";
            return new ToolResult(header + (text.isEmpty() ? "(sem saída)" : text), code != 0);
        } catch (Exception e) {
            return new ToolResult("Falha ao executar comando: " + e.getMessage(), true);
        }
    }

    private ToolResult toolRunCommand(JSONObject args) {
        String cmd = args.optString("command", "");
        String cwd = args.optString("cwd", config.getWorkspaceDir());
        int timeout = args.optInt("timeout_sec", 60);
        return runShellDirect(cmd, cwd, timeout);
    }

    private ToolResult toolOpenInTerminal(JSONObject args) {
        String cmd = args.optString("command", "");
        Intent intent = new Intent(context, TermuxActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(intent);
        return new ToolResult("Terminal Termux aberto." +
                (cmd.isEmpty() ? "" : " Comando sugerido para digitar: " + cmd), false);
    }

    private ToolResult toolWebSearch(JSONObject args) throws Exception {
        String query = args.optString("query", "").trim();
        if (query.isEmpty()) return new ToolResult("query vazio.", true);
        String urlStr = "https://html.duckduckgo.com/html/?q=" + URLEncoder.encode(query, "UTF-8");
        String html = httpGet(urlStr, 20000);

        Pattern p = Pattern.compile(
                "<a[^>]*class=\"result__a\"[^>]*href=\"([^\"]+)\"[^>]*>(.*?)</a>",
                Pattern.CASE_INSENSITIVE | Pattern.DOTALL
        );
        Pattern snippetP = Pattern.compile(
                "<a[^>]*class=\"result__snippet\"[^>]*>(.*?)</a>|<div[^>]*class=\"result__snippet\"[^>]*>(.*?)</div>",
                Pattern.CASE_INSENSITIVE | Pattern.DOTALL
        );

        Matcher m = p.matcher(html);
        Matcher sm = snippetP.matcher(html);
        StringBuilder sb = new StringBuilder();
        sb.append("Resultados da busca para: ").append(query).append("\n\n");
        int count = 0;
        while (m.find() && count < 8) {
            String href = m.group(1);
            String title = stripHtml(m.group(2));
            String snippet = "";
            if (sm.find()) {
                String g1 = sm.group(1);
                String g2 = sm.group(2);
                snippet = stripHtml(g1 != null ? g1 : (g2 != null ? g2 : ""));
            }
            count++;
            sb.append(count).append(". ").append(title).append("\n   URL: ").append(href).append("\n");
            if (!snippet.isEmpty()) sb.append("   ").append(snippet).append("\n");
            sb.append('\n');
        }
        if (count == 0) {
            sb.append("Não foi possível extrair resultados estruturados. Use fetch_url em uma URL direta.");
        }
        return new ToolResult(sb.toString(), false);
    }

    private ToolResult toolFetchUrl(JSONObject args) throws Exception {
        String urlStr = args.optString("url", "").trim();
        if (!urlStr.startsWith("http://") && !urlStr.startsWith("https://")) {
            return new ToolResult("URL inválida (deve começar com http:// ou https://).", true);
        }
        String raw = httpGet(urlStr, 25000);
        String cleaned = stripHtml(raw);
        if (cleaned.length() > 16000) cleaned = cleaned.substring(0, 16000) + "\n... (conteúdo truncado)";
        return new ToolResult("URL: " + urlStr + "\n\n" + cleaned, false);
    }

    private ToolResult toolUpdatePlan(JSONObject args) {
        JSONArray arr = args.optJSONArray("steps");
        List<ChatModels.PlanStep> list = new ArrayList<>();
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject s = arr.optJSONObject(i);
                if (s != null) {
                    list.add(new ChatModels.PlanStep(s.optString("title"), s.optString("status", "pending")));
                }
            }
        }
        if (planListener != null) planListener.onPlanUpdated(list);
        return new ToolResult("Plano atualizado com " + list.size() + " etapa(s).", false);
    }

    private ToolResult toolSaveArtifact(JSONObject args) throws Exception {
        String filename = args.optString("filename", "artefato.md").trim();
        filename = filename.replaceAll("[^a-zA-Z0-9._-]", "_");
        if (filename.isEmpty()) filename = "artefato.md";
        String content = args.optString("content", "");
        File out = new File(getArtifactsDir(), filename);
        StorageGuard.requireAllowed(out.getAbsolutePath());
        try (FileOutputStream fos = new FileOutputStream(out)) {
            fos.write(content.getBytes(StandardCharsets.UTF_8));
        }
        return new ToolResult("Artefato salvo em: " + out.getAbsolutePath() +
                " (abra em Ferramentas > Artefatos).", false);
    }

    private ToolResult toolDeviceInfo() {
        StringBuilder sb = new StringBuilder();
        sb.append("Dispositivo: ").append(Build.MANUFACTURER).append(" ").append(Build.MODEL).append('\n');
        sb.append("Android: ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n");
        sb.append("ABI: ").append(Build.SUPPORTED_ABIS.length > 0 ? Build.SUPPORTED_ABIS[0] : "desconhecido").append('\n');
        sb.append("Workspace: ").append(config.getWorkspaceDir()).append('\n');
        boolean bashOk = new File(TermuxConstants.TERMUX_PREFIX_DIR_PATH, "bin/bash").exists();
        sb.append("Bootstrap Termux: ").append(bashOk ? "Instalado e pronto" : "Ainda não instalado (abra a aba Terminal)").append('\n');
        sb.append("Overlay (SYSTEM_ALERT_WINDOW): ").append(PermissionHelper.canDrawOverlays(context) ? "Concedido" : "Pendente").append('\n');
        sb.append("Acesso a Todos os Arquivos: ").append(PermissionHelper.hasAllFilesAccess(context) ? "Concedido" : "Pendente").append('\n');
        sb.append("Política de pastas bloqueadas: Android, data\n");
        try {
            StatFs stat = new StatFs(StorageGuard.getPrimaryStorageRoot().getAbsolutePath());
            long avail = stat.getAvailableBytes();
            long total = stat.getTotalBytes();
            sb.append("Armazenamento livre: ").append(formatSize(avail))
                    .append(" / ").append(formatSize(total)).append('\n');
        } catch (Exception ignored) {
        }
        sb.append("Data/hora: ").append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(new Date()));
        return new ToolResult(sb.toString(), false);
    }

    private String resolveRelative(String path) {
        if (path == null) return config.getWorkspaceDir();
        String p = path.trim();
        if (p.isEmpty()) return config.getWorkspaceDir();
        if (p.startsWith("/")) return p;
        return new File(config.getWorkspaceDir(), p).getAbsolutePath();
    }

    private String readFileFully(File file) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            char[] buf = new char[4096];
            int r;
            while ((r = br.read(buf)) != -1) sb.append(buf, 0, r);
        }
        return sb.toString();
    }

    private String httpGet(String urlStr, int timeoutMs) throws Exception {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(timeoutMs);
            conn.setReadTimeout(timeoutMs);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) Antigravity/1.0");
            int code = conn.getResponseCode();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(
                    code >= 200 && code < 400 ? conn.getInputStream() : conn.getErrorStream(),
                    StandardCharsets.UTF_8))) {
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) {
                    if (sb.length() < 120000) sb.append(line).append('\n');
                }
                return sb.toString();
            }
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private String stripHtml(String html) {
        if (html == null) return "";
        String noScripts = html.replaceAll("(?is)<script[^>]*>.*?</script>", " ")
                .replaceAll("(?is)<style[^>]*>.*?</style>", " ");
        String text;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            text = Html.fromHtml(noScripts, Html.FROM_HTML_MODE_LEGACY).toString();
        } else {
            text = Html.fromHtml(noScripts).toString();
        }
        return text.replaceAll("[ \\t\\x0B\\f\\r]+", " ")
                .replaceAll("\\n{3,}", "\n\n")
                .trim();
    }

    private boolean isLikelyText(String name) {
        String l = name.toLowerCase(Locale.ROOT);
        return l.endsWith(".txt") || l.endsWith(".md") || l.endsWith(".java") || l.endsWith(".kt")
                || l.endsWith(".py") || l.endsWith(".js") || l.endsWith(".ts") || l.endsWith(".json")
                || l.endsWith(".xml") || l.endsWith(".html") || l.endsWith(".css") || l.endsWith(".sh")
                || l.endsWith(".yaml") || l.endsWith(".yml") || l.endsWith(".toml") || l.endsWith(".gradle")
                || l.endsWith(".c") || l.endsWith(".cpp") || l.endsWith(".h") || l.endsWith(".go")
                || l.endsWith(".rs") || l.endsWith(".env") || l.endsWith(".log") || l.endsWith(".csv")
                || l.endsWith(".ini") || l.endsWith(".conf") || l.endsWith(".properties");
    }

    public static String formatSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format(Locale.US, "%.1f KB", bytes / 1024.0);
        if (bytes < 1024L * 1024 * 1024) return String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0));
        return String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0));
    }

    private JSONObject schema(String name, String description, JSONObject properties, JSONArray required) throws JSONException {
        JSONObject fn = new JSONObject();
        fn.put("name", name);
        fn.put("description", description);
        JSONObject params = new JSONObject();
        params.put("type", "object");
        params.put("properties", properties);
        if (required != null && required.length() > 0) params.put("required", required);
        fn.put("parameters", params);

        JSONObject wrapper = new JSONObject();
        wrapper.put("type", "function");
        wrapper.put("function", fn);
        return wrapper;
    }

    private JSONObject prop(String name, String type, String description) throws JSONException {
        JSONObject o = new JSONObject();
        o.put("_name", name);
        o.put("type", type);
        o.put("description", description);
        return o;
    }

    private JSONObject props(JSONObject... items) throws JSONException {
        JSONObject map = new JSONObject();
        for (JSONObject item : items) {
            String n = item.getString("_name");
            item.remove("_name");
            map.put(n, item);
        }
        return map;
    }

    private JSONArray req(String... names) {
        JSONArray arr = new JSONArray();
        for (String n : names) arr.put(n);
        return arr;
    }
}
