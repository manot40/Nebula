package emu.nebula.server.handlers;

import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.VampireSurvivorRewardSelect.VampireSurvivorRewardSelectReq;
import emu.nebula.proto.VampireSurvivorRewardSelect.VampireSurvivorRewardSelectResp;

@HandlerId(NetMsgId.vampire_survivor_extra_reward_select_req)
public class HandlerVampireSurvivorExtraRewardSelectReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        var req = VampireSurvivorRewardSelectReq.parseFrom(message);
        var game = session.getPlayer().getVampireSurvivorManager().getGame();

        if (game == null) {
            return session.encodeMsg(NetMsgId.vampire_survivor_extra_reward_select_failed_ack);
        }

        int result = game.selectExtraReward(req.getIndex(), req.getReRoll());
        if (result < 0) {
            return session.encodeMsg(NetMsgId.vampire_survivor_extra_reward_select_failed_ack);
        }

        var rsp = VampireSurvivorRewardSelectResp.newInstance();
        if (req.getReRoll()) {
            rsp.setPkg(game.getExtraRewardProto());
        } else {
            rsp.getMutableResp()
                    .setFateCardId(result)
                    .setReward(game.getRewardProto());
        }

        return session.encodeMsg(NetMsgId.vampire_survivor_extra_reward_select_succeed_ack, rsp);
    }

}
