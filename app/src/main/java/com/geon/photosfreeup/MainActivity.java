package com.geon.photosfreeup;

import android.app.Activity;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends Activity {

    private static final int[] INTERVALS = {0, 1, 2, 3, 7};
    private static final String[] INTERVAL_LABELS = {"끄기", "매일", "2일마다", "3일마다", "일주일마다"};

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

        // 2. 주기
        col.addView(header("2. 실행 주기"));
        Spinner spinner = new Spinner(this);
        spinner.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, INTERVAL_LABELS));
        int cur = Prefs.intervalDays(this);
        for (int i = 0; i < INTERVALS.length; i++) if (INTERVALS[i] == cur) spinner.setSelection(i);
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                if (Prefs.intervalDays(MainActivity.this) != INTERVALS[pos]) {
                    Prefs.setIntervalDays(MainActivity.this, INTERVALS[pos]);
                    Scheduler.schedule(MainActivity.this);
                    refresh();
                }
            }
            @Override public void onNothingSelected(AdapterView<?> p) {}
        });
        col.addView(spinner);

        timeBtn = button("");
        timeBtn.setOnClickListener(v -> new TimePickerDialog(this, (tp, h, m) -> {
            Prefs.setTime(this, h, m);
            Scheduler.schedule(this);
            refresh();
        }, Prefs.hour(this), Prefs.minute(this), true).show());
        col.addView(timeBtn);

        CheckBox charging = new CheckBox(this);
        charging.setText("충전 중일 때만 실행");
        charging.setChecked(Prefs.onlyCharging(this));
        charging.setOnCheckedChangeListener((cb, on) -> Prefs.setOnlyCharging(this, on));
        col.addView(charging);

        nextRun = text("");
        col.addView(nextRun);
        col.addView(small("예약 시각에 화면이 꺼져 있거나 잠겨 있으면, 다음에 잠금을 풀 때 3초 뒤 실행됩니다. "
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
        timeBtn.setText(String.format(Locale.KOREA, "실행 시각: %02d:%02d (눌러서 변경)",
                Prefs.hour(this), Prefs.minute(this)));
        long next = Scheduler.nextTime(this);
        SimpleDateFormat f = new SimpleDateFormat("M월 d일 (E) HH:mm", Locale.KOREA);
        nextRun.setText(next == 0 ? "자동 실행 꺼짐" : "다음 예약: " + f.format(new Date(next))
                + (Prefs.pending(this) ? "\n(밀린 실행 1건 대기 중)" : ""));
        long last = Prefs.lastRun(this);
        lastResult.setText((last == 0 ? "" : f.format(new Date(last)) + "\n") + Prefs.lastResult(this));
        lastLog.setText(Prefs.lastLog(this));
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
