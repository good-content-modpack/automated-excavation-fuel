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
    private static final Map<ServerLevel,NearbyFeedIndex<Feed>> LIVE = new IdentityHashMap<>();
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
        long target = pos.asLong();
        var pending = PENDING.getOrDefault(level, Map.of()).get(target);
        if (pending != null) return pending;
        var nearby = LIVE.get(level);
        return nearby == null ? null : nearby.nearest(pos,
            feed -> !feed.isRemoved() && feed.fuel.available(target) && level.hasChunkAt(feed.getBlockPos()));
    }
    public static boolean ready(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel server)) return true;
        if (pos == null || !server.hasChunkAt(pos)) return false;
        var state = server.getBlockState(pos);
        return !state.is(FEED.get()) && (free(state) || find(server,pos) != null);
    }
    private static boolean free(BlockState state) { return state.isAir() || state.getBlock() instanceof LiquidBlock; }
    private static boolean changed(ServerLevel level, BlockPos pos, Block before) {
        return level.hasChunkAt(pos) && !level.getBlockState(pos).is(before);
    }
    public static <T> T attempt(Level level, BlockPos pos, Supplier<T> action, T denied) {
        if (!(level instanceof ServerLevel server)) return action.get();
        if (pos == null || !server.hasChunkAt(pos)) return denied;
        var before = server.getBlockState(pos);
        if (free(before)) return action.get();
        if (before.is(FEED.get())) return denied;
        var feed = find(server,pos);
        if (feed == null) return denied;
        var claims = PENDING.computeIfAbsent(server, s -> new HashMap<>());
        long key = pos.asLong();
        if (claims.putIfAbsent(key, feed) != null) return action.get();
        boolean[] charged = {false};
        return FuelLedger.withCleanup(
            () -> feed.fuel.work(key, action, () -> changed(server,BlockPos.of(key),before.getBlock()), denied,
                () -> charged[0] = true),
            () -> {
                claims.remove(key);
                if (charged[0]) feed.setChanged();
            });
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
        Map<BlockPos,Claim> initial = new LinkedHashMap<>();
        return FuelLedger.withCleanup(() -> {
            for (var it = targets.iterator(); it.hasNext();) {
                var pos = it.next().immutable();
                if (!level.hasChunkAt(pos)) {
                    if (indivisible) return false;
                    it.remove(); continue;
                }
                var state = level.getBlockState(pos);
                if (free(state)) continue;
                if (state.is(FEED.get())) {
                    if (indivisible) return false;
                    it.remove(); continue;
                }
                long key = pos.asLong();
                if (claims.containsKey(key)) continue;
                var feed = find(level,pos);
                if (feed == null || !feed.fuel.reserve(key)) {
                    if (indivisible) return false;
                    it.remove(); continue;
                }
                claims.put(key,feed);
                initial.put(pos,new Claim(feed,feed.fuel,state.getBlock()));
            }
            return work.get();
        }, () -> settleBatch(level,claims,initial));
    }

    private record Claim(Feed feed, FuelLedger ledger, Block before) {}

    private static void settleBatch(ServerLevel level, Map<Long,Feed> claims, Map<BlockPos,Claim> initial) {
        Set<Feed> changedFeeds = new LinkedHashSet<>();
        Throwable failure = null;
        for (var entry : initial.entrySet()) {
            BlockPos pos = entry.getKey();
            Claim claim = entry.getValue();
            claims.remove(pos.asLong());
            try {
                if (claim.ledger.settleObserved(pos.asLong(), () -> changed(level,pos,claim.before)))
                    changedFeeds.add(claim.feed);
            } catch (RuntimeException | Error caught) {
                if (failure == null) failure = caught;
                else if (failure != caught) failure.addSuppressed(caught);
            }
        }
        for (Feed feed : changedFeeds) {
            try { feed.setChanged(); }
            catch (RuntimeException | Error caught) {
                if (failure == null) failure = caught;
                else if (failure != caught) failure.addSuppressed(caught);
            }
        }
        if (failure instanceof RuntimeException exception) throw exception;
        if (failure instanceof Error error) throw error;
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
            if (level instanceof ServerLevel server) LIVE.computeIfAbsent(server, l -> new NearbyFeedIndex<>()).add(worldPosition,this);
        }
        private void forget() {
            if (level instanceof ServerLevel server) {
                var nearby = LIVE.get(server);
                if (nearby != null) {
                    nearby.remove(worldPosition,this);
                    if (nearby.isEmpty()) LIVE.remove(server);
                }
            }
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
