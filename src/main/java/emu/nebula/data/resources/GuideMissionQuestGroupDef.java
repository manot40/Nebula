package emu.nebula.data.resources;

import emu.nebula.data.BaseDef;
import emu.nebula.data.ResourceType;
import lombok.Getter;

@Getter
@ResourceType(name = "GuideMissionQuestGroup.json")
public class GuideMissionQuestGroupDef extends BaseDef {
    private int Id;
    private int ChapterId;
    private int DayOpen;

    @Override
    public int getId() {
        return Id;
    }
}
