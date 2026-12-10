package com.auxfourneaux.app;

import android.content.Context;
import android.content.Intent;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.StrikethroughSpan;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;

import java.util.ArrayList;
import java.util.List;

/** Fournit les lignes du widget « Courses ». */
public class ListWidgetService extends RemoteViewsService {
    @Override
    public RemoteViewsFactory onGetViewFactory(Intent intent) { return new Factory(getApplicationContext()); }

    static class Factory implements RemoteViewsFactory {
        private final Context c;
        private List<Store.Item> items = new ArrayList<>();

        Factory(Context c) { this.c = c; }

        public void onCreate() { }
        public void onDataSetChanged() { items = Store.sorted(Store.list(c)); }
        public void onDestroy() { }
        public int getCount() { return items.size(); }

        public RemoteViews getViewAt(int pos) {
            RemoteViews rv = new RemoteViews(c.getPackageName(), R.layout.widget_item);
            if (pos >= items.size()) return rv;
            Store.Item it = items.get(pos);
            String label = Qty.display(it.ing);
            rv.setTextViewText(R.id.wbox, it.done ? "✓" : "");
            rv.setInt(R.id.wbox, "setBackgroundResource", it.done ? R.drawable.box_on : R.drawable.box_off);
            if (it.done) {
                SpannableString s = new SpannableString(label);
                s.setSpan(new StrikethroughSpan(), 0, label.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                rv.setTextViewText(R.id.wtext, s);
            } else {
                rv.setTextViewText(R.id.wtext, label);
            }
            rv.setTextColor(R.id.wtext, it.done ? Ui.SUB : Ui.TXT);
            rv.setOnClickFillInIntent(R.id.wrow, new Intent().putExtra("item", it.id));
            return rv;
        }

        public RemoteViews getLoadingView() { return null; }
        public int getViewTypeCount() { return 1; }
        public long getItemId(int pos) { return pos < items.size() ? items.get(pos).id : pos; }
        public boolean hasStableIds() { return true; }
    }
}
