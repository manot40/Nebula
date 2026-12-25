package emu.nebula.server.handlers;

import java.util.ArrayList;
import java.util.List;

import emu.nebula.data.GameData;
import emu.nebula.data.resources.StarTowerBookFateCardQuestDef;
import emu.nebula.game.inventory.ItemParamMap;
import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.TowerBookFateCardRewardReceive.TowerBookFateCardRewardReq;
import it.unimi.dsi.fastutil.ints.IntSet;

@HandlerId(NetMsgId.tower_book_fate_card_reward_receive_req)
public class HandlerTowerBookFateCardRewardReceiveReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        var req = TowerBookFateCardRewardReq.parseFrom(message);
        var player = session.getPlayer();
        var progress = player.getProgress();
        var fateCards = progress.getFateCards();
        var claimed = progress.getClaimedFateCardQuests();

        List<StarTowerBookFateCardQuestDef> candidates = new ArrayList<>();
        if (req.getQuestId() > 0) {
            var q = GameData.getStarTowerBookFateCardQuestDataTable().get(req.getQuestId());
            if (q != null && (req.getCardBundleId() == 0 || q.getBundleId() == req.getCardBundleId())) {
                candidates.add(q);
            }
        } else if (req.getCardBundleId() > 0) {
            for (var q : GameData.getStarTowerBookFateCardQuestDataTable()) {
                if (q.getBundleId() == req.getCardBundleId()) {
                    candidates.add(q);
                }
            }
        } else {
            for (var q : GameData.getStarTowerBookFateCardQuestDataTable()) {
                candidates.add(q);
            }
        }

        List<Integer> newlyClaimed = new ArrayList<>();
        var rewards = new ItemParamMap();

        for (var q : candidates) {
            if (claimed.contains(q.getId()) || !isQuestComplete(q, fateCards)) {
                continue;
            }
            newlyClaimed.add(q.getId());
            if (q.getTid1() > 0 && q.getQty1() > 0) {
                rewards.add(q.getTid1(), q.getQty1());
            }
        }

        if (newlyClaimed.isEmpty()) {
            return session.encodeMsg(NetMsgId.tower_book_fate_card_reward_receive_failed_ack);
        }

        progress.addClaimedFateCardQuests(newlyClaimed);
        var change = player.getInventory().addItems(rewards);

        return session.encodeMsg(NetMsgId.tower_book_fate_card_reward_receive_succeed_ack, change.toProto());
    }

    private static boolean isQuestComplete(StarTowerBookFateCardQuestDef q, IntSet fateCards) {
        int[] params = q.getFinishParams();
        if (params == null) {
            return false;
        }
        return switch (q.getFinishType()) {
            case 1 -> {
                if (params.length < 2) {
                    yield false;
                }
                int required = params[0];
                int bundleId = params[1];
                int owned = 0;
                for (int cardId : fateCards) {
                    var def = GameData.getStarTowerBookFateCardDataTable().get(cardId);
                    if (def != null && def.getBundleId() == bundleId) {
                        owned++;
                    }
                }
                yield owned >= required;
            }
            case 2 -> {
                if (params.length == 0) {
                    yield false;
                }
                for (int cardId : params) {
                    if (!fateCards.contains(cardId)) {
                        yield false;
                    }
                }
                yield true;
            }
            default -> false;
        };
    }

}
