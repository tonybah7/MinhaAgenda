package br.com.minhaagenda.app;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.Intent;
import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Bitmap;
import android.hardware.HardwareBuffer;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import java.util.ArrayList;
import java.util.List;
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
    private String pkg="", activity="", target="";
    private boolean targetSeen=false;
    private static String lastStatus="Nenhuma tentativa nesta sessão.";
    private int windowId=-1, epoch=0;
    private View overlay;
    private TextView profileWarning;
    private OcrAttempt activeOcr;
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
    static boolean arm(String target){
        if(!connected()||!ProfileRules.whatsapp(target))return false;
        instance.begin(target);return true;
    }
    static String status(){return lastStatus;}
    static void cancelImport(){if(instance!=null)instance.reset();}
    static void afterLaunch(){
        if(instance==null)return;
        ProfileImportService service=instance;
        final int token=service.epoch;
        service.handler.postDelayed(()->{
            // User explicitly chose and launched WhatsApp. Display the control even
            // if the OS did not deliver a window event. The tap still requires a
            // confirmed individual-profile window before any text is inspected.
            if(service.armed&&service.epoch==token&&service.overlay==null&&(!service.targetSeen||service.pkg.equals(service.target)))service.showButton();
        },600);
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
    private void begin(String selected){
        pending=null;reset();target=selected;armed=true;
        lastStatus="Aguardando a abertura do WhatsApp.";

    }
    private void reset(){
        epoch++;armed=false;reading=false;showingResult=false;
        if(activeOcr!=null){activeOcr.discard();activeOcr=null;}
        pkg="";activity="";target="";targetSeen=false;windowId=-1;
        removeOverlay();
    }
    // Preserve the explicit session, but clear all transient results when leaving the profile.
    private void rearm(boolean visible){
        epoch++;armed=true;reading=false;showingResult=false;
        if(activeOcr!=null){activeOcr.discard();activeOcr=null;}
        removeOverlay();
        if(visible&&target.equals(pkg))showButton();
    }
    private void retryProfile(){
        rearm(true);
        showProfileWarning();
    }
    private void removeOverlay(){
        profileWarning=null;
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
            if(targetSeen&&MainActivity.class.getName().contentEquals(event.getClassName()==null?"":event.getClassName())){rearm(false);pkg="";activity="";windowId=-1;}
            return;
        }
        int w=event.getWindowId();
        String c=event.getClassName()==null?"":event.getClassName().toString();
        if(!p.equals(target)){
            if(reading||showingResult)rearm(false);
            // During the transition from the agenda, do not cancel the explicit
            // launch fallback. Once WhatsApp is observed, hide when leaving it.
            pkg="";activity="";windowId=-1;
            if(targetSeen||overlay!=null)removeOverlay();
            return;
        }
        targetSeen=true;
        if(reading||showingResult){
            if(!p.equals(pkg)||w!=windowId||(!c.equals(activity)&&c.startsWith("com.whatsapp.")))rearm(false);
            else return;
        }
        if(!p.equals(pkg)||w!=windowId||c.startsWith("com.whatsapp."))activity=c;
        pkg=p;windowId=w;
        if(overlay==null)showButton();
        else if(profileWarning!=null&&ProfileRules.profile(pkg,activity))profileWarning.setVisibility(View.GONE);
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
        try{
            View content=p;
            if(result){
                ScrollView scroller=new ScrollView(this);
                scroller.setFillViewport(false);
                scroller.addView(p);
                content=scroller;
                p.measure(View.MeasureSpec.makeMeasureSpec(params.width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
                params.height=Math.min(p.getMeasuredHeight(),Math.max(dp(160),getResources().getDisplayMetrics().heightPixels/2));
            }
            getSystemService(WindowManager.class).addView(content,params);overlay=content;
            lastStatus=result?"Resultado exibido.":"Botão flutuante exibido.";
        }catch(RuntimeException ignored){
            lastStatus="O Android não permitiu exibir o botão flutuante.";
            Toast.makeText(this,lastStatus,Toast.LENGTH_LONG).show();
            reset();
        }
    }
    private void showButton(){
        // The warning and the control are one window: the warning cannot be hidden behind it.
        LinearLayout stack=new LinearLayout(this);
        stack.setOrientation(LinearLayout.VERTICAL);
        stack.setGravity(Gravity.END);
        TextView warning=new TextView(this);
        warning.setText("Abra o perfil da cliente no WhatsApp e toque em Importar contato.");
        warning.setTextSize(15);
        warning.setTextColor(0xff382707);
        warning.setPadding(dp(12),dp(10),dp(12),dp(10));
        warning.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        GradientDrawable bg=new GradientDrawable();bg.setColor(0xffffedb3);bg.setCornerRadius(dp(14));
        bg.setStroke(dp(1),0xffd2a235);warning.setBackground(bg);
        int width=Math.min(dp(270),Math.max(dp(100),getResources().getDisplayMetrics().widthPixels-dp(32)));
        LinearLayout.LayoutParams notice=new LinearLayout.LayoutParams(width,WindowManager.LayoutParams.WRAP_CONTENT);
        notice.bottomMargin=dp(8);
        stack.addView(warning,notice);warning.setVisibility(View.GONE);
        LinearLayout p=panel();p.addView(label("Minha Agenda",13));
        p.addView(action("Importar contato",this::readOnce));
        p.addView(action("Cancelar",this::reset));
        stack.addView(p,new LinearLayout.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.WRAP_CONTENT));
        addOverlay(stack,false);
        if(overlay!=null)profileWarning=warning;
    }
    private void showProfileWarning(){
        if(profileWarning==null&&armed&&target.equals(pkg))showButton();
        if(profileWarning!=null)profileWarning.setVisibility(View.VISIBLE);
    }
    private void readOnce(){
        if(!armed)return;
        if(!ProfileRules.whatsapp(pkg)||!pkg.equals(target)||!ProfileRules.profile(pkg,activity)){
            showProfileWarning();
            return;
        }
        String expectedPackage=pkg,expectedClass=activity;int expectedWindow=windowId,token=epoch;
        armed=false;reading=true;removeOverlay();
        // Remove the touchable overlay before requesting the active window.
        handler.postDelayed(()->{
            if(!reading||epoch!=token)return;
            if(!ProfileRules.profile(expectedPackage,expectedClass)){
                retryProfile();return;
            }
            AccessibilityNodeInfo root=null;
            ProfileRules.Result result=new ProfileRules.Result();
            boolean handingOff=false;
            try{
                root=Build.VERSION.SDK_INT>=33?getRootInActiveWindow(0):getRootInActiveWindow();
                if(root==null||!expectedPackage.contentEquals(root.getPackageName())||root.getWindowId()!=expectedWindow
                    ||!expectedPackage.equals(pkg)||!expectedClass.equals(activity)){
                    retryProfile();return;
                }
                // Only visit visible nodes of a verified individual profile.
                // Below the header, only explicit phone fields are eligible.
                // No credential, message, conversation, description or hidden text is read.
                Rect bounds=new Rect();root.getBoundsInScreen(bounds);
                if(bounds.isEmpty()){retryProfile();return;}
                int bottom=bounds.top+(int)(bounds.height()*0.55);
                collect(root,bounds,bottom,0,new int[]{180},result);
                if(result.singleName()==null||result.singlePhone()==null){
                    if(Build.VERSION.SDK_INT>=34){
                        handingOff=true;
                        OcrAttempt attempt=new OcrAttempt(expectedPackage,expectedClass,expectedWindow,token,result);
                        activeOcr=attempt;attempt.start();
                    }else showResult("Confira os dados. OCR requer Android 14 ou superior.",result);
                }else showResult("Confira os dados reconhecidos.",result);
            }catch(RuntimeException ignored){showResult("Não foi possível ler o perfil.",null);}
            finally{if(root!=null)root.recycle();if(!handingOff)result.clear();}
        },220);
    }
    /** Capture only the verified application window, never the whole display.
     * The OCR engine receives only the upper profile header in memory.
     */
    private final class OcrAttempt {
        final String expectedPackage,expectedClass;
        final int expectedWindow,token;
        final ProfileRules.Result result;
        boolean done=false;
        final Runnable timeout=()->finish("OCR demorou demais. Confira os dados disponíveis.");
        OcrAttempt(String p,String c,int w,int t,ProfileRules.Result r){
            expectedPackage=p;expectedClass=c;expectedWindow=w;token=t;result=r;
        }
        boolean current(){
            return !done&&reading&&epoch==token&&expectedWindow==windowId
                &&expectedPackage.equals(pkg)&&expectedPackage.equals(target)
                &&expectedClass.equals(activity)&&ProfileRules.profile(pkg,activity);
        }
        boolean verified(){
            if(!current())return false;
            AccessibilityNodeInfo currentRoot=null;
            try{
                currentRoot=getRootInActiveWindow();
                return currentRoot!=null&&expectedPackage.contentEquals(currentRoot.getPackageName())
                    &&currentRoot.getWindowId()==expectedWindow;
            }catch(RuntimeException ignored){return false;}
            finally{if(currentRoot!=null)currentRoot.recycle();}
        }
        void discard(){
            if(done)return;
            done=true;handler.removeCallbacks(timeout);result.clear();
        }
        void finish(String message){
            if(done)return;
            boolean valid=verified();done=true;handler.removeCallbacks(timeout);
            if(activeOcr==this)activeOcr=null;
            try{if(valid)showResult(message,result);else if(reading&&epoch==token)retryProfile();}
            finally{result.clear();}
        }
        void start(){
            if(Build.VERSION.SDK_INT<34||!verified()){finish("OCR indisponível. Confira os dados.");return;}
            try{
                AccessibilityServiceInfo info=getServiceInfo();
                if(info==null||(info.getCapabilities()&AccessibilityServiceInfo.CAPABILITY_CAN_TAKE_SCREENSHOT)==0){
                    finish("OCR não autorizado. Confira os dados disponíveis.");return;
                }
                handler.postDelayed(timeout,15000);
                takeScreenshotOfWindow(expectedWindow,getMainExecutor(),new TakeScreenshotCallback(){
                    @Override public void onSuccess(ScreenshotResult shot){process(shot);}
                    @Override public void onFailure(int code){
                        finish("Captura indisponível ou protegida pelo Android. Confira os dados disponíveis.");
                    }
                });
            }catch(RuntimeException ignored){finish("OCR indisponível. Confira os dados disponíveis.");}
        }
        void process(ScreenshotResult shot){
            Bitmap hardware=null,full=null,crop=null;
            try(HardwareBuffer buffer=shot.getHardwareBuffer()){
                // Recheck the profile after the asynchronous capture, before using pixels.
                if(!verified()){finish("Perfil mudou.");return;}
                hardware=Bitmap.wrapHardwareBuffer(buffer,shot.getColorSpace());
                if(hardware==null)throw new IllegalStateException();
                int width=hardware.getWidth(),height=hardware.getHeight();
                if(width<100||height<100||(long)width*height>16000000L)throw new IllegalStateException();
                // Window-specific pixels; never pass lower profile content to the OCR engine.
                full=hardware.copy(Bitmap.Config.ARGB_8888,false);
                if(full==null)throw new IllegalStateException();
                int header=Math.max(1,(int)(height*0.55));
                crop=Bitmap.createBitmap(full,0,0,width,header);
            }catch(RuntimeException|OutOfMemoryError ignored){
                if(crop!=null)crop.recycle();
                finish("OCR indisponível. Confira os dados disponíveis.");
                return;
            }finally{
                if(full!=null&&full!=crop)full.recycle();
                if(hardware!=null)hardware.recycle();
            }
            if(!verified()){crop.recycle();finish("Perfil mudou.");return;}
            recognize(crop);
        }
        void recognize(Bitmap crop){
            TextRecognizer recognizer=null;
            try{
                recognizer=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
                final TextRecognizer client=recognizer;
                final int width=crop.getWidth(),height=crop.getHeight();
                client.process(InputImage.fromBitmap(crop,0)).addOnCompleteListener(getMainExecutor(),task->{
                    try{
                        if(!verified()){finish("Perfil mudou.");return;}
                        if(!task.isSuccessful()){finish("OCR indisponível. Confira os dados disponíveis.");return;}
                        List<ProfileOcrRules.Line> lines=new ArrayList<>();
                        boolean tooMany=false;
                        for(Text.TextBlock block:task.getResult().getTextBlocks()){
                            for(Text.Line line:block.getLines()){
                                if(lines.size()>=100){tooMany=true;break;}
                                Rect box=line.getBoundingBox();
                                if(box!=null)lines.add(new ProfileOcrRules.Line(line.getText(),box.left,box.top,box.right,box.bottom));
                            }
                            if(tooMany)break;
                        }
                        if(!tooMany)ProfileOcrRules.complement(result,lines,width,height);
                        lines.clear();
                        finish("Confira os dados reconhecidos por acessibilidade e OCR.");
                    }catch(RuntimeException ignored){finish("OCR indisponível. Confira os dados disponíveis.");}
                    finally{crop.recycle();client.close();}
                });
            }catch(RuntimeException|OutOfMemoryError ignored){
                crop.recycle();if(recognizer!=null)recognizer.close();
                finish("OCR indisponível. Confira os dados disponíveis.");
            }
        }
    }
    private void collect(AccessibilityNodeInfo node,Rect rootBounds,int bottom,int depth,int[] remaining,ProfileRules.Result result){
        if(depth>14||remaining[0]--<=0||!node.isVisibleToUser())return;
        Rect r=new Rect();node.getBoundsInScreen(r);
        if(!Rect.intersects(r,rootBounds))return;
        String id=node.getViewIdResourceName();
        String simple=ProfileRules.id(id);
        // Be conservative: do not recurse into lists, messages, status/about or editable fields.
        if(node.isEditable()||node.isPassword()||simple.contains("message")||simple.contains("conversation")
            ||simple.contains("status")||simple.contains("about")||simple.contains("chat_list")
            ||simple.contains("media")||simple.contains("group"))return;
        CharSequence clazz=node.getClassName();
        boolean leaf=clazz!=null&&"android.widget.TextView".contentEquals(clazz)&&node.getChildCount()==0;
        boolean candidate=ProfileRules.phoneId(id)||(r.bottom<=bottom&&(ProfileRules.nameId(id)||leaf));
        if(candidate&&rootBounds.contains(r)){
            CharSequence t=node.getText();
            if(t!=null&&t.length()<=100)result.add(id,t.toString());
        }
        for(int i=0;i<node.getChildCount()&&remaining[0]>0;i++){
            AccessibilityNodeInfo child=node.getChild(i);
            if(child!=null)try{collect(child,rootBounds,bottom,depth+1,remaining,result);}finally{child.recycle();}
        }
    }
    private void showResult(String message,ProfileRules.Result result){
        if(!reading)return;
        final String name=result==null?null:result.singleName(),phone=result==null?null:result.singlePhone();
        if(name==null&&phone!=null&&checkSelfPermission(Manifest.permission.READ_CONTACTS)==PackageManager.PERMISSION_GRANTED){
            final int token=epoch;
            // Only this confirmed profile's exact number is queried, off the UI thread.
            // Invalidate on navigation, cancellation, or a new attempt.
            Runnable fallback=()->{if(reading&&epoch==token)showFinal(null,phone);};
            handler.postDelayed(fallback,5000);
            new Thread(()->{
                String saved=SavedContactLookup.findName(this,phone);
                handler.post(()->{
                    handler.removeCallbacks(fallback);
                    if(reading&&epoch==token)showFinal(saved,phone);
                });
            },"agenda-contact-name").start();
        }else showFinal(name,phone);
    }
    private void showFinal(String name,String phone){
        if(!reading)return;
        // Verify the original individual profile remains in the foreground.
        AccessibilityNodeInfo root=null;
        try{
            root=getRootInActiveWindow();
            if(root==null||!target.contentEquals(root.getPackageName())||root.getWindowId()!=windowId||!ProfileRules.profile(pkg,activity)){
                retryProfile();return;
            }
        }catch(RuntimeException ignored){retryProfile();return;}
        finally{if(root!=null)root.recycle();}
        reading=false;showingResult=true;
        LinearLayout p=panel();
        TextView title=label(name==null?"Nome não encontrado":name,20);
        title.setTypeface(null,android.graphics.Typeface.BOLD);
        p.addView(title);
        p.addView(label(phone==null?"WhatsApp não encontrado":phone,17));
        p.addView(action("Agendar cliente",()->openAgenda(name,phone)));
        p.addView(action("Cancelar",this::reset));addOverlay(p,true);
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
    @Override public void onInterrupt(){
        diagnostics.interrupted=true;
        // No audible feedback is in progress. Do not discard the explicitly
        // armed session simply because another accessibility feedback interrupted.
        if(reading||showingResult){rearm(false);pkg="";activity="";windowId=-1;}
    }
    private void disconnected(){
        reset();pending=null;
        if(instance==this||instance==null){instance=null;diagnostics.disconnected();}
    }
    @Override public boolean onUnbind(android.content.Intent intent){disconnected();return super.onUnbind(intent);}
    @Override public void onDestroy(){disconnected();super.onDestroy();}
}
