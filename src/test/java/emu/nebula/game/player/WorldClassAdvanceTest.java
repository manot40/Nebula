package emu.nebula.game.player;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import emu.nebula.PacketTestHarness;
import emu.nebula.net.NetMsgId;

public class WorldClassAdvanceTest {

    @BeforeAll
    static void setup() {
        PacketTestHarness.ensureStarted();
    }

    @Test
    void worldClassAdvance_rejectsWhenNoNextStage() {
        var client = PacketTestHarness.createClient();
        var resp = client.send(NetMsgId.player_world_class_advance_req);
        assertEquals(NetMsgId.player_world_class_advance_failed_ack, resp.getMsgId());
    }
}
