package com.geon.photosfreeup;

import android.app.AlarmManager;
import android.app.AppOpsManager;
import android.app.PendingIntent;
import android.app.usage.NetworkStats;
import android.app.usage.NetworkStatsManager;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.os.Process;

/**
 * 구글 포토의 업로드량(보낸 데이터)을 주기적으로 확인.
 * 업로드가 늘다가 4분 넘게 멈추면 "백업 끝남"으로 보고 실행 요청.
 * '사용 정보 접근' 권한 필요. 포토의 데이터 양만 보고, 내용은 볼 수 없음.
 */
final class BackupWatcher {
    private BackupWatcher() {}

    private static final String PHOTOS = "com.google.android.apps.photos";
    private static final long MIN = 60_000L;
    private static final long UPLOAD_THRESHOLD = 300_000L; // 300KB 이상 늘면 업로드 중으로 봄
    private static final long QUIET = 4 * MIN;             // 이만큼 조용하면 백업 끝
    private static final long FAST = 2 * MIN, SLOW = 15 * MIN;

    @SuppressWarnings("deprecation")
    static boolean hasUsageAccess(Context c) {
        AppOpsManager ao = (AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE);
        int mode = ao.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.getPackageName());
        return mode == AppOpsManager.MODE_ALLOWED;
    }

    /** 포토가 최근 이틀간 보낸 총 바이트 (Wi-Fi + 모바일). 실패 시 -1. */
    static long photosTxBytes(Context c) {
        try {
            int uid = c.getPackageManager().getApplicationInfo(PHOTOS, 0).uid;
            NetworkStatsManager nsm = (NetworkStatsManager) c.getSystemService(Context.NETWORK_STATS_SERVICE);
            long end = System.currentTimeMillis() + 60 * MIN, start = end - 49 * 60 * MIN;
            long total = 0;
            int[] types = {ConnectivityManager.TYPE_WIFI, ConnectivityManager.TYPE_MOBILE};
            for (int t : types) {
                try {
                    NetworkStats ns = nsm.queryDetailsForUid(t, null, start, end, uid);
                    NetworkStats.Bucket b = new NetworkStats.Bucket();
                    while (ns.hasNextBucket()) {
                        ns.getNextBucket(b);
                        total += b.getTxBytes();
                    }
                    ns.close();
                } catch (Exception ignored) {}
            }
            return total;
        } catch (Exception e) {
            return -1;
        }
    }

    static void start(Context c) {
        if (Prefs.trigBackup(c) && hasUsageAccess(c)) {
            Prefs.setWatchTx(c, photosTxBytes(c));
            schedule(c, SLOW);
        } else {
            cancel(c);
        }
    }

    static void tick(Context c) {
        if (!Prefs.trigBackup(c) || !hasUsageAccess(c)) { cancel(c); return; }
        long now = System.currentTimeMillis();
        long tx = photosTxBytes(c);
        if (tx < 0) { schedule(c, SLOW); return; }
        long prev = Prefs.watchTx(c);
        Prefs.setWatchTx(c, tx);
        Prefs.setWatchCheckedAt(c, now);

        FreeUpService s = FreeUpService.instance;
        boolean running = s != null && s.isRunning();
        // 방금 공간 확보를 했으면(포토를 열면서 생긴 통신) 무시
        if (running || now - Prefs.lastRun(c) < 6 * MIN || prev <= 0) {
            Prefs.setUploading(c, false);
            schedule(c, prev <= 0 ? FAST : SLOW);
            return;
        }

        if (tx - prev >= UPLOAD_THRESHOLD) {
            // 업로드 중
            Prefs.setUploading(c, true);
            Prefs.setLastUploadAt(c, now);
            Prefs.setBackupSeen(c, now);
            schedule(c, FAST);
        } else if (Prefs.uploading(c) && now - Prefs.lastUploadAt(c) >= QUIET) {
            // 업로드가 멈춤 → 백업 끝
            Prefs.setUploading(c, false);
            Triggers.request(c, "백업 완료");
            schedule(c, SLOW);
        } else {
            schedule(c, Prefs.uploading(c) ? FAST : SLOW);
        }
    }

    private static PendingIntent pi(Context c) {
        Intent i = new Intent(c, AlarmReceiver.class).putExtra("backupTick", true);
        return PendingIntent.getBroadcast(c, 6, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static void schedule(Context c, long delay) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + delay, pi(c));
    }

    static void cancel(Context c) {
        ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).cancel(pi(c));
    }
}
