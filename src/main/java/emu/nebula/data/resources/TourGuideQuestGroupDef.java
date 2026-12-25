package emu.nebula.data.resources;

import emu.nebula.data.BaseDef;
import emu.nebula.data.ResourceType;
import emu.nebula.game.inventory.ItemParamMap;
import lombok.Getter;

@Getter
@ResourceType(name = "TourGuideQuestGroup.json")
public class TourGuideQuestGroupDef extends BaseDef {
    private int Id;
    private int Order;
    private int Reward1;
    private int RewardQty1;
    private int Reward2;
    private int RewardQty2;
    private int Reward3;
    private int RewardQty3;
    private int Reward4;
    private int RewardQty4;
    private int Reward5;
    private int RewardQty5;

    private transient ItemParamMap rewards;

    @Override
    public int getId() {
        return Id;
    }

    @Override
    public void onLoad() {
        this.rewards = new ItemParamMap();
        if (Reward1 > 0 && RewardQty1 > 0) rewards.add(Reward1, RewardQty1);
        if (Reward2 > 0 && RewardQty2 > 0) rewards.add(Reward2, RewardQty2);
        if (Reward3 > 0 && RewardQty3 > 0) rewards.add(Reward3, RewardQty3);
        if (Reward4 > 0 && RewardQty4 > 0) rewards.add(Reward4, RewardQty4);
        if (Reward5 > 0 && RewardQty5 > 0) rewards.add(Reward5, RewardQty5);
    }
}
