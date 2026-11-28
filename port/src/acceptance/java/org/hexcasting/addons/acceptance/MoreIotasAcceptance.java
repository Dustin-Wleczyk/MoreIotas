package org.hexcasting.addons.acceptance;

import at.petrak.hexcasting.api.HexAPI;
import at.petrak.hexcasting.api.HexRegistries;
import at.petrak.hexcasting.api.casting.ActionRegistryEntry;
import at.petrak.hexcasting.api.casting.arithmetic.Arithmetic;
import at.petrak.hexcasting.api.casting.eval.env.StaffCastEnv;
import at.petrak.hexcasting.api.casting.eval.vm.CastingImage;
import at.petrak.hexcasting.api.casting.eval.vm.CastingVM;
import at.petrak.hexcasting.api.casting.iota.*;
import at.petrak.hexcasting.api.casting.math.HexPattern;
import at.petrak.hexcasting.api.utils.TreeList;
import at.petrak.hexcasting.common.lib.HexDataComponents;
import at.petrak.hexcasting.common.lib.HexItems;
import at.petrak.hexcasting.common.lib.hex.HexActions;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.WritableBookContent;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.ejml.simple.SimpleMatrix;
import org.jblas.DoubleMatrix;
import org.slf4j.LoggerFactory;
import ram.talia.moreiotas.api.casting.iota.*;
import ram.talia.moreiotas.api.matrices.MatrixConverter;
import ram.talia.moreiotas.api.mod.MoreIotasConfig;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Mod("moreiotas_acceptance")
public final class MoreIotasAcceptance {
    private static final BlockPos CHEST = new BlockPos(5, 81, 5);
    private static final BlockPos SIGN = CHEST.east();
    private static final BlockPos LECTERN = CHEST.south();
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("MoreIotasAcceptance");

    public MoreIotasAcceptance() {
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> {
            var world = event.getServer().overworld();
            world.setChunkForced(0, 0, true);
            world.getChunk(0, 0);
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
            if (event.getServer().getTickCount() == 10) run(event);
        });
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    @SuppressWarnings("unchecked")
    private static HexPattern pattern(String path) {
        var actions = (Registry<ActionRegistryEntry>) BuiltInRegistries.REGISTRY.getValue(HexRegistries.ACTION.identifier());
        var action = actions.getValue(Identifier.fromNamespaceAndPath("moreiotas", path));
        check(action != null, "MoreIotas action registered: " + path);
        return action.prototype();
    }

    private static Iota cast(ServerPlayer player, HexPattern pattern, boolean success, Iota... args) {
        var image = new CastingImage(TreeList.from(List.of(args)), 0, TreeList.empty(), false, false, 0, Map.of());
        var vm = new CastingVM(image, new StaffCastEnv(player, InteractionHand.MAIN_HAND));
        var result = vm.queueExecuteAndWrapIotas(List.of(new PatternIota(pattern)), player.level());
        check(result.getResolutionType().getSuccess() == success,
                "Expected cast success=" + success + " for " + pattern + ", got " + result.getResolutionType());
        var stack = vm.getImage().getStack();
        return stack.isEmpty() ? null : stack.getLast();
    }

    private static StringIota string(String value) {
        return StringIota.makeUnchecked(value);
    }

    private static void matrix(Iota actual, double[][] expected) throws Exception {
        check(actual instanceof MatrixIota matrix
                && matrix.getSimpleMatrix().isIdentical(new SimpleMatrix(expected), 1e-8), "Unexpected matrix " + actual);
    }

