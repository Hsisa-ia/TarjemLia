package com.hsisa.tarjemlia;

import android.app.Activity;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.nl.translate.TranslateLanguage;
import com.google.mlkit.nl.translate.Translation;
import com.google.mlkit.nl.translate.Translator;
import com.google.mlkit.nl.translate.TranslatorOptions;

public class MainActivity extends Activity {

    private TextView status;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        }

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(60, 80, 60, 60);

        TextView title = new TextView(this);
        title.setText("TarjemLia");
        title.setTextSize(32);
        layout.addView(title);

        status = new TextView(this);
        status.setText("\n1. نزّل اللغة (مرة وحدة، بالانترنت)\n2. عطي الإذن باش يبان الزر فوق الشاشة\n3. بدا، ومن بعد برك على الزر العائم في أي لعبة ولا تطبيق باش يترجم ليك الشاشة\n");
        status.setTextSize(17);
        layout.addView(status);

        Button download = new Button(this);
        download.setText("1 - نزّل اللغة الانجليزية > العربية");
        download.setOnClickListener(v -> downloadModel());
        layout.addView(download);

        Button overlay = new Button(this);
        overlay.setText("2 - إذن الزر العائم");
        overlay.setOnClickListener(v -> {
            Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
            startActivity(i);
        });
        layout.addView(overlay);

        Button start = new Button(this);
        start.setText("3 - بدا الترجمة");
        start.setOnClickListener(v -> startCapture());
        layout.addView(start);

        setContentView(layout);
    }

    private void downloadModel() {
        status.setText("كيتنزّل... تسنى شوية");
        TranslatorOptions options = new TranslatorOptions.Builder()
                .setSourceLanguage(TranslateLanguage.ENGLISH)
                .setTargetLanguage(TranslateLanguage.ARABIC)
                .build();
        Translator translator = Translation.getClient(options);
        translator.downloadModelIfNeeded(new DownloadConditions.Builder().build())
                .addOnSuccessListener(unused -> status.setText("✅ اللغة تنزلات، دابا تقدر تخدم بلا انترنت"))
                .addOnFailureListener(e -> status.setText("❌ ما تنزلاتش، تأكد من الانترنت وعاود"));
    }

    private void startCapture() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "عطي الإذن ديال الزر العائم أولا", Toast.LENGTH_LONG).show();
            return;
        }
        MediaProjectionManager manager =
                (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
        startActivityForResult(manager.createScreenCaptureIntent(), 100);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 100 && resultCode == RESULT_OK && data != null) {
            Intent service = new Intent(this, ScreenService.class);
            service.putExtra("resultCode", resultCode);
            service.putExtra("data", data);
            if (Build.VERSION.SDK_INT >= 26) {
                startForegroundService(service);
            } else {
                startService(service);
            }
            Toast.makeText(this, "الزر العائم بان، خرج لأي تطبيق وبرك عليه", Toast.LENGTH_LONG).show();
            moveTaskToBack(true);
        }
    }
}
