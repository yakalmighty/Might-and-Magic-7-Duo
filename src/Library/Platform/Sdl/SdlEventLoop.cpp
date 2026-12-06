#include "SdlEventLoop.h"

#include <SDL3/SDL.h>

#include <algorithm>
#include <cassert>
#include <vector>

#include "Library/Platform/Interface/PlatformEventHandler.h"
#include "Library/Platform/Interface/PlatformEnums.h"

#include "Utility/Segment.h"
#include "Utility/ScopeGuard.h"

#include "SdlPlatformSharedState.h"
#include "SdlEnumTranslation.h"
#include "SdlWindow.h"
#include "SdlGamepad.h"

#ifdef __ANDROID__
#include <android/keycodes.h>
#include <jni.h>

static Uint32 androidGamepadButtonEventType() {
    static const Uint32 type = SDL_RegisterEvents(1);
    return type;
}

extern "C" JNIEXPORT jboolean JNICALL Java_org_openenroth_game_OpenEnroth_postGamepadButton(
        JNIEnv *, jclass, jint androidKey, jboolean pressed, jboolean repeat) {
    PlatformKey key;
    switch (androidKey) {
    case AKEYCODE_BUTTON_A: key = PlatformKey::KEY_GAMEPAD_A; break;
    case AKEYCODE_BUTTON_B: key = PlatformKey::KEY_GAMEPAD_B; break;
    case AKEYCODE_BUTTON_X: key = PlatformKey::KEY_GAMEPAD_X; break;
    case AKEYCODE_BUTTON_Y: key = PlatformKey::KEY_GAMEPAD_Y; break;
    case AKEYCODE_BUTTON_L1: key = PlatformKey::KEY_GAMEPAD_L1; break;
    case AKEYCODE_BUTTON_R1: key = PlatformKey::KEY_GAMEPAD_R1; break;
    case AKEYCODE_BUTTON_SELECT: key = PlatformKey::KEY_GAMEPAD_BACK; break;
    case AKEYCODE_BUTTON_START: key = PlatformKey::KEY_GAMEPAD_START; break;
    case AKEYCODE_BUTTON_THUMBL: key = PlatformKey::KEY_GAMEPAD_L3; break;
    case AKEYCODE_BUTTON_THUMBR: key = PlatformKey::KEY_GAMEPAD_R3; break;
    case AKEYCODE_DPAD_UP: key = PlatformKey::KEY_GAMEPAD_UP; break;
    case AKEYCODE_DPAD_DOWN: key = PlatformKey::KEY_GAMEPAD_DOWN; break;
    case AKEYCODE_DPAD_LEFT: key = PlatformKey::KEY_GAMEPAD_LEFT; break;
    case AKEYCODE_DPAD_RIGHT: key = PlatformKey::KEY_GAMEPAD_RIGHT; break;
    default: return JNI_FALSE;
    }

    if (repeat)
        return JNI_TRUE;
    if (!SDL_WasInit(SDL_INIT_EVENTS))
        return JNI_FALSE;
    SDL_Event event{};
    event.type = androidGamepadButtonEventType();
    if (!event.type)
        return JNI_FALSE;
    event.user.code = pressed ? static_cast<int>(key) : -static_cast<int>(key);
    return SDL_PushEvent(&event);
}

static bool usesRetroidStickAxes(SDL_JoystickID id) {
    SDL_Joystick *joystick = SDL_GetJoystickFromID(id);
    // Pocket Duo presents its built-in controls as an Xbox controller with Retroid's own IDs.
    return joystick && SDL_GetJoystickVendor(joystick) == 0x2022 && SDL_GetJoystickProduct(joystick) == 0x3002;
}
#endif

SdlEventLoop::SdlEventLoop(SdlPlatformSharedState *state): _state(state) {
    assert(state);
    _state->registerEventLoop(this);
}

SdlEventLoop::~SdlEventLoop() {
    _state->unregisterEventLoop(this);
}

void SdlEventLoop::exec(PlatformEventHandler *eventHandler) {
    assert(eventHandler);

    _quitRequested = false;

    SDL_Event e;
    while (SDL_WaitEvent(&e)) {
        dispatchEvent(eventHandler, &e);

        if (_quitRequested)
            break;
    }
}

