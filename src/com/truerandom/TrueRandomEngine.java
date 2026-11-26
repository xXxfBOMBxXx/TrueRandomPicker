package com.truerandom;

import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.security.DrbgParameters;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;
import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;

/**
 * Cryptographically strong, mathematically unbiased random number generator.
 * Uses exact bit-length masking with rejection sampling so every integer in [min, max]
 * has an identical probability of 1 / (max - min + 1) with zero modulo bias.
 */
public final class TrueRandomEngine {

    public record PickBatchResult(
            List<BigInteger> numbers,
            BigInteger min,
            BigInteger max,
            boolean unique,
            RandomAlgorithm algorithm,
            long totalRejectionAttempts,
            long elapsedNanos
    ) {}

    private final SecureRandom windowsPrng;
    private final SecureRandom drbgPrng;
    private final RandomGenerator lxmGenerator;
    private final RandomGenerator xoshiroGenerator;
    private final EntropyCollector entropyCollector;
    private final AtomicLong drawCounter = new AtomicLong(0);
    private final Object hybridLock = new Object();
    private final Object lxmLock = new Object();
    private final Object xoshiroLock = new Object();

    // Forward-secure 64-byte hybrid output buffer and scratch blocks (guarded by hybridLock)
    private final MessageDigest hybridSha512 = sha512();
    private final byte[] hybridBuffer = new byte[64];
    private int hybridPos = hybridBuffer.length;
    private final byte[] winBlock = new byte[64];
    private final byte[] drbgBlock = new byte[64];
    private final byte[] lxmBlock = new byte[32];
    private final byte[] winWhitener = new byte[64];
    private final byte[] metaScratch = new byte[16];

    public TrueRandomEngine() {
        this.windowsPrng = createWindowsPrng();
        this.entropyCollector = new EntropyCollector(this.windowsPrng);
        this.drbgPrng = createDrbgPrng(this.windowsPrng);
        this.lxmGenerator = createSeededGenerator("L128X1024MixRandom", 144, this.windowsPrng);
        this.xoshiroGenerator = createSeededGenerator("Xoshiro256PlusPlus", 32, this.windowsPrng);
    }

    public EntropyCollector getEntropyCollector() {
        return entropyCollector;
    }

    /**
     * Picks one uniformly distributed integer in [min, max] inclusive.
     */
    public PickBatchResult pickOne(BigInteger min, BigInteger max, RandomAlgorithm algorithm) {
        return pickMany(min, max, 1, false, algorithm);
    }

    /**
     * Picks {@code count} integers uniformly from [min, max] inclusive.
     * When {@code unique} is true, uses sparse Fisher-Yates partial shuffling
     * in O(count) time and O(count) space, guaranteeing zero bias and zero collisions
     * even across huge ranges or full-range permutations (e.g., 40 unique out of 1..40).
     */
    public PickBatchResult pickMany(
            BigInteger min,
            BigInteger max,
            int count,
            boolean unique,
            RandomAlgorithm algorithm
    ) {
        Objects.requireNonNull(min, "min must not be null");
        Objects.requireNonNull(max, "max must not be null");
        Objects.requireNonNull(algorithm, "algorithm must not be null");

        if (min.compareTo(max) > 0) {
            throw new IllegalArgumentException("Minimum (" + min + ") must be <= Maximum (" + max + ").");
        }
        if (count < 1) {
            throw new IllegalArgumentException("Count must be at least 1.");
        }

        BigInteger span = max.subtract(min).add(BigInteger.ONE);
        if (unique && BigInteger.valueOf(count).compareTo(span) > 0) {
            throw new IllegalArgumentException(
                    "Cannot pick " + count + " unique numbers from a range of size " + span + "."
            );
        }

        entropyCollector.addTimingSample();
        if (algorithm == RandomAlgorithm.HYBRID_CSPRNG) {
            // Ensure each new user pick request draws fresh live entropy
            synchronized (hybridLock) {
                java.util.Arrays.fill(hybridBuffer, (byte) 0);
                hybridPos = hybridBuffer.length;
            }
        }
        long startNanos = System.nanoTime();
        long[] attemptsCounter = new long[1];
        List<BigInteger> results = new ArrayList<>(count);

        if (!unique) {
            for (int i = 0; i < count; i++) {
                BigInteger offset = sampleUniformOffset(span, algorithm, attemptsCounter);
                results.add(min.add(offset));
            }
        } else {
            // Sparse Fisher-Yates partial shuffle over virtual array [0, span - 1]
            Map<BigInteger, BigInteger> swapped = new HashMap<>(count * 2);
            for (int i = 0; i < count; i++) {
                BigInteger idxI = BigInteger.valueOf(i);
                BigInteger remaining = span.subtract(idxI);
                BigInteger step = sampleUniformOffset(remaining, algorithm, attemptsCounter);
                BigInteger j = idxI.add(step);

                BigInteger valJ = swapped.getOrDefault(j, j);
                BigInteger valI = swapped.getOrDefault(idxI, idxI);
                swapped.put(j, valI);

                results.add(min.add(valJ));
            }
        }

        long elapsed = System.nanoTime() - startNanos;
        return new PickBatchResult(
                List.copyOf(results),
                min,
                max,
                unique,
                algorithm,
                attemptsCounter[0],
                elapsed
        );
    }

