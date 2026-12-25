package emu.nebula.data.resources;

import java.util.concurrent.TimeUnit;

import emu.nebula.data.BaseDef;
import emu.nebula.data.ResourceType;
import emu.nebula.util.Utils;

import lombok.Getter;

@Getter
@ResourceType(name = "TravelerDuelChallengeControl.json")
public class TravelerDuelChallengeControlDef extends BaseDef {
    private int Id;
    private int BossLevelId;
    private String AffixGroupIds;
    private int QuestGroupId;
    private int HotValueRewardsGroupId;
    private int TargetGroupId;
    private int FansLevelGroupId;
    private int HonorId;
    private String OpenTime;
    private String EndTime;

    private transient int showDays;

    @Override
    public int getId() {
        return Id;
    }

    @Override
    public void onLoad() {
        // The last day ends one second early
        long duration = Utils.dateToSeconds(this.EndTime) - Utils.dateToSeconds(this.OpenTime);
        this.showDays = (int) Math.ceilDiv(duration, TimeUnit.DAYS.toSeconds(1));
    }
}
