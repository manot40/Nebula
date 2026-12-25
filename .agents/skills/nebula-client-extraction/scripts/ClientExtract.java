import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Offline, read-only extractor for an installed Stella Sora client. JDK 21, no dependencies.
 * Run with no arguments for usage.
 *
 * ARCX v0x66: 24-byte header, XOR+LZ4 entry index, then LZ4+XXTEA entries keyed by xxh64(lowercase path).
 */
public class ClientExtract {
    static final byte[] INDEX_KEY = "&^^%#$#_$!@![]<_>?GHBFR_7481SDR_".getBytes(StandardCharsets.US_ASCII);
    static final int[] TEXT_KEY = ints(HexFormat.of().parseHex("a921a467c7d7df396e60909c31225bd2"));
    static final int ARCX_MAGIC = 0x5241421A, ARCX_VERSION = 0x66, TABLE_MAGIC = 234324;

    static final String USAGE = """
        Usage: java ClientExtract.java <command> [options]
          Client folder: --client DIR, else NEBULA_CLIENT_DIR, else detected from the game's Player.log

          info                                Client/data versions and entry counts
          tables <Name...|all> --out DIR      Decode bin tables to JSON
          tables <Name...|all> --compare DIR  Report differences from existing JSON (writes nothing)
          text <lang/Table...|all> --out DIR  Export language JSON, e.g. en_US/Item
          lua-find <regex>                    List scripts whose path or string constants match (ignores case)
          lua <path-regex> --out DIR [--unluac JAR_OR_CLASSES_DIR]
                                              Export scripts as .lua with --unluac, otherwise as .luac bytecode""";

    static class Fail extends RuntimeException { Fail(String m) { super(m); } }

    public static void main(String[] argv) throws Exception {
        try {
            run(argv);
        } catch (Fail e) {
            System.err.println("error: " + e.getMessage());
            System.exit(1);
        }
    }

    static void run(String[] argv) throws Exception {
        var pos = new ArrayList<String>();
        var opt = new HashMap<String, String>();
        for (int i = 0; i < argv.length; i++) {
            if (!argv[i].startsWith("--")) { pos.add(argv[i]); continue; }
            if (!Set.of("--client", "--out", "--compare", "--unluac").contains(argv[i]) || i + 1 == argv.length)
                throw new Fail("bad option " + argv[i] + "\n" + USAGE);
            opt.put(argv[i], argv[++i]);
        }
        if (pos.isEmpty()) { System.out.println(USAGE); return; }

        String dir = opt.getOrDefault("--client", System.getenv("NEBULA_CLIENT_DIR"));
        if (dir == null) dir = detectClient();
        if (dir == null) throw new Fail("client not detected; pass --client <folder containing StellaSora.exe> or set NEBULA_CLIENT_DIR");
        Path client = Path.of(dir);
        Path data = client.resolve("Persistent_Store/Tables/data.arcx"), lua = client.resolve("Persistent_Store/Scripts/lua.arcx");
        for (Path p : List.of(data, lua))
            if (!Files.isRegularFile(p)) throw new Fail("not found: " + p + " (launch the game once so it finishes patching)");

        String cmd = pos.remove(0);
        printVersion(client);
        if (!cmd.equals("info") && pos.isEmpty()) throw new Fail(cmd + " needs an argument\n" + USAGE);
        switch (cmd) {
            case "info" -> System.out.println("data entries: " + load(data).size() + ", lua entries: " + load(lua).size());
            case "tables" -> tables(load(data), load(lua), pos, path(opt, "--out"), path(opt, "--compare"));
            case "text" -> text(load(data), load(lua), pos, require(opt, "--out"));
            case "lua-find" -> luaFind(load(lua), Pattern.compile(pos.get(0), Pattern.CASE_INSENSITIVE));
            case "lua" -> lua(load(lua), Pattern.compile(pos.get(0), Pattern.CASE_INSENSITIVE), require(opt, "--out"), opt.get("--unluac"));
            default -> throw new Fail("unknown command " + cmd + "\n" + USAGE);
        }
    }

