# ATLAS (Accelerated Terrain Layout & Spatial System)

ATLAS is a high-performance world-generation and I/O engine for Minecraft, designed to significantly reduce chunk generation stutters and improve storage efficiency.

## 🚀 Key Features

*   **SIMD Noise Engine**: Utilizes the Java Vector API (`jdk.incubator.vector`) to perform bulk Perlin noise evaluations. By processing multiple coordinate sets in parallel (AVX-2/AVX-512), Atlas achieves a massive throughput increase over vanilla's scalar math.
*   **AARF (Atlas Advanced Region Format)**: A custom columnar storage format that pivots Minecraft's section-based data into vertical columns. This improves memory locality for noise sampling and raycasting while providing transparent, atomic background compaction to prevent disk bloat.
*   **HOCS (High-performance Off-heap Chunk Storage)**: Moves chunk data out of the JVM heap into managed off-heap memory arenas, dramatically reducing GC pressure and allowing for massive simulation distances.
*   **Dynamic I/O Throttling**: A hardware-aware I/O scheduler that dynamically detects storage latency (SSD vs. HDD) and adjusts its write budget to prevent game thread lag during heavy saving operations.
*   **Content-Adaptive Compression**: Real-time evaluation of multiple compression codecs (LZ4, ZSTD, RLE) to select the optimal balance between speed and disk footprint per data section.

## 🛠 Technical Requirements

*   **Java 21 or newer**: Required for the Arena Memory and Vector APIs (Even for 1.20.1).
*   **Fabric Loader**: Designed for the modern Fabric ecosystem.

## 📦 Zero-Configuration SIMD

Atlas includes an automatic bootstrapper that dynamically injects the `jdk.incubator.vector` module at runtime. Users do **not** need to manually add JVM flags to their launcher to benefit from SIMD acceleration.

## ⚠️ Compatibility

Atlas is designed as a foundational engine and may conflict with other world-gen optimization mods like C2ME or Noisium. It is intended to be a comprehensive replacement for those systems.

---
*Developed by the Ingenium Team.*
