package com.atlas.io;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class NbtStreamWriterTest {

    @Test
    void testSerializeDeserializeRoundTrip() throws IOException {
        CompoundTag tag = new CompoundTag();
        tag.putInt("testInt", 42);
        tag.putString("testStr", "hello");

        byte[] serialized = NbtStreamWriter.serialize(tag);
        assertNotNull(serialized);
        assertTrue(serialized.length > 0);

        CompoundTag deserialized = NbtStreamWriter.deserialize(serialized);
        assertNotNull(deserialized);
        assertEquals(42, deserialized.getInt("testInt"));
        assertEquals("hello", deserialized.getString("testStr"));
    }

    private void assertTrue(boolean b) {
        if (!b)
            throw new AssertionError("Expected true but was false");
    }
}
