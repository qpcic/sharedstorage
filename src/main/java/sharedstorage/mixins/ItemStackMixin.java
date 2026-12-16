package sharedstorage.mixins;

import sharedstorage.search.highlight.ItemStackCreateEvent;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tech.thatgravyboat.skyblockapi.api.SkyBlockAPI;

@Mixin(ItemStack.class)
public class ItemStackMixin {

    @Unique
    private static boolean sharedstorage$inEventExecution = false;

    @Inject(method = "<init>(Lnet/minecraft/core/Holder;ILnet/minecraft/core/component/PatchedDataComponentMap;)V", at = @At("RETURN"), order = 1100)
    private void sharedstorage$onCreate(CallbackInfo ci) {
        if (sharedstorage$inEventExecution) {
            return;
        }
        sharedstorage$inEventExecution = true;
        try {
            new ItemStackCreateEvent((ItemStack) (Object) this).post(SkyBlockAPI.getEventBus());
        } finally {
            sharedstorage$inEventExecution = false;
        }
    }

}
