package emu.nebula.server.handlers;

import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.CharAffinityQusetRewardReceive.CharAffinityQuestRewardReceiveReq;
import emu.nebula.proto.CharAffinityQusetRewardReceive.CharAffinityQuestRewardReceiveResp;

@HandlerId(NetMsgId.char_affinity_quest_reward_receive_req)
public class HandlerCharAffinityQuestRewardReceiveReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        var req = CharAffinityQuestRewardReceiveReq.parseFrom(message);

        var character = session.getPlayer().getCharacters().getCharacterById(req.getCharId());
        if (character == null) {
            return session.encodeMsg(NetMsgId.char_affinity_quest_reward_receive_failed_ack);
        }

        var change = character.receiveAffinityQuestReward(req.getQuestId());
        if (change == null) {
            return session.encodeMsg(NetMsgId.char_affinity_quest_reward_receive_failed_ack);
        }

        var rsp = CharAffinityQuestRewardReceiveResp.newInstance()
                .setInfo(character.getAffinityProto())
                .setChange(change.toProto());

        return session.encodeMsg(NetMsgId.char_affinity_quest_reward_receive_succeed_ack, rsp);
    }

}
