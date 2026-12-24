package com.luatweaker.command;

import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import com.luatweaker.api.vm.ILuaTable;
import com.luatweaker.api.vm.ILuaValue;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static com.luatweaker.command.CommandDefinitionParser.BY_MOD_INFIX;
import static com.luatweaker.command.CommandDefinitionParser.REGISTER_PREFIX;

/** Parses and validates the optional {@code Aliases} table of a command definition. */
final class CommandAliasParser {

    private CommandAliasParser() {}

    /**
     * Parses the optional {@code Aliases} table: list of valid paths, deduplicated,
     * never equal to the primary name. Empty Optional means malformed aliases (the
     * registration is rejected); an absent field yields an empty list.
     */
    static @NotNull Optional<List<String>> parseAliases(
            @NotNull String modId,
            @NotNull String name,
            @NotNull ILuaTable definition
    ) {
        ILuaValue aliasesVal = definition.rawget("Aliases");
        if (aliasesVal == null || aliasesVal.isNil()) {
            aliasesVal = definition.rawget("aliases");
        }
        if (aliasesVal == null || aliasesVal.isNil()) {
            return Optional.of(List.of());
        }
        if (!aliasesVal.isTable()) {
            LuaTweakerLog.get().error(LogStage.COMMAND,
                    REGISTER_PREFIX + name + BY_MOD_INFIX + modId + "': 'Aliases' must be a table of strings.");
            return Optional.empty();
        }

        Set<String> aliases = new LinkedHashSet<>();
        ILuaTable aliasesTable = aliasesVal.asTable();
        int count = aliasesTable.length();
        if (count == 0) {
            return Optional.of(List.of());
        }
        for (int i = 1; i <= count; i++) {
            if (!validateAliasEntry(aliasesTable, modId, name, i, aliases)) {
                return Optional.empty();
            }
        }
        return Optional.of(List.copyOf(aliases));
    }

    private static boolean validateAliasEntry(@NotNull ILuaTable aliasesTable, @NotNull String modId,
                                              @NotNull String name, int index, Set<String> aliases) {
        String aliasPath = readAliasPath(aliasesTable, modId, name, index);
        if (aliasPath == null) {
            return false;
        }
        if (aliasPath.equals(name) || aliases.contains(aliasPath)) {
            return true;
        }
        if (CommandPathValidator.pathsConflict(aliasPath, name)) {
            LuaTweakerLog.get().error(LogStage.COMMAND,
                    REGISTER_PREFIX + name + BY_MOD_INFIX + modId + "': alias '" + aliasPath
                            + "' conflicts with the command path.");
            return false;
        }
        String conflictingAlias = findConflictingAlias(aliasPath, aliases);
        if (conflictingAlias != null) {
            LuaTweakerLog.get().error(LogStage.COMMAND,
                    REGISTER_PREFIX + name + BY_MOD_INFIX + modId + "': aliases '" + conflictingAlias
                            + "' and '" + aliasPath + "' conflict with each other.");
            return false;
        }
        aliases.add(aliasPath);
        return true;
    }

    private static @Nullable String readAliasPath(@NotNull ILuaTable aliasesTable, @NotNull String modId,
                                                  @NotNull String name, int index) {
        ILuaValue entryVal = aliasesTable.rawget(index);
        Object entry = entryVal == null ? null : entryVal.toJavaObject();
        if (!(entry instanceof String aliasPath) || !CommandPathValidator.isValidPath(aliasPath)) {
            LuaTweakerLog.get().error(LogStage.COMMAND,
                    REGISTER_PREFIX + name + BY_MOD_INFIX + modId + "': alias #" + index
                            + " is not a valid command path.");
            return null;
        }
        if (CommandPathValidator.isReservedPath(aliasPath)) {
            LuaTweakerLog.get().error(LogStage.COMMAND,
                    REGISTER_PREFIX + name + BY_MOD_INFIX + modId + "': alias '" + aliasPath + "' is reserved.");
            return null;
        }
        return aliasPath;
    }

    private static @Nullable String findConflictingAlias(@NotNull String aliasPath, @NotNull Set<String> aliases) {
        for (String existing : aliases) {
            if (CommandPathValidator.pathsConflict(aliasPath, existing)) {
                return existing;
            }
        }
        return null;
    }
}
