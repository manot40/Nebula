package emu.nebula.data.resources;

import emu.nebula.data.BaseDef;
import emu.nebula.data.ResourceType;
import emu.nebula.game.inventory.ItemParamMap;
import emu.nebula.game.quest.QuestData;
import emu.nebula.game.quest.QuestType;
import emu.nebula.util.JsonUtils;
import lombok.AccessLevel;
import lombok.Getter;

@Getter
@ResourceType(name = "VampireSurvivorQuest.json")
public class VampireSurvivorQuestDef extends BaseDef implements QuestData {
    private int Id;
    private int GroupId;
    private int Type;
    private int CompleteCond;
    @Getter(AccessLevel.NONE)
    private String CompleteCondParams;
    private int AwardItemTid1;
    private int AwardItemNum1;
    private int AwardItemTid2;
    private int AwardItemNum2;

    private transient int[] completeCondParams;

    @Override
    public int getId() {
        return Id;
    }

    @Override
    public int getQuestType() {
        return this.Type == 3 ? QuestType.VampireSurvivorSeason : QuestType.VampireSurvivorNormal;
    }

    @Override
    public void onLoad() {
        int[] raw = JsonUtils.decode(this.CompleteCondParams, int[].class);
        if (raw == null || raw.length == 0) {
            this.completeCondParams = new int[]{0};
            return;
        }
        // Normalize to GameQuest's [maxProgress, param] layout
        this.completeCondParams = switch (this.CompleteCond) {
            case 75 -> new int[]{raw[0]};
            case 76 -> raw.length >= 2 ? new int[]{raw[1], raw[0]} : new int[]{raw[0]};
            case 77 -> new int[]{1, raw[0]};
            default -> raw;
        };
    }

    public void addRewards(ItemParamMap map) {
        if (this.AwardItemTid1 > 0 && this.AwardItemNum1 > 0) {
            map.add(this.AwardItemTid1, this.AwardItemNum1);
        }
        if (this.AwardItemTid2 > 0 && this.AwardItemNum2 > 0) {
            map.add(this.AwardItemTid2, this.AwardItemNum2);
        }
    }
}
