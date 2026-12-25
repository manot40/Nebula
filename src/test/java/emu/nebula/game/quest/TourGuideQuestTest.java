package emu.nebula.game.quest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Comparator;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import emu.nebula.PacketTestHarness;
import emu.nebula.data.GameData;
import emu.nebula.data.resources.TourGuideQuestDef;
import emu.nebula.data.resources.TourGuideQuestGroupDef;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.Public.UI32;
import emu.nebula.proto.QuestTourGuideRewardReceive.TourGuideQuestRewardResp;
import emu.nebula.proto.QuestTowerGuideGroupRewardReceive.TourGuideQuestGroupRewardResp;

public class TourGuideQuestTest {

    @BeforeAll
    static void setup() {
        PacketTestHarness.ensureStarted();
    }

    @Test
    void tourGuide_singleBatchGroupBlockedThenClaimedAndRelog() {
        var client = PacketTestHarness.createClient();
        var player = client.getPlayer();

        var firstGroup = GameData.getTourGuideQuestGroupDataTable().values().stream()
                .filter(g -> g.getOrder() == 1)
                .findFirst()
                .orElseThrow();
        var groupQuests = GameData.getTourGuideQuestDataTable().values().stream()
                .filter(q -> q.getOrder() == firstGroup.getId())
                .sorted(Comparator.comparingInt(TourGuideQuestDef::getId))
                .toList();
        assertTrue(groupQuests.size() >= 2);

        // Group reward blocked before all quests in group 1 are claimed
        assertEquals(NetMsgId.quest_tour_guide_group_reward_receive_failed_ack,
                client.send(NetMsgId.quest_tour_guide_group_reward_receive_req).getMsgId());

        // Single claim on first quest
        var singleResp = client.send(NetMsgId.quest_tour_guide_reward_receive_req,
                UI32.newInstance().setValue(groupQuests.get(0).getId()));
        assertEquals(NetMsgId.quest_tour_guide_reward_receive_succeed_ack, singleResp.getMsgId());
        assertTrue(singleResp.parse(TourGuideQuestRewardResp.newInstance()).getRewards().length() > 0);

        // Duplicate claim fails
        assertEquals(NetMsgId.quest_tour_guide_reward_receive_failed_ack,
                client.send(NetMsgId.quest_tour_guide_reward_receive_req,
                        UI32.newInstance().setValue(groupQuests.get(0).getId())).getMsgId());

        // Still blocked before remaining quests claimed
        assertEquals(NetMsgId.quest_tour_guide_group_reward_receive_failed_ack,
                client.send(NetMsgId.quest_tour_guide_group_reward_receive_req).getMsgId());

        // Batch claim (Value = 0) claims remaining quests in group 1
        var batchResp = client.send(NetMsgId.quest_tour_guide_reward_receive_req,
                UI32.newInstance().setValue(0));
        assertEquals(NetMsgId.quest_tour_guide_reward_receive_succeed_ack, batchResp.getMsgId());
        assertTrue(batchResp.parse(TourGuideQuestRewardResp.newInstance()).getRewards().length() > 0);

        // Now group reward succeeds and advances TourGuideQuestGroup to 1
        var groupResp = client.send(NetMsgId.quest_tour_guide_group_reward_receive_req);
        assertEquals(NetMsgId.quest_tour_guide_group_reward_receive_succeed_ack, groupResp.getMsgId());
        assertTrue(groupResp.parse(TourGuideQuestGroupRewardResp.newInstance()).getRewards().length() > 0);
        assertEquals(1, player.getQuestManager().getTourGuideQuestGroup());

        // Persists across relog
        player = client.relog();
        assertEquals(1, player.getQuestManager().getTourGuideQuestGroup());
        assertEquals(1, player.toProto().getTourGuideQuestGroup());
        assertTrue(player.getQuestManager().getQuest(QuestType.TourGuide, groupQuests.get(0).getId()).isClaimed());
        assertTrue(player.getQuestManager().getQuest(QuestType.TourGuide, groupQuests.get(1).getId()).isClaimed());
    }
}
