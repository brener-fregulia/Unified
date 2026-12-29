package unified.test.era;

/** Saved data as the scenarios' commands write it. */
public final class EraData {
    private EraData() {
    }

    /** A text component written as JSON: data of its own since 1.21.5. */
    public static String text(String json) {
        return json;
    }

    /** A mob's helmet, as a part of its data. */
    public static String helmet(String item) {
        return "equipment:{head:" + item + "}";
    }

    /** A mount's saddle, as a part of its data. */
    public static String saddle(String item) {
        return "equipment:{saddle:" + item + "}";
    }
}
