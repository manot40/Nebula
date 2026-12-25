package emu.nebula.game.character;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import emu.nebula.PacketTestHarness;
import emu.nebula.data.GameData;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.CharAffinityQusetRewardReceive.CharAffinityQuestRewardReceiveReq;
import emu.nebula.proto.CharAffinityQusetRewardReceive.CharAffinityQuestRewardReceiveResp;
import emu.nebula.proto.CharDatingBranchASelect.CharDatingBranchASelectReq;
import emu.nebula.proto.CharDatingBranchBSelect.CharDatingBranchBSelectReq;
import emu.nebula.proto.CharDatingBranchBSelect.CharDatingBranchBSelectResp;
import emu.nebula.proto.CharDatingEventRewardReceive.CharDatingEventRewardReceiveReq;
import emu.nebula.proto.CharDatingLandmarkSelect.CharDatingLandmarkSelectReq;
import emu.nebula.proto.PhoneContactsInfo.PhoneContactsInfoResp;
import emu.nebula.proto.PhoneContactsInfo.PhoneSetDatingTopReq;
import emu.nebula.proto.PhoneContactsInfo.PhoneSetDatingTopResp;
import emu.nebula.proto.Public.Char;
import emu.nebula.proto.Public.Quest;
import emu.nebula.proto.Public.UI32;
import emu.nebula.proto.TalentGroupUnlock.TalentGroupUnlockResp;

public class CharacterParityTest {

    private static final int CHAR_ID = 103;
    private static final int TALENT_GROUP_ID = 10301;
    private static final int LIMITED_LANDMARK_ID = 8;
    private static final int LIMITED_EVENT_ID = 103301;
    private static final int LIMITED_BRANCH_TAG = 1;

    @BeforeAll
    static void setup() {
        PacketTestHarness.ensureStarted();
    }

    private GameCharacter ensureCharacter(PacketTestHarness.TestClient client, int charId) {
        var player = client.getPlayer();
        var character = player.getCharacters().getCharacterById(charId);
        if (character == null) {
            player.getCharacters().addCharacter(charId);
            character = player.getCharacters().getCharacterById(charId);
        }
        assertNotNull(character, "Expected character " + charId);
        return character;
    }

    private Char findCharProto(emu.nebula.game.player.Player player, int charId) {
        for (var c : player.toProto().getChars()) {
            if (c.getTid() == charId) {
                return c;
            }
        }
        return null;
    }

    @Test
    void talentGroupUnlock_usesCharGradeFragmentsQty() throws Exception {
        var client = PacketTestHarness.createClient();
        var character = ensureCharacter(client, CHAR_ID);

        int fragId = character.getData().getFragmentsId();
        var gradeDef = GameData.getCharGradeDataTable().get(character.getData().getGrade());
        int costPerNode = gradeDef.getFragmentsQty();
        int initialCount = client.getPlayer().getInventory().getItemCount(fragId);
        int give = costPerNode * 2;
        client.getPlayer().getInventory().addItem(fragId, give);

        var resp = client.send(
                NetMsgId.talent_group_unlock_req,
                UI32.newInstance().setValue(TALENT_GROUP_ID));
        assertEquals(NetMsgId.talent_group_unlock_succeed_ack, resp.getMsgId());

        var ack = TalentGroupUnlockResp.parseFrom(resp.getPayload());
        assertEquals(2, ack.getNodes().length());

        var relogged = client.relog();
        assertEquals(initialCount, relogged.getInventory().getItemCount(fragId));
        var reloggedChar = relogged.getCharacters().getCharacterById(CHAR_ID);
        assertEquals(2, java.util.Arrays.stream(reloggedChar.getTalents().getData()).mapToInt(Long::bitCount).sum());
    }

