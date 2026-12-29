package cpw.mods.fml.common;

public class FMLCommonHandler {
    private static final FMLCommonHandler INSTANCE = new FMLCommonHandler();
    private final Object bus = new Object();

    public static FMLCommonHandler instance() {
        return INSTANCE;
    }

    public Object bus() {
        return bus;
    }
}
