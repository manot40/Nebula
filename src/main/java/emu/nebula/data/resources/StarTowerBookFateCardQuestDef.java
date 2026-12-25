package emu.nebula.data.resources;

import emu.nebula.data.BaseDef;
import emu.nebula.data.ResourceType;
import emu.nebula.util.JsonUtils;
import lombok.AccessLevel;
import lombok.Getter;

@Getter
@ResourceType(name = "StarTowerBookFateCardQuest.json")
public class StarTowerBookFateCardQuestDef extends BaseDef {
    private int Id;
    private int BundleId;
    private int FinishType;
    @Getter(AccessLevel.NONE)
    private String FinishParams;
    private int Tid1;
    private int Qty1;

    private transient int[] finishParams;

    @Override
    public int getId() {
        return Id;
    }

    @Override
    public void onLoad() {
        var parsed = JsonUtils.decode(this.FinishParams, int[].class);
        this.finishParams = parsed != null ? parsed : new int[0];
    }
}
