package io.github.dzingariello.servo;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Build;
import android.os.Bundle;
import android.util.SizeF;
import android.widget.RemoteViews;
import java.io.File;
import java.util.HashMap;
import java.util.Map;

/** Shows the pixel-art picture the app last drew: painting progress, streak and painting log. */
public class CollectionWidgetProvider extends AppWidgetProvider {

    static File dir(Context ctx) {
        return new File(ctx.getFilesDir(), "widget");
    }

    @Override
    public void onUpdate(Context ctx, AppWidgetManager mgr, int[] ids) {
        for (int id : ids) draw(ctx, mgr, id);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context ctx, AppWidgetManager mgr, int id, Bundle options) {
        draw(ctx, mgr, id);
    }

    private static RemoteViews views(Context ctx, String kind, boolean dark, PendingIntent open) {
        RemoteViews v = new RemoteViews(ctx.getPackageName(), R.layout.widget_collection);
        File f = new File(dir(ctx), kind + (dark ? "Dark" : "") + ".png");
        Bitmap bmp = f.exists() ? BitmapFactory.decodeFile(f.getAbsolutePath()) : null;
        if (bmp != null) {
            v.setImageViewBitmap(R.id.widget_image, bmp);
        } else {
            v.setImageViewResource(R.id.widget_image, R.drawable.widget_preview);
        }
        v.setInt(R.id.widget_root, "setBackgroundColor", dark ? 0xFF121214 : 0xFFF1EEE7);
        v.setOnClickPendingIntent(R.id.widget_root, open);
        return v;
    }

    static void draw(Context ctx, AppWidgetManager mgr, int id) {
        boolean dark = (ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        Intent launch = new Intent(ctx, MainActivity.class);
        launch.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent open = PendingIntent.getActivity(ctx, 0, launch, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        RemoteViews rv;
        if (Build.VERSION.SDK_INT >= 31) {
            Map<SizeF, RemoteViews> sizes = new HashMap<>();
            sizes.put(new SizeF(100f, 100f), views(ctx, "small", dark, open));
            sizes.put(new SizeF(230f, 100f), views(ctx, "medium", dark, open));
            rv = new RemoteViews(sizes);
        } else {
            Bundle o = mgr.getAppWidgetOptions(id);
            int w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 110);
            rv = views(ctx, w >= 230 ? "medium" : "small", dark, open);
        }
        mgr.updateAppWidget(id, rv);
    }
}
