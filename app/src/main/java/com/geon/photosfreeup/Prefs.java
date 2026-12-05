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

    // ───── 추가 조건 ─────
    static boolean wifiOnly(Context c) { return sp(c).getBoolean("wifiOnly", false); }
    static void setWifiOnly(Context c, boolean v) { sp(c).edit().putBoolean("wifiOnly", v).apply(); }

    static boolean lowSpaceOnly(Context c) { return sp(c).getBoolean("lowSpaceOnly", false); }
    static void setLowSpaceOnly(Context c, boolean v) { sp(c).edit().putBoolean("lowSpaceOnly", v).apply(); }
    static float lowSpaceGb(Context c) { return sp(c).getFloat("lowSpaceGb", 5f); }
    static void setLowSpaceGb(Context c, float v) { sp(c).edit().putFloat("lowSpaceGb", v).apply(); }

    static boolean wakeScreen(Context c) { return sp(c).getBoolean("wakeScreen", false); }
    static void setWakeScreen(Context c, boolean v) { sp(c).edit().putBoolean("wakeScreen", v).apply(); }

    static boolean retry(Context c) { return sp(c).getBoolean("retry", true); }
    static void setRetry(Context c, boolean v) { sp(c).edit().putBoolean("retry", v).apply(); }
    static int retryCount(Context c) { return sp(c).getInt("retryCount", 0); }
    static void setRetryCount(Context c, int v) { sp(c).edit().putInt("retryCount", v).apply(); }

    static String lastSkip(Context c) { return sp(c).getString("lastSkip", ""); }
    static void setLastSkip(Context c, String v) { sp(c).edit().putString("lastSkip", v).apply(); }

    // ───── 자동 감지 ─────
    static boolean trigBackup(Context c) { return sp(c).getBoolean("trigBackup", false); }
    static void setTrigBackup(Context c, boolean v) { sp(c).edit().putBoolean("trigBackup", v).apply(); }
    static boolean trigMedia(Context c) { return sp(c).getBoolean("trigMedia", false); }
    static void setTrigMedia(Context c, boolean v) { sp(c).edit().putBoolean("trigMedia", v).apply(); }
    static int mediaDelayMin(Context c) { return sp(c).getInt("mediaDelayMin", 30); }
    static void setMediaDelayMin(Context c, int v) { sp(c).edit().putInt("mediaDelayMin", v).apply(); }
    static boolean trigLow(Context c) { return sp(c).getBoolean("trigLow", false); }
    static void setTrigLow(Context c, boolean v) { sp(c).edit().putBoolean("trigLow", v).apply(); }
    static float trigLowGb(Context c) { return sp(c).getFloat("trigLowGb", 3f); }
    static void setTrigLowGb(Context c, float v) { sp(c).edit().putFloat("trigLowGb", v).apply(); }
    static long lastLowTrigger(Context c) { return sp(c).getLong("lastLowTrig", 0); }
    static void setLastLowTrigger(Context c, long v) { sp(c).edit().putLong("lastLowTrig", v).apply(); }
    static long backupSeen(Context c) { return sp(c).getLong("backupSeen", 0); }
    static void setBackupSeen(Context c, long v) { sp(c).edit().putLong("backupSeen", v).apply(); }
    static long lastMediaSeen(Context c) { return sp(c).getLong("mediaSeen", 0); }
    static void setLastMediaSeen(Context c, long v) { sp(c).edit().putLong("mediaSeen", v).apply(); }
    static long watchTx(Context c) { return sp(c).getLong("watchTx", -1); }
    static void setWatchTx(Context c, long v) { sp(c).edit().putLong("watchTx", v).apply(); }
    static long watchCheckedAt(Context c) { return sp(c).getLong("watchAt", 0); }
    static void setWatchCheckedAt(Context c, long v) { sp(c).edit().putLong("watchAt", v).apply(); }
    static boolean uploading(Context c) { return sp(c).getBoolean("uploading", false); }
    static void setUploading(Context c, boolean v) { sp(c).edit().putBoolean("uploading", v).apply(); }
    static long lastUploadAt(Context c) { return sp(c).getLong("lastUploadAt", 0); }
    static void setLastUploadAt(Context c, long v) { sp(c).edit().putLong("lastUploadAt", v).apply(); }
    static long fastUntil(Context c) { return sp(c).getLong("fastUntil", 0); }
    static void setFastUntil(Context c, long v) { sp(c).edit().putLong("fastUntil", v).apply(); }
    static long txStart(Context c) { return sp(c).getLong("txStart2", 0); }
    static void setTxStart(Context c, long v) { sp(c).edit().putLong("txStart2", v).apply(); }
    static boolean backupPending(Context c) { return sp(c).getBoolean("backupPending", false); }
    static void setBackupPending(Context c, boolean v) { sp(c).edit().putBoolean("backupPending", v).apply(); }
    static String pendingReason(Context c) { return sp(c).getString("pendingReason", "자동"); }
    static void setPendingReason(Context c, String v) { sp(c).edit().putString("pendingReason", v).apply(); }

    // ───── 업데이트 ─────
    static boolean autoUpdate(Context c) { return sp(c).getBoolean("autoUpdate", false); }
    static void setAutoUpdate(Context c, boolean v) { sp(c).edit().putBoolean("autoUpdate", v).apply(); }
    static int promptedVersion(Context c) { return sp(c).getInt("promptedVer", 0); }
    static void setPromptedVersion(Context c, int v) { sp(c).edit().putInt("promptedVer", v).apply(); }
    static int declinedVersion(Context c) { return sp(c).getInt("declinedVer", 0); }
    static void setDeclinedVersion(Context c, int v) { sp(c).edit().putInt("declinedVer", v).apply(); }

    // ───── 기록/통계 ─────
    static long totalFreed(Context c) { return sp(c).getLong("totalFreed", 0); }
    static int successCount(Context c) { return sp(c).getInt("successCount", 0); }
    static String history(Context c) { return sp(c).getString("history", ""); }

    static void addHistory(Context c, String line, boolean ok, long freed) {
        String h = line + "\n" + history(c);
        String[] lines = h.split("\n");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(lines.length, 50); i++) sb.append(lines[i]).append('\n');
        SharedPreferences.Editor e = sp(c).edit().putString("history", sb.toString().trim());
        if (ok) {
            e.putInt("successCount", successCount(c) + 1);
            if (freed > 0) e.putLong("totalFreed", totalFreed(c) + freed);
        }
        e.apply();
    }

    static void clearHistory(Context c) {
        sp(c).edit().remove("history").remove("totalFreed").remove("successCount").apply();
    }

    static void saveResult(Context c, String result, String log) {
        sp(c).edit()
                .putLong("lastRun", System.currentTimeMillis())
                .putString("lastResult", result)
                .putString("lastLog", log)
                .apply();
    }
}
