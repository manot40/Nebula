package emu.nebula.game.soldier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import emu.nebula.PacketTestHarness;
import emu.nebula.PacketTestHarness.TestClient;
import emu.nebula.data.GameData;
import emu.nebula.data.resources.SoldierEquipmentDef;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.Public.UI32;
import emu.nebula.proto.PublicSoldier;
import emu.nebula.proto.PublicSoldier.SoldierCase;
import emu.nebula.proto.PublicSoldier.SoldierInfo;
import emu.nebula.proto.PublicSoldier.SoldierSeasonInfo;
import emu.nebula.proto.PublicSoldier.SoldierSettleDataResp;
import emu.nebula.proto.SoldierApply.SoldierApplyReq;
import emu.nebula.proto.SoldierApply.SoldierApplyResp;
import emu.nebula.proto.SoldierInteract.SoldierInteractReq;
import emu.nebula.proto.SoldierInteract.SoldierInteractResp;
import emu.nebula.util.Bitset;

public class SoldierGameTest {

    private static final int SEASON_ID = 1;
    private static final int CHALLENGE_ID = 10101;

    @BeforeAll
    static void setup() {
        PacketTestHarness.ensureStarted();
    }

    private static void unlockTechNode(TestClient client, int nodeTableId) {
        var def = GameData.getSoldierTechNodeDataTable().get(nodeTableId);
        var manager = client.getPlayer().getSoldierManager();
        var state = manager.getSeasons().computeIfAbsent(SEASON_ID, id -> {
            var s = new SoldierManager.SeasonState();
            s.setSeasonId(id);
            s.setUnlockedTechNodes(new Bitset());
            s.setEndingHandbook(new Bitset());
            s.setEquipHandbook(new Bitset());
            s.setItemHandbook(new Bitset());
            s.setCurGradeChallengeId(CHALLENGE_ID);
            return s;
        });
        if (state.getUnlockedTechNodes() == null) {
            state.setUnlockedTechNodes(new Bitset());
        }
        state.getUnlockedTechNodes().setBit(def.getNodeId());
        manager.save();
    }

    private static SoldierApplyResp applyRun(TestClient client) {
        var resp = client.send(NetMsgId.soldier_apply_req,
                SoldierApplyReq.newInstance().setSeasonId(SEASON_ID).setGradeChallengeId(CHALLENGE_ID));
        assertEquals(NetMsgId.soldier_apply_succeed_ack, resp.getMsgId());
        return resp.parse(SoldierApplyResp.newInstance());
    }

    private static SoldierInteractResp interact(TestClient client, SoldierInteractReq req) {
        var resp = client.send(NetMsgId.soldier_interact_req, req);
        assertEquals(NetMsgId.soldier_interact_succeed_ack, resp.getMsgId());
        return resp.parse(SoldierInteractResp.newInstance());
    }

    private static int findCaseId(Iterable<SoldierCase> cases, java.util.function.Predicate<SoldierCase> match) {
        for (var c : cases) {
            if (match.test(c)) {
                return c.getId();
            }
        }
        throw new AssertionError("Expected SoldierCase not found");
    }

    private static SoldierSeasonInfo getSeasonInfo(TestClient client) {
        var resp = client.send(NetMsgId.soldier_season_info_req, UI32.newInstance().setValue(SEASON_ID));
        assertEquals(NetMsgId.soldier_season_info_succeed_ack, resp.getMsgId());
        return resp.parse(SoldierSeasonInfo.newInstance());
    }

    @Test
    void seasonInfoIncludesTechTreeAndHandbooksAndPersistsOnRelog() {
        var client = PacketTestHarness.createClient();
        var player = client.getPlayer();
        var techDef = GameData.getSoldierTechNodeDataTable().get(10001);
        player.getInventory().addItem(techDef.getItemId1(), techDef.getItemQty1());

        var unlockResp = client.send(NetMsgId.soldier_technology_node_unlock_req,
                UI32.newInstance().setValue(10001));
        assertEquals(NetMsgId.soldier_technology_node_unlock_succeed_ack, unlockResp.getMsgId());

        var info = getSeasonInfo(client);
        assertTrue(info.hasTechTree());
        assertTrue((info.getTechTree().get(7) & 1) == 1);
        assertTrue(info.hasEndingPlanHandbook());
        assertTrue(info.hasEquipmentHandbook());
        assertTrue(info.hasSpecialItemHandbook());

        client.relog();
        var afterRelog = getSeasonInfo(client);
        assertTrue((afterRelog.getTechTree().get(7) & 1) == 1);
    }

