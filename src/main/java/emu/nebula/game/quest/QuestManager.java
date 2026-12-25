package emu.nebula.game.quest;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;

import dev.morphia.annotations.Entity;
import dev.morphia.annotations.Id;
import emu.nebula.GameConstants;
import emu.nebula.Nebula;
import emu.nebula.data.GameData;
import emu.nebula.data.resources.GuideMissionChapterDef;
import emu.nebula.data.resources.StarTowerBookEventRewardDef;
import emu.nebula.data.resources.TourGuideQuestGroupDef;
import emu.nebula.data.resources.WorldClassDef;
import emu.nebula.database.GameDatabaseObject;
import emu.nebula.game.inventory.ItemParamMap;
import emu.nebula.game.player.Player;
import emu.nebula.game.player.PlayerChangeInfo;
import emu.nebula.game.player.PlayerManager;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.GuideMissionInfoOuterClass.GuideMissionChapter;
import emu.nebula.proto.GuideMissionInfoOuterClass.GuideMissionInfo;
import emu.nebula.proto.PlayerData.AssistInfo;
import emu.nebula.proto.PlayerData.PlayerInfo;
import emu.nebula.proto.Public.ItemTpl;
import emu.nebula.proto.Public.QuestState;
import emu.nebula.proto.QuestAssistGroupRewardReceive.AssistGroupRewardResp;
import emu.nebula.proto.QuestTourGuideRewardReceive.TourGuideQuestRewardResp;
import emu.nebula.proto.QuestTowerGuideGroupRewardReceive.TourGuideQuestGroupRewardResp;
import emu.nebula.util.Bitset;

import it.unimi.dsi.fastutil.ints.Int2IntMap;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;

import lombok.AccessLevel;
import lombok.Getter;

@Getter
@Entity(value = "quests", useDiscriminator = false)
public class QuestManager extends PlayerManager implements GameDatabaseObject {
    @Id
    private int uid;
    
    // Daily activity missions
    private IntSet claimedActiveIds;
    private IntSet claimedWeeklyIds;
    
    // Quests
    private Map<Long, GameQuest> list;
    
    // Level rewards
    private Bitset levelRewards;
    
    // Claimed daily rewards
    @Getter(AccessLevel.NONE) private boolean dailyShopReward;
    @Getter(AccessLevel.NONE) private boolean dailyMallReward;

    // Tour guide & assist quest group progress
    private int tourGuideQuestGroup;
    private Int2IntMap assistQuestGroups;
    
    @Deprecated // Morphia only
    public QuestManager() {
        
    }
    
    public QuestManager(Player player) {
        super(player);
        this.uid = player.getUid();
        this.claimedActiveIds = new IntOpenHashSet();
        this.claimedWeeklyIds = new IntOpenHashSet();
        this.list = new HashMap<>();
        this.levelRewards = new Bitset();
        this.assistQuestGroups = new Int2IntOpenHashMap();
        
        this.initStarTowerQuests();
        this.initStarTowerBookEventQuests();
        this.initGuideMissionQuests();
        this.initTourGuideQuests();
        this.initAssistQuests();
        this.initVampireQuests();
        
        this.resetDailyQuests(true);
        
        this.save();
    }
    
    public synchronized GameQuest getQuest(int type, int questId) {
        long key = ((long) type << 32) + questId;
        return this.list.get(key);
    }
    
    public synchronized GameQuest addQuest(GameQuest quest) {
        // Add to quest list
        this.list.put(quest.getKey(), quest);
        
        // Star Tower growth-node quests can complete retroactively if the player
        // already unlocked the required node(s) before the quest was added
        if (quest.getType() == QuestType.Tower) {
            var data = GameData.getStarTowerQuestDataTable().get(quest.getId());
            int cond = data != null ? data.getCompleteCond() : 0;
            
            if (cond == QuestCondition.TowerGrowthSpecificNote.getValue() || cond == QuestCondition.TowerGrowthWithSpecificNote.getValue()) {
                var manager = this.getPlayer().getStarTowerManager();
                int progress = 0;
                
                if (data.getParam1() != 0 && manager.hasGrowthNode(data.getParam1())) {
                    progress++;
                }
                
                if (data.getParam2() != 0 && manager.hasGrowthNode(data.getParam2())) {
                    progress++;
                }
                
                if (progress > 0) {
                    quest.setProgress(progress);
                }
            } else if (cond == QuestCondition.TowerBookWithSpecificEvent.getValue()) {
                this.syncStarTowerBookEventCountQuest(quest);
            }
        }
        
        // Return quest
        return quest;
    }
    
    public synchronized Collection<GameQuest> getQuests() {
        return this.getList().values();
    }
    
    public boolean hasDailyShopReward() {
        return !this.dailyShopReward;
    }
    
    public boolean hasDailyMallReward() {
        return !this.dailyMallReward;
    }
    
    public void saveLevelRewards() {
        Nebula.getGameDatabase().update(this, this.getUid(), "levelRewards", this.levelRewards);
    }
    
