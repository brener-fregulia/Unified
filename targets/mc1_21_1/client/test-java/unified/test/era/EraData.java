package unified.test.era;

/** Saved data as the scenarios' commands write it (1.21.1). */
public final class EraData {
    private EraData() {
    }

    /** A text component written as JSON: kept as a string. */
    public static String text(String json) {
        return "'" + json + "'";
    }

    /** A container locked with a name no held item has (1.21.1), as its whole data. */
    public static String lock(String item) {
        return "{Lock:\"" + item + "\"}";
    }

    /** A mob's helmet, as a part of its data. */
    public static String helmet(String item) {
        return "ArmorItems:[{},{},{}," + item + "]";
    }

    /** A mount's saddle, as a part of its data. */
    public static String saddle(String item) {
        return "SaddleItem:" + item;
    }
}
