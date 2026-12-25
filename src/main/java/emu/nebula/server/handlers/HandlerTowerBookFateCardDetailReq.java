package emu.nebula.server.handlers;

import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.TowerBookFateCardDetail.TowerBookFateCardDetailResp;
import emu.nebula.net.HandlerId;
import emu.nebula.net.GameSession;

@HandlerId(NetMsgId.tower_book_fate_card_detail_req)
public class HandlerTowerBookFateCardDetailReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        // Build response
        var rsp = TowerBookFateCardDetailResp.newInstance();
        var progress = session.getPlayer().getProgress();

        for (int card : progress.getFateCards()) {
            rsp.addCards(card);
        }

        for (int questId : progress.getClaimedFateCardQuests()) {
            rsp.addQuests(questId);
        }

        // Encode and send
        return session.encodeMsg(NetMsgId.tower_book_fate_card_detail_succeed_ack, rsp);
    }

}
