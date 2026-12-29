package net.minecraftforge.fml.common;

public class FMLCommonHandler {
    private static final FMLCommonHandler INSTANCE = new FMLCommonHandler();

    public static FMLCommonHandler instance() {
        return INSTANCE;
    }

    public Object bus() {
        return new Object();
    }
}
