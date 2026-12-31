package network.goose.manhunt.catalog;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** Local models work even when a proxy consumes the backend's pack acknowledgement. */
final class TalentModels {
    private static final Map<String, Identifier> BY_KEY=new HashMap<>(), LEGACY=new HashMap<>();
    static {
        try(var in=new BufferedReader(new InputStreamReader(Objects.requireNonNull(
                TalentModels.class.getResourceAsStream("/goosemanhunt-hex.tsv")),StandardCharsets.UTF_8))){
            for(String row:in.lines().toList()){
                String[] fields=row.split("\t");
                var id=Identifier.parse("goosemanhunt:hex/"+fields[0]);
                BY_KEY.put(id.toString(),id);
                LEGACY.put(fields[1]+"  ["+fields[2]+"]",id);
            }
        }catch(IOException e){throw new UncheckedIOException(e);}
    }
    static Identifier get(ItemStack stack){
        var data=stack.get(DataComponents.CUSTOM_MODEL_DATA);
        if(data!=null)return BY_KEY.get(data.getString(0));
        // 3.4.0 had no explicit key. Require both the full graded title and its ability heading.
        var title=stack.get(DataComponents.CUSTOM_NAME);
        var lore=stack.get(DataComponents.LORE);
        if(title==null||lore==null||lore.lines().isEmpty()
            ||!lore.lines().getFirst().getString().startsWith("[天赋效果] "))return null;
        return LEGACY.get(title.getString());
    }
    private TalentModels(){}
}
