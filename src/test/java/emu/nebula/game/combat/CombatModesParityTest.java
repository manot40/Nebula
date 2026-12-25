package emu.nebula.game.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import emu.nebula.GameConstants;
import emu.nebula.PacketTestHarness;
import emu.nebula.game.tower.StarTowerBuild;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.Public.UseBuild;
import emu.nebula.proto.TowerBookFateCardDetail.TowerBookFateCardDetailResp;
import emu.nebula.proto.TowerBookFateCardRewardReceive.TowerBookFateCardRewardReq;
import emu.nebula.proto.TraceHuntNpcSettle.TraceHuntNpcSettleReq;
import emu.nebula.proto.TraceHuntNpcSettle.TraceHuntNpcSettleResp;
import emu.nebula.proto.TraceHuntSweep.TraceHuntSweepReq;
import emu.nebula.proto.TraceHuntSweep.TraceHuntSweepResp;
import emu.nebula.proto.VampireSurvivorApply.VampireSurvivorApplyReq;
import emu.nebula.proto.VampireSurvivorApply.VampireSurvivorApplyResp;
import emu.nebula.proto.VampireSurvivorAreaChange.VampireSurvivorAreaChangeReq;
import emu.nebula.proto.VampireSurvivorInfo.VampireSurvivorInfoResp;
import emu.nebula.proto.VampireSurvivorQuestRewardReceive.VampireSurvivorQuestRewardReceiveReq;
import emu.nebula.proto.VampireSurvivorRewardSelect.VampireSurvivorRewardSelectReq;
import emu.nebula.proto.VampireSurvivorRewardSelect.VampireSurvivorRewardSelectResp;
import emu.nebula.proto.VampireSurvivorSettle.VampireSurvivorSettleReq;
import emu.nebula.proto.WeekBossSweep.WeekBossSweepReq;
import emu.nebula.proto.WeekBossSweep.WeekBossSweepResp;

public class CombatModesParityTest {

    @BeforeAll
    static void setup() {
        PacketTestHarness.ensureStarted();
    }

    @Test
    void towerBookFateCard_detailAndClaimPersist() throws Exception {
        var client = PacketTestHarness.createClient();
        var player = client.getPlayer();

        // Fresh player has no claimed quests
        var detailResp = client.send(NetMsgId.tower_book_fate_card_detail_req);
        assertEquals(NetMsgId.tower_book_fate_card_detail_succeed_ack, detailResp.getMsgId());
        var detail = TowerBookFateCardDetailResp.parseFrom(detailResp.getPayload());
        assertEquals(0, detail.getQuests().length());

        // Claiming before owning cards fails
        var earlyClaim = client.send(
                NetMsgId.tower_book_fate_card_reward_receive_req,
                TowerBookFateCardRewardReq.newInstance().setCardBundleId(101).setQuestId(10101));
        assertEquals(NetMsgId.tower_book_fate_card_reward_receive_failed_ack, earlyClaim.getMsgId());

        // Add 15 cards from bundle 101 (satisfies quest 10101, FinishType=1: [15, 101], reward 2x5)
        var fateCards = player.getProgress().getFateCards();
        for (int id = 98001; id <= 98015; id++) {
            fateCards.add(id);
        }
        // Add specific cards for quest 10104 (FinishType=2: [98201, 98202, 98203], reward 2x10)
        fateCards.add(98201);
        fateCards.add(98202);
        fateCards.add(98203);

        int beforeGem = player.getInventory().getResourceCount(2);

        // Mismatched (CardBundleId, QuestId) fails
        var mismatch = client.send(
                NetMsgId.tower_book_fate_card_reward_receive_req,
                TowerBookFateCardRewardReq.newInstance().setCardBundleId(102).setQuestId(10101));
        assertEquals(NetMsgId.tower_book_fate_card_reward_receive_failed_ack, mismatch.getMsgId());

        // Single quest claim (10101)
        var claimOne = client.send(
                NetMsgId.tower_book_fate_card_reward_receive_req,
                TowerBookFateCardRewardReq.newInstance().setCardBundleId(101).setQuestId(10101));
        assertEquals(NetMsgId.tower_book_fate_card_reward_receive_succeed_ack, claimOne.getMsgId());
        assertEquals(beforeGem + 5, player.getInventory().getResourceCount(2));

        // Re-claim fails
        var reclaim = client.send(
                NetMsgId.tower_book_fate_card_reward_receive_req,
                TowerBookFateCardRewardReq.newInstance().setCardBundleId(101).setQuestId(10101));
        assertEquals(NetMsgId.tower_book_fate_card_reward_receive_failed_ack, reclaim.getMsgId());

        // Claim remaining in bundle 101 with QuestId = 0 (claims 10104)
        var claimBundle = client.send(
                NetMsgId.tower_book_fate_card_reward_receive_req,
                TowerBookFateCardRewardReq.newInstance().setCardBundleId(101).setQuestId(0));
        assertEquals(NetMsgId.tower_book_fate_card_reward_receive_succeed_ack, claimBundle.getMsgId());
        assertEquals(beforeGem + 15, player.getInventory().getResourceCount(2));

        // Persists across relog and appears in detail
        client.relog();
        var afterDetail = TowerBookFateCardDetailResp.parseFrom(
                client.send(NetMsgId.tower_book_fate_card_detail_req).getPayload());
        assertTrue(containsInt(afterDetail.getQuests(), 10101));
        assertTrue(containsInt(afterDetail.getQuests(), 10104));

        // Claim all with (0, 0) fails when nothing left
        var claimNone = client.send(
                NetMsgId.tower_book_fate_card_reward_receive_req,
                TowerBookFateCardRewardReq.newInstance().setCardBundleId(0).setQuestId(0));
        assertEquals(NetMsgId.tower_book_fate_card_reward_receive_failed_ack, claimNone.getMsgId());
    }

