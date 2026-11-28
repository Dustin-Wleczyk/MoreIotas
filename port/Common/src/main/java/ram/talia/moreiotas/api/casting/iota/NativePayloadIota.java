package ram.talia.moreiotas.api.casting.iota;
import at.petrak.hexcasting.api.casting.iota.*;
/** Own native adapter for this addon's pre-component payloads; no base implementation copied. */
public abstract class NativePayloadIota extends Iota {
 protected final Object payload;
 protected NativePayloadIota(IotaType<?> type,Object payload){super(()->type);this.payload=payload;}
 public abstract boolean isTruthy();
 public abstract net.minecraft.nbt.Tag serialize();
 @Override public final boolean isTruthy(at.petrak.hexcasting.api.casting.eval.CastingEnvironment env){return isTruthy();}
 @Override public int hashCode(){return 0;}
 @Override public net.minecraft.network.chat.Component display(){return ((NativePayloadIotaType<?>)getType()).display(serialize());}
}
