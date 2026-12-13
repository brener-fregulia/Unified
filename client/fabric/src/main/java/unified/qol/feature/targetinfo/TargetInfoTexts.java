package unified.qol.feature.targetinfo;

/** Translation keys of the Target Info overlay. Every constant must exist in en_us and pt_br. */
public final class TargetInfoTexts {
    private static final String P = "qol_unified.target_info.";

    public static final String HONEY = P + "honey";
    public static final String POWER = P + "power";
    public static final String LEVER = P + "lever";
    public static final String BUTTON = P + "button";
    public static final String LAMP = P + "lamp";
    public static final String ON = P + "on";
    public static final String OFF = P + "off";
    public static final String PRESSED = P + "pressed";
    public static final String RELEASED = P + "released";
    public static final String DELAY = P + "delay";
    public static final String POWERED = P + "powered";
    public static final String UNPOWERED = P + "unpowered";
    public static final String LOCKED = P + "locked";
    public static final String MODE = P + "mode";
    public static final String MODE_COMPARE = P + "mode.compare";
    public static final String MODE_SUBTRACT = P + "mode.subtract";
    public static final String GROWTH = P + "growth";
    public static final String MATURE = P + "mature";
    public static final String OWNER = P + "owner";
    /** Tame, but the server did not send the owner (horse family) or none is set (§19). */
    public static final String TAMED = P + "tamed";
    /** Tame, owner UUID known, but no local source knows the name (§19). Never names anyone. */
    public static final String TAMED_OWNER_UNAVAILABLE = P + "tamed_owner_unavailable";
    public static final String HEALTH = P + "health";
    public static final String REQUIRES = P + "requires";
    public static final String COUNT = P + "count";
    /** Trial Spawner and Vault (§20). State words are nested in {@link #TRIAL_STATE}. */
    public static final String TRIAL_STATE = P + "trial.state";
    public static final String OMINOUS = P + "trial.ominous";
    public static final String SPAWNER_MOB = P + "trial.spawner.mob";
    public static final String SPAWNER_INACTIVE = P + "trial.spawner.inactive";
    public static final String SPAWNER_WAITING = P + "trial.spawner.waiting_for_players";
    public static final String SPAWNER_ACTIVE = P + "trial.spawner.active";
    public static final String SPAWNER_PREPARING_REWARD = P + "trial.spawner.waiting_for_reward_ejection";
    public static final String SPAWNER_EJECTING_REWARD = P + "trial.spawner.ejecting_reward";
    /** Never with a time: the cooldown end is server-only (§20.3). */
    public static final String SPAWNER_COOLDOWN = P + "trial.spawner.cooldown";
    public static final String SPAWNER_COOLDOWN_REMAINING = P + "trial.spawner.cooldown_remaining";
    public static final String SPAWNER_COOLDOWN_FROZEN = P + "trial.spawner.cooldown_frozen";
    public static final String VAULT_INACTIVE = P + "trial.vault.inactive";
    public static final String VAULT_ACTIVE = P + "trial.vault.active";
    public static final String VAULT_UNLOCKING = P + "trial.vault.unlocking";
    public static final String VAULT_EJECTING = P + "trial.vault.ejecting";
    public static final String VAULT_REWARD_AVAILABLE = P + "trial.vault.reward_available";
    /** Vanilla blocks (§21). */
    public static final String MOB = P + "mob";
    public static final String UNKNOWN = P + "unknown";
    public static final String NOTE = P + "note";
    public static final String NOTE_F_SHARP = P + "note.f_sharp";
    public static final String NOTE_G = P + "note.g";
    public static final String NOTE_G_SHARP = P + "note.g_sharp";
    public static final String NOTE_A = P + "note.a";
    public static final String NOTE_A_SHARP = P + "note.a_sharp";
    public static final String NOTE_B = P + "note.b";
    public static final String NOTE_C = P + "note.c";
    public static final String NOTE_C_SHARP = P + "note.c_sharp";
    public static final String NOTE_D = P + "note.d";
    public static final String NOTE_D_SHARP = P + "note.d_sharp";
    public static final String NOTE_E = P + "note.e";
    public static final String NOTE_F = P + "note.f";
    public static final String INSTRUMENT = P + "instrument";
    /** Followed by the instrument's serialized name; head instruments use Minecraft's own head names. */
    static final String INSTRUMENT_PREFIX = P + "instrument.";
    public static final String COMPOST = P + "compost";
    public static final String COMPOST_READY = P + "compost_ready";
    public static final String HOPPER_ENABLED = P + "hopper_enabled";
    public static final String HOPPER_DISABLED = P + "hopper_disabled";
    public static final String LEVEL = P + "level";
    public static final String FULL = P + "full";
    public static final String EMPTY = P + "empty";
    public static final String TNT_UNSTABLE = P + "tnt_unstable";
    /** A placed shulker box's icon shows its contents as last seen, not live (§17). */
    public static final String SHULKER_LAST_SEEN = P + "shulker_last_seen";
    /** An authoritative summary (SC8): occupied slots, all slots, items. */
    public static final String SHULKER_CONTENTS = P + "shulker_contents";
    public static final String SHULKER_EMPTY = P + "shulker_empty";

    // TP4 (§24)
    public static final String PROFESSION = P + "profession";
    public static final String PROFESSION_NONE = P + "profession.none";
    public static final String VILLAGER_LEVEL = P + "villager_level";
    public static final String SPEED = P + "speed";
    public static final String JUMP = P + "jump";
    public static final String STRENGTH = P + "strength";
    public static final String ATTRIBUTE = P + "attribute";
    public static final String BABY = P + "baby";
    public static final String CONVERTING = P + "converting";
    public static final String LECTERN_BOOK = P + "lectern_book";
    public static final String LECTERN_EMPTY = P + "lectern_empty";
    public static final String JUKEBOX_RECORD = P + "jukebox_record";
    public static final String JUKEBOX_EMPTY = P + "jukebox_empty";

    private TargetInfoTexts() {
    }
}
