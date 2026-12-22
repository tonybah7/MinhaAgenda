package br.com.minhaagenda.app;

import java.util.LinkedHashSet;
import java.util.Set;

/** Exact-number match only, including Brazilian local numbers with DDD. */
final class SavedContactRules {
    static String canonical(String value){
        if(value==null)return null;
        String s=value.trim().replace('\u00a0',' ').replace('\u202f',' ');
        if(!s.matches("[+0-9() .-]+")||s.indexOf('+',1)>=0)return null;
        String d=s.replaceAll("[^0-9]","");
        if(s.startsWith("+")){
            if(d.length()<8||d.length()>15||d.startsWith("0"))return null;
            return d;
        }
        if(d.startsWith("0"))return null;
        if(d.length()==10||d.length()==11)d="55"+d;
        if(d.length()<8||d.length()>15)return null;
        return d;
    }
    static boolean matches(String expected,String normalized,String raw){
        String key=canonical(expected);
        if(key==null)return false;
        String known=canonical(normalized);
        if(known==null)known=canonical(raw);
        return key.equals(known);
    }
    static final class Selection {
        final Set<String> names=new LinkedHashSet<>();
        void add(String requested,String normalized,String raw,String displayName){
            if(!matches(requested,normalized,raw))return;
            String n=ProfileRules.name(displayName,true);
            if(n!=null)names.add(n);
        }
        String unique(){return names.size()==1?names.iterator().next():null;}
        void clear(){names.clear();}
    }
}
