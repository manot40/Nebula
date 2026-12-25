# Implementation Gaps

What Nebula is known to be missing, grouped by system, so contributors can pick up work.

**Snapshot:** commit `c4d703d`, 2026-12-25, `GameConstants.VERSION` `2.3.0`. Findings come from static analysis of the code, `NetMsgId` and local `resources/bin/`. Nothing here was tested against a client.

> [!IMPORTANT]
> This lists *known* gaps. A system that isn't listed is not proven correct: resource tables can't show server-only behaviour such as hidden weights, validation or required notifications. An opcode may also be unused by the current client, so confirm that the client sends it before building a large feature. The [`nebula-client-extraction`](../.agents/skills/nebula-client-extraction/SKILL.md) skill shows how.

**Statuses**

| Status | Meaning |
| :--- | :--- |
| **Missing** | No `@HandlerId`. The client gets the automatic `*_failed_ack` from `AgentZoneHandler.registerDummyHandlers()`. |
| **Partial** | Some code exists, but the noted part is stubbed, ignored or hardcoded. |

Request names below omit the `_req` suffix.

---

## 1. Start here

These affect everyday features and are small compared with a new game mode.

| Gap | Evidence | What's needed |
| :--- | :--- | :--- |
| **Energy purchase price and count** | `Inventory.buyEnergy()` charges a flat 30 per purchase, but `EnergyBuy.json` lists 30 for entries 1–3 and 90 for entries 4–6. `HandlerEnergyBuyReq` always reports a count of 0. | Load `EnergyBuy`, then store a daily purchase count and reset it. Confirmed in the 2.3.0 client Lua: `Id` is the nth purchase of the day (limit 6), one request can buy several, and `Count` means purchases used today, both in the response and in the login energy data. |
| **Energy purchase without enough currency** | `buyEnergy()` returns an empty change instead of `null`, so the handler sends a success ack. | Return a failure. |
| **Tutorial step isn't saved** | `Player.setNewbieInfo()` is empty. | Persist group and step IDs, and return them at login. |
| **Guide missions are empty** | `guide_mission_info` returns an empty message, and `guide_mission_quest_reward_receive` (8422) is missing. `GuideMissionQuest` has 112 rows. | Load the tables, track progress, add claiming. In the 2.3.0 client, the claim request sends a real `QuestId`; `Group = true` means claim every completed quest in that quest's group. `QuestType` also lacks `GuideMission` (16). |

---

## 2. Missing requests by system

### Core progression and quests

| System | Missing requests | Related tables |
| :--- | :--- | :--- |
| Tour guide quests | `quest_tour_guide_reward_receive` (4201), `quest_tour_guide_group_reward_receive` (4216) | `TourGuideQuest`, `TourGuideQuestGroup` |
| Assist quests | `quest_assist_reward_receive` (4225), `quest_assist_group_reward_receive` (4228) | `AssistQuest`, `AssistQuestGroup` |
| Guide missions | `guide_mission_quest_reward_receive` (8422) | `GuideMissionQuest`, `GuideMissionQuestGroup`, `GuideMissionChapter` |
| Dictionary | `dictionary_reward_receive` (4207) | `DictionaryEntry` (already loaded) |
| World class | `player_world_class_advance` (1051) | `WorldClass`, `DemonAdvance` |
| Energy | `energy_extract` (8004) | — |
| Fragments | `fragments_convert` (1110) | — |

### Characters

| System | Missing requests | Related tables |
| :--- | :--- | :--- |
| Talents | `talent_unlock` (9301), `talent_reset` (9304), `talent_node_reset` (9307), `talent_background_set` (9310) | `Talent`, `TalentGroup` (already loaded) |
| Advance rewards | `char_advance_reward_receive` (2313) | `CharacterAdvance` |
| Affinity quests | `char_affinity_quest_reward_receive` (2322) | `AffinityQuest` |
| Recruitment | `char_recruitment` (2325) | `Character` |
| Dating | `char_dating_event_reward_receive` (2407), `phone_set_dating_top` (9213) | `DatingLandmarkEvent`, `DatingCharacterEvent` |

### Dorm

| System | Missing requests | Related tables |
| :--- | :--- | :--- |
| Furniture | `dorm_get_furniture_num` (9574), `dorm_furniture_build_dec` (9577) | — |
| Rooms and skins | `dorm_role_skin_wear` (9580), `dorm_set_default_room` (9583) | `DormRoleSkin` (loaded, never read) |

### Combat modes