    @Test
    void weekBossSweep_validatesClearAndEntriesAndGrantsRewards() throws Exception {
        var client = PacketTestHarness.createClient();
        var player = client.getPlayer();
        int levelId = 6201101;
        var inv = player.getInventory();
        inv.addItem(GameConstants.WEEKLY_ENTRY_ITEM_ID, 3 - inv.getResourceCount(GameConstants.WEEKLY_ENTRY_ITEM_ID));

        // Reject when not yet cleared (disable unlockInstances default for this check)
        var serverOptions = emu.nebula.Nebula.getConfig().getServerOptions();
        boolean prevUnlock = serverOptions.unlockInstances;
        serverOptions.unlockInstances = false;
        try {
            var uncleared = client.send(
                    NetMsgId.week_boss_sweep_req,
                    WeekBossSweepReq.newInstance().setId(levelId).setTimes(1));
            assertEquals(NetMsgId.week_boss_sweep_failed_ack, uncleared.getMsgId());
        } finally {
            serverOptions.unlockInstances = prevUnlock;
        }

        // Mark cleared
        player.getProgress().saveInstanceLog(player.getProgress().getWeekBossLog(), "weekBossLog", levelId, 1);

        // Reject Times <= 0
        var badTimes = client.send(
                NetMsgId.week_boss_sweep_req,
                WeekBossSweepReq.newInstance().setId(levelId).setTimes(0));
        assertEquals(NetMsgId.week_boss_sweep_failed_ack, badTimes.getMsgId());

        // Reject insufficient entries
        var tooMany = client.send(
                NetMsgId.week_boss_sweep_req,
                WeekBossSweepReq.newInstance().setId(levelId).setTimes(5));
        assertEquals(NetMsgId.week_boss_sweep_failed_ack, tooMany.getMsgId());

        // Valid sweep of 2 times
        var sweepResp = client.send(
                NetMsgId.week_boss_sweep_req,
                WeekBossSweepReq.newInstance().setId(levelId).setTimes(2));
        assertEquals(NetMsgId.week_boss_sweep_succeed_ack, sweepResp.getMsgId());
        var parsed = WeekBossSweepResp.parseFrom(sweepResp.getPayload());
        assertEquals(2, parsed.getRewards().length());
        assertEquals(1, player.getInventory().getResourceCount(GameConstants.WEEKLY_ENTRY_ITEM_ID));
    }

