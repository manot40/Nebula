package emu.nebula.server.handlers;

import emu.nebula.game.player.PlayerErrorCode;
import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;

@HandlerId(NetMsgId.redeem_code_req)
public class HandlerRedeemCodeReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        // shortcut: no server-side redeem code catalog exists yet; returns ErrRedeemCodeInvalid until a redeem code table/config is added
        return session.encodeMsg(
                NetMsgId.redeem_code_failed_ack,
                emu.nebula.proto.Public.Error.newInstance()
                        .setCode(PlayerErrorCode.ErrRedeemCodeInvalid.getValue()));
    }

}
