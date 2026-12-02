package com.ruben.chemistry.quantum.scf;

import com.ruben.chemistry.quantum.linalg.Matrix;

/**
 * What the spin-up and spin-down electrons of an open-shell determinant look like.
 */
public interface SpinDensities
{
    Matrix alphaDensity();

    Matrix betaDensity();

    Matrix overlap();

    int alphaElectrons();

    int betaElectrons();

    /** Returns the density of all electrons, {@code P_alpha + P_beta}. */
    default Matrix totalDensity()
    {
        return alphaDensity().plus(betaDensity());
    }

    /** Returns the density of the unpaired electrons, {@code P_alpha - P_beta}. */
    default Matrix spinDensity()
    {
        return alphaDensity().minus(betaDensity());
    }

    /** Returns the spin component, {@code (N_alpha - N_beta) / 2}. */
    default double spinProjection()
    {
        return 0.5 * (alphaElectrons() - betaElectrons());
    }

    /** Returns {@code S (S + 1)} for a pure spin state with {@code S} the spin projection. */
    default double idealSpinSquared()
    {
        double s = spinProjection();
        return s * (s + 1.0);
    }

    /**
     * Returns the expectation value of the squared total spin, {@code S_z (S_z + 1) + N_beta - sum_ij |<i_alpha|j_beta>|^2}.
     *
     * <p>The sum runs over occupied orbitals and equals {@code Tr(P_alpha S P_beta S)}.
     */
    default double spinSquared()
    {
        double overlapSum = alphaDensity().times(overlap()).times(betaDensity()).times(overlap()).trace();
        return idealSpinSquared() + betaElectrons() - overlapSum;
    }

    /** Returns how far the squared total spin lies above the pure-state value, zero for no contamination. */
    default double spinContamination()
    {
        return spinSquared() - idealSpinSquared();
    }
}
