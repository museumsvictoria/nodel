package org.nodel.toolkit;

/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

import java.io.Closeable;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import org.joda.time.DateTime;
import org.nodel.Handler.H0;
import org.nodel.Handler.H1;
import org.nodel.cron.CronExpressions;
import org.nodel.cron.CronExpressions.CompiledExpression;
import org.nodel.threading.CallbackQueue;
import org.nodel.threading.ThreadPool;
import org.nodel.threading.Timers;

/**
 * A managed CRON schedule (see CronExpressions for the expression rules): a one-shot
 * ManagedTimer that is re-aimed at the next occurrence each time it fires.
 *
 * A fire that arrives late (e.g. after system suspension or heavy load) still occurs once, unless it is hours late.
 * Occurrences missed by then, or while the host or node was down, are never replayed.
 * If the wall-clock is set back, the schedule carries on from the new time.
 */
public class ManagedCron implements Closeable {

    /**
     * How often (in millis) to check the wall-clock while waiting, as changing it moves an occurrence closer or further away.
     */
    private final static long CLOCK_CHECK_INTERVAL = 60000;

    /**
     * How late a fire can be (in hours). Beyond that the wall-clock was probably wrong until now, as on a computer
     * without a battery for its clock, and running last night's schedule in the morning could do harm.
     * (the usual Linux cron has the same limit)
     */
    private final static int LATE_LIMIT = 3;

    private Object _lock = new Object();

    private boolean _shutdown;

    /**
     * Holds one delay at a time (never an interval)
     */
    private ManagedTimer _timer;

    /**
     * The registered callback (fixed for this schedule)
     */
    private H0 _callback;

    /**
     * The expression, as provided.
     */
    private String _expression;

    /**
     * (parsed and validated form of '_expression')
     */
    private CompiledExpression _cron;

    /**
     * The effective timezone (the host timezone unless one was provided).
     */
    private ZoneId _zone;

    /**
     * Whether the schedule is running.
     */
    private boolean _started;

    /**
     * The occurrence being waited for or, until the timer is re-aimed, the one in progress
     * (null when the expression can never fire).
     * (volatile because the timer thread mustn't use '_lock', which is held when calling '_timer')
     */
    private volatile ZonedDateTime _target;

    /**
     * What the wall-clock read (in millis) when it was last checked.
     */
    private volatile long _lastCheck;

    /**
     * (cleared by any stop or reconfiguration made while the callback is in progress)
     */
    private boolean _reaimAfterCallback;

    /**
     * (see getter)
     */
    private DateTime _lastFired;

    /**
     * (throws IllegalArgumentException on an invalid expression or timezone)
     */
    public ManagedCron(H0 callback, String expression, String timeZone, boolean stoppedAtFirst, H0 threadStateHandler, Timers timerThreads, ThreadPool threadPool, H1<Exception> exceptionHandler, CallbackQueue callbackQueue) {
        _timer = new ManagedTimer(this::handleTimer, stoppedAtFirst, threadStateHandler, timerThreads, threadPool, exceptionHandler, callbackQueue) {

            @Override
            protected long getRemainingDelay() {
                ZonedDateTime target = _target;
                long now = currentTimeMillis();
                boolean wentBack = now < _lastCheck;
                _lastCheck = now;

                // (an earlier occurrence might be due once the wall-clock has gone back, so look again)
                return target == null || wentBack ? 0 : timeToWait(target);
            }

        };
        _callback = callback;

        _cron = CronExpressions.parse(expression);
        _expression = expression.trim();

        _zone = CronExpressions.resolveTimeZone(timeZone);
    }

    /**
     * The wall-clock (overridable for deterministic testing).
     */
    protected long currentTimeMillis() {
        return System.currentTimeMillis();
    }

    /**
     * ('currentTimeMillis' as a zoned timestamp)
     */
    private ZonedDateTime now() {
        return ZonedDateTime.ofInstant(Instant.ofEpochMilli(currentTimeMillis()), _zone);
    }

    /**
     * The first occurrence after the one in progress and after now: coalesces any missed while
     * delayed and doesn't repeat '_target' if the wall-clock steps back a little (assumes locked).
     */
    private ZonedDateTime followingOccurrence() {
        // (searching from now straight away could repeat a daily run in the hour that the clock goes back)
        ZonedDateTime following = CronExpressions.nextOccurrence(_cron, _target);
        ZonedDateTime now = now();
        return following == null || following.isAfter(now) ? following : CronExpressions.nextOccurrence(_cron, now);
    }

