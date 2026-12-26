package com.goodcontent.excavation.mixin;

import com.goodcontent.excavation.Excavation;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.util.FakePlayer;
import org.spongepowered.asm.mixin.*;

@Pseudo @Mixin(targets="com.simibubi.create.foundation.utility.AbstractBlockBreakQueue",remap=false)
abstract class SawWork {
    @WrapMethod(method="makeCallbackFor")
    private Consumer<BlockPos> excavation$queue(Level world, float chance, ItemStack tool, Player player,
            BiConsumer<BlockPos,ItemStack> drop, Operation<Consumer<BlockPos>> original) {
        var callback = original.call(world,chance,tool,player,drop);
        if (player != null && !(player instanceof FakePlayer)) return callback;
        return pos -> Excavation.attempt(world,pos,() -> { callback.accept(pos); return null; },null);
    }
}

// Dynamic Trees handles the natural fall itself rather than returning a vanilla
// break queue. The powered cut must still pay, even on a moving saw.
@Pseudo @Mixin(targets="com.simibubi.create.compat.dynamictrees.DynamicTree",remap=false)
abstract class BranchCut {
    @Shadow private BlockPos startCutPos;
    @WrapMethod(method="destroyBlocks(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/player/Player;Ljava/util/function/BiConsumer;)V")
    private void excavation$cut(Level world, ItemStack tool, Player player, BiConsumer<BlockPos,ItemStack> drops, Operation<Void> original) {
        if (player != null && !(player instanceof FakePlayer)) original.call(world,tool,player,drops);
        else Excavation.attempt(world,startCutPos,() -> original.call(world,tool,player,drops),null);
    }
}
