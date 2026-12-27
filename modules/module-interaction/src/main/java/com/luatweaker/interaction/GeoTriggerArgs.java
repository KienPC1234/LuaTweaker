package com.luatweaker.interaction;

import com.luatweaker.api.vm.ILuaValue;
import com.luatweaker.core.bind.LuaBinder;
import org.jetbrains.annotations.Nullable;

/** Shared optional playback argument parsing for geo animation bindings. */
record GeoTriggerArgs(String animName, String controller, double speed, boolean loop, double transition) {

    static @Nullable GeoTriggerArgs parse(ILuaValue[] args, int animIndex) {
        int off = LuaBinder.getOffset(args);
        if (!InteractionBindingSupport.hasMinArgs(args, off, animIndex + 1)) {
            return null;
        }
        int base = off + animIndex;
        String animName = args[base].asString();
        String controller = InteractionBindingSupport.hasMinArgs(args, base, 2) && !args[base + 1].isNil()
                ? args[base + 1].asString() : InteractionBindingSupport.CTRL_DEFAULT;
        double speed = InteractionBindingSupport.hasMinArgs(args, base, 3) ? args[base + 2].asDouble() : 1.0;
        boolean loop = InteractionBindingSupport.hasMinArgs(args, base, 4) && args[base + 3].asBoolean();
        double transition = InteractionBindingSupport.hasMinArgs(args, base, 5)
                ? args[base + 4].asDouble() : -1.0;
        return new GeoTriggerArgs(animName, controller, speed, loop, transition);
    }
}
