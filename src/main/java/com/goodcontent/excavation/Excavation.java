package com.goodcontent.excavation;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.common.capabilities.*;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.registries.*;
import java.util.*;
import java.util.function.Supplier;

@Mod(Excavation.ID)
@Mod.EventBusSubscriber(modid=Excavation.ID)
public final class Excavation {
    static final String ID = "automated_excavation_fuel";
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ID);
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, ID);
    private static final DeferredRegister<BlockEntityType<?>> TYPES = DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, ID);
    private static final RegistryObject<Item> CHARGE = ITEMS.register("excavation_charge", () -> new Item(new Item.Properties()));
    private static final RegistryObject<Block> FEED = BLOCKS.register("excavation_feed", FeedBlock::new);
    private static final RegistryObject<BlockEntityType<Feed>> TYPE = TYPES.register("excavation_feed", () -> BlockEntityType.Builder.of(Feed::new, FEED.get()).build(null));
    private static final Map<ServerLevel,Map<BlockPos,Feed>> LIVE = new IdentityHashMap<>();
    private static final Map<ServerLevel,Map<Long,Feed>> PENDING = new IdentityHashMap<>();

    public Excavation() {
        var bus = FMLJavaModLoadingContext.get().getModEventBus();
        ITEMS.register("excavation_feed", () -> new BlockItem(FEED.get(), new Item.Properties()));
        ITEMS.register(bus); BLOCKS.register(bus); TYPES.register(bus);
    }
    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) { LIVE.remove(level); PENDING.remove(level); }
    }
    private static Feed find(ServerLevel level, BlockPos pos) {
        var pending = PENDING.getOrDefault(level, Map.of()).get(pos.asLong());
        if (pending != null) return pending;
        Feed best = null;
        double distance = Double.MAX_VALUE;
        for (var f : LIVE.getOrDefault(level, Map.of()).values()) {
            BlockPos at = f.getBlockPos();
            double d = Math.hypot(at.getX()-pos.getX(),at.getZ()-pos.getZ());
            if (d <= 64 && d < distance && !f.isRemoved() && f.fuel.available(pos.asLong()) && level.hasChunkAt(at)) {
                best = f; distance = d;
            }
        }
        return best;
    }
    public static boolean ready(Level level, BlockPos pos) {
        return !(level instanceof ServerLevel server) || find(server,pos) != null;
    }
    public static <T> T attempt(Level level, BlockPos pos, Supplier<T> action, T denied) {
        if (!(level instanceof ServerLevel server)) return action.get();
        if (!server.hasChunkAt(pos)) return denied;
        var before = server.getBlockState(pos);
        if (before.isAir() || before.getBlock() instanceof LiquidBlock) return action.get();
        var feed = find(server,pos);
        if (feed == null || feed.getBlockPos().equals(pos)) return denied;
        var claims = PENDING.computeIfAbsent(server, s -> new HashMap<>());
        long key = pos.asLong();
        if (claims.putIfAbsent(key, feed) != null) return action.get();
        try {
            return feed.fuel.work(key, action, () -> !server.getBlockState(BlockPos.of(key)).is(before.getBlock()), denied);
        } finally {
            claims.remove(key);
            feed.setChanged();
        }
    }

    public static boolean automatedBlast(net.minecraft.world.level.Explosion explosion) {
        return explosion.getDirectSourceEntity() instanceof net.minecraft.world.entity.item.PrimedTnt tnt
                && tnt.level() instanceof ServerLevel
                && (tnt.getOwner() == null || tnt.getOwner() instanceof net.minecraftforge.common.util.FakePlayer);
    }

    /** Reserve before any bulk drops. Piston strokes are indivisible; explosions
     * keep only funded targets in the same list that vanilla sends to peers. */
    public static boolean batch(ServerLevel level, List<BlockPos> targets, boolean indivisible, Supplier<Boolean> work) {
        var claims = PENDING.computeIfAbsent(level, s -> new HashMap<>());
        Map<BlockPos,Block> initial = new LinkedHashMap<>();
        try {
            for (var it = targets.iterator(); it.hasNext();) {
                var pos = it.next().immutable();
                if (claims.containsKey(pos.asLong())) continue;
                if (!level.hasChunkAt(pos)) {
                    if (indivisible) return false;
                    it.remove(); continue;
                }
                var state = level.getBlockState(pos);
                if (state.isAir() || state.getBlock() instanceof LiquidBlock) continue;
                var feed = find(level,pos);
                if (state.is(FEED.get()) || feed == null || !feed.fuel.reserve(pos.asLong())) {
                    if (indivisible) return false;
                    it.remove(); continue;
                }
                claims.put(pos.asLong(),feed);
                initial.put(pos,state.getBlock());
            }
            return work.get();
        } finally {
            initial.forEach((pos,block) -> {
                var feed = claims.remove(pos.asLong());
                feed.fuel.settle(pos.asLong(), !level.getBlockState(pos).is(block));
                feed.setChanged();
            });
        }
    }

    private static final class FeedBlock extends BaseEntityBlock {
        FeedBlock() { super(Properties.of().strength(4, 12).sound(SoundType.METAL).pushReaction(PushReaction.BLOCK)); }
        @Override public RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
        @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new Feed(pos,state); }
        @Override public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
            if (!level.isClientSide && level.getBlockEntity(pos) instanceof Feed feed) {
                var stack = player.getItemInHand(hand);
                if (stack.is(CHARGE.get())) player.setItemInHand(hand,feed.insertItem(0,stack,false));
                player.displayClientMessage(Component.translatable("message.automated_excavation_fuel.balance",feed.fuel.units()),true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        @Override public void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
            if (!next.is(this) && !level.isClientSide && level.getBlockEntity(pos) instanceof Feed f) {
                int whole = f.fuel.units()/FuelLedger.YIELD;
                if (whole > 0) popResource(level, pos, new ItemStack(CHARGE.get(),whole));
            }
            super.onRemove(state,level,pos,next,moving);
        }
    }
    static final class Feed extends BlockEntity implements IItemHandler {
        private FuelLedger fuel = new FuelLedger(0);
        private LazyOptional<IItemHandler> input = LazyOptional.of(() -> this);
        Feed(BlockPos pos, BlockState state) { super(TYPE.get(),pos,state); }
        @Override public void onLoad() {
            super.onLoad();
            if (level instanceof ServerLevel server) LIVE.computeIfAbsent(server, l -> new LinkedHashMap<>()).put(worldPosition,this);
        }
        private void forget() {
            if (level instanceof ServerLevel server && LIVE.containsKey(server)) LIVE.get(server).remove(worldPosition,this);
        }
        @Override public void setRemoved() { forget(); super.setRemoved(); }
        @Override public void onChunkUnloaded() { forget(); super.onChunkUnloaded(); }
        @Override public void saveAdditional(CompoundTag nbt) { super.saveAdditional(nbt); nbt.putInt("Breaks",fuel.units()); }
        @Override public void load(CompoundTag nbt) { super.load(nbt); fuel = new FuelLedger(nbt.getInt("Breaks")); }
        @Override public void invalidateCaps() { super.invalidateCaps(); input.invalidate(); }
        @Override public void reviveCaps() { super.reviveCaps(); input = LazyOptional.of(() -> this); }
        @Override public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
            return cap == ForgeCapabilities.ITEM_HANDLER ? input.cast() : super.getCapability(cap,side);
        }
        public int getSlots() { return 1; }
        public int getSlotLimit(int slot) { return 64; }
        public boolean isItemValid(int slot, ItemStack stack) { return slot == 0 && stack.is(CHARGE.get()); }
        public ItemStack getStackInSlot(int slot) { return ItemStack.EMPTY; }
        public ItemStack extractItem(int slot,int count,boolean simulate) { return ItemStack.EMPTY; }
        public ItemStack insertItem(int slot,ItemStack stack,boolean simulate) {
            if (!isItemValid(slot,stack) || isRemoved()) return stack;
            int accepted = fuel.insert(stack.getCount(),simulate);
            if (!simulate && accepted > 0) setChanged();
            return stack.copyWithCount(stack.getCount()-accepted);
        }
    }
}
