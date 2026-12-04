package com.geon.photosfreeup;

import android.content.Context;
import android.content.SharedPreferences;

/** 설정값과 마지막 실행 기록 저장소. */
final class Prefs {
    private Prefs() {}

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("settings", Context.MODE_PRIVATE);
    }

    static final int MODE_OFF = 0, MODE_INTERVAL = 1, MODE_DAILY = 2, MODE_WEEKLY = 3;

    static int mode(Context c) { return sp(c).getInt("mode", MODE_INTERVAL); }
    static void setMode(Context c, int m) {
        sp(c).edit().putInt("mode", m).putLong("anchor", System.currentTimeMillis()).apply();
    }

    /** 간격 모드: 몇 분마다. */
    static int intervalMin(Context c) { return sp(c).getInt("intervalMin", 360); }
    static void setIntervalMin(Context c, int v) {
        sp(c).edit().putInt("intervalMin", v).putLong("anchor", System.currentTimeMillis()).apply();
    }

    /** 간격 계산 기준 시각(마지막 알람 또는 설정 변경 시각). */
    static long anchor(Context c) { return sp(c).getLong("anchor", 0); }
    static void setAnchor(Context c, long t) { sp(c).edit().putLong("anchor", t).apply(); }

    /** 매일/매주 모드의 실행 시각 목록 (분 단위, 0~1439), 정렬됨. */
    static java.util.List<Integer> times(Context c) {
        java.util.List<Integer> out = new java.util.ArrayList<>();
        for (String p : sp(c).getString("times", "240").split(",")) {
            try { if (!p.isEmpty()) out.add(Integer.parseInt(p)); } catch (NumberFormatException ignored) {}
        }
        java.util.Collections.sort(out);
        return out;
    }
    static void setTimes(Context c, java.util.List<Integer> list) {
        StringBuilder sb = new StringBuilder();
        for (int v : new java.util.TreeSet<>(list)) { if (sb.length() > 0) sb.append(','); sb.append(v); }
        sp(c).edit().putString("times", sb.toString()).apply();
    }

    /** 매주 모드 요일: 비트 (Calendar.DAY_OF_WEEK - 1). 기본 월요일. */
    static int weekdays(Context c) { return sp(c).getInt("weekdays", 1 << 1); }
    static void setWeekdays(Context c, int mask) { sp(c).edit().putInt("weekdays", mask).apply(); }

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
