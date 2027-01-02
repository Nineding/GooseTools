package network.goose.manhunt.catalog;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** Do not change the stack or the registry. Recipes and UI previews have no per-round serial. */
public final class Specials {
    public static final String PREFIX = "goosemanhunt:uhc/";
    private record Spec(Identifier id, String base, String upgrade, String title, String lore, boolean illustrated) {}
    private static final Map<String,Spec> BY_TITLE=new HashMap<>(), BY_ID=new HashMap<>();
    static {
        try (var in=new BufferedReader(new InputStreamReader(Objects.requireNonNull(
                Specials.class.getResourceAsStream("/goosemanhunt-catalog.tsv")),StandardCharsets.UTF_8))) {
            for(String line:in.lines().toList()){
                String[] f=line.split("\t",-1);
                Spec spec=new Spec(Identifier.parse(PREFIX+f[0]),"minecraft:"+f[1],"minecraft:"+f[5],f[2],f[3],f[4].equals("1"));
                BY_TITLE.putIfAbsent(spec.title(),spec);BY_ID.put(spec.id().toString(),spec);
            }
        } catch(IOException e){throw new UncheckedIOException(e);}
    }
    private static Spec find(ItemStack stack){
        if(!CatalogClient.manhunt() || stack.isEmpty())return null;
        var model=stack.get(DataComponents.CUSTOM_MODEL_DATA);
        Spec spec=model==null?null:BY_ID.get(model.getString(0));
        if(spec==null){
            // Compatibility with deployed 2.0.1. Do not treat ordinary anvil renames as catalog items.
            var name=stack.get(DataComponents.CUSTOM_NAME);
            var lore=stack.get(DataComponents.LORE);
            if(name==null||lore==null||lore.lines().isEmpty())return null;
            spec=BY_TITLE.get(name.getString());
            if(spec==null||!spec.lore().equals(lore.lines().getFirst().getString()))return null;
        }
        String actual=BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        return actual.equals(spec.base())||actual.equals(spec.upgrade())?spec:null;
    }
    static String upgrade(ItemStack stack){
        var spec=find(stack);
        return spec==null||spec.upgrade().equals("minecraft:")?null:spec.upgrade();
    }
    static final String ANCIENT="goosemanhunt:royale/ancient_compass";
    static final String RELIC="goosemanhunt:royale/hex_";
    private static final Map<String,String> RELICS=Map.of("53","fate","204","blank","122","reaper","116","flash");
    private static Identifier relic(ItemStack stack){
        var data=stack.get(DataComponents.CUSTOM_MODEL_DATA);
        var key=data==null?null:data.getString(0);
        if(ANCIENT.equals(key)&&stack.is(net.minecraft.world.item.Items.COMPASS))return Identifier.parse(ANCIENT);
        if(key==null||!key.startsWith(RELIC))return null;
        String code=key.substring(RELIC.length());
        if(!RELICS.containsKey(code))return null;
        var item=switch(code){
            case "53"->net.minecraft.world.item.Items.NETHERITE_SPEAR;
            case "122"->net.minecraft.world.item.Items.NETHERITE_SWORD;
            case "116"->net.minecraft.world.item.Items.COMPASS;
            default->net.minecraft.world.item.Items.ECHO_SHARD;
        };
        return stack.is(item)?Identifier.parse(key):null;
    }
    public static Identifier id(Object value){
        if(!(value instanceof ItemStack stack))return null;
        // JEI removes these virtual entries after the backend changes. Keep their IDs stable on teardown.
        var talent=TalentModels.previewId(stack);
        if(talent!=null)return talent;
        var relic=relic(stack);if(relic!=null)return relic;
        var spec=find(stack);return spec==null?null:spec.id();
    }
    // JEI reuses hidden entries with an equal subtype, including their original tooltip.
    public static Object subtype(Object value){
        var id=id(value);
        if(id!=null&&value instanceof ItemStack stack&&TalentModels.previewId(stack)!=null)
            return List.of(id,stack.getOrDefault(DataComponents.LORE,net.minecraft.world.item.component.ItemLore.EMPTY));
        return id;
    }
    public static Identifier model(ItemStack stack){
        if(CatalogClient.manhunt()&&!stack.isEmpty()){
            var hex=TalentModels.get(stack);
            if(hex!=null)return hex;
            var id=relic(stack);
            if(id!=null&&id.toString().equals(ANCIENT))return Identifier.parse("goosemanhunt:relic/ancient_compass");
            if(id!=null)return Identifier.parse("goosemanhunt:relic/"+RELICS.get(id.toString().substring(RELIC.length())));
        }
        var spec=find(stack);
        if(spec!=null&&spec.id().toString().equals(PREFIX+"hammer"))return Identifier.parse("goosemanhunt:relic/hammer");
        return spec!=null&&spec.illustrated()&&!spec.title().endsWith("之书")?spec.id():null;
    }
    private Specials(){}
}
