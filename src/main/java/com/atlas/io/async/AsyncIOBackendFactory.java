package com.atlas.io.async;

import com.atlas.config.AtlasConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class AsyncIOBackendFactory {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/IOBackend");

    private AsyncIOBackendFactory() {
    }

    public static AsyncIOBackend create(AtlasConfig config) {
        String backend = config.asyncBackend;
        int ioThreads = config.ioThreads;

        if ("auto".equals(backend)) {
            return selectBestBackend(ioThreads);
        }

        return switch (backend) {
            case "nio2" -> {
                LOGGER.info("Using NIO2 async I/O backend");
                yield new NIO2Backend(ioThreads);
            }
            case "sync" -> {
                LOGGER.info("Using synchronous I/O fallback");
                yield new SyncFallbackBackend(ioThreads);
            }
            default -> {
                LOGGER.warn("Unknown I/O backend '{}', falling back to NIO2", backend);
                yield new NIO2Backend(ioThreads);
            }
        };
    }

    private static AsyncIOBackend selectBestBackend(int ioThreads) {
        String os = System.getProperty("os.name", "").toLowerCase();

        if (os.contains("linux")) {
            LOGGER.info("Linux detected — using NIO2 backend (io_uring available in future)");
            return new NIO2Backend(ioThreads);
        }

        if (os.contains("windows")) {
            LOGGER.info("Windows detected — using NIO2 backend (IOCP)");
            return new NIO2Backend(ioThreads);
        }

        if (os.contains("mac")) {
            LOGGER.info("macOS detected — using NIO2 backend (kqueue)");
            return new NIO2Backend(ioThreads);
        }

        LOGGER.info("Unknown OS — using synchronous I/O fallback");
        return new SyncFallbackBackend(ioThreads);
    }
}
