package org.example;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class BankTest {

    private static Bank randomBank(int accounts) {
        Bank bank = new Bank();
        Random random = new Random(42);
        for (int i = 0; i < accounts; i++) {
            bank.openAccount(random.nextInt(10_000));
        }
        return bank;
    }

    // Сума через Fork/Join має збігатися з послідовною
    @Test
    void forkJoinTotalMatchesSequentialSum() {
        Bank bank = randomBank(10_000);
        long sequential = bank.getAccounts().stream().mapToLong(Account::getBalance).sum();
        assertEquals(sequential, bank.totalBalance());
    }

    @Test
    void emptyBankHasZeroTotal() {
        assertEquals(0, new Bank().totalBalance());
    }

    @Test
    void simpleTransferMovesMoney() {
        Bank bank = new Bank();
        Account a = bank.openAccount(100);
        Account b = bank.openAccount(50);
        assertTrue(bank.transfer(a, b, 30));
        assertEquals(70, a.getBalance());
        assertEquals(80, b.getBalance());
    }

    @Test
    void transferWithInsufficientFundsIsRejected() {
        Bank bank = new Bank();
        Account a = bank.openAccount(10);
        Account b = bank.openAccount(0);
        assertFalse(bank.transfer(a, b, 11));
        assertEquals(10, a.getBalance());
        assertEquals(0, b.getBalance());
    }

    @Test
    void transferToSameAccountDoesNothing() {
        Bank bank = new Bank();
        Account a = bank.openAccount(10);
        assertFalse(bank.transfer(a, a, 5));
        assertEquals(10, a.getBalance());
    }

    @Test
    void nonPositiveAmountIsRejected() {
        Bank bank = new Bank();
        Account a = bank.openAccount(10);
        Account b = bank.openAccount(10);
        assertThrows(IllegalArgumentException.class, () -> bank.transfer(a, b, 0));
        assertThrows(IllegalArgumentException.class, () -> bank.transfer(a, b, -5));
    }

    // Зустрічні перекази між двома рахунками
    @Test
    void oppositeTransfersDoNotDeadlock() {
        Bank bank = new Bank();
        Account a = bank.openAccount(1_000_000);
        Account b = bank.openAccount(1_000_000);
        assertTimeoutPreemptively(Duration.ofSeconds(10), () -> {
            Thread t1 = new Thread(() -> { for (int i = 0; i < 200_000; i++) bank.transfer(a, b, 1); });
            Thread t2 = new Thread(() -> { for (int i = 0; i < 200_000; i++) bank.transfer(b, a, 1); });
            t1.start();
            t2.start();
            t1.join();
            t2.join();
        });
        assertEquals(2_000_000, bank.totalBalance());
    }

    @ParameterizedTest(name = "accounts={0}, threads={1}")
    @CsvSource({"10, 1000", "50, 2000", "100, 5000", "500, 5000"})
    void totalBalanceIsPreserved(int accounts, int threads) throws InterruptedException {
        Bank bank = randomBank(accounts);
        long before = bank.totalBalance();

        TransferStats stats = assertTimeoutPreemptively(Duration.ofSeconds(60),
                () -> TransferStats.run(bank, threads, 100));

        long after = bank.totalBalance();
        System.out.printf("accounts=%-4d threads=%-5d before=%-8d after=%-8d ok=%-7d rejected=%-6d time=%.2f ms%n",
                accounts, threads, before, after, stats.success(), stats.rejected(), stats.timeMs());

        assertEquals(before, after);
        assertEquals(threads * 100, stats.success() + stats.rejected());
        bank.getAccounts().forEach(acc -> assertTrue(acc.getBalance() >= 0));
    }
}
