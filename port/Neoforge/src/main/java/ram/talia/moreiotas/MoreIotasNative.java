package ram.talia.moreiotas;
@net.neoforged.fml.common.Mod("moreiotas")
public final class MoreIotasNative {
 public MoreIotasNative(net.neoforged.bus.api.IEventBus bus,net.neoforged.fml.ModContainer container){
 var b=new net.neoforged.neoforge.common.ModConfigSpec.Builder();b.push("Spells");var matrix=b.defineInRange("maxMatrixSize",144,3,512);var string=b.defineInRange("maxStringLength",1728,1,32768);var blockCost=b.defineInRange("setBlockStringCost",0.01,0.0001,10000.0);var nameCost=b.defineInRange("nameCost",0.01,0.0001,10000.0);b.pop();container.registerConfig(net.neoforged.fml.config.ModConfig.Type.SYNCED,b.build());
 ram.talia.moreiotas.api.mod.MoreIotasConfig.setServer(new ram.talia.moreiotas.api.mod.MoreIotasConfig.ServerConfigAccess(){public int getMaxMatrixSize(){return matrix.get();}public int getMaxStringLength(){return string.get();}public long getSetBlockStringCost(){return (long)(blockCost.get()*at.petrak.hexcasting.api.misc.MediaConstants.DUST_UNIT);}public long getNameCost(){return (long)(nameCost.get()*at.petrak.hexcasting.api.misc.MediaConstants.DUST_UNIT);}});
 bus.addListener(MoreIotasNative::registerBookCapabilities);
 var types=net.neoforged.neoforge.registries.DeferredRegister.create(at.petrak.hexcasting.api.HexRegistries.IOTA_TYPE,"moreiotas");ram.talia.moreiotas.common.lib.hex.MoreIotasIotaTypes.registerTypes((type,id)->types.register(id.getPath(),()->type));types.register(bus);
 var actions=net.neoforged.neoforge.registries.DeferredRegister.create(at.petrak.hexcasting.api.HexRegistries.ACTION,"moreiotas");ram.talia.moreiotas.common.lib.hex.MoreIotasActions.register((entry,id)->actions.register(id.getPath(),()->entry));actions.register(bus);
 var arithmetic=net.neoforged.neoforge.registries.DeferredRegister.create(at.petrak.hexcasting.api.HexRegistries.ARITHMETIC,"moreiotas");ram.talia.moreiotas.common.lib.hex.MoreIotasArithmetics.register((entry,id)->arithmetic.register(id.getPath(),()->entry));arithmetic.register(bus);
 net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(NativePlatform::chat);
 net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStartingEvent e)->NativePlatform.reset());
 net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent e)->NativePlatform.reset());
 }

 private static void registerBookCapabilities(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event) {
  event.registerItem(at.petrak.hexcasting.forge.cap.HexCapabilities.Item.IOTA,
    (stack, context) -> new at.petrak.hexcasting.forge.cap.adimpl.CapStaticIotaHolder(BookIotas::read, stack),
    net.minecraft.world.item.Items.WRITABLE_BOOK, net.minecraft.world.item.Items.WRITTEN_BOOK);
 }
}
