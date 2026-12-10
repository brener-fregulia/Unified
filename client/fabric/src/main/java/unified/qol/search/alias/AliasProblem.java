package unified.qol.search.alias;

/** A rejected file, entry or alias, with where it was ({@code pt_br.json minecraft:flint_and_steel[0]}). */
public record AliasProblem(String location, String message) {
    @Override
    public String toString() {
        return location + ": " + message;
    }
}