    private static void cases(ServerPlayer player, ServerLevel world, Path directory) throws Exception {
        for (Class<?> type : List.of(StringIota.class, SimpleMatrix.class, DoubleMatrix.class)) {
            LOG.info("MOREIOTAS_RUNTIME_OWNER {} {}", type.getName(), type.getProtectionDomain().getCodeSource());
        }
        var matrix = new MatrixIota(new SimpleMatrix(new double[][]{{1, 2, 3}, {4, 5, 6}}));
        var legacy = matrix.getMatrix();
        check(legacy.rows == 2 && legacy.columns == 3 && legacy.get(1, 0) == 4 && legacy.get(0, 2) == 3,
                "JBLAS order and shape");
        matrix(new MatrixIota(legacy), new double[][]{{1, 2, 3}, {4, 5, 6}});
        check(MatrixConverter.jblasToEjml(MatrixConverter.ejmlToJblas(matrix.getSimpleMatrix()))
                .isIdentical(matrix.getSimpleMatrix(), 0), "public matrix converters");
        matrix(cast(player, Arithmetic.MUL, true, matrix,
                new MatrixIota(new SimpleMatrix(new double[][]{{2, 1}, {0, 3}, {5, 0}}))),
                new double[][]{{17, 7}, {38, 19}});
        cast(player, Arithmetic.MUL, false, matrix, matrix);
        matrix(cast(player, pattern("matrix/inverse"), true,
                new MatrixIota(new SimpleMatrix(new double[][]{{2, 0}, {0, 4}}))),
                new double[][]{{0.5, 0}, {0, 0.25}});
        matrix(cast(player, pattern("matrix/inverse"), true,
                new MatrixIota(new SimpleMatrix(new double[][]{{1, 0}, {0, 0}}))),
                new double[][]{{1, 0}, {0, 0}});
        cast(player, pattern("matrix/identity"), false,
                new DoubleIota(MoreIotasConfig.getServer().getMaxMatrixSize() + 1));

        check(cast(player, Arithmetic.ADD, true, string("hex "), string("casting")).equals(string("hex casting")),
                "registered string concatenation");
        cast(player, Arithmetic.ADD, false,
                string("x".repeat(MoreIotasConfig.getServer().getMaxStringLength())), string("y"));
        check(((IotaTypeIota) cast(player, pattern("type/iota"), true, string("type"))).getIotaType() == StringIota.TYPE,
                "dynamic iota type");
        var cow = EntityTypes.COW.create(world, EntitySpawnReason.COMMAND);
        check(cow != null, "cow created");
        cow.setPos(7.5, 81, 5.5);
        check(world.addFreshEntity(cow), "cow loaded");
        var cowIota = new EntityIota(cow);
        var cowType = cast(player, pattern("type/entity"), true, cowIota);
        check(cowType instanceof EntityTypeIota type && type.getEntityType() == EntityTypes.COW, "entity type query");
        check(cast(player, pattern("get_entity/type"), true, cowType, new Vec3Iota(cow.position())).equals(cowIota),
                "dynamic entity predicate");

        var payload = new CompoundTag();
        var inner = new CompoundTag();
        inner.putString("moreiotas:stack_id", "minecraft:stick");
        inner.putInt("moreiotas:stack_count", 1);
        inner.put("moreiotas:stack_tag", new CompoundTag());
        inner.putInt("unrelated", 17);
        payload.put("inner", inner);
        var original = new ItemStack(Items.DIAMOND, 3);
        original.set(DataComponents.CUSTOM_NAME, Component.literal("named component"));
        original.set(DataComponents.CUSTOM_DATA, CustomData.of(payload));
        var holder = new ItemStack(HexItems.FOCUS.get());
        holder.set(HexDataComponents.IOTA_HOLDER_IOTA.get(), new ListIota(List.of(
                ItemStackIota.createFiltered(original), new DoubleIota(14))));
        var filteredHolder = ItemStackIota.createFiltered(holder).getItemStack();
        var filtered = ((ListIota) HexAPI.instance().findIotaHolder(filteredHolder).readIota()).getList();
        check(((ItemStackIota) filtered.get(0)).getItemStack().isEmpty() && filtered.get(1).equals(new DoubleIota(14)),
                "nested typed stack stripped and sibling kept");

        player.setItemInHand(InteractionHand.OFF_HAND, original);
        var stackIota = (ItemStackIota) cast(player, pattern("item/off_hand"), true,
                cast(player, HexActions.GET_CASTER.value().prototype(), true));
        verifyStack(stackIota);
        check(inner.contains("moreiotas:stack_id"), "original custom data untouched");

        world.setBlockAndUpdate(CHEST, Blocks.CHEST.defaultBlockState());
        var chest = (ChestBlockEntity) world.getBlockEntity(CHEST);
        chest.setItem(0, original);
        var stackList = (ListIota) cast(player, pattern("item/inventory/stacks"), true,
                new Vec3Iota(Vec3.atCenterOf(CHEST)), new Vec3Iota(Vec3.ZERO));
        verifyStack((ItemStackIota) stackList.getList().get(0));
        var itemTypes = (ListIota) cast(player, pattern("item/inventory/items"), true,
                new Vec3Iota(Vec3.atCenterOf(CHEST)), new Vec3Iota(Vec3.ZERO));
        var itemType = (ItemTypeIota) itemTypes.getList().get(0);
        check(itemType.getItem() == Items.DIAMOND, "inventory item type");
        var remade = (ItemStackIota) cast(player, pattern("item/make"), true, stackIota, new DoubleIota(4));
        check(remade.getItemStack().getCount() == 4
                && remade.getItemStack().getHoverName().getString().equals("named component"), "item stack arithmetic");

        world.setBlockAndUpdate(SIGN, Blocks.OAK_SIGN.defaultBlockState());
        var signPos = new Vec3Iota(Vec3.atCenterOf(SIGN));
        cast(player, pattern("string/block/set"), true, signPos, string("first\nsecond"));
        check(cast(player, pattern("string/block/get"), true, signPos).equals(string("first\nsecond\n\n")), "real sign edit");
        world.setBlockAndUpdate(LECTERN, Blocks.LECTERN.defaultBlockState());
        var lectern = (LecternBlockEntity) world.getBlockEntity(LECTERN);
        var writable = new ItemStack(Items.WRITABLE_BOOK);
        writable.set(DataComponents.WRITABLE_BOOK_CONTENT,
                new WritableBookContent(List.of(Filterable.passThrough("draft"))));
        var signed = new ItemStack(Items.WRITTEN_BOOK);
        signed.set(DataComponents.WRITTEN_BOOK_CONTENT,
                new WrittenBookContent(Filterable.passThrough("title"), "author", 0,
                        List.of(Filterable.passThrough(Component.literal("signed page"))), true));
        var writableHolder = HexAPI.instance().findIotaHolder(writable);
        check(!writableHolder.writeable() && !writableHolder.writeIota(string("changed"), false), "held book capability is read-only");
        check(writableHolder.readIota().equals(new ListIota(List.of(string("draft")))), "held writable book");
        check(HexAPI.instance().findIotaHolder(signed).readIota().equals(new ListIota(List.of(string("signed page")))),
                "held signed book");
        var lecternPos = new Vec3Iota(Vec3.atCenterOf(LECTERN));
        lectern.setBook(writable);
        cast(player, pattern("string/block/set"), true, lecternPos, string("edited page"));
        check(cast(player, pattern("string/block/get"), true, lecternPos).equals(new ListIota(List.of(string("edited page")))),
                "writable lectern edit/read");
        lectern.setBook(signed);
        cast(player, pattern("string/block/set"), true, lecternPos, string("attempt"));
        check(cast(player, pattern("string/block/get"), true, lecternPos).equals(new ListIota(List.of(string("signed page")))),
                "signed lectern remains read-only");

        cast(player, pattern("string/chat/prefix/set"), true, string("!"));
        var second = FakePlayerFactory.get(world, new GameProfile(UUID.fromString("b5781597-f15c-43a2-8ca8-39f7301c4772"), "SecondCaster"));
        check(!NeoForge.EVENT_BUS.post(new ServerChatEvent(second, "public", Component.literal("public"))).isCanceled(),
                "ordinary chat not canceled");
        check(NeoForge.EVENT_BUS.post(new ServerChatEvent(player, "!private", Component.literal("!private"))).isCanceled(),
                "matching prefix canceled");
        check(cast(player, pattern("string/chat/caster"), true).equals(string("private")), "prefix stripped for caster");
        check(cast(player, pattern("string/chat/all"), true).equals(string("public")), "global history excludes intercepted chat");

        var ops = RegistryOps.create(NbtOps.INSTANCE, world.registryAccess());
        var originalPayload = new CompoundTag();
        originalPayload.putString("moreiotas:stack_id", "minecraft:diamond");
        originalPayload.putInt("moreiotas:stack_count", 3);
        var oldTag = new CompoundTag();
        var display = new CompoundTag();
        display.putString("Name", "{\"text\":\"old name\"}");
        oldTag.put("display", display);
        originalPayload.put("moreiotas:stack_tag", oldTag);
        var envelope = new CompoundTag();
        envelope.put("value", originalPayload);
        var imported = ItemStackIota.TYPE.codec().codec().parse(ops, envelope).getOrThrow().getItemStack();
        check(imported.is(Items.DIAMOND) && imported.getCount() == 3 && imported.getHoverName().getString().equals("old name"),
                "legacy stack migrated by vanilla data fixer");
        envelope.put("value", new CompoundTag());
        check(ItemStackIota.TYPE.codec().codec().parse(ops, envelope).getOrThrow().getItemStack().isEmpty(),
                "legacy empty compound");

        var invalid = new CompoundTag();
        invalid.putInt("rows", Integer.MAX_VALUE);
        invalid.putInt("cols", 2);
        invalid.put("mat", new ListTag());
        envelope.put("value", invalid);
        check(MatrixIota.TYPE.codec().codec().parse(ops, envelope).error().isPresent(), "hostile matrix dimensions rejected");
        invalid.putInt("rows", 1);
        var shortRow = new ListTag();
        shortRow.add(new ListTag());
        invalid.put("mat", shortRow);
        check(MatrixIota.TYPE.codec().codec().parse(ops, envelope).error().isPresent(), "short matrix row rejected");

        var composition = new ListIota(List.of(stackIota, matrix, string("persisted"), itemType, cowType,
                new IotaTypeIota(StringIota.TYPE)));
        var focus = new ItemStack(HexItems.FOCUS.get());
        check(HexAPI.instance().findIotaHolder(focus).writeIota(composition, false), "focus accepts mixed MoreIotas list");
        var disk = ItemStack.CODEC.encodeStart(ops, focus).getOrThrow();
        verifyFocus(player, ItemStack.CODEC.parse(ops, disk).getOrThrow());
        var wire = new RegistryFriendlyByteBuf(Unpooled.buffer(), world.registryAccess());
        try {
            ItemStack.STREAM_CODEC.encode(wire, focus);
            verifyFocus(player, ItemStack.STREAM_CODEC.decode(wire));
            check(wire.readableBytes() == 0, "wire payload fully read");
        } finally {
            wire.release();
        }
        chest.setItem(1, focus);
        Files.writeString(directory.resolve("captured"), "focus in disposable world chest");
        LOG.info("MOREIOTAS CAPTURE PASS");
    }

