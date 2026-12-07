package com.mike.habitrainskins.client.usp;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;

/** Immutable source rig. Coordinates match the Java Bedrock renderer (Y down).
 * Only numeric visual tracks are evaluated; no pack scripts or gameplay data. */
public final class UspRig {
    private static final float DEG = (float) Math.PI / 180;
    private final List<Bone> bones;
    private final Map<String, Integer> indices;
    private final Map<String, Clip> clips;
    private final Vector3f itemGrip;
    private final Set<String> hiddenBones;
    private final Matrix4f cachedDisplayBasis;
    private final Matrix4f cachedFirstPersonBasis;
    private final Matrix4f cachedShellShootOrigin;

    public UspRig(JsonObject data) {
        itemGrip = data.has("item_grip") ? vector(data.get("item_grip"), 0) : null;
        Set<String> hidden = new HashSet<>();
        if (data.has("hidden_bones"))
            for (var bone : data.getAsJsonArray("hidden_bones")) hidden.add(bone.getAsString());
        hiddenBones = Set.copyOf(hidden);
        Map<String, Integer> parsedIndices = new HashMap<>();
        List<Bone> parsed = new ArrayList<>();
        for (JsonElement element : data.getAsJsonArray("bones")) {
            var b = element.getAsJsonObject();
            String name = b.get("name").getAsString();
            parsedIndices.put(name, parsed.size());
            List<Face> faces = new ArrayList<>();
            for (JsonElement q : b.getAsJsonArray("quads")) {
                JsonObject face = q.getAsJsonObject();
                JsonArray rawVertices = face.getAsJsonArray("vertices");
                float[][] vertices = new float[4][5];
                for (int i = 0; i < 4; i++) {
                    JsonArray rv = rawVertices.get(i).getAsJsonArray();
                    for (int c = 0; c < 5; c++) vertices[i][c] = rv.get(c).getAsFloat();
                }
                faces.add(new Face(vertices, vector(face.get("normal"), 0)));
            }
            parsed.add(new Bone(name, b.has("parent") ? b.get("parent").getAsString() : null,
                    vector(b.get("pivot"), 0), vector(b.get("rotation"), 0), b.get("material").getAsInt(),
                    List.copyOf(faces)));
        }
        bones = List.copyOf(parsed);
        indices = Map.copyOf(parsedIndices);
        Map<String, Clip> parsedClips = new LinkedHashMap<>();
        for (var entry : data.getAsJsonObject("animations").entrySet()) {
            var clip = entry.getValue().getAsJsonObject();
            Map<String, Map<String, Track>> tracks = new HashMap<>();
            for (var bone : clip.getAsJsonObject("bones").entrySet()) {
                Map<String, Track> channels = new HashMap<>();
                for (var channel : bone.getValue().getAsJsonObject().entrySet())
                    channels.put(channel.getKey(), new Track(channel.getValue()));
                tracks.put(bone.getKey(), Map.copyOf(channels));
            }
            parsedClips.put(entry.getKey(), new Clip(clip.get("animation_length").getAsFloat(), Map.copyOf(tracks)));
        }
        clips = Map.copyOf(parsedClips);
        for (Bone bone : bones)
            if (bone.parent != null && !indices.containsKey(bone.parent))
                throw new IllegalArgumentException("Missing USP parent: " + bone.parent);
        cachedDisplayBasis = computeDisplayBasis();
        cachedFirstPersonBasis = computeFirstPersonBasis();
        int shellIndex = index("shell");
        cachedShellShootOrigin = shellIndex >= 0 && clips.containsKey("shoot")
                ? new Matrix4f(pose("shoot", .0167f, "", 0)[shellIndex]) : null;
    }

    public List<Bone> bones() { return bones; }
    public float duration(String clip) {
        Clip animation = clips.get(clip);
        return animation == null ? 0f : animation.length;
    }
    public int index(String name) { return name == null ? -1 : indices.getOrDefault(name, -1); }

    public Vector3f channel(String clip, String bone, String channel, float seconds, float fallback) {
        var animation = clips.get(clip);
        var channels = animation == null ? null : animation.tracks.get(bone);
        var track = channels == null ? null : channels.get(channel);
        return track == null ? new Vector3f(fallback) : track.sample(seconds);
    }

    private Vector3f layered(String action, String movement, String bone, String channel,
                             float seconds, float movementSeconds, float fallback) {
        String clip = "static_idle";
        if (clips.containsKey(action) && clips.get(action).tracks.getOrDefault(bone, Map.of()).containsKey(channel))
            clip = action;
        if (clips.containsKey(movement) && clips.get(movement).tracks.getOrDefault(bone, Map.of()).containsKey(channel))
            return channel(movement, bone, channel, movementSeconds, fallback);
        return channel(clip, bone, channel, seconds, fallback);
    }

