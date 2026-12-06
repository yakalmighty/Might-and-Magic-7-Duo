#include "KeyboardController.h"

#include "Library/Platform/Interface/PlatformEvents.h"

KeyboardController::KeyboardController() : PlatformEventFilter({
    EVENT_KEY_PRESS, EVENT_KEY_RELEASE,
#ifdef __ANDROID__
    EVENT_GAMEPAD_KEY_PRESS, EVENT_GAMEPAD_KEY_RELEASE, EVENT_GAMEPAD_DISCONNECTED, EVENT_WINDOW_DEACTIVATE,
#endif
}) {}

bool KeyboardController::isKeyPressedThisFrame(PlatformKey key) const {
    if (key == PlatformKey::KEY_NONE)
        return false;

    return _isKeyPressedThisFrame[key];
}

bool KeyboardController::isKeyDownThisFrame(PlatformKey key) const {
    if (key == PlatformKey::KEY_NONE)
        return false;

    return _isKeyDown[key] || _isKeyPressedThisFrame[key];
}

void KeyboardController::press(PlatformKey key) {
    if (_isKeyDown[key])
        return; // Auto repeat

    _isKeyDown[key] = true;
    _isKeyPressedThisFrame[key] = true;
}

bool KeyboardController::keyPressEvent(const PlatformKeyEvent *event) {
    press(event->key);
    return false;
}

bool KeyboardController::keyReleaseEvent(const PlatformKeyEvent *event) {
    _isKeyDown[event->key] = false;
    return false;
}

#ifdef __ANDROID__
bool KeyboardController::gamepadKeyPressEvent(const PlatformGamepadKeyEvent *event) {
    press(event->key);
    return false;
}

bool KeyboardController::gamepadKeyReleaseEvent(const PlatformGamepadKeyEvent *event) {
    _isKeyDown[event->key] = false;
    return false;
}

bool KeyboardController::gamepadConnectionEvent(const PlatformGamepadEvent *) {
    for (int key = static_cast<int>(PlatformKey::KEY_GAMEPAD_A); key <= static_cast<int>(PlatformKey::KEY_GAMEPAD_R2); ++key) {
        _isKeyDown[static_cast<PlatformKey>(key)] = false;
        _isKeyPressedThisFrame[static_cast<PlatformKey>(key)] = false;
    }
    return false;
}

bool KeyboardController::activationEvent(const PlatformWindowEvent *) {
    reset();
    return false;
}
#endif

void KeyboardController::processMessages(PlatformEventHandler *eventHandler) {
    _isKeyPressedThisFrame.fill(false);
    ProxyEventLoop::processMessages(eventHandler);
}

void KeyboardController::reset() {
    _isKeyDown.fill(false);
    _isKeyPressedThisFrame.fill(false);
}
