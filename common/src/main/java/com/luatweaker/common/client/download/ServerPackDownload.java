package com.luatweaker.common.client.download;

import com.luatweaker.core.serverpacks.BundleDownloader;
import com.luatweaker.core.serverpacks.ServerBundleInfo;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Consumer;

/**
 * Single-flight background downloader for server mod bundles.
 *
 * <p>One daemon task per bundle id at most: claiming the in-flight slot happens
 * synchronously before scheduling the async task so a second {@link #start} call
 * immediately reports "already running" without racing worker startup.</p>
 */
public final class ServerPackDownload {

    private static final Set<String> IN_FLIGHT = ConcurrentHashMap.newKeySet();

    private ServerPackDownload() {
    }

    /** Claims the in-flight slot for a bundle id; false when already held. */
    static boolean tryAcquire(@NotNull String bundleId) {
        return IN_FLIGHT.add(bundleId);
    }

    /** Releases the in-flight slot for a bundle id. */
    static void release(@NotNull String bundleId) {
        IN_FLIGHT.remove(bundleId);
    }

    /**
     * Downloads in the background, verifying before storing (see
     * {@link BundleDownloader}). Never blocks the calling thread.
     */
    public static void start(@NotNull ServerBundleInfo bundle, @NotNull Path serverDir,
            @NotNull BundleDownloader.Fetcher fetcher, @NotNull Consumer<String> sink) {
        if (!tryAcquire(bundle.bundleId())) {
            sink.accept("Download for '" + bundle.label() + "' is already running.");
            return;
        }
        try {
            CompletableFuture.runAsync(() -> runAcquiredDownload(bundle, serverDir, fetcher, sink))
                    .exceptionally(error -> {
                        sink.accept("Download failed for '" + bundle.label() + "': "
                                + error.getMessage());
                        return null;
                    });
        } catch (RejectedExecutionException e) {
            release(bundle.bundleId());
            sink.accept("Download failed for '" + bundle.label() + "': " + e.getMessage());
        }
    }

    private static void runAcquiredDownload(@NotNull ServerBundleInfo bundle,
            @NotNull Path serverDir, @NotNull BundleDownloader.Fetcher fetcher,
            @NotNull Consumer<String> sink) {
        try {
            BundleDownloader.Outcome outcome = BundleDownloader.download(bundle, serverDir, fetcher);
            if (outcome.fresh()) {
                sink.accept("Downloaded server mod pack '" + bundle.label() + "' to "
                        + outcome.file() + ". It is NOT loaded: review it, then restart to use it.");
            } else {
                sink.accept("Server mod pack '" + bundle.label() + "' is already downloaded at "
                        + outcome.file() + ".");
            }
        } catch (IOException | IllegalStateException e) {
            sink.accept("Download failed for '" + bundle.label() + "': " + e.getMessage());
        } finally {
            release(bundle.bundleId());
        }
    }
}
