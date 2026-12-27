package com.luatweaker.common.util;

import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import dev.architectury.platform.Platform;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Shared Fabric-detection helper for common mixins so loader-specific guards
 * are not duplicated across mixin classes and linkage failures are logged once.
 *
 * <p>Lives outside {@code com.luatweaker.common.mixin} because Mixin forbids
 * referencing non-mixin classes inside a mixin package directly.</p>
 */
public final class LoaderCheck {

    private static final AtomicBoolean WARNED = new AtomicBoolean(false);

    private LoaderCheck() {}

    public static boolean isFabric() {
        try {
            return Platform.isFabric();
        } catch (IllegalStateException | LinkageError | AssertionError e) {
            if (WARNED.compareAndSet(false, true)) {
                LuaTweakerLog.get().warn(LogStage.SYSTEM,
                        "[Mixin] Platform.isFabric() check failed (" + e.getClass().getSimpleName()
                                + ": " + e.getMessage() + "); Fabric-only mixin hooks disabled.");
            }
            return false;
        }
    }
}
