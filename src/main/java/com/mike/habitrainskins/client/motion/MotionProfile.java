package com.mike.habitrainskins.client.motion;

import com.google.gson.JsonObject;
import java.util.LinkedHashMap;
import java.util.Map;

/** Optional resource-pack overrides. Missing tracks keep the authored Java poses. */
public final class MotionProfile {
    private record Key(float tick, float[] values) { }
    private final Map<String, Key[]> tracks;
    private MotionProfile(Map<String, Key[]> tracks) { this.tracks = Map.copyOf(tracks); }

    public static MotionProfile parse(JsonObject json, int channels) {
        if (json == null || !json.has("format") || json.get("format").getAsInt() != 1)
            throw new IllegalArgumentException("动作文件 format 必须为 1");
        if (!json.has("tracks") || !json.get("tracks").isJsonObject())
            throw new IllegalArgumentException("动作文件缺少 tracks 对象");
        Map<String, Key[]> tracks = new LinkedHashMap<>();
        for (var entry : json.getAsJsonObject("tracks").entrySet()) {
            var array = entry.getValue().getAsJsonArray();
            if (array.isEmpty() || array.size() > 4096) throw new IllegalArgumentException("动作轨道必须有 1–4096 个关键帧");
            Key[] keys = new Key[array.size()];
            float previous = -1;
            for (int i = 0; i < keys.length; i++) {
                var key = array.get(i).getAsJsonObject();
                float tick = key.get("tick").getAsFloat();
                var values = key.getAsJsonArray("values");
                if (!Float.isFinite(tick) || tick < 0 || tick > 24000 || tick <= previous || values.size() != channels)
                    throw new IllegalArgumentException(entry.getKey() + ": tick 必须递增，values 长度必须为 " + channels);
                float[] data = new float[channels];
                for (int c = 0; c < channels; c++) {
                    data[c] = values.get(c).getAsFloat();
                    if (!Float.isFinite(data[c]) || Math.abs(data[c]) > 100000)
                        throw new IllegalArgumentException("动作通道必须为有限数值");
                }
                keys[i] = new Key(tick, data);
                previous = tick;
            }
            tracks.put(entry.getKey(), keys);
        }
        return new MotionProfile(tracks);
    }

    public boolean hasTrack(String track) {
        return tracks.containsKey(track);
    }

    public float[] sample(String track, float tick, float[] fallback) {
        Key[] keys = tracks.get(track);
        if (keys == null) return fallback;
        if (tick <= keys[0].tick) return keys[0].values.clone();
        int last = keys.length - 1;
        if (tick >= keys[last].tick) return keys[last].values.clone();
        int lo = 0, hi = last;
        while (lo + 1 < hi) {
            int mid = (lo + hi) >>> 1;
            if (keys[mid].tick <= tick) lo = mid;
            else hi = mid;
        }
        Key a = keys[lo], b = keys[hi];
        if (tick == b.tick) return b.values.clone();
        float duration = b.tick - a.tick, t = (tick - a.tick) / duration;
        float t2 = t * t, t3 = t2 * t;
        float h00 = 2 * t3 - 3 * t2 + 1;
        float h10 = t3 - 2 * t2 + t;
        float h01 = -2 * t3 + 3 * t2;
        float h11 = t3 - t2;
        float[] out = new float[a.values.length];
        for (int c = 0; c < out.length; c++) {
            float m0 = tangent(keys, lo, c) * duration, m1 = tangent(keys, hi, c) * duration;
            out[c] = h00 * a.values[c] + h10 * m0 + h01 * b.values[c] + h11 * m1;
            out[c] = Math.max(Math.min(a.values[c], b.values[c]),
                    Math.min(Math.max(a.values[c], b.values[c]), out[c]));
        }
        return out;
    }

    private static float tangent(Key[] keys, int i, int c) {
        if (i == 0 || i == keys.length - 1) return 0;
        float before = (keys[i].values[c] - keys[i-1].values[c]) / (keys[i].tick - keys[i-1].tick);
        float after = (keys[i+1].values[c] - keys[i].values[c]) / (keys[i+1].tick - keys[i].tick);
        return before * after <= 0 ? 0 : 2 * before * after / (before + after);
    }
}
