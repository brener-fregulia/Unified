package unified.settings.ui;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * The shared workspace's sidebar (docs/architecture/unified-settings-integration.md §20.3; generalized from QoL's
 * settings-ux-v1.md §4.1, §9): installed modules, their categories and features, the selected feature and the search.
 * With one module its row is omitted and its categories are shown directly, exactly as the QoL workspace did. Pure: it
 * works on translated strings handed in by the screen, never touches a module's configuration, and keeps its state for
 * the whole settings session. Client thread only.
 *
 * <p>A permanent Home row comes first (§22). Home is selected unless the preselected module and feature name a feature
 * that exists in that module; a missing module or feature falls back to Home, never to another feature.
 */
public final class WorkspaceNavigation {
    private static final Pattern MARKS = Pattern.compile("\\p{M}+");

    /**
     * One installed module. {@code features} is empty when it has nothing to configure; {@code failed} when it could
     * not load.
     */
    public record Module(String id, String nameKey, List<Feature> features, boolean failed) {
        public Module {
            features = List.copyOf(features);
        }

        public Module(String id, String nameKey, List<Feature> features) {
            this(id, nameKey, features, false);
        }
    }

    /** One feature as the sidebar sees it, with translated texts for search. */
    public record Feature(String categoryId, String categoryNameKey, String id, String nameKey, String name,
            String description, List<Setting> settings, boolean experimental) {
        public Feature {
            settings = List.copyOf(settings);
        }

        public Feature(String categoryId, String categoryNameKey, String id, String nameKey, String name,
                String description, List<Setting> settings) {
            this(categoryId, categoryNameKey, id, nameKey, name, description, settings, false);
        }

        public Feature(String categoryId, String categoryNameKey, String id, String nameKey, String name,
                String description) {
            this(categoryId, categoryNameKey, id, nameKey, name, description, List.of(), false);
        }
    }

    /** One setting as search sees it: its key, its translated name and the translated labels of its values. */
    public record Setting(String key, String nameKey, String label, List<String> optionLabels) {
        public Setting {
            optionLabels = List.copyOf(optionLabels);
        }

        public Setting(String key, String nameKey, String label) {
            this(key, nameKey, label, List.of());
        }
    }

    public enum Kind { HOME, MODULE, CATEGORY, FEATURE, SETTING, NOTE }

    /** Why a NOTE row is shown under a module. */
    public enum Note { NO_FEATURES, FAILED }

    /**
     * One visible sidebar row.
     *
     * @param categoryId the category of a CATEGORY, FEATURE or SETTING row, else null
     * @param featureId the feature of a FEATURE or SETTING row, else null
     * @param settingKey the setting of a SETTING row (a search result), else null
     * @param count the number of (matching) features of a MODULE or CATEGORY row
     * @param flagged a FEATURE row with invalid input
     * @param depth indentation level: 1 under a module row, 0 without module rows
     * @param note the reason of a NOTE row, else null
     */
    public record Row(Kind kind, String moduleId, @Nullable String categoryId, @Nullable String featureId,
            @Nullable String settingKey, int count, boolean expanded, boolean selected, boolean flagged, int depth,
            @Nullable Note note) {
        public Row(Kind kind, String moduleId, @Nullable String categoryId, @Nullable String featureId,
                @Nullable String settingKey, int count, boolean expanded, boolean selected, boolean flagged,
                int depth) {
            this(kind, moduleId, categoryId, featureId, settingKey, count, expanded, selected, flagged, depth, null);
        }
    }

    private final List<Module> modules;
    private final Set<String> expandedModules = new HashSet<>();
    private final Set<String> expanded = new HashSet<>();
    private @Nullable Set<String> beforeSearch;
    private @Nullable Set<String> beforeSearchModules;
    private @Nullable String selectedModule;
    private @Nullable String selected;
    private boolean home = true;
    private String query = "";

