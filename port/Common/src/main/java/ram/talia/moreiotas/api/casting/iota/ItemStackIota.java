package ram.talia.moreiotas.api.casting.iota;

import at.petrak.hexcasting.api.casting.eval.CastingEnvironment;
import at.petrak.hexcasting.api.casting.iota.Iota;
import at.petrak.hexcasting.api.casting.iota.IotaType;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.MapCodec;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.RegistryOps;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayDeque;
import ram.talia.moreiotas.xplat.IXplatAbstractions;

public class ItemStackIota extends Iota {
    private static final String TAG_STACK_ID = "moreiotas:stack_id";
    private static final String TAG_STACK_COUNT = "moreiotas:stack_count";
    private static final String TAG_STACK_TAG = "moreiotas:stack_tag";
    private static final int LEGACY_DATA_VERSION = 3465; // Upstream Minecraft 1.20.1

    private final ItemStack stack;

    private ItemStackIota(ItemStack stack) {
        super(() -> TYPE);
        this.stack = stack;
    }

    public ItemStack getItemStack() {
        return stack;
    }

    @Override
    protected boolean toleratesOther(Iota that) {
        return that instanceof ItemStackIota other && ItemStack.matches(stack, other.stack);
    }

    @Override
    public int hashCode() {
        return stack.isEmpty() ? 0 : ItemStack.hashItemAndComponents(stack);
    }

    @Override
    public boolean isTruthy(CastingEnvironment env) {
        return isTruthy();
    }

    public boolean isTruthy() {
        return !stack.isEmpty();
    }

    @Override
    public Component display() {
        if (stack.isEmpty()) {
            return Component.translatable("moreiotas.tooltip.stack.empty").withColor(0x1e90ff);
        }
        return Component.translatable("moreiotas.tooltip.stack.format", stack.getCount(), stack.getDisplayName())
                .withColor(0x1e90ff);
    }

    public static ItemStackIota createFiltered(ItemStack originalStack) {
        return new ItemStackIota(filter(originalStack));
    }

    private static ItemStack filter(ItemStack original) {
        if (original.isEmpty()) {
            return ItemStack.EMPTY;
        }

        var copy = original.copy();
        var customData = copy.get(DataComponents.CUSTOM_DATA);
        if (customData != null) {
            copy.set(DataComponents.CUSTOM_DATA, customData.update(ItemStackIota::stripLegacyStacks));
        }

        IXplatAbstractions.INSTANCE.filterHexStackComponents(copy, ItemStackIota::stripStackIota);

        var container = copy.get(DataComponents.CONTAINER);
        if (container != null) {
            copy.set(DataComponents.CONTAINER, container.copyWithContents(container.itemCopies().map(ItemStackIota::filter)));
        }
        var bundle = copy.get(DataComponents.BUNDLE_CONTENTS);
        if (bundle != null) {
            copy.set(DataComponents.BUNDLE_CONTENTS, bundle.copyWithContents(bundle.itemCopies().map(ItemStackIota::filter)));
        }
        var projectiles = copy.get(DataComponents.CHARGED_PROJECTILES);
        if (projectiles != null) {
            copy.set(DataComponents.CHARGED_PROJECTILES,
                    projectiles.copyWithContents(projectiles.itemCopies().map(ItemStackIota::filter)));
        }
        return copy;
    }

    private static Iota stripStackIota(Iota iota) {
        return iota instanceof ItemStackIota ? new ItemStackIota(ItemStack.EMPTY) : iota;
    }

    private static void stripLegacyStacks(CompoundTag root) {
        var work = new ArrayDeque<Tag>();
        work.add(root);
        while (!work.isEmpty()) {
            switch (work.removeFirst()) {
                case CompoundTag compound -> {
                    if (compound.contains(TAG_STACK_ID)) {
                        compound.remove(TAG_STACK_ID);
                        compound.remove(TAG_STACK_COUNT);
                        compound.remove(TAG_STACK_TAG);
                    }
                    compound.keySet().forEach(key -> work.add(compound.get(key)));
                }
                case ListTag list -> work.addAll(list);
                default -> {}
            }
        }
    }

    private static DataResult<ItemStack> readLegacy(Dynamic<?> dynamic) {
        var ops = dynamic.getOps() instanceof RegistryOps<?> registryOps
                ? registryOps.withParent(NbtOps.INSTANCE) : NbtOps.INSTANCE;
        if (!(dynamic.convert(NbtOps.INSTANCE).getValue() instanceof CompoundTag payload)
                || payload.getString(TAG_STACK_ID).isEmpty() || payload.getInt(TAG_STACK_COUNT).isEmpty()) {
            return DataResult.error(() -> "Expected original MoreIotas item ID and count");
        }

        int count = payload.getIntOr(TAG_STACK_COUNT, 0);
        if (count <= 0 || payload.getStringOr(TAG_STACK_ID, "").equals("minecraft:air")) {
            return DataResult.success(ItemStack.EMPTY);
        }

        var legacy = new CompoundTag();
        legacy.putString("id", payload.getStringOr(TAG_STACK_ID, ""));
        legacy.putByte("Count", (byte) Math.min(count, Byte.MAX_VALUE));
        payload.getCompound(TAG_STACK_TAG).ifPresent(tag -> legacy.put("tag", tag.copy()));
        var fixed = DataFixers.getDataFixer().update(References.ITEM_STACK, new Dynamic<Tag>(NbtOps.INSTANCE, legacy),
                LEGACY_DATA_VERSION, SharedConstants.getCurrentVersion().dataVersion().version());
        if (!(fixed.getValue() instanceof CompoundTag updated)) {
            return DataResult.error(() -> "Expected migrated item stack compound");
        }
        updated.putInt("count", count);
        return ItemStack.CODEC.parse(ops, updated);
    }

    public static final IotaType<ItemStackIota> TYPE = new IotaType<>() {
        private final MapCodec<ItemStackIota> data = Codec.withAlternative(
                        ItemStack.OPTIONAL_CODEC, Codec.PASSTHROUGH.flatXmap(
                                ItemStackIota::readLegacy,
                                stack -> DataResult.error(() -> "Original MoreIotas item stacks are import-only")))
                .xmap(ItemStackIota::new, ItemStackIota::getItemStack).fieldOf("value");

        @Override
        public MapCodec<ItemStackIota> codec() {
            return data;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, ItemStackIota> streamCodec() {
            return ItemStack.OPTIONAL_STREAM_CODEC.map(ItemStackIota::new, ItemStackIota::getItemStack);
        }

        @Override
        public int color() {
            return 0xff1e90ff;
        }
    };
}
