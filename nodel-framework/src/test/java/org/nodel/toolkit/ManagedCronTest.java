package org.nodel.toolkit;

/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.joda.time.DateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.nodel.GitHubIssue;
import org.nodel.Handler.H0;
import org.nodel.Handler.H1;
import org.nodel.threading.CallbackQueue;
import org.nodel.threading.CapturingTimers;
import org.nodel.threading.ThreadPool;

/**
 * Deterministic scheduling tests: time is simulated and the timer layer is captured,
 * so fires are driven by hand at exact simulated instants.
 */
@GitHubIssue("https://github.com/museumsvictoria/nodel/issues/411")
public class ManagedCronTest {

    private final static ZoneId MELBOURNE = ZoneId.of("Australia/Melbourne");

    /**
     * Where the simulated clock starts (a Thursday).
     */
    private final static ZonedDateTime T0 = ZonedDateTime.of(2026, 7, 16, 10, 0, 30, 0, MELBOURNE);

    private CapturingTimers _timers;

    /**
     * Executes inline so tests stay single-threaded and deterministic.
     * (one static instance: ThreadPool registers a uniquely-named diagnostics counter)
     */
    private final static ThreadPool s_inlinePool = new ThreadPool("_inline (test)", 1) {

        @Override
        public void execute(Runnable runnable) {
            runnable.run();
        }

    };

    /**
     * What happens while a fire waits its turn behind another callback.
     */
    private Runnable _whileQueued;

    private AtomicInteger _fires;

    private long _nowMillis;

    @BeforeEach
    public void setup() {
        _timers = new CapturingTimers();
        _whileQueued = () -> {};
        _fires = new AtomicInteger();
        _nowMillis = T0.toInstant().toEpochMilli();
    }

    private ManagedCron createCron(String expression, String timeZone, boolean stopped) {
        return createCron(_fires::incrementAndGet, expression, timeZone, stopped);
    }

    private ManagedCron createCron(H0 callback, String expression, String timeZone, boolean stopped) {
        CallbackQueue callbackQueue = new CallbackQueue() {

            @Override
            public void handle(H0 queued, H1<Exception> errorHandler) {
                _whileQueued.run();
                super.handle(queued, errorHandler);
            }

        };

        return new ManagedCron(callback, expression, timeZone, stopped, () -> {}, _timers, s_inlinePool, exc -> {}, callbackQueue) {

            @Override
            protected long currentTimeMillis() {
                return _nowMillis;
            }

        };
    }

    /**
     * Delivers the pending fire exactly on time.
     */
    private void fire(ManagedCron cron) {
        _nowMillis = cron.getNextExecution().getMillis();
        _timers.last().task.run();
    }

    private static long millis(ZonedDateTime value) {
        return value.toInstant().toEpochMilli();
    }

    @Test
    public void rejectsInvalidExpressionAtConstruction() {
        assertThrows(IllegalArgumentException.class, () -> createCron("61 * * * *", null, false));
        assertThrows(IllegalArgumentException.class, () -> createCron("* * * *", null, false));
        assertThrows(IllegalArgumentException.class, () -> createCron("* * * * *", "Not/AZone", false));
    }

    @Test
    public void startSchedulesTheNextMinuteBoundary() {
        ManagedCron cron = createCron("* * * * *", "Australia/Melbourne", false);
        assertTrue(cron.isStopped());
        assertNull(cron.getNextExecution());

        cron.start();

        assertTrue(cron.isStarted());

        ZonedDateTime expected = ZonedDateTime.of(2026, 7, 16, 10, 1, 0, 0, MELBOURNE);
        assertEquals(millis(expected), cron.getNextExecution().getMillis());
        assertEquals(1, _timers.scheduled.size());
        assertEquals(30_000, _timers.last().delay);
    }

    @Test
    public void startIsIdempotent() {
        ManagedCron cron = createCron("* * * * *", null, false);
        cron.start();
        cron.start();

        assertEquals(1, _timers.scheduled.size());
    }

