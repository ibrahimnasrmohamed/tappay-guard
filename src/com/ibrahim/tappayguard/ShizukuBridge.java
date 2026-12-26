package com.ibrahim.tappayguard;

import android.content.Context;
import android.os.Binder;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Parcel;
import android.os.ParcelFileDescriptor;
import android.os.RemoteException;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.concurrent.CopyOnWriteArrayList;

public class ShizukuBridge {
    private static final String SERVICE_DESC = "moe.shizuku.server.IShizukuService";
    private static final String PROCESS_DESC = "moe.shizuku.server.IRemoteProcess";
    private static final String APP_DESC = "moe.shizuku.server.IShizukuApplication";

    private static final int TX_NEW_PROCESS = 8;
    private static final int TX_ATTACH_APP_V11 = 14;
    private static final int TX_REQUEST_PERMISSION = 15;
    private static final int TX_CHECK_SELF_PERMISSION = 16;
    private static final int TX_ATTACH_APP_V13 = 18;

    private static final int PROC_GET_INPUT_STREAM = 2;
    private static final int PROC_GET_ERROR_STREAM = 3;
    private static final int PROC_WAIT_FOR = 4;
    private static final int PROC_DESTROY = 6;

    public interface Listener {
        void onBinderStateChanged();
        void onPermissionResult(int requestCode, boolean granted);
    }

    private static volatile IBinder serviceBinder;
    private static volatile boolean attached = false;
    private static volatile boolean cachedPermGranted = false;
    private static final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();

