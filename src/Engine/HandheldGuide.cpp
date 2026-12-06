#include "HandheldGuide.h"

#ifdef __ANDROID__
#include <algorithm>
#include <array>
#include <cctype>
#include <chrono>
#include <mutex>
#include <string>
#include <string_view>
#include <vector>

#include <jni.h>

#include "Engine/Party.h"
#include "Engine/Tables/MapTable.h"
#include "Engine/Tables/QuestTable.h"
#include "Utility/String/Encoding.h"

namespace {
struct Route {
    std::string_view title;
    std::string_view destination;
    std::string_view directions;
};

struct QuestRoute {
    QuestBit active;
    Route route;
    ItemId handInItem = ITEM_NULL;
    std::string_view handIn;
    QuestBit objectiveDone = QBIT_INVALID;
};

constexpr QuestRoute sharedQuests[] = {
    {QBIT_CASTLE_HARMONDALE_GOBLINS_ACTIVE, {"Reclaim Castle Harmondale", "Castle Harmondale",
        "Clear the occupied floor, then report to the Butler at the Harmondale inn."},
        ITEM_NULL, "Butler at the Harmondale inn", QBIT_CASTLE_HARMONDALE_GOBLINS_KILLED},
    {QBIT_CASTLE_HARMONDALE_REPAIR_ACTIVE, {"Repair Castle Harmondale", "Stone City, Barrow Downs",
        "Ask King Hothfarr IX for help repairing the castle. Use the south exit from Harmondale to reach the Barrow Downs."}},
    {QBIT_RED_DWARF_MINES_RESCUE_ACTIVE, {"Rescue the petrified miners", "Red Dwarf Mines, Bracada Desert",
        "Bring Hothfarr's elixir. Look for seven statues on the upper level and interact with each. Bring the rescued dwarves back to Stone City."}},
    {QBIT_ARBITER_CHOICE_ACTIVE, {"Choose a new Arbiter", "Castle Harmondale, then Bracada Desert or Deyja",
        "Hear the envoys in the throne room. Meet Fairweather at the Familiar Place for Light, or Sleen at the Snobbish Goblin for Dark. Escort your choice to the Arbiter's Hut in eastern Harmondale."}},
    {QBIT_LOREN_STEEL_RESCUE_ACTIVE, {"Rescue Loren Steel", "Tularean Caves, Tularean Forest",
        "Look for the prison wing beneath the caves and bring Loren back to Catherine at Castle Gryphonheart. This wartime assignment can expire."},
        ITEM_NULL, "Queen Catherine, Castle Gryphonheart", QBIT_LOREN_STEEL_FREED},
    {QBIT_RIVERSTRIDE_PLANS_ACTIVE, {"Recover the Riverstride plans", "Fort Riverstride, Erathia",
        "Reach the vault on the lower floor. A second entrance is under the bridge. Bring the plans to Eldrich Parson at Castle Navan."},
        ITEM_MESSAGE_RIVERSTRIDE_PLANS, "Eldrich Parson, Castle Navan"},
    {QBIT_GRYPHONHEART_TRUMPET_ACTIVE, {"Find Gryphonheart's Trumpet", "Tularean Forest battlefield",
        "Search near the Tularean Caves. Decide which court or the Arbiter should receive it before reporting in."},
        ITEM_QUEST_GRYPHONHEARTS_TRUMPET, "Your chosen court or the Arbiter"},
};

constexpr QuestRoute lightQuests[] = {
    {QBIT_OSCILLATION_OVERTHRUSTER_LIGHT_ACTIVE, {"Recover the Overthruster", "The Lincoln, through Avlee and the Shoals",
        "Put a wetsuit on each hero to cross from Avlee into the Shoals. Enter the Lincoln, restore power, and search the aft rooms. Return the device to Resurectra at Castle Lambent."},
        ITEM_QUEST_OSCILLATION_OVERTHRUSTER, "Resurectra, Castle Lambent"},
    {QBIT_XENOFEX_LIGHT_ACTIVE, {"Free Roland and stop Xenofex", "Colony Zod, Land of the Giants",
        "From Stone City, use the Nighon Tunnels and then the Tunnels to Eeofol. Find Roland's cage first to get access to Xenofex. Report to Resurectra."},
        ITEM_NULL, "Resurectra, Castle Lambent", QBIT_XENOFEX_KILLED},
    {QBIT_TOLBERTI_ASSASSINATION_ACTIVE, {"Recover Tolberti's Control Cube", "The Small House, The Pit",
        "Find Tolberti in the western part of the Pit and retrieve the cube. Bring it to Robert the Wise in Celeste."},
        ITEM_QUEST_CONTROL_CUBE, "Robert the Wise, Celeste"},
    {QBIT_ALTAR_PIECES_LIGHT_ACTIVE, {"Recover both altar pieces", "Temple of Light, Celeste and Temple of Dark, The Pit",
        "Collect one piece from each temple. In the Temple of Light, explore beyond the hidden door and use the three symbol panels. Bring both pieces to the quest giver in Celeste."}},
    {QBIT_SOUL_JARS_LIGHT_ACTIVE, {"Recover the case of soul jars", "Castle Gloaming, The Pit",
        "Take the boat route to the castle storage area and look for the case. Bring it to Sir Caneghem in Celeste."},
        ITEM_QUEST_CASE_OF_SOUL_JARS, "Sir Caneghem, Celeste"},
    {QBIT_WINE_CELLAR_ACTIVE, {"Investigate the Wine Cellar", "Wine Cellar, Tatalia",
        "Check the wine rack for a hidden passage. Search the inner rooms for the Elder Vampire and report back to Crag Hack."},
        ITEM_NULL, "Crag Hack, Celeste", QBIT_WINE_CELLAR_VAMPIRE_KILLED},
    {QBIT_WALLS_OF_MIST_ACTIVE, {"Pass the Walls of Mist", "Walls of Mist, Celeste",
        "Explore all three arches, bring the keys to the pillars, and exit without killing any guards. Invisibility is useful. Report to Gavin Magnus."},
        ITEM_NULL, "Gavin Magnus, Castle Lambent", QBIT_WALLS_OF_MIST_PASSED},
    {QBIT_GAVIN_MAGNUS_VISIT_ACTIVE, {"Meet Gavin Magnus", "Castle Lambent, Celeste",
        "Use the teleporter in central Bracada Desert to reach Celeste, then speak to Gavin Magnus in Castle Lambent."}},
};

constexpr QuestRoute darkQuests[] = {
    {QBIT_OSCILLATION_OVERTHRUSTER_DARK_ACTIVE, {"Recover the Overthruster", "The Lincoln, through Avlee and the Shoals",
        "Equip wetsuits for the crossing from Avlee. Once aboard, restore the ship's power and search the aft rooms. Return the device to Kastore in Castle Gloaming."},
        ITEM_QUEST_OSCILLATION_OVERTHRUSTER, "Kastore, Castle Gloaming"},
    {QBIT_XENOFEX_DARK_ACTIVE, {"Free Roland and stop Xenofex", "Colony Zod, Land of the Giants",
        "Travel through Nighon and the Tunnels to Eeofol. Find Roland in the prison wing, then use the opened route to Xenofex. Report to Kastore."},
        ITEM_NULL, "Kastore, Castle Gloaming", QBIT_XENOFEX_KILLED},
    {QBIT_ROBERT_THE_WISE_ASSASSINATION_ACTIVE, {"Recover Robert's Control Cube", "Robert the Wise's house, Celeste",
        "From the central fountain, go east and then north. Look for Robert's house on the west side and bring his cube to Tolberti."},
        ITEM_QUEST_CONTROL_CUBE, "Tolberti, The Pit"},
    {QBIT_ALTAR_PIECES_DARK_ACTIVE, {"Recover both altar pieces", "Temple of Dark, The Pit and Temple of Light, Celeste",
        "Collect one piece from each temple. Check behind the altar in the Temple of Dark. Bring both pieces to Kastore."}},
    {QBIT_SOUL_JARS_DARK_ACTIVE, {"Recover the case of soul jars", "Thunderfist Mountain, Mount Nighon",
        "From Mount Nighon, enter Thunderfist Mountain. Look for the library beyond the lava pool, then bring the case to Maximus."},
        ITEM_QUEST_CASE_OF_SOUL_JARS, "Maximus, The Pit"},
    {QBIT_CLANKERS_LAB_ACTIVE, {"Disable Clanker's defenses", "Clanker's Laboratory, Tularean Forest",
        "Find the hidden passage off the library and use the machine inside to shut down the defenses. Report to Dark Shade."},
        ITEM_NULL, "Dark Shade, The Pit", QBIT_CLANKERS_LAB_DEFENSES_DESTROYED},
    {QBIT_BREEDING_ZONE_ACTIVE, {"Pass the Breeding Zone", "Breeding Zone, The Pit",
        "Follow the western tunnels from the drop, use the hidden panels to open the route, and look for the bridge mechanism near the chasm. Report to Archibald after reaching the exit."},
        ITEM_NULL, "Archibald, Castle Gloaming", QBIT_BREEDING_ZONE_FINISHED},
    {QBIT_ARCHIBALD_VISIT_ACTIVE, {"Meet Archibald", "Castle Gloaming, The Pit",
        "Reach the Pit through the Hall of the Pit in Deyja. In Castle Gloaming, use the boat route to reach the throne room."}},
};

constexpr QuestRoute sideQuests[] = {
    {QBIT_ARENA_FIVE_WINS_ACTIVE, {"Win five Knight-level arena bouts", "Arena coach, Harmondale",
        "Take the Sunday coach from the Harmondale stables. Choose Knight difficulty for each win, then report to Leda Rowan in Bracada."}},
    {QBIT_ELVEN_TREASURY_ACTIVE, {"Raid the Elven Treasury", "Castle Navan, Tularean Forest",
        "Find the treasury inside Castle Navan, then report back to Frederick Org in Erathia."}},
    {QBIT_PAINTINGS_ACTIVE, {"Recover the three paintings", "Haunted Mansion and Castle Gryphonheart",
        "Find the angel painting in the Haunted Mansion in the Barrow Downs. Search both wings of Castle Gryphonheart for the royal portraits. Bring all three to Ferdinan Visconti in Tatalia."}},
    {QBIT_STATUETTES_ACTIVE, {"Place the three statuettes", "Evenmorn Island, The Maze and the three outdoor shrines",
        "Look in the Grand Temples of the Sun and Moon and in the Maze. Check the journal for the matching shrine before placing each statuette."}},
    {QBIT_EMERALD_ISLAND_MISSING_CONTESTANTS_ACTIVE, {"Find the missing contestants", "Dragon's Cave, Emerald Island",
        "Look near the entrance for the contestant's shield and report to the person who asked you to investigate."}},
    {QBIT_DAVRIKS_SIGNET_RING_ACTIVE, {"Recover Davrik's signet ring", "Bandit Caves, northeastern Erathia",
        "Search the side room off the first part of the caves. Return the ring to Davrik Peladium in Harmondale."},
        ITEM_QUEST_SIGNET_RING, "Davrik Peladium, Harmondale"},
    {QBIT_DARRONS_BROTHER_ACTIVE, {"Find Darron's brother", "White Cliff Caves, southeastern Harmondale",
        "Search the cave passages for evidence of what happened. Bring the journal back to Darron Temper in town."},
        ITEM_MESSAGE_REMAINS_OF_A_JOURNAL, "Darron Temper, Harmondale"},
    {QBIT_LANTERN_OF_LIGHT_ACTIVE, {"Find the Lantern of Light", "Barrow Downs, Barrow IX",
        "Start in Barrow IX and follow the linked passages through Barrow V to Barrow II. Return the lantern to Tarin Withern."},
        ITEM_QUEST_LANTERN_OF_LIGHT, "Tarin Withern, Harmondale"},
    {QBIT_HALDARS_REMAINS_ACTIVE, {"Find Haldar's remains", "The Maze, northern Mount Nighon",
        "Look in the chambers beyond the bridge in the Maze. Bring the remains back to Mazim Dusk in Mount Nighon."},
        ITEM_QUEST_HALDARS_REMAINS, "Mazim Dusk, Mount Nighon"},
    {QBIT_THRUSH_LETTER_ACTIVE, {"Deliver Norbert Thrush's letter", "Lord Markham's estate, Tatalia",
        "Take the letter out of Erathia to Tatalia and speak with Lord Markham at his estate."}},
    {QBIT_MARKHAM_VASE_ACTIVE, {"Steal Markham's vase", "Lord Markham's estate, Tatalia",
        "Search the estate for the vase and take it back to the contact in the Erathian Sewers."},
        ITEM_QUEST_VASE, "The quest giver in the Erathian Sewers"},
    {QBIT_RED_DWARF_MINES_LIFT_ACTIVE, {"Sabotage the mine lift", "Red Dwarf Mines, Bracada Desert",
        "Find the lift mechanism deeper inside the mine. Report back to the Archer promotion trainer in Avlee."}},
    {QBIT_GOLEM_ACTIVE, {"Assemble the golem", "School of Sorcery, Bracada Desert",
        "Ask Thomas Grey about the parts. Search Bracada, Deyja, the Barrow Downs, Tatalia and Avlee. Use the proper head rather than the defective one."}},
    {QBIT_STONEHENGES_ACTIVE, {"Visit the stone circles", "Tatalia, Avlee and Evenmorn Island",
        "Visit the three circles and interact with their stones. If Evenmorn transport is missing, finish the Evenmorn map quest first."}},
    {QBIT_EVENMORN_MAP_ACTIVE, {"Unlock travel to Evenmorn", "Tidewater Caverns, Tatalia",
        "Find the map in the caverns and return it to the Cleric promotion trainer. Once the quest is turned in, check coastal boat schedules."}},
    {QBIT_FAERIE_PIPES_ACTIVE, {"Recover the faerie pipes", "Hall Under the Hill, Avlee",
        "Search the faerie halls, then take the pipes back to the quest giver in the Tularean Forest."}},
    {QBIT_STONE_CITY_TROGLODYTES_ACTIVE, {"Clear the troglodytes", "Stone City, Barrow Downs",
        "Search the lower tunnels under Stone City and return to the dwarves after clearing the infestation."}},
    {QBIT_LICH_JARS_ACTIVE, {"Find lich jars", "Walls of Mist, Celeste",
        "Look for the jars inside the Walls of Mist. Bring them back to the Lich promotion trainer."}},
    {QBIT_DRAGON_EGG_ACTIVE, {"Find a dragon egg", "A dragon lair",
        "Look for an egg in a dragon's lair and bring it to the promotion trainer. Check the guide's promotion section for alternate sources."}},
    {QBIT_HAUNTED_HOUSE_UNDEAD_ACTIVE, {"Clear the Haunted Mansion", "Haunted Mansion, Barrow Downs",
        "Sweep the mansion's rooms for undead before reporting back to the quest giver in Erathia."}},
    {QBIT_WROMTHRAX_ACTIVE, {"Defeat Wromthrax", "Wromthrax's cave, Tatalia",
        "Look for the dragon's cave in Tatalia and return to the Paladin promotion trainer after the fight."}},
    {QBIT_ARCOMAGE_ALL_TAVERNS_ACTIVE, {"Win the Arcomage tournament", "Taverns across the continent",
        "Find a deck first, then win at each of the thirteen taverns. Report to Gina Barnes in Erathia when all are marked as wins."}},
};

std::mutex guideMutex;
std::vector<std::string> currentGuide;
int guideVersion = 0;

bool bit(QuestBit quest) {
    return quest != QBIT_INVALID && pParty->_questBits[quest];
}

Route directions(const QuestRoute &quest) {
    if (!quest.handIn.empty() && (bit(quest.objectiveDone)
            || (quest.handInItem != ITEM_NULL && pParty->hasItem(quest.handInItem)))) {
        return {quest.route.title, quest.handIn, "The objective is ready to report. Speak to the quest giver to turn it in."};
    }
    return quest.route;
}

template<size_t N>
const QuestRoute *firstActive(const QuestRoute (&quests)[N]) {
    for (const auto &quest : quests) {
        if (bit(quest.active))
            return &quest;
    }
    return nullptr;
}

struct ContestItem {
    QuestBit given;
    ItemId item;
    std::string_view title;
    std::string_view location;
    std::string_view hint;
};

constexpr ContestItem contestItems[] = {
    {QBIT_EMERALD_ISLAND_RED_POTION_GIVEN, ITEM_POTION_CURE_WOUNDS, "Red potion", "Emerald Island village",
        "Bring a Cure Wounds potion to Thomas the Judge. A red reagent and an empty potion bottle make one."},
    {QBIT_EMERALD_ISLAND_SEASHELL_GIVEN, ITEM_QUEST_SEASHELL, "Seashell", "Emerald Island shore",
        "Look for Sally near the water or search the chest near the dragonflies."},
    {QBIT_EMERALD_ISLAND_LONGBOW_GIVEN, ITEM_LONGBOW, "Longbow", "Temple of the Moon or Dragon's Cave",
        "Sal Sharktooth carries one in the temple. There is another on the floor inside the dragon cave."},
    {QBIT_EMERALD_ISLAND_FLOOR_TILE_GIVEN, ITEM_QUEST_FLOOR_TILE_W_MOON_INSIGNIA, "Floor tile", "Temple of the Moon",
        "Search beyond the hidden door for the tile marked with a moon."},
    {QBIT_EMERALD_ISLAND_LUTE_GIVEN, ITEM_QUEST_LUTE, "Lute", "Docks near the Two Palms Tavern",
        "Look for the wandering bard near the docks. She can sell you a lute."},
    {QBIT_EMERALD_ISLAND_HAT_GIVEN, ITEM_QUEST_WEALTHY_HAT, "Wealthy Hat", "Temple of the Moon",
        "Search the chest in the northwest part of the temple."},
};

Route nextRoute(MapId map) {
    bool light = bit(QBIT_LIGHT_PATH);
    bool dark = bit(QBIT_DARK_PATH);
    if (!bit(QBIT_ESCAPED_EMERALD_ISLE) && !bit(QBIT_BUTLER_MET) && !light && !dark
            && (map == MAP_EMERALD_ISLAND || map == MAP_TEMPLE_OF_THE_MOON || !bit(QBIT_EMERALD_ISLAND_SHIP_OFFERED))) {
        for (const ContestItem &item : contestItems) {
            if (!bit(item.given) && pParty->hasItem(item.item))
                return {"Turn in a contest item", "Thomas the Judge, Emerald Island village",
                    "A contest item is already in your inventory. Hand it in before fetching the remaining items."};
        }
        for (const ContestItem &item : contestItems) {
            if (!bit(item.given))
                return {item.title, item.location, item.hint};
        }
        return {"Claim the contest prize", "Lord Markham, Emerald Island",
            "Speak to Markham to claim Harmondale, then take the ship from the docks."};
    }

    if (light || dark) {
        const QuestRoute *active = light ? firstActive(lightQuests) : firstActive(darkQuests);
        if (active)
            return directions(*active);
        if (bit(QBIT_OSCILLATION_OVERTHRUSTER_TAKEN)) {
            if (pParty->hasItem(ITEM_QUEST_OSCILLATION_OVERTHRUSTER))
                return {"Turn in the Overthruster", light ? "Resurectra, Castle Lambent" : "Kastore, Castle Gloaming",
                    "The device is in your inventory. Bring it back to your advisor to finish the story."};
            if (const QuestRoute *side = firstActive(sideQuests))
                return directions(*side);
            return {"The Lincoln objective is complete", {},
                "Check Active quests for unfinished requests, or use Walkthroughs to look up promotions and optional dungeons."};
        }
        if (bit(QBIT_XENOFEX_QUEST_FINISHED))
            return {"Ask about the Lincoln", light ? "Resurectra, Castle Lambent" : "Kastore, Castle Gloaming",
                "Speak to the advisor again after reporting on Xenofex. Collect the wetsuits before leaving for Avlee."};
        if (bit(QBIT_TOLBERTI_ASSASSINATED) || bit(QBIT_ROBERT_THE_WISE_ASSASSINATED))
            return {"Report on the assassination", light ? "Robert the Wise, Celeste" : "Tolberti, The Pit",
                "Report back to your advisor and ask about the party's next assignment."};
        if (bit(QBIT_WALLS_OF_MIST_PASSED) || bit(QBIT_BREEDING_ZONE_FINISHED))
            return {"Check in with the court", light ? "Castle Lambent, Celeste" : "Castle Gloaming, The Pit",
                "Report your trial result and speak to the advisors about the next missions."};
        return directions(light ? lightQuests[std::size(lightQuests) - 1] : darkQuests[std::size(darkQuests) - 1]);
    }

    if (const QuestRoute *active = firstActive(sharedQuests))
        return directions(*active);
    if (bit(QBIT_HARMONDALE_REBUILT))
        return {"Return to your throne room", "Castle Harmondale",
            "Check for envoys and news about the Arbiter. If affairs have not advanced, follow your side quests and check back later."};
    if (bit(QBIT_CASTLE_HARMONDALE_GOBLINS_KILLED))
        return {"Report that the castle is clear", "Butler at the Harmondale inn",
            "Talk to the Butler about your next step. For repairs, seek the dwarven king in Stone City."};
    if (bit(QBIT_BUTLER_MET))
        return sharedQuests[0].route;
    return {"Meet the Butler", "Harmondale inn",
        "Find the Butler at the inn. He can point you to the occupied castle and explain what needs clearing."};
}

std::string journalText(std::string_view text) {
    std::string plain;
    for (size_t i = 0; i < text.size(); ++i) {
        char c = text[i];
        if (c == '\f' || c == '\r' || c == '\t') {
            int digits = c == '\f' ? 5 : 3;
            while (digits-- && i + 1 < text.size() && std::isdigit(static_cast<unsigned char>(text[i + 1])))
                ++i;
            if (c != '\f')
                plain += ' ';
        } else {
            plain += c;
        }
    }
    return plain;
}

void updateGuide(std::vector<std::string> next) {
    std::lock_guard lock(guideMutex);
    if (currentGuide != next) {
        currentGuide = std::move(next);
        guideVersion = guideVersion == INT32_MAX ? 1 : guideVersion + 1;
    }
}
} // namespace

