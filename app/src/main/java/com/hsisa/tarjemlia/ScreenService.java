package com.hsisa.tarjemlia;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.mlkit.nl.translate.TranslateLanguage;
import com.google.mlkit.nl.translate.Translation;
import com.google.mlkit.nl.translate.Translator;
import com.google.mlkit.nl.translate.TranslatorOptions;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.nio.ByteBuffer;

public class ScreenService extends Service {

    private WindowManager windowManager;
    private TextView floatButton;
    private LinearLayout panel;
    private MediaProjection projection;
    private VirtualDisplay virtualDisplay;
    private ImageReader imageReader;
    private int width;
    private int height;
    private int density;
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        createNotification();

        int resultCode = intent.getIntExtra("resultCode", 0);
        Intent data = intent.getParcelableExtra("data");

        DisplayMetrics metrics = new DisplayMetrics();
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        windowManager.getDefaultDisplay().getRealMetrics(metrics);
        width = metrics.widthPixels;
        height = metrics.heightPixels;
        density = metrics.densityDpi;

        imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2);

        MediaProjectionManager manager =
                (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
        projection = manager.getMediaProjection(resultCode, data);
        projection.registerCallback(new MediaProjection.Callback() {
            @Override
            public void onStop() {
                stopSelf();
            }
        }, handler);

        virtualDisplay = projection.createVirtualDisplay(
                "TarjemLia", width, height, density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader.getSurface(), null, handler);

        showFloatButton();
        return START_NOT_STICKY;
    }

    private void createNotification() {
        NotificationManager manager =
                (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(new NotificationChannel(
                    "tarjem", "TarjemLia", NotificationManager.IMPORTANCE_LOW));
        }
        Notification notification = new Notification.Builder(this, "tarjem")
                .setContentTitle("TarjemLia خدام")
                .setContentText("برك على الزر العائم باش تترجم الشاشة")
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .build();
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        } else {
            startForeground(1, notification);
        }
    }

    private WindowManager.LayoutParams overlayParams(int w, int h) {
        int type = Build.VERSION.SDK_INT >= 26
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
        return new WindowManager.LayoutParams(w, h, type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
    }

    private void showFloatButton() {
        floatButton = new TextView(this);
        floatButton.setText("ترجم");
        floatButton.setTextColor(Color.WHITE);
        floatButton.setTextSize(16);
        floatButton.setGravity(Gravity.CENTER);
        floatButton.setBackgroundColor(Color.parseColor("#1565C0"));
        floatButton.setPadding(30, 20, 30, 20);

        WindowManager.LayoutParams params = overlayParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT);
        params.gravity = Gravity.TOP | Gravity.END;
        params.x = 20;
        params.y = 300;

        floatButton.setOnClickListener(v -> capture());
        floatButton.setOnLongClickListener(v -> {
            stopSelf();
            return true;
        });

        windowManager.addView(floatButton, params);
    }

    private void capture() {
        floatButton.setVisibility(View.GONE);
        if (panel != null) panel.setVisibility(View.GONE);
        handler.postDelayed(() -> {
            Bitmap bitmap = grabBitmap();
            floatButton.setVisibility(View.VISIBLE);
            if (bitmap == null) {
                showPanel("ما قدرتش نصوّر الشاشة، عاود برك");
                return;
            }
            recognize(bitmap);
        }, 400);
    }

    private Bitmap grabBitmap() {
        Image image = imageReader.acquireLatestImage();
        if (image == null) return null;
        try {
            Image.Plane plane = image.getPlanes()[0];
            ByteBuffer buffer = plane.getBuffer();
            int pixelStride = plane.getPixelStride();
            int rowStride = plane.getRowStride();
            int rowPadding = rowStride - pixelStride * width;
            Bitmap bitmap = Bitmap.createBitmap(
                    width + rowPadding / pixelStride, height, Bitmap.Config.ARGB_8888);
            bitmap.copyPixelsFromBuffer(buffer);
            return Bitmap.createBitmap(bitmap, 0, 0, width, height);
        } catch (Exception e) {
            return null;
        } finally {
            image.close();
        }
    }

    private void recognize(Bitmap bitmap) {
        showPanel("كنقرا الشاشة...");
        TextRecognizer recognizer =
                TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        recognizer.process(InputImage.fromBitmap(bitmap, 0))
                .addOnSuccessListener(text -> {
                    String english = text.getText().trim();
                    if (english.isEmpty()) {
                        showPanel("ما لقيت حتى نص انجليزي في الشاشة");
                    } else {
                        translate(english);
                    }
                })
                .addOnFailureListener(e -> showPanel("وقع مشكل في قراية الشاشة"));
    }

    private void translate(String english) {
        TranslatorOptions options = new TranslatorOptions.Builder()
                .setSourceLanguage(TranslateLanguage.ENGLISH)
                .setTargetLanguage(TranslateLanguage.ARABIC)
                .build();
        Translator translator = Translation.getClient(options);
        translator.translate(english)
                .addOnSuccessListener(arabic -> showPanel(arabic + "\n\n---\n" + english))
                .addOnFailureListener(e ->
                        showPanel("الترجمة ما خداماش، تأكد بلي نزّلتي اللغة من التطبيق أولا"));
    }

    private void showPanel(String message) {
        if (panel != null) {
            try { windowManager.removeView(panel); } catch (Exception ignored) {}
        }
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(Color.WHITE);
        panel.setPadding(40, 30, 40, 30);

        TextView text = new TextView(this);
        text.setText(message);
        text.setTextSize(18);
        text.setTextColor(Color.BLACK);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(text);
        panel.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, height / 2));

        Button close = new Button(this);
        close.setText("سد");
        close.setOnClickListener(v -> panel.setVisibility(View.GONE));
        panel.addView(close);

        WindowManager.LayoutParams params = overlayParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT);
        params.gravity = Gravity.BOTTOM;
        windowManager.addView(panel, params);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        try { if (floatButton != null) windowManager.removeView(floatButton); }
        catch (Exception ignored) {}
        try { if (panel != null) windowManager.removeView(panel); }
        catch (Exception ignored) {}
        if (virtualDisplay != null) virtualDisplay.release();
        if (projection != null) projection.stop();
    }
}
