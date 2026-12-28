package com.goodcontent.excavation.mixin;

import com.goodcontent.excavation.Excavation;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.util.FakePlayer;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo @Mixin(targets="li.cil.oc2.common.bus.device.rpc.item.BlockOperationsModuleDevice",remap=false)
abstract class Robot {
    @WrapMethod(method="tryHarvestBlock")
    private boolean excavation$harvest(ServerLevel level, BlockPos pos, Operation<Boolean> original) {
        return Excavation.attempt(level,pos,() -> original.call(level,pos),false);
    }
}

@Pseudo @Mixin(targets="me.desht.pneumaticcraft.common.block.entity.GasLiftBlockEntity",remap=false)
abstract class GasLift {
    @Shadow private int currentDepth;
    @Shadow private boolean isPipe(Level level, BlockPos pos) { throw new AssertionError(); }
    @WrapMethod(method="tryDigDown")
    private boolean excavation$dig(Operation<Boolean> original) {
        var be = (BlockEntity)(Object)this;
        var pos = be.getBlockPos().below(currentDepth+1);
        var level = be.getLevel();
        if (isPipe(level,pos)) return original.call();
        return Excavation.attempt(level,pos,original::call,false);
    }
}

// Drones and controllers send start/stop actions. Only gate the actual server
// completion, which can occur several ticks later, not either input action.
@Mixin(value=ServerPlayerGameMode.class,remap=false)
abstract class FakePlayerHarvest {
    @Unique private ServerPlayer excavation$player;
    @Inject(method="<init>",at=@At("RETURN"))
    private void excavation$owner(ServerPlayer player, CallbackInfo ci) { excavation$player = player; }
    @WrapMethod(method={"destroyBlock", "m_9280_"})
    private boolean excavation$harvest(BlockPos pos, Operation<Boolean> original) {
        if (!(excavation$player instanceof FakePlayer)) return original.call(pos);
        return Excavation.attempt(excavation$player.serverLevel(),pos,() -> original.call(pos),false);
    }
}

@Pseudo @Mixin(targets="com.github.alexmodguy.alexscaves.server.entity.item.QuarrySmasherEntity",remap=false)
abstract class Smasher {
    // Wait before starting the slam, not after its sound and animation.
    @Inject(method={"tick","m_8119_"},at=@At(value="INVOKE",ordinal=0,target="Lcom/github/alexmodguy/alexscaves/server/entity/item/QuarrySmasherEntity;setSlamming(Z)V"),cancellable=true)
    private void excavation$pause(CallbackInfo ci) {
        if (!Excavation.ready(((net.minecraft.world.entity.Entity)(Object)this).level(),getTargetPos())) ci.cancel();
    }
    @Shadow public abstract BlockPos getTargetPos();
    @WrapOperation(method={"tick","m_8119_"},require=1,allow=1,at={
        @At(value="INVOKE",target="Lnet/minecraft/world/level/Level;m_46961_(Lnet/minecraft/core/BlockPos;Z)Z"),
        @At(value="INVOKE",target="Lnet/minecraft/world/level/Level;destroyBlock(Lnet/minecraft/core/BlockPos;Z)Z")})
    private boolean excavation$smash(Level level, BlockPos pos, boolean drops, Operation<Boolean> original) {
        return Excavation.attempt(level,pos,() -> original.call(level,pos,drops),false);
    }
}

@Pseudo @Mixin(targets="appeng.parts.automation.ItemPickupStrategy",remap=false)
abstract class AnnihilationPlane {
    @WrapOperation(method="breakBlockAndStoreExtraItems",require=1,allow=1,at={
        @At(value="INVOKE",target="Lnet/minecraft/server/level/ServerLevel;m_46961_(Lnet/minecraft/core/BlockPos;Z)Z"),
        @At(value="INVOKE",target="Lnet/minecraft/server/level/ServerLevel;destroyBlock(Lnet/minecraft/core/BlockPos;Z)Z")})
    private boolean excavation$annihilate(ServerLevel level, BlockPos pos, boolean drops, Operation<Boolean> original) {
        return Excavation.attempt(level,pos,() -> original.call(level,pos,drops),false);
    }
}

@Pseudo @Mixin(targets="com.github.alexthe666.rats.server.entity.ai.goal.harvest.RatQuarryGoal",remap=false)
abstract class RatQuarry {
    // Rats 8.1.3: reads 0 and 1 check support below a swimming rat. Never
    // fake air there: that can cause the rat to overwrite an existing support.
    // Read 2 selects the mining target before any progress or cargo creation.
    @WrapOperation(method={"tick","m_8037_"},require=1,allow=1,at={
        @At(value="INVOKE",ordinal=2,target="Lnet/minecraft/world/level/Level;m_8055_(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"),
        @At(value="INVOKE",ordinal=2,target="Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;")})
    private BlockState excavation$pause(Level level, BlockPos pos, Operation<BlockState> original) {
        return Excavation.ready(level,pos) ? original.call(level,pos) : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
    }
    @WrapOperation(method={"tick","m_8037_"},require=1,allow=1,at={
        @At(value="INVOKE",target="Lnet/minecraft/world/level/Level;m_46961_(Lnet/minecraft/core/BlockPos;Z)Z"),
        @At(value="INVOKE",target="Lnet/minecraft/world/level/Level;destroyBlock(Lnet/minecraft/core/BlockPos;Z)Z")})
    private boolean excavation$mine(Level level, BlockPos pos, boolean drops, Operation<Boolean> original) {
        return Excavation.attempt(level,pos,() -> original.call(level,pos,drops),false);
    }
}
