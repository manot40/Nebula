package emu.nebula.server.handlers;

import emu.nebula.Nebula;
import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.FriendNameSearch.FriendNameSearchReq;
import emu.nebula.proto.FriendNameSearch.FriendNameSearchResp;

@HandlerId(NetMsgId.friend_name_search_req)
public class HandlerFriendNameSearchReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        var req = FriendNameSearchReq.parseFrom(message);
        var matches = Nebula.getGameContext().getPlayerModule()
                .searchPlayersByName(req.getName(), session.getPlayer().getUid(), 20);

        var rsp = FriendNameSearchResp.newInstance();
        for (var target : matches) {
            rsp.addFriends(target.getFriendProto());
        }

        return session.encodeMsg(NetMsgId.friend_name_search_succeed_ack, rsp);
    }

}