    @Test
    void traceHuntNpcSettle_deductsPermitGrantsRewardsAndPersists() throws Exception {
        var client = PacketTestHarness.createClient();
        var player = client.getPlayer();
        var mgr = player.getTraceHuntManager();
        int npcBossId = 4007; // TraceHuntNpcBoss 601

        // Invalid boss fails
        var badBoss = client.send(
                NetMsgId.trace_hunt_npc_settle_req,
                TraceHuntNpcSettleReq.newInstance().setBossID(999999).setDifficulty(1).setScore(1000).setStar(3));
        assertEquals(NetMsgId.trace_hunt_npc_settle_failed_ack, badBoss.getMsgId());

        // No permit fails for star >= 1, but star == 0 succeeds without spending a permit
        var noPermit = client.send(
                NetMsgId.trace_hunt_npc_settle_req,
                TraceHuntNpcSettleReq.newInstance().setBossID(npcBossId).setDifficulty(1).setScore(1000).setStar(3));
        assertEquals(NetMsgId.trace_hunt_npc_settle_failed_ack, noPermit.getMsgId());

        var zeroStar = client.send(
                NetMsgId.trace_hunt_npc_settle_req,
                TraceHuntNpcSettleReq.newInstance().setBossID(npcBossId).setDifficulty(1).setScore(0).setStar(0));
        assertEquals(NetMsgId.trace_hunt_npc_settle_succeed_ack, zeroStar.getMsgId());
        assertEquals(0, mgr.getHuntPermits());

        mgr.addHuntPermits(2, 0, null, true);
        int beforeTokens = player.getInventory().getResourceCount(GameConstants.TRACE_HUNT_TOKEN_ID);

        var ok = client.send(
                NetMsgId.trace_hunt_npc_settle_req,
                TraceHuntNpcSettleReq.newInstance().setBossID(npcBossId).setDifficulty(1).setScore(1000).setStar(3));
        assertEquals(NetMsgId.trace_hunt_npc_settle_succeed_ack, ok.getMsgId());
        var rsp = TraceHuntNpcSettleResp.parseFrom(ok.getPayload());
        assertTrue(rsp.getLevel() >= 1);
        assertEquals(1, mgr.getHuntPermits());
        assertTrue(player.getInventory().getResourceCount(GameConstants.TRACE_HUNT_TOKEN_ID) > beforeTokens);
        assertEquals(1, mgr.getBosses().get(npcBossId).getAssists());

        var relogged = client.relog();
        assertEquals(1, relogged.getTraceHuntManager().getHuntPermits());
        assertEquals(1, relogged.getTraceHuntManager().getBosses().get(npcBossId).getAssists());
    }

    @Test
    void traceHuntSweep_rejectsSelfAndGrantsAssistRewards() throws Exception {
        var client = PacketTestHarness.createClient();
        var player = client.getPlayer();
        var mgr = player.getTraceHuntManager();
        mgr.addHuntPermits(2, 0, null, true);

        // Reject own UID, unknown bossId, and insufficient permits
        var selfResp = client.send(
                NetMsgId.trace_hunt_sweep_req,
                TraceHuntSweepReq.newInstance()
                        .setOwnerUID(player.getUid())
                        .setBossID(1001)
                        .setDifficulty(1));
        assertEquals(NetMsgId.trace_hunt_sweep_failed_ack, selfResp.getMsgId());

        var badBossResp = client.send(
                NetMsgId.trace_hunt_sweep_req,
                TraceHuntSweepReq.newInstance()
                        .setOwnerUID(0)
                        .setBossID(999999)
                        .setDifficulty(1));
        assertEquals(NetMsgId.trace_hunt_sweep_failed_ack, badBossResp.getMsgId());
        assertEquals(null, mgr.getBosses().get(999999));

        int beforeTokens = player.getInventory().getResourceCount(GameConstants.TRACE_HUNT_TOKEN_ID);
        var ok = client.send(
                NetMsgId.trace_hunt_sweep_req,
                TraceHuntSweepReq.newInstance()
                        .setOwnerUID(0)
                        .setBossID(1001)
                        .setDifficulty(1));
        assertEquals(NetMsgId.trace_hunt_sweep_succeed_ack, ok.getMsgId());
        var rsp = TraceHuntSweepResp.parseFrom(ok.getPayload());
        assertTrue(rsp.getLevel() >= 1);
        assertEquals(1, mgr.getHuntPermits());
        assertTrue(player.getInventory().getResourceCount(GameConstants.TRACE_HUNT_TOKEN_ID) > beforeTokens);
        assertEquals(1, mgr.getBosses().get(1001).getAssists());

        var relogged = client.relog();
        assertEquals(1, relogged.getTraceHuntManager().getHuntPermits());
        assertEquals(1, relogged.getTraceHuntManager().getBosses().get(1001).getAssists());

        // Consume last permit then confirm insufficient permit fails
        assertEquals(NetMsgId.trace_hunt_sweep_succeed_ack,
                client.send(NetMsgId.trace_hunt_sweep_req,
                        TraceHuntSweepReq.newInstance().setOwnerUID(0).setBossID(1001).setDifficulty(1)).getMsgId());
        assertEquals(NetMsgId.trace_hunt_sweep_failed_ack,
                client.send(NetMsgId.trace_hunt_sweep_req,
                        TraceHuntSweepReq.newInstance().setOwnerUID(0).setBossID(1001).setDifficulty(1)).getMsgId());
    }

