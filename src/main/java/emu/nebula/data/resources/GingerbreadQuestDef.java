package emu.nebula.data.resources;

import emu.nebula.data.BaseDef;
import emu.nebula.data.ResourceType;
import emu.nebula.util.JsonUtils;

import lombok.Getter;

@Getter
@ResourceType(name = "GingerbreadQuest.json")
public class GingerbreadQuestDef extends BaseDef {
    private int Id;
    private int ActivityId;
    private int CompleteCond;
    private String CompleteCondParams;
    private int RewardId;
    private int RewardQty;

    private transient int targetScore;

    @Override
    public int getId() {
        return Id;
    }

    @Override
    public void onLoad() {
        if (this.CompleteCondParams != null && !this.CompleteCondParams.isEmpty()) {
            var params = JsonUtils.decode(this.CompleteCondParams, int[].class);
            if (params != null && params.length > 1) {
                this.targetScore = params[1];
            }
        }
    }
}
