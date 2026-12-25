package emu.nebula.server.handlers;

import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.PublicDorm.DormFurnitureBuildDecInfo;

@HandlerId(NetMsgId.dorm_furniture_build_dec_req)
public class HandlerDormFurnitureBuildDecReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        var req = DormFurnitureBuildDecInfo.parseFrom(message);
        var change = session.getPlayer().getDormManager().buildOrDecomposeFurniture(req);
        if (change == null) {
            return session.encodeMsg(NetMsgId.dorm_furniture_build_dec_failed_ack);
        }

        return session.encodeMsg(NetMsgId.dorm_furniture_build_dec_succeed_ack, change.toProto());
    }

}
