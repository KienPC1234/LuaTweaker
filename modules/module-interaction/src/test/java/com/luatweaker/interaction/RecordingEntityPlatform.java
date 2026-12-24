package com.luatweaker.interaction;

import com.luatweaker.api.entity.IEntity;
import com.luatweaker.api.interaction.IInteractableEntity;
import com.luatweaker.api.pal.IPlatformEntity;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

/** Recording {@link IPlatformEntity} double that returns a wrapper-capable fake entity. */
final class RecordingEntityPlatform {

    final List<String> spawnCalls = new ArrayList<>();
    boolean spawnSucceeds = true;

    IPlatformEntity proxy() {
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        return (IPlatformEntity) Proxy.newProxyInstance(loader, new Class<?>[]{IPlatformEntity.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "spawnEntity" -> spawn((String) args[0], (double) args[1],
                            (double) args[2], (double) args[3]);
                    case "getAllPlayers" -> List.of();
                    case "listGoals" -> List.of();
                    default -> defaultReturn(method.getReturnType());
                });
    }

    private Object spawn(String entityId, double x, double y, double z) {
        spawnCalls.add("spawnEntity " + entityId + " " + x + "," + y + "," + z);
        return spawnSucceeds ? rawEntity(entityId, x, y, z) : null;
    }

    private static IEntity rawEntity(String type, double x, double y, double z) {
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        return (IEntity) Proxy.newProxyInstance(loader,
                new Class<?>[]{IInteractableEntity.class, IEntity.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getId", "getUuid" -> "uuid-" + type;
                    case "getType", "getName" -> type;
                    case "getHealth", "getMaxHealth" -> 20.0f;
                    case "isAlive" -> true;
                    case "getX" -> x;
                    case "getY" -> y;
                    case "getZ" -> z;
                    case "equals" -> System.identityHashCode(proxy) == System.identityHashCode(args[0]);
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "toString" -> "FakeEntity(" + type + ")";
                    default -> defaultReturn(method.getReturnType());
                });
    }

    private static Object defaultReturn(Class<?> type) {
        if (type == boolean.class) {
            return false;
        }
        if (type == int.class) {
            return 0;
        }
        if (type == long.class) {
            return 0L;
        }
        if (type == double.class) {
            return 0.0;
        }
        if (type == float.class) {
            return 0.0f;
        }
        if (type == String.class) {
            return "";
        }
        return null;
    }
}
