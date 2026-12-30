package ram.talia.moreiotas.api.casting.iota;

import at.petrak.hexcasting.api.casting.iota.IotaType;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.MapCodec;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;

public abstract class NativePayloadIotaType<T extends NativePayloadIota> extends IotaType<T> {
    public abstract T deserialize(Tag tag, ServerLevel level);

    public abstract Component display(Tag tag);

    private T readPayload(Tag tag) {
        var iota = deserialize(tag, null);
        if (iota == null) {
            throw new IllegalArgumentException("Unknown MoreIotas payload: " + tag);
        }
        return iota;
    }

    private final MapCodec<T> data = Codec.PASSTHROUGH.comapFlatMap(dynamic -> {
        try {
            return DataResult.success(readPayload(dynamic.convert(NbtOps.INSTANCE).getValue()));
        } catch (IllegalArgumentException e) {
            return DataResult.error(() -> "Invalid MoreIotas payload: " + e.getMessage());
        }
    }, value -> new Dynamic<>(NbtOps.INSTANCE, value.serialize())).fieldOf("value");

    @Override
    public MapCodec<T> codec() {
        return data;
    }

    @Override
    public StreamCodec<RegistryFriendlyByteBuf, T> streamCodec() {
        return ByteBufCodecs.TAG.map(this::readPayload, NativePayloadIota::serialize).cast();
    }
}
