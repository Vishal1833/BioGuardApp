package com.example.bioguard;

import android.content.Context;
import android.content.SharedPreferences;

public class GuardPrefs {
    private static final String PREF_NAME = "BioGuardPrefs";
    private static final String KEY_GUARD_ACTIVE = "is_guard_active";
    private static final String KEY_FAILED_ATTEMPTS = "failed_attempts";
    private final SharedPreferences prefs;

    public GuardPrefs(Context context) {
        prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public boolean isGuardActive() {
        return prefs.getBoolean(KEY_GUARD_ACTIVE, false);
    }

    public void setGuardActive(boolean active) {
        prefs.edit().putBoolean(KEY_GUARD_ACTIVE, active).commit();
    }

    public int getFailedAttempts() {
        return prefs.getInt(KEY_FAILED_ATTEMPTS, 0);
    }

    public void incrementFailedAttempts() {
        int current = getFailedAttempts();
        prefs.edit().putInt(KEY_FAILED_ATTEMPTS, current + 1).commit();
    }

    public void resetFailedAttempts() {
        prefs.edit().putInt(KEY_FAILED_ATTEMPTS, 0).commit();
    }
}
