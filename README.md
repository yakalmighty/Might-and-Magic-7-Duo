# Might and Magic 7D

[**Download v0.2.1 for Android ARM64**](https://github.com/yakalmighty/Might-and-Magic-7-Duo/releases/tag/v0.2.1) · [Setup and troubleshooting](HANDHELD.md) · [Credits and licenses](CREDITS.md)

Might and Magic 7D is an unofficial [OpenEnroth](https://github.com/OpenEnroth/OpenEnroth) fork for playing *Might and Magic VII: For Blood and Honor* on dual-screen Android handhelds. This beta was tested on the **Retroid Pocket Duo**. The **AYN Thor** is a target device. Compatibility depends on the firmware exposing the lower panel as an Android secondary display.

This download contains the open-source port. Bring the game data from your own installed copy of [Might and Magic VII](https://www.gog.com/en/game/might_and_magic_7_for_blood_and_honor).

## What Duo adds

- **16:9 upper gameplay and an interactive lower screen.** Keep a live map, party and hireling portraits, and common actions in reach. A gold border identifies the hero acting in turn-based combat. The Combat panel opens automatically when combat starts.
- **Controller and touch controls.** Move with the left stick, look with the right, or hold and drag to aim. Use the tappable Xbox-style diagram to remap gameplay buttons.
- **Lower-screen conversations and books.** Browse NPC choices, the journal, party sheets, and the spellbook while the top screen keeps the world or speaker in view. The interface theme follows the party's alignment.
- **Controller-friendly menus.** Move a focus cursor with the D-pad or left stick. Inspect items and spells, buy highlighted shop items, equip highlighted inventory items, and navigate the title, save, and load menus.
- **Split party creation.** Edit the selected hero's name, race, gender, and class beside a large portrait and pick starting skills with touch. Adjust attributes on the upper screen.
- **In-game quest guide.** Get an offline next-step suggestion from your location, quest flags, and inventory. Read active quests, browse online walkthroughs, or open the bundled offline PDF on the lower display.
- **Quick save and quick load.** Bring over existing PC saves without replacing your handheld autosave or quicksaves by following the import steps.

## Install on Android

1. Download the [ARM64 APK](https://github.com/yakalmighty/Might-and-Magic-7-Duo/releases/download/v0.2.1/Might-and-Magic-7D-0.2.1-arm64.apk) to your handheld. Open it to install and allow that download app to install APKs if Android asks.
2. Open **Might and Magic 7D** once to let Android create its storage folder, then close it. A missing-game-data message is expected on a fresh install.
3. Connect the handheld to your PC over USB and choose **File transfer**. From your installed PC game folder, copy **Anims**, **DATA**, **Music**, and **SOUNDS** directly into `Internal shared storage/Android/data/org.openenroth.handheld/files/`.
4. Enable the lower display and launch **Might and Magic 7D** again.

This method uses ordinary USB file transfer. If your device hides `Android/data` from your PC, use the [optional USB-debugging installer](HANDHELD.md#optional-windows-installer-usb-debugging).

See the [detailed setup guide](HANDHELD.md) for file locations, save import and backup, controls, and source builds. Submit Duo-specific bugs to this repository. Upstream development information is in [HACKING.md](HACKING.md).

## License and credits

The port uses the upstream [GNU LGPL v3 license](LICENSE). The [credits](CREDITS.md) list the original game team, OpenEnroth contributors, dependencies, and walkthrough authors. Duo is a fan project and is unaffiliated with the original game rights holders.
