package net.minecraftforge.fml.common.gameevent;

public class TickEvent {
    public enum Phase { START, END }

    public static class ClientTickEvent extends TickEvent {
        public Phase phase = Phase.END;
    }

    public static class RenderTickEvent extends TickEvent {
        public Phase phase = Phase.END;
    }
}
