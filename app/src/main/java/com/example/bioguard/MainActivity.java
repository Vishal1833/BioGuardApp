package com.example.bioguard;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.TimePickerDialog;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.TimePicker;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.cardview.widget.CardView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.view.WindowCompat;
import android.Manifest;
import android.content.pm.PackageManager;
import android.os.PowerManager;
import android.provider.Settings;
import android.net.Uri;
import android.os.Vibrator;
import android.os.VibrationEffect;
import android.os.Build;
import android.media.AudioManager;
import android.media.ToneGenerator;
import java.util.Calendar;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private DevicePolicyManager devicePolicyManager;
    private ComponentName componentName;
    private CardView cardPower;
    private ImageView imgPowerIcon;
    private TextView tvStatus;
    private View magicRing;

    // New Schedule Variables
    private LinearLayout btnSchedule;
    private LinearLayout btnCancelSchedule;
    private TextView tvScheduleTime;

    private GuardPrefs guardPrefs;

    private static final int PERMISSION_REQUEST_CODE = 1001;
    private android.animation.ObjectAnimator pulseAnimator;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_main);

        // Make Status Bar transparent
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            getWindow().setStatusBarColor(android.graphics.Color.TRANSPARENT);
        }

        // Init Views
        cardPower = findViewById(R.id.cardPower);
        imgPowerIcon = findViewById(R.id.imgPowerIcon);
        tvStatus = findViewById(R.id.tvStatus);
        magicRing = findViewById(R.id.magicRing);
        btnSchedule = findViewById(R.id.btnSchedule);
        btnCancelSchedule = findViewById(R.id.btnCancelSchedule);
        tvScheduleTime = findViewById(R.id.tvScheduleTime);

        // Init Admin
        devicePolicyManager = (DevicePolicyManager) getSystemService(Context.DEVICE_POLICY_SERVICE);
        componentName = new ComponentName(this, AdminReceiver.class);
        guardPrefs = new GuardPrefs(this);

        // Update UI based on current state
        if (guardPrefs.isGuardActive()) {
            checkBatteryOptimization();
            animateButton();
            startGuardService();
        } else {
            resetUI();
        }

        // 1. Power Button Logic
        cardPower.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (devicePolicyManager.isAdminActive(componentName)) {
                    if (!hasPermissions()) {
                        requestPermissions();
                        return;
                    }
                    boolean newState = !guardPrefs.isGuardActive();
                    guardPrefs.setGuardActive(newState);

                    if (newState) {
                        vibrate(250); // Explicit action feedback
                        playCyberSound(true);
                        checkBatteryOptimization();
                        animateButton();
                        startGuardService();
                        v.postDelayed(() -> {
                            devicePolicyManager.lockNow();
                        }, 300);
                    } else {
                        vibratePattern(new long[]{0, 150, 200, 150}); // Explicit action feedback
                        playCyberSound(false);
                        resetUI();
                        stopGuardService();
                    }
                } else {
                    enableAdmin();
                }
            }
        });

        // 2. Schedule Button Logic (Pop-up Clock)
        btnSchedule.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showTimePicker();
            }
        });

        // 3. Cancel Schedule Button Logic
        btnCancelSchedule.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                cancelAlarm();
            }
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopPulseAnimation();
    }

    @Override
    protected void onResume() {
        super.onResume();
        syncUI();
    }

    private void syncUI() {
        if (guardPrefs.isGuardActive()) {
            animateButton();
            startPulseAnimation();
        } else {
            resetUI();
        }
    }

    private void showTimePicker() {
        // Get current time for default selection
        Calendar currentTime = Calendar.getInstance();
        int hour = currentTime.get(Calendar.HOUR_OF_DAY);
        int minute = currentTime.get(Calendar.MINUTE);

        TimePickerDialog timePickerDialog = new TimePickerDialog(this,
                new TimePickerDialog.OnTimeSetListener() {
                    @Override
                    public void onTimeSet(TimePicker view, int selectedHour, int selectedMinute) {
                        setAlarm(selectedHour, selectedMinute);
                    }
                }, hour, minute, false); // false = 12 hour format (AM/PM)

        timePickerDialog.show();
    }

    private void setAlarm(int hour, int minute) {
        AlarmManager alarmManager = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
        Intent intent = new Intent(this, AlarmReceiver.class);
        PendingIntent pendingIntent = PendingIntent.getBroadcast(this, 0, intent, PendingIntent.FLAG_IMMUTABLE);

        Calendar calendar = Calendar.getInstance();
        calendar.set(Calendar.HOUR_OF_DAY, hour);
        calendar.set(Calendar.MINUTE, minute);
        calendar.set(Calendar.SECOND, 0);

        if (calendar.getTimeInMillis() < System.currentTimeMillis()) {
            calendar.add(Calendar.DAY_OF_YEAR, 1);
        }

        alarmManager.setExact(AlarmManager.RTC_WAKEUP, calendar.getTimeInMillis(), pendingIntent);

        vibrate(80); // Definitive tick for schedule set

        // Update UI text
        String timeText = String.format(Locale.getDefault(), "Scheduled: %02d:%02d", hour, minute);
        tvScheduleTime.setText(timeText);
        tvScheduleTime.setTextColor(getResources().getColor(R.color.neon_green));

        Toast.makeText(this, "Auto-Lock set for " + timeText, Toast.LENGTH_SHORT).show();
    }

    private void cancelAlarm() {
        AlarmManager alarmManager = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
        Intent intent = new Intent(this, AlarmReceiver.class);
        PendingIntent pendingIntent = PendingIntent.getBroadcast(this, 0, intent, PendingIntent.FLAG_IMMUTABLE);

        alarmManager.cancel(pendingIntent);
        
        vibrate(50);
        
        tvScheduleTime.setText("Set Timer");
        tvScheduleTime.setTextColor(getResources().getColor(R.color.white));
        
        Toast.makeText(this, "Timer Cancelled", Toast.LENGTH_SHORT).show();
    }

    private void animateButton() {
        imgPowerIcon.setImageResource(R.drawable.ic_shield_cyber);
        imgPowerIcon.setColorFilter(Color.parseColor("#00FFFF"));
        tvStatus.setText("SYSTEM SECURE");
        tvStatus.setTextColor(Color.parseColor("#00FFFF"));

        // Cinematic 3D Leap Animation
        cardPower.animate()
                .scaleX(1.5f)
                .scaleY(1.5f)
                .translationZ(100f)
                .rotationYBy(1080)
                .setDuration(1000)
                .setInterpolator(new android.view.animation.OvershootInterpolator())
                .withEndAction(() -> {
                    cardPower.animate().scaleX(1.0f).scaleY(1.0f).setDuration(400);
                    startPulseAnimation();
                });

        imgPowerIcon.animate()
                .rotationY(1080f) // Triple spin for maximum cyber effect
                .setDuration(900)
                .withEndAction(() -> {
                    imgPowerIcon.setRotationY(0f);
                });

        // Neural Sphere Effect
        magicRing.setVisibility(View.VISIBLE);
        magicRing.setAlpha(0f);
        magicRing.setScaleX(0.4f);
        magicRing.setScaleY(0.4f);
        
        magicRing.animate()
                .alpha(0.6f)
                .scaleX(1.3f)
                .scaleY(1.3f)
                .setDuration(600)
                .start();

        startMagicRingRotation();
    }

    private android.animation.ObjectAnimator ringRotationAnimator;

    private void startMagicRingRotation() {
        if (ringRotationAnimator != null) ringRotationAnimator.cancel();
        
        ringRotationAnimator = android.animation.ObjectAnimator.ofFloat(magicRing, "rotation", 0f, 360f);
        ringRotationAnimator.setDuration(3000); // Slower, more atmospheric rotation
        ringRotationAnimator.setRepeatCount(android.animation.ObjectAnimator.INFINITE);
        ringRotationAnimator.setInterpolator(new android.view.animation.LinearInterpolator());
        ringRotationAnimator.start();
    }

    private void startPulseAnimation() {
        if (pulseAnimator != null) pulseAnimator.cancel();
        
        pulseAnimator = android.animation.ObjectAnimator.ofPropertyValuesHolder(
                cardPower,
                android.animation.PropertyValuesHolder.ofFloat("scaleX", 1.06f),
                android.animation.PropertyValuesHolder.ofFloat("scaleY", 1.06f)
        );
        pulseAnimator.setDuration(1200);
        pulseAnimator.setRepeatCount(android.animation.ObjectAnimator.INFINITE);
        pulseAnimator.setRepeatMode(android.animation.ObjectAnimator.REVERSE);
        pulseAnimator.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
        pulseAnimator.start();
    }

    private void stopPulseAnimation() {
        if (pulseAnimator != null) {
            pulseAnimator.cancel();
            pulseAnimator = null;
        }
        if (ringRotationAnimator != null) {
            ringRotationAnimator.cancel();
            ringRotationAnimator = null;
        }
        magicRing.animate().alpha(0f).scaleX(0.6f).scaleY(0.6f).setDuration(400).withEndAction(() -> {
            magicRing.setVisibility(View.GONE);
        });
        cardPower.setScaleX(1.0f);
        cardPower.setScaleY(1.0f);
    }

    private void resetUI() {
        stopPulseAnimation();
        imgPowerIcon.setImageResource(android.R.drawable.ic_lock_power_off);
        imgPowerIcon.setColorFilter(Color.parseColor("#FF0033"));
        tvStatus.setText("TAP TO SECURE");
        tvStatus.setTextColor(Color.parseColor("#FF0033"));

        cardPower.animate().scaleX(1.0f).scaleY(1.0f).setDuration(200);
    }

    private void playCyberSound(boolean isActivation) {
        new Thread(() -> {
            // Using STREAM_ALARM for maximum loudness
            ToneGenerator tg = new ToneGenerator(AudioManager.STREAM_ALARM, 100);
            try {
                if (isActivation) {
                    // Harsh, loud rising sequence
                    tg.startTone(ToneGenerator.TONE_DTMF_S, 100);
                    Thread.sleep(120);
                    tg.startTone(ToneGenerator.TONE_SUP_PIP, 100);
                } else {
                    // Heavy falling pulse
                    tg.startTone(ToneGenerator.TONE_CDMA_SOFT_ERROR_LITE, 250);
                }
            } catch (Exception e) {
                e.printStackTrace();
            } finally {
                tg.release();
            }
        }).start();
    }

    private void vibrate(long durationMs) {
        Vibrator vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        if (vibrator != null && vibrator.hasVibrator()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE));
            } else {
                vibrator.vibrate(durationMs);
            }
        }
    }

    private void vibratePattern(long[] pattern) {
        Vibrator vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        if (vibrator != null && vibrator.hasVibrator()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1));
            } else {
                vibrator.vibrate(pattern, -1);
            }
        }
    }

    private void enableAdmin() {
        Intent intent = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN);
        intent.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, componentName);
        intent.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Bio Guard needs this permission.");
        startActivity(intent);
    }

    private void startGuardService() {
        Intent serviceIntent = new Intent(this, GuardService.class);
        ContextCompat.startForegroundService(this, serviceIntent);
    }

    private void stopGuardService() {
        Intent serviceIntent = new Intent(this, GuardService.class);
        stopService(serviceIntent);
    }

    private void checkBatteryOptimization() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            if (!pm.isIgnoringBatteryOptimizations(getPackageName())) {
                Intent intent = new Intent();
                intent.setAction(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                intent.setData(Uri.parse("package:" + getPackageName()));
                startActivity(intent);
            }
        }
    }

    private boolean hasPermissions() {
        boolean cameraPermission = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
        boolean locationPermission = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        boolean storagePermission;
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            storagePermission = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED;
        } else {
            storagePermission = ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
        }
        return cameraPermission && storagePermission && locationPermission;
    }

    private void requestPermissions() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            ActivityCompat.requestPermissions(this, new String[]{
                    Manifest.permission.CAMERA,
                    Manifest.permission.READ_MEDIA_IMAGES,
                    Manifest.permission.ACCESS_FINE_LOCATION
            }, PERMISSION_REQUEST_CODE);
        } else {
            ActivityCompat.requestPermissions(this, new String[]{
                    Manifest.permission.CAMERA,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE,
                    Manifest.permission.ACCESS_FINE_LOCATION
            }, PERMISSION_REQUEST_CODE);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @androidx.annotation.NonNull String[] permissions, @androidx.annotation.NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERMISSION_REQUEST_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                // Permission granted, user can try enabling the guard again
                Toast.makeText(this, "Permissions Granted! Try turning on the Guard again.", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "Camera and Storage permissions are required for Intruder Capture.", Toast.LENGTH_LONG).show();
            }
        }
    }
}