package com.atlas.control.gp;

import java.util.Arrays;

public final class GaussianProcessRegressor {

    private static final int MAX_OBSERVATIONS = 1000;
    
    private double lengthScale = 0.5;
    private double signalVariance = 1.0;
    private final double noiseVariance = 0.01;

    private final double[][] xTrain = new double[MAX_OBSERVATIONS][3];
    private final double[] yTrain = new double[MAX_OBSERVATIONS];
    private int nObservations = 0;

    public void addObservation(final double[] point, final double target) {
        if (point.length != 3) throw new IllegalArgumentException("Input must be 3D");
        
        if (this.nObservations >= MAX_OBSERVATIONS) {
             
            System.arraycopy(this.xTrain, 1, this.xTrain, 0, MAX_OBSERVATIONS - 1);
            System.arraycopy(this.yTrain, 1, this.yTrain, 0, MAX_OBSERVATIONS - 1);
            this.nObservations = MAX_OBSERVATIONS - 1;
        }

        System.arraycopy(point, 0, this.xTrain[this.nObservations], 0, 3);
        this.yTrain[this.nObservations] = target;
        this.nObservations++;
    }

    private double kernel(final double[] x1, final double[] x2) {
        double distSq = 0.0;
        for (int i = 0; i < 3; i++) {
            double d = (x1[i] - x2[i]) / this.lengthScale;
            distSq += d * d;
        }
        final double dist = Math.sqrt(distSq);
        final double sqrt5 = Math.sqrt(5.0);
        
        return this.signalVariance * (1.0 + sqrt5 * dist + (5.0 / 3.0) * distSq) * Math.exp(-sqrt5 * dist);
    }

    public double expectedImprovement(final double[] candidate) {
        if (this.nObservations == 0) return 1.0;  

        double bestObservedY = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < this.nObservations; i++) {
            if (this.yTrain[i] > bestObservedY) bestObservedY = this.yTrain[i];
        }

        double weightedSum = 0.0;
        double weightTotal = 0.0;
        double minDistance = Double.MAX_VALUE;

        for (int i = 0; i < this.nObservations; i++) {
            final double k = kernel(candidate, this.xTrain[i]);
            weightedSum += k * this.yTrain[i];
            weightTotal += k;
            
            final double dist = 1.0 - k;  
            if (dist < minDistance) minDistance = dist;
        }

        final double meanPred = (weightTotal > 0) ? (weightedSum / weightTotal) : 0.0;
        final double varPred = minDistance + this.noiseVariance; 
        
        final double stdDev = Math.sqrt(varPred);
        final double z = (meanPred - bestObservedY) / stdDev;
        
        return (z > 0) ? (z * stdDev) : 0.0;  
    }
}
