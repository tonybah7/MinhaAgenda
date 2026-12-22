package br.com.minhaagenda.app;
public final class SavedContactRulesTest {
    static void check(boolean b){if(!b)throw new AssertionError("Regra de contato salvo falhou");}
    public static void main(String[] args){
        String requested="+55 19 90000-0000";
        check(SavedContactRules.matches(requested,"+5519900000000","(19) 90000-0000"));
        check(SavedContactRules.matches(requested,null,"(19) 90000-0000"));
        check(SavedContactRules.matches("5519900000000",null,"+5519900000000"));
        check(!SavedContactRules.matches(requested,"+1419900000000","(19) 90000-0000"));
        check(!SavedContactRules.matches(requested,null,"90000-0000"));
        check(!SavedContactRules.matches(requested,null,"(18) 90000-0000"));
        check(!SavedContactRules.matches(requested,null,"+55 19 90000-0001"));
        SavedContactRules.Selection s=new SavedContactRules.Selection();
        s.add(requested,"+5519900000000",null,"Maria Exemplo");
        s.add(requested,null,"(19) 90000-0000","Maria Exemplo");
        s.add(requested,null,"(18) 90000-0000","Outra Pessoa");
        check("Maria Exemplo".equals(s.unique()));
        s.add(requested,"+5519900000000",null,"Nome Conflitante");
        check(s.unique()==null);
        s.clear();check(s.unique()==null);
        s.add(requested,"+5519900000001",null,"Nome Incorreto");
        check(s.unique()==null);
        System.out.println("PASS: contato salvo - DDD, correspondência exata, duplicidade, ambiguidade e ausência.");
    }
}