    @Test
    void phoneSetDatingTop_persistsAndAppearsInContactsInfo() throws Exception {
        var client = PacketTestHarness.createClient();
        ensureCharacter(client, CHAR_ID);

        var setResp = client.send(
                NetMsgId.phone_set_dating_top_req,
                PhoneSetDatingTopReq.newInstance().setCharId(CHAR_ID).setIsTop(true));
        assertEquals(NetMsgId.phone_set_dating_top_succeed_ack, setResp.getMsgId());
        var setAck = PhoneSetDatingTopResp.parseFrom(setResp.getPayload());
        assertTrue(containsInt(setAck.getTopDatingCharIds(), CHAR_ID));

        client.relog();

        var infoResp = client.send(NetMsgId.phone_contacts_info_req, UI32.newInstance());
        assertEquals(NetMsgId.phone_contacts_info_succeed_ack, infoResp.getMsgId());
        var infoAck = PhoneContactsInfoResp.parseFrom(infoResp.getPayload());
        assertTrue(containsInt(infoAck.getTopDatingCharIds(), CHAR_ID));

        var unsetResp = client.send(
                NetMsgId.phone_set_dating_top_req,
                PhoneSetDatingTopReq.newInstance().setCharId(CHAR_ID).setIsTop(false));
        assertEquals(NetMsgId.phone_set_dating_top_succeed_ack, unsetResp.getMsgId());
        var unsetAck = PhoneSetDatingTopResp.parseFrom(unsetResp.getPayload());
        assertFalse(containsInt(unsetAck.getTopDatingCharIds(), CHAR_ID));

        client.relog();
        var infoResp2 = client.send(NetMsgId.phone_contacts_info_req, UI32.newInstance());
        var infoAck2 = PhoneContactsInfoResp.parseFrom(infoResp2.getPayload());
        assertFalse(containsInt(infoAck2.getTopDatingCharIds(), CHAR_ID));
    }

    @Test
    void datingEventReward_unlocksOnBranchBAndClaimsOnce() throws Exception {
        var client = PacketTestHarness.createClient();
        ensureCharacter(client, CHAR_ID);

        var eventDef = GameData.getDatingCharacterEventDataTable().get(LIMITED_EVENT_ID);
        assertNotNull(eventDef);
        int rewardItemId = eventDef.getReward()[0];
        int rewardQty = eventDef.getReward()[1];
        int beforeQty = client.getPlayer().getInventory().getResources().get(rewardItemId);

        var landResp = client.send(
                NetMsgId.char_dating_landmark_select_req,
                CharDatingLandmarkSelectReq.newInstance().setCharId(CHAR_ID).setLandmarkId(LIMITED_LANDMARK_ID));
        assertEquals(NetMsgId.char_dating_landmark_select_succeed_ack, landResp.getMsgId());

        var branchAResp = client.send(
                NetMsgId.char_dating_branch_a_select_req,
                CharDatingBranchASelectReq.newInstance().setOptionId(1));
        assertEquals(NetMsgId.char_dating_branch_a_select_succeed_ack, branchAResp.getMsgId());

        var branchBResp = client.send(
                NetMsgId.char_dating_branch_b_select_req,
                CharDatingBranchBSelectReq.newInstance().setOptionId(LIMITED_BRANCH_TAG));
        assertEquals(NetMsgId.char_dating_branch_b_select_succeed_ack, branchBResp.getMsgId());
        var branchBAck = CharDatingBranchBSelectResp.parseFrom(branchBResp.getPayload());
        assertEquals(LIMITED_EVENT_ID, branchBAck.getCharacterEventId());

        var relogged1 = client.relog();
        var charProto1 = findCharProto(relogged1, CHAR_ID);
        assertNotNull(charProto1);
        assertTrue(containsInt(charProto1.getDatingEventIds(), LIMITED_EVENT_ID));
        assertFalse(containsInt(charProto1.getDatingEventRewardIds(), LIMITED_EVENT_ID));

        var claimResp = client.send(
                NetMsgId.char_dating_event_reward_receive_req,
                CharDatingEventRewardReceiveReq.newInstance().setCharId(CHAR_ID).setEventId(LIMITED_EVENT_ID));
        assertEquals(NetMsgId.char_dating_event_reward_receive_succeed_ack, claimResp.getMsgId());

        var dupResp = client.send(
                NetMsgId.char_dating_event_reward_receive_req,
                CharDatingEventRewardReceiveReq.newInstance().setCharId(CHAR_ID).setEventId(LIMITED_EVENT_ID));
        assertEquals(NetMsgId.char_dating_event_reward_receive_failed_ack, dupResp.getMsgId());

        var relogged2 = client.relog();
        assertEquals(beforeQty + rewardQty, relogged2.getInventory().getResources().get(rewardItemId));
        var charProto2 = findCharProto(relogged2, CHAR_ID);
        assertNotNull(charProto2);
        assertTrue(containsInt(charProto2.getDatingEventRewardIds(), LIMITED_EVENT_ID));
    }

