package com.example.bioguard;

import android.app.admin.DeviceAdminReceiver;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.widget.Toast;

public class AdminReceiver extends DeviceAdminReceiver {

    @Override
    public void onEnabled(Context context, Intent intent) {
        super.onEnabled(context, intent);
        Toast.makeText(context, "Bio Guard Enabled!", Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onPasswordSucceeded(Context context, Intent intent) {
        super.onPasswordSucceeded(context, intent);
        
        GuardPrefs prefs = new GuardPrefs(context);
        prefs.resetFailedAttempts(); // Reset failures on success

        if (prefs.isGuardActive()) {
            DevicePolicyManager dpm = (DevicePolicyManager) context.getSystemService(Context.DEVICE_POLICY_SERVICE);
            ComponentName cn = new ComponentName(context, AdminReceiver.class);
            
            // Re-apply the policy immediately after unlock
            int biometricFlag = 0;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                biometricFlag = DevicePolicyManager.KEYGUARD_DISABLE_BIOMETRICS;
            }

            int features = (DevicePolicyManager.KEYGUARD_DISABLE_FINGERPRINT |
                    DevicePolicyManager.KEYGUARD_DISABLE_FACE |
                    DevicePolicyManager.KEYGUARD_DISABLE_IRIS |
                    DevicePolicyManager.KEYGUARD_DISABLE_TRUST_AGENTS |
                    biometricFlag);

            try {
                dpm.setKeyguardDisabledFeatures(cn, DevicePolicyManager.KEYGUARD_DISABLE_FEATURES_NONE);
                dpm.setKeyguardDisabledFeatures(cn, features);
                Toast.makeText(context, "BioGuard: Policy Re-Applied After Unlock", Toast.LENGTH_SHORT).show();
            } catch (SecurityException e) {
                e.printStackTrace();
            }
        }
    }

    @Override
    public void onPasswordFailed(Context context, Intent intent) {
        super.onPasswordFailed(context, intent);
        
        GuardPrefs prefs = new GuardPrefs(context);
        if (prefs.isGuardActive()) {
            prefs.incrementFailedAttempts();
            int failedCount = prefs.getFailedAttempts();
            
            if (failedCount >= 3) {
                Toast.makeText(context, "INTRUDER DETECTED! Capturing photos...", Toast.LENGTH_LONG).show();
                Intent serviceIntent = new Intent(context, CameraService.class);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(serviceIntent);
                } else {
                    context.startService(serviceIntent);
                }
            } else {
                Toast.makeText(context, "Wrong PIN! Attempt: " + failedCount + "/3", Toast.LENGTH_SHORT).show();
            }
        }
    }
}