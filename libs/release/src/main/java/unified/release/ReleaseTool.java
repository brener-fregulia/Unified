package unified.release;

import java.io.Console;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import unified.core.version.MinecraftReleases;
import unified.core.version.UnifiedVersion;

/**
 * The maintainer's command-line tool (docs/development/release-metadata.md). It works on local files only: no network,
 * no upload, no tag. Output files are created, never replaced.
 */
public final class ReleaseTool {
    static final String USAGE = """
            unified-release describe --product P --version V --commit HASH --java N --protocol MIN-MAX --out FILE
                                     --jar FILE=PLATFORM:MC[,MC][;PLATFORM:MC[,MC]] [--jar ...]
            unified-release manifest --product P --channel C --issued TIME --expires TIME --out FILE
                                     (--previous FILE | --first yes) [--release DESCRIPTOR ...]
            unified-release keygen   --out FILE
            unified-release sign     --file FILE --key FILE --trusted FILE
            unified-release verify   --file FILE --trusted FILE [--artifacts DIR]
                                     [--product P --channel C [--at TIME] [--min-sequence N]]
            """;

    /** Asks for a passphrase; tests answer without a console. */
    interface Passphrase {
        char[] ask(String prompt) throws ReleaseException;
    }

    private final PrintStream out;
    private final Passphrase passphrase;

    ReleaseTool(PrintStream out, Passphrase passphrase) {
        this.out = out;
        this.passphrase = passphrase;
    }

    public static void main(String[] args) {
        int code = new ReleaseTool(System.out, prompt -> {
            Console console = System.console();
            Release.check(console != null, "a passphrase is only read from a terminal");
            return console.readPassword("%s: ", prompt);
        }).run(args, System.err);
        System.exit(code);
    }

    int run(String[] args, PrintStream err) {
        try {
            if (args.length == 0) {
                throw new ReleaseException("a command is required\n" + USAGE);
            }
            switch (args[0]) {
                case "describe" -> describe(options(args, "product", "version", "commit", "java", "protocol", "out", "jar"));
                case "manifest" -> manifest(options(args, "product", "channel", "issued", "expires", "out", "previous",
                        "first", "release"));
                case "keygen" -> keygen(options(args, "out"));
                case "sign" -> sign(options(args, "file", "key", "trusted"));
                case "verify" -> verify(options(args, "file", "trusted", "artifacts", "product", "channel", "at",
                        "min-sequence"));
                default -> throw new ReleaseException("unknown command " + args[0] + "\n" + USAGE);
            }
            return 0;
        } catch (ReleaseException e) {
            err.println("REJECTED: " + e.getMessage());
            return 1;
        } catch (IllegalArgumentException | DateTimeParseException e) {
            err.println("REJECTED: " + e.getMessage());
            return 1;
        } catch (IOException | GeneralSecurityException e) {
            err.println("ERROR: " + e);
            return 2;
        }
    }

    private void describe(Map<String, List<String>> options) throws IOException, ReleaseException {
        MinecraftReleases catalog = MinecraftReleases.bundled();
        UnifiedVersion version = UnifiedVersion.parse(one(options, "version"), catalog);
        String[] protocol = one(options, "protocol").split("-", -1);
        Release.check(protocol.length == 2, "--protocol is MIN-MAX");
        List<Artifact> artifacts = new ArrayList<>();
        for (String spec : options.getOrDefault("jar", List.of())) {
            int split = spec.lastIndexOf('=');
            Release.check(split > 0, "--jar is FILE=PLATFORM:MC[,MC][;PLATFORM:MC]");
            SortedMap<Platform, List<String>> platforms = new TreeMap<>();
            for (String part : spec.substring(split + 1).split(";", -1)) {
                String[] pair = part.split(":", -1);
                Release.check(pair.length == 2, "--jar is FILE=PLATFORM:MC[,MC][;PLATFORM:MC]");
                List<String> minecraft = List.of(pair[1].split(",", -1));
                for (String release : minecraft) {
                    Release.check(catalog.contains(release), "unknown Minecraft release " + release);
                }
                Release.check(platforms.put(Platform.of(pair[0]), minecraft) == null, pair[0] + " is listed twice");
            }
            artifacts.add(Artifacts.describe(Path.of(spec.substring(0, split)), version, platforms));
        }
        artifacts.sort(Comparator.comparing(Artifact::file));
        Release release = new Release(Product.of(one(options, "product")), version, one(options, "commit"),
                Integer.parseInt(one(options, "java")), Integer.parseInt(protocol[0]), Integer.parseInt(protocol[1]),
                artifacts);
        create(options, ReleaseJson.write(release));
        print(release);
    }

    private void manifest(Map<String, List<String>> options) throws IOException, ReleaseException {
        boolean first = options.containsKey("first");
        Release.check(first != options.containsKey("previous"),
                "give the last published manifest with --previous, or --first yes when there is none");
        Manifest previous = first ? null : ReleaseJson.readManifest(Files.readAllBytes(Path.of(one(options, "previous"))));
        List<Release> releases = new ArrayList<>();
        for (String file : options.getOrDefault("release", List.of())) {
            releases.add(ReleaseJson.readRelease(Files.readAllBytes(Path.of(file))));
        }
        releases.sort(Comparator.comparing(Release::version, Release.LISTING));
        Manifest manifest = new Manifest(Product.of(one(options, "product")), Channel.of(one(options, "channel")),
                first ? 1 : previous.sequence() + 1, Instant.parse(one(options, "issued")),
                Instant.parse(one(options, "expires")), releases);
        byte[] bytes = ReleaseJson.write(manifest);
        if (previous != null) {
            manifest.validateAfter(previous);
        }
        create(options, bytes);
        print(manifest);
    }

