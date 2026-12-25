package emu.nebula.server.handlers;

import emu.nebula.game.activity.type.GingerbreadActivity;
import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.ActivityGingerbreadTake.ActivityGingerBreadTakeReq;

@HandlerId(NetMsgId.activity_ginger_bread_take_req)
public class HandlerActivityGingerBreadTakeReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        var req = ActivityGingerBreadTakeReq.parseFrom(message);

        var activity = session.getPlayer().getActivityManager().getActivity(GingerbreadActivity.class, req.getActivityId());
        if (activity == null) {
            return session.encodeMsg(NetMsgId.activity_ginger_bread_take_failed_ack);
        }

        var rsp = activity.take(req.getPlate(), req.getPosIdx());
        if (rsp == null) {
            return session.encodeMsg(NetMsgId.activity_ginger_bread_take_failed_ack);
        }

        return session.encodeMsg(NetMsgId.activity_ginger_bread_take_succeed_ack, rsp);
    }
}
