#include "GUI/UI/UIMainMenu.h"

#include <algorithm>
#include <memory>

#ifdef __ANDROID__
#include <atomic>
#include <jni.h>
#include "GUI/UI/UIPopup.h"
#endif
#include <utility>

#include "Engine/EngineGlobals.h"
#include "Engine/Localization.h"
#include "Engine/Graphics/Renderer/Renderer.h"
#include "Engine/Graphics/Image.h"
#include "Engine/AssetsManager.h"
#include "Engine/Engine.h"

#include "GUI/GUIButton.h"
#include "GUI/GUIFont.h"
#include "GUI/GUIMessageQueue.h"

#include "Io/Mouse.h"

#ifdef __ANDROID__
namespace {
constexpr int mainMenuVisible = 1;
constexpr int donationSelected = 2;
constexpr int donationRequested = 4;
constexpr int updatesSelected = 8;
constexpr int updatesRequested = 16;
std::atomic<int> mainMenuState = 0;
}

extern "C" JNIEXPORT jint JNICALL Java_org_openenroth_game_OpenEnroth_readMainMenuState(JNIEnv *, jclass) {
    return mainMenuState.fetch_and(~(donationRequested | updatesRequested));
}

GUIWindow_MainMenu *GUIWindow_MainMenu::handheldMainMenu() {
    if (GetCurrentMenuID() != MENU_MAIN)
        return nullptr;
    for (auto *window : lWindowList) {
        if (auto *menu = dynamic_cast<GUIWindow_MainMenu *>(window))
            return menu;
    }
    return nullptr;
}

void GUIWindow_MainMenu::moveHandheldHighlight(Pointi direction) {
    _usingHandheldNavigation = true;
    if (direction.x < 0) {
        if (_sideAction == SideAction::None)
            _sideAction = SideAction::Updates;
    } else if (direction.x > 0) {
        _sideAction = SideAction::None;
    } else if (_sideAction != SideAction::None) {
        _sideAction = direction.y < 0 ? SideAction::Updates : SideAction::Donation;
    } else {
        _handheldSelection = std::clamp(_handheldSelection + direction.y, 0, 3);
    }

    mainMenuState.fetch_and(~(donationSelected | updatesSelected));
    if (_sideAction == SideAction::Updates)
        mainMenuState.fetch_or(updatesSelected);
    if (_sideAction == SideAction::Donation)
        mainMenuState.fetch_or(donationSelected);
}

void GUIWindow_MainMenu::selectHandheldOption() {
    if (_sideAction == SideAction::Updates) {
        mainMenuState.fetch_or(updatesRequested);
        return;
    }
    if (_sideAction == SideAction::Donation) {
        mainMenuState.fetch_or(donationRequested);
        return;
    }
    GUIButton *buttons[] = {pBtnNew, pBtnLoad, pBtnCredits, pBtnExit};
    GUIButton *button = buttons[_handheldSelection];
    engine->_messageQueue->addMessageCurrentFrame(button->msg, button->msg_param, 0);
}
#endif

GUIWindow_MainMenu::GUIWindow_MainMenu() :
    GUIWindow(WINDOW_MAIN_MENU, {0, 0}, render->GetRenderDimensions()) {
    main_menu_background = assets->getIcon("title.pcx");

    ui_mainmenu_new = assets->getIcon("title_new");
    ui_mainmenu_load = assets->getIcon("title_load");
    ui_mainmenu_credits = assets->getIcon("title_cred");
    ui_mainmenu_exit = assets->getIcon("title_exit");

    pBtnNew = CreateButton("MainMenu_NewGame", {495, 172}, ui_mainmenu_new->size(), BUTTON_TYPE_NORMAL, 0,
                           UIMSG_MainMenu_ShowPartyCreationWnd, 0, INPUT_ACTION_NEW_GAME, "", {ui_mainmenu_new});
    pBtnLoad = CreateButton("MainMenu_LoadGame", {495, 227}, ui_mainmenu_load->size(), BUTTON_TYPE_NORMAL, 0,
                            UIMSG_MainMenu_ShowLoadWindow, 1, INPUT_ACTION_LOAD_GAME, "", {ui_mainmenu_load});
    pBtnCredits = CreateButton("MainMenu_Credits", {495, 282}, ui_mainmenu_credits->size(), BUTTON_TYPE_NORMAL, 0,
                               UIMSG_ShowCredits, 2, INPUT_ACTION_SHOW_CREDITS, "", {ui_mainmenu_credits});
    pBtnExit = CreateButton("MainMenu_ExitGame", {495, 337}, ui_mainmenu_exit->size(), BUTTON_TYPE_NORMAL, 0,
                            UIMSG_ExitToWindows, 3, INPUT_ACTION_EXIT_GAME, "", {ui_mainmenu_exit});
#ifdef __ANDROID__
    mainMenuState.store(mainMenuVisible);
#endif
}

GUIWindow_MainMenu::~GUIWindow_MainMenu() {
#ifdef __ANDROID__
    mainMenuState.store(0);
#endif
    assets->evict(std::move(main_menu_background));
}

void GUIWindow_MainMenu::Update() {
    render->DrawQuad2D(main_menu_background, {0, 0});

    Pointi pt = mouse->position();
#ifdef __ANDROID__
    if (_usingHandheldNavigation) {
        if (_sideAction != SideAction::None)
            return;
        GUIButton *buttons[] = {pBtnNew, pBtnLoad, pBtnCredits, pBtnExit};
        pt = buttons[_handheldSelection]->rect.center();
    }
#endif

    std::shared_ptr<GraphicsImage> pTexture;
    for (GUIButton *pButton : vButtons) {
        if (pButton->Contains(pt.x, pt.y)) {
            auto pControlParam = pButton->msg_param;
            int pY = 0;
            switch (pControlParam) {  // backlight for buttons
                case 0:
                    pTexture = assets->getIcon("title_new");
                    pY = 172;
                    break;
                case 1:
                    pTexture = assets->getIcon("title_load");
                    pY = 227;
                    break;
                case 2:
                    pTexture = assets->getIcon("title_cred");
                    pY = 282;
                    break;
                case 3:
                    pTexture = assets->getIcon("title_exit");
                    pY = 337;
                    break;
            }
            render->DrawQuad2D(pTexture, {495, pY});
#ifdef __ANDROID__
            if (_usingHandheldNavigation)
                drawHandheldItemFocus(pButton->rect);
#endif
        }
    }
}

void GUIWindow_MainMenu::processMessage(UIMessageType message) {
    // Play the sound and change visual connected to the related button
    switch (message) {
    case UIMSG_MainMenu_ShowPartyCreationWnd:
        new OnButtonClick({ 495, 172 }, { 0, 0 }, pBtnNew);
        break;
    case UIMSG_MainMenu_ShowLoadWindow:
        new OnButtonClick({ 495, 227 }, { 0, 0 }, pBtnLoad);
        break;
    case UIMSG_ShowCredits:
        new OnButtonClick({ 495, 282 }, { 0, 0 }, pBtnCredits);
        break;
    case UIMSG_ExitToWindows:
        new OnButtonClick({ 495, 337 }, { 0, 0 }, pBtnExit);
        break;
    default:
        break;
    }
}