void SdlEventLoop::quit() {
    _quitRequested = true;
}

void SdlEventLoop::processMessages(PlatformEventHandler *eventHandler) {
    assert(eventHandler);

    SDL_Event e;
    while (SDL_PollEvent(&e))
        dispatchEvent(eventHandler, &e);
}

void SdlEventLoop::waitForMessages() {
    if (!SDL_WaitEvent(nullptr))
        _state->logSdlError("SDL_WaitEvent");
}

void SdlEventLoop::dispatchEvent(PlatformEventHandler *eventHandler, const SDL_Event *event) {
    dispatchNativeEvent(eventHandler, event);

#ifdef __ANDROID__
    if (event->type == androidGamepadButtonEventType()) {
        PlatformGamepadKeyEvent button;
        button.type = event->user.code > 0 ? EVENT_GAMEPAD_KEY_PRESS : EVENT_GAMEPAD_KEY_RELEASE;
        button.key = static_cast<PlatformKey>(std::abs(event->user.code));
        dispatchEvent(eventHandler, &button);
        return;
    }
#endif

    switch(event->type) {
    case SDL_EVENT_QUIT:
        dispatchQuitEvent(eventHandler, &event->quit);
        break;
    case SDL_EVENT_KEY_UP:
    case SDL_EVENT_KEY_DOWN:
        dispatchKeyEvent(eventHandler, &event->key);
        break;
    case SDL_EVENT_MOUSE_MOTION:
        dispatchMouseMoveEvent(eventHandler, &event->motion);
        break;
    case SDL_EVENT_MOUSE_BUTTON_UP:
    case SDL_EVENT_MOUSE_BUTTON_DOWN:
        dispatchMouseButtonEvent(eventHandler, &event->button);
        break;
    case SDL_EVENT_MOUSE_WHEEL:
        dispatchMouseWheelEvent(eventHandler, &event->wheel);
    case SDL_EVENT_FINGER_UP:
    case SDL_EVENT_FINGER_DOWN:
    case SDL_EVENT_FINGER_MOTION:
        dispatchTouchFingerEvent(eventHandler, &event->tfinger);
        break;
    case SDL_EVENT_WINDOW_FOCUS_GAINED:
    case SDL_EVENT_WINDOW_FOCUS_LOST:
    case SDL_EVENT_WINDOW_CLOSE_REQUESTED:
    case SDL_EVENT_WINDOW_MOVED:
    case SDL_EVENT_WINDOW_PIXEL_SIZE_CHANGED:
        dispatchWindowEvent(eventHandler, &event->window);
        break;
    case SDL_EVENT_GAMEPAD_ADDED:
        dispatchGamepadConnectedEvent(eventHandler, &event->gdevice);
        break;
    case SDL_EVENT_GAMEPAD_REMOVED:
        dispatchGamepadDisconnectedEvent(eventHandler, &event->gdevice);
        break;
    case SDL_EVENT_GAMEPAD_BUTTON_DOWN:
    case SDL_EVENT_GAMEPAD_BUTTON_UP:
        dispatchGamepadButtonEvent(eventHandler, &event->gbutton);
        break;
#ifdef __ANDROID__
    case SDL_EVENT_JOYSTICK_AXIS_MOTION: {
        constexpr PlatformKey sticks[] = {
            PlatformKey::KEY_GAMEPAD_LEFTSTICK_RIGHT, PlatformKey::KEY_GAMEPAD_LEFTSTICK_DOWN,
            PlatformKey::KEY_GAMEPAD_RIGHTSTICK_RIGHT, PlatformKey::KEY_GAMEPAD_RIGHTSTICK_DOWN,
        };
        const SDL_JoyAxisEvent &axis = event->jaxis;
        if (axis.axis < std::size(sticks) && usesRetroidStickAxes(axis.which)) {
            if (SdlGamepad *gamepad = _state->gamepad(axis.which)) {
                PlatformGamepadAxisEvent e;
                e.gamepad = gamepad;
                e.type = EVENT_GAMEPAD_AXIS;
                e.axis = sticks[axis.axis];
                e.value = std::clamp(axis.value / 32767.0f, -1.0f, 1.0f);
                dispatchEvent(eventHandler, &e);
            }
        }
        break;
    }
#endif
    case SDL_EVENT_GAMEPAD_AXIS_MOTION:
        dispatchGamepadAxisEvent(eventHandler, &event->gaxis);
        break;
    case SDL_EVENT_TEXT_INPUT:
        dispatchTextInputEvent(eventHandler, &event->text);
        break;
    default:
        break;
    }
}

