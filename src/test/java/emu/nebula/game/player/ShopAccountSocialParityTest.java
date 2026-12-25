package emu.nebula.game.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import emu.nebula.Nebula;
import emu.nebula.PacketTestHarness;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.FriendNameSearch.FriendNameSearchReq;
import emu.nebula.proto.FriendNameSearch.FriendNameSearchResp;
import emu.nebula.proto.MallActivityListOuterClass.MallActivityList;
import emu.nebula.proto.MallCustomPackageListOuterClass.MallCustomPackageList;
import emu.nebula.proto.MallGemOrder.OrderInfo;
import emu.nebula.proto.PlayerData.PlayerInfo;
import emu.nebula.proto.PlayerSurvey.PlayerSurveyReq;
import emu.nebula.proto.Public.LastRead;
import emu.nebula.proto.Public.LastReadStorySet;

public class ShopAccountSocialParityTest {

    private static final String MALL_ACTIVITY_PRODUCT = "pack.18_qd";
    private static final int MALL_ACTIVITY_ID = 302001;

    @BeforeAll
    static void setup() {
        PacketTestHarness.ensureStarted();
    }

    @Test
    void mallActivityOrder_activatesMallLoginActivityOnCollect() throws Exception {
        var activities = Nebula.getGameContext().getActivityModule().getActivities();
        boolean added = !activities.contains(MALL_ACTIVITY_ID);
        if (added) {
            activities.add(MALL_ACTIVITY_ID);
        }

        try {
            var client = PacketTestHarness.createClient();
            client.getPlayer().getActivityManager().init();

            var orderResp = client.send(
                    NetMsgId.mall_activity_order_req,
                    emu.nebula.proto.Public.String.newInstance().setValue(MALL_ACTIVITY_PRODUCT));
            assertEquals(NetMsgId.mall_activity_order_succeed_ack, orderResp.getMsgId());
            var order = OrderInfo.parseFrom(orderResp.getPayload());
            assertFalse(order.getId().isEmpty());

            var collectResp = client.send(
                    NetMsgId.mall_order_collect_req,
                    emu.nebula.proto.Public.String.newInstance().setValue(order.getId()));
            assertEquals(NetMsgId.mall_order_collect_succeed_ack, collectResp.getMsgId());

            client.relog();

            var listResp = client.send(NetMsgId.mall_activity_list_req);
            assertEquals(NetMsgId.mall_activity_list_succeed_ack, listResp.getMsgId());
            var list = MallActivityList.parseFrom(listResp.getPayload());
            boolean purchased = false;
            for (var item : list.getList()) {
                if (MALL_ACTIVITY_PRODUCT.equals(item.getId())) {
                    purchased = item.getPurchased();
                }
            }
            assertTrue(purchased, "Expected pack.18_qd to be purchased after collect and relog");
        } finally {
            if (added) {
                activities.rem(MALL_ACTIVITY_ID);
            }
        }
    }

    @Test
    void mallCustomPackageList_returnsEmptyList() throws Exception {
        var client = PacketTestHarness.createClient();
        var resp = client.send(NetMsgId.mall_custom_package_list_req);
        assertEquals(NetMsgId.mall_custom_package_list_succeed_ack, resp.getMsgId());
        var list = MallCustomPackageList.parseFrom(resp.getPayload());
        assertEquals(0, list.getList().length());
    }

    @Test
    void friendNameSearch_matchesSubstringCaseInsensitiveAndExcludesSelf() throws Exception {
        var alice = PacketTestHarness.createClient();
        var bob = PacketTestHarness.createClient();

        alice.getPlayer().editName("AliceAlpha");
        bob.getPlayer().editName("BobBeta");
        alice.getPlayer().save();
        bob.getPlayer().save();

        var bobSearch = alice.send(
                NetMsgId.friend_name_search_req,
                FriendNameSearchReq.newInstance().setName("bob"));
        assertEquals(NetMsgId.friend_name_search_succeed_ack, bobSearch.getMsgId());
        var bobResults = FriendNameSearchResp.parseFrom(bobSearch.getPayload());
        boolean foundBob = false;
        boolean foundAlice = false;
        for (var f : bobResults.getFriends()) {
            if (f.getId() == bob.getPlayer().getUid()) {
                foundBob = true;
            }
            if (f.getId() == alice.getPlayer().getUid()) {
                foundAlice = true;
            }
        }
        assertTrue(foundBob, "Expected BobBeta in search results for 'bob'");
        assertFalse(foundAlice, "Self should not appear in search results");

        var selfSearch = alice.send(
                NetMsgId.friend_name_search_req,
                FriendNameSearchReq.newInstance().setName("alice"));
        assertEquals(NetMsgId.friend_name_search_succeed_ack, selfSearch.getMsgId());
        var selfResults = FriendNameSearchResp.parseFrom(selfSearch.getPayload());
        assertEquals(0, selfResults.getFriends().length());
    }

    @Test
    void playerLastReadUpdate_persistsInPlayerInfoAcrossRelog() throws Exception {
        var client = PacketTestHarness.createClient();

        var req = LastRead.newInstance()
                .setType(1)
                .setStorySet(LastReadStorySet.newInstance()
                        .setChapterId(101)
                        .setSectionId(10101));
        var updateResp = client.send(NetMsgId.player_last_read_update_req, req);
        assertEquals(NetMsgId.player_last_read_update_succeed_ack, updateResp.getMsgId());

        client.relog();

        var dataResp = client.send(NetMsgId.player_data_req);
        assertEquals(NetMsgId.player_data_succeed_ack, dataResp.getMsgId());
        var playerInfo = PlayerInfo.parseFrom(dataResp.getPayload());
        assertEquals(1, playerInfo.getLastRead().getType());
        assertEquals(101, playerInfo.getLastRead().getStorySet().getChapterId());
        assertEquals(10101, playerInfo.getLastRead().getStorySet().getSectionId());
    }

    @Test
    void playerSurveyAndRedeemCode_returnExpectedErrorCodes() throws Exception {
        var client = PacketTestHarness.createClient();

        var surveyResp = client.send(
                NetMsgId.player_survey_req,
                PlayerSurveyReq.newInstance().setSurveyId(1));
        assertEquals(NetMsgId.player_survey_failed_ack, surveyResp.getMsgId());
        var surveyErr = emu.nebula.proto.Public.Error.parseFrom(surveyResp.getPayload());
        assertEquals(PlayerErrorCode.ErrSurveyNotFound.getValue(), surveyErr.getCode());

        var redeemResp = client.send(
                NetMsgId.redeem_code_req,
                emu.nebula.proto.Public.String.newInstance().setValue("INVALID"));
        assertEquals(NetMsgId.redeem_code_failed_ack, redeemResp.getMsgId());
        var redeemErr = emu.nebula.proto.Public.Error.parseFrom(redeemResp.getPayload());
        assertEquals(PlayerErrorCode.ErrRedeemCodeInvalid.getValue(), redeemErr.getCode());
    }
}
