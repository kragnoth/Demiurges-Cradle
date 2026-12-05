package com.example.thaumaturgesolver.matrix;

import com.example.thaumaturgesolver.CommonConfig;
import com.leclowndu93150.thaumaturge.api.aspect.AspectComponents;
import com.leclowndu93150.thaumaturge.api.aspect.AspectIndexAccess;
import com.leclowndu93150.thaumaturge.api.aspect.AspectInstance;
import com.leclowndu93150.thaumaturge.api.aspect.AspectList;
import com.leclowndu93150.thaumaturge.api.aspect.IAspect;
import com.leclowndu93150.thaumaturge.api.casters.IInteractWithCaster;
import com.leclowndu93150.thaumaturge.content.blockentity.AbstractSyncedBlockEntity;
import com.leclowndu93150.thaumaturge.content.infusion.BlockEntityInfusionMatrix;
import com.leclowndu93150.thaumaturge.content.infusion.EssentiaSources;
import com.leclowndu93150.thaumaturge.content.infusion.InstabilityEvents;
import com.leclowndu93150.thaumaturge.content.infusion.MatrixEnvironment;
import com.leclowndu93150.thaumaturge.content.infusion.instability.EjectAftermath;
import com.leclowndu93150.thaumaturge.content.infusion.instability.EjectEffect;
import com.leclowndu93150.thaumaturge.content.infusion.instability.ExplodeEffect;
import com.leclowndu93150.thaumaturge.content.infusion.instability.HarmEffect;
import com.leclowndu93150.thaumaturge.content.infusion.instability.InstabilityContext;
import com.leclowndu93150.thaumaturge.content.infusion.instability.InstabilityEffect;
import com.leclowndu93150.thaumaturge.content.infusion.instability.InstabilityOutcome;
import com.leclowndu93150.thaumaturge.content.infusion.instability.WarpEffect;
import com.leclowndu93150.thaumaturge.content.infusion.instability.ZapEffect;
import com.leclowndu93150.thaumaturge.content.research.pool.AspectPools;
import com.leclowndu93150.thaumaturge.registry.TTSounds;
import com.leclowndu93150.thaumaturge.serialization.TTNbt;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.ConstantInt;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jspecify.annotations.Nullable;

/**
 * The Demiurgic Matrix. Holds one archetype item. Once the altar under it is formed it repeatedly pays the archetype's
 * essentia price (drained one unit at a time from nearby jars, exactly as the Infusion Matrix does) and then produces
 * one plain copy into its output slots. The archetype is never consumed. The GUI comes in a later phase.
 */
public final class BlockEntityDemiurgicMatrix extends AbstractSyncedBlockEntity implements IInteractWithCaster, MenuProvider {
    static final int ARCHETYPE = 0;
    static final int OUTPUT_START = 1;
    static final int OUTPUT_COUNT = 4;

    private static final int IDLE_VALIDATE_INTERVAL = 100;
    private static final int WORK_VALIDATE_INTERVAL = 20;
    private static final int RESURVEY_INTERVAL = 100;
    /** Copied from the Infusion Matrix, where it is private: the cheapest the altar can make a price. */
    private static final float MIN_COST_MULT = 0.5F;
    /** Same floor and roll as the Infusion Matrix; the cap is its public STABILITY_CAP. */
    private static final float STABILITY_FLOOR = -100.0F;
    private static final int INSTABILITY_ROLL_BOUND = 1500;
    /** Every this many essentia in a copy adds one point to its instability, so big copies are riskier. */
    private static final float COMPLEXITY_DIVISOR = 50.0F;
    private static final String MSG = "message.thaumaturge_solver.demiurgic_matrix.";

    public enum Status {
        IDLE,
        WORKING,
        STARVED,
        OUTPUT_FULL,
        /** Held off by the redstone mode; any unfinished copy is kept and resumes when the mode allows it. */
        STOPPED
    }

    /**
     * Slot 0 is the archetype (one item, vetted by {@link ArchetypeRules}); slots 1 to 4 are output. Nothing can be
     * inserted into the output slots from outside, so finished copies are placed by {@link #insertOutput}.
     */
    private final ItemStackHandler items = new ItemStackHandler(1 + OUTPUT_COUNT) {
        @Override
        protected void onContentsChanged(int slot) {
            if (level != null) {
                if (slot == ARCHETYPE && job != null && !running && !level.isClientSide) {
                    // Swapping the archetype of a stopped matrix abandons its unfinished copy (paid essentia is lost).
                    job = null;
                    starved = null;
                }
                setChangedAndSync();
            }
        }

        @Override
        public int getSlotLimit(int slot) {
            return slot == ARCHETYPE ? 1 : super.getSlotLimit(slot);
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return slot == ARCHETYPE && ArchetypeRules.isValid(stack);
        }
    };

