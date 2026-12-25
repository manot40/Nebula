package emu.nebula.game.activity.type;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import dev.morphia.annotations.Entity;
import emu.nebula.Nebula;
import emu.nebula.data.GameData;
import emu.nebula.data.resources.ActivityDef;
import emu.nebula.data.resources.TravelerDuelChallengeControlDef;
import emu.nebula.data.resources.TravelerDuelFansLevelDef;
import emu.nebula.game.activity.ActivityManager;
import emu.nebula.game.activity.GameActivity;
import emu.nebula.game.inventory.ItemParamMap;
import emu.nebula.game.mail.GameMail;
import emu.nebula.game.quest.QuestCondition;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.ActivityDetail.ActivityMsg;
import emu.nebula.proto.ActivityTrekkerVersusIdleRewardReceive.ActivityTrekkerVersusIdleRewardReceiveResp;
import emu.nebula.proto.ActivityTrekkerVersusRankBoost.ActivityTrekkerVersusRankBoostResp;
import emu.nebula.proto.ActivityTrekkerVersusRewardReceive.ActivityTrekkerVersusRewardReceiveResp;
import emu.nebula.proto.ActivityTrekkerVersusScheduleRewardReceive.ActivityTrekkerVersusScheduleRewardReceiveResp;
import emu.nebula.proto.Public.ActivityQuest;
import emu.nebula.proto.Public.ActivityTrekkerVersus.HistoryResult;
import emu.nebula.proto.Public.BuildType;
import emu.nebula.proto.Public.ItemInfo;
import emu.nebula.proto.Public.QuestProgress;
import emu.nebula.proto.Public.TrekkerVersusShow;
import emu.nebula.proto.Public.TrekkerVersusShow.IdleValue;
import emu.nebula.proto.Public.UseBuild;
import emu.nebula.util.Utils;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.ints.IntSets;

import lombok.Getter;
import lombok.Setter;
import us.hebi.quickbuf.RepeatedInt;
import us.hebi.quickbuf.RepeatedMessage;

@Getter
@Entity
public class TrekkerVersusActivity extends GameActivity {
    private static final long INIT_HOT_VALUE = 100000L;
    private static final long RIVAL_HOT_VALUE_PER_MINUTE = 2000L; // Middle of the 1000-3000 range in the client config
    private static final long MAX_IDLE_SECONDS = 48L * 3600L;
    private static final long PRIVATE_SERVER_HOT_VALUE_MULTIPLIER = 1000L;

    private long startDay;
    private int level;
    private int exp;
    private long buildId;
    private int buildType;
    private int difficult;
    private long idleTime;
    private long selfHotValue;
    private List<Long> duelHotValues = new ArrayList<>(); // Our hot value at the end of each finished day
    private IntSet hotValueRewardIds = new IntOpenHashSet();
    private IntSet duelRewardIds = new IntOpenHashSet();
    private int titleLevel; // Level of the last title we mailed
    private Map<Integer, TrekkerVersusQuest> quests = new HashMap<>();

    // Affixes of the run in progress
    private transient IntSet pendingAffixIds;

    @Deprecated // Morphia only
    public TrekkerVersusActivity() {

    }

    public TrekkerVersusActivity(ActivityManager manager, ActivityDef data) {
        super(manager, data);
        this.startDay = Utils.getResetEpochDay();
        this.level = 1;
        this.buildType = BuildType.Formal_VALUE;
        this.selfHotValue = INIT_HOT_VALUE;

        var control = this.getControl();
        if (control == null) {
            return;
        }

        for (var def : GameData.getTravelerDuelChallengeQuestDataTable()) {
            if (def.getGroupId() == control.getQuestGroupId()) {
                this.quests.put(def.getId(), new TrekkerVersusQuest(def.getId()));
            }
        }
    }

    private TravelerDuelChallengeControlDef getControl() {
        return GameData.getTravelerDuelChallengeControlDataTable().get(this.getId());
    }

    // Popularity duel: one rival per day, decided when the day ends

    private int getDuelDays() {
        var control = this.getControl();
        return control == null ? 0 : (int) GameData.getTravelerDuelTargetDataTable().stream()
                .filter(target -> target.getGroupId() == control.getTargetGroupId())
                .count();
    }

    private int getDayNum() {
        return (int) Math.min(Utils.getResetEpochDay() - this.startDay + 1, this.getDuelDays());
    }

    private int getDuelTargetId(int day) {
        return this.getControl().getTargetGroupId() * 100 + day;
    }

