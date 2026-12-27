package com.termux.antigravity;

import android.os.Environment;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Enforces Antigravity's strict Android storage policy:
 * Allows access to user folders on internal/external storage, while strictly
 * blocking access to the Android and data folders across the file explorer,
 * AI file tools, and shell tool validation.
 */
public final class StorageGuard {

    private static final List<String> BLOCKED_ROOT_PREFIXES = Arrays.asList(
            "/data",
            "/storage/emulated/0/android",
            "/storage/emulated/0/data",
            "/sdcard/android",
            "/sdcard/data",
            "/mnt/sdcard/android",
            "/mnt/sdcard/data",
            "/mnt/user/0/emulated/0/android",
            "/storage/self/primary/android",
            "/storage/self/primary/data"
    );

    private static final Pattern BLOCKED_CMD_PATTERN = Pattern.compile(
            "(?i)(?:^|[\\s'\"=;:(|&`])(" +
                    "/sdcard/android(?:/|$|[\\s'\";|&)])|" +
                    "/sdcard/data(?:/|$|[\\s'\";|&)])|" +
                    "/storage/[^/\\s'\"]+/[^/\\s'\"]+/android(?:/|$|[\\s'\";|&)])|" +
                    "/storage/emulated/0/android(?:/|$|[\\s'\";|&)])|" +
                    "/storage/emulated/0/data(?:/|$|[\\s'\";|&)])|" +
                    "/storage/self/primary/android(?:/|$|[\\s'\";|&)])|" +
                    "/mnt/sdcard/android(?:/|$|[\\s'\";|&)])|" +
                    "/data/data(?:/|$|[\\s'\";|&)])|" +
                    "/data/user(?:/|$|[\\s'\";|&)])|" +
                    "/data/app(?:/|$|[\\s'\";|&)])|" +
                    "/data/system(?:/|$|[\\s'\";|&)])|" +
                    "\\$external_storage/android|" +
                    "~/storage/shared/android" +
                    ")"
    );

    private StorageGuard() {}

    public static File getPrimaryStorageRoot() {
        File ext = Environment.getExternalStorageDirectory();
        if (ext != null && ext.exists()) return ext;
        return new File("/storage/emulated/0");
    }

    public static boolean isPathBlocked(String rawPath) {
        if (rawPath == null || rawPath.trim().isEmpty()) return false;
        String normalized = normalizePath(rawPath);
        if (isNormalizedBlocked(normalized)) return true;

        try {
            File f = new File(rawPath);
            String canonical = f.getCanonicalPath().toLowerCase(Locale.ROOT);
            if (isNormalizedBlocked(canonical)) return true;
        } catch (IOException ignored) {
            // Fall back to lexical normalization
        }
        return false;
    }

    public static boolean isFileBlocked(File file) {
        if (file == null) return true;
        return isPathBlocked(file.getAbsolutePath());
    }

    public static boolean isBlockedEntryName(File parent, String childName) {
        if (childName == null) return false;
        String lower = childName.toLowerCase(Locale.ROOT);
        if (parent != null) {
            String parentNorm = normalizePath(parent.getAbsolutePath());
            if (parentNorm.equals("/storage/emulated/0") || parentNorm.equals("/sdcard") || parentNorm.equals("/")) {
                if (lower.equals("android") || lower.equals("data")) return true;
            }
            if (parentNorm.matches("^/storage/[0-9a-f-]+$")) {
                if (lower.equals("android") || lower.equals("data")) return true;
            }
        }
        return lower.equals("android") && isStorageRoot(parent);
    }

    public static boolean isStorageRoot(File dir) {
        if (dir == null) return false;
        String n = normalizePath(dir.getAbsolutePath());
        return n.equals("/storage/emulated/0")
                || n.equals("/sdcard")
                || n.equals("/storage/self/primary")
                || n.equals("/");
    }

    public static File requireAllowed(String path) throws SecurityException {
        if (path == null || path.trim().isEmpty()) {
            throw new SecurityException("Caminho inválido ou vazio.");
        }
        if (isPathBlocked(path)) {
            throw new SecurityException(
                    "Acesso bloqueado pela política de segurança do Antigravity: " +
                            "as pastas \"Android\" e \"data\" são protegidas e não podem ser acessadas (" + path + ")."
            );
        }
        return new File(path);
    }

    public static String validateCommand(String command) {
        if (command == null) return null;
        if (BLOCKED_CMD_PATTERN.matcher(command).find()) {
            return "Comando bloqueado pela política do Antigravity: acesso às pastas \"Android\" e \"data\" não é permitido.";
        }
        return null;
    }

    private static String normalizePath(String path) {
        String p = path.trim().replace('\\', '/');
        try {
            File f = new File(p);
            String abs = f.getAbsolutePath();
            p = abs.replace('\\', '/');
        } catch (Exception ignored) {
        }
        while (p.length() > 1 && p.endsWith("/")) {
            p = p.substring(0, p.length() - 1);
        }
        return p.toLowerCase(Locale.ROOT);
    }

    private static boolean isNormalizedBlocked(String lower) {
        while (lower.length() > 1 && lower.endsWith("/")) {
            lower = lower.substring(0, lower.length() - 1);
        }
        for (String prefix : BLOCKED_ROOT_PREFIXES) {
            if (lower.equals(prefix) || lower.startsWith(prefix + "/")) {
                return true;
            }
        }
        // Block Android/data or Android/obb on any removable SD card mount as well
        if (lower.matches("^/storage/[^/]+/android(/.*)?$")) return true;
        if (lower.matches("^/storage/[^/]+/data(/.*)?$")) return true;
        if (lower.contains("/android/data/") || lower.endsWith("/android/data")) return true;
        if (lower.contains("/android/obb/") || lower.endsWith("/android/obb")) return true;
        if (lower.contains("/android/media/") || lower.endsWith("/android/media")) return true;
        return false;
    }
}
