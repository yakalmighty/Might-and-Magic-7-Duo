# Might and Magic 7D

[**Download v0.2.5 for Android ARM64**](https://github.com/yakalmighty/Might-and-Magic-7-Duo/releases/tag/v0.2.5) · [Setup and troubleshooting](HANDHELD.md) · [Credits and licenses](CREDITS.md)

Might and Magic 7D is an unofficial [OpenEnroth](https://github.com/OpenEnroth/OpenEnroth) fork for playing *Might and Magic VII: For Blood and Honor* on dual-screen Android handhelds. This beta was tested on the **Retroid Pocket Duo**. The **AYN Thor** is a target device. Compatibility depends on the firmware exposing the lower panel as an Android secondary display.

This download contains the open-source port. Bring the game data from your own installed copy of [Might and Magic VII](https://www.gog.com/en/game/might_and_magic_7_for_blood_and_honor).

## What Duo adds

- **16:9 upper gameplay and an interactive lower screen.** Keep a live map, party and hireling portraits, and common actions in reach. A gold border identifies the hero acting in turn-based combat. The Combat panel opens automatically when combat starts.
- **Controller and touch controls.** Move with the left stick, look with the right, or hold and drag to aim. Use the tappable Xbox-style diagram to remap gameplay buttons.
- **Lower-screen conversations and books.** Browse NPC choices, the journal, party sheets, and the spellbook while the top screen keeps the world or speaker in view. The interface theme follows the party's alignment.
- **Controller-friendly menus.** Move a focus cursor with the D-pad or left stick. Inspect items and spells, buy highlighted shop items, equip highlighted inventory items, and navigate the title, save, and load menus.
- **Split party creation.** Edit the selected hero's name, race, gender, and class beside a large portrait and pick starting skills with touch. Adjust attributes on the upper screen.
- **In-game quest guide.** Get an offline next-step suggestion from your location, quest flags, and inventory. Read active quests, browse online walkthroughs, or open the bundled offline PDF on the lower display.
- **Quick save and quick load.** Copy your PC Saves folder alongside the game files to import saves without replacing your handheld autosave or quicksaves.

## Gameplay on Retroid Pocket Duo

| Live map and gold | Combat and damage history | NPC dialogue |
| --- | --- | --- |
| [![Live map and gold](docs/gameplay/live-map.jpg)](docs/gameplay/live-map.jpg) | [![Combat and damage history](docs/gameplay/combat-history.jpg)](docs/gameplay/combat-history.jpg) | [![NPC dialogue](docs/gameplay/npc-dialogue.jpg)](docs/gameplay/npc-dialogue.jpg) |

| Party creation | Tavern options | Inventory inspection |
| --- | --- | --- |
| [![Party creation](docs/gameplay/party-creation.jpg)](docs/gameplay/party-creation.jpg) | [![Tavern options](docs/gameplay/tavern.jpg)](docs/gameplay/tavern.jpg) | [![Inventory inspection](docs/gameplay/inventory.jpg)](docs/gameplay/inventory.jpg) |

| Active quest guide | In-game walkthrough | Title screen |
| --- | --- | --- |
| [![Active quest guide](docs/gameplay/quest-guide.jpg)](docs/gameplay/quest-guide.jpg) | [![In-game walkthrough](docs/gameplay/walkthrough.jpg)](docs/gameplay/walkthrough.jpg) | [![Title screen](docs/gameplay/title-screen.jpg)](docs/gameplay/title-screen.jpg) |

## Install on Android

1. Download and install the [ARM64 APK](https://github.com/yakalmighty/Might-and-Magic-7-Duo/releases/download/v0.2.5/Might-and-Magic-7D-0.2.5-arm64.apk). Open the app to see the setup instructions if it cannot find your game files.
2. Connect your handheld to your PC and choose **File transfer**. Copy **Anims**, **DATA**, **Music**, and **SOUNDS** from your installed PC copy into one folder on the handheld or SD card, such as `Games/MM7`.
3. Tap **Locate game folder**, select the parent folder that contains those four folders, and grant access. The game remembers the location and reads the files in place.
4. To import PC saves, copy the **Saves** folder beside the four game folders. Fully close and reopen the game after adding saves, then select **Load**.
5. Enable the lower display and select **Play**. Press **A** or **B** during the opening movies to skip to the title menu.

You can also put the four folders in the default Android game-data path or use the optional USB-debugging installer. Both are covered in the setup guide.

See the [detailed setup guide](HANDHELD.md) for file locations, save import and backup, controls, and source builds. Submit Duo-specific bugs to this repository. Upstream development information is in [HACKING.md](HACKING.md).

## License and credits

The port uses the upstream [GNU LGPL v3 license](LICENSE). The [credits](CREDITS.md) list the original game team, OpenEnroth contributors, dependencies, and walkthrough authors. Duo is a fan project and is unaffiliated with the original game rights holders.