    private static void verifyStack(ItemStackIota iota) {
        var stack = iota.getItemStack();
        check(stack.is(Items.DIAMOND) && stack.getCount() == 3
                && stack.getHoverName().getString().equals("named component"), "stack ID, count and custom name");
        var nested = stack.get(DataComponents.CUSTOM_DATA).copyTag().getCompoundOrEmpty("inner");
        check(nested.size() == 1 && nested.getIntOr("unrelated", 0) == 17, "nested old stack stripped and unrelated NBT kept");
    }

    private static void verifyFocus(ServerPlayer player, ItemStack focus) throws Exception {
        var list = ((ListIota) HexAPI.instance().findIotaHolder(focus).readIota()).getList();
        verifyStack((ItemStackIota) list.get(0));
        matrix(list.get(1), new double[][]{{1, 2, 3}, {4, 5, 6}});
        check(cast(player, Arithmetic.ADD, true, list.get(2), string(" string")).equals(string("persisted string")),
                "loaded public string consumed by registered arithmetic");
        check(((ItemTypeIota) list.get(3)).getItem() == Items.DIAMOND
                && ((EntityTypeIota) list.get(4)).getEntityType() == EntityTypes.COW
                && ((IotaTypeIota) list.get(5)).getIotaType() == StringIota.TYPE, "loaded type contracts");
        check(((ItemStackIota) cast(player, pattern("item/make"), true, list.get(0), new DoubleIota(2)))
                .getItemStack().getHoverName().getString().equals("named component"), "loaded stack consumed");
        matrix(cast(player, Arithmetic.MUL, true, list.get(1), new DoubleIota(2)),
                new double[][]{{2, 4, 6}, {8, 10, 12}});
    }

