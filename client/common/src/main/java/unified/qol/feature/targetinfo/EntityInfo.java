package unified.qol.feature.targetinfo;

import static unified.qol.feature.targetinfo.TargetInfoTexts.*;

import java.util.ArrayList;
import java.util.List;
import unified.qol.core.era.EraRiding;

/**
 * TP4 entity lines from values the client already has (target-info-v1.md §24): synced entity data and synced
 * attributes. Pure: the Minecraft side reads the entity and passes plain values (or already translated names).
 */
public final class EntityInfo {
    /** Default block friction ({@code Block.getFriction}) times the horizontal drag ({@code BASE_HORIZONTAL_AIR_DRAG}). */
    static final float GROUND_DRAG = 0.6f * 0.91f;
    /** {@code LivingEntity.aiStep} scales the rider's forward input by this every tick ({@code INPUT_FRICTION}). */
    static final float INPUT_FRICTION = 0.98f;
    /** {@code LivingEntity.travelInAir}: vertical drag of a non-flying mob. */
    static final float VERTICAL_DRAG = 0.98f;
    static final int TICKS_PER_SECOND = 20;
    /** Villager trade levels: Novice (1) to Master (5), vanilla's {@code merchant.level.N} names. */
    public static final int MAX_VILLAGER_LEVEL = 5;
    public static final int MAX_LLAMA_STRENGTH = 5;

    private EntityInfo() {
    }

    /**
     * Top speed in blocks per second of a ridden horse on ordinary ground, holding forward: each tick adds
     * {@code speed × 0.98} and the ground keeps {@code 0.546} of the velocity, so it settles at
     * {@code speed × 0.98 / (1 − 0.546)} blocks per tick. Slippery blocks, effects on the rider and water differ.
     * Until 1.21.4 a ridden horse keeps less ({@link EraRiding}).
     */
    public static double horseSpeed(double movementSpeed) {
        return horseSpeed(movementSpeed, EraRiding.KEPT);
    }

    static double horseSpeed(double movementSpeed, double kept) {
        return movementSpeed * INPUT_FRICTION / (1.0 - GROUND_DRAG * kept) * TICKS_PER_SECOND;
    }

    /**
     * Highest point in blocks of a fully charged ridden jump from flat ground: the jump sets the vertical velocity
     * to the jump strength, then each tick moves, subtracts gravity and keeps 98 %. Jump Boost is not included (mob
     * effects are not synced to other clients).
     */
    public static double jumpHeight(double jumpStrength, double gravity) {
        return jumpHeight(jumpStrength, gravity, EraRiding.KEPT);
    }

    static double jumpHeight(double jumpStrength, double gravity, double kept) {
        double y = 0.0;
        double peak = 0.0;
        double velocity = jumpStrength;
        for (int tick = 0; tick < 400 && velocity > 0.0; tick++) {
            y += velocity;
            peak = Math.max(peak, y);
            velocity = (velocity - gravity) * VERTICAL_DRAG * kept;
        }
        return peak;
    }

    /**
     * @param profession the translated profession name
     * @param level trade level, 1–5; shown only when {@code tradesLevel} (not for no profession or nitwits)
     * @param levelName the translated level name (vanilla {@code merchant.level.N})
     */
    public static List<DetailLine> villager(Object profession, boolean tradesLevel, int level, Object levelName) {
        List<DetailLine> lines = new ArrayList<>();
        lines.add(DetailLine.of(PROFESSION, profession));
        if (tradesLevel && level >= 1 && level <= MAX_VILLAGER_LEVEL) {
            lines.add(DetailLine.of(VILLAGER_LEVEL, levelName, level, MAX_VILLAGER_LEVEL));
        }
        return lines;
    }

    /** Horse speed and jump rows, rounded to one decimal. */
    public static List<DetailLine> horse(double movementSpeed, double jumpStrength, double gravity) {
        return List.of(DetailLine.of(SPEED, EntityDetails.number((float) horseSpeed(movementSpeed))),
                DetailLine.of(JUMP, EntityDetails.number((float) jumpHeight(jumpStrength, gravity))));
    }

    /** Llama and trader llama strength, 1–5; an unsynced 0 shows nothing. */
    public static List<DetailLine> llama(int strength) {
        return strength >= 1 && strength <= MAX_LLAMA_STRENGTH
                ? List.of(DetailLine.of(STRENGTH, strength, MAX_LLAMA_STRENGTH)) : List.of();
    }

    /** Armor and toughness under vanilla's attribute names, only when above zero. */
    public static List<DetailLine> armor(double armor, Object armorName, double toughness, Object toughnessName) {
        List<DetailLine> lines = new ArrayList<>();
        if (armor > 0.0) {
            lines.add(DetailLine.of(ATTRIBUTE, armorName, EntityDetails.number((float) armor)));
        }
        if (toughness > 0.0) {
            lines.add(DetailLine.of(ATTRIBUTE, toughnessName, EntityDetails.number((float) toughness)));
        }
        return lines;
    }

    /** "Baby" for a young mob; adults get no row (it would be on almost every mob). */
    public static List<DetailLine> baby(boolean baby) {
        return baby ? List.of(DetailLine.of(BABY)) : List.of();
    }

    /** Zombie villager being cured; the remaining time is server-only and never shown. */
    public static List<DetailLine> converting(boolean converting) {
        return converting ? List.of(DetailLine.of(CONVERTING)) : List.of();
    }
}
