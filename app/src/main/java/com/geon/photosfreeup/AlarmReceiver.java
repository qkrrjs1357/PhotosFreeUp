package com.geon.photosfreeup;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** 예약 시각 도달: '밀린 실행'으로 표시하고, 가능하면 바로 실행. */
public class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        Prefs.setPending(c, true);
        Prefs.setAnchor(c, System.currentTimeMillis());
        Scheduler.schedule(c);
        Scheduler.tryRunPending(c);
    }
}
