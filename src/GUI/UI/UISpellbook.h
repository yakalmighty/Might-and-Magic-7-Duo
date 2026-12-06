#pragma once

#include <array>
#include <memory>

#include "Engine/Spells/SpellEnums.h"

#include "GUI/GUIWindow.h"

class GUIWindow_Spellbook : public GUIWindow {
 public:
    GUIWindow_Spellbook();
    virtual ~GUIWindow_Spellbook();

    virtual void Update() override;

    void openSpellbookPage(MagicSchool page);
#ifdef __ANDROID__
    static GUIWindow_Spellbook *handheldSpellbook();
    void moveHandheldFocus(Pointi direction);
    void activateHandheldFocus();
#endif

 protected:
    void loadSpellbook();
    void openSpellbook();
    void initializeTextures();
    void drawCurrentSchoolBackground();
    void onCloseSpellBook();
    void onCloseSpellBookPage();
#ifdef __ANDROID__
    GUIButton *_handheldFocus = nullptr;
#endif

    std::shared_ptr<GraphicsImage> ui_spellbook_btn_quckspell;
    std::shared_ptr<GraphicsImage> ui_spellbook_btn_quckspell_click;
    std::shared_ptr<GraphicsImage> ui_spellbook_btn_close;
    std::shared_ptr<GraphicsImage> ui_spellbook_btn_close_click;

    IndexedArray<std::shared_ptr<GraphicsImage>, MAGIC_SCHOOL_FIRST, MAGIC_SCHOOL_LAST> ui_spellbook_school_backgrounds;
    IndexedArray<std::array<std::shared_ptr<GraphicsImage>, 2>, MAGIC_SCHOOL_FIRST, MAGIC_SCHOOL_LAST> ui_spellbook_school_tabs;

    std::array<std::shared_ptr<GraphicsImage>, 12> SBPageCSpellsTextureList;
    std::array<std::shared_ptr<GraphicsImage>, 12> SBPageSSpellsTextureList;
};

extern SpellId spellbookSelectedSpell;
