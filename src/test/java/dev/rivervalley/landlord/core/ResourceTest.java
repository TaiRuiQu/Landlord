package dev.rivervalley.landlord.core;

import com.google.gson.*;
import org.junit.jupiter.api.Test;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;
import static org.junit.jupiter.api.Assertions.*;

class ResourceTest {
    private final Path assets=Path.of("src/main/resources/assets/landlord");
    private JsonObject read(String path) throws Exception {
        return JsonParser.parseString(Files.readString(assets.resolve(path))).getAsJsonObject();
    }

    @Test void everyCueHasSubtitlesAndMonoVorbisVariants() throws Exception {
        var sounds=read("sounds.json");
        assertEquals(Cue.values().length,sounds.size());
        for (Cue cue : Cue.values()) {
            var event=sounds.getAsJsonObject(cue.path());
            for (String lang : List.of("zh_cn","en_us")) {
                var loc=read("lang/"+lang+".json");
                assertFalse(loc.get(event.get("subtitle").getAsString()).getAsString().isBlank());
            }
            var variants=event.getAsJsonArray("sounds");
            assertTrue(variants.size()>0);
            for (var sample : variants) {
                assertTrue(sample.getAsString().startsWith("landlord:"));
                var data=Files.readAllBytes(assets.resolve("sounds/"+sample.getAsString().substring(9)+".ogg"));
                var text=new String(data,java.nio.charset.StandardCharsets.ISO_8859_1);
                assertTrue(text.startsWith("OggS"));
                int i=text.indexOf("vorbis");
                assertTrue(i>0 && i<64);
                assertEquals(1,data[i+10]);
                assertEquals(48000,java.nio.ByteBuffer.wrap(data).order(java.nio.ByteOrder.LITTLE_ENDIAN).getInt(i+11));
            }
        }
    }

    @Test void everyBlockAndItemHasAResolvableModelAndName() throws Exception {
        for (var locale : List.of("en_us","zh_cn")) {
            var lang=read("lang/"+locale+".json");
            for (Kind k : Kind.values()) {
                assertTrue(lang.has("block.landlord."+k.path()));
                var state=read("blockstates/"+k.path()+".json");
                if (k.wire()) assertEquals(7,state.getAsJsonArray("multipart").size());
                else assertEquals(4,state.getAsJsonObject("variants").size());
                assertTrue(Files.exists(Path.of("src/main/resources/data/landlord/loot_table/blocks/"+k.path()+".json")));
                checkItem(k.path());
            }
            for (String name : List.of("parts_crate","supply_crate")) {
                assertTrue(lang.has("item.landlord."+name));
                checkItem(name);
            }
        }
        try (var files=Files.walk(assets.resolve("models"))) {
            for (Path path : files.filter(p->p.toString().endsWith(".json")).toList()) {
                JsonObject model=read(assets.relativize(path).toString());
                Map<String,JsonElement> textures=model.getAsJsonObject("textures").asMap();
                for (var value : textures.values()) {
                    Path png=assets.resolve("textures/"+value.getAsString().substring("landlord:".length())+".png");
                    var image=ImageIO.read(png.toFile());
                    assertEquals(16,image.getWidth());
                    assertEquals(16,image.getHeight());
                }
                if (model.has("elements")) for (var element : model.getAsJsonArray("elements")) {
                    var cube=element.getAsJsonObject();
                    for (int i=0;i<3;i++) assertTrue(cube.getAsJsonArray("to").get(i).getAsDouble()>
                            cube.getAsJsonArray("from").get(i).getAsDouble(),path.toString());
                    for (var face : cube.getAsJsonObject("faces").asMap().values()) {
                        String ref=face.getAsJsonObject().get("texture").getAsString();
                        assertTrue(ref.startsWith("#") && textures.containsKey(ref.substring(1)));
                    }
                }
            }
        }
    }

    private void checkItem(String name) throws Exception {
        String path=read("items/"+name+".json").getAsJsonObject("model").get("model").getAsString();
        assertTrue(Files.isRegularFile(assets.resolve("models/"+path.substring("landlord:".length())+".json")));
    }
}
