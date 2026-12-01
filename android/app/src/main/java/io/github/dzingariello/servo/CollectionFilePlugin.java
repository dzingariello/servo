package io.github.dzingariello.servo;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import androidx.activity.result.ActivityResult;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.ActivityCallback;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Keeps the collection in one JSON file the user picks through the system file picker
 * (Google Drive, Dropbox, OneDrive, local storage...) with persistent access,
 * or in the app's own folder (Android/data/io.github.dzingariello.servo/files).
 */
@CapacitorPlugin(name = "CollectionFile")
public class CollectionFilePlugin extends Plugin {

    private static final String PREFS = "collectionFile";
    private static final String KEY_URI = "uri";
    private static final String KEY_MODE = "mode";
    private static final String LOCAL_NAME = "Servo Collection.json";

    private SharedPreferences prefs() {
        return getContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private String mode() {
        return prefs().getString(KEY_MODE, "none");
    }

    private File localFile() {
        File dir = getContext().getExternalFilesDir(null);
        if (dir == null) dir = getContext().getFilesDir();
        return new File(dir, LOCAL_NAME);
    }

    private Uri cloudUri() {
        String s = prefs().getString(KEY_URI, null);
        return s == null ? null : Uri.parse(s);
    }

    private JSObject info() {
        JSObject out = new JSObject();
        out.put("mode", mode());
        out.put("platform", "android");
        if ("local".equals(mode())) {
            File f = localFile();
            out.put("name", f.getName());
            out.put("location", "App folder");
            out.put("exists", f.exists());
            if (f.exists()) out.put("modified", f.lastModified());
        } else if ("cloud".equals(mode()) && cloudUri() != null) {
            Uri uri = cloudUri();
            out.put("location", uri.getAuthority());
            out.put("cloud", true);
            try (Cursor c = getContext().getContentResolver().query(uri, null, null, null, null)) {
                if (c != null && c.moveToFirst()) {
                    int n = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                    if (n >= 0) out.put("name", c.getString(n));
                    int m = c.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED);
                    if (m >= 0 && !c.isNull(m)) out.put("modified", c.getLong(m));
                    out.put("exists", true);
                }
            } catch (Exception e) {
                out.put("exists", false);
                out.put("error", e.getMessage());
            }
        }
        return out;
    }

    private static String readAll(InputStream in) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            char[] buf = new char[8192];
            int n;
            while ((n = r.read(buf)) > 0) sb.append(buf, 0, n);
        }
        return sb.toString();
    }

    private void writeUri(Uri uri, String content) throws Exception {
        ContentResolver cr = getContext().getContentResolver();
        OutputStream out;
        try {
            out = cr.openOutputStream(uri, "wt");
        } catch (Exception e) {
            out = cr.openOutputStream(uri, "w");
        }
        if (out == null) throw new Exception("The file could not be opened for writing");
        try (OutputStream o = out) {
            o.write(content.getBytes(StandardCharsets.UTF_8));
            o.flush();
        }
    }

    private void keepAccess(Uri uri, Intent data) {
        int flags = Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
        try {
            getContext().getContentResolver().takePersistableUriPermission(uri, flags);
        } catch (Exception ignored) {
            // Some providers grant only temporary access; the file still works until the app restarts.
        }
        prefs().edit().putString(KEY_URI, uri.toString()).putString(KEY_MODE, "cloud").apply();
    }

    @PluginMethod
    public void status(PluginCall call) {
        call.resolve(info());
    }

    @PluginMethod
    public void read(PluginCall call) {
        try {
            String text;
            if ("local".equals(mode())) {
                text = readAll(new FileInputStream(localFile()));
            } else if ("cloud".equals(mode()) && cloudUri() != null) {
                InputStream in = getContext().getContentResolver().openInputStream(cloudUri());
                if (in == null) throw new Exception("The file could not be opened");
                text = readAll(in);
            } else {
                call.reject("No collection file chosen", "NO_FILE");
                return;
            }
            JSObject out = info();
            out.put("content", text);
            call.resolve(out);
        } catch (Exception e) {
            call.reject("Could not read the collection file: " + e.getMessage(), "READ_FAILED");
        }
    }

    @PluginMethod
    public void write(PluginCall call) {
        String content = call.getString("content");
        if (content == null) {
            call.reject("Missing content");
            return;
        }
        try {
            if ("local".equals(mode())) {
                File f = localFile();
                File tmp = new File(f.getParentFile(), f.getName() + ".tmp");
                try (FileOutputStream o = new FileOutputStream(tmp)) {
                    o.write(content.getBytes(StandardCharsets.UTF_8));
                }
                if (!tmp.renameTo(f)) {
                    try (FileOutputStream o = new FileOutputStream(f)) {
                        o.write(content.getBytes(StandardCharsets.UTF_8));
                    }
                    tmp.delete();
                }
            } else if ("cloud".equals(mode()) && cloudUri() != null) {
                writeUri(cloudUri(), content);
            } else {
                call.reject("No collection file chosen", "NO_FILE");
                return;
            }
            call.resolve(info());
        } catch (Exception e) {
            call.reject("Could not save the collection file: " + e.getMessage(), "WRITE_FAILED");
        }
    }

    @PluginMethod
    public void useLocal(PluginCall call) {
        prefs().edit().putString(KEY_MODE, "local").remove(KEY_URI).apply();
        String content = call.getString("content");
        File f = localFile();
        if (content != null && !f.exists()) {
            try (FileOutputStream o = new FileOutputStream(f)) {
                o.write(content.getBytes(StandardCharsets.UTF_8));
            } catch (Exception e) {
                call.reject("Could not create the file: " + e.getMessage());
                return;
            }
        }
        call.resolve(info());
    }

    @PluginMethod
    public void forget(PluginCall call) {
        prefs().edit().clear().apply();
        call.resolve();
    }

    @PluginMethod
    public void createFile(PluginCall call) {
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/json");
        intent.putExtra(Intent.EXTRA_TITLE, call.getString("name", LOCAL_NAME));
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(call, intent, "createResult");
    }

    @PluginMethod
    public void openFile(PluginCall call) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[] { "application/json", "text/plain", "application/octet-stream" });
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(call, intent, "openResult");
    }

    @ActivityCallback
    private void createResult(PluginCall call, ActivityResult result) {
        if (call == null) return;
        Intent data = result.getData();
        if (result.getResultCode() != Activity.RESULT_OK || data == null || data.getData() == null) {
            call.reject("Cancelled", "CANCELLED");
            return;
        }
        Uri uri = data.getData();
        try {
            keepAccess(uri, data);
            writeUri(uri, call.getString("content", "{}"));
            call.resolve(info());
        } catch (Exception e) {
            call.reject("Could not create the file: " + e.getMessage(), "WRITE_FAILED");
        }
    }

    @ActivityCallback
    private void openResult(PluginCall call, ActivityResult result) {
        if (call == null) return;
        Intent data = result.getData();
        if (result.getResultCode() != Activity.RESULT_OK || data == null || data.getData() == null) {
            call.reject("Cancelled", "CANCELLED");
            return;
        }
        keepAccess(data.getData(), data);
        call.resolve(info());
    }
}