    public synchronized void resetDailyQuests(boolean resetWeekly) {
        // Reset daily quests
        for (var data : GameData.getDailyQuestDataTable()) {
            // Get quest
            var quest = getList().get(data.getQuestKey());
            
            if (quest == null) {
                quest = this.addQuest(new GameQuest(data));
            }
            
            // Reset progress
            quest.resetProgress();
            
            // Sync quest with player client
            this.syncQuest(quest);
        }
        
        // Reset weekly quests
        if (resetWeekly) {
            for (var data : GameData.getWeeklyQuestDataTable()) {
                // Get quest
                var quest = getList().get(data.getQuestKey());
                
                if (quest == null) {
                    quest = this.addQuest(new GameQuest(data));
                }
                
                // Reset progress
                quest.resetProgress();
                
                // Sync quest with player client
                this.syncQuest(quest);
            }
            
            // Reset weekly ids
            this.claimedWeeklyIds.clear();
        }
        
        // Reset activity
        this.claimedActiveIds.clear();
        
        // Reset daily shop rewards
        this.dailyShopReward = false;
        this.dailyMallReward = false;
        
        // Persist to database
        this.save();
    }

    public synchronized void trigger(int condition, int progress, int param1, int param2) {
        boolean guideMissionClaimable = false;

        // TODO optimize so we dont loop through every quest
        for (var entry : getList().entrySet()) {
            // Get quest from entry
            var quest = entry.getValue();
            
            // Skip completed quests
            if (quest.isComplete()) {
                continue;
            }
            
            // Star Tower quests use their own generated params and matching rules
            // TODO clean this code up to look nice
            if (quest.getType() == QuestType.Tower) {
                // Get quest data
                var data = GameData.getStarTowerQuestDataTable().get(quest.getId());
                if (data == null || data.getCompleteCond() != condition) {
                    continue;
                }
                
                // Check params
                if (!StarTowerQuestHelper.matches(data, param1, param2)) {
                    continue;
                }
                
                // Add progress
                if (!quest.addProgress(progress)) {
                    continue;
                }
            } else if (quest.getType() == QuestType.GuideMission
                    && quest.getCond() == 71
                    && condition == QuestCondition.LoginTotal.getValue()) {
                // GuideMission uses condition 71 for daily login
                if (!quest.addProgress(progress)) {
                    continue;
                }
            } else {
                // Now we try to trigger regular daily/weekly quests
                boolean result = quest.trigger(condition, progress, param1, param2);
                
                // Skip if quest progress wasn't changed
                if (!result) {
                    continue;
                }
            }
            
            // Sync quest with player client
            this.syncQuest(quest);

            if (quest.getType() == QuestType.GuideMission && quest.canClaim()) {
                guideMissionClaimable = true;
            }
            
            // Update in database
            Nebula.getGameDatabase().update(this, this.getUid(), "list." + entry.getKey(), quest);
        }

        if (guideMissionClaimable) {
            this.syncGuideMissionState(true);
        }
    }
    
    /**
     * Update this quest on the player client
     */
    public void syncQuest(GameQuest quest) {
        if (!getPlayer().hasSession()) {
            return;
        }
        
        getPlayer().addNextPackage(
            NetMsgId.quest_change_notify, 
            quest.toProto()
        );
    }
    
    // Star Tower quests
    
    /**
     * Adds all currently unlocked Star Tower quests.
     * Returns true if any quest was added or refreshed.
     */
    public synchronized boolean initStarTowerQuests() {
        boolean changed = false;
        
        for (var data : GameData.getStarTowerQuestDataTable()) {
            // Only add quests whose prerequisites have been claimed
            if (!StarTowerQuestHelper.isUnlocked(this, data)) {
                continue;
            }
            
            // Get existing quest
            var quest = this.getList().get(data.getQuestKey());
            
            if (quest == null) {
                quest = this.addQuest(new GameQuest(data));
                changed = true;
            } else if (quest.refreshData(data)) {
                changed = true;
            }
            
            // Book collection quests can complete retroactively
            if (this.syncStarTowerBookEventCountQuest(quest)) {
                changed = true;
            }
        }
        
        return changed;
    }
    
    /**
     * Adds quests that became available after a prerequisite was claimed.
     */
    public synchronized void unlockStarTowerQuests() {
        boolean changed = false;
        
        for (var data : GameData.getStarTowerQuestDataTable()) {
            // Skip quests that already exist
            if (this.getList().containsKey(data.getQuestKey())) {
                continue;
            }
            
            // Only add quests whose prerequisites have been claimed
            if (!StarTowerQuestHelper.isUnlocked(this, data)) {
                continue;
            }
            
            // Add quest and sync it with the client
            var quest = this.addQuest(new GameQuest(data));
            
            // Syncs quest with client
            this.syncQuest(quest);
            
            // Set changed flag
            changed = true;
        }
        
        // Persist new quests
        if (changed) {
            this.save();
        }
    }
    
