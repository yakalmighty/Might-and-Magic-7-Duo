package org.openenroth.game;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;
import java.util.ArrayList;

public final class UpdateApkProvider extends ContentProvider {
    private static final String NAME = "Might-and-Magic-7D-update.apk";

    static Uri uri(Context context) {
        return Uri.parse("content://" + context.getPackageName() + ".updates/" + NAME);
    }

    static File cachedApk(Context context) {
        return new File(context.getCacheDir(), NAME);
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public String getType(Uri uri) {
        return uri(getContext()).equals(uri) ? "application/vnd.android.package-archive" : null;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!uri(getContext()).equals(uri) || !"r".equals(mode)) {
            throw new FileNotFoundException("Expected read access to the verified update");
        }
        return ParcelFileDescriptor.open(cachedApk(getContext()), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sortOrder) {
        if (!uri(getContext()).equals(uri)) return null;
        String[] requested = projection == null
                ? new String[] {OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE} : projection;
        ArrayList<String> columns = new ArrayList<>();
        ArrayList<Object> row = new ArrayList<>();
        for (String column : requested) {
            if (OpenableColumns.DISPLAY_NAME.equals(column)) {
                columns.add(column);
                row.add(NAME);
            } else if (OpenableColumns.SIZE.equals(column)) {
                columns.add(column);
                row.add(cachedApk(getContext()).length());
            }
        }
        MatrixCursor cursor = new MatrixCursor(columns.toArray(new String[0]), 1);
        cursor.addRow(row);
        return cursor;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] args) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int delete(Uri uri, String selection, String[] args) {
        throw new UnsupportedOperationException();
    }
}
