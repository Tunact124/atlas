package com.atlas.io.compression;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

public final class DictionaryManager {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/DictManager");
    private static final int MAX_SAMPLES = 1000;

    private final List<byte[]> samples = new ArrayList<>();
    private volatile byte[] trainedDictionary;
    private volatile boolean trained = false;

    public void addSample(byte[] sectionData) {
        if (trained || samples.size() >= MAX_SAMPLES) return;
        synchronized (samples) {
            if (samples.size() < MAX_SAMPLES) {
                samples.add(sectionData.clone());
            }
        }
    }

    public void train(int targetSamples) {
        if (trained) return;
        synchronized (samples) {
            if (samples.size() < targetSamples) {
                LOGGER.info("Not enough samples for dictionary training ({}/{}), skipping",
                        samples.size(), targetSamples);
                return;
            }
            LOGGER.info("Training compression dictionary from {} samples", samples.size());
            trainedDictionary = buildDictionary(samples);
            trained = true;
            samples.clear();
            LOGGER.info("Dictionary trained ({} bytes)", trainedDictionary.length);
        }
    }

    public boolean isTrained() {
        return trained;
    }

    public byte[] getDictionary() {
        return trainedDictionary;
    }

    private static byte[] buildDictionary(List<byte[]> samples) {
        int totalSize = 0;
        for (byte[] s : samples) totalSize += s.length;
        byte[] combined = new byte[Math.min(totalSize, 65536)];
        int pos = 0;
        for (byte[] s : samples) {
            int toCopy = Math.min(s.length, combined.length - pos);
            if (toCopy <= 0) break;
            System.arraycopy(s, 0, combined, pos, toCopy);
            pos += toCopy;
        }
        return combined;
    }
}
