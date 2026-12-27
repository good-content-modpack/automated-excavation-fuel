package com.goodcontent.excavation.mixin;

import com.goodcontent.excavation.Excavation;
import com.goodcontent.excavation.HarvestSelection;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;

@Pseudo @Mixin(targets="wayoftime.bloodmagic.ritual.types.RitualGeode",remap=false)
abstract class GeodeHarvest {
    @Unique private static final TagKey<Block> excavation$harvestable = TagKey.create(Registries.BLOCK,
        new ResourceLocation("bloodmagic", "geode_harvestable"));

    // Stop the slice at the native harvest tag. The next state lookup is loot context, not the candidate.
    @WrapOperation(method="performRitual", require=1, allow=1,
        slice=@Slice(to=@At(value="FIELD",target="Lwayoftime/bloodmagic/common/tags/BloodMagicTags$Blocks;GEODE_HARVESTABLE:Lnet/minecraft/tags/TagKey;")),
        at={@At(value="INVOKE",target="Lnet/minecraft/world/level/Level;m_8055_(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"),
            @At(value="INVOKE",target="Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;")})
    private BlockState excavation$select(Level level, BlockPos pos, Operation<BlockState> original) {
        return HarvestSelection.select(level.hasChunkAt(pos), () -> original.call(level,pos),
            state -> state.is(excavation$harvestable), () -> Excavation.ready(level,pos), Blocks.AIR.defaultBlockState());
    }

    @WrapOperation(method="performRitual",at=@At(value="INVOKE",target="Lwayoftime/bloodmagic/util/helper/BlockProtectionHelper;tryBreakBlockNoDrops(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Ljava/util/UUID;)Z"))
    private boolean excavation$harvest(Level level, BlockPos pos, UUID owner, Operation<Boolean> original) {
        return Excavation.attempt(level,pos,() -> original.call(level,pos,owner),false);
    }
}
