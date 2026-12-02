package com.ruben.chemistry.quantum.interaction;

/**
 * The energies behind a counterpoise-corrected interaction energy, all in hartree.
 *
 * @param dimer both fragments together, in the basis functions of both
 * @param firstAlone the first fragment in its own basis functions
 * @param secondAlone the second fragment in its own basis functions
 * @param firstInDimerBasis the first fragment with ghost functions of the second
 * @param secondInDimerBasis the second fragment with ghost functions of the first
 */
public record CounterpoiseResult(double dimer, double firstAlone, double secondAlone, double firstInDimerBasis, double secondInDimerBasis)
{
    /** Returns the dimer energy less the two fragment energies in their own basis functions, including the basis-set superposition error. */
    public double uncorrected()
    {
        return dimer - firstAlone - secondAlone;
    }

    /** Returns the dimer energy less the two fragment energies in the full dimer basis, the counterpoise-corrected interaction energy. */
    public double corrected()
    {
        return dimer - firstInDimerBasis - secondInDimerBasis;
    }

    /** Returns how much the correction raises the interaction energy, the superposition error that made the dimer look more bound. */
    public double superpositionError()
    {
        return corrected() - uncorrected();
    }
}
