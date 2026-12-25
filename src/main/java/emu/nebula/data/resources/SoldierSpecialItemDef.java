package emu.nebula.data.resources;

import java.util.List;

import emu.nebula.data.BaseDef;
import emu.nebula.data.ResourceType;
import lombok.Getter;

@Getter
@ResourceType(name = "SoldierSpecialItem.json")
public class SoldierSpecialItemDef extends BaseDef {
    private int Id;
    private int GroupId;
    private int Index;
    private int ItemType;
    private int ItemSType;
    private int Rarity;
    private int UseType;
    private List<Integer> UseParams;
    private int HoldLimit;
    private boolean IsStacked;

    @Override
    public int getId() {
        return Id;
    }
}
