package emu.nebula.server.handlers;

import java.util.List;

import emu.nebula.data.GameData;
import emu.nebula.game.inventory.ItemParamMap;
import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.WeekBossSweep.WeekBossSweepReq;
import emu.nebula.proto.WeekBossSweep.WeekBossSweepResp;
import emu.nebula.proto.WeekBossSweep.WeekBossSweepRewards;

@HandlerId(NetMsgId.week_boss_sweep_req)
public class HandlerWeekBossSweepReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        var req = WeekBossSweepReq.parseFrom(message);
        var player = session.getPlayer();

        var data = GameData.getWeekBossLevelDataTable().get(req.getId());
        if (data == null) {
            return session.encodeMsg(NetMsgId.week_boss_sweep_failed_ack);
        }

        var change = player.getInstanceManager().sweepWeekly(data, req.getTimes());
        if (change == null) {
            return session.encodeMsg(NetMsgId.week_boss_sweep_failed_ack);
        }

        player.getAchievementManager().handleClientEvents(req.getEvents());

        var rsp = WeekBossSweepResp.newInstance()
                .setChange(change.toProto());

        if (change.getExtraData() != null) {
            @SuppressWarnings("unchecked")
            var list = (List<ItemParamMap>) change.getExtraData();

            for (var rewards : list) {
                var reward = WeekBossSweepRewards.newInstance();
                rewards.toItemTemplateStream().forEach(reward::addAwardItems);
                rsp.addRewards(reward);
            }
        }

        return session.encodeMsg(NetMsgId.week_boss_sweep_succeed_ack, rsp);
    }

}
