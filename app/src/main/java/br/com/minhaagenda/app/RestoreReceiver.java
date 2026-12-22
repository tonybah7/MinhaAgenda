package br.com.minhaagenda.app;
import android.content.*;
public class RestoreReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c,Intent i) { Reminders.channel(c); Reminders.reschedule(c); }
}
