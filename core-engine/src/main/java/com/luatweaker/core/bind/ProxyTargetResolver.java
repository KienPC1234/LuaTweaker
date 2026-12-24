package com.luatweaker.core.bind;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Resolves proxy property reads ({@code obj.Key}) to a cached target: boolean
 * getter, exact/decapitalized method, or {@code getKey}/{@code isKey} property
 * getter. Only positive resolutions are cached so arbitrary script keys cannot
 * grow the cache forever.
 */
final class ProxyTargetResolver {

    private static final int MIN_BOOLEAN_KEY_LENGTH = 3;

    enum TargetKind { BOOLEAN_GETTER, EAGER_GETTER, PROPERTY_GETTER, METHOD }

    record Target(TargetKind kind, @Nullable Method method, @NotNull String methodName) {}

    private static final ClassValue<Map<String, Target>> TARGET_CACHE = new ClassValue<>() {
        @Override
        protected Map<String, Target> computeValue(Class<?> type) {
            return new ConcurrentHashMap<>();
        }
    };

    private ProxyTargetResolver() {
    }

    static @Nullable Target resolveCached(@NotNull Class<?> clazz, @NotNull String key) {
        Map<String, Target> cache = TARGET_CACHE.get(clazz);
        Target cached = cache.get(key);
        if (cached != null) {
            return cached;
        }
        Target resolved = resolveTarget(clazz, key);
        if (resolved != null) {
            cache.put(key, resolved);
        }
        return resolved;
    }

    private static @Nullable Target resolveTarget(@NotNull Class<?> clazz, @NotNull String key) {
        Target booleanGetter = resolveBooleanGetter(clazz, key);
        if (booleanGetter != null) {
            return booleanGetter;
        }
        Target methodReference = resolveMethodReference(clazz, key);
        if (methodReference != null) {
            return methodReference;
        }
        return resolvePropertyGetter(clazz, key);
    }

    private static @Nullable Target resolveBooleanGetter(@NotNull Class<?> clazz, @NotNull String key) {
        if (key.length() < MIN_BOOLEAN_KEY_LENGTH || !(key.startsWith("is") || key.startsWith("Is"))) {
            return null;
        }
        Method booleanGetter = JavaMethodResolver.findMethodCached(clazz, "is" + key.substring(2));
        if (booleanGetter == null || booleanGetter.getParameterCount() != 0
                || !isBooleanReturn(booleanGetter)) {
            return null;
        }
        return new Target(TargetKind.BOOLEAN_GETTER, booleanGetter, key);
    }

    private static boolean isBooleanReturn(@NotNull Method method) {
        return method.getReturnType() == boolean.class || method.getReturnType() == Boolean.class;
    }

    private static @Nullable Target resolveMethodReference(@NotNull Class<?> clazz, @NotNull String key) {
        if (JavaMethodResolver.hasPublicMethodNamed(clazz, key)) {
            return new Target(TargetKind.METHOD, null, key);
        }
        if (!key.isEmpty() && Character.isUpperCase(key.charAt(0))) {
            String decapitalized = Character.toLowerCase(key.charAt(0)) + key.substring(1);
            if (JavaMethodResolver.hasPublicMethodNamed(clazz, decapitalized)) {
                return resolvePascalTarget(clazz, key, decapitalized);
            }
        }
        return null;
    }

    /**
     * A zero-argument non-void decapitalized method that is not a getter-style
     * call is read eagerly (property access yields the value, not a callable).
     */
    private static @NotNull Target resolvePascalTarget(@NotNull Class<?> clazz, @NotNull String key,
                                                       @NotNull String methodName) {
        Method method = JavaMethodResolver.findMethodCached(clazz, methodName);
        if (method != null && method.getParameterCount() == 0 && method.getReturnType() != void.class
                && !key.startsWith("Get") && !key.startsWith("Set")) {
            return new Target(TargetKind.EAGER_GETTER, method, methodName);
        }
        return new Target(TargetKind.METHOD, null, methodName);
    }

    private static @Nullable Target resolvePropertyGetter(@NotNull Class<?> clazz, @NotNull String key) {
        String capitalized = key.substring(0, 1).toUpperCase(Locale.ROOT) + key.substring(1);
        Method getter = JavaMethodResolver.findMethodCached(clazz, "get" + capitalized);
        if (getter == null) {
            getter = JavaMethodResolver.findMethodCached(clazz, "is" + capitalized);
        }
        if (getter != null && getter.getParameterCount() == 0) {
            return new Target(TargetKind.PROPERTY_GETTER, getter, key);
        }
        return null;
    }
}
