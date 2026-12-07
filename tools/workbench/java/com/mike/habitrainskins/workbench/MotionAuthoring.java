package com.mike.habitrainskins.workbench;
import com.google.gson.*;
import java.lang.reflect.*;

/** Exports the exact authored keys, rather than resampling and changing the curve. */
public final class MotionAuthoring {
    private static Object field(Class<?> type, String name) throws Exception {
        Field field = type.getDeclaredField(name); field.setAccessible(true); return field.get(null);
    }
    public static void initialize(String id) throws Exception {
        String relative = "assets/habitrain_skins/motion/" + id + ".json";
        JsonObject root = Workbench.assets.read(relative);
        if (!root.getAsJsonObject("tracks").isEmpty()) throw new IllegalArgumentException("已有动作关键帧，请先编辑或撤销；不会覆盖已有动作");
        root.add("tracks", defaults(id));
        Workbench.assets.save(relative, root);
        Workbench.reload(true);
    }
    public static JsonObject defaults(String id) throws Exception {
        JsonObject tracks = new JsonObject();
        if (id.equals("emerald_claw")) {
            Class<?> type = Class.forName("com.mike.habitrainskins.client.claw.ClawKeyframes");
            tracks.add("draw", AssetWorkspace.JSON.toJsonTree(field(type, "DRAW")));
            tracks.add("attack", AssetWorkspace.JSON.toJsonTree(field(type, "ATTACK")));
            tracks.add("idle", AssetWorkspace.JSON.toJsonTree(new Object[]{field(type, "IDLE_KEY")}));
        } else if (id.equals("astral_wand")) {
            Class<?> type = Class.forName("com.mike.habitrainskins.client.wand.WandKeyframes");
            for (String name : new String[]{"DRAW", "CHARGE", "SMASH", "SWEEP", "FLOURISH"}) {
                Object track = field(type, name);
                for (String view : new String[]{"first", "third"}) {
                    Method accessor = track.getClass().getDeclaredMethod(view); accessor.setAccessible(true);
                    tracks.add(name.toLowerCase(java.util.Locale.ROOT) + "_" + view, AssetWorkspace.JSON.toJsonTree(accessor.invoke(track)));
                }
            }
        } else throw new IllegalArgumentException("此皮肤的动作在 geometry JSON 中编辑");
        return tracks;
    }
}
