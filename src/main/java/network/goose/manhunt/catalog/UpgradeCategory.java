package network.goose.manhunt.catalog;

import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.recipe.types.IRecipeType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Display-only. The server validates the actual round ID, equipment and ingredients. */
final class UpgradeCategory implements IRecipeCategory<UpgradeCategory.Upgrade> {
    record Upgrade(Identifier id,ItemStack input,ItemStack output){}
    static final IRecipeType<Upgrade> TYPE=IRecipeType.create("goosemanhunt","royale_smithing",Upgrade.class);
    private final IDrawable icon;
    UpgradeCategory(IDrawable icon){this.icon=icon;}
    static Upgrade example(String key,ItemStack base){
        String target=Specials.upgrade(base);
        if(target==null)return null;
        var material=BuiltInRegistries.ITEM.getValue(Identifier.parse(target));
        var out=base.transmuteCopy(material);
        var cap=material.getDefaultInstance().get(DataComponents.MAX_DAMAGE);
        if(cap!=null)out.set(DataComponents.MAX_DAMAGE,Math.round(cap*2f/3));
        out.remove(DataComponents.TOOL);
        if(material.getDefaultInstance().has(DataComponents.TOOL))
            out.copyFrom(DataComponents.TOOL,material.getDefaultInstance());
        return new Upgrade(Identifier.parse(key.replace("uhc/","smith/")),base,out);
    }
    @Override public IRecipeType<Upgrade> getRecipeType(){return TYPE;}
    @Override public Identifier getIdentifier(Upgrade recipe){return recipe.id();}
    @Override public Component getTitle(){return Component.literal("大逃杀 · 下界合金升级");}
    @Override public IDrawable getIcon(){return icon;}
    @Override public int getWidth(){return 138;}
    @Override public int getHeight(){return 30;}
    @Override public void setRecipe(IRecipeLayoutBuilder b,Upgrade r,IFocusGroup f){
        b.addInputSlot(4,7).setStandardSlotBackground().add(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE);
        b.addInputSlot(26,7).setStandardSlotBackground().add(r.input());
        b.addInputSlot(48,7).setStandardSlotBackground().add(Items.NETHERITE_INGOT);
        b.addOutputSlot(108,7).setOutputSlotBackground().add(r.output());
    }
    @Override public void createRecipeExtras(IRecipeExtrasBuilder b,Upgrade r,IFocusGroup f){
        b.addRecipeArrowWidget().setPosition(73,7);
    }
}
