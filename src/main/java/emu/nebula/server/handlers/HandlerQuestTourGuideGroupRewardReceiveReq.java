package emu.nebula.server.handlers;

import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;

@HandlerId(NetMsgId.quest_tour_guide_group_reward_receive_req)
public class HandlerQuestTourGuideGroupRewardReceiveReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        var resp = session.getPlayer().getQuestManager().claimTourGuideGroupReward();
        if (resp == null) {
            return session.encodeMsg(NetMsgId.quest_tour_guide_group_reward_receive_failed_ack);
        }

        return session.encodeMsg(NetMsgId.quest_tour_guide_group_reward_receive_succeed_ack, resp);
    }

}
