package emu.nebula.server.handlers;

import emu.nebula.game.activity.type.TrekkerVersusActivity;
import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.Public.UI32;

@HandlerId(NetMsgId.activity_trekker_versus_reward_receive_req)
public class HandlerActivityTrekkerVersusRewardReceiveReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        var req = UI32.parseFrom(message);
        int id = req.getValue();

        // The id can be a quest id (claim one) or the activity id (claim all)
        var activity = session.getPlayer().getActivityManager().getFirstActivity(TrekkerVersusActivity.class);
        if (activity == null) {
            return session.encodeMsg(NetMsgId.activity_trekker_versus_reward_receive_failed_ack);
        }

        var rsp = activity.claimQuestReward(id);
        if (rsp == null) {
            return session.encodeMsg(NetMsgId.activity_trekker_versus_reward_receive_failed_ack);
        }

        return session.encodeMsg(NetMsgId.activity_trekker_versus_reward_receive_succeed_ack, rsp);
    }
}
