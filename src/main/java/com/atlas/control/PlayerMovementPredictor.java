package com.atlas.control;

import net.minecraft.world.level.ChunkPos;

import java.util.ArrayList;
import java.util.List;

public final class PlayerMovementPredictor {

    private static final double DT = 0.05;

    private final double[] state = new double[4];
    private final double[][] covariance = new double[4][4];

    private static final double PROCESS_NOISE = 0.5;
    private static final double MEASUREMENT_NOISE = 1.0;

    public PlayerMovementPredictor() {
        for (int i = 0; i < 4; i++) {
            covariance[i][i] = 1.0;
        }
    }

    public void update(double measuredX, double measuredZ) {
        double predX = state[0] + state[2] * DT;
        double predZ = state[1] + state[3] * DT;

        double innovX = measuredX - predX;
        double innovZ = measuredZ - predZ;

        double kalmanGainPos = covariance[0][0] / (covariance[0][0] + MEASUREMENT_NOISE);
        double kalmanGainVel = covariance[2][2] / (covariance[2][2] + MEASUREMENT_NOISE);

        state[0] = predX + kalmanGainPos * innovX;
        state[1] = predZ + kalmanGainPos * innovZ;
        state[2] = state[2] + kalmanGainVel * (innovX / DT) * 0.1;
        state[3] = state[3] + kalmanGainVel * (innovZ / DT) * 0.1;

        for (int i = 0; i < 4; i++) {
            covariance[i][i] = (1 - kalmanGainPos) * covariance[i][i] + PROCESS_NOISE;
        }
    }

    public ChunkPos[] predictChunks(int ticksAhead, int radius) {
        double predX = state[0] + state[2] * DT * ticksAhead;
        double predZ = state[1] + state[3] * DT * ticksAhead;

        int cx = (int) Math.floor(predX) >> 4;
        int cz = (int) Math.floor(predZ) >> 4;

        List<ChunkPos> chunks = new ArrayList<>();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (dx * dx + dz * dz <= radius * radius) {
                    chunks.add(new ChunkPos(cx + dx, cz + dz));
                }
            }
        }

        chunks.sort((a, b) -> {
            int distA = (a.x - cx) * (a.x - cx) + (a.z - cz) * (a.z - cz);
            int distB = (b.x - cx) * (b.x - cx) + (b.z - cz) * (b.z - cz);
            return Integer.compare(distA, distB);
        });

        return chunks.toArray(ChunkPos[]::new);
    }

    public double getPredictedX() {
        return state[0];
    }

    public double getPredictedZ() {
        return state[1];
    }

    public double getVelocityX() {
        return state[2];
    }

    public double getVelocityZ() {
        return state[3];
    }
}
