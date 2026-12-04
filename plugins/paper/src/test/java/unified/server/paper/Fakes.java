package unified.server.paper;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** JDK proxies of Bukkit interfaces for unit tests (no mocking library); every call is recorded by method name. */
final class Fakes {
    /** The default value of a return type (a conditional expression would promote every boxed number to one type). */
    private static Object zero(Class<?> r) {
        if (r == boolean.class) {
            return false;
        }
        if (r == int.class) {
            return 0;
        }
        if (r == long.class) {
            return 0L;
        }
        if (r == double.class) {
            return 0.0;
        }
        if (r == float.class) {
            return 0f;
        }
        return null;
    }

    final List<String> calls = new ArrayList<>();

    <T> T of(Class<T> type, Map<String, Function<Object[], Object>> answers) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (proxy, m, args) -> {
            calls.add(m.getName());
            Function<Object[], Object> answer = answers.get(m.getName());
            if (answer != null) {
                return answer.apply(args);
            }
            if (m.getName().equals("hashCode")) {
                return System.identityHashCode(proxy);
            }
            if (m.getName().equals("equals")) {
                return proxy == args[0];
            }
            return zero(m.getReturnType());
        }));
    }
}
