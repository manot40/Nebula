package emu.nebula.data.resources;

import emu.nebula.data.BaseDef;
import emu.nebula.data.ResourceType;

import lombok.Getter;

@Getter
@ResourceType(name = "GingerbreadControl.json")
public class GingerbreadControlDef extends BaseDef {
    private int Id;
    private int TrayCount;
    private int BakeTime;
    private int ItemId;
    private int[] CookieList;
    private int[] TargetScoreList;

    @Override
    public int getId() {
        return Id;
    }
}
