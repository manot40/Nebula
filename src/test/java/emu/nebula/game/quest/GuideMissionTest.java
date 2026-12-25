package emu.nebula.game.quest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import emu.nebula.PacketTestHarness;
import emu.nebula.data.GameData;
import emu.nebula.data.resources.GuideMissionQuestDef;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.GuideMissionInfoOuterClass.GuideMissionInfo;
import emu.nebula.proto.GuideMissionQuestRewardReceive.GuideMissionQuestRewardReceiveReq;
import emu.nebula.proto.Public.ChangeInfo;
import emu.nebula.proto.Public.Quest;

public class GuideMissionTest {

    @BeforeAll
    static void setup() {
        PacketTestHarness.ensureStarted();
    }

    @Test
    void guideMission_infoProgressSingleClaimGroupClaimAndRelog() {
        var client = PacketTestHarness.createClient();
        var player = client.getPlayer();
        var questManager = player.getQuestManager();

        var infoResp = client.send(NetMsgId.guide_mission_info_req);
        assertEquals(NetMsgId.guide_mission_info_succeed_ack, infoResp.getMsgId());

        var info = infoResp.parse(GuideMissionInfo.newInstance());
        int totalQuests = 0;
        for (var chapter : info.getChapters()) {
            totalQuests += chapter.getQuests().getList().length();
        }
        assertTrue(totalQuests > 0, "Expected non-empty guide mission quests");

        // Find a group with at least 3 quests so we can test 1 single claim + 2 group claim
        var defsByGroup = new HashMap<Integer, List<GuideMissionQuestDef>>();
        for (var def : GameData.getGuideMissionQuestDataTable()) {
            defsByGroup.computeIfAbsent(def.getGroupId(), k -> new ArrayList<>()).add(def);
        }

        var targetGroupEntry = defsByGroup.entrySet().stream()
                .filter(e -> e.getValue().size() >= 3)
                .min(Comparator.comparingInt(Map.Entry::getKey))
                .orElseThrow();

        var groupDefs = new ArrayList<>(targetGroupEntry.getValue());
        groupDefs.sort(Comparator.comparingInt(GuideMissionQuestDef::getId));

        var singleDef = groupDefs.get(0);
        var groupDefA = groupDefs.get(1);
        var groupDefB = groupDefs.get(2);

        GameQuest singleQuest = questManager.getQuest(QuestType.GuideMission, singleDef.getId());
        GameQuest groupQuestA = questManager.getQuest(QuestType.GuideMission, groupDefA.getId());
        GameQuest groupQuestB = questManager.getQuest(QuestType.GuideMission, groupDefB.getId());

        singleQuest.setProgress(singleQuest.getMaxProgress());
        questManager.saveQuest(singleQuest);

        // Single claim succeeds and returns a valid ChangeInfo proto
        var singleClaimResp = client.send(
                NetMsgId.guide_mission_quest_reward_receive_req,
                GuideMissionQuestRewardReceiveReq.newInstance()
                        .setQuestId(singleDef.getId())
                        .setGroup(false));
        assertEquals(NetMsgId.guide_mission_quest_reward_receive_succeed_ack, singleClaimResp.getMsgId());
        var change = singleClaimResp.parse(ChangeInfo.newInstance());
        assertNotEquals(null, change);
        assertTrue(singleQuest.isClaimed());

        // Double claim fails
        var duplicateClaimResp = client.send(
                NetMsgId.guide_mission_quest_reward_receive_req,
                GuideMissionQuestRewardReceiveReq.newInstance()
                        .setQuestId(singleDef.getId())
                        .setGroup(false));
        assertEquals(NetMsgId.guide_mission_quest_reward_receive_failed_ack, duplicateClaimResp.getMsgId());

        // Complete 2 more quests in the same group and claim them together via group=true
        groupQuestA.setProgress(groupQuestA.getMaxProgress());
        groupQuestB.setProgress(groupQuestB.getMaxProgress());
        questManager.saveQuest(groupQuestA);
        questManager.saveQuest(groupQuestB);

        var groupClaimResp = client.send(
                NetMsgId.guide_mission_quest_reward_receive_req,
                GuideMissionQuestRewardReceiveReq.newInstance()
                        .setQuestId(groupDefA.getId())
                        .setGroup(true));
        assertEquals(NetMsgId.guide_mission_quest_reward_receive_succeed_ack, groupClaimResp.getMsgId());
        groupClaimResp.parse(ChangeInfo.newInstance());

        assertTrue(groupQuestA.isClaimed());
        assertTrue(groupQuestB.isClaimed());

        // Verify persistence across relog via guide_mission_info_req
        client.relog();
        var reloadedInfoResp = client.send(NetMsgId.guide_mission_info_req);
        assertEquals(NetMsgId.guide_mission_info_succeed_ack, reloadedInfoResp.getMsgId());
        var reloadedInfo = reloadedInfoResp.parse(GuideMissionInfo.newInstance());

        var claimedIds = new HashSet<Integer>();
        for (var chapter : reloadedInfo.getChapters()) {
            for (Quest q : chapter.getQuests().getList()) {
                if (q.getStatus() == 2) {
                    claimedIds.add(q.getId());
                }
            }
        }

        assertTrue(claimedIds.contains(singleDef.getId()), "Expected single-claimed quest to stay claimed after relog");
        assertTrue(claimedIds.contains(groupDefA.getId()), "Expected group-claimed quest A to stay claimed after relog");
        assertTrue(claimedIds.contains(groupDefB.getId()), "Expected group-claimed quest B to stay claimed after relog");
    }
}
