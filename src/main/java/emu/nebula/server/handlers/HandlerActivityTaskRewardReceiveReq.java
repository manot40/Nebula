package emu.nebula.server.handlers;

import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.ActivityTaskRewardReceive.ActivityTaskRewardReceiveReq;
import emu.nebula.net.HandlerId;
import emu.nebula.data.GameData;
import emu.nebula.game.activity.type.TaskActivity;
import emu.nebula.net.GameSession;

@HandlerId(NetMsgId.activity_task_reward_receive_req)
public class HandlerActivityTaskRewardReceiveReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        // Parse request
        var req = ActivityTaskRewardReceiveReq.parseFrom(message);
        
        // Get group
        int groupId = req.getGroupId();
        var task = GameData.getActivityTaskDataTable().get(req.getQuestId());
        var group = GameData.getActivityTaskGroupDataTable().get(task != null ? task.getActivityTaskGroupId() : groupId);
        
        if (group == null) {
            return session.encodeMsg(NetMsgId.activity_task_reward_receive_failed_ack);
        }
        
        // Get activity
        var activity = session.getPlayer().getActivityManager().getActivity(TaskActivity.class, group.getActivityId());
        
        if (activity == null) {
            return session.encodeMsg(NetMsgId.activity_task_reward_receive_failed_ack);
        }
        
        // Claim rewards
        var change = activity.claimTasks(groupId, req.getTabType(), req.getQuestId());
        
        if (change == null) {
            return session.encodeMsg(NetMsgId.activity_task_reward_receive_failed_ack);
        }
        
        // Encode and send
        return session.encodeMsg(NetMsgId.activity_task_reward_receive_succeed_ack, change.toProto());
    }

}
