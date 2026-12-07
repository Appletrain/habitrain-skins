package com.mike.habitrainskins.client.motion;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class MotionProfileTest {
    private MotionProfile profile(String tracks) {
        return MotionProfile.parse(JsonParser.parseString("{\"format\":1,\"tracks\":"+tracks+"}").getAsJsonObject(),1);
    }
    @Test void fallbackAndBoundaries() {
        float[] authored={6}; assertSame(authored,profile("{}").sample("draw",3,authored));
        var p=profile("{\"draw\":[{\"tick\":0,\"values\":[0]},{\"tick\":4,\"values\":[8]}]}");
        assertArrayEquals(new float[]{0},p.sample("draw",-1,authored));
        assertArrayEquals(new float[]{4},p.sample("draw",2,authored));
        assertArrayEquals(new float[]{8},p.sample("draw",99,authored));
        float[] result=p.sample("draw",4,authored);result[0]=-90;
        assertArrayEquals(new float[]{8},p.sample("draw",4,authored));
    }
    @Test void noOvershootAcrossAReversal() {
        var p=profile("{\"draw\":[{\"tick\":0,\"values\":[0]},{\"tick\":1,\"values\":[10]},{\"tick\":2,\"values\":[2]}]}");
        for(float t=0;t<=2;t+=.01f) { float x=p.sample("draw",t,new float[]{0})[0];assertTrue(x>=0 && x<=10); }
    }
    @Test void malformedTracksAreRejected() {
        assertThrows(IllegalArgumentException.class,()->profile("{\"draw\":[]}"));
        assertThrows(IllegalArgumentException.class,()->profile("{\"draw\":[{\"tick\":1,\"values\":[0]},{\"tick\":1,\"values\":[1]}]}"));
        assertThrows(IllegalArgumentException.class,()->profile("{\"draw\":[{\"tick\":0,\"values\":[0,1]}]}"));
        assertThrows(IllegalArgumentException.class,()->profile("{\"draw\":[{\"tick\":0,\"values\":[1e309]}]}"));
    }
}
