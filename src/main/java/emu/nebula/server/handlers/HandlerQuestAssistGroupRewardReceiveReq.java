package emu.nebula.server.handlers;

import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.Public.UI32;

@HandlerId(NetMsgId.quest_assist_group_reward_receive_req)
public class HandlerQuestAssistGroupRewardReceiveReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        var req = UI32.parseFrom(message);

        var resp = session.getPlayer().getQuestManager().claimAssistGroupReward(req.getValue());
        if (resp == null) {
            return session.encodeMsg(NetMsgId.quest_assist_group_reward_receive_failed_ack);
        }

        return session.encodeMsg(NetMsgId.quest_assist_group_reward_receive_succeed_ack, resp);
    }

}
