package com.luatweaker.api.vm;

public interface ILuaValue {
    String asString();
    int asInt();
    /** Exact 64-bit conversion for Lua integers; defaults to the double path for foreign values. */
    default long asLong() {
        return (long) asDouble();
    }
    double asDouble();
    boolean asBoolean();
    boolean isNil();
    boolean isTable();
    boolean isFunction();
    boolean isNumber();
    boolean isString();
    default boolean isBoolean() { return false; }
    default boolean isUserdata() { return false; }
    ILuaTable asTable();
    Object toJavaObject();
}
