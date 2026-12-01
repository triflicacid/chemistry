package com.ruben.chemistry.server.studio;

import com.ruben.chemistry.forcefield.Energy;

/** Parts of an interaction energy, in hartree. */
public record EnergyTerms(double nuclearNuclear, double nuclearElectron, double electronElectron, double exchangeCorrelation)
{
    static EnergyTerms of(Energy energy)
    {
        return new EnergyTerms(energy.nuclearNuclear(), energy.nuclearElectron(), energy.electronElectron(), energy.exchangeCorrelation());
    }

    public double total()
    {
        return nuclearNuclear + nuclearElectron + electronElectron + exchangeCorrelation;
    }
}