    /**
     * Rival's hot value at the end of the day, or right now if the day is still running
     */
    private long getRivalHotValue(int day) {
        long start = Utils.getResetTimeSecondsByEpochDay(this.startDay);
        long end = Utils.getResetTimeSecondsByEpochDay(this.startDay + day);
        long time = Math.min(Nebula.getCurrentServerTime(), end);

        return INIT_HOT_VALUE + (time - start) / 60 * RIVAL_HOT_VALUE_PER_MINUTE;
    }

    /**
     * Records our hot value for every day that has ended. Must be called before changing or showing it.
     */
    private void updateDuels() {
        long today = Utils.getResetEpochDay();

        // Events saved before duels were added
        if (this.startDay == 0) {
            this.startDay = today;
            this.save();
        }

        long finished = Math.min(today - this.startDay, this.getDuelDays());
        while (this.duelHotValues.size() < finished) {
            this.duelHotValues.add(this.selfHotValue);
        }
    }

    public boolean apply(UseBuild useBuild, RepeatedInt affixes) {
        // Trial builds are not saved on the server
        if (useBuild.getTypeValue() != BuildType.Trial_VALUE
                && this.getPlayer().getStarTowerManager().getBuildById(useBuild.getBuildId()) == null) {
            return false;
        }

        this.buildId = useBuild.getBuildId();
        this.buildType = useBuild.getTypeValue() > 0 ? useBuild.getTypeValue() : BuildType.Formal_VALUE;
        this.pendingAffixIds = new IntOpenHashSet(affixes.toArray());

        return true;
    }

    public void settle(boolean passed) {
        if (this.pendingAffixIds == null) {
            return;
        }

        if (passed) {
            int runDifficulty = 0;
            for (int affixId : this.pendingAffixIds) {
                var affix = GameData.getTravelerDuelChallengeAffixDataTable().get(affixId);
                if (affix != null) {
                    runDifficulty += affix.getDifficulty();
                }
            }

            this.difficult = Math.max(this.difficult, runDifficulty);
            if (this.idleTime == 0) {
                this.idleTime = Nebula.getCurrentServerTime();
            }

            this.evaluateQuests(this.pendingAffixIds, runDifficulty);
            this.save();
        }

        this.pendingAffixIds = null;
    }

    /**
     * @param runDifficulty Difficulty of the cleared run, or -1 if no run was cleared
     */
    private void evaluateQuests(IntSet runAffixes, int runDifficulty) {
        for (var quest : this.quests.values()) {
            var def = GameData.getTravelerDuelChallengeQuestDataTable().get(quest.getId());
            if (quest.isComplete() || def == null || def.getCondParams().length < 2) {
                continue;
            }

            int[] params = def.getCondParams();
            var cond = QuestCondition.getByValue(def.getCompleteCond());

            boolean completed = switch (cond) {
                case TrekkerVersusClearWithSpecificAffix -> Arrays.stream(params).skip(1).allMatch(runAffixes::contains);
                case TrekkerVersusClearWithSpecificDifficultyAndTotal -> runDifficulty >= params[1];
                case TrekkerVersusFansWithSpecificLevel -> this.level >= params[1];
                case null, default -> false;
            };

            if (completed) {
                quest.setCurProgress(quest.getMaxProgress());
                this.getPlayer().addNextPackage(
                        NetMsgId.activity_quest_change_notify,
                        quest.toProto(this.getId())
                );
            }
        }
    }

    /**
     * Returns the unclaimed idle item counts, ordered by HotValueItemType
     */
    private int[] computeIdleValues() {
        var idleDef = GameData.getTravelerDuelIdleRewardsDataTable().get(Math.min(this.difficult, 100));

        // Idle time only starts after the first clear
        if (this.idleTime == 0 || idleDef == null) {
            return new int[3];
        }

        long elapsed = Math.min(Nebula.getCurrentServerTime() - this.idleTime, MAX_IDLE_SECONDS);
        int hours = (int) Math.max(elapsed / 3600L, 0);

        return new int[] {
                hours * idleDef.getTypeAValue(),
                hours * idleDef.getTypeBValue(),
                hours * idleDef.getTypeCValue()
        };
    }

    public ActivityTrekkerVersusIdleRewardReceiveResp claimIdleRewards() {
        if (this.idleTime == 0) {
            return null;
        }

        int[] counts = this.computeIdleValues();
        var rewards = new ItemParamMap();
        for (var def : GameData.getTravelerDuelHotValueItemDataTable()) {
            rewards.add(def.getId(), counts[def.getHotValueItemType() - 1]);
        }

        var change = this.getPlayer().getInventory().addItems(rewards);

        this.idleTime = Nebula.getCurrentServerTime();
        this.save();

        var rsp = ActivityTrekkerVersusIdleRewardReceiveResp.newInstance()
                .setChange(change.toProto())
                .setIdleTime(this.idleTime);

        rewards.toItemTemplateStream().forEach(rsp::addAwardItems);

        return rsp;
    }

