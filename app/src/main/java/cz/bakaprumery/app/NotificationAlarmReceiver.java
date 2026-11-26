package cz.bakaprumery.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Budík kontroly oznámení (setAndAllowWhileIdle – zazvoní i v režimu Doze) a obnova plánu
 * po restartu telefonu. Samotnou kontrolu spustí jako expedited job, který má vlastní kvótu
 * a Android ho neodkládá do oken údržby jako běžné úlohy.
 */
public class NotificationAlarmReceiver extends BroadcastReceiver {
    static final String ACTION_CHECK = "cz.bakaprumery.app.action.NOTIFICATION_CHECK";

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_CHECK.equals(action)) {
            NotificationJobService.onAlarm(context);
        } else if (Intent.ACTION_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
            // Budíky Android po restartu ani po aktualizaci aplikace nezachovává.
            NotificationJobService.ensureScheduled(context);
        }
    }
}
