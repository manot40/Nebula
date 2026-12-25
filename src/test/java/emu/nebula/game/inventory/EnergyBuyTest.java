package emu.nebula.game.inventory;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import emu.nebula.PacketTestHarness;
import emu.nebula.data.GameData;
import emu.nebula.data.resources.EnergyBuyDef;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.EnergyBuy.EnergyBuyResp;
import emu.nebula.proto.Public.UI32;

public class EnergyBuyTest {

    @BeforeAll
    static void setup() {
        PacketTestHarness.ensureStarted();
    }

    @Test
    void buyEnergy_tieredPricingLimitInsufficientCurrencyAndDailyReset() {
        var client = PacketTestHarness.createClient();
        var player = client.getPlayer();
        var inventory = player.getInventory();

        var tier1 = GameData.getEnergyBuyDataTable().get(1);
        var tier2 = GameData.getEnergyBuyDataTable().get(2);
        int maxTier = GameData.getEnergyBuyDataTable().values().stream()
                .mapToInt(EnergyBuyDef::getId)
                .max()
                .orElseThrow();

        var expectedCosts = new ItemParamMap();
        expectedCosts.add(tier1.getCurrencyItemId(), tier1.getCurrencyItemQty());
        expectedCosts.add(tier2.getCurrencyItemId(), tier2.getCurrencyItemQty());
        int expectedEnergyGain = tier1.getEnergyValue() + tier2.getEnergyValue();

        // Give the player the exact currency required for tiers 1 + 2
        for (var entry : expectedCosts.entries()) {
            int currencyId = entry.getIntKey();
            int have = inventory.getItemCount(currencyId);
            if (have > 0) {
                inventory.removeItem(currencyId, have);
            }
            inventory.addItem(currencyId, entry.getIntValue());
        }

        int energyBefore = player.getEnergy();

        var buyResp = client.send(NetMsgId.energy_buy_req, UI32.newInstance().setValue(2));
        assertEquals(NetMsgId.energy_buy_succeed_ack, buyResp.getMsgId());

        var parsed = buyResp.parse(EnergyBuyResp.newInstance());
        assertEquals(2, parsed.getCount());
        assertEquals(energyBefore + expectedEnergyGain, player.getEnergy());
        for (var entry : expectedCosts.entries()) {
            assertEquals(0, inventory.getItemCount(entry.getIntKey()));
        }

        // Daily count persists across relog
        player = client.relog();
        assertEquals(2, player.getEnergyBuyCount());
        assertEquals(2, player.toProto().getEnergy().getCount());

        // Attempting to exceed daily limit fails
        var overLimitResp = client.send(NetMsgId.energy_buy_req, UI32.newInstance().setValue(maxTier));
        assertEquals(NetMsgId.energy_buy_failed_ack, overLimitResp.getMsgId());
        assertEquals(2, player.getEnergyBuyCount());

        // Zero currency fails tier 3 purchase
        var tier3 = GameData.getEnergyBuyDataTable().get(3);
        int tier3Have = player.getInventory().getItemCount(tier3.getCurrencyItemId());
        if (tier3Have > 0) {
            player.getInventory().removeItem(tier3.getCurrencyItemId(), tier3Have);
        }
        var noCurrencyResp = client.send(NetMsgId.energy_buy_req, UI32.newInstance().setValue(1));
        assertEquals(NetMsgId.energy_buy_failed_ack, noCurrencyResp.getMsgId());
        assertEquals(2, player.getEnergyBuyCount());

        // Daily reset clears count
        player.resetDailies(false, false);
        assertEquals(0, player.getEnergyBuyCount());
    }
}
