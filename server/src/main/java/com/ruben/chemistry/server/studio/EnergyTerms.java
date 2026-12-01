package com.ruben.chemistry.server.studio;

import com.ruben.chemistry.forcefield.Energy;

/**
 * The parts of an interaction energy, in hartree.
 *
 * @param nuclearNuclear nucleus-nucleus repulsion
 * @param nuclearElectron attraction of each molecule's nuclei for the other's electrons
 * @param electronElectron electron-electron repulsion
 * @param exchangeCorrelation exchange-correlation fit
 */
public record EnergyTerms(double nuclearNuclear, double nuclearElectron, double electronElectron, double exchangeCorrelation)
{
    /** The force field's contributions, with the two exchange-correlation fits taken together. */
    static EnergyTerms of(Energy energy)
    {
        return new EnergyTerms(energy.nuclearNuclear(), energy.nuclearElectron(), energy.electronElectron(), energy.exchangeCorrelation());
    }

    /** The interaction energy: the four parts added together. */
    public double total()
    {
        return nuclearNuclear + nuclearElectron + electronElectron + exchangeCorrelation;
    }
}
