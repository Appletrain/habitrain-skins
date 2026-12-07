package com.mike.habitrainskins.workbench;

import com.google.gson.JsonObject;
import com.mike.habitrainskins.HabitrainSkinsMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import java.nio.file.*;

/** Bounded verification in the real client; captures each settled view for visual QA. */
public final class WorkbenchSmoke {
    private static int age, phase, held, revision;
    private static boolean failed;
    private static JsonObject session;
    private static byte[] originalMotion;
    private static boolean editingMotion;
    private static final String MOTION="assets/habitrain_skins/motion/emerald_claw.json";
    public static void tick(Minecraft client, WorkbenchScreen screen) {
        if (failed) return;
        try {
            if (++age > 2400) throw new AssertionError("Workbench verification timed out at phase " + phase);
            if (client.screen != screen || client.getOverlay() != null || Workbench.reloading()) return;
            Workbench.motion.playing = false;
            held++;
            if (phase == 0) {
                Workbench.select(find("emerald_claw"));Workbench.motion.action=1;Workbench.motion.seek(.4f);
                session=screen.settings();revision=Workbench.revision;
                originalMotion=Files.readAllBytes(Workbench.assets.asset(MOTION));
                var root=Workbench.assets.read(MOTION);
                var idle=MotionAuthoring.defaults("emerald_claw").getAsJsonArray("idle").deepCopy();
                idle.get(0).getAsJsonObject().getAsJsonArray("values").set(12,new com.google.gson.JsonPrimitive(23.456f));
                root.getAsJsonObject("tracks").add("idle",idle);Workbench.assets.save(MOTION,root);editingMotion=true;
                Workbench.reload(true);next();
            } else if (phase == 1 && Workbench.revision > revision) {
                float[] pose=com.mike.habitrainskins.client.motion.MotionProfiles.sample("emerald_claw","idle",0,new float[18]);
                if(Math.abs(pose[12]-23.456f)>.0001f)throw new AssertionError("Edited resource did not reach the production motion loader");
                if(!Workbench.assets.undo() || !java.util.Arrays.equals(originalMotion,Files.readAllBytes(Workbench.assets.asset(MOTION))))
                    throw new AssertionError("Source edit was not restored exactly");
                editingMotion=false;revision=Workbench.revision;Workbench.reload(true);
                HabitrainSkinsMod.LOGGER.info("WORKBENCH_RELOAD_OK: edited production motion and exact undo");next();
            } else if (phase == 2 && Workbench.revision > revision && held >= 20) {
                ui(client,"00-model");screen.capture();screen.applyView(1);next();
            } else if (phase == 3 && client.player != null && client.player.getY() >= 100 && held >= 30) {
                ui(client,"01-player");screen.capture();screen.yaw=0;screen.pitch=5;screen.applyView(2);
                Workbench.left=false;Workbench.equip();Workbench.motion.action=3;Workbench.motion.seek(1.3f);next();
            } else if (phase == 4 && held >= 25) {
                ui(client,"02-first-right");screen.capture();Workbench.left=true;Workbench.equip();next();
            } else if (phase == 5 && held >= 25) {
                ui(client,"03-first-left");screen.capture();screen.applyView(3);next();
            } else if (phase == 6 && held >= 25) {
                ui(client,"04-third-person");screen.capture();Workbench.left=false;Workbench.equip();
                screen.restore(session);screen.applyView(0);Workbench.saveSession();screen.startExport(true);next();
            } else if (phase == 7 && !screen.exporting()) {
                assertExport("catalog-",Workbench.skins.size());
                Workbench.motion.duration=.2f;screen.startExport(false);next();
            } else if (phase == 8 && !screen.exporting()) {
                assertExport("sequence-",5);screen.restore(session);Workbench.saveSession();
                if (!Files.isRegularFile(Workbench.assets.project.resolve("build/workbench-session.json"))) throw new AssertionError("Session not saved");
                HabitrainSkinsMod.LOGGER.info("WORKBENCH_CLIENT_OK: {} skins, reload, player, both hands, first/third person, session, catalog and sequence export",Workbench.skins.size());
                Files.writeString(Workbench.assets.project.resolve("build/workbench-client-result.txt"),"WORKBENCH_CLIENT_OK\n");next();client.stop();
            }
        } catch (Throwable e) {
            failed=true;HabitrainSkinsMod.LOGGER.error("WORKBENCH_CLIENT_FAILED",e);
            try { Files.writeString(Workbench.assets.project.resolve("build/workbench-client-result.txt"),"FAILED: "+e); } catch (Exception ignored) { }
            client.stop();
        }
    }
    public static void cleanup() {
        if(!editingMotion || originalMotion==null)return;
        try {
            AssetWorkspace.atomic(Workbench.assets.asset(MOTION),originalMotion);
            AssetWorkspace.atomic(Workbench.assets.output.resolve(MOTION),originalMotion);
            editingMotion=false;
        } catch(Exception e) {HabitrainSkinsMod.LOGGER.error("Could not restore smoke-test resource; original is in workbench-history",e);}
    }
    private static void next() { phase++;held=0; }
    private static void ui(Minecraft client,String name) throws Exception {
        Path folder=Workbench.assets.project.resolve("build/workbench-verification");Files.createDirectories(folder);
        try(var image=Screenshot.takeScreenshot(client.getMainRenderTarget())) { image.writeToFile(folder.resolve(name+".png")); }
        Files.writeString(folder.resolve(name+".json"),AssetWorkspace.JSON.toJson(((WorkbenchScreen)client.screen).settings()));
    }
    private static void assertExport(String prefix,int count) throws Exception {
        Path folder;
        try(var paths=Files.list(Workbench.assets.exports)) {
            folder=paths.filter(p->p.getFileName().toString().startsWith(prefix)).max(java.util.Comparator.comparing(Path::toString)).orElseThrow();
        }
        var manifest=com.google.gson.JsonParser.parseString(Files.readString(folder.resolve("manifest.json"))).getAsJsonObject();
        if(!manifest.get("complete").getAsBoolean() || manifest.getAsJsonArray("frames").size()!=count) throw new AssertionError("Incomplete "+prefix+" export");
        for(var frame:manifest.getAsJsonArray("frames")) if(!Files.isRegularFile(folder.resolve(frame.getAsJsonObject().get("file").getAsString()))) throw new AssertionError("Missing exported PNG");
    }
    private static int find(String id) {
        for(int i=0;i<Workbench.skins.size();i++) if(Workbench.skins.get(i).id().equals(id)) return i;
        throw new AssertionError(id);
    }
}
