package emu.nebula.data.resources;

import emu.nebula.data.BaseDef;
import emu.nebula.data.ResourceType;
import emu.nebula.game.inventory.ItemParamMap;

import lombok.Getter;

@Getter
@ResourceType(name = "TravelerDuelHotValueRewards.json")
public class TravelerDuelHotValueRewardsDef extends BaseDef {
    private int Id;
    private int GroupId;
    private long TargetValue;
    private int ItemId1;
    private int ItemQty1;
    private int ItemId2;
    private int ItemQty2;
    private int ItemId3;
    private int ItemQty3;

    private transient ItemParamMap rewards;

    @Override
    public int getId() {
        return Id;
    }

    @Override
    public void onLoad() {
        this.rewards = new ItemParamMap();
        if (this.ItemId1 > 0 && this.ItemQty1 > 0) {
            this.rewards.add(this.ItemId1, this.ItemQty1);
        }
        if (this.ItemId2 > 0 && this.ItemQty2 > 0) {
            this.rewards.add(this.ItemId2, this.ItemQty2);
        }
        if (this.ItemId3 > 0 && this.ItemQty3 > 0) {
            this.rewards.add(this.ItemId3, this.ItemQty3);
        }
    }
}
