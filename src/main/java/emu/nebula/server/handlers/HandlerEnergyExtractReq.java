package emu.nebula.server.handlers;

import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.Public.UI32;

@HandlerId(NetMsgId.energy_extract_req)
public class HandlerEnergyExtractReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        var req = UI32.parseFrom(message);

        var change = session.getPlayer().extractEnergyBattery(req.getValue());
        if (change == null) {
            return session.encodeMsg(NetMsgId.energy_extract_failed_ack);
        }

        return session.encodeMsg(NetMsgId.energy_extract_succeed_ack, change.toProto());
    }

}
