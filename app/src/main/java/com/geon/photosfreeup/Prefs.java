package com.geon.photosfreeup;

import android.content.Context;
import android.content.SharedPreferences;

/** 설정값과 마지막 실행 기록 저장소. */
final class Prefs {
    private Prefs() {}

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("settings", Context.MODE_PRIVATE);
    }

    /** 실행 간격(시간). 0 = 자동 실행 끔. */
    static int intervalHours(Context c) { return sp(c).getInt("intervalHours", 6); }
    static void setIntervalHours(Context c, int v) {
        sp(c).edit().putInt("intervalHours", v).putLong("anchor", System.currentTimeMillis()).apply();
    }

    /** 간격 계산 기준 시각(마지막 알람 또는 설정 변경 시각). */
    static long anchor(Context c) { return sp(c).getLong("anchor", 0); }
    static void setAnchor(Context c, long t) { sp(c).edit().putLong("anchor", t).apply(); }

    static boolean onlyCharging(Context c) { return sp(c).getBoolean("onlyCharging", false); }
    static void setOnlyCharging(Context c, boolean v) { sp(c).edit().putBoolean("onlyCharging", v).apply(); }

    /** 예약 시각이 지났지만 아직 실행 못 한 상태(화면 잠김 등). */
    static boolean pending(Context c) { return sp(c).getBoolean("pending", false); }
    static void setPending(Context c, boolean v) { sp(c).edit().putBoolean("pending", v).apply(); }

    static long lastRun(Context c) { return sp(c).getLong("lastRun", 0); }
    static String lastResult(Context c) { return sp(c).getString("lastResult", "아직 실행한 적 없음"); }
    static String lastLog(Context c) { return sp(c).getString("lastLog", ""); }

    static void saveResult(Context c, String result, String log) {
        sp(c).edit()
                .putLong("lastRun", System.currentTimeMillis())
                .putString("lastResult", result)
                .putString("lastLog", log)
                .apply();
    }
}
