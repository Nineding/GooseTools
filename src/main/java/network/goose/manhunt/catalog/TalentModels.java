package network.goose.manhunt.catalog;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;

/** Local models work even when a proxy consumes the backend's pack acknowledgement. */
final class TalentModels {
    private static final Map<String, Identifier> BY_KEY=new HashMap<>(), LEGACY=new HashMap<>();
    private record Card(String name,String grade){}
    private static final String PREVIEW="goosemanhunt:jei_talent";
    private static final Map<Identifier,Card> CARDS=new HashMap<>();
    static {
        try(var in=new BufferedReader(new InputStreamReader(Objects.requireNonNull(
                TalentModels.class.getResourceAsStream("/goosemanhunt-hex.tsv")),StandardCharsets.UTF_8))){
            for(String row:in.lines().toList()){
                String[] fields=row.split("\t");
                var id=Identifier.parse("goosemanhunt:hex/"+fields[0]);
                BY_KEY.put(id.toString(),id);
                CARDS.put(id,new Card(fields[1],fields[2]));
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
    static Identifier previewId(ItemStack stack){
        if(!stack.is(Items.PAPER))return null;
        var data=stack.get(DataComponents.CUSTOM_MODEL_DATA);
        return data!=null&&PREVIEW.equals(data.getString(1))?BY_KEY.get(data.getString(0)):null;
    }
    private static Component text(String line,ChatFormatting color){
        return Component.literal(line).withStyle(style->style.withColor(color).withItalic(false));
    }
    private static Component line(String value){
        int end=value.indexOf("] ");
        if(!value.startsWith("[")||end<1)return text(value,ChatFormatting.GRAY);
        var tint=switch(value.substring(1,end)){
            case "限制"->ChatFormatting.GOLD;
            case "生效条件","能力说明"->ChatFormatting.GREEN;
            case "操作"->ChatFormatting.YELLOW;
            default->ChatFormatting.AQUA;
        };
        return text(value.substring(0,end+2),tint).copy().append(text(value.substring(end+2),ChatFormatting.WHITE));
    }
    static List<ItemStack> previews(String data){
        if(data.equals("-"))return List.of();
        var result=new ArrayList<ItemStack>();
        var added=new HashSet<Identifier>();
        for(String row:data.lines().toList()){
            String[] fields=row.split("\t");
            if(fields.length<3||fields.length>32)continue;
            var id=BY_KEY.get("goosemanhunt:hex/"+fields[0]);
            if(id==null||!added.add(id))continue;
            var card=CARDS.get(id);
            var color=switch(card.grade()){
                case "白银"->ChatFormatting.GRAY;
                case "黄金"->ChatFormatting.GOLD;
                case "棱彩"->ChatFormatting.LIGHT_PURPLE;
                default->ChatFormatting.YELLOW;
            };
            var stack=new ItemStack(Items.PAPER);
            stack.set(DataComponents.CUSTOM_MODEL_DATA,new CustomModelData(List.of(),List.of(),List.of(id.toString(),PREVIEW),List.of()));
            stack.set(DataComponents.CUSTOM_NAME,text(card.name()+"  ["+card.grade()+"]",color).copy().withStyle(ChatFormatting.BOLD));
            var lore=new ArrayList<Component>();
            lore.add(text(fields[1],ChatFormatting.AQUA));
            for(int i=2;i<fields.length;i++)lore.add(line(fields[i]));
            stack.set(DataComponents.LORE,new ItemLore(lore));
            result.add(stack);
        }
        return List.copyOf(result);
    }
    private TalentModels(){}
}