    @Test
    public void usesTheHostTimezoneByDefault() {
        assertEquals(ZoneId.systemDefault().getId(), createCron("* * * * *", null, false).getTimeZone());
    }

    @Test
    public void stopClearsThePendingFire() {
        ManagedCron cron = createCron("* * * * *", null, false);
        cron.start();
        cron.stop();

        assertTrue(cron.isStopped());
        assertNull(cron.getNextExecution());
        assertTrue(_timers.last().task.isCancelled());
    }

    @Test
    public void stoppedTaskDoesNotFire() {
        ManagedCron cron = createCron("* * * * *", null, false);
        cron.start();

        CapturingTimers.Scheduled pending = _timers.last();
        cron.stop();

        _nowMillis += 30_000;
        pending.task.run();

        assertEquals(0, _fires.get());
    }

    @Test
    public void stopSuppressesFireWaitingForCallbackQueue() {
        ManagedCron cron = createCron("* * * * *", "Australia/Melbourne", false);
        cron.start();

        _whileQueued = cron::stop;
        fire(cron);

        assertEquals(0, _fires.get());
        assertNull(cron.getLastFired());
        assertNull(cron.getNextExecution());
    }

    @Test
    public void closeSuppressesFireWaitingForCallbackQueue() {
        ManagedCron cron = createCron("* * * * *", "Australia/Melbourne", false);
        cron.start();

        _whileQueued = cron::close;
        fire(cron);

        assertEquals(0, _fires.get());
        assertNull(cron.getLastFired());
        assertNull(cron.getNextExecution());
    }

    @Test
    public void reconfigureSuppressesQueuedFireAndKeepsReplacement() {
        ManagedCron cron = createCron("* * * * *", "Australia/Melbourne", false);
        cron.start();

        _whileQueued = () -> cron.setExpression("0 12 * * *");
        fire(cron);

        ZonedDateTime midday = ZonedDateTime.of(2026, 7, 16, 12, 0, 0, 0, MELBOURNE);
        assertEquals(0, _fires.get());
        assertNull(cron.getLastFired());
        assertEquals(millis(midday), cron.getNextExecution().getMillis());

        _whileQueued = () -> {};
        fire(cron);
        assertEquals(1, _fires.get());
    }

    @Test
    public void firesOnTimeAndReschedules() {
        ManagedCron cron = createCron("* * * * *", "Australia/Melbourne", false);
        cron.start();

        _nowMillis = millis(ZonedDateTime.of(2026, 7, 16, 10, 1, 0, 0, MELBOURNE));
        _timers.last().task.run();

        assertEquals(1, _fires.get());
        assertNotNull(cron.getLastFired());

        ZonedDateTime following = ZonedDateTime.of(2026, 7, 16, 10, 2, 0, 0, MELBOURNE);
        assertEquals(millis(following), cron.getNextExecution().getMillis());
        assertEquals(2, _timers.scheduled.size());
        assertEquals(60_000, _timers.last().delay);
    }

    @Test
    public void callbackSeesLastFiredAndTheFollowingExecution() {
        AtomicReference<DateTime> lastDuringCallback = new AtomicReference<>();
        AtomicReference<DateTime> nextDuringCallback = new AtomicReference<>();
        ManagedCron[] cronRef = new ManagedCron[1];

        H0 callback = () -> {
            _fires.incrementAndGet();
            lastDuringCallback.set(cronRef[0].getLastFired());
            nextDuringCallback.set(cronRef[0].getNextExecution());
        };

        cronRef[0] = createCron(callback, "* * * * *", "Australia/Melbourne", false);
        cronRef[0].start();

        _nowMillis = millis(ZonedDateTime.of(2026, 7, 16, 10, 1, 0, 0, MELBOURNE));
        _timers.last().task.run();

        assertEquals(1, _fires.get());
        assertNotNull(lastDuringCallback.get());
        assertEquals(_nowMillis, lastDuringCallback.get().getMillis());

        ZonedDateTime following = ZonedDateTime.of(2026, 7, 16, 10, 2, 0, 0, MELBOURNE);
        assertEquals(millis(following), nextDuringCallback.get().getMillis());
        assertEquals(lastDuringCallback.get(), cronRef[0].getLastFired());
    }

