package com.atlas.generator;

import jdk.incubator.vector.FloatVector;
import jdk.incubator.vector.VectorSpecies;

/**
 * Vectorized density function tree for SIMD noise evaluation.
 *
 * Uses float arrays for coordinate access — no java.lang.foreign preview APIs.
 */
public sealed interface VecDensityFunction
        permits VecDensityFunction.VecConstant,
                VecDensityFunction.VecAdd,
                VecDensityFunction.VecMul,
                VecDensityFunction.VecClamp,
                VecDensityFunction.VecRangeChoice,
                VecDensityFunction.VecNegate,
                VecDensityFunction.VecSquare,
                VecDensityFunction.VecCube,
                VecDensityFunction.VecHalfNeg,
                VecDensityFunction.VecQuarterNeg,
                VecDensityFunction.VecSqueeze,
                VecDensityFunction.ScalarFallback,
                VecPerlinNoise,
                VecSplineNode {

    VectorSpecies<Float> SPECIES = FloatVector.SPECIES_PREFERRED;

    FloatVector evalVec(VectorizedCoordinates coords, int offset);

    float evalScalar(float x, float y, float z);

    Vectorizability vectorizability();

    record VecConstant(float value) implements VecDensityFunction {
        @Override
        public FloatVector evalVec(VectorizedCoordinates coords, int offset) {
            return FloatVector.broadcast(SPECIES, value);
        }

        @Override
        public float evalScalar(float x, float y, float z) {
            return value;
        }

        @Override
        public Vectorizability vectorizability() {
            return Vectorizability.FULL;
        }
    }

    record VecAdd(VecDensityFunction left, VecDensityFunction right) implements VecDensityFunction {
        @Override
        public FloatVector evalVec(VectorizedCoordinates coords, int offset) {
            return left.evalVec(coords, offset).add(right.evalVec(coords, offset));
        }

        @Override
        public float evalScalar(float x, float y, float z) {
            return left.evalScalar(x, y, z) + right.evalScalar(x, y, z);
        }

        @Override
        public Vectorizability vectorizability() {
            return combineVectorizability(left.vectorizability(), right.vectorizability());
        }
    }

    record VecMul(VecDensityFunction left, VecDensityFunction right) implements VecDensityFunction {
        @Override
        public FloatVector evalVec(VectorizedCoordinates coords, int offset) {
            return left.evalVec(coords, offset).mul(right.evalVec(coords, offset));
        }

        @Override
        public float evalScalar(float x, float y, float z) {
            return left.evalScalar(x, y, z) * right.evalScalar(x, y, z);
        }

        @Override
        public Vectorizability vectorizability() {
            return combineVectorizability(left.vectorizability(), right.vectorizability());
        }
    }

    record VecClamp(VecDensityFunction input, float min, float max) implements VecDensityFunction {
        @Override
        public FloatVector evalVec(VectorizedCoordinates coords, int offset) {
            FloatVector minVec = FloatVector.broadcast(SPECIES, min);
            FloatVector maxVec = FloatVector.broadcast(SPECIES, max);
            return input.evalVec(coords, offset).min(maxVec).max(minVec);
        }

        @Override
        public float evalScalar(float x, float y, float z) {
            return Math.min(max, Math.max(min, input.evalScalar(x, y, z)));
        }

        @Override
        public Vectorizability vectorizability() {
            return input.vectorizability();
        }
    }

    record VecRangeChoice(VecDensityFunction input, float minValue, float maxValue,
                          VecDensityFunction whenInRange,
                          VecDensityFunction whenOutOfRange) implements VecDensityFunction {
        @Override
        public FloatVector evalVec(VectorizedCoordinates coords, int offset) {
            FloatVector inputVec = input.evalVec(coords, offset);
            var inRange = inputVec.compare(jdk.incubator.vector.VectorOperators.GE, minValue)
                    .and(inputVec.compare(jdk.incubator.vector.VectorOperators.LE, maxValue));
            FloatVector inRangeResult = whenInRange.evalVec(coords, offset);
            FloatVector outRangeResult = whenOutOfRange.evalVec(coords, offset);
            return outRangeResult.blend(inRangeResult, inRange);
        }

        @Override
        public float evalScalar(float x, float y, float z) {
            float v = input.evalScalar(x, y, z);
            if (v >= minValue && v <= maxValue) {
                return whenInRange.evalScalar(x, y, z);
            }
            return whenOutOfRange.evalScalar(x, y, z);
        }

        @Override
        public Vectorizability vectorizability() {
            return combineVectorizability(
                    input.vectorizability(),
                    combineVectorizability(whenInRange.vectorizability(), whenOutOfRange.vectorizability())
            );
        }
    }

    record VecNegate(VecDensityFunction input) implements VecDensityFunction {
        @Override
        public FloatVector evalVec(VectorizedCoordinates coords, int offset) {
            return input.evalVec(coords, offset).neg();
        }

        @Override
        public float evalScalar(float x, float y, float z) {
            return -input.evalScalar(x, y, z);
        }

        @Override
        public Vectorizability vectorizability() {
            return input.vectorizability();
        }
    }

    record VecSquare(VecDensityFunction input) implements VecDensityFunction {
        @Override
        public FloatVector evalVec(VectorizedCoordinates coords, int offset) {
            FloatVector v = input.evalVec(coords, offset);
            return v.mul(v);
        }

        @Override
        public float evalScalar(float x, float y, float z) {
            float v = input.evalScalar(x, y, z);
            return v * v;
        }

        @Override
        public Vectorizability vectorizability() {
            return input.vectorizability();
        }
    }

    record VecCube(VecDensityFunction input) implements VecDensityFunction {
        @Override
        public FloatVector evalVec(VectorizedCoordinates coords, int offset) {
            FloatVector v = input.evalVec(coords, offset);
            return v.mul(v).mul(v);
        }

        @Override
        public float evalScalar(float x, float y, float z) {
            float v = input.evalScalar(x, y, z);
            return v * v * v;
        }

        @Override
        public Vectorizability vectorizability() {
            return input.vectorizability();
        }
    }

    record VecHalfNeg(VecDensityFunction input) implements VecDensityFunction {
        private static final FloatVector HALF = FloatVector.broadcast(SPECIES, 0.5f);
        private static final FloatVector NEG_HALF = FloatVector.broadcast(SPECIES, -0.5f);

        @Override
        public FloatVector evalVec(VectorizedCoordinates coords, int offset) {
            FloatVector v = input.evalVec(coords, offset);
            var negative = v.compare(jdk.incubator.vector.VectorOperators.LT, 0.0f);
            FloatVector halved = v.mul(HALF);
            return v.blend(halved, negative);
        }

        @Override
        public float evalScalar(float x, float y, float z) {
            float v = input.evalScalar(x, y, z);
            return v < 0 ? v * 0.5f : v;
        }

        @Override
        public Vectorizability vectorizability() {
            return input.vectorizability();
        }
    }

    record VecQuarterNeg(VecDensityFunction input) implements VecDensityFunction {
        private static final FloatVector QUARTER = FloatVector.broadcast(SPECIES, 0.25f);

        @Override
        public FloatVector evalVec(VectorizedCoordinates coords, int offset) {
            FloatVector v = input.evalVec(coords, offset);
            var negative = v.compare(jdk.incubator.vector.VectorOperators.LT, 0.0f);
            FloatVector quartered = v.mul(QUARTER);
            return v.blend(quartered, negative);
        }

        @Override
        public float evalScalar(float x, float y, float z) {
            float v = input.evalScalar(x, y, z);
            return v < 0 ? v * 0.25f : v;
        }

        @Override
        public Vectorizability vectorizability() {
            return input.vectorizability();
        }
    }

    record VecSqueeze(VecDensityFunction input) implements VecDensityFunction {
        @Override
        public FloatVector evalVec(VectorizedCoordinates coords, int offset) {
            FloatVector v = input.evalVec(coords, offset);
            FloatVector clamped = v.min(FloatVector.broadcast(SPECIES, 1.0f))
                    .max(FloatVector.broadcast(SPECIES, -1.0f));
            FloatVector abs = clamped.abs();
            FloatVector one = FloatVector.broadcast(SPECIES, 1.0f);
            return clamped.mul(abs.neg().add(one));
        }

        @Override
        public float evalScalar(float x, float y, float z) {
            float v = input.evalScalar(x, y, z);
            float c = Math.min(1.0f, Math.max(-1.0f, v));
            return c * (1.0f - Math.abs(c));
        }

        @Override
        public Vectorizability vectorizability() {
            return input.vectorizability();
        }
    }

    record ScalarFallback(java.util.function.ToDoubleFunction<float[]> scalarFunc) implements VecDensityFunction {
        @Override
        public FloatVector evalVec(VectorizedCoordinates coords, int offset) {
            float[] results = new float[SPECIES.length()];
            float[] xArr = coords.xCoords();
            float[] yArr = coords.yCoords();
            float[] zArr = coords.zCoords();

            for (int i = 0; i < SPECIES.length(); i++) {
                int idx = offset + i;
                results[i] = (float) scalarFunc.applyAsDouble(new float[]{xArr[idx], yArr[idx], zArr[idx]});
            }
            return FloatVector.fromArray(SPECIES, results, 0);
        }

        @Override
        public float evalScalar(float x, float y, float z) {
            return (float) scalarFunc.applyAsDouble(new float[]{x, y, z});
        }

        @Override
        public Vectorizability vectorizability() {
            return Vectorizability.SCALAR_ONLY;
        }
    }

    private static Vectorizability combineVectorizability(Vectorizability a, Vectorizability b) {
        if (a == Vectorizability.SCALAR_ONLY || b == Vectorizability.SCALAR_ONLY) {
            return Vectorizability.SCALAR_ONLY;
        }
        if (a == Vectorizability.PARTIAL || b == Vectorizability.PARTIAL) {
            return Vectorizability.PARTIAL;
        }
        return Vectorizability.FULL;
    }
}
