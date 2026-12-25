package emu.nebula.server.handlers;

import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.Public.NewbieInfo;

@HandlerId(NetMsgId.dorm_learn_req)
public class HandlerDormLearnReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        var req = NewbieInfo.parseFrom(message);
        session.getPlayer().getDormManager().setNewbieInfo(req.getGroupId(), req.getStepId());
        return session.encodeMsg(NetMsgId.dorm_learn_succeed_ack);
    }

}
