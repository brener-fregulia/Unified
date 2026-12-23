package net.fabricmc.fabric.api.event;

import java.util.function.Consumer;

/** Facade: hands each listener to NeoForge. */
public abstract class Event<T> {
    public abstract void register(T listener);

    public static <T> Event<T> of(Consumer<T> register) {
        return new Event<>() {
            @Override
            public void register(T listener) {
                register.accept(listener);
            }
        };
    }
}
