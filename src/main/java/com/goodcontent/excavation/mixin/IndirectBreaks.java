package com.goodcontent.excavation.mixin;

import com.goodcontent.excavation.Excavation;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.simibubi.create.content.schematics.cannon.LaunchedItem;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;
import slimeknights.tconstruct.library.modifiers.fluid.EffectLevel;
import slimeknights.tconstruct.library.modifiers.fluid.FluidEffectContext;

@Pseudo @Mixin(targets="com.simibubi.create.content.schematics.cannon.LaunchedItem",remap=false)
abstract class SchematicShot {
    @WrapMethod(method="update")
    private boolean excavation$land(Level world, Operation<Boolean> original) {
        if (!((Object)this instanceof LaunchedItem.ForBlockState shot) || shot.ticksRemaining > 0
                || !(world instanceof ServerLevel server)) return original.call(world);
        // Even the unchanged-block/native path may load the target if queried before this check.
        if (!server.hasChunkAt(shot.target)) return false;
        if (server.getBlockState(shot.target).is(shot.state.getBlock())) return original.call(world);
        // false keeps the launched payload in the cannon's saved flight list.
        return Excavation.attempt(world,shot.target,() -> original.call(world),false);
    }
}

@Pseudo @Mixin(targets="slimeknights.tconstruct.library.modifiers.fluid.block.BreakBlockFluidEffect",remap=false)
abstract class FluidCannon {
    @WrapMethod(method="apply(Lnet/minecraftforge/fluids/FluidStack;Lslimeknights/tconstruct/library/modifiers/fluid/EffectLevel;Lslimeknights/tconstruct/library/modifiers/fluid/FluidEffectContext$Block;Lnet/minecraftforge/fluids/capability/IFluidHandler$FluidAction;)F")
    private float excavation$impact(FluidStack stack, EffectLevel strength, FluidEffectContext.Block context,
                                     IFluidHandler.FluidAction mode, Operation<Float> original) {
        if (context.getPlayer() != null && !(context.getPlayer() instanceof FakePlayer)) return original.call(stack,strength,context,mode);
        if (mode.simulate()) return Excavation.ready(context.getLevel(),context.getBlockPos())
            ? original.call(stack,strength,context,mode) : 0f;
        return Excavation.attempt(context.getLevel(),context.getBlockPos(),() -> original.call(stack,strength,context,mode),0f);
    }
}

@Pseudo @Mixin(targets="com.github.alexthe666.rats.server.entity.ai.goal.harvest.RatHarvestTreesGoal",remap=false)
abstract class RatForester {
    @WrapOperation(method={"fellTree","handleLeafRemoval"},at=@At(value="INVOKE",target="Lnet/minecraft/world/level/Level;m_46961_(Lnet/minecraft/core/BlockPos;Z)Z"))
    private boolean excavation$fell(Level level, BlockPos pos, boolean drops, Operation<Boolean> original) {
        return Excavation.attempt(level,pos,() -> original.call(level,pos,drops),false);
    }
}
