package org.example;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

public class ProducerConsumer {
    private final RingBuffer<String> first;
    private final RingBuffer<String> second;
    private final AtomicInteger counter = new AtomicInteger();

    public ProducerConsumer(int capacity) {
        first = new RingBuffer<>(capacity);
        second = new RingBuffer<>(capacity);
    }

    public void start(int producers, int translators) {
        ExecutorService pool = Executors.newFixedThreadPool(producers + translators, daemonFactory());
        for (int i = 1; i <= producers; i++) {
            int n = i;
            pool.execute(loop(() -> first.put("Потік No " + n + " згенерував повідомлення " + counter.incrementAndGet())));
        }
        for (int i = 1; i <= translators; i++) {
            int n = producers + i;
            pool.execute(loop(() -> second.put("Потік No " + n + " переклав повідомлення «" + first.take() + "»")));
        }
    }

    public String take() throws InterruptedException {
        return second.take();
    }

    @FunctionalInterface
    private interface Step {
        void run() throws InterruptedException;
    }

    private static Runnable loop(Step step) {
        return () -> {
            try {
                while (!Thread.currentThread().isInterrupted()) {
                    step.run();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        };
    }

    // Потоки пулу - демони, тому не тримають JVM після завершення main
    private static ThreadFactory daemonFactory() {
        AtomicInteger number = new AtomicInteger();
        return r -> {
            Thread thread = new Thread(r, "pc-worker-" + number.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        };
    }

    public static void main(String[] args) throws InterruptedException {
        ProducerConsumer app = new ProducerConsumer(10);
        app.start(5, 2);
        for (int i = 1; i <= 100; i++) {
            System.out.println(i + ". " + app.take());
        }
        System.out.println("Main прочитав 100 повідомлень і завершується");
    }
}
