package emu.nebula.server.handlers;

import emu.nebula.data.GameData;
import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.CharDatingEventRewardReceive.CharDatingEventRewardReceiveReq;

@HandlerId(NetMsgId.char_dating_event_reward_receive_req)
public class HandlerCharDatingEventRewardReceiveReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        var req = CharDatingEventRewardReceiveReq.parseFrom(message);

        var character = session.getPlayer().getCharacters().getCharacterById(req.getCharId());
        var eventDef = GameData.getDatingCharacterEventDataTable().get(req.getEventId());
        if (character == null || eventDef == null) {
            return session.encodeMsg(NetMsgId.char_dating_event_reward_receive_failed_ack);
        }

        var change = character.claimDatingEventReward(eventDef);
        if (change == null) {
            return session.encodeMsg(NetMsgId.char_dating_event_reward_receive_failed_ack);
        }

        return session.encodeMsg(NetMsgId.char_dating_event_reward_receive_succeed_ack, change.toProto());
    }

}
