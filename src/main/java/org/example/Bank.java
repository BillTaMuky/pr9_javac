package org.example;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.RecursiveTask;
import java.util.concurrent.locks.Lock;

public class Bank {
    private final List<Account> accounts = new ArrayList<>();

    public Account openAccount(int balance) {
        Account account = new Account(accounts.size(), balance);
        accounts.add(account);
        return account;
    }

    public List<Account> getAccounts() {
        return Collections.unmodifiableList(accounts);
    }

    // Повертає false, якщо коштів недостатньо
    public boolean transfer(Account from, Account to, int amount) {
        if (amount <= 0) {
            throw new IllegalArgumentException("amount must be > 0");
        }
        if (from == to) {
            return false;
        }

        // Блокуємо завжди в порядку зростання id, тому циклічного очікування (deadlock) не буде
        Lock first = from.getId() < to.getId() ? from.getLock() : to.getLock();
        Lock second = from.getId() < to.getId() ? to.getLock() : from.getLock();

        first.lock();
        try {
            second.lock();
            try {
                if (from.getBalance() < amount) {
                    return false;
                }
                from.withdraw(amount);
                to.deposit(amount);
                return true;
            } finally {
                second.unlock();
            }
        } finally {
            first.unlock();
        }
    }

    // Викликати лише коли перекази завершені
    public long totalBalance() {
        return ForkJoinPool.commonPool().invoke(new SumTask(accounts, 0, accounts.size()));
    }

    // Fork/Join: ділимо список рахунків навпіл, поки шматок не стане малим
    private static final class SumTask extends RecursiveTask<Long> {
        private static final int THRESHOLD = 64;
        private final List<Account> accounts;
        private final int from;
        private final int to;

        SumTask(List<Account> accounts, int from, int to) {
            this.accounts = accounts;
            this.from = from;
            this.to = to;
        }

        @Override
        protected Long compute() {
            if (to - from <= THRESHOLD) {
                long sum = 0;
                for (int i = from; i < to; i++) {
                    sum += accounts.get(i).getBalance();
                }
                return sum;
            }
            int mid = (from + to) >>> 1;
            SumTask left = new SumTask(accounts, from, mid);
            left.fork();
            long right = new SumTask(accounts, mid, to).compute();
            return left.join() + right;
        }
    }

    public static void main(String[] args) throws InterruptedException {
        int accountsCount = args.length > 0 ? Integer.parseInt(args[0]) : 100;
        int threadsCount = args.length > 1 ? Integer.parseInt(args[1]) : 5000;

        Bank bank = new Bank();
        Random random = new Random();
        for (int i = 0; i < accountsCount; i++) {
            bank.openAccount(random.nextInt(10_000));
        }

        long before = bank.totalBalance();
        System.out.printf("ACCOUNTS %d%nTHREADS %d%nTOTAL BEFORE %d%n", accountsCount, threadsCount, before);

        TransferStats stats = TransferStats.run(bank, threadsCount, 100);

        long after = bank.totalBalance();
        System.out.printf("TOTAL AFTER  %d%n", after);
        System.out.printf("TRANSFERS OK %d, REJECTED %d%n", stats.success(), stats.rejected());
        System.out.printf("MIN BALANCE %d%n", bank.getAccounts().stream().mapToInt(Account::getBalance).min().orElse(0));
        System.out.printf("TIME %.2fms%n", stats.timeMs());
        System.out.println(before == after ? "RESULT: sums match" : "RESULT: sums DO NOT match");
    }
}
