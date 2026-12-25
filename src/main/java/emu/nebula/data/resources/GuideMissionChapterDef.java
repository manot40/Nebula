package emu.nebula.data.resources;

import java.time.OffsetDateTime;

import emu.nebula.data.BaseDef;
import emu.nebula.data.ResourceType;
import lombok.Getter;

@Getter
@ResourceType(name = "GuideMissionChapter.json")
public class GuideMissionChapterDef extends BaseDef {
    private int Id;
    private String UnlockTime;
    private int PreChapterId;
    private int StoryIdx;

    private transient long unlockTimestamp;

    @Override
    public int getId() {
        return Id;
    }

    @Override
    public void onLoad() {
        if (this.UnlockTime != null && !this.UnlockTime.isEmpty()) {
            try {
                this.unlockTimestamp = OffsetDateTime.parse(this.UnlockTime).toEpochSecond();
            } catch (Exception ignored) {
                this.unlockTimestamp = 0L;
            }
        }
    }
}
