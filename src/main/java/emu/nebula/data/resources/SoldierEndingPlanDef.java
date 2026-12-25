package emu.nebula.data.resources;

import java.util.List;

import emu.nebula.data.BaseDef;
import emu.nebula.data.ResourceType;
import lombok.Getter;

@Getter
@ResourceType(name = "SoldierEndingPlan.json")
public class SoldierEndingPlanDef extends BaseDef {
    private int Id;
    private int SeasonId;
    private int Index;
    private int PriorityOrder;
    private int EndingCondition1;
    private int EndingCondition2;
    private int EndingCondition3;
    private List<Integer> EndingParam1;
    private List<Integer> EndingParam2;
    private List<Integer> EndingParam3;

    @Override
    public int getId() {
        return Id;
    }
}
