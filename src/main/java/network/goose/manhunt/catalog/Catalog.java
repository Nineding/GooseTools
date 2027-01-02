package network.goose.manhunt.catalog;

import java.util.*;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import net.minecraft.world.item.Items;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;

@JeiPlugin
public final class Catalog implements IModPlugin {
    @Override public Identifier getPluginUid(){return Identifier.parse("goosemanhunt:catalog");}
    @Override public void registerCategories(IRecipeCategoryRegistration reg){
        var icon=reg.getJeiHelpers().getGuiHelper().createDrawableItemLike(Items.SMITHING_TABLE);
        reg.addRecipeCategories(new UpgradeCategory(icon));
    }
    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration reg){
        reg.addCraftingStation(UpgradeCategory.TYPE,Items.SMITHING_TABLE);
    }
    private final List<UpgradeCategory.Upgrade> upgrades=new ArrayList<>();
    private Boolean smithingVisible;
    private static Catalog active;
    private static Set<String> allowed=Set.of();
    private IJeiRuntime runtime;
    private static String descriptions="-";
    private static List<ItemStack> talents=List.of();
    private List<ItemStack> displayed=List.of();

    static void talents(String data){
        if(descriptions.equals(data))return;
        descriptions=data;
        talents=TalentModels.previews(data);
        if(active!=null)active.updateTalents();
    }
    private void updateTalents(){
        if(displayed==talents)return;
        var items=runtime.getIngredientManager();
        if(!displayed.isEmpty())items.removeIngredientsAtRuntime(VanillaTypes.ITEM_STACK,displayed);
        if(!talents.isEmpty())items.addIngredientsAtRuntime(VanillaTypes.ITEM_STACK,talents);
        displayed=talents;
    }
    private final Map<String,RecipeHolder<CraftingRecipe>> recipes=new LinkedHashMap<>();
    private final Map<String,ItemStack> previews=new LinkedHashMap<>();
    private final Set<String> hidden=new HashSet<>(),shown=new HashSet<>();

    // Retain the last snapshot across JEI reloads within this backend only.
    static void receive(String data){
        allowed=data.equals("*")?null:data.equals("-")?Set.of():Set.copyOf(data.lines().toList());
        if(active!=null)active.applyFilter();
    }
    static void disconnect(){
        talents("-");
        allowed=Set.of();
        if(active!=null)active.applyFilter();
    }
    @Override public void onRuntimeUnavailable(){
        if(active==this)active=null;
        runtime=null;
        displayed=List.of();
        upgrades.clear();smithingVisible=null;
        recipes.clear();previews.clear();hidden.clear();shown.clear();
    }
    @Override public void onRuntimeAvailable(IJeiRuntime runtime){
        onRuntimeUnavailable();
        this.runtime=runtime;
        runtime.getRecipeManager().createRecipeLookup(RecipeTypes.CRAFTING).includeHidden().get().forEach(holder->{
            var id=holder.id().identifier();
            String key=id.toString();
            if(!key.startsWith("goosemanhunt:"))return;
            recipes.put(key,holder);
            if(!key.startsWith(Specials.PREFIX)&&!key.startsWith(Specials.RELIC)&&!key.equals(Specials.ANCIENT))return;
            var recipe=holder.value();
            if(!(recipe instanceof ShapedRecipe||recipe instanceof ShapelessRecipe))return;
            var out=recipe.assemble(CraftingInput.EMPTY);
            if(id.equals(Specials.id(out)))previews.put(key,out.copyWithCount(1));
        });
        previews.forEach((id,item)->{
            var upgrade=UpgradeCategory.example(id,item);
            if(upgrade!=null)upgrades.add(upgrade);
        });
        if(!upgrades.isEmpty())runtime.getRecipeManager().addRecipes(UpgradeCategory.TYPE,upgrades);
        active=this;
        applyFilter();
        updateTalents();
        System.out.println("[GooseManhunt] JEI recipes="+recipes.size()+" previews="+previews.size()+" smithing="+upgrades.size());
    }
    private void applyFilter(){
        var hide=new ArrayList<RecipeHolder<CraftingRecipe>>();
        var reveal=new ArrayList<RecipeHolder<CraftingRecipe>>();
        var add=new ArrayList<ItemStack>();
        var remove=new ArrayList<ItemStack>();
        recipes.forEach((id,holder)->{
            boolean visible=allowed==null||allowed.contains(id);
            if(visible){
                if(hidden.remove(id))reveal.add(holder);
            }else if(hidden.add(id))hide.add(holder);
            var item=previews.get(id);
            if(item==null)return; // Never remove a vanilla ingredient to hide a team recipe.
            if(visible){
                if(shown.add(id))add.add(item);
            }else if(shown.remove(id))remove.add(item);
        });
        var manager=runtime.getRecipeManager();
        var items=runtime.getIngredientManager();
        boolean battle=allowed!=null&&allowed.contains("goosemanhunt:smith/enabled")&&!upgrades.isEmpty();
        if(!Objects.equals(smithingVisible,battle)){
            if(battle){
                manager.unhideRecipes(UpgradeCategory.TYPE,upgrades);
                manager.unhideRecipeCategory(UpgradeCategory.TYPE);
            }else{
                if(!upgrades.isEmpty())manager.hideRecipes(UpgradeCategory.TYPE,upgrades);
                manager.hideRecipeCategory(UpgradeCategory.TYPE);
            }
            smithingVisible=battle;
        }
        if(!hide.isEmpty())manager.hideRecipes(RecipeTypes.CRAFTING,hide);
        if(!remove.isEmpty())items.removeIngredientsAtRuntime(VanillaTypes.ITEM_STACK,remove);
        if(!add.isEmpty())items.addIngredientsAtRuntime(VanillaTypes.ITEM_STACK,add);
        if(!reveal.isEmpty())manager.unhideRecipes(RecipeTypes.CRAFTING,reveal);
    }
}
