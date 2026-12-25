package emu.nebula.data.resources;

import emu.nebula.data.BaseDef;
import emu.nebula.data.ResourceType;

import lombok.Getter;

@Getter
@ResourceType(name = "TravelerDuelHotValueItem.json")
public class TravelerDuelHotValueItemDef extends BaseDef {
    private int Id;
    private int HotValueItemType;
    private int AddExp;
    private int AddHotValue;
    private int CumulativeValue;

    @Override
    public int getId() {
        return Id;
    }
}