    public WorkspaceNavigation(List<Module> modules, @Nullable String preselectModule,
            @Nullable String preselectFeature) {
        this.modules = List.copyOf(modules);
        for (Module module : this.modules) {
            expandedModules.add(module.id());
        }
        Feature first = find(preselectModule, preselectFeature);
        if (first != null) {
            selectedModule = preselectModule;
            selected = first.id();
            home = false;
            expanded.add(key(preselectModule, first.categoryId()));
        }
    }

    /** Whether Home is selected (then {@link #selected()} and {@link #selectedModule()} are null). */
    public boolean isHome() {
        return home;
    }

    /** Selects Home. The search text and the expansion state are kept. */
    public void selectHome() {
        home = true;
        selected = null;
        selectedModule = null;
    }

    /**
     * Opens {@code moduleId} from Home: its group expands and its first feature is selected (with its category).
     * Ignored for a module without features.
     */
    public void openModule(String moduleId) {
        Module module = module(moduleId);
        if (module != null && !module.features().isEmpty()) {
            select(moduleId, module.features().getFirst().id());
        }
    }

    /** Whether module rows are shown: only when more than one module is installed. */
    public boolean showsModules() {
        return modules.size() > 1;
    }

    public List<Module> modules() {
        return modules;
    }

    /** Whether any module has a feature. */
    public boolean hasFeatures() {
        for (Module module : modules) {
            if (!module.features().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /** Category ids of {@code moduleId} that have features, in order of their first feature. */
    public List<String> categories(String moduleId) {
        Module module = module(moduleId);
        if (module == null) {
            return List.of();
        }
        Set<String> ids = new LinkedHashSet<>();
        for (Feature feature : module.features()) {
            ids.add(feature.categoryId());
        }
        return List.copyOf(ids);
    }

    /** The selected feature's id, or null. */
    public @Nullable String selected() {
        return selected;
    }

    /** The selected feature's module id, or null. */
    public @Nullable String selectedModule() {
        return selectedModule;
    }

    public @Nullable Feature selectedFeature() {
        return find(selectedModule, selected);
    }

    public String query() {
        return query;
    }

    public boolean searching() {
        return !normalize(query).isEmpty();
    }

    public boolean isExpanded(String moduleId, String categoryId) {
        return expanded.contains(key(moduleId, categoryId));
    }

    /** For single-module callers: whether the category is expanded in any module. */
    public boolean isExpanded(String categoryId) {
        for (Module module : modules) {
            if (expanded.contains(key(module.id(), categoryId))) {
                return true;
            }
        }
        return false;
    }

    public boolean isModuleExpanded(String moduleId) {
        return expandedModules.contains(moduleId);
    }

    /**
     * A click on a module row: a collapsed one expands and, unless the selection is already in it, selects its first
     * feature; an expanded one collapses and keeps the selection. Ignored while searching.
     */
    public void clickModule(String moduleId) {
        if (searching()) {
            return;
        }
        if (expandedModules.remove(moduleId)) {
            return;
        }
        expandedModules.add(moduleId);
        if (home || !moduleId.equals(selectedModule)) {
            Module module = module(moduleId);
            if (module != null && !module.features().isEmpty()) {
                select(moduleId, module.features().getFirst().id());
            }
        }
    }

    public void setModuleExpanded(String moduleId, boolean open) {
        if (open) {
            expandedModules.add(moduleId);
        } else {
            expandedModules.remove(moduleId);
        }
    }

    /**
     * A click on a category: a collapsed one expands and selects its first feature unless the selection is already in
     * it; an expanded one collapses and keeps the selection. Ignored while searching (all results are shown).
     */
    public void clickCategory(String moduleId, String categoryId) {
        if (searching()) {
            return;
        }
        String k = key(moduleId, categoryId);
        if (expanded.remove(k)) {
            return;
        }
        expanded.add(k);
        Feature current = selectedFeature();
        if (current == null || !moduleId.equals(selectedModule) || !current.categoryId().equals(categoryId)) {
            Module module = module(moduleId);
            if (module == null) {
                return;
            }
            for (Feature feature : module.features()) {
                if (feature.categoryId().equals(categoryId)) {
                    selectedModule = moduleId;
                    selected = feature.id();
                    home = false;
                    return;
                }
            }
        }
    }

    /** Collapses or expands without changing the selection (keyboard Left/Right). */
    public void setExpanded(String moduleId, String categoryId, boolean open) {
        String k = key(moduleId, categoryId);
        if (open) {
            expanded.add(k);
        } else {
            expanded.remove(k);
        }
    }

    /** Selects a feature; its module and category expand so the selection stays visible after the search is cleared. */
    public void select(String moduleId, String featureId) {
        Feature feature = find(moduleId, featureId);
        if (feature == null) {
            return;
        }
        selectedModule = moduleId;
        selected = feature.id();
        home = false;
        String k = key(moduleId, feature.categoryId());
        Set<String> saved = beforeSearch;
        if (saved != null) {
            Set<String> nextExpanded = new HashSet<>(saved);
            nextExpanded.add(k);
            beforeSearch = nextExpanded;
            Set<String> nextModules = beforeSearchModules == null ? new HashSet<>() : new HashSet<>(beforeSearchModules);
            nextModules.add(moduleId);
            beforeSearchModules = nextModules;
        } else {
            expanded.add(k);
            expandedModules.add(moduleId);
        }
    }

    /**
     * Changes the search text. Starting a search remembers the expansion state and clearing it restores that state.
     * While searching, a selection outside the results moves to the first matching feature, so the panel never shows
     * a feature the results do not list.
     */
    public void setQuery(@Nullable String text) {
        String next = text == null ? "" : text;
        boolean wasSearching = searching();
        query = next;
        if (searching() && !wasSearching) {
            beforeSearch = Set.copyOf(expanded);
            beforeSearchModules = Set.copyOf(expandedModules);
        } else if (!searching() && wasSearching) {
            expanded.clear();
            if (beforeSearch != null) {
                expanded.addAll(beforeSearch);
            }
            expandedModules.clear();
            if (beforeSearchModules != null) {
                expandedModules.addAll(beforeSearchModules);
            }
            beforeSearch = null;
            beforeSearchModules = null;
        }
        if (searching()) {
            String firstModule = null;
            Feature firstMatch = null;
            boolean selectionMatches = false;
            for (Module module : modules) {
                for (Feature feature : module.features()) {
                    if (featureMatches(feature)) {
                        if (firstMatch == null) {
                            firstModule = module.id();
                            firstMatch = feature;
                        }
                        if (module.id().equals(selectedModule) && feature.id().equals(selected)) {
                            selectionMatches = true;
                        }
                    }
                }
            }
            if (firstMatch != null && !selectionMatches) {
                select(firstModule, firstMatch.id());
            }
        }
    }

    /**
     * The visible rows, Home first (also while searching, so Home stays one click away); {@code flagged} (module id,
     * feature id) marks features with invalid input (settings-ux-v1.md T-5).
     */
    public List<Row> rows(BiPredicate<String, String> flagged) {
        List<Row> rows = new ArrayList<>();
        rows.add(new Row(Kind.HOME, "", null, null, null, 0, false, home, false, 0));
        boolean searching = searching();
        boolean showModules = showsModules();
        int depth = showModules ? 1 : 0;
        for (Module module : modules) {
            List<Feature> visible = searching ? matching(module.features()) : module.features();
            if (searching && visible.isEmpty()) {
                continue;
            }
            if (showModules) {
                boolean open = searching || expandedModules.contains(module.id());
                rows.add(new Row(Kind.MODULE, module.id(), null, null, null, visible.size(), open, false, false, 0));
                if (!open) {
                    continue;
                }
                if (module.features().isEmpty()) {
                    rows.add(new Row(Kind.NOTE, module.id(), null, null, null, 0, false, false, false, 1,
                            module.failed() ? Note.FAILED : Note.NO_FEATURES));
                    continue;
                }
            }
            for (String category : categories(module.id())) {
                List<Feature> inCategory = new ArrayList<>();
                for (Feature feature : visible) {
                    if (feature.categoryId().equals(category)) {
                        inCategory.add(feature);
                    }
                }
                if (inCategory.isEmpty()) {
                    continue;
                }
                boolean open = searching || expanded.contains(key(module.id(), category));
                rows.add(new Row(Kind.CATEGORY, module.id(), category, null, null, inCategory.size(), open, false,
                        false, depth));
                if (!open) {
                    continue;
                }
                for (Feature f : inCategory) {
                    rows.add(new Row(Kind.FEATURE, module.id(), category, f.id(), null, 0, false,
                            module.id().equals(selectedModule) && f.id().equals(selected),
                            flagged.test(module.id(), f.id()), depth));
                    if (searching) {
                        for (Setting s : f.settings()) {
                            if (settingMatches(s)) {
                                rows.add(new Row(Kind.SETTING, module.id(), category, f.id(), s.key(), 0, false,
                                        false, false, depth));
                            }
                        }
                    }
                }
            }
        }
        return rows;
    }

    /** Whether the search finds anything (false only while searching without results). */
    public boolean hasResults() {
        if (!searching()) {
            return true;
        }
        for (Module module : modules) {
            for (Feature feature : module.features()) {
                if (featureMatches(feature)) {
                    return true;
                }
            }
        }
        return false;
    }

    private List<Feature> matching(List<Feature> features) {
        List<Feature> matches = new ArrayList<>();
        for (Feature feature : features) {
            if (featureMatches(feature)) {
                matches.add(feature);
            }
        }
        return matches;
    }

    private boolean featureMatches(Feature f) {
        String q = normalize(query);
        if (contains(f.name(), q) || contains(f.description(), q) || contains(f.id(), q)) {
            return true;
        }
        for (Setting s : f.settings()) {
            if (settingMatches(s)) {
                return true;
            }
        }
        return false;
    }

    private boolean settingMatches(Setting s) {
        String q = normalize(query);
        if (contains(s.label(), q) || contains(s.key(), q)) {
            return true;
        }
        for (String option : s.optionLabels()) {
            if (contains(option, q)) {
                return true;
            }
        }
        return false;
    }

    private @Nullable Module module(@Nullable String id) {
        for (Module module : modules) {
            if (module.id().equals(id)) {
                return module;
            }
        }
        return null;
    }

    private @Nullable Feature find(@Nullable String moduleId, @Nullable String featureId) {
        if (moduleId == null || featureId == null) {
            return null;
        }
        Module module = module(moduleId);
        if (module == null) {
            return null;
        }
        for (Feature feature : module.features()) {
            if (feature.id().equals(featureId)) {
                return feature;
            }
        }
        return null;
    }

    private static String key(String moduleId, String categoryId) {
        return moduleId + "/" + categoryId;
    }

    /** Case- and accent-insensitive form used for matching ("Saturação" matches "saturacao"). */
    public static String normalize(@Nullable String text) {
        if (text == null) {
            return "";
        }
        String decomposed = Normalizer.normalize(trim(text), Normalizer.Form.NFD);
        return MARKS.matcher(decomposed).replaceAll("").toLowerCase(Locale.ROOT);
    }

    /**
     * Removes leading and trailing whitespace as the former Kotlin {@code trim()} did: Unicode whitespace and space
     * separators (so a no-break space is trimmed), not {@link String#trim()}'s "every char up to U+0020".
     */
    static String trim(String text) {
        int start = 0;
        int end = text.length();
        while (start < end && isSpace(text.charAt(start))) {
            start++;
        }
        while (end > start && isSpace(text.charAt(end - 1))) {
            end--;
        }
        return text.substring(start, end);
    }

    private static boolean isSpace(char c) {
        return Character.isWhitespace(c) || Character.isSpaceChar(c);
    }

    private static boolean contains(@Nullable String text, String normalizedQuery) {
        return text != null && normalize(text).contains(normalizedQuery);
    }
}
