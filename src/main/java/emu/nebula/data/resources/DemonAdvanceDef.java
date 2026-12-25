package emu.nebula.data.resources;

import emu.nebula.data.BaseDef;
import emu.nebula.data.ResourceType;
import emu.nebula.game.inventory.ItemParamMap;
import lombok.Getter;

@Getter
@ResourceType(name = "DemonAdvance.json")
public class DemonAdvanceDef extends BaseDef {
    private int Id;
    private int[] LevelRange;
    private int Item1;
    private int Qty1;
    private int Item2;
    private int Qty2;
    private int Item3;
    private int Qty3;
    private int Item4;
    private int Qty4;

    private transient ItemParamMap rewards;

    @Override
    public int getId() {
        return Id;
    }

    public int getMaxLevel() {
        return LevelRange != null && LevelRange.length >= 2 ? LevelRange[1] : 0;
    }

    @Override
    public void onLoad() {
        this.rewards = new ItemParamMap();
        if (Item1 > 0 && Qty1 > 0) rewards.add(Item1, Qty1);
        if (Item2 > 0 && Qty2 > 0) rewards.add(Item2, Qty2);
        if (Item3 > 0 && Qty3 > 0) rewards.add(Item3, Qty3);
        if (Item4 > 0 && Qty4 > 0) rewards.add(Item4, Qty4);
    }
}
