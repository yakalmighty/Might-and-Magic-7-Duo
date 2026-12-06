package org.openenroth.game;

import static android.view.KeyEvent.*;

import android.app.Presentation;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.pdf.PdfRenderer;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.hardware.display.DisplayManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.Display;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.SurfaceView;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.ScrollView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import org.libsdl.app.SDLActivity;

public class OpenEnroth extends SDLActivity implements DisplayManager.DisplayListener {
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Handler keyReleases = new Handler(Looper.getMainLooper());
    private final Set<Integer> heldKeys = new HashSet<>();
    private DisplayManager displays;
    private Presentation deck;
    private GameDataFolder gameDataFolder;

    public String[] getGameDataEntries() {
        return gameDataFolder == null ? null : gameDataFolder.nativeEntries();
    }

    public int openGameDataFile(String path) {
        return gameDataFolder == null ? -1 : gameDataFolder.open(this, path);
    }
    private final ArrayList<View> themedPanels = new ArrayList<>();
    private Bitmap deckTheme;
    private int deckThemeVersion;
    private ImageButton donationButton;
    private Button updatesButton;
    private GameUpdater updater;
    private boolean resumed;
    private boolean cameraInputSeen;
    private static final int HUD_WIDTH = 480;
    private static final int MAP_HEIGHT = 336;
    private static final int STATUS_HEIGHT = 28;
    private static final int PARTY_STRIP_HEIGHT = STATUS_HEIGHT + 90;
    private static final int HUD_PIXELS = HUD_WIDTH * (MAP_HEIGHT + PARTY_STRIP_HEIGHT);
    private static final int COMPANION_WIDTH = 64;
    private static final int COMPANION_HEIGHT = 74;
    private static final int PARTY_STATE_INDEX = HUD_PIXELS + 2 * COMPANION_WIDTH * COMPANION_HEIGHT;
    private static final int MENU_WIDTH = 468;
    private static final int MENU_HEIGHT = 352;
    private static final int MENU_BOOK = 1;
    private static final int MENU_PARTY = 2;
    private static final int MENU_SPELLBOOK = 3;
    private static final int GAME_WIDTH = 640;
    private static final int GAME_HEIGHT = 480;
    private static final int JOURNAL_TAB = 2;
    private static final int[] JOURNAL_ICONS = {
        R.drawable.action_map, R.drawable.action_quests, R.drawable.action_notes, R.drawable.action_history,
        R.drawable.action_party_sheet, R.drawable.action_spellbook, R.drawable.action_inventory, R.drawable.action_rest
    };
    private static final int GAME_MENU_PAGE = -1;
    private static final int CONTROLS_TAB = 3;
    private static final int GUIDE_TAB = 4;
    private static final String[] CONTROLLER_BUTTONS = {
            "A", "B", "X", "Y", "LB", "RB", "LT", "RT",
            "View", "Menu", "L3", "R3", "D-pad up", "D-pad down", "D-pad left", "D-pad right",
    };
    private static final String[] CONTROLLER_ACTIONS = {
            "Unassigned", "Interact", "Pass turn", "Jump", "Spellbook", "Quick spell", "Attack",
            "Fly down", "Fly up", "Turn mode", "Pause menu", "Toggle run", "Center view",
            "Inventory", "Rest", "Map", "Quests", "Cycle hero", "Quick save", "Quick load", "Yell", "Land",
    };
    private final int[] controllerBindings = new int[CONTROLLER_BUTTONS.length];
    private static native void setHandheldDisplay(boolean enabled);
    private static native String[] readHandheldGuide(int previousVersion);
    private static native int[] readHandheldTheme(int previousVersion);
    private static native int readHandheldHud(int[] pixels, int lastVersion);
    private static native int readHandheldMenu(int[] pixels, int lastVersion);
    private static native void setHandheldSticks(float moveX, float moveY, float lookX, float lookY);
    private static native void setHandheldBindings(int[] bindings);
    private static native boolean postGamepadButton(int keyCode, boolean pressed, boolean repeat);
    private static native String[] readHandheldChoices(int lastVersion);
    private static native void selectHandheldChoice(int version, int index);
    private static native boolean canTouchAim();
    private static native int readHandheldCombat();
    private static native int readHandheldGold();
    private static native String[] readHandheldHistory(int previousVersion);
    private static final int MAIN_MENU_VISIBLE = 1;
    private static final int DONATION_SELECTED = 2;
    private static final int DONATION_REQUESTED = 4;
    private static final int UPDATES_SELECTED = 8;
    private static final int UPDATES_REQUESTED = 16;
    private static native int readMainMenuState();
    private static native String[] readPartyCreation(int previousVersion);
    private static native int[] readPartyCreationPortrait(int session, int face);
    private static native void editPartyCreation(int session, int hero, int action, int option, String name);
    private static native void setTouchAim(boolean held, int dx, int dy);
    private static native void requestPauseCommand(int command);

    private View liveMap;
    private Runnable toggleGameMenu;
    private boolean startOpenedDeckMenu;
    private FrameLayout deckRoot;
    private int selectedDeckTab;
    private Button runModeButton;
    private Button turnModeButton;
    private long spellbookTouchStart;
    private int spellbookTouchDevice;
    private float pointerX;
    private float pointerY;
    private View aimSurface;
    private boolean aiming;
    private float aimX;
    private float aimY;
    private final Runnable startTouchAim = () -> {
        if (aimSurface != null && canTouchAim()) {
            aiming = true;
            setTouchAim(true, 0, 0);
        }
    };

    @Override
    protected String[] getArguments() {
        if (gameDataFolder != null) {
            GameDataFolder.importSaves(this, GameDataFolder.selection(this), null);
        } else {
            File directory = GameDataFolder.findDefaultData(this);
            if (directory != null) {
                GameDataFolder.importSaves(this, null, directory);
                return new String[]{"--data-path", directory.getAbsolutePath()};
            }
        }
        return super.getArguments();
    }

    @Override
    protected void onCreate(Bundle state) {
        Uri selectedFolder = GameDataFolder.selection(this);
        if (selectedFolder != null) {
            try {
                gameDataFolder = GameDataFolder.read(this, selectedFolder);
            } catch (IOException | RuntimeException exception) {
                android.util.Log.w("MightAndMagic7D", "Saved game folder unavailable", exception);
            }
        }
        super.onCreate(state);
        SharedPreferences preferences = getSharedPreferences("controller", MODE_PRIVATE);
        for (int i = 0; i < controllerBindings.length; i++) {
            int action = preferences.getInt(CONTROLLER_BUTTONS[i], i + 1);
            controllerBindings[i] = action >= 0 && action < CONTROLLER_ACTIONS.length ? action : i + 1;
        }
        if (!mBrokenLibraries) {
            setHandheldBindings(controllerBindings);
            addDonationButton();
            addUpdatesButton();
        }
        displays = (DisplayManager) getSystemService(DISPLAY_SERVICE);
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        displays.registerDisplayListener(this, ui);
        refreshDeck();
        if (donationButton != null) {
            ui.post(updateTitleActions);
            updater.onResume();
        }
    }

    @Override
    protected void onPause() {
        finishTouchAim();
        resumed = false;
        ui.removeCallbacks(updateTitleActions);
        displays.unregisterDisplayListener(this);
        closeDeck();
        super.onPause();
    }

    private final Runnable updateTitleActions = new Runnable() {
        @Override
        public void run() {
            int state = readMainMenuState();
            boolean visible = (state & MAIN_MENU_VISIBLE) != 0;
            boolean selected = (state & DONATION_SELECTED) != 0;
            donationButton.setVisibility(visible ? View.VISIBLE : View.GONE);
            if (selected != donationButton.isSelected()) {
                donationButton.setSelected(selected);
                donationButton.setBackground(tile(OpenEnroth.this, selected ? 0xff65502e : 0xff2d3737));
            }
            updatesButton.setVisibility(visible ? View.VISIBLE : View.GONE);
            boolean updatesFocused = (state & UPDATES_SELECTED) != 0;
            if (updatesFocused != updatesButton.isSelected()) {
                updatesButton.setSelected(updatesFocused);
                updatesButton.setBackground(tile(OpenEnroth.this, updatesFocused ? 0xff65502e : 0xff2d3737));
            }
            if (visible && (state & DONATION_REQUESTED) != 0) {
                openDonationPage();
            }
            if (visible && (state & UPDATES_REQUESTED) != 0) {
                updater.check();
            }
            if (resumed) {
                ui.postDelayed(this, 150);
            }
        }
    };

    private void addDonationButton() {
        donationButton = new ImageButton(this);
        donationButton.setContentDescription("Donate on Ko-fi");
        donationButton.setImageResource(R.drawable.menu_coffee);
        donationButton.setBackground(tile(this, 0xff2d3737));
        int inset = dp(this, 9);
        donationButton.setPadding(inset, inset, inset, inset);
        donationButton.setVisibility(View.GONE);
        donationButton.setOnClickListener(view -> openDonationPage());
        FrameLayout.LayoutParams slot = new FrameLayout.LayoutParams(
                dp(this, 44), dp(this, 44), Gravity.BOTTOM | Gravity.LEFT);
        slot.leftMargin = dp(this, 12);
        slot.bottomMargin = dp(this, 12);
        addContentView(donationButton, slot);
    }

    private void addUpdatesButton() {
        updater = new GameUpdater(this);
        updatesButton = new Button(this);
        updatesButton.setText("Check for updates");
        updatesButton.setTextColor(0xffffebbd);
        updatesButton.setTextSize(14);
        updatesButton.setTypeface(Typeface.SERIF, Typeface.BOLD);
        updatesButton.setAllCaps(false);
        updatesButton.setBackground(tile(this, 0xff2d3737));
        updatesButton.setVisibility(View.GONE);
        updatesButton.setOnClickListener(view -> updater.check());
        FrameLayout.LayoutParams slot = new FrameLayout.LayoutParams(
                dp(this, 152), dp(this, 44), Gravity.BOTTOM | Gravity.LEFT);
        slot.leftMargin = dp(this, 12);
        slot.bottomMargin = dp(this, 64);
        addContentView(updatesButton, slot);
    }

