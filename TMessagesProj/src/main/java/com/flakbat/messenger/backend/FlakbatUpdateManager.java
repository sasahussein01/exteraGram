package com.flakbat.messenger.backend;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.widget.Toast;

import androidx.core.app.NotificationCompat;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.concurrent.Executors;

/**
 * FLAKBAT internal auto-updates (no full APK re-download for small changes).
 *
 * On launch, checks the Supabase {@code app_update_manifests} table for the
 * newest published manifest. If it is newer than the applied internal
 * version, a MANDATORY dialog appears and never disappears until the update
 * is applied: it is not cancelable, has no "later" button, back/outside
 * touches do not dismiss it, and it re-shows on every resume/launch. A
 * persistent system notification is posted as well.
 *
 * Delta updates (config/text/assets, a few KB) are downloaded and applied
 * in-app. A full APK download happens ONLY when the manifest says
 * {@code native_release=true} AND provides a non-empty {@code apk_url}.
 */
public final class FlakbatUpdateManager {
    private static final String PREFS = "flakbat_updates";
    private static final String KEY_APPLIED = "applied_version";
    private static final String KEY_LAST_CHECK = "last_check_ms";
    private static final long CHECK_INTERVAL_MS = 0L;
    private static final int NOTIFICATION_ID = 9101;
    private static volatile boolean checking;
    private static volatile boolean dialogShowing;
    private static volatile JSONObject pendingManifest;

    private FlakbatUpdateManager() {}

    /** Call from every launch entry point (login page + main activity). */
    public static void checkOnLaunch(Activity activity) {
        if (activity == null || activity.isFinishing()) return;
        // Mandatory dialog must come back if it was somehow dismissed.
        if (pendingManifest != null && !dialogShowing) {
            showMandatoryDialog(activity, pendingManifest);
            return;
        }
        SharedPreferences prefs = prefs(activity);
        long now = System.currentTimeMillis();
        if (checking || now - prefs.getLong(KEY_LAST_CHECK, 0) < CHECK_INTERVAL_MS) {
            return;
        }
        checking = true;
        Executors.newSingleThreadExecutor().execute(() -> {
            try {
                String body = new SupabaseClient().rest("GET",
                        "app_update_manifests?select=version,manifest"
                                + "&published=eq.true&order=created_at.desc&limit=1",
                        null);
                prefs.edit().putLong(KEY_LAST_CHECK, now).apply();
                JSONArray rows = new JSONArray(body);
                if (rows.length() == 0) return;
                JSONObject row = rows.getJSONObject(0);
                final JSONObject manifest0 = row.optJSONObject("manifest");
                final JSONObject manifest = manifest0 == null ? new JSONObject() : manifest0;
                String version = manifest.optString("version",
                        row.optString("version", ""));
                String applied = prefs.getString(KEY_APPLIED,
                        FlakbatConfig.INTERNAL_VERSION);
                if (!version.isEmpty() && compareVersions(version, applied) > 0) {
                    manifest.put("version", version);
                    pendingManifest = manifest;
                    activity.runOnUiThread(() -> {
                        postNotification(activity, version);
                        showMandatoryDialog(activity, manifest);
                    });
                }
            } catch (Exception ignored) {
                prefs.edit().remove(KEY_LAST_CHECK).apply();
                // Offline / server hiccup: retry on next launch, never crash.
            } finally {
                checking = false;
            }
        });
    }

