package com.hsisa.tarjemlia;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.PixelFormat;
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
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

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
    private WindowManager wm;
    private TextView floatBtn;
    private LinearLayout panel;
    private MediaProjection projection;
    private VirtualDisplay display;
    private ImageReader reader;
    private int width,height,density;
    private String lastArabic="";
    private final Handler handler=new Handler(Looper.getMainLooper());

    public IBinder onBind(Intent i){return null;}
    private int dp(int v){return (int)(v*getResources().getDisplayMetrics().density);}
    private GradientDrawable bg(String c,int r){
        GradientDrawable g=new GradientDrawable();
        g.setColor(Color.parseColor(c));g.setCornerRadius(dp(r));return g;
    }

    public int onStartCommand(Intent intent,int flags,int id){
        createNotification();
        int code=intent.getIntExtra("resultCode",0);
        Intent data=intent.getParcelableExtra("data");
        DisplayMetrics m=new DisplayMetrics();
        wm=(WindowManager)getSystemService(WINDOW_SERVICE);
        wm.getDefaultDisplay().getRealMetrics(m);
        width=m.widthPixels;height=m.heightPixels;density=m.densityDpi;
        reader=ImageReader.newInstance(width,height,PixelFormat.RGBA_8888,2);
        MediaProjectionManager mgr=(MediaProjectionManager)getSystemService(MEDIA_PROJECTION_SERVICE);
        projection=mgr.getMediaProjection(code,data);
        projection.registerCallback(new MediaProjection.Callback(){
            public void onStop(){stopSelf();}
        },handler);
        display=projection.createVirtualDisplay("Hsisa",width,height,density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader.getSurface(),null,handler);
        showFloat();
        return START_NOT_STICKY;
    }

    private void createNotification(){
        NotificationManager n=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
        if(Build.VERSION.SDK_INT>=26)
            n.createNotificationChannel(new NotificationChannel("tarjem","Hsisa Tarjama",NotificationManager.IMPORTANCE_LOW));
        Notification notif=new Notification.Builder(this,"tarjem")
            .setContentTitle("Hsisa Tarjama خدام")
            .setContentText("برك على 🌐 باش تترجم الشاشة")
            .setSmallIcon(android.R.drawable.ic_dialog_info).build();
        if(Build.VERSION.SDK_INT>=29)
            startForeground(1,notif,ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        else startForeground(1,notif);
    }

    private WindowManager.LayoutParams params(int w,int h){
        int type=Build.VERSION.SDK_INT>=26?
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY:
            WindowManager.LayoutParams.TYPE_PHONE;
        return new WindowManager.LayoutParams(w,h,type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT);
    }

    private void showFloat(){
        floatBtn=new TextView(this);
        floatBtn.setText("🌐");floatBtn.setTextSize(28);
        floatBtn.setGravity(Gravity.CENTER);
        GradientDrawable c=new GradientDrawable();
        c.setShape(GradientDrawable.OVAL);
        c.setColors(new int[]{Color.parseColor("#42A5F5"),Color.parseColor("#1565C0")});
        c.setStroke(dp(3),Color.WHITE);
        floatBtn.setBackground(c);
        WindowManager.LayoutParams p=params(dp(64),dp(64));
        p.gravity=Gravity.TOP|Gravity.START;p.x=dp(12);p.y=dp(220);
        floatBtn.setOnTouchListener(new View.OnTouchListener(){
            int sx,sy;float tx,ty;long down;
            public boolean onTouch(View v,MotionEvent e){
                if(e.getAction()==MotionEvent.ACTION_DOWN){
                    sx=p.x;sy=p.y;tx=e.getRawX();ty=e.getRawY();
                    down=System.currentTimeMillis();return true;
                }
                if(e.getAction()==MotionEvent.ACTION_MOVE){
                    p.x=sx+(int)(e.getRawX()-tx);
                    p.y=sy+(int)(e.getRawY()-ty);
                    wm.updateViewLayout(floatBtn,p);return true;
                }
                if(e.getAction()==MotionEvent.ACTION_UP){
                    long t=System.currentTimeMillis()-down;
                    float dx=Math.abs(e.getRawX()-tx),dy=Math.abs(e.getRawY()-ty);
                    if(dx<12&&dy<12){
                        if(t>600) stopSelf(); else capture();
                    }
                    return true;
                }
                return false;
            }
        });
        wm.addView(floatBtn,p);
    }

    private void capture(){
        floatBtn.setVisibility(View.GONE);
        if(panel!=null)panel.setVisibility(View.GONE);
        handler.postDelayed(()->{
            Bitmap b=grab();
            floatBtn.setVisibility(View.VISIBLE);
            if(b==null)showPanel("ما قدرتش نصوّر الشاشة، عاود برك","");
            else recognize(b);
        },400);
    }

    private Bitmap grab(){
        Image img=reader.acquireLatestImage();
        if(img==null)return null;
        try{
            Image.Plane pl=img.getPlanes()[0];
            ByteBuffer buf=pl.getBuffer();
            int ps=pl.getPixelStride(),rs=pl.getRowStride();
            int pad=rs-ps*width;
            Bitmap b=Bitmap.createBitmap(width+pad/ps,height,Bitmap.Config.ARGB_8888);
            b.copyPixelsFromBuffer(buf);
            return Bitmap.createBitmap(b,0,0,width,height);
        }catch(Exception e){return null;}
        finally{img.close();}
    }

    private void recognize(Bitmap b){
        showPanel("كنقرا الشاشة...","");
        TextRecognizer r=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        r.process(InputImage.fromBitmap(b,0))
         .addOnSuccessListener(t->{
             String en=t.getText().trim();
             if(en.isEmpty())showPanel("ما لقيت حتى نص انجليزي في الشاشة","");
             else translate(en);
         })
         .addOnFailureListener(e->showPanel("وقع مشكل في قراية الشاشة",""));
    }

    private void translate(String en){
        TranslatorOptions o=new TranslatorOptions.Builder()
            .setSourceLanguage(TranslateLanguage.ENGLISH)
            .setTargetLanguage(TranslateLanguage.ARABIC).build();
        Translator tr=Translation.getClient(o);
        tr.translate(en)
          .addOnSuccessListener(ar->{lastArabic=ar;showPanel(ar,en);})
          .addOnFailureListener(e->showPanel("الترجمة ما خداماش، نزّل اللغة من التطبيق أولا",""));
    }

    private void showPanel(String main,String original){
        if(panel!=null)try{wm.removeView(panel);}catch(Exception ignored){}
        panel=new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(bg("#FFFFFF",24));
        panel.setPadding(dp(20),dp(16),dp(20),dp(16));

        TextView head=new TextView(this);
        head.setText("🌐 Hsisa Tarjama   🇬🇧 ⇄ العربية");
        head.setTextSize(16);head.setTypeface(Typeface.DEFAULT_BOLD);
        head.setTextColor(Color.parseColor("#0B2A5B"));
        panel.addView(head);

        TextView text=new TextView(this);
        text.setText("\n"+main+(original.isEmpty()?"":"\n\n---\n"+original));
        text.setTextSize(18);text.setTextColor(Color.parseColor("#111827"));
        ScrollView sc=new ScrollView(this);sc.addView(text);
        panel.addView(sc,new LinearLayout.LayoutParams(-1,height/2));

        LinearLayout row=new LinearLayout(this);
        Button copy=new Button(this);
        copy.setText("📋 نسخ");copy.setAllCaps(false);
        copy.setTextColor(Color.WHITE);copy.setBackground(bg("#1565C0",14));
        copy.setOnClickListener(v->{
            ClipboardManager cm=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("tarjama",lastArabic));
            Toast.makeText(this,"تنسخات ✅",Toast.LENGTH_SHORT).show();
        });
        Button close=new Button(this);
        close.setText("سد ✕");close.setAllCaps(false);
        close.setBackground(bg("#EEF2F7",14));
        close.setOnClickListener(v->panel.setVisibility(View.GONE));
        row.addView(copy,new LinearLayout.LayoutParams(0,-2,1));
        row.addView(close,new LinearLayout.LayoutParams(0,-2,1));
        panel.addView(row);

        WindowManager.LayoutParams p=params(-1,-2);
        p.gravity=Gravity.BOTTOM;p.x=dp(10);p.y=dp(10);
        wm.addView(panel,p);
    }

    public void onDestroy(){
        super.onDestroy();
        try{if(floatBtn!=null)wm.removeView(floatBtn);}catch(Exception ignored){}
        try{if(panel!=null)wm.removeView(panel);}catch(Exception ignored){}
        if(display!=null)display.release();
        if(projection!=null)projection.stop();
    }
}
