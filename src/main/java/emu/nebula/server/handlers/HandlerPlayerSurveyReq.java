package emu.nebula.server.handlers;

import emu.nebula.game.player.PlayerErrorCode;
import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;

@HandlerId(NetMsgId.player_survey_req)
public class HandlerPlayerSurveyReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        // shortcut: external Yostar survey portal is N/A on private server; always returns ErrSurveyNotFound
        return session.encodeMsg(
                NetMsgId.player_survey_failed_ack,
                emu.nebula.proto.Public.Error.newInstance()
                        .setCode(PlayerErrorCode.ErrSurveyNotFound.getValue()));
    }

}