    static Path path(Map<String, String> opt, String key) { return opt.containsKey(key) ? Path.of(opt.get(key)) : null; }

    static Path require(Map<String, String> opt, String key) {
        if (!opt.containsKey(key)) throw new Fail("missing " + key);
        return Path.of(opt.get(key));
    }

    /** The game logs its own data folder on every start; use the most recently written log. */
    static String detectClient() throws IOException {
        Path root = Path.of(System.getProperty("user.home"), "AppData/LocalLow");
        if (!Files.isDirectory(root)) return null;
        List<Path> logs;
        try (var found = Files.find(root, 3, (p, a) -> a.isRegularFile() && p.endsWith("Player.log")
                && p.getParent().getFileName().toString().startsWith("StellaSora"))) {
            logs = found.sorted(Comparator.comparing((Path p) -> p.toFile().lastModified()).reversed()).toList();
        }
        for (Path log : logs) {
            var m = Pattern.compile("([A-Za-z]:[^'\"\r\n]*?)[\\\\/]StellaSora_Data").matcher(Files.readString(log, StandardCharsets.ISO_8859_1));
            while (m.find()) if (Files.isDirectory(Path.of(m.group(1)))) return m.group(1);
        }
        return null;
    }

    static void printVersion(Path client) throws IOException {
        Path prefs = client.resolve("prefs.dat");
        if (!Files.isRegularFile(prefs)) { System.out.println("client version unknown (no prefs.dat)"); return; }
        System.out.println("client: " + client + ", " + Files.readAllLines(prefs).stream()
            .filter(l -> l.matches("LOCAL_(GAME_VERSION|SERVER_RESOURCE_VERSION):.*")).collect(Collectors.joining(", ")));
    }

    // ===== Commands =====

    static void tables(Map<Long, byte[]> data, Map<Long, byte[]> lua, List<String> names, Path out, Path compare) throws IOException {
        if (out == null && compare == null) throw new Fail("tables needs --out DIR or --compare DIR");
        var schema = schema(lua);
        if (names.equals(List.of("all")))
            names = schema.keySet().stream().filter(n -> data.containsKey(tableHash(n))).sorted().toList();
        int same = 0, differ = 0;
        for (String name : names) {
            byte[] raw = data.get(tableHash(name));
            if (raw == null || !schema.containsKey(name))
                throw new Fail("no table '" + name + "' in this client (names are case-sensitive)");
            String json = toJson(decodeTable(name, raw, schema), "") + "\n";
            if (out != null) write(out.resolve(name + ".json"), json.getBytes(StandardCharsets.UTF_8));
            if (compare != null) {
                Path old = compare.resolve(name + ".json");
                String why = !Files.exists(old) ? "missing in " + compare
                    : Files.readString(old).replace("\r\n", "\n").strip().equals(json.strip()) ? null : "differs";
                if (why == null) same++; else { differ++; System.out.println("  " + name + ": " + why); }
            }
        }
        if (compare != null) {
            var known = Set.copyOf(names);
            System.out.println("identical: " + same + ", different or missing: " + differ);
            if (names.size() > 100) try (var files = Files.list(compare)) {
                System.out.println("only in " + compare + ": " + files.map(f -> f.getFileName().toString().replace(".json", ""))
                    .filter(n -> !known.contains(n)).sorted().toList());
            }
        }
        if (out != null) System.out.println("wrote " + names.size() + " tables to " + out.toAbsolutePath());
    }

    static void text(Map<Long, byte[]> data, Map<Long, byte[]> lua, List<String> names, Path out) throws IOException {
        if (names.equals(List.of("all"))) {
            names = new ArrayList<>();
            for (String lang : List.of("en_US", "ja_JP", "ko_KR", "zh_CN", "zh_TW"))
                for (String table : new TreeSet<>(schema(lua).keySet()))
                    if (data.containsKey(xxh64("language/" + lang + "/" + table + ".json"))) names.add(lang + "/" + table);
        }
        for (String name : names) {
            byte[] raw = data.get(xxh64("language/" + name + ".json"));
            if (raw == null) throw new Fail("no language file '" + name + "', expected e.g. en_US/Item");
            write(out.resolve(name + ".json"), raw);
        }
        System.out.println("wrote " + names.size() + " language files to " + out.toAbsolutePath());
    }

