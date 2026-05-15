package com.example.bioguard;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import androidx.core.content.ContextCompat;

public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            GuardPrefs prefs = new GuardPrefs(context);
            if (prefs.isGuardActive()) {
                android.widget.Toast.makeText(context, "BioGuard: Restoring Protection...", android.widget.Toast.LENGTH_LONG).show();
                Intent serviceIntent = new Intent(context, GuardService.class);
                ContextCompat.startForegroundService(context, serviceIntent);
            }
        }
    }
}
