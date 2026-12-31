package org.nodel.threading;

/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.ref.WeakReference;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

public class TimersTest {

    private final static Timers s_timers = new Timers("_test");

    @Test
    public void repeatingTaskSurvivesAnError() throws InterruptedException {
        CountDownLatch runs = new CountDownLatch(3);

        TimerTask task = s_timers.schedule(new TimerTask() {

            @Override
            public void run() {
                runs.countDown();
                throw new Error("(expected)");
            }

        }, 1, 1);

        assertTrue(runs.await(10, TimeUnit.SECONDS));
        task.cancel();
    }

    @Test
    public void repeatingTaskCanCancelItselfOnItsFirstRun() throws InterruptedException {
        AtomicInteger runs = new AtomicInteger();

        // (many, as the first run can come before 'schedule' has returned)
        for (int i = 0; i < 1000; i++) {
            s_timers.schedule(new TimerTask() {

                @Override
                public void run() {
                    runs.incrementAndGet();
                    cancel();
                }

            }, 0, 1);
        }

        Thread.sleep(500);
        assertEquals(1000, runs.get());
    }

    @Test
    public void cancelledTaskIsReleasedLongBeforeItIsDue() throws InterruptedException {
        // (a node's timer refers to its whole script)
        WeakReference<TimerTask> task = new WeakReference<>(s_timers.schedule(new TimerTask() {

            @Override
            public void run() {
            }

        }, 3600_000));

        task.get().cancel();

        for (int i = 0; i < 100 && task.get() != null; i++) {
            System.gc();
            Thread.sleep(50);
        }
        assertNull(task.get());
    }

}
