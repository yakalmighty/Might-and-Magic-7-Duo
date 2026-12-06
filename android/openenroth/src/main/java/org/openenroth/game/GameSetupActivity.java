package org.openenroth.game;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.IOException;

public final class GameSetupActivity extends Activity {
    static final String SHOW_SETUP = "showGameDataSetup";
    private static final int PICK_FOLDER = 1;
    private TextView status;
    private Button play;
    private Button choose;
    private boolean fromGame;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        fromGame = getIntent().getBooleanExtra(SHOW_SETUP, false);
        if (!fromGame && GameDataFolder.selection(this) == null && GameDataFolder.hasDefaultData(this)) {
            launch();
            return;
        }

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int padding = (int) (18 * getResources().getDisplayMetrics().density);
        content.setPadding(padding, padding, padding, padding);
        content.setBackgroundColor(0xff25201a);
        scroll.addView(content);
        setContentView(scroll);

        addText(content, "Might and Magic 7D setup", 27, true);
        addText(content, "You need an installed copy of Might and Magic VII: For Blood and Honor. "
                + "The APK contains the engine and needs the original game files. The GOG Windows edition is the reference copy.", 17, false);
        status = addText(content, "", 17, true);
        choose = addButton(content, "Locate game folder");
        choose.setOnClickListener(view -> {
            Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            startActivityForResult(picker, PICK_FOLDER);
        });
        play = addButton(content, fromGame ? "Return to game" : "Play");
        play.setOnClickListener(view -> launch());
        addButton(content, "Check copied files").setOnClickListener(view -> checkFiles(false));
        if (GameDataFolder.selection(this) != null) {
            addButton(content, "Use default folder").setOnClickListener(view -> {
                Uri previous = GameDataFolder.selection(this);
                GameDataFolder.preferences(this).edit().remove("folder").apply();
                if (!fromGame) releaseFolder(previous);
                checkFiles(false);
            });
        }

        addText(content, "Copy the game from your PC", 22, true);
        addText(content, "1. On your PC, install Might and Magic VII and open the installed game folder. "
                + "Find Anims, DATA, Music, and SOUNDS. Use the folders from the installed game, not the installer EXE.", 17, false);
        addText(content, "2. Connect the unlocked handheld with a USB data cable and select File transfer. "
                + "Copy the four folders together, with their contents. USB debugging is optional.", 17, false);
        addText(content, "3. For automatic detection, put the four folders directly in:\n"
                + "Internal storage or SD card → Android/data/org.openenroth.handheld/files/\n\n"
                + "For example, Magic7.vid should be inside files/Anims/ and BITMAPS.LOD inside files/DATA/. "
                + "Then tap Check copied files and Play.", 17, false);
        addText(content, "Use an SD card or another folder instead", 22, true);
        addText(content, "If Android/data is hidden, or you prefer a different location, create a folder such as Games/MM7 "
                + "in internal storage or on the SD card. Copy Anims, DATA, Music, and SOUNDS into it. "
                + "Tap Locate game folder, choose the parent folder that contains all four folders, and tap Use this folder. "
                + "The game reads those files where they are.", 17, false);
        addText(content, "Import PC saves", 22, true);
        addText(content, "Copy your PC Saves folder next to Anims, DATA, Music, and SOUNDS. "
                + "Keep the .mm7 files directly inside Saves. Fully close and reopen the game, then select Load. "
                + "Imports are copied to Android save storage and keep your existing saves.", 17, false);
        addText(content, "Press A or B during the opening movies to go straight to the title menu.", 17, false);
        checkFiles(!fromGame && state == null && GameDataFolder.selection(this) != null);
    }

    private TextView addText(LinearLayout parent, String text, int size, boolean bold) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(bold ? 0xffffd795 : 0xffffefd3);
        view.setTypeface(Typeface.SERIF, bold ? Typeface.BOLD : Typeface.NORMAL);
        int spacing = (int) (7 * getResources().getDisplayMetrics().density);
        view.setPadding(0, spacing, 0, spacing);
        parent.addView(view);
        return view;
    }

    private Button addButton(LinearLayout parent, String label) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        parent.addView(button);
        return button;
    }

    private void checkFiles(boolean autoLaunch) {
        Uri selected = GameDataFolder.selection(this);
        if (selected != null) {
            validateFolder(selected, false, autoLaunch);
            return;
        }
        java.io.File directory = GameDataFolder.findDefaultData(this);
        status.setText(directory != null ? "Game files found in:\n" + directory.getAbsolutePath()
                : "Game files were not found in the default folders. Follow the steps below or tap Locate game folder.");
        play.setEnabled(fromGame || directory != null);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != PICK_FOLDER || result != RESULT_OK || data == null || data.getData() == null) return;
        Uri tree = data.getData();
        try {
            getContentResolver().takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            validateFolder(tree, true, false);
        } catch (SecurityException exception) {
            status.setText("Android could not grant access. Select a folder in internal storage or on the SD card.");
        }
    }

    private void validateFolder(Uri tree, boolean save, boolean autoLaunch) {
        choose.setEnabled(false);
        play.setEnabled(false);
        status.setText("Checking game files…");
        new Thread(() -> {
            String error = null;
            try {
                GameDataFolder.read(this, tree);
            } catch (IOException | RuntimeException exception) {
                error = exception.getMessage() == null ? "Android could not read this folder" : exception.getMessage();
            }
            String problem = error;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                choose.setEnabled(true);
                if (problem != null) {
                    if (save && !tree.equals(GameDataFolder.selection(this))) releaseFolder(tree);
                    status.setText(problem + ". Choose the folder that contains Anims, DATA, Music, and SOUNDS.");
                    play.setEnabled(fromGame || GameDataFolder.hasDefaultData(this));
                    return;
                }
                if (save) {
                    Uri previous = GameDataFolder.selection(this);
                    GameDataFolder.preferences(this).edit().putString("folder", tree.toString()).apply();
                    if (!fromGame && !tree.equals(previous)) releaseFolder(previous);
                }
                status.setText(fromGame ? "Game files found. The new folder takes effect when you relaunch the game."
                        : "Game files found in the selected folder.");
                play.setEnabled(true);
                if (autoLaunch) launch();
            });
        }, "MM7 game data check").start();
    }

    private void releaseFolder(Uri tree) {
        if (tree == null) return;
        try {
            getContentResolver().releasePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (SecurityException ignored) {
            // The provider may already have revoked access.
        }
    }

    private void launch() {
        if (!fromGame) {
            Uri folder = GameDataFolder.selection(this);
            for (android.content.UriPermission permission : getContentResolver().getPersistedUriPermissions()) {
                if (!permission.getUri().equals(folder)) releaseFolder(permission.getUri());
            }
            startActivity(new Intent(this, OpenEnroth.class));
        }
        finish();
    }
}
