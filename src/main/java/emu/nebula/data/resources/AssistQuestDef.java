package emu.nebula.data.resources;

import emu.nebula.data.BaseDef;
import emu.nebula.data.ResourceType;
import emu.nebula.game.inventory.ItemParamMap;
import emu.nebula.game.quest.QuestData;
import emu.nebula.game.quest.QuestType;
import lombok.Getter;

@Getter
@ResourceType(name = "AssistQuest.json")
public class AssistQuestDef extends BaseDef implements QuestData {
    private static final int[] DEFAULT_PARAMS = new int[] { 1 };

    private int Id;
    private int QuestGroup;
    private int Item1;
    private int Qty1;
    private int Item2;
    private int Qty2;

    private transient ItemParamMap rewards;

    @Override
    public int getId() {
        return Id;
    }

    @Override
    public int getQuestType() {
        return QuestType.Assist;
    }

    @Override
    public int getCompleteCond() {
        return 0;
    }

    @Override
    public int[] getCompleteCondParams() {
        return DEFAULT_PARAMS;
    }

    @Override
    public void onLoad() {
        this.rewards = new ItemParamMap();
        if (Item1 > 0 && Qty1 > 0) rewards.add(Item1, Qty1);
        if (Item2 > 0 && Qty2 > 0) rewards.add(Item2, Qty2);
    }
}
