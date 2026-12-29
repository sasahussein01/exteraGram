package com.flakbat.messenger.backend;

import android.content.Context;
import android.graphics.Color;

import org.json.JSONObject;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * Remote config delivered by delta updates: texts, colors, feature flags
 * and links change WITHOUT a new APK. The applied delta manifest's
 * "config" object is read here; anything missing falls back to the
 * compiled-in default, so the app always works offline.
 */
public final class FlakbatRemoteConfig {
    private static JSONObject cached;

    private FlakbatRemoteConfig() {}

    private static JSONObject config(Context context) {
        if (cached != null) return cached;
        try {
            String applied = context.getSharedPreferences("flakbat_updates",
                    Context.MODE_PRIVATE).getString("applied_version", null);
            if (applied != null) {
                File f = new File(context.getFilesDir(),
                        "flakbat_updates/" + applied + "/manifest.json");
                if (f.exists()) {
                    JSONObject manifest = new JSONObject(new String(
                            Files.readAllBytes(f.toPath()),
                            StandardCharsets.UTF_8));
                    JSONObject cfg = manifest.optJSONObject("config");
                    if (cfg != null) {
                        cached = cfg;
                        return cached;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        cached = new JSONObject();
        return cached;
    }

    public static String getString(Context context, String key, String fallback) {
        String v = config(context).optString(key, "");
        return v.isEmpty() ? fallback : v;
    }

    public static boolean getBoolean(Context context, String key, boolean fallback) {
        JSONObject cfg = config(context);
        return cfg.has(key) ? cfg.optBoolean(key, fallback) : fallback;
    }

    public static int getColor(Context context, String key, int fallback) {
        String v = config(context).optString(key, "");
        if (v.isEmpty()) return fallback;
        try {
            return Color.parseColor(v);
        } catch (Exception e) {
            return fallback;
        }
    }
}
