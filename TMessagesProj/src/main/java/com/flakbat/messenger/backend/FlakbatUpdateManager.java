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
import android.provider.Settings;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.app.NotificationCompat;
import androidx.core.content.FileProvider;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.concurrent.Executors;

/**
 * FLAKBAT true in-app updates.
 *
 * Small changes (config/texts/colors/features/assets) ship as a DELTA:
 * only the changed files in the manifest are downloaded inside the app
 * (KBs, with progress), verified by SHA-256, applied, and the app
 * restarts itself. No browser, no full re-download.
 *
 * Only a change to compiled native/Java code needs a new APK. Even then
 * the APK is downloaded INSIDE the app with progress and handed to the
 * Android installer directly - never a browser link. Manifest must give
 * a direct .apk URL in apk_url for that rare case.
 *
 * The dialog is mandatory: not cancelable, no "later", re-shows on every
 * launch/resume until the update is applied, plus an ongoing notification.
 */
public final class FlakbatUpdateManager {
    private static final String PREFS = "flakbat_updates";
    private static final String KEY_APPLIED = "applied_version";
    private static final int NOTIFICATION_ID = 9101;
    private static volatile boolean checking;
    private static volatile boolean dialogShowing;
    private static volatile boolean applying;
    private static volatile JSONObject pendingManifest;

    private FlakbatUpdateManager() {}

    public static void checkOnLaunch(Activity activity) {
        if (activity == null || activity.isFinishing()) return;
        if (pendingManifest != null && !dialogShowing && !applying) {
            showMandatoryDialog(activity, pendingManifest);
            return;
        }
        if (checking || applying) return;
        checking = true;
        Executors.newSingleThreadExecutor().execute(() -> {
            try {
                String body = new SupabaseClient().rest("GET",
                        "app_update_manifests?select=version,manifest"
                                + "&published=eq.true&order=created_at.desc&limit=1",
                        null);
                JSONArray rows = new JSONArray(body);
                if (rows.length() == 0) return;
                JSONObject row = rows.getJSONObject(0);
                JSONObject manifest = row.optJSONObject("manifest");
                if (manifest == null) manifest = new JSONObject();
                String version = manifest.optString("version",
                        row.optString("version", ""));
                String applied = prefs(activity).getString(KEY_APPLIED,
                        FlakbatConfig.INTERNAL_VERSION);
                // Never go backwards from the compiled-in version.
                if (compareVersions(FlakbatConfig.INTERNAL_VERSION, applied) > 0) {
                    applied = FlakbatConfig.INTERNAL_VERSION;
                }
                if (!version.isEmpty() && compareVersions(version, applied) > 0) {
                    manifest.put("version", version);
                    pendingManifest = manifest;
                    final JSONObject m = manifest;
                    activity.runOnUiThread(() -> {
                        postNotification(activity, version);
                        showMandatoryDialog(activity, m);
                    });
                }
            } catch (Exception ignored) {
                // Offline: retry next launch/resume, never crash.
            } finally {
                checking = false;
            }
        });
    }

    private static long manifestSize(JSONObject manifest, boolean needsApk) {
        if (needsApk) return manifest.optLong("apk_size_bytes", 0);
        long total = manifest.optLong("total_size_bytes", 0);
        if (total > 0) return total;
        JSONArray files = manifest.optJSONArray("files");
        if (files != null) {
            for (int i = 0; i < files.length(); i++) {
                JSONObject f = files.optJSONObject(i);
                if (f != null) total += f.optLong("size_bytes", 0);
            }
        }
        return total;
    }

    private static String humanSize(long bytes) {
        if (bytes <= 0) return "";
        if (bytes < 1024) return bytes + " بايت";
        if (bytes < 1024 * 1024) return (bytes / 1024) + " كيلوبايت";
        return String.format(java.util.Locale.US, "%.1f ميجا",
                bytes / 1048576.0);
    }

