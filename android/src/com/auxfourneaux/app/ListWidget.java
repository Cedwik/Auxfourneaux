package com.auxfourneaux.app;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.RemoteViews;

/** Widget « Courses » : on touche un article pour le cocher / décocher, sans ouvrir l'application. */
public class ListWidget extends AppWidgetProvider {
    static final String TOGGLE = "com.auxfourneaux.app.TOGGLE";

    @Override
    public void onUpdate(Context c, AppWidgetManager mgr, int[] ids) {
        int left = 0;
        for (Store.Item it : Store.list(c)) if (!it.done) left++;
        for (int id : ids) {
            RemoteViews rv = new RemoteViews(c.getPackageName(), R.layout.widget);
            Intent svc = new Intent(c, ListWidgetService.class).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
            svc.setData(Uri.parse(svc.toUri(Intent.URI_INTENT_SCHEME)));
            rv.setRemoteAdapter(R.id.wlist, svc);
            rv.setEmptyView(R.id.wlist, R.id.wempty);
            rv.setTextViewText(R.id.wcount, left == 0 ? "" : left + " à acheter");

            Intent t = new Intent(c, ListWidget.class).setAction(TOGGLE);
            rv.setPendingIntentTemplate(R.id.wlist, PendingIntent.getBroadcast(c, 0, t,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE));
            Intent open = new Intent(c, MainActivity.class).putExtra("tab", 2)
                    .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            rv.setOnClickPendingIntent(R.id.whead, PendingIntent.getActivity(c, 1, open,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
            mgr.updateAppWidget(id, rv);
        }
    }

    @Override
    public void onReceive(Context c, Intent i) {
        if (TOGGLE.equals(i.getAction())) {
            long id = i.getLongExtra("item", -1);
            if (id >= 0) Store.toggle(c, id); // toggle → saveList → refresh
        } else {
            super.onReceive(c, i);
        }
    }

    /** Met à jour tous les widgets après une modification de la liste. */
    static void refresh(Context c) {
        AppWidgetManager mgr = AppWidgetManager.getInstance(c);
        int[] ids = mgr.getAppWidgetIds(new ComponentName(c, ListWidget.class));
        if (ids == null || ids.length == 0) return;
        new ListWidget().onUpdate(c, mgr, ids);
        mgr.notifyAppWidgetViewDataChanged(ids, R.id.wlist);
    }
}
