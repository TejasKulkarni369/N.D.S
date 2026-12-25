package com.example.nds;

import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;

public class WidgetUpdater {

    @SuppressWarnings("unchecked")
    private static final Class<? extends NdsWidget>[] ALL = new Class[]{
            ScreenTimeWidget.class, TasksWidget.class, ScheduleWidget.class,
            FocusWidget.class, AppTimeWidget.class
    };

    // redraw every widget that is on the home screen (runs off the main thread)
    public static void updateAll(Context c) {
        Context app = c.getApplicationContext();
        Io.run(() -> {
            for (Class<? extends NdsWidget> cls : ALL) updateNow(app, cls);
        });
    }

    // a widget whose content did not change is not sent to the launcher again (runs off UI thread)
    public static void update(Context c, Class<? extends NdsWidget> cls) {
        Context app = c.getApplicationContext();
        Io.run(() -> updateNow(app, cls));
    }

    private static void updateNow(Context c, Class<? extends NdsWidget> cls) {
        try {
            AppWidgetManager m = AppWidgetManager.getInstance(c);
            int[] ids = m.getAppWidgetIds(new ComponentName(c, cls));
            if (ids == null || ids.length == 0) return;
            cls.getDeclaredConstructor().newInstance().refresh(c, m, ids, false);
        } catch (Exception ignored) {
        }
    }
}
