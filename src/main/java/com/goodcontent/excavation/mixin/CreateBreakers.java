package com.goodcontent.excavation.mixin;

import com.goodcontent.excavation.Excavation;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.kinetics.base.BlockBreakingKineticBlockEntity;
import com.simibubi.create.content.contraptions.behaviour.MovementContext;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Pseudo @Mixin(targets="com.simibubi.create.content.kinetics.base.BlockBreakingKineticBlockEntity",remap=false)
abstract class StationaryDrill {
    @Shadow protected BlockPos breakingPos;
    @Shadow protected int ticksUntilNextProgress;
    // The superclass must still run its kinetic and inventory bookkeeping when
    // empty. Pause only after the breaker has selected a valid target.
    @Inject(method="tick",at=@At(value="INVOKE",target="Lcom/simibubi/create/content/kinetics/base/BlockBreakingKineticBlockEntity;getBreakSpeed()F"),cancellable=true)
    private void excavation$pause(CallbackInfo ci) {
        if (!Excavation.ready(((BlockEntity)(Object)this).getLevel(),breakingPos)) {
            ticksUntilNextProgress = 4;
            ci.cancel();
        }
    }
    @WrapOperation(method="tick",at=@At(value="INVOKE",target="Lcom/simibubi/create/content/kinetics/base/BlockBreakingKineticBlockEntity;onBlockBroken(Lnet/minecraft/world/level/block/state/BlockState;)V"))
    private void excavation$complete(BlockBreakingKineticBlockEntity machine, BlockState state, Operation<Void> original) {
        Excavation.attempt(machine.getLevel(),breakingPos,() -> original.call(machine,state),null);
    }
}

// Optimized cobble generation creates drops without actually removing a block.
// Use the ordinary drill path so a real successful break remains the unit of work.
@Pseudo @Mixin(targets="com.simibubi.create.content.kinetics.drill.DrillBlockEntity",remap=false)
abstract class PhysicalCobble {
    @Inject(method="optimiseCobbleGen",at=@At("HEAD"),cancellable=true)
    private void excavation$physical(BlockState state, CallbackInfoReturnable<Boolean> cir) { cir.setReturnValue(false); }
}

@Pseudo @Mixin(targets="com.simibubi.create.content.kinetics.base.BlockBreakingMovementBehaviour",remap=false)
abstract class MovingDrill {
    @Unique private static final String FUEL_RETRY = "automated_excavation_fuel:retry";
    @Inject(method="tickBreaker",at=@At("HEAD"),cancellable=true)
    private void excavation$pause(MovementContext context, CallbackInfo ci) {
        if (!(context.world instanceof ServerLevel server) || !context.data.contains("BreakingPos")) return;
        BlockPos target = NbtUtils.readBlockPos(context.data.getCompound("BreakingPos"));
        if (!server.hasChunkAt(target)) {
            context.stall = true;
            ci.cancel();
            return;
        }
        var state = server.getBlockState(target);
        if (state.isAir() || state.getBlock() instanceof LiquidBlock) {
            context.data.remove(FUEL_RETRY);
            return; // Let Create retire a disappeared or no-longer-breakable target immediately.
        }
        long now = server.getGameTime();
        var retry = context.data.getCompound(FUEL_RETRY);
        long previous = retry.getLong("tick");
        boolean delayed = !retry.isEmpty() && retry.getLong("target") == target.asLong() && now >= previous && now-previous < 4;
        if (!delayed && Excavation.ready(server,target)) {
            context.data.remove(FUEL_RETRY);
            return;
        }
        if (!delayed) {
            retry.putLong("target",target.asLong());retry.putLong("tick",now);
            context.data.put(FUEL_RETRY,retry);
        }
        context.stall = true;
        ci.cancel();
    }
}

@Pseudo @Mixin(targets={"com.simibubi.create.content.kinetics.base.BlockBreakingMovementBehaviour",
        "com.simibubi.create.content.contraptions.actors.roller.RollerMovementBehaviour"},remap=false)
abstract class MovingBreak {
    @WrapMethod(method="destroyBlock")
    private void excavation$break(MovementContext context, BlockPos pos, Operation<Void> original) {
        Excavation.attempt(context.world,pos,() -> original.call(context,pos),null);
    }
}

@Pseudo @Mixin(targets="com.simibubi.create.content.kinetics.deployer.DeployerHandler",remap=false)
abstract class Deployer {
    @WrapMethod(method="tryHarvestBlock")
    private static boolean excavation$deploy(ServerPlayer player, ServerPlayerGameMode mode, BlockPos pos, Operation<Boolean> original) {
        return Excavation.attempt(player.serverLevel(),pos,() -> original.call(player,mode,pos),false);
    }
}
