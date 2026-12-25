package emu.nebula.game.player;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import emu.nebula.GameConstants;
import emu.nebula.PacketTestHarness;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.Public.ChangeInfo;
import emu.nebula.proto.Public.UI32;

public class EnergyExtractTest {

    @BeforeAll
    static void setup() {
        PacketTestHarness.ensureStarted();
    }

    @Test
    void extractEnergyBattery_successRejectsOverflowAndPersists() {
        var client = PacketTestHarness.createClient();
        var player = client.getPlayer();

        // Seed battery and ensure primary energy is below cap
        player.setEnergyBattery(1000);
        int startEnergy = player.getEnergy();
        assertEquals(240, startEnergy);
        assertEquals(1000, player.getEnergyBattery());

        // Reject invalid and over-battery requests
        assertEquals(NetMsgId.energy_extract_failed_ack,
                client.send(NetMsgId.energy_extract_req, UI32.newInstance().setValue(0)).getMsgId());
        assertEquals(NetMsgId.energy_extract_failed_ack,
                client.send(NetMsgId.energy_extract_req, UI32.newInstance().setValue(1001)).getMsgId());

        // Reject exceeding EnergyObtainLimit (999)
        int tooMuch = GameConstants.ENERGY_OBTAIN_LIMIT - startEnergy + 1;
        assertEquals(NetMsgId.energy_extract_failed_ack,
                client.send(NetMsgId.energy_extract_req, UI32.newInstance().setValue(tooMuch)).getMsgId());

        // Valid extraction succeeds
        var resp = client.send(NetMsgId.energy_extract_req, UI32.newInstance().setValue(100));
        assertEquals(NetMsgId.energy_extract_succeed_ack, resp.getMsgId());
        resp.parse(ChangeInfo.newInstance());
        assertEquals(startEnergy + 100, player.getEnergy());
        assertEquals(900, player.getEnergyBattery());

        // Persists across relog
        player = client.relog();
        assertEquals(startEnergy + 100, player.getEnergy());
        assertEquals(900, player.getEnergyBattery());
        assertEquals(900, player.toProto().getEnergy().getEnergy().getSecondary());
    }
}