void SdlEventLoop::dispatchEvent(PlatformEventHandler *eventHandler, const PlatformEvent *event) {
    assert(Segment(EVENT_FIRST, EVENT_LAST).contains(event->type));

    eventHandler->event(event);
}

void SdlEventLoop::dispatchNativeEvent(PlatformEventHandler *eventHandler, const SDL_Event *event) {
    PlatformNativeEvent e;
    e.type = EVENT_NATIVE;
    e.nativeEvent = event;

    dispatchEvent(eventHandler, &e);
}

void SdlEventLoop::dispatchQuitEvent(PlatformEventHandler *eventHandler, const SDL_QuitEvent *event) {
    // We don't notify the app of a "termination event", but close all windows instead.
    PlatformWindowEvent e;
    e.type = EVENT_WINDOW_CLOSE_REQUEST;

    // Saving the ids and not window pointers here is intentional as literally anything could happen
    // inside the event handlers.
    std::vector<uint32_t> windowIds = _state->allWindowIds();
    for (uint32_t id : windowIds) {
        if (PlatformWindow *window = _state->window(id)) { // Window still alive?
            e.window = window;
            dispatchEvent(eventHandler, &e);
        }
    }
}

void SdlEventLoop::dispatchKeyEvent(PlatformEventHandler *eventHandler, const SDL_KeyboardEvent *event) {
    if (event->windowID == 0)
        return; // This happens.

    PlatformKeyEvent e;
    e.window = _state->window(event->windowID);
    e.type = event->type == SDL_EVENT_KEY_UP ? EVENT_KEY_RELEASE : EVENT_KEY_PRESS;
    e.isAutoRepeat = event->repeat;
    e.mods = translateSdlMods(event->mod);

    // Note: translating event->key works for a Russian keyboard layout b/c KEYCODE_OPTION_LATIN_LETTERS is enabled
    // by default.
    e.key = translateSdlKey(event->key);

    if (e.key != PlatformKey::KEY_NONE)
        dispatchEvent(eventHandler, &e);
}

void SdlEventLoop::dispatchMouseMoveEvent(PlatformEventHandler *eventHandler, const SDL_MouseMotionEvent *event) {
    if (event->windowID == 0)
        return; // This happens.

    PlatformMouseEvent e;
    e.type = EVENT_MOUSE_MOVE;
    e.window = _state->window(event->windowID);
    e.button = BUTTON_NONE;
    e.buttons = translateSdlMouseButtons(event->state);
    e.isDoubleClick = false;
    // TODO(pskelton): mouse events are floats in SDL3
    e.pos = Pointi(event->x, event->y);
    e.rel = Pointi(event->xrel, event->yrel);
    dispatchEvent(eventHandler, &e);
}

void SdlEventLoop::dispatchMouseButtonEvent(PlatformEventHandler *eventHandler, const SDL_MouseButtonEvent *event) {
    if (event->windowID == 0)
        return; // This happens.

    PlatformMouseEvent e;
    e.type = event->type == SDL_EVENT_MOUSE_BUTTON_UP ? EVENT_MOUSE_BUTTON_RELEASE : EVENT_MOUSE_BUTTON_PRESS;
    e.window = _state->window(event->windowID);
    e.button = translateSdlMouseButton(event->button);
    e.buttons = translateSdlMouseButtons(SDL_GetMouseState(nullptr, nullptr));
    e.pos = Pointi(event->x, event->y);

    if (event->type == SDL_EVENT_MOUSE_BUTTON_UP) {
        e.isDoubleClick = false;
    } else {
#ifndef __ANDROID__
        // TODO(captainurist): We're on SDL3 now and this needs to be retested.
        //
        // Number of clicks as reported by SDL starts at 1, and by clicking repeatedly you can get this number
        // literally to 100s. We just treat every 2nd click as a double click.
        assert(event->clicks > 0);
        e.isDoubleClick = (event->clicks % 2 == 0);
#else
        // On Android it seems to start with 0.
        e.isDoubleClick = (event->clicks % 2 == 1);
#endif
    }

    if (e.button != BUTTON_NONE)
        dispatchEvent(eventHandler, &e);
}

