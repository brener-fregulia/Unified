package net.fabricmc.api;

/** Facade for the shared scenarios (GameTests calls it). */
public interface ClientModInitializer {
    void onInitializeClient();
}
