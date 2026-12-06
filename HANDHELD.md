# Setup and play

## Requirements

- An ARM64 Android handheld with OpenGL ES 3.2 support. The APK targets the Retroid Pocket Duo and other devices such as the AYN Thor that expose a separate Android display.
- An installed copy of *Might and Magic VII: For Blood and Honor*. The GOG Windows release is the reference setup.
- A PC and a USB data cable for copying the game folders.

## Install the APK and copy your files

1. Download and install the [ARM64 APK](https://github.com/yakalmighty/Might-and-Magic-7-Duo/releases/download/v0.2.6/Might-and-Magic-7D-0.2.6-arm64.apk) on the handheld. Allow the browser or file manager to install the APK if Android asks.
2. Open **Might and Magic 7D**. If game files are missing, the app opens setup instead of starting the game.
3. Connect the unlocked handheld to your PC and choose **File transfer** in the Android USB notification. On your PC, open the installed *Might and Magic VII* directory and copy the four folders below, including their files, into one folder such as `Games/MM7` on either internal storage or an SD card.

   ```text
   Games/MM7/
   ├── Anims/
   ├── DATA/
   ├── Music/
   ├── SOUNDS/
   └── Saves/    (optional, for PC save import)
   ```

4. Tap **Locate game folder**, browse to the parent folder (`MM7` in this example), tap **Use this folder**, and allow access. If Play remains disabled, check that you selected the parent that contains all four folders and that the transfer finished. The game reads the original files in place.
5. Enable the lower screen and tap **Play**. To choose a different location later, open **Controls → Game data setup**, then relaunch after choosing the new folder.

For automatic detection, you can instead copy the four folders directly into `Android/data/org.openenroth.handheld/files/` on internal storage or the SD card, then tap **Check copied files**. If Android blocks that location, use the folder picker with a regular folder such as `Games/MM7`. For an existing install with working game data, install the APK over it and keep the data already on the device.

## Optional Windows installer (USB debugging)

This method needs PowerShell and [Android SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools) with `adb` on PATH.

1. Install the GOG game. Locate the installed folder containing `Anims`, `DATA`, `Music`, and `SOUNDS`. Point the installer at this folder.
2. Download the `Might-and-Magic-7D-0.2.6-arm64.apk` and the source ZIP from the [release page](https://github.com/yakalmighty/Might-and-Magic-7-Duo/releases/tag/v0.2.6). Extract the source ZIP to get the installer script.
3. Enable Developer options and **USB debugging** on the handheld. Connect it, unlock it, then accept **Allow USB debugging**. USB **File transfer** can remain the selected mode. Run `adb devices` and check that the handheld is listed as `device`.
4. Open PowerShell in the extracted source folder and run this command with your own paths.

   ```powershell
   powershell.exe -NoProfile -ExecutionPolicy Bypass -File ".\android\install-handheld.ps1" -GamePath "C:\GOG Games\Might and Magic 7" -Apk "C:\Downloads\Might-and-Magic-7D-0.2.6-arm64.apk"
   ```

   The execution-policy flag applies to that PowerShell invocation. Use `-DeviceSerial` if more than one Android device is attached, or `-CheckOnly` to validate a GOG folder before installing. The script installs the APK, normalizes resource filenames to lowercase, copies the files into private app storage, verifies their sizes, and launches the game.
5. Enable the lower screen in the device's dual-display settings. Launch **Might and Magic 7D** on the upper display. Once in gameplay, the map and controls should populate the lower screen.

## Back up and import PC saves

1. Copy **Saves** from the installed PC game into the same handheld folder as **Anims**, **DATA**, **Music**, and **SOUNDS**. Keep the `.mm7` files directly inside **Saves**. This works with a folder chosen in setup or the default Android game-data folder.
2. Fully close and reopen Might and Magic 7D. Choose **Load** at the title screen. The menu displays the title stored inside each save.

The game imports each distinct save as a separate copy in its private storage. PC autosaves and quicksaves appear under **Load** alongside your other saves. Existing Android saves keep their slots, and your original PC files stay in **Saves**.

To back up the Android saves directory with the optional USB debugging setup, run this command from **Command Prompt** (`cmd.exe`).

```cmd
adb exec-out run-as org.openenroth.handheld tar -C files/.openenroth -cf - saves > mm7-duo-saves.tar
```

## Controls and lower-screen tabs

Press **A** or **B** during the opening movies to skip to the title menu. On the title menu, highlight **Exit** and press **A** to quit.

Select **Check for updates** on the title menu to check GitHub. With a controller, press left and then **A**. If a newer Android release is available, confirm the download and follow Android’s installer prompt.

| Control | Default gameplay action |
| --- | --- |
| Left stick / Right stick | Move / Look horizontally and vertically |
| A / B / X / Y | Interact / Pass turn / Jump / Spellbook |
| RB / LB | Attack / Quick spell |
| View / Menu | Turn-based mode / Game menu |
| L3 / R3 | Run toggle / Center view |
| D-pad | Inventory, rest, map, and quests |

Hold and drag on the world or live map to aim by touch. Tap normally to activate buttons. Change gameplay bindings in **Controls**. Assigning an occupied action swaps the two bindings.

- **Live map** shows your map, hero portraits, and hired companions. Tap a hero to select them.
- **Combat** follows combat state and offers attack, quick spell, spellbook, and turn mode. The strip marks whose turn it is.
- **Journal & party** opens books, the party sheet, inventory, and rest. Highlight inventory items for details and press **A** to equip applicable gear.
- **Game & menus** contains Quick Save, Quick Load, and the regular menus. Use the D-pad or left stick to choose a save slot and **A** to confirm. A second **A** confirms the suggested name for a new save.
- **Guide** shows the next story step and active quests based on your game state. Its detailed walkthrough links open in a browser.

In shops, move the focus between items to see stats and prices, then press **A** to buy the highlighted item. In the spellbook, move focus to read the effect and SP cost. **A** selects a spell or changes school when a tab is highlighted. Confirm an already selected spell to cast it. In conversation, use **D-pad Up/Down** and **A**, or tap a choice. During party creation, the bottom panel handles identity and skill choices. Use **LB/RB** to decrease or increase the selected attribute above.

## Troubleshooting and updating

| Symptom | Check |
| --- | --- |
| `adb` is unrecognized | Unzip Platform-Tools and add its directory to PATH. Open a new terminal. |
| Device is `unauthorized` | Unlock the handheld and accept the USB debugging prompt. Reconnect if it does not appear. |
| Device is absent | Check the cable supports data and try another USB port. |
| Critical error for `anims/magic7.vid` | Check that `Anims/Magic7.vid` is inside the shared-storage game folder above, or re-run the optional installer with the actual GOG install folder. |
| Lower screen shows the launcher | Enable the secondary display and reopen the game on the upper display. Some firmware modes mirror the upper panel instead of exposing a separate display. |
| APK upgrade reports a signature mismatch | Back up saves before changing builds. Updating in place requires the APKs to share a signing certificate. |

Install a newer beta over the existing app when the signature matches. Keep a save backup before switching from an independently signed build.

## Build from source

Install Git, JDK 17, Android SDK Platform-Tools and the Android SDK Command-line Tools. Set `JAVA_HOME` and `ANDROID_HOME`. Use the version tag and pinned submodules. The source archive from Releases does not contain submodule contents, so use Git for native builds.

```sh
git clone --branch v0.2.6 --recurse-submodules https://github.com/yakalmighty/Might-and-Magic-7-Duo.git
cd Might-and-Magic-7-Duo
sdkmanager "platforms;android-31" "build-tools;30.0.3" "ndk;28.1.13356709" "cmake;3.31.6" "platform-tools"
bash android/build-handheld.sh
```

On Windows, run `git submodule update --init --recursive`. From an x64 Visual Studio Native Tools prompt with PowerShell and the SDK environment set, build with:

```powershell
$env:GITHUBARCH = "arm64-v8a"
Push-Location android
try { .\gradlew.bat :openenroth:assembleDebug }
finally { Pop-Location }
```

The ARM64 output is `android/openenroth/build/outputs/apk/debug/openenroth-debug.apk`. Pass it as `-Apk` to the installer. The beta uses the debuggable variant so the asset installer can use Android's `run-as`. The included sources pin the OpenEnroth base at `60baccd05327fc9d9c9885fdacab2a79f015e89b`. See [credits](CREDITS.md) for upstream and dependency links.