void SdlEventLoop::dispatchMouseWheelEvent(PlatformEventHandler *eventHandler, const SDL_MouseWheelEvent *event) {
    if (event->windowID == 0)
        return; // This happens.

    PlatformWheelEvent e;
    e.type = EVENT_MOUSE_WHEEL;
    e.window = _state->window(event->windowID);
    // SDL inverts event->y for us when event->direction == SDL_MOUSEWHEEL_FLIPPED, so we don't need to check for it.
    e.angleDelta = Pointi(event->x, event->y);
    dispatchEvent(eventHandler, &e);
}

void SdlEventLoop::dispatchTouchFingerEvent(PlatformEventHandler *eventHandler, const SDL_TouchFingerEvent *event) {
    if (event->windowID == 0)
        return; // This happens.

    PlatformMouseEvent e;
    switch (event->type) {
    case SDL_EVENT_FINGER_DOWN:
        e.type = EVENT_MOUSE_BUTTON_PRESS;
        e.button = BUTTON_LEFT;
        e.buttons = BUTTON_LEFT; // Not calling SDL_GetMouseState here because if we want buttons to sync up properly
                                 // then we'd also need to get touch state from inside the mouse event.
        break;
    case SDL_EVENT_FINGER_UP:
        e.type = EVENT_MOUSE_BUTTON_RELEASE;
        e.button = BUTTON_LEFT;
        break;
    case SDL_EVENT_FINGER_MOTION:
        e.type = EVENT_MOUSE_MOVE;
        break;
    default:
        return;
    }
    e.window = _state->window(event->windowID);
    e.pos = Pointi(event->x * e.window->size().w, event->y * e.window->size().h);

    dispatchEvent(eventHandler, &e);
}

void SdlEventLoop::dispatchWindowEvent(PlatformEventHandler *eventHandler, const SDL_WindowEvent *event) {
    if (event->windowID == 0)
        return; // Shouldn't really happen, but we check just in case.

    PlatformEventType type = EVENT_INVALID;

    switch (event->type) {
    case SDL_EVENT_WINDOW_FOCUS_GAINED:
        type = EVENT_WINDOW_ACTIVATE;
        break;
    case SDL_EVENT_WINDOW_FOCUS_LOST:
        type = EVENT_WINDOW_DEACTIVATE;
        break;
    case SDL_EVENT_WINDOW_CLOSE_REQUESTED:
        type = EVENT_WINDOW_CLOSE_REQUEST;
        break;
    case SDL_EVENT_WINDOW_MOVED:
        dispatchWindowMoveEvent(eventHandler, event);
        return;
    case SDL_EVENT_WINDOW_PIXEL_SIZE_CHANGED:
        // SDL reports window resizes with two events:
        // SDL_EVENT_WINDOW_RESIZED - this one is fired only for resizes triggered by user / window manager.
        // SDL_EVENT_WINDOW_PIXEL_SIZE_CHANGED - this one is fired every time window size changes, including with a call
        //                                       to SDL_SetWindowSize.
        // We obviously need the latter of the two.
        dispatchWindowResizeEvent(eventHandler, event);
        return;
    default:
        return;
    }

    PlatformWindowEvent e;
    e.type = type;
    e.window = _state->window(event->windowID);
    dispatchEvent(eventHandler, &e);
}

void SdlEventLoop::dispatchWindowMoveEvent(PlatformEventHandler *eventHandler, const SDL_WindowEvent *event) {
    assert(event->windowID != 0); // Checked by caller.

    PlatformMoveEvent e;
    e.type = EVENT_WINDOW_MOVE;
    e.window = _state->window(event->windowID);
    e.pos = {event->data1, event->data2};
    dispatchEvent(eventHandler, &e);
}

