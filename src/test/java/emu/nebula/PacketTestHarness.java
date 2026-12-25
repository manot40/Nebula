package emu.nebula;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Assumptions;

import de.bwaldvogel.mongo.MongoServer;
import de.bwaldvogel.mongo.backend.memory.MemoryBackend;
import emu.nebula.data.ResourceLoader;
import emu.nebula.database.DatabaseManager;
import emu.nebula.game.GameContext;
import emu.nebula.game.account.Account;
import emu.nebula.game.account.AccountHelper;
import emu.nebula.game.player.Player;
import emu.nebula.net.GameSession;
import emu.nebula.net.NetHandler;
import emu.nebula.net.PacketHelper;
import emu.nebula.server.routes.AgentZoneHandler;
import us.hebi.quickbuf.ProtoMessage;

/**
 * Offline packet and persistence test harness backed by an in-memory MongoDB server
 * and the real {@link AgentZoneHandler} dispatch table.
 */
public final class PacketTestHarness {
    private static final AtomicInteger ACCOUNT_SEQ = new AtomicInteger();

    private static boolean started;
    private static MongoServer mongoServer;
    private static AgentZoneHandler agentZoneHandler;

    private PacketTestHarness() {
    }

    public static synchronized void ensureStarted() {
        Assumptions.assumeTrue(
                new File("./resources/bin").isDirectory(),
                "Skipping integration test: ./resources/bin not populated");

        if (started) {
            return;
        }

        mongoServer = new MongoServer(new MemoryBackend());
        mongoServer.bind();

        var config = new Config();
        config.getAccountDatabase().useInternal = false;
        config.getAccountDatabase().uri = mongoServer.getConnectionString();
        config.getAccountDatabase().collection = "nebula_test";
        config.getServerOptions().skipIntro = true;
        config.getLogOptions().packets = false;

        Nebula.initForTest(config, null, null);
        Nebula.loadDataVersions();
        ResourceLoader.loadAll();
        PacketHelper.cacheProtos();

        var db = new DatabaseManager(config.getAccountDatabase(), Nebula.ServerType.BOTH);
        Nebula.initForTest(config, db, null);

        var ctx = new GameContext();
        Nebula.initForTest(config, db, ctx);

        agentZoneHandler = new AgentZoneHandler();
        started = true;

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            ctx.getScheduler().shutdownNow();
            mongoServer.shutdownNow();
        }, "nebula-test-cleanup"));
    }

    public static TestClient createClient() {
        ensureStarted();

        String email = "test-" + ACCOUNT_SEQ.incrementAndGet() + "@nebula.test";
        Account account = AccountHelper.createAccount(email, "testpw", 0);
        if (account == null) {
            throw new IllegalStateException("Failed to create test account: " + email);
        }

        String token = account.generateLoginToken();
        var session = new GameSession();
        if (!session.login(token) || session.getPlayer() == null) {
            throw new IllegalStateException("Failed to log in test session for: " + email);
        }

        return new TestClient(account, session);
    }

    public static final class PacketResponse {
        private final int msgId;
        private final byte[] payload;

        PacketResponse(int msgId, byte[] payload) {
            this.msgId = msgId;
            this.payload = payload;
        }

        public int getMsgId() {
            return msgId;
        }

        public byte[] getPayload() {
            return payload;
        }

        public <T extends ProtoMessage<T>> T parse(T target) {
            try {
                return ProtoMessage.mergeFrom(target, payload);
            } catch (IOException e) {
                throw new RuntimeException("Failed to parse response proto for msgId=" + msgId, e);
            }
        }
    }

    public static final class TestClient {
        private final Account account;
        private GameSession session;
        private Player player;

        TestClient(Account account, GameSession session) {
            this.account = account;
            this.session = session;
            this.player = session.getPlayer();
        }

        public Account getAccount() {
            return account;
        }

        public GameSession getSession() {
            return session;
        }

        public Player getPlayer() {
            return player;
        }

        public PacketResponse send(int reqMsgId) {
            return sendRaw(reqMsgId, new byte[0]);
        }

        public PacketResponse send(int reqMsgId, ProtoMessage<?> reqProto) {
            return sendRaw(reqMsgId, reqProto.toByteArray());
        }

        private PacketResponse sendRaw(int reqMsgId, byte[] body) {
            NetHandler handler = agentZoneHandler.getHandlers().get(reqMsgId);
            if (handler == null) {
                throw new IllegalArgumentException("No handler registered for msgId=" + reqMsgId);
            }

            try {
                byte[] raw = handler.handle(session, body);
                session.afterResponse();

                if (raw == null || raw.length < 2) {
                    throw new IllegalStateException("Handler returned empty/short packet for msgId=" + reqMsgId);
                }

                int ackMsgId = ((raw[0] & 0xFF) << 8) | (raw[1] & 0xFF);
                byte[] payload = Arrays.copyOfRange(raw, 2, raw.length);
                return new PacketResponse(ackMsgId, payload);
            } catch (RuntimeException e) {
                throw e;
            } catch (Exception e) {
                throw new RuntimeException("Handler threw exception for msgId=" + reqMsgId, e);
            }
        }

        public Player relog() {
            session.clearPlayer();
            Nebula.getGameContext().getPlayerModule().removeFromCache(player);

            var newSession = new GameSession();
            if (!newSession.login(account.getLoginToken()) || newSession.getPlayer() == null) {
                throw new IllegalStateException("Failed to relog test player: " + account.getEmail());
            }

            this.session = newSession;
            this.player = newSession.getPlayer();
            return this.player;
        }
    }
}
