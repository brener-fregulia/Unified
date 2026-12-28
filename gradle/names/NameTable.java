import com.sun.source.tree.*;
import com.sun.source.util.JavacTask;
import com.sun.source.util.SourcePositions;
import com.sun.source.util.TreePathScanner;
import com.sun.source.util.Trees;

import java.io.IOException;
import java.io.InputStream;
import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassModel;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaFileObject;
import javax.tools.ToolProvider;

/**
 * Build-time name table for one legacy Minecraft target (docs/architecture/multi-version-client.md, "Name table").
 * Shared sources use the names of Minecraft 26.x; where an older release has the same thing under another name, this
 * program writes a copy of the sources with that name. It handles names only: another signature, lifecycle or behaviour
 * belongs in a version adapter. The JDK's own parser finds the names, so strings and comments are never changed.
 *
 * <p>Table: one rule per line, {@code #} starts a comment, names in dotted form as in an import.
 * <ul>
 *   <li>{@code type A B}: class A is class B (imports, qualified names and uses).</li>
 *   <li>{@code call A.m n}: a call of m on a variable declared with class A, or on A itself.</li>
 *   <li>{@code override A.m n}: a method m that has a parameter of a mapped type, and calls that pass such a variable.</li>
 *   <li>{@code name A.m n}: every call of m. Refused when a shared source declares a method m itself.</li>
 *   <li>{@code spread A.m x:type,y:type}: a method m whose first parameter is an event of class A, and calls that pass
 *       such a variable, take the event's parts instead ({@code -}: none). The body starts by building the event again
 *       with {@code of(...)}, a static method of the class A is mapped to; its parts are methods of that class. Parameters
 *       after the event do not exist there: the body sees {@code false}, and calls leave them out. A file that imports the
 *       class A is mapped to already has the target's form.</li>
 * </ul>
 *
 * <p>A class a {@code type} rule maps to may also be one of the target's own adapters ({@code --own}).
 *
 * <p>Anything unexpected stops the build: a duplicate or unused rule, a new name the target does not have, an old name it
 * does have, a use whose meaning is not certain, a clash with a name already in the file, a string that names a mapped
 * class.
 *
 * <p>{@code java NameTable.java --table F --root DIR --files LIST --out DIR [--classes JAR]... [--own DIR]...}: LIST has one source path
 * relative to DIR per line; the result has the same relative paths.
 */
public final class NameTable {
    enum Kind { TYPE, CALL, OVERRIDE, NAME, SPREAD }

    private record Part(String name, String type) {}

    record Rule(Kind kind, String owner, String from, String to, int line) {
        @Override
        public String toString() {
            return "line " + line + " (" + kind.name().toLowerCase(Locale.ROOT) + " "
                    + (kind == Kind.TYPE ? from : owner + "." + from) + ")";
        }
    }

    static final class Failure extends RuntimeException {
        Failure(String message) {
            super(message);
        }
    }

    private record Edit(int start, int end, String text) {}

    private final Map<String, Rule> types = new LinkedHashMap<>();
    /** By method name: each name has one meaning per kind, except calls, which are told apart by the receiver. */
    private final Map<String, Rule> calls = new LinkedHashMap<>();
    private final Map<String, Rule> overrides = new LinkedHashMap<>();
    private final Map<String, Rule> names = new LinkedHashMap<>();
    private final Map<String, Rule> spreads = new LinkedHashMap<>();
    private final Set<Rule> used = new HashSet<>();
    final List<String> problems = new ArrayList<>();

