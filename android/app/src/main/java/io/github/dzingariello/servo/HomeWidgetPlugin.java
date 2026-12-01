package io.github.dzingariello.servo;

import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.util.Base64;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.io.File;
import java.io.FileOutputStream;
import android.net.Uri;
import androidx.core.content.FileProvider;

/**
 * Receives the widget pictures the app draws (pixel art, light and dark, small and wide)
 * and hands them to the home-screen widget.
 */
@CapacitorPlugin(name = "HomeWidget")
public class HomeWidgetPlugin extends Plugin {

    @PluginMethod
    public void update(PluginCall call) {
        Context ctx = getContext();
        try {
            File dir = CollectionWidgetProvider.dir(ctx);
            if (!dir.exists() && !dir.mkdirs()) throw new Exception("Can't create the widget folder");
            String[] keys = { "small", "medium", "smallDark", "mediumDark" };
            for (String k : keys) {
                String b64 = call.getString(k);
                if (b64 == null) continue;
                byte[] png = Base64.decode(b64, Base64.DEFAULT);
                File tmp = new File(dir, k + ".tmp");
                try (FileOutputStream out = new FileOutputStream(tmp)) {
                    out.write(png);
                }
                File dst = new File(dir, k + ".png");
                if (!tmp.renameTo(dst)) throw new Exception("Can't save the widget picture");
            }
            AppWidgetManager mgr = AppWidgetManager.getInstance(ctx);
            int[] ids = mgr.getAppWidgetIds(new ComponentName(ctx, CollectionWidgetProvider.class));
            if (ids.length > 0) {
                Intent i = new Intent(ctx, CollectionWidgetProvider.class);
                i.setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE);
                i.putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids);
                ctx.sendBroadcast(i);
            }
            JSObject r = new JSObject();
            r.put("widgets", ids.length);
            call.resolve(r);
        } catch (Exception e) {
            call.reject(e.getMessage());
        }
    }

    /** Opens the share sheet with a picture the app drew (the year-in-review card). */
    @PluginMethod
    public void shareImage(PluginCall call) {
        String b64 = call.getString("png");
        if (b64 == null) { call.reject("No picture to share"); return; }
        try {
            Context ctx = getContext();
            File dir = new File(ctx.getCacheDir(), "share");
            if (!dir.exists() && !dir.mkdirs()) throw new Exception("Can't prepare the picture");
            File f = new File(dir, call.getString("name", "servo-year.png"));
            try (FileOutputStream out = new FileOutputStream(f)) { out.write(Base64.decode(b64, Base64.DEFAULT)); }
            Uri uri = FileProvider.getUriForFile(ctx, ctx.getPackageName() + ".fileprovider", f);
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("image/png");
            send.putExtra(Intent.EXTRA_STREAM, uri);
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            Intent chooser = Intent.createChooser(send, "Share your year");
            chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            getActivity().startActivity(chooser);
            call.resolve();
        } catch (Exception e) {
            call.reject(e.getMessage());
        }
    }
}
