package org.nodel.threading;

/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Timer;
import java.util.TimerTask;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

public class TimersTest {

    @Test
    public void timerThreadKeepsWakingWhenItsNextTaskIsFarOff() throws InterruptedException {
        Timer timer = Timers.createTimerThread("test timer", 10);

        TimerTask farOff = new TimerTask() {

            @Override
            public void run() {
            }

        };
        timer.schedule(farOff, TimeUnit.DAYS.toMillis(365));

        // (cancelled only once the thread is asleep, as it would otherwise be dropped on the way there)
        Thread.sleep(200);
        farOff.cancel();

        Thread.sleep(500);

        // cancelled tasks are dropped whenever the thread wakes, so none should be left to purge
        assertEquals(0, timer.purge());
    }

}