| System | Missing requests | Related tables |
| :--- | :--- | :--- |
| Traveler Duel (**whole mode**) | `traveler_duel_level_apply` (7201), `traveler_duel_level_settle` (7204), `traveler_duel_info` (7207), `traveler_duel_quest_reward_receive` (7210), `traveler_duel_rank` (7213), `traveler_duel_rank_upload` (7216) | `TravelerDuelBoss`, `TravelerDuelBossLevel`, `TravelerDuelChallengeDifficulty`, `TravelerDuelFloor` |
| Vampire Survivor | `vampire_survivor_quest_reward_receive` (8216), `vampire_survivor_extra_reward_select` (8222), `vampire_survivor_restart` (8225), `vampire_survivor_info` (8313) | `VampireSurvivorQuest`, `VampireRankSeason` |
| Infinity Tower | `infinity_tower_daily_reward_receive` (4510), `infinity_tower_plot_reward_receive` (4513) | `InfinityTowerBountyLevel`; `InfinityTowerPlot` is empty |
| Trace Hunt | `trace_hunt_npc_settle` (5222), `trace_hunt_sweep` (5225) | `TraceHuntNpcBoss` |
| Weekly boss | `week_boss_sweep` (7416) | `WeekBossFloor` |
| Star Tower book | `tower_book_fate_card_reward_receive` (6104) | `StarTowerBookFateCardQuest` (already loaded) |

### Shop, account and social

| System | Missing requests | Related tables |
| :--- | :--- | :--- |
| Mall | `mall_activity_order` (5134), `mall_custom_package_list` (5137), `mall_custom_package_order` (5140) | `MallActivity`; both `MallCustomPackage*` tables are empty |
| Friends | `friend_name_search` (1207) | — |
| Account | `player_destroy` (1018), `player_survey` (1042), `player_exit` (1045), `player_last_read_update` (8325), `redeem_code` (9901) | — |

---

## 3. Activities

Adding an activity takes three steps: a `GameActivity` type, a case in `ActivityManager.createActivity()`, and an ID in `ActivityModule`. Enabled activities are currently hardcoded in `ActivityModule`.

### Types with data but no server implementation

`createActivity()` returns `null` for these. The enum value is in brackets.

| Type | Activity IDs | Missing requests |
| :--- | :--- | :--- |
| `PeriodicQuest` (1) | `101002`, `2110101`, `1110501`, `1110601`, `1110701`, `1110801`, `1110901` | `activity_periodic_reward_receive` (9104), `activity_periodic_final_reward_receive` (9107) |
| `Mining` (3) | `400000`, `400002`, `400003`, `400007`, `400011`, `400014`, `400019` | `activity_mining_apply` (11001), `activity_mining_dig` (11004), `activity_mining_move_to_next_layer` (11007), `activity_mining_story_reward_receive` (11010), `activity_mining_quest_reward_receive` (11013) |
| `Cookie` (4) | `400001`, `400004`, `400006`, `400010`, `400016` | `activity_cookie_settle` (11201), `activity_cookie_quest_reward_receive` (11204) |
| `Avg` (10) | `1010002` | `activity_avg_reward_receive` (9701) |
| `Advertise` (13) | `201001`–`201023`, `520001` | None identified; may only need enabling |
| `BDConvert` (14) | `500001`–`500015` | `build_convert_detail_list_get` (4801), `build_convert_submit` (4804), `build_convert_group_reward_receive` (4807) |
| `Breakout` (15) | `3010101`, `3010201`, `3010301`, `3010401` | Not identified; `milkout_settle` (1401) is a possible match by name only |
| `ThrowGift` (19) | `400005`, `400009`, `400015` | `activity_throw_gift_settle` (8322) |
| `GoldenSpy` (20) | `400008`, `400012`, `400017` | `activity_gds_settle` (1501), matched by abbreviation |
| `Double` (21) | `103001`–`103009`, `103012` | `activity_double_quest_reward_receive` (8407) |
| `HistoryStory` (22) | `1110002` | None; `activity_history_story_*` handlers exist, so check what the activity entry needs |
| `IceCream` (23) | `400013`, `400020` | `activity_ice_cream_level_settle` (8411) |
| `FollowSocialMedia` (24) | `211001` | None identified |
| `MathParkour` (27) | `400018` | `activity_math_parkour_level_settle` (8430); `MathParkourControl` and its quest tables are empty |
| `MailBind` (28) | `211002` | `activity_mail_bind_reward_receive` (8610) |

### Implemented types with gaps

