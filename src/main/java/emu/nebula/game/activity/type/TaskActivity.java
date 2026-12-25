package emu.nebula.game.activity.type;

import java.util.HashMap;
import java.util.Map;

import dev.morphia.annotations.Entity;
import emu.nebula.data.GameData;
import emu.nebula.data.resources.ActivityDef;
import emu.nebula.game.activity.ActivityManager;
import emu.nebula.game.activity.ActivityTaskQuest;
import emu.nebula.game.activity.GameActivity;
import emu.nebula.game.inventory.ItemParamMap;
import emu.nebula.game.player.PlayerChangeInfo;
import emu.nebula.game.quest.QuestCondition;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.ActivityDetail.ActivityMsg;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;

import lombok.Getter;

@Getter
@Entity
public class TaskActivity extends GameActivity {
    private Map<Integer, ActivityTaskQuest> quests;
    private IntSet completedGroups;
    
    @Deprecated // Morphia only
    public TaskActivity() {
        
    }
    
    public TaskActivity(ActivityManager manager, ActivityDef data) {
        super(manager, data);
        this.quests = new HashMap<>();
        this.completedGroups = new IntOpenHashSet();
        
        var groupSet = new IntOpenHashSet();
        for (var group : GameData.getActivityTaskGroupDataTable()) {
            if (group.getActivityId() != this.getId()) {
                continue;
            }
            
            groupSet.add(group.getId());
        }
        
        for (var task : GameData.getActivityTaskDataTable()) {
            if (!groupSet.contains(task.getActivityTaskGroupId())) {
                continue;
            }
            
            var quest = new ActivityTaskQuest(task);
            
            this.getQuests().put(quest.getId(), quest);
        }
    }
    
    // Events
    
    @Override
    public synchronized void onLogin() {
        boolean changed = false;
        
        // Complete tasks for levels and stories that were already cleared before the task could track them
        for (var activity : this.getManager().getActivities().values()) {
            if (activity instanceof LevelsActivity levels) {
                for (var entry : levels.getLevels().entrySet()) {
                    changed |= this.triggerQuests(QuestCondition.ActivityTypeLevelPassedWithSpecificIdAndLevelId.getValue(), 1, entry.getKey());
                    
                    if (entry.getValue().getStar() >= 3) {
                        changed |= this.triggerQuests(QuestCondition.ActivityTypeLevel3StarPassedWithSpecificIdAndLevelId.getValue(), 1, entry.getKey());
                    }
                }
            } else if (activity instanceof StoryActivity stories) {
                for (int storyId : stories.getStories().keySet()) {
                    changed |= this.triggerQuests(QuestCondition.ActivityStoryReadStory.getValue(), 1, storyId);
                }
            }
        }
        
        if (changed) {
            this.save();
        }
    }
    
    @Override
    public synchronized void trigger(int condition, int progress, int param1, int param2) {
        if (this.triggerQuests(condition, progress, param1)) {
            this.save();
        }
    }
    
    private boolean triggerQuests(int condition, int progress, int param1) {
        boolean changed = false;
        
        for (var quest : this.getQuests().values()) {
            if (quest.trigger(condition, progress, param1)) {
                this.syncQuest(quest);
                changed = true;
            }
        }
        
        return changed;
    }
    
    private void syncQuest(ActivityTaskQuest quest) {
        if (!this.getPlayer().hasSession()) {
            return;
        }
        
        this.getPlayer().addNextPackage(
            NetMsgId.activity_quest_change_notify,
            quest.toActivityQuestProto(this.getId())
        );
    }
    
    // Rewards
    
    /**
     * Claims a single task, or every completed task of the group/tab if no quest id is set
     */
    public PlayerChangeInfo claimTasks(int groupId, int tabType, int questId) {
        var rewards = new ItemParamMap();
        
        synchronized (this) {
            if (questId != 0) {
                var quest = this.getQuests().get(questId);
                var data = quest != null ? GameData.getActivityTaskDataTable().get(questId) : null;
                
                if (data == null || !quest.canClaim()) {
                    return null;
                }
                
                quest.setClaimed(true);
                this.syncQuest(quest);
                rewards.add(data.getRewards());
            } else {
                boolean claimed = false;
                
                for (var quest : this.getQuests().values()) {
                    var data = GameData.getActivityTaskDataTable().get(quest.getId());
                    
                    if (data == null || !quest.canClaim()) {
                        continue;
                    }
                    
                    var group = GameData.getActivityTaskGroupDataTable().get(data.getActivityTaskGroupId());
                    
                    if (group == null
                            || (groupId != 0 && group.getId() != groupId)
                            || (tabType != 0 && group.getTaskTabType() != tabType)) {
                        continue;
                    }
                    
                    quest.setClaimed(true);
                    this.syncQuest(quest);
                    rewards.add(data.getRewards());
                    claimed = true;
                }
                
                if (!claimed) {
                    return null;
                }
            }
            
            this.save();
        }
        
        // Add outside of the lock, since the inventory triggers this activity while holding its own lock
        return this.getPlayer().getInventory().addItems(rewards);
    }
    
    /**
     * Claims the reward for completing every task in a group
     */
    public PlayerChangeInfo claimGroup(int groupId) {
        var group = GameData.getActivityTaskGroupDataTable().get(groupId);
        
        if (group == null || group.getActivityId() != this.getId()) {
            return null;
        }
        
        synchronized (this) {
            if (this.getCompletedGroups().contains(groupId)) {
                return null;
            }
            
            for (var quest : this.getQuests().values()) {
                var data = GameData.getActivityTaskDataTable().get(quest.getId());
                
                if (data != null && data.getActivityTaskGroupId() == groupId && !quest.isComplete()) {
                    return null;
                }
            }
            
            this.getCompletedGroups().add(groupId);
            this.save();
        }
        
        return this.getPlayer().getInventory().addItems(group.getRewards());
    }
    
    // Proto

    @Override
    public void encodeActivityMsg(ActivityMsg msg) {
        var proto = msg.getMutableTask();
        
        for (int id : this.getCompletedGroups()) {
            proto.addGroupIds(id);
        }
        
        var tasks = proto.getMutableActivityTasks();
        
        for (var quest : this.getQuests().values()) {
            tasks.addList(quest.toProto());
        }
    }

}
