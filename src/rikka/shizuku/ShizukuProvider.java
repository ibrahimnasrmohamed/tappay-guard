package rikka.shizuku;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.IBinder;
import com.ibrahim.tappayguard.ShizukuBridge;
import moe.shizuku.api.BinderContainer;

public class ShizukuProvider extends ContentProvider {
    public static final String EXTRA_BINDER = "moe.shizuku.privileged.api.intent.extra.BINDER";

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        if ("sendBinder".equals(method) && extras != null) {
            extras.setClassLoader(BinderContainer.class.getClassLoader());
            BinderContainer container = extras.getParcelable(EXTRA_BINDER);
            if (container != null && container.binder != null) {
                ShizukuBridge.onBinderReceived(container.binder, getContext());
            }
            return new Bundle();
        } else if ("getBinder".equals(method)) {
            IBinder b = ShizukuBridge.getBinder();
            if (b != null && b.pingBinder()) {
                Bundle out = new Bundle();
                out.putParcelable(EXTRA_BINDER, new BinderContainer(b));
                return out;
            }
        }
        return null;
    }

    @Override public Cursor query(Uri u, String[] p, String s, String[] sa, String so) { return null; }
    @Override public String getType(Uri u) { return null; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] sa) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] sa) { return 0; }
}