    NameTable(List<String> lines) {
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i).replaceFirst("#.*", "").strip();
            if (line.isEmpty()) continue;
            String[] part = line.split("\\s+");
            Kind kind;
            try {
                kind = Kind.valueOf(part[0].toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                throw new Failure("line " + (i + 1) + ": unknown rule " + part[0]);
            }
            if (part.length != 3) throw new Failure("line " + (i + 1) + ": expected: " + part[0] + " <from> <to>");
            int dot = part[1].lastIndexOf('.');
            if (dot < 0) throw new Failure("line " + (i + 1) + ": not a qualified name: " + part[1]);
            String owner = part[1].substring(0, dot);
            String member = part[1].substring(dot + 1);
            if (part[1].equals(part[2]) || member.equals(part[2])) throw new Failure("line " + (i + 1) + ": no change");
            Rule rule = kind == Kind.TYPE ? new Rule(kind, owner, part[1], part[2], i + 1)
                    : new Rule(kind, owner, member, part[2], i + 1);
            Rule before = switch (kind) {
                case TYPE -> types.putIfAbsent(rule.from(), rule);
                case CALL -> calls.putIfAbsent(owner + "." + member, rule);
                case OVERRIDE -> overrides.putIfAbsent(member, rule);
                case NAME -> names.putIfAbsent(member, rule);
                case SPREAD -> spreads.putIfAbsent(member, rule);
            };
            if (before != null) throw new Failure(rule + " repeats " + before);
        }
        Set<String> targets = new HashSet<>();
        for (Rule rule : types.values()) {
            if (!targets.add(rule.to())) throw new Failure(rule + ": another class already maps to " + rule.to());
            if (types.containsKey(rule.to())) throw new Failure(rule + ": " + rule.to() + " is mapped itself");
        }
        for (String name : names.keySet()) {
            if (overrides.containsKey(name)) throw new Failure(names.get(name) + " repeats " + overrides.get(name));
        }
        for (Rule rule : spreads.values()) {
            parts(rule);
            if (!types.containsKey(rule.owner())) throw new Failure(rule + ": " + rule.owner() + " has no type rule");
            if (names.containsKey(rule.from()) || overrides.containsKey(rule.from())) {
                throw new Failure(rule + ": another rule changes " + rule.from());
            }
        }
        for (Rule rule : calls.values()) {
            if (!types.containsKey(rule.owner())) throw new Failure(rule + ": " + rule.owner() + " has no type rule");
        }
    }

    private static List<Part> parts(Rule rule) {
        List<Part> parts = new ArrayList<>();
        if (rule.to().equals("-")) return parts;
        for (String part : rule.to().split(",")) {
            String[] pair = part.split(":");
            if (pair.length != 2) throw new Failure(rule + ": expected name:type, found " + part);
            parts.add(new Part(pair[0], pair[1]));
        }
        return parts;
    }

    private String mapped(String type) {
        Rule rule = types.get(type);
        return rule == null ? type : rule.to();
    }

    // ---- The table against the target's classes ----

    /** Every new name exists in the target and every old one is gone, so a wrong or outdated rule cannot pass. */
    void checkTarget(ClassLoader target, Set<String> ownClasses) throws IOException {
        for (Rule rule : types.values()) {
            if (read(target, rule.to()) == null && !ownClasses.contains(rule.to())) problems.add(rule + ": the target has no class " + rule.to());
            if (read(target, rule.from()) != null) problems.add(rule + ": the target still has this class");
        }
        for (Map<String, Rule> rules : List.of(calls, overrides, names)) {
            for (Rule rule : rules.values()) {
                String owner = mapped(rule.owner());
                ClassModel model = read(target, owner);
                if (model == null) {
                    problems.add(rule + ": the target has no class " + owner);
                    continue;
                }
                Set<String> methods = new HashSet<>();
                model.methods().forEach(m -> methods.add(m.methodName().stringValue()));
                if (!methods.contains(rule.to())) problems.add(rule + ": " + owner + " has no method " + rule.to());
                if (methods.contains(rule.from())) problems.add(rule + ": " + owner + " still has this method");
            }
        }
    }

    /** A class by its dotted name; the last capitalised part may be a nested class. */
    private static ClassModel read(ClassLoader loader, String name) throws IOException {
        String path = name.replace('.', '/');
        while (true) {
            try (InputStream in = loader.getResourceAsStream(path + ".class")) {
                if (in != null) return ClassFile.of().parse(in.readAllBytes());
            }
            int slash = path.lastIndexOf('/');
            int before = path.lastIndexOf('/', slash - 1);
            if (slash < 0 || !Character.isUpperCase(path.charAt(before + 1))) return null;
            path = path.substring(0, slash) + "$" + path.substring(slash + 1);
        }
    }

    // ---- Sources ----

    /** The transformed text of each source, by the same key. Throws with every problem found, in a stable order. */
    SortedMap<String, String> apply(SortedMap<String, Path> sources) throws IOException {
        SortedMap<String, String> result = new TreeMap<>();
        var compiler = ToolProvider.getSystemJavaCompiler();
        var diagnostics = new DiagnosticCollector<JavaFileObject>();
        try (var files = compiler.getStandardFileManager(diagnostics, Locale.ROOT, StandardCharsets.UTF_8)) {
            Map<Path, String> keys = new HashMap<>();
            sources.forEach((key, path) -> keys.put(path.toAbsolutePath().normalize(), key));
            var task = (JavacTask) compiler.getTask(null, files, diagnostics, List.of("-proc:none"), null,
                    files.getJavaFileObjectsFromPaths(keys.keySet()));
            List<CompilationUnitTree> units = new ArrayList<>();
            task.parse().forEach(units::add);
            for (var d : diagnostics.getDiagnostics()) {
                if (d.getKind() == Diagnostic.Kind.ERROR) problems.add("does not parse: " + d);
            }
            SourcePositions positions = Trees.instance(task).getSourcePositions();
            Map<CompilationUnitTree, String> keyOf = new IdentityHashMap<>();
            for (var unit : units) keyOf.put(unit, keys.get(Path.of(unit.getSourceFile().toUri()).normalize()));
            units.sort(Comparator.comparing(keyOf::get));
            for (var unit : units) declarations(unit, keyOf.get(unit));
            for (var unit : units) {
                String text = Files.readString(sources.get(keyOf.get(unit)));
                result.put(keyOf.get(unit), new Rewriter(unit, keyOf.get(unit), text, positions).run());
            }
        }
        List<Rule> all = new ArrayList<>(types.values());
        all.addAll(calls.values());
        all.addAll(overrides.values());
        all.addAll(names.values());
        all.addAll(spreads.values());
        for (Rule rule : all) if (!used.contains(rule)) problems.add(rule + ": no source uses it; remove the rule");
        if (!problems.isEmpty()) throw new Failure(String.join("\n", problems));
        return result;
    }

    /** A {@code name} rule is only certain while no shared source declares a method (or record component) of that name. */
    private void declarations(CompilationUnitTree unit, String file) {
        new TreePathScanner<Void, Void>() {
            private void check(String name) {
                if (names.containsKey(name)) {
                    problems.add(file + ": declares " + name + ", so " + names.get(name) + " is ambiguous");
                }
            }

            @Override
            public Void visitMethod(MethodTree method, Void p) {
                check(method.getName().toString());
                return super.visitMethod(method, p);
            }

            @Override
            public Void visitClass(ClassTree type, Void p) {
                if (type.getKind() == Tree.Kind.RECORD) {
                    for (Tree member : type.getMembers()) {
                        if (member instanceof VariableTree v) check(v.getName().toString());
                    }
                }
                return super.visitClass(type, p);
            }
        }.scan(unit, null);
    }

    private final class Rewriter extends TreePathScanner<Void, Void> {
        private final CompilationUnitTree unit;
        private final String file;
        private final String text;
        private final SourcePositions positions;
        private final List<Edit> edits = new ArrayList<>();
        /** The simple name in this file of each mapped class it can see. */
        private final Map<String, Rule> visible = new HashMap<>();
        /** Variables in scope: the mapped class each is declared with, or empty for any other type. */
        private final Deque<Map<String, String>> scopes = new ArrayDeque<>();

        Rewriter(CompilationUnitTree unit, String file, String text, SourcePositions positions) {
            this.unit = unit;
            this.file = file;
            this.text = text;
            this.positions = positions;
        }

        String run() {
            String own = unit.getPackageName() == null ? "" : unit.getPackageName().toString();
            for (Rule rule : types.values()) {
                String name = simple(rule.from());
                boolean seen = own.equals(rule.owner());
                for (ImportTree i : unit.getImports()) {
                    String imported = i.getQualifiedIdentifier().toString();
                    seen |= imported.equals(rule.from()) || imported.equals(rule.owner() + ".*");
                }
                if (seen) visible.put(name, rule);
            }
            scopes.push(new HashMap<>());
            scan(unit, null);
            checkCollisions();
            edits.sort(Comparator.comparingInt(Edit::start));
            StringBuilder out = new StringBuilder();
            int at = 0;
            for (Edit edit : edits) {
                if (edit.start() < at) {
                    problems.add(where(edit.start()) + ": two rules change the same text");
                    return text;
                }
                out.append(text, at, edit.start()).append(edit.text());
                at = edit.end();
            }
            return out.append(text.substring(at)).toString();
        }

        /** A new simple name must not already mean something else in the file. */
        private void checkCollisions() {
            Set<String> added = new HashSet<>();
            for (Rule rule : visible.values()) {
                if (used.contains(rule) && !simple(rule.to()).equals(simple(rule.from()))) added.add(simple(rule.to()));
            }
            if (added.isEmpty() && visible.isEmpty()) return;
            new TreePathScanner<Void, Void>() {
                private void check(Tree tree, String name) {
                    if (added.contains(name)) problems.add(where(tree) + ": " + name + " is already used here");
                }

                private void declared(Tree tree, String name) {
                    check(tree, name);
                    if (visible.containsKey(name)) problems.add(where(tree) + ": declares " + name + ", a mapped class");
                }

                @Override
                public Void visitIdentifier(IdentifierTree tree, Void p) {
                    check(tree, tree.getName().toString());
                    return null;
                }

                @Override
                public Void visitImport(ImportTree tree, Void p) {
                    check(tree, simple(tree.getQualifiedIdentifier().toString()));
                    return null;
                }

                @Override
                public Void visitClass(ClassTree tree, Void p) {
                    declared(tree, tree.getSimpleName().toString());
                    return super.visitClass(tree, p);
                }

                @Override
                public Void visitVariable(VariableTree tree, Void p) {
                    declared(tree, tree.getName().toString());
                    return super.visitVariable(tree, p);
                }

                @Override
                public Void visitTypeParameter(TypeParameterTree tree, Void p) {
                    declared(tree, tree.getName().toString());
                    return super.visitTypeParameter(tree, p);
                }
            }.scan(unit, null);
        }

        // -- positions and edits --

        private int start(Tree tree) {
            return (int) positions.getStartPosition(unit, tree);
        }

        private int end(Tree tree) {
            return (int) positions.getEndPosition(unit, tree);
        }

        private String where(Tree tree) {
            return where(start(tree));
        }

        private String where(int position) {
            return file + ":" + unit.getLineMap().getLineNumber(position);
        }

        /** Replaces the text that must be exactly {@code old} and end at {@code end}. */
        private void replace(int end, String old, String text, Rule rule) {
            int start = end - old.length();
            if (start < 0 || !this.text.startsWith(old, start)) {
                problems.add(where(Math.max(0, start)) + ": cannot find " + old + " in the source text");
                return;
            }
            used.add(rule);
            if (!old.equals(text)) edits.add(new Edit(start, end, text));
        }

        // -- classes --

        @Override
        public Void visitImport(ImportTree tree, Void p) {
            String name = tree.getQualifiedIdentifier().toString();
            for (Rule rule : types.values()) {
                if (name.equals(rule.from()) || name.startsWith(rule.from() + ".")) {
                    int tail = name.length() - rule.from().length();
                    replace(end(tree.getQualifiedIdentifier()) - tail, rule.from(), rule.to(), rule);
                }
            }
            return null;
        }

        @Override
        public Void visitPackage(PackageTree tree, Void p) {
            return null;
        }

        @Override
        public Void visitIdentifier(IdentifierTree tree, Void p) {
            Rule rule = visible.get(tree.getName().toString());
            if (rule != null) replace(end(tree), simple(rule.from()), simple(rule.to()), rule);
            return null;
        }

        @Override
        public Void visitMemberSelect(MemberSelectTree tree, Void p) {
            Rule rule = types.get(tree.toString());
            if (rule != null) {
                replace(end(tree), rule.from(), rule.to(), rule);
                return null;
            }
            return super.visitMemberSelect(tree, p);
        }

        /** The mapped class a type names, or "" for any other type. */
        private String mappedType(Tree type) {
            if (type instanceof AnnotatedTypeTree annotated) type = annotated.getUnderlyingType();
            if (type instanceof IdentifierTree id && visible.containsKey(id.getName().toString())) {
                return visible.get(id.getName().toString()).from();
            }
            return type != null && types.containsKey(type.toString()) ? type.toString() : "";
        }

        // -- variables --

        private Void scoped(Runnable scan) {
            scopes.push(new HashMap<>());
            scan.run();
            scopes.pop();
            return null;
        }

        @Override
        public Void visitVariable(VariableTree tree, Void p) {
            scopes.peek().put(tree.getName().toString(), mappedType(tree.getType()));
            return super.visitVariable(tree, p);
        }

        @Override
        public Void visitClass(ClassTree tree, Void p) {
            return scoped(() -> {
                // Fields first: a method may use one declared after it.
                for (Tree member : tree.getMembers()) {
                    if (member instanceof VariableTree v) {
                        scopes.peek().put(v.getName().toString(), mappedType(v.getType()));
                    }
                }
                super.visitClass(tree, p);
            });
        }

        @Override
        public Void visitBlock(BlockTree tree, Void p) {
            return scoped(() -> super.visitBlock(tree, p));
        }

        @Override
        public Void visitLambdaExpression(LambdaExpressionTree tree, Void p) {
            return scoped(() -> super.visitLambdaExpression(tree, p));
        }

        @Override
        public Void visitForLoop(ForLoopTree tree, Void p) {
            return scoped(() -> super.visitForLoop(tree, p));
        }

        @Override
        public Void visitEnhancedForLoop(EnhancedForLoopTree tree, Void p) {
            return scoped(() -> super.visitEnhancedForLoop(tree, p));
        }

        @Override
        public Void visitTry(TryTree tree, Void p) {
            return scoped(() -> super.visitTry(tree, p));
        }

        @Override
        public Void visitCase(CaseTree tree, Void p) {
            return scoped(() -> super.visitCase(tree, p));
        }

        /** The mapped class of an expression that is a variable; "" when it is something else. */
        private String typeOf(ExpressionTree expression) {
            String name = expression instanceof IdentifierTree id ? id.getName().toString()
                    : expression instanceof MemberSelectTree select && select.getExpression().toString().equals("this")
                    ? select.getIdentifier().toString() : null;
            if (name == null) return "";
            for (Map<String, String> scope : scopes) {
                String type = scope.get(name);
                if (type != null) return type;
            }
            return "";
        }

        // -- methods --

        @Override
        public Void visitMethod(MethodTree tree, Void p) {
            String name = tree.getName().toString();
            if (takes(spreads.get(name), tree.getParameters())) return spread(tree, spreads.get(name));
            Rule rule = overrides.get(name);
            if (rule != null) {
                var parameters = tree.getParameters();
                if (parameters.stream().allMatch(v -> mappedType(v.getType()).isEmpty())) {
                    problems.add(where(tree) + ": declares " + name + " without a parameter of a mapped type; " + rule
                            + " is ambiguous");
                } else {
                    // The name follows the return type; anything but white space between them is refused by replace().
                    int at = end(tree.getReturnType());
                    while (Character.isWhitespace(text.charAt(at))) at++;
                    replace(at + name.length(), name, rule.to(), rule);
                    checkOverload(tree, rule);
                }
            }
            return scoped(() -> super.visitMethod(tree, p));
        }

        /** Whether the first of these is an event the rule spreads. */
        private boolean takes(Rule rule, List<? extends VariableTree> parameters) {
            return rule != null && !parameters.isEmpty() && mappedType(parameters.getFirst().getType()).equals(rule.owner());
        }

        private Void spread(MethodTree tree, Rule rule) {
            var parameters = tree.getParameters();
            if (tree.getBody() == null) {
                problems.add(where(tree) + ": declares " + tree.getName() + " without a body; " + rule);
                return null;
            }
            String event = parameters.getFirst().getName().toString();
            List<String> declared = new ArrayList<>();
            List<String> passed = new ArrayList<>();
            for (Part part : parts(rule)) {
                String name = event + "$" + part.name();
                declared.add(part.type() + " " + name);
                passed.add(name);
            }
            String type = types.get(rule.owner()).to();
            StringBuilder body = new StringBuilder(" ").append(type).append(' ').append(event).append(" = ").append(type)
                    .append(".of(").append(String.join(", ", passed)).append(");");
            for (VariableTree extra : parameters.subList(1, parameters.size())) {
                if (!extra.getType().toString().equals("boolean")) problems.add(where(extra) + ": only a boolean may follow the event");
                body.append(" boolean ").append(extra.getName()).append(" = false;");
            }
            edits.add(new Edit(start(parameters.getFirst()), end(parameters.getLast()), String.join(", ", declared)));
            edits.add(new Edit(start(tree.getBody()) + 1, start(tree.getBody()) + 1, body.toString()));
            used.add(rule);
            used.add(types.get(rule.owner()));
            return scoped(() -> {
                scopes.peek().put(event, rule.owner());
                scan(tree.getModifiers(), null);
                scan(tree.getReturnType(), null);
                scan(tree.getThrows(), null);
                scan(tree.getBody(), null);
            });
        }

        /** An adapter of an earlier release than the target's, which imports the event's replacement itself. */
        private boolean alreadyNew(Rule rule) {
            String to = types.get(rule.owner()).to();
            return unit.getImports().stream().anyMatch(i -> i.getQualifiedIdentifier().toString().equals(to));
        }

        /** Renaming must not merge two methods of a class. */
        private void checkOverload(MethodTree method, Rule rule) {
            ClassTree type = (ClassTree) getCurrentPath().getParentPath().getLeaf();
            for (Tree member : type.getMembers()) {
                if (member instanceof MethodTree other && other.getName().contentEquals(rule.to())
                        && other.getParameters().size() == method.getParameters().size()) {
                    problems.add(where(other) + ": already declares " + rule.to() + " with as many parameters; " + rule);
                }
            }
        }

        @Override
        public Void visitMethodInvocation(MethodInvocationTree tree, Void p) {
            ExpressionTree select = tree.getMethodSelect();
            String name = select instanceof MemberSelectTree member ? member.getIdentifier().toString()
                    : select instanceof IdentifierTree id ? id.getName().toString() : "";
            Rule spread = spreads.get(name);
            if (spread != null && !tree.getArguments().isEmpty() && !alreadyNew(spread)) {
                var arguments = tree.getArguments();
                String type = typeOf(arguments.getFirst());
                // With no parts nothing of the event is passed, so any mapped event will do (a key event is an input).
                if (!type.equals(spread.owner()) && (type.isEmpty() || !parts(spread).isEmpty())) {
                    problems.add(where(tree) + ": calls " + name + " without a variable of the event's type; " + spread
                            + " is ambiguous");
                    return super.visitMethodInvocation(tree, p);
                }
                String event = arguments.getFirst().toString();
                edits.add(new Edit(start(arguments.getFirst()), end(arguments.getLast()),
                        String.join(", ", parts(spread).stream().map(part -> event + "." + part.name() + "()").toList())));
                used.add(spread);
                return scan(select, p);
            }
            Rule rule = names.get(name);
            if (rule == null && overrides.containsKey(name)) {
                if (tree.getArguments().stream().allMatch(a -> typeOf(a).isEmpty())) {
                    problems.add(where(tree) + ": calls " + name + " without a variable of a mapped type; "
                            + overrides.get(name) + " is ambiguous");
                } else {
                    rule = overrides.get(name);
                }
            }
            if (rule == null && select instanceof MemberSelectTree member) {
                rule = calls.get(typeOf(member.getExpression()) + "." + name);
                if (rule == null) rule = calls.get(mappedType(member.getExpression()) + "." + name); // static
            }
            if (rule != null) replace(end(select), name, rule.to(), rule);
            return super.visitMethodInvocation(tree, p);
        }

        @Override
        public Void visitMemberReference(MemberReferenceTree tree, Void p) {
            String name = tree.getName().toString();
            Rule rule = names.get(name);
            if (spreads.containsKey(name)) {
                problems.add(where(tree) + ": refers to " + name + "; " + spreads.get(name) + " is ambiguous");
            }
            if (rule == null && overrides.containsKey(name)) {
                problems.add(where(tree) + ": refers to " + name + "; " + overrides.get(name) + " is ambiguous");
            }
            if (rule == null) rule = calls.get(typeOf(tree.getQualifierExpression()) + "." + name);
            if (rule == null) rule = calls.get(mappedType(tree.getQualifierExpression()) + "." + name);
            if (rule != null) replace(end(tree), name, rule.to(), rule);
            return super.visitMemberReference(tree, p);
        }

        // -- strings --

        /** Strings stay as they are; one that names a mapped class (a Mixin target) would be wrong on the target. */
        @Override
        public Void visitLiteral(LiteralTree tree, Void p) {
            if (tree.getValue() instanceof String value) {
                for (Rule rule : types.values()) {
                    if (value.contains(rule.from()) || value.contains(rule.from().replace('.', '/'))) {
                        problems.add(where(tree) + ": a string names " + rule.from()
                                + "; strings are not changed, this file needs a version adapter");
                    }
                }
            }
            return null;
        }

        /** The same for a Mixin's {@code method = "..."}. */
        @Override
        public Void visitAnnotation(AnnotationTree tree, Void p) {
            for (ExpressionTree argument : tree.getArguments()) {
                if (!(argument instanceof AssignmentTree a) || !a.getVariable().toString().equals("method")) continue;
                new TreePathScanner<Void, Void>() {
                    @Override
                    public Void visitLiteral(LiteralTree literal, Void q) {
                        String name = String.valueOf(literal.getValue()).replaceFirst("\\(.*", "");
                        if (overrides.containsKey(name) || names.containsKey(name) || spreads.containsKey(name)) {
                            problems.add(where(literal) + ": a Mixin targets " + name
                                    + "; strings are not changed, this file needs a version adapter");
                        }
                        return null;
                    }
                }.scan(getCurrentPath(), null);
                break;
            }
            return super.visitAnnotation(tree, p);
        }
    }

    private static String simple(String name) {
        return name.substring(name.lastIndexOf('.') + 1);
    }

    static void run(Path table, Path root, Path list, Path out, List<Path> classes, List<Path> own) throws IOException {
        NameTable names = new NameTable(Files.readAllLines(table));
        SortedMap<String, Path> sources = new TreeMap<>();
        for (String line : Files.readAllLines(list)) if (!line.isBlank()) sources.put(line, root.resolve(line));
        if (!classes.isEmpty()) {
            URL[] urls = new URL[classes.size()];
            for (int i = 0; i < urls.length; i++) urls[i] = classes.get(i).toUri().toURL();
            try (var loader = new URLClassLoader(urls, null)) {
                names.checkTarget(loader, ownClasses(own));
            }
        }
        // Nothing is written until every source passed.
        for (var entry : names.apply(sources).entrySet()) {
            Path file = out.resolve(entry.getKey());
            Files.createDirectories(file.getParent());
            Files.writeString(file, entry.getValue());
        }
    }

    /** The classes the target's own adapters declare, by the path below their package root. */
    private static Set<String> ownClasses(List<Path> own) throws IOException {
        Set<String> classes = new HashSet<>();
        for (Path dir : own) {
            try (var files = Files.walk(dir)) {
                files.map(f -> f.toString().replace('\\', '/')).filter(f -> f.endsWith(".java") && f.contains("/unified/"))
                        .forEach(f -> classes.add(f.substring(f.lastIndexOf("java/unified/") + 5, f.length() - 5).replace('/', '.')));
            }
        }
        return classes;
    }

    public static void main(String[] args) throws IOException {
        Map<String, List<Path>> options = new HashMap<>();
        for (int i = 0; i + 1 < args.length; i += 2) {
            options.computeIfAbsent(args[i], k -> new ArrayList<>()).add(Path.of(args[i + 1]));
        }
        try {
            run(options.get("--table").getFirst(), options.get("--root").getFirst(), options.get("--files").getFirst(),
                    options.get("--out").getFirst(), options.getOrDefault("--classes", List.of()),
                    options.getOrDefault("--own", List.of()));
        } catch (Failure e) {
            System.err.println("Name table " + options.get("--table").getFirst() + ":\n" + e.getMessage());
            System.exit(1);
        }
    }
}
