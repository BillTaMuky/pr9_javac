package org.example;

import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;

// Потокобезпечний кільцевий буфер на замкненому в кільце зв'язному списку
public class RingBuffer<T> {

    private static final class Node<T> {
        T value;
        Node<T> next;
    }

    private final int capacity;
    private Node<T> head; // звідси читаємо
    private Node<T> tail; // сюди пишемо
    private int size;

    // Умовні змінні: окремо чекаємо на "є місце" і "є дані"
    private final Lock lock = new ReentrantLock();
    private final Condition notFull = lock.newCondition();
    private final Condition notEmpty = lock.newCondition();

    public RingBuffer(int capacity) {
        if (capacity < 1) {
            throw new IllegalArgumentException("capacity must be >= 1");
        }
        this.capacity = capacity;

        // Один вузол зайвий: head == tail означає порожній буфер, тому повний відрізняється від порожнього
        Node<T> first = new Node<>();
        Node<T> current = first;
        for (int i = 0; i < capacity; i++) {
            current.next = new Node<>();
            current = current.next;
        }
        current.next = first;
        head = first;
        tail = first;
    }

    public void put(T value) throws InterruptedException {
        lock.lock();
        try {
            while (tail.next == head) { // буфер повний
                notFull.await();
            }
            tail.value = value;
            tail = tail.next;
            size++;
            notEmpty.signal();
        } finally {
            lock.unlock();
        }
    }

    public T take() throws InterruptedException {
        lock.lock();
        try {
            while (head == tail) { // буфер порожній
                notEmpty.await();
            }
            T value = head.value;
            head.value = null;
            head = head.next;
            size--;
            notFull.signal();
            return value;
        } finally {
            lock.unlock();
        }
    }

    public int size() {
        lock.lock();
        try {
            return size;
        } finally {
            lock.unlock();
        }
    }

    public boolean isEmpty() {
        lock.lock();
        try {
            return head == tail;
        } finally {
            lock.unlock();
        }
    }

    public boolean isFull() {
        lock.lock();
        try {
            return tail.next == head;
        } finally {
            lock.unlock();
        }
    }

    public int capacity() {
        return capacity;
    }
}
