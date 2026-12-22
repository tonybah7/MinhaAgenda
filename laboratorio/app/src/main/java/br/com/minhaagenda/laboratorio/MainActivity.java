package br.com.minhaagenda.laboratorio;

import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.Color;
import android.provider.Settings;
import android.view.*;
import android.widget.*;

public final class MainActivity extends Activity {
    private TextView status;
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView text(String value,int size,int color){
        TextView v=new TextView(this);v.setText(value);v.setTextSize(size);v.setTextColor(color);v.setPadding(0,dp(8),0,dp(8));return v;
    }
    private Button button(String title,Runnable action){
        Button b=new Button(this);b.setText(title);b.setAllCaps(false);b.setMinHeight(dp(56));b.setOnClickListener(v->action.run());return b;
    }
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
        body.addView(text("Laboratório de contato · 0.1",20,0xff243c32));
        body.addView(text("Um teste local e separado. Abra o perfil de um contato não salvo que você tenha autorização para testar. Nenhum dado é enviado, salvo ou lido automaticamente.",17,0xff243c32));
        status=text("",16,0xff285744);body.addView(status);
        body.addView(button("1. Abrir configurações de acessibilidade",()->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))));
        body.addView(button("2. Preparar teste manual (2 minutos)",()->{
            if(!ProfileService.connected()){
                new AlertDialog.Builder(this).setTitle("Permissão necessária").setMessage("Ative somente Agenda — teste de perfil nas configurações. A permissão permite acesso à tela, mas este teste só lê após a sua ação e apenas em perfis reconhecidos.").setPositiveButton("Abrir configurações",(d,w)->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))).setNegativeButton("Agora não",null).show();return;
            }
            new AlertDialog.Builder(this).setTitle("Autorizar um único teste?")
                .setMessage("Abra o WhatsApp comum ou Business, entre no perfil da pessoa e toque no botão flutuante Testar perfil. Você tem 2 minutos. Não use em conversas nem em dados de terceiros sem autorização.")
                .setPositiveButton("Preparar e sair",(d,w)->{ProfileService.arm();finish();})
                .setNegativeButton("Cancelar",null).show();
        }));
        body.addView(button("Cancelar teste e desativar serviço",()->{ProfileService.stop();refresh();}));
        body.addView(text("Ao terminar, feche o resultado e desative o serviço. Se a tela não for reconhecida, não será feita nenhuma leitura. Informe apenas se nome e telefone foram encontrados, sem os valores.",15,0xff62736a));
        scroll.addView(body);setContentView(scroll);scroll.requestApplyInsets();
    }
    @Override protected void onResume(){super.onResume();refresh();}
    private void refresh(){if(status!=null)status.setText(ProfileService.connected()?"Serviço ativo — pronto para preparar":"Serviço desativado");}
}
