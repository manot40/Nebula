package emu.nebula.server.handlers;

import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.TraceHuntNpcSettle.TraceHuntNpcSettleReq;
import emu.nebula.proto.TraceHuntNpcSettle.TraceHuntNpcSettleResp;

@HandlerId(NetMsgId.trace_hunt_npc_settle_req)
public class HandlerTraceHuntNpcSettleReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        var req = TraceHuntNpcSettleReq.parseFrom(message);
        var player = session.getPlayer();
        var manager = player.getTraceHuntManager();

        var change = manager.settleNpc(req.getBossID(), req.getDifficulty(), req.getScore(), req.getStar());
        if (change == null) {
            return session.encodeMsg(NetMsgId.trace_hunt_npc_settle_failed_ack);
        }

        player.getAchievementManager().handleClientEvents(req.getEvents());

        var rsp = TraceHuntNpcSettleResp.newInstance()
                .setChangeInfo(change.toProto())
                .setLevel(manager.getLevel())
                .setExp(manager.getExp());

        return session.encodeMsg(NetMsgId.trace_hunt_npc_settle_succeed_ack, rsp);
    }

}
