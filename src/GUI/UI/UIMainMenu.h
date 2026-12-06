#pragma once

#include <functional>
#include <memory>

#include "GUI/GUIWindow.h"

class GUIWindow_MainMenu : public GUIWindow {
 public:
    GUIWindow_MainMenu();
    virtual ~GUIWindow_MainMenu();

    virtual void Update() override;

    void processMessage(UIMessageType messageType);
#ifdef __ANDROID__
    static GUIWindow_MainMenu *handheldMainMenu();
    void moveHandheldHighlight(Pointi direction);
    void selectHandheldOption();
#endif

 protected:
    GUIButton *pBtnExit = nullptr;
    GUIButton *pBtnCredits = nullptr;
    GUIButton *pBtnLoad = nullptr;
    GUIButton *pBtnNew = nullptr;

    std::shared_ptr<GraphicsImage> main_menu_background;

    std::shared_ptr<GraphicsImage> ui_mainmenu_new;
    std::shared_ptr<GraphicsImage> ui_mainmenu_load;
    std::shared_ptr<GraphicsImage> ui_mainmenu_credits;
    std::shared_ptr<GraphicsImage> ui_mainmenu_exit;

#ifdef __ANDROID__
 private:
    int _handheldSelection = 0;
    enum class SideAction { None, Updates, Donation };
    SideAction _sideAction = SideAction::None;
    bool _usingHandheldNavigation = false;
#endif
};
