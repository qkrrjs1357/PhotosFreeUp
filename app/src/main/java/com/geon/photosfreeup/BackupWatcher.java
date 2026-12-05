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
 * 구글 포토 백업 완료 감지 — 평소에는 아무것도 확인하지 않음.
 *
 *  · 새 사진·영상이 생기면 감시 시작 (안드로이드가 알려 줌, 평소 비용 0)
 *  · 감시 중에는 1분마다 포토가 보낸 데이터 양 확인
 *  · 업로드가 멈추면(다음 확인에서 안 늘면) → 바로 공간 확보 실행 → 감시 종료
 *  · 15분 안에 업로드가 없으면(Wi-Fi 없음 등) 감시를 멈추고,
 *    Wi-Fi 연결/충전 시작 때 다시 감시
 *
 * '사용 정보 접근' 권한 필요. 포토가 보낸 데이터의 '양'만 보고 내용은 볼 수 없음.
 */
final class BackupWatcher {
    private BackupWatcher() {}

    private static final String PHOTOS = "com.google.android.apps.photos";
    private static final long MIN = 60_000L;
    private static final long UPLOAD_THRESHOLD = 300_000L; // 300KB 이상 늘면 업로드한 것으로 봄
    private static final long QUIET = 50_000L;             // 업로드 후 다음 확인에서 안 늘면 바로 백업 끝
    private static final long SESSION = 15 * MIN;          // 한 번 감시하는 최대 시간
    private static final long TICK = MIN;

    @SuppressWarnings("deprecation")
    static boolean hasUsageAccess(Context c) {
        AppOpsManager ao = (AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE);
        int mode = ao.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.getPackageName());
        return mode == AppOpsManager.MODE_ALLOWED;
    }

    private static boolean enabled(Context c) {
        return Prefs.trigBackup(c) && hasUsageAccess(c);
    }

    /** 고정된 시작 시점부터 포토가 보낸 총 바이트 (Wi-Fi + 모바일). 실패 시 -1. */
    static long photosTxBytes(Context c) {
        long now = System.currentTimeMillis();
        long start = Prefs.txStart(c);
        if (start == 0 || now - start > 10L * 24 * 60 * MIN) {
            // 기준 시점이 없거나 너무 오래되면 새로 잡음 (이번엔 비교 기준도 초기화).
            // 안드로이드 기록은 2시간 단위 묶음이라 묶음 경계에 맞춤.
            long twoH = 120 * MIN;
            start = ((now - twoH) / twoH) * twoH;
            Prefs.setTxStart(c, start);
            Prefs.setWatchTx(c, -1);
        }
        try {
            int uid = c.getPackageManager().getApplicationInfo(PHOTOS, 0).uid;
            NetworkStatsManager nsm = (NetworkStatsManager) c.getSystemService(Context.NETWORK_STATS_SERVICE);
            long total = 0;
            int[] types = {ConnectivityManager.TYPE_WIFI, ConnectivityManager.TYPE_MOBILE};
            for (int t : types) {
                try {
                    // 끝 시각을 넉넉히 잡아야 '진행 중인 묶음'까지 포함됨
                    NetworkStats ns = nsm.queryDetailsForUid(t, null, start, now + 24 * 60 * MIN, uid);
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

    /** 설정을 켜거나 끌 때. 켜면 기준값만 잡아 두고, 평소 감시는 하지 않음. */
    static void start(Context c) {
        if (!enabled(c)) {
            stopSession(c);
            return;
        }
        if (Prefs.watchTx(c) < 0) Prefs.setWatchTx(c, photosTxBytes(c));
        Triggers.scheduleMediaJob(c);
    }

    /** 새 사진·영상 생김 → 백업 대기 상태로 표시하고 감시 시작. */
    static void onNewMedia(Context c) {
        if (!enabled(c)) return;
        Prefs.setBackupPending(c, true);
        beginSession(c);
    }

    /** Wi-Fi 연결 / 충전 시작 → 아직 백업 안 끝난 사진이 있을 때만 다시 감시. */
    static void onConditionChanged(Context c) {
        if (!enabled(c) || !Prefs.backupPending(c)) return;
        if (System.currentTimeMillis() < Prefs.fastUntil(c)) return; // 이미 감시 중
        beginSession(c);
    }

    /** 테스트용: 지금 바로 한 번 확인하고 감시 시작. */
    static void checkNow(Context c) {
        if (!enabled(c)) return;
        beginSession(c);
    }

    private static void beginSession(Context c) {
        Prefs.setFastUntil(c, System.currentTimeMillis() + SESSION);
        tick(c);
    }

    static void tick(Context c) {
        if (!enabled(c)) { stopSession(c); return; }
        long now = System.currentTimeMillis();
        if (now >= Prefs.fastUntil(c)) { stopSession(c); return; } // 감시 시간 끝

        long tx = photosTxBytes(c);
        if (tx < 0) { schedule(c); return; }
        long prev = Prefs.watchTx(c);
        Prefs.setWatchTx(c, tx);
        Prefs.setWatchCheckedAt(c, now);

        FreeUpService s = FreeUpService.instance;
        boolean running = s != null && s.isRunning();
        if (running || prev < 0 || tx < prev) {
            // 실행 중이거나 비교 기준이 없음 → 기준만 갱신
            schedule(c);
            return;
        }

        if (tx - prev >= UPLOAD_THRESHOLD) {
            // 지난 확인 이후 업로드가 있었음
            Prefs.setUploading(c, true);
            Prefs.setLastUploadAt(c, now);
            Prefs.setBackupSeen(c, now);
            schedule(c);
        } else if (Prefs.uploading(c) && now - Prefs.lastUploadAt(c) >= QUIET) {
            // 업로드가 멈춤 → 백업 끝 → 실행하고 감시 종료
            Prefs.setUploading(c, false);
            Prefs.setBackupPending(c, false);
            stopSession(c);
            Triggers.request(c, "백업 완료");
        } else {
            schedule(c);
        }
    }

    private static PendingIntent pi(Context c) {
        Intent i = new Intent(c, AlarmReceiver.class).putExtra("backupTick", true);
        return PendingIntent.getBroadcast(c, 6, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static void schedule(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + TICK, pi(c));
    }

    static void stopSession(Context c) {
        Prefs.setFastUntil(c, 0);
        ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).cancel(pi(c));
    }

    static boolean watching(Context c) {
        return System.currentTimeMillis() < Prefs.fastUntil(c);
    }
}