    private void openDonationPage() {
        Intent donation = new Intent(Intent.ACTION_VIEW, Uri.parse("https://ko-fi.com/yakalmighty"));
        try {
            startActivity(donation);
        } catch (ActivityNotFoundException exception) {
            Toast.makeText(this, "No browser available to open Ko-fi", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        return (mSurface != null && trackTouchAim(mSurface, event)) || super.dispatchTouchEvent(event);
    }

    private boolean trackTouchAim(View surface, MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN && aimSurface == null && !mBrokenLibraries && canTouchAim()) {
            aimSurface = surface;
            aimX = event.getX();
            aimY = event.getY();
            ui.postDelayed(startTouchAim, 160);
            return true;
        }
        if (aimSurface != surface) {
            return false;
        }
        if (action == MotionEvent.ACTION_MOVE && aiming) {
            float scale = GAME_WIDTH / (float) Math.max(1, surface.getWidth());
            int dx = Math.round((event.getX() - aimX) * scale);
            int dy = Math.round((event.getY() - aimY) * scale);
            if (dx != 0 || dy != 0) {
                setTouchAim(true, dx, dy);
                aimX += dx / scale;
                aimY += dy / scale;
            }
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL
                || (action == MotionEvent.ACTION_POINTER_UP && event.getActionIndex() == 0)) {
            finishTouchAim();
        }
        return true;
    }

    private void finishTouchAim() {
        ui.removeCallbacks(startTouchAim);
        if (aiming) {
            setTouchAim(false, 0, 0);
        }
        aiming = false;
        aimSurface = null;
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        InputDevice device = event.getDevice();
        boolean gamepad = event.isFromSource(InputDevice.SOURCE_GAMEPAD)
                || (device != null && device.supportsSource(InputDevice.SOURCE_GAMEPAD));
        if (!mBrokenLibraries && gamepad
                && (event.getAction() == KeyEvent.ACTION_DOWN || event.getAction() == KeyEvent.ACTION_UP)) {
            if (event.getKeyCode() == KEYCODE_BUTTON_START) {
                if (event.getAction() == KeyEvent.ACTION_UP && startOpenedDeckMenu) {
                    startOpenedDeckMenu = false;
                    return true;
                }
                if (event.getAction() == KeyEvent.ACTION_DOWN && toggleGameMenu != null && deck != null
                        && (startOpenedDeckMenu || canTouchAim())) {
                    if (event.getRepeatCount() == 0 && !startOpenedDeckMenu) {
                        startOpenedDeckMenu = true;
                        toggleGameMenu.run();
                    }
                    return true;
                }
            }
            if (postGamepadButton(event.getKeyCode(), event.getAction() == KeyEvent.ACTION_DOWN,
                    event.getRepeatCount() > 0)) {
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent event) {
        boolean handled = readSticks(event);
        return super.dispatchGenericMotionEvent(event) || handled;
    }

    private boolean readSticks(MotionEvent event) {
        if (mBrokenLibraries || (event.getSource() & InputDevice.SOURCE_CLASS_JOYSTICK) == 0
                || event.getActionMasked() != MotionEvent.ACTION_MOVE) {
            return false;
        }
        InputDevice device = event.getDevice();
        boolean usesRotationAxes = hasStickPair(device, MotionEvent.AXIS_RX, MotionEvent.AXIS_RY)
                && !hasStickPair(device, MotionEvent.AXIS_Z, MotionEvent.AXIS_RZ);
        int horizontal = usesRotationAxes ? MotionEvent.AXIS_RX : MotionEvent.AXIS_Z;
        int vertical = usesRotationAxes ? MotionEvent.AXIS_RY : MotionEvent.AXIS_RZ;
        float lookX = event.getAxisValue(horizontal);
        float lookY = event.getAxisValue(vertical);
        if (!cameraInputSeen && Math.max(Math.abs(lookX), Math.abs(lookY)) > 0.18f) {
            android.util.Log.d("OpenEnrothHandheld", "SDL surface received right-stick movement");
            cameraInputSeen = true;
        }
        setHandheldSticks(event.getAxisValue(MotionEvent.AXIS_X), event.getAxisValue(MotionEvent.AXIS_Y), lookX, lookY);
        return true;
    }

    private boolean hasStickPair(InputDevice device, int horizontal, int vertical) {
        return hasCenteredAxis(device, horizontal) && hasCenteredAxis(device, vertical);
    }

    private boolean hasCenteredAxis(InputDevice device, int axis) {
        if (device != null) {
            for (InputDevice.MotionRange range : device.getMotionRanges()) {
                if ((range.getSource() & InputDevice.SOURCE_CLASS_JOYSTICK) != 0
                        && range.getAxis() == axis && range.getMin() < 0 && range.getMax() > 0) {
                    return true;
                }
            }
        }
        return false;
    }

    private void closeDeck() {
        themedPanels.clear();
        deckRoot = null;
        liveMap = null;
        if (deck != null) {
            setHandheldDisplay(false);
        }
        releaseInputs();
        if (deck != null) {
            deck.dismiss();
            deck = null;
        }
    }

    private void releaseInputs() {
        keyReleases.removeCallbacksAndMessages(null);
        if (spellbookTouchStart != 0) {
            sendSpellbookTouch(MotionEvent.ACTION_UP);
            spellbookTouchStart = 0;
        }
        for (int key : heldKeys) {
            onNativeKeyUp(key);
        }
        heldKeys.clear();
    }

    @Override public void onDisplayAdded(int id) { refreshDeck(); }
    @Override public void onDisplayRemoved(int id) { refreshDeck(); }
    @Override public void onDisplayChanged(int id) { refreshDeck(); }

    private void refreshDeck() {
        if (!resumed || isFinishing() || mBrokenLibraries) {
            return;
        }
        int gameDisplay = getWindowManager().getDefaultDisplay().getDisplayId();
        if (deck != null && deck.isShowing() && deck.getDisplay().isValid()
                && deck.getDisplay().getState() != Display.STATE_OFF
                && deck.getDisplay().getDisplayId() != gameDisplay) {
            return;
        }
        closeDeck();
        for (Display display : displays.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)) {
            if (display.getDisplayId() == gameDisplay || display.getState() == Display.STATE_OFF) {
                continue;
            }
            Presentation candidate = new Presentation(this, display);
            Window window = candidate.getWindow();
            // Keep gamepad and SDL focus with the game while accepting touch on this window.
            window.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_FULLSCREEN);
            window.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
            candidate.setContentView(makeDeck(candidate.getContext()));
            candidate.setOnDismissListener(dialog -> {
                if (deck == candidate) {
                    releaseInputs();
                    themedPanels.clear();
                    deckRoot = null;
                    liveMap = null;
                    setHandheldDisplay(false);
                    deck = null;
                }
            });
            try {
                candidate.show();
                window.setLayout(-1, -1);
                deck = candidate;
                setHandheldDisplay(true);
                return;
            } catch (WindowManager.InvalidDisplayException | WindowManager.BadTokenException ignored) {
                // The display may have disappeared or Android may reserve it for another task.
            }
        }
    }

    private View makeDeck(Context context) {
        FrameLayout root = new FrameLayout(context);
        themedPanels.clear();
        deckRoot = root;
        LinearLayout panel = new LinearLayout(context);
        root.addView(panel, new FrameLayout.LayoutParams(-1, -1));
        panel.setOrientation(LinearLayout.VERTICAL);
        registerThemedPanel(panel);
        int padding = dp(context, 8);
        panel.setPadding(padding, padding, padding, padding);

        LinearLayout tabs = new LinearLayout(context);
        panel.addView(tabs, new LinearLayout.LayoutParams(-1, dp(context, 42)));
        LinearLayout rows = new LinearLayout(context);
        rows.setOrientation(LinearLayout.VERTICAL);
        panel.addView(rows, new LinearLayout.LayoutParams(-1, 0, 1));

        String[][] labels = {
            {"Attack", "Quick spell", "Spells", "Turn mode"},
            {"Map", "Quests", "Notes", "History",
             "Party sheet", "Spellbook", "Inventory", "Rest"},
            {"Load game", "Quick save", "Quick load", "Back",
             "Save menu", "Controls", "New game", "Pause options",
             "Dialog up", "Dialog down", "Confirm"}
        };
        int[][] keys = {
            {KEYCODE_A, KEYCODE_S, KEYCODE_C, KEYCODE_ENTER},
            {KEYCODE_M, KEYCODE_Q, KEYCODE_N, KEYCODE_H,
             KEYCODE_Z, KEYCODE_C, KEYCODE_I, KEYCODE_R},
            {KEYCODE_L, KEYCODE_F5, KEYCODE_F9, KEYCODE_ESCAPE,
             KEYCODE_S, KEYCODE_UNKNOWN, KEYCODE_N, KEYCODE_BUTTON_START,
             KEYCODE_DPAD_UP, KEYCODE_DPAD_DOWN, KEYCODE_ENTER}
        };
        String[] pages = {"Combat", "Journal & party"};
        Button[] tabButtons = new Button[pages.length + 3];
        Button map = addButton(tabs, "Live map", true);
        tabButtons[0] = map;
        map.setOnClickListener(view -> showLiveMap(rows, tabButtons));
        for (int page = 0; page < pages.length; page++) {
            final int selection = page;
            Button tab = addButton(tabs, pages[page], true);
            tabButtons[page + 1] = tab;
            tab.setOnClickListener(view -> showPage(rows, tabButtons, labels[selection], keys[selection], selection + 1));
        }
        Button controls = addButton(tabs, "Controls", true);
        tabButtons[CONTROLS_TAB] = controls;
        controls.setOnClickListener(view -> showControllerMapping(rows, tabButtons));
        Button guide = addButton(tabs, "Guide", true);
        tabButtons[GUIDE_TAB] = guide;
        guide.setOnClickListener(view -> {
            selectTab(rows, tabButtons, GUIDE_TAB);
            rows.addView(new GuidePanel(rows.getContext()), new LinearLayout.LayoutParams(-1, -1));
        });
        toggleGameMenu = new Runnable() {
            private int previousTab;

            @Override
            public void run() {
                if (selectedDeckTab == GAME_MENU_PAGE) {
                    tabButtons[previousTab].performClick();
                } else {
                    previousTab = selectedDeckTab;
                    showPage(rows, tabButtons, labels[2], keys[2], GAME_MENU_PAGE);
                }
            }
        };
        showLiveMap(rows, tabButtons);
        root.post(() -> {
            watchTheme(root);
            watchConversation(root);
            watchMenu(root);
            watchCombat(root, tabButtons);
            root.addView(new PartyCreationPanel(root), new FrameLayout.LayoutParams(-1, -1));
        });
        return root;
    }

    private void selectTab(LinearLayout rows, Button[] tabs, int selected) {
        finishTouchAim();
        releaseInputs();
        liveMap = null;
        runModeButton = null;
        turnModeButton = null;
        selectedDeckTab = selected;
        rows.removeAllViews();
        for (int i = 0; i < tabs.length; i++) {
            tabs[i].setBackground(tile(rows.getContext(), i == selected ? 0xff65502e : 0xff2d3737));
            tabs[i].setSelected(i == selected);
        }
    }

    private void showLiveMap(LinearLayout rows, Button[] tabs) {
        selectTab(rows, tabs, 0);
        Context context = rows.getContext();
        LinearLayout content = new LinearLayout(context);
        rows.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));
        FrameLayout mapSlot = new FrameLayout(context);
        content.addView(mapSlot, new LinearLayout.LayoutParams(0, -1, 3));
        TextView empty = new TextView(context);
        empty.setText("The live map appears during gameplay");
        empty.setTextColor(0xffffebbd);
        empty.setTypeface(Typeface.SERIF);
        empty.setGravity(Gravity.CENTER);
        mapSlot.addView(empty, new FrameLayout.LayoutParams(-1, -1));