    @Test
    void vampireSurvivor_infoExtraRewardRestartAndQuestClaim() throws Exception {
        var client = PacketTestHarness.createClient();
        var player = client.getPlayer();
        player.setLevel(20);

        // Info, restart, extra select, area change, and settle all fail without active game
        assertEquals(NetMsgId.vampire_survivor_info_failed_ack,
                client.send(NetMsgId.vampire_survivor_info_req).getMsgId());
        assertEquals(NetMsgId.vampire_survivor_restart_failed_ack,
                client.send(NetMsgId.vampire_survivor_restart_req).getMsgId());
        assertEquals(NetMsgId.vampire_survivor_extra_reward_select_failed_ack,
                client.send(NetMsgId.vampire_survivor_extra_reward_select_req,
                        VampireSurvivorRewardSelectReq.newInstance().setIndex(0)).getMsgId());
        assertEquals(NetMsgId.vampire_survivor_area_change_failed_ack,
                client.send(NetMsgId.vampire_survivor_area_change_req,
                        VampireSurvivorAreaChangeReq.newInstance().setTime(10)).getMsgId());
        assertEquals(NetMsgId.vampire_survivor_settle_failed_ack,
                client.send(NetMsgId.vampire_survivor_settle_req,
                        VampireSurvivorSettleReq.newInstance().setDefeat(true)).getMsgId());

        // Create build & apply level 101 (Mode=1, Type=1)
        var build = new StarTowerBuild(player);
        player.getStarTowerManager().addBuild(build);
        long buildId = build.getUid();

        var applyResp = client.send(
                NetMsgId.vampire_survivor_apply_req,
                VampireSurvivorApplyReq.newInstance()
                        .setId(101)
                        .addBuilds(UseBuild.newInstance().setBuildId(buildId).setTypeValue(1)));
        assertEquals(NetMsgId.vampire_survivor_apply_succeed_ack, applyResp.getMsgId());
        var apply = VampireSurvivorApplyResp.parseFrom(applyResp.getPayload());
        assertTrue(apply.getSelect().getCards().length() > 0);

        // Info returns active run details
        var infoResp = client.send(NetMsgId.vampire_survivor_info_req);
        assertEquals(NetMsgId.vampire_survivor_info_succeed_ack, infoResp.getMsgId());
        var info = VampireSurvivorInfoResp.parseFrom(infoResp.getPayload());
        assertEquals(101, info.getId());
        assertEquals(1, info.getScenes().length());
        assertEquals(buildId, info.getScenes().get(0).getBuild().getBuildId());

        // Extra reward reroll & select
        var rerollResp = client.send(
                NetMsgId.vampire_survivor_extra_reward_select_req,
                VampireSurvivorRewardSelectReq.newInstance().setReRoll(true));
        assertEquals(NetMsgId.vampire_survivor_extra_reward_select_succeed_ack, rerollResp.getMsgId());
        var rerolled = VampireSurvivorRewardSelectResp.parseFrom(rerollResp.getPayload());
        assertEquals(2, rerolled.getPkg().getCards().length());
        assertTrue(rerolled.getPkg().getCards().get(0).getId() != rerolled.getPkg().getCards().get(1).getId());

        // Out-of-bounds index fails
        assertEquals(NetMsgId.vampire_survivor_extra_reward_select_failed_ack,
                client.send(NetMsgId.vampire_survivor_extra_reward_select_req,
                        VampireSurvivorRewardSelectReq.newInstance().setIndex(9).setReRoll(false)).getMsgId());

        var selectResp = client.send(
                NetMsgId.vampire_survivor_extra_reward_select_req,
                VampireSurvivorRewardSelectReq.newInstance().setIndex(0).setReRoll(false));
        assertEquals(NetMsgId.vampire_survivor_extra_reward_select_succeed_ack, selectResp.getMsgId());
        var selected = VampireSurvivorRewardSelectResp.parseFrom(selectResp.getPayload());
        int chosenCard = selected.getResp().getFateCardId();
        assertTrue(chosenCard > 0);
        assertTrue(player.getVampireSurvivorManager().getGame().getCards().contains(chosenCard));

        // Double-select after extraRewards cleared fails
        assertEquals(NetMsgId.vampire_survivor_extra_reward_select_failed_ack,
                client.send(NetMsgId.vampire_survivor_extra_reward_select_req,
                        VampireSurvivorRewardSelectReq.newInstance().setIndex(0).setReRoll(false)).getMsgId());

        // Area change time & killCount surface in info
        var areaReq = VampireSurvivorAreaChangeReq.newInstance().setTime(42);
        areaReq.addAllKillCount(new int[]{10, 0, 0, 0, 0, 0, 0, 0, 0, 0});
        assertEquals(NetMsgId.vampire_survivor_area_change_succeed_ack,
                client.send(NetMsgId.vampire_survivor_area_change_req, areaReq).getMsgId());
        var infoWithArea = VampireSurvivorInfoResp.parseFrom(
                client.send(NetMsgId.vampire_survivor_info_req).getPayload());
        assertEquals(42, infoWithArea.getScenes().get(0).getTime());
        assertEquals(10, infoWithArea.getScenes().get(0).getKillCount().get(0));

        // Restart keeps run active and clears cards
        var restartResp = client.send(NetMsgId.vampire_survivor_restart_req);
        assertEquals(NetMsgId.vampire_survivor_restart_succeed_ack, restartResp.getMsgId());
        assertEquals(0, player.getVampireSurvivorManager().getGame().getCards().size());
        assertEquals(NetMsgId.vampire_survivor_info_succeed_ack,
                client.send(NetMsgId.vampire_survivor_info_req).getMsgId());

        // Settle level 101 with win and score >= 2500 (kills: 500 normal * 3 + 1000 boss = 2500)
        var settleReq = VampireSurvivorSettleReq.newInstance()
                .setDefeat(false)
                .setTime(60);
        settleReq.addAllKillCount(new int[]{500, 0, 0, 1, 0, 0, 0, 0, 0, 0});
        var settleResp = client.send(NetMsgId.vampire_survivor_settle_req, settleReq);
        assertEquals(NetMsgId.vampire_survivor_settle_succeed_ack, settleResp.getMsgId());

        // Claim normal quests 10101 (pass 101 -> 31x200) and 10102 (score 2500 on 101 -> 31x400)
        int beforeToken = player.getInventory().getResourceCount(31);
        var claimReq = VampireSurvivorQuestRewardReceiveReq.newInstance()
                .setQuestType(1)
                .addQuestIds(10101)
                .addQuestIds(10102);
        var claimResp = client.send(NetMsgId.vampire_survivor_quest_reward_receive_req, claimReq);
        assertEquals(NetMsgId.vampire_survivor_quest_reward_receive_succeed_ack, claimResp.getMsgId());
        assertEquals(beforeToken + 600, player.getInventory().getResourceCount(31));

        // Re-claim fails and persists across relog
        client.relog();
        var reclaimResp = client.send(NetMsgId.vampire_survivor_quest_reward_receive_req, claimReq);
        assertEquals(NetMsgId.vampire_survivor_quest_reward_receive_failed_ack, reclaimResp.getMsgId());
        assertFalse(client.getPlayer().getQuestManager().getQuest(8, 10101).canClaim());
    }

    @Test
    void vampireSurvivorQuests_cond77DefeatCond76NoRegressCond75Accumulate() throws Exception {
        var client = PacketTestHarness.createClient();
        var qm = client.getPlayer().getQuestManager();

        // Defeat does not complete cond 77 (quest 10101, level 101)
        qm.updateVampireQuests(101, false, 1200, false);
        assertEquals(0, qm.getQuest(8, 10101).getCurProgress());
        assertEquals(1200, qm.getQuest(8, 10102).getCurProgress());

        // Lower score does not regress cond 76 (quest 10102)
        qm.updateVampireQuests(101, false, 500, false);
        assertEquals(1200, qm.getQuest(8, 10102).getCurProgress());

        // Season runs accumulate cond 75 (quest 101, Type 3 -> internal QuestType 9)
        qm.updateVampireQuests(301, true, 1500, true);
        qm.updateVampireQuests(301, true, 2000, true);
        assertEquals(3500, qm.getQuest(9, 101).getCurProgress());
    }

    private static boolean containsInt(us.hebi.quickbuf.RepeatedInt list, int target) {
        for (int i = 0; i < list.length(); i++) {
            if (list.get(i) == target) {
                return true;
            }
        }
        return false;
    }
}
