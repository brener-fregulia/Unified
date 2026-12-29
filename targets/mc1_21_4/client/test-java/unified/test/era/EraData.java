package unified.test.era;

/** Saved data as the scenarios' commands write it (before 1.21.5). */
public final class EraData {
    private EraData() {
    }

    /** A text component written as JSON: kept as a string. */
    public static String text(String json) {
        return "'" + json + "'";
    }

    /** A container that opens only with the item in the hand, as its whole data. */
    public static String lock(String item) {
        return "{lock:{items:\"" + item + "\"}}";
    }

    /** A mob's helmet, as a part of its data. */
    public static String helmet(String item) {
        return "ArmorItems:[{},{},{}," + item + "]";
    }

    /** A mount's saddle, as a part of its data. */
    public static String saddle(String item) {
        return "SaddleItem:" + item;
    }

    /** An entity attribute's name in commands and saved data. */
    public static String attribute(String name) {
        return "minecraft:" + name;
    }
}
