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

    /** The texts of a sign that runs a command when it is used, as a part of its data. */
    public static String commandSign(String text, String command) {
        return "messages:['{\"text\":\"" + text + "\",\"clickEvent\":{\"action\":\"run_command\",\"value\":\"" + command
                + "\"}}','\"\"','\"\"','\"\"']";
    }

    /** A mob's helmet, as a part of its data. */
    public static String helmet(String item) {
        return "ArmorItems:[{},{},{}," + item + "]";
    }

    /** Where a player's saved data has the item in the off hand, as a {@code data get} path. */
    public static String offhandPath() {
        return "Inventory[{Slot:-106b}]";
    }

    /** A mount's saddle, as a part of its data. */
    public static String saddle(String item) {
        return "SaddleItem:" + item;
    }

    /** An entity attribute's name in commands and saved data (1.21.1: every one Unified asks for is a generic one). */
    public static String attribute(String name) {
        return "minecraft:generic." + name;
    }
}
