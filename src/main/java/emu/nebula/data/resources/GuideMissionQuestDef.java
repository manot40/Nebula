package emu.nebula.data.resources;

import java.util.Arrays;

import emu.nebula.data.BaseDef;
import emu.nebula.data.ResourceType;
import emu.nebula.game.inventory.ItemParamMap;
import emu.nebula.game.quest.QuestCondition;
import emu.nebula.game.quest.QuestData;
import emu.nebula.game.quest.QuestType;
import lombok.Getter;

@Getter
@ResourceType(name = "GuideMissionQuest.json")
public class GuideMissionQuestDef extends BaseDef implements QuestData {
    private int Id;
    private int GroupId;
    private int CompleteCond;
    private String CompleteParams;
    private int Reward1Tid;
    private int Reward1Qty;
    private int Reward2Tid;
    private int Reward2Qqty; // Exact spelling in GuideMissionQuest.json
    private int ClientCompleteCount;

    private transient int[] condParams;
    private transient ItemParamMap rewards;

    @Override
    public int getId() {
        return Id;
    }

    @Override
    public int getQuestType() {
        return QuestType.GuideMission;
    }

    @Override
    public int[] getCompleteCondParams() {
        return this.condParams;
    }

    @Override
    public void onLoad() {
        int[] parsed = new int[0];
        if (this.CompleteParams != null && !this.CompleteParams.isEmpty()) {
            parsed = Arrays.stream(this.CompleteParams.split("[\\[,\\]\\s]"))
                    .filter(s -> !s.isEmpty())
                    .mapToInt(Integer::parseInt)
                    .toArray();
        }

        if (this.CompleteCond == QuestCondition.StoryClear.getValue()) {
            // StoryClear stores [storyId] in CompleteParams and 1 in ClientCompleteCount
            this.condParams = new int[] {
                    Math.max(1, this.ClientCompleteCount),
                    parsed.length > 0 ? parsed[0] : 0
            };
        } else if (parsed.length > 0) {
            this.condParams = parsed;
        } else {
            this.condParams = new int[] { Math.max(1, this.ClientCompleteCount) };
        }
        this.CompleteParams = null;

        this.rewards = new ItemParamMap();
        if (this.Reward1Tid > 0 && this.Reward1Qty > 0) {
            this.rewards.add(this.Reward1Tid, this.Reward1Qty);
        }
        if (this.Reward2Tid > 0 && this.Reward2Qqty > 0) {
            this.rewards.add(this.Reward2Tid, this.Reward2Qqty);
        }
    }
}
