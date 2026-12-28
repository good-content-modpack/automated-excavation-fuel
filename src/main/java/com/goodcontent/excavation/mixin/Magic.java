package com.goodcontent.excavation.mixin;

import com.goodcontent.excavation.DeferredBreakPayout;
import com.goodcontent.excavation.Excavation;
import com.hollingsworth.arsnouveau.api.ritual.AbstractRitual;
import com.hollingsworth.arsnouveau.api.spell.SpellContext;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.util.FakePlayer;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo @Mixin(targets="com.hollingsworth.arsnouveau.common.ritual.RitualDig",remap=false)
abstract class Burrowing {
    @WrapMethod(method="breakBlock")
    private void excavation$dig(BlockPos pos, Operation<Void> original) {
        Excavation.attempt(((AbstractRitual)(Object)this).getWorld(),pos,() -> original.call(pos),null);
    }
}

@Pseudo @Mixin(targets="com.hollingsworth.arsnouveau.common.spell.effect.EffectBreak",remap=false)
abstract class SpellBreak {
    @WrapOperation(method="onResolveBlock",at=@At(value="INVOKE",target="Lcom/hollingsworth/arsnouveau/api/util/BlockUtil;breakExtraBlock(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/item/ItemStack;Ljava/util/UUID;Z)Z"))
    private boolean excavation$spell(ServerLevel level, BlockPos pos, ItemStack tool, UUID id, boolean drops,
                                      Operation<Boolean> original, @Local(argsOnly=true) SpellContext context) {
        if (context.castingTile == null && context.getUnwrappedCaster() instanceof ServerPlayer player && !(player instanceof FakePlayer))
            return original.call(level,pos,tool,id,drops);
        return Excavation.attempt(level,pos,() -> original.call(level,pos,tool,id,drops),false);
    }
}

@Pseudo @Mixin(targets="com.sammy.malum.common.spiritrite.eldritch.EldritchEarthenRiteType$1",remap=false)
abstract class DestructionRite {
    @WrapMethod(method="lambda$doRiteEffect$1")
    private static void excavation$rite(ServerLevel level, BlockPos pos, Operation<Void> original) {
        Excavation.attempt(level,pos,() -> original.call(level,pos),null);
    }
}

@Pseudo @Mixin(targets="wayoftime.bloodmagic.ritual.types.RitualCrushing",remap=false)
abstract class Crusher {
    @WrapOperation(method="performRitual",require=1,allow=1,at={
        @At(value="INVOKE",target="Lnet/minecraft/world/level/Level;m_46859_(Lnet/minecraft/core/BlockPos;)Z"),
        @At(value="INVOKE",target="Lnet/minecraft/world/level/Level;isEmptyBlock(Lnet/minecraft/core/BlockPos;)Z")})
    private boolean excavation$eligible(Level level, BlockPos pos, Operation<Boolean> original,
                                         @Share("excavation$payout") LocalRef<DeferredBreakPayout<ItemStack>> pending) {
        // Native will/recipe branches can advance the loop without reaching removal.
        pending.set(null);
        return !Excavation.ready(level,pos) || original.call(level,pos);
    }

    // Keep native loot computation before the break, but defer both output branches to the
    // matching removal. Returning the unchanged nonempty stack follows the native spawn fallback,
    // where we can capture the actual target and publish only the remainder after insertion.
    @WrapOperation(method="performRitual",require=2,allow=2,at=@At(value="INVOKE",
        target="Lwayoftime/bloodmagic/util/Utils;insertStackIntoTile(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/core/Direction;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack excavation$deferInsert(ItemStack stack, BlockEntity tile, Direction face, Operation<ItemStack> original,
                                             @Share("excavation$payout") LocalRef<DeferredBreakPayout<ItemStack>> pending) {
        if (!stack.isEmpty()) excavation$payout(pending).insert(() -> original.call(stack,tile,face));
        return stack;
    }

    @WrapOperation(method="performRitual",require=4,allow=4,at=@At(value="INVOKE",
        target="Lwayoftime/bloodmagic/util/Utils;spawnStackAtBlock(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Lnet/minecraft/world/item/ItemStack;)Z"))
    private boolean excavation$deferSpawn(Level level, BlockPos pos, Direction face, ItemStack stack, Operation<Boolean> original,
                                          @Share("excavation$payout") LocalRef<DeferredBreakPayout<ItemStack>> pending) {
        excavation$payout(pending).spawn(stack, remainder -> {
            if (!remainder.isEmpty()) original.call(level,pos,face,remainder);
        });
        return true; // The native caller ignores this helper's result at its four payout sites.
    }

    @Unique private static DeferredBreakPayout<ItemStack> excavation$payout(LocalRef<DeferredBreakPayout<ItemStack>> pending) {
        var value = pending.get();
        if (value == null) pending.set(value = new DeferredBreakPayout<>());
        return value;
    }

    @WrapOperation(method="performRitual",require=1,allow=1,at=@At(value="INVOKE",target="Lwayoftime/bloodmagic/util/helper/BlockProtectionHelper;tryBreakBlockNoDrops(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Ljava/util/UUID;)Z"))
    private boolean excavation$crush(Level level, BlockPos pos, UUID owner, Operation<Boolean> original,
                                     @Share("excavation$payout") LocalRef<DeferredBreakPayout<ItemStack>> pending) {
        var payout = pending.get();
        pending.set(null);
        if (!Excavation.ready(level,pos)) return false;
        var before = level.getBlockState(pos).getBlock();
        boolean removed = Excavation.attempt(level,pos,() -> original.call(level,pos,owner),false);
        boolean committed = removed && level.hasChunkAt(pos) && !level.getBlockState(pos).is(before);
        if (payout != null) payout.finish(committed);
        return committed;
    }
}

@Pseudo @Mixin(targets="wayoftime.bloodmagic.ritual.types.RitualYawningVoid",remap=false)
abstract class VoidRitual {
    @WrapOperation(method="performRitual",at=@At(value="INVOKE",target="Lwayoftime/bloodmagic/util/helper/BlockProtectionHelper;tryRemoveBlock(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Ljava/util/UUID;)Z"))
    private boolean excavation$void(Level level, BlockPos pos, UUID owner, Operation<Boolean> original) {
        return Excavation.attempt(level,pos,() -> original.call(level,pos,owner),false);
    }
}

@Pseudo @Mixin(targets={"wayoftime.bloodmagic.ritual.types.RitualYawningVoid","wayoftime.bloodmagic.ritual.types.RitualMagnetic"},remap=false)
abstract class MiningRitual {
    @WrapOperation(method="performRitual",at=@At(value="INVOKE",target="Lwayoftime/bloodmagic/util/Utils;swapLocations(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Z"))
    private boolean excavation$swap(Level level, BlockPos pos, Level destination, BlockPos replacement, Operation<Boolean> original) {
        return Excavation.attempt(level,pos,() -> original.call(level,pos,destination,replacement),false);
    }
}