    @Test
    public void selfStopPreservesLastFiredWithoutRearming() {
        ManagedCron[] cronRef = new ManagedCron[1];
        H0 callback = () -> {
            _fires.incrementAndGet();
            cronRef[0].stop();
        };

        cronRef[0] = createCron(callback, "* * * * *", "Australia/Melbourne", false);
        cronRef[0].start();

        fire(cronRef[0]);

        assertEquals(1, _fires.get());
        assertNotNull(cronRef[0].getLastFired());
        assertEquals(_nowMillis, cronRef[0].getLastFired().getMillis());
        assertTrue(cronRef[0].isStopped());
        assertNull(cronRef[0].getNextExecution());
        assertEquals(1, _timers.scheduled.size());
    }

    @Test
    public void selfReconfigurationWinsOverCallbackCompletion() {
        ManagedCron[] cronRef = new ManagedCron[1];
        H0 callback = () -> {
            _fires.incrementAndGet();
            cronRef[0].setExpression("0 12 * * *");
        };

        cronRef[0] = createCron(callback, "* * * * *", "Australia/Melbourne", false);
        cronRef[0].start();

        fire(cronRef[0]);

        ZonedDateTime midday = ZonedDateTime.of(2026, 7, 16, 12, 0, 0, 0, MELBOURNE);
        assertEquals(1, _fires.get());
        assertNotNull(cronRef[0].getLastFired());
        assertEquals("0 12 * * *", cronRef[0].getExpression());
        assertEquals(millis(midday), cronRef[0].getNextExecution().getMillis());
        assertEquals(2, _timers.scheduled.size());
    }

    @Test
    public void delayedFireCoalescesToASingleInvocation() {
        ManagedCron cron = createCron("* * * * *", "Australia/Melbourne", false);
        cron.start();

        // deliver 5 minutes late
        _nowMillis = millis(ZonedDateTime.of(2026, 7, 16, 10, 6, 0, 0, MELBOURNE));
        _timers.last().task.run();

        assertEquals(1, _fires.get());

        ZonedDateTime lookedForward = ZonedDateTime.of(2026, 7, 16, 10, 7, 0, 0, MELBOURNE);
        assertEquals(millis(lookedForward), cron.getNextExecution().getMillis());
    }

    @Test
    public void fireThatIsHoursLateIsSkipped() {
        ManagedCron cron = createCron("0 22 * * *", "Australia/Melbourne", false);
        cron.start();

        // the clock is put right, having been behind since yesterday
        _nowMillis = millis(ZonedDateTime.of(2026, 7, 17, 7, 0, 0, 0, MELBOURNE));
        _timers.last().task.run();

        assertEquals(0, _fires.get());
        ZonedDateTime tonight = ZonedDateTime.of(2026, 7, 17, 22, 0, 0, 0, MELBOURNE);
        assertEquals(millis(tonight), cron.getNextExecution().getMillis());
    }

    @Test
    public void earlyWakeSleepsOutTheRemainderWithoutFiring() {
        ManagedCron cron = createCron("* * * * *", "Australia/Melbourne", false);
        cron.start();

        CapturingTimers.Scheduled pending = _timers.last();

        // deliver 10 s early
        _nowMillis += 20_000;
        pending.task.run();

        assertEquals(0, _fires.get());
        assertEquals(2, _timers.scheduled.size());
        assertEquals(10_000, _timers.last().delay);

        _nowMillis += 10_000;
        _timers.last().task.run();
        assertEquals(1, _fires.get());
    }

    @Test
    public void clockGoingBackWhileQueuedDoesNotFireEarly() {
        ManagedCron cron = createCron("* * * * *", "Australia/Melbourne", false);
        cron.start();

        _whileQueued = () -> _nowMillis -= 10_000;
        fire(cron);

        assertEquals(0, _fires.get());
        assertEquals(10_000, _timers.last().delay);
    }

