package emu.nebula.server.handlers;

import emu.nebula.game.activity.type.TrekkerVersusActivity;
import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.ActivityTrekkerVersusRankBoost.ActivityTrekkerVersusRankBoostReq;

@HandlerId(NetMsgId.activity_trekker_versus_rank_boost_req)
public class HandlerActivityTrekkerVersusRankBoostReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        var req = ActivityTrekkerVersusRankBoostReq.parseFrom(message);

        var activity = session.getPlayer().getActivityManager().getActivity(TrekkerVersusActivity.class, req.getActivityId());
        if (activity == null) {
            return session.encodeMsg(NetMsgId.activity_trekker_versus_rank_boost_failed_ack);
        }

        var rsp = activity.rankBoost(req.getItems());
        if (rsp == null) {
            return session.encodeMsg(NetMsgId.activity_trekker_versus_rank_boost_failed_ack);
        }

        return session.encodeMsg(NetMsgId.activity_trekker_versus_rank_boost_succeed_ack, rsp);
    }
}
