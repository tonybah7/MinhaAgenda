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
    private Updates updates;
    private boolean ready=false;
    private String pendingAppointment;
    private String exportData;
    private static final int EXPORT=41, IMPORT=42, NOTIFY=43, CONTACT_LOOKUP=44;
    private ProfileImportService.Imported pendingContactLookup;
    private int contactLookupGeneration=0;
    private static final String ASSET="file:///android_asset/index.html";
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        updates=new Updates(this);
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
        // A interface local não necessita de rede. Só o atualizador nativo usa HTTPS.
        settings.setBlockNetworkLoads(true);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        web.addJavascriptInterface(new Bridge(),"NativeAgenda");
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest req) { return !ASSET.equals(req.getUrl().toString()); }
            @Override public void onPageFinished(WebView v,String url) {
                if(!ASSET.equals(url)) return;
                ready=true; updateStatus(); openPending(); openImported(); updates.check(false);
            }
        });
        setContentView(root);
        root.requestApplyInsets();
        web.loadUrl(ASSET);
    }
    @Override protected void onResume() { super.onResume(); if(updates!=null) updates.resume(); Reminders.reschedule(this); updateStatus(); openImported(); }
    @Override protected void onNewIntent(Intent intent) { super.onNewIntent(intent); setIntent(intent); pendingAppointment=intent.getStringExtra("appointment"); openPending(); openImported(); }
    @Override public void onBackPressed() { if(ready) web.evaluateJavascript("window.agendaBack()",null); else super.onBackPressed(); }
    private void updateStatus(){ if(ready) web.evaluateJavascript("window.refreshPermissions(); window.tick()",null); }
    private void openPending() {
        if(ready && pendingAppointment!=null) {
            web.evaluateJavascript("window.openAppointment("+JSONObject.quote(pendingAppointment)+")",null);
            pendingAppointment=null;
        }
    }
    private void openImported(){
        if(!ready)return;
        ProfileImportService.Imported imported=ProfileImportService.takePending();
        if(imported==null)return;
        final int generation=++contactLookupGeneration;
        pendingContactLookup=null;
        if(!imported.name.trim().isEmpty()||SavedContactRules.canonical(imported.phone)==null){
            displayImported(imported,imported.name);return;
        }
        if(checkSelfPermission(Manifest.permission.READ_CONTACTS)==PackageManager.PERMISSION_GRANTED){
            lookupImported(imported,generation);return;
        }
        // Optional, user-initiated lookup, only after a profile import has returned.
        // Do not request this permission for contacts OCR has already recognised.
        AlertDialog prompt=new AlertDialog.Builder(this).setTitle("Buscar nome nos contatos?")
            .setMessage("O telefone foi identificado, mas falta o nome. Se você permitir, a Minha Agenda consulta somente esse número nos contatos do Android. A permissão de contatos é opcional e pode ser revogada. Não copiamos sua lista nem enviamos os dados.")
            .setPositiveButton("Consultar contatos",(dialog,which)->{
                pendingContactLookup=imported;
                requestPermissions(new String[]{Manifest.permission.READ_CONTACTS},CONTACT_LOOKUP);
            })
            .setNegativeButton("Preencher manualmente",(dialog,which)->displayImported(imported,imported.name))
            .setOnCancelListener(dialog->displayImported(imported,imported.name)).create();
        prompt.show();
    }
    private void displayImported(ProfileImportService.Imported imported,String name){
        if(!ready||isFinishing()||isDestroyed())return;
        if(SystemClock.elapsedRealtime()>=imported.expires){toast("Importação expirou. Tente novamente.");return;}
        web.evaluateJavascript("window.importWhatsAppContact("+JSONObject.quote(name==null?"":name)+","+JSONObject.quote(imported.phone)+")",null);
    }
    private void lookupImported(ProfileImportService.Imported imported,int generation){
        if(SystemClock.elapsedRealtime()>=imported.expires){displayImported(imported,imported.name);return;}
        new Thread(()->{
            final String saved=SavedContactLookup.findName(this,imported.phone);
            runOnUiThread(()->{
                if(generation!=contactLookupGeneration||isFinishing()||isDestroyed())return;
                displayImported(imported,saved==null?imported.name:saved);
                if(saved!=null&&SystemClock.elapsedRealtime()<imported.expires)toast("Nome encontrado nos contatos. Confira antes de salvar.");
                else if(SystemClock.elapsedRealtime()<imported.expires)toast("Nome não encontrado nos contatos do Android. Preencha manualmente.");
            });
        },"agenda-contact-lookup").start();
    }
    private boolean importAuthorized(){
        String enabled=Settings.Secure.getString(getContentResolver(),Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        ComponentName target=new ComponentName(this,ProfileImportService.class);
        if(enabled!=null)for(String item:enabled.split(":"))if(target.equals(ComponentName.unflattenFromString(item)))return true;
        return false;
    }
    private static final String WA_PREFS="whatsapp_preference", WA_KEY="preferred_package";
    private String preferredWhatsApp(){return getSharedPreferences(WA_PREFS,MODE_PRIVATE).getString(WA_KEY,"");}
    private void rememberWhatsApp(String pkg){getSharedPreferences(WA_PREFS,MODE_PRIVATE).edit().putString(WA_KEY,pkg).apply();}
    private boolean canOpenWhatsApp(String pkg){return getPackageManager().getLaunchIntentForPackage(pkg)!=null;}
    private boolean bothWhatsApps(){return canOpenWhatsApp(WhatsAppChoice.NORMAL)&&canOpenWhatsApp(WhatsAppChoice.BUSINESS);}
    private String installedWhatsApp(){
        return WhatsAppChoice.pick(canOpenWhatsApp(WhatsAppChoice.NORMAL),canOpenWhatsApp(WhatsAppChoice.BUSINESS),preferredWhatsApp());
    }
    private static final String IMPORT_GUIDANCE="Abra o perfil individual da cliente e toque em Importar contato. O botão fica disponível por até 2 minutos. Se faltar informação, no Android 14+ poderá haver captura temporária do perfil para OCR local; nenhuma imagem é salva. O ML Kit pode enviar métricas técnicas, não a imagem nem o texto. Nada é salvo automaticamente.";
    private void prepareWhatsAppImport(){
        boolean normal=canOpenWhatsApp(WhatsAppChoice.NORMAL),business=canOpenWhatsApp(WhatsAppChoice.BUSINESS);
        if(!normal&&!business){toast("Nenhum WhatsApp disponível neste aparelho.");return;}
        if(!ProfileImportService.connected()){
            boolean authorized=importAuthorized();
            new AlertDialog.Builder(this).setTitle(authorized?"Serviço ainda não conectado":"Ativar importação experimental")
                .setMessage(authorized?"O Android informa que a permissão está ativa, mas o serviço não se conectou. Tente desativar e reativar Minha Agenda na acessibilidade.":"Para usar o botão flutuante, autorize Minha Agenda nos serviços de acessibilidade. "+IMPORT_GUIDANCE+" Depois volte aqui.")
                .setPositiveButton("Acessibilidade",(dialog,which)->go(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))
                .setNegativeButton("Cancelar",null).show();
            return;
        }
        String selected=WhatsAppChoice.pick(normal,business,preferredWhatsApp());
        if(selected!=null){launchImport(selected);return;}
        chooseWhatsApp(true);
    }
    private void chooseWhatsApp(boolean launch){
        if(!bothWhatsApps()){
            String selected=installedWhatsApp();
            if(selected==null){toast("Nenhum WhatsApp disponível neste aparelho.");return;}
            if(launch)launchImport(selected);else {rememberWhatsApp(selected);toast("WhatsApp definido automaticamente.");}
            return;
        }
        new AlertDialog.Builder(this).setTitle("Qual WhatsApp você usa?")
            .setMessage("Os dois aplicativos estão instalados. Sua escolha ficará salva e pode ser alterada nas configurações da agenda.\n\n"+IMPORT_GUIDANCE+"\n\nÚltimo teste: "+ProfileImportService.status())
            .setPositiveButton("WhatsApp",(dialog,which)->selectWhatsApp(WhatsAppChoice.NORMAL,launch))
            .setNeutralButton("WhatsApp Business",(dialog,which)->selectWhatsApp(WhatsAppChoice.BUSINESS,launch))
            .setNegativeButton("Cancelar",null).show();
    }
    private void selectWhatsApp(String pkg,boolean launch){
        if(!canOpenWhatsApp(pkg)){toast("Este WhatsApp não está disponível.");return;}
        if(launch)launchImport(pkg);
        else {rememberWhatsApp(pkg);toast("WhatsApp preferido atualizado.");}
    }
    private void launchImport(String target){
        Intent launch=getPackageManager().getLaunchIntentForPackage(target);
        if(launch==null){toast("Esta versão do WhatsApp não está instalada.");return;}
        if(!ProfileImportService.arm(target)){toast("Serviço não conectado. Tente novamente.");return;}
        try{
            startActivity(launch);
            rememberWhatsApp(target);
            ProfileImportService.afterLaunch();
        }catch(RuntimeException ignored){
            ProfileImportService.cancelImport();
            toast("Não foi possível abrir o WhatsApp.");
        }
    }
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] grant){
        super.onRequestPermissionsResult(r,p,grant);
        if(r==CONTACT_LOOKUP){
            ProfileImportService.Imported imported=pendingContactLookup;pendingContactLookup=null;
            if(imported!=null){
                if(grant.length>0&&grant[0]==PackageManager.PERMISSION_GRANTED)lookupImported(imported,contactLookupGeneration);
                else displayImported(imported,imported.name);
            }
            return;
        }
        Reminders.reschedule(this);updateStatus();
    }
    private void toast(String msg){ Toast.makeText(this,msg,Toast.LENGTH_LONG).show(); }
    private void go(Intent i){try {startActivity(i);} catch(Exception e){toast("Não foi possível abrir esta opção.");}}
    private class Bridge {
        @JavascriptInterface public boolean hasBothWhatsApps(){return bothWhatsApps();}
        @JavascriptInterface public void chooseWhatsApp(){runOnUiThread(()->MainActivity.this.chooseWhatsApp(false));}
        @JavascriptInterface public void prepareWhatsAppImport(){runOnUiThread(()->MainActivity.this.prepareWhatsAppImport());}
        @JavascriptInterface public void stopWhatsAppImport(){runOnUiThread(()->{
            if(ProfileImportService.stop())toast("Importação desativada.");
            else go(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        });}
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
        @JavascriptInterface public void checkUpdates(){runOnUiThread(()->updates.check(true));}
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
