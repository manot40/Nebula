package emu.nebula.server.handlers;

import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.TraceHuntSweep.TraceHuntSweepReq;
import emu.nebula.proto.TraceHuntSweep.TraceHuntSweepResp;

@HandlerId(NetMsgId.trace_hunt_sweep_req)
public class HandlerTraceHuntSweepReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        var req = TraceHuntSweepReq.parseFrom(message);
        var manager = session.getPlayer().getTraceHuntManager();

        var change = manager.sweep(req.getOwnerUID(), req.getBossID(), req.getBossCreateTime(), req.getDifficulty());
        if (change == null) {
            return session.encodeMsg(NetMsgId.trace_hunt_sweep_failed_ack);
        }

        var rsp = TraceHuntSweepResp.newInstance()
                .setChangeInfo(change.toProto())
                .setLevel(manager.getLevel())
                .setExp(manager.getExp());

        return session.encodeMsg(NetMsgId.trace_hunt_sweep_succeed_ack, rsp);
    }

}
