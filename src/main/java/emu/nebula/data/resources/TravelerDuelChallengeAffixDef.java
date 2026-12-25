package emu.nebula.data.resources;

import emu.nebula.data.BaseDef;
import emu.nebula.data.ResourceType;

import lombok.Getter;

@Getter
@ResourceType(name = "TravelerDuelChallengeAffix.json")
public class TravelerDuelChallengeAffixDef extends BaseDef {
    private int Id;
    private int GroupId;
    private int Difficulty;
    private int UnlockDifficulty;

    @Override
    public int getId() {
        return Id;
    }
}