    private static void showMandatoryDialog(Activity activity, JSONObject manifest) {
        if (dialogShowing || activity.isFinishing()) return;
        String version = manifest.optString("version", "");
        boolean nativeRelease = manifest.optBoolean("native_release", false);
        String apkUrl = manifest.optString("apk_url", "");
        // Native only if a DIRECT apk file URL is provided.
        boolean needsApk = nativeRelease && apkUrl.endsWith(".apk");
        long size = manifestSize(manifest, needsApk);

        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * activity.getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad / 2, pad, 0);
        TextView msg = new TextView(activity);
        StringBuilder text = new StringBuilder();
        text.append("في تحديث جديد ").append(version)
                .append(" لازم يتثبت عشان تكمل.\n");
        JSONArray changelog = manifest.optJSONArray("changelog_ar");
        if (changelog != null) {
            for (int i = 0; i < changelog.length(); i++) {
                text.append("• ").append(changelog.optString(i)).append("\n");
            }
        }
        text.append(needsApk
                ? "\nالتحديث ده فيه كود أساسي جديد، هيتنزّل جوه التطبيق نفسه"
                        + (size > 0 ? " (حجمه " + humanSize(size) + ")" : "")
                        + " وهيتثبت من غير متصفح."
                : "\nتحديث داخلي صغير"
                        + (size > 0 ? " حجمه " + humanSize(size) + " بس" : "")
                        + "، هيتنزّل جوه التطبيق ويتطبق على طول من غير ما تنزّل التطبيق كله.");
        msg.setText(text.toString());
        box.addView(msg);
        ProgressBar progress = new ProgressBar(activity, null,
                android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.setVisibility(View.GONE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = pad / 2;
        progress.setLayoutParams(lp);
        box.addView(progress);
        TextView percent = new TextView(activity);
        percent.setVisibility(View.GONE);
        box.addView(percent);

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("تحديث FLAKBAT " + version)
                .setView(box)
                .setCancelable(false)
                .setPositiveButton("تحديث الآن", null)
                .create();
        dialog.setCanceledOnTouchOutside(false);
        dialog.setOnDismissListener(d -> dialogShowing = false);
        dialog.show();
        dialogShowing = true;
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (applying) return;
            applying = true;
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
            progress.setVisibility(View.VISIBLE);
            percent.setVisibility(View.VISIBLE);
            percent.setText("جارٍ التنزيل جوه التطبيق... 0%");
            if (needsApk) {
                downloadAndInstallApk(activity, manifest, dialog, progress, percent, msg);
            } else {
                applyDelta(activity, manifest, dialog, progress, percent, msg);
            }
        });
    }

    private interface ProgressSink {
        void onProgress(long done, long total);
    }

    private static void reportProgress(Activity activity, ProgressBar bar,
                                       TextView percent, long done, long total) {
        activity.runOnUiThread(() -> {
            if (total > 0) {
                int p = (int) Math.min(100, done * 100 / total);
                bar.setIndeterminate(false);
                bar.setProgress(p);
                percent.setText("جارٍ التنزيل جوه التطبيق... " + p + "%"
                        + " (" + humanSize(done) + " من " + humanSize(total) + ")");
            } else {
                bar.setIndeterminate(true);
                percent.setText("جارٍ التنزيل جوه التطبيق... " + humanSize(done));
            }
        });
    }

    /** Stream a URL to a file with progress; returns SHA-256 hex. */
    private static String downloadToFile(String url, File out, long baseDone,
                                         long total, Activity activity,
                                         ProgressBar bar, TextView percent)
            throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(60000);
        c.setInstanceFollowRedirects(true);
        long length = c.getContentLengthLong();
        long effectiveTotal = total > 0 ? total
                : (length > 0 ? baseDone + length : 0);
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        long done = baseDone;
        try (InputStream in = c.getInputStream();
             FileOutputStream fos = new FileOutputStream(out)) {
            byte[] buf = new byte[65536];
            int n;
            long lastReport = 0;
            while ((n = in.read(buf)) > 0) {
                fos.write(buf, 0, n);
                digest.update(buf, 0, n);
                done += n;
                if (done - lastReport > 65536) {
                    lastReport = done;
                    reportProgress(activity, bar, percent, done, effectiveTotal);
                }
            }
        }
        reportProgress(activity, bar, percent, done, effectiveTotal);
        StringBuilder sb = new StringBuilder();
        for (byte b : digest.digest()) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    private static void applyDelta(Activity activity, JSONObject manifest,
                                   AlertDialog dialog, ProgressBar bar,
                                   TextView percent, TextView msg) {
        Executors.newSingleThreadExecutor().execute(() -> {
            try {
                String version = manifest.optString("version", "");
                File dir = new File(activity.getFilesDir(),
                        "flakbat_updates/" + version);
                if (!dir.exists()) dir.mkdirs();
                JSONArray files = manifest.optJSONArray("files");
                long total = manifestSize(manifest, false);
                long done = 0;
                if (files != null) {
                    for (int i = 0; i < files.length(); i++) {
                        JSONObject f = files.getJSONObject(i);
                        String name = f.optString("name", "file" + i)
                                .replaceAll("[^A-Za-z0-9._/-]", "_")
                                .replace("..", "_");
                        File target = new File(dir, name);
                        if (target.getParentFile() != null) {
                            target.getParentFile().mkdirs();
                        }
                        String sha;
                        if (f.has("content")) {
                            Object content = f.get("content");
                            byte[] data = (content instanceof String
                                    ? (String) content : content.toString())
                                    .getBytes(StandardCharsets.UTF_8);
                            try (FileOutputStream out = new FileOutputStream(target)) {
                                out.write(data);
                            }
                            sha = sha256(data);
                            done += data.length;
                            reportProgress(activity, bar, percent, done,
                                    total > 0 ? total : done);
                        } else if (!f.optString("url", "").isEmpty()) {
                            sha = downloadToFile(f.optString("url"), target,
                                    done, total, activity, bar, percent);
                            done += target.length();
                        } else {
                            continue;
                        }
                        String expected = f.optString("sha256", "");
                        if (!expected.isEmpty() && !expected.equalsIgnoreCase(sha)) {
                            throw new IllegalStateException(
                                    "الملف " + name + " وصل تالف، جرّب تاني");
                        }
                    }
                }
                // Manifest (incl. remote config overrides) kept for runtime.
                try (FileOutputStream out = new FileOutputStream(
                        new File(dir, "manifest.json"))) {
                    out.write(manifest.toString().getBytes(StandardCharsets.UTF_8));
                }
                prefs(activity).edit().putString(KEY_APPLIED, version).apply();
                pendingManifest = null;
                applying = false;
                activity.runOnUiThread(() -> {
                    cancelNotification(activity);
                    dialog.dismiss();
                    Toast.makeText(activity,
                            "تم التحديث لـ " + version + " جوه التطبيق، جارٍ إعادة التشغيل",
                            Toast.LENGTH_LONG).show();
                    restartApp(activity);
                });
            } catch (Exception e) {
                applying = false;
                activity.runOnUiThread(() -> {
                    msg.setText("التحديث ما كملش: " + e.getMessage()
                            + "\nاتأكد من النت ودوس تحديث الآن تاني.");
                    percent.setVisibility(View.GONE);
                    bar.setVisibility(View.GONE);
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                });
            }
        });
    }

    private static void downloadAndInstallApk(Activity activity, JSONObject manifest,
                                              AlertDialog dialog, ProgressBar bar,
                                              TextView percent, TextView msg) {
        Executors.newSingleThreadExecutor().execute(() -> {
            try {
                String version = manifest.optString("version", "");
                File apk = new File(activity.getCacheDir(),
                        "flakbat-update-" + version + ".apk");
                long total = manifest.optLong("apk_size_bytes", 0);
                String sha = downloadToFile(manifest.optString("apk_url"), apk,
                        0, total, activity, bar, percent);
                String expected = manifest.optString("apk_sha256", "");
                if (!expected.isEmpty() && !expected.equalsIgnoreCase(sha)) {
                    throw new IllegalStateException("النسخة وصلت تالفة، جرّب تاني");
                }
                applying = false;
                activity.runOnUiThread(() -> {
                    percent.setText("خلص التنزيل، جارٍ التثبيت...");
                    installApk(activity, apk, msg, dialog);
                });
            } catch (Exception e) {
                applying = false;
                activity.runOnUiThread(() -> {
                    msg.setText("التنزيل ما كملش: " + e.getMessage()
                            + "\nاتأكد من النت ودوس تحديث الآن تاني.");
                    percent.setVisibility(View.GONE);
                    bar.setVisibility(View.GONE);
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                });
            }
        });
    }

    private static void installApk(Activity activity, File apk,
                                   TextView msg, AlertDialog dialog) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                    && !activity.getPackageManager().canRequestPackageInstalls()) {
                msg.setText("اسمح لـ FLAKBAT بتثبيت التحديثات من الإعدادات، "
                        + "وبعدين ارجع ودوس تحديث الآن.");
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                activity.startActivity(new Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + activity.getPackageName())));
                return;
            }
            Uri uri = FileProvider.getUriForFile(activity,
                    activity.getPackageName() + ".provider", apk);
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri,
                    "application/vnd.android.package-archive");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_ACTIVITY_NEW_TASK);
            activity.startActivity(intent);
            // Dialog stays until the new version actually launches.
        } catch (Exception e) {
            msg.setText("التثبيت ما بدأش: " + e.getMessage());
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
        }
    }

    private static void restartApp(Activity activity) {
        try {
            Intent intent = activity.getPackageManager()
                    .getLaunchIntentForPackage(activity.getPackageName());
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                activity.startActivity(intent);
            }
            activity.finishAffinity();
        } catch (Exception ignored) {
        }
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
                    .setContentText("في تحديث لازم يتثبت جوه التطبيق، دوس عشان تحدّث")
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
