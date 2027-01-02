package network.goose.manhunt.catalog;

import com.google.gson.JsonParser;
import com.google.gson.JsonElement;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class TalentResourcesTest {
    private static final String ASSETS="/assets/goosemanhunt/";

    private static String read(String key) throws IOException {
        try (var in=TalentResourcesTest.class.getResourceAsStream(key)) {
            assertNotNull(in,key);
            return new String(in.readAllBytes(),StandardCharsets.UTF_8);
        }
    }

    private static void verifyLayer(JsonElement node,String row) throws IOException {
        if(node.isJsonArray()){
            for(var child:node.getAsJsonArray())verifyLayer(child,row);
        }else if(node.isJsonObject()){
            for(var child:node.getAsJsonObject().entrySet())verifyLayer(child.getValue(),row);
        }else if(node.isJsonPrimitive()&&node.getAsString().startsWith("goosemanhunt:")){
            var id=node.getAsString();
            assertTrue(id.startsWith("goosemanhunt:item/hex/"),id);
            var model=JsonParser.parseString(read(ASSETS+"models/"+id.split(":")[1]+".json")).getAsJsonObject();
            var textures=model.getAsJsonObject("textures");
            var key=textures.has("plate")?"plate":"layer0";
            var texture=textures.get(key).getAsString();
            assertEquals(id,texture);
            assertNotNull(TalentResourcesTest.class.getResource(ASSETS+"textures/"+texture.split(":")[1]+".png"),row);
        }
    }

    @Test void everyGradedTitleHasAModelAndTextures() throws IOException {
        var plates=Map.of("白银","silver","黄金","gold","棱彩","prism","特殊","special");
        var ids=new HashSet<String>();
        var titles=new HashSet<String>();
        for (String row:read("/goosemanhunt-hex.tsv").lines().toList()) {
            var parts=row.split("\t");
            assertEquals(3,parts.length,row);
            assertTrue(ids.add(parts[0]),row);
            assertTrue(titles.add(parts[1]+"  ["+parts[2]+"]"),row);
            var root=JsonParser.parseString(read(ASSETS+"items/hex/"+parts[0]+".json")).getAsJsonObject();
            var layers=root.getAsJsonObject("model").getAsJsonArray("models");
            assertEquals(2,layers.size(),row);
            assertEquals("goosemanhunt:item/hex/"+plates.get(parts[2]),
                layers.get(0).getAsJsonObject().get("model").getAsString(),row);
            for(var layer:layers){
                assertTrue(layer.getAsJsonObject().has("type"),row);
                verifyLayer(layer,row);
            }
        }
        assertEquals(155,ids.size());
        var dial=JsonParser.parseString(read(ASSETS+"items/relic/ancient_compass.json")).getAsJsonObject().getAsJsonObject("model");
        assertEquals("minecraft:compass",dial.get("property").getAsString());
        assertEquals("lodestone",dial.get("target").getAsString());
        var frames=dial.getAsJsonArray("entries");
        assertEquals(33,frames.size());
        for(int i=0;i<=32;i++){
            String name="ancient_%02d".formatted(i%32);
            var slot=frames.get(i).getAsJsonObject();
            assertEquals(Math.max(0,i-0.5),slot.get("threshold").getAsDouble());
            assertEquals("goosemanhunt:item/relic/"+name,slot.getAsJsonObject("model").get("model").getAsString());
            assertTrue(read(ASSETS+"models/item/relic/"+name+".json").contains("goosemanhunt:item/relic/"+name));
            assertNotNull(getClass().getResource(ASSETS+"textures/item/relic/"+name+".png"));
        }
        for(String name:List.of("reaper","blank","fate","flash","hammer")){
            assertTrue(read(ASSETS+"items/relic/"+name+".json").contains("goosemanhunt:item/relic/"+name));
            assertTrue(read(ASSETS+"models/item/relic/"+name+".json").contains("goosemanhunt:item/relic/"+name));
            assertNotNull(getClass().getResource(ASSETS+"textures/item/relic/"+name+".png"));
        }
        var hammer=JsonParser.parseString(read(ASSETS+"models/item/relic/hammer.json")).getAsJsonObject();
        assertEquals(93,hammer.getAsJsonArray("elements").size());
        assertEquals("goosemanhunt:item/relic/hammer",hammer.getAsJsonObject("textures").get("0").getAsString());
        assertTrue(hammer.getAsJsonObject("display").has("firstperson_righthand"));
        assertTrue(read("/goosemanhunt-hex.tsv").contains("189\t止损\t黄金"));
        for(String id:List.of("187","188","189")){
            assertTrue(read(ASSETS+"items/hex/"+id+".json").contains("goosemanhunt:item/hex/"+id));
        }
    }
}
