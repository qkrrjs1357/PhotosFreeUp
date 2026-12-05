package com.geon.photosfreeup;

import android.app.job.JobParameters;
import android.app.job.JobService;

/** 사진·영상 폴더 변화 감지 (한 번 울리면 다시 등록). */
public class MediaJobService extends JobService {
    @Override
    public boolean onStartJob(JobParameters p) {
        Triggers.onMediaChanged(this);
        Triggers.checkLowSpace(this);
        Triggers.scheduleMediaJob(this);
        return false;
    }

    @Override
    public boolean onStopJob(JobParameters p) { return false; }
}