    @Test
    public void clockGoingBackDuringTheCallbackDoesNotRepeatTheRun() {
        ManagedCron cron = createCron(() -> _nowMillis -= 10_000, "* * * * *", "Australia/Melbourne", false);
        cron.start();

        fire(cron);

        ZonedDateTime following = ZonedDateTime.of(2026, 7, 16, 10, 2, 0, 0, MELBOURNE);
        assertEquals(millis(following), cron.getNextExecution().getMillis());
    }

    @Test
    public void clockGoingFarBackDuringTheCallbackIsFollowed() {
        ManagedCron cron = createCron(() -> _nowMillis -= 5 * 3600_000, "* * * * *", "Australia/Melbourne", false);
        cron.start();
        fire(cron);

        _nowMillis += 60_000;
        _timers.last().task.run();

        ZonedDateTime soon = ZonedDateTime.of(2026, 7, 16, 5, 3, 0, 0, MELBOURNE);
        assertEquals(millis(soon), cron.getNextExecution().getMillis());
    }

    @Test
    public void clockGoingBackWhileWaitingIsFollowed() {
        ManagedCron cron = createCron("0 9 * * *", "Australia/Melbourne", false);
        cron.start();
        assertEquals(17, cron.getNextExecution().getDayOfMonth());

        // 10:00 becomes 08:00, so there is another 09:00 today
        _nowMillis -= 2 * 3600_000;
        _timers.last().task.run();

        ZonedDateTime today = ZonedDateTime.of(2026, 7, 16, 9, 0, 0, 0, MELBOURNE);
        assertEquals(millis(today), cron.getNextExecution().getMillis());
        assertEquals(0, _fires.get());

        fire(cron);
        assertEquals(1, _fires.get());
    }

    @Test
    public void clockIsCheckedWhileWaitingWithoutUsingTheThreadPool() {
        AtomicInteger queued = new AtomicInteger();
        _whileQueued = queued::incrementAndGet;

        ManagedCron cron = createCron("0 12 * * *", "Australia/Melbourne", false);
        cron.start();
        assertEquals(60_000, _timers.last().delay);

        _nowMillis += 60_000;
        _timers.last().task.run();
        assertEquals(60_000, _timers.last().delay);
        assertEquals(0, queued.get());

        // the clock is put forward, past midday
        _nowMillis = millis(ZonedDateTime.of(2026, 7, 16, 13, 0, 0, 0, MELBOURNE));
        _timers.last().task.run();
        assertEquals(1, _fires.get());
    }

    @Test
    public void failingCallbackDoesNotEndTheSchedule() {
        ManagedCron cron = createCron(() -> {
            throw new IllegalStateException("(expected)");
        }, "* * * * *", "Australia/Melbourne", false);
        cron.start();

        fire(cron);

        assertEquals(2, _timers.scheduled.size());
        assertEquals(60_000, _timers.last().delay);
    }

    @Test
    public void setExpressionReschedulesInPlace() {
        ManagedCron cron = createCron("* * * * *", "Australia/Melbourne", false);
        cron.start();

        cron.setExpression("0 12 * * *");

        assertEquals("0 12 * * *", cron.getExpression());
        ZonedDateTime midday = ZonedDateTime.of(2026, 7, 16, 12, 0, 0, 0, MELBOURNE);
        assertEquals(millis(midday), cron.getNextExecution().getMillis());

        // the superseded task can no longer fire
        assertTrue(_timers.scheduled.get(0).task.isCancelled());
        _timers.scheduled.get(0).task.run();
        assertEquals(0, _fires.get());
    }

