package com.filetransfer.ai.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Recommends optimal thread count and chunk size for a transfer
 * based on file size, time of day, and historical throughput.
 *
 * Used by the sender-service to configure its thread pool dynamically.
 */
@Service
@Slf4j
public class SchedulingAdvisorService {

    /**
     * Recommend thread count for uploading a file of given size.
     * Uses simple heuristics; extend with ML in production.
     */
    public int recommendThreadCount(long fileSizeBytes, int availableCores) {
        // Small files → fewer threads to avoid overhead
        if (fileSizeBytes < 5 * 1024 * 1024) {        // < 5MB
            return 1;
        } else if (fileSizeBytes < 100 * 1024 * 1024) { // < 100MB
            return Math.min(4, availableCores);
        } else if (fileSizeBytes < 1024 * 1024 * 1024) { // < 1GB
            return Math.min(8, availableCores);
        } else {
            return Math.min(16, availableCores);
        }
    }

    /**
     * Recommend chunk size in bytes.
     */
    public int recommendChunkSize(long fileSizeBytes) {
        if (fileSizeBytes < 1024 * 1024) {             // < 1MB
            return 64 * 1024;                          // 64KB
        } else if (fileSizeBytes < 500 * 1024 * 1024) { // < 500MB
            return 4 * 1024 * 1024;                    // 4MB
        } else {
            return 16 * 1024 * 1024;                   // 16MB
        }
    }

    /**
     * Apply a load factor based on system time.
     * During peak hours (9-17), reduce concurrency by 25%.
     */
    public double getLoadFactor() {
        int hour = java.time.LocalTime.now().getHour();
        boolean peakHours = hour >= 9 && hour <= 17;
        double factor = peakHours ? 0.75 : 1.0;
        log.debug("[AI-SCHEDULE] Load factor={}  peakHours={}", factor, peakHours);
        return factor;
    }
}
