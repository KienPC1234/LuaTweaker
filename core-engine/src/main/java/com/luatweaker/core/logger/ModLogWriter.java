package com.luatweaker.core.logger;

import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;

/** Buffered per-mod log writer kept open across lines and closed by {@link ModLogSink}. */
final class ModLogWriter {

    private final PrintWriter writer;

    ModLogWriter(File file) throws IOException {
        this.writer = new PrintWriter(Files.newBufferedWriter(file.toPath(), StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.APPEND));
    }

    void writeLine(String line) {
        writer.println(line);
        writer.flush();
    }

    void close() {
        writer.close();
    }
}
