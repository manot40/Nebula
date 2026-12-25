package emu.nebula.data.resources;

import emu.nebula.data.BaseDef;
import emu.nebula.data.ResourceType;
import emu.nebula.game.inventory.ItemParamMap;
import lombok.Getter;

@Getter
@ResourceType(name = "AssistQuestGroup.json")
public class AssistQuestGroupDef extends BaseDef {
    private int Id;
    private int AttributeId;
    private int PreGroup;
    private int ShowBuildId;
    private int Item1;
    private int Qty1;
    private int Item2;
    private int Qty2;
    private int Item3;
    private int Qty3;
    private int Item4;
    private int Qty4;
    private int Item5;
    private int Qty5;

    private transient ItemParamMap rewards;

    @Override
    public int getId() {
        return Id;
    }

    @Override
    public void onLoad() {
        this.rewards = new ItemParamMap();
        if (Item1 > 0 && Qty1 > 0) rewards.add(Item1, Qty1);
        if (Item2 > 0 && Qty2 > 0) rewards.add(Item2, Qty2);
        if (Item3 > 0 && Qty3 > 0) rewards.add(Item3, Qty3);
        if (Item4 > 0 && Qty4 > 0) rewards.add(Item4, Qty4);
        if (Item5 > 0 && Qty5 > 0) rewards.add(Item5, Qty5);
    }
}