    /**
     * How long (in millis) until an occurrence or the next clock check, whichever comes first.
     */
    private long timeToWait(ZonedDateTime target) {
        return Math.min(CLOCK_CHECK_INTERVAL, target.toInstant().toEpochMilli() - currentTimeMillis());
    }

    /**
     * Aims the timer at an occurrence (assumes locked).
     */
    private void aimAt(ZonedDateTime target) {
        _reaimAfterCallback = false;
        _target = target;

        if (target == null) {
            // can never fire (e.g. 'Feb 30'); remains started but dormant
            _timer.stop();
            return;
        }

        _timer.setDelay(Math.max(1, timeToWait(target)));
        _timer.start();
    }

    /**
     * (called within the callback queue)
     */
    private void handleTimer() {
        synchronized (_lock) {
            // may have been stopped while waiting on the queue
            if (!_started || _target == null)
                return;

            ZonedDateTime now = now();
            if (now.isBefore(_target) || now.isAfter(_target.plusHours(LATE_LIMIT))) {
                // the wall-clock was changed, or the schedule was while waiting on the queue
                aimAt(CronExpressions.nextOccurrence(_cron, now));
                return;
            }

            _reaimAfterCallback = true;
            _lastFired = CronExpressions.toDateTime(now);
        }

        try {
            _callback.handle();

        } finally {
            synchronized (_lock) {
                if (_reaimAfterCallback)
                    aimAt(followingOccurrence());
            }
        }
    }

    /**
     * Starts the schedule if it hasn't already been started.
     */
    public void start() {
        synchronized (_lock) {
            if (_shutdown || _started)
                return;

            _started = true;
            _lastCheck = currentTimeMillis();
            aimAt(CronExpressions.nextOccurrence(_cron, now()));
        }
    }

    /**
     * Stops / pauses / suspends this schedule.
     */
    public void stop() {
        synchronized (_lock) {
            _started = false;
            _reaimAfterCallback = false;
            _timer.stop();
        }
    }

    /**
     * Reconfigures the expression (throws IllegalArgumentException when invalid;
     * the previous schedule remains in place on failure).
     */
    public void setExpression(String expression) {
        CompiledExpression cron = CronExpressions.parse(expression);

        synchronized (_lock) {
            _cron = cron;
            _expression = expression.trim();

            if (_started)
                aimAt(CronExpressions.nextOccurrence(_cron, now()));
        }
    }

    public String getExpression() {
        synchronized (_lock) {
            return _expression;
        }
    }

    /**
     * Reconfigures the timezone — an IANA timezone, or null / empty for the host timezone
     * (throws IllegalArgumentException when unknown; the previous schedule remains in place on failure).
     */
    public void setTimeZone(String timeZone) {
        ZoneId zone = CronExpressions.resolveTimeZone(timeZone);

        synchronized (_lock) {
            _zone = zone;

            if (_started)
                aimAt(CronExpressions.nextOccurrence(_cron, now()));
        }
    }

    /**
     * The effective IANA timezone.
     */
    public String getTimeZone() {
        synchronized (_lock) {
            return _zone.getId();
        }
    }

    /**
     * A human-readable description of the schedule.
     */
    public String getDescription() {
        synchronized (_lock) {
            return CronExpressions.describe(_cron);
        }
    }

    /**
     * When this schedule will next fire (null when stopped or when it can never fire).
     */
    public DateTime getNextExecution() {
        synchronized (_lock) {
            if (!_started)
                return null;

            return CronExpressions.toDateTime(_reaimAfterCallback ? followingOccurrence() : _target);
        }
    }

    /**
     * The most recent occurrence of the expression before now, regardless of
     * whether the schedule was running at the time (null if none).
     */
    public DateTime getPreviousExecution() {
        synchronized (_lock) {
            return CronExpressions.toDateTime(CronExpressions.previousOccurrence(_cron, now()));
        }
    }

    /**
     * When the callback actually last fired (null if never).
     */
    public DateTime getLastFired() {
        synchronized (_lock) {
            return _lastFired;
        }
    }

    /**
     * Be stopped on creation
     */
    public boolean getStoppedAtFirst() {
        return _timer.getStoppedAtFirst();
    }

    public boolean isStarted() {
        synchronized (_lock) {
            return _started;
        }
    }

    public boolean isStopped() {
        return !isStarted();
    }

    @Override
    public void close() {
        synchronized (_lock) {
            _shutdown = true;
            stop();
        }
    }

}
