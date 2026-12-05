package com.geon.photosfreeup;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {

    private static final int[] PRESET_MIN = {5, 15, 30, 60, 120, 180, 360, 720};
    // 월~일 순서로 표시 (Calendar.DAY_OF_WEEK 값)
    private static final int[] DAYS = {Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY,
            Calendar.THURSDAY, Calendar.FRIDAY, Calendar.SATURDAY, Calendar.SUNDAY};
    private static final String[] DAY_NAMES = {"월", "화", "수", "목", "금", "토", "일"};

    private TextView serviceStatus, nextRun, lastResult, lastLog, intervalNow, skipText, freeNow, stats, historyText;
    private TextView updateStatus, notifStatus, detectInfo, usageStatus;
    private Button updateBtn;
    private int latestVersion;
    private String latestNotes = "";
    private LinearLayout intervalBox, timesBox, timesList, weekBox;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        int pad = dp(16);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(pad, pad, pad, pad);

        // 0. 앱 업데이트
        col.addView(header("앱 업데이트"));
        updateStatus = text("");
        col.addView(updateStatus);
        updateBtn = button("업데이트 확인");
        updateBtn.setOnClickListener(v -> onUpdateClick());
        col.addView(updateBtn);
        RadioGroup upMode = new RadioGroup(this);
        upMode.setOrientation(RadioGroup.HORIZONTAL);
        RadioButton manual = new RadioButton(this);
        manual.setText("수동 업데이트");
        manual.setId(2001);
        RadioButton auto = new RadioButton(this);
        auto.setText("자동 업데이트");
        auto.setId(2002);
        upMode.addView(manual);
        upMode.addView(auto);
        upMode.check(Prefs.autoUpdate(this) ? 2002 : 2001);
        upMode.setOnCheckedChangeListener((g, id) -> {
            boolean on = id == 2002;
            Prefs.setAutoUpdate(this, on);
            Scheduler.scheduleUpdateCheck(this);
        });
        col.addView(upMode);
        col.addView(small("수동: 위 버튼을 누를 때만 업데이트해요.\n"
                + "자동: 6시간마다, 그리고 잠금을 풀 때 새 버전을 확인해서 받아 두고 설치 창을 띄워요. "
                + "안드로이드 10은 사용자 확인 없는 설치를 막아서 마지막 '업데이트' 한 번만 눌러 주시면 돼요."));

        // 1. 접근성 서비스
        col.addView(header("1. 접근성 서비스"));
        serviceStatus = text("");
        col.addView(serviceStatus);
        Button a11y = button("접근성 설정 열기");
        a11y.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        col.addView(a11y);
        col.addView(small("설정 > 접근성 > '포토 공간 확보'를 켜 주세요. 이 앱은 구글 포토 화면만 읽고 누릅니다."));

        // 2. 언제 실행
        col.addView(header("2. 언제 실행할까요"));
        RadioGroup modes = new RadioGroup(this);
        String[] modeNames = {"끄기", "일정 간격마다", "매일 정해진 시각", "매주 정해진 요일·시각"};
        for (int i = 0; i < modeNames.length; i++) {
            RadioButton rb = new RadioButton(this);
            rb.setText(modeNames[i]);
            rb.setId(1000 + i);
            modes.addView(rb);
        }
        modes.check(1000 + Prefs.mode(this));
        modes.setOnCheckedChangeListener((g, id) -> {
            Prefs.setMode(this, id - 1000);
            Scheduler.schedule(this);
            refresh();
        });
        col.addView(modes);

        // 2-a. 간격
        intervalBox = vbox();
        intervalNow = text("");
        intervalBox.addView(intervalNow);
        GridLayout presets = new GridLayout(this);
        presets.setColumnCount(4);
        for (int m : PRESET_MIN) {
            Button p = new Button(this);
            p.setText(fmtMin(m));
            p.setOnClickListener(v -> setInterval(m));
            presets.addView(p);
        }
        intervalBox.addView(presets);
        LinearLayout custom = hbox();
        EditText num = new EditText(this);
        num.setInputType(InputType.TYPE_CLASS_NUMBER);
        num.setHint("숫자");
        num.setEms(4);
        Spinner unit = new Spinner(this);
        unit.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item,
                new String[]{"분마다", "시간마다", "일마다"}));
        Button apply = new Button(this);
        apply.setText("적용");
        apply.setOnClickListener(v -> {
            int n;
            try { n = Integer.parseInt(num.getText().toString().trim()); } catch (Exception e) { n = 0; }
            if (n <= 0) { toast("1 이상의 숫자를 입력해 주세요"); return; }
            int mult = unit.getSelectedItemPosition() == 0 ? 1 : unit.getSelectedItemPosition() == 1 ? 60 : 1440;
            setInterval(n * mult);
        });
        custom.addView(text("직접: "));
        custom.addView(num);
        custom.addView(unit);
        custom.addView(apply);
        intervalBox.addView(custom);
        col.addView(intervalBox);

        // 2-b. 요일 (매주)
        weekBox = vbox();
        weekBox.addView(text("요일"));
        LinearLayout days = hbox();
        int mask = Prefs.weekdays(this);
        for (int i = 0; i < DAYS.length; i++) {
            CheckBox cb = new CheckBox(this);
            cb.setText(DAY_NAMES[i]);
            int bit = 1 << (DAYS[i] - 1);
            cb.setChecked((mask & bit) != 0);
            cb.setOnCheckedChangeListener((x, on) -> {
                int m = Prefs.weekdays(this);
                Prefs.setWeekdays(this, on ? (m | bit) : (m & ~bit));
                Scheduler.schedule(this);
                refresh();
            });
            days.addView(cb);
        }
        weekBox.addView(days);
        col.addView(weekBox);

        // 2-c. 시각 목록 (매일/매주)
        timesBox = vbox();
        timesBox.addView(text("실행 시각 (여러 개 가능)"));
        timesList = vbox();
        timesBox.addView(timesList);
        Button addTime = button("+ 시각 추가");
        addTime.setOnClickListener(v -> new TimePickerDialog(this, (tp, h, m) -> {
            List<Integer> t = Prefs.times(this);
            t.add(h * 60 + m);
            Prefs.setTimes(this, t);
            Scheduler.schedule(this);
            refresh();
        }, 4, 0, true).show());
        timesBox.addView(addTime);
        col.addView(timesBox);

        nextRun = text("");
        nextRun.setTypeface(Typeface.DEFAULT_BOLD);
        col.addView(nextRun);
        skipText = small("");
        col.addView(skipText);
        col.addView(small("실행할 때가 됐는데 화면이 꺼져 있거나 잠겨 있으면, 다음에 잠금을 풀 때 3초 뒤 실행됩니다. "
                + "실행 중에는 구글 포토가 잠깐 열렸다가 홈 화면으로 돌아가요."));

        // 3. 실행 조건
        col.addView(header("3. 실행 조건 (선택)"));
        freeNow = text("");
        col.addView(freeNow);

        col.addView(check("충전 중일 때만 실행", Prefs.onlyCharging(this), on -> Prefs.setOnlyCharging(this, on)));
        col.addView(check("Wi-Fi에 연결돼 있을 때만 실행", Prefs.wifiOnly(this), on -> Prefs.setWifiOnly(this, on)));

        LinearLayout low = hbox();
        low.addView(check("남은 공간이", Prefs.lowSpaceOnly(this), on -> Prefs.setLowSpaceOnly(this, on)));
        EditText gbIn = new EditText(this);
        gbIn.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        gbIn.setEms(3);
        float g = Prefs.lowSpaceGb(this);
        gbIn.setText(g == (int) g ? String.valueOf((int) g) : String.valueOf(g));
        gbIn.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence a, int b1, int c, int d) {}
            public void onTextChanged(CharSequence a, int b1, int c, int d) {}
            public void afterTextChanged(android.text.Editable e) {
                try { Prefs.setLowSpaceGb(MainActivity.this, Float.parseFloat(e.toString())); } catch (Exception ignored) {}
            }
        });
        low.addView(gbIn);
        low.addView(text("GB 이하일 때만 실행"));
        col.addView(low);
        col.addView(small("공간이 넉넉하면 그 회차는 건너뛰어요. 짧은 간격(예: 30분마다)과 같이 쓰면 '용량 감시'처럼 동작해요."));

        col.addView(check("화면이 꺼져 있으면 켜서 실행 (밤에 충전하며 정리)", Prefs.wakeScreen(this),
                on -> Prefs.setWakeScreen(this, on)));
        col.addView(small("폰 잠금 방식이 '없음'일 때만 가능해요. 패턴·PIN이 있으면 화면을 다시 끄고 잠금 해제 때 실행해요. "
                + "실행이 끝나면 화면을 다시 꺼요."));

        col.addView(check("실패하면 10분 뒤 다시 시도 (최대 2번)", Prefs.retry(this), on -> Prefs.setRetry(this, on)));

        // 4. 자동 감지
        col.addView(header("4. 자동 감지 (선택)"));
        col.addView(small("위 일정과 별개로, 아래 상황이 생기면 알아서 실행해요. 위 '실행 조건'은 똑같이 적용돼요."));

        col.addView(check("구글 포토 백업이 끝나면 실행", Prefs.trigBackup(this), on -> {
            Prefs.setTrigBackup(this, on);
            BackupWatcher.start(this);
        }));
        usageStatus = small("");
        col.addView(usageStatus);
        Button usageBtn = button("사용 정보 접근 허용하기 (필수)");
        usageBtn.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)));
        col.addView(usageBtn);
        Button checkNow = button("업로드 지금 확인 (테스트용)");
        checkNow.setOnClickListener(v -> {
            BackupWatcher.checkNow(this);
            long tx = BackupWatcher.photosTxBytes(this);
            toast(tx < 0 ? "포토 업로드량을 읽을 수 없어요 (권한 확인)" :
                    "포토가 보낸 데이터(기준 시점 이후): " + String.format(Locale.KOREA, "%.1fMB", tx / 1e6));
            refresh();
        });
        col.addView(checkNow);
        col.addView(small("평소에는 아무것도 확인하지 않아요. 새 사진·영상이 생기면 그때부터 1분마다 포토가 올리는 데이터 양을 보다가, "
                + "업로드가 멈추면 바로 실행하고 감시를 멈춰요(보통 사진 찍고 2~3번 확인으로 끝). 15분 안에 업로드가 없으면(Wi-Fi 없음 등) 쉬었다가 "
                + "Wi-Fi 연결이나 충전을 시작할 때 다시 봐요. 포토가 보낸 데이터 '양'만 보고, 사진이나 내용은 볼 수 없어요."));
        notifStatus = small("");
        col.addView(notifStatus);
        Button notifBtn = button("알림 접근 허용하기 (선택)");
        notifBtn.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)));
        col.addView(notifBtn);
        col.addView(small("선택: 포토가 '백업 중' 알림을 띄울 때는 알림으로도 감지해요. 없어도 위 방식으로 동작해요."));

        LinearLayout media = hbox();
        media.addView(check("새 사진·영상이 생기면", Prefs.trigMedia(this), on -> {
            Prefs.setTrigMedia(this, on);
            Triggers.scheduleMediaJob(this);
        }));
        EditText minIn = numberField(String.valueOf(Prefs.mediaDelayMin(this)), false, v -> {
            int m = (int) v;
            if (m >= 1) Prefs.setMediaDelayMin(this, m);
        });
        media.addView(minIn);
        media.addView(text("분 뒤 실행"));
        col.addView(media);
        col.addView(small("백업될 시간을 주려고 기다렸다가 실행해요. 그 사이 사진을 더 찍으면 마지막 사진 기준으로 다시 기다려요."));

        LinearLayout lowT = hbox();
        lowT.addView(check("남은 공간이", Prefs.trigLow(this), on -> {
            Prefs.setTrigLow(this, on);
            Triggers.scheduleLowCheck(this);
        }));
        float tg = Prefs.trigLowGb(this);
        lowT.addView(numberField(tg == (int) tg ? String.valueOf((int) tg) : String.valueOf(tg), true,
                v -> { if (v > 0) Prefs.setTrigLowGb(this, (float) v); }));
        lowT.addView(text("GB 아래로 떨어지면 실행"));
        col.addView(lowT);
        col.addView(small("30분마다, 새 사진이 생길 때, 잠금을 풀 때 확인해요. 계속 부족해도 6시간에 한 번까지만 실행해요."));
        detectInfo = small("");
        col.addView(detectInfo);

        // 3. 테스트
        col.addView(header("5. 지금 실행"));
        Button runNow = button("지금 한 번 실행해 보기");
        runNow.setOnClickListener(v -> {
            FreeUpService s = FreeUpService.instance;
            if (s == null) toast("먼저 접근성 서비스를 켜 주세요");
            else if (s.isRunning()) toast("이미 실행 중이에요");
            else s.startRun("수동");
        });
        col.addView(runNow);
        col.addView(small("알림창을 내려 빠른 설정 편집(연필 아이콘)에서 '포토 공간 확보' 타일을 끌어다 놓으면, "
                + "앱을 열지 않고 바로 실행할 수 있어요. 홈 화면에서 앱 아이콘을 길게 눌러 '지금 실행'을 눌러도 돼요."));

        // 4. 기록
        col.addView(header("마지막 실행"));
        lastResult = text("");
        col.addView(lastResult);
        lastLog = small("");
        lastLog.setTypeface(Typeface.MONOSPACE);
        lastLog.setTextIsSelectable(true);
        col.addView(lastLog);

        // 5. 기록/통계
        col.addView(header("확보 기록"));
        stats = text("");
        col.addView(stats);
        historyText = small("");
        historyText.setTextIsSelectable(true);
        col.addView(historyText);
        Button clear = button("기록 지우기");
        clear.setOnClickListener(v -> { Prefs.clearHistory(this); refresh(); });
        col.addView(clear);

        ScrollView sv = new ScrollView(this);
        sv.addView(col);
        setContentView(sv);

        updateStatus.setText("현재 버전 v1." + Updater.currentVersion(this) + " · 새 버전 확인 중…");
        checkUpdate(false);
    }

    private void checkUpdate(boolean userAsked) {
        Updater.check(this, (latest, notes, err) -> {
            int cur = Updater.currentVersion(this);
            if (err != null) {
                updateStatus.setText("현재 버전 v1." + cur + " · " + err);
                return;
            }
            latestVersion = latest;
            latestNotes = notes == null ? "" : notes;
            if (latest > cur) {
                updateStatus.setText("현재 v1." + cur + " → 새 버전 v1." + latest + " 있어요!");
                updateBtn.setText("업데이트 설치 (v1." + latest + ")");
                if (userAsked || getIntent().getBooleanExtra("doUpdate", false)) {
                    getIntent().removeExtra("doUpdate");
                    confirmUpdate();
                }
            } else {
                updateStatus.setText("현재 버전 v1." + cur + " · 최신 버전이에요");
                updateBtn.setText("업데이트 확인");
                if (userAsked) toast("이미 최신 버전이에요");
            }
        });
    }

    private void onUpdateClick() {
        if (latestVersion > Updater.currentVersion(this)) confirmUpdate();
        else {
            updateStatus.setText("확인 중…");
            checkUpdate(true);
        }
    }

    private void confirmUpdate() {
        // 이 앱의 '출처를 알 수 없는 앱 설치' 허용이 필요 (처음 한 번)
        if (!getPackageManager().canRequestPackageInstalls()) {
            new AlertDialog.Builder(this)
                    .setTitle("설치 권한이 필요해요")
                    .setMessage("다음 화면에서 '이 출처 허용'을 켠 뒤 뒤로 돌아와 업데이트를 다시 눌러 주세요. (처음 한 번만)")
                    .setPositiveButton("설정 열기", (d, w) -> startActivity(new Intent(
                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            android.net.Uri.parse("package:" + getPackageName()))))
                    .setNegativeButton("취소", null)
                    .show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("v1." + latestVersion + " 업데이트")
                .setMessage(latestNotes.isEmpty() ? "새 버전을 설치할까요?" : latestNotes)
                .setPositiveButton("설치", (d, w) -> {
                    updateBtn.setEnabled(false);
                    Updater.downloadAndInstall(this, new Updater.ProgressCb() {
                        @Override public void progress(String msg) { updateStatus.setText(msg); }
                        @Override public void error(String msg) {
                            updateStatus.setText(msg);
                            updateBtn.setEnabled(true);
                        }
                    });
                })
                .setNegativeButton("나중에", null)
                .show();
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        checkUpdate(false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 권한을 막 허용하고 돌아온 경우: 기준값과 새 사진 감지만 준비 (주기 확인 없음)
        BackupWatcher.start(this);
        refresh();
    }

    private void setInterval(int minutes) {
        Prefs.setIntervalMin(this, minutes);
        Scheduler.schedule(this);
        refresh();
        if (minutes < 15) toast("간격이 짧으면 폰을 쓰는 중에도 포토가 자주 열릴 수 있어요");
    }

    private void refresh() {
        boolean on = FreeUpService.instance != null;
        serviceStatus.setText(on ? "상태: 켜짐 ✅" : "상태: 꺼짐 ❌ (켜야 동작해요)");

        int mode = Prefs.mode(this);
        intervalBox.setVisibility(mode == Prefs.MODE_INTERVAL ? View.VISIBLE : View.GONE);
        weekBox.setVisibility(mode == Prefs.MODE_WEEKLY ? View.VISIBLE : View.GONE);
        timesBox.setVisibility(mode == Prefs.MODE_DAILY || mode == Prefs.MODE_WEEKLY ? View.VISIBLE : View.GONE);

        intervalNow.setText("현재: " + fmtMin(Prefs.intervalMin(this)) + "마다");

        timesList.removeAllViews();
        List<Integer> times = Prefs.times(this);
        if (times.isEmpty()) timesList.addView(small("시각을 하나 이상 추가해 주세요"));
        for (int t : times) {
            LinearLayout row = hbox();
            TextView tv = text(String.format(Locale.KOREA, "%02d:%02d", t / 60, t % 60));
            tv.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            row.addView(tv);
            Button del = new Button(this);
            del.setText("삭제");
            del.setOnClickListener(v -> {
                List<Integer> l = Prefs.times(this);
                l.remove(Integer.valueOf(t));
                Prefs.setTimes(this, l);
                Scheduler.schedule(this);
                refresh();
            });
            row.addView(del);
            timesList.addView(row);
        }

        long next = Scheduler.nextTime(this);
        SimpleDateFormat f = new SimpleDateFormat("M월 d일 (E) HH:mm", Locale.KOREA);
        nextRun.setText((next == 0 ? "자동 실행 안 함" : "다음 실행: " + f.format(new Date(next)))
                + (Prefs.pending(this) ? "\n(밀린 실행 1건 대기 중)" : ""));
        skipText.setText(Prefs.lastSkip(this));
        boolean na = Triggers.notifAccessGranted(this);
        notifStatus.setText(na ? "알림 접근: 허용됨 ✅" : "알림 접근: 꺼짐 (선택 사항)");
        usageStatus.setText(BackupWatcher.hasUsageAccess(this)
                ? "사용 정보 접근: 허용됨 ✅" + (Prefs.uploading(this) ? " · 지금 포토가 업로드 중이에요" : "")
                : "사용 정보 접근: 필요 ❌ (아래 버튼에서 '포토 공간 확보'를 켜 주세요)");
        SimpleDateFormat sf = new SimpleDateFormat("M/d HH:mm", Locale.KOREA);
        long bs = Prefs.backupSeen(this), ms = Prefs.lastMediaSeen(this);
        long wc = Prefs.watchCheckedAt(this);
        long wtx = Prefs.watchTx(this);
        detectInfo.setText("마지막 업로드 확인: " + (wc == 0 ? "아직" : sf.format(new Date(wc)))
                + (wtx >= 0 ? String.format(Locale.KOREA, " (포토 누적 송신 %.1fMB)", wtx / 1e6) : "")
                + (BackupWatcher.watching(this) ? " · 지금 감시 중" : " · 대기 (새 사진 생기면 감시)")
                + (Prefs.backupPending(this) ? "\n백업 안 끝난 새 사진 있음" : "")
                + "\n마지막 백업(업로드) 감지: " + (bs == 0 ? "없음" : sf.format(new Date(bs)))
                + "\n마지막 새 사진 감지: " + (ms == 0 ? "없음" : sf.format(new Date(ms))));
        freeNow.setText("현재 남은 공간: " + Scheduler.gb(Scheduler.freeBytes()));
        stats.setText("성공 " + Prefs.successCount(this) + "회 · 지금까지 총 " + Scheduler.gb(Prefs.totalFreed(this)) + " 확보");
        String hist = Prefs.history(this);
        historyText.setText(hist.isEmpty() ? "아직 기록 없음" : hist);
        long last = Prefs.lastRun(this);
        lastResult.setText((last == 0 ? "" : f.format(new Date(last)) + "\n") + Prefs.lastResult(this));
        lastLog.setText(Prefs.lastLog(this));
    }

    private static String fmtMin(int m) {
        if (m % 1440 == 0) return (m / 1440) + "일";
        if (m % 60 == 0) return (m / 60) + "시간";
        if (m > 60) return (m / 60) + "시간 " + (m % 60) + "분";
        return m + "분";
    }

    // ───── 간단한 뷰 헬퍼 ─────
    private interface OnToggle { void set(boolean on); }
    private interface OnNumber { void set(double v); }

    private EditText numberField(String init, boolean decimal, OnNumber cb) {
        EditText e = new EditText(this);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | (decimal ? InputType.TYPE_NUMBER_FLAG_DECIMAL : 0));
        e.setEms(3);
        e.setText(init);
        e.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence a, int b1, int c, int d) {}
            public void onTextChanged(CharSequence a, int b1, int c, int d) {}
            public void afterTextChanged(android.text.Editable ed) {
                try { cb.set(Double.parseDouble(ed.toString())); } catch (Exception ignored) {}
            }
        });
        return e;
    }

    private CheckBox check(String label, boolean checked, OnToggle t) {
        CheckBox cb = new CheckBox(this);
        cb.setText(label);
        cb.setChecked(checked);
        cb.setOnCheckedChangeListener((x, on) -> { t.set(on); refresh(); });
        return cb;
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    private LinearLayout vbox() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(8), dp(4), 0, dp(4));
        return l;
    }

    private LinearLayout hbox() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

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