    public Matrix4f[] pose(String action, float seconds, String movement, float movementSeconds) {
        Matrix4f[] result = new Matrix4f[bones.size()];
        boolean[] visiting = new boolean[bones.size()];
        for (int i = 0; i < bones.size(); i++)
            evaluate(i, result, visiting, action, seconds, movement, movementSeconds);
        return result;
    }

    /** Parent-relative transforms for hierarchy-preserving transitions, including zero-scale keys. */
    public Matrix4f[] localPose(String action, float seconds, String movement, float movementSeconds) {
        Matrix4f[] result = new Matrix4f[bones.size()];
        for (int i = 0; i < bones.size(); i++) {
            Bone bone = bones.get(i);
            int parent = index(bone.parent);
            float px = bone.pivot.x, py = bone.pivot.y, pz = bone.pivot.z;
            if (parent >= 0) {
                Vector3f pp = bones.get(parent).pivot;
                px -= pp.x; py -= pp.y; pz -= pp.z;
            }
            Vector3f position = layered(action, movement, bone.name, "position", seconds, movementSeconds, 0);
            Vector3f rotation = layered(action, movement, bone.name, "rotation", seconds, movementSeconds, 0);
            Vector3f scale = layered(action, movement, bone.name, "scale", seconds, movementSeconds, 1);
            result[i] = new Matrix4f().translate(px + position.x, -py - position.y, pz + position.z)
                    .rotateZYX(bone.rotation.z * DEG, bone.rotation.y * DEG, bone.rotation.x * DEG)
                    .rotateZYX(rotation.z * DEG, rotation.y * DEG, rotation.x * DEG).scale(scale);
        }
        return result;
    }

    private Matrix4f evaluate(int i, Matrix4f[] pose, boolean[] visiting, String action, float seconds,
                              String movement, float movementSeconds) {
        if (pose[i] != null) return pose[i];
        if (visiting[i]) throw new IllegalArgumentException("Cyclic USP rig");
        visiting[i] = true;
        Bone bone = bones.get(i);
        int parent = index(bone.parent);
        Matrix4f matrix = parent < 0 ? new Matrix4f()
                : new Matrix4f(evaluate(parent, pose, visiting, action, seconds, movement, movementSeconds));
        float px = bone.pivot.x, py = bone.pivot.y, pz = bone.pivot.z;
        if (parent >= 0) {
            Vector3f pp = bones.get(parent).pivot;
            px -= pp.x; py -= pp.y; pz -= pp.z;
        }
        Vector3f position = layered(action, movement, bone.name, "position", seconds, movementSeconds, 0);
        Vector3f rotation = layered(action, movement, bone.name, "rotation", seconds, movementSeconds, 0);
        Vector3f scale = layered(action, movement, bone.name, "scale", seconds, movementSeconds, 1);
        matrix.translate(px + position.x, -py - position.y, pz + position.z)
                .rotateZYX(bone.rotation.z * DEG, bone.rotation.y * DEG, bone.rotation.x * DEG)
                .rotateZYX(rotation.z * DEG, rotation.y * DEG, rotation.x * DEG).scale(scale);
        visiting[i] = false;
        return pose[i] = matrix;
    }

    public static Matrix4f itemBasis() {
        // Exact grip maps to the established pistol palm anchor (3.85,7.6,8).
        return new Matrix4f().translate(5.8075f, 4.18f, 8.006444f)
                .rotateY(-(float) Math.PI / 2).scale(-.72f, -.72f, .72f);
    }

    private Matrix4f computeDisplayBasis() {
        if (itemGrip == null) return itemBasis();
        Matrix4f basis = new Matrix4f().rotateY(-(float) Math.PI / 2).scale(-.72f, -.72f, .72f);
        Vector3f grip = basis.transformPosition(new Vector3f(itemGrip.x, -itemGrip.y, itemGrip.z));
        return new Matrix4f().translate(3.85f - grip.x, 7.6f - grip.y, 8 - grip.z).mul(basis);
    }

    public Matrix4f displayBasis() {
        return new Matrix4f(cachedDisplayBasis);
    }

    public boolean visible(Bone bone) { return visible(bone.name) && !hiddenBones.contains(bone.name); }

