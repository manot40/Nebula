package emu.nebula.server.handlers;

import emu.nebula.game.activity.type.GingerbreadActivity;
import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.ActivityGingerbreadQuestRewardReceive.ActivityGingerBreadQuestRewardReceiveReq;

@HandlerId(NetMsgId.activity_ginger_bread_quest_reward_receive_req)
public class HandlerActivityGingerBreadQuestRewardReceiveReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        var req = ActivityGingerBreadQuestRewardReceiveReq.parseFrom(message);

        var activity = session.getPlayer().getActivityManager().getActivity(GingerbreadActivity.class, req.getActivityId());
        if (activity == null) {
            return session.encodeMsg(NetMsgId.activity_ginger_bread_quest_reward_receive_failed_ack);
        }

        var rsp = activity.claimQuestReward(req.getQuestId());
        if (rsp == null) {
            return session.encodeMsg(NetMsgId.activity_ginger_bread_quest_reward_receive_failed_ack);
        }

        return session.encodeMsg(NetMsgId.activity_ginger_bread_quest_reward_receive_succeed_ack, rsp);
    }
}
