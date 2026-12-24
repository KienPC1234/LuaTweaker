package com.luatweaker.core.logger;

import com.luatweaker.core.mod.LuaModPathSecurity;

import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Per-LuaMod dedicated log files ({@code logs/luatweaker/mods/<modId>.log}).
 *
 * <p>One buffered writer per mod is kept open (closed on re-init, engine reload and logger
 * shutdown) so a chatty {@code print} does not open/close the file for every line. A
 * ReentrantLock serializes access so concurrent render/server threads cannot interleave.</p>
 */
final class ModLogSink {
    private ModLogSink() {}

    private static final DateTimeFormatter HEADER_DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final String MODS_LOG_DIR = "logs/luatweaker/mods";
    private static final String HEADER_RULE = "=".repeat(72);
    private static final ReentrantLock LOCK = new ReentrantLock();
    private static final Map<String, ModLogWriter> WRITERS = new ConcurrentHashMap<>();

    /** Creates (truncates) the dedicated log for one mod, writing a dated header. */
    static void init(String modId) {
        if (modId == null || modId.isBlank()) {
            return;
        }
        String safeModId = LuaModPathSecurity.validateModId(modId);
        LOCK.lock();
        try {
            closeWriter(safeModId);
            writeHeader(logFile(safeModId), safeModId);
        } finally {
            LOCK.unlock();
        }
    }

    private static void writeHeader(File modLogFile, String safeModId) {
        try (PrintWriter writer = new PrintWriter(
                Files.newBufferedWriter(modLogFile.toPath(), StandardCharsets.UTF_8))) {
            writer.println(HEADER_RULE);
            writer.println("  LuaMod Dedicated Log: " + safeModId + " - "
                + HEADER_DATE_FORMAT.format(LocalDateTime.now()));
            writer.println(HEADER_RULE);
        } catch (IOException e) {
            LogLineFormatter.reportWriteFailure("AsyncFileLogger error", e);
        }
    }

    /** Appends one timestamped line to the mod's log. */
    static void append(String modId, String level, String message) {
        if (modId == null || modId.isBlank()) {
            return;
        }
        String safeModId = LuaModPathSecurity.validateModId(modId);
        String line = TIME_FORMAT.format(LocalDateTime.now()) + " [" + level.trim() + "] "
                + (message != null ? message : "");
        LOCK.lock();
        try {
            ModLogWriter writer = WRITERS.get(safeModId);
            if (writer == null) {
                writer = openWriter(safeModId);
                if (writer == null) {
                    return;
                }
                WRITERS.put(safeModId, writer);
            }
            writer.writeLine(line);
        } finally {
            LOCK.unlock();
        }
    }

    /** Closes every open per-mod writer (engine reload/log shutdown). */
    static void closeAll() {
        LOCK.lock();
        try {
            for (ModLogWriter writer : WRITERS.values()) {
                writer.close();
            }
            WRITERS.clear();
        } finally {
            LOCK.unlock();
        }
    }

    private static void closeWriter(String safeModId) {
        ModLogWriter writer = WRITERS.remove(safeModId);
        if (writer != null) {
            writer.close();
        }
    }

    private static ModLogWriter openWriter(String safeModId) {
        try {
            return new ModLogWriter(logFile(safeModId));
        } catch (IOException e) {
            LogLineFormatter.reportWriteFailure("AsyncFileLogger error", e);
            return null;
        }
    }

    private static File logFile(String safeModId) {
        File modsLogDir = new File(MODS_LOG_DIR);
        if (!modsLogDir.exists()) {
            modsLogDir.mkdirs();
        }
        Path modLogPath = LuaModPathSecurity.resolveContained(modsLogDir.toPath(), safeModId + ".log");
        return modLogPath.toFile();
    }
}
