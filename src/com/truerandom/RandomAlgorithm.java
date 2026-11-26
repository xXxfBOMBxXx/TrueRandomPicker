package com.truerandom;

/**
 * Supported random number generation algorithms, ordered from strongest
 * cryptographic/hybrid unpredictability to fast modern statistical PRNGs.
 */
public enum RandomAlgorithm {
    HYBRID_CSPRNG(
            "Hybrid CSPRNG + Entropy Mixer (Recommended)",
            "Combines Windows OS hardware/kernel CSPRNG (Windows-PRNG), NIST SP 800-90A DRBG (256-bit), "
                    + "L128X1024MixRandom, and live timing/pointer jitter mixed with SHA-512 + rejection sampling."
    ),
    WINDOWS_PRNG(
            "Windows OS CSPRNG (Windows-PRNG)",
            "Direct Microsoft CryptoAPI/CNG kernel & hardware entropy pool (SunMSCAPI Windows-PRNG)."
    ),
    NIST_DRBG(
            "NIST SP 800-90A DRBG (256-bit)",
            "Standardized cryptographic Deterministic Random Bit Generator seeded and reseeded from OS entropy."
    ),
    L128X1024_MIX(
            "L128X1024MixRandom (LXM 1152-bit)",
            "State-of-the-art Java LXM statistical PRNG (1152-bit state, period ~2^1024) seeded from Windows-PRNG."
    ),
    XOSHIRO_256_PP(
            "Xoshiro256PlusPlus (256-bit)",
            "High-speed 256-bit Xoshiro++ generator seeded from Windows-PRNG."
    );

    private final String displayName;
    private final String description;

    RandomAlgorithm(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getDescription() {
        return description;
    }

    @Override
    public String toString() {
        return displayName;
    }

    public static RandomAlgorithm fromCliName(String raw) {
        if (raw == null || raw.isBlank()) {
            return HYBRID_CSPRNG;
        }
        String norm = raw.trim().toUpperCase().replace('-', '_');
        return switch (norm) {
            case "HYBRID", "HYBRID_CSPRNG", "DEFAULT" -> HYBRID_CSPRNG;
            case "WINDOWS", "WINDOWS_PRNG", "WIN", "OS" -> WINDOWS_PRNG;
            case "DRBG", "NIST_DRBG", "NIST" -> NIST_DRBG;
            case "LXM", "L128X1024", "L128X1024_MIX", "L128X1024MIXRANDOM" -> L128X1024_MIX;
            case "XOSHIRO", "XOSHIRO256", "XOSHIRO_256_PP", "XOSHIRO256PLUSPLUS" -> XOSHIRO_256_PP;
            default -> throw new IllegalArgumentException("Unknown algorithm: " + raw);
        };
    }
}