    public ActivityTrekkerVersusRankBoostResp rankBoost(RepeatedMessage<ItemInfo> items) {
        var control = this.getControl();
        var cost = ItemParamMap.fromItemInfos(items);

        if (control == null || cost.isEmpty() || !this.getPlayer().getInventory().hasItems(cost)) {
            return null;
        }

        int addExp = 0;
        long addHot = 0;

        for (var entry : cost.entries()) {
            var itemDef = GameData.getTravelerDuelHotValueItemDataTable().get(entry.getIntKey());
            if (itemDef == null) {
                return null;
            }
            addExp += entry.getIntValue() * itemDef.getAddExp();
            addHot += entry.getIntValue() * itemDef.getAddHotValue() * PRIVATE_SERVER_HOT_VALUE_MULTIPLIER;
        }

        var change = this.getPlayer().getInventory().removeItems(cost);

        this.updateDuels();
        this.exp += addExp;
        this.selfHotValue += addHot;

        var nextLevel = this.getNextFansLevel(control);
        while (nextLevel != null && this.exp >= nextLevel.getNeedExp()) {
            this.exp -= nextLevel.getNeedExp();
            this.level++;
            nextLevel = this.getNextFansLevel(control);
        }

        this.evaluateQuests(IntSets.EMPTY_SET, -1);
        this.save();

        return ActivityTrekkerVersusRankBoostResp.newInstance()
                .setLevel(this.level)
                .setExp(this.exp)
                .setSelfHotValue(this.selfHotValue)
                .setRivalHotValue(this.getRivalHotValue(this.getDayNum()))
                .setChange(change.toProto());
    }

    private TravelerDuelFansLevelDef getNextFansLevel(TravelerDuelChallengeControlDef control) {
        return GameData.getTravelerDuelFansLevelDataTable().get(control.getFansLevelGroupId() * 100 + this.level + 1);
    }

    public ActivityTrekkerVersusRewardReceiveResp claimQuestReward(int questOrActivityId) {
        boolean claimAll = questOrActivityId == 0 || questOrActivityId == this.getId();
        var rewards = new ItemParamMap();
        boolean claimedAny = false;

        for (var quest : this.quests.values()) {
            if (!claimAll && quest.getId() != questOrActivityId) {
                continue;
            }
            if (!quest.isComplete() || quest.isClaimed()) {
                continue;
            }
            var def = GameData.getTravelerDuelChallengeQuestDataTable().get(quest.getId());
            if (def != null) {
                rewards.add(def.getRewards());
            }
            quest.setClaimed(true);
            claimedAny = true;
            this.getPlayer().addNextPackage(
                    NetMsgId.activity_quest_change_notify,
                    quest.toProto(this.getId())
            );
        }

        if (!claimedAny) {
            return null;
        }

        var change = this.getPlayer().getInventory().addItems(rewards);
        var rsp = ActivityTrekkerVersusRewardReceiveResp.newInstance();
        rewards.toItemTemplateStream().forEach(rsp::addAwardItems);

        this.save();
        rsp.setChange(change.toProto());
        return rsp;
    }

    public ActivityTrekkerVersusScheduleRewardReceiveResp claimScheduleReward(int scheduleType) {
        var control = this.getControl();
        if (control == null) {
            return null;
        }

        var rewards = new ItemParamMap();
        var claimedIds = new IntOpenHashSet();

        if (scheduleType == 1) {
            for (var def : GameData.getTravelerDuelHotValueRewardsDataTable()) {
                if (def.getGroupId() != control.getHotValueRewardsGroupId()) {
                    continue;
                }
                if (this.hotValueRewardIds.contains(def.getId())) {
                    continue;
                }
                if (this.selfHotValue >= def.getTargetValue()) {
                    rewards.add(def.getRewards());
                    this.hotValueRewardIds.add(def.getId());
                    claimedIds.add(def.getId());
                }
            }
        } else if (scheduleType == 2) {
            this.updateDuels();

            for (int day = 1; day <= this.duelHotValues.size(); day++) {
                var def = GameData.getTravelerDuelTargetDataTable().get(this.getDuelTargetId(day));
                if (def == null || this.duelRewardIds.contains(def.getId())) {
                    continue;
                }
                if (this.duelHotValues.get(day - 1) > this.getRivalHotValue(day)) {
                    rewards.add(def.getRewards());
                    this.duelRewardIds.add(def.getId());
                    claimedIds.add(def.getId());
                }
            }
        } else {
            return null;
        }

        if (claimedIds.isEmpty()) {
            return null;
        }

        var change = this.getPlayer().getInventory().addItems(rewards);
        var rsp = ActivityTrekkerVersusScheduleRewardReceiveResp.newInstance()
                .setScheduleType(scheduleType);

        rewards.toItemTemplateStream().forEach(rsp::addAwardItems);

        rsp.addAllRewardIds(claimedIds.toIntArray());

        this.save();
        rsp.setChange(change.toProto());
        return rsp;
    }

