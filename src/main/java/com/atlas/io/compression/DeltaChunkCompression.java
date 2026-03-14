package com.atlas.io.compression;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Arrays;
import java.util.concurrent.atomic.AtomicLong;

public final class DeltaChunkCompression {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/DeltaCompress");

    private static final double MAX_DELTA_RATIO = 0.5;

    private static final int MAX_DELTA_CHAIN = 16;

    private final AtomicLong totalDeltaBytes = new AtomicLong(0);
    private final AtomicLong totalFullBytes = new AtomicLong(0);
    private final AtomicLong deltaCount = new AtomicLong(0);
    private final AtomicLong fullSaveCount = new AtomicLong(0);

    public DeltaResult computeDelta(byte[] baseline, byte[] current, int deltaChainLength) {
        if (baseline == null || deltaChainLength >= MAX_DELTA_CHAIN) {
            fullSaveCount.incrementAndGet();
            totalFullBytes.addAndGet(current.length);
            return DeltaResult.fullSave(current);
        }

        byte[] delta = xorDelta(baseline, current);
        int nonZeroBytes = countNonZero(delta);

        double ratio = (double) nonZeroBytes / current.length;

        if (ratio > MAX_DELTA_RATIO) {
             
            fullSaveCount.incrementAndGet();
            totalFullBytes.addAndGet(current.length);
            LOGGER.debug("Delta ratio {:.1f}% exceeds threshold — saving full baseline", ratio * 100);
            return DeltaResult.fullSave(current);
        }

        byte[] compactDelta = compactDelta(delta);
        deltaCount.incrementAndGet();
        totalDeltaBytes.addAndGet(compactDelta.length);

        LOGGER.debug("Delta: {} → {} bytes ({:.1f}% of full)",
                current.length, compactDelta.length, (double) compactDelta.length / current.length * 100);

        return DeltaResult.delta(compactDelta, deltaChainLength + 1);
    }

    public byte[] applyDelta(byte[] baseline, byte[] compactDelta) {
        byte[] delta = expandDelta(compactDelta, baseline.length);
        byte[] result = new byte[baseline.length];
        for (int i = 0; i < baseline.length; i++) {
            result[i] = (byte) (baseline[i] ^ delta[i]);
        }
        return result;
    }

    private static byte[] xorDelta(byte[] baseline, byte[] current) {
        int len = Math.max(baseline.length, current.length);
        byte[] delta = new byte[len];
        int commonLen = Math.min(baseline.length, current.length);

        for (int i = 0; i < commonLen; i++) {
            delta[i] = (byte) (baseline[i] ^ current[i]);
        }
         
        if (current.length > baseline.length) {
            System.arraycopy(current, baseline.length, delta, baseline.length,
                    current.length - baseline.length);
        }
        return delta;
    }

    private static int countNonZero(byte[] data) {
        int count = 0;
        for (byte b : data) {
            if (b != 0) count++;
        }
        return count;
    }

    private static byte[] compactDelta(byte[] delta) {
         
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream(delta.length / 2);
        int pos = 0;

        while (pos < delta.length) {
            if (delta[pos] == 0) {
                 
                int runStart = pos;
                while (pos < delta.length && delta[pos] == 0 && (pos - runStart) < 65535) {
                    pos++;
                }
                int runLen = pos - runStart;
                out.write(0);  
                out.write((runLen >> 8) & 0xFF);
                out.write(runLen & 0xFF);
            } else {
                 
                int runStart = pos;
                while (pos < delta.length && delta[pos] != 0 && (pos - runStart) < 65535) {
                    pos++;
                }
                int runLen = pos - runStart;
                out.write(1);  
                out.write((runLen >> 8) & 0xFF);
                out.write(runLen & 0xFF);
                out.write(delta, runStart, runLen);
            }
        }

        return out.toByteArray();
    }

    private static byte[] expandDelta(byte[] compact, int fullLength) {
        byte[] delta = new byte[fullLength];
        int srcPos = 0;
        int dstPos = 0;

        while (srcPos < compact.length && dstPos < fullLength) {
            int type = compact[srcPos++] & 0xFF;
            int len = ((compact[srcPos++] & 0xFF) << 8) | (compact[srcPos++] & 0xFF);

            if (type == 0) {
                 
                dstPos += len;
            } else {
                 
                int copyLen = Math.min(len, fullLength - dstPos);
                System.arraycopy(compact, srcPos, delta, dstPos, copyLen);
                srcPos += len;
                dstPos += copyLen;
            }
        }

        return delta;
    }

    public long totalDeltaBytes() { return totalDeltaBytes.get(); }
    public long totalFullBytes() { return totalFullBytes.get(); }
    public long deltaCount() { return deltaCount.get(); }
    public long fullSaveCount() { return fullSaveCount.get(); }

    public double compressionRatio() {
        long total = totalDeltaBytes.get() + totalFullBytes.get();
        return total == 0 ? 1.0 : (double) totalDeltaBytes.get() / total;
    }

    public record DeltaResult(byte[] data, boolean isDelta, int chainLength) {
        static DeltaResult fullSave(byte[] data) {
            return new DeltaResult(data, false, 0);
        }

        static DeltaResult delta(byte[] data, int chainLength) {
            return new DeltaResult(data, true, chainLength);
        }
    }
}
