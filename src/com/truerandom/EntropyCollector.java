package com.truerandom;

import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Thread-safe cryptographic entropy pool that continuously absorbs system timing jitter,
 * memory/thread state, and optional UI interaction entropy (mouse coordinates and click timing)
 * using SHA-512 state compression.
 */
public final class EntropyCollector {
    private static final int POOL_BYTES = 64; // SHA-512 digest size

    private final byte[] pool = new byte[POOL_BYTES];
    private final byte[] longScratch = new byte[32];
    private final MessageDigest md = sha512();
    private final AtomicLong eventCount = new AtomicLong(0);
    private final AtomicLong uiSampleCount = new AtomicLong(0);
    private final Object lock = new Object();

    public EntropyCollector(SecureRandom initialSeedSource) {
        byte[] seed = new byte[POOL_BYTES];
        initialSeedSource.nextBytes(seed);
        synchronized (lock) {
            System.arraycopy(seed, 0, pool, 0, POOL_BYTES);
            mixSystemJitterLocked(0L, 0L, 0);
        }
    }

    /**
     * Feeds pointer coordinates and micro-timing jitter into the pool.
     */
    public void addPointerSample(int x, int y, int eventTypeTag) {
        long nano = System.nanoTime();
        synchronized (lock) {
            mixSystemJitterLocked(nano, ((long) x << 32) | (y & 0xFFFFFFFFL), eventTypeTag);
        }
        uiSampleCount.incrementAndGet();
    }

    /**
     * Feeds ambient system timing and memory jitter into the pool.
     */
    public void addTimingSample() {
        long nano = System.nanoTime();
        synchronized (lock) {
            mixSystemJitterLocked(nano, Runtime.getRuntime().freeMemory(), 1);
        }
    }

    /**
     * Extracts 64 whitened bytes from the pool while advancing the internal state
     * so extracted bytes never expose future or past pool contents.
     */
    public byte[] extractAndAdvance() {
        long nano = System.nanoTime();
        long freeMem = Runtime.getRuntime().freeMemory();
        long seq = eventCount.incrementAndGet();

        synchronized (lock) {
            md.reset();
            md.update(pool);
            putFourLongs(nano, freeMem, seq, Thread.currentThread().threadId());
            md.update(longScratch);
            byte[] output = md.digest();

            // Forward-secure state update with domain separation byte 0xA5
            md.reset();
            md.update((byte) 0xA5);
            md.update(pool);
            md.update(output);
            byte[] nextState = md.digest();
            System.arraycopy(nextState, 0, pool, 0, POOL_BYTES);

            return output;
        }
    }

    public long getTotalSamples() {
        return eventCount.get();
    }

    public long getUiSamples() {
        return uiSampleCount.get();
    }

    private void mixSystemJitterLocked(long primary, long secondary, int tag) {
        long seq = eventCount.incrementAndGet();
        md.reset();
        md.update((byte) (tag & 0xFF));
        md.update(pool);
        putFourLongs(primary, secondary, seq, Runtime.getRuntime().freeMemory());
        md.update(longScratch);
        byte[] mixed = md.digest();
        System.arraycopy(mixed, 0, pool, 0, POOL_BYTES);
    }

    private void putFourLongs(long a, long b, long c, long d) {
        ByteBuffer.wrap(longScratch).putLong(a).putLong(b).putLong(c).putLong(d);
    }

    private static MessageDigest sha512() {
        try {
            return MessageDigest.getInstance("SHA-512");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-512 unavailable in JVM", e);
        }
    }
}