void SdlEventLoop::dispatchWindowResizeEvent(PlatformEventHandler *eventHandler, const SDL_WindowEvent *event) {
    assert(event->windowID != 0); // Checked by caller.

    PlatformResizeEvent e;
    e.type = EVENT_WINDOW_RESIZE;
    e.window = _state->window(event->windowID);
    e.size = {event->data1, event->data2};
    dispatchEvent(eventHandler, &e);
}

void SdlEventLoop::dispatchGamepadConnectedEvent(PlatformEventHandler *eventHandler, const SDL_GamepadDeviceEvent *event) {
    PlatformGamepadEvent e;
    e.type = EVENT_GAMEPAD_CONNECTED;
    e.gamepad = _state->initializeGamepad(event->which);
    if (!e.gamepad)
        return;

    dispatchEvent(eventHandler, &e);
}

void SdlEventLoop::dispatchGamepadDisconnectedEvent(PlatformEventHandler *eventHandler, const SDL_GamepadDeviceEvent *event) {
    PlatformGamepadEvent e;
    e.type = EVENT_GAMEPAD_DISCONNECTED;
    e.gamepad = _state->gamepad(event->which);
    if (!e.gamepad)
        return;

    MM_AT_SCOPE_EXIT(_state->deinitializeGamepad(event->which));

    dispatchEvent(eventHandler, &e);
}

void SdlEventLoop::dispatchGamepadButtonEvent(PlatformEventHandler *eventHandler, const SDL_GamepadButtonEvent *event) {
    PlatformGamepadKeyEvent e;
    e.gamepad = _state->gamepad(event->which);
    e.type = event->type == SDL_EVENT_GAMEPAD_BUTTON_UP ? EVENT_GAMEPAD_KEY_RELEASE : EVENT_GAMEPAD_KEY_PRESS;
    e.key = translateSdlGamepadButton(static_cast<SDL_GamepadButton>(event->button));

    if (!e.gamepad || e.key == PlatformKey::KEY_NONE)
        return;

    dispatchEvent(eventHandler, &e);
}

void SdlEventLoop::dispatchGamepadAxisEvent(PlatformEventHandler *eventHandler, const SDL_GamepadAxisEvent *event) {
#ifdef __ANDROID__
    if (event->axis <= SDL_GAMEPAD_AXIS_RIGHTY && usesRetroidStickAxes(event->which))
        return;
#endif
    PlatformGamepadAxisEvent e;
    e.gamepad = _state->gamepad(event->which);
    e.type = EVENT_GAMEPAD_AXIS;
    e.axis = translateSdlGamepadAxis(static_cast<SDL_GamepadAxis>(event->axis));
    e.value = std::clamp(event->value / 31767.0f, -1.0f, 1.0f);

    if (!e.gamepad || e.axis == PlatformKey::KEY_NONE)
        return;

#ifdef __ANDROID__
    if (e.axis == PlatformKey::KEY_GAMEPAD_L2 || e.axis == PlatformKey::KEY_GAMEPAD_R2) {
        bool pressed = e.value >= 0.5f;
        auto *gamepad = static_cast<SdlGamepad *>(e.gamepad);
        if (gamepad->updateTrigger(static_cast<SDL_GamepadAxis>(event->axis), pressed)) {
            PlatformGamepadKeyEvent key;
            key.type = pressed ? EVENT_GAMEPAD_KEY_PRESS : EVENT_GAMEPAD_KEY_RELEASE;
            key.gamepad = gamepad;
            key.key = e.axis;
            dispatchEvent(eventHandler, &key);
        }
        return;
    }
#endif

    dispatchEvent(eventHandler, &e);
}

void SdlEventLoop::dispatchTextInputEvent(PlatformEventHandler* eventHandler, const SDL_TextInputEvent* event) {
    PlatformTextInputEvent e;
    e.type = EVENT_TEXT_INPUT;
    e.window = _state->window(event->windowID);
    e.text = event->text;

    dispatchEvent(eventHandler, &e);
}
