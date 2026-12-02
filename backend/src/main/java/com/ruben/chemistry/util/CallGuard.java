package com.ruben.chemistry.util;

import java.util.concurrent.atomic.AtomicBoolean;

/** A thread-safe guard that allows only one call. */
public class CallGuard
{
    private final AtomicBoolean called = new AtomicBoolean(false);

    /**
     * Calls the guard.
     *
     * @throws IllegalStateException if it has been called before
     */
    public void call()
    {
        if (!called.compareAndSet(false, true))
        {
            throw new IllegalStateException("CallGuard: method already called");
        }
    }

    /** Calls the guard unless it has been called, returning whether it succeeded. */
    public boolean tryCall()
    {
        return called.compareAndSet(false, true);
    }

    public boolean wasCalled()
    {
        return called.get();
    }
}
