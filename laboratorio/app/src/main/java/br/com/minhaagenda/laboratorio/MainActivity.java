package br.com.minhaagenda.laboratorio;

import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.Color;
import android.provider.Settings;
import android.view.*;
import android.view.accessibility.AccessibilityManager;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.widget.*;

public final class MainActivity extends Activity {
    private TextView status,diagnostic;
    private Button prepare,probe;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable refreshLoop=new Runnable(){public void run(){refresh();handler.postDelayed(this,750);}};
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView text(String value,int size,int color){
        TextView v=new TextView(this);v.setText(value);v.setTextSize(size);v.setTextColor(color);v.setPadding(0,dp(8),0,dp(8));return v;
    }
    private Button button(String title,Runnable action){
        Button b=new Button(this);b.setText(title);b.setAllCaps(false);b.setMinHeight(dp(56));b.setOnClickListener(v->action.run());return b;
    }
    private void settings(){startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));}
    private ComponentName component(){return new ComponentName(this,ProfileService.class);}
    // Query the exact component opted into by the user, never enumerate other
    // apps in the UI or save their identifiers.
    private Boolean authorized(){
        try{
            String enabled=Settings.Secure.getString(getContentResolver(),Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if(enabled==null)return null;
            for(String id:enabled.split(":")){
                if(component().equals(ComponentName.unflattenFromString(id)))return true;
            }
            return false;
        }catch(RuntimeException ignored){return null;}
    }
    private Boolean listed(){
        try{
            AccessibilityManager manager=getSystemService(AccessibilityManager.class);
            if(manager==null)return null;
            for(AccessibilityServiceInfo info:manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)){
                if(component().equals(ComponentName.unflattenFromString(info.getId())))return true;
            }
            return false;
        }catch(RuntimeException ignored){return null;}
    }
    private static String yesNo(Boolean value){return value==null?"Não foi possível verificar":value?"Sim":"Não";}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
        int edge=dp(24);body.setPadding(edge,edge,edge,edge);body.setBackgroundColor(Color.rgb(248,245,239));
        if(Build.VERSION.SDK_INT>=30){
            getWindow().setDecorFitsSystemWindows(false);
            scroll.setOnApplyWindowInsetsListener((v,i)->{
                android.graphics.Insets bars=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                body.setPadding(edge+bars.left,edge+bars.top,edge+bars.right,edge+bars.bottom);return WindowInsets.CONSUMED;
            });
        }
        body.addView(text("Minha Agenda",30,0xff285744));
        body.addView(text("Laboratório de contato · 0.2",20,0xff243c32));
        body.addView(text("Teste local e manual. Nesta versão, primeiro confirme a conexão do serviço. Nenhum dado pessoal é enviado, salvo ou lido automaticamente.",17,0xff243c32));
        status=text("",19,0xff285744);body.addView(status);
        diagnostic=text("",16,0xff243c32);body.addView(diagnostic);
        body.addView(button("1. Abrir configurações de acessibilidade",this::settings));
        body.addView(button("Atualizar diagnóstico",this::refresh));
        probe=button("2. Testar evento local (10 segundos)",()->{
            if(!ProfileService.probe()){refresh();return;}
            new AlertDialog.Builder(this).setTitle("Teste local de evento")
                .setMessage("Este aviso gera um evento apenas da tela do laboratório. Aguarde alguns segundos e feche. Nenhuma conversa é consultada.")
                .setPositiveButton("Fechar",(d,w)->refresh()).show();
            refresh();
        });body.addView(probe);
        prepare=button("3. Preparar teste de perfil (2 minutos)",()->{
            if(!ProfileService.connected()){refresh();return;}
            new AlertDialog.Builder(this).setTitle("Autorizar um único teste?")
                .setMessage("Abra o perfil autorizado no WhatsApp comum ou Business e toque em Testar perfil. Você tem 2 minutos. Nenhuma conversa será consultada.")
                .setPositiveButton("Preparar e sair",(d,w)->{
                    if(ProfileService.arm())finish();else{refresh();new AlertDialog.Builder(this).setMessage("O vínculo foi interrompido. Atualize o diagnóstico.").setPositiveButton("OK",null).show();}
                }).setNegativeButton("Cancelar",null).show();
        });body.addView(prepare);
        body.addView(button("Cancelar teste e desativar serviço",()->{if(!ProfileService.stop())settings();refresh();}));
        body.addView(text("Informe apenas os estados do diagnóstico. Não envie nomes ou números. Desative a acessibilidade quando terminar.",15,0xff62736a));
        scroll.addView(body);setContentView(scroll);scroll.requestApplyInsets();
    }
    @Override protected void onResume(){super.onResume();handler.removeCallbacks(refreshLoop);handler.post(refreshLoop);}
    @Override protected void onPause(){handler.removeCallbacks(refreshLoop);super.onPause();}
    private void refresh(){
        if(status==null)return;
        Boolean auth=authorized(), list=listed();
        ServiceDiagnostics d=ProfileService.diagnostics;
        boolean ready=ProfileService.connected();
        status.setText(ready?"Serviço conectado — pronto para preparar":
            Boolean.TRUE.equals(auth)?"Autorizado, aguardando conexão do Android":
            Boolean.TRUE.equals(list)?"Listagem ativa, aguardando conexão":
            auth==null?"Autorização não confirmada":"Serviço não autorizado");
        diagnostic.setText("Autorização do Android: "+yesNo(auth)
            +"\nLista de serviços ativos: "+yesNo(list)
            +"\nInicialização: "+d.initialization()
            +"\nVínculo: "+d.binding()
            +"\nComunicação local: "+(ready?"Disponível":"Indisponível")
            +"\nEvento de teste: "+d.probeText()
            +(d.interrupted?"\nAndroid sinalizou interrupção nesta sessão.":""));
        probe.setEnabled(ready);prepare.setEnabled(ready);
    }
}
