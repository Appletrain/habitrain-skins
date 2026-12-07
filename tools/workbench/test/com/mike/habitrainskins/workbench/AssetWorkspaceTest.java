package com.mike.habitrainskins.workbench;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.*;
import java.nio.file.*;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
class AssetWorkspaceTest {
    @Test void atomicSourceEditCanBeUndoneAndCannotEscapeResources() throws Exception {
        Path root=Files.createTempDirectory(Files.createDirectories(Path.of("build/workbench-test-tmp")),"workbench-test-");
        Files.createDirectories(root.resolve("src/main/resources/assets/example"));
        Path file=root.resolve("src/main/resources/assets/example/test.json");Files.writeString(file,"{\"a/b\":{\"~value\":[3]}}");
        var workspace=new AssetWorkspace(root);var document=workspace.read("assets/example/test.json");
        assertEquals("/a~1b/~0value/0",AssetWorkspace.leaves(document).getFirst().pointer());
        AssetWorkspace.replace(document,"/a~1b/~0value/0","12");workspace.save("assets/example/test.json",document);
        assertTrue(Files.readString(file).contains("12"));assertTrue(workspace.undo());assertTrue(Files.readString(file).contains("[3]"));
        assertThrows(java.io.IOException.class,()->workspace.asset("../../outside.json"));
        assertThrows(java.io.IOException.class,()->workspace.asset("fabric.mod.json"));
    }
    @Test void invalidBatchDoesNotReplaceLastUsableOutput() throws Exception {
        Path root=Files.createTempDirectory(Files.createDirectories(Path.of("build/workbench-test-tmp")),"workbench-sync-");
        Path resources=root.resolve("src/main/resources/assets/example");Files.createDirectories(resources);
        Files.writeString(resources.resolve("a.json"),"{\"a\":1}");Files.writeString(resources.resolve("z.json"),"{\"z\":1}");
        var workspace=new AssetWorkspace(root);var initial=workspace.fingerprint();workspace.synchronize(Map.of(),initial);
        Files.writeString(resources.resolve("a.json"),"{\"a\":222}");Files.writeString(resources.resolve("z.json"),"{");
        assertThrows(java.io.IOException.class,()->workspace.synchronize(initial,workspace.fingerprint()));
        assertEquals("{\"a\":1}",Files.readString(root.resolve("build/resources/main/assets/example/a.json")));
        Files.writeString(resources.resolve("z.json"),"{\"z\":222}");var next=workspace.fingerprint();workspace.synchronize(initial,next);
        assertTrue(Files.readString(root.resolve("build/resources/main/assets/example/a.json")).contains("222"));
        Files.delete(resources.resolve("a.json"));workspace.synchronize(next,workspace.fingerprint());
        assertFalse(Files.exists(root.resolve("build/resources/main/assets/example/a.json")));
    }
    @Test void seekingIsDeterministicAfterPlayingAndScrubbingBackward() {
        var motion=new PreviewMotion();motion.action=3;motion.seek(1.4f);var first=motion.claw();var wand=motion.wand();
        motion.seek(7);motion.seek(.2f);motion.seek(1.4f);
        assertEquals(first,motion.claw());assertEquals(wand,motion.wand());
    }
    @Test void authoredKeysExportWithAllChannelsAndCanBeSampled() throws Exception {
        for (String id : new String[]{"emerald_claw", "astral_wand"}) {
            int channels = id.equals("emerald_claw") ? 18 : 15;
            var root = new com.google.gson.JsonObject(); root.addProperty("format",1);
            var tracks = MotionAuthoring.defaults(id);root.add("tracks",tracks);
            assertEquals(id.equals("emerald_claw")?3:10,tracks.size());
            var profile=com.mike.habitrainskins.client.motion.MotionProfile.parse(root,channels);
            for(var track:tracks.entrySet()) for(var key:track.getValue().getAsJsonArray()) {
                var frame=key.getAsJsonObject();float[] expected=new float[channels];
                for(int c=0;c<channels;c++)expected[c]=frame.getAsJsonArray("values").get(c).getAsFloat();
                assertArrayEquals(expected,profile.sample(track.getKey(),frame.get("tick").getAsFloat(),null),.0001f);
            }
        }
    }
}
