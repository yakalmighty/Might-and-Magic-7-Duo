#include "KeyboardActionMapping.h"

#include <unordered_set>
#include <memory>

#include "Utility/MapAccess.h"

#include "InputEnumFunctions.h"

#ifdef __ANDROID__
#include <algorithm>
#include <array>
#include <mutex>
#include <jni.h>

#include "Engine/Engine.h"
#include "GUI/GUIWindow.h"

namespace {
// Keep the button and action order in sync with the lower-screen Controls menu.
constexpr std::array handheldButtons = {
    PlatformKey::KEY_GAMEPAD_A, PlatformKey::KEY_GAMEPAD_B, PlatformKey::KEY_GAMEPAD_X, PlatformKey::KEY_GAMEPAD_Y,
    PlatformKey::KEY_GAMEPAD_L1, PlatformKey::KEY_GAMEPAD_R1, PlatformKey::KEY_GAMEPAD_L2, PlatformKey::KEY_GAMEPAD_R2,
    PlatformKey::KEY_GAMEPAD_BACK, PlatformKey::KEY_GAMEPAD_START, PlatformKey::KEY_GAMEPAD_L3, PlatformKey::KEY_GAMEPAD_R3,
    PlatformKey::KEY_GAMEPAD_UP, PlatformKey::KEY_GAMEPAD_DOWN, PlatformKey::KEY_GAMEPAD_LEFT, PlatformKey::KEY_GAMEPAD_RIGHT,
};
constexpr std::array handheldActions = {
    INPUT_ACTION_INVALID, INPUT_ACTION_INTERACT, INPUT_ACTION_PASS, INPUT_ACTION_JUMP, INPUT_ACTION_OPEN_SPELLBOOK,
    INPUT_ACTION_QUICK_CAST, INPUT_ACTION_ATTACK, INPUT_ACTION_FLY_DOWN, INPUT_ACTION_FLY_UP,
    INPUT_ACTION_TOGGLE_TURN_BASED, INPUT_ACTION_ESCAPE, INPUT_ACTION_TOGGLE_ALWAYS_RUN, INPUT_ACTION_CENTER_VIEW,
    INPUT_ACTION_OPEN_INVENTORY, INPUT_ACTION_REST, INPUT_ACTION_OPEN_MAP, INPUT_ACTION_OPEN_QUESTS,
    INPUT_ACTION_NEXT_CHAR, INPUT_ACTION_QUICK_SAVE, INPUT_ACTION_QUICK_LOAD, INPUT_ACTION_YELL, INPUT_ACTION_FLY_LAND,
};
std::mutex handheldBindingsMutex;
std::array<jint, handheldButtons.size()> handheldBindings = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16};
} // namespace

extern "C" JNIEXPORT void JNICALL Java_org_openenroth_game_OpenEnroth_setHandheldBindings(
        JNIEnv *env, jclass, jintArray bindings) {
    if (!bindings || env->GetArrayLength(bindings) != static_cast<jsize>(handheldButtons.size()))
        return;

    std::array<jint, handheldButtons.size()> updated;
    env->GetIntArrayRegion(bindings, 0, updated.size(), updated.data());
    if (env->ExceptionCheck() || !std::ranges::all_of(updated, [](jint action) {
        return action >= 0 && action < static_cast<jint>(handheldActions.size());
    }))
        return;

    std::lock_guard lock(handheldBindingsMutex);
    handheldBindings = updated;
}
#endif

std::shared_ptr<Io::KeyboardActionMapping> keyboardActionMapping = nullptr;

extern std::unordered_set<InputAction> key_map_conflicted;  // 506E6C

//----- (00459C8D) --------------------------------------------------------
Io::KeyboardActionMapping::KeyboardActionMapping(std::shared_ptr<GameConfig> config) : _config(config) {
    auto fill = [] (const ConfigSection &section, auto *mapping) {
        for (AnyConfigEntry *anyEntry : section.entries())
            if (KeyConfigEntry *entry = dynamic_cast<KeyConfigEntry *>(anyEntry))
                (*mapping)[entry->inputAction()] = entry;
    };

    fill(config->keybindings, &_keyboardEntryByInputAction);
    fill(config->gamepad, &_gamepadEntryByInputAction);
}

PlatformKey Io::KeyboardActionMapping::keyFor(InputAction action) const {
    KeyConfigEntry *entry = valueOr(_keyboardEntryByInputAction, action, nullptr);
    return entry ? entry->value() : PlatformKey::KEY_NONE;
}

PlatformKey Io::KeyboardActionMapping::gamepadKeyFor(InputAction action) const {
    KeyConfigEntry *entry = valueOr(_gamepadEntryByInputAction, action, nullptr);
    PlatformKey configured = entry ? entry->value() : PlatformKey::KEY_NONE;
#ifdef __ANDROID__
    if (current_screen_type == SCREEN_GAME && GetCurrentMenuID() == MENU_NONE && uGameState == GAME_STATE_PLAYING) {
        auto position = std::ranges::find(handheldActions, action);
        if (position != handheldActions.end() && action != INPUT_ACTION_INVALID) {
            std::lock_guard lock(handheldBindingsMutex);
            auto button = std::ranges::find(handheldBindings, position - handheldActions.begin());
            if (button != handheldBindings.end())
                return handheldButtons[button - handheldBindings.begin()];
            return PlatformKey::KEY_NONE;
        }
        if (std::ranges::find(handheldButtons, configured) != handheldButtons.end())
            return PlatformKey::KEY_NONE;
    }
#endif
    return configured;
}

// TODO(captainurist): maybe we need to split InputActions to sets by WindowType so guarantee of only one InputAction per key is restored.
bool Io::KeyboardActionMapping::isBound(InputAction action, PlatformKey key) const {
    if (action == INPUT_ACTION_INVALID || key == PlatformKey::KEY_NONE)
        return false;
    if (KeyConfigEntry *entry = valueOr(_keyboardEntryByInputAction, action, nullptr); entry && entry->value() == key)
        return true;
    return gamepadKeyFor(action) == key;
}

Io::Keybindings Io::KeyboardActionMapping::currentKeybindings(KeybindingsQuery query) const {
    Io::Keybindings result;
    for (const auto &[inputAction, configEntry] : _keyboardEntryByInputAction)
        if (query == KEYBINDINGS_ALL || (query == KEYBINDINGS_CONFIGURABLE && allConfigurableInputActions().contains(inputAction)))
            result.emplace(inputAction, configEntry->value());
    return result;
}

Io::Keybindings Io::KeyboardActionMapping::defaultKeybindings(KeybindingsQuery query) const {
    Io::Keybindings result;
    for (const auto &[inputAction, configEntry] : _keyboardEntryByInputAction)
        if (query == KEYBINDINGS_ALL || (query == KEYBINDINGS_CONFIGURABLE && allConfigurableInputActions().contains(inputAction)))
            result.emplace(inputAction, configEntry->defaultValue());
    return result;
}

void Io::KeyboardActionMapping::applyKeybindings(const Io::Keybindings &keybindings) {
    for (const auto &[inputAction, key] : keybindings)
        _keyboardEntryByInputAction[inputAction]->setValue(key);
}
