package com.localify.app.widget.shortcuts

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import com.localify.app.R

/** Widget "Localify Shortcuts": grid folder dan playlist. Grid menyesuaikan ukuran widget (auto-fit) dan bergulir bila isinya melebihi tampilan. */
class ShortcutsWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, mgr: AppWidgetManager, ids: IntArray) {
        for (id in ids) mgr.updateAppWidget(id, ShortcutsWidget.build(context, id))
        mgr.notifyAppWidgetViewDataChanged(ids, R.id.sc_grid)
    }

    override fun onAppWidgetOptionsChanged(context: Context, mgr: AppWidgetManager, id: Int, newOptions: Bundle) {
        mgr.updateAppWidget(id, ShortcutsWidget.build(context, id))
        mgr.notifyAppWidgetViewDataChanged(id, R.id.sc_grid)
    }
}
