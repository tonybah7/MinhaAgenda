package br.com.minhaagenda.app;
import java.net.URL;

public final class UpdateRulesTest {
    static void expect(boolean value){if(!value)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        String repo="tonybah7/MinhaAgenda";
        expect(UpdateRules.code("v11")==11);
        expect(UpdateRules.code("v0")==-1);
        expect(UpdateRules.code("v01")==-1);
        expect(UpdateRules.code("v11-beta")==-1);
        expect(UpdateRules.code("v999999999999")==-1);
        expect(UpdateRules.latest(10,11)==11);
        expect(UpdateRules.latest(-1,11)==11);
        expect(UpdateRules.latest(11,-1)==11);
        expect(UpdateRules.latest(-1,-1)==-1);
        expect(UpdateRules.redirectCode(repo,new URL("https://github.com/"+repo+"/releases/tag/v11"))==11);
        expect(UpdateRules.redirectCode(repo,new URL("https://github.com/other/project/releases/tag/v11"))==-1);
        expect(UpdateRules.redirectCode(repo,new URL("https://github.com/"+repo+"/releases/tag/v11?x=1"))==-1);
        expect(UpdateRules.trusted(new URL("https://release-assets.githubusercontent.com/file")));
        expect(!UpdateRules.trusted(new URL("http://github.com/file")));
        expect(!UpdateRules.trusted(new URL("https://github.com.evil.example/file")));
        expect(!UpdateRules.trusted(new URL("https://user@github.com/file")));
        expect(!UpdateRules.trusted(new URL("https://github.com:444/file")));
        expect(UpdateRules.retry(408)&&UpdateRules.retry(503)&&!UpdateRules.retry(403)&&!UpdateRules.retry(429));
        expect(UpdateRules.apk(repo,11).equals("https://github.com/tonybah7/MinhaAgenda/releases/download/v11/MinhaAgenda.apk"));
        System.out.println("UpdateRulesTest OK");
    }
}
