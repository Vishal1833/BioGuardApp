package com.example.bioguard;

import android.app.admin.DevicePolicyManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Vibrator;
import android.os.VibrationEffect;
import android.os.Build;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.widget.Toast;

public class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        DevicePolicyManager dpm = (DevicePolicyManager) context.getSystemService(Context.DEVICE_POLICY_SERVICE);
        ComponentName componentName = new ComponentName(context, AdminReceiver.class);

        if (dpm.isAdminActive(componentName)) {
            GuardPrefs prefs = new GuardPrefs(context);
            prefs.setGuardActive(true);

            Intent serviceIntent = new Intent(context, GuardService.class);
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                context.startForegroundService(serviceIntent);
            } else {
                context.startService(serviceIntent);
            }

            dpm.lockNow(); // The Magic Command

            // Trigger vibration alert
            Vibrator vibrator = (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
            if (vibrator != null && vibrator.hasVibrator()) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createOneShot(1500, VibrationEffect.DEFAULT_AMPLITUDE));
                } else {
                    vibrator.vibrate(1500);
                }
            }

            // Play Cyber Alert Sound
            new Thread(() -> {
                ToneGenerator tg = new ToneGenerator(AudioManager.STREAM_ALARM, 100);
                tg.startTone(ToneGenerator.TONE_CDMA_EMERGENCY_RINGBACK, 500);
                tg.release();
            }).start();

            Toast.makeText(context, "Bio Guard: Persistent Guard Enabled by Timer", Toast.LENGTH_LONG).show();
        } else {
            Toast.makeText(context, "Bio Guard Permission Missing!", Toast.LENGTH_SHORT).show();
        }
    }
}