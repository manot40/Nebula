package emu.nebula.server.handlers;

import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.VampireSurvivorQuestRewardReceive.VampireSurvivorQuestRewardReceiveReq;

@HandlerId(NetMsgId.vampire_survivor_quest_reward_receive_req)
public class HandlerVampireSurvivorQuestRewardReceiveReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        var req = VampireSurvivorQuestRewardReceiveReq.parseFrom(message);
        var change = session.getPlayer().getQuestManager().claimVampireQuests(
                req.getQuestType(),
                req.getQuestIds().toArray());

        if (change == null) {
            return session.encodeMsg(NetMsgId.vampire_survivor_quest_reward_receive_failed_ack);
        }

        return session.encodeMsg(NetMsgId.vampire_survivor_quest_reward_receive_succeed_ack, change.toProto());
    }

}
