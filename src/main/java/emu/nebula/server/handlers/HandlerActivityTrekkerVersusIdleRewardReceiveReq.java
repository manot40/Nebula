package emu.nebula.server.handlers;

import emu.nebula.game.activity.type.TrekkerVersusActivity;
import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.Public.UI32;

@HandlerId(NetMsgId.activity_trekker_versus_idle_reward_receive_req)
public class HandlerActivityTrekkerVersusIdleRewardReceiveReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        var req = UI32.parseFrom(message);

        var activity = session.getPlayer().getActivityManager().getActivity(TrekkerVersusActivity.class, req.getValue());
        if (activity == null) {
            return session.encodeMsg(NetMsgId.activity_trekker_versus_idle_reward_receive_failed_ack);
        }

        var rsp = activity.claimIdleRewards();
        if (rsp == null) {
            return session.encodeMsg(NetMsgId.activity_trekker_versus_idle_reward_receive_failed_ack);
        }
        return session.encodeMsg(NetMsgId.activity_trekker_versus_idle_reward_receive_succeed_ack, rsp);
    }
}
