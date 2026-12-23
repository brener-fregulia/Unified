package unified.qol.feature.keyboardmap;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Options;
import net.minecraft.client.ToggleKeyMapping;

/** Bounded construction evidence for direct creators and nested library factories. */
public interface MappingOrigin {
    record Site(Class<?> creator, Class<?> caller) {
        private static final StackWalker WALKER = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);

        public static Site capture() {
            return WALKER.walk(frames -> {
                var callers = frames.dropWhile(f -> f.getDeclaringClass() == Site.class
                        || f.getDeclaringClass() == KeyMapping.class || f.getDeclaringClass() == ToggleKeyMapping.class)
                        .iterator();
                if (!callers.hasNext()) return null;
                var first = callers.next();
                Class<?> type = first.getDeclaringClass();
                if (type == Options.class && !first.getMethodName().equals("<init>")) return null;
                return new Site(type, callers.hasNext() ? callers.next().getDeclaringClass() : null);
            });
        }
    }

    Site unified$creator();
}
