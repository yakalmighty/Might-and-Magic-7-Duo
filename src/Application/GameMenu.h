#pragma once

#include <memory>

#include "GUI/GUIEnums.h"

namespace Io {
class Mouse;
} // namespace Io

class Menu {
 public:
    Menu();
    ~Menu();

    void MenuLoop(UIMessageType initialCommand = UIMSG_0);

 private:
     std::shared_ptr<Io::Mouse> mouse = nullptr;

     void EventLoop();
};