    /** One per aspect, so a starved aspect's retry delay never holds up the others. */
    private final Map<ResourceLocation, EssentiaSources> sources = new HashMap<>();

    private boolean active;
    private @Nullable DemiurgicJob job;
    private Status status = Status.IDLE;
    private @Nullable ResourceLocation starved;
    /** Altar stability, as in the Infusion Matrix: recovers while idle, wears down while copying. */
    private float stability;
    /** The price of one copy of the held archetype, kept current so the GUI can show it before a job starts. */
    private AspectList quote = AspectList.EMPTY;

    // Server-only working state, rebuilt after a reload.
    private int count;
    /** The effective on/off switch, derived from the redstone mode. Nothing is copied unless this is true. */
    private boolean running;
    /** Last seen redstone state, so a rising edge can be told apart; saved so a reload is not mistaken for one. */
    private boolean powered;
    private RedstoneMode redstoneMode = RedstoneMode.IGNORED;
    /** Game time of the last instability side effect; not saved, so a reload resets the cooldown. */
    private long lastEventTick = -1L;
    private @Nullable MatrixEnvironment environment;
    private boolean checkSurroundings = true;

    // Client-only animation state (never saved): the spin angle in degrees, its speed per tick, and a 0 to 1 "awake" level.
    private float spin;
    private float spinPrev;
    private float spinSpeed;
    private float wake;

    public BlockEntityDemiurgicMatrix(BlockPos pos, BlockState state) {
        super(DemiurgicRegistry.DEMIURGIC_MATRIX_BE.get(), pos, state);
    }

    public ItemStack archetype() {
        return items.getStackInSlot(ARCHETYPE);
    }

    public float stability() {
        return stability;
    }

    public Status status() {
        return status;
    }

    /** 0 (dormant) to 1 (fully awake). Eases in slowly after forming, like the Infusion Matrix waking up. */
    public float wake() {
        return wake;
    }

    public float spin(float partialTick) {
        return Mth.lerp(partialTick, spinPrev, spin);
    }

    /** Client tick: ease the awake level and the spin speed toward what the Matrix is currently doing. */
    public static void clientTick(Level level, BlockPos pos, BlockState state, BlockEntityDemiurgicMatrix matrix) {
        matrix.animate();
    }

    private void animate() {
        spinPrev = spin;
        wake += ((active ? 1.0F : 0.0F) - wake) * (active ? 0.02F : 0.08F);
        float target = 0.0F;
        if (active) {
            target = switch (status) {
                case WORKING -> 9.0F;
                case IDLE -> 2.0F;
                case STARVED -> 1.5F;
                case OUTPUT_FULL, STOPPED -> 0.5F;
            };
        }
        spinSpeed += (target - spinSpeed) * 0.04F;
        spin += spinSpeed;
    }

    public boolean isActive() {
        return active;
    }

    /** While a copy is in progress the archetype cannot be swapped, so drained essentia is never wasted. */
    public boolean isLocked() {
        return job != null && running;
    }

    public boolean isRunning() {
        return running;
    }

    public RedstoneMode redstoneMode() {
        return redstoneMode;
    }

    /** Server side, from the GUI button: step to the next redstone mode and apply it straight away. */
    public void cycleRedstoneMode() {
        if (level == null || level.isClientSide) {
            return;
        }
        redstoneMode = redstoneMode.next();
        if (redstoneMode == RedstoneMode.PULSE) {
            running = false; // entering pulse mode disarms it; it waits for the next rising signal
        }
        applyRedstone(false);
        setChangedAndSync();
    }

    /** Works out whether the matrix should be running from its mode and the current signal. */
    private void applyRedstone(boolean rising) {
        boolean target = switch (redstoneMode) {
            case IGNORED -> true;
            case HIGH -> powered;
            case LOW -> !powered;
            case PULSE -> running || rising;
        };
        setRunning(target);
    }

    public ItemStackHandler items() {
        return items;
    }

    public @Nullable DemiurgicJob job() {
        return job;
    }

    /** The price of one copy: the running job's if there is one, otherwise the quote for the held archetype. */
    public AspectList price() {
        return job != null ? job.total() : quote;
    }

