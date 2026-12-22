package br.com.minhaagenda.app;
import java.util.*;
public final class ProfileOcrRulesTest {
    static void check(boolean b){if(!b)throw new AssertionError("Regra OCR falhou");}
    static ProfileOcrRules.Line l(String s,int top,int bottom,int left,int right){
        return new ProfileOcrRules.Line(s,left,top,right,bottom);
    }
    static void run(ProfileRules.Result r,ProfileOcrRules.Line... lines){
        ProfileOcrRules.complement(r,Arrays.asList(lines),1000,700);
    }
    public static void main(String[] args){
        ProfileRules.Result r=new ProfileRules.Result();
        r.phones.add("+5519900000000");
        run(r,l("Clínica Exemplo",240,285,300,700),l("+55 19 90000-0000",300,330,320,680),
            l("Conta comercial",340,370,300,700),l("Mensagem",190,215,420,580));
        check("Clínica Exemplo".equals(r.singleName()));
        check("+5519900000000".equals(r.singlePhone()));
        r.clear();
        run(r,l("~ Maria Exemplo",240,280,300,700),l("(19) 90000-0001",300,330,320,680));
        check("Maria Exemplo".equals(r.singleName()));check("+5519900000001".equals(r.singlePhone()));
        r.clear();r.phones.add("+5519900000000");
        run(r,l("Nome errado",240,280,300,700),l("+55 19 90000-0001",300,330,320,680));
        check(r.singleName()==null&&"+5519900000000".equals(r.singlePhone()));
        r.clear();r.phones.add("+5519900000000");
        run(r,l("Nome A",195,230,300,700),l("Nome B",240,280,300,700),l("+55 19 90000-0000",300,330,320,680));
        check(r.singleName()==null);
        r.clear();r.names.add("Já identificado");
        run(r,l("Outro",240,280,300,700),l("+55 19 90000-0001",300,330,320,680));
        check("Já identificado".equals(r.singleName())&&"+5519900000001".equals(r.singlePhone()));
        r.clear();
        run(r,l("+55 19 90000-0000",300,330,320,680),l("+55 19 90000-0001",350,380,320,680));
        check(r.singlePhone()==null&&r.singleName()==null);
        r.clear();r.phones.add("+5519900000000");
        run(r,l("Rua Exemplo",240,280,300,700),l("+55 19 90000-0000",300,330,320,680),l("Nome abaixo",350,380,320,680));
        check(r.singleName()==null);
        r.clear();r.phones.add("+5519900000000");
        run(r,l("Nome fora",240,280,-5,700),l("+55 19 90000-0000",300,330,320,680));
        check(r.singleName()==null);
        System.out.println("PASS: OCR - nome comercial/pessoal, telefone preservado, divergência, ambiguidade e recorte.");
    }
}
