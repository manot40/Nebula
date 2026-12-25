package emu.nebula.game.activity.type;

import java.util.HashMap;
import java.util.Map;

import dev.morphia.annotations.Entity;
import emu.nebula.data.GameData;
import emu.nebula.data.resources.ActivityDef;
import emu.nebula.data.resources.GingerbreadControlDef;
import emu.nebula.game.activity.ActivityManager;
import emu.nebula.game.activity.GameActivity;
import emu.nebula.game.player.PlayerChangeInfo;
import emu.nebula.proto.ActivityDetail.ActivityMsg;
import emu.nebula.proto.ActivityGingerbreadInfo.ActivityGingerBreadInfoResp;
import emu.nebula.proto.ActivityGingerbreadMake.ActivityGingerBreadMakeResp;
import emu.nebula.proto.ActivityGingerbreadQuestRewardReceive.ActivityGingerBreadQuestRewardReceiveResp;
import emu.nebula.proto.ActivityGingerbreadTake.ActivityGingerBreadTakeResp;
import emu.nebula.proto.Public.GingerBreadBook;
import emu.nebula.proto.Public.GingerBreadItem;
import emu.nebula.proto.Public.GingerBreadPlate;
import emu.nebula.util.Utils;

import it.unimi.dsi.fastutil.ints.Int2IntMap;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;

import lombok.Getter;
import us.hebi.quickbuf.RepeatedInt;

@Getter
@Entity
public class GingerbreadActivity extends GameActivity {
    private static final String[] MULTIPLIERS = { "1", "1.2", "1.5", "2", "2.5", "3", "3.5", "4", "5" };
    private static final int BASE_SCORE_PER_COOKIE = 10;
    private static final int SLOTS_PER_PLATE = 9;

    private int score;
    private int energyOverflow;
    // Morphia ignores fastutil codecs inside a map, so the inner map has to be a regular one
    private Map<Integer, Map<Integer, Integer>> plates = new HashMap<>();
    private Int2IntMap book = new Int2IntOpenHashMap();
    private IntSet rewardReceived = new IntOpenHashSet();

    @Deprecated // Morphia only
    public GingerbreadActivity() {

    }

    public GingerbreadActivity(ActivityManager manager, ActivityDef data) {
        super(manager, data);

        var control = this.getControl();
        if (control == null) {
            return;
        }

        for (int i = 1; i <= control.getTrayCount(); i++) {
            this.plates.put(i, new HashMap<>());
        }
    }

    private GingerbreadControlDef getControl() {
        return GameData.getGingerbreadControlDataTable().get(this.getId());
    }

    public void onSpendEnergy(int amount, PlayerChangeInfo change) {
        var control = this.getControl();
        if (control == null) {
            return;
        }

        this.energyOverflow += amount;
        int dough = this.energyOverflow / 10;
        this.energyOverflow %= 10;

        this.getPlayer().getInventory().addItem(control.getItemId(), dough, change);
        this.save();
    }

    public ActivityGingerBreadInfoResp buildInfoProto() {
        var rsp = ActivityGingerBreadInfoResp.newInstance()
                .setScore(this.score);

        for (var plateId : this.plates.keySet()) {
            rsp.addPlate(this.buildPlateProto(plateId));
        }

        for (var entry : this.book.int2IntEntrySet()) {
            rsp.addBook(GingerBreadBook.newInstance()
                    .setId(entry.getIntKey())
                    .setCount(entry.getIntValue()));
        }

        for (int id : this.rewardReceived) {
            rsp.addRewardReceived(id);
        }

        return rsp;
    }

    private GingerBreadPlate buildPlateProto(int plateId) {
        var plateProto = GingerBreadPlate.newInstance()
                .setId(plateId);

        var plate = this.plates.get(plateId);
        for (int idx = 1; idx <= SLOTS_PER_PLATE; idx++) {
            plateProto.addBreadItem(GingerBreadItem.newInstance()
                    .setIdx(idx)
                    .setState(plate.getOrDefault(idx, 0)));
        }

        return plateProto;
    }

    public ActivityGingerBreadMakeResp make(int plateId, int idx) {
        var control = this.getControl();
        var plate = this.plates.get(plateId);

        // The slot must exist and be empty
        if (control == null || plate == null || idx < 1 || idx > SLOTS_PER_PLATE || plate.containsKey(idx)) {
            return null;
        }

        if (!this.getPlayer().getInventory().hasItem(control.getItemId(), 1)) {
            return null;
        }

        var change = this.getPlayer().getInventory().removeItem(control.getItemId(), 1);

        int cookieId = Utils.randomElement(control.getCookieList());
        plate.put(idx, cookieId);
        this.save();

        return ActivityGingerBreadMakeResp.newInstance()
                .setPlate(plateId)
                .setBreadItem(GingerBreadItem.newInstance()
                        .setIdx(idx)
                        .setState(cookieId))
                .setChangeInfo(change.toProto());
    }

    public ActivityGingerBreadTakeResp take(int plateId, RepeatedInt posIdx) {
        var plate = this.plates.get(plateId);
        if (plate == null) {
            return null;
        }

        int eatenCount = 0;

        for (int idx : posIdx) {
            Integer cookieId = plate.remove(idx);
            if (cookieId != null) {
                eatenCount++;
                this.book.merge(cookieId.intValue(), 1, Integer::sum);
            }
        }

        if (eatenCount == 0) {
            return null;
        }

        String multStr = MULTIPLIERS[Math.min(eatenCount, MULTIPLIERS.length) - 1];
        int basicScore = eatenCount * BASE_SCORE_PER_COOKIE;
        int totalScore = (int) Math.round(basicScore * Double.parseDouble(multStr));

        this.score += totalScore;
        this.save();

        var rsp = ActivityGingerBreadTakeResp.newInstance()
                .setBasicScore(basicScore)
                .setTotalScore(totalScore)
                .setComboCount(eatenCount)
                .setMultNum(multStr)
                .setPlate(this.buildPlateProto(plateId));

        for (var entry : this.book.int2IntEntrySet()) {
            rsp.addBook(GingerBreadBook.newInstance()
                    .setId(entry.getIntKey())
                    .setCount(entry.getIntValue()));
        }

        return rsp;
    }

    public ActivityGingerBreadQuestRewardReceiveResp claimQuestReward(int questId) {
        var change = new PlayerChangeInfo();
        boolean claimedAny = false;

        for (var def : GameData.getGingerbreadQuestDataTable()) {
            if (def.getActivityId() != this.getId()) {
                continue;
            }
            if (questId != 0 && def.getId() != questId) {
                continue;
            }
            if (this.rewardReceived.contains(def.getId())) {
                continue;
            }
            if (this.score < def.getTargetScore()) {
                continue;
            }

            this.getPlayer().getInventory().addItem(def.getRewardId(), def.getRewardQty(), change);
            this.rewardReceived.add(def.getId());
            claimedAny = true;
        }

        if (!claimedAny) {
            return null;
        }

        this.save();

        var rsp = ActivityGingerBreadQuestRewardReceiveResp.newInstance()
                .setChangeInfo(change.toProto());

        for (int id : this.rewardReceived) {
            rsp.addRewardReceived(id);
        }

        return rsp;
    }

    @Override
    public void encodeActivityMsg(ActivityMsg msg) {
        var proto = msg.getMutableGingerBread()
                .setScore(this.score);

        for (int id : this.rewardReceived) {
            proto.addRewardReceived(id);
        }
    }
}
