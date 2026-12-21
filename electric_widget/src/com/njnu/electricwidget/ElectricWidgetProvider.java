package com.njnu.electricwidget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.widget.RemoteViews;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

public class ElectricWidgetProvider extends AppWidgetProvider {

    public static final String ACTION_REFRESH = "com.njnu.electricwidget.action.REFRESH";
    private static final String ACTION_SYSTEM_UPDATE = "android.appwidget.action.APPWIDGET_UPDATE";

    public static final String PREFS = "electric_widget";
    public static final String KEY_KWH = "kwh";
    public static final String KEY_UPDATED = "updated";
    public static final String KEY_ERROR = "error";
    public static final String KEY_ITEM_NUM = "item_num";
    public static final String KEY_NODE_ID = "node_id";
    public static final String KEY_NODE_NAME = "node_name";
    public static final String KEY_BG_TRANSPARENCY = "bg_transparency";
    public static final String KEY_THEME_MODE = "theme_mode"; // 0 跟随系统 1 浅色 2 深色

    // 老版本只保存了 node_id（西区），没有 item_num 时按西区处理
    private static final String LEGACY_ITEM_NUM = "30";

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_SYSTEM_UPDATE.equals(action) || ACTION_REFRESH.equals(action)) {
            final PendingResult pending = goAsync();
            final Context appContext = context.getApplicationContext();
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        refresh(appContext);
                    } finally {
                        pending.finish();
                    }
                }
            }, "electric-widget-refresh").start();
            return;
        }
        super.onReceive(context, intent);
    }

    private static void refresh(Context context) {
        SharedPreferences sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String nodeId = sp.getString(KEY_NODE_ID, "");
        if (nodeId == null || nodeId.length() == 0) {
            // 还没设置宿舍
            updateWidgets(context, sp);
            return;
        }
        String itemNum = sp.getString(KEY_ITEM_NUM, LEGACY_ITEM_NUM);

        String kwh = null;
        String error = null;
        try {
            kwh = Api.getBalance(itemNum, nodeId);
        } catch (Exception e) {
            error = e.getClass().getSimpleName() + ": " + e.getMessage();
        }

        if (kwh != null) {
            sp.edit()
                    .putString(KEY_KWH, kwh)
                    .putLong(KEY_UPDATED, System.currentTimeMillis())
                    .putString(KEY_ERROR, "")
                    .apply();
        } else {
            sp.edit().putString(KEY_ERROR, error == null ? "更新失败" : error).apply();
        }

        updateWidgets(context, sp);
    }

    static void updateWidgets(Context context, SharedPreferences sp) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        ComponentName component = new ComponentName(context, ElectricWidgetProvider.class);
        int[] ids = manager.getAppWidgetIds(component);
        if (ids == null || ids.length == 0) {
            return;
        }
        RemoteViews views = buildViews(context, sp);
        for (int id : ids) {
            manager.updateAppWidget(id, views);
        }
    }

    /** 小组件配色：优先用 App 里选的外观模式，自动时跟随系统深色 */
    public static boolean isDark(Context context, SharedPreferences sp) {
        int mode = sp.getInt(KEY_THEME_MODE, 0);
        if (mode == 2) {
            return true;
        }
        if (mode == 1) {
            return false;
        }
        int uiMode = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return uiMode == Configuration.UI_MODE_NIGHT_YES;
    }

    /** 只重绘小组件（改透明度、切换深色模式时用），不发起网络请求 */
    public static void updateNow(Context context) {
        SharedPreferences sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        updateWidgets(context, sp);
    }

    /** 接口返回的是 38.00 这种两位小数，整度时去掉 .00，只留整数显示 */
    public static String formatKwh(String kwh) {
        if (kwh == null) {
            return null;
        }
        String s = kwh.trim();
        if (s.endsWith(".00")) {
            return s.substring(0, s.length() - 3);
        }
        if (s.indexOf('.') >= 0) {
            while (s.endsWith("0")) {
                s = s.substring(0, s.length() - 1);
            }
            if (s.endsWith(".")) {
                s = s.substring(0, s.length() - 1);
            }
        }
        return s;
    }

    private static RemoteViews buildViews(Context context, SharedPreferences sp) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_electric);
        String nodeId = sp.getString(KEY_NODE_ID, "");
        boolean configured = nodeId != null && nodeId.length() > 0;

        String kwh = sp.getString(KEY_KWH, null);
        long updated = sp.getLong(KEY_UPDATED, 0L);
        String error = sp.getString(KEY_ERROR, "");

        views.setTextViewText(R.id.tv_value, (!configured || kwh == null) ? "--" : formatKwh(kwh));
        views.setTextViewText(R.id.tv_label, "剩余（度）");

        String timeText;
        if (!configured) {
            timeText = "点此设置";
        } else if (updated > 0L) {
            if (error != null && error.length() > 0) {
                timeText = "更新失败";
            } else {
                SimpleDateFormat fmt = new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA);
                fmt.setTimeZone(TimeZone.getTimeZone("Asia/Shanghai"));
                timeText = fmt.format(new Date(updated));
            }
        } else if (error != null && error.length() > 0) {
            timeText = "获取失败";
        } else {
            timeText = "获取中…";
        }
        views.setTextViewText(R.id.tv_time, timeText);

        boolean dark = isDark(context, sp);
        views.setImageViewResource(R.id.widget_bg, dark ? R.drawable.widget_bg_dark : R.drawable.widget_bg_light);
        views.setTextColor(R.id.tv_value, dark ? 0xFFF2F2F2 : 0xFF191919);
        views.setTextColor(R.id.tv_label, dark ? 0xFF929292 : 0xFF808080);
        views.setTextColor(R.id.tv_time, dark ? 0xFF6E6E73 : 0xFFA0A0A0);

        int transparency = sp.getInt(KEY_BG_TRANSPARENCY, 0);
        if (transparency < 0) {
            transparency = 0;
        }
        if (transparency > 100) {
            transparency = 100;
        }
        views.setFloat(R.id.widget_bg, "setAlpha", (100 - transparency) / 100f);

        Intent launch;
        if (!configured) {
            launch = new Intent(context, MainActivity.class);
        } else {
            launch = context.getPackageManager().getLaunchIntentForPackage("com.wisedu.cpdaily.njnu");
            if (launch == null) {
                launch = new Intent(context, MainActivity.class);
            }
        }
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        int reqCode = configured ? 0 : 2;
        PendingIntent pendingIntent = PendingIntent.getActivity(
                context, reqCode, launch, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.widget_root, pendingIntent);
        return views;
    }
}
