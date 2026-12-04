package com.geon.photosfreeup;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.NumberPicker;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends Activity {

    private TextView serviceStatus, nextRun, lastResult, lastLog;
    private Button timeBtn;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        int pad = dp(16);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(pad, pad, pad, pad);

        // 1. 접근성 서비스
        col.addView(header("1. 접근성 서비스"));
        serviceStatus = text("");
        col.addView(serviceStatus);
        Button a11y = button("접근성 설정 열기");
        a11y.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        col.addView(a11y);
        col.addView(small("설정 > 접근성 > '포토 공간 확보'를 켜 주세요. 이 앱은 구글 포토 화면만 읽고 누릅니다."));

        // 2. 간격
        col.addView(header("2. 실행 간격"));
        timeBtn = button("");
        timeBtn.setOnClickListener(v -> pickInterval());
        col.addView(timeBtn);

        CheckBox charging = new CheckBox(this);
        charging.setText("충전 중일 때만 실행");
        charging.setChecked(Prefs.onlyCharging(this));
        charging.setOnCheckedChangeListener((cb, on) -> Prefs.setOnlyCharging(this, on));
        col.addView(charging);

        nextRun = text("");
        col.addView(nextRun);
        col.addView(small("실행할 때가 됐는데 화면이 꺼져 있거나 잠겨 있으면, 다음에 잠금을 풀 때 3초 뒤 실행됩니다. "
                + "실행 중에는 구글 포토가 잠깐 열렸다가 홈 화면으로 돌아가요."));

        // 3. 테스트
        col.addView(header("3. 지금 실행"));
        Button runNow = button("지금 한 번 실행해 보기");
        runNow.setOnClickListener(v -> {
            FreeUpService s = FreeUpService.instance;
            if (s == null) {
                Toast.makeText(this, "먼저 접근성 서비스를 켜 주세요", Toast.LENGTH_LONG).show();
            } else if (s.isRunning()) {
                Toast.makeText(this, "이미 실행 중이에요", Toast.LENGTH_SHORT).show();
            } else {
                s.startRun("수동");
            }
        });
        col.addView(runNow);

        // 4. 기록
        col.addView(header("마지막 실행"));
        lastResult = text("");
        col.addView(lastResult);
        lastLog = small("");
        lastLog.setTypeface(Typeface.MONOSPACE);
        lastLog.setTextIsSelectable(true);
        col.addView(lastLog);

        ScrollView sv = new ScrollView(this);
        sv.addView(col);
        setContentView(sv);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        boolean on = FreeUpService.instance != null;
        serviceStatus.setText(on ? "상태: 켜짐 ✅" : "상태: 꺼짐 ❌ (켜야 동작해요)");
        int hrs = Prefs.intervalHours(this);
        timeBtn.setText(hrs == 0 ? "자동 실행 꺼짐 (눌러서 변경)" : hrs + "시간마다 실행 (눌러서 변경)");
        long next = Scheduler.nextTime(this);
        SimpleDateFormat f = new SimpleDateFormat("M월 d일 (E) HH:mm", Locale.KOREA);
        nextRun.setText(next == 0 ? "자동 실행 꺼짐" : "다음 예약: " + f.format(new Date(next))
                + (Prefs.pending(this) ? "\n(밀린 실행 1건 대기 중)" : ""));
        long last = Prefs.lastRun(this);
        lastResult.setText((last == 0 ? "" : f.format(new Date(last)) + "\n") + Prefs.lastResult(this));
        lastLog.setText(Prefs.lastLog(this));
    }

    private void pickInterval() {
        NumberPicker np = new NumberPicker(this);
        np.setMinValue(0);
        np.setMaxValue(72);
        np.setValue(Prefs.intervalHours(this));
        np.setFormatter(v -> v == 0 ? "끄기" : v + "시간");
        np.setWrapSelectorWheel(false);
        new AlertDialog.Builder(this)
                .setTitle("몇 시간마다 실행할까요?")
                .setView(np)
                .setPositiveButton("확인", (d, w) -> {
                    Prefs.setIntervalHours(this, np.getValue());
                    Scheduler.schedule(this);
                    refresh();
                })
                .setNegativeButton("취소", null)
                .show();
    }

    // ───── 간단한 뷰 헬퍼 ─────
    private TextView header(String s) {
        TextView t = text(s);
        t.setTextSize(18);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(20), 0, dp(6));
        return t;
    }

    private TextView text(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(15);
        return t;
    }

    private TextView small(String s) {
        TextView t = text(s);
        t.setTextSize(13);
        t.setAlpha(0.7f);
        return t;
    }

    private Button button(String s) {
        Button btn = new Button(this);
        btn.setText(s);
        btn.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return btn;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
