package br.com.minhaagenda.app;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import org.json.*;
import java.time.*;
import java.util.*;

final class Reminders {
    static final String PREFS = "minha_agenda";
    static final String CHANNEL = "atendimentos";
    static final String DEFAULT = "{\"version\":1,\"clients\":[],\"appointments\":[],\"lead\":10}";
    static android.content.SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
    static JSONObject data(Context c) {
        try { return new JSONObject(prefs(c).getString("data", DEFAULT)); }
        catch (JSONException e) { throw new IllegalStateException(e); }
    }
    static long start(JSONObject a) {
        return LocalDateTime.parse(a.optString("date") + "T" + a.optString("time"))
            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }
    static int lead(JSONObject data) { return Math.max(1, Math.min(60, data.optInt("lead",10))); }
    static boolean active(JSONObject a) { return "scheduled".equals(a.optString("status")); }
    static boolean exact(Context c) {
        return Build.VERSION.SDK_INT < 31 || c.getSystemService(AlarmManager.class).canScheduleExactAlarms();
    }
    static boolean permitted(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        NotificationChannel ch = nm.getNotificationChannel(CHANNEL);
        return (Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
                && nm.areNotificationsEnabled() && (ch == null || ch.getImportance() != NotificationManager.IMPORTANCE_NONE);
    }
    static void channel(Context c) {
        NotificationChannel ch = new NotificationChannel(CHANNEL,"Lembretes de atendimento",NotificationManager.IMPORTANCE_HIGH);
        ch.setDescription("Avisos antes dos horários agendados");
        ch.enableVibration(true);
        ch.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);
        c.getSystemService(NotificationManager.class).createNotificationChannel(ch);
    }
    static PendingIntent alarm(Context c, String id, int flags) {
        Intent i = new Intent(c, ReminderReceiver.class).setData(Uri.parse("minhaagenda://lembrete/" + id)).putExtra("id",id);
        return PendingIntent.getBroadcast(c,0,i,flags | PendingIntent.FLAG_IMMUTABLE);
    }
    static String token(JSONObject a, int lead) {
        return a.optString("id")+"|"+a.optString("date")+"|"+a.optString("time")+"|"+lead;
    }
    static synchronized void reschedule(Context c) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        JSONObject d = data(c);
        JSONArray a = d.optJSONArray("appointments");
        Set<String> old = new HashSet<>(prefs(c).getStringSet("alarmIds", Collections.emptySet()));
        Set<String> fresh = new HashSet<>();
        Set<String> fired = new HashSet<>(prefs(c).getStringSet("fired", Collections.emptySet()));
        Set<String> validTokens = new HashSet<>();
        if (a == null) return;
        int lead = lead(d);
        long now = System.currentTimeMillis();
        for(int k=0;k<a.length();k++) {
            JSONObject item=a.optJSONObject(k);
            if(item==null || !active(item)) continue;
            try {
                String id=item.getString("id"), token=token(item,lead);
                long at=start(item);
                if(at<=now) continue;
                validTokens.add(token);
                if(fired.contains(token)) continue;
                long when=Math.max(now+500,at-lead*60_000L);
                PendingIntent p=alarm(c,id,PendingIntent.FLAG_UPDATE_CURRENT);
                try {
                    if(exact(c)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,when,p);
                    else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,when,p);
                } catch(SecurityException e) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,when,p); }
                fresh.add(id);
            } catch(Exception ignored) { }
        }
        for(String id:old) if(!fresh.contains(id)) {
            PendingIntent p=alarm(c,id,PendingIntent.FLAG_NO_CREATE);
            if(p!=null) { am.cancel(p); p.cancel(); }
        }
        fired.retainAll(validTokens);
        prefs(c).edit().putStringSet("alarmIds",fresh).putStringSet("fired",fired).commit();
    }
    static JSONObject appointment(JSONObject d,String id) {
        JSONArray list=d.optJSONArray("appointments");
        if(list==null) return null;
        for(int i=0;i<list.length();i++) { JSONObject x=list.optJSONObject(i); if(x!=null&&id.equals(x.optString("id"))) return x; }
        return null;
    }
    static String name(JSONObject d, JSONObject a) {
        JSONArray list=d.optJSONArray("clients");
        if(list!=null) for(int i=0;i<list.length();i++) {
            JSONObject cl=list.optJSONObject(i);
            if(cl!=null&&cl.optString("id").equals(a.optString("clientId"))) return cl.optString("name","Cliente");
        }
        return "Cliente";
    }
    static synchronized void fire(Context c,String id) {
        if(id==null) return;
        JSONObject d=data(c), a=appointment(d,id);
        if(a==null||!active(a)) return;
        try {
            long now=System.currentTimeMillis(), at=start(a);
            if(at<=now) return;
            int lead=lead(d);
            if(now+1000<at-lead*60_000L) { reschedule(c); return; }
            channel(c);
            if(!permitted(c)) return;
            String token=token(a,lead);
            Set<String> fired=new HashSet<>(prefs(c).getStringSet("fired",Collections.emptySet()));
            if(fired.contains(token)) return;
            long mins=Math.max(1,(at-now+59_999)/60_000);
            Intent main=new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .setData(Uri.parse("minhaagenda://atendimento/"+id)).putExtra("appointment",id);
            PendingIntent open=PendingIntent.getActivity(c,0,main,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            Notification.Builder n=new Notification.Builder(c,CHANNEL)
                .setSmallIcon(R.drawable.ic_bell).setContentTitle("Atendimento em "+mins+" min")
                .setContentText(name(d,a)+" • "+a.optString("time"))
                .setContentIntent(open).setAutoCancel(true).setCategory(Notification.CATEGORY_REMINDER)
                .setVisibility(Notification.VISIBILITY_PRIVATE);
            c.getSystemService(NotificationManager.class).notify(id,1,n.build());
            fired.add(token);
            prefs(c).edit().putStringSet("fired",fired).commit();
        } catch(Exception ignored) { }
    }
}
