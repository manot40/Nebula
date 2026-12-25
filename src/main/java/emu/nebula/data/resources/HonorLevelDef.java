package emu.nebula.data.resources;

import emu.nebula.data.BaseDef;
import emu.nebula.data.ResourceType;

import lombok.Getter;

@Getter
@ResourceType(name = "HonorLevel.json")
public class HonorLevelDef extends BaseDef {
    private int Id;
    private int GroupId;
    private int Level;

    @Override
    public int getId() {
        return Id;
    }
}
