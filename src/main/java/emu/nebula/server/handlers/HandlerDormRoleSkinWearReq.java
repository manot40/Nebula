package emu.nebula.server.handlers;

import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.PublicDorm.DormRoleSkin;

@HandlerId(NetMsgId.dorm_role_skin_wear_req)
public class HandlerDormRoleSkinWearReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        var req = DormRoleSkin.parseFrom(message);
        if (!session.getPlayer().getDormManager().setRoleSkin(req.getRoleId(), req.getSkinId())) {
            return session.encodeMsg(NetMsgId.dorm_role_skin_wear_failed_ack);
        }

        return session.encodeMsg(NetMsgId.dorm_role_skin_wear_succeed_ack);
    }

}
