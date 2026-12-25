package emu.nebula.data.resources;

import emu.nebula.data.BaseDef;
import emu.nebula.data.ResourceType;
import lombok.Getter;

@Getter
@ResourceType(name = "CharGrade.json")
public class CharGradeDef extends BaseDef {
    private int Grade;
    private int FragmentsQty;
    private int GeneralFragmentId;
    private int SubstituteItemId;
    private int SubstituteItemQty;

    @Override
    public int getId() {
        return Grade;
    }
}
