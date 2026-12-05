package com.geon.photosfreeup;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 구글 포토를 열고
 *   프로필(계정) 아이콘 → "이 기기의 여유 공간 확보" → "OO GB 확보" 버튼
 * 순서로 눌러 주는 접근성 서비스.
 * 화면 문구로 버튼을 찾기 때문에 한국어/영어 UI 모두 대응한다.
 */
public class FreeUpService extends AccessibilityService {

    static volatile FreeUpService instance;

    private static final String PHOTOS = "com.google.android.apps.photos";

    private static final int IDLE = 0, FIND_MENU = 1, FIND_BUTTON = 2, WAIT_RESULT = 3;

    private static final long TOTAL_TIMEOUT = 120_000;
    private static final long STEP_MS = 800;

    // 문구 패턴 (공백 제거 + 소문자 기준)
    // 반드시 "이 기기의" 메뉴만. (클라우드 저장공간용 "여유 공간 확보"와 구분)
    private static final String[] MENU_WORDS = {
            "이기기의여유공간확보", "freeupspaceonthisdevice", "freeupdevicestorage"};
    private static final String[] AVATAR_WORDS = {"계정", "프로필", "account", "profile"};
    // 삭제 계열 버튼은 절대 누르지 않음. "확보" 버튼만.
    private static final String[] BUTTON_WORDS = {"확보", "freeup"};
    // 이 문구가 화면에 있으면 클라우드 저장공간 화면이므로 즉시 중단
    private static final String[] CLOUD_WORDS = {"추가스토리지구매", "스토리지구매", "googleone", "buystorage", "getmorestorage"};
    private static final Pattern SIZE = Pattern.compile(".*\\d.*(gb|mb|kb|바이트|bytes).*");
    private static final String[] NOTHING_WORDS = {
            "공간확보가필요한항목이없", "필요한항목이없", "백업한후에다시방문",
            "확보할공간이없", "확보할수있는공간이없", "삭제할항목이없", "이미백업된항목이없", "이미여유공간",
            "nothingtofree", "nothingtofreeup", "noitemstofree", "backupmorephotos", "noitemstoremove", "alreadyfreed", "noitemscanberemoved"};
    private static final String[] DONE_WORDS = {
            "확보했습니다", "확보되었습니다", "확보됨", "삭제했습니다", "삭제되었습니다", "freedup", "removed"};

    private final Handler h = new Handler(Looper.getMainLooper());
    private int state = IDLE;
    private long startedAt, stateAt, lastAvatarClick, lastScroll;
    private int extraConfirms;
    private String trigger = "";
    private long freeBefore;
    private android.os.PowerManager.WakeLock wakeLock;
    private boolean wokeScreen;
    private android.net.ConnectivityManager.NetworkCallback netCb;
    private final StringBuilder log = new StringBuilder();

