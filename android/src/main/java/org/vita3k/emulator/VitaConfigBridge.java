package org.vita3k.emulator;

import android.content.Context;
import android.content.SharedPreferences;
import android.preference.PreferenceManager;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Saves dashboard preferences and mirrors Vita3K's supported global options into config.yml.
 * SDL_AndroidGetExternalStoragePath() points to the app's external-files directory, which is
 * also returned by Context#getExternalFilesDir(null).
 */
public final class VitaConfigBridge {
    public static final String KEY_ORIENTATION = "dashboard.orientation";
    private static final String KEY_PENDING = "dashboard.config.pending";

    private VitaConfigBridge() { }

    public static void refreshFromConfig(Context context) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        if (prefs.getBoolean(KEY_PENDING, false)) return;
        File externalFiles = context.getExternalFilesDir(null);
        if (externalFiles == null) return;
        File configFile = new File(externalFiles, "config.yml");
        File backupFile = new File(externalFiles, "config.yml.dashboard.bak");
        if (!configFile.exists() && backupFile.exists()) backupFile.renameTo(configFile);
        else if (configFile.exists() && backupFile.exists()) backupFile.delete();
        if (!configFile.exists()) return;
        try {
            String yaml = readUtf8(configFile);
            SharedPreferences.Editor editor = prefs.edit();
            importInt(yaml, "audio-volume", editor, "dashboard.audio.volume");
            importBoolean(yaml, "ngs-enable", editor, "dashboard.audio.ngs");
            String configuredRenderer = findValue(yaml, "backend-renderer");
            if (configuredRenderer != null) {
                editor.putString("dashboard.graphics.renderer",
                        "Vulkan".equalsIgnoreCase(configuredRenderer) && !supportsVulkan(context)
                                ? "OpenGL" : configuredRenderer);
            }
            importFloat(yaml, "resolution-multiplier", editor, "dashboard.graphics.resolution");
            importBoolean(yaml, "v-sync", editor, "dashboard.graphics.vsync");
            importInt(yaml, "anisotropic-filtering", editor, "dashboard.graphics.anisotropic");
            importBoolean(yaml, "async-pipeline-compilation", editor, "dashboard.graphics.async");
            // Unicorn is disabled in this Android CMake configuration. Clamp
            // any legacy config value to the only compiled backend.
            editor.putString("dashboard.system.cpu", "Dynarmic");
            importBoolean(yaml, "cpu-opt", editor, "dashboard.system.cpuopt");
            importBoolean(yaml, "enable-gamepad-overlay", editor, "dashboard.controls.overlay");
            importFloat(yaml, "overlay-scale", editor, "dashboard.controls.scale");
            importInt(yaml, "overlay-opacity", editor, "dashboard.controls.opacity");
            importBoolean(yaml, "overlay-show-touch-switch", editor, "dashboard.controls.touchswitch");
            editor.apply();
        } catch (Exception ignored) {
            // Keep the last saved dashboard values if the native config cannot be read.
        }
    }

    public static boolean applyBeforeLaunch(Context context) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        File externalFiles = context.getExternalFilesDir(null);
        if (externalFiles == null) return false;

        File configFile = new File(externalFiles, "config.yml");
        Map<String, String> values = new LinkedHashMap<>();
        values.put("audio-volume", Integer.toString(prefs.getInt("dashboard.audio.volume", 100)));
        values.put("ngs-enable", Boolean.toString(prefs.getBoolean("dashboard.audio.ngs", true)));
        String renderer = prefs.getString("dashboard.graphics.renderer", "Vulkan");
        if ("Vulkan".equalsIgnoreCase(renderer) && !supportsVulkan(context)) {
            renderer = "OpenGL";
            prefs.edit().putString("dashboard.graphics.renderer", renderer).apply();
        }
        values.put("backend-renderer", renderer);
        values.put("resolution-multiplier", String.format(Locale.US, "%.2f", prefs.getFloat("dashboard.graphics.resolution", 1.0f)));
        values.put("v-sync", Boolean.toString(prefs.getBoolean("dashboard.graphics.vsync", true)));
        values.put("anisotropic-filtering", Integer.toString(prefs.getInt("dashboard.graphics.anisotropic", 1)));
        values.put("async-pipeline-compilation", Boolean.toString(prefs.getBoolean("dashboard.graphics.async", true)));
        values.put("cpu-backend", "Dynarmic");
        values.put("cpu-opt", Boolean.toString(prefs.getBoolean("dashboard.system.cpuopt", true)));
        values.put("enable-gamepad-overlay", Boolean.toString(prefs.getBoolean("dashboard.controls.overlay", true)));
        values.put("overlay-scale", String.format(Locale.US, "%.2f", prefs.getFloat("dashboard.controls.scale", 1.0f)));
        values.put("overlay-opacity", Integer.toString(prefs.getInt("dashboard.controls.opacity", 100)));
        values.put("overlay-show-touch-switch", Boolean.toString(prefs.getBoolean("dashboard.controls.touchswitch", false)));

        try {
            File parent = configFile.getParentFile();
            if (parent == null || (!parent.exists() && !parent.mkdirs())) return false;
            File backupFile = new File(parent, "config.yml.dashboard.bak");
            if (!configFile.exists() && backupFile.exists()) backupFile.renameTo(configFile);
            else if (configFile.exists() && backupFile.exists()) backupFile.delete();

            String yaml = readUtf8(configFile);
            for (Map.Entry<String, String> entry : values.entrySet()) {
                yaml = upsertTopLevelValue(yaml, entry.getKey(), entry.getValue());
            }

            File tempFile = new File(parent, "config.yml.dashboard.tmp");
            try (FileOutputStream output = new FileOutputStream(tempFile, false)) {
                output.write(yaml.getBytes(StandardCharsets.UTF_8));
                output.flush();
                output.getFD().sync();
            }
            if (backupFile.exists() && !backupFile.delete()) {
                tempFile.delete();
                return false;
            }
            boolean hadOriginal = configFile.exists();
            if (hadOriginal && !configFile.renameTo(backupFile)) {
                tempFile.delete();
                return false;
            }
            if (!tempFile.renameTo(configFile)) {
                if (hadOriginal) backupFile.renameTo(configFile);
                tempFile.delete();
                return false;
            }
            if (backupFile.exists()) backupFile.delete();
            prefs.edit().putBoolean(KEY_PENDING, false).apply();
            return true;
        } catch (Exception error) {
            return false;
        }
    }

    public static boolean supportsVulkan(Context context) {
        // Android feature version 0x00400000 denotes Vulkan 1.0.
        return context.getPackageManager().hasSystemFeature("android.hardware.vulkan.version", 0x00400000);
    }

    private static String readUtf8(File file) throws Exception {
        if (!file.exists()) return "";
        if (file.length() > 2 * 1024 * 1024) throw new IllegalStateException("config.yml is unexpectedly large");
        byte[] bytes = new byte[(int) file.length()];
        try (FileInputStream input = new FileInputStream(file)) {
            int offset = 0;
            while (offset < bytes.length) {
                int count = input.read(bytes, offset, bytes.length - offset);
                if (count < 0) break;
                offset += count;
            }
            if (offset != bytes.length) throw new IllegalStateException("Incomplete config read");
        }
        return new String(bytes, StandardCharsets.UTF_8);
    }


    private static String findValue(String yaml, String key) {
        Pattern pattern = Pattern.compile("(?m)^" + Pattern.quote(key) + "\\s*:\\s*([^\\r\\n#]+)");
        Matcher matcher = pattern.matcher(yaml);
        if (!matcher.find()) return null;
        String value = matcher.group(1).trim();
        if (value.length() >= 2 && ((value.startsWith("\"") && value.endsWith("\""))
                || (value.startsWith("'") && value.endsWith("'")))) {
            value = value.substring(1, value.length() - 1);
        }
        return value;
    }

    private static void importInt(String yaml, String key,
                                  SharedPreferences.Editor editor, String preferenceKey) {
        String value = findValue(yaml, key);
        if (value == null) return;
        try { editor.putInt(preferenceKey, Integer.parseInt(value)); } catch (NumberFormatException ignored) { }
    }

    private static void importFloat(String yaml, String key,
                                    SharedPreferences.Editor editor, String preferenceKey) {
        String value = findValue(yaml, key);
        if (value == null) return;
        try { editor.putFloat(preferenceKey, Float.parseFloat(value)); } catch (NumberFormatException ignored) { }
    }

    private static void importBoolean(String yaml, String key,
                                      SharedPreferences.Editor editor, String preferenceKey) {
        String value = findValue(yaml, key);
        if ("true".equalsIgnoreCase(value)) editor.putBoolean(preferenceKey, true);
        else if ("false".equalsIgnoreCase(value)) editor.putBoolean(preferenceKey, false);
    }

    private static void importString(String yaml, String key,
                                     SharedPreferences.Editor editor, String preferenceKey) {
        String value = findValue(yaml, key);
        if (value != null) editor.putString(preferenceKey, value);
    }

    private static String upsertTopLevelValue(String yaml, String key, String value) {
        Pattern pattern = Pattern.compile("(?m)^" + Pattern.quote(key) + "\\s*:[^\\r\\n]*$");
        Matcher matcher = pattern.matcher(yaml);
        String replacement = key + ": " + value;
        if (matcher.find()) {
            return matcher.replaceFirst(Matcher.quoteReplacement(replacement));
        }
        String separator = yaml.isEmpty() || yaml.endsWith("\n") ? "" : "\n";
        return yaml + separator + replacement + "\n";
    }
}
