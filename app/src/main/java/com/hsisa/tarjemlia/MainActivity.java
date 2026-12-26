package com.hsisa.tarjemlia;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.nl.translate.TranslateLanguage;
import com.google.mlkit.nl.translate.Translation;
import com.google.mlkit.nl.translate.Translator;
import com.google.mlkit.nl.translate.TranslatorOptions;

public class MainActivity extends Activity {
    private TextView status;
    private int dp(int v){ return (int)(v*getResources().getDisplayMetrics().density); }
    private GradientDrawable bg(String c,int r){
        GradientDrawable g=new GradientDrawable();
        g.setColor(Color.parseColor(c)); g.setCornerRadius(dp(r)); return g;
    }
    private TextView txt(String s,int size,String color,boolean bold){
        TextView t=new TextView(this); t.setText(s); t.setTextSize(size);
        t.setTextColor(Color.parseColor(color));
        if(bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }
    private Button card(String title,String sub){
        Button b=new Button(this);
        b.setText(title+"\n"+sub); b.setAllCaps(false); b.setTextSize(16);
        b.setTextColor(Color.parseColor("#111827")); b.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        b.setPadding(dp(18),dp(14),dp(18),dp(14)); b.setBackground(bg("#FFFFFF",18));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.setMargins(0,0,0,dp(12)); b.setLayoutParams(p); return b;
    }

    @Override protected void onCreate(Bundle s){
        super.onCreate(s);
        if(Build.VERSION.SDK_INT>=33)
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},1);

        ScrollView scroll=new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor("#F3F6FB"));
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20),dp(24),dp(20),dp(24));
        scroll.addView(root);

        TextView title=txt("Hsisa Tarjama",26,"#0B2A5B",true);
        root.addView(title);
        TextView sub=txt("ترجم أي شاشة، لعبة ولا تطبيق",15,"#6B7280",false);
        sub.setPadding(0,dp(4),0,dp(18)); root.addView(sub);

        LinearLayout lang=new LinearLayout(this);
        lang.setGravity(Gravity.CENTER); lang.setPadding(dp(16),dp(16),dp(16),dp(16));
        lang.setBackground(bg("#FFFFFF",20));
        TextView en=txt("🇬🇧 English",18,"#111827",true);
        TextView swap=txt("   ⇄   ",22,"#1E88E5",true);
        TextView ar=txt("العربية 🇲🇦",18,"#111827",true);
        lang.addView(en); lang.addView(swap); lang.addView(ar);
        root.addView(lang);

        Button start=new Button(this);
        start.setText("🌐\nبدا الترجمة"); start.setAllCaps(false);
        start.setTextSize(20); start.setTextColor(Color.WHITE);
        start.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable circle=new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColors(new int[]{Color.parseColor("#42A5F5"),Color.parseColor("#1565C0")});
        start.setBackground(circle);
        LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(dp(190),dp(190));
        cp.gravity=Gravity.CENTER_HORIZONTAL; cp.setMargins(0,dp(28),0,dp(10));
        start.setLayoutParams(cp);
        start.setOnClickListener(v->startCapture());
        root.addView(start);

        status=txt("برك على الدائرة باش يبان الزر العائم فوق أي تطبيق",14,"#6B7280",false);
        status.setGravity(Gravity.CENTER); status.setPadding(0,0,0,dp(22));
        root.addView(status);

        TextView modes=txt("قبل ما تبدا",18,"#111827",true);
        modes.setPadding(0,0,0,dp(12)); root.addView(modes);

        Button download=card("⬇️  نزّل اللغة","English > العربية، مرة وحدة بالانترنت");
        download.setOnClickListener(v->downloadModel()); root.addView(download);

        Button overlay=card("🫧  إذن الزر العائم","سمح للتطبيق يبان فوق الشاشة");
        overlay.setOnClickListener(v->startActivity(new Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:"+getPackageName()))));
        root.addView(overlay);

        Button full=card("📱  Full-screen mode","ترجم الشاشة كاملة بضغطة وحدة");
        full.setOnClickListener(v->startCapture()); root.addView(full);

        TextView bottom=txt("🏠 Home        🌐 Translate        ⋯ More",15,"#1565C0",true);
        bottom.setGravity(Gravity.CENTER); bottom.setPadding(0,dp(18),0,0);
        root.addView(bottom);

        setContentView(scroll);
    }

    private void downloadModel(){
        status.setText("كيتنزّل... تسنى شوية");
        TranslatorOptions o=new TranslatorOptions.Builder()
            .setSourceLanguage(TranslateLanguage.ENGLISH)
            .setTargetLanguage(TranslateLanguage.ARABIC).build();
        Translator t=Translation.getClient(o);
        t.downloadModelIfNeeded(new DownloadConditions.Builder().build())
            .addOnSuccessListener(u->status.setText("✅ اللغة تنزلات، دابا تقدر تخدم بلا انترنت"))
            .addOnFailureListener(e->status.setText("❌ ما تنزلاتش، تأكد من الانترنت وعاود"));
    }

    private void startCapture(){
        if(!Settings.canDrawOverlays(this)){
            Toast.makeText(this,"عطي الإذن ديال الزر العائم أولا",Toast.LENGTH_LONG).show();
            return;
        }
        MediaProjectionManager m=(MediaProjectionManager)getSystemService(MEDIA_PROJECTION_SERVICE);
        startActivityForResult(m.createScreenCaptureIntent(),100);
    }

    @Override protected void onActivityResult(int req,int res,Intent data){
        super.onActivityResult(req,res,data);
        if(req==100 && res==RESULT_OK && data!=null){
            Intent service=new Intent(this,ScreenService.class);
            service.putExtra("resultCode",res); service.putExtra("data",data);
            if(Build.VERSION.SDK_INT>=26) startForegroundService(service);
            else startService(service);
            Toast.makeText(this,"الزر العائم بان، خرج لأي تطبيق وبرك عليه",Toast.LENGTH_LONG).show();
            moveTaskToBack(true);
        }
    }
}
