package com.atlas.generation.predictive;

import com.atlas.scheduler.ChunkGenerationScheduler;
import com.atlas.scheduler.ChunkPriority;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Proactively schedules chunks for generation based on player movement vectors.
 * Eliminates chunk pop-in for fast-moving players (e.g., Elytra flight).
 */
public final class PredictiveGenerationEngine {

    private static final int HISTORY_SIZE = 20; // 1 second at 20 TPS
    private static final double TELEPORT_THRESHOLD_SQ = 256.0; // 16 blocks per tick max normal speed
    private static final double MIN_SPEED_FOR_PREDICTION = 0.5; // Blocks per tick
    private static final int MAX_PREDICT_CHUNKS = 32;

    private final ConcurrentHashMap<UUID, PlayerTrajectory> trajectories = new ConcurrentHashMap<>();

    public void tick(List<ServerPlayer> players, ChunkGenerationScheduler scheduler) {
        Set<UUID> activePlayers = new HashSet<>(players.size());

        for (ServerPlayer player : players) {
            UUID uuid = player.getUUID();
            activePlayers.add(uuid);

            PlayerTrajectory traj = trajectories.computeIfAbsent(uuid, k -> new PlayerTrajectory());
            traj.recordPosition(player.getX(), player.getZ());

            if (traj.confidence < 0.4 || traj.speed < MIN_SPEED_FOR_PREDICTION) {
                continue; // Stationary, erratic, or moving too slowly to warrant pre-generation
            }

            // Scale generation cone depth based on speed. Elytra speeds (~3 blocks/tick) will push further.
            int predictChunks = Math.min((int) (traj.speed * 10), MAX_PREDICT_CHUNKS);
            if (predictChunks < 2) continue;

            double angle = Math.atan2(traj.predictedDz, traj.predictedDx);
            double spread = Math.PI / 4.0; // 45-degree predictive cone

            ChunkPos current = player.chunkPosition();
            for (int dist = 1; dist <= predictChunks; dist++) {
                int width = Math.max(1, dist / 3);
                for (int w = -width; w <= width; w++) {
                    double specificAngle = angle + (spread * w / Math.max(1, width));
                    int cx = current.x + (int) (Math.cos(specificAngle) * dist);
                    int cz = current.z + (int) (Math.sin(specificAngle) * dist);

                    ChunkPriority mappedPriority;
                    if (dist < 4) mappedPriority = ChunkPriority.NORMAL;
                    else mappedPriority = ChunkPriority.BACKGROUND;

                    scheduler.submit(
                        new ChunkPos(cx, cz),
                        net.minecraft.world.level.chunk.status.ChunkStatus.FULL, // Full terrain and features
                        mappedPriority,
                        () -> {
                            // Proactive fetch (In a fully integrated environment, this delegates to the DAG)
                            // server.getLevel(...).getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, true);
                        }
                    );
                }
            }
        }

        // Memory Leak Prevention: Purge disconnected or dead players
        if (trajectories.size() > activePlayers.size()) {
            trajectories.keySet().retainAll(activePlayers);
        }
    }

    private static final class PlayerTrajectory {
        private final double[] xHistory = new double[HISTORY_SIZE];
        private final double[] zHistory = new double[HISTORY_SIZE];
        private int writeIdx = 0;

        volatile double predictedDx;
        volatile double predictedDz;
        volatile double speed;
        volatile double confidence;

        void recordPosition(double x, double z) {
            if (writeIdx > 0) {
                int lastIdx = (writeIdx - 1) % HISTORY_SIZE;
                double dx = x - xHistory[lastIdx];
                double dz = z - zHistory[lastIdx];
                
                // Guard against sudden teleports corrupting the linear regression vector
                if ((dx * dx + dz * dz) > TELEPORT_THRESHOLD_SQ) {
                    writeIdx = 0; 
                }
            }

            xHistory[writeIdx % HISTORY_SIZE] = x;
            zHistory[writeIdx % HISTORY_SIZE] = z;
            writeIdx++;

            recalculatePrediction();
        }

        private void recalculatePrediction() {
            if (writeIdx < 5) {
                this.confidence = 0.0;
                this.speed = 0.0;
                return;
            }

            int n = Math.min(writeIdx, HISTORY_SIZE);
            double sumT = 0, sumX = 0, sumZ = 0, sumTX = 0, sumTZ = 0, sumTT = 0;
            
            for (int i = 0; i < n; i++) {
                int idx = (writeIdx - n + i) % HISTORY_SIZE;
                sumT += i; 
                sumX += xHistory[idx]; 
                sumZ += zHistory[idx];
                sumTX += i * xHistory[idx]; 
                sumTZ += i * zHistory[idx];
                sumTT += i * i;
            }
            
            double denom = n * sumTT - sumT * sumT;
            if (Math.abs(denom) < 1e-10) {
                this.predictedDx = 0;
                this.predictedDz = 0;
                this.speed = 0;
                this.confidence = 0;
                return;
            }

            double dx = (n * sumTX - sumT * sumX) / denom;
            double dz = (n * sumTZ - sumT * sumZ) / denom;
            this.predictedDx = dx;
            this.predictedDz = dz;
            this.speed = Math.sqrt(dx * dx + dz * dz);

            // Compute R^2 to filter out erratic spinning/strafing
            double meanX = sumX / n;
            double meanZ = sumZ / n;
            double ssResX = 0, ssTotX = 0, ssResZ = 0, ssTotZ = 0;
            
            for (int i = 0; i < n; i++) {
                int idx = (writeIdx - n + i) % HISTORY_SIZE;
                double fitX = (sumX - dx * sumT) / n + dx * i;
                double fitZ = (sumZ - dz * sumT) / n + dz * i;
                
                double rx = xHistory[idx] - fitX;
                double rz = zHistory[idx] - fitZ;
                ssResX += rx * rx;
                ssResZ += rz * rz;
                
                double tx = xHistory[idx] - meanX;
                double tz = zHistory[idx] - meanZ;
                ssTotX += tx * tx;
                ssTotZ += tz * tz;
            }
            
            double r2x = ssTotX > 0 ? 1.0 - (ssResX / ssTotX) : 0;
            double r2z = ssTotZ > 0 ? 1.0 - (ssResZ / ssTotZ) : 0;
            this.confidence = Math.max(0.0, Math.min(1.0, (r2x + r2z) / 2.0));
        }
    }
}
