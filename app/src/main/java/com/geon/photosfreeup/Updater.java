package com.geon.photosfreeup;

import android.os.Handler;
import android.os.Looper;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.os.Build;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** GitHub 릴리스에서 새 버전을 확인하고 받아서 설치. */
final class Updater {
    private Updater() {}

    private static volatile boolean busy;

    /** 자동 업데이트: 새 버전이 있으면 받아서 설치 확인 창을 띄움(화면 사용 중일 때). 아니면 알림. */
    static void autoCheck(Context c) {
        if (!Prefs.autoUpdate(c) || busy) return;
        check(c, (latest, notes, err) -> {
            int cur = currentVersion(c);
            if (err != null || latest <= cur) return;
            boolean canPrompt = Scheduler.screenReady(c)
                    && c.getPackageManager().canRequestPackageInstalls()
                    && Prefs.declinedVersion(c) != latest
                    && (FreeUpService.instance == null || !FreeUpService.instance.isRunning());
            if (canPrompt) {
                busy = true;
                Prefs.setPromptedVersion(c, latest);
                downloadAndInstall(c, new ProgressCb() {
                    @Override public void progress(String m) {}
                    @Override public void error(String m) { busy = false; Notify.show(c, "자동 업데이트 실패", m); }
                });
                MAIN.postDelayed(() -> busy = false, 120_000);
            } else {
                Notify.showUpdate(c, latest);
            }
        });
    }

    private static final String API =
            "https://api.github.com/repos/qkrrjs1357/PhotosFreeUp/releases/latest";
    private static final String APK =
            "https://github.com/qkrrjs1357/PhotosFreeUp/releases/latest/download/PhotosFreeUp.apk";

    interface CheckCb { void done(int latest, String notes, String error); }
    interface ProgressCb { void progress(String msg); void error(String msg); }

    @SuppressWarnings("deprecation")
    static int currentVersion(Context c) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return Build.VERSION.SDK_INT >= 28 ? (int) pi.getLongVersionCode() : pi.versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    private static HttpURLConnection open(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", "PhotosFreeUp");
        return c;
    }

    /** 최신 릴리스 번호 확인 (태그 v1.N 의 N). */
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    static void check(Context a, CheckCb cb) {
        new Thread(() -> {
            try {
                HttpURLConnection c = open(API);
                c.setRequestProperty("Accept", "application/vnd.github+json");
                InputStream in = c.getInputStream();
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
                in.close();
                JSONObject o = new JSONObject(bo.toString("UTF-8"));
                String tag = o.getString("tag_name");
                int latest = Integer.parseInt(tag.substring(tag.lastIndexOf('.') + 1));
                String notes = o.optString("body", "");
                int cut = notes.indexOf("Co-Authored-By");
                if (cut >= 0) notes = notes.substring(0, cut);
                notes = notes.trim();
                final String fNotes = notes;
                MAIN.post(() -> cb.done(latest, fNotes, null));
            } catch (Exception e) {
                MAIN.post(() -> cb.done(0, null, "확인 실패: " + e.getMessage()));
            }
        }).start();
    }

    /** APK를 받아 PackageInstaller로 설치 요청. 사용자에게 '업데이트' 확인 창이 뜸. */
    static void downloadAndInstall(Context a, ProgressCb cb) {
        new Thread(() -> {
            try {
                MAIN.post(() -> cb.progress("다운로드 중…"));
                HttpURLConnection c = open(APK);
                int total = c.getContentLength();
                InputStream in = c.getInputStream();

                PackageInstaller pi = a.getPackageManager().getPackageInstaller();
                PackageInstaller.SessionParams params =
                        new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                params.setAppPackageName(a.getPackageName());
                int id = pi.createSession(params);
                PackageInstaller.Session s = pi.openSession(id);
                OutputStream out = s.openWrite("update.apk", 0, total > 0 ? total : -1);
                byte[] buf = new byte[65536];
                int n;
                long done = 0;
                long lastUi = 0;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    done += n;
                    long now = System.currentTimeMillis();
                    if (total > 0 && now - lastUi > 300) {
                        lastUi = now;
                        int pct = (int) (done * 100 / total);
                        MAIN.post(() -> cb.progress("다운로드 중… " + pct + "%"));
                    }
                }
                s.fsync(out);
                out.close();
                in.close();

                MAIN.post(() -> cb.progress("설치 준비 중…"));
                Intent i = new Intent(a, InstallReceiver.class);
                int flags = PendingIntent.FLAG_UPDATE_CURRENT
                        | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
                PendingIntent pend = PendingIntent.getBroadcast(a, 7, i, flags);
                s.commit(pend.getIntentSender());
                s.close();
            } catch (Exception e) {
                MAIN.post(() -> cb.error("업데이트 실패: " + e.getMessage()));
            }
        }).start();
    }
}