    // Star Tower book events (anecdotes)
    
    /**
     * Returns the total number of anecdotes the player has collected.
     */
    public synchronized int getClaimedStarTowerBookEventCount() {
        int count = 0;
        
        for (var quest : this.getQuests()) {
            if (quest.getType() == QuestType.TowerEvent && quest.isClaimed()) {
                count++;
            }
        }
        
        return count;
    }
    
    /**
     * Syncs the progress of Star Tower book collection quests.
     */
    private boolean syncStarTowerBookEventCountQuest(GameQuest quest) {
        if (quest.getCond() != QuestCondition.TowerBookWithSpecificEvent.getValue()) {
            return false;
        }
        
        int progress = Math.min(this.getClaimedStarTowerBookEventCount(), quest.getMaxProgress());
        
        if (progress <= quest.getCurProgress()) {
            return false;
        }
        
        return quest.setProgress(progress);
    }
    
    /**
     * Adds all Star Tower book event rewards as quests.
     * Returns true if any quest was added or refreshed.
     */
    public synchronized boolean initStarTowerBookEventQuests() {
        boolean changed = false;
        
        for (var data : GameData.getStarTowerBookEventRewardDataTable()) {
            // Get existing quest
            var quest = this.getList().get(data.getQuestKey());
            
            if (quest == null) {
                quest = this.addQuest(new GameQuest(data));
                changed = true;
            } else if (quest.refreshData(data)) {
                changed = true;
            }
            
            // NPC affinity quests can complete retroactively
            if (this.syncStarTowerBookEventQuest(quest, data)) {
                changed = true;
            }
        }
        
        return changed;
    }
    
    /**
     * Syncs progress for book event quests that can be completed retroactively.
     */
    private boolean syncStarTowerBookEventQuest(GameQuest quest, StarTowerBookEventRewardDef data) {
        if (data.getCompleteCond() != QuestCondition.NpcAffinityWithSpecificLevel.getValue()) {
            return false;
        }
        
        var npc = this.getPlayer().getProgress().getTowerNpcs().get(quest.getParam());
        
        if (npc == null) {
            return false;
        }
        
        int progress = Math.min(npc.getLevel(), quest.getMaxProgress());
        
        if (progress <= quest.getCurProgress()) {
            return false;
        }
        
        return quest.setProgress(progress);
    }
    
    public synchronized PlayerChangeInfo receiveStarTowerBookEventReward(int questId) {
        // Get received quests
        var claimList = new ArrayList<GameQuest>();
        
        if (questId > 0) {
            // Claim specific quest
            var quest = this.getQuest(QuestType.TowerEvent, questId);
            
            if (quest != null && quest.canClaim()) {
                claimList.add(quest);
            }
        } else {
            // Claim all
            for (var quest : this.getQuests()) {
                if (quest.getType() != QuestType.TowerEvent) {
                    continue;
                }
                
                if (!quest.canClaim()) {
                    continue;
                }
                
                claimList.add(quest);
            }
        }
        
        // Sanity check
        if (claimList.isEmpty()) {
            return null;
        }
        
        // Create change info
        var change = new PlayerChangeInfo();
        var received = new IntArrayList();
        
        // Claim
        for (var quest : claimList) {
            // Get data
            var data = GameData.getStarTowerBookEventRewardDataTable().get(quest.getId());
            
            if (data != null) {
                // Add reward
                this.getPlayer().getInventory().addItem(data.getItemId(), data.getItemQty(), change);
            }
            
            // Set claimed
            quest.setClaimed(true);
            
            // Add received id
            received.add(quest.getId());
            
            // Update in database
            this.saveQuest(quest);
        }
        
        // Update Star Tower book collection quests
        this.trigger(QuestCondition.TowerBookWithSpecificEvent.getValue(), claimList.size(), 0, 0);
        
        // Set received ids as extra data
        change.setExtraData(received);
        
        // Success
        return change.setSuccess(true);
    }
    
    public synchronized PlayerChangeInfo receiveStarTowerQuestReward(int questId) {
        // Get received quests
        var claimList = new ArrayList<GameQuest>();
        
        if (questId > 0) {
            // Claim specific quest
            var quest = this.getQuest(QuestType.Tower, questId);
            
            if (quest != null && quest.canClaim()) {
                claimList.add(quest);
            }
        } else {
            // Claim all
            for (var quest : this.getQuests()) {
                if (quest.getType() != QuestType.Tower) {
                    continue;
                }
                
                if (!quest.canClaim()) {
                    continue;
                }
                
                claimList.add(quest);
            }
        }
        
        // Sanity check
        if (claimList.isEmpty()) {
            return null;
        }
        
        // Create change info
        var change = new PlayerChangeInfo();
        
        // Claim
        for (var quest : claimList) {
            // Get data
            var data = GameData.getStarTowerQuestDataTable().get(quest.getId());
            
            if (data != null) {
                // Add rewards
                this.getPlayer().getInventory().addItems(data.getRewards(), change);
            }
            
            // Set claimed
            quest.setClaimed(true);
            
            // Update in database
            this.saveQuest(quest);
        }
        
        // Unlock newly available quests
        this.unlockStarTowerQuests();
        
        // Success
        return change.setSuccess(true);
    }
    
