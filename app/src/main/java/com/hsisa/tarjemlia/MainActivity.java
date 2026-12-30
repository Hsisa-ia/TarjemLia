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

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

public class MainActivity extends Activity {
    private TextView status;
    private Button modeGames, modeManhwa, modeBrowse;
    private String mode = "games";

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
    private Button modeBtn(String s){
        Button b=new Button(this);
        b.setText(s); b.setAllCaps(false); b.setTextSize(15);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1f);
        p.setMargins(dp(4),0,dp(4),0); b.setLayoutParams(p); return b;
    }
    private void refreshModes(){
        modeGames.setBackground(bg(mode.equals("games")?"#1565C0":"#FFFFFF",16));
        modeGames.setTextColor(Color.parseColor(mode.equals("games")?"#FFFFFF":"#111827"));
        modeManhwa.setBackground(bg(mode.equals("manhwa")?"#1565C0":"#FFFFFF",16));
        modeManhwa.setTextColor(Color.parseColor(mode.equals("manhwa")?"#FFFFFF":"#111827"));
        modeBrowse.setBackground(bg(mode.equals("browse")?"#1565C0":"#FFFFFF",16));
        modeBrowse.setTextColor(Color.parseColor(mode.equals("browse")?"#FFFFFF":"#111827"));
        getSharedPreferences("app",MODE_PRIVATE).edit().putString("mode",mode).apply();
    }

    @Override protected void onCreate(Bundle s){
        super.onCreate(s);
        if(Build.VERSION.SDK_INT>=33)
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},1);
        mode=getSharedPreferences("app",MODE_PRIVATE).getString("mode","games");

        ScrollView scroll=new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor("#F3F6FB"));
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20),dp(24),dp(20),dp(24));
        scroll.addView(root);

        root.addView(txt("Hsisa Tarjama",26,"#0B2A5B",true));
        TextView sub=txt("ترجم أي شاشة، لعبة ولا تطبيق",15,"#6B7280",false);
        sub.setPadding(0,dp(4),0,dp(18)); root.addView(sub);

        LinearLayout lang=new LinearLayout(this);
        lang.setGravity(Gravity.CENTER); lang.setPadding(dp(16),dp(16),dp(16),dp(16));
        lang.setBackground(bg("#FFFFFF",20));
        lang.addView(txt("🇬🇧 English",18,"#111827",true));
        lang.addView(txt("   ⇄   ",22,"#1E88E5",true));
        lang.addView(txt("العربية 🇲🇦",18,"#111827",true));
        root.addView(lang);

        TextView modeTitle=txt("اختار الوضع",18,"#111827",true);
        modeTitle.setPadding(0,dp(20),0,dp(10)); root.addView(modeTitle);

        LinearLayout modes=new LinearLayout(this);
        modeGames=modeBtn("🎮 ألعاب");
        modeManhwa=modeBtn("📖 مانهوا");
        modeBrowse=modeBtn("🌐 تصفح");
        modeGames.setOnClickListener(v->{mode="games";refreshModes();});
        modeManhwa.setOnClickListener(v->{mode="manhwa";refreshModes();});
        modeBrowse.setOnClickListener(v->{mode="browse";refreshModes();});
        modes.addView(modeGames); modes.addView(modeManhwa); modes.addView(modeBrowse);
        root.addView(modes);
        refreshModes();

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

        status=txt(ModelDownloader.isDownloaded(this)
            ? "✅ اللغة منزلة، تقدر تخدم بلا انترنت"
            : "أولا نزّل اللغة، من بعد برك على الدائرة",14,"#6B7280",false);
        status.setGravity(Gravity.CENTER); status.setPadding(0,0,0,dp(22));
        root.addView(status);

        TextView before=txt("قبل ما تبدا",18,"#111827",true);
        before.setPadding(0,0,0,dp(12)); root.addView(before);

        Button download=card("⬇️  نزّل اللغة","Bergamot English > العربية، مرة وحدة بالانترنت");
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
        if(ModelDownloader.isDownloaded(this)){
            status.setText("✅ اللغة ديجا منزلة، تقدر تخدم بلا انترنت");
            return;
        }
        status.setText("كيتنزّل Bergamot... 0%");
        ModelDownloader.download(this,new ModelDownloader.Callback(){
            public void onProgress(int p){
                runOnUiThread(()->status.setText("كيتنزّل Bergamot... "+p+"%"));
            }
            public void onDone(boolean ok,String error){
                runOnUiThread(()->status.setText(ok
                    ? "✅ اللغة تنزلات، دابا تقدر تخدم بلا انترنت"
                    : "❌ الخطأ: "+error));
            }
        });
    }

    private void startCapture(){
        if(!ModelDownloader.isDownloaded(this)){
            Toast.makeText(this,"نزّل اللغة أولا",Toast.LENGTH_LONG).show();
            return;
        }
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
            service.putExtra("resultCode",res);
            service.putExtra("data",data);
            service.putExtra("mode",mode);
            if(Build.VERSION.SDK_INT>=26) startForegroundService(service);
            else startService(service);
            Toast.makeText(this,"الزر العائم بان، خرج لأي تطبيق وبرك عليه",Toast.LENGTH_LONG).show();
            moveTaskToBack(true);
        }
    }

    public static class ModelDownloader {
        public interface Callback{ void onProgress(int p); void onDone(boolean ok,String error); }
        private static final String BASE=
            "https://huggingface.co/assafvayner/translatte-pair-models/resolve/main/en-ar/";
        public static final String[] FILES={
            "model.enar.intgemm.alphas.bin",
            "lex.50.50.enar.s2t.bin",
            "vocab.enar.spm"
        };
        public static File dir(android.content.Context c){
            File d=new File(c.getFilesDir(),"bergamot/enar");
            if(!d.exists()) d.mkdirs();
            return d;
        }
        public static boolean isDownloaded(android.content.Context c){
            for(String f:FILES){
                File file=new File(dir(c),f);
                if(!file.exists()||file.length()<1000) return false;
            }
            return true;
        }
        public static void download(android.content.Context c,Callback cb){
            new Thread(()->{
                try{
                    long total=0,done=0;
                    long[] sizes=new long[FILES.length];
                    for(int i=0;i<FILES.length;i++){
                        HttpURLConnection con=(HttpURLConnection)new URL(BASE+FILES[i]).openConnection();
                        con.setRequestMethod("HEAD");
                        con.setInstanceFollowRedirects(true);
                        int code=con.getResponseCode();
                        if(code!=200) throw new Exception(FILES[i]+" HTTP "+code);
                        sizes[i]=con.getContentLengthLong();
                        total+=sizes[i];
                        con.disconnect();
                    }
                    for(int i=0;i<FILES.length;i++){
                        File out=new File(dir(c),FILES[i]);
                        if(out.exists()&&out.length()==sizes[i]){ done+=sizes[i]; continue; }
                        HttpURLConnection con=(HttpURLConnection)new URL(BASE+FILES[i]).openConnection();
                        con.setInstanceFollowRedirects(true);
                        try(InputStream in=con.getInputStream();
                            FileOutputStream fos=new FileOutputStream(out)){
                            byte[] buf=new byte[8192]; int n;
                            while((n=in.read(buf))!=-1){
                                fos.write(buf,0,n); done+=n;
                                cb.onProgress((int)(done*100/total));
                            }
                        }
                    }
                    cb.onDone(isDownloaded(c),null);
                }catch(Exception e){ cb.onDone(false,e.getMessage()); }
            }).start();
        }
    }
}
