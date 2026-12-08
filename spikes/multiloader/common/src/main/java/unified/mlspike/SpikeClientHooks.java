package unified.mlspike;

/** Client lifecycle registration, implemented by each loader's client adapter. Called once, during mod init. */
public interface SpikeClientHooks {
    void onClientTick(Runnable action);

    void onClientStopping(Runnable action);
}
