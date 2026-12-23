package br.com.minhaagenda.app;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

public class MainActivity extends Activity {
    private WebView web;
    private boolean ready=false;
    private String pendingAppointment;
    private String exportData;
    private static final int EXPORT=41, IMPORT=42, NOTIFY=43;
    private static final String ASSET="file:///android_asset/index.html";
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        pendingAppointment=getIntent().getStringExtra("appointment");
        Reminders.channel(this);
        web=new WebView(this);
        web.setBackgroundColor(Color.parseColor("#F8F5EF"));
        // Reserve system areas outside the WebView so fixed HTML controls cannot
        // draw over the status/navigation bars or the on-screen keyboard.
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        FrameLayout root=new FrameLayout(this);
        root.setBackgroundColor(Color.parseColor("#F8F5EF"));
        int gap=Math.round(8*getResources().getDisplayMetrics().density);
        root.setPadding(0,gap,0,gap);
        root.addView(web,new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT));
        if(Build.VERSION.SDK_INT>=30) {
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((v,insets)->{
                android.graphics.Insets safe=insets.getInsets(
                    WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                android.graphics.Insets ime=insets.getInsets(WindowInsets.Type.ime());
                v.setPadding(safe.left,safe.top+gap,safe.right,
                    Math.max(safe.bottom,ime.bottom)+gap);
                // The WebView has already been resized: do not apply the insets twice.
                return WindowInsets.CONSUMED;
            });
        }
        WebSettings settings=web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        // Versão experimental: interface estritamente local, sem acesso à rede.
        settings.setBlockNetworkLoads(true);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        web.addJavascriptInterface(new Bridge(),"NativeAgenda");
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest req) { return !ASSET.equals(req.getUrl().toString()); }
            @Override public void onPageFinished(WebView v,String url) {
                if(!ASSET.equals(url)) return;
                ready=true; updateStatus(); openPending();
            }
        });
        setContentView(root);
        root.requestApplyInsets();
        web.loadUrl(ASSET);
    }
    @Override protected void onResume() { super.onResume(); Reminders.reschedule(this); updateStatus(); }
    @Override protected void onNewIntent(Intent intent) { super.onNewIntent(intent); setIntent(intent); pendingAppointment=intent.getStringExtra("appointment"); openPending(); }
    @Override public void onBackPressed() { if(ready) web.evaluateJavascript("window.agendaBack()",null); else super.onBackPressed(); }
    private void updateStatus(){ if(ready) web.evaluateJavascript("window.refreshPermissions(); window.tick()",null); }
    private void openPending() {
        if(ready && pendingAppointment!=null) {
            web.evaluateJavascript("window.openAppointment("+JSONObject.quote(pendingAppointment)+")",null);
            pendingAppointment=null;
        }
    }
    private static final String WA_PREFS="whatsapp_preference", WA_KEY="preferred_package";
    private String preferredWhatsApp(){return getSharedPreferences(WA_PREFS,MODE_PRIVATE).getString(WA_KEY,"");}
    private void rememberWhatsApp(String pkg){getSharedPreferences(WA_PREFS,MODE_PRIVATE).edit().putString(WA_KEY,pkg).apply();}
    private boolean canOpenWhatsApp(String pkg){return getPackageManager().getLaunchIntentForPackage(pkg)!=null;}
    private boolean bothWhatsApps(){return canOpenWhatsApp(WhatsAppChoice.NORMAL)&&canOpenWhatsApp(WhatsAppChoice.BUSINESS);}
    private String installedWhatsApp(){
        return WhatsAppChoice.pick(canOpenWhatsApp(WhatsAppChoice.NORMAL),canOpenWhatsApp(WhatsAppChoice.BUSINESS),preferredWhatsApp());
    }
    private void chooseWhatsApp(){
        if(!bothWhatsApps())return;
        new AlertDialog.Builder(this).setTitle("Qual WhatsApp você usa?")
            .setPositiveButton("WhatsApp",(d,w)->rememberWhatsApp(WhatsAppChoice.NORMAL))
            .setNeutralButton("WhatsApp Business",(d,w)->rememberWhatsApp(WhatsAppChoice.BUSINESS))
            .setNegativeButton("Cancelar",null).show();
    }
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] grant){
        super.onRequestPermissionsResult(r,p,grant);
        Reminders.reschedule(this);updateStatus();
    }
    private void toast(String msg){ Toast.makeText(this,msg,Toast.LENGTH_LONG).show(); }
    private void go(Intent i){try {startActivity(i);} catch(Exception e){toast("Não foi possível abrir esta opção.");}}
    private class Bridge {
        @JavascriptInterface public boolean hasBothWhatsApps(){return bothWhatsApps();}
        @JavascriptInterface public void chooseWhatsApp(){runOnUiThread(()->MainActivity.this.chooseWhatsApp());}
        @JavascriptInterface public String getData(){return Reminders.prefs(MainActivity.this).getString("data",Reminders.DEFAULT);}
        @JavascriptInterface public boolean saveData(String raw){
            try {
                JSONObject d=new JSONObject(raw);
                if(d.optJSONArray("clients")==null||d.optJSONArray("appointments")==null||raw.length()>5_000_000)return false;
                JSONObject before=Reminders.data(MainActivity.this);
                boolean ok=Reminders.prefs(MainActivity.this).edit().putString("data",d.toString()).commit();
                if(ok) {
                    // Remove already displayed notifications if appointments were changed or removed.
                    JSONArray old=before.optJSONArray("appointments");
                    if(old!=null) for(int i=0;i<old.length();i++){
                        JSONObject a=old.optJSONObject(i); if(a==null)continue;
                        JSONObject b=Reminders.appointment(d,a.optString("id"));
                        if(b==null||!b.toString().equals(a.toString()))
                            getSystemService(NotificationManager.class).cancel(a.optString("id"),1);
                    }
                    Reminders.reschedule(MainActivity.this);
                }
                return ok;
            }catch(Exception e){return false;}
        }
        @JavascriptInterface public String permissions(){
            try{return new JSONObject().put("notifications",Reminders.permitted(MainActivity.this)).put("exact",Reminders.exact(MainActivity.this)).toString();}
            catch(Exception e){return "{}";}
        }
        @JavascriptInterface public void enableNotifications(){runOnUiThread(()->{
            if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED && !Reminders.prefs(MainActivity.this).getBoolean("askedNotify",false)){
                Reminders.prefs(MainActivity.this).edit().putBoolean("askedNotify",true).apply();
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},NOTIFY);
            }else if(!Reminders.permitted(MainActivity.this)){
                Intent i=new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()); go(i);
            }else if(!Reminders.exact(MainActivity.this)&&Build.VERSION.SDK_INT>=31){
                go(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:"+getPackageName())));
            }else{toast("Os lembretes estão ativados.");}
        });}
        @JavascriptInterface public void testNotification(){runOnUiThread(()->{
            if(!Reminders.permitted(MainActivity.this)){toast("Ative as notificações primeiro.");return;}
            new Handler(Looper.getMainLooper()).postDelayed(()->{
                Notification n=new Notification.Builder(MainActivity.this,Reminders.CHANNEL)
                    .setSmallIcon(R.drawable.ic_bell).setContentTitle("Lembrete de teste")
                    .setContentText("Tudo certo! Este é o aviso da Minha Agenda.").setAutoCancel(true).build();
                getSystemService(NotificationManager.class).notify("test",1,n);
            },1500);
            toast("Enviando um lembrete de teste…");
        });}
        @JavascriptInterface public void whatsapp(String number,String message){runOnUiThread(()->{
            if(!number.matches("[1-9][0-9]{7,14}")){toast("Confira o número de WhatsApp.");return;}
            Uri u=Uri.parse("https://wa.me/"+number+(message.isEmpty()?"":"?text="+Uri.encode(message)));
            Intent i=new Intent(Intent.ACTION_VIEW,u);
            String chosen=installedWhatsApp();
            if(chosen!=null)try{startActivity(new Intent(i).setPackage(chosen));return;}catch(Exception ignored){}
            try{startActivity(new Intent(i).setPackage(WhatsAppChoice.NORMAL));return;}catch(Exception ignored){}
            try{startActivity(new Intent(i).setPackage(WhatsAppChoice.BUSINESS));return;}catch(Exception ignored){}
            go(i);
        });}
        @JavascriptInterface public void exportBackup(String raw){runOnUiThread(()->{
            exportData=raw;
            Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json").putExtra(Intent.EXTRA_TITLE,"minha-agenda-backup.json");
            try{startActivityForResult(i,EXPORT);}catch(Exception e){toast("Não foi possível salvar o backup.");}
        });}
        @JavascriptInterface public void importBackup(){runOnUiThread(()->{
            Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
            try{startActivityForResult(i,IMPORT);}catch(Exception e){toast("Não foi possível abrir o arquivo.");}
        });}
        @JavascriptInterface public void exit(){runOnUiThread(()->finish());}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK||data==null||data.getData()==null)return;
        Uri uri=data.getData();
        try{
            if(request==EXPORT&&exportData!=null){
                try(OutputStream out=getContentResolver().openOutputStream(uri)){if(out==null)throw new IOException();out.write(exportData.getBytes(StandardCharsets.UTF_8));}
                toast("Backup salvo."); exportData=null;
            }else if(request==IMPORT){
                byte[] buf=new byte[8192]; ByteArrayOutputStream out=new ByteArrayOutputStream();
                try(InputStream in=getContentResolver().openInputStream(uri)){if(in==null)throw new IOException();int n;while((n=in.read(buf))!=-1){out.write(buf,0,n);if(out.size()>5_000_000)throw new IOException("Arquivo muito grande");}}
                web.evaluateJavascript("window.importBackupText("+JSONObject.quote(out.toString("UTF-8"))+")",null);
            }
        }catch(Exception e){toast("Não foi possível acessar o arquivo.");}
    }
}
