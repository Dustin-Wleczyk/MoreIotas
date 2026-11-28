package ram.talia.moreiotas.xplat;

import at.petrak.hexcasting.api.HexAPI;
import at.petrak.hexcasting.api.casting.iota.Iota;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ServiceLoader;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

public interface IXplatAbstractions {
    boolean isPhysicalClient();

    void sendPacketToPlayer(ServerPlayer target, CustomPacketPayload packet);

    void sendPacketNear(Vec3 pos, double radius, ServerLevel dimension, CustomPacketPayload packet);

    // https://github.com/VazkiiMods/Botania/blob/13b7bcd9cbb6b1a418b0afe455662d29b46f1a7f/Xplat/src/main/java/vazkii/botania/xplat/IXplatAbstractions.java#L157
    Packet<?> toVanillaClientboundPacket(CustomPacketPayload message);

    boolean isBreakingAllowed(Level level, BlockPos pos, BlockState state, Player player);

    @Nullable String lastMessage(@Nullable Player player);

    void setChatPrefix(Player player, @Nullable String prefix);

    @Nullable String getChatPrefix(Player player);

    /** Rewrite the registered Hex payload components while filtering an item snapshot. */
    default void filterHexStackComponents(ItemStack copy, UnaryOperator<Iota> filter) {
        throw new UnsupportedOperationException("The MoreIotas platform must bind Hex item components");
    }

    IXplatAbstractions INSTANCE = find();

    private static IXplatAbstractions find() {
        var providers = ServiceLoader.load(IXplatAbstractions.class, IXplatAbstractions.class.getClassLoader()).stream().toList();
        if (providers.size() != 1) {
            var names = providers.stream().map(p -> p.type().getName()).collect(Collectors.joining(",", "[", "]"));
            throw new IllegalStateException(
                "There should be exactly one IXplatAbstractions implementation on the classpath. Found: " + names);
        } else {
            var provider = providers.get(0);
            HexAPI.LOGGER.debug("Instantiating xplat impl: " + provider.type().getName());
            return provider.get();
        }
    }
}