    private static final Binder appBinder = new Binder() {
        @Override
        protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
            if (code == 2) { // bindApplication(Bundle)
                data.enforceInterface(APP_DESC);
                if (data.readInt() != 0) {
                    Bundle b = Bundle.CREATOR.createFromParcel(data);
                    cachedPermGranted = b.getBoolean("shizuku:attach-reply-permission-granted", false);
                }
                reply.writeNoException();
                for (Listener l : listeners) l.onBinderStateChanged();
                return true;
            } else if (code == 3) { // dispatchRequestPermissionResult(int, Bundle)
                data.enforceInterface(APP_DESC);
                int reqCode = data.readInt();
                boolean allowed = false;
                if (data.readInt() != 0) {
                    Bundle b = Bundle.CREATOR.createFromParcel(data);
                    allowed = b.getBoolean("shizuku:request-permission-reply-allowed", false);
                }
                cachedPermGranted = allowed;
                reply.writeNoException();
                for (Listener l : listeners) {
                    l.onPermissionResult(reqCode, allowed);
                }
                return true;
            }
            return super.onTransact(code, data, reply, flags);
        }
    };

    static {
        appBinder.attachInterface(null, APP_DESC);
    }

    public static void addListener(Listener l) {
        if (!listeners.contains(l)) listeners.add(l);
    }

    public static void removeListener(Listener l) {
        listeners.remove(l);
    }

    public static IBinder getBinder() {
        return serviceBinder;
    }

    public static boolean isConnected() {
        IBinder b = serviceBinder;
        return b != null && b.pingBinder();
    }

    public static void onBinderReceived(IBinder binder, Context ctx) {
        if (binder == null) return;
        serviceBinder = binder;
        attached = false;
        cachedPermGranted = false;
        try {
            binder.linkToDeath(() -> {
                serviceBinder = null;
                attached = false;
                cachedPermGranted = false;
                for (Listener l : listeners) l.onBinderStateChanged();
            }, 0);
        } catch (Throwable ignored) {}
        attachApplication(binder, ctx != null ? ctx.getPackageName() : "com.ibrahim.tappayguard");
        for (Listener l : listeners) l.onBinderStateChanged();
    }

    private static void attachApplication(IBinder binder, String pkg) {
        if (attached) return;
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(SERVICE_DESC);
            data.writeStrongBinder(appBinder);
            Bundle args = new Bundle();
            args.putInt("shizuku:attach-api-version", 13);
            args.putString("shizuku:attach-package-name", pkg);
            data.writeInt(1);
            args.writeToParcel(data, 0);
            binder.transact(TX_ATTACH_APP_V13, data, reply, 0);
            reply.readException();
            attached = true;
            return;
        } catch (Throwable ignored) {
        } finally {
            data.recycle();
            reply.recycle();
        }
        data = Parcel.obtain();
        reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(SERVICE_DESC);
            data.writeStrongBinder(appBinder);
            data.writeString(pkg);
            binder.transact(TX_ATTACH_APP_V11, data, reply, 0);
            reply.readException();
            attached = true;
        } catch (Throwable ignored) {
        } finally {
            data.recycle();
            reply.recycle();
        }
    }

    public static boolean hasPermission() {
        if (cachedPermGranted) return true;
        IBinder b = serviceBinder;
        if (b == null || !b.pingBinder()) return false;
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(SERVICE_DESC);
            b.transact(TX_CHECK_SELF_PERMISSION, data, reply, 0);
            reply.readException();
            boolean granted = reply.readInt() != 0;
            cachedPermGranted = granted;
            return granted;
        } catch (Throwable t) {
            return false;
        } finally {
            data.recycle();
            reply.recycle();
        }
    }

    public static void requestPermission(int requestCode) {
        IBinder b = serviceBinder;
        if (b == null || !b.pingBinder()) return;
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(SERVICE_DESC);
            data.writeInt(requestCode);
            b.transact(TX_REQUEST_PERMISSION, data, reply, 0);
            reply.readException();
        } catch (Throwable ignored) {
        } finally {
            data.recycle();
            reply.recycle();
        }
    }

    public static int execShell(String shellCmd) throws Exception {
        IBinder b = serviceBinder;
        if (b == null || !b.pingBinder()) {
            throw new IllegalStateException("Shizuku غير متصل");
        }
        IBinder proc;
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(SERVICE_DESC);
            data.writeStringArray(new String[]{"/system/bin/sh", "-c", shellCmd});
            data.writeStringArray(null);
            data.writeString(null);
            b.transact(TX_NEW_PROCESS, data, reply, 0);
            reply.readException();
            proc = reply.readStrongBinder();
        } finally {
            data.recycle();
            reply.recycle();
        }
        if (proc == null) throw new IllegalStateException("فشل إنشاء عملية Shizuku");

        try {
            ParcelFileDescriptor outPfd = getProcFd(proc, PROC_GET_INPUT_STREAM);
            if (outPfd != null) {
                try (BufferedReader br = new BufferedReader(new InputStreamReader(new ParcelFileDescriptor.AutoCloseInputStream(outPfd)))) {
                    while (br.readLine() != null) { /* drain */ }
                }
            }
            ParcelFileDescriptor errPfd = getProcFd(proc, PROC_GET_ERROR_STREAM);
            if (errPfd != null) {
                try (BufferedReader br = new BufferedReader(new InputStreamReader(new ParcelFileDescriptor.AutoCloseInputStream(errPfd)))) {
                    while (br.readLine() != null) { /* drain */ }
                }
            }
            return waitForProc(proc);
        } finally {
            destroyProc(proc);
        }
    }

    private static ParcelFileDescriptor getProcFd(IBinder proc, int code) throws RemoteException {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(PROCESS_DESC);
            proc.transact(code, data, reply, 0);
            reply.readException();
            if (reply.readInt() != 0) {
                return ParcelFileDescriptor.CREATOR.createFromParcel(reply);
            }
            return null;
        } finally {
            data.recycle();
            reply.recycle();
        }
    }

    private static int waitForProc(IBinder proc) throws RemoteException {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(PROCESS_DESC);
            proc.transact(PROC_WAIT_FOR, data, reply, 0);
            reply.readException();
            return reply.readInt();
        } finally {
            data.recycle();
            reply.recycle();
        }
    }

    private static void destroyProc(IBinder proc) {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(PROCESS_DESC);
            proc.transact(PROC_DESTROY, data, reply, 0);
            reply.readException();
        } catch (Throwable ignored) {
        } finally {
            data.recycle();
            reply.recycle();
        }
    }
}
