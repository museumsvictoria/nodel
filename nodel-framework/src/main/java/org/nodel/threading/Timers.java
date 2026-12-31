package org.nodel.threading;

/* 
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. 
 */

import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import org.nodel.Strings;
import org.nodel.diagnostics.AtomicLongMeasurementProvider;
import org.nodel.diagnostics.Diagnostics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A specialised timer class that efficient use of the package's thread-pooling, minimising the number of
 * threads in use.
 */
public class Timers {
    
    /**
     * The number of CPUs
     */
    private static int staticCores = Runtime.getRuntime().availableProcessors();
    
    /**
     * Shared by all timers, with one thread per CPU. Changes to the computer's clock don't affect the delays.
     */
    private static ScheduledThreadPoolExecutor staticTimerThreads = createTimerThreads();
    
    private static ScheduledThreadPoolExecutor createTimerThreads() {
        AtomicInteger counter = new AtomicInteger(0);
        
        ScheduledThreadPoolExecutor timerThreads = new ScheduledThreadPoolExecutor(staticCores, runnable -> {
            Thread thread = new Thread(runnable, "nodel_timer_" + counter.getAndIncrement());
            thread.setDaemon(true);
            return thread;
        });
        
        // (cancelled tasks would otherwise stay queued until they fall due)
        timerThreads.setRemoveOnCancelPolicy(true);
        
        return timerThreads;
    } // (method)
    
    /**
     * (logging)
     */
    private Logger logger = LoggerFactory.getLogger(Timers.class);
    
    /**
     * The name of this timer thread category.
     */
    private String name;
    
    /**
     * Number of operations completed (stats)
     */
    private AtomicLong operations = new AtomicLong();
    
    /**
     * Constructs a new timer thread.
     */
    public Timers(String name) {
        if (Strings.isNullOrEmpty(name))
            throw new IllegalArgumentException("The timer name cannot be empty; prefix with '_' to avoid registering with diagnostics framework.");

        this.name = name;
        
        // to avoid a class loading stack overflow, ignore call from Framework class.
        if (name != null && !name.startsWith("_") && Diagnostics.shared() != null)
            Diagnostics.shared().registerCounter(name + " timer.Ops", new AtomicLongMeasurementProvider(this.operations), true);
    } // (init)
    
    /**
     * Returns the name of the timer.
     */
    public String getName() {
        return this.name;
    }
    
    /**
     * Use for a one-off timer.
     */
    public TimerTask schedule(TimerTask task, long delay) {
        return schedule(null, task, delay);
    } // (method)
    
    /**
     * A one-off timer whose task could be blocking so thread-pool can be used.
     */
    public TimerTask schedule(ThreadPool threadPool, TimerTask task, long delay) {
        task.future = staticTimerThreads.schedule(() -> fire(threadPool, task), delay, TimeUnit.MILLISECONDS);
        
        return task;
    } // (method)
    
    /**
     * Use for a repeating timer.
     */
    public TimerTask schedule(TimerTask task, long delay, long period) {
        return schedule(null, task, delay, period);
    } // (method)
    
    /**
     * Use for a repeating timer.
     */
    public TimerTask schedule(ThreadPool threadPool, TimerTask task, long delay, long period) {
        task.future = staticTimerThreads.scheduleWithFixedDelay(() -> fire(threadPool, task), delay, period, TimeUnit.MILLISECONDS);
        
        return task;
    } // (method)
    
    /**
     * (on a timer thread, so offloads onto the thread-pool if there is one)
     */
    private void fire(ThreadPool threadPool, TimerTask task) {
        if (task.isCancelled()) {
            // was cancelled before its 'future' was known
            task.cancel();
            return;
        }
        
        try {
            // for ops counting
            this.operations.incrementAndGet();
            
            if (threadPool == null)
                task.run();
            else
                threadPool.execute(task);
            
        } catch (Throwable th) {
            // (would otherwise go unnoticed and end a repeating timer)
            this.logger.warn("An unhandled exception occurred within this timer's thread.", th);
        }
    } // (method)
    
} // (class)
