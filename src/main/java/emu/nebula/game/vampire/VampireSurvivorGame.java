package emu.nebula.game.vampire;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import emu.nebula.data.GameData;
import emu.nebula.data.resources.FateCardDef;
import emu.nebula.data.resources.VampireSurvivorDef;
import emu.nebula.proto.Public.CardInfo;
import emu.nebula.proto.Public.UseBuild;
import emu.nebula.proto.Public.VampireSurvivorFateCardSelect;
import emu.nebula.proto.Public.VampireSurvivorLevelReward;
import emu.nebula.proto.VampireSurvivorInfo.VampireSceneInfo;
import emu.nebula.proto.VampireSurvivorInfo.VampireSurvivorInfoResp;
import emu.nebula.util.WeightedList;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import lombok.Getter;

@Getter
public class VampireSurvivorGame {
    private final VampireSurvivorManager manager;
    private final VampireSurvivorDef data;
    private long[] builds;
    
    private IntSet cards;
    
    // Reward selector
    private int rewardLevel;
    private IntList rewards;
    private IntList extraRewards;
    
    // Areas
    private List<VampireSurvivorArea> areas;
    
    // Cache
    private Set<FateCardDef> randomCards;
    
    public VampireSurvivorGame(VampireSurvivorManager manager, VampireSurvivorDef data, long[] builds) {
        this.manager = manager;
        this.data = data;
        this.builds = builds;
        
        this.cards = new IntOpenHashSet();
        this.rewards = new IntArrayList();
        this.extraRewards = new IntArrayList();
        this.areas = new ObjectArrayList<>();
        
        // Cache fate cards from bundles
        this.cacheRandomCards();
        
        // Calculate next rewards
        this.calcRewards();
        this.calcExtraRewards();
    }
    
    public int getId() {
        return this.getData().getId();
    }
    
    public int getTotalScore() {
        int score = 0;
        
        for (var area : this.getAreas()) {
            score += area.getScore();
        }
        
        return score;
    }

    public boolean isNewCard(int id) {
        return !this.getManager().getProgress().getFateCards().contains(id);
    }

    private void cacheRandomCards() {
        this.randomCards = new ObjectOpenHashSet<>();
        
        for (int id : this.getData().getFateCardBundle()) {
            var bundle = GameData.getStarTowerBookFateCardBundleDataTable().get(id);
            if (bundle == null) {
                continue;
            }
            
            this.getRandomCards().addAll(bundle.getCards());
        }
    }
    
    private WeightedList<Integer> getRandom() {
        var random = new WeightedList<Integer>();
        
        for (var card : this.getRandomCards()) {
            // Skip cards we already have
            if (this.getCards().contains(card.getId())) {
                continue;
            }
            
            // Add
            random.add(100, card.getId());
        }
        
        return random;
    }
    
    public void calcRewards() {
        // Clear reward list first
        this.rewards.clear();
        
        // Increment level
        this.rewardLevel++;
        
        // Get random selector
        var random = this.getRandom();
        
        // Sanity check
        if (random.size() == 0) {
            return;
        }
        
        // Add 2 rewards
        this.getRewards().add(random.next().intValue());
        this.getRewards().add(random.next().intValue());
    }
    
    public int selectReward(int index, boolean reRoll) {
        // Sanity check
        if (index < 0 || index >= this.getRewards().size()) {
            return -1;
        }
        
        // Get fate card id
        int cardId = this.getRewards().getInt(index);
        
        // Add to cards
        this.getCards().add(cardId);
        
        // Reroll rewards
        this.calcRewards();
        
        // Success
        return cardId;
    }

    public void calcExtraRewards() {
        this.extraRewards.clear();
        List<Integer> pool = new ArrayList<>();
        for (var card : this.getRandomCards()) {
            if (!this.getCards().contains(card.getId())) {
                pool.add(card.getId());
            }
        }
        Collections.shuffle(pool);
        int count = Math.min(2, pool.size());
        for (int i = 0; i < count; i++) {
            this.extraRewards.add(pool.get(i).intValue());
        }
    }

    public int selectExtraReward(int index, boolean reRoll) {
        if (reRoll) {
            // shortcut: allows unlimited free rerolls without charging coin cost, upgrade when reroll pricing table is wired
            this.calcExtraRewards();
            return 0;
        }
        if (index < 0 || index >= this.extraRewards.size()) {
            return -1;
        }
        int cardId = this.extraRewards.getInt(index);
        this.cards.add(cardId);
        this.extraRewards.clear();
        return cardId;
    }

    public void restart() {
        // shortcut: resets run card selection on restart without tracking per-half snapshot, upgrade when full mid-run persistence is implemented
        this.cards.clear();
        this.areas.clear();
        this.rewardLevel = 0;
        this.calcRewards();
        this.calcExtraRewards();
    }
    
    public IntList calcRewardChest(int event, int number) {
        // Init variables
        var chest = new IntArrayList();
        int count = 2;
        
        for (int i = 0; i < count; i++) {
            // Get random selector
            var random = this.getRandom();
            
            // Sanity check
            if (random.size() == 0) {
                break;
            }
            
            // Get
            int cardId = random.next();
            
            // Add to cards
            this.getCards().add(cardId);
            chest.add(cardId);
        }
        
        // Success
        return chest;
    }

    public VampireSurvivorArea settleArea(int time, int[] killCount) {
        // Create area
        var area = new VampireSurvivorArea(this, time, killCount);
        
        // Add to areas list
        this.getAreas().add(area);
        
        // Success
        return area;
    }

    // Proto
    
    public VampireSurvivorLevelReward getRewardProto() {
        var proto = VampireSurvivorLevelReward.newInstance()
                .setLevel(this.getRewardLevel());
        
        var pkg = proto.getMutablePkg();
        
        for (int id : this.getRewards()) {
            var card = CardInfo.newInstance()
                    .setId(id)
                    .setNew(this.isNewCard(id));
            
            pkg.addCards(card);
        }
        
        return proto;
    }

    public VampireSurvivorFateCardSelect getExtraRewardProto() {
        var pkg = VampireSurvivorFateCardSelect.newInstance();
        for (int id : this.extraRewards) {
            pkg.addCards(CardInfo.newInstance()
                    .setId(id)
                    .setNew(this.isNewCard(id)));
        }
        return pkg;
    }

    public VampireSurvivorInfoResp toInfoProto() {
        var rsp = VampireSurvivorInfoResp.newInstance()
                .setId(this.getId())
                .setReward(this.getRewardProto());

        for (int i = 0; i < this.builds.length; i++) {
            var scene = VampireSceneInfo.newInstance()
                    .setSceneType(i + 1)
                    .setBuild(UseBuild.newInstance().setBuildId(this.builds[i]).setTypeValue(1));
            if (i < this.areas.size()) {
                var area = this.areas.get(i);
                scene.setTime(area.getTime());
                scene.addAllKillCount(area.getKillCount());
            }
            rsp.addScenes(scene);
        }

        for (int cardId : this.cards) {
            rsp.addFateCardIds(cardId);
        }

        // shortcut: ClientData left at proto defaults (Level=0) until mid-run level/effect snapshot persistence is added
        rsp.getMutableClientData();
        return rsp;
    }
}
