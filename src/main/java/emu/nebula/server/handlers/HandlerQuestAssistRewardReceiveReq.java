package emu.nebula.server.handlers;

import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.QuestAssistRewardReceive.AssistQuestReceiveReq;

@HandlerId(NetMsgId.quest_assist_reward_receive_req)
public class HandlerQuestAssistRewardReceiveReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        var req = AssistQuestReceiveReq.parseFrom(message);

        var change = session.getPlayer().getQuestManager().claimAssistQuestReward(req.getGroup(), req.getQuest());
        if (change == null) {
            return session.encodeMsg(NetMsgId.quest_assist_reward_receive_failed_ack);
        }

        return session.encodeMsg(NetMsgId.quest_assist_reward_receive_succeed_ack, change.toProto());
    }

}