    /** What is still owed for the current copy, or the whole price when nothing is running. */
    public AspectList owed() {
        return job != null ? job.owed() : quote;
    }

    public Component statusComponent() {
        return switch (status) {
            case WORKING -> Component.translatable(
                    job != null && job.flawed() ? MSG + "status_flawed" : MSG + "status_working",
                    job == null ? 0 : Math.round(job.progress() * 100));
            case STARVED -> Component.translatable(MSG + "starved", aspectName(starved));
            case OUTPUT_FULL -> Component.translatable(MSG + "status_output_full");
            case STOPPED -> Component.translatable(switch (redstoneMode) {
                case HIGH -> MSG + "status_wait_high";
                case LOW -> MSG + "status_wait_low";
                default -> MSG + "status_wait_pulse";
            });
            case IDLE -> Component.translatable(MSG + "status_idle");
        };
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("gui.thaumaturge_solver.demiurgic_matrix.title");
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new DemiurgicMatrixMenu(containerId, inventory, this);
    }

    /** Capability provider: automation only works on a formed altar, and never unrestricted. */
    @Nullable IItemHandler itemAccess(@Nullable Direction side) {
        return active ? new DemiurgicItemAccess(items, side == Direction.DOWN) : null;
    }

    private void setActive(boolean value) {
        if (active == value) {
            return;
        }
        active = value;
        invalidateCapabilities(); // hoppers and pipes cache the handler, so tell them it appeared or went away
        setChangedAndSync();
    }

    // ---------- forming ----------

