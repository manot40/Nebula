package emu.nebula.server.handlers;

import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.GuideMissionQuestRewardReceive.GuideMissionQuestRewardReceiveReq;

@HandlerId(NetMsgId.guide_mission_quest_reward_receive_req)
public class HandlerGuideMissionQuestRewardReceiveReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        var req = GuideMissionQuestRewardReceiveReq.parseFrom(message);

        var change = session.getPlayer().getQuestManager().claimGuideMissionReward(req.getQuestId(), req.getGroup());

        if (change == null) {
            return session.encodeMsg(NetMsgId.guide_mission_quest_reward_receive_failed_ack);
        }

        return session.encodeMsg(NetMsgId.guide_mission_quest_reward_receive_succeed_ack, change.toProto());
    }

}
