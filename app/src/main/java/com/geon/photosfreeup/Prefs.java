package com.geon.photosfreeup;

import android.content.Context;
import android.content.SharedPreferences;

/** 설정값과 마지막 실행 기록 저장소. */
final class Prefs {
    private Prefs() {}

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("settings", Context.MODE_PRIVATE);
    }

    /** 실행 주기(일). 0 = 자동 실행 끔. */
    static int intervalDays(Context c) { return sp(c).getInt("interval", 1); }
    static void setIntervalDays(Context c, int v) { sp(c).edit().putInt("interval", v).apply(); }

    static int hour(Context c) { return sp(c).getInt("hour", 4); }
    static int minute(Context c) { return sp(c).getInt("minute", 0); }
    static void setTime(Context c, int h, int m) {
        sp(c).edit().putInt("hour", h).putInt("minute", m).apply();
    }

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
