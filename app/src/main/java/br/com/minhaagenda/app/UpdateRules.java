package br.com.minhaagenda.app;
import java.net.URL;

final class UpdateRules {
    static int code(String tag){
        if(tag==null||!tag.matches("v[1-9][0-9]{0,8}"))return -1;
        try{return Integer.parseInt(tag.substring(1));}catch(NumberFormatException e){return -1;}
    }
    static String page(String repo){return "https://github.com/"+repo+"/releases/latest";}
    static String apk(String repo,int code){return "https://github.com/"+repo+"/releases/download/v"+code+"/MinhaAgenda.apk";}
    static boolean trusted(URL u){
        String h=u.getHost();
        return "https".equals(u.getProtocol())&&u.getUserInfo()==null&&(u.getPort()==-1||u.getPort()==443)
            &&("api.github.com".equals(h)||"github.com".equals(h)||h.endsWith(".githubusercontent.com"));
    }
    static int redirectCode(String repo,URL u){
        if(!trusted(u)||!"github.com".equals(u.getHost())||u.getQuery()!=null||u.getRef()!=null)return -1;
        String prefix="/"+repo+"/releases/tag/";
        return u.getPath().startsWith(prefix)?code(u.getPath().substring(prefix.length())):-1;
    }
    static boolean retry(int status){return status==408||status==500||status==502||status==503||status==504;}
    static int latest(int api,int page){return Math.max(api,page);}
}
