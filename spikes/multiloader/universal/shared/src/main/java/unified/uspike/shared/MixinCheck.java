package unified.uspike.shared;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Run-time Mixin verification (Java port of the MDA1b MixinVerifier): force-loads every target Mixin accepted, then
 * requires every Mixin declared by the expected configurations to be applied with at least one call site per
 * injector, and no configuration outside the expected set to have been loaded at all. The per-mod config plugin
 * records its observations in a JDK map stored in the system properties (shared across class loaders).
 */
public final class MixinCheck {
    private MixinCheck() {
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Set<String>> state(String key) {
        synchronized (System.getProperties()) {
            Object existing = System.getProperties().get(key);
            if (existing == null) {
                existing = new ConcurrentHashMap<String, Set<String>>();
                System.getProperties().put(key, existing);
            }
            return (Map<String, Set<String>>) existing;
        }
    }

    /**
     * @param expected configuration files this loader must have applied
     * @param forbiddenPackages Mixin packages of configurations this loader must never load (another loader's)
     */
    public static Map<String, String> verify(String stateKey, ClassLoader loader, Set<String> expected,
            Set<String> forbiddenPackages) {
        Map<String, Set<String>> state = state(stateKey);
        Set<String> loadErrors = new TreeSet<>();
        state.forEach((k, targets) -> {
            if (k.startsWith("targets:")) {
                for (String target : targets) {
                    try {
                        Class.forName(target.replace('/', '.'), false, loader);
                    } catch (Throwable t) {
                        loadErrors.add(target + ":" + t.getClass().getSimpleName());
                    }
                }
            }
        });
        Set<String> injections = new TreeSet<>(state.getOrDefault("injections", Set.of()));
        Set<String> notInjected = new TreeSet<>();
        for (String i : injections) {
            if (i.endsWith("=0")) notInjected.add(i.substring(0, i.indexOf('#')));
        }
        Set<String> applied = new TreeSet<>();
        for (String a : state.getOrDefault("applied", Set.of())) applied.add(a.substring(0, a.indexOf(" -> ")));
        applied.removeAll(notInjected);
        Set<String> declared = new TreeSet<>();
        for (String config : expected) declared.addAll(declared(loader, config));
        Set<String> missing = new TreeSet<>(declared);
        missing.removeAll(applied);
        Set<String> configs = new TreeSet<>(state.getOrDefault("configs", Set.of()));
        Set<String> foreign = new TreeSet<>(configs);
        foreign.retainAll(forbiddenPackages);
        boolean pass = missing.isEmpty() && foreign.isEmpty() && loadErrors.isEmpty() && !declared.isEmpty();
        Map<String, String> out = new LinkedHashMap<>();
        out.put("declared", String.valueOf(declared.size()));
        out.put("configs_loaded", String.join(",", configs));
        out.put("applied", shortNames(applied));
        out.put("missing", missing.isEmpty() ? "<none>" : shortNames(missing));
        out.put("foreign_configs_loaded", foreign.isEmpty() ? "<none>" : String.join(",", foreign));
        out.put("injections", shortNames(injections));
        out.put("target_load_errors", loadErrors.isEmpty() ? "<none>" : String.join(",", loadErrors));
        out.put("verdict", pass ? "PASS" : "FAIL");
        return out;
    }

    private static String shortNames(Set<String> names) {
        return String.join(",", names.stream().map(n -> n.substring(n.lastIndexOf('.') + 1)).toList());
    }

    private static final Pattern PACKAGE = Pattern.compile("\"package\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern ARRAY = Pattern.compile("\"(mixins|client|server)\"\\s*:\\s*\\[([^\\]]*)]");
    private static final Pattern NAME = Pattern.compile("\"([^\"]+)\"");

    private static Set<String> declared(ClassLoader loader, String config) {
        try (InputStream in = loader.getResourceAsStream(config)) {
            if (in == null) {
                throw new IllegalStateException("Mixin configuration " + config + " not found");
            }
            String json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            Matcher p = PACKAGE.matcher(json);
            if (!p.find()) {
                throw new IllegalStateException("no package in " + config);
            }
            Set<String> out = new TreeSet<>();
            Matcher a = ARRAY.matcher(json);
            while (a.find()) {
                Matcher n = NAME.matcher(a.group(2));
                while (n.find()) out.add(p.group(1) + "." + n.group(1));
            }
            return out;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