    // Daily quests
    
    public synchronized int getDailyActivity() {
        int activity = 0;
        
        for (var quest : this.getQuests()) {
            if (quest.getType() != QuestType.Daily) {
                continue;
            }
            
            if (!quest.isClaimed()) {
                continue;
            }
            
            var data = GameData.getDailyQuestDataTable().get(quest.getId());
            if (data == null) continue;
            
            activity += data.getActive();
        }
        
        return activity;
    }
    
    public PlayerChangeInfo receiveDailyQuestReward(int questId) {
        // Get received quests
        var claimList = new ArrayList<GameQuest>();
        
        if (questId > 0) {
            // Claim specific quest
            var quest = this.getQuest(QuestType.Daily, questId);
            
            if (quest != null && !quest.isClaimed()) {
                claimList.add(quest);
            }
        } else {
            // Claim all
            for (var quest : this.getQuests()) {
                if (quest.getType() != QuestType.Daily) {
                    continue;
                }
                
                if (!quest.canClaim()) {
                    continue;
                }
                
                claimList.add(quest);
            }
        }
        
        // Sanity check
        if (claimList.isEmpty()) {
            return null;
        }

        // Create change info
        var change = new PlayerChangeInfo();
        
        // Claim
        for (var quest : claimList) {
            // Get data
            var data = GameData.getDailyQuestDataTable().get(quest.getId());
            if (data != null) {
                // Add reward data
                this.getPlayer().getInventory().addItem(data.getItemTid(), data.getItemQty(), change);
            }
            
            // Set claimed
            quest.setClaimed(true);
            
            // Update in database
            this.saveQuest(quest);
        }
        
        // Trigger quest
        this.getPlayer().trigger(QuestCondition.QuestWithSpecificType, claimList.size(), QuestType.Daily);
        
        // Success
        return change.setSuccess(true);
    }
    
    public PlayerChangeInfo claimDailyActiveRewards() {
        // Init
        var claimList = new IntArrayList();
        var rewards = new ItemParamMap();
        
        int activity = this.getDailyActivity();
        
        // Get claimable 
        for (var data : GameData.getDailyQuestActiveDataTable()) {
            if (this.getClaimedActiveIds().contains(data.getId())) {
                continue;
            }
            
            if (activity >= data.getActive()) {
                // Add rewards
                rewards.add(data.getRewards());
                
                // Add to claimed activity list
                claimList.add(data.getId());
            }
        }
        
        // Sanity check
        if (claimList.isEmpty()) {
            return null;
        }
        
        // Add rewards
        var change = this.getPlayer().getInventory().addItems(rewards);
        
        // Set claimed list
        change.setExtraData(claimList);
        
        // Update in database
        this.getClaimedActiveIds().addAll(claimList);
        Nebula.getGameDatabase().update(this, this.getUid(), "claimedActiveIds", this.getClaimedActiveIds());
        
        // Success
        return change.setSuccess(true);
    }
    
    // Weekly quests
    
    public synchronized int getWeeklyActivity() {
        int activity = 0;
        
        for (var quest : getQuests()) {
            if (quest.getType() != QuestType.Weekly) {
                continue;
            }
            
            if (!quest.isClaimed()) {
                continue;
            }
            
            var data = GameData.getWeeklyQuestDataTable().get(quest.getId());
            if (data == null) continue;
            
            activity += data.getActive();
        }
        
        return activity;
    }
    
    public PlayerChangeInfo receiveWeeklyQuestReward(int questId) {
        // Get received quests
        var claimList = new ArrayList<GameQuest>();
        
        if (questId > 0) {
            // Claim specific quest
            var quest = this.getQuest(QuestType.Weekly, questId);
            
            if (quest != null && !quest.isClaimed()) {
                claimList.add(quest);
            }
        } else {
            // Claim all
            for (var quest : this.getQuests()) {
                if (quest.getType() != QuestType.Weekly) {
                    continue;
                }
                
                if (!quest.canClaim()) {
                    continue;
                }
                
                claimList.add(quest);
            }
        }
        
        // Sanity check
        if (claimList.isEmpty()) {
            return null;
        }

        // Create change info
        var change = new PlayerChangeInfo();
        
        // Claim
        for (var quest : claimList) {
            // Get data
            var data = GameData.getWeeklyQuestDataTable().get(quest.getId());
            if (data != null) {
                // Add reward data
                this.getPlayer().getInventory().addItem(data.getItemTid(), data.getItemQty(), change);
            }
            
            // Set claimed
            quest.setClaimed(true);
            
            // Update in database
            this.saveQuest(quest);
        }
        
        // Trigger quest
        this.getPlayer().trigger(QuestCondition.QuestWithSpecificType, claimList.size(), QuestType.Weekly);
        
        // Success
        return change.setSuccess(true);
    }
    
