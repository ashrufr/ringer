package com.ringer.app;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

public class MainActivity extends AppCompatActivity {

    private static final String PREFS_NAME = "ringer_prefs";
    private static final String KEY_MP3_PATH = "mp3_path";
    private static final String KEY_BG_PATH = "bg_path";
    private static final String KEY_CALLER_NAME = "caller_name";
    private static final String KEY_VOLUME = "volume";

    private EditText timeoutInput;
    private EditText callerNameInput;
    private TextView filenameDisplay;
    private TextView bgDisplay;
    private Button selectFileButton;
    private Button selectBgButton;
    private Button startButton;
    private ImageView bgPreview;
    private SeekBar volumeSlider;
    private Uri selectedFileUri;
    private Uri selectedBgUri;
    private File localMp3;
    private File localBg;
    private int countdownValue = 0;

    private final ActivityResultLauncher<String> filePickerLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) {
                    selectedFileUri = uri;
                    localMp3 = copyUriToPrivate(uri, "ringer_ringtone.mp3");
                    if (localMp3 != null) {
                        filenameDisplay.setText(getFileName(uri));
                    } else {
                        filenameDisplay.setText("Failed to copy file");
                    }
                }
            });

    private final ActivityResultLauncher<String> bgPickerLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) {
                    selectedBgUri = uri;
                    localBg = copyUriToPrivate(uri, "ringer_background.jpg");
                    if (localBg != null) {
                        bgDisplay.setText(getFileName(uri));
                        bgPreview.setImageBitmap(BitmapFactory.decodeFile(localBg.getAbsolutePath()));
                        bgPreview.setVisibility(ImageView.VISIBLE);
                    } else {
                        bgDisplay.setText("Failed to copy image");
                    }
                }
            });

    private final ActivityResultLauncher<String> notificationPermLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                requestPermissionsAndStart();
            });

    private final ActivityResultLauncher<Intent> overlayPermLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (Settings.canDrawOverlays(this)) {
                    launchCountdown();
                } else {
                    Toast.makeText(this, "Overlay permission is required to show the call screen", Toast.LENGTH_LONG).show();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        timeoutInput = findViewById(R.id.timeout_input);
        callerNameInput = findViewById(R.id.caller_name_input);
        filenameDisplay = findViewById(R.id.filename_display);
        bgDisplay = findViewById(R.id.bg_display);
        selectFileButton = findViewById(R.id.select_file_button);
        selectBgButton = findViewById(R.id.select_bg_button);
        startButton = findViewById(R.id.start_button);
        bgPreview = findViewById(R.id.bg_preview);
        volumeSlider = findViewById(R.id.volume_slider);

        loadSavedSelections();

        selectFileButton.setOnClickListener(v -> {
            filePickerLauncher.launch("audio/*");
        });

        selectBgButton.setOnClickListener(v -> {
            bgPickerLauncher.launch("image/*");
        });

        startButton.setOnClickListener(v -> {
            if (localMp3 == null) {
                Toast.makeText(this, "Please select an MP3 file", Toast.LENGTH_SHORT).show();
                return;
            }
            String timeoutStr = timeoutInput.getText().toString().trim();
            if (timeoutStr.isEmpty()) {
                Toast.makeText(this, "Please enter a timeout in seconds", Toast.LENGTH_SHORT).show();
                return;
            }
            try {
                countdownValue = Integer.parseInt(timeoutStr);
                if (countdownValue <= 0) {
                    Toast.makeText(this, "Timeout must be positive", Toast.LENGTH_SHORT).show();
                    return;
                }
            } catch (NumberFormatException e) {
                Toast.makeText(this, "Invalid timeout value", Toast.LENGTH_SHORT).show();
                return;
            }

            saveSelections();
            requestPermissionsAndStart();
        });
    }

    private void saveSelections() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        SharedPreferences.Editor editor = prefs.edit();
        if (localMp3 != null) {
            editor.putString(KEY_MP3_PATH, localMp3.getAbsolutePath());
        }
        if (localBg != null) {
            editor.putString(KEY_BG_PATH, localBg.getAbsolutePath());
        }
        editor.putString(KEY_CALLER_NAME, callerNameInput.getText().toString().trim());
        editor.putInt(KEY_VOLUME, volumeSlider.getProgress());
        editor.apply();
    }

    private void loadSavedSelections() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String mp3Path = prefs.getString(KEY_MP3_PATH, null);
        String bgPath = prefs.getString(KEY_BG_PATH, null);
        String callerName = prefs.getString(KEY_CALLER_NAME, null);
        int volume = prefs.getInt(KEY_VOLUME, 80);

        volumeSlider.setProgress(volume);

        if (callerName != null) {
            callerNameInput.setText(callerName);
        }

        if (mp3Path != null) {
            localMp3 = new File(mp3Path);
            if (localMp3.exists()) {
                filenameDisplay.setText(localMp3.getName());
            } else {
                localMp3 = null;
            }
        }

        if (bgPath != null) {
            localBg = new File(bgPath);
            if (localBg.exists()) {
                bgDisplay.setText(localBg.getName());
                bgPreview.setImageBitmap(BitmapFactory.decodeFile(localBg.getAbsolutePath()));
                bgPreview.setVisibility(ImageView.VISIBLE);
            } else {
                localBg = null;
            }
        }
    }

    private void requestPermissionsAndStart() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
                return;
            }
        }

        if (!Settings.canDrawOverlays(this)) {
            try {
                Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName()));
                overlayPermLauncher.launch(intent);
            } catch (Exception e) {
                Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION);
                overlayPermLauncher.launch(intent);
            }
            return;
        }

        launchCountdown();
    }

    private void launchCountdown() {
        if (localMp3 == null || !localMp3.exists()) {
            Toast.makeText(this, "MP3 file not found", Toast.LENGTH_SHORT).show();
            return;
        }

        String callerName = callerNameInput.getText().toString().trim();
        if (callerName.isEmpty()) {
            callerName = "Unknown";
        }
        int volume = volumeSlider.getProgress();

        Intent serviceIntent = new Intent(this, RingerService.class);
        serviceIntent.setAction(RingerService.ACTION_START);
        serviceIntent.putExtra(RingerService.EXTRA_COUNTDOWN_SECONDS, countdownValue);
        serviceIntent.putExtra(RingerService.EXTRA_FILE_URI, Uri.fromFile(localMp3).toString());
        serviceIntent.putExtra(RingerService.EXTRA_VOLUME, volume);
        serviceIntent.putExtra(RingerService.EXTRA_CALLER_NAME, callerName);
        if (localBg != null && localBg.exists()) {
            serviceIntent.putExtra(RingerService.EXTRA_BG_PATH, localBg.getAbsolutePath());
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent);
        } else {
            startService(serviceIntent);
        }

        Toast.makeText(this, "Ringer armed! Call in " + countdownValue + "s", Toast.LENGTH_SHORT).show();
    }

    private File copyUriToPrivate(Uri uri, String fileName) {
        File outFile = new File(getFilesDir(), fileName);
        try {
            InputStream in = getContentResolver().openInputStream(uri);
            if (in == null) return null;
            FileOutputStream out = new FileOutputStream(outFile);
            byte[] buf = new byte[4096];
            int len;
            while ((len = in.read(buf)) > 0) {
                out.write(buf, 0, len);
            }
            out.close();
            in.close();
            return outFile;
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    private String getFileName(Uri uri) {
        String name = "unknown";
        if ("content".equals(uri.getScheme())) {
            try (Cursor cursor = getContentResolver().query(uri, null, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    int idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                    if (idx >= 0) {
                        name = cursor.getString(idx);
                    }
                }
            }
        }
        if (name.equals("unknown")) {
            name = uri.getPath();
            if (name != null) {
                int cut = name.lastIndexOf('/');
                if (cut >= 0) {
                    name = name.substring(cut + 1);
                }
            }
        }
        return name;
    }
}