    @Test
    void techNode10006HealsOnVictoryAndNonLethalDefeatAndRespectsLastStand() {
        var client = PacketTestHarness.createClient();
        unlockTechNode(client, 10006);
        unlockTechNode(client, 10023);

        var apply = applyRun(client);
        var run = client.getPlayer().getSoldierManager().getActiveRun();
        int bossCaseId = findCaseId(apply.getInfo().getCases(), SoldierCase::hasSelectBossAbilityCase);
        interact(client, SoldierInteractReq.newInstance()
                .setId(bossCaseId)
                .setSelectBossAbilityReq(PublicSoldier.InteractSelectBossAbilityReq.newInstance().setAbilityId(101)));

        // Force battle phase on node 1 with known HP
        var node = run.currentNode();
        run.setPhase(SoldierGame.PHASE_BATTLE);
        run.setHp(50);
        int expectedDefeatHp = Math.min(SoldierGame.MAX_HP, Math.max(0, 50 - node.getLoseHp()) + 2);
        interact(client, SoldierInteractReq.newInstance()
                .setId(run.getMainCaseId())
                .setBattleReq(PublicSoldier.InteractSoldierBattleReq.newInstance().setDefeat(true)));
        assertEquals(expectedDefeatHp, run.getHp());

        // Lethal defeat triggers Last Stand (1) then Timely Respite (+2 -> 3)
        run.setPhase(SoldierGame.PHASE_BATTLE);
        run.setHp(1);
        run.setUsedLastStand(false);
        interact(client, SoldierInteractReq.newInstance()
                .setId(run.getMainCaseId())
                .setBattleReq(PublicSoldier.InteractSoldierBattleReq.newInstance().setDefeat(true)));
        assertEquals(3, run.getHp());
        assertTrue(run.isUsedLastStand());

        // Victory also adds +2
        run.setPhase(SoldierGame.PHASE_BATTLE);
        run.setHp(50);
        int expectedWinHp = Math.min(SoldierGame.MAX_HP, 50 + node.getAddHp() + 2);
        interact(client, SoldierInteractReq.newInstance()
                .setId(run.getMainCaseId())
                .setBattleReq(PublicSoldier.InteractSoldierBattleReq.newInstance()
                        .setVictory(PublicSoldier.InteractSoldierBattleReq.VictoryData.newInstance().setTime(10))));
        assertEquals(expectedWinHp, run.getHp());
    }

