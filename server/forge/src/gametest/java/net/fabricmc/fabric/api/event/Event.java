package net.fabricmc.fabric.api.event;

import java.util.function.Consumer;

/** Facade: the compiled scenarios register through this type. */
public class Event<T> {
    private final Consumer<T> register;

    public Event(Consumer<T> register) {
        this.register = register;
    }

    public void register(T listener) {
        register.accept(listener);
    }
}
