package emu.nebula.data.resources;

import emu.nebula.data.BaseDef;
import emu.nebula.data.GameData;
import emu.nebula.data.ResourceType;
import emu.nebula.data.ResourceType.LoadPriority;
import emu.nebula.util.JsonUtils;
import lombok.Getter;

@Getter
@ResourceType(name = "AffinityQuest.json", loadPriority = LoadPriority.LOW)
public class AffinityQuestDef extends BaseDef {
    private int Id;
    private int CharId;
    private int SortId;
    private int CompleteCond;
    private String CompleteCondParams;
    private int AffinityExp;

    private transient int[] params;

    @Override
    public int getId() {
        return Id;
    }

    @Override
    public void onLoad() {
        this.params = JsonUtils.decode(this.CompleteCondParams, int[].class);
        if (this.params == null) {
            this.params = new int[0];
        }

        var character = GameData.getCharacterDataTable().get(this.CharId);
        if (character != null) {
            character.getAffinityQuests().add(this);
        }
    }
}