    @Test
    void equipmentLifecycleInstallMoveForgeUninstallAndSellCleanup() {
        var client = PacketTestHarness.createClient();
        unlockTechNode(client, 10024);

        var apply = applyRun(client);
        var info = apply.getInfo();
        assertTrue(info.getBag().getDeploy().getEquips().length() >= 1);
        boolean unlockEffectFound = false;
        for (var ef : info.getEffects()) {
            if (ef.hasUnlockEquipmentSystem() && ef.getUnlockEquipmentSystem().getUnlockEquipmentSystem()) {
                unlockEffectFound = true;
            }
        }
        assertTrue(unlockEffectFound);

        var run = client.getPlayer().getSoldierManager().getActiveRun();
        var startEquip = run.getEquipList().getFirst();
        var chess1 = run.getChessList().get(0);
        var chess2 = run.getChessList().get(1);

        // Install onto chess1 slot 1
        var installRsp = interact(client, SoldierInteractReq.newInstance()
                .setId(run.getEquipSyncCaseId())
                .setEquipSyncReq(PublicSoldier.InteractEquipSyncReq.newInstance()
                        .setDeployVersion(run.getDeployVersion())
                        .setEquipInstall(PublicSoldier.InstallEquipAction.newInstance()
                                .setEquipUID(startEquip.getUid())
                                .setChessUID(chess1.getUid())
                                .setSlot(1))));
        assertTrue(installRsp.getEquipSyncResp().hasSucceed());
        assertEquals(chess1.getUid(), startEquip.getChessUid());
        assertEquals(1, startEquip.getSlot());

        // Move to chess2 slot 2
        var moveRsp = interact(client, SoldierInteractReq.newInstance()
                .setId(run.getEquipSyncCaseId())
                .setEquipSyncReq(PublicSoldier.InteractEquipSyncReq.newInstance()
                        .setDeployVersion(run.getDeployVersion())
                        .setEquipMove(PublicSoldier.MoveEquipAction.newInstance()
                                .setEquipUID(startEquip.getUid())
                                .setChessUID(chess2.getUid())
                                .setSlot(2))));
        assertTrue(moveRsp.getEquipSyncResp().hasSucceed());
        assertEquals(chess2.getUid(), startEquip.getChessUid());
        assertEquals(2, startEquip.getSlot());

        // Forge to matching target
        int forgedTargetTid = GameData.getSoldierEquipmentDataTable().values().stream()
                .filter(e -> e.getBaseEquipId() == startEquip.getTid())
                .mapToInt(SoldierEquipmentDef::getId)
                .findFirst()
                .orElseThrow();
        var forgeRsp = interact(client, SoldierInteractReq.newInstance()
                .setId(run.getEquipSyncCaseId())
                .setEquipSyncReq(PublicSoldier.InteractEquipSyncReq.newInstance()
                        .setDeployVersion(run.getDeployVersion())
                        .setEquipForge(PublicSoldier.ForgeEquipAction.newInstance()
                                .setEquipUID(startEquip.getUid())
                                .setTargetTid(forgedTargetTid))));
        assertTrue(forgeRsp.getEquipSyncResp().hasSucceed());
        var forged = run.getEquipList().getFirst();
        assertEquals(forgedTargetTid, forged.getTid());
        assertEquals(chess2.getUid(), forged.getChessUid());
        assertEquals(2, forged.getSlot());

        // Uninstall back to backpack
        var uninstallRsp = interact(client, SoldierInteractReq.newInstance()
                .setId(run.getEquipSyncCaseId())
                .setEquipSyncReq(PublicSoldier.InteractEquipSyncReq.newInstance()
                        .setDeployVersion(run.getDeployVersion())
                        .setEquipUninstall(PublicSoldier.UninstallEquipAction.newInstance()
                                .setEquipUID(forged.getUid()))));
        assertTrue(uninstallRsp.getEquipSyncResp().hasSucceed());
        assertEquals(0, forged.getChessUid());
        assertEquals(0, forged.getSlot());

        // Re-install and sell chess2 -> equip returns to backpack
        interact(client, SoldierInteractReq.newInstance()
                .setId(run.getEquipSyncCaseId())
                .setEquipSyncReq(PublicSoldier.InteractEquipSyncReq.newInstance()
                        .setDeployVersion(run.getDeployVersion())
                        .setEquipInstall(PublicSoldier.InstallEquipAction.newInstance()
                                .setEquipUID(forged.getUid())
                                .setChessUID(chess2.getUid())
                                .setSlot(1))));
        run.setPhase(SoldierGame.PHASE_FIGHT);
        if (run.getShopCaseId() <= 0) {
            run.setShopCaseId(999);
        }
        interact(client, SoldierInteractReq.newInstance()
                .setId(run.getShopCaseId())
                .setShopReq(PublicSoldier.InteractShopReq.newInstance()
                        .setSell(PublicSoldier.SoldierChess.newInstance().setUID(chess2.getUid()))));
        assertEquals(0, forged.getChessUid());
        assertEquals(0, forged.getSlot());
    }

