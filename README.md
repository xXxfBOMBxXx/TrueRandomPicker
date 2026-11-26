# TrueRandom Picker (Java 27 + Windows `.exe`)

A fast, cryptographically strong, unbiased random number picker for Windows built in Java 27 and packaged as a native Windows `.exe` application using `jpackage`.

## Features

- **Custom Integer Range**: Pick random numbers from any integer range (e.g., `1` to `40`, negative ranges like `-100` to `100`, or huge multi-digit integers).
- **Strong Randomness Algorithms**:
  1. **Hybrid CSPRNG + Entropy Mixer (Default)**: Combines **Windows OS CSPRNG (`Windows-PRNG` / CNG)**, **NIST SP 800-90A `DRBG` (256-bit)**, **`L128X1024MixRandom` (1152-bit LXM)**, and a rolling **SHA-512 live timing & mouse-jitter entropy pool**.
  2. **Windows OS CSPRNG (`Windows-PRNG`)**: Direct Microsoft CryptoAPI/CNG kernel & hardware entropy source.
  3. **NIST SP 800-90A `DRBG` (256-bit)**: Standardized cryptographic deterministic random bit generator.
  4. **`L128X1024MixRandom`**: Modern Java LXM statistical PRNG seeded from `Windows-PRNG`.
  5. **`Xoshiro256PlusPlus`**: High-speed 256-bit generator seeded from `Windows-PRNG`.
- **Zero Modulo Bias**: Uses exact bit-length masking and **rejection sampling** so every number in `[min, max]` has identical probability.
- **Unbiased Unique Multi-Picks**: Uses **sparse Fisher-Yates** partial shuffling when picking multiple unique numbers (e.g., 6 unique numbers from `1..40`).
- **Desktop GUI + CLI Mode**: Double-click `TrueRandomPicker.exe` for the desktop UI, or pass CLI flags (`--min`, `--max`, `--count`, `--unique`, `--sort`, `--algo`, `--verify`).

## Running the `.exe`

Launch:
```
dist\TrueRandomPicker\TrueRandomPicker.exe
```

> **Note:** Keep `TrueRandomPicker.exe` together with the sibling `app\` and `runtime\` folders inside `dist\TrueRandomPicker\` (it includes a bundled minimal Java 27 runtime and works even on Windows PCs without Java installed). To put it on your Desktop, right-click `TrueRandomPicker.exe` -> **Create shortcut** and move the shortcut, or copy the whole `TrueRandomPicker` folder.

## Rebuilding from Source

Run the build script in PowerShell:
```powershell
.\build.ps1
```
