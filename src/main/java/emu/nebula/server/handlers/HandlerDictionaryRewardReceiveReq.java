package emu.nebula.server.handlers;

import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.DictionaryRewardReceive.DictRewardReq;

@HandlerId(NetMsgId.dictionary_reward_receive_req)
public class HandlerDictionaryRewardReceiveReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        var req = DictRewardReq.parseFrom(message);

        var change = session.getPlayer().claimDictionaryReward(req.getTabId(), req.getIndex());
        if (change == null) {
            return session.encodeMsg(NetMsgId.dictionary_reward_receive_failed_ack);
        }

        return session.encodeMsg(NetMsgId.dictionary_reward_receive_succeed_ack, change.toProto());
    }

}
