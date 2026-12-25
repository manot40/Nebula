package emu.nebula.game.quest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Comparator;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import emu.nebula.PacketTestHarness;
import emu.nebula.data.GameData;
import emu.nebula.data.resources.AssistQuestDef;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.Public.ChangeInfo;
import emu.nebula.proto.Public.UI32;
import emu.nebula.proto.QuestAssistGroupRewardReceive.AssistGroupRewardResp;
import emu.nebula.proto.QuestAssistRewardReceive.AssistQuestReceiveReq;

public class AssistQuestTest {

    @BeforeAll
    static void setup() {
        PacketTestHarness.ensureStarted();
    }

    @Test
    void assistQuest_singleBatchPreGroupBlockedAndRelog() {
        var client = PacketTestHarness.createClient();
        var player = client.getPlayer();

        var group1 = GameData.getAssistQuestGroupDataTable().get(1001);
        var group2 = GameData.getAssistQuestGroupDataTable().get(1002);
        var group1Quests = GameData.getAssistQuestDataTable().values().stream()
                .filter(q -> q.getQuestGroup() == group1.getId())
                .sorted(Comparator.comparingInt(AssistQuestDef::getId))
                .toList();
        assertTrue(group1Quests.size() >= 2);

        // Group 1 blocked before quests claimed; group 2 blocked because PreGroup 1001 not claimed
        assertEquals(NetMsgId.quest_assist_group_reward_receive_failed_ack,
                client.send(NetMsgId.quest_assist_group_reward_receive_req,
                        UI32.newInstance().setValue(group1.getId())).getMsgId());
        assertEquals(NetMsgId.quest_assist_group_reward_receive_failed_ack,
                client.send(NetMsgId.quest_assist_group_reward_receive_req,
                        UI32.newInstance().setValue(group2.getId())).getMsgId());

        // Single claim on first quest
        var singleResp = client.send(NetMsgId.quest_assist_reward_receive_req,
                AssistQuestReceiveReq.newInstance().setGroup(0).setQuest(group1Quests.get(0).getId()));
        assertEquals(NetMsgId.quest_assist_reward_receive_succeed_ack, singleResp.getMsgId());
        singleResp.parse(ChangeInfo.newInstance());

        // Duplicate claim fails
        assertEquals(NetMsgId.quest_assist_reward_receive_failed_ack,
                client.send(NetMsgId.quest_assist_reward_receive_req,
                        AssistQuestReceiveReq.newInstance().setGroup(0).setQuest(group1Quests.get(0).getId())).getMsgId());

        // Batch claim remaining quests in group 1
        var batchResp = client.send(NetMsgId.quest_assist_reward_receive_req,
                AssistQuestReceiveReq.newInstance().setGroup(group1.getId()).setQuest(0));
        assertEquals(NetMsgId.quest_assist_reward_receive_succeed_ack, batchResp.getMsgId());
        batchResp.parse(ChangeInfo.newInstance());

        // Group 1 reward succeeds
        var groupResp = client.send(NetMsgId.quest_assist_group_reward_receive_req,
                UI32.newInstance().setValue(group1.getId()));
        assertEquals(NetMsgId.quest_assist_group_reward_receive_succeed_ack, groupResp.getMsgId());
        groupResp.parse(AssistGroupRewardResp.newInstance());

        // Duplicate group 1 reward fails
        assertEquals(NetMsgId.quest_assist_group_reward_receive_failed_ack,
                client.send(NetMsgId.quest_assist_group_reward_receive_req,
                        UI32.newInstance().setValue(group1.getId())).getMsgId());

        // Persists across relog in PlayerInfo.Assists
        player = client.relog();
        boolean foundAssist = false;
        for (var assist : player.toProto().getAssists()) {
            if (assist.getAttribute() == group1.getAttributeId()) {
                assertEquals(group1.getId(), assist.getGroup());
                foundAssist = true;
            }
        }
        assertTrue(foundAssist);
        assertTrue(player.getQuestManager().getQuest(QuestType.Assist, group1Quests.get(0).getId()).isClaimed());
        assertTrue(player.getQuestManager().getQuest(QuestType.Assist, group1Quests.get(1).getId()).isClaimed());
    }
}
