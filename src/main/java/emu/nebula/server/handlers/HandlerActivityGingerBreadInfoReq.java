package emu.nebula.server.handlers;

import emu.nebula.game.activity.type.GingerbreadActivity;
import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.ActivityGingerbreadInfo.ActivityGingerBreadInfoReq;

@HandlerId(NetMsgId.activity_ginger_bread_info_req)
public class HandlerActivityGingerBreadInfoReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        var req = ActivityGingerBreadInfoReq.parseFrom(message);

        var activity = session.getPlayer().getActivityManager().getActivity(GingerbreadActivity.class, req.getActivityId());
        if (activity == null) {
            return session.encodeMsg(NetMsgId.activity_ginger_bread_info_failed_ack);
        }

        return session.encodeMsg(NetMsgId.activity_ginger_bread_info_succeed_ack, activity.buildInfoProto());
    }
}
