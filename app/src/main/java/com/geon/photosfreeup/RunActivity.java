package com.geon.photosfreeup;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

/** 빠른 설정 타일에서 호출: 화면 없이 바로 실행만 하고 닫힘. */
public class RunActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        FreeUpService s = FreeUpService.instance;
        if (s == null) {
            Toast.makeText(this, "먼저 접근성 서비스를 켜 주세요", Toast.LENGTH_LONG).show();
            startActivity(new Intent(this, MainActivity.class));
        } else if (s.isRunning()) {
            Toast.makeText(this, "이미 실행 중이에요", Toast.LENGTH_SHORT).show();
        } else {
            String t = getIntent().getStringExtra("trigger");
            s.startRun(t != null ? t : "타일");
        }
        finish();
    }
}
