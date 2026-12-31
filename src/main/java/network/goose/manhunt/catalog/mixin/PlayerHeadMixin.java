package network.goose.manhunt.catalog.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PlayerSkinRenderCache;
import net.minecraft.client.renderer.special.PlayerHeadSpecialRenderer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import network.goose.manhunt.catalog.CatalogClient;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Use the same skin as the live player list, including client-side skin providers. */
@Mixin(PlayerHeadSpecialRenderer.class)
abstract class PlayerHeadMixin {
    @Shadow @Final private PlayerSkinRenderCache playerSkinRenderCache;

    @Inject(method="extractArgument(Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/client/renderer/PlayerSkinRenderCache$RenderInfo;",
            at=@At("HEAD"),cancellable=true)
    private void manhuntHead(ItemStack stack,CallbackInfoReturnable<PlayerSkinRenderCache.RenderInfo> result){
        if(!CatalogClient.manhunt()||!stack.is(Items.PLAYER_HEAD))return;
        var profile=stack.get(DataComponents.PROFILE);
        var connection=Minecraft.getInstance().getConnection();
        if(profile==null||connection==null)return;
        var person=profile.partialProfile();
        var info=connection.getPlayerInfo(person.id());
        if(info==null||!info.getProfile().name().equalsIgnoreCase(person.name()))return;
        var skin=info.getSkin();
        if(skin.equals(DefaultPlayerSkin.get(person))&&person.properties().containsKey("textures"))return;
        result.setReturnValue(playerSkinRenderCache.new RenderInfo(info.getProfile(),skin,profile.skinPatch()));
    }
}
