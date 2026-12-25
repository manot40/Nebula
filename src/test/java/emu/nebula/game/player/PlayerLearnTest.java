package emu.nebula.game.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import emu.nebula.GameConstants;
import emu.nebula.PacketTestHarness;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.Public.NewbieInfo;

public class PlayerLearnTest {

    @BeforeAll
    static void setup() {
        PacketTestHarness.ensureStarted();
    }

    @Test
    void playerLearn_persistsNewbieInfoAcrossRelog() {
        var client = PacketTestHarness.createClient();

        var learnResp = client.send(
                NetMsgId.player_learn_req,
                NewbieInfo.newInstance().setGroupId(101).setStepId(5));
        assertEquals(NetMsgId.player_learn_succeed_ack, learnResp.getMsgId());

        var player = client.relog();
        var newbies = player.toProto().getAcc().getNewbies();

        boolean found = false;
        boolean hasUnrequestedGuideGroup = false;
        for (var entry : newbies) {
            if (entry.getGroupId() == 101 && entry.getStepId() == 5) {
                found = true;
            }
            if (entry.getGroupId() != 101
                    && entry.getGroupId() != GameConstants.INTRO_GUIDE_ID
                    && entry.getStepId() == -1) {
                hasUnrequestedGuideGroup = true;
            }
        }

        assertTrue(found, "Expected persisted NewbieInfo (101, 5) after relog");
        assertFalse(hasUnrequestedGuideGroup, "Did not expect unrequested GuideGroups to be force-completed with -1");
    }
}
