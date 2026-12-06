package org.openenroth.game;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

final class GameDataFolder {
    static final String[] REQUIRED = {
        "anims/magic7.vid", "anims/might7.vid", "data/bitmaps.lod", "data/events.lod",
        "data/games.lod", "data/icons.lod", "data/sprites.lod", "sounds/audio.snd"
    };
    private static final String[] FOLDERS = {"anims", "data", "music", "sounds"};
    private static final String[] COLUMNS = {
        Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE
    };

    private static final class Entry {
        final String name;
        final Uri uri;
        final long size;

        Entry(String name, Uri uri, long size) {
            this.name = name;
            this.uri = uri;
            this.size = size;
        }
    }

    private final Map<String, Entry> entries = new LinkedHashMap<>();

    static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences("game_data", Context.MODE_PRIVATE);
    }

    static Uri selection(Context context) {
        String value = preferences(context).getString("folder", null);
        return value == null ? null : Uri.parse(value);
    }

    static boolean hasDefaultData(Context context) {
        return findDefaultData(context) != null;
    }

    static File findDefaultData(Context context) {
        // Android returns internal shared storage first, followed by mounted removable volumes.
        for (File directory : context.getExternalFilesDirs(null)) {
            if (hasRequiredFiles(directory)) return directory;
        }
        File internal = context.getFilesDir();
        return hasRequiredFiles(internal) ? internal : null;
    }

    private static boolean hasRequiredFiles(File folder) {
        if (folder == null) return false;
        for (String path : REQUIRED) {
            File file = folder;
            for (String part : path.split("/")) {
                File[] matches = file.listFiles((dir, name) -> name.equalsIgnoreCase(part));
                if (matches == null || matches.length != 1) return false;
                file = matches[0];
            }
            if (!file.isFile() || file.length() == 0) return false;
            try (FileInputStream stream = new FileInputStream(file)) {
                if (stream.read() == -1) return false;
            } catch (IOException exception) {
                return false;
            }
        }
        return true;
    }

    static GameDataFolder read(Context context, Uri tree) throws IOException {
        GameDataFolder result = new GameDataFolder();
        for (Entry entry : children(context, tree, DocumentsContract.getTreeDocumentId(tree)).values()) {
            for (String folder : FOLDERS) {
                if (entry.size < 0 && entry.name.equalsIgnoreCase(folder)) {
                    result.index(context, tree, folder, entry);
                    break;
                }
            }
        }
        for (String path : REQUIRED) {
            Entry entry = result.entries.get(path);
            if (entry == null || entry.size < 0) throw new IOException("Missing " + path);
            try (ParcelFileDescriptor descriptor = context.getContentResolver().openFileDescriptor(entry.uri, "r")) {
                if (descriptor == null || descriptor.getStatSize() <= 0) {
                    throw new IOException("Cannot read " + path + " as a local file");
                }
            }
        }
        return result;
    }

    private void index(Context context, Uri tree, String path, Entry entry) throws IOException {
        if (entries.putIfAbsent(path, entry) != null) {
            throw new IOException("Duplicate file or folder name: " + path);
        }
        if (entry.size >= 0) return;
        for (Entry child : children(context, tree, DocumentsContract.getDocumentId(entry.uri)).values()) {
            index(context, tree, path + "/" + child.name.toLowerCase(Locale.ROOT), child);
        }
    }

    private static Map<String, Entry> children(Context context, Uri tree, String parent) throws IOException {
        Uri uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent);
        Map<String, Entry> result = new LinkedHashMap<>();
        try (Cursor cursor = context.getContentResolver().query(uri, COLUMNS, null, null, null)) {
            if (cursor == null) throw new IOException("Android could not open the selected folder");
            while (cursor.moveToNext()) {
                String name = cursor.getString(1);
                if (name == null || name.isEmpty() || name.equals(".") || name.equals("..")
                        || name.contains("/") || name.contains("\\") || name.contains("\t")) continue;
                boolean directory = Document.MIME_TYPE_DIR.equals(cursor.getString(2));
                Entry entry = new Entry(name, DocumentsContract.buildDocumentUriUsingTree(tree, cursor.getString(0)),
                        directory ? -1 : Math.max(0, cursor.getLong(3)));
                if (result.putIfAbsent(name.toLowerCase(Locale.ROOT), entry) != null) {
                    throw new IOException("Duplicate file or folder name: " + name);
                }
            }
        }
        return result;
    }

    String[] nativeEntries() {
        String[] result = new String[entries.size()];
        int index = 0;
        for (Map.Entry<String, Entry> entry : entries.entrySet()) {
            result[index++] = entry.getValue().size + "\t" + entry.getKey();
        }
        return result;
    }

    int open(Context context, String path) {
        Entry entry = entries.get(path);
        if (entry == null || entry.size < 0) return -1;
        try (ParcelFileDescriptor descriptor = context.getContentResolver().openFileDescriptor(entry.uri, "r")) {
            return descriptor == null ? -1 : descriptor.detachFd();
        } catch (IOException | SecurityException exception) {
            return -1;
        }
    }
}
