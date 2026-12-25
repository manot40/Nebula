package emu.nebula.server.handlers;

import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;

@HandlerId(NetMsgId.vampire_survivor_restart_req)
public class HandlerVampireSurvivorRestartReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        var game = session.getPlayer().getVampireSurvivorManager().getGame();
        if (game == null) {
            return session.encodeMsg(NetMsgId.vampire_survivor_restart_failed_ack);
        }

        game.restart();
        return session.encodeMsg(NetMsgId.vampire_survivor_restart_succeed_ack);
    }

}
