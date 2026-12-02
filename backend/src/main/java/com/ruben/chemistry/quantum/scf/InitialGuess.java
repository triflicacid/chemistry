package com.ruben.chemistry.quantum.scf;

import com.ruben.chemistry.quantum.linalg.Matrix;

/**
 * Where a self-consistent-field calculation starts when it has not been given orbitals to start from.
 */
final class InitialGuess
{
    /** The Wolfsberg-Helmholz constant. */
    private static final double SCALE = 1.75;

    private InitialGuess()
    {
    }

    /**
     * Returns a symmetric Fock guess from the generalised Wolfsberg-Helmholz approximation, which needs no density.
     *
     * <p>Each off-diagonal element is the overlap times the mean of the two core energies, scaled up.
     */
    static Matrix fock(Matrix core, Matrix overlap)
    {
        int n = core.rows();
        Matrix guess = new Matrix(n, n);
        for (int mu = 0; mu < n; mu++)
        {
            for (int nu = 0; nu < n; nu++)
            {
                guess.set(mu, nu, mu == nu
                        ? core.get(mu, mu)
                        : 0.5 * SCALE * overlap.get(mu, nu) * (core.get(mu, mu) + core.get(nu, nu)));
            }
        }
        return guess;
    }
}