        Bitmap hud = Bitmap.createBitmap(HUD_WIDTH, MAP_HEIGHT + PARTY_STRIP_HEIGHT, Bitmap.Config.ARGB_8888);
        HudImage map = new HudImage(context, hud, new Rect(0, 0, HUD_WIDTH, MAP_HEIGHT), true);
        map.setContentDescription("Live party map. Hold and drag to aim");
        map.setOnTouchListener((view, event) -> trackTouchAim(map, event));
        map.setVisibility(View.INVISIBLE);
        mapSlot.addView(map, new FrameLayout.LayoutParams(-1, -1));
        liveMap = map;

        LinearLayout party = new LinearLayout(context);
        party.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams partyParams = new LinearLayout.LayoutParams(0, -1, 2);
        partyParams.leftMargin = dp(context, 8);
        content.addView(party, partyParams);
        TextView turn = createTurnLabel(context);
        party.addView(turn, new LinearLayout.LayoutParams(-1, dp(context, 26)));
        TextView gold = panelLabel(party, "", 26, 16);
        HudImage[] portraits = new HudImage[4];
        for (int rowIndex = 0; rowIndex < 2; rowIndex++) {
            LinearLayout row = new LinearLayout(context);
            party.addView(row, new LinearLayout.LayoutParams(-1, 0, 1));
            for (int column = 0; column < 2; column++) {
                int hero = rowIndex * 2 + column;
                HudImage portrait = createHeroPortrait(context, hud, hero);
                LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(0, -1, 1);
                cell.setMargins(dp(context, 2), dp(context, 2), dp(context, 2), dp(context, 2));
                row.addView(portrait, cell);
                portraits[hero] = portrait;
            }
        }
        Bitmap companions = Bitmap.createBitmap(COMPANION_WIDTH, 2 * COMPANION_HEIGHT, Bitmap.Config.ARGB_8888);
        LinearLayout companionRow = new LinearLayout(context);
        companionRow.setGravity(Gravity.CENTER);
        companionRow.setVisibility(View.GONE);
        party.addView(companionRow, new LinearLayout.LayoutParams(-1, dp(context, 57)));
        for (int slot = 0; slot < 2; slot++) {
            int key = KEYCODE_5 + slot;
            int y = slot * COMPANION_HEIGHT;
            HudImage portrait = new HudImage(context, companions,
                    new Rect(0, y, COMPANION_WIDTH, y + COMPANION_HEIGHT), false);
            portrait.setContentDescription("Talk to companion " + (slot + 1));
            portrait.setOnClickListener(view -> pulseKey(key));
            portrait.setFocusable(false);
            LinearLayout.LayoutParams thumb = new LinearLayout.LayoutParams(dp(context, 50), -1);
            thumb.setMargins(dp(context, 4), dp(context, 2), dp(context, 4), dp(context, 2));
            companionRow.addView(portrait, thumb);
        }
        party.setVisibility(View.INVISIBLE);

        HudImage status = new HudImage(context, hud, new Rect(0, MAP_HEIGHT, 468, MAP_HEIGHT + STATUS_HEIGHT), false);
        status.setVisibility(View.INVISIBLE);
        rows.addView(status, new LinearLayout.LayoutParams(-1, dp(context, 21)));

        LinearLayout actions = new LinearLayout(context);
        rows.addView(actions, new LinearLayout.LayoutParams(-1, dp(context, 44)));
        String[] labels = {"Interact", "Attack", "Quick spell", "Spells", "Run mode", "Inventory", "Back"};
        int[] keys = {KEYCODE_SPACE, KEYCODE_A, KEYCODE_S, KEYCODE_C, KEYCODE_U, KEYCODE_I, KEYCODE_ESCAPE};
        int[] icons = {R.drawable.action_interact, R.drawable.action_attack, R.drawable.action_quick_spell,
                R.drawable.action_spellbook, R.drawable.action_run, R.drawable.action_inventory, R.drawable.action_back};
        for (int i = 0; i < keys.length; i++) {
            int key = keys[i];
            Button action = addButton(actions, labels[i], true);
            setActionIcon(action, icons[i], 19);
            if (key == KEYCODE_U) {
                runModeButton = action;
            }
            action.setOnClickListener(view -> pulseKey(key));
        }

