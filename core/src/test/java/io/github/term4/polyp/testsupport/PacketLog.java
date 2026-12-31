package io.github.term4.polyp.testsupport;

import net.minestom.server.network.packet.server.SendablePacket;

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Spliterator;

/** Safe to walk while packets arrive, like a {@code CopyOnWriteArrayList}, which copied itself on every one. */
final class PacketLog extends AbstractList<SendablePacket> {

    private final List<SendablePacket> packets = new ArrayList<>();

    private synchronized List<SendablePacket> snapshot() { return new ArrayList<>(packets); }

    @Override public synchronized boolean add(SendablePacket packet) { return packets.add(packet); }
    @Override public synchronized SendablePacket get(int index) { return packets.get(index); }
    @Override public synchronized SendablePacket remove(int index) { return packets.remove(index); }
    @Override public synchronized int size() { return packets.size(); }
    @Override public synchronized void clear() { packets.clear(); }
    @Override public Object[] toArray() { return snapshot().toArray(); }
    @Override public List<SendablePacket> subList(int from, int to) { return snapshot().subList(from, to); }
    @Override public Iterator<SendablePacket> iterator() { return snapshot().iterator(); }
    @Override public Spliterator<SendablePacket> spliterator() { return snapshot().spliterator(); }
}
