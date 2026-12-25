package emu.nebula.data.resources;

import java.util.ArrayList;

import emu.nebula.data.GameData;
import emu.nebula.data.ResourceType;
import emu.nebula.data.ResourceType.LoadPriority;
import emu.nebula.game.dating.DatingEventType;
import lombok.Getter;

@Getter
@ResourceType(name = "DatingCharacterEvent.json", loadPriority = LoadPriority.LOW)
public class DatingCharacterEventDef extends DatingLandmarkEventDef {
    private int BranchTag;
    private int[] Reward;

    public boolean isLimitedLandmark() {
        return this.getDatingEventType() == DatingEventType.LimitedLandmark.getValue();
    }

    public int getCharId() {
        var params = this.getDatingEventParams();
        if (this.isLimitedLandmark() && params != null && params.length >= 1) {
            return params[0];
        }
        return 0;
    }

    @Override
    public int getLandmarkId() {
        if (this.isLimitedLandmark()) {
            var params = this.getDatingEventParams();
            return params != null && params.length >= 2 ? params[1] : 0;
        }
        return super.getLandmarkId();
    }

    @Override
    public void onLoad() {
        super.onLoad();

        if (!this.isLimitedLandmark()) {
            return;
        }

        int charId = this.getCharId();
        var landmark = GameData.getDatingLandmarkDataTable().get(this.getLandmarkId());
        if (charId > 0 && landmark != null) {
            landmark.getLimitedEventsByChar()
                    .computeIfAbsent(charId, k -> new ArrayList<>())
                    .add(this);
        }
    }
}