    @Test
    void specialItemChestUseCachesOptionsAndSelectGrantsEquipment() {
        var client = PacketTestHarness.createClient();
        unlockTechNode(client, 10024);
        applyRun(client);

        var run = client.getPlayer().getSoldierManager().getActiveRun();
        run.getItems().put("2606102", 1);
        run.getUnlockedItemTids().add(2606102);
        client.getPlayer().getSoldierManager().save();

        var use1 = interact(client, SoldierInteractReq.newInstance()
                .setId(run.getEquipSyncCaseId())
                .setEquipSyncReq(PublicSoldier.InteractEquipSyncReq.newInstance()
                        .setDeployVersion(run.getDeployVersion())
                        .setItemUse(PublicSoldier.UseItemAction.newInstance().setTid(2606102))));
        List<Integer> opts1 = new ArrayList<>();
        for (int i = 0; i < use1.getEquipSyncResp().getItemSelect().getList().length(); i++) {
            opts1.add(use1.getEquipSyncResp().getItemSelect().getList().get(i));
        }
        assertEquals(4, opts1.size());
        assertEquals(1, run.getItemCount(2606102));

        // Relog preserves cached options in soldier_info
        client.relog();
        var infoResp = client.send(NetMsgId.soldier_info_req);
        assertEquals(NetMsgId.soldier_info_succeed_ack, infoResp.getMsgId());
        var info = infoResp.parse(SoldierInfo.newInstance());
        int equipCaseId = findCaseId(info.getCases(), SoldierCase::hasEquipSyncCase);
        SoldierCase equipCase = null;
        for (var c : info.getCases()) {
            if (c.getId() == equipCaseId) {
                equipCase = c;
            }
        }
        assertEquals(1, equipCase.getEquipSyncCase().getItemSelects().length());

        // Second ItemUse returns the exact same cached options
        run = client.getPlayer().getSoldierManager().getActiveRun();
        var use2 = interact(client, SoldierInteractReq.newInstance()
                .setId(equipCaseId)
                .setEquipSyncReq(PublicSoldier.InteractEquipSyncReq.newInstance()
                        .setDeployVersion(run.getDeployVersion())
                        .setItemUse(PublicSoldier.UseItemAction.newInstance().setTid(2606102))));
        List<Integer> opts2 = new ArrayList<>();
        for (int i = 0; i < use2.getEquipSyncResp().getItemSelect().getList().length(); i++) {
            opts2.add(use2.getEquipSyncResp().getItemSelect().getList().get(i));
        }
        assertEquals(opts1, opts2);

        // Select option 0 -> consumes chest and grants equip
        int chosenTid = opts1.getFirst();
        int prevEquipCount = run.getEquipList().size();
        var selectRsp = interact(client, SoldierInteractReq.newInstance()
                .setId(run.getEquipSyncCaseId())
                .setEquipSyncReq(PublicSoldier.InteractEquipSyncReq.newInstance()
                        .setDeployVersion(run.getDeployVersion())
                        .setItemSelect(PublicSoldier.SelectItemAction.newInstance()
                                .setTid(2606102)
                                .setSelectTid(chosenTid))));
        assertTrue(selectRsp.getEquipSyncResp().hasSucceed());
        assertEquals(0, run.getItemCount(2606102));
        assertEquals(prevEquipCount + 1, run.getEquipList().size());
        assertTrue(run.hasEquipTid(chosenTid));
        assertFalse(run.getItemUseOptions().containsKey("2606102"));
    }

    @Test
    void endingResolutionPriorityAndHandbookUnlock() {
        var client = PacketTestHarness.createClient();
        var manager = client.getPlayer().getSoldierManager();

        // 1. Defeat -> 10102
        applyRun(client);
        var giveUpResp = client.send(NetMsgId.soldier_give_up_req);
        assertEquals(NetMsgId.soldier_give_up_succeed_ack, giveUpResp.getMsgId());
        var defeatSettle = giveUpResp.parse(SoldierSettleDataResp.newInstance());
        assertEquals(10102, defeatSettle.getEndingId());
        assertTrue(manager.hasUnlockedEnding(SEASON_ID, 10102));

        // 2. Victory -> 10101
        applyRun(client);
        var winSettle = manager.settleRun(manager.getActiveRun(), true);
        assertEquals(10101, winSettle.getEndingId());
        assertTrue(manager.hasUnlockedEnding(SEASON_ID, 10101));

        // 3. Victory with 2606201 after 10101 unlocked -> 10104 + item handbook unlock
        applyRun(client);
        var run = manager.getActiveRun();
        run.getItems().put("2606201", 1);
        run.getUnlockedItemTids().add(2606201);
        var relicSettle = manager.settleRun(run, true);
        assertEquals(10104, relicSettle.getEndingId());
        assertTrue(manager.hasUnlockedEnding(SEASON_ID, 10104));
        assertEquals(1, relicSettle.getSpecialItemHandbookIds().length());
        assertEquals(2606201, relicSettle.getSpecialItemHandbookIds().get(0));
    }

    @Test
    void techNode10027GrantsPerNodeTempFreeRefresh() {
        var client = PacketTestHarness.createClient();
        unlockTechNode(client, 10027);

        applyRun(client);
        var run = client.getPlayer().getSoldierManager().getActiveRun();
        assertEquals(1, run.getTempFreeRefreshes());

        run.setPhase(SoldierGame.PHASE_FIGHT);
        run.setShopCaseId(998);
        int coinBefore = run.getCoin();
        var rsp = interact(client, SoldierInteractReq.newInstance()
                .setId(run.getShopCaseId())
                .setShopReq(PublicSoldier.InteractShopReq.newInstance().setRefresh(true)));
        assertEquals(coinBefore, run.getCoin());
        assertEquals(0, run.getTempFreeRefreshes());
        assertEquals(0, rsp.getShopResp().getShopData().getTempFree());
        assertNotEquals(0, rsp.getId());
    }
}