    private final BroadcastReceiver wakeTriggers = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            // 잠금 해제/충전 연결 직후 사용자가 숨 돌릴 시간을 줌
            h.postDelayed(() -> Scheduler.tryRunPending(FreeUpService.this), 3000);
            h.postDelayed(() -> Triggers.checkLowSpace(FreeUpService.this), 4000);
            if (Intent.ACTION_POWER_CONNECTED.equals(i.getAction()))
                h.postDelayed(() -> BackupWatcher.onConditionChanged(FreeUpService.this), 5000);
            if (Intent.ACTION_USER_PRESENT.equals(i.getAction()))
                h.postDelayed(() -> Updater.autoCheck(FreeUpService.this), 60_000);
        }
    };

    @Override
    protected void onServiceConnected() {
        instance = this;
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_USER_PRESENT);
        f.addAction(Intent.ACTION_POWER_CONNECTED);
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            registerReceiver(wakeTriggers, f, Context.RECEIVER_EXPORTED);
        } else {
            registerReceiver(wakeTriggers, f);
        }
        try {
            android.net.ConnectivityManager cm =
                    (android.net.ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            netCb = new android.net.ConnectivityManager.NetworkCallback() {
                @Override public void onAvailable(android.net.Network n) {
                    h.postDelayed(() -> Scheduler.tryRunPending(FreeUpService.this), 5000);
                    h.postDelayed(() -> BackupWatcher.onConditionChanged(FreeUpService.this), 15000);
                }
            };
            cm.registerDefaultNetworkCallback(netCb);
        } catch (Exception ignored) {}
        Scheduler.schedule(this);
        Scheduler.scheduleUpdateCheck(this);
        Triggers.setupAll(this);
        h.postDelayed(() -> Scheduler.tryRunPending(this), 2000);
        h.postDelayed(() -> Updater.autoCheck(this), 20_000);
    }

    @Override
    public boolean onUnbind(Intent intent) {
        cleanup();
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        cleanup();
        super.onDestroy();
    }

    private void cleanup() {
        if (instance == this) instance = null;
        try { unregisterReceiver(wakeTriggers); } catch (Exception ignored) {}
        try {
            if (netCb != null) ((android.net.ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE))
                    .unregisterNetworkCallback(netCb);
        } catch (Exception ignored) {}
        releaseWake(false);
        h.removeCallbacksAndMessages(null);
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) { /* 폴링 방식 사용 */ }
    @Override public void onInterrupt() {}

    boolean isRunning() { return state != IDLE; }

    /** 화면이 꺼져 있을 때: 화면을 켜고, 잠금이 없으면 실행. 잠금이 있으면 다시 끄고 잠금 해제를 기다림. */
    @SuppressWarnings("deprecation")
    void wakeAndRun() {
        if (state != IDLE || wakeLock != null) return;
        android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
        wakeLock = pm.newWakeLock(android.os.PowerManager.SCREEN_BRIGHT_WAKE_LOCK
                | android.os.PowerManager.ACQUIRE_CAUSES_WAKEUP, "photosfreeup:wake");
        wakeLock.acquire(4 * 60 * 1000L);
        wokeScreen = true;
        h.postDelayed(() -> {
            android.app.KeyguardManager km = (android.app.KeyguardManager) getSystemService(KEYGUARD_SERVICE);
            if (km.isKeyguardLocked()) {
                // 잠금 화면이 있으면 실행 불가: 화면 다시 끄고 잠금 해제 때 실행
                releaseWake(true);
            } else {
                startRun(Prefs.pendingReason(this) + "(화면 켬)");
            }
        }, 2000);
    }

    private void releaseWake(boolean screenOff) {
        if (wakeLock != null) {
            try { if (wakeLock.isHeld()) wakeLock.release(); } catch (Exception ignored) {}
            wakeLock = null;
        }
        if (screenOff && wokeScreen && android.os.Build.VERSION.SDK_INT >= 28) {
            performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
        }
        wokeScreen = false;
    }

    /** 실행 시작. trigger: "자동" 또는 "수동". */
    void startRun(String trigger) {
        if (state != IDLE) return;
        Intent i = getPackageManager().getLaunchIntentForPackage(PHOTOS);
        if (i == null) {
            Prefs.setPending(this, false);
            Prefs.saveResult(this, "실패: 구글 포토가 설치되어 있지 않음", "");
            Notify.show(this, "포토 공간 확보 실패", "구글 포토 앱을 찾을 수 없어요.");
            return;
        }
        this.trigger = trigger;
        freeBefore = Scheduler.freeBytes();
        log.setLength(0);
        note("시작 (" + trigger + ")");
        // 항상 포토 첫 화면부터 시작하도록 기존 작업 정리
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(i);
        startedAt = stateAt = now();
        lastAvatarClick = 0;
        lastScroll = 0;
        extraConfirms = 0;
        state = FIND_MENU;
        h.postDelayed(step, 2500);
    }

    private final Runnable step = new Runnable() {
        @Override
        public void run() {
            if (state == IDLE) return;
            try {
                doStep();
            } catch (Exception e) {
                note("오류: " + e);
            }
            if (state != IDLE) h.postDelayed(this, STEP_MS);
        }
    };

    private void doStep() {
        long t = now();
        if (t - startedAt > TOTAL_TIMEOUT) {
            finish(false, "시간 초과 (" + stateName() + " 단계에서 멈춤)");
            return;
        }
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return;
        CharSequence pkg = root.getPackageName();
        if (pkg == null || !PHOTOS.contentEquals(pkg)) return; // 포토가 앞에 뜰 때까지 대기

        List<AccessibilityNodeInfo> nodes = new ArrayList<>();
        collect(root, nodes, 0);

        switch (state) {
            case FIND_MENU: {
                AccessibilityNodeInfo menu = findMenu(nodes);
                if (menu != null) {
                    note("메뉴 클릭: " + label(menu));
                    click(menu);
                    go(FIND_BUTTON);
                    return;
                }
                // 프로필 메뉴가 열렸는데 항목이 안 보이면 아래로 스크롤
                if (lastAvatarClick > 0 && t - lastAvatarClick > 1500 && t - lastScroll > 1500) {
                    AccessibilityNodeInfo sc = findScrollable(nodes);
                    if (sc != null && sc.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) {
                        lastScroll = t;
                        break;
                    }
                }
                if (t - lastAvatarClick > 6000) {
                    AccessibilityNodeInfo av = findAvatar(nodes);
                    if (av != null) {
                        note("프로필 아이콘 클릭: " + label(av));
                        click(av);
                        lastAvatarClick = t;
                    } else if (t - stateAt > 15000 && lastAvatarClick == 0) {
                        // 다른 화면에 있는 듯: 뒤로 가기 한 번
                        performGlobalAction(GLOBAL_ACTION_BACK);
                        stateAt = t;
                    }
                }
                if (t - stateAt > 45000) finish(false, "'여유 공간 확보' 메뉴를 못 찾음");
                break;
            }
            case FIND_BUTTON: {
                if (containsAny(nodes, NOTHING_WORDS)) {
                    finish(true, "확보할 항목 없음 (이미 정리됨)");
                    return;
                }
                if (t - stateAt < 2500) break; // 메뉴가 닫히고 다음 화면이 뜰 때까지 대기
                if (containsAny(nodes, CLOUD_WORDS)) {
                    finish(false, "기기 여유 공간 화면이 아니라서 아무것도 누르지 않고 중단");
                    return;
                }
                if (containsAny(nodes, NOTHING_WORDS)) {
                    finish(true, "확보할 항목 없음 (이미 정리됨)");
                    return;
                }
                AccessibilityNodeInfo b = findConfirm(nodes);
                // 용량 계산이 끝나도록 잠깐 기다린 뒤 클릭
                if (b != null && t - stateAt > 2000) {
                    note("확보 버튼 클릭: " + label(b));
                    click(b);
                    go(WAIT_RESULT);
                } else if (t - stateAt > 40000) {
                    finish(false, "확보 버튼을 못 찾음");
                }
                break;
            }
            case WAIT_RESULT: {
                if (containsAny(nodes, NOTHING_WORDS)) {
                    finish(true, "완료 (남은 항목 없음)");
                    return;
                }
                if (containsAny(nodes, CLOUD_WORDS)) {
                    finish(false, "예상과 다른 화면이라 중단");
                    return;
                }
                if (containsAny(nodes, DONE_WORDS) && t - stateAt > 1500) {
                    finish(true, "완료");
                    return;
                }
                // 확인 대화상자가 한 번 더 뜨는 경우 대비 (최대 1회)
                AccessibilityNodeInfo b = findConfirm(nodes);
                if (b != null && extraConfirms < 1 && t - stateAt > 2500) {
                    note("확인 버튼 클릭: " + label(b));
                    click(b);
                    extraConfirms++;
                    stateAt = t;
                } else if (t - stateAt > 25000) {
                    finish(true, "완료 (결과 문구는 확인 못 함)");
                }
                break;
            }
        }
    }

    private void finish(boolean ok, String msg) {
        note((ok ? "성공: " : "실패: ") + msg);
        if (!ok) note("마지막 화면 문구: " + screenDump());
        state = IDLE;
        h.removeCallbacks(step);
        h.postDelayed(() -> performGlobalAction(GLOBAL_ACTION_HOME), 1500);

        long freed = Math.max(0, Scheduler.freeBytes() - freeBefore);
        String freedTxt = freed > 50_000_000L ? " · " + Scheduler.gb(freed) + " 확보" : "";
        note("남은 공간: " + Scheduler.gb(Scheduler.freeBytes()) + freedTxt);

        String when = new SimpleDateFormat("M/d HH:mm", Locale.KOREA).format(new Date());
        Prefs.addHistory(this, when + "  " + (ok ? "✅ " : "❌ ") + msg + freedTxt + "  [" + trigger + "]", ok, freed);

        Prefs.setPending(this, false);
        Prefs.saveResult(this, (ok ? "성공 – " : "실패 – ") + msg + freedTxt, log.toString());

        String extra = "";
        if (!ok && !trigger.equals("수동") && !trigger.equals("타일") && !trigger.equals("단축키")
                && Prefs.retry(this) && Prefs.retryCount(this) < 2) {
            Prefs.setRetryCount(this, Prefs.retryCount(this) + 1);
            Scheduler.scheduleRetry(this, 10 * 60 * 1000L);
            extra = " (10분 뒤 재시도 " + Prefs.retryCount(this) + "/2)";
        } else if (ok) {
            Prefs.setRetryCount(this, 0);
        }
        Scheduler.schedule(this);
        Notify.show(this, ok ? "포토 공간 확보 완료" : "포토 공간 확보 실패", msg + freedTxt + extra);

        // 앱이 화면을 켰다면 끝난 뒤 다시 끔
        if (wokeScreen) h.postDelayed(() -> releaseWake(true), 3000);
    }

    // ───────── 노드 찾기 ─────────

    private AccessibilityNodeInfo findMenu(List<AccessibilityNodeInfo> nodes) {
        for (AccessibilityNodeInfo n : nodes) {
            String s = norm(n.getText()) + "|" + norm(n.getContentDescription());
            if (s.length() < 60 && hasAny(s, MENU_WORDS) && n.isVisibleToUser()) return n;
        }
        return null;
    }

    private static AccessibilityNodeInfo findScrollable(List<AccessibilityNodeInfo> nodes) {
        for (AccessibilityNodeInfo n : nodes) if (n.isScrollable() && n.isVisibleToUser()) return n;
        return null;
    }

    private AccessibilityNodeInfo findAvatar(List<AccessibilityNodeInfo> nodes) {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        AccessibilityNodeInfo best = null;
        int bestScore = Integer.MIN_VALUE;
        Rect r = new Rect();
        for (AccessibilityNodeInfo n : nodes) {
            if (!n.isVisibleToUser()) continue;
            String d = norm(n.getContentDescription());
            if (d.isEmpty() || !hasAny(d, AVATAR_WORDS)) continue;
            n.getBoundsInScreen(r);
            if (r.centerY() > dm.heightPixels * 0.25) continue; // 화면 위쪽만
            int score = r.centerX() - r.centerY();               // 오른쪽 위일수록 우선
            if (score > bestScore) { bestScore = score; best = n; }
        }
        return best;
    }

    private AccessibilityNodeInfo findConfirm(List<AccessibilityNodeInfo> nodes) {
        AccessibilityNodeInfo fallback = null;
        for (AccessibilityNodeInfo n : nodes) {
            if (!n.isVisibleToUser()) continue;
            String s = norm(n.getText());
            if (s.isEmpty() || s.length() > 30) continue;
            boolean isButton = n.getClassName() != null && n.getClassName().toString().contains("Button");
            boolean sized = SIZE.matcher(s).matches() && (s.contains("확보") || s.contains("freeup"));
            if (hasAny(s, MENU_WORDS) && !sized && !isButton) continue; // 화면 제목 제외
            if (sized) return n;                                   // 예: "1.2GB 확보"
            if (isButton && hasAny(s, BUTTON_WORDS)) fallback = n; // 예: "확보", "삭제"
        }
        return fallback;
    }

    // ───────── 동작 ─────────

    private void click(AccessibilityNodeInfo n) {
        AccessibilityNodeInfo cur = n;
        for (int i = 0; i < 6 && cur != null; i++) {
            if (cur.isClickable() && cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return;
            cur = cur.getParent();
        }
        // 클릭 가능한 노드가 없으면 좌표를 직접 탭
        Rect r = new Rect();
        n.getBoundsInScreen(r);
        Path p = new Path();
        p.moveTo(r.centerX(), r.centerY());
        GestureDescription g = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(p, 0, 60))
                .build();
        dispatchGesture(g, null, null);
    }

    // ───────── 유틸 ─────────

    private static void collect(AccessibilityNodeInfo n, List<AccessibilityNodeInfo> out, int depth) {
        if (n == null || depth > 40) return;
        out.add(n);
        for (int i = 0; i < n.getChildCount(); i++) collect(n.getChild(i), out, depth + 1);
    }

    private static String norm(CharSequence cs) {
        return cs == null ? "" : cs.toString().replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
    }

    private static boolean hasAny(String s, String[] words) {
        for (String w : words) if (s.contains(w)) return true;
        return false;
    }

    private static boolean containsAny(List<AccessibilityNodeInfo> nodes, String[] words) {
        for (AccessibilityNodeInfo n : nodes) {
            if (hasAny(norm(n.getText()), words)) return true;
        }
        return false;
    }

    private static String label(AccessibilityNodeInfo n) {
        CharSequence t = n.getText() != null ? n.getText() : n.getContentDescription();
        return t == null ? "(이름 없음)" : t.toString();
    }

    private String screenDump() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return "(화면 읽기 실패)";
        List<AccessibilityNodeInfo> nodes = new ArrayList<>();
        collect(root, nodes, 0);
        StringBuilder sb = new StringBuilder();
        int count = 0;
        for (AccessibilityNodeInfo n : nodes) {
            CharSequence t = n.getText() != null ? n.getText() : n.getContentDescription();
            if (t == null || t.length() == 0 || !n.isVisibleToUser()) continue;
            sb.append(" [").append(t).append(']');
            if (++count >= 40) break;
        }
        return sb.toString();
    }

    private void go(int s) { state = s; stateAt = now(); }

    private String stateName() {
        switch (state) {
            case FIND_MENU: return "메뉴 찾기";
            case FIND_BUTTON: return "확보 버튼 찾기";
            case WAIT_RESULT: return "결과 대기";
            default: return "대기";
        }
    }

    private void note(String s) {
        String time = new SimpleDateFormat("HH:mm:ss", Locale.KOREA).format(new Date());
        log.append(time).append("  ").append(s).append('\n');
    }

    private static long now() { return System.currentTimeMillis(); }
}
