package org.example;

import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;

public class Account {
    private final int id;
    private int balance;
    private final Lock lock = new ReentrantLock();

    public Account(int id, int balance) {
        if (balance < 0) {
            throw new IllegalArgumentException("balance must be >= 0");
        }
        this.id = id;
        this.balance = balance;
    }

    public int getId() {
        return id;
    }

    public int getBalance() {
        return balance;
    }

    Lock getLock() {
        return lock;
    }

    void withdraw(int amount) {
        if (amount > balance) {
            throw new IllegalStateException("insufficient funds on account " + id);
        }
        balance -= amount;
    }

    void deposit(int amount) {
        balance += amount;
    }
}
