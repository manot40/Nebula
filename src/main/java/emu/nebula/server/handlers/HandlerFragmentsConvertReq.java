package emu.nebula.server.handlers;

import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;

@HandlerId(NetMsgId.fragments_convert_req)
public class HandlerFragmentsConvertReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        var change = session.getPlayer().getInventory().convertOverFragments();
        if (change == null) {
            return session.encodeMsg(NetMsgId.fragments_convert_failed_ack);
        }

        return session.encodeMsg(NetMsgId.fragments_convert_succeed_ack, change.toProto());
    }

}
