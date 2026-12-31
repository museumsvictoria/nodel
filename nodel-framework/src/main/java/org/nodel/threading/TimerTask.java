package org.nodel.threading;

/* 
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. 
 */

import java.util.concurrent.Future;

/**
 * The specialised timer task class for use with the Timers class in this package.
 */
public abstract class TimerTask implements Runnable {

    private volatile boolean _cancelled;

    /**
     * (known shortly after being scheduled)
     */
    volatile Future<?> future;

    /**
     * The timer callback.
     */
    public abstract void run();

    /**
     * Cancels this timer.
     */
    public void cancel() {
        _cancelled = true;

        if (this.future != null)
            this.future.cancel(false);
    }

    public boolean isCancelled() {
        return _cancelled;
    }

} // (method)
