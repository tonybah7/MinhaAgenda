package br.com.minhaagenda.app;

import java.util.*;

/** Pure selection rules: only candidate lines from a manually cropped profile header. */
final class ProfileOcrRules {
    static final class Line {
        final String text;
        final int left,top,right,bottom;
        Line(String text,int left,int top,int right,int bottom){
            this.text=text;this.left=left;this.top=top;this.right=right;this.bottom=bottom;
        }
        int height(){return bottom-top;}
        int center(){return (left+right)/2;}
    }
    static String digits(String phone){
        return phone==null?"":phone.replaceAll("[^0-9]","");
    }
    static String canonical(String phone){
        String d=digits(phone);
        if(phone!=null&&!phone.startsWith("+")&&(d.length()==10||d.length()==11))return "55"+d;
        return d;
    }
    static String phone(String text){
        if(text==null)return null;
        String s=text.trim().replace('\u00a0',' ').replace('\u202f',' ');
        // An OCR-only candidate must look like a formatted phone, not an ID.
        if(!(s.startsWith("+")||s.contains("(")||s.contains("-")||s.matches(".*[0-9] [0-9].*")))return null;
        if(s.startsWith("("))s=s.substring(1);
        String p=ProfileRules.phone(s,true);
        if(p==null||digits(p).length()<10)return null;
        return "+"+canonical(p);
    }
    static String candidateName(String text){
        if(text==null)return null;
        String n=ProfileRules.name(text,true);
        if(n==null)return null;
        String x=n.toLowerCase(Locale.ROOT);
        if(x.matches(".*(?:https?://|www\\.|@|[0-9]{2,}|[:/]).*"))return null;
        if(x.matches(".*(?:conta comercial|perfil comercial|empresa comercial|horário|horario|funcionamento|fechado|aberto|segunda-feira|terça-feira|quarta-feira|quinta-feira|sexta-feira|sábado|domingo|business account|business hours|open now|closed|address|endereço|endereco|localização|localizacao|rua |avenida ).*"))return null;
        if(x.matches("(mensagem|mensagens|ligar|chamar|chamada|vídeo|video|pesquisar|compartilhar|editar|bloquear|denunciar|telefone|celular|whatsapp|whatsapp business|dados comerciais|informações do contato|informacoes do contato|adicionar aos contatos|adicionar contato|sobre|recado|contato|contatos|perfil|nome|empresa|call|message|search|share|mobile|phone|info|about|save|edit)"))return null;
        return n;
    }
    static boolean valid(Line l,int width,int height){
        return l!=null&&l.left>=0&&l.top>=0&&l.right<=width&&l.bottom<=height
            &&l.left<l.right&&l.top<l.bottom&&l.text!=null&&l.text.length()<=100;
    }
    static void complement(ProfileRules.Result result,List<Line> lines,int width,int height){
        if(width<=0||height<=0||lines==null||lines.size()>100)return;
        // An existing unambiguous number is never replaced. Multiple numbers
        // or disagreement with OCR are not resolved automatically.
        String established=result.singlePhone();
        Map<String,List<Line>> matches=new LinkedHashMap<>();
        for(Line l:lines){
            if(!valid(l,width,height))continue;
            String p=phone(l.text);
            if(p==null)continue;
            String key=canonical(p);
            matches.computeIfAbsent(key,k->new ArrayList<>()).add(l);
        }
        String key=established==null?null:canonical(established);
        if(key==null){
            if(!result.phones.isEmpty()||matches.size()!=1)return;
            key=matches.keySet().iterator().next();
            result.phones.add("+"+key);
        }
        // Conflicting or absent phone anchor => do not guess the name.
        if(!result.names.isEmpty()||matches.size()!=1||!matches.containsKey(key))return;
        List<Line> anchors=matches.get(key);
        Set<String> candidates=new LinkedHashSet<>();
        for(Line anchor:anchors){
            for(Line l:lines){
                if(!valid(l,width,height)||l==anchor||l.bottom>anchor.top)continue;
                int gap=anchor.top-l.bottom;
                int limit=Math.min(height/5,Math.max(anchor.height()*4,l.height()*3));
                boolean aligned=Math.abs(l.center()-anchor.center())<=width/5||Math.abs(l.left-anchor.left)<=width/12;
                if(gap>limit||!aligned||l.height()<anchor.height()*0.65)continue;
                String name=candidateName(l.text);
                if(name!=null)candidates.add(name);
            }
        }
        if(candidates.size()==1)result.names.add(candidates.iterator().next());
    }
}