    private void keygen(Map<String, List<String>> options)
            throws IOException, GeneralSecurityException, ReleaseException {
        char[] first = passphrase.ask("New passphrase (at least " + PrivateKeys.MIN_PASSPHRASE + " characters)");
        char[] second = passphrase.ask("Repeat the passphrase");
        Release.check(Arrays.equals(first, second), "the passphrases differ");
        KeyPair pair = PrivateKeys.generate();
        PrivateKeys.write(Path.of(one(options, "out")), pair.getPrivate(), first);
        out.println("Public key, for libs/release/keys/trusted-keys.txt:");
        out.println(TrustedKeys.line(pair.getPublic()));
    }

    private void sign(Map<String, List<String>> options)
            throws IOException, GeneralSecurityException, ReleaseException {
        Path file = Path.of(one(options, "file"));
        byte[] document = Files.readAllBytes(file);
        print(read(document)); // the maintainer sees what is about to be signed before typing the passphrase
        TrustedKeys trusted = trusted(options);
        byte[] signature = PrivateKeys.sign(PrivateKeys.read(Path.of(one(options, "key")),
                passphrase.ask("Passphrase to sign " + file.getFileName())), document);
        Path target = Path.of(file + ".sig");
        Files.write(target, trusted.signatureFile(document, signature), StandardOpenOption.CREATE_NEW);
        out.println("Signed: " + target);
    }

    private void verify(Map<String, List<String>> options) throws IOException, ReleaseException {
        Path file = Path.of(one(options, "file"));
        byte[] document = Files.readAllBytes(file);
        byte[] signature = Files.readAllBytes(Path.of(file + ".sig"));
        TrustedKeys keys = trusted(options);
        Object value;
        if (options.containsKey("channel")) {
            value = SignedManifest.open(document, signature, keys, Product.of(one(options, "product")),
                    Channel.of(one(options, "channel")),
                    options.containsKey("at") ? Instant.parse(one(options, "at")) : Instant.now(),
                    options.containsKey("min-sequence") ? Long.parseLong(one(options, "min-sequence")) : 0);
        } else {
            keys.verify(document, signature);
            value = read(document);
            Release.check(value instanceof Release, "a manifest needs --product and --channel");
        }
        print(value);
        if (options.containsKey("artifacts")) {
            List<Release> releases = value instanceof Manifest manifest ? manifest.releases() : List.of((Release) value);
            List<String> problems = new ArrayList<>();
            for (Release release : releases) {
                problems.addAll(Artifacts.verify(release, Path.of(one(options, "artifacts"))));
            }
            Release.check(problems.isEmpty(), String.join("\n", problems));
            out.println("Every listed file is present and intact.");
        }
        out.println("VERIFIED");
    }

    private static Object read(byte[] document) throws ReleaseException {
        // The two documents differ in their third key; a wrong guess only changes which message is reported.
        return new String(document, StandardCharsets.UTF_8).contains("\"sequence\"")
                ? ReleaseJson.readManifest(document) : ReleaseJson.readRelease(document);
    }

    private static TrustedKeys trusted(Map<String, List<String>> options) throws IOException, ReleaseException {
        return TrustedKeys.parse(Files.readString(Path.of(one(options, "trusted"))));
    }

    private void print(Object value) {
        if (value instanceof Manifest manifest) {
            out.println(manifest.product().id() + " " + manifest.channel().id() + ", sequence " + manifest.sequence()
                    + ", " + manifest.issued() + " to " + manifest.expires());
            manifest.releases().forEach(this::print);
        } else if (value instanceof Release release) {
            out.println(release.product().id() + " " + release.version() + " (" + Channel.of(release.version()).id()
                    + "), Java " + release.java() + ", protocol " + release.protocolMin() + "-" + release.protocolMax()
                    + ", commit " + release.commit());
            for (Artifact artifact : release.artifacts()) {
                out.println("  " + artifact.file() + " " + artifact.size() + " bytes " + artifact.sha256());
                artifact.platforms().forEach((platform, minecraft) -> out.println("    " + platform.id() + ": Minecraft "
                        + String.join(", ", minecraft)));
            }
        }
    }

    private static void create(Map<String, List<String>> options, byte[] bytes) throws IOException, ReleaseException {
        Files.write(Path.of(one(options, "out")), bytes, StandardOpenOption.CREATE_NEW);
    }

    private static final Set<String> REPEATABLE = Set.of("jar", "release");

    private static Map<String, List<String>> options(String[] args, String... allowed) throws ReleaseException {
        Map<String, List<String>> options = new HashMap<>();
        Release.check(args.length % 2 == 1, "every option needs a value\n" + USAGE);
        for (int i = 1; i < args.length; i += 2) {
            String name = args[i].startsWith("--") ? args[i].substring(2) : "";
            Release.check(List.of(allowed).contains(name), "unknown option " + args[i] + "\n" + USAGE);
            List<String> values = options.computeIfAbsent(name, key -> new ArrayList<>());
            Release.check(values.isEmpty() || REPEATABLE.contains(name), args[i] + " is given twice");
            values.add(args[i + 1]);
        }
        return options;
    }

    private static String one(Map<String, List<String>> options, String name) throws ReleaseException {
        List<String> values = options.get(name);
        Release.check(values != null, "--" + name + " is required\n" + USAGE);
        return values.get(0);
    }
}
