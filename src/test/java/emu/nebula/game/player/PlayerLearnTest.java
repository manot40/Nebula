package emu.nebula.game.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import emu.nebula.GameConstants;
import emu.nebula.Nebula;
import emu.nebula.PacketTestHarness;
import emu.nebula.data.GameData;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.Public.NewbieInfo;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;

public class PlayerLearnTest {

    @BeforeAll
    static void setup() {
        PacketTestHarness.ensureStarted();
    }

    @Test
    void playerLearn_persistsNewbieInfoAcrossRelog() {
        var client = PacketTestHarness.createClient();
        var initialPlayer = client.getPlayer();

        var serverOptions = Nebula.getConfig().getServerOptions();
        boolean prevSkipIntro = serverOptions.skipIntro;
        try {
            serverOptions.skipIntro = false;
            Nebula.getGameDatabase().update(
                    initialPlayer,
                    initialPlayer.getUid(),
                    "newbieInfo",
                    java.util.Map.of(String.valueOf(GameConstants.INTRO_GUIDE_ID), -1));
            client.relog();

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
        } finally {
            serverOptions.skipIntro = prevSkipIntro;
        }
    }

    @Test
    void establishedAccounts_seedAllGuideGroupsOnLoad() {
        var legacyClient = PacketTestHarness.createClient();
        var migratedClient = PacketTestHarness.createClient();

        var serverOptions = Nebula.getConfig().getServerOptions();
        boolean prevSkipIntro = serverOptions.skipIntro;
        try {
            serverOptions.skipIntro = false;

            // Case 1: legacy account with no newbieInfo field in DB
            var legacyPlayer = legacyClient.getPlayer();
            Nebula.getGameDatabase().updateUnset(legacyPlayer, legacyPlayer.getUid(), "newbieInfo");

            var reloadedLegacy = legacyClient.relog();
            assertAllGuideGroupsCompleted(reloadedLegacy, "legacy account without newbieInfo");

            // Case 2: established account migrated without INTRO_GUIDE_ID (e.g. from 7f04422..60a433d)
            var migratedPlayer = migratedClient.getPlayer();
            migratedPlayer.setLevel(5);
            Nebula.getGameDatabase().update(migratedPlayer, migratedPlayer.getUid(), "newbieInfo", java.util.Map.of("2", 3));

            var reloadedMigrated = migratedClient.relog();
            assertAllGuideGroupsCompleted(reloadedMigrated, "migrated established account without INTRO_GUIDE_ID");
        } finally {
            serverOptions.skipIntro = prevSkipIntro;
        }
    }

    @Test
    void skipIntroEnabled_completesAllGuideGroups() {
        var client = PacketTestHarness.createClient();
        assertAllGuideGroupsCompleted(client.getPlayer(), "new player with skipIntro=true");
        assertAllGuideGroupsCompleted(client.relog(), "relogged player with skipIntro=true");
    }

    private static void assertAllGuideGroupsCompleted(Player player, String label) {
        var newbies = player.toProto().getAcc().getNewbies();
        var byGroup = new Int2IntOpenHashMap();
        for (var entry : newbies) {
            byGroup.put(entry.getGroupId(), entry.getStepId());
        }

        assertEquals(-1, byGroup.get(GameConstants.INTRO_GUIDE_ID),
                "Expected INTRO_GUIDE_ID completed for " + label);
        for (var guide : GameData.getGuideGroupDataTable()) {
            assertTrue(byGroup.containsKey(guide.getId()),
                    "Missing GuideGroup " + guide.getId() + " for " + label);
            assertEquals(-1, byGroup.get(guide.getId()),
                    "Expected GuideGroup " + guide.getId() + " completed (-1) for " + label);
        }
    }
}
