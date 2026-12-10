package org.example;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

// Запуск масових одночасних переказів і їх статистика
public record TransferStats(int success, int rejected, double timeMs) {

    public static TransferStats run(Bank bank, int threadsCount, int transfersPerThread) throws InterruptedException {
        List<Account> accounts = bank.getAccounts();
        AtomicInteger success = new AtomicInteger();
        AtomicInteger rejected = new AtomicInteger();
        CountDownLatch ready = new CountDownLatch(threadsCount);
        CountDownLatch start = new CountDownLatch(1);

        // Пул на threadsCount потоків: кожна задача отримує власний потік
        ExecutorService pool = Executors.newFixedThreadPool(threadsCount);
        for (int t = 0; t < threadsCount; t++) {
            pool.execute(() -> {
                ThreadLocalRandom rnd = ThreadLocalRandom.current();
                ready.countDown();
                try {
                    start.await(); // усі потоки стартують одночасно
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
                for (int i = 0; i < transfersPerThread; i++) {
                    Account from = accounts.get(rnd.nextInt(accounts.size()));
                    Account to = accounts.get(rnd.nextInt(accounts.size()));
                    if (bank.transfer(from, to, rnd.nextInt(1, 1000))) {
                        success.incrementAndGet();
                    } else {
                        rejected.incrementAndGet();
                    }
                }
            });
        }

        ready.await();
        long begin = System.nanoTime();
        start.countDown();
        pool.shutdown();
        if (!pool.awaitTermination(5, TimeUnit.MINUTES)) {
            pool.shutdownNow();
            throw new IllegalStateException("transfers did not finish in time");
        }
        double ms = (System.nanoTime() - begin) / 1_000_000.0;
        return new TransferStats(success.get(), rejected.get(), ms);
    }
}
