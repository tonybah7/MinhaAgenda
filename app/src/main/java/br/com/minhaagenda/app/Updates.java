package br.com.minhaagenda.app;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;
import androidx.core.content.FileProvider;
import org.json.*;
import java.io.*;
import java.net.*;
import java.util.Arrays;

final class Updates {
    private final Activity a;
    private boolean busy=false, waiting=false;
    private File pending;
    Updates(Activity a){this.a=a;}
    private void msg(String s){Toast.makeText(a,s,Toast.LENGTH_LONG).show();}
    private void ui(Runnable r){a.runOnUiThread(()->{if(!a.isFinishing()&&!a.isDestroyed())r.run();});}
    private HttpURLConnection connect(String url) throws Exception {
        URL u=new URL(url);
        for(int i=0;i<6;i++){
            String h=u.getHost();
            if(!u.getProtocol().equals("https")||!(h.equals("api.github.com")||h.equals("github.com")||h.endsWith(".githubusercontent.com")))throw new IOException("Origem inválida");
            HttpURLConnection c=(HttpURLConnection)u.openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(15000);c.setReadTimeout(30000);c.setRequestProperty("User-Agent","MinhaAgenda-Android");
            int status=c.getResponseCode();if(status>=300&&status<400){String loc=c.getHeaderField("Location");c.disconnect();u=new URL(u,loc);continue;}
            if(status!=200){c.disconnect();throw new IOException("HTTP "+status);}return c;
        }throw new IOException("Redirecionamentos demais");
    }
    private void copy(String url,OutputStream out,long max)throws Exception{
        HttpURLConnection c=connect(url);try(InputStream in=c.getInputStream()){byte[] b=new byte[16384];int n;long total=0;while((n=in.read(b))!=-1){total+=n;if(total>max)throw new IOException("Arquivo muito grande");out.write(b,0,n);}}finally{c.disconnect();}
    }
    void check(boolean manual){
        if(busy)return;
        if(BuildConfig.UPDATE_REPO.isEmpty()){if(manual)msg("Repositório de atualizações ainda não configurado.");return;}
        busy=true;if(manual)msg("Verificando atualizações…");
        new Thread(()->{try{
            ByteArrayOutputStream out=new ByteArrayOutputStream();copy("https://api.github.com/repos/"+BuildConfig.UPDATE_REPO+"/releases/latest",out,1000000);
            JSONObject j=new JSONObject(out.toString("UTF-8"));String tag=j.getString("tag_name");
            if(!tag.matches("v[0-9]+"))throw new IOException("Versão inválida");int code=Integer.parseInt(tag.substring(1));
            if(code<=BuildConfig.VERSION_CODE){ui(()->{busy=false;if(manual)msg("Sua agenda está atualizada.");});return;}
            String expected="https://github.com/"+BuildConfig.UPDATE_REPO+"/releases/download/"+tag+"/MinhaAgenda.apk";boolean found=false;JSONArray assets=j.getJSONArray("assets");
            for(int i=0;i<assets.length();i++)if(expected.equals(assets.getJSONObject(i).optString("browser_download_url")))found=true;
            if(!found)throw new IOException("APK ausente");String notes=j.optString("body","");if(notes.length()>800)notes=notes.substring(0,800);
            final String message="Uma nova versão está disponível. Seus dados serão mantidos.\n\n"+notes;
            ui(()->{busy=false;new AlertDialog.Builder(a).setTitle("Atualizar Minha Agenda?").setMessage(message).setNegativeButton("Mais tarde",null).setPositiveButton("Atualizar agora",(d,w)->download(expected,code)).show();});
        }catch(Exception e){ui(()->{busy=false;if(manual)msg("Não foi possível verificar. Tente novamente mais tarde.");});}}).start();
    }
    private void download(String url,int code){if(busy)return;busy=true;msg("Baixando atualização…");new Thread(()->{File f=null;try{
        File dir=new File(a.getCacheDir(),"updates");dir.mkdirs();f=new File(dir,"MinhaAgenda.apk");try(OutputStream out=new FileOutputStream(f)){copy(url,out,100L*1024*1024);}
        PackageManager pm=a.getPackageManager();int flags=PackageManager.GET_SIGNATURES;PackageInfo apk=pm.getPackageArchiveInfo(f.getAbsolutePath(),flags);PackageInfo current=pm.getPackageInfo(a.getPackageName(),flags);
        if(apk==null||!a.getPackageName().equals(apk.packageName)||apk.versionCode!=code||code<=BuildConfig.VERSION_CODE||apk.signatures==null||!Arrays.equals(apk.signatures,current.signatures))throw new IOException("Assinatura ou versão inválida");
        final File verified=f;ui(()->{busy=false;pending=verified;install();});
    }catch(Exception e){if(f!=null)f.delete();ui(()->{busy=false;msg("Atualização não instalada: download, versão ou assinatura inválida.");});}}).start();}
    private void install(){if(pending==null)return;try{
        if(!a.getPackageManager().canRequestPackageInstalls()){new AlertDialog.Builder(a).setTitle("Permitir atualização").setMessage("Autorize a instalação por esta fonte nas configurações do Android e volte à agenda.").setNegativeButton("Cancelar",(d,w)->pending=null).setPositiveButton("Abrir configurações",(d,w)->{try{waiting=true;a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+a.getPackageName())));}catch(Exception e){waiting=false;msg("Permissão indisponível.");}}).show();return;}
        Uri uri=FileProvider.getUriForFile(a,a.getPackageName()+".updates",pending);a.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));pending=null;
    }catch(Exception e){msg("Não foi possível abrir o instalador do Android.");}}
    void resume(){if(waiting){waiting=false;if(a.getPackageManager().canRequestPackageInstalls())install();else msg("Instalação não autorizada.");}}
}
