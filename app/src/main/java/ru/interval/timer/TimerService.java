package ru.interval.timer;

import android.app.*;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.os.*;
import java.util.Locale;

public final class TimerService extends Service {
    public static final String START = "ru.interval.timer.START";
    public static final String STOP = "ru.interval.timer.STOP";
    private static final String CHANNEL = "interval_timer";
    private static final int NOTIFICATION_ID = 1;
    private final IntervalClock clock = new IntervalClock();
    private final IntervalCues cues = new IntervalCues();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final LocalBinder binder = new LocalBinder();
    private PowerManager.WakeLock wakeLock;
    private SpeechSettings speech;
    private SoundPool sounds;
    private int midpointSound, midpointStream;
    private boolean soundLoaded;
    private long announced;
    private long notificationSecond = -1;
    private Listener listener;

    public interface Listener { void onUpdate(IntervalClock.Snapshot state, String voiceStatus); }
    public final class LocalBinder extends Binder {
        public TimerService service() { return TimerService.this; }
    }

    public void setListener(Listener next) { listener = next; publish(); }
    public IntervalClock.Snapshot snapshot() { return clock.snapshot(SystemClock.elapsedRealtime()); }
    public SpeechSettings speechSettings() { return speech; }

    @Override public void onCreate() {
        super.onCreate();
        NotificationChannel channel = new NotificationChannel(CHANNEL, "Работа таймера", NotificationManager.IMPORTANCE_LOW);
        channel.setSound(null, null);
        getSystemService(NotificationManager.class).createNotificationChannel(channel);
        wakeLock = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "interval:timer");
        // The activity requests the user's Doze exemption: without it, Android ignores
        // even a foreground service's partial wake lock while the device is idle.
        wakeLock.setReferenceCounted(false);
        speech = new SpeechSettings(this, this::publish);
        sounds = new SoundPool.Builder().setMaxStreams(1)
            .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build();
        sounds.setOnLoadCompleteListener((pool, sample, status) -> soundLoaded = status == 0);
        midpointSound = sounds.load(this, R.raw.midpoint_beep, 1);
    }

    @Override public IBinder onBind(Intent intent) { return binder; }

    // The session deliberately has no time limit. Stop and onDestroy release the lock;
    // process death also releases it. A visible foreground notification offers Stop.
    @android.annotation.SuppressLint("WakelockTimeout")
    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && START.equals(intent.getAction())) {
            // Enter foreground promptly even if a duplicate start arrives.
            Notification notification = notification(snapshot());
            if (Build.VERSION.SDK_INT >= 34) startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            else startForeground(NOTIFICATION_ID, notification);
            if (!snapshot().running) {
                int seconds = intent.getIntExtra("duration_seconds", 60);
                if (seconds < 1 || seconds > IntervalClock.MAX_SECONDS) { stopTimer(); return START_NOT_STICKY; }
                clock.startSeconds(seconds, SystemClock.elapsedRealtime());
                announced = 0;
                cues.reset();
                notificationSecond = -1;
                if (!wakeLock.isHeld()) wakeLock.acquire();
                handler.removeCallbacks(tick);
                tick.run();
            }
        } else if (intent != null && STOP.equals(intent.getAction())) {
            stopTimer();
        }
        // Never silently restart a stopped process with a reset interval count.
        return START_NOT_STICKY;
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            IntervalClock.Snapshot state = snapshot();
            if (!state.running) return;
            if (state.completed > announced) {
                announced = state.completed;
                speech.announce(announced);
            }
            if (cues.midpointReached(state) && soundLoaded) {
                midpointStream = sounds.play(midpointSound, 0.5f, 0.5f, 1, 0, 1f);
            }
            long second = state.elapsedMs / 1000;
            if (second != notificationSecond) {
                notificationSecond = second;
                getSystemService(NotificationManager.class).notify(NOTIFICATION_ID, notification(state));
            }
            publish();
            long nextCue = state.elapsedMs < state.durationMs / 2 ? state.durationMs / 2 : state.durationMs;
            handler.postDelayed(this, Math.min(200, Math.max(1, nextCue - state.elapsedMs)));
        }
    };

    private void publish() { if (listener != null) listener.onUpdate(snapshot(), speech.status()); }

    private void stopTimer() {
        clock.stop(SystemClock.elapsedRealtime());
        handler.removeCallbacks(tick);
        if (speech != null) speech.stop();
        if (sounds != null) sounds.stop(midpointStream);
        if (wakeLock.isHeld()) wakeLock.release();
        stopForeground(STOP_FOREGROUND_REMOVE);
        publish();
        stopSelf();
    }

    private Notification notification(IntervalClock.Snapshot state) {
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop = PendingIntent.getService(this, 1, new Intent(this, TimerService.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_timer)
            .setContentTitle("Интервал " + (state.completed + 1))
            .setContentText("Прошло " + formatTime(state.elapsedMs) + " из " + formatTime(state.durationMs))
            .setProgress(1000, (int) (state.elapsedMs * 1000 / state.durationMs), false)
            .setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true)
            .addAction(new Notification.Action.Builder(null, "Стоп", stop).build()).build();
    }

    public static String formatTime(long milliseconds) {
        long seconds = milliseconds / 1000;
        return String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60);
    }

    @Override public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        if (speech != null) speech.close();
        if (sounds != null) sounds.release();
        listener = null;
        super.onDestroy();
    }
}