    public PlayerChangeInfo claimWeeklyActiveRewards() {
        // Init
        var claimList = new IntArrayList();
        var rewards = new ItemParamMap();
        
        int activity = this.getWeeklyActivity();
        
        // Get claimable 
        for (var data : GameData.getWeeklyQuestActiveDataTable()) {
            if (this.getClaimedWeeklyIds().contains(data.getId())) {
                continue;
            }
            
            if (activity >= data.getActive()) {
                // Add rewards
                rewards.add(data.getRewards());
                
                // Add to claimed activity list
                claimList.add(data.getId());
            }
        }
        
        // Sanity check
        if (claimList.isEmpty()) {
            return null;
        }
        
        // Add rewards
        var change = this.getPlayer().getInventory().addItems(rewards);
        
        // Set claimed list
        change.setExtraData(claimList);
        
        // Update in database
        this.getClaimedWeeklyIds().addAll(claimList);
        Nebula.getGameDatabase().update(this, this.getUid(), "claimedWeeklyIds", this.getClaimedWeeklyIds());
        
        // Success
        return change.setSuccess(true);
    }
    
    // World level rewards
    
    public PlayerChangeInfo receiveWorldClassReward(int id) {
        // Get rewards we want to claim
        var claimList = new ArrayList<WorldClassDef>();
        
        if (id > 0) {
            // Claim specific level reward
            if (this.getLevelRewards().isSet(id)) {
                var data = GameData.getWorldClassDataTable().get(id);
                if (data != null) {
                    claimList.add(data);
                }
            }
        } else {
            // Claim all
            for (var data : GameData.getWorldClassDataTable()) {
                if (this.getLevelRewards().isSet(data.getId())) {
                    claimList.add(data);
                }
            }
        }
        
        // Sanity check
        if (claimList.isEmpty()) {
            return null;
        }
        
        // Claim
        var rewards = new ItemParamMap();
        
        for (var data : claimList) {
            // Add rewards
            rewards.add(data.getRewards());
            
            // Unset level rewards
            this.getLevelRewards().unsetBit(data.getId());
        }
        
        // Add to inventory
        var change = this.getPlayer().getInventory().addItems(rewards);
        
        // Save to db
        this.saveLevelRewards();
        
        // Success
        return change.setSuccess(true);
    }
    
    // Daily rewards
    
    public PlayerChangeInfo claimDailyShopGift() {
        // Sanity check
        if (!this.hasDailyShopReward()) {
            return null;
        }
        
        // Daily shop reward
        var reward = GameConstants.DAILY_SHOP_GIFTS.next();
        var change = this.getPlayer().getInventory().addItem(reward.getId(), reward.getCount());
        
        // Set and update in database
        this.dailyShopReward = true;
        Nebula.getGameDatabase().update(this, this.getUid(), "dailyShopReward", this.dailyShopReward);
        
        // Trigger quest
        this.getPlayer().trigger(QuestCondition.DailyShopReceiveShopTotal, 1);
        
        // Success
        return change.setSuccess(true);
    }
    
    public PlayerChangeInfo claimDailyMallGift() {
        // Sanity check
        if (!this.hasDailyMallReward()) {
            return null;
        }
        
        // Daily mall reward
        var rewards = GameConstants.DAILY_MALL_GIFTS.next();
        var change = this.getPlayer().getInventory().addItems(rewards);
        
        // Set and update in database
        this.dailyMallReward = true;
        Nebula.getGameDatabase().update(this, this.getUid(), "dailyMallReward", this.dailyMallReward);
        
        // Trigger quest
        this.getPlayer().trigger(QuestCondition.DailyShopReceiveShopTotal, 1);
        
        // Success
        return change.setSuccess(true);
    }
    
    // Database
    
    @Override
    public void onLoad() {
        boolean shouldSave = false;
        
        // Fix missing weekly quests
        if (this.claimedWeeklyIds == null) {
            this.claimedWeeklyIds = new IntOpenHashSet();
            shouldSave = true;
        }

        if (this.assistQuestGroups == null) {
            this.assistQuestGroups = new Int2IntOpenHashMap();
            shouldSave = true;
        }
        
        // Fix quest lists
        if (this.getList() == null) {
            // Create quest list
            this.list = new HashMap<>();
            
            // Add missing Star Tower quests and refresh their condition data
            // We do not need to save here because QuestManager::resetDailyQuests will save to the database
            this.initStarTowerQuests();
            this.initStarTowerBookEventQuests();
            this.initGuideMissionQuests();
            this.initTourGuideQuests();
            this.initAssistQuests();
            this.initVampireQuests();
            
            // Reset daily quests
            this.resetDailyQuests(true);
            
            // QuestManager::resetDailyQuests will save to the database, so we dont need to set the shouldSave flag
            shouldSave = false;
        } else {
            // Add missing Star Tower quests and refresh their condition data
            boolean changed = this.initStarTowerQuests();
            
            if (this.initStarTowerBookEventQuests()) {
                changed = true;
            }

            if (this.initGuideMissionQuests()) {
                changed = true;
            }

            if (this.initTourGuideQuests()) {
                changed = true;
            }

            if (this.initAssistQuests()) {
                changed = true;
            }

            if (this.initVampireQuests()) {
                changed = true;
            }
            
            if (changed) {
                shouldSave = true;
            }
        }
        
        // Save to database
        if (shouldSave) {
            this.save();
        }
    }
    