    private static void run(ServerTickEvent.Post event) {
        var directory = FMLPaths.GAMEDIR.get();
        try {
            var world = event.getServer().overworld();
            var player = new ServerPlayer(event.getServer(), world,
                    new GameProfile(UUID.fromString("66a659ec-8272-4d86-aeec-8c5cbe970b66"), "MoreIotasFixture"),
                    net.minecraft.server.level.ClientInformation.createDefault());
            player.connection = FakePlayerFactory.getMinecraft(world).connection;
            player.connection.markClientLoaded();
            player.setPos(5, 81, 5);
            world.addNewPlayer(player);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(HexItems.STAFF_OAK.get()));
            player.getInventory().add(new ItemStack(HexItems.CHARGED_AMETHYST.get(), 64));
            if (Files.exists(directory.resolve("captured"))) {
                var chest = (ChestBlockEntity) world.getBlockEntity(CHEST);
                verifyFocus(player, chest.getItem(1));
                check(cast(player, pattern("string/chat/all"), true).equals(string("")), "chat history cleared on restart");
                LOG.info("MOREIOTAS RESTART PASS");
            } else {
                cases(player, world, directory);
            }
            Files.writeString(directory.resolve("acceptance-result.txt"),
                    "PASS " + Files.readString(directory.resolve("expected-token.txt")));
        } catch (Throwable failure) {
            LOG.error("MOREIOTAS ACCEPTANCE FAIL", failure);
        } finally {
            event.getServer().halt(false);
        }
    }

}
