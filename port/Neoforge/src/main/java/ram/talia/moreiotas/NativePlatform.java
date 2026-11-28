package ram.talia.moreiotas;

import at.petrak.hexcasting.api.casting.iota.Iota;
import at.petrak.hexcasting.common.lib.HexDataComponents;
import java.util.HashMap;
import java.util.function.UnaryOperator;
import net.minecraft.world.item.ItemStack;

public final class NativePlatform implements ram.talia.moreiotas.xplat.IXplatAbstractions {
 private static final String PREFIX="moreiotas:prefix";
 private static final java.util.Map<java.util.UUID,String> messages=new java.util.HashMap<>();
 private static String last;
 @Override public boolean isPhysicalClient(){return net.neoforged.fml.loading.FMLEnvironment.getDist()==net.neoforged.api.distmarker.Dist.CLIENT;}
 @Override public void sendPacketToPlayer(net.minecraft.server.level.ServerPlayer p,net.minecraft.network.protocol.common.custom.CustomPacketPayload packet){at.petrak.hexcasting.api.HexAPI.instance().sendPacketToPlayer(p,packet);}
 @Override public void sendPacketNear(net.minecraft.world.phys.Vec3 pos,double radius,net.minecraft.server.level.ServerLevel level,net.minecraft.network.protocol.common.custom.CustomPacketPayload packet){at.petrak.hexcasting.api.HexAPI.instance().sendPacketNear(level,pos,radius,packet);}
 @Override public net.minecraft.network.protocol.Packet<?> toVanillaClientboundPacket(net.minecraft.network.protocol.common.custom.CustomPacketPayload packet){return new net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket(packet);}
 @Override public boolean isBreakingAllowed(net.minecraft.world.level.Level level,net.minecraft.core.BlockPos pos,net.minecraft.world.level.block.state.BlockState state,net.minecraft.world.entity.player.Player p){return !net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.level.block.BreakBlockEvent(level,pos,state,p)).isCanceled();}
 @Override public String lastMessage(net.minecraft.world.entity.player.Player p){return p==null?last:messages.get(p.getUUID());}
 @Override public void setChatPrefix(net.minecraft.world.entity.player.Player p,String prefix){if(prefix==null)p.getPersistentData().remove(PREFIX);else p.getPersistentData().putString(PREFIX,prefix);}
 @Override public String getChatPrefix(net.minecraft.world.entity.player.Player p){return p.getPersistentData().getString(PREFIX).orElse(null);}
 public static void chat(net.neoforged.neoforge.event.ServerChatEvent e){if(e.isCanceled())return;var p=e.getPlayer();var text=e.getRawText();var prefix=p.getPersistentData().getString(PREFIX).orElse(null);if(prefix==null){messages.put(p.getUUID(),text);last=text;}else if(text.startsWith(prefix)){e.setCanceled(true);messages.put(p.getUUID(),text.substring(prefix.length()));}else last=text;}
 public static void reset(){messages.clear();last=null;}
 @Override
 public void filterHexStackComponents(ItemStack copy, UnaryOperator<Iota> filter) {
        var value = copy.get(HexDataComponents.IOTA_HOLDER_IOTA.get());
        if (value != null) {
            copy.set(HexDataComponents.IOTA_HOLDER_IOTA.get(), value.visit(filter));
        }
        var patterns = copy.get(HexDataComponents.HEX_HOLDER_PATTERNS.get());
        if (patterns != null) {
            copy.set(HexDataComponents.HEX_HOLDER_PATTERNS.get(),
                    patterns.stream().map(iota -> iota.visit(filter)).toList());
        }
        var pages = copy.get(HexDataComponents.SPELLBOOK_PAGES.get());
        if (pages != null) {
            var filtered = new HashMap<String, Iota>();
            pages.forEach((key, page) -> filtered.put(key, page.visit(filter)));
            copy.set(HexDataComponents.SPELLBOOK_PAGES.get(), filtered);
        }
 }
}
