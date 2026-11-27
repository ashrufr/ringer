package com.ringer.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.Build;
import android.os.CountDownTimer;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.util.Log;

import androidx.core.app.NotificationCompat;

import java.io.File;

public class RingerService extends Service {

    private static final String TAG = "RingerService";

    static final String ACTION_START = "com.ringer.app.ACTION_START";
    static final String ACTION_STOP = "com.ringer.app.ACTION_STOP";
    static final String EXTRA_COUNTDOWN_SECONDS = "countdown_seconds";
    static final String EXTRA_FILE_URI = "file_uri";
    static final String EXTRA_BG_PATH = "bg_path";
    static final String EXTRA_VOLUME = "volume";
    static final String EXTRA_CALLER_NAME = "caller_name";
    static final String ACTION_CALL_STOPPED = "com.ringer.app.CALL_STOPPED";

    private static final String CHANNEL_ID = "ringer_channel";
    private static final int NOTIFICATION_ID = 1001;

    private MediaPlayer mediaPlayer;
    private MediaSession mediaSession;
    private PowerManager.WakeLock wakeLock;
    private Vibrator vibrator;
    private Handler handler = new Handler(Looper.getMainLooper());
    private CountDownTimer countDownTimer;
    private boolean isRinging = false;
    private String bgPath;
    private float ringerVolume = 0.8f;
    private int originalStreamVolume = -1;
    private String callerName = "Unknown";

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) {
            stopSelf();
            return START_NOT_STICKY;
        }

        String action = intent.getAction();

        if (ACTION_STOP.equals(action)) {
            stopRinging();
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }

        if (ACTION_START.equals(action)) {
            int seconds = intent.getIntExtra(EXTRA_COUNTDOWN_SECONDS, 0);
            String fileUriStr = intent.getStringExtra(EXTRA_FILE_URI);

            if (seconds <= 0 || fileUriStr == null) {
                stopSelf();
                return START_NOT_STICKY;
            }

            Uri fileUri = Uri.parse(fileUriStr);
            bgPath = intent.getStringExtra(EXTRA_BG_PATH);
            ringerVolume = intent.getIntExtra(EXTRA_VOLUME, 80) / 100f;
            callerName = intent.getStringExtra(EXTRA_CALLER_NAME);
            if (callerName == null || callerName.isEmpty()) callerName = "Unknown";
            File mp3File = new File(fileUri.getPath());
            if (!mp3File.exists()) {
                Log.e(TAG, "MP3 file does not exist: " + fileUri.getPath());
                stopSelf();
                return START_NOT_STICKY;
            }

            setupMediaSession();

            Notification notification = buildNotification("Calling in " + seconds + "s");
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_ID, notification,
                        android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            } else {
                startForeground(NOTIFICATION_ID, notification);
            }

            acquireWakeLock();
            startCountdown(seconds, fileUri);

            return START_NOT_STICKY;
        }

        return START_NOT_STICKY;
    }

    private void setupMediaSession() {
        if (mediaSession != null) {
            mediaSession.release();
        }
        mediaSession = new MediaSession(this, "RingerService");
        mediaSession.setPlaybackState(new PlaybackState.Builder()
                .setState(PlaybackState.STATE_PLAYING, 0, 1.0f)
                .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_STOP)
                .build());
        mediaSession.setActive(true);
    }

    private void startCountdown(int seconds, Uri fileUri) {
        if (countDownTimer != null) {
            countDownTimer.cancel();
        }

        long millisTotal = seconds * 1000L;

        countDownTimer = new CountDownTimer(millisTotal, 1000) {
            @Override
            public void onTick(long millisUntilFinished) {
                int secsLeft = (int) (millisUntilFinished / 1000) + 1;
                Notification n = buildNotification("Calling in " + secsLeft + "s");
                NotificationManager nm = getSystemService(NotificationManager.class);
                nm.notify(NOTIFICATION_ID, n);

                if (!isRinging && vibrator != null && vibrator.hasVibrator()) {
                    long[] tick = {0, 100};
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        vibrator.vibrate(VibrationEffect.createOneShot(50, VibrationEffect.DEFAULT_AMPLITUDE));
                    } else {
                        vibrator.vibrate(50);
                    }
                }
            }

            @Override
            public void onFinish() {
                startRinging(fileUri);
            }
        };
        countDownTimer.start();
    }

    private void startRinging(Uri fileUri) {
        isRinging = true;
        stopVibration();

        Notification notification = buildNotification("Incoming call - tap to stop");
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.notify(NOTIFICATION_ID, notification);

        startVibrationRing();

        try {
            mediaPlayer = new MediaPlayer();

            mediaPlayer.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build());

            String path = fileUri.getPath();
            Log.d(TAG, "Loading MP3 from: " + path);

            if (path != null && path.startsWith("/")) {
                mediaPlayer.setDataSource(path);
            } else {
                mediaPlayer.setDataSource(getApplicationContext(), fileUri);
            }

            mediaPlayer.setLooping(true);

            mediaPlayer.setOnPreparedListener(mp -> {
                Log.d(TAG, "MediaPlayer prepared, starting playback at volume " + ringerVolume);
                mp.setVolume(ringerVolume, ringerVolume);

                AudioManager audioManager = (AudioManager) getSystemService(AUDIO_SERVICE);
                if (audioManager != null) {
                    originalStreamVolume = audioManager.getStreamVolume(AudioManager.STREAM_RING);
                    int maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_RING);
                    int targetVol = Math.round(ringerVolume * maxVol);
                    audioManager.setStreamVolume(AudioManager.STREAM_RING, targetVol, 0);
                }

                mp.start();
            });

            mediaPlayer.setOnErrorListener((mp, what, extra) -> {
                Log.e(TAG, "MediaPlayer error: what=" + what + " extra=" + extra);
                return true;
            });

            mediaPlayer.prepareAsync();
        } catch (Exception e) {
            Log.e(TAG, "Failed to create/start MediaPlayer", e);
        }

        Intent callIntent = new Intent(this, CallActivity.class);
        callIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK |
                Intent.FLAG_ACTIVITY_NO_USER_ACTION |
                Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);
        if (bgPath != null) {
            callIntent.putExtra(EXTRA_BG_PATH, bgPath);
        }
        callIntent.putExtra(EXTRA_CALLER_NAME, callerName);
        Log.d(TAG, "Starting CallActivity");
        startActivity(callIntent);
    }

    private void stopRinging() {
        if (countDownTimer != null) {
            countDownTimer.cancel();
            countDownTimer = null;
        }

        if (mediaPlayer != null) {
            try {
                if (mediaPlayer.isPlaying()) {
                    mediaPlayer.stop();
                }
                mediaPlayer.release();
            } catch (Exception e) {
                Log.e(TAG, "Error stopping MediaPlayer", e);
            }
            mediaPlayer = null;
        }

        if (mediaSession != null) {
            mediaSession.setActive(false);
            mediaSession.release();
            mediaSession = null;
        }

        stopVibration();
        releaseWakeLock();

        if (originalStreamVolume >= 0) {
            AudioManager audioManager = (AudioManager) getSystemService(AUDIO_SERVICE);
            if (audioManager != null) {
                audioManager.setStreamVolume(AudioManager.STREAM_RING, originalStreamVolume, 0);
            }
            originalStreamVolume = -1;
        }

        isRinging = false;

        Intent broadcastIntent = new Intent(ACTION_CALL_STOPPED);
        sendBroadcast(broadcastIntent);
    }

    private void startVibrationRing() {
        long[] pattern = {0, 1000, 500};
        vibratePattern(pattern, 0);
    }

    private void vibratePattern(long[] pattern, int repeat) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                VibratorManager vm = (VibratorManager) getSystemService(VIBRATOR_MANAGER_SERVICE);
                vibrator = vm.getDefaultVibrator();
            } else {
                vibrator = (Vibrator) getSystemService(VIBRATOR_SERVICE);
            }
            if (vibrator != null && vibrator.hasVibrator()) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createWaveform(pattern, repeat));
                } else {
                    vibrator.vibrate(pattern, repeat);
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Vibration failed", e);
        }
    }

    private void stopVibration() {
        if (vibrator != null) {
            try {
                vibrator.cancel();
            } catch (Exception e) {
                Log.e(TAG, "Error stopping vibration", e);
            }
        }
    }

    private void acquireWakeLock() {
        try {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            wakeLock = pm.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP,
                    "ringer:call_wakelock"
            );
            wakeLock.acquire(60 * 60 * 1000L);
        } catch (Exception e) {
            Log.e(TAG, "Failed to acquire WakeLock", e);
        }
    }

    private void releaseWakeLock() {
        if (wakeLock != null && wakeLock.isHeld()) {
            wakeLock.release();
            wakeLock = null;
        }
    }

    private Notification buildNotification(String text) {
        Intent notificationIntent = new Intent(this, CallActivity.class);
        notificationIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pendingIntent = PendingIntent.getActivity(this, 0, notificationIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("Ringer")
                .setContentText(text)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentIntent(pendingIntent)
                .setOngoing(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setSilent(true)
                .build();
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "Ringer Alert",
                    NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription("Incoming call simulation alert");
            channel.enableVibration(false);
            channel.setSound(null, null);
            NotificationManager nm = getSystemService(NotificationManager.class);
            nm.createNotificationChannel(channel);
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        stopRinging();
    }
}
