package com.atlas.network;

import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.PriorityQueue;
import java.util.function.Consumer;

public final class PrioritizedChunkPacketQueue {

    private static final int MAX_PACKETS_PER_TICK = 10;
    private static final int MAX_AGE_TICKS = 200;

    private final PriorityQueue<QueuedPacket> queue;
    private Vec3 playerPosition = Vec3.ZERO;
    private int tickCounter = 0;

    public PrioritizedChunkPacketQueue() {
         
        this.queue = new PriorityQueue<>(Comparator
                .comparingDouble(QueuedPacket::distanceSq)
                .thenComparingInt(QueuedPacket::ageTick));
    }

    public void updatePlayerPosition(final Vec3 currentPos) {
        this.playerPosition = currentPos;
    }

    public void enqueue(final int chunkX, final int chunkZ, final Packet<ClientGamePacketListener> packet) {
        final double worldX = chunkX * 16.0 + 8.0;
        final double worldZ = chunkZ * 16.0 + 8.0;
        final double distSq = this.playerPosition.distanceToSqr(new Vec3(worldX, this.playerPosition.y, worldZ));
        
        this.queue.add(new QueuedPacket(packet, distSq, this.tickCounter));
    }

    public void flush(final Consumer<Packet<ClientGamePacketListener>> networkDispatcher) {
        this.tickCounter++;
        
        int sent = 0;
        while (!this.queue.isEmpty()) {
            final QueuedPacket peek = this.queue.peek();
            final boolean isStarving = (this.tickCounter - peek.ageTick()) > MAX_AGE_TICKS;
            
            if (sent >= MAX_PACKETS_PER_TICK && !isStarving) {
                break;  
            }
            
            final QueuedPacket toSend = this.queue.poll();
            if (toSend != null) {
                networkDispatcher.accept(toSend.packet());
                sent++;
            }
        }
    }
    
    public record QueuedPacket(Packet<ClientGamePacketListener> packet, double distanceSq, int ageTick) {}
}
