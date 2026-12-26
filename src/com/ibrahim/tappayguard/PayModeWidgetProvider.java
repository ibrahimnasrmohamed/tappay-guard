package com.ibrahim.tappayguard;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

public class PayModeWidgetProvider extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        updateAllWidgets(context);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            PayModeController.handleBootRecovery(context);
        }
        updateAllWidgets(context);
    }

    public static void updateAllWidgets(Context context) {
        try {
            AppWidgetManager mgr = AppWidgetManager.getInstance(context);
            ComponentName cn = new ComponentName(context, PayModeWidgetProvider.class);
            int[] ids = mgr.getAppWidgetIds(cn);
            if (ids == null || ids.length == 0) {
                return;
            }

            boolean payMode = PayModeController.isPayModeActive(context);
            RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_tappay_toggle);

            views.setInt(
                    R.id.widget_root,
                    "setBackgroundResource",
                    payMode ? R.drawable.bg_widget_pay : R.drawable.bg_widget_normal
            );
            views.setTextViewText(R.id.widget_title, "Tap Pay");
            views.setTextViewText(R.id.widget_status, payMode
                    ? Lang.t(context, "وضع الدفع ✓", "Pay Mode ✓")
                    : Lang.t(context, "الوضع العادي", "Normal"));
            views.setTextViewText(R.id.widget_sub, payMode
                    ? Lang.t(context, "دوس للرجوع", "Tap to restore")
                    : Lang.t(context, "دوس للقفل", "Tap to lock"));

            Intent clickIntent = new Intent(context, ToggleTrampolineActivity.class);
            clickIntent.setAction(PayModeController.ACTION_TOGGLE);
            clickIntent.addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP
                    | Intent.FLAG_ACTIVITY_NO_ANIMATION
            );

            PendingIntent pi = PendingIntent.getActivity(
                    context,
                    1001,
                    clickIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );
            views.setOnClickPendingIntent(R.id.widget_root, pi);

            mgr.updateAppWidget(ids, views);
        } catch (Throwable ignored) {
        }
    }
}