    // Guide Missions

    /**
     * Adds any missing guide mission quests and syncs completed stories retroactively.
     */
    public synchronized boolean initGuideMissionQuests() {
        boolean changed = false;

        for (var data : GameData.getGuideMissionQuestDataTable()) {
            var quest = this.getList().get(data.getQuestKey());

            if (quest == null) {
                quest = this.addQuest(new GameQuest(data));
                changed = true;
            } else if (quest.refreshData(data)) {
                changed = true;
            }

            if (!quest.isComplete()
                    && quest.getCond() == QuestCondition.StoryClear.getValue()
                    && this.getPlayer().getStoryManager() != null
                    && this.getPlayer().getStoryManager().getCompletedStories().contains(quest.getParam())) {
                if (quest.setProgress(quest.getMaxProgress())) {
                    changed = true;
                }
            }
        }

        return changed;
    }

    private boolean hasClaimableGuideMission() {
        for (var data : GameData.getGuideMissionQuestDataTable()) {
            var quest = this.getList().get(data.getQuestKey());
            if (quest != null && quest.canClaim()) {
                return true;
            }
        }
        return false;
    }

    private void syncGuideMissionState(boolean hasNew) {
        if (!getPlayer().hasSession()) {
            return;
        }

        getPlayer().addNextPackage(
            NetMsgId.guide_mission_state_notify,
            QuestState.newInstance()
                .setTypeValue(QuestType.GuideMission)
                .setNew(hasNew)
        );
    }

    public synchronized GuideMissionInfo getGuideMissionInfoProto() {
        if (this.initGuideMissionQuests()) {
            this.save();
        }

        var info = GuideMissionInfo.newInstance();
        var chapters = new ArrayList<GuideMissionChapterDef>(GameData.getGuideMissionChapterDataTable().values());
        chapters.sort(Comparator.comparingInt(GuideMissionChapterDef::getId));

        var chapterProtos = new Int2ObjectOpenHashMap<GuideMissionChapter>(chapters.size());
        var chapterCounts = new Int2IntOpenHashMap(chapters.size());
        var chapterClaimed = new Int2IntOpenHashMap(chapters.size());

        for (var chapter : chapters) {
            chapterProtos.put(chapter.getId(), GuideMissionChapter.newInstance()
                    .setId(chapter.getId())
                    .setUnlockTime(chapter.getUnlockTimestamp()));
        }

        for (var data : GameData.getGuideMissionQuestDataTable()) {
            var group = GameData.getGuideMissionQuestGroupDataTable().get(data.getGroupId());
            if (group == null) {
                continue;
            }

            var chapterProto = chapterProtos.get(group.getChapterId());
            var quest = this.getList().get(data.getQuestKey());
            if (chapterProto == null || quest == null) {
                continue;
            }

            chapterProto.getMutableQuests().addList(quest.toProto());
            chapterCounts.addTo(group.getChapterId(), 1);
            if (quest.isClaimed()) {
                chapterClaimed.addTo(group.getChapterId(), 1);
            }
        }

        for (var chapter : chapters) {
            int id = chapter.getId();
            int count = chapterCounts.get(id);
            var chapterProto = chapterProtos.get(id);
            chapterProto.setDone(count > 0 && chapterClaimed.get(id) == count);
            info.addChapters(chapterProto);
        }

        return info;
    }

    public PlayerChangeInfo claimGuideMissionReward(int questId, boolean group) {
        var targetDef = GameData.getGuideMissionQuestDataTable().get(questId);
        if (targetDef == null) {
            return null;
        }

        var rewards = new ItemParamMap();

        synchronized (this) {
            if (group) {
                boolean claimed = false;

                for (var def : GameData.getGuideMissionQuestDataTable()) {
                    if (def.getGroupId() != targetDef.getGroupId()) {
                        continue;
                    }

                    var quest = this.getList().get(def.getQuestKey());
                    if (quest == null || !quest.canClaim()) {
                        continue;
                    }

                    quest.setClaimed(true);
                    rewards.add(def.getRewards());
                    this.syncQuest(quest);
                    claimed = true;
                }

                if (!claimed) {
                    return null;
                }

                this.save();
            } else {
                var quest = this.getList().get(targetDef.getQuestKey());
                if (quest == null || !quest.canClaim()) {
                    return null;
                }

                quest.setClaimed(true);
                rewards.add(targetDef.getRewards());
                this.syncQuest(quest);
                this.saveQuest(quest);
            }

            this.syncGuideMissionState(this.hasClaimableGuideMission());
        }

        return this.getPlayer().getInventory().addItems(rewards);
    }