    static void luaFind(Map<Long, byte[]> lua, Pattern re) {
        var hits = new TreeMap<String, Set<String>>();
        for (byte[] chunk : lua.values()) {
            String src = luaPath(chunk);
            if (src == null) continue;
            var found = strings(chunk).stream().filter(s -> re.matcher(s).find()).collect(Collectors.toCollection(TreeSet::new));
            if (!found.isEmpty() || re.matcher(src).find()) hits.put(src, found);
        }
        hits.forEach((src, found) -> System.out.println(src + (found.isEmpty() ? "" : "  " + found.stream().limit(6).toList())
            + (found.size() > 6 ? " +" + (found.size() - 6) + " more, narrow the regex" : "")));
        System.out.println(hits.size() + " scripts");
    }

    static void lua(Map<Long, byte[]> lua, Pattern re, Path out, String unluac) throws Exception {
        java.lang.reflect.Method decompile = null;
        Object config = null;
        if (unluac != null) {
            if (!Files.exists(Path.of(unluac))) throw new Fail("not found: " + unluac);
            var loader = new URLClassLoader(new URL[] { Path.of(unluac).toUri().toURL() });
            var configType = loader.loadClass("unluac.Configuration");
            config = configType.getConstructor().newInstance();
            configType.getField("rawstring").set(config, true); // keep UTF-8 text readable
            decompile = loader.loadClass("unluac.Main").getMethod("decompile", String.class, String.class, configType);
        }
        int n = 0;
        var failed = new ArrayList<String>();
        for (byte[] chunk : lua.values()) {
            String src = luaPath(chunk);
            if (src == null || !re.matcher(src).find()) continue;
            n++;
            Path bytecode = write(out.resolve(src + "c"), chunk);
            if (decompile == null) continue;
            try {
                decompile.invoke(null, bytecode.toString(), out.resolve(src).toString(), config);
                Files.delete(bytecode);
            } catch (java.lang.reflect.InvocationTargetException e) {
                failed.add(src + ": " + e.getCause());
            }
        }
        if (n == 0) throw new Fail("no script path matches " + re);
        System.out.println("wrote " + n + " scripts to " + out.toAbsolutePath());
        failed.forEach(f -> System.out.println("  decompile failed, bytecode kept: " + f));
    }

