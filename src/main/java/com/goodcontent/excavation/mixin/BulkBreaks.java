package com.goodcontent.excavation.mixin;

import com.goodcontent.excavation.Excavation;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.piston.*;
import net.minecraftforge.registries.ForgeRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.List;

// Explosion Overhaul expands the crater inside finalizeExplosion, after our
// reservations, and triggers separate unmetered glass and dripstone destruction.
// Keep vanilla target selection only for machinery; leave player effects alone.
@Pseudo @Mixin(targets="com.vinlanx.explosionoverhaul.ServerExplosionHandler",remap=false)
abstract class AutomatedCrater {
    @Inject(method="handleExplosion",at=@At("HEAD"),cancellable=true)
    private static void excavation$vanillaTargets(ServerLevel level, Explosion explosion, List<BlockPos> targets, CallbackInfo ci) {
        if (Excavation.automatedBlast(explosion)) ci.cancel();
    }
}

@Mixin(value=Explosion.class,remap=false)
abstract class AutomatedBlast {
    @WrapMethod(method={"finalizeExplosion","m_46075_"})
    private void excavation$blast(boolean particles, Operation<Void> original) {
        var explosion = (Explosion)(Object)this;
        if (!Excavation.automatedBlast(explosion) || !(explosion.getDirectSourceEntity().level() instanceof ServerLevel level)) {
            original.call(particles); return;
        }
        Excavation.batch(level,explosion.getToBlow(),false,() -> { original.call(particles); return true; });
    }
}

@Mixin(value=PistonBaseBlock.class,remap=false)
abstract class IronRod {
    @WrapMethod(method={"moveBlocks","m_60181_"})
    private boolean excavation$push(Level world, BlockPos base, Direction facing, boolean extending, Operation<Boolean> original) {
        if (extending && world instanceof ServerLevel server) {
            var rod = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("quark", "iron_rod"));
            if (rod != null && rod != net.minecraft.world.level.block.Blocks.AIR) {
                for (int i=1;i<=12;i++) {
                    var pos = base.relative(facing,i);
                    if (!server.hasChunkAt(pos)) break;
                    var state = world.getBlockState(pos);
                    if (state.isAir()) break;
                    if (!state.is(rod)) continue;
                    var stroke = new PistonStructureResolver(world,base,facing,true);
                    if (!stroke.resolve()) return false;
                    if (!stroke.getToPush().contains(pos)) break;
                    return Excavation.batch(server,stroke.getToDestroy(),true,() -> original.call(world,base,facing,true));
                }
            }
        }
        return original.call(world,base,facing,extending);
    }
}
