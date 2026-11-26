package com.truerandom;

import javax.swing.SwingUtilities;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Entry point supporting both the Windows Desktop GUI (default when double-clicked)
 * and CLI/verification flags for automation or statistical testing.
 */
public final class Main {

    public static void main(String[] args) {
        if (args.length == 0) {
            launchGui();
            return;
        }

        BigInteger min = BigInteger.ONE;
        BigInteger max = BigInteger.valueOf(40);
        int count = 1;
        boolean unique = false;
        boolean sort = false;
        boolean forceGui = false;
        boolean verify = false;
        RandomAlgorithm algo = RandomAlgorithm.HYBRID_CSPRNG;

        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            switch (arg) {
                case "--gui" -> forceGui = true;
                case "--cli" -> forceGui = false;
                case "--unique" -> unique = true;
                case "--sort" -> sort = true;
                case "--verify" -> verify = true;
                case "--help", "-h" -> {
                    printHelp();
                    return;
                }
                case "--min" -> min = new BigInteger(requireArg(args, ++i, "--min"));
                case "--max" -> max = new BigInteger(requireArg(args, ++i, "--max"));
                case "--count" -> count = Integer.parseInt(requireArg(args, ++i, "--count"));
                case "--algo" -> algo = RandomAlgorithm.fromCliName(requireArg(args, ++i, "--algo"));
                default -> {
                    System.err.println("Unknown option: " + arg);
                    printHelp();
                    System.exit(2);
                }
            }
        }

        if (forceGui) {
            launchGui();
            return;
        }

        TrueRandomEngine engine = new TrueRandomEngine();

        if (verify) {
            runSelfVerification(engine);
            return;
        }

        TrueRandomEngine.PickBatchResult result = engine.pickMany(min, max, count, unique, algo);
        List<BigInteger> numbers = new ArrayList<>(result.numbers());
        if (sort && numbers.size() > 1) {
            Collections.sort(numbers);
        }

        for (int i = 0; i < numbers.size(); i++) {
            if (i > 0) {
                System.out.print(" ");
            }
            System.out.print(numbers.get(i));
        }
        System.out.println();
    }

    private static void launchGui() {
        TrueRandomEngine engine = new TrueRandomEngine();
        SwingUtilities.invokeLater(() -> {
            PickerFrame frame = new PickerFrame(engine);
            frame.setVisible(true);
        });
    }

    private static String requireArg(String[] args, int index, String flag) {
        if (index >= args.length) {
            throw new IllegalArgumentException("Missing value after " + flag);
        }
        return args[index];
    }

    private static void printHelp() {
        System.out.println("""
                TrueRandom Picker
                Usage:
                  (no arguments)            Launch Windows Desktop GUI
                  --min <N>                 Minimum integer inclusive (default: 1)
                  --max <N>                 Maximum integer inclusive (default: 40)
                  --count <K>               Number of values to pick (default: 1)
                  --unique                  Ensure all picked numbers are distinct
                  --sort                    Sort picked numbers ascending
                  --algo <NAME>             HYBRID | WINDOWS | DRBG | LXM | XOSHIRO
                  --verify                  Run statistical uniformity & edge-case tests
                  --gui                     Force launching GUI
                  --help                    Show this help message
                """);
    }

    private static void runSelfVerification(TrueRandomEngine engine) {
        System.out.println("Running TrueRandomEngine verification suite...");

        // 1. Test every algorithm produces valid in-bounds values across 1..40, negative, single-value, and huge ranges
        for (RandomAlgorithm algo : RandomAlgorithm.values()) {
            for (int i = 0; i < 200; i++) {
                BigInteger v = engine.pickOne(BigInteger.ONE, BigInteger.valueOf(40), algo).numbers().getFirst();
                if (v.intValue() < 1 || v.intValue() > 40) {
                    throw new AssertionError("Out of bounds [1,40]: " + v + " for " + algo);
                }
            }
            BigInteger single = engine.pickOne(BigInteger.valueOf(17), BigInteger.valueOf(17), algo).numbers().getFirst();
            if (!single.equals(BigInteger.valueOf(17))) {
                throw new AssertionError("Single-element range failed: " + single);
            }
            BigInteger neg = engine.pickOne(BigInteger.valueOf(-50), BigInteger.valueOf(-10), algo).numbers().getFirst();
            if (neg.intValue() < -50 || neg.intValue() > -10) {
                throw new AssertionError("Negative range failed: " + neg);
            }
            BigInteger bigMin = new BigInteger("1000000000000000000000000000000");
            BigInteger bigMax = new BigInteger("1000000000000000000000000000999");
            BigInteger bigVal = engine.pickOne(bigMin, bigMax, algo).numbers().getFirst();
            if (bigVal.compareTo(bigMin) < 0 || bigVal.compareTo(bigMax) > 0) {
                throw new AssertionError("BigInteger range failed: " + bigVal);
            }
            System.out.println("  [PASS] Bounds & BigInteger checks for " + algo.name());
        }

        // 2. Test full-permutation unique pick (40 unique numbers from 1..40)
        List<BigInteger> perm = engine.pickMany(
                BigInteger.ONE, BigInteger.valueOf(40), 40, true, RandomAlgorithm.HYBRID_CSPRNG
        ).numbers();
        Set<BigInteger> uniqueSet = new HashSet<>(perm);
        if (perm.size() != 40 || uniqueSet.size() != 40) {
            throw new AssertionError("Full permutation uniqueness failed: size=" + uniqueSet.size());
        }
        System.out.println("  [PASS] Sparse Fisher-Yates 40/40 unique permutation");

        // 3. Chi-squared uniformity check over 1..40 (N = 200,000 draws -> expected 5,000 per bucket)
        int buckets = 40;
        int samples = 200_000;
        double expected = (double) samples / buckets;
        for (RandomAlgorithm algo : new RandomAlgorithm[]{
                RandomAlgorithm.HYBRID_CSPRNG,
                RandomAlgorithm.WINDOWS_PRNG,
                RandomAlgorithm.NIST_DRBG,
                RandomAlgorithm.L128X1024_MIX
        }) {
            Map<Integer, Integer> counts = new HashMap<>();
            List<BigInteger> batch = engine.pickMany(
                    BigInteger.ONE, BigInteger.valueOf(buckets), samples, false, algo
            ).numbers();
            for (BigInteger b : batch) {
                counts.merge(b.intValue(), 1, Integer::sum);
            }
            double chiSq = 0.0;
            for (int k = 1; k <= buckets; k++) {
                double diff = counts.getOrDefault(k, 0) - expected;
                chiSq += (diff * diff) / expected;
            }
            // df = 39: 99.9% critical value is ~72.05; mean is 39.0
            if (chiSq > 80.0) {
                throw new AssertionError("Chi-squared anomaly for " + algo + ": " + chiSq);
            }
            System.out.printf("  [PASS] Chi-squared uniformity (1..40, N=%d) for %s: chi2=%.2f (df=39)%n",
                    samples, algo.name(), chiSq);
        }

        System.out.println("ALL VERIFICATION CHECKS PASSED.");
    }
}
