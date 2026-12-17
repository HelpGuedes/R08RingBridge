package com.r08.ringbridge;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** The event log on disk (oldest line first), written in the background. */
final class EventFile {
    private static final long MAX_BYTES = 64 * 1024;

    private final File file;
    private final ExecutorService writer = Executors.newSingleThreadExecutor();

    EventFile(File file) {
        this.file = file;
    }

    /** The last lines, oldest first. */
    List<String> read(int max) {
        List<String> lines = new ArrayList<>();
        try (BufferedReader in = new BufferedReader(
                new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            for (String line; (line = in.readLine()) != null; ) lines.add(line);
        } catch (IOException e) {
            return lines; // first start
        }
        List<String> last = new ArrayList<>(lines.subList(Math.max(0, lines.size() - max), lines.size()));
        if (file.length() > MAX_BYTES) write(join(last), false);
        return last;
    }

    void append(String line) {
        writer.execute(() -> write(line.replace('\n', ' ') + "\n", true));
    }

    /** Waits briefly until everything is written; for use right before the app dies. */
    void flush() {
        writer.shutdown();
        try {
            writer.awaitTermination(1, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
        }
    }

    private void write(String text, boolean append) {
        try (Writer out = new OutputStreamWriter(new FileOutputStream(file, append), StandardCharsets.UTF_8)) {
            out.write(text);
        } catch (IOException ignored) {
        }
    }

    private static String join(List<String> lines) {
        StringBuilder b = new StringBuilder();
        for (String l : lines) b.append(l).append('\n');
        return b.toString();
    }
}
