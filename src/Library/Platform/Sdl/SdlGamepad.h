#pragma once

#include <SDL3/SDL.h>

#include <string>

#include "Library/Platform/Interface/PlatformGamepad.h"

class SdlPlatformSharedState;

class SdlGamepad: public PlatformGamepad {
 public:
    SdlGamepad(SdlPlatformSharedState *state, SDL_Gamepad *gamepad, SDL_JoystickID id);
    virtual ~SdlGamepad();

    virtual std::string model() const override;
    virtual std::string serial() const override;

#ifdef __ANDROID__
    bool updateTrigger(SDL_GamepadAxis axis, bool pressed) {
        bool &previous = axis == SDL_GAMEPAD_AXIS_LEFT_TRIGGER ? _leftTrigger : _rightTrigger;
        if (previous == pressed)
            return false;
        previous = pressed;
        return true;
    }
#endif

    SDL_JoystickID id() {
        return _id;
    }

 private:
    SdlPlatformSharedState *_state = nullptr;
    SDL_Gamepad *_gamepad = nullptr;
    SDL_JoystickID _id = 0;
#ifdef __ANDROID__
    bool _leftTrigger = false;
    bool _rightTrigger = false;
#endif
};
