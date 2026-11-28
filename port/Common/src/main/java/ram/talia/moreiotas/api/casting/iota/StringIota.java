package ram.talia.moreiotas.api.casting.iota;
import at.petrak.hexcasting.api.casting.iota.*;
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment;
import at.petrak.hexcasting.api.casting.mishaps.MishapInvalidIota;
import ram.talia.moreiotas.api.mod.MoreIotasConfig;
import com.mojang.serialization.*;
public class StringIota extends Iota {
 private final String string;
 private StringIota(String string){super(()->TYPE);this.string=string;}
 public static StringIota make(String string)throws MishapInvalidIota {if(string.length()>MoreIotasConfig.getServer().getMaxStringLength())throw MishapInvalidIota.of(new StringIota(string),0,"string.max_size",MoreIotasConfig.getServer().getMaxStringLength(),string.length());return new StringIota(string);}
 public static StringIota makeUnchecked(String string){return new StringIota(string);}
 public String getString(){return string;}
 public boolean isTruthy(){return !string.isEmpty();}
 @Override public boolean isTruthy(CastingEnvironment env){return isTruthy();}
 @Override protected boolean toleratesOther(Iota that){return that instanceof StringIota other && string.equals(other.string);}
 @Override public int hashCode(){return string.hashCode();}
 @Override public net.minecraft.network.chat.Component display(){return net.minecraft.network.chat.Component.translatable("moreiotas.tooltip.string",string).withStyle(net.minecraft.ChatFormatting.LIGHT_PURPLE);}
 public net.minecraft.nbt.Tag serialize(){return net.minecraft.nbt.StringTag.valueOf(string);}
 public static IotaType<StringIota> TYPE=new IotaType<>() {
 private final MapCodec<StringIota> data=Codec.STRING.comapFlatMap(value->{try{return DataResult.success(make(value));}catch(MishapInvalidIota e){return DataResult.error(()->"String exceeds configured maximum length");}},StringIota::getString).fieldOf("value");
 @Override public MapCodec<StringIota> codec(){return data;}
 @Override public net.minecraft.network.codec.StreamCodec<net.minecraft.network.RegistryFriendlyByteBuf,StringIota> streamCodec(){return new net.minecraft.network.codec.StreamCodec<>(){public void encode(net.minecraft.network.RegistryFriendlyByteBuf b,StringIota value){b.writeUtf(value.string,32768);}public StringIota decode(net.minecraft.network.RegistryFriendlyByteBuf b){var value=b.readUtf(32768);try{return make(value);}catch(MishapInvalidIota e){throw new IllegalArgumentException("String exceeds configured maximum length",e);}}};}
 @Override public int color(){return 0xffff55ff;}
 };
}