    // Tour Guide & Assist Quests

    public synchronized boolean initTourGuideQuests() {
        boolean changed = false;

        for (var data : GameData.getTourGuideQuestDataTable()) {
            var quest = this.getList().get(data.getQuestKey());
            if (quest == null) {
                quest = this.addQuest(new GameQuest(data));
                // shortcut: TourGuideQuest.json lacks CompleteCond; wire triggers when custom param defs are added
                quest.setProgress(1);
                changed = true;
            }
        }

        return changed;
    }

    public synchronized boolean initAssistQuests() {
        boolean changed = false;

        for (var data : GameData.getAssistQuestDataTable()) {
            var quest = this.getList().get(data.getQuestKey());
            if (quest == null) {
                quest = this.addQuest(new GameQuest(data));
                // shortcut: AssistQuest.json lacks CompleteCond; wire triggers when custom param defs are added
                quest.setProgress(1);
                changed = true;
            }
        }

        return changed;
    }

    private TourGuideQuestGroupDef findTourGuideGroupByOrder(int order) {
        for (var group : GameData.getTourGuideQuestGroupDataTable()) {
            if (group.getOrder() == order) {
                return group;
            }
        }
        return null;
    }

    public synchronized TourGuideQuestRewardResp claimTourGuideQuestReward(int questId) {
        var curGroup = this.findTourGuideGroupByOrder(this.tourGuideQuestGroup + 1);
        if (curGroup == null) {
            return null;
        }

        var rewards = new ItemParamMap();
        boolean claimedAny = false;

        if (questId == 0) {
            for (var def : GameData.getTourGuideQuestDataTable()) {
                if (def.getOrder() != curGroup.getId()) {
                    continue;
                }
                var quest = this.getList().get(def.getQuestKey());
                if (quest != null && quest.canClaim()) {
                    quest.setClaimed(true);
                    this.saveQuest(quest);
                    rewards.add(def.getRewards());
                    claimedAny = true;
                }
            }
        } else {
            var def = GameData.getTourGuideQuestDataTable().get(questId);
            if (def == null || def.getOrder() != curGroup.getId()) {
                return null;
            }
            var quest = this.getList().get(def.getQuestKey());
            if (quest == null || !quest.canClaim()) {
                return null;
            }
            quest.setClaimed(true);
            this.saveQuest(quest);
            rewards.add(def.getRewards());
            claimedAny = true;
        }

        if (!claimedAny) {
            return null;
        }

        var change = this.getPlayer().getInventory().addItems(rewards);
        var resp = TourGuideQuestRewardResp.newInstance().setChange(change.toProto());
        for (var entry : rewards.entries()) {
            resp.addRewards(ItemTpl.newInstance().setTid(entry.getIntKey()).setQty(entry.getIntValue()));
        }
        return resp;
    }

    public synchronized TourGuideQuestGroupRewardResp claimTourGuideGroupReward() {
        var curGroup = this.findTourGuideGroupByOrder(this.tourGuideQuestGroup + 1);
        if (curGroup == null) {
            return null;
        }

        for (var def : GameData.getTourGuideQuestDataTable()) {
            if (def.getOrder() != curGroup.getId()) {
                continue;
            }
            var quest = this.getList().get(def.getQuestKey());
            if (quest == null || !quest.isClaimed()) {
                return null;
            }
        }

        this.tourGuideQuestGroup++;
        Nebula.getGameDatabase().update(this, this.getUid(), "tourGuideQuestGroup", this.tourGuideQuestGroup);

        var change = this.getPlayer().getInventory().addItems(curGroup.getRewards());
        var resp = TourGuideQuestGroupRewardResp.newInstance().setChange(change.toProto());
        for (var entry : curGroup.getRewards().entries()) {
            resp.addRewards(ItemTpl.newInstance().setTid(entry.getIntKey()).setQty(entry.getIntValue()));
        }
        return resp;
    }

    public synchronized PlayerChangeInfo claimAssistQuestReward(int groupId, int questId) {
        var rewards = new ItemParamMap();
        boolean claimedAny = false;

        if (questId == 0 && groupId != 0) {
            for (var def : GameData.getAssistQuestDataTable()) {
                if (def.getQuestGroup() != groupId) {
                    continue;
                }
                var quest = this.getList().get(def.getQuestKey());
                if (quest != null && quest.canClaim()) {
                    quest.setClaimed(true);
                    this.saveQuest(quest);
                    rewards.add(def.getRewards());
                    claimedAny = true;
                }
            }
        } else if (questId != 0) {
            var def = GameData.getAssistQuestDataTable().get(questId);
            if (def == null) {
                return null;
            }
            var quest = this.getList().get(def.getQuestKey());
            if (quest == null || !quest.canClaim()) {
                return null;
            }
            quest.setClaimed(true);
            this.saveQuest(quest);
            rewards.add(def.getRewards());
            claimedAny = true;
        }

        if (!claimedAny) {
            return null;
        }

        return this.getPlayer().getInventory().addItems(rewards);
    }

