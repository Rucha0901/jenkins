/*
 * The MIT License
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 */

package hudson.triggers;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.lessThanOrEqualTo;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import hudson.model.Item;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SlowTriggerAdminMonitorTest {

    private int originalMaxEntries;

    @BeforeEach
    void setUp() {
        originalMaxEntries = SlowTriggerAdminMonitor.MAX_ENTRIES;
    }

    @AfterEach
    void tearDown() {
        SlowTriggerAdminMonitor.MAX_ENTRIES = originalMaxEntries;
    }

    @Test
    void reportIgnoresWhenMaxEntriesIsZeroOrNegative() {
        SlowTriggerAdminMonitor monitor = new SlowTriggerAdminMonitor();

        SlowTriggerAdminMonitor.MAX_ENTRIES = 0;
        monitor.report(Trigger1.class, "job-zero", 100L);
        assertTrue(monitor.getErrors().isEmpty());
        assertFalse(monitor.isActivated());

        SlowTriggerAdminMonitor.MAX_ENTRIES = -5;
        monitor.report(Trigger1.class, "job-negative", 100L);
        assertTrue(monitor.getErrors().isEmpty());
        assertFalse(monitor.isActivated());
    }

    @Test
    void reportEvictsDownToReducedMaxEntries() {
        SlowTriggerAdminMonitor monitor = new SlowTriggerAdminMonitor();
        SlowTriggerAdminMonitor.MAX_ENTRIES = 3;

        monitor.report(Trigger1.class, "job-1", 100L);
        monitor.report(Trigger2.class, "job-2", 100L);
        monitor.report(Trigger3.class, "job-3", 100L);
        assertThat(monitor.getErrors().size(), is(3));

        SlowTriggerAdminMonitor.MAX_ENTRIES = 1;
        monitor.report(Trigger4.class, "job-4", 100L);
        assertThat(monitor.getErrors().size(), is(1));
        assertTrue(monitor.getErrors().containsKey(Trigger4.class.getName()));
    }

    @Test
    void reportConcurrentCallsRespectMaxEntries() throws Exception {
        SlowTriggerAdminMonitor monitor = new SlowTriggerAdminMonitor();
        SlowTriggerAdminMonitor.MAX_ENTRIES = 3;

        List<Class<? extends TriggerDescriptor>> triggers = List.of(
                Trigger1.class,
                Trigger2.class,
                Trigger3.class,
                Trigger4.class,
                Trigger5.class,
                Trigger6.class,
                Trigger7.class,
                Trigger8.class,
                Trigger9.class,
                Trigger10.class);

        ExecutorService executor = Executors.newFixedThreadPool(triggers.size());
        try {
            for (int round = 0; round < 20; round++) {
                monitor.clear();
                CountDownLatch startGate = new CountDownLatch(1);
                List<Future<?>> futures = new ArrayList<>(triggers.size());
                final int currentRound = round;
                for (int i = 0; i < triggers.size(); i++) {
                    final Class<? extends TriggerDescriptor> trigger = triggers.get(i);
                    final int index = i;
                    futures.add(executor.submit(() -> {
                        startGate.await();
                        monitor.report(trigger, "job-" + currentRound + "-" + index, 100L + index);
                        return null;
                    }));
                }
                startGate.countDown();
                for (Future<?> future : futures) {
                    future.get();
                }
                assertThat(monitor.getErrors().size(), lessThanOrEqualTo(3));
                assertThat(monitor.getErrors().size(), equalTo(3));
            }
        } finally {
            executor.shutdownNow();
        }
    }

    private abstract static class BaseTriggerDescriptor extends TriggerDescriptor {
        @Override
        public boolean isApplicable(Item item) {
            return true;
        }
    }

    private static final class Trigger1 extends BaseTriggerDescriptor {}

    private static final class Trigger2 extends BaseTriggerDescriptor {}

    private static final class Trigger3 extends BaseTriggerDescriptor {}

    private static final class Trigger4 extends BaseTriggerDescriptor {}

    private static final class Trigger5 extends BaseTriggerDescriptor {}

    private static final class Trigger6 extends BaseTriggerDescriptor {}

    private static final class Trigger7 extends BaseTriggerDescriptor {}

    private static final class Trigger8 extends BaseTriggerDescriptor {}

    private static final class Trigger9 extends BaseTriggerDescriptor {}

    private static final class Trigger10 extends BaseTriggerDescriptor {}
}
