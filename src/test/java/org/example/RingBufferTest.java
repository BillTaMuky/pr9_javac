package org.example;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.Test;

class RingBufferTest {

    @Test
    void newBufferIsEmpty() {
        RingBuffer<Integer> buffer = new RingBuffer<>(3);
        assertTrue(buffer.isEmpty());
        assertFalse(buffer.isFull());
        assertEquals(0, buffer.size());
    }

    @Test
    void keepsFifoOrderAcrossWrapAround() throws InterruptedException {
        RingBuffer<Integer> buffer = new RingBuffer<>(3);
        for (int round = 0; round < 5; round++) { // кілька проходів по кільцю
            buffer.put(round * 10 + 1);
            buffer.put(round * 10 + 2);
            buffer.put(round * 10 + 3);
            assertTrue(buffer.isFull());
            assertEquals(round * 10 + 1, buffer.take());
            assertEquals(round * 10 + 2, buffer.take());
            assertEquals(round * 10 + 3, buffer.take());
            assertTrue(buffer.isEmpty());
        }
    }

    @Test
    void zeroCapacityIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new RingBuffer<>(0));
    }

    @Test
    void takeWaitsUntilDataAppears() throws InterruptedException {
        RingBuffer<String> buffer = new RingBuffer<>(2);
        List<String> result = new ArrayList<>();
        Thread consumer = new Thread(() -> {
            try {
                result.add(buffer.take());
            } catch (InterruptedException ignored) {
            }
        });
        consumer.start();
        Thread.sleep(200);
        assertEquals(Thread.State.WAITING, consumer.getState()); // чекає на порожньому буфері
        buffer.put("hello");
        consumer.join(1000);
        assertEquals(List.of("hello"), result);
    }

    @Test
    void putWaitsUntilSpaceAppears() throws InterruptedException {
        RingBuffer<Integer> buffer = new RingBuffer<>(1);
        buffer.put(1);
        Thread producer = new Thread(() -> {
            try {
                buffer.put(2);
            } catch (InterruptedException ignored) {
            }
        });
        producer.start();
        Thread.sleep(200);
        assertEquals(Thread.State.WAITING, producer.getState()); // чекає на повному буфері
        assertEquals(1, buffer.take());
        producer.join(1000);
        assertEquals(2, buffer.take());
    }

    @Test
    void manyProducersAndConsumersLoseNothing() {
        int producers = 5, consumers = 3, perProducer = 20_000;
        RingBuffer<Integer> buffer = new RingBuffer<>(16);
        Set<Integer> received = ConcurrentHashMap.newKeySet();

        assertTimeoutPreemptively(Duration.ofSeconds(30), () -> {
            List<Thread> threads = new ArrayList<>();
            for (int p = 0; p < producers; p++) {
                int base = p * perProducer;
                threads.add(new Thread(() -> {
                    try {
                        for (int i = 0; i < perProducer; i++) buffer.put(base + i);
                    } catch (InterruptedException ignored) {
                    }
                }));
            }
            int total = producers * perProducer;
            for (int c = 0; c < consumers; c++) {
                int share = total / consumers + (c < total % consumers ? 1 : 0);
                threads.add(new Thread(() -> {
                    try {
                        for (int i = 0; i < share; i++) received.add(buffer.take());
                    } catch (InterruptedException ignored) {
                    }
                }));
            }
            threads.forEach(Thread::start);
            for (Thread t : threads) t.join();
        });

        Set<Integer> expected = new HashSet<>();
        for (int i = 0; i < producers * perProducer; i++) expected.add(i);
        assertEquals(expected, received);
        assertTrue(buffer.isEmpty());
    }
}
