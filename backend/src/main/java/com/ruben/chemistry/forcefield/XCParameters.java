package com.ruben.chemistry.forcefield;

import static com.ruben.chemistry.forcefield.Validation.finite;

/** The table S3 coefficients of the exchange-correlation fit, electron-electron in {@code a} and electron-nuclear in {@code b}. */
public record XCParameters(double[] a, double[] b)
{
    public XCParameters
    {
        a = a.clone();
        b = b.clone();
        if (a.length == 0 || a.length != b.length)
        {
            throw new IllegalArgumentException("xc arrays must have equal nonzero length");
        }
        for (double value : a)
        {
            finite(value, "xc a coefficient");
        }
        for (double value : b)
        {
            finite(value, "xc b coefficient");
        }
    }

    double a(int order)
    {
        return a[order];
    }

    double b(int order)
    {
        return b[order];
    }

    int orderCount()
    {
        return a.length;
    }
}
