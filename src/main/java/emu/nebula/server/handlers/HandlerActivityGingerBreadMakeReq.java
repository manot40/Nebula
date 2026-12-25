package emu.nebula.server.handlers;

import emu.nebula.game.activity.type.GingerbreadActivity;
import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.ActivityGingerbreadMake.ActivityGingerBreadMakeReq;

@HandlerId(NetMsgId.activity_ginger_bread_make_req)
public class HandlerActivityGingerBreadMakeReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        var req = ActivityGingerBreadMakeReq.parseFrom(message);

        var activity = session.getPlayer().getActivityManager().getActivity(GingerbreadActivity.class, req.getActivityId());
        if (activity == null) {
            return session.encodeMsg(NetMsgId.activity_ginger_bread_make_failed_ack);
        }

        var rsp = activity.make(req.getPlate(), req.getIdx());
        if (rsp == null) {
            return session.encodeMsg(NetMsgId.activity_ginger_bread_make_failed_ack);
        }

        return session.encodeMsg(NetMsgId.activity_ginger_bread_make_succeed_ack, rsp);
    }
}
