package br.com.minhaagenda.app;

import java.util.*;
import java.util.regex.Pattern;

final class ProfileRules {
    private static Set<String> set(String... values){return new HashSet<>(Arrays.asList(values));}
    private static final Set<String> PACKAGES=set("com.whatsapp","com.whatsapp.w4b");
    private static final Set<String> CLASSES=set("contactinfo","contactinfoactivity",
        "contactprofileactivity","contactdetailsactivity","businessprofileactivity","businesscontactinfoactivity");
    private static final Set<String> NAME_IDS=set("contact_info_name","contact_info_header_name",
        "contact_info_push_name","contact_info_title","contact_info_header_title","push_name","pushname",
        "profile_name","contact_name","contact_info_display_name","contact_info_header_display_name");
    private static final Set<String> PHONE_IDS=set("contact_info_phone","contact_info_phone_number",
        "contact_info_number","contact_info_header_phone","contact_info_header_number",
        "phone_number","contact_number","contact_phone","contact_info_subtitle","contact_info_header_subtitle");
    private static final Pattern PHONE=Pattern.compile("^\\+?[0-9][0-9 ().-]{6,23}$");
    static boolean whatsapp(String pkg){ return PACKAGES.contains(pkg==null?"":pkg); }
    static boolean profile(String pkg,String cls){
        if(!whatsapp(pkg)||cls==null||!cls.startsWith("com.whatsapp."))return false;
        String simple=cls.substring(cls.lastIndexOf('.')+1).toLowerCase(Locale.ROOT);
        return CLASSES.contains(simple);
    }
    static String id(String viewId){
        return viewId==null?"":viewId.substring(viewId.lastIndexOf('/')+1).toLowerCase(Locale.ROOT);
    }
    static String phone(String value,boolean knownField){
        if(value==null)return null;
        String s=value.trim().replace('\u00a0',' ').replace('\u202f',' ');
        if(!PHONE.matcher(s).matches()||(!knownField&&!s.startsWith("+")))return null;
        String digits=s.replaceAll("[^0-9]","");
        if(digits.length()<8||digits.length()>15||digits.startsWith("0"))return null;
        return s.startsWith("+")?"+"+digits:digits;
    }
    static boolean nameId(String id){ return NAME_IDS.contains(id(id)); }
    static boolean phoneId(String id){ return PHONE_IDS.contains(id(id)); }
    static String name(String value,boolean knownField){
        if(value==null)return null;
        String s=value.trim();
        if(s.startsWith("~"))s=s.substring(1).trim();
        else if(!knownField)return null;
        if(s.length()<2||s.length()>80||s.contains("\n")||s.contains("\r")||s.matches(".*\\d{5,}.*"))return null;
        if(!s.matches(".*\\p{L}.*"))return null;
        String lower=s.toLowerCase(Locale.ROOT);
        if(set("whatsapp","whatsapp business","contato","contact","perfil","profile","nome","name","adicionar contato","add contact","empresa","business").contains(lower))return null;
        return s;
    }
    static final class Result {
        final Set<String> names=new LinkedHashSet<>(), phones=new LinkedHashSet<>();
        void add(String viewId,String text){
            String p=phone(text,phoneId(viewId));
            if(p!=null){
                String digits=p.startsWith("+")?p.substring(1):p;
                if(p.startsWith("+")){phones.remove(digits);phones.add(p);}
                else if(!phones.contains("+"+digits))phones.add(p);
            }
            String n=name(text,nameId(viewId)); if(n!=null)names.add(n);
        }
        String singleName(){return names.size()==1?names.iterator().next():null;}
        String singlePhone(){return phones.size()==1?phones.iterator().next():null;}
        String nameState(){return names.isEmpty()?"Não identificado":names.size()>1?"Ambíguo — não selecionado":"Identificado";}
        String phoneState(){return phones.isEmpty()?"Não identificado":phones.size()>1?"Ambíguo — não selecionado":"Identificado";}
        void clear(){names.clear();phones.clear();}
    }
}
