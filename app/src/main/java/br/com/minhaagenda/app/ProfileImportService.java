package br.com.minhaagenda.app;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.view.accessibility.*;
import android.widget.*;

public final class ProfileImportService extends AccessibilityService {
    private static ProfileImportService instance;
    static final ServiceDiagnostics diagnostics=new ServiceDiagnostics();
    private final Handler handler=new Handler(Looper.getMainLooper());
    private boolean armed=false, reading=false, showingResult=false;
    private String pkg="", activity="";
    private int windowId=-1, epoch=0;
    private View overlay;
    private final Runnable expiry=()->reset();
    private static Imported pending;
    static final class Imported {
        final String name, phone;
        final long expires=SystemClock.elapsedRealtime()+45000;
        Imported(String n,String p){name=n==null?"":n;phone=p==null?"":p;}
    }
    static Imported takePending(){
        Imported value=pending;pending=null;
        return value!=null&&SystemClock.elapsedRealtime()<value.expires?value:null;
    }
    static boolean connected(){return instance!=null&&diagnostics.ready();}
    static boolean arm(){
        if(!connected())return false;
        instance.begin();return true;
    }
    static boolean stop(){
        if(instance==null)return false;
        pending=null;instance.reset();instance.disableSelf();return true;
    }
    @Override public void onCreate(){
        super.onCreate();
        diagnostics.created();
    }
    @Override protected void onServiceConnected(){
        super.onServiceConnected();
        instance=this;
        reset();
        boolean valid=false;
        try{
            AccessibilityServiceInfo info=getServiceInfo();
            if(info!=null){
                // Explicitly retain the minimal event subscription declared in XML.
                info.eventTypes=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED;
                info.feedbackType=AccessibilityServiceInfo.FEEDBACK_GENERIC;
                info.flags|=AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
                setServiceInfo(info);
                valid=(info.getCapabilities()&AccessibilityServiceInfo.CAPABILITY_CAN_RETRIEVE_WINDOW_CONTENT)!=0;
            }
        }catch(RuntimeException ignored){ /* status only, no logs */ }
        diagnostics.connected(valid);
    }
    private void begin(){
        pending=null;reset();armed=true;handler.postDelayed(expiry,120000);
    }
    private void reset(){
        epoch++;armed=false;reading=false;showingResult=false;pkg="";activity="";windowId=-1;
        handler.removeCallbacks(expiry);removeOverlay();
    }
    private void removeOverlay(){
        if(overlay!=null){
            if(overlay instanceof ViewGroup)((ViewGroup)overlay).removeAllViews();
            try{getSystemService(WindowManager.class).removeView(overlay);}catch(RuntimeException ignored){}
            overlay=null;
        }
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent event){
        // Never read event text, event source or window nodes here. The sole
        // event subscription tracks window identity only during an armed test.
        if(event.getEventType()!=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)return;
        if(!armed&&!reading&&!showingResult)return;
        String p=event.getPackageName()==null?"":event.getPackageName().toString();
        if(p.equals(getPackageName())){
            // The agenda itself is not a target; our overlay events alone are ignored.
            if(MainActivity.class.getName().contentEquals(event.getClassName()==null?"":event.getClassName()))reset();
            return;
        }
        int w=event.getWindowId();
        String c=event.getClassName()==null?"":event.getClassName().toString();
        if(!ProfileRules.whatsapp(p)){
            if(reading||showingResult){reset();return;}
            pkg="";activity="";windowId=-1;removeOverlay();return;
        }
        if(reading||showingResult){
            if(!p.equals(pkg)||w!=windowId||(!c.equals(activity)&&c.startsWith("com.whatsapp.")))reset();
            return;
        }
        if(!p.equals(pkg)||w!=windowId||c.startsWith("com.whatsapp."))activity=c;
        pkg=p;windowId=w;
        if(overlay==null)showButton();
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private LinearLayout panel(){
        LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(14),dp(10),dp(14),dp(10));
        GradientDrawable bg=new GradientDrawable();bg.setColor(0xff285744);bg.setCornerRadius(dp(18));
        l.setBackground(bg);return l;
    }
    private TextView label(String s,int size){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(Color.WHITE);
        t.setPadding(dp(4),dp(5),dp(4),dp(5));return t;
    }
    private Button action(String title,Runnable run){
        Button b=new Button(this);b.setText(title);b.setAllCaps(false);b.setOnClickListener(v->run.run());return b;
    }
    private void addOverlay(LinearLayout p,boolean result){
        removeOverlay();
        WindowManager.LayoutParams params=new WindowManager.LayoutParams(
            result?Math.min(dp(320),getResources().getDisplayMetrics().widthPixels-dp(32)):WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL|WindowManager.LayoutParams.FLAG_SECURE,
            PixelFormat.TRANSLUCENT);
        params.gravity=Gravity.BOTTOM|Gravity.END;params.x=dp(16);params.y=dp(72);
        try{getSystemService(WindowManager.class).addView(p,params);overlay=p;}
        catch(RuntimeException ignored){reset();}
    }
    private void showButton(){
        LinearLayout p=panel();p.addView(label("Minha Agenda",13));
        p.addView(action("Importar contato",this::readOnce));
        p.addView(action("Cancelar",this::reset));addOverlay(p,false);
    }
    private void readOnce(){
        if(!armed||!ProfileRules.whatsapp(pkg))return;
        String expectedPackage=pkg,expectedClass=activity;int expectedWindow=windowId,token=epoch;
        armed=false;reading=true;removeOverlay();handler.removeCallbacks(expiry);
        // Remove the touchable overlay before requesting the active window.
        handler.postDelayed(()->{
            if(!reading||epoch!=token)return;
            if(!ProfileRules.profile(expectedPackage,expectedClass)){
                showResult("Tela de perfil não reconhecida. Nenhum texto lido.",null);return;
            }
            AccessibilityNodeInfo root=null;
            ProfileRules.Result result=new ProfileRules.Result();
            try{
                root=Build.VERSION.SDK_INT>=33?getRootInActiveWindow(0):getRootInActiveWindow();
                if(root==null||!expectedPackage.contentEquals(root.getPackageName())||root.getWindowId()!=expectedWindow
                    ||!expectedPackage.equals(pkg)||!expectedClass.equals(activity)){
                    showResult("Janela mudou ou está indisponível. Nenhum texto lido.",null);return;
                }
                // Only visit visible nodes in the upper part of a verified contact profile.
                // No credential, message, conversation, description or hidden text is read.
                Rect bounds=new Rect();root.getBoundsInScreen(bounds);
                if(bounds.isEmpty()){showResult("Perfil sem área visível.",null);return;}
                int bottom=bounds.top+(int)(bounds.height()*0.55);
                collect(root,bounds,bottom,0,new int[]{120},result);
                showResult("Confira os dados reconhecidos.",result);
            }catch(RuntimeException ignored){showResult("Não foi possível ler o perfil.",null);}
            finally{if(root!=null)root.recycle();result.clear();}
        },220);
    }
    private void collect(AccessibilityNodeInfo node,Rect rootBounds,int bottom,int depth,int[] remaining,ProfileRules.Result result){
        if(depth>14||remaining[0]--<=0||!node.isVisibleToUser())return;
        Rect r=new Rect();node.getBoundsInScreen(r);
        if(r.top>=bottom||!Rect.intersects(r,rootBounds))return;
        String id=node.getViewIdResourceName();
        String simple=ProfileRules.id(id);
        // Be conservative: do not recurse into lists, messages, status/about or editable fields.
        if(node.isEditable()||node.isPassword()||simple.contains("message")||simple.contains("conversation")
            ||simple.contains("status")||simple.contains("about")||simple.contains("chat_list")
            ||simple.contains("media")||simple.contains("group"))return;
        CharSequence clazz=node.getClassName();
        boolean candidate=ProfileRules.nameId(id)||ProfileRules.phoneId(id)
            ||(clazz!=null&&"android.widget.TextView".contentEquals(clazz)&&node.getChildCount()==0);
        if(candidate&&r.bottom<=bottom){
            CharSequence t=node.getText();
            if(t!=null&&t.length()<=100)result.add(id,t.toString());
        }
        for(int i=0;i<node.getChildCount()&&remaining[0]>0;i++){
            AccessibilityNodeInfo child=node.getChild(i);
            if(child!=null)try{collect(child,rootBounds,bottom,depth+1,remaining,result);}finally{child.recycle();}
        }
    }
    private void showResult(String message,ProfileRules.Result result){
        if(!reading)return;reading=false;showingResult=true;
        LinearLayout p=panel();p.addView(label("Resultado local",20));p.addView(label(message,14));
        if(result!=null){
            p.addView(label("Nome: "+result.nameState(),16));
            if(result.singleName()!=null)p.addView(label(result.singleName(),17));
            p.addView(label("Telefone: "+result.phoneState(),16));
            if(result.singlePhone()!=null)p.addView(label(result.singlePhone(),17));
        }
        String name=result==null?null:result.singleName(),phone=result==null?null:result.singlePhone();
        p.addView(label("Nada será salvo sem sua confirmação na agenda.",13));
        p.addView(action(name==null&&phone==null?"Preencher manualmente":"Agendar cliente",()->openAgenda(name,phone)));
        p.addView(action("Cancelar",this::reset));addOverlay(p,true);
        handler.postDelayed(expiry,45000);
    }
    private void openAgenda(String name,String phone){
        reset();
        Imported value=new Imported(name,phone);pending=value;
        handler.postDelayed(()->{if(pending!=null&&SystemClock.elapsedRealtime()>=pending.expires)pending=null;},45000);
        try{
            startActivity(new Intent(this,MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP));
        }catch(RuntimeException ignored){
            Toast.makeText(this,"Abra a Minha Agenda para continuar.",Toast.LENGTH_LONG).show();
        }
    }
    @Override public void onInterrupt(){diagnostics.interrupted=true;reset();}
    private void disconnected(){
        reset();pending=null;
        if(instance==this||instance==null){instance=null;diagnostics.disconnected();}
    }
    @Override public boolean onUnbind(android.content.Intent intent){disconnected();return super.onUnbind(intent);}
    @Override public void onDestroy(){disconnected();super.onDestroy();}
}
