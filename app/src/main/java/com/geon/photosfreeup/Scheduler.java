package com.geon.photosfreeup;

import android.app.AlarmManager;
import android.app.KeyguardManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.PowerManager;

/** 다음 실행 예약과, 지금 실행해도 되는지 판단. */
final class Scheduler {
    private Scheduler() {}

    private static final long HOUR = 60L * 60 * 1000;

    private static PendingIntent alarmIntent(Context c) {
        Intent i = new Intent(c, AlarmReceiver.class);
        return PendingIntent.getBroadcast(c, 0, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** 다음 알람 시각(ms). 자동 실행이 꺼져 있으면 0. */
    static long nextTime(Context c) {
        int hours = Prefs.intervalHours(c);
        if (hours <= 0) return 0;
        long now = System.currentTimeMillis();
        long base = Math.max(Prefs.lastRun(c), Prefs.anchor(c));
        if (base <= 0) base = now;
        long next = base + hours * HOUR;
        if (next <= now) next = now + hours * HOUR;
        return next;
    }

    static void schedule(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        PendingIntent pi = alarmIntent(c);
        am.cancel(pi);
        long t = nextTime(c);
        if (t <= 0) return;
        if (android.os.Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi);
        } else {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi);
        }
    }

    /** 화면이 켜져 있고 잠금이 풀려 있으며(필요시) 충전 중일 때만 true. */
    static boolean canRunNow(Context c) {
        PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
        KeyguardManager km = (KeyguardManager) c.getSystemService(Context.KEYGUARD_SERVICE);
        if (!pm.isInteractive() || km.isKeyguardLocked()) return false;
        return !Prefs.onlyCharging(c) || isCharging(c);
    }

    static boolean isCharging(Context c) {
        Intent b = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        return b != null && b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
    }

    /** 밀린 실행이 있으면, 조건이 맞을 때 실행. */
    static void tryRunPending(Context c) {
        if (!Prefs.pending(c)) return;
        FreeUpService s = FreeUpService.instance;
        if (s == null) {
            Notify.show(c, "접근성 서비스가 꺼져 있어요",
                    "'포토 공간 확보' 앱을 열어 접근성 서비스를 켜 주세요.");
            return;
        }
        if (canRunNow(c)) s.startRun("자동");
    }
}
