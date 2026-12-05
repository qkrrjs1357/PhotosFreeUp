package com.geon.photosfreeup;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** 재부팅/앱 업데이트 후 알람 다시 예약. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        Scheduler.schedule(c);
        Scheduler.scheduleUpdateCheck(c);
        Triggers.setupAll(c);
    }
}