    public synchronized AssistGroupRewardResp claimAssistGroupReward(int groupId) {
        var def = GameData.getAssistQuestGroupDataTable().get(groupId);
        if (def == null) {
            return null;
        }

        if (this.assistQuestGroups == null) {
            this.assistQuestGroups = new Int2IntOpenHashMap();
        }

        int lastClaimed = this.assistQuestGroups.get(def.getAttributeId());
        if (lastClaimed >= groupId) {
            return null;
        }
        if (def.getPreGroup() > 0 && lastClaimed != def.getPreGroup()) {
            return null;
        }

        for (var q : GameData.getAssistQuestDataTable()) {
            if (q.getQuestGroup() != groupId) {
                continue;
            }
            var quest = this.getList().get(q.getQuestKey());
            if (quest == null || !quest.isClaimed()) {
                return null;
            }
        }

        this.assistQuestGroups.put(def.getAttributeId(), groupId);
        Nebula.getGameDatabase().update(this, this.getUid(), "assistQuestGroups." + def.getAttributeId(), groupId);

        // shortcut: ShowBuildId StarTowerBuildInfo grant on groups 1005/2005 omitted; client handles null BuildInfo
        var change = this.getPlayer().getInventory().addItems(def.getRewards());
        return AssistGroupRewardResp.newInstance().setChange(change.toProto());
    }

    public synchronized boolean initVampireQuests() {
        boolean changed = false;
        for (var data : GameData.getVampireSurvivorQuestDataTable()) {
            if (!this.getList().containsKey(data.getQuestKey())) {
                this.addQuest(new GameQuest(data));
                changed = true;
            }
        }
        return changed;
    }

    public synchronized void updateVampireQuests(int levelId, boolean isWin, int score, boolean isSeason) {
        boolean changed = false;
        for (var quest : this.getList().values()) {
            if (quest.getType() != QuestType.VampireSurvivorNormal && quest.getType() != QuestType.VampireSurvivorSeason) {
                continue;
            }
            boolean updated = switch (quest.getCond()) {
                case 77 -> isWin && quest.getParam() == levelId && quest.setProgress(1);
                case 76 -> quest.getParam() == levelId && score > quest.getCurProgress() && quest.setProgress(score);
                // shortcut: accumulates season score across runs without season-reset rotation, upgrade when VampireRankSeason rotation is implemented
                case 75 -> isSeason && score > 0 && quest.addProgress(score);
                default -> false;
            };
            if (updated) {
                this.syncQuest(quest);
                changed = true;
            }
        }
        if (changed) {
            this.save();
        }
    }

    public synchronized PlayerChangeInfo claimVampireQuests(int wireQuestType, int[] questIds) {
        int questType = switch (wireQuestType) {
            case 1 -> QuestType.VampireSurvivorNormal;
            case 2 -> QuestType.VampireSurvivorSeason;
            default -> -1;
        };
        if (questType == -1 || questIds == null || questIds.length == 0) {
            return null;
        }

        var rewards = new ItemParamMap();
        boolean claimedAny = false;
        for (int questId : questIds) {
            var quest = this.getQuest(questType, questId);
            var def = GameData.getVampireSurvivorQuestDataTable().get(questId);
            if (quest != null && def != null && quest.canClaim()) {
                quest.setClaimed(true);
                def.addRewards(rewards);
                claimedAny = true;
            }
        }

        if (!claimedAny) {
            return null;
        }

        this.save();
        return this.getPlayer().getInventory().addItems(rewards).setSuccess(true);
    }

    /**
     * Persists a single quest to the database
     */
    public void saveQuest(GameQuest quest) {
        Nebula.getGameDatabase().update(this, this.getUid(), "list." + quest.getKey(), quest);
    }
    
    // Serialization
    
    public void encodePlayerInfo(PlayerInfo proto) {
        // Quests proto
        var quests = proto.getMutableQuests();
        
        for (var quest : this.getQuests()) {
            quests.addList(quest.toProto());
        }
        
        // Set claimed activity ids
        for (int id : this.getClaimedActiveIds()) {
            proto.addDailyActiveIds(id);
        }
        
        for (int id : this.getClaimedWeeklyIds()) {
            proto.addWeeklyActiveIds(id);
        }
        
        // Set world level rewards
        proto.getMutableState()
            .getMutableWorldClassReward()
            .setFlag(this.getLevelRewards().toBigEndianByteArray());
        
        // Tour guide & assist group progress
        proto.setTourGuideQuestGroup(this.tourGuideQuestGroup);
        if (this.assistQuestGroups != null) {
            for (var entry : this.assistQuestGroups.int2IntEntrySet()) {
                proto.addAssists(AssistInfo.newInstance()
                        .setAttribute(entry.getIntKey())
                        .setGroup(entry.getIntValue()));
            }
        }
    }
}
