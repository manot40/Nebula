package emu.nebula.server.handlers;

import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;

@HandlerId(NetMsgId.player_world_class_advance_req)
public class HandlerPlayerWorldClassAdvanceReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        var change = session.getPlayer().advanceWorldClass();
        if (change == null) {
            return session.encodeMsg(NetMsgId.player_world_class_advance_failed_ack);
        }

        return session.encodeMsg(NetMsgId.player_world_class_advance_succeed_ack, change.toProto());
    }

}
