package org.openenroth.game;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Arrays;
import java.util.HashSet;
import java.util.regex.Pattern;

final class GameUpdater {
    private static final String PROJECT = "yakalmighty/Might-and-Magic-7-Duo";
    private static final String LATEST = "https://api.github.com/repos/" + PROJECT + "/releases/latest";
    private static final Pattern VERSION = Pattern.compile("[0-9]{1,8}\\.[0-9]{1,8}\\.[0-9]{1,8}");
    private static final int MAX_APK = 128 * 1024 * 1024;
    private static final String LOG_TAG = "MM7DUpdate";

    private final Activity activity;
    private boolean busy;
    private boolean waitingForInstallPermission;

    GameUpdater(Activity activity) {
        this.activity = activity;
    }

    void check() {
        if (busy) return;
        AlertDialog progress = startWork("Checking GitHub for updates…");
        new Thread(() -> {
            try {
                PackageInfo installed = activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0);
                Release release = findUpdate(installed.versionName);
                completeWork(progress, () -> {
                    if (release == null) {
                        showMessage("You’re up to date", "Installed version " + installed.versionName
                                + " is current.");
                    } else {
                        new AlertDialog.Builder(activity)
                                .setTitle("Update available")
                                .setMessage("Version " + release.version + " is available. Download and install it?")
                                .setNegativeButton("Cancel", null)
                                .setPositiveButton("Download update", (dialog, button) -> download(release))
                                .show();
                    }
                });
            } catch (Exception exception) {
                Log.w(LOG_TAG, "Update check failed", exception);
                completeWork(progress, () -> showMessage("Could not check for updates",
                        "Check your connection and try again."));
            }
        }, "MM7D update check").start();
    }

    private static Release findUpdate(String installed) throws Exception {
        HttpURLConnection connection = connect(LATEST, false);
        JSONObject release;
        try (InputStream input = connection.getInputStream()) {
            ByteArrayOutputStream data = new ByteArrayOutputStream();
            transfer(input, data, 256 * 1024);
            release = new JSONObject(data.toString("UTF-8"));
        } finally {
            connection.disconnect();
        }

        String tag = release.getString("tag_name");
        if (!tag.startsWith("v") || !VERSION.matcher(tag.substring(1)).matches()
                || installed == null || !VERSION.matcher(installed).matches()) {
            throw new IOException("Unsupported release version");
        }
        String version = tag.substring(1);
        if (compareVersions(version, installed) <= 0) return null;

        String name = "Might-and-Magic-7D-" + version + "-arm64.apk";
        String url = "https://github.com/" + PROJECT + "/releases/download/" + tag + "/" + name;
        JSONArray assets = release.getJSONArray("assets");
        for (int i = 0; i < assets.length(); i++) {
            JSONObject asset = assets.getJSONObject(i);
            if (name.equals(asset.optString("name")) && url.equals(asset.optString("browser_download_url"))) {
                long size = asset.getLong("size");
                if (size <= 0 || size > MAX_APK) throw new IOException("Invalid APK size");
                return new Release(version, url, size);
            }
        }
        throw new IOException("No ARM64 APK in the latest release");
    }

    private static int compareVersions(String first, String second) {
        String[] a = first.split("\\.");
        String[] b = second.split("\\.");
        for (int i = 0; i < a.length; i++) {
            int order = Integer.compare(Integer.parseInt(a[i]), Integer.parseInt(b[i]));
            if (order != 0) return order;
        }
        return 0;
    }

    private void download(Release release) {
        if (busy) return;
        AlertDialog progress = startWork("Downloading version " + release.version + "…");
        new Thread(() -> {
            File partial = null;
            try {
                partial = File.createTempFile("mm7d-update-", ".apk", activity.getCacheDir());
                HttpURLConnection connection = connect(release.url, true);
                try (InputStream input = connection.getInputStream();
                     FileOutputStream output = new FileOutputStream(partial)) {
                    if (transfer(input, output, release.size) != release.size) {
                        throw new IOException("Incomplete APK download");
                    }
                    output.getFD().sync();
                } finally {
                    connection.disconnect();
                }
                verifyApk(partial, release.version);
                if (!partial.renameTo(UpdateApkProvider.cachedApk(activity))) {
                    throw new IOException("Could not finish saving the update");
                }
                completeWork(progress, this::requestInstall);
            } catch (Exception exception) {
                Log.w(LOG_TAG, "Update download or verification failed", exception);
                completeWork(progress, () -> showMessage("Could not prepare the update",
                        "The download could not be verified or saved. Try checking again."));
            } finally {
                if (partial != null) partial.delete();
            }
        }, "MM7D update download").start();
    }

    @SuppressWarnings("deprecation")
    private void verifyApk(File file, String version) throws Exception {
        PackageManager manager = activity.getPackageManager();
        int flags = Build.VERSION.SDK_INT >= 28 ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
        PackageInfo current = manager.getPackageInfo(activity.getPackageName(), flags);
        PackageInfo update = manager.getPackageArchiveInfo(file.getAbsolutePath(), flags);
        if (update == null || !current.packageName.equals(update.packageName)
                || !version.equals(update.versionName) || versionCode(update) <= versionCode(current)) {
            throw new IOException("APK package or version does not match the update");
        }
        Signature[] installed = signers(current);
        Signature[] downloaded = signers(update);
        if (installed == null || installed.length == 0 || downloaded == null
                || !new HashSet<>(Arrays.asList(installed)).equals(new HashSet<>(Arrays.asList(downloaded)))) {
            throw new IOException("APK signing certificate does not match the installed game");
        }
    }

    @SuppressWarnings("deprecation")
    private static Signature[] signers(PackageInfo info) {
        if (Build.VERSION.SDK_INT < 28) return info.signatures;
        return info.signingInfo == null ? null : info.signingInfo.getApkContentsSigners();
    }

    @SuppressWarnings("deprecation")
    private static long versionCode(PackageInfo info) {
        return Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
    }

    private void requestInstall() {
        if (Build.VERSION.SDK_INT >= 26 && !activity.getPackageManager().canRequestPackageInstalls()) {
            new AlertDialog.Builder(activity)
                    .setTitle("Allow Android installation")
                    .setMessage("Allow installs from Might and Magic 7D in Android settings, then return to finish.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Open settings", (dialog, button) -> {
                        try {
                            Intent settings = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                    Uri.parse("package:" + activity.getPackageName()));
                            waitingForInstallPermission = true;
                            activity.startActivity(settings);
                        } catch (ActivityNotFoundException | SecurityException exception) {
                            waitingForInstallPermission = false;
                            showMessage("Cannot open installation settings",
                                    "You can install the APK manually from GitHub.");
                        }
                    })
                    .show();
            return;
        }
        openInstaller();
    }

    void onResume() {
        if (!waitingForInstallPermission) return;
        waitingForInstallPermission = false;
        if (Build.VERSION.SDK_INT >= 26 && activity.getPackageManager().canRequestPackageInstalls()) {
            openInstaller();
        }
    }

    private void openInstaller() {
        if (!UpdateApkProvider.cachedApk(activity).isFile()) {
            showMessage("Update file unavailable", "Check for updates again to download the APK.");
            return;
        }
        Uri uri = UpdateApkProvider.uri(activity);
        Intent installer = new Intent(Intent.ACTION_INSTALL_PACKAGE, uri);
        installer.setClipData(ClipData.newRawUri("Might and Magic 7D update", uri));
        installer.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            activity.startActivity(installer);
        } catch (ActivityNotFoundException | SecurityException exception) {
            showMessage("Could not open Android’s installer", "You can install the APK manually from GitHub.");
        }
    }

    private AlertDialog startWork(String message) {
        busy = true;
        return new AlertDialog.Builder(activity).setMessage(message).setCancelable(false).show();
    }

    private void completeWork(AlertDialog dialog, Runnable result) {
        activity.runOnUiThread(() -> {
            busy = false;
            if (activity.isFinishing() || activity.isDestroyed()) return;
            dialog.dismiss();
            result.run();
        });
    }

    private void showMessage(String title, String message) {
        new AlertDialog.Builder(activity).setTitle(title).setMessage(message)
                .setPositiveButton("OK", null).show();
    }

    private static HttpURLConnection connect(String address, boolean asset) throws IOException {
        URL url = new URL(address);
        for (int attempt = 0; attempt < 5; attempt++) {
            String host = url.getHost();
            boolean allowed = asset
                    ? host.equals("github.com") || host.equals("release-assets.githubusercontent.com")
                            || host.equals("objects.githubusercontent.com")
                    : host.equals("api.github.com");
            if (!allowed || !"https".equals(url.getProtocol()) || url.getUserInfo() != null
                    || (url.getPort() != -1 && url.getPort() != 443)) {
                throw new IOException("Unexpected GitHub download address");
            }
            HttpURLConnection connection = (HttpURLConnection) url.openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(20000);
            connection.setRequestProperty("User-Agent", "Might-and-Magic-7D");
            connection.setRequestProperty("Accept", asset ? "application/octet-stream" : "application/vnd.github+json");
            boolean keep = false;
            try {
                int status = connection.getResponseCode();
                if (status == HttpURLConnection.HTTP_OK) {
                    keep = true;
                    return connection;
                }
                String next = connection.getHeaderField("Location");
                if (!asset || status < 300 || status >= 400 || next == null) {
                    throw new IOException("GitHub returned HTTP " + status);
                }
                url = new URL(url, next);
            } finally {
                if (!keep) connection.disconnect();
            }
        }
        throw new IOException("Too many GitHub redirects");
    }

    private static long transfer(InputStream input, OutputStream output, long limit) throws IOException {
        byte[] buffer = new byte[32 * 1024];
        long total = 0;
        int count;
        while ((count = input.read(buffer)) != -1) {
            total += count;
            if (total > limit) throw new IOException("Download exceeded expected size");
            output.write(buffer, 0, count);
        }
        return total;
    }

    private static final class Release {
        final String version;
        final String url;
        final long size;

        Release(String version, String url, long size) {
            this.version = version;
            this.url = url;
            this.size = size;
        }
    }
}