    // Fan club title

    @Override
    public void onLogin() {
        this.updateDuels();

        var control = this.getControl();
        if (control != null && Utils.getResetEpochDay() >= this.startDay + control.getShowDays()) {
            this.sendTitle();
        }
    }

    @Override
    public void onEnd() {
        this.sendTitle();
    }

    /**
     * Mails the title for our fan level, or a better one if we leveled up since the last mail
     */
    private void sendTitle() {
        var control = this.getControl();

        // Players who never cleared a show don't get a title
        if (control == null || control.getHonorId() == 0 || this.idleTime == 0 || this.level <= this.titleLevel) {
            return;
        }

        var mail = new GameMail(
                "Lilibea",
                "Your Summit Show Rewards!",
                "Thank you for throwing yourself into the Summit Show! Your Fan Club title is attached."
        );
        mail.addAttachment(control.getHonorId(), this.level);

        this.getPlayer().getMailbox().sendMail(mail);

        this.titleLevel = this.level;
        this.save();
    }

    // Proto

    @Override
    public void encodeActivityMsg(ActivityMsg msg) {
        this.updateDuels();

        var proto = msg.getMutableTrekkerVersus()
                .setDayNum(this.getDayNum())
                .setLevel(this.level)
                .setExp(this.exp)
                .setBuild(UseBuild.newInstance()
                        .setBuildId(this.buildId)
                        .setTypeValue(this.buildType))
                .setShow(this.getShowProto());

        for (int id : this.hotValueRewardIds) {
            proto.addHotValueRewardIds(id);
        }
        for (int id : this.duelRewardIds) {
            proto.addDuelRewardIds(id);
        }
        for (int day = 1; day <= this.duelHotValues.size(); day++) {
            proto.addResults(HistoryResult.newInstance()
                    .setTargetId(this.getDuelTargetId(day))
                    .setSelfHotValue(this.duelHotValues.get(day - 1))
                    .setRivalHotValue(this.getRivalHotValue(day)));
        }
        for (var quest : this.quests.values()) {
            proto.addQuests(quest.toProto(this.getId()));
        }
    }

    public TrekkerVersusShow getShowProto() {
        this.updateDuels();

        int[] counts = this.computeIdleValues();

        var show = TrekkerVersusShow.newInstance()
                .setDifficult(this.difficult)
                .setIdleTime(this.idleTime)
                .setSelfHotValue(this.selfHotValue)
                .setRivalHotValue(this.getRivalHotValue(this.getDayNum()));

        for (int i = 0; i < 3; i++) {
            show.addIdleValues(IdleValue.newInstance()
                    .setTypeId(i + 1)
                    .setValue(counts[i]));
        }

        return show;
    }

    @Getter
    @Entity(useDiscriminator = false)
    public static class TrekkerVersusQuest {
        private int id;
        @Setter
        private int curProgress;
        private int maxProgress;
        @Setter
        private boolean claimed;

        @Deprecated // Morphia only
        public TrekkerVersusQuest() {

        }

        public TrekkerVersusQuest(int id) {
            this.id = id;
            this.curProgress = 0;
            this.maxProgress = 1;
            this.claimed = false;
        }

        public boolean isComplete() {
            return this.curProgress >= this.maxProgress;
        }

        private int getStatus() {
            if (this.claimed) {
                return 2;
            }
            if (this.isComplete()) {
                return 1;
            }
            return 0;
        }

        public ActivityQuest toProto(int activityId) {
            return ActivityQuest.newInstance()
                    .setId(this.id)
                    .setStatus(this.getStatus())
                    .setActivityId(activityId)
                    .addProgress(QuestProgress.newInstance()
                            .setCur(this.curProgress)
                            .setMax(this.maxProgress));
        }
    }
}
