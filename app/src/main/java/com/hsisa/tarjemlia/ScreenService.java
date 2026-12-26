package com.hsisa.tarjemlia;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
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
import android.speech.tts.TextToSpeech;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.google.mlkit.nl.translate.TranslateLanguage;
import com.google.mlkit.nl.translate.Translation;
import com.google.mlkit.nl.translate.Translator;
import com.google.mlkit.nl.translate.TranslatorOptions;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class ScreenService extends Service {
    private WindowManager wm;
    private TextView floatBtn, voiceBtn;
    private FrameLayout overlay;
    private WindowManager.LayoutParams floatParams, voiceParams;
    private MediaProjection projection;
    private VirtualDisplay display;
    private ImageReader reader;
    private Translator translator;
    private TextToSpeech tts;
    private final TextRecognizer recognizer =
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
    private int width, height, density, statusBar;
    private boolean translating = false;
    private boolean voiceMode = false;
    private boolean voiceShown = false;
    private boolean reading = false;
    private String lastSpoken = "";
    private final Handler handler = new Handler(Looper.getMainLooper());

    public IBinder onBind(Intent i) { return null; }
    private int dp(int v) { return (int)(v * getResources().getDisplayMetrics().density); }

    public int onStartCommand(Intent intent, int flags, int id) {
        createNotification();
        int code = intent.getIntExtra("resultCode", 0);
        Intent data = intent.getParcelableExtra("data");
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        readSize();
        int resId = getResources().getIdentifier("status_bar_height", "dimen", "android");
        statusBar = resId > 0 ? getResources().getDimensionPixelSize(resId) : dp(24);
        MediaProjectionManager mgr = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
        projection = mgr.getMediaProjection(code, data);
        projection.registerCallback(new MediaProjection.Callback() {
            public void onStop() { stopSelf(); }
        }, handler);
        startDisplay();
        TranslatorOptions o = new TranslatorOptions.Builder()
            .setSourceLanguage(TranslateLanguage.ENGLISH)
            .setTargetLanguage(TranslateLanguage.ARABIC).build();
        translator = Translation.getClient(o);
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                android.speech.tts.Voice best = null;
                for (android.speech.tts.Voice v : tts.getVoices()) {
                    if (v.getLocale().getLanguage().equals("ar")
                            && !v.isNetworkConnectionRequired()) {
                        if (best == null || v.getQuality() > best.getQuality()) best = v;
                    }
                }
                if (best != null) tts.setVoice(best);
                else {
                    int r = tts.setLanguage(new Locale("ar"));
                    if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED)
                        Toast.makeText(this, "خاصك تنزّل الصوت العربي من إعدادات التيليفون", Toast.LENGTH_LONG).show();
                }
                tts.setSpeechRate(0.95f);
            }
        }, "com.google.android.tts");
        showFloat();
        showVoiceBtn();
        return START_NOT_STICKY;
    }

    private void readSize() {
        DisplayMetrics m = new DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(m);
        width = m.widthPixels; height = m.heightPixels; density = m.densityDpi;
    }

    private void startDisplay() {
        reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 3);
        display = projection.createVirtualDisplay("Hsisa", width, height, density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.getSurface(), null, handler);
    }

    // ملي تدور الشاشة (الدخول للعبة بالعرض) كنعاودو التصوير بالمقاس الجديد
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        handler.postDelayed(this::resizeDisplay, 300);
    }

    // Android 14+ : ما يمكنش نعاودو createVirtualDisplay، كنبدلو غير المقاس
    private void resizeDisplay() {
        int oldW = width, oldH = height;
        readSize();
        if (display == null || (width == oldW && height == oldH)) return;
        hideOverlay();
        ImageReader old = reader;
        reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 3);
        display.resize(width, height, density);
        display.setSurface(reader.getSurface());
        if (old != null) old.close();
    }

    private void createNotification() {
        NotificationManager n = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26)
            n.createNotificationChannel(new NotificationChannel("tarjem", "Hsisa Tarjama", NotificationManager.IMPORTANCE_LOW));
        Notification notif = new Notification.Builder(this, "tarjem")
            .setContentTitle("Hsisa Tarjama خدام")
            .setContentText("🌐 للترجمة، بقى ضاغط عليه باش يبان 🔊")
            .setSmallIcon(android.R.drawable.ic_dialog_info).build();
        if (Build.VERSION.SDK_INT >= 29)
            startForeground(1, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        else startForeground(1, notif);
    }

    private WindowManager.LayoutParams params(int w, int h, boolean touchable) {
        int type = Build.VERSION.SDK_INT >= 26 ?
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY :
            WindowManager.LayoutParams.TYPE_PHONE;
        int f = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        if (!touchable) f |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        return new WindowManager.LayoutParams(w, h, type, f, PixelFormat.TRANSLUCENT);
    }

    private GradientDrawable circle(String c1, String c2) {
        GradientDrawable c = new GradientDrawable();
        c.setShape(GradientDrawable.OVAL);
        c.setColors(new int[]{Color.parseColor(c1), Color.parseColor(c2)});
        c.setStroke(dp(3), Color.WHITE);
        return c;
    }

    private void toggleVoiceBtn() {
        voiceShown = !voiceShown;
        if (voiceShown) {
            voiceParams.x = floatParams.x;
            voiceParams.y = floatParams.y + dp(68);
            voiceBtn.setVisibility(View.VISIBLE);
            wm.updateViewLayout(voiceBtn, voiceParams);
            Toast.makeText(this, "بان زر الصوت 🔊 برك عليه باش يهضر", Toast.LENGTH_SHORT).show();
        } else {
            voiceBtn.setVisibility(View.GONE);
            voiceMode = false;
            voiceBtn.setBackground(circle("#78909C", "#37474F"));
            if (tts != null) tts.stop();
            Toast.makeText(this, "تخبى زر الصوت، الترجمة بوحدها", Toast.LENGTH_SHORT).show();
        }
    }

    private void showFloat() {
        floatBtn = new TextView(this);
        floatBtn.setText("🌐"); floatBtn.setTextSize(28);
        floatBtn.setGravity(Gravity.CENTER);
        floatBtn.setBackground(circle("#FFB300", "#F4511E"));
        floatParams = params(dp(60), dp(60), true);
        floatParams.gravity = Gravity.TOP | Gravity.START;
        floatParams.x = dp(10); floatParams.y = dp(220);
        floatBtn.setOnTouchListener(new View.OnTouchListener() {
            int sx, sy; float tx, ty; long down;
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    sx = floatParams.x; sy = floatParams.y;
                    tx = e.getRawX(); ty = e.getRawY();
                    down = System.currentTimeMillis(); return true;
                }
                if (e.getAction() == MotionEvent.ACTION_MOVE) {
                    floatParams.x = sx + (int)(e.getRawX() - tx);
                    floatParams.y = sy + (int)(e.getRawY() - ty);
                    wm.updateViewLayout(floatBtn, floatParams);
                    if (voiceShown) {
                        voiceParams.x = floatParams.x;
                        voiceParams.y = floatParams.y + dp(68);
                        wm.updateViewLayout(voiceBtn, voiceParams);
                    }
                    return true;
                }
                if (e.getAction() == MotionEvent.ACTION_UP) {
                    long t = System.currentTimeMillis() - down;
                    float dx = Math.abs(e.getRawX() - tx), dy = Math.abs(e.getRawY() - ty);
                    if (dx < 12 && dy < 12) {
                        if (t > 600) toggleVoiceBtn();
                        else if (overlay != null) hideOverlay();
                        else if (!translating) capture();
                    }
                    return true;
                }
                return false;
            }
        });
        wm.addView(floatBtn, floatParams);
    }

    private void showVoiceBtn() {
        voiceBtn = new TextView(this);
        voiceBtn.setText("🔊"); voiceBtn.setTextSize(24);
        voiceBtn.setGravity(Gravity.CENTER);
        voiceBtn.setBackground(circle("#78909C", "#37474F"));
        voiceBtn.setVisibility(View.GONE);
        voiceParams = params(dp(60), dp(60), true);
        voiceParams.gravity = Gravity.TOP | Gravity.START;
        voiceParams.x = dp(10); voiceParams.y = dp(288);
        voiceBtn.setOnClickListener(v -> {
            voiceMode = !voiceMode;
            if (voiceMode) {
                voiceBtn.setBackground(circle("#66BB6A", "#2E7D32"));
                lastSpoken = "";
                Toast.makeText(this, "القراية بالعربية بدات 🔊", Toast.LENGTH_SHORT).show();
                handler.postDelayed(this::readLoop, 500);
            } else {
                voiceBtn.setBackground(circle("#78909C", "#37474F"));
                if (tts != null) tts.stop();
                Toast.makeText(this, "القراية وقفات، الترجمة بوحدها خدامة", Toast.LENGTH_SHORT).show();
            }
        });
        voiceBtn.setOnLongClickListener(v -> { stopSelf(); return true; });
        wm.addView(voiceBtn, voiceParams);
    }

    private boolean isEnglish(String s) {
        int latin = 0, other = 0;
        for (char c : s.toCharArray()) {
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z')) latin++;
            else if (Character.isLetterOrDigit(c)) other++;
        }
        if (latin < 2) return false;
        return latin >= (latin + other) * 0.5f;
    }

    private String cleanEnglish(Text.TextBlock block) {
        StringBuilder sb = new StringBuilder();
        for (Text.Line line : block.getLines()) {
            String s = line.getText().trim();
            if (isEnglish(s)) sb.append(s).append(" ");
        }
        return sb.toString().trim();
    }

    private void readLoop() {
        if (!voiceMode) return;
        if (!reading) {
            Bitmap b = grab();
            if (b != null) {
                reading = true;
                int top = b.getHeight() / 2;
                Bitmap crop = Bitmap.createBitmap(b, 0, top, b.getWidth(), b.getHeight() - top);
                recognizer.process(InputImage.fromBitmap(crop, 0))
                 .addOnSuccessListener(t -> {
                     reading = false;
                     StringBuilder sb = new StringBuilder();
                     for (Text.TextBlock block : t.getTextBlocks()) {
                         String s = cleanEnglish(block);
                         if (!s.isEmpty()) sb.append(s).append(" ");
                     }
                     String en = sb.toString().trim().replaceAll("\\s+", " ");
                     if (en.length() >= 4 && !en.equalsIgnoreCase(lastSpoken)
                             && !lastSpoken.toLowerCase().contains(en.toLowerCase())) {
                         lastSpoken = en;
                         translator.translate(en)
                           .addOnSuccessListener(ar -> {
                               if (voiceMode && tts != null)
                                   tts.speak(ar, TextToSpeech.QUEUE_ADD, null, "tarjama");
                           });
                     }
                 })
                 .addOnFailureListener(e -> reading = false);
            }
        }
        handler.postDelayed(this::readLoop, 1500);
    }

    private void bringFloatFront() {
        try { wm.removeView(floatBtn); } catch (Exception ignored) {}
        wm.addView(floatBtn, floatParams);
        try { wm.removeView(voiceBtn); } catch (Exception ignored) {}
        wm.addView(voiceBtn, voiceParams);
    }

    private void hideOverlay() {
        if (overlay != null) {
            try { wm.removeView(overlay); } catch (Exception ignored) {}
            overlay = null;
        }
    }

    private void capture() {
        translating = true;
        floatBtn.setVisibility(View.GONE);
        voiceBtn.setVisibility(View.GONE);
        handler.postDelayed(() -> tryGrab(0), 400);
    }

    // فالألعاب التصويرة تقدر ما تجيش من أول مرة، كنعاودو حتى 6 مرات
    private void tryGrab(int attempt) {
        Bitmap b = grab();
        if (b != null && b.getWidth() == width && b.getHeight() == height) {
            floatBtn.setVisibility(View.VISIBLE);
            if (voiceShown) voiceBtn.setVisibility(View.VISIBLE);
            recognize(b);
        } else if (attempt < 6) {
            handler.postDelayed(() -> tryGrab(attempt + 1), 250);
        } else {
            floatBtn.setVisibility(View.VISIBLE);
            if (voiceShown) voiceBtn.setVisibility(View.VISIBLE);
            translating = false;
            Toast.makeText(this, "ما قدرتش نصوّر الشاشة، عاود برك", Toast.LENGTH_SHORT).show();
        }
    }

    private Bitmap grab() {
        if (reader == null) return null;
        Image img = reader.acquireLatestImage();
        if (img == null) return null;
        try {
            int w = img.getWidth(), h = img.getHeight();
            Image.Plane pl = img.getPlanes()[0];
            ByteBuffer buf = pl.getBuffer();
            int ps = pl.getPixelStride(), rs = pl.getRowStride();
            int pad = rs - ps * w;
            Bitmap b = Bitmap.createBitmap(w + pad / ps, h, Bitmap.Config.ARGB_8888);
            b.copyPixelsFromBuffer(buf);
            return Bitmap.createBitmap(b, 0, 0, w, h);
        } catch (Exception e) { return null; }
        finally { img.close(); }
    }

    private void recognize(Bitmap b) {
        recognizer.process(InputImage.fromBitmap(b, 0))
         .addOnSuccessListener(t -> {
             List<Text.TextBlock> blocks = new ArrayList<>();
             for (Text.TextBlock block : t.getTextBlocks()) {
                 Rect box = block.getBoundingBox();
                 if (box != null && box.height() > dp(7)
                         && !cleanEnglish(block).isEmpty())
                     blocks.add(block);
             }
             if (blocks.isEmpty()) {
                 translating = false;
                 Toast.makeText(this, "ما لقيت حتى نص انجليزي", Toast.LENGTH_SHORT).show();
             } else showTranslations(blocks);
         })
         .addOnFailureListener(e -> {
             translating = false;
             Toast.makeText(this, "وقع مشكل في قراية الشاشة", Toast.LENGTH_SHORT).show();
         });
    }

    private void showTranslations(List<Text.TextBlock> blocks) {
        hideOverlay();
        final FrameLayout layer = new FrameLayout(this);
        overlay = layer;

        WindowManager.LayoutParams p = params(-1, -1, true);
        p.flags |= WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                 | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS;
        if (Build.VERSION.SDK_INT >= 28)
            p.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        p.gravity = Gravity.TOP | Gravity.START;
        layer.setOnClickListener(v -> hideOverlay());
        wm.addView(layer, p);
        bringFloatFront();

        layer.post(() -> {
            final int[] origin = new int[2];
            layer.getLocationOnScreen(origin);
            final int[] done = {0};
            for (Text.TextBlock block : blocks) {
                Rect box = block.getBoundingBox();
                translator.translate(cleanEnglish(block))
                  .addOnSuccessListener(ar -> {
                      if (overlay == layer && ar != null && !ar.trim().isEmpty())
                          addLabel(ar.trim(), box, origin);
                      if (++done[0] == blocks.size()) translating = false;
                  })
                  .addOnFailureListener(e -> {
                      if (++done[0] == blocks.size()) {
                          translating = false;
                          Toast.makeText(this, "الترجمة ما خداماش، نزّل اللغة من التطبيق أولا", Toast.LENGTH_LONG).show();
                      }
                  });
            }
        });
    }

    private void addLabel(String ar, Rect box, int[] origin) {
        int w = Math.min(box.width() + dp(8), width);
        int h = box.height() + dp(6);

        TextView tv = new TextView(this);
        tv.setText(ar);
        tv.setTextColor(Color.BLACK);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        tv.setIncludeFontPadding(false);
        tv.setPadding(dp(3), 0, dp(3), 0);

        float size = 20f;
        tv.setTextSize(size);
        int wSpec = View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY);
        int hSpec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
        tv.measure(wSpec, hSpec);
        while (size > 8f && tv.getMeasuredHeight() > h) {
            size -= 0.5f;
            tv.setTextSize(size);
            tv.measure(wSpec, hSpec);
        }

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(4));
        tv.setBackground(bg);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w, h);
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        lp.leftMargin = Math.max(0, Math.min(box.left - dp(4), width - w)) - origin[0];
        lp.topMargin = box.top - dp(3) - origin[1];
        overlay.addView(tv, lp);
    }

    public void onDestroy() {
        super.onDestroy();
        voiceMode = false;
        hideOverlay();
        try { if (floatBtn != null) wm.removeView(floatBtn); } catch (Exception ignored) {}
        try { if (voiceBtn != null) wm.removeView(voiceBtn); } catch (Exception ignored) {}
        if (tts != null) { tts.stop(); tts.shutdown(); }
        if (display != null) display.release();
        if (reader != null) reader.close();
        if (projection != null) projection.stop();
        recognizer.close();
        if (translator != null) translator.close();
    }
}
