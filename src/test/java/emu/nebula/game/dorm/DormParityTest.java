package emu.nebula.game.dorm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import emu.nebula.GameConstants;
import emu.nebula.PacketTestHarness;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.DormInfo.DormInfoListResp;
import emu.nebula.proto.DormSetDefaultRoom.DormSetDefaultRoomReq;
import emu.nebula.proto.PlayerData.PlayerInfo;
import emu.nebula.proto.Public.ItemTpl;
import emu.nebula.proto.Public.NewbieInfo;
import emu.nebula.proto.Public.UI32;
import emu.nebula.proto.PublicDorm.DormFurnitureBuildDecInfo;
import emu.nebula.proto.PublicDorm.DormRoleSkin;

public class DormParityTest {

    private static final int FURNITURE_ID = 720001; // BuildPrice=50, DisPrice=46

    @BeforeAll
    static void setup() {
        PacketTestHarness.ensureStarted();
    }

    @Test
    void dormGetFurnitureNum_returnsOwnedCount() throws Exception {
        var client = PacketTestHarness.createClient();
        var dorm = client.getPlayer().getDormManager();
        dorm.addFurniture(FURNITURE_ID, 3);
        dorm.save();

        var ownedResp = client.send(
                NetMsgId.dorm_get_furniture_num_req,
                UI32.newInstance().setValue(FURNITURE_ID));
        assertEquals(NetMsgId.dorm_get_furniture_num_succeed_ack, ownedResp.getMsgId());
        var ownedItem = ItemTpl.parseFrom(ownedResp.getPayload());
        assertEquals(FURNITURE_ID, ownedItem.getTid());
        assertEquals(3, ownedItem.getQty());

        var unownedResp = client.send(
                NetMsgId.dorm_get_furniture_num_req,
                UI32.newInstance().setValue(720002));
        assertEquals(NetMsgId.dorm_get_furniture_num_succeed_ack, unownedResp.getMsgId());
        var unownedItem = ItemTpl.parseFrom(unownedResp.getPayload());
        assertEquals(720002, unownedItem.getTid());
        assertEquals(0, unownedItem.getQty());
    }

    @Test
    void dormFurnitureBuildAndDecompose_updatesCoinsFurnitureAndPersists() throws Exception {
        var client = PacketTestHarness.createClient();
        var inv = client.getPlayer().getInventory();
        int initialCoins = inv.getResources().get(GameConstants.DORM_FURNITURE_COIN_ID);
        inv.addItem(GameConstants.DORM_FURNITURE_COIN_ID, 100 - initialCoins);

        var buildReq = DormFurnitureBuildDecInfo.newInstance()
                .setOperationType(0)
                .addItemInfo(ItemTpl.newInstance().setTid(FURNITURE_ID).setQty(2));
        var buildResp = client.send(NetMsgId.dorm_furniture_build_dec_req, buildReq);
        assertEquals(NetMsgId.dorm_furniture_build_dec_succeed_ack, buildResp.getMsgId());
        assertEquals(0, client.getPlayer().getInventory().getResources().get(GameConstants.DORM_FURNITURE_COIN_ID));
        assertEquals(2, client.getPlayer().getDormManager().getFurnitureCount(FURNITURE_ID));

        var poorResp = client.send(NetMsgId.dorm_furniture_build_dec_req, buildReq);
        assertEquals(NetMsgId.dorm_furniture_build_dec_failed_ack, poorResp.getMsgId());

        var decReq = DormFurnitureBuildDecInfo.newInstance()
                .setOperationType(1)
                .addItemInfo(ItemTpl.newInstance().setTid(FURNITURE_ID).setQty(1));
        var decResp = client.send(NetMsgId.dorm_furniture_build_dec_req, decReq);
        assertEquals(NetMsgId.dorm_furniture_build_dec_succeed_ack, decResp.getMsgId());
        assertEquals(46, client.getPlayer().getInventory().getResources().get(GameConstants.DORM_FURNITURE_COIN_ID));
        assertEquals(1, client.getPlayer().getDormManager().getFurnitureCount(FURNITURE_ID));

        var tooManyDecReq = DormFurnitureBuildDecInfo.newInstance()
                .setOperationType(1)
                .addItemInfo(ItemTpl.newInstance().setTid(FURNITURE_ID).setQty(5));
        var tooManyResp = client.send(NetMsgId.dorm_furniture_build_dec_req, tooManyDecReq);
        assertEquals(NetMsgId.dorm_furniture_build_dec_failed_ack, tooManyResp.getMsgId());

        var relogged = client.relog();
        assertEquals(1, relogged.getDormManager().getFurnitureCount(FURNITURE_ID));
        assertEquals(46, relogged.getInventory().getResources().get(GameConstants.DORM_FURNITURE_COIN_ID));
    }