    @Test
    public void invalidReconfigurationLeavesScheduleInPlace() {
        ManagedCron cron = createCron("* * * * *", "Australia/Melbourne", false);
        cron.start();

        long before = cron.getNextExecution().getMillis();

        assertThrows(IllegalArgumentException.class, () -> cron.setExpression("nope"));
        assertThrows(IllegalArgumentException.class, () -> cron.setTimeZone("Not/AZone"));

        assertEquals("* * * * *", cron.getExpression());
        assertEquals("Australia/Melbourne", cron.getTimeZone());
        assertEquals(before, cron.getNextExecution().getMillis());
        assertFalse(_timers.last().task.isCancelled());
    }

    @Test
    public void setTimeZoneReschedules() {
        ManagedCron cron = createCron("0 12 * * *", "Australia/Melbourne", false);
        cron.start();

        cron.setTimeZone("Pacific/Auckland");

        assertEquals("Pacific/Auckland", cron.getTimeZone());
        // T0 (10:00:30 Melbourne) is 12:00:30 in Auckland — its midday has just passed
        ZonedDateTime aucklandMidday = ZonedDateTime.of(2026, 7, 17, 12, 0, 0, 0, ZoneId.of("Pacific/Auckland"));
        assertEquals(millis(aucklandMidday), cron.getNextExecution().getMillis());
    }

    @Test
    public void reconfigureWhileStoppedStaysStopped() {
        ManagedCron cron = createCron("* * * * *", null, false);

        cron.setExpression("0 12 * * *");

        assertTrue(cron.isStopped());
        assertNull(cron.getNextExecution());
        assertEquals(0, _timers.scheduled.size());
    }

    @Test
    public void exposesDescriptionAndPreviousExecution() {
        ManagedCron cron = createCron("0 9 * * 1-5", "Australia/Melbourne", false);

        assertEquals("at 09:00 on Mondays to Fridays", cron.getDescription());

        ZonedDateTime thursday9am = ZonedDateTime.of(2026, 7, 16, 9, 0, 0, 0, MELBOURNE);
        assertEquals(millis(thursday9am), cron.getPreviousExecution().getMillis());

        assertNull(cron.getLastFired());
    }

    @Test
    public void neverFiringExpressionStaysDormant() {
        ManagedCron cron = createCron("0 0 30 2 *", null, false);
        cron.start();

        assertTrue(cron.isStarted());
        assertNull(cron.getNextExecution());
        assertEquals(0, _timers.scheduled.size());
    }

    @Test
    public void closePreventsFurtherUse() {
        ManagedCron cron = createCron("* * * * *", null, false);
        cron.start();

        CapturingTimers.Scheduled pending = _timers.last();
        cron.close();

        assertTrue(cron.isStopped());
        assertNull(cron.getNextExecution());

        _nowMillis += 60_000;
        pending.task.run();
        assertEquals(0, _fires.get());

        cron.start();
        assertTrue(cron.isStopped());
        assertEquals(1, _timers.scheduled.size());
    }

    @Test
    public void closeBeforeStartIsSafe() {
        ManagedCron cron = createCron("* * * * *", null, true);
        cron.close();

        assertTrue(cron.isStopped());
    }

    @Test
    public void dstOverlapOccurrenceFiresOnce() {
        // Melbourne fall-back 2026-04-05: wall-clock 02:30 happens twice
        _nowMillis = millis(ZonedDateTime.of(2026, 4, 4, 12, 0, 0, 0, MELBOURNE));

        ManagedCron cron = createCron(() -> {
            _fires.incrementAndGet();
            _nowMillis += 5_000;
        }, "30 2 * * *", "Australia/Melbourne", false);
        cron.start();

        ZonedDateTime firstPass = ZonedDateTime.of(2026, 4, 5, 2, 30, 0, 0, MELBOURNE).withEarlierOffsetAtOverlap();
        assertEquals(millis(firstPass), cron.getNextExecution().getMillis());

        _nowMillis = millis(firstPass);
        _timers.last().task.run();

        assertEquals(1, _fires.get());
        ZonedDateTime nextDay = ZonedDateTime.of(2026, 4, 6, 2, 30, 0, 0, MELBOURNE);
        assertEquals(millis(nextDay), cron.getNextExecution().getMillis());
    }

}
