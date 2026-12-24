package com.luatweaker.content;

import com.luatweaker.api.vm.ILuaFunction;
import com.luatweaker.api.vm.ILuaTable;

/** Small shared method-binding helpers for content builders. */
final class ContentBuilderMethods {

    private ContentBuilderMethods() {
    }

    /** Binds both {@code register} and {@code Register} to the builder's finalize action. */
    static void bindRegister(ILuaTable table, Runnable register) {
        ILuaFunction fn = args -> {
            register.run();
            return table;
        };
        table.rawset("Register", fn);
        table.rawset("register", fn);
    }
}
