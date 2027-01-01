package com.barirhisab.khata;

import android.app.*;
import android.content.*;
import java.text.SimpleDateFormat;
import java.util.*;

/** রাত ৯টায় মনে করানো, যদি আজকের দৈনিক ভাড়া লেখা না হয়ে থাকে। */
public class Remind extends BroadcastReceiver {
  static SharedPreferences prefs(Context c) { return c.getSharedPreferences("app", Context.MODE_PRIVATE); }

  static void schedule(Context c) {
    PendingIntent p = PendingIntent.getBroadcast(c, 9, new Intent(c, Remind.class).setAction("remind"), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    AlarmManager m = c.getSystemService(AlarmManager.class);
    if (!prefs(c).getBoolean("remind", false)) { m.cancel(p); return; }
    Calendar t = Calendar.getInstance();
    t.set(Calendar.HOUR_OF_DAY, 21); t.set(Calendar.MINUTE, 0); t.set(Calendar.SECOND, 0);
    if (t.getTimeInMillis() <= System.currentTimeMillis() + 1000) t.add(Calendar.DATE, 1);
    m.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t.getTimeInMillis(), p);
  }

  @Override public void onReceive(Context c, Intent i) {
    schedule(c);
    if (!"remind".equals(i.getAction()) || !prefs(c).getBoolean("remind", false)) return;
    if (new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date()).equals(prefs(c).getString("wrote", ""))) return;
    NotificationManager n = c.getSystemService(NotificationManager.class);
    n.createNotificationChannel(new NotificationChannel("remind", "ভাড়া লেখার কথা মনে করানো", NotificationManager.IMPORTANCE_DEFAULT));
    n.notify(1, new Notification.Builder(c, "remind").setSmallIcon(R.drawable.note).setColor(0xffb4121f).setAutoCancel(true)
        .setContentTitle("আজকের রিকশা ভাড়া লেখা হয়নি").setContentText("টাকা দিয়েছে, নাকি চালায়নি? চেপে লিখে রাখুন।")
        .setContentIntent(PendingIntent.getActivity(c, 1, new Intent(c, Main.class), PendingIntent.FLAG_IMMUTABLE)).build());
  }
}