    private static void showMandatoryDialog(Activity activity, JSONObject manifest) {
        if (dialogShowing || activity.isFinishing()) return;
        String version = manifest.optString("version", "");
        boolean nativeRelease = manifest.optBoolean("native_release", false);
        String apkUrl = manifest.optString("apk_url", "");
        boolean needsApk = nativeRelease && !apkUrl.isEmpty();
        StringBuilder message = new StringBuilder();
        message.append("في تحديث جديد ").append(version)
                .append(" لازم يتثبت عشان تكمل.\n");
        JSONArray changelog = manifest.optJSONArray("changelog_ar");
        if (changelog != null) {
            for (int i = 0; i < changelog.length(); i++) {
                message.append("• ").append(changelog.optString(i)).append("\n");
            }
        }
        message.append(needsApk
                ? "\nالتحديث ده فيه تغييرات أساسية ومحتاج تنزيل النسخة الجديدة."
                : "\nتحديث داخلي صغير، هيتثبت من غير تنزيل التطبيق كله.");
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("تحديث FLAKBAT " + version)
                .setMessage(message.toString())
                .setCancelable(false)
                .setPositiveButton("تحديث الآن", null)
                .create();
        dialog.setCanceledOnTouchOutside(false);
        dialog.setOnDismissListener(d -> dialogShowing = false);
        dialog.show();
        dialogShowing = true;
        // Override click so the dialog can NEVER disappear until updated:
        // applying keeps it open with progress; failure keeps it open too.
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (needsApk) {
                activity.startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse(apkUrl)));
                Toast.makeText(activity,
                        "نزّل النسخة الجديدة وثبّتها، وبعدها التحديث هيختفي",
                        Toast.LENGTH_LONG).show();
                // Dialog stays: still not updated yet.
            } else {
                dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                        .setEnabled(false);
                dialog.setMessage("جارٍ تثبيت التحديث الداخلي...");
                applyDelta(activity, manifest, dialog);
            }
        });
    }

    private static void applyDelta(Activity activity, JSONObject manifest,
                                   AlertDialog dialog) {
        Executors.newSingleThreadExecutor().execute(() -> {
            try {
                String version = manifest.optString("version", "");
                File dir = new File(activity.getFilesDir(),
                        "flakbat_updates/" + version);
                if (!dir.exists()) dir.mkdirs();
                JSONArray files = manifest.optJSONArray("files");
                if (files != null) {
                    for (int i = 0; i < files.length(); i++) {
                        JSONObject f = files.getJSONObject(i);
                        String name = f.optString("name", "file" + i)
                                .replaceAll("[^A-Za-z0-9._-]", "_");
                        byte[] data;
                        if (f.has("content")) {
                            Object content = f.get("content");
                            data = (content instanceof String
                                    ? (String) content : content.toString())
                                    .getBytes(StandardCharsets.UTF_8);
                        } else if (!f.optString("url", "").isEmpty()) {
                            data = download(f.optString("url"));
                        } else {
                            continue;
                        }
                        String expectedSha = f.optString("sha256", "");
                        if (!expectedSha.isEmpty()
                                && !expectedSha.equalsIgnoreCase(sha256(data))) {
                            throw new IllegalStateException(
                                    "checksum mismatch: " + name);
                        }
                        try (FileOutputStream out = new FileOutputStream(
                                new File(dir, name))) {
                            out.write(data);
                        }
                    }
                }
                // Whole manifest kept for config/text overrides at runtime.
                try (FileOutputStream out = new FileOutputStream(
                        new File(dir, "manifest.json"))) {
                    out.write(manifest.toString()
                            .getBytes(StandardCharsets.UTF_8));
                }
                prefs(activity).edit()
                        .putString(KEY_APPLIED, version)
                        .putLong(KEY_LAST_CHECK, System.currentTimeMillis())
                        .apply();
                pendingManifest = null;
                activity.runOnUiThread(() -> {
                    cancelNotification(activity);
                    dialog.dismiss();
                    Toast.makeText(activity,
                            "تم التحديث لـ " + version + " من غير تنزيل APK",
                            Toast.LENGTH_LONG).show();
                });
            } catch (Exception e) {
                activity.runOnUiThread(() -> {
                    // Failure: dialog stays mandatory, user retries.
                    dialog.setMessage("التحديث ما كملش: " + e.getMessage()
                            + "\nاتأكد من النت ودوس تحديث الآن تاني.");
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                            .setEnabled(true);
                });
            }
        });
    }

    private static void postNotification(Context context, String version) {
        try {
            NotificationManager nm = (NotificationManager)
                    context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                nm.createNotificationChannel(new NotificationChannel(
                        "flakbat_updates", "تحديثات FLAKBAT",
                        NotificationManager.IMPORTANCE_HIGH));
            }
            Intent intent = context.getPackageManager()
                    .getLaunchIntentForPackage(context.getPackageName());
            PendingIntent pending = intent == null ? null
                    : PendingIntent.getActivity(context, 0, intent,
                            PendingIntent.FLAG_UPDATE_CURRENT
                                    | PendingIntent.FLAG_IMMUTABLE);
            nm.notify(NOTIFICATION_ID, new NotificationCompat.Builder(
                    context, "flakbat_updates")
                    .setSmallIcon(android.R.drawable.stat_sys_download_done)
                    .setContentTitle("تحديث FLAKBAT " + version)
                    .setContentText("في تحديث لازم يتثبت، دوس عشان تحدّث")
                    .setOngoing(true)
                    .setAutoCancel(false)
                    .setContentIntent(pending)
                    .build());
        } catch (Exception ignored) {
        }
    }

    private static void cancelNotification(Context context) {
        try {
            NotificationManager nm = (NotificationManager)
                    context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(NOTIFICATION_ID);
        } catch (Exception ignored) {
        }
    }

    private static byte[] download(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        try (InputStream in = c.getInputStream();
             java.io.ByteArrayOutputStream out =
                     new java.io.ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toByteArray();
        }
    }

    private static String sha256(byte[] data) throws Exception {
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(data);
        StringBuilder sb = new StringBuilder();
        for (byte b : hash) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    static int compareVersions(String a, String b) {
        String[] pa = a.split("\\."), pb = b.split("\\.");
        for (int i = 0; i < Math.max(pa.length, pb.length); i++) {
            int va = i < pa.length ? parseInt(pa[i]) : 0;
            int vb = i < pb.length ? parseInt(pb[i]) : 0;
            if (va != vb) return Integer.compare(va, vb);
        }
        return 0;
    }

    private static int parseInt(String s) {
        try {
            return Integer.parseInt(s.replaceAll("[^0-9].*", ""));
        } catch (Exception e) {
            return 0;
        }
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
