package emu.nebula.server.handlers;

import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.Public.UI32;
import emu.nebula.net.HandlerId;
import emu.nebula.data.GameData;
import emu.nebula.game.activity.type.TaskActivity;
import emu.nebula.net.GameSession;

@HandlerId(NetMsgId.activity_task_group_reward_receive_req)
public class HandlerActivityTaskGroupRewardReceiveReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        // Parse request
        var req = UI32.parseFrom(message);
        
        // Get group
        var group = GameData.getActivityTaskGroupDataTable().get(req.getValue());
        
        if (group == null) {
            return session.encodeMsg(NetMsgId.activity_task_group_reward_receive_failed_ack);
        }
        
        // Get activity
        var activity = session.getPlayer().getActivityManager().getActivity(TaskActivity.class, group.getActivityId());
        
        if (activity == null) {
            return session.encodeMsg(NetMsgId.activity_task_group_reward_receive_failed_ack);
        }
        
        // Claim rewards
        var change = activity.claimGroup(group.getId());
        
        if (change == null) {
            return session.encodeMsg(NetMsgId.activity_task_group_reward_receive_failed_ack);
        }
        
        // Encode and send
        return session.encodeMsg(NetMsgId.activity_task_group_reward_receive_succeed_ack, change.toProto());
    }

}
