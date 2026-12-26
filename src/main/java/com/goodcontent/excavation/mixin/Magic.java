package com.goodcontent.excavation.mixin;

import com.goodcontent.excavation.Excavation;
import com.hollingsworth.arsnouveau.api.ritual.AbstractRitual;
import com.hollingsworth.arsnouveau.api.spell.SpellContext;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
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
    // Blood Magic awards drops before it attempts the removal. Skip unfunded
    // positions in the original selection loop, not after inserting the loot.
    @WrapOperation(method="performRitual",at=@At(value="INVOKE",target="Lnet/minecraft/world/level/Level;m_46859_(Lnet/minecraft/core/BlockPos;)Z"))
    private boolean excavation$eligible(Level level, BlockPos pos, Operation<Boolean> original) {
        return original.call(level,pos) || !Excavation.ready(level,pos);
    }
    @WrapOperation(method="performRitual",at=@At(value="INVOKE",target="Lwayoftime/bloodmagic/util/helper/BlockProtectionHelper;tryBreakBlockNoDrops(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Ljava/util/UUID;)Z"))
    private boolean excavation$crush(Level level, BlockPos pos, UUID owner, Operation<Boolean> original) {
        return Excavation.attempt(level,pos,() -> original.call(level,pos,owner),false);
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
