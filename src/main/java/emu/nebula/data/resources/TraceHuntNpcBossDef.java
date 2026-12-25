package emu.nebula.data.resources;

import emu.nebula.data.BaseDef;
import emu.nebula.data.ResourceType;
import lombok.Getter;

@Getter
@ResourceType(name = "TraceHuntNpcBoss.json")
public class TraceHuntNpcBossDef extends BaseDef {
    private int Id;
    private int ControlId;
    private int BossId;

    @Override
    public int getId() {
        return Id;
    }
}
