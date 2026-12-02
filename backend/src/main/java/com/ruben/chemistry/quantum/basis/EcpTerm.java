package com.ruben.chemistry.quantum.basis;

/**
 * One Gaussian term {@code coefficient * r^(power - 2) * exp(-exponent r^2)} of an effective core potential channel,
 * with {@code r} the distance from the nucleus.
 *
 * @param exponent in inverse square bohr
 * @param coefficient in hartree
 */
public record EcpTerm(int power, double exponent, double coefficient)
{
    public EcpTerm
    {
        if (!(exponent > 0.0) || !Double.isFinite(exponent))
        {
            throw new IllegalArgumentException("exponent must be positive and finite, was " + exponent);
        }
        if (!Double.isFinite(coefficient))
        {
            throw new IllegalArgumentException("coefficient must be finite, was " + coefficient);
        }
    }
}
