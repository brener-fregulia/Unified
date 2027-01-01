package unified.test.era;

/** Saved data as the scenarios' commands write it. */
public final class EraData {
    private EraData() {
    }

    /** A text component written as JSON: data of its own since 1.21.5. */
    public static String text(String json) {
        return json;
    }

    /** A container that opens only with the item in the hand, as its whole data. */
    public static String lock(String item) {
        return "{lock:{items:\"" + item + "\"}}";
    }

    /** The texts of a sign that runs a command when it is used, as a part of its data. */
    public static String commandSign(String text, String command) {
        return "messages:[{text:\"" + text + "\",click_event:{action:\"run_command\",command:\"" + command
                + "\"}},\"\",\"\",\"\"]";
    }

    /** A mob's helmet, as a part of its data. */
    public static String helmet(String item) {
        return "equipment:{head:" + item + "}";
    }

    /** Where a player's saved data has the item in the off hand, as a {@code data get} path. */
    public static String offhandPath() {
        return "equipment.offhand";
    }

    /** A mount's saddle, as a part of its data. */
    public static String saddle(String item) {
        return "equipment:{saddle:" + item + "}";
    }

    /** An entity attribute's name in commands and saved data. */
    public static String attribute(String name) {
        return "minecraft:" + name;
    }
}
