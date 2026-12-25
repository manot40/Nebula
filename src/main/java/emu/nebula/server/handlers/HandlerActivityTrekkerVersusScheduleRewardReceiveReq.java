package emu.nebula.server.handlers;

import emu.nebula.game.activity.type.TrekkerVersusActivity;
import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.ActivityTrekkerVersusScheduleRewardReceive.ActivityTrekkerVersusScheduleRewardReceiveReq;

@HandlerId(NetMsgId.activity_trekker_versus_schedule_reward_receive_req)
public class HandlerActivityTrekkerVersusScheduleRewardReceiveReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        var req = ActivityTrekkerVersusScheduleRewardReceiveReq.parseFrom(message);

        var activity = session.getPlayer().getActivityManager().getActivity(TrekkerVersusActivity.class, req.getActivityId());
        if (activity == null) {
            return session.encodeMsg(NetMsgId.activity_trekker_versus_schedule_reward_receive_failed_ack);
        }

        var rsp = activity.claimScheduleReward(req.getScheduleType());
        if (rsp == null) {
            return session.encodeMsg(NetMsgId.activity_trekker_versus_schedule_reward_receive_failed_ack);
        }

        return session.encodeMsg(NetMsgId.activity_trekker_versus_schedule_reward_receive_succeed_ack, rsp);
    }
}