    @Test
    void affinityQuestReward_progressesClaimsAllAndPersists() throws Exception {
        var client = PacketTestHarness.createClient();
        var character = ensureCharacter(client, CHAR_ID);
        int beforeExp = character.getAffinityExp();
        int beforeLevel = character.getAffinityLevel();

        // Advance to Tier 2 (completes AffinityQuest 10303: cond 13, [103,2], 50 exp)
        character.setAdvance(2);
        // Upgrade 3 skills (completes AffinityQuest 10304: cond 9, [103,3], 100 exp)
        character.getSkills()[0] = 4;
        // Increment dating count once (completes AffinityQuest 10302: cond 73, [1,103], 150 exp)
        character.incrementDatingCount();
        character.save();

        var relogged1 = client.relog();
        var charProto1 = findCharProto(relogged1, CHAR_ID);
        assertNotNull(charProto1);
        assertEquals(1, findQuest(charProto1, 10302).getStatus());
        assertEquals(1, findQuest(charProto1, 10303).getStatus());
        assertEquals(1, findQuest(charProto1, 10304).getStatus());
        assertEquals(0, findQuest(charProto1, 10301).getStatus());

        var claimResp = client.send(
                NetMsgId.char_affinity_quest_reward_receive_req,
                CharAffinityQuestRewardReceiveReq.newInstance().setCharId(CHAR_ID).setQuestId(0));
        assertEquals(NetMsgId.char_affinity_quest_reward_receive_succeed_ack, claimResp.getMsgId());
        var claimAck = CharAffinityQuestRewardReceiveResp.parseFrom(claimResp.getPayload());
        assertTrue(claimAck.getInfo().getAffinityLevel() > beforeLevel
                || claimAck.getInfo().getAffinityExp() > beforeExp);

        var dupResp = client.send(
                NetMsgId.char_affinity_quest_reward_receive_req,
                CharAffinityQuestRewardReceiveReq.newInstance().setCharId(CHAR_ID).setQuestId(0));
        assertEquals(NetMsgId.char_affinity_quest_reward_receive_failed_ack, dupResp.getMsgId());

        var relogged2 = client.relog();
        var charProto2 = findCharProto(relogged2, CHAR_ID);
        assertNotNull(charProto2);
        assertEquals(2, findQuest(charProto2, 10302).getStatus());
        assertEquals(2, findQuest(charProto2, 10303).getStatus());
        assertEquals(2, findQuest(charProto2, 10304).getStatus());
    }

    private static boolean containsInt(us.hebi.quickbuf.RepeatedInt list, int value) {
        for (int i = 0; i < list.length(); i++) {
            if (list.get(i) == value) {
                return true;
            }
        }
        return false;
    }

    private static Quest findQuest(Char charProto, int questId) {
        for (var q : charProto.getAffinityQuests().getList()) {
            if (q.getId() == questId) {
                return q;
            }
        }
        throw new AssertionError("Missing affinity quest " + questId);
    }
}
