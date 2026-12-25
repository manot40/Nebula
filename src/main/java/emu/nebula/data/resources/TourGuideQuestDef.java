package emu.nebula.data.resources;

import emu.nebula.data.BaseDef;
import emu.nebula.data.ResourceType;
import emu.nebula.game.inventory.ItemParamMap;
import emu.nebula.game.quest.QuestData;
import emu.nebula.game.quest.QuestType;
import lombok.Getter;

@Getter
@ResourceType(name = "TourGuideQuest.json")
public class TourGuideQuestDef extends BaseDef implements QuestData {
    private static final int[] DEFAULT_PARAMS = new int[] { 1 };

    private int Id;
    private int Order;
    private int Reward1;
    private int RewardQty1;
    private int Reward2;
    private int RewardQty2;

    private transient ItemParamMap rewards;

    @Override
    public int getId() {
        return Id;
    }

    @Override
    public int getQuestType() {
        return QuestType.TourGuide;
    }

    @Override
    public int getCompleteCond() {
        return 0;
    }

    @Override
    public int[] getCompleteCondParams() {
        return DEFAULT_PARAMS;
    }

    @Override
    public void onLoad() {
        this.rewards = new ItemParamMap();
        if (Reward1 > 0 && RewardQty1 > 0) rewards.add(Reward1, RewardQty1);
        if (Reward2 > 0 && RewardQty2 > 0) rewards.add(Reward2, RewardQty2);
    }
}
