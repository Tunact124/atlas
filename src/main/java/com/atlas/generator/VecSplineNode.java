package com.atlas.generator;

import jdk.incubator.vector.FloatVector;
import jdk.incubator.vector.VectorSpecies;

public final class VecSplineNode implements VecDensityFunction {

    private static final VectorSpecies<Float> SPECIES = FloatVector.SPECIES_PREFERRED;

    private final VecDensityFunction input;
    private final float[] knots;
    private final float[] values;
    private final float[] derivatives;

    public VecSplineNode(VecDensityFunction input, float[] knots, float[] values, float[] derivatives) {
        if (knots.length != values.length || knots.length != derivatives.length) {
            throw new IllegalArgumentException("Spline arrays must be equal length");
        }
        if (knots.length < 2) {
            throw new IllegalArgumentException("Spline requires at least 2 knots");
        }
        this.input = input;
        this.knots = knots.clone();
        this.values = values.clone();
        this.derivatives = derivatives.clone();
    }

    @Override
    public FloatVector evalVec(VectorizedCoordinates coords, int offset) {
        FloatVector inputVec = input.evalVec(coords, offset);
        float[] inputArray = new float[SPECIES.length()];
        float[] resultArray = new float[SPECIES.length()];
        inputVec.intoArray(inputArray, 0);

        for (int i = 0; i < SPECIES.length(); i++) {
            resultArray[i] = evalSplineScalar(inputArray[i]);
        }

        return FloatVector.fromArray(SPECIES, resultArray, 0);
    }

    @Override
    public float evalScalar(float x, float y, float z) {
        float t = input.evalScalar(x, y, z);
        return evalSplineScalar(t);
    }

    @Override
    public Vectorizability vectorizability() {
        return input.vectorizability() == Vectorizability.SCALAR_ONLY
                ? Vectorizability.SCALAR_ONLY
                : Vectorizability.PARTIAL;
    }

    private float evalSplineScalar(float t) {
        if (t <= knots[0]) return values[0];
        if (t >= knots[knots.length - 1]) return values[knots.length - 1];

        int seg = findSegment(t);
        float knotSpan = knots[seg + 1] - knots[seg];
        if (knotSpan <= 0) return values[seg];

        float localT = (t - knots[seg]) / knotSpan;

        float p0 = values[seg];
        float p1 = values[seg + 1];
        float m0 = derivatives[seg] * knotSpan;
        float m1 = derivatives[seg + 1] * knotSpan;

        float t2 = localT * localT;
        float t3 = t2 * localT;
        return (2 * t3 - 3 * t2 + 1) * p0
                + (t3 - 2 * t2 + localT) * m0
                + (-2 * t3 + 3 * t2) * p1
                + (t3 - t2) * m1;
    }

    private int findSegment(float t) {
        int lo = 0;
        int hi = knots.length - 2;
        while (lo < hi) {
            int mid = (lo + hi + 1) >>> 1;
            if (knots[mid] <= t) {
                lo = mid;
            } else {
                hi = mid - 1;
            }
        }
        return lo;
    }
}