    static Path write(Path file, byte[] bytes) throws IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        return Files.write(file, bytes);
    }

    // ===== Lua 5.3 chunks =====

    /** Source path stored in the chunk header, relative to the client's Lua folder. */
    static String luaPath(byte[] c) {
        if (c.length < 36 || c[0] != 0x1b || c[1] != 'L') return null;
        int len = c[34] & 255, at = 35;
        if (len == 0) return null;
        if (len == 255) { len = (int) ByteBuffer.wrap(c, 35, 8).order(ByteOrder.LITTLE_ENDIAN).getLong(); at = 43; }
        String s = new String(c, at, len - 1, StandardCharsets.UTF_8).replace('\\', '/');
        int root = s.lastIndexOf("/Lua/");
        s = root < 0 ? s.replaceFirst("^@", "") : s.substring(root + 5);
        return s.contains("..") || s.contains(":") || s.startsWith("/") ? null : s;
    }

    static Set<String> strings(byte[] c) {
        var out = new LinkedHashSet<String>();
        for (int i = 35, start = 35; i <= c.length; i++) {
            if (i < c.length && c[i] >= 0x20 && c[i] < 0x7f) continue;
            if (start < i && c[start] == i - start) start++; // length byte that happens to be printable
            if (i - start >= 4) out.add(new String(c, start, Math.min(i - start, 160), StandardCharsets.US_ASCII));
            start = i + 1;
        }
        return out;
    }

    // ===== Tables =====

    record Field(String name, int type, boolean repeated, String message) {}

    static long tableHash(String name) { return xxh64("bin/" + name + ".bytes"); }

    /** Message definitions from the client_table.proto descriptor set shipped in lua.arcx. */
    static Map<String, Map<Integer, Field>> schema(Map<Long, byte[]> lua) {
        var schema = new HashMap<String, Map<Integer, Field>>();
        for (byte[] entry : lua.values()) {
            if (entry.length < 40 || entry[0] != 0x0a) continue;
            for (var file : parse(entry)) {
                var f = parse((byte[]) file.value);
                if (!"client_table.proto".equals(f.isEmpty() ? null : str(f, 1))) continue;
                for (var m : f) {
                    if (m.number != 4) continue;
                    var msg = parse((byte[]) m.value);
                    var fields = new TreeMap<Integer, Field>();
                    for (var d : msg) {
                        if (d.number != 2) continue;
                        var fd = parse((byte[]) d.value);
                        String type = str(fd, 6);
                        fields.put((int) num(fd, 3), new Field(str(fd, 1), (int) num(fd, 5), num(fd, 4) == 3,
                            type == null ? null : type.substring(type.lastIndexOf('.') + 1)));
                    }
                    schema.put(str(msg, 1), fields);
                }
            }
        }
        if (schema.isEmpty()) throw new Fail("client_table.proto not found in lua.arcx; the client format has changed");
        return schema;
    }

    static Map<String, Object> decodeTable(String name, byte[] raw, Map<String, Map<Integer, Field>> schema) {
        var b = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
        if (b.getInt() != TABLE_MAGIC) throw new Fail(name + ": bad table magic; the client format has changed");
        b.position(b.position() + 2 + b.getShort(b.position()));
        boolean keyed = b.get() == 1;
        int keyType = b.get(), count = b.getInt();
        var rows = new LinkedHashMap<String, Object>();
        for (int i = 0; i < count; i++) {
            String key = !keyed ? String.valueOf(i) : switch (keyType) {
                case 0 -> new String(take(b), StandardCharsets.UTF_8);
                case 1 -> String.valueOf(b.getInt());
                case 2 -> String.valueOf(b.getLong());
                default -> throw new Fail(name + ": unknown key type " + keyType);
            };
            if (rows.put(key, message(name, take(b), schema)) != null) throw new Fail(name + ": duplicate key " + key);
        }
        if (b.hasRemaining()) throw new Fail(name + ": " + b.remaining() + " undecoded bytes");
        return rows;
    }

    static byte[] take(ByteBuffer b) {
        byte[] out = new byte[b.getShort() & 0xffff];
        b.get(out);
        return out;
    }

    /** Fields in declaration order; default values are omitted, as in resources/bin. */
    @SuppressWarnings("unchecked")
    static Map<String, Object> message(String type, byte[] raw, Map<String, Map<Integer, Field>> schema) {
        var values = new HashMap<Integer, Object>();
        var fields = schema.get(type);
        for (var w : parse(raw)) {
            Field f = fields.get(w.number);
            if (f == null) throw new Fail(type + ": unknown field " + w.number);
            if (!f.repeated) { values.put(w.number, scalar(f, w.value, schema)); continue; }
            var list = (List<Object>) values.computeIfAbsent(w.number, k -> new ArrayList<>());
            boolean packed = w.value instanceof byte[] && f.type != 9 && f.type != 11;
            if (!packed) { list.add(scalar(f, w.value, schema)); continue; }
            var b = ByteBuffer.wrap((byte[]) w.value).order(ByteOrder.LITTLE_ENDIAN);
            while (b.hasRemaining()) list.add(scalar(f, f.type == 2 ? (Object) b.getInt() : (Object) varint(b), schema));
        }
        var out = new LinkedHashMap<String, Object>();
        fields.forEach((n, f) -> {
            Object v = values.get(n);
            if (v != null && !v.equals(0L) && !v.equals(0f) && !v.equals(false) && !v.equals("")) out.put(f.name, v);
        });
        return out;
    }

    static Object scalar(Field f, Object v, Map<String, Map<Integer, Field>> schema) {
        return switch (f.type) {
            case 2 -> Float.intBitsToFloat((Integer) v);
            case 3 -> v;
            case 5 -> (long) ((Long) v).intValue();
            case 8 -> (Long) v != 0;
            case 9 -> new String((byte[]) v, StandardCharsets.UTF_8);
            case 11 -> message(f.message, (byte[]) v, schema);
            default -> throw new Fail("unsupported protobuf type " + f.type + " for field " + f.name);
        };
    }

    // ===== Protobuf wire format =====

    record Wire(int number, Object value) {}

    static List<Wire> parse(byte[] raw) {
        var out = new ArrayList<Wire>();
        var b = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
        while (b.hasRemaining()) {
            int tag = (int) varint(b);
            Object v = switch (tag & 7) {
                case 0 -> varint(b);
                case 1 -> b.getLong();
                case 2 -> { byte[] s = new byte[(int) varint(b)]; b.get(s); yield s; }
                case 5 -> b.getInt();
                default -> throw new Fail("bad protobuf wire type " + (tag & 7));
            };
            out.add(new Wire(tag >>> 3, v));
        }
        return out;
    }

    static long varint(ByteBuffer b) {
        long r = 0;
        for (int s = 0; ; s += 7) {
            byte x = b.get();
            r |= (long) (x & 127) << s;
            if (x >= 0) return r;
        }
    }

    static String str(List<Wire> m, int n) {
        for (var w : m) if (w.number == n) return new String((byte[]) w.value, StandardCharsets.UTF_8);
        return null;
    }

    static long num(List<Wire> m, int n) {
        for (var w : m) if (w.number == n) return (Long) w.value;
        return 0;
    }

    // ===== JSON =====

    static String toJson(Object v, String pad) {
        String in = pad + "  ";
        if (v instanceof Map<?, ?> m) return m.isEmpty() ? "{}" : m.entrySet().stream()
            .map(e -> in + quote((String) e.getKey()) + ": " + toJson(e.getValue(), in)).collect(Collectors.joining(",\n", "{\n", "\n" + pad + "}"));
        if (v instanceof List<?> l) return l.isEmpty() ? "[]" : l.stream()
            .map(e -> in + toJson(e, in)).collect(Collectors.joining(",\n", "[\n", "\n" + pad + "]"));
        return v instanceof String s ? quote(s) : String.valueOf(v);
    }

    static String quote(String s) {
        var o = new StringBuilder("\"");
        for (char c : s.toCharArray()) switch (c) {
            case '"' -> o.append("\\\"");
            case '\\' -> o.append("\\\\");
            case '\n' -> o.append("\\n");
            case '\r' -> o.append("\\r");
            case '\t' -> o.append("\\t");
            default -> { if (c < 32) o.append(String.format("\\u%04x", (int) c)); else o.append(c); }
        }
        return o.append('"').toString();
    }

    // ===== ARCX container =====

    static Map<Long, byte[]> load(Path file) throws IOException {
        byte[] all = Files.readAllBytes(file);
        var h = ByteBuffer.wrap(all).order(ByteOrder.LITTLE_ENDIAN);
        int magic = h.getInt(), version = h.getInt();
        if (magic != ARCX_MAGIC || version != ARCX_VERSION)
            throw new Fail(String.format("%s: unsupported ARCX magic=%x version=%x; the client format has changed", file, magic, version));
        h.getInt(); // flags
        int indexSize = h.getInt(), packedSize = h.getInt(), count = h.getInt();
        byte[] packed = Arrays.copyOfRange(all, 24, 24 + packedSize);
        for (int i = 0; i < packed.length; i++) packed[i] ^= INDEX_KEY[i % INDEX_KEY.length];
        var index = ByteBuffer.wrap(lz4(packed, 0, packedSize, indexSize)).order(ByteOrder.LITTLE_ENDIAN);
        return IntStream.range(0, count).parallel().boxed().collect(Collectors.toConcurrentMap(i -> index.getLong(i * 20), i ->
            xxtea(lz4(all, index.getInt(i * 20 + 8), index.getInt(i * 20 + 16), index.getInt(i * 20 + 12)))));
    }

    static byte[] lz4(byte[] in, int at, int size, int outSize) {
        byte[] out = new byte[outSize];
        int i = at, end = at + size, o = 0;
        while (i < end) {
            int token = in[i++] & 255, lit = token >> 4, match = token & 15, x;
            if (lit == 15) do { x = in[i++] & 255; lit += x; } while (x == 255);
            System.arraycopy(in, i, out, o, lit);
            i += lit;
            o += lit;
            if (i >= end) break;
            int back = in[i] & 255 | (in[i + 1] & 255) << 8;
            i += 2;
            if (match == 15) do { x = in[i++] & 255; match += x; } while (x == 255);
            for (int k = match + 4; k > 0; k--, o++) out[o] = out[o - back];
        }
        if (o != outSize) throw new Fail("LZ4 size mismatch");
        return out;
    }

    static byte[] xxtea(byte[] raw) {
        int[] v = ints(raw);
        int n = v.length;
        if (n < 2) return raw;
        int y = v[0];
        for (int sum = (6 + 52 / n) * 0x9E3779B9; sum != 0; sum -= 0x9E3779B9)
            for (int p = n - 1, e = sum >>> 2 & 3; p >= 0; p--) {
                int z = v[p > 0 ? p - 1 : n - 1];
                y = v[p] -= (z >>> 5 ^ y << 2) + (y >>> 3 ^ z << 4) ^ (sum ^ y) + (TEXT_KEY[p & 3 ^ e] ^ z);
            }
        int size = v[n - 1];
        if (size < 0 || size > n * 4 - 4) throw new Fail("XXTEA decryption failed; the client key has changed");
        var b = ByteBuffer.allocate(n * 4).order(ByteOrder.LITTLE_ENDIAN);
        b.asIntBuffer().put(v);
        return Arrays.copyOf(b.array(), size);
    }

    static int[] ints(byte[] raw) {
        int[] v = new int[raw.length / 4];
        ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(v);
        return v;
    }

    /** xxHash64, seed 0, of the lowercase path. */
    static long xxh64(String path) {
        final long p1 = 0x9E3779B185EBCA87L, p2 = 0xC2B2AE3D27D4EB4FL, p3 = 0x165667B19E3779F9L, p4 = 0x85EBCA77C2B2AE63L, p5 = 0x27D4EB2F165667C5L;
        byte[] s = path.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8);
        var b = ByteBuffer.wrap(s).order(ByteOrder.LITTLE_ENDIAN);
        long h;
        if (s.length >= 32) {
            long[] a = { p1 + p2, p2, 0, -p1 };
            while (b.remaining() >= 32) for (int i = 0; i < 4; i++) a[i] = Long.rotateLeft(a[i] + b.getLong() * p2, 31) * p1;
            h = Long.rotateLeft(a[0], 1) + Long.rotateLeft(a[1], 7) + Long.rotateLeft(a[2], 12) + Long.rotateLeft(a[3], 18);
            for (long x : a) h = (h ^ Long.rotateLeft(x * p2, 31) * p1) * p1 + p4;
        } else h = p5;
        h += s.length;
        while (b.remaining() >= 8) h = Long.rotateLeft(h ^ Long.rotateLeft(b.getLong() * p2, 31) * p1, 27) * p1 + p4;
        if (b.remaining() >= 4) h = Long.rotateLeft(h ^ (b.getInt() & 0xffffffffL) * p1, 23) * p2 + p3;
        while (b.hasRemaining()) h = Long.rotateLeft(h ^ (b.get() & 255) * p5, 11) * p1;
        h = (h ^ h >>> 33) * p2;
        h = (h ^ h >>> 29) * p3;
        return h ^ h >>> 32;
    }
}
