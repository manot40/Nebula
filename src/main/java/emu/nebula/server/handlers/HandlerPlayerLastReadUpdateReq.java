package emu.nebula.server.handlers;

import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.Public.LastRead;

@HandlerId(NetMsgId.player_last_read_update_req)
public class HandlerPlayerLastReadUpdateReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        var req = LastRead.parseFrom(message);
        session.getPlayer().getStoryManager().updateLastRead(req);
        return session.encodeMsg(NetMsgId.player_last_read_update_succeed_ack);
    }

}
