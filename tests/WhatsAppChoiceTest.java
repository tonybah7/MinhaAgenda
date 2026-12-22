package br.com.minhaagenda.app;
public final class WhatsAppChoiceTest {
    static void check(boolean x){if(!x)throw new AssertionError("Seleção WhatsApp falhou");}
    public static void main(String[] args){
        check(WhatsAppChoice.NORMAL.equals(WhatsAppChoice.pick(true,false,"")));
        check(WhatsAppChoice.BUSINESS.equals(WhatsAppChoice.pick(false,true,"")));
        check(WhatsAppChoice.BUSINESS.equals(WhatsAppChoice.pick(false,true,WhatsAppChoice.NORMAL)));
        check(WhatsAppChoice.NORMAL.equals(WhatsAppChoice.pick(true,false,WhatsAppChoice.BUSINESS)));
        check(WhatsAppChoice.pick(true,true,"")==null);
        check(WhatsAppChoice.NORMAL.equals(WhatsAppChoice.pick(true,true,WhatsAppChoice.NORMAL)));
        check(WhatsAppChoice.BUSINESS.equals(WhatsAppChoice.pick(true,true,WhatsAppChoice.BUSINESS)));
        check(WhatsAppChoice.pick(true,true,"invalid")==null);
        check(WhatsAppChoice.pick(false,false,WhatsAppChoice.NORMAL)==null);
        System.out.println("PASS: WhatsApp instalado, variante única, preferência, ausência e remoção.");
    }
}