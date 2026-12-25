package emu.nebula.server.handlers;

import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;

@HandlerId(NetMsgId.vampire_survivor_info_req)
public class HandlerVampireSurvivorInfoReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        var game = session.getPlayer().getVampireSurvivorManager().getGame();
        if (game == null) {
            return session.encodeMsg(NetMsgId.vampire_survivor_info_failed_ack);
        }

        return session.encodeMsg(NetMsgId.vampire_survivor_info_succeed_ack, game.toInfoProto());
    }

}
