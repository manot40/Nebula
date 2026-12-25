package emu.nebula.data.resources;

import emu.nebula.data.BaseDef;
import emu.nebula.data.ResourceType;
import lombok.Getter;

@Getter
@ResourceType(name = "SoldierEquipment.json")
public class SoldierEquipmentDef extends BaseDef {
    private int Id;
    private int GroupId;
    private int Index;
    private int EquipType;
    private int Rarity;
    private int BaseEquipId;
    private int PartnerType;
    private int HoldLimit;
    private boolean IsWearExclusive;
    private boolean IsRemovable;
    private boolean IsRebuildable;

    @Override
    public int getId() {
        return Id;
    }
}
