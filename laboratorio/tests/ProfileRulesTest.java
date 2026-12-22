package br.com.minhaagenda.laboratorio;

public final class ProfileRulesTest {
    private static void check(boolean value){if(!value)throw new AssertionError("Regra de perfil falhou");}
    public static void main(String[] args){
        check(ProfileRules.profile("com.whatsapp","com.whatsapp.ContactInfo"));
        check(ProfileRules.profile("com.whatsapp.w4b","com.whatsapp.contact.ui.ContactInfoActivity"));
        check(!ProfileRules.profile("com.whatsapp","com.whatsapp.Conversation"));
        check(!ProfileRules.profile("com.example","com.whatsapp.ContactInfo"));
        check(!ProfileRules.profile("com.whatsapp","com.whatsapp.HomeActivity"));
        ProfileRules.Result r=new ProfileRules.Result();
        r.add("com.whatsapp:id/contact_info_header_name","~ Cliente Exemplo");
        r.add("com.whatsapp:id/contact_info_phone","+55 19 90000-0000");
        check("Cliente Exemplo".equals(r.singleName()));
        check("+5519900000000".equals(r.singlePhone()));
        r.add("misc","Mensagem inventada apenas para teste");
        r.add("misc","1234567890");
        check(r.names.size()==1&&r.phones.size()==1);
        r.add("misc","+55 19 90000-0001");
        check(r.singlePhone()==null);
        r.clear();check(r.names.isEmpty()&&r.phones.isEmpty());
        check(ProfileRules.phone("12:34",true)==null);
        check(ProfileRules.name("WhatsApp",true)==null);
        System.out.println("PASS: restrição de perfil, normalização, ambiguidade e descarte.");
    }
}
