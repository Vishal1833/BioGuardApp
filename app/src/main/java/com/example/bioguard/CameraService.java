package com.example.bioguard;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Matrix;
import android.location.Location;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;
import android.provider.MediaStore;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.ImageProxy;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.LifecycleRegistry;
import com.google.common.util.concurrent.ListenableFuture;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class CameraService extends Service implements LifecycleOwner {
    private static final String TAG = "CameraService";
    private static final String CHANNEL_ID = "CameraServiceChannel";
    private ExecutorService cameraExecutor;
    private LifecycleRegistry lifecycleRegistry;
    private ImageCapture imageCapture;

    @Override
    public void onCreate() {
        super.onCreate();
        lifecycleRegistry = new LifecycleRegistry(this);
        lifecycleRegistry.setCurrentState(Lifecycle.State.CREATED);
        cameraExecutor = Executors.newSingleThreadExecutor();
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Notification notification = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("BioGuard Security")
                .setContentText("Securing device...")
                .setSmallIcon(android.R.drawable.ic_menu_camera)
                .build();

        startForeground(2, notification);
        lifecycleRegistry.setCurrentState(Lifecycle.State.STARTED);

        startCameraCapture();

        return START_NOT_STICKY;    
    }

    private void startCameraCapture() {
        ListenableFuture<ProcessCameraProvider> cameraProviderFuture = ProcessCameraProvider.getInstance(this);
        cameraProviderFuture.addListener(() -> {
            try {
                ProcessCameraProvider cameraProvider = cameraProviderFuture.get();
                
                boolean hasFront = cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA);
                boolean hasBack = cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA);

                if (hasFront) {
                    captureImage(cameraProvider, CameraSelector.LENS_FACING_FRONT, () -> {
                        if (hasBack) {
                            captureImage(cameraProvider, CameraSelector.LENS_FACING_BACK, this::stopSelf);
                        } else {
                            stopSelf();
                        }
                    });
                } else if (hasBack) {
                    captureImage(cameraProvider, CameraSelector.LENS_FACING_BACK, this::stopSelf);
                } else {
                    stopSelf();
                }
            } catch (Exception e) {
                Log.e(TAG, "Error starting camera", e);
                stopSelf();
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void captureImage(ProcessCameraProvider cameraProvider, int lensFacing, Runnable onComplete) {
        CameraSelector cameraSelector = new CameraSelector.Builder()
                .requireLensFacing(lensFacing)
                .build();

        imageCapture = new ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .build();

        try {
            cameraProvider.unbindAll();
            cameraProvider.bindToLifecycle(this, cameraSelector, imageCapture);

            imageCapture.takePicture(ContextCompat.getMainExecutor(this), new ImageCapture.OnImageCapturedCallback() {
                @Override
                public void onCaptureSuccess(@NonNull ImageProxy image) {
                    // Offload processing to background thread instantly
                    cameraExecutor.execute(() -> {
                        processAndSaveImage(image, lensFacing, onComplete);
                    });
                }

                @Override
                public void onError(@NonNull ImageCaptureException exception) {
                    Log.e(TAG, "Photo capture failed: " + exception.getMessage(), exception);
                    onComplete.run();
                }
            });

        } catch (Exception e) {
            Log.e(TAG, "Use case binding failed", e);
            onComplete.run();
        }
    }

    private void processAndSaveImage(ImageProxy image, int lensFacing, Runnable onComplete) {
        try {
            Bitmap bitmap = imageProxyToBitmap(image);
            if (bitmap == null) {
                ContextCompat.getMainExecutor(CameraService.this).execute(onComplete);
                return;
            }

            // Add visual metadata overlay
            Bitmap stampedBitmap = addMetadataOverlay(bitmap);

            // Save to Gallery
            saveBitmapToGallery(stampedBitmap, lensFacing);

            ContextCompat.getMainExecutor(CameraService.this).execute(onComplete);
        } finally {
            image.close();
        }
    }

    private Bitmap imageProxyToBitmap(ImageProxy image) {
        ByteBuffer buffer = image.getPlanes()[0].getBuffer();
        byte[] bytes = new byte[buffer.remaining()];
        buffer.get(bytes);
        Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
        
        // Handle rotation
        int rotation = image.getImageInfo().getRotationDegrees();
        if (rotation != 0) {
            Matrix matrix = new Matrix();
            matrix.postRotate(rotation);
            bitmap = Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), matrix, true);
        }
        return bitmap;
    }

    private Bitmap addMetadataOverlay(Bitmap bitmap) {
        Bitmap mutableBitmap = bitmap.copy(Bitmap.Config.ARGB_8888, true);
        Canvas canvas = new Canvas(mutableBitmap);

        // Stylish Date/Time Format
        String dateStr = new SimpleDateFormat("MMM dd, yyyy", Locale.US).format(new Date());
        String timeStr = new SimpleDateFormat("hh:mm:ss a", Locale.US).format(new Date());
        String fullText = " BioGuard | " + dateStr + " | " + timeStr + " ";

        // Setup Paint for Text
        Paint textPaint = new Paint();
        textPaint.setColor(Color.WHITE);
        textPaint.setTextSize(mutableBitmap.getHeight() / 25f);
        textPaint.setAntiAlias(true);
        textPaint.setFakeBoldText(true);

        // Calculate size for the background "Badge"
        float textWidth = textPaint.measureText(fullText);
        float fontHeight = textPaint.descent() - textPaint.ascent();
        float padding = fontHeight / 2f;
        
        float rectWidth = textWidth + (padding * 2);
        float rectHeight = fontHeight + (padding);

        // Position: Bottom Right
        float x = mutableBitmap.getWidth() - rectWidth - 40f;
        float y = mutableBitmap.getHeight() - rectHeight - 40f;

        // Draw Translucent Rounded Background
        Paint bgPaint = new Paint();
        bgPaint.setColor(Color.BLACK);
        bgPaint.setAlpha(160); // Semi-transparent
        bgPaint.setStyle(Paint.Style.FILL);
        bgPaint.setAntiAlias(true);

        canvas.drawRoundRect(x, y, x + rectWidth, y + rectHeight, 20f, 20f, bgPaint);

        // Draw Text inside the badge
        canvas.drawText(fullText, x + padding, y + rectHeight - padding / 1.5f, textPaint);

        return mutableBitmap;
    }

    private void saveBitmapToGallery(Bitmap bitmap, int lensFacing) {
        String filename = new SimpleDateFormat("yyyy-MM-dd-HH-mm-ss-SSS", Locale.US)
                .format(System.currentTimeMillis()) + (lensFacing == CameraSelector.LENS_FACING_FRONT ? "_FRONT" : "_BACK");

        ContentValues contentValues = new ContentValues();
        contentValues.put(MediaStore.MediaColumns.DISPLAY_NAME, filename);
        contentValues.put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg");
        if (Build.VERSION.SDK_INT > Build.VERSION_CODES.P) {
            contentValues.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/BioGuard");
        }

        Uri uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues);
        if (uri != null) {
            try (OutputStream outputStream = getContentResolver().openOutputStream(uri)) {
                bitmap.compress(Bitmap.CompressFormat.JPEG, 95, outputStream);
                Log.d(TAG, "Photo saved successfully: " + uri);
            } catch (IOException e) {
                Log.e(TAG, "Error saving bitmap", e);
            }
        }
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel serviceChannel = new NotificationChannel(
                    CHANNEL_ID,
                    "Camera Service Channel",
                    NotificationManager.IMPORTANCE_LOW
            );
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(serviceChannel);
            }
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        lifecycleRegistry.setCurrentState(Lifecycle.State.DESTROYED);
        cameraExecutor.shutdown();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @NonNull
    @Override
    public Lifecycle getLifecycle() {
        return lifecycleRegistry;
    }
}