    /**
     * Unbiased rejection sampler returning an integer uniformly distributed in [0, span - 1].
     */
    BigInteger sampleUniformOffset(BigInteger span, RandomAlgorithm algorithm, long[] attemptsCounter) {
        if (span.compareTo(BigInteger.ONE) <= 0) {
            attemptsCounter[0]++;
            return BigInteger.ZERO;
        }

        int bitLength = span.subtract(BigInteger.ONE).bitLength();
        int byteCount = (bitLength + 7) >>> 3;
        int excessTopBits = (byteCount * 8) - bitLength;
        int topByteMask = 0xFF >>> excessTopBits;

        byte[] buffer = new byte[byteCount];
        while (true) {
            attemptsCounter[0]++;
            fillRandomBytes(buffer, algorithm);
            buffer[0] = (byte) (buffer[0] & topByteMask);
            BigInteger candidate = new BigInteger(1, buffer);
            if (candidate.compareTo(span) < 0) {
                return candidate;
            }
        }
    }

    public void fillRandomBytes(byte[] dest, RandomAlgorithm algorithm) {
        switch (algorithm) {
            case HYBRID_CSPRNG -> fillHybridBytes(dest);
            case WINDOWS_PRNG -> windowsPrng.nextBytes(dest);
            case NIST_DRBG -> drbgPrng.nextBytes(dest);
            case L128X1024_MIX -> {
                synchronized (lxmLock) {
                    lxmGenerator.nextBytes(dest);
                }
            }
            case XOSHIRO_256_PP -> {
                synchronized (xoshiroLock) {
                    xoshiroGenerator.nextBytes(dest);
                }
            }
        }
    }

    private void fillHybridBytes(byte[] dest) {
        synchronized (hybridLock) {
            int offset = 0;
            while (offset < dest.length) {
                if (hybridPos >= hybridBuffer.length) {
                    refillHybridBufferLocked();
                }
                int avail = hybridBuffer.length - hybridPos;
                int toCopy = Math.min(avail, dest.length - offset);
                System.arraycopy(hybridBuffer, hybridPos, dest, offset, toCopy);
                // Zero consumed bytes immediately for forward secrecy
                java.util.Arrays.fill(hybridBuffer, hybridPos, hybridPos + toCopy, (byte) 0);
                hybridPos += toCopy;
                offset += toCopy;
            }
        }
    }

    private void refillHybridBufferLocked() {
        windowsPrng.nextBytes(winBlock);
        drbgPrng.nextBytes(drbgBlock);
        synchronized (lxmLock) {
            lxmGenerator.nextBytes(lxmBlock);
        }
        byte[] poolBlock = entropyCollector.extractAndAdvance();
        long seq = drawCounter.incrementAndGet();

        hybridSha512.reset();
        hybridSha512.update(winBlock);
        hybridSha512.update(drbgBlock);
        hybridSha512.update(lxmBlock);
        hybridSha512.update(poolBlock);
        ByteBuffer.wrap(metaScratch).putLong(seq).putLong(System.nanoTime());
        hybridSha512.update(metaScratch);
        byte[] digest = hybridSha512.digest();

        // Second independent OS CSPRNG XOR layer ensures full OS min-entropy
        windowsPrng.nextBytes(winWhitener);
        for (int i = 0; i < hybridBuffer.length; i++) {
            hybridBuffer[i] = (byte) (digest[i] ^ winWhitener[i]);
        }
        hybridPos = 0;
    }

    private static SecureRandom createWindowsPrng() {
        try {
            return SecureRandom.getInstance("Windows-PRNG");
        } catch (NoSuchAlgorithmException ignored) {
            try {
                return SecureRandom.getInstanceStrong();
            } catch (NoSuchAlgorithmException e) {
                return new SecureRandom();
            }
        }
    }

    private static SecureRandom createDrbgPrng(SecureRandom seeder) {
        byte[] personalization = seeder.generateSeed(32);
        try {
            return SecureRandom.getInstance(
                    "DRBG",
                    DrbgParameters.instantiation(
                            256,
                            DrbgParameters.Capability.RESEED_ONLY,
                            personalization
                    )
            );
        } catch (NoSuchAlgorithmException | IllegalArgumentException ignored) {
            return new SecureRandom();
        }
    }

    private static RandomGenerator createSeededGenerator(String name, int seedBytes, SecureRandom seeder) {
        byte[] seed = new byte[seedBytes];
        seeder.nextBytes(seed);
        return RandomGeneratorFactory.of(name).create(seed);
    }

    private static MessageDigest sha512() {
        try {
            return MessageDigest.getInstance("SHA-512");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-512 unavailable in JVM", e);
        }
    }
}
