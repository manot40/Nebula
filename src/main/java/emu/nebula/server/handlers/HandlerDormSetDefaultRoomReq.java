package emu.nebula.server.handlers;

import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.DormSetDefaultRoom.DormSetDefaultRoomReq;

@HandlerId(NetMsgId.dorm_set_default_room_req)
public class HandlerDormSetDefaultRoomReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        var req = DormSetDefaultRoomReq.parseFrom(message);
        if (!session.getPlayer().getDormManager().setDefaultRoomId(req.getRoomId())) {
            return session.encodeMsg(NetMsgId.dorm_set_default_room_failed_ack);
        }

        return session.encodeMsg(NetMsgId.dorm_set_default_room_succeed_ack);
    }

}