    @Test
    void dormRoleSkinWear_persistsAndMirrorsBossSkin() throws Exception {
        var client = PacketTestHarness.createClient();

        var wearResp = client.send(
                NetMsgId.dorm_role_skin_wear_req,
                DormRoleSkin.newInstance().setRoleId(9100).setSkinId(910002));
        assertEquals(NetMsgId.dorm_role_skin_wear_succeed_ack, wearResp.getMsgId());

        var mismatchResp = client.send(
                NetMsgId.dorm_role_skin_wear_req,
                DormRoleSkin.newInstance().setRoleId(9100).setSkinId(10301));
        assertEquals(NetMsgId.dorm_role_skin_wear_failed_ack, mismatchResp.getMsgId());

        client.relog();

        var infoResp = client.send(NetMsgId.dorm_info_list_req);
        assertEquals(NetMsgId.dorm_info_list_succeed_ack, infoResp.getMsgId());
        var info = DormInfoListResp.parseFrom(infoResp.getPayload());
        boolean hasFemale = false;
        boolean hasMale = false;
        for (var skin : info.getDormInfo().getRoleSkinList()) {
            if (skin.getRoleId() == 9100 && skin.getSkinId() == 910002) {
                hasFemale = true;
            }
            if (skin.getRoleId() == 9101 && skin.getSkinId() == 910102) {
                hasMale = true;
            }
        }
        assertTrue(hasFemale, "Expected worn skin (9100, 910002)");
        assertTrue(hasMale, "Expected mirrored boss skin (9101, 910102)");
    }

    @Test
    void dormSetDefaultRoom_persistsAcrossRelog() throws Exception {
        var client = PacketTestHarness.createClient();
        int roomId = client.getPlayer().getDormManager().getUnlockedRoomIds().intIterator().nextInt();

        var setResp = client.send(
                NetMsgId.dorm_set_default_room_req,
                DormSetDefaultRoomReq.newInstance().setRoomId(roomId));
        assertEquals(NetMsgId.dorm_set_default_room_succeed_ack, setResp.getMsgId());

        var invalidResp = client.send(
                NetMsgId.dorm_set_default_room_req,
                DormSetDefaultRoomReq.newInstance().setRoomId(999999));
        assertEquals(NetMsgId.dorm_set_default_room_failed_ack, invalidResp.getMsgId());

        client.relog();

        var infoResp = client.send(NetMsgId.dorm_info_list_req);
        assertEquals(NetMsgId.dorm_info_list_succeed_ack, infoResp.getMsgId());
        var info = DormInfoListResp.parseFrom(infoResp.getPayload());
        assertEquals(roomId, info.getDormInfo().getDefaultRoomId());
    }

    @Test
    void dormLearn_persistsInDormHotAcrossRelog() throws Exception {
        var client = PacketTestHarness.createClient();

        var learnResp = client.send(
                NetMsgId.dorm_learn_req,
                NewbieInfo.newInstance().setGroupId(521).setStepId(-1));
        assertEquals(NetMsgId.dorm_learn_succeed_ack, learnResp.getMsgId());

        client.relog();

        var dataResp = client.send(NetMsgId.player_data_req);
        assertEquals(NetMsgId.player_data_succeed_ack, dataResp.getMsgId());
        var playerInfo = PlayerInfo.parseFrom(dataResp.getPayload());
        boolean found = false;
        boolean wrongStep = false;
        for (var n : playerInfo.getDorm().getNewbies()) {
            if (n.getGroupId() == 521) {
                found = n.getStepId() == -1;
                wrongStep = n.getStepId() != -1;
            }
        }
        assertTrue(found, "Expected dorm newbie (521, -1) in PlayerInfo.Dorm.Newbies");
        assertFalse(wrongStep);
    }
}