| Type | Gap |
| :--- | :--- |
| `Task` (11) | Works for item, level, clear-count and story missions (conditions 48, 49, 109, 110, 113, 124), which covers the enabled event; not yet tested with a client. Missions from other events that use other conditions don't progress: 39, 63, 71, 96, 98–100, 107, 108 and 111 need targets or triggers, and `QuestCondition` lacks 125–129, 135–145, 147–150, 152, 154–156, 168 and 169. |
| `TowerDefense` (5) | Quests are built from completed *stage* IDs and always marked claimed. Missing `activity_tower_defense_story_reward_receive` (9113) and `activity_tower_defense_quest_reward_receive` (9116). |
| `PenguinCard` (18) | `completedQuests` is never filled. Missing `activity_penguin_card_quest_reward_receive` (8404) and `activity_penguin_card_endless_level_save` (8416). |
| `Soldier` (25) | Legacy 1.x activity, disabled. Missing `activity_soldier_quest_reward_receive` (1601), but `SoldierQuest` is empty. For the 2.0+ mode, see the [Soldier state doc](gameplay/soldier-game-implementation-state.md). |

### Other activity requests

- **Returnee campaign (whole feature):** `activity_returnee_info` (8501), `activity_returnee_reunion_reward` (8504), `activity_returnee_quest_point_reward_receive` (8507), `activity_returnee_avg` (8510), `activity_returnee_quest_reward_receive` (8513), `activity_returnee_login_reward_receive` (8516), `activity_returnee_card_reward_receive` (8519), `activity_returnee_card_order` (8522), `activity_returnee_pack_order` (8525). Data is in the `ActivityReturnee*` tables.
- **CG and sharing:** `activity_cg_read` (9501), `activity_share_reward_receive` (9210).

---

## 4. Partial implementations

| System | Gap | Location |
| :--- | :--- | :--- |
| Dating | Branch choices are always `1, 2` and selections have no effect. Landmark and character event tables are loaded but unused. | `game/dating/DatingGame.java` |
| Trace Hunt | Other players' hunts can't be settled, recommendations are always empty, progress is fixed at 3500 per hunt, and stars are clamped but not verified. | `game/tracehunt/TraceHuntManager.java`, `HandlerTraceHuntRecommendReq.java` |
| Star Tower events | Spending sub notes always fails, so option `10302` can't complete. Option `10401` is unimplemented. | `game/tower/cases/StarTowerNpcEventCase.java` |
| Star Tower builds | Potential counts aren't limited (the code comment gives main 8, support 7, core 2). | `game/tower/StarTowerManager.java` |
| Character skills | Upgrades don't check the required character advance level. | `GameCharacter.upgradeSkill()` |
| Formations | Ownership of characters and discs isn't validated. | `game/formation/FormationManager.java` |
| Profile | Friends see showcase characters at level 1 with the default skin. Duplicate characters and honors, and prefix/suffix title types, aren't checked. | `game/player/Player.java` |
| Dorm | `dorm_learn` is acknowledged without saving anything. | `HandlerDormLearnReq.java` |
| Soldier | Strategy node `10006` heals after victories only. | `SoldierGame.applyBattleHpResult()` |

---

## 5. Missing server-side parameters

The client tables lack these values, so they live in `src/main/resources/defs/`. See [reverse-engineering.md](reverse-engineering.md#3-handling-clientserver-gaps-datacustom--defs).

- **`AchievementParam.json`:** 11 likely gaps. `377`–`381` (collect discs), `388`–`392` (recruit Trekkers) and `634` (clear all three Monoliths on Difficulty 8). The audit flags these because similar achievements have params; the "collect N of any rarity" ones may not need any.
- **`ActivityTaskParam.json`:** generated from mission text. `104030104` is the only supported mission without a target, because its text doesn't match a story title.
- **`DormQuestParam.json`:** `500027`–`500031` (crafting, daily gifts, patting and furniture collection).
- **`PlayerErrorCode`:** 30 client error codes are absent, mostly for the dorm. Add them as handlers need them.

---

## 6. Keeping this page current

Run these from the repo root. The table and parameter audits need a populated `resources/`.

```bash
# Section 2 and 3: unhandled requests
python .agents/skills/nebula-packet-re/scripts/audit_opcodes.py --missing

# Section 3: activity coverage and missing condition IDs
python .agents/skills/nebula-version-bump/scripts/version_audit.py

# Section 5: achievement, dorm and error-code gaps
python .agents/skills/nebula-custom-params/scripts/audit_custom_params.py

# Section 5: regenerate event mission targets after a client data update
python .agents/skills/nebula-custom-params/scripts/gen_activity_task_params.py

# Tables without a Def. Many are client-only (UI, audio, AI), so this is not a to-do list
python .agents/skills/nebula-data-extraction/scripts/audit_tables.py --unmapped

# Section 4: stub candidates
grep -rnE "TODO|FIXME" src/main/java
```

When you close a gap, delete its entry in the same PR. If you learned a protocol quirk or finished only part of a mode, record that in a `docs/gameplay/` state doc. After a version bump, rerun the audits and update the snapshot line.
