package net.minecraftforge.fml.javafmlmod;

public class FMLJavaModLoadingContext {
    private static final FMLJavaModLoadingContext INSTANCE = new FMLJavaModLoadingContext();

    public static FMLJavaModLoadingContext get() {
        return INSTANCE;
    }

    public Bus getModEventBus() {
        return new Bus();
    }

    public static class Bus {
        public void addListener(Object listener) {
        }
    }
}
