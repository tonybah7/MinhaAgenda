package br.com.minhaagenda.app;
import android.content.*;
public class ReminderReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c,Intent i) { Reminders.fire(c,i.getStringExtra("id")); }
}
