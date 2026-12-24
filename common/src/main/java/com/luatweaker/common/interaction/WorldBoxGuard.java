package com.luatweaker.common.interaction;

import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import org.jetbrains.annotations.NotNull;

/** Volume-cap guard shared by bulk world operations. */
final class WorldBoxGuard {

    private WorldBoxGuard() {
    }

    static boolean isVolumeAllowed(@NotNull String operation, long maxVolume, int x1, int y1, int z1,
                                   int x2, int y2, int z2) {
        long volume = boxVolume(x1, y1, z1, x2, y2, z2);
        if (volume <= 0) {
            return false;
        }
        if (volume > maxVolume) {
            LuaTweakerLog.get().error(LogStage.SYSTEM,
                    operation + " rejected: volume " + volume + " exceeds platform cap " + maxVolume);
            return false;
        }
        return true;
    }

    private static long boxVolume(int x1, int y1, int z1, int x2, int y2, int z2) {
        long dx = (long) Math.abs(x2 - x1) + 1;
        long dy = (long) Math.abs(y2 - y1) + 1;
        long dz = (long) Math.abs(z2 - z1) + 1;
        return dx * dy * dz;
    }
}