void clearHandheldGuide() {
    updateGuide({});
}

void publishHandheldGuide(MapId map) {
    using Clock = std::chrono::steady_clock;
    static Clock::time_point nextUpdate;
    auto now = Clock::now();
    if (now < nextUpdate)
        return;
    nextUpdate = now + std::chrono::milliseconds(400);

    std::vector<std::string> next;
    auto add = [&](std::string_view section, const Route &route) {
        next.emplace_back(section);
        next.emplace_back(route.title);
        next.emplace_back(route.destination);
        next.emplace_back(route.directions);
    };

    next.push_back(pMapTable->pInfos[map].name);
    std::string path = bit(QBIT_LIGHT_PATH) ? "Path of Light" : bit(QBIT_DARK_PATH) ? "Path of Dark" : "Before the path choice";
    bool afterLincoln = bit(QBIT_OSCILLATION_OVERTHRUSTER_TAKEN)
        && !bit(QBIT_OSCILLATION_OVERTHRUSTER_LIGHT_ACTIVE) && !bit(QBIT_OSCILLATION_OVERTHRUSTER_DARK_ACTIVE)
        && !pParty->hasItem(ITEM_QUEST_OSCILLATION_OVERTHRUSTER);
    if (afterLincoln)
        path += "  ·  Main story complete";
    next.push_back(std::move(path));
    add(afterLincoln ? "Suggested side quest" : "Story", nextRoute(map));

    IndexedBitset<QBIT_FIRST, QBIT_LAST> guided;
    auto addActive = [&](std::string_view section, const auto &quests) {
        for (const auto &quest : quests) {
            guided.set(quest.active);
            if (bit(quest.active))
                add(section, directions(quest));
        }
    };
    addActive("Story", sharedQuests);
    addActive("Story", lightQuests);
    addActive("Story", darkQuests);
    addActive("Side quest", sideQuests);
    if (map == MAP_EMERALD_ISLAND || map == MAP_TEMPLE_OF_THE_MOON) {
        for (size_t i = 0; i < std::size(contestItems); ++i) {
            const ContestItem &item = contestItems[i];
            guided.set(static_cast<QuestBit>(std::to_underlying(QBIT_EMERALD_ISLAND_RED_POTION_ACTIVE) + i));
            if (!bit(item.given)) {
                if (pParty->hasItem(item.item))
                    add("Contest", {item.title, "Thomas the Judge, Emerald Island village", "You already have this item. Hand it in to the judge."});
                else
                    add("Contest", {item.title, item.location, item.hint});
            }
        }
    }
    for (QuestBit quest : pQuestTable.indices()) {
        if (!guided[quest] && bit(quest) && !pQuestTable[quest].empty())
            add("Journal", {"Active quest", {}, journalText(pQuestTable[quest])});
    }
    updateGuide(std::move(next));
}

extern "C" JNIEXPORT jobjectArray JNICALL Java_org_openenroth_game_OpenEnroth_readHandheldGuide(
        JNIEnv *env, jclass, jint previous) {
    std::lock_guard lock(guideMutex);
    if (previous == guideVersion)
        return nullptr;
    jclass stringClass = env->FindClass("java/lang/String");
    jobjectArray result = env->NewObjectArray(currentGuide.size() + 1, stringClass, nullptr);
    if (!result)
        return nullptr;
    auto write = [&](int index, std::string_view text) {
        std::u16string utf16 = txt::utf8ToUtf16(text);
        jstring value = env->NewString(reinterpret_cast<const jchar *>(utf16.data()), utf16.size());
        if (value) {
            env->SetObjectArrayElement(result, index, value);
            env->DeleteLocalRef(value);
        }
    };
    write(0, std::to_string(guideVersion));
    for (size_t i = 0; i < currentGuide.size(); ++i)
        write(i + 1, currentGuide[i]);
    return result;
}
#endif
