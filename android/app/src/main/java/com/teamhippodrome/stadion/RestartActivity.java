package com.teamhippodrome.stadion;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;

// Runs in a process of its own (AndroidManifest.xml) and only for a moment, see StadionActivity.dsRestart.
public final class RestartActivity extends Activity {
    static final String PID = "pid";

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        int old = getIntent().getIntExtra(PID, 0);
        if (old > 0 && old != Process.myPid()) Process.killProcess(old); // (Android allows this only for the app's own)
        // Android has to notice the end first, or it hands the new start to the old process.
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            startActivity(new Intent(this, StadionActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            finish();
        }, 300);
    }
}
