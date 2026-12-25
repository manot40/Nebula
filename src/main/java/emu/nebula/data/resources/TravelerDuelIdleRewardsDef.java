package emu.nebula.data.resources;

import emu.nebula.data.BaseDef;
import emu.nebula.data.ResourceType;

import lombok.Getter;

@Getter
@ResourceType(name = "TravelerDuelIdleRewards.json")
public class TravelerDuelIdleRewardsDef extends BaseDef {
    private int Difficulty;
    private int TypeAValue;
    private int TypeBValue;
    private int TypeCValue;

    @Override
    public int getId() {
        return Difficulty;
    }
}
