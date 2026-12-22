package br.com.minhaagenda.app;
final class WhatsAppChoice {
    static final String NORMAL="com.whatsapp",BUSINESS="com.whatsapp.w4b";
    static String pick(boolean normal,boolean business,String preferred){
        if(normal&&!business)return NORMAL;
        if(business&&!normal)return BUSINESS;
        if(!normal&&!business)return null;
        if(NORMAL.equals(preferred)||BUSINESS.equals(preferred))return preferred;
        return null; // both installed: first choice must be explicit
    }
}
