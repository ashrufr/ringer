package com.ringer.app;

import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.BitmapFactory;
import android.os.Build;
import android.os.Bundle;
import android.view.WindowManager;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import java.io.File;

public class CallActivity extends AppCompatActivity {

    private TextView callerText;
    private ImageButton acceptButton;
    private ImageButton rejectButton;
    private ImageView callBackground;

    private final BroadcastReceiver stopReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            finish();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
            KeyguardManager keyguardManager = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
            keyguardManager.requestDismissKeyguard(this, null);
        } else {
            getWindow().addFlags(
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED |
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON |
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            );
        }

        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        setContentView(R.layout.activity_call);

        callerText = findViewById(R.id.caller_text);
        acceptButton = findViewById(R.id.accept_button);
        rejectButton = findViewById(R.id.reject_button);
        callBackground = findViewById(R.id.call_background);

        callerText.setText("Incoming Call...\nRinger Active");

        String callerName = getIntent().getStringExtra(RingerService.EXTRA_CALLER_NAME);
        if (callerName != null && !callerName.isEmpty()) {
            callerText.setText(callerName);
        }

        String bgPath = getIntent().getStringExtra(RingerService.EXTRA_BG_PATH);
        if (bgPath != null) {
            File bgFile = new File(bgPath);
            if (bgFile.exists()) {
                callBackground.setImageBitmap(BitmapFactory.decodeFile(bgPath));
                callBackground.setVisibility(ImageView.VISIBLE);
            }
        }

        acceptButton.setOnClickListener(v -> stopAndFinish());
        rejectButton.setOnClickListener(v -> stopAndFinish());
    }

    private void stopAndFinish() {
        Intent stopIntent = new Intent(this, RingerService.class);
        stopIntent.setAction(RingerService.ACTION_STOP);
        startService(stopIntent);
        finish();
    }

    @Override
    protected void onResume() {
        super.onResume();
        IntentFilter filter = new IntentFilter(RingerService.ACTION_CALL_STOPPED);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(stopReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(stopReceiver, filter);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        try {
            unregisterReceiver(stopReceiver);
        } catch (IllegalArgumentException ignored) {}
    }

    @Override
    public void onBackPressed() {
    }
}
