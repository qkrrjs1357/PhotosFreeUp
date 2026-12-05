package com.geon.photosfreeup;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.provider.MediaStore;
import android.provider.Settings;

/** 자동 감지 트리거: 백업 완료 알림 / 새 사진·영상 / 공간 부족. */
final class Triggers {
    private Triggers() {}

    private static final int JOB_MEDIA = 11;
    private static final long MIN = 60_000L;

    /** 감지된 이벤트로 실행 요청 (조건은 Scheduler.tryRunPending 에서 적용). */
    static void request(Context c, String reason) {
        FreeUpService s = FreeUpService.instance;
        if (s != null && s.isRunning()) return;
        if (System.currentTimeMillis() - Prefs.lastRun(c) < 3 * MIN) return; // 방금 실행함
        Prefs.setPendingReason(c, reason);
        Prefs.setPending(c, true);
        Scheduler.tryRunPending(c);
    }

    // ───── 1. 백업 알림 감지 ─────
    static boolean notifAccessGranted(Context c) {
        String s = Settings.Secure.getString(c.getContentResolver(), "enabled_notification_listeners");
        return s != null && s.contains(c.getPackageName());
    }

    // ───── 2. 새 사진·영상 감지 ─────
    static void scheduleMediaJob(Context c) {
        JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (!Prefs.trigMedia(c) && !Prefs.trigBackup(c)) {
            js.cancel(JOB_MEDIA);
            return;
        }
        JobInfo.Builder b = new JobInfo.Builder(JOB_MEDIA, new ComponentName(c, MediaJobService.class));
        b.addTriggerContentUri(new JobInfo.TriggerContentUri(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI, JobInfo.TriggerContentUri.FLAG_NOTIFY_FOR_DESCENDANTS));
        b.addTriggerContentUri(new JobInfo.TriggerContentUri(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI, JobInfo.TriggerContentUri.FLAG_NOTIFY_FOR_DESCENDANTS));
        b.setTriggerContentUpdateDelay(10_000);
        b.setTriggerContentMaxDelay(60_000);
        js.schedule(b.build());
    }

    /** 새 미디어가 생김: 마지막 변화로부터 N분 뒤 실행 예약 (계속 찍으면 계속 미뤄짐). */
    static void onMediaChanged(Context c) {
        Prefs.setLastMediaSeen(c, System.currentTimeMillis());
        FreeUpService s = FreeUpService.instance;
        if (s != null && s.isRunning()) return;                          // 공간 확보 중 삭제로 생긴 변화
        // 백업 감시는 항상 시작 (업로드가 실제로 있어야만 실행되므로 헛실행 없음)
        BackupWatcher.onNewMedia(c);
        if (!Prefs.trigMedia(c)) return;
        if (System.currentTimeMillis() - Prefs.lastRun(c) < 3 * MIN) return;
        Prefs.setLastMediaSeen(c, System.currentTimeMillis());
        alarm(c, 4, "media", Prefs.mediaDelayMin(c) * MIN);
    }

    // ───── 3. 공간 부족 감시 ─────
    static void checkLowSpace(Context c) {
        if (!Prefs.trigLow(c)) return;
        long free = Scheduler.freeBytes();
        long limit = (long) (Prefs.trigLowGb(c) * 1e9);
        long now = System.currentTimeMillis();
        if (free < limit && now - Prefs.lastLowTrigger(c) > 6 * 60 * MIN) {
            Prefs.setLastLowTrigger(c, now);
            request(c, "공간 부족");
        }
    }

    /** 30분마다 공간 확인. */
    static void scheduleLowCheck(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        PendingIntent pi = pending(c, 5, "lowCheck");
        am.cancel(pi);
        if (Prefs.trigLow(c)) {
            am.setInexactRepeating(AlarmManager.RTC, System.currentTimeMillis() + 30 * MIN, 30 * MIN, pi);
        }
    }

    static void setupAll(Context c) {
        scheduleMediaJob(c);
        scheduleLowCheck(c);
        BackupWatcher.start(c);
    }

    private static PendingIntent pending(Context c, int code, String extra) {
        Intent i = new Intent(c, AlarmReceiver.class).putExtra(extra, true);
        return PendingIntent.getBroadcast(c, code, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static void alarm(Context c, int code, String extra, long delay) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + delay, pending(c, code, extra));
    }
}
