package emu.nebula.server.handlers;

import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.MallCustomPackageListOuterClass.MallCustomPackageList;

@HandlerId(NetMsgId.mall_custom_package_list_req)
public class HandlerMallCustomPackageListReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        // shortcut: MallCustomPackage.json and MallCustomPackagePool.json are empty in client 2.3.0.158; populate when tables have entries
        return session.encodeMsg(
                NetMsgId.mall_custom_package_list_succeed_ack,
                MallCustomPackageList.newInstance());
    }

}
