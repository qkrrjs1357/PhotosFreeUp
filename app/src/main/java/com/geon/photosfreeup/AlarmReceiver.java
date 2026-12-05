package com.geon.photosfreeup;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** 예약 시각 도달: '밀린 실행'으로 표시하고, 가능하면 바로 실행. */
public class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        if (intent.getBooleanExtra("backupTick", false)) {
            BackupWatcher.tick(c);
            return;
        }
        if (intent.getBooleanExtra("media", false)) {
            Triggers.request(c, "새 사진");
            return;
        }
        if (intent.getBooleanExtra("lowCheck", false)) {
            Triggers.checkLowSpace(c);
            return;
        }
        if (intent.getBooleanExtra("updateCheck", false)) {
            Updater.autoCheck(c);
            return;
        }
        Prefs.setPending(c, true);
        Prefs.setPendingReason(c, intent.getBooleanExtra("retry", false) ? "재시도" : "예약");
        if (!intent.getBooleanExtra("retry", false)) {
            // 정규 회차: 재시도 횟수 초기화하고 다음 회차 예약
            Prefs.setRetryCount(c, 0);
            Prefs.setAnchor(c, System.currentTimeMillis());
            Scheduler.schedule(c);
        }
        Scheduler.tryRunPending(c);
    }
}