    private Matrix4f computeFirstPersonBasis() {
        int cameraIndex = index("idle_view");
        if (cameraIndex < 0) return new Matrix4f().rotateZ((float) Math.PI);
        Bone camera = bones.get(cameraIndex);
        return new Matrix4f().rotateZ((float) Math.PI)
                .rotateX(-camera.rotation.x * DEG).rotateY(-camera.rotation.y * DEG)
                .rotateZ(-camera.rotation.z * DEG)
                .translate(-camera.pivot.x, camera.pivot.y, -camera.pivot.z);
    }

    public Matrix4f firstPersonBasis() {
        return new Matrix4f(cachedFirstPersonBasis);
    }

    Matrix4f shellShootOrigin() {
        return cachedShellShootOrigin;
    }

    public static boolean visible(String name) {
        // These are functional anchors, hidden chamber ammo and optional tactical rails,
        // not gun surfaces. First-person arms are drawn with the player's own skin.
        return !name.equals("righthand_pos") && !name.equals("lefthand_pos")
                && !name.equals("bullet") && !name.startsWith("handguard_tactical");
    }

    public record Bone(String name, String parent, Vector3f pivot, Vector3f rotation,
                       int material, List<Face> faces) { }
    public record Face(float[][] vertices, Vector3f normal) { }
    private record Clip(float length, Map<String, Map<String, Track>> tracks) { }
    private record Key(float time, Vector3f pre, Vector3f post, boolean smooth) { }

    /** Includes constant scalars, vectors, pre/post discontinuities and Catmull-Rom. */
    public static final class Track {
        private final Key[] keys;

        public Track(JsonElement value) {
            List<Key> parsed = new ArrayList<>();
            if (!value.isJsonObject()) {
                Vector3f constant = vector(value, 0);
                parsed.add(new Key(0, constant, constant, false));
            } else {
                for (var entry : value.getAsJsonObject().entrySet()) {
                    JsonElement v = entry.getValue();
                    boolean smooth = v.isJsonObject() && v.getAsJsonObject().has("lerp_mode")
                            && v.getAsJsonObject().get("lerp_mode").getAsString().equals("catmullrom");
                    JsonElement pre = v.isJsonObject() ? v.getAsJsonObject().get("pre") : v;
                    JsonElement post = v.isJsonObject() ? v.getAsJsonObject().get("post") : v;
                    if (post == null) post = pre;
                    if (pre == null) pre = post;
                    parsed.add(new Key(Float.parseFloat(entry.getKey()), vector(pre, 0), vector(post, 0), smooth));
                }
                parsed.sort(java.util.Comparator.comparingDouble(Key::time));
            }
            if (parsed.isEmpty()) throw new IllegalArgumentException("Empty USP animation track");
            keys = parsed.toArray(Key[]::new);
        }

        public Vector3f sample(float seconds) {
            if (seconds <= keys[0].time) return new Vector3f(keys[0].post);
            int last = keys.length - 1;
            if (seconds >= keys[last].time) return new Vector3f(keys[last].post);
            int lo = 0, hi = last;
            while (lo + 1 < hi) {
                int mid = (lo + hi) >>> 1;
                if (keys[mid].time <= seconds) lo = mid;
                else hi = mid;
            }
            Key a = keys[lo], b = keys[hi];
            if (seconds == b.time) return new Vector3f(b.post);
            float t = (seconds - a.time) / (b.time - a.time);
            if (!a.smooth && !b.smooth) return new Vector3f(a.post).lerp(b.pre, t);
            Vector3f p0 = keys[Math.max(0, hi - 2)].post;
            Vector3f p3 = keys[Math.min(last, hi + 1)].pre;
            float t2 = t * t, t3 = t2 * t;
            return new Vector3f(
                    catmullRom(p0.x, a.post.x, b.pre.x, p3.x, t, t2, t3),
                    catmullRom(p0.y, a.post.y, b.pre.y, p3.y, t, t2, t3),
                    catmullRom(p0.z, a.post.z, b.pre.z, p3.z, t, t2, t3));
        }

        private static float catmullRom(float v0, float v1, float v2, float v3, float t, float t2, float t3) {
            return .5f * (2 * v1 + (-v0 + v2) * t
                    + (2 * v0 - 5 * v1 + 4 * v2 - v3) * t2
                    + (-v0 + 3 * v1 - 3 * v2 + v3) * t3);
        }
    }

    private static Vector3f vector(JsonElement value, float fallback) {
        if (value == null) return new Vector3f(fallback);
        if (value.isJsonPrimitive()) return new Vector3f(value.getAsFloat());
        JsonArray array = value.getAsJsonArray();
        return new Vector3f(array.get(0).getAsFloat(), array.get(1).getAsFloat(), array.get(2).getAsFloat());
    }
}
