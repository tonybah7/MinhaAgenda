package br.com.minhaagenda.app;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.SystemClock;
import android.provider.Settings;
import android.widget.*;
import androidx.core.content.FileProvider;
import org.json.*;
import java.io.*;
import java.net.*;
import java.util.Arrays;
import javax.net.ssl.SSLException;

final class Updates {
    private final Activity a;
    private boolean busy, downloading, waiting, manualRequested;
    private volatile boolean diagnosticRequested;
    private AlertDialog offer;
    private ProgressDialog progress;
    private File pending;
    private long lastCheck;
    private volatile boolean cancelled;
    private String lastDownload="Nenhum download nesta sessão.";
    private static final long MAX_APK=100L*1024*1024;
    Updates(Activity a){this.a=a;}
    private void msg(String s){Toast.makeText(a,s,Toast.LENGTH_LONG).show();}
    private void ui(Runnable r){a.runOnUiThread(()->{if(!a.isFinishing()&&!a.isDestroyed())r.run();});}
    private static final class HttpError extends IOException{
        final int status;HttpError(int s){super("HTTP "+s);status=s;}
    }
    private static final class Release{
        final int code;final long size;final String notes;
        Release(int c,long s,String n){code=c;size=s;notes=n;}
    }
    private static String explain(Exception e){
        if(e instanceof UnknownHostException)return "DNS: endereço do GitHub não encontrado";
        if(e instanceof SocketTimeoutException)return "tempo de conexão ou resposta esgotado";
        if(e instanceof SSLException)return "conexão HTTPS não validada";
        if(e instanceof HttpError){
            int n=((HttpError)e).status;
            if(n==403||n==429)return "GitHub recusou ou limitou a solicitação (HTTP "+n+")";
            return "GitHub respondeu HTTP "+n;
        }
        if(e instanceof ConnectException)return "não foi possível conectar ao servidor";
        if(e instanceof EOFException)return "download incompleto";
        if(e instanceof InterruptedIOException)return "operação interrompida";
        return "resposta ou arquivo inválido, ou falha de rede";
    }
    private static boolean retryable(Exception e){
        return e instanceof HttpError?UpdateRules.retry(((HttpError)e).status):
            e instanceof SocketTimeoutException||e instanceof UnknownHostException||e instanceof ConnectException||e instanceof SocketException||e instanceof EOFException;
    }
    private HttpURLConnection request(URL u,boolean api,String range,int timeout)throws IOException{
        if(!UpdateRules.trusted(u))throw new IOException("Origem inválida");
        HttpURLConnection c=(HttpURLConnection)u.openConnection();
        c.setInstanceFollowRedirects(false);c.setUseCaches(false);c.setConnectTimeout(timeout);c.setReadTimeout(timeout);
        c.setRequestProperty("User-Agent","MinhaAgenda-Android/"+BuildConfig.VERSION_NAME);
        c.setRequestProperty("Cache-Control","no-cache, no-store, max-age=0");
        c.setRequestProperty("Pragma","no-cache");
        c.setRequestProperty("Accept-Encoding","identity");
        if(api)c.setRequestProperty("Accept","application/vnd.github+json");
        if(range!=null)c.setRequestProperty("Range",range);
        return c;
    }
    private HttpURLConnection connect(String url,boolean api,String range,int timeout)throws IOException{
        URL u=new URL(url);
        for(int i=0;i<6;i++){
            HttpURLConnection c=request(u,api,range,timeout);
            boolean keep=false;
            try{
                int status=c.getResponseCode();
                if(status>=300&&status<400){
                    String loc=c.getHeaderField("Location");
                    if(loc==null)throw new IOException("Redirecionamento inválido");
                    u=new URL(u,loc);continue;
                }
                if(status!=200&&!(range!=null&&status==206))throw new HttpError(status);
                keep=true;return c;
            }finally{if(!keep)c.disconnect();}
        }
        throw new IOException("Redirecionamentos demais");
    }
    private Release api()throws Exception{
        HttpURLConnection c=connect("https://api.github.com/repos/"+BuildConfig.UPDATE_REPO+"/releases/latest",true,null,8000);
        try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[8192];int n;
            while((n=in.read(buf))!=-1){if(out.size()+n>1000000)throw new IOException();out.write(buf,0,n);}
            JSONObject j=new JSONObject(out.toString("UTF-8"));
            int code=UpdateRules.code(j.getString("tag_name"));
            if(code<0||j.optBoolean("draft")||j.optBoolean("prerelease"))throw new IOException();
            String expected=UpdateRules.apk(BuildConfig.UPDATE_REPO,code);JSONArray assets=j.getJSONArray("assets");
            for(int i=0;i<assets.length();i++){
                JSONObject asset=assets.getJSONObject(i);
                if(expected.equals(asset.optString("browser_download_url"))){
                    String notes=j.optString("body","");
                    return new Release(code,asset.optLong("size",-1),notes.substring(0,Math.min(notes.length(),800)));
                }
            }
            throw new IOException("APK ausente");
        }finally{c.disconnect();}
    }
    private Release page()throws Exception{
        URL u=new URL(UpdateRules.page(BuildConfig.UPDATE_REPO));
        HttpURLConnection c=request(u,false,null,8000);
        try{
            int status=c.getResponseCode();
            if(status<300||status>=400)throw new HttpError(status);
            String loc=c.getHeaderField("Location");
            if(loc==null)throw new IOException();
            int code=UpdateRules.redirectCode(BuildConfig.UPDATE_REPO,new URL(u,loc));
            if(code<0)throw new IOException();
            return new Release(code,-1,"");
        }finally{c.disconnect();}
    }
    private interface Attempt<T>{T run()throws Exception;}
    private <T>T retry(Attempt<T> op)throws Exception{
        try{return op.run();}
        catch(Exception e){if(!retryable(e))throw e;Thread.sleep(700);return op.run();}
    }
    void diagnose(){startCheck(true,true);}
    void check(boolean manual){startCheck(manual,false);}
    private void startCheck(boolean manual,boolean diagnostic){
        if(busy){
            if(!downloading){manualRequested|=manual;diagnosticRequested|=diagnostic;}
            if(manual)msg(downloading?"Download em andamento.":"Verificação em andamento…");
            return;
        }
        if(offer!=null&&offer.isShowing()){if(manual)msg("Uma atualização já está sendo exibida.");return;}
        if(BuildConfig.UPDATE_REPO.isEmpty()){if(manual)msg("Repositório de atualizações não configurado.");return;}
        busy=true;manualRequested=manual;diagnosticRequested=diagnostic;
        if(manual)msg("Verificando atualizações…");
        new Thread(()->{
            Release ar=null,pr=null;
            String as,ps;
            try{ar=retry(this::api);as="OK — versão "+ar.code;}catch(Exception e){as=explain(e);}
            try{pr=retry(this::page);ps="OK — versão "+pr.code;}catch(Exception e){ps=explain(e);}
            Release chosen=ar==null?pr:pr==null||ar.code>=pr.code?ar:pr;
            String probe="Não testado";
            if(chosen!=null&&diagnosticRequested){
                try{HttpURLConnection c=connect(UpdateRules.apk(BuildConfig.UPDATE_REPO,chosen.code),false,"bytes=0-0",8000);
                    try{probe="OK — servidor do APK respondeu (HTTP "+c.getResponseCode()+")";}finally{c.disconnect();}
                }catch(Exception e){probe=explain(e);}
            }
            final Release selected=chosen;
            final String report="API GitHub: "+as+"\nRota alternativa: "+ps+"\nArquivo APK: "+probe;
            final boolean partial=ar==null||pr==null;
            ui(()->{
                busy=false;lastCheck=SystemClock.elapsedRealtime();
                boolean show=manualRequested,dx=diagnosticRequested;manualRequested=false;diagnosticRequested=false;
                if(dx){
                    new AlertDialog.Builder(a).setTitle("Diagnóstico de atualização")
                        .setMessage("Versão instalada: "+BuildConfig.VERSION_NAME+" (código "+BuildConfig.VERSION_CODE+")\n\n"+report+"\n\nÚltimo download: "+lastDownload)
                        .setPositiveButton("Fechar",null)
                        .setNeutralButton("Abrir GitHub",(d,w)->browser()).show();return;
                }
                if(selected==null){
                    if(show)problem("Não foi possível verificar",report);return;
                }
                if(selected.code<=BuildConfig.VERSION_CODE){
                    if(show)msg(partial?"Nenhuma atualização encontrada na rota disponível. A outra rota falhou.":"Sua agenda está atualizada.");
                    return;
                }
                showOffer(selected);
            });
        },"agenda-update-check").start();
    }
    private void browser(){
        try{a.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(UpdateRules.page(BuildConfig.UPDATE_REPO))));}
        catch(Exception e){msg("Abra github.com/"+BuildConfig.UPDATE_REPO+"/releases no navegador.");}
    }
    private void problem(String title,String details){
        new AlertDialog.Builder(a).setTitle(title).setMessage(details)
            .setPositiveButton("Tentar novamente",(d,w)->check(true))
            .setNeutralButton("Abrir GitHub",(d,w)->browser()).setNegativeButton("Fechar",null).show();
    }
    private void showOffer(Release r){
        offer=new AlertDialog.Builder(a).setTitle("Atualizar Minha Agenda?")
            .setMessage("Uma nova versão está disponível. Seus dados serão mantidos."+ (r.notes.isEmpty()?"":"\n\n"+r.notes))
            .setNegativeButton("Mais tarde",null).setPositiveButton("Atualizar agora",(d,w)->download(r)).create();
        offer.setOnDismissListener(d->offer=null);offer.show();
    }
    private void download(Release r){
        if(busy)return;
        busy=true;downloading=true;cancelled=false;lastDownload="Em andamento";
        progress=new ProgressDialog(a);
        progress.setTitle("Baixando atualização");
        progress.setMessage("Conectando ao GitHub…");
        progress.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        progress.setMax(100);progress.setIndeterminate(true);progress.setCancelable(false);
        progress.setButton(DialogInterface.BUTTON_NEGATIVE,"Cancelar",(d,w)->cancelled=true);
        progress.show();
        progress.getButton(DialogInterface.BUTTON_NEGATIVE).setOnClickListener(v->{cancelled=true;progress.setMessage("Cancelando…");v.setEnabled(false);});
        new Thread(()->{
            File temp=null,verified=null;
            try{
                File dir=new File(a.getCacheDir(),"updates");if(!dir.exists()&&!dir.mkdirs())throw new IOException();
                temp=new File(dir,"MinhaAgenda.part");verified=new File(dir,"MinhaAgenda.apk");
                final File file=temp;
                try{copyApk(r,file,1);}
                catch(Exception e){if(cancelled||!retryable(e))throw e;Thread.sleep(700);copyApk(r,file,2);}
                if(cancelled)throw new InterruptedIOException();
                ui(()->{if(progress!=null&&progress.isShowing())progress.setMessage("Conferindo segurança do aplicativo…");});
                PackageManager pm=a.getPackageManager();int flags=PackageManager.GET_SIGNATURES;
                // Use an .apk extension for Android archive inspection.
                if(verified.exists()&&!verified.delete())throw new IOException();
                if(!temp.renameTo(verified))throw new IOException();
                PackageInfo apk=pm.getPackageArchiveInfo(verified.getAbsolutePath(),flags);
                PackageInfo current=pm.getPackageInfo(a.getPackageName(),flags);
                if(apk==null||!a.getPackageName().equals(apk.packageName)||apk.versionCode!=r.code||r.code<=BuildConfig.VERSION_CODE
                    ||apk.signatures==null||current.signatures==null||!Arrays.equals(apk.signatures,current.signatures))
                    throw new SecurityException("APK");
                if(cancelled)throw new InterruptedIOException();
                final File result=verified;
                ui(()->{finishDownload();if(cancelled){result.delete();lastDownload="Cancelado";msg("Download cancelado.");return;}lastDownload="Concluído e assinatura conferida";pending=result;install();});
            }catch(Exception e){
                if(temp!=null)temp.delete();if(verified!=null)verified.delete();
                final boolean stop=cancelled;
                final String reason=e instanceof SecurityException?"A versão ou a assinatura não corresponde ao aplicativo instalado.":explain(e);
                ui(()->{finishDownload();lastDownload=stop?"Cancelado":reason;if(stop)msg("Download cancelado.");else problem("Atualização não instalada",reason);});
            }
        },"agenda-update-download").start();
    }
    private void finishDownload(){
        busy=false;downloading=false;if(progress!=null){progress.dismiss();progress=null;}
    }
    private void copyApk(Release r,File file,int attempt)throws Exception{
        if(cancelled)throw new InterruptedIOException();
        ui(()->{if(progress!=null&&progress.isShowing()){progress.setIndeterminate(true);progress.setMessage(attempt==1?"Conectando ao GitHub…":"Reconectando (tentativa 2 de 2)…");}});
        HttpURLConnection c=connect(UpdateRules.apk(BuildConfig.UPDATE_REPO,r.code),false,null,20000);
        try(InputStream in=c.getInputStream();OutputStream out=new FileOutputStream(file)){
            long header=c.getContentLengthLong(),total=r.size>0?r.size:header,read=0,tick=0;
            if(total>MAX_APK||header>MAX_APK||(r.size>0&&header>0&&r.size!=header))throw new IOException();
            byte[] buf=new byte[32768];int n;
            while((n=in.read(buf))!=-1){
                if(cancelled)throw new InterruptedIOException();
                read+=n;if(read>MAX_APK||(total>0&&read>total))throw new IOException();
                out.write(buf,0,n);
                long now=SystemClock.elapsedRealtime();
                if(now-tick>=250){tick=now;final long count=read;
                    ui(()->{if(progress!=null&&progress.isShowing()){
                        progress.setIndeterminate(total<=0);
                        if(total>0)progress.setProgress((int)(100*count/total));
                        progress.setMessage(String.format(java.util.Locale.forLanguageTag("pt-BR"),"%.1f MB baixados%s",count/1048576.0,total>0?String.format(java.util.Locale.forLanguageTag("pt-BR")," de %.1f MB",total/1048576.0):""));
                    }});
                }
            }
            if(cancelled)throw new InterruptedIOException();
            if(read==0||(total>0&&read!=total))throw new EOFException();
        }finally{c.disconnect();}
    }
    private void install(){
        if(pending==null)return;
        try{
            if(!a.getPackageManager().canRequestPackageInstalls()){
                new AlertDialog.Builder(a).setTitle("Permitir atualização").setMessage("Autorize a instalação por esta fonte nas configurações do Android e volte à agenda.")
                    .setNegativeButton("Cancelar",(d,w)->{pending.delete();pending=null;})
                    .setPositiveButton("Abrir configurações",(d,w)->{try{waiting=true;a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+a.getPackageName())));}catch(Exception e){waiting=false;msg("Permissão indisponível.");}}).show();
                return;
            }
            Uri uri=FileProvider.getUriForFile(a,a.getPackageName()+".updates",pending);
            a.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));pending=null;
        }catch(Exception e){msg("Não foi possível abrir o instalador do Android.");}
    }
    void resume(){
        if(waiting){waiting=false;if(a.getPackageManager().canRequestPackageInstalls())install();else msg("Instalação não autorizada.");return;}
        if(lastCheck>0&&SystemClock.elapsedRealtime()-lastCheck>60000&&!busy&&pending==null)check(false);
    }
}
