package emu.nebula.game.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import emu.nebula.PacketTestHarness;
import emu.nebula.data.GameData;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.DictionaryRewardReceive.DictRewardReq;
import emu.nebula.proto.Public.ChangeInfo;

public class DictionaryRewardTest {

    @BeforeAll
    static void setup() {
        PacketTestHarness.ensureStarted();
    }

    @Test
    void claimDictionaryReward_singleBatchDuplicateAndRelog() {
        var client = PacketTestHarness.createClient();
        var player = client.getPlayer();

        var tab = GameData.getDictionaryTabDataTable().values().stream()
                .filter(t -> t.getEntries().size() >= 2)
                .findFirst()
                .orElseThrow();
        var first = tab.getEntries().get(0);
        int dustBefore = player.getInventory().getResourceCount(first.getItemId());

        // Single claim succeeds
        var singleResp = client.send(NetMsgId.dictionary_reward_receive_req,
                DictRewardReq.newInstance().setTabId(tab.getId()).setIndex(first.getIndex()));
        assertEquals(NetMsgId.dictionary_reward_receive_succeed_ack, singleResp.getMsgId());
        singleResp.parse(ChangeInfo.newInstance());
        assertEquals(dustBefore + first.getQty(), player.getInventory().getResourceCount(first.getItemId()));

        // Duplicate single claim fails
        var dupResp = client.send(NetMsgId.dictionary_reward_receive_req,
                DictRewardReq.newInstance().setTabId(tab.getId()).setIndex(first.getIndex()));
        assertEquals(NetMsgId.dictionary_reward_receive_failed_ack, dupResp.getMsgId());

        // Batch claim (Index = 0) claims remaining entries in tab
        int expectedRest = tab.getEntries().stream()
                .filter(e -> e.getId() != first.getId() && e.getItemId() == first.getItemId())
                .mapToInt(e -> e.getQty())
                .sum();
        var batchResp = client.send(NetMsgId.dictionary_reward_receive_req,
                DictRewardReq.newInstance().setTabId(tab.getId()).setIndex(0));
        assertEquals(NetMsgId.dictionary_reward_receive_succeed_ack, batchResp.getMsgId());
        batchResp.parse(ChangeInfo.newInstance());
        assertEquals(dustBefore + first.getQty() + expectedRest, player.getInventory().getResourceCount(first.getItemId()));

        // Repeating batch claim fails
        assertEquals(NetMsgId.dictionary_reward_receive_failed_ack,
                client.send(NetMsgId.dictionary_reward_receive_req,
                        DictRewardReq.newInstance().setTabId(tab.getId()).setIndex(0)).getMsgId());

        // Status 2 persists across relog
        player = client.relog();
        boolean foundClaimed = false;
        for (var tabProto : player.toProto().getDictionaries()) {
            if (tabProto.getTabId() == tab.getId()) {
                for (var entryProto : tabProto.getEntries()) {
                    assertEquals(2, entryProto.getStatus());
                    foundClaimed = true;
                }
            }
        }
        assertTrue(foundClaimed);
    }
}
