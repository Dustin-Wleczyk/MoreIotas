package ram.talia.moreiotas.api.casting.iota;

import at.petrak.hexcasting.api.casting.iota.Iota;
import at.petrak.hexcasting.api.casting.iota.IotaType;
import at.petrak.hexcasting.api.utils.HexUtils;
import at.petrak.hexcasting.api.casting.CastingRegistries;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import static ram.talia.moreiotas.common.lib.hex.MoreIotasIotaTypes.IOTA_TYPE;

public class IotaTypeIota extends NativePayloadIota {
    public IotaTypeIota(@NotNull IotaType<?> iotaType) {
        super(IOTA_TYPE, iotaType);
    }

    public IotaType<?> getIotaType() {
        return (IotaType<?>) this.payload;
    }

    @Override
    protected boolean toleratesOther(Iota that) {
        return typesMatch(this, that) &&
                that instanceof IotaTypeIota dent &&
                this.getIotaType().equals(dent.getIotaType());
    }

    @Override
    public boolean isTruthy() {
        return true;
    }

    @Override
    public @NotNull Tag serialize() {
        Identifier location = CastingRegistries.active().iotas().get().getKey(this.getIotaType());
        if (location == null)
            return StringTag.valueOf("");
        return StringTag.valueOf(location.toString());
    }

    public static NativePayloadIotaType<IotaTypeIota> TYPE = new NativePayloadIotaType<>() {
        @Nullable
        @Override
        public IotaTypeIota deserialize(Tag tag, ServerLevel world) throws IllegalArgumentException {
            var stag = HexUtils.downcast(tag, StringTag.TYPE);

            var typeLocation = Identifier.tryParse(stag.value());
            var type = java.util.Optional.ofNullable(typeLocation==null?null:CastingRegistries.active().iotas().get().getValue(typeLocation));

            return type.map(IotaTypeIota::new).orElse(null);
        }

        @Override
        public Component display(Tag tag) {
            if (!(tag instanceof StringTag stag)) {
                return Component.translatable("hexcasting.spelldata.unknown");
            }
            var typeLocation = Identifier.tryParse(stag.value());
            var type = java.util.Optional.ofNullable(typeLocation==null?null:CastingRegistries.active().iotas().get().getValue(typeLocation));

            return type.map(t -> {
                var location = CastingRegistries.active().iotas().get().getKey(t);
                assert location != null;
                return Component.translatable("hexcasting.iota.%s".formatted(location.toString()))
                        .withStyle(ChatFormatting.DARK_PURPLE);
            }).orElse(Component.translatable("hexcasting.spelldata.unknown"));
        }

        @Override
        public int color() {
            return 0xff_553355;
        }
    };
}
