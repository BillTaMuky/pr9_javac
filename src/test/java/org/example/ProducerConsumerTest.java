package org.example;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

class ProducerConsumerTest {

    private static final Pattern FORMAT = Pattern.compile(
            "Потік No (\\d+) переклав повідомлення «Потік No (\\d+) згенерував повідомлення \\d+»");

    @Test
    void mainThreadReadsHundredMessagesInRightFormat() {
        ProducerConsumer app = new ProducerConsumer(10);
        app.start(5, 2);
        Set<Integer> producers = new HashSet<>();
        Set<Integer> translators = new HashSet<>();

        assertTimeoutPreemptively(Duration.ofSeconds(10), () -> {
            for (int i = 0; i < 100; i++) {
                String msg = app.take();
                Matcher m = FORMAT.matcher(msg);
                assertTrue(m.matches(), "bad format: " + msg);
                translators.add(Integer.parseInt(m.group(1)));
                producers.add(Integer.parseInt(m.group(2)));
            }
        });

        System.out.println("producers seen: " + producers + ", translators seen: " + translators);
        assertTrue(Set.of(1, 2, 3, 4, 5).containsAll(producers));
        assertTrue(Set.of(6, 7).containsAll(translators));
    }

    @Test
    void workerThreadsAreDaemons() {
        new ProducerConsumer(5).start(5, 2);
        long workers = Thread.getAllStackTraces().keySet().stream()
                .filter(t -> t.getName().startsWith("pc-worker-"))
                .peek(t -> assertTrue(t.isDaemon(), t.getName() + " is not daemon"))
                .count();
        assertTrue(workers >= 7);
    }

    @Test
    void messagesAreNotDuplicated() {
        ProducerConsumer app = new ProducerConsumer(10);
        app.start(5, 2);
        Set<String> seen = new HashSet<>();
        assertTimeoutPreemptively(Duration.ofSeconds(10), () -> {
            for (int i = 0; i < 1000; i++) {
                assertTrue(seen.add(app.take()));
            }
        });
        assertEquals(1000, seen.size());
    }
}
