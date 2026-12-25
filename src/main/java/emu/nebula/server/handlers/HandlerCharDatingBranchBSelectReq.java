package emu.nebula.server.handlers;

import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.CharDatingBranchBSelect.CharDatingBranchBSelectReq;
import emu.nebula.proto.CharDatingBranchBSelect.CharDatingBranchBSelectResp;
import emu.nebula.net.HandlerId;
import emu.nebula.net.GameSession;

@HandlerId(NetMsgId.char_dating_branch_b_select_req)
public class HandlerCharDatingBranchBSelectReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        // Parse request
        var req = CharDatingBranchBSelectReq.parseFrom(message);
        
        // Get dating game
        var game = session.getPlayer().getDatingManager().getGame();
        
        if (game == null) {
            return session.encodeMsg(NetMsgId.char_dating_branch_b_select_failed_ack);
        }
        
        // Select branch B
        // shortcut: dating branch A/B selection still uses simplified option matching without full DatingBranch script tree; see Section 4 Dating partial
        game.selectDatingBranchB(req.getOptionId());
        
        int charEventId;
        var limited = game.getLandmark().getLimitedEvent(game.getCharacter().getCharId(), req.getOptionId());
        if (limited != null) {
            charEventId = limited.getId();
            if (game.getCharacter().addDatingEvent(charEventId)) {
                game.getCharacter().save();
            }
        } else {
            charEventId = game.getLandmark().getRandomCharacterEventId();
        }
        
        // Build response
        var rsp = CharDatingBranchBSelectResp.newInstance()
                .setAfterBranchId(game.getLandmark().getRandomAfterBranchId())
                .setCharacterEventId(charEventId);
        
        // Encode and send
        return session.encodeMsg(NetMsgId.char_dating_branch_b_select_succeed_ack, rsp);
    }

}
