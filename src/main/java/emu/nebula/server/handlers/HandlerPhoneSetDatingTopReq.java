package emu.nebula.server.handlers;

import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.PhoneContactsInfo.PhoneSetDatingTopReq;
import emu.nebula.proto.PhoneContactsInfo.PhoneSetDatingTopResp;

@HandlerId(NetMsgId.phone_set_dating_top_req)
public class HandlerPhoneSetDatingTopReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        var req = PhoneSetDatingTopReq.parseFrom(message);

        var character = session.getPlayer().getCharacters().getCharacterById(req.getCharId());
        if (character == null) {
            return session.encodeMsg(NetMsgId.phone_set_dating_top_failed_ack);
        }

        // shortcut: server does not enforce PhoneChatTopLimit cap (client checks it before sending); add cap check if needed
        character.getContact().setDatingTop(req.getIsTop());

        var rsp = PhoneSetDatingTopResp.newInstance();
        for (var c : session.getPlayer().getCharacters().getCharacterCollection()) {
            if (c.getContact().isDatingTop()) {
                rsp.addTopDatingCharIds(c.getCharId());
            }
        }

        return session.encodeMsg(NetMsgId.phone_set_dating_top_succeed_ack, rsp);
    }

}
