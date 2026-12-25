package emu.nebula.server.handlers;

import emu.nebula.Nebula;
import emu.nebula.data.GameData;
import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;

@HandlerId(NetMsgId.mall_activity_order_req)
public class HandlerMallActivityOrderReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        var req = emu.nebula.proto.Public.String.parseFrom(message);
        var data = GameData.getMallActivityDataTable().get(req.getValue().hashCode());
        if (data == null) {
            return session.encodeMsg(NetMsgId.mall_activity_order_failed_ack);
        }

        var order = Nebula.getGameContext().getPayModule().createActivityOrder(session, data);
        if (order == null) {
            return session.encodeMsg(NetMsgId.mall_activity_order_failed_ack);
        }

        return session.encodeMsg(NetMsgId.mall_activity_order_succeed_ack, order);
    }

}