        int[] pixels = new int[PARTY_STATE_INDEX + 1];
        map.post(() -> refreshLiveMap(map, party, status, empty, turn, gold, portraits, hud,
                companionRow, companions, pixels, 0));
    }

    private void refreshLiveMap(View map, View party, View status, View empty, TextView turn, TextView gold,
            HudImage[] portraits, Bitmap hud, LinearLayout companionRow,
            Bitmap companions, int[] pixels, int previous) {
        if (liveMap != map || !resumed) {
            return;
        }
        int oldPartyState = previous == 0 ? -1 : pixels[PARTY_STATE_INDEX];
        int version = readHandheldHud(pixels, previous);
        if (version != 0 && version != previous) {
            gold.setText("Gold  " + NumberFormat.getIntegerInstance().format(readHandheldGold()));
            hud.setPixels(pixels, 0, HUD_WIDTH, 0, 0, HUD_WIDTH, MAP_HEIGHT + PARTY_STRIP_HEIGHT);
            map.invalidate();
            status.invalidate();
            for (HudImage portrait : portraits) {
                portrait.invalidate();
            }
            int state = pixels[PARTY_STATE_INDEX];
            int visibleCompanions = state >> 5;
            if (visibleCompanions != 0) {
                companions.setPixels(pixels, HUD_PIXELS, COMPANION_WIDTH, 0, 0,
                        COMPANION_WIDTH, 2 * COMPANION_HEIGHT);
                for (int i = 0; i < companionRow.getChildCount(); i++) {
                    companionRow.getChildAt(i).invalidate();
                }
            }
            if (state != oldPartyState) {
                companionRow.setVisibility(visibleCompanions == 0 ? View.GONE : View.VISIBLE);
                for (int i = 0; i < companionRow.getChildCount(); i++) {
                    companionRow.getChildAt(i).setVisibility((visibleCompanions & (1 << i)) == 0 ? View.GONE : View.VISIBLE);
                }
                updatePartyTurn(turn, portraits, state);
            }
        }
        if ((version == 0) != (previous == 0)) {
            map.setVisibility(version == 0 ? View.INVISIBLE : View.VISIBLE);
            party.setVisibility(version == 0 ? View.INVISIBLE : View.VISIBLE);
            status.setVisibility(version == 0 ? View.INVISIBLE : View.VISIBLE);
            empty.setVisibility(version == 0 ? View.VISIBLE : View.INVISIBLE);
        }
        ui.postDelayed(() -> refreshLiveMap(map, party, status, empty, turn, gold, portraits, hud,
                companionRow, companions, pixels, version), 80);
    }

    private TextView createTurnLabel(Context context) {
        TextView turn = new TextView(context);
        turn.setGravity(Gravity.CENTER);
        turn.setTextColor(0xffffebbd);
        turn.setTextSize(14);
        turn.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        turn.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        return turn;
    }

    private HudImage createHeroPortrait(Context context, Bitmap hud, int hero) {
        int x = hero * 115 + 22;
        HudImage portrait = new HudImage(context, hud,
                new Rect(x, MAP_HEIGHT + STATUS_HEIGHT, x + 92, MAP_HEIGHT + PARTY_STRIP_HEIGHT), false);
        portrait.setContentDescription("Select hero " + (hero + 1));
        portrait.setOnClickListener(view -> pulseKey(KEYCODE_1 + hero));
        portrait.setFocusable(false);
        return portrait;
    }

    private void updatePartyTurn(TextView turn, HudImage[] portraits, int state) {
        int hero = state & 7;
        int phase = (state >> 3) & 3;
        String label;
        switch (phase) {
            case 1: label = "Party movement"; break;
            case 2: label = "Hero " + hero + "'s turn"; break;
            case 3: label = "Enemy turn"; break;
            default: label = hero == 0 ? "Party" : "Hero " + hero + " selected"; break;
        }
        turn.setText(label);
        turn.setTextColor(phase == 3 ? 0xffffb895 : 0xffffebbd);
        for (int i = 0; i < portraits.length; i++) {
            portraits[i].setHighlight(hero == i + 1, phase == 2);
            portraits[i].setContentDescription("Select hero " + (i + 1)
                    + (hero == i + 1 && phase == 2 ? ", current turn" : ""));
        }
    }

    private void addPartyStrip(LinearLayout rows, LinearLayout.LayoutParams params) {
        Context context = rows.getContext();
        LinearLayout strip = new LinearLayout(context);
        strip.setOrientation(LinearLayout.VERTICAL);
        rows.addView(strip, params);
        strip.setVisibility(View.INVISIBLE);

        TextView turn = createTurnLabel(context);
        strip.addView(turn, new LinearLayout.LayoutParams(-1, dp(context, 25)));
        LinearLayout party = new LinearLayout(context);
        strip.addView(party, new LinearLayout.LayoutParams(-1, 0, 1));

        Bitmap hud = Bitmap.createBitmap(HUD_WIDTH, MAP_HEIGHT + PARTY_STRIP_HEIGHT, Bitmap.Config.ARGB_8888);
        HudImage[] portraits = new HudImage[4];
        for (int hero = 0; hero < portraits.length; hero++) {
            portraits[hero] = createHeroPortrait(context, hud, hero);
            party.addView(portraits[hero], new LinearLayout.LayoutParams(0, -1, 1));
        }

        int[] pixels = new int[PARTY_STATE_INDEX + 1];
        strip.post(new Runnable() {
            private int previousVersion;

            @Override
            public void run() {
                if (!resumed || !strip.isAttachedToWindow()) {
                    return;
                }
                int previousState = previousVersion == 0 ? -1 : pixels[PARTY_STATE_INDEX];
                int version = readHandheldHud(pixels, previousVersion);
                if (version != 0 && version != previousVersion) {
                    int top = MAP_HEIGHT + STATUS_HEIGHT;
                    hud.setPixels(pixels, top * HUD_WIDTH, HUD_WIDTH, 0, top,
                            HUD_WIDTH, PARTY_STRIP_HEIGHT - STATUS_HEIGHT);
                    for (HudImage portrait : portraits) {
                        portrait.invalidate();
                    }
                    int state = pixels[PARTY_STATE_INDEX];
                    if (state != previousState) {
                        updatePartyTurn(turn, portraits, state);
                    }
                }
                if ((version == 0) != (previousVersion == 0)) {
                    strip.setVisibility(version == 0 ? View.INVISIBLE : View.VISIBLE);
                }
                previousVersion = version;
                ui.postDelayed(this, 80);
            }
        });
    }

    private static class HudImage extends View {
        private final Bitmap bitmap;
        private final Rect source;
        private final boolean fill;
        private final Rect destination = new Rect();
        private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        private int highlight;
        private float borderWidth;

        void setHighlight(boolean selected, boolean activeTurn) {
            highlight = selected ? (activeTurn ? 0xffffd573 : 0xffbf9657) : 0;
            borderWidth = activeTurn ? 5 * getResources().getDisplayMetrics().density
                    : 2 * getResources().getDisplayMetrics().density;
            invalidate();
        }

        HudImage(Context context, Bitmap bitmap, Rect source, boolean fill) {
            super(context);
            this.bitmap = bitmap;
            this.source = source;
            this.fill = fill;
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldWidth, int oldHeight) {
            float widthScale = (float) w / source.width();
            float heightScale = (float) h / source.height();
            float scale = fill ? Math.max(widthScale, heightScale) : Math.min(widthScale, heightScale);
            int width = Math.round(source.width() * scale);
            int height = Math.round(source.height() * scale);
            destination.set((w - width) / 2, (h - height) / 2, (w + width) / 2, (h + height) / 2);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            canvas.drawBitmap(bitmap, source, destination, paint);
            if (highlight != 0) {
                float inset = borderWidth / 2;
                paint.setColor(highlight);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(borderWidth);
                canvas.drawRect(destination.left + inset, destination.top + inset,
                        destination.right - inset, destination.bottom - inset, paint);
                paint.setStyle(Paint.Style.FILL);
            }
        }
    }

    private void showPage(LinearLayout rows, Button[] tabs, String[] labels, int[] keys, int page) {
        selectTab(rows, tabs, page);
        if (page == 1) {
            addCombatHistory(rows);
            addPartyStrip(rows, new LinearLayout.LayoutParams(-1, dp(rows.getContext(), 80)));
        }
        for (int start = 0; start < labels.length; start += 4) {
            LinearLayout row = new LinearLayout(rows.getContext());
            rows.addView(row, page == 1
                    ? new LinearLayout.LayoutParams(-1, dp(rows.getContext(), 66))
                    : new LinearLayout.LayoutParams(-1, 0, 1));
            for (int index = start; index < Math.min(start + 4, labels.length); index++) {
                Button button = addButton(row, labels[index], false);
                int key = keys[index];
                if (key == KEYCODE_UNKNOWN) {
                    button.setOnClickListener(view -> tabs[CONTROLS_TAB].performClick());
                    continue;
                }
                if (page == 1) {
                    int icon = key == KEYCODE_A ? R.drawable.action_attack
                            : key == KEYCODE_S ? R.drawable.action_quick_spell
                            : key == KEYCODE_C ? R.drawable.action_spellbook : R.drawable.action_turn_mode;
                    button.setTextSize(14);
                    setActionIcon(button, icon, 24);
                    if (key == KEYCODE_ENTER) {
                        turnModeButton = button;
                    }
                }
                if (page == JOURNAL_TAB) {
                    setActionIcon(button, JOURNAL_ICONS[index], 52);
                }
                button.setOnClickListener(view -> {
                    if (page == GAME_MENU_PAGE && key == KEYCODE_ESCAPE) {
                        toggleGameMenu.run();
                        return;
                    }
                    if (page == GAME_MENU_PAGE && key == KEYCODE_BUTTON_START) {
                        toggleGameMenu.run();
                        pulseKey(KEYCODE_ESCAPE);
                        return;
                    }
                    if (page == GAME_MENU_PAGE && canTouchAim()) {
                        switch (key) {
                        case KEYCODE_L: requestPauseCommand(0); return;
                        case KEYCODE_S: requestPauseCommand(1); return;
                        case KEYCODE_N: requestPauseCommand(2); return;
                        default: break;
                        }
                    }
                    pulseKey(key);
                });
            }
        }
        if (page == JOURNAL_TAB) {
            addPartyStrip(rows, new LinearLayout.LayoutParams(-1, 0, 1));
        }
    }

    private TextView panelLabel(LinearLayout parent, String label, int height, int textSize) {
        Context context = parent.getContext();
        TextView title = new TextView(context);
        title.setText(label);
        title.setGravity(Gravity.CENTER);
        title.setTypeface(Typeface.SERIF, Typeface.BOLD);
        title.setTextColor(0xffffebbd);
        title.setTextSize(textSize);
        title.setBackground(tile(context, 0xff2d3737));
        LinearLayout.LayoutParams frame = new LinearLayout.LayoutParams(-1, dp(context, height));
        int gap = dp(context, 3);
        frame.setMargins(gap, gap, gap, gap);
        parent.addView(title, frame);
        return title;
    }


    private void addCombatHistory(LinearLayout rows) {
        Context context = rows.getContext();
        panelLabel(rows, "Combat & loot history", 28, 15);
        ScrollView scroll = new ScrollView(context);
        scroll.setBackground(tile(context, 0xff2f241c));
        rows.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        TextView history = new TextView(context);
        history.setTextColor(0xffffebbd);
        history.setTextSize(16);
        int padding = dp(context, 8);
        history.setPadding(padding, padding, padding, padding);
        scroll.addView(history);
        scroll.post(new Runnable() {
            private int version;

            @Override
            public void run() {
                if (!scroll.isAttachedToWindow() || !resumed) {
                    return;
                }
                String[] update = readHandheldHistory(version);
                if (update != null) {
                    version = Integer.parseInt(update[0]);
                    boolean atBottom = !scroll.canScrollVertically(1);
                    history.setText(update.length == 1 ? "No combat or loot recorded yet"
                            : String.join("\n", Arrays.copyOfRange(update, 1, update.length)));
                    if (atBottom) {
                        scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
                    }
                }
                scroll.postDelayed(this, 200);
            }
        });
    }

    private void setActionIcon(Button button, int resource, int sizeDp) {
        button.setTextColor(0xff392519);
        button.setBackground(engravedActionBackground(button.getContext(), false));
        Drawable icon = button.getContext().getDrawable(resource);
        int size = dp(button.getContext(), sizeDp);
        icon.setBounds(0, 0, size, size);
        button.setCompoundDrawables(null, icon, null, null);
        int gap = dp(button.getContext(), sizeDp > 24 ? 12 : sizeDp == 24 ? 4 : 1);
        button.setCompoundDrawablePadding(gap);
        if (sizeDp >= 24) {
            button.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
                int inset = Math.max(0, (bottom - top - size - gap - button.getLineHeight()) / 2);
                if (inset != button.getPaddingTop()) {
                    button.setPadding(button.getPaddingLeft(), inset, button.getPaddingRight(), inset);
                }
            });
        }
    }

    private GradientDrawable engravedActionBackground(Context context, boolean selected) {
        int[] colors = selected ? new int[]{0xffe7c586, 0xffb78947}
                : new int[]{0xffdec7a9, 0xffad8d6f};
        GradientDrawable shape = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, colors);
        shape.setCornerRadius(dp(context, 4));
        shape.setStroke(dp(context, selected ? 2 : 1), selected ? 0xff765020 : 0xff846e55);
        return shape;
    }

    private void updateModeButton(Button button, boolean active) {
        if (button != null && button.isSelected() != active) {
            button.setSelected(active);
            button.setBackground(engravedActionBackground(button.getContext(), active));
        }
    }

    private void watchCombat(FrameLayout root, Button[] tabs) {
        Runnable update = new Runnable() {
            private static final int COMBAT_TAB = 1;
            private int returnTab = -1;
            private boolean inCombat;

            @Override
            public void run() {
                if (root != deckRoot || !resumed) {
                    return;
                }
                int state = readHandheldCombat();
                if (state >= 0) {
                    boolean combat = (state & 1) != 0;
                    if (combat && !inCombat && selectedDeckTab != COMBAT_TAB
                            && selectedDeckTab != GUIDE_TAB && selectedDeckTab != GAME_MENU_PAGE) {
                        returnTab = selectedDeckTab;
                        tabs[COMBAT_TAB].performClick();
                    } else if (!combat && inCombat) {
                        if (returnTab >= 0 && selectedDeckTab == COMBAT_TAB) {
                            tabs[returnTab].performClick();
                        }
                        returnTab = -1;
                    }
                    inCombat = combat;
                    updateModeButton(runModeButton, (state & 2) != 0);
                    updateModeButton(turnModeButton, (state & 4) != 0);
                }
                ui.postDelayed(this, 150);
            }
        };
        update.run();
    }

    private void saveControllerBindings() {
        SharedPreferences.Editor editor = getSharedPreferences("controller", MODE_PRIVATE).edit();
        for (int i = 0; i < controllerBindings.length; i++) {
            editor.putInt(CONTROLLER_BUTTONS[i], controllerBindings[i]);
        }
        editor.apply();
        setHandheldBindings(controllerBindings);
    }

    private LinearLayout controllerList(LinearLayout rows, Button[] tabs, String title) {
        selectTab(rows, tabs, CONTROLS_TAB);
        Context context = rows.getContext();
        TextView heading = new TextView(context);
        heading.setText(title);
        heading.setTextColor(0xffffebbd);
        heading.setTextSize(16);
        heading.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        heading.setGravity(Gravity.CENTER);
        rows.addView(heading, new LinearLayout.LayoutParams(-1, dp(context, 36)));

        ScrollView scroll = new ScrollView(context);
        rows.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        return list;
    }

    private LinearLayout controllerRow(LinearLayout parent, int height) {
        LinearLayout row = new LinearLayout(parent.getContext());
        parent.addView(row, new LinearLayout.LayoutParams(-1, dp(parent.getContext(), height)));
        return row;
    }

    private void showControllerMapping(LinearLayout rows, Button[] tabs) {
        selectTab(rows, tabs, CONTROLS_TAB);
        Context context = rows.getContext();
        LinearLayout layout = new LinearLayout(context);
        rows.addView(layout, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout left = new LinearLayout(context);
        left.setOrientation(LinearLayout.VERTICAL);
        layout.addView(left, new LinearLayout.LayoutParams(0, -1, 1));
        layout.addView(new XboxControllerView(context, button -> showControllerActions(rows, tabs, button)),
                new LinearLayout.LayoutParams(0, -1, 2.4f));
        LinearLayout right = new LinearLayout(context);
        right.setOrientation(LinearLayout.VERTICAL);
        layout.addView(right, new LinearLayout.LayoutParams(0, -1, 1));
        addControllerLabels(left, rows, tabs, new int[]{6, 4, 10, 8, 12, 13, 14, 15});
        addControllerLabels(right, rows, tabs, new int[]{7, 5, 3, 2, 1, 0, 9, 11});

        LinearLayout footer = controllerRow(rows, 42);
        TextView sticks = new TextView(context);
        sticks.setText("Left stick: Move   ·   Right stick: Aim");
        sticks.setTextColor(0xffffebbd);
        sticks.setTypeface(Typeface.SERIF, Typeface.BOLD);
        sticks.setGravity(Gravity.CENTER);
        sticks.setBackground(tile(context, 0xff2d3737));
        LinearLayout.LayoutParams hint = new LinearLayout.LayoutParams(0, -1, 2);
        int gap = dp(context, 3);
        hint.setMargins(gap, gap, gap, gap);
        footer.addView(sticks, hint);
        addButton(footer, "Game data setup", true).setOnClickListener(view -> {
            Intent setup = new Intent(this, GameSetupActivity.class);
            setup.putExtra(GameSetupActivity.SHOW_SETUP, true);
            startActivity(setup);
        });
        addButton(footer, "Popup keyboard", true).setOnClickListener(view -> showPopupKeyboard());
        addButton(footer, "Restore defaults", true).setOnClickListener(view -> {
            for (int i = 0; i < controllerBindings.length; i++) {
                controllerBindings[i] = i + 1;
            }
            saveControllerBindings();
            showControllerMapping(rows, tabs);
        });
    }

    private void showPopupKeyboard() {
        if (deckRoot == null || deckRoot.findViewWithTag("popupKeyboard") != null) {
            return;
        }
        Context context = deckRoot.getContext();
        LinearLayout keyboard = new LinearLayout(context);
        keyboard.setTag("popupKeyboard");
        keyboard.setOrientation(LinearLayout.VERTICAL);
        keyboard.setBackgroundResource(R.drawable.handheld_stone);
        keyboard.setClickable(true);
        deckRoot.addView(keyboard, new FrameLayout.LayoutParams(-1, -1));
        boolean[] shift = {false};
        boolean[] control = {false};
        boolean[] alt = {false};
        LinearLayout toolbar = controllerRow(keyboard, 38);
        addButton(toolbar, "Close keyboard", true).setOnClickListener(view -> deckRoot.removeView(keyboard));
        addButton(toolbar, "Shift", true).setOnClickListener(view -> toggleKeyboardModifier(view, shift));
        addButton(toolbar, "Ctrl", true).setOnClickListener(view -> toggleKeyboardModifier(view, control));
        addButton(toolbar, "Alt", true).setOnClickListener(view -> toggleKeyboardModifier(view, alt));

        String[][] labels = {
            {"Esc", "F1", "F2", "F3", "F4", "F5", "F6", "F7", "F8", "F9", "F10", "F11", "F12", "Del"},
            {"`", "1", "2", "3", "4", "5", "6", "7", "8", "9", "0", "-", "=", "Bksp"},
            {"Tab", "Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P", "[", "]", "\\"},
            {"A", "S", "D", "F", "G", "H", "J", "K", "L", ";", "'", "Enter"},
            {"Z", "X", "C", "V", "B", "N", "M", ",", ".", "/", "↑"},
            {"Home", "End", "PgUp", "PgDn", "Insert", "Space", "←", "↓", "→"}
        };
        int[][] keys = {
            {KEYCODE_ESCAPE, KEYCODE_F1, KEYCODE_F2, KEYCODE_F3, KEYCODE_F4, KEYCODE_F5, KEYCODE_F6,
             KEYCODE_F7, KEYCODE_F8, KEYCODE_F9, KEYCODE_F10, KEYCODE_F11, KEYCODE_F12, KEYCODE_FORWARD_DEL},
            {KEYCODE_GRAVE, KEYCODE_1, KEYCODE_2, KEYCODE_3, KEYCODE_4, KEYCODE_5, KEYCODE_6, KEYCODE_7,
             KEYCODE_8, KEYCODE_9, KEYCODE_0, KEYCODE_MINUS, KEYCODE_EQUALS, KEYCODE_DEL},
            {KEYCODE_TAB, KEYCODE_Q, KEYCODE_W, KEYCODE_E, KEYCODE_R, KEYCODE_T, KEYCODE_Y, KEYCODE_U,
             KEYCODE_I, KEYCODE_O, KEYCODE_P, KEYCODE_LEFT_BRACKET, KEYCODE_RIGHT_BRACKET, KEYCODE_BACKSLASH},
            {KEYCODE_A, KEYCODE_S, KEYCODE_D, KEYCODE_F, KEYCODE_G, KEYCODE_H, KEYCODE_J, KEYCODE_K,
             KEYCODE_L, KEYCODE_SEMICOLON, KEYCODE_APOSTROPHE, KEYCODE_ENTER},
            {KEYCODE_Z, KEYCODE_X, KEYCODE_C, KEYCODE_V, KEYCODE_B, KEYCODE_N, KEYCODE_M, KEYCODE_COMMA,
             KEYCODE_PERIOD, KEYCODE_SLASH, KEYCODE_DPAD_UP},
            {KEYCODE_MOVE_HOME, KEYCODE_MOVE_END, KEYCODE_PAGE_UP, KEYCODE_PAGE_DOWN, KEYCODE_INSERT,
             KEYCODE_SPACE, KEYCODE_DPAD_LEFT, KEYCODE_DPAD_DOWN, KEYCODE_DPAD_RIGHT}
        };
        for (int rowIndex = 0; rowIndex < keys.length; rowIndex++) {
            LinearLayout row = new LinearLayout(context);
            keyboard.addView(row, new LinearLayout.LayoutParams(-1, 0, 1));
            for (int column = 0; column < keys[rowIndex].length; column++) {
                int key = keys[rowIndex][column];
                Button button = addButton(row, labels[rowIndex][column], true);
                button.setOnClickListener(view -> {
                    if (shift[0]) onNativeKeyDown(KEYCODE_SHIFT_LEFT);
                    if (control[0]) onNativeKeyDown(KEYCODE_CTRL_LEFT);
                    if (alt[0]) onNativeKeyDown(KEYCODE_ALT_LEFT);
                    pulseKey(key);
                    if (alt[0]) onNativeKeyUp(KEYCODE_ALT_LEFT);
                    if (control[0]) onNativeKeyUp(KEYCODE_CTRL_LEFT);
                    if (shift[0]) onNativeKeyUp(KEYCODE_SHIFT_LEFT);
                });
            }
        }
    }

    private void toggleKeyboardModifier(View button, boolean[] enabled) {
        enabled[0] = !enabled[0];
        button.setSelected(enabled[0]);
        button.setBackground(tile(button.getContext(), enabled[0] ? 0xff65502e : 0xff2d3737));
    }

    private void addControllerLabels(LinearLayout column, LinearLayout rows, Button[] tabs, int[] buttons) {
        for (int index : buttons) {
            LinearLayout row = new LinearLayout(column.getContext());
            column.addView(row, new LinearLayout.LayoutParams(-1, 0, 1));
            String label = XboxControllerView.label(index) + "  ·  " + CONTROLLER_ACTIONS[controllerBindings[index]];
            Button binding = addButton(row, label, true);
            binding.setContentDescription(CONTROLLER_BUTTONS[index] + ", " + CONTROLLER_ACTIONS[controllerBindings[index]]);
            binding.setOnClickListener(view -> showControllerActions(rows, tabs, index));
        }
    }

    private void showControllerActions(LinearLayout rows, Button[] tabs, int button) {
        LinearLayout list = controllerList(rows, tabs, "Choose an action for " + CONTROLLER_BUTTONS[button]);
        for (int i = 0; i < CONTROLLER_ACTIONS.length; i += 2) {
            LinearLayout row = controllerRow(list, 44);
            for (int column = 0; column < 2 && i + column < CONTROLLER_ACTIONS.length; column++) {
                int action = i + column;
                Button choice = addButton(row, CONTROLLER_ACTIONS[action], false);
                if (action == controllerBindings[button]) {
                    choice.setBackground(tile(rows.getContext(), 0xff65502e));
                }
                choice.setOnClickListener(view -> {
                    if (action != 0) {
                        for (int other = 0; other < controllerBindings.length; other++) {
                            if (other != button && controllerBindings[other] == action) {
                                controllerBindings[other] = controllerBindings[button];
                                break;
                            }
                        }
                    }
                    controllerBindings[button] = action;
                    saveControllerBindings();
                    showControllerMapping(rows, tabs);
                });
            }
        }
        LinearLayout footer = controllerRow(rows, 42);
        addButton(footer, "Cancel", true).setOnClickListener(view -> showControllerMapping(rows, tabs));
    }

    private final class GuidePanel extends LinearLayout implements Runnable {
        private static final int FIRST_CARD = 3;
        private static final int CARD_FIELDS = 4;
        private final Button[] sections = new Button[3];
        private final LinearLayout cards;
        private final ScrollView scroll;
        private View reader;
        private int version;
        private int section;
        private String[] state;

        GuidePanel(Context context) {
            super(context);
            setOrientation(VERTICAL);
            LinearLayout navigation = controllerRow(this, 42);
            String[] labels = {"Next step", "Active quests", "Walkthroughs"};
            for (int i = 0; i < sections.length; i++) {
                int selected = i;
                sections[i] = addButton(navigation, labels[i], true);
                sections[i].setOnClickListener(view -> {
                    section = selected;
                    closeReader();
                    showGuideSection();
                    resetGuideScroll();
                });
            }
            scroll = new ScrollView(context);
            scroll.setFillViewport(false);
            addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
            cards = new LinearLayout(context);
            cards.setOrientation(VERTICAL);
            scroll.addView(cards);
            showGuideSection();
            post(this);
        }

        @Override
        public void run() {
            if (!isAttachedToWindow() || !resumed || selectedDeckTab != GUIDE_TAB) {
                return;
            }
            String[] update = readHandheldGuide(version);
            if (update != null) {
                version = Integer.parseInt(update[0]);
                state = update;
                if (section != 2) {
                    int offset = scroll.getScrollY();
                    showGuideSection();
                    scroll.post(() -> scroll.scrollTo(0, offset));
                }
            }
            ui.postDelayed(this, 300);
        }

        private void resetGuideScroll() {
            scroll.scrollTo(0, 0);
        }

        private void showGuideSection() {
            for (int i = 0; i < sections.length; i++) {
                sections[i].setSelected(i == section);
                sections[i].setBackground(tile(getContext(), i == section ? 0xff65502e : 0xff2d3737));
            }
            cards.removeAllViews();
            if (section == 2) {
                LinearLayout offline = addGuideCard("Offline walkthrough", "", "Main story routes and optional quests.");
                addButton(controllerRow(offline, 42), "Open PDF", true).setOnClickListener(view -> openOfflineGuide());
                addSource("RPGClassics", "Early-game walkthrough with directions through Harmondale and the Red Dwarf Mines.",
                        "https://shrines.rpgclassics.com/pc/mm7/walk1.shtml");
                addSource("Mike’s RPG Center", "Dungeon maps and a step-by-step Path of Light walkthrough.",
                        "https://mikesrpgcenter.com/mm7/walkthrough.html");
                return;
            }
            if (state == null || state.length <= FIRST_CARD) {
                addGuideCard("Load a game or start a new party", "", "Your next objective appears here during play.");
                return;
            }
            addGuideCard(state[1], "", state[2]);
            if (section == 0) {
                addStateCard(FIRST_CARD);
                return;
            }
            if (state.length == FIRST_CARD + CARD_FIELDS) {
                addGuideCard("No active quests", "", "Check Next step for the next story objective.");
                return;
            }
            for (int index = FIRST_CARD + CARD_FIELDS; index + CARD_FIELDS <= state.length; index += CARD_FIELDS) {
                addStateCard(index);
            }
        }

        private void addStateCard(int index) {
            String title = state[index + 1];
            String destination = state[index + 2];
            if (!destination.isEmpty()) {
                destination = state[index] + "  ·  " + destination;
            }
            addGuideCard(title, destination, state[index + 3]);
        }

        private LinearLayout addGuideCard(String title, String destination, String text) {
            Context context = getContext();
            LinearLayout card = new LinearLayout(context);
            card.setOrientation(VERTICAL);
            int gap = dp(context, 5);
            int padding = dp(context, 12);
            LinearLayout.LayoutParams slot = new LinearLayout.LayoutParams(-1, -2);
            slot.setMargins(gap, gap, gap, gap);
            card.setPadding(padding, padding, padding, padding);
            card.setBackground(tile(context, 0xff2d3737));
            cards.addView(card, slot);
            addGuideText(card, title, 20, true);
            if (!destination.isEmpty()) {
                addGuideText(card, destination, 15, true);
            }
            if (!text.isEmpty()) {
                addGuideText(card, text, 16, false);
            }
            return card;
        }

        private void addGuideText(LinearLayout card, String text, int size, boolean bold) {
            TextView label = new TextView(getContext());
            label.setText(text);
            label.setTypeface(Typeface.SERIF, bold ? Typeface.BOLD : Typeface.NORMAL);
            label.setTextColor(bold ? 0xffffd795 : 0xffffebbd);
            label.setTextSize(size);
            card.addView(label);
        }

        private void addSource(String title, String text, String url) {
            LinearLayout card = addGuideCard(title, "", text);
            addButton(controllerRow(card, 42), "Open walkthrough", true).setOnClickListener(view -> {
                LinearLayout window = openReader();
                WebView browser = new WebView(getContext());
                TextView status = panelLabel(window, "Loading walkthrough…", 27, 14);
                browser.setWebViewClient(new WebViewClient() {
                    private boolean loadFailed;

                    @Override
                    public void onPageStarted(WebView view, String address, Bitmap favicon) {
                        loadFailed = false;
                        status.setText("Loading walkthrough…");
                        status.setVisibility(View.VISIBLE);
                    }

                    @Override
                    public void onPageCommitVisible(WebView view, String address) {
                        if (!loadFailed) status.setVisibility(View.GONE);
                    }

                    @Override
                    public void onReceivedError(WebView view, android.webkit.WebResourceRequest request,
                            android.webkit.WebResourceError error) {
                        if (request.isForMainFrame()) {
                            loadFailed = true;
                            status.setText("Could not load the site. Try another walkthrough or the offline PDF.");
                            status.setVisibility(View.VISIBLE);
                        }
                    }

                    @Override
                    public boolean shouldOverrideUrlLoading(WebView view, android.webkit.WebResourceRequest request) {
                        return !"https".equalsIgnoreCase(request.getUrl().getScheme());
                    }
                });
                browser.getSettings().setLoadWithOverviewMode(true);
                browser.getSettings().setUseWideViewPort(true);
                browser.getSettings().setAllowFileAccess(false);
                browser.getSettings().setAllowContentAccess(false);
                browser.getSettings().setBuiltInZoomControls(true);
                browser.getSettings().setDisplayZoomControls(false);
                LinearLayout controls = controllerRow(window, 36);
                addButton(controls, "Walkthroughs", true).setOnClickListener(back -> closeReader());
                addButton(controls, "Back one page", true).setOnClickListener(back -> {
                    if (browser.canGoBack()) browser.goBack();
                });
                status.bringToFront();
                window.addView(browser, new LinearLayout.LayoutParams(-1, 0, 1));
                browser.loadUrl(url);
            });
        }

        private LinearLayout openReader() {
            closeReader();
            scroll.setVisibility(View.GONE);
            LinearLayout window = new LinearLayout(getContext());
            window.setOrientation(VERTICAL);
            addView(window, new LinearLayout.LayoutParams(-1, 0, 1));
            reader = window;
            return window;
        }

        private void closeReader() {
            if (reader instanceof LinearLayout) {
                LinearLayout window = (LinearLayout) reader;
                View content = window.getChildAt(window.getChildCount() - 1);
                if (content instanceof WebView) {
                    window.removeView(content);
                    ((WebView) content).destroy();
                }
                removeView(reader);
                reader = null;
                scroll.setVisibility(View.VISIBLE);
            }
        }

        @Override
        protected void onDetachedFromWindow() {
            closeReader();
            super.onDetachedFromWindow();
        }

        private void openOfflineGuide() {
            File pdf = new File(getContext().getCacheDir(), "mm7d-walkthrough.pdf");
            try (InputStream source = getContext().getAssets().open("mm7d-walkthrough.pdf");
                    FileOutputStream destination = new FileOutputStream(pdf)) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = source.read(buffer)) != -1) {
                    destination.write(buffer, 0, count);
                }
            } catch (IOException exception) {
                Toast.makeText(getContext(), "Could not open the offline walkthrough", Toast.LENGTH_SHORT).show();
                return;
            }
            LinearLayout window = openReader();
            LinearLayout controls = controllerRow(window, 36);
            addButton(controls, "Walkthroughs", true).setOnClickListener(view -> closeReader());
            Button previous = addButton(controls, "Previous", true);
            Button next = addButton(controls, "Next", true);
            ScrollView pageScroll = new ScrollView(getContext());
            window.addView(pageScroll, new LinearLayout.LayoutParams(-1, 0, 1));
            ImageView pageImage = new ImageView(getContext());
            pageImage.setAdjustViewBounds(true);
            pageScroll.addView(pageImage, new ScrollView.LayoutParams(-1, -2));
            int[] pageIndex = {0};
            Runnable showPage = () -> {
                try (PdfRenderer pdfRenderer = new PdfRenderer(ParcelFileDescriptor.open(pdf,
                        ParcelFileDescriptor.MODE_READ_ONLY));
                        PdfRenderer.Page page = pdfRenderer.openPage(pageIndex[0])) {
                    Bitmap image = Bitmap.createBitmap(page.getWidth() * 2, page.getHeight() * 2, Bitmap.Config.ARGB_8888);
                    image.eraseColor(0xfffdf5e6);
                    page.render(image, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                    pageImage.setImageBitmap(image);
                    pageImage.setContentDescription("Walkthrough page " + (pageIndex[0] + 1));
                    pageScroll.scrollTo(0, 0);
                    previous.setEnabled(pageIndex[0] > 0);
                    next.setEnabled(pageIndex[0] + 1 < pdfRenderer.getPageCount());
                    next.setText("Next  ·  " + (pageIndex[0] + 1) + " / " + pdfRenderer.getPageCount());
                } catch (IOException exception) {
                    closeReader();
                    Toast.makeText(getContext(), "Could not read the offline walkthrough", Toast.LENGTH_SHORT).show();
                }
            };
            previous.setOnClickListener(view -> {
                pageIndex[0]--;
                showPage.run();
            });
            next.setOnClickListener(view -> {
                pageIndex[0]++;
                showPage.run();
            });
            showPage.run();
        }
    }

    private void registerThemedPanel(View panel) {
        themedPanels.add(panel);
        applyDeckTheme(panel);
    }

    private void applyDeckTheme(View panel) {
        if (deckTheme == null) {
            panel.setBackgroundResource(R.drawable.handheld_stone);
        } else {
            BitmapDrawable image = new BitmapDrawable(panel.getResources(), deckTheme);
            image.setGravity(Gravity.FILL);
            image.setFilterBitmap(true);
            panel.setBackground(image);
        }
    }

    private void watchTheme(FrameLayout root) {
        Runnable refresh = new Runnable() {
            @Override
            public void run() {
                if (root != deckRoot || !resumed) {
                    return;
                }
                int[] theme = readHandheldTheme(deckThemeVersion);
                if (theme != null) {
                    deckThemeVersion = theme[0];
                    deckTheme = theme[1] == 0 ? null
                            : Bitmap.createBitmap(theme, 3, theme[1], theme[1], theme[2], Bitmap.Config.ARGB_8888);
                    for (View panel : themedPanels) {
                        applyDeckTheme(panel);
                    }
                }
                ui.postDelayed(this, 180);
            }
        };
        refresh.run();
    }

    private void watchConversation(FrameLayout root) {
        Context context = root.getContext();
        LinearLayout screen = new LinearLayout(context);
        screen.setOrientation(LinearLayout.VERTICAL);
        registerThemedPanel(screen);
        screen.setClickable(true);
        int padding = dp(context, 12);
        screen.setPadding(padding, padding, padding, padding);
        screen.setVisibility(View.GONE);
        root.addView(screen, new FrameLayout.LayoutParams(-1, -1));

        TextView title = new TextView(context);
        title.setTextColor(0xffffe5ab);
        title.setTypeface(Typeface.SERIF, Typeface.BOLD);
        title.setTextSize(26);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setPadding(padding, 0, padding, 0);
        title.setBackground(tile(context, 0xff34271e));
        screen.addView(title, new LinearLayout.LayoutParams(-1, dp(context, 53)));

        LinearLayout columns = new LinearLayout(context);
        LinearLayout.LayoutParams fill = new LinearLayout.LayoutParams(-1, 0, 1);
        fill.topMargin = dp(context, 8);
        screen.addView(columns, fill);

        ScrollView story = new ScrollView(context);
        story.setFillViewport(true);
        story.setBackground(tile(context, 0xff2f241c));
        LinearLayout.LayoutParams storySize = new LinearLayout.LayoutParams(0, -1, 3);
        storySize.rightMargin = dp(context, 8);
        columns.addView(story, storySize);
        TextView body = new TextView(context);
        body.setTextColor(0xfffff0d6);
        body.setTextSize(23);
        body.setTypeface(Typeface.SERIF);
        body.setLineSpacing(dp(context, 3), 1);
        body.setPadding(padding, padding, padding, padding);
        story.addView(body);

        ScrollView options = new ScrollView(context);
        columns.addView(options, new LinearLayout.LayoutParams(0, -1, 2));
        LinearLayout choices = new LinearLayout(context);
        choices.setOrientation(LinearLayout.VERTICAL);
        options.addView(choices);

        TextView guide = new TextView(context);
        guide.setText("D-pad  Choose     A  Select     B  Back     LB / RB  Read");
        guide.setTextColor(0xffffebbd);
        guide.setTextSize(13);
        guide.setTypeface(Typeface.SERIF);
        guide.setGravity(Gravity.CENTER);
        guide.setBackground(tile(context, 0xff34271e));
        LinearLayout.LayoutParams guideSize = new LinearLayout.LayoutParams(-1, dp(context, 32));
        guideSize.topMargin = dp(context, 8);
        screen.addView(guide, guideSize);

        Runnable refresh = new Runnable() {
            private int version;
            private int selection = -1;
            private int scroll;
            private String[] content = {};
            private final ArrayList<Button> buttons = new ArrayList<>();

            @Override
            public void run() {
                if (root != deckRoot || !resumed) {
                    return;
                }
                String[] update = readHandheldChoices(version);
                if (update != null && update.length >= 5) {
                    version = Integer.parseInt(update[0]);
                    int selected = Integer.parseInt(update[1]);
                    int nextScroll = Integer.parseInt(update[2]);
                    boolean active = update.length > 5;
                    if (active != (screen.getVisibility() == View.VISIBLE)) {
                        releaseInputs();
                        screen.setVisibility(active ? View.VISIBLE : View.GONE);
                    }

                    String[] next = Arrays.copyOfRange(update, 3, update.length);
                    if (!Arrays.equals(content, next)) {
                        content = next;
                        selection = -1;
                        title.setText(next[0].isEmpty() ? "Conversation" : next[0]);
                        body.setText(dialogueDisplayText(next[1]));
                        story.setVisibility(next[1].isEmpty() ? View.GONE : View.VISIBLE);
                        story.scrollTo(0, 0);
                        options.scrollTo(0, 0);
                        choices.removeAllViews();
                        buttons.clear();
                        for (int i = 2; i < next.length; i++) {
                            int index = i - 2;
                            LinearLayout row = new LinearLayout(context);
                            choices.addView(row, new LinearLayout.LayoutParams(-1, -2));
                            Button button = addButton(row, dialogueDisplayText(next[i]), false);
                            button.setTextSize(20);
                            button.setMinimumHeight(dp(context, 56));
                            button.setPadding(padding, dp(context, 6), padding, dp(context, 6));
                            button.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
                            button.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
                            button.setOnClickListener(view -> selectHandheldChoice(version, index));
                            buttons.add(button);
                        }
                        scroll = nextScroll;
                    }
                    if (selection != selected && selected >= 0 && selected < buttons.size()) {
                        if (selection >= 0 && selection < buttons.size()) {
                            Button previous = buttons.get(selection);
                            previous.setSelected(false);
                            previous.setBackground(tile(context, 0xff2d3737));
                        }
                        selection = selected;
                        Button current = buttons.get(selected);
                        current.setSelected(true);
                        current.setBackground(tile(context, 0xff745126));
                        current.post(() -> current.requestRectangleOnScreen(
                                new Rect(0, 0, current.getWidth(), current.getHeight())));
                    }
                    if (nextScroll != scroll) {
                        story.smoothScrollBy(0, (nextScroll - scroll) * dp(context, 100));
                        scroll = nextScroll;
                    }
                }
                ui.postDelayed(this, 60);
            }
        };
        refresh.run();
    }

    private String dialogueDisplayText(String text) {
        return text.replaceAll("\u000c[0-9]{5}", "").replaceAll("[\t\r][0-9]{3}", " ");
    }

    private final class PartyCreationPanel extends LinearLayout implements Runnable {
        private static final int SELECT_HERO = 0;
        private static final int RACE = 1;
        private static final int CLASS = 2;
        private static final int NAME = 3;
        private static final int TOGGLE_SKILL = 4;
        private static final int GENDER = 5;
        private static final int IDENTITY = 0;
        private static final int RACE_LABELS = 7;
        private static final int CLASS_LABELS = 11;
        private static final int SKILL_MASK = 20;
        private static final int SKILL_FIELDS = 21;
        private static final int NAME_LIMIT = 15;

        private final FrameLayout root;
        private final Context context;
        private final Button[] heroes = new Button[4];
        private final Button[] skillButtons = new Button[9];
        private final TextView skillHeading;
        private final LinearLayout content;
        private final ImageView portrait;
        private final Button raceButton;
        private final Button genderButton;
        private final Button classButton;
        private final Button nameButton;
        private final LinearLayout identity;
        private String[] state;
        private int version;
        private int session;
        private int hero = -1;
        private int face = -1;
        private int page = IDENTITY;
        private String draftName;
        private TextView namePreview;

        PartyCreationPanel(FrameLayout root) {
            super(root.getContext());
            this.root = root;
            context = root.getContext();
            setVisibility(View.GONE);
            setOrientation(VERTICAL);
            setBackgroundResource(R.drawable.handheld_stone);
            int padding = dp(context, 8);
            setPadding(padding, padding, padding, padding);
            setClickable(true);

            panelLabel(this, "D-pad  Select stat     LB  Decrease     RB  Increase", 33, 15);
            LinearLayout roster = controllerRow(this, 42);
            for (int i = 0; i < heroes.length; i++) {
                int index = i;
                heroes[i] = addButton(roster, "Hero " + (i + 1), true);
                heroes[i].setOnClickListener(view -> editPartyCreation(session, index, SELECT_HERO, 0, null));
            }

            content = new LinearLayout(context);
            content.setOrientation(VERTICAL);
            addView(content, new LinearLayout.LayoutParams(-1, 0, 1));
            identity = new LinearLayout(context);
            identity.setOrientation(VERTICAL);
            LinearLayout profile = new LinearLayout(context);
            identity.addView(profile, new LinearLayout.LayoutParams(-1, 0, 3));
            portrait = new ImageView(context);
            portrait.setScaleType(ImageView.ScaleType.FIT_CENTER);
            portrait.setBackground(tile(context, 0xff2d2924));
            int border = dp(context, 9);
            portrait.setPadding(border, border, border, border);
            LinearLayout.LayoutParams portraitSlot = new LinearLayout.LayoutParams(0, -1, 5);
            portraitSlot.setMargins(padding, padding, padding, padding);
            profile.addView(portrait, portraitSlot);

            LinearLayout choices = new LinearLayout(context);
            choices.setOrientation(VERTICAL);
            profile.addView(choices, new LinearLayout.LayoutParams(0, -1, 6));
            nameButton = identityButton(choices);
            nameButton.setOnClickListener(view -> showNameEditor());
            raceButton = identityButton(choices);
            raceButton.setOnClickListener(view -> showChoices(RACE, "Choose race", RACE_LABELS, 4, 2));
            genderButton = identityButton(choices);
            genderButton.setOnClickListener(view -> showGenderChoices());
            classButton = identityButton(choices);
            classButton.setOnClickListener(view -> showChoices(CLASS, "Choose class", CLASS_LABELS, 9, 3));

            skillHeading = panelLabel(identity, "Available skills", 32, 15);
            LinearLayout skills = new LinearLayout(context);
            skills.setOrientation(VERTICAL);
            identity.addView(skills, new LinearLayout.LayoutParams(-1, 0, 2));
            for (int rowIndex = 0; rowIndex < 3; rowIndex++) {
                LinearLayout row = weightedRow(skills);
                for (int column = 0; column < 3; column++) {
                    int index = rowIndex * 3 + column;
                    Button skill = addButton(row, "", true);
                    skill.setTextSize(15);
                    skill.setTextColor(0xff392519);
                    skill.setOnClickListener(view -> {
                        int id = Integer.parseInt(state[SKILL_FIELDS + 2 * index]);
                        editPartyCreation(session, hero, TOGGLE_SKILL, id, null);
                    });
                    skillButtons[index] = skill;
                }
            }
            showIdentity();
            ui.post(this);
        }

        private Button identityButton(LinearLayout parent) {
            Button button = addButton(weightedRow(parent), "", false);
            button.setTextSize(21);
            button.setTextColor(0xff392519);
            button.setBackground(engravedActionBackground(context, false));
            return button;
        }

        private LinearLayout weightedRow(LinearLayout parent) {
            LinearLayout row = new LinearLayout(context);
            parent.addView(row, new LinearLayout.LayoutParams(-1, 0, 1));
            return row;
        }

        private TextView title(String label) {
            return panelLabel(content, label, 44, 18);
        }

        private void showIdentity() {
            page = IDENTITY;
            content.removeAllViews();
            content.addView(identity, new LinearLayout.LayoutParams(-1, -1));
        }

        private void showGenderChoices() {
            if (state == null) {
                return;
            }
            page = GENDER;
            content.removeAllViews();
            panelLabel(content, "Choose gender", 38, 18);
            LinearLayout row = weightedRow(content);
            String[] genders = {"Male", "Female"};
            for (int i = 0; i < genders.length; i++) {
                int option = i;
                Button choice = addButton(row, genders[i], false);
                choice.setOnClickListener(view -> {
                    editPartyCreation(session, hero, GENDER, option, null);
                    showIdentity();
                });
            }
            addButton(controllerRow(content, 44), "Back", true).setOnClickListener(view -> showIdentity());
        }

        private void showChoices(int action, String heading, int start, int count, int columns) {
            page = action;
            content.removeAllViews();
            title(heading);
            int selected = Integer.parseInt(state[action == RACE ? 4 : 5]);
            for (int first = 0; first < count; first += columns) {
                LinearLayout row = weightedRow(content);
                for (int index = first; index < first + columns; index++) {
                    int option = index;
                    Button button = addButton(row, state[start + index], false);
                    button.setTextSize(19);
                    button.setTextColor(0xff392519);
                    button.setBackground(engravedActionBackground(context, index == selected));
                    button.setOnClickListener(view -> {
                        editPartyCreation(session, hero, action, option, null);
                        showIdentity();
                    });
                }
            }
            addButton(controllerRow(content, 44), "Back", true).setOnClickListener(view -> showIdentity());
        }

        private void showNameEditor() {
            page = NAME;
            draftName = state[6];
            content.removeAllViews();
            namePreview = title("");
            updateNamePreview();
            String[] letters = {"QWERTYUIOP", "ASDFGHJKL", "ZXCVBNM'-"};
            ArrayList<Button> keys = new ArrayList<>();
            for (String line : letters) {
                LinearLayout row = weightedRow(content);
                for (int index = 0; index < line.length(); index++) {
                    Button key = addButton(row, line.substring(index, index + 1), false);
                    keys.add(key);
                    key.setOnClickListener(view -> appendName(key.getText().toString()));
                }
            }
            LinearLayout actions = weightedRow(content);
            Button shift = addButton(actions, "Shift", true);
            shift.setOnClickListener(view -> {
                shift.setSelected(!shift.isSelected());
                shift.setBackground(tile(context, shift.isSelected() ? 0xff65502e : 0xff2d3737));
                for (Button key : keys) {
                    String letter = key.getText().toString();
                    key.setText(shift.isSelected() ? letter.toLowerCase(java.util.Locale.ROOT)
                            : letter.toUpperCase(java.util.Locale.ROOT));
                }
            });
            addButton(actions, "Space", true).setOnClickListener(view -> appendName(" "));
            addButton(actions, "Delete", true).setOnClickListener(view -> {
                if (!draftName.isEmpty()) {
                    int end = draftName.offsetByCodePoints(draftName.length(), -1);
                    draftName = draftName.substring(0, end);
                    updateNamePreview();
                }
            });
            addButton(actions, "Clear", true).setOnClickListener(view -> {
                draftName = "";
                updateNamePreview();
            });

            LinearLayout footer = controllerRow(content, 44);
            addButton(footer, "Cancel", false).setOnClickListener(view -> showIdentity());
            addButton(footer, "Save name", false).setOnClickListener(view -> {
                if (draftName.trim().isEmpty()) {
                    namePreview.setText("Enter a name");
                    return;
                }
                editPartyCreation(session, hero, NAME, 0, draftName);
                showIdentity();
            });
        }

        private void appendName(String letter) {
            if (draftName.length() < NAME_LIMIT) {
                draftName += letter;
                updateNamePreview();
            }
        }

        private void updateNamePreview() {
            namePreview.setText(draftName + "  ▏");
            namePreview.setContentDescription("Name: " + draftName);
        }

        private void updateSkills() {
            int mask = Integer.parseInt(state[SKILL_MASK]);
            int chosen = Integer.bitCount(mask);
            skillHeading.setText("Available skills  ·  " + chosen + " / 2 chosen");
            for (int index = 0; index < skillButtons.length; index++) {
                Button skill = skillButtons[index];
                String name = state[SKILL_FIELDS + 2 * index + 1];
                boolean selected = (mask & (1 << index)) != 0;
                skill.setVisibility(name.isEmpty() ? View.INVISIBLE : View.VISIBLE);
                skill.setText(name);
                skill.setSelected(selected);
                skill.setContentDescription(name + (selected ? ", chosen. Tap to remove" : ""));
                skill.setEnabled(!name.isEmpty() && (selected || chosen < 2));
                skill.setBackground(engravedActionBackground(context, selected));
                skill.setAlpha(skill.isEnabled() ? 1.0f : 0.67f);
            }
        }

        @Override
        public void run() {
            if (root != deckRoot || !resumed) {
                return;
            }
            String[] update = readPartyCreation(version);
            if (update != null) {
                version = Integer.parseInt(update[0]);
                if (update.length == 1) {
                    setVisibility(View.GONE);
                    face = hero = -1;
                    state = null;
                    portrait.setImageDrawable(null);
                } else {
                    int nextSession = Integer.parseInt(update[1]);
                    int nextHero = Integer.parseInt(update[2]);
                    if (page != IDENTITY && (session != nextSession || hero != nextHero)) {
                        showIdentity();
                    }
                    if (session != nextSession) {
                        face = -1;
                    }
                    session = nextSession;
                    hero = nextHero;
                    state = update;
                    for (int i = 0; i < heroes.length; i++) {
                        heroes[i].setSelected(i == hero);
                        heroes[i].setBackground(tile(context, i == hero ? 0xff65502e : 0xff2d3737));
                    }
                    nameButton.setText("Name  ·  " + state[6]);
                    genderButton.setText("Gender  ·  " + state[state.length - 1]);
                    raceButton.setText("Race  ·  " + state[RACE_LABELS + Integer.parseInt(state[4])]);
                    classButton.setText("Class  ·  " + state[CLASS_LABELS + Integer.parseInt(state[5])]);
                    portrait.setContentDescription("Portrait of " + state[6]);
                    updateSkills();
                    if (getVisibility() != View.VISIBLE) {
                        releaseInputs();
                        setVisibility(View.VISIBLE);
                    }
                }
            }
            if (state != null) {
                int nextFace = Integer.parseInt(state[3]);
                if (nextFace != face) {
                    int[] pixels = readPartyCreationPortrait(session, nextFace);
                    if (pixels != null) {
                        Bitmap bitmap = Bitmap.createBitmap(pixels, 2, pixels[0], pixels[0], pixels[1],
                                Bitmap.Config.ARGB_8888);
                        portrait.setImageBitmap(bitmap);
                        face = nextFace;
                    }
                }
            }
            ui.postDelayed(this, 70);
        }
    }

    private void watchMenu(FrameLayout root) {
        Context context = root.getContext();
        FrameLayout layout = new FrameLayout(context);
        layout.setVisibility(View.GONE);
        root.addView(layout, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        registerThemedPanel(column);
        layout.addView(column, new FrameLayout.LayoutParams(-1, -1));
        ImageView page = new ImageView(context);
        page.setScaleType(ImageView.ScaleType.FIT_XY);
        page.setContentDescription("Game menu");
        column.addView(page, new LinearLayout.LayoutParams(-1, 0, 1));
        page.setOnTouchListener((view, event) -> {
            Object width = page.getTag();
            return width instanceof Integer && touchMenu(page, event, (Integer) width, MENU_HEIGHT);
        });

        LinearLayout bookActions = controllerRow(column, 38);
        addButton(bookActions, "Close book", true).setOnClickListener(view -> pulseKey(KEYCODE_ESCAPE));
        LinearLayout partyActions = controllerRow(column, 38);
        for (int hero = 0; hero < 4; hero++) {
            int key = KEYCODE_1 + hero;
            addButton(partyActions, "Hero " + (hero + 1), true).setOnClickListener(view -> pulseKey(key));
        }

        LinearLayout spellActions = new LinearLayout(context);
        FrameLayout.LayoutParams actionBar = new FrameLayout.LayoutParams(
                dp(context, 270), dp(context, 40), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        actionBar.bottomMargin = dp(context, 6);
        layout.addView(spellActions, actionBar);
        Button quick = addButton(spellActions, "Set quick spell", false);
        quick.setOnTouchListener((view, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN)
                spellbookTouchDevice = event.getDeviceId();
            return false;
        });
        quick.setOnClickListener(view -> clickSpellbookControl(515, 463));
        addButton(spellActions, "Close spellbook", false).setOnClickListener(view -> pulseKey(KEYCODE_ESCAPE));

        int maxPixels = GAME_WIDTH * MENU_HEIGHT;
        int[] pixels = new int[maxPixels + 1];
        Bitmap narrow = Bitmap.createBitmap(MENU_WIDTH, MENU_HEIGHT, Bitmap.Config.ARGB_8888);
        Bitmap wide = Bitmap.createBitmap(GAME_WIDTH, MENU_HEIGHT, Bitmap.Config.ARGB_8888);
        Runnable refresh = new Runnable() {
            private int previousVersion;
            private int previousMode = -1;

            @Override
            public void run() {
                if (root != deckRoot || !resumed) {
                    return;
                }
                int version = readHandheldMenu(pixels, previousVersion);
                if (version != 0 && version != previousVersion) {
                    int mode = pixels[maxPixels];
                    Bitmap bitmap = mode == MENU_PARTY ? wide : narrow;
                    bitmap.setPixels(pixels, 0, bitmap.getWidth(), 0, 0, bitmap.getWidth(), MENU_HEIGHT);
                    if (mode != previousMode) {
                        releaseInputs();
                        page.setImageBitmap(bitmap);
                        page.setTag(bitmap.getWidth());
                        bookActions.setVisibility(mode == MENU_BOOK ? View.VISIBLE : View.GONE);
                        partyActions.setVisibility(mode == MENU_PARTY ? View.VISIBLE : View.GONE);
                        spellActions.setVisibility(mode == MENU_SPELLBOOK ? View.VISIBLE : View.GONE);
                        previousMode = mode;
                    }
                    page.invalidate();
                }
                if ((version == 0) != (previousVersion == 0)) {
                    releaseInputs();
                    layout.setVisibility(version == 0 ? View.GONE : View.VISIBLE);
                }
                previousVersion = version;
                ui.postDelayed(this, 70);
            }
        };
        refresh.run();
    }

    private void setSpellbookPointer(SurfaceView surface, float x, float y) {
        float scale = Math.min(surface.getWidth() / (float) GAME_WIDTH, surface.getHeight() / (float) GAME_HEIGHT);
        pointerX = (surface.getWidth() - GAME_WIDTH * scale) / 2 + x * scale;
        pointerY = (surface.getHeight() - GAME_HEIGHT * scale) / 2 + y * scale;
    }

    private void sendSpellbookTouch(int action) {
        SurfaceView surface = mSurface;
        if (surface == null) {
            return;
        }
        MotionEvent touch = MotionEvent.obtain(spellbookTouchStart, SystemClock.uptimeMillis(), action,
                pointerX, pointerY, 1, 1, 0, 1, 1, spellbookTouchDevice, 0);
        touch.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        mSurface.onTouch(surface, touch);
        touch.recycle();
    }

    private void clickSpellbookControl(int x, int y) {
        if (mSurface == null || !resumed) {
            return;
        }
        setSpellbookPointer(mSurface, x, y);
        spellbookTouchStart = SystemClock.uptimeMillis();
        sendSpellbookTouch(MotionEvent.ACTION_DOWN);
        sendSpellbookTouch(MotionEvent.ACTION_UP);
        spellbookTouchStart = 0;
    }

    private boolean touchMenu(ImageView book, MotionEvent event, int width, int height) {
        if (mSurface == null || !resumed) {
            return false;
        }
        if (book.getWidth() == 0 || book.getHeight() == 0) {
            return false;
        }
        float x = event.getX() * width / book.getWidth();
        float y = event.getY() * height / book.getHeight();

        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            if (x < 0 || y < 0 || x >= width || y >= height) {
                return false;
            }
            spellbookTouchStart = event.getDownTime();
            spellbookTouchDevice = event.getDeviceId();
        } else if (spellbookTouchStart == 0) {
            return false;
        }

        setSpellbookPointer(mSurface, Math.max(0, Math.min(width - 1, x)),
                Math.max(0, Math.min(height - 1, y)));
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
            sendSpellbookTouch(action);
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL
                || (action == MotionEvent.ACTION_POINTER_UP && event.getActionIndex() == 0)) {
            sendSpellbookTouch(MotionEvent.ACTION_UP);
            spellbookTouchStart = 0;
        }
        return true;
    }

    private void pulseKey(int key) {
        if (pressKey(key)) {
            keyReleases.postDelayed(() -> releaseKey(key), 90);
        }
    }

    private boolean pressKey(int key) {
        if (resumed && deck != null && heldKeys.add(key)) {
            onNativeKeyDown(key);
            return true;
        }
        return false;
    }

    private void releaseKey(int key) {
        if (heldKeys.remove(key)) {
            onNativeKeyUp(key);
        }
    }

    private Button addButton(LinearLayout row, String label, boolean tab) {
        Context context = row.getContext();
        Button button = new Button(context);
        button.setText(label);
        button.setTextColor(0xffffebbd);
        button.setTextSize(tab ? 13 : 15);
        button.setTypeface(Typeface.SERIF, Typeface.BOLD);
        button.setGravity(Gravity.CENTER);
        button.setAllCaps(false);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setMinHeight(0);
        button.setMinimumHeight(0);
        button.setPadding(dp(context, 3), 0, dp(context, 3), 0);
        button.setBackground(tile(context, 0xff2d3737));
        LinearLayout.LayoutParams slot = new LinearLayout.LayoutParams(0, -1, 1);
        int gap = dp(context, 3);
        slot.setMargins(gap, gap, gap, gap);
        row.addView(button, slot);
        return button;
    }

    private GradientDrawable tile(Context context, int color) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(context, 8));
        shape.setStroke(dp(context, 1), 0xff877349);
        return shape;
    }

    private int dp(Context context, int amount) {
        return Math.round(amount * context.getResources().getDisplayMetrics().density);
    }
}
