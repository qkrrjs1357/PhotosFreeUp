package com.geon.photosfreeup;

import android.app.Notification;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.Locale;

/**
 * 구글 포토의 백업 알림만 지켜봄. "백업 중" 알림이 사라지거나 "백업 완료"가 뜨면
 * 2분 뒤 공간 확보 실행. 다른 앱 알림 내용은 보지도 저장하지도 않음.
 */
public class PhotosNotifListener extends NotificationListenerService {

    private static final String PHOTOS = "com.google.android.apps.photos";
    private static final long SETTLE = 2 * 60_000L;

    private boolean backingUp;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable fire = () -> {
        if (!backingUp) Triggers.request(this, "백업 완료");
    };

    @Override public void onListenerConnected() { evaluate(false); }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (PHOTOS.equals(sbn.getPackageName())) evaluate(false);
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        if (PHOTOS.equals(sbn.getPackageName())) evaluate(true);
    }

    private void evaluate(boolean removal) {
        if (!Prefs.trigBackup(this)) return;
        StatusBarNotification[] act;
        try { act = getActiveNotifications(); } catch (Exception e) { return; }
        boolean now = false, doneText = false;
        if (act != null) for (StatusBarNotification sbn : act) {
            if (!PHOTOS.equals(sbn.getPackageName())) continue;
            Bundle ex = sbn.getNotification().extras;
            String txt = (String.valueOf(ex.getCharSequence(Notification.EXTRA_TITLE)) + " "
                    + ex.getCharSequence(Notification.EXTRA_TEXT))
                    .replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
            boolean progress = ex.getInt(Notification.EXTRA_PROGRESS_MAX, 0) > 0
                    || ex.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false);
            if (txt.contains("백업완료") || txt.contains("백업했습니다") || txt.contains("백업됨")
                    || txt.contains("backupcomplete") || txt.contains("backedup")) {
                doneText = true;
            } else if (progress || txt.contains("백업중") || txt.contains("업로드중") || txt.contains("남음")
                    || txt.contains("backingup") || txt.contains("uploading") || txt.contains("remaining")) {
                now = true;
            }
        }
        boolean was = backingUp;
        backingUp = now;
        if (now) {
            Prefs.setBackupSeen(this, System.currentTimeMillis());
            h.removeCallbacks(fire);
        } else if (doneText || (was && removal) || was) {
            h.removeCallbacks(fire);
            h.postDelayed(fire, SETTLE);
        }
    }
}
