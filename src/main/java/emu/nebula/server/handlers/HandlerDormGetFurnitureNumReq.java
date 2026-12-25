package emu.nebula.server.handlers;

import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.Public.ItemTpl;
import emu.nebula.proto.Public.UI32;

@HandlerId(NetMsgId.dorm_get_furniture_num_req)
public class HandlerDormGetFurnitureNumReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        var req = UI32.parseFrom(message);
        int id = req.getValue();
        int qty = session.getPlayer().getDormManager().getFurnitureCount(id);

        return session.encodeMsg(
                NetMsgId.dorm_get_furniture_num_succeed_ack,
                ItemTpl.newInstance().setTid(id).setQty(qty));
    }

}