    /** A wand or caster right-click: form the altar if the structure under the Matrix is valid. */
    @Override
    public boolean onCasterRightClick(
            Level level, ItemStack casterStack, Player player, BlockPos pos, Direction side, InteractionHand hand) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return true;
        }
        if (active) {
            say(player, MSG + "wand_formed");
        } else if (MatrixEnvironment.validLocation(serverLevel, worldPosition)) {
            setActive(true);
            checkSurroundings = true;
            serverLevel.playSound(null, worldPosition, TTSounds.CRAFTSTART.get(), SoundSource.BLOCKS, 0.5F, 1.0F);
            say(player, MSG + "formed");
        } else {
            say(player, MSG + "structure");
        }
        return true;
    }

    private void setRunning(boolean value) {
        if (running != value) {
            running = value;
            setChangedAndSync();
        }
    }

    // ---------- the job loop ----------

    public static void serverTick(Level level, BlockPos pos, BlockState state, BlockEntityDemiurgicMatrix matrix) {
        if (level instanceof ServerLevel serverLevel) {
            matrix.tickServer(serverLevel);
        }
    }

    private void tickServer(ServerLevel level) {
        count++;
        boolean nowPowered = level.hasNeighborSignal(worldPosition);
        boolean rising = nowPowered && !powered;
        if (nowPowered != powered) {
            powered = nowPowered;
            setChanged();
        }
        applyRedstone(rising);
        if (!active || !CommonConfig.MATRIX_ENABLED.get()) {
            return;
        }
        int validateEvery = job != null ? WORK_VALIDATE_INTERVAL : IDLE_VALIDATE_INTERVAL;
        if (count % validateEvery == 0 && !MatrixEnvironment.validLocation(level, worldPosition)) {
            setActive(false);
            return;
        }
        replenishStability(level);
        ItemStack archetype = items.getStackInSlot(ARCHETYPE);
        if (job == null && !ArchetypeRules.isValid(archetype)) {
            if (!quote.isEmpty()) {
                quote = AspectList.EMPTY;
                setChangedAndSync();
            }
            setStatus(Status.IDLE);
            return;
        }
        if (count % RESURVEY_INTERVAL == 0) {
            checkSurroundings = true;
        }
        MatrixEnvironment env = environment(level);
        if (job == null) {
            refreshQuote(env, archetype);
        }
        if (!running) {
            setStatus(Status.STOPPED);
            return;
        }
        int delay = Math.max(1, env.cycleTime() / 2);
        if (count % delay != 0) {
            return;
        }
        if (job == null) {
            startJob(level, env, archetype);
        } else if (job.paid()) {
            finishJob(level);
        } else if (drainOne(level, delay)) {
            // Wear only on a cycle that actually moved essentia, so a starved or empty altar never destabilises.
            stabilityCycle(level, env);
        }
    }

    /** While no copy is running the altar slowly settles back toward full stability, like an idle infusion altar. */
    private void replenishStability(ServerLevel level) {
        if ((job != null && status == Status.WORKING) || stability >= BlockEntityInfusionMatrix.STABILITY_CAP) {
            return;
        }
        MatrixEnvironment env = environment(level);
        if (count % Math.max(5, env.cycleTime() / 2) == 0) {
            stability = Math.min(
                    BlockEntityInfusionMatrix.STABILITY_CAP, stability + Math.max(0.1F, env.stabilityReplenish()));
            setChanged();
        }
    }

    /**
     * One work cycle of wear, copied from the Infusion Matrix: stability drops by a random share of the copy's
     * instability, recovers by the altar's replenish rate, and below zero each cycle risks an instability event
     * (Thaumaturge's own warp, flux and other outcomes). The first event also flaws the copy being made.
     */
    private void stabilityCycle(ServerLevel level, MatrixEnvironment env) {
        float instability = CommonConfig.MATRIX_INSTABILITY.get().floatValue();
        if (instability <= 0.0F || job == null) {
            return;
        }
        RandomSource rand = level.getRandom();
        float jobInstability = (1.0F + job.total().totalAmount() / COMPLEXITY_DIVISOR) * instability;
        stability -= rand.nextFloat() * (jobInstability / stabilityModifier());
        stability = Mth.clamp(
                stability + env.stabilityReplenish(), STABILITY_FLOOR, BlockEntityInfusionMatrix.STABILITY_CAP);
        setChanged();
        if (stability < 0.0F && rand.nextInt(INSTABILITY_ROLL_BOUND) <= Math.abs(stability)) {
            fireInstability(level, env);
            stability += 5.0F + rand.nextFloat() * 5.0F;
            if (!job.flawed() && CommonConfig.MATRIX_FLAWED_OUTPUTS.get()) {
                job = job.withFlawedResult(FlawedOutput.roll(job.result(), rand));
            }
            setChangedAndSync();
        }
    }

    /**
     * Applies one instability event, limited by the configured mode and cooldown. The copy is still flawed by the
     * caller either way; only the side effect on bystanders is throttled.
     */
    private void fireInstability(ServerLevel level, MatrixEnvironment env) {
        long now = level.getGameTime();
        long cooldown = CommonConfig.MATRIX_EVENT_COOLDOWN_SECONDS.get() * 20L;
        if (lastEventTick >= 0 && now - lastEventTick < cooldown) {
            return;
        }
        lastEventTick = now;
        CommonConfig.EventMode mode = CommonConfig.MATRIX_EVENT_MODE.get();
        if (mode == CommonConfig.EventMode.FULL) {
            InstabilityEvents.trigger(level, worldPosition, env.pedestals(), stability);
            return;
        }
        InstabilityContext context = new InstabilityContext(level, worldPosition, env.pedestals(), stability);
        if (mode == CommonConfig.EventMode.WARP_ONLY) {
            new WarpEffect(
                            CommonConfig.MATRIX_PERMANENT_WARP_CHANCE.get().floatValue(),
                            ConstantInt.of(1),
                            UniformInt.of(2, 5))
                    .apply(context);
            return;
        }
        for (int attempt = 0; attempt < 8; attempt++) {
            Optional<InstabilityOutcome> outcome =
                    InstabilityOutcome.roll(level.registryAccess(), level.getRandom());
            if (outcome.isEmpty()) {
                return;
            }
            InstabilityEffect effect = outcome.get().effect();
            if (!isLethal(effect)) {
                effect.apply(context);
                return;
            }
        }
    }

    /** Effects that hurt or blow things up; everything else (warp, item ejection, flux) is allowed in NON_LETHAL. */
    private static boolean isLethal(InstabilityEffect effect) {
        return effect instanceof ZapEffect
                || effect instanceof HarmEffect
                || effect instanceof ExplodeEffect
                || (effect instanceof EjectEffect eject && eject.aftermath() == EjectAftermath.EXPLODE);
    }

    private float stabilityModifier() {
        if (stability > BlockEntityInfusionMatrix.STABILITY_CAP / 2.0F) {
            return 5.0F;
        }
        if (stability >= 0.0F) {
            return 6.0F;
        }
        return stability > -25.0F ? 7.0F : 8.0F;
    }

    private MatrixEnvironment environment(ServerLevel level) {
        if (environment == null || checkSurroundings) {
            checkSurroundings = false;
            environment = MatrixEnvironment.survey(level, worldPosition);
        }
        return environment;
    }

    /**
     * The Infusion Matrix's own rule: base price times the altar's cost multiplier (never below 0.5), here also times
     * the server's config multiplier. Unlike the matrix, an aspect never rounds down to nothing: every aspect costs at
     * least 1, so a cheap item can never be copied for free.
     */
    static AspectList scaledCost(MatrixEnvironment env, AspectList base) {
        float mult = Math.max(MIN_COST_MULT, env.costMult())
                * CommonConfig.MATRIX_COST_MULTIPLIER.get().floatValue();
        AspectList scaled = AspectList.EMPTY;
        for (AspectInstance entry : base.entries()) {
            scaled = scaled.add(entry.aspect(), Math.max(1, (int) (entry.amount() * mult)));
        }
        return scaled;
    }

    private void refreshQuote(MatrixEnvironment env, ItemStack archetype) {
        AspectList fresh = scaledCost(env, AspectIndexAccess.of(archetype));
        if (!fresh.equals(quote)) {
            quote = fresh;
            setChangedAndSync();
        }
    }

    private void startJob(ServerLevel level, MatrixEnvironment env, ItemStack archetype) {
        AspectList cost = scaledCost(env, AspectIndexAccess.of(archetype));
        job = new DemiurgicJob(new ItemStack(archetype.getItem()), cost, cost, false);
        quote = cost;
        starved = null;
        sources.clear();
        level.playSound(null, worldPosition, TTSounds.CRAFTSTART.get(), SoundSource.BLOCKS, 0.5F, 1.0F);
        status = Status.WORKING;
        setChangedAndSync();
    }

    private boolean drainOne(ServerLevel level, int delay) {
        for (AspectInstance owed : job.owed().entries()) {
            EssentiaSources source =
                    sources.computeIfAbsent(AspectPools.idOf(owed.aspect()), id -> new EssentiaSources(worldPosition));
            if (source.drain(level, owed.aspect(), owed.amount() > 1 ? delay : 0)) {
                job = job.withOwed(job.owed().reduce(owed.aspect(), 1));
                starved = null;
                status = Status.WORKING;
                setChangedAndSync();
                return true;
            }
        }
        ResourceLocation first = AspectPools.idOf(job.owed().entries().get(0).aspect());
        if (!first.equals(starved) || status != Status.STARVED) {
            starved = first;
            status = Status.STARVED;
            setChangedAndSync();
        }
        return false;
    }

    private void finishJob(ServerLevel level) {
        ItemStack result = job.result();
        if (!result.isEmpty() && !insertOutput(result).isEmpty()) {
            // Nothing is voided: keep the paid-for copy and try again next cycle.
            setStatus(Status.OUTPUT_FULL);
            return;
        }
        level.playSound(
                null,
                worldPosition,
                result.isEmpty() ? SoundEvents.FIRE_EXTINGUISH : SoundEvents.AMETHYST_BLOCK_CHIME,
                SoundSource.BLOCKS,
                0.6F,
                1.0F);
        job = null;
        starved = null;
        status = Status.IDLE;
        if (redstoneMode == RedstoneMode.PULSE) {
            running = false; // one copy per pulse
        }
        checkSurroundings = true;
        setChangedAndSync();
    }

    /** Puts a finished copy into the output slots, merging stacks. Returns whatever did not fit. */
    private ItemStack insertOutput(ItemStack stack) {
        ItemStack left = stack.copy();
        for (int slot = OUTPUT_START; slot < items.getSlots() && !left.isEmpty(); slot++) {
            ItemStack present = items.getStackInSlot(slot);
            if (present.isEmpty()) {
                int n = Math.min(left.getCount(), left.getMaxStackSize());
                items.setStackInSlot(slot, left.copyWithCount(n));
                left.shrink(n);
            } else if (ItemStack.isSameItemSameComponents(present, left)) {
                int n = Math.min(present.getMaxStackSize() - present.getCount(), left.getCount());
                if (n > 0) {
                    items.setStackInSlot(slot, present.copyWithCount(present.getCount() + n));
                    left.shrink(n);
                }
            }
        }
        return left;
    }

    private void setStatus(Status next) {
        if (status != next) {
            status = next;
            setChangedAndSync();
        }
    }

    // ---------- player interaction (interim, until the GUI) ----------

    /** Right-click holding an item on a formed Matrix: try to make it the archetype. */
    void onUseWithItem(Player player, ItemStack held) {
        if (isLocked()) {
            say(player, MSG + "locked");
            return;
        }
        ArchetypeRules.Verdict verdict = ArchetypeRules.check(held);
        if (verdict != ArchetypeRules.Verdict.OK) {
            say(player, verdict.messageKey());
            return;
        }
        if (!items.getStackInSlot(ARCHETYPE).isEmpty()) {
            say(player, MSG + "archetype_full");
            return;
        }
        Component name = held.getHoverName();
        items.insertItem(ARCHETYPE, held.copyWithCount(1), false);
        if (!player.getAbilities().instabuild) {
            held.shrink(1);
        }
        player.displayClientMessage(Component.translatable(MSG + "archetype_set", name), true);
    }

    /** Right-click with an empty hand: report the state, or (sneaking) take the archetype and any finished copies. */
    void onUse(Player player, boolean sneaking) {
        if (!active) {
            say(player, MSG + "not_formed");
            return;
        }
        if (sneaking) {
            boolean gave = false;
            boolean heldBack = false;
            for (int slot = 0; slot < items.getSlots(); slot++) {
                ItemStack stack = items.getStackInSlot(slot);
                if (stack.isEmpty()) {
                    continue;
                }
                if (slot == ARCHETYPE && isLocked()) {
                    heldBack = true;
                    continue;
                }
                items.setStackInSlot(slot, ItemStack.EMPTY);
                ItemHandlerHelper.giveItemToPlayer(player, stack);
                gave = true;
            }
            say(player, gave ? MSG + "emptied" : heldBack ? MSG + "locked" : MSG + "status_none");
            return;
        }
        player.openMenu(this, worldPosition);
    }

    private Component aspectName(@Nullable ResourceLocation id) {
        if (id == null || level == null) {
            return Component.literal("?");
        }
        return level.registryAccess()
                .lookupOrThrow(IAspect.REGISTRY_KEY)
                .get(ResourceKey.create(IAspect.REGISTRY_KEY, id))
                .<Component>map(AspectComponents::name)
                .orElse(Component.literal(id.toString()));
    }

    /** Spill everything when the block is broken. Essentia already paid toward an unfinished copy is lost. */
    void dropContents(Level level, BlockPos pos) {
        for (int slot = 0; slot < items.getSlots(); slot++) {
            ItemStack stack = items.getStackInSlot(slot);
            if (!stack.isEmpty()) {
                Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), stack);
                items.setStackInSlot(slot, ItemStack.EMPTY);
            }
        }
    }

    private static void say(Player player, @Nullable String key) {
        if (key != null) {
            player.displayClientMessage(Component.translatable(key), true);
        }
    }

    // ---------- persistence (also what is synced to clients) ----------

    @Override
    protected void saveAdditional(CompoundTag output, HolderLookup.Provider registries) {
        super.saveAdditional(output, registries);
        output.putBoolean("Active", active);
        output.putBoolean("Running", running);
        output.putBoolean("Powered", powered);
        output.putInt("RedstoneMode", redstoneMode.ordinal());
        output.putFloat("Stability", stability);
        output.put("Inventory", items.serializeNBT(registries));
        output.putInt("Status", status.ordinal());
        TTNbt.storeNullable(output, "Job", DemiurgicJob.CODEC, registries, job);
        if (starved != null) {
            output.putString("Starved", starved.toString());
        }
        if (!quote.isEmpty()) {
            TTNbt.store(output, "Quote", AspectList.CODEC, registries, quote);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag input, HolderLookup.Provider registries) {
        super.loadAdditional(input, registries);
        active = input.getBoolean("Active");
        running = input.getBoolean("Running");
        powered = input.getBoolean("Powered");
        redstoneMode = RedstoneMode.byOrdinal(input.getInt("RedstoneMode"));
        stability = input.getFloat("Stability");
        if (input.contains("Inventory")) {
            items.deserializeNBT(registries, input.getCompound("Inventory"));
        }
        status = Status.values()[Mth.clamp(input.getInt("Status"), 0, Status.values().length - 1)];
        job = TTNbt.read(input, "Job", DemiurgicJob.CODEC, registries).orElse(null);
        quote = TTNbt.read(input, "Quote", AspectList.CODEC, registries).orElse(AspectList.EMPTY);
        starved = input.contains("Starved") ? ResourceLocation.tryParse(input.getString("Starved")) : null;
        checkSurroundings = true;
    }
}
