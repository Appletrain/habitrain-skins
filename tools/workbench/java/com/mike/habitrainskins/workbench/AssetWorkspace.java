package com.mike.habitrainskins.workbench;

import com.google.gson.*;
import com.mike.habitrainskins.client.motion.MotionProfile;
import com.mike.habitrainskins.client.usp.UspRig;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;

/** Source edits are atomic, reversible, and restricted to this project's resources. */
public final class AssetWorkspace {
    public static final Gson JSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    public final Path project, source, output, history, exports;
    private final Deque<Edit> undo = new ArrayDeque<>();
    private final Map<Path, byte[]> rollback = new LinkedHashMap<>();
    private record Edit(Path path, byte[] before) { }
    public AssetWorkspace(Path project) throws IOException {
        this.project = project.toRealPath();
        source = this.project.resolve("src/main/resources").toRealPath();
        if (!source.startsWith(this.project)) throw new IOException("资源目录必须在项目内");
        output = this.project.resolve("build/resources/main");
        history = this.project.resolve("build/workbench-history");
        exports = this.project.resolve("build/workbench-exports");
        Files.createDirectories(history); Files.createDirectories(exports);
    }
    public Path asset(String relative) throws IOException {
        Path path = source.resolve(relative).normalize();
        if (!path.startsWith(source.resolve("assets")) || !path.toString().endsWith(".json"))
            throw new IOException("仅允许编辑项目 assets 中的 JSON");
        for (Path p = path; p != null && p.startsWith(source); p = p.getParent())
            if (Files.isSymbolicLink(p)) throw new IOException("资源路径不能包含符号链接");
        return path;
    }
    public JsonObject read(String relative) throws IOException {
        return JsonParser.parseString(Files.readString(asset(relative))).getAsJsonObject();
    }
    public void save(String relative, JsonObject json) throws IOException {
        Path path = asset(relative);
        validate(path, json);
        byte[] before = Files.exists(path) ? Files.readAllBytes(path) : null;
        if (before != null) atomic(history.resolve(System.nanoTime() + "-" + path.getFileName()), before);
        atomic(path, (JSON.toJson(json) + "\n").getBytes(StandardCharsets.UTF_8));
        undo.push(new Edit(path, before));
    }
    public boolean undo() throws IOException {
        if (undo.isEmpty()) return false;
        Edit edit = undo.peek();
        if (edit.before == null) Files.deleteIfExists(edit.path); else atomic(edit.path, edit.before);
        undo.pop(); return true;
    }
    public static void atomic(Path path, byte[] bytes) throws IOException {
        Files.createDirectories(path.getParent());
        Path temporary = Files.createTempFile(path.getParent(), ".workbench-", ".tmp");
        try {
            Files.write(temporary, bytes);
            try { Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException e) { Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING); }
        } finally { Files.deleteIfExists(temporary); }
    }
    public Map<String, String> fingerprint() throws IOException {
        Map<String, String> result = new TreeMap<>();
        try (var paths = Files.walk(source.resolve("assets"))) {
            for (Path path : paths.filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS)).toList()) {
                if (path.getFileName().toString().startsWith(".workbench-")) continue;
                result.put(source.relativize(path).toString(), Files.getLastModifiedTime(path) + ":" + Files.size(path));
            }
        }
        return result;
    }
    /** Validate the entire batch before exposing any files to the resource manager. */
    public void synchronize(Map<String, String> previous, Map<String, String> next) throws IOException {
        Map<Path, byte[]> changes = new LinkedHashMap<>();
        for (String relative : next.keySet()) {
            if (Objects.equals(previous.get(relative), next.get(relative))) continue;
            Path path = source.resolve(relative);
            byte[] bytes = Files.readAllBytes(path);
            if (relative.endsWith(".json")) {
                try { validate(path, JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject()); }
                catch (RuntimeException e) { throw new IOException(relative + ": " + e.getMessage(), e); }
            }
            if (relative.endsWith(".png") && (bytes.length < 8 || bytes[0] != (byte)137 || bytes[1] != 80
                    || javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(bytes)) == null))
                throw new IOException("PNG 文件未保存完整: " + relative);
            changes.put(output.resolve(relative), bytes);
        }
        rollback.clear();
        for (Path path : changes.keySet()) rollback.put(path, Files.exists(path) ? Files.readAllBytes(path) : null);
        for (String relative : previous.keySet()) if (!next.containsKey(relative)) {
            Path path = output.resolve(relative); rollback.put(path, Files.exists(path) ? Files.readAllBytes(path) : null);
        }
        try {
            for (var entry : changes.entrySet()) atomic(entry.getKey(), entry.getValue());
            for (String relative : previous.keySet()) if (!next.containsKey(relative)) Files.deleteIfExists(output.resolve(relative));
        } catch (IOException error) { rollback(); throw error; }
    }
    public void rollback() throws IOException {
        for (var entry : rollback.entrySet()) {
            if (entry.getValue() == null) Files.deleteIfExists(entry.getKey()); else atomic(entry.getKey(), entry.getValue());
        }
        rollback.clear();
    }
    private static void validate(Path path, JsonObject json) {
        String name = path.getFileName().toString();
        if (path.getParent().getFileName().toString().equals("motion"))
            MotionProfile.parse(json, name.equals("emerald_claw.json") ? 18 : 15);
        if (path.getParent().getFileName().toString().equals("geometry")
                && Set.of("usp_s.json", "deagle.json", "ct_knife.json", "t_knife.json").contains(name)) new UspRig(json);
        finite(json);
    }
    private static void finite(JsonElement json) {
        if (json.isJsonArray()) json.getAsJsonArray().forEach(AssetWorkspace::finite);
        else if (json.isJsonObject()) json.getAsJsonObject().entrySet().forEach(e -> finite(e.getValue()));
        else if (json.isJsonPrimitive() && json.getAsJsonPrimitive().isNumber()
                && !Double.isFinite(json.getAsDouble())) throw new IllegalArgumentException("数值必须有限");
    }
    public String digest(String relative) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(source.resolve(relative))));
    }
    public record Leaf(String pointer, String value) { }
    public static List<Leaf> leaves(JsonElement document) {
        List<Leaf> out = new ArrayList<>(); flatten(document, "", out); return out;
    }
    private static String escape(String key) { return key.replace("~", "~0").replace("/", "~1"); }
    private static void flatten(JsonElement node, String path, List<Leaf> out) {
        if (node.isJsonObject()) node.getAsJsonObject().entrySet().forEach(e -> flatten(e.getValue(), path + "/" + escape(e.getKey()), out));
        else if (node.isJsonArray()) for (int i = 0; i < node.getAsJsonArray().size(); i++) flatten(node.getAsJsonArray().get(i), path + "/" + i, out);
        else out.add(new Leaf(path, node.toString()));
    }
    public static void replace(JsonObject document, String pointer, String value) {
        if (!pointer.startsWith("/") || pointer.length() < 2) throw new IllegalArgumentException("选择一个资源字段");
        String[] parts = pointer.substring(1).split("/", -1);
        JsonElement node = document;
        for (int i = 0; i < parts.length - 1; i++) node = child(node, parts[i]);
        String key = parts[parts.length - 1].replace("~1", "/").replace("~0", "~");
        JsonElement parsed = JsonParser.parseString(value); finite(parsed);
        if (node.isJsonObject()) node.getAsJsonObject().add(key, parsed);
        else node.getAsJsonArray().set(Integer.parseInt(key), parsed);
    }
    private static JsonElement child(JsonElement node, String key) {
        return node.isJsonObject() ? node.getAsJsonObject().get(key.replace("~1", "/").replace("~0", "~"))
                : node.getAsJsonArray().get(Integer.parseInt(key));
    }
}
