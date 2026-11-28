package ram.talia.moreiotas.api;

import com.google.common.base.Suppliers;
import net.minecraft.resources.Identifier;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.function.Supplier;

public interface MoreIotasAPI
{
	String MOD_ID = "moreiotas";
	Logger LOGGER = LogManager.getLogger(MOD_ID);
	
	Supplier<MoreIotasAPI> INSTANCE = Suppliers.memoize(() -> {
		// no MoreIotasAPIImpl since this api barely does anything
		return new MoreIotasAPI() {};
	});
	
	static MoreIotasAPI instance() {
		return INSTANCE.get();
	}
	
	static Identifier modLoc(String s) {
		return Identifier.fromNamespaceAndPath(MOD_ID,s);
	}
}
