package emu.nebula.game.inventory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import emu.nebula.PacketTestHarness;
import emu.nebula.data.GameData;
import emu.nebula.data.resources.CharacterDef;
import emu.nebula.data.resources.TalentGroupDef;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.Public.ChangeInfo;

public class FragmentsConvertTest {

    @BeforeAll
    static void setup() {
        PacketTestHarness.ensureStarted();
    }

    @Test
    void convertOverFragments_ownedUnownedNoOverflowAndRelog() {
        var client = PacketTestHarness.createClient();
        var player = client.getPlayer();
        var inventory = player.getInventory();

        // No fragments -> failed ack
        assertEquals(NetMsgId.fragments_convert_failed_ack,
                client.send(NetMsgId.fragments_convert_req).getMsgId());

        // Pick an owned starter character (103) and an unowned character with valid CharGrade
        var characters = player.getCharacters();
        CharacterDef owned = GameData.getCharacterDataTable().get(103);
        CharacterDef unowned = GameData.getCharacterDataTable().values().stream()
                .filter(c -> characters.getCharacterById(c.getId()) == null
                        && c.getRecruitmentQty() > 0
                        && GameData.getCharGradeDataTable().get(c.getGrade()) != null)
                .findFirst()
                .orElseThrow();

        var ownedGrade = GameData.getCharGradeDataTable().get(owned.getGrade());
        var unownedGrade = GameData.getCharGradeDataTable().get(unowned.getGrade());

        int ownedMaxNodes = GameData.getTalentGroupDataTable().values().stream()
                .filter(g -> g.getCharId() == owned.getId())
                .mapToInt(TalentGroupDef::getNodeLimit)
                .sum();
        int unownedMaxNodes = GameData.getTalentGroupDataTable().values().stream()
                .filter(g -> g.getCharId() == unowned.getId())
                .mapToInt(TalentGroupDef::getNodeLimit)
                .sum();

        int ownedNeeded = ownedMaxNodes * ownedGrade.getFragmentsQty();
        int unownedNeeded = unownedMaxNodes * unownedGrade.getFragmentsQty() + unowned.getRecruitmentQty();

        // Exactly needed fragments -> still no overflow
        inventory.addItem(owned.getFragmentsId(), ownedNeeded);
        assertEquals(NetMsgId.fragments_convert_failed_ack,
                client.send(NetMsgId.fragments_convert_req).getMsgId());

        // Add overflow: 3 for owned, 2 for unowned
        int ownedOverflow = 3;
        int unownedOverflow = 2;
        inventory.addItem(owned.getFragmentsId(), ownedOverflow);
        inventory.addItem(unowned.getFragmentsId(), unownedNeeded + unownedOverflow);

        int subOwnedBefore = inventory.getResourceCount(ownedGrade.getSubstituteItemId());
        int subUnownedBefore = inventory.getResourceCount(unownedGrade.getSubstituteItemId());

        var resp = client.send(NetMsgId.fragments_convert_req);
        assertEquals(NetMsgId.fragments_convert_succeed_ack, resp.getMsgId());
        resp.parse(ChangeInfo.newInstance());

        assertEquals(ownedNeeded, inventory.getItemCount(owned.getFragmentsId()));
        assertEquals(unownedNeeded, inventory.getItemCount(unowned.getFragmentsId()));

        int expectedOwnedGrant = ownedOverflow * ownedGrade.getSubstituteItemQty();
        int expectedUnownedGrant = unownedOverflow * unownedGrade.getSubstituteItemQty();
        if (ownedGrade.getSubstituteItemId() == unownedGrade.getSubstituteItemId()) {
            assertEquals(subOwnedBefore + expectedOwnedGrant + expectedUnownedGrant,
                    inventory.getResourceCount(ownedGrade.getSubstituteItemId()));
        } else {
            assertEquals(subOwnedBefore + expectedOwnedGrant,
                    inventory.getResourceCount(ownedGrade.getSubstituteItemId()));
            assertEquals(subUnownedBefore + expectedUnownedGrant,
                    inventory.getResourceCount(unownedGrade.getSubstituteItemId()));
        }

        // Second call has no overflow left
        assertEquals(NetMsgId.fragments_convert_failed_ack,
                client.send(NetMsgId.fragments_convert_req).getMsgId());

        // Persists across relog
        player = client.relog();
        assertEquals(ownedNeeded, player.getInventory().getItemCount(owned.getFragmentsId()));
        assertEquals(unownedNeeded, player.getInventory().getItemCount(unowned.getFragmentsId()));
        assertTrue(player.getInventory().getResourceCount(ownedGrade.getSubstituteItemId()) > subOwnedBefore);
    }
}
