package com.goodcontent.excavation.mixin;

import com.goodcontent.excavation.Excavation;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo @Mixin(targets="wayoftime.bloodmagic.ritual.types.RitualGeode",remap=false)
abstract class GeodeHarvest {
    // Only the harvest loop. The subsequent budding-growth loop is not destruction.
    @WrapOperation(method="performRitual",at=@At(value="INVOKE",ordinal=1,target="Lnet/minecraft/world/level/Level;m_8055_(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState excavation$select(Level level, BlockPos pos, Operation<BlockState> original) {
        return Excavation.ready(level,pos) ? original.call(level,pos) : Blocks.AIR.defaultBlockState();
    }
    @WrapOperation(method="performRitual",at=@At(value="INVOKE",target="Lwayoftime/bloodmagic/util/helper/BlockProtectionHelper;tryBreakBlockNoDrops(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Ljava/util/UUID;)Z"))
    private boolean excavation$harvest(Level level, BlockPos pos, UUID owner, Operation<Boolean> original) {
        return Excavation.attempt(level,pos,() -> original.call(level,pos,owner),false);
    }
}
