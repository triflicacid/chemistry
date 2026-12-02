package com.ruben.chemistry.quantum.basis;

import java.util.List;

/**
 * One angular-momentum channel of an effective core potential, a sum of radial Gaussian terms.
 * <p>
 * The highest channel {@code L} is local and acts on every electron; each channel {@code l < L} is a semilocal
 * correction {@code U_l - U_L} acting only on angular momentum {@code l}.
 *
 * @param angularMomentum {@code l}, or {@code L} for the local part
 */
public record EcpChannel(int angularMomentum, List<EcpTerm> terms)
{
    public EcpChannel
    {
        if (angularMomentum < 0)
        {
            throw new IllegalArgumentException("angular momentum must not be negative, was " + angularMomentum);
        }
        if (terms.isEmpty())
        {
            throw new IllegalArgumentException("a channel needs at least one term");
        }
        terms = List.copyOf(terms);
    }
}
