package com.mike.habitrainskins.workbench;

import com.mike.habitrainskins.client.claw.ClawTimeline;
import com.mike.habitrainskins.client.wand.WandTimeline;
import com.mike.habitrainskins.client.knife.*;
import com.mike.habitrainskins.client.usp.*;
import com.mike.habitrainskins.client.pistol.ImportedPistol;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.client.Minecraft;
import java.util.List;

/** Every seek replays production state machines, including their interruption history. */
public final class PreviewMotion {
    public static boolean rendering;
    public static final List<String> ACTIONS = List.of("待机", "拔出", "攻击", "蓄力释放", "短按取消", "连续打断", "检视", "换弹", "击杀收势");
    public String id = "emerald_claw";
    public int action;
    public String rawClip = "";
    public float seconds, speed = 1, duration = 9;
    public boolean playing = true, loop = true;
    private ClawTimeline claw = new ClawTimeline();
    private WandTimeline wand = new WandTimeline();
    private McsKnifeTimeline knife;
    private float partial;
    public boolean applies(LivingEntity player) {
        return (rendering || Workbench.scene) && player == Minecraft.getInstance().player;
    }
    public void seek(float time) {
        seconds = Math.max(0, Math.min(duration, time));
        claw = new ClawTimeline(); wand = new WandTimeline();
        McsKnifeRig rig = McsKnifeModels.rig(id);
        knife = rig == null ? null : new McsKnifeTimeline(rig.source().duration("draw"),
                rig.source().duration("melee_push"), rig.source().duration("inspect"));
        int age = (int)(seconds * 20); partial = seconds * 20 - age;
        int warm = action == 1 ? 0 : 45;
        for (int i = 0; i <= warm + age; i++) {
            int t = i - warm;
            boolean charge = (action == 3 || action == 4 || action == 8) && t >= 0 && t < (action == 4 ? 2 : 16);
            boolean swing = (action == 2 || action == 5 || action == 6) && (t == 0 || (action == 5 && (t == 32 || t == 45)));
            claw.tick(charge, swing, swing ? 0 : 1);
            wand.tick(charge, swing, swing ? 0 : 1);
            if (action == 8 && t == 19) wand.killed();
            if (knife != null) knife.tick(charge, charge ? t + 1 : 0, 8, swing, swing ? 0 : 1);
        }
    }
    public ClawTimeline.Pose claw() { return claw.pose(partial); }
    public WandTimeline.Pose wand() { return wand.pose(partial); }
    public McsKnifeTimeline.Frame knife() {
        return !rawClip.isEmpty() ? new McsKnifeTimeline.Frame(rawClip, seconds, null, 1)
                : knife == null ? McsKnifeTimeline.Frame.IDLE : knife.frame(partial);
    }
    public ClawTimeline.CameraMotion clawCamera() { return claw.cameraMotion(partial); }
    public UspAnimation.Frame pistol() {
        ImportedPistol type = id.equals("deagle") ? ImportedPistol.DEAGLE : ImportedPistol.USP_S;
        UspRig rig = UspPistolModels.rig(type);
        String clip = switch (action) { case 1 -> "draw"; case 2, 3, 5 -> "shoot"; case 6 -> "inspect"; case 7 -> "reload_empty"; default -> "static_idle"; };
        if (!rawClip.isEmpty()) return new UspAnimation.Frame(rawClip,
                rig==null?seconds:Math.min(seconds,rig.duration(rawClip)),"",0,rawClip.equals("shoot")?seconds:-1);
        float time = seconds;
        float shot = (action == 2 || action == 3 || action == 5) ? time : -1;
        if (rig != null && time > rig.duration(clip)) {
            if (clip.equals("shoot")) { time -= rig.duration(clip); clip = "reload_empty"; }
            if (time > rig.duration(clip)) { clip = "static_idle"; time = 0; }
        }
        return new UspAnimation.Frame(clip, time, "", 0, shot);
    }
}
