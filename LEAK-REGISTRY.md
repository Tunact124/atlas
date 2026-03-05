# Vanilla Memory Leak Registry (Minecraft)

This document catalogs identified systematic memory leaks in Minecraft Vanilla server code, detailing their severity, roots causes, and how ATLAS mitigates them.

| ID | Title | Severity | Impact | Root Cause | ATLAS Fix |
|:---|:---|:---|:---|:---|:---|
| **LEAK-001** | POI Manager Never Unloads Inactive Chunk Data | Critical | 50–200 MB/hour during exploration | `PoiManager` retains `PoiSection` objects for unloaded chunks indefinitely; vanilla never calls `unload`. | Chunk unload event listener purges associated POI entries; configurable via `allowPOIUnloading`. |
| **LEAK-002** | ThreadLocal Scratch Arrays in Density Function Evaluators | High | 1–5 MB per terminated worker thread | `DensityFunctions` uses `ThreadLocal<double[]>` for noise scratch space; never cleaned on thread termination in custom pools. | Custom `ForkJoinWorkerThread` subclass overrides `onTermination()` to clear known ThreadLocals. |
| **LEAK-003** | ChunkHolder Reference Retention via CompletableFuture Capture | Medium | Grows with concurrent generation load | `CompletableFuture` lambda captures `ChunkHolder` reference, preventing GC of holder after chunk unload if future is still referenced. | State machine passes only `ChunkPos` (value type) to futures, not holder references. |
| **LEAK-004** | Biome Temperature Cache Unbounded Growth | Medium | 10–50 MB over extended sessions | Per-chunk temperature arrays allocated in `Biome.getTemperature()` cached in an unbounded map. | HOCS integrates temperature cache with off-heap arena; evicted with chunk. |
| **LEAK-005** | LightEngine Queued Updates for Unloaded Chunks | Low | 5–20 MB on busy servers | Light update queue retains references to chunks that have been unloaded during processing. | Ticket system expiration check before dequeuing light updates. |
| **LEAK-006** | Unclosed NbtStreamWriter Off-Heap Buffers | Medium | Depends on save frequency and crash patterns | Code paths where `NbtStreamWriter` is not wrapped in try-with-resources leave `DirectByteBuffer` allocated until GC finalizer runs. | Enforce try-with-resources via custom Lint rule; replace with FFM Arena-scoped buffers. |
