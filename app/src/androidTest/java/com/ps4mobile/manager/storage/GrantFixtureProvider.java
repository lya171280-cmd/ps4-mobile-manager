package com.ps4mobile.manager.storage;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;

/** Runs standalone in the test package; intentionally has no target APK runtime dependencies. */
public final class GrantFixtureProvider extends ContentProvider {
    public static final String AUTH = "com.ps4mobile.manager.test.grantfixture";
    private static final String TARGET = "com.ps4mobile.manager";
    public static final Uri ORIGINAL = Uri.parse("content://" + AUTH + "/test.pkg");
    public static final Uri RECOVERED = Uri.parse("content://" + AUTH + "/recovered.pkg");
    public static final Uri UPGRADE = Uri.parse("content://" + AUTH + "/upgrade.pkg");
    public static final byte[] BYTES = {48, 11, 92};
    private static final int READ = Intent.FLAG_GRANT_READ_URI_PERMISSION;
    private static final int PERSISTABLE = Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION;

    @Override public boolean onCreate() { return true; }

    private File file() { return new File(getContext().getFilesDir(), "test.pkg"); }

    @Override public Bundle call(String method, String arg, Bundle extras) {
        Context context = getContext();
        final int targetUid;
        try { targetUid = context.getPackageManager().getPackageUid(TARGET, 0); }
        catch (PackageManager.NameNotFoundException e) { throw new IllegalStateException(e); }
        if (Binder.getCallingUid() != targetUid) throw new SecurityException("Unexpected fixture caller");
        long identity = Binder.clearCallingIdentity();
        try {
            File source = file();
            File unavailable = new File(source.getParentFile(), "unavailable.pkg");
            switch (method) {
                case "grant":
                case "grant-upgrade":
                    try (FileOutputStream out = new FileOutputStream(source)) { out.write(BYTES); }
                    catch (IOException e) { throw new IllegalStateException(e); }
                    context.grantUriPermission(TARGET, "grant-upgrade".equals(method) ? UPGRADE : ORIGINAL, READ | PERSISTABLE);
                    break;
                case "reauthorize":
                    if (!source.isFile()) throw new IllegalStateException("Source not restored");
                    context.grantUriPermission(TARGET, RECOVERED, READ | PERSISTABLE);
                    break;
                case "revoke":
                    context.revokeUriPermission(ORIGINAL, READ);
                    context.revokeUriPermission(RECOVERED, READ);
                    break;
                case "unavailable":
                    if (!source.renameTo(unavailable)) throw new IllegalStateException("Could not hide fixture");
                    break;
                case "restore":
                    if (!unavailable.renameTo(source)) throw new IllegalStateException("Could not restore fixture");
                    break;
                default: throw new IllegalArgumentException("Unsupported test method");
            }
            Bundle result = new Bundle();
            result.putBoolean("ok", true);
            return result;
        } finally { Binder.restoreCallingIdentity(identity); }
    }

    private void requireDocument(Uri uri) {
        if (!ORIGINAL.equals(uri) && !RECOVERED.equals(uri) && !UPGRADE.equals(uri)) throw new IllegalArgumentException("Not a fixture URI");
    }

    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String order) {
        requireDocument(uri);
        MatrixCursor cursor = new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
        File source = file();
        if (source.isFile()) cursor.addRow(new Object[]{source.getName(), source.length()});
        return cursor;
    }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        requireDocument(uri);
        if (!"r".equals(mode)) throw new SecurityException("Fixture is read-only");
        return ParcelFileDescriptor.open(file(), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override public String getType(Uri uri) { return "application/octet-stream"; }
    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String selection, String[] args) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] args) { throw new UnsupportedOperationException(); }
}
