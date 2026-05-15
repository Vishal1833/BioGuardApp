package com.example.bioguard;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.app.admin.DevicePolicyManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.widget.Toast;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

public class GuardService extends Service {
    private static final String CHANNEL_ID = "GuardServiceChannel";
    public static final String ACTION_STOP_GUARD = "com.example.bioguard.STOP_GUARD";
    private DevicePolicyManager devicePolicyManager;
    private ComponentName componentName;
    private GuardPrefs prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable watchdogRunnable = new Runnable() {
        @Override
        public void run() {
            // Periodic policy reinforcement
            updateKeyguardFeatures(true);
            handler.postDelayed(this, 30000); // Reduce frequency for production (30s)
        }
    };

    private void updateKeyguardFeatures(boolean disable) {
        if (devicePolicyManager.isAdminActive(componentName)) {
            // API 28+ Biometric Disable
            int biometricFlag = 0;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                biometricFlag = DevicePolicyManager.KEYGUARD_DISABLE_BIOMETRICS;
            }

            int features = disable ? (DevicePolicyManager.KEYGUARD_DISABLE_FINGERPRINT |
                    DevicePolicyManager.KEYGUARD_DISABLE_FACE |
                    DevicePolicyManager.KEYGUARD_DISABLE_IRIS |
                    DevicePolicyManager.KEYGUARD_DISABLE_TRUST_AGENTS |
                    biometricFlag)
                    : DevicePolicyManager.KEYGUARD_DISABLE_FEATURES_NONE;

            try {
                // FORCE REFRESH: Clear then Set
                devicePolicyManager.setKeyguardDisabledFeatures(componentName, DevicePolicyManager.KEYGUARD_DISABLE_FEATURES_NONE);
                devicePolicyManager.setKeyguardDisabledFeatures(componentName, features);
            } catch (SecurityException e) {
                e.printStackTrace();
            }
        }
    }

    private final BroadcastReceiver screenStateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            if (Intent.ACTION_SCREEN_OFF.equals(action)) {
                updateKeyguardFeatures(true);
                devicePolicyManager.lockNow();
            } else if (Intent.ACTION_USER_PRESENT.equals(action)) {
                updateKeyguardFeatures(true);
            } else if (Intent.ACTION_SCREEN_ON.equals(action)) {
                 updateKeyguardFeatures(true);
            }
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        // Initialize Admin
        devicePolicyManager = (DevicePolicyManager) getSystemService(Context.DEVICE_POLICY_SERVICE);
        componentName = new ComponentName(this, AdminReceiver.class);
        prefs = new GuardPrefs(this);

        createNotificationChannel();
        startForeground(1, buildNotification());

        // Enable Force PIN by disabling biometrics
        updateKeyguardFeatures(true);

        // Register screen state receiver
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_USER_PRESENT);
        registerReceiver(screenStateReceiver, filter);

        // Start aggressive watchdog
        handler.post(watchdogRunnable);
    }

    private Notification buildNotification() {
        Intent stopIntent = new Intent(this, GuardService.class);
        stopIntent.setAction(ACTION_STOP_GUARD);
        PendingIntent stopPendingIntent = PendingIntent.getService(this, 0, stopIntent, PendingIntent.FLAG_IMMUTABLE);

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("BioGuard Active")
                .setContentText("Persistent protection is enabled.")
                .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "STOP PROTECTION", stopPendingIntent)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setOngoing(true)
                .build();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // Reinforce policy on every start
        updateKeyguardFeatures(true);

        if (intent != null && ACTION_STOP_GUARD.equals(intent.getAction())) {
            prefs.setGuardActive(false);
            stopSelf();
            return START_NOT_STICKY;
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        // Stop watchdog
        handler.removeCallbacks(watchdogRunnable);

        // Unregister receiver
        try {
            unregisterReceiver(screenStateReceiver);
        } catch (Exception e) {
            e.printStackTrace();
        }

        // Only re-enable biometrics if the guard is actually supposed to be off
        if (!prefs.isGuardActive()) {
            updateKeyguardFeatures(false);
        }
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel serviceChannel = new NotificationChannel(
                    CHANNEL_ID,
                    "Guard Service Channel",
                    NotificationManager.IMPORTANCE_LOW);
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(serviceChannel);
            }
        }
    }
}
