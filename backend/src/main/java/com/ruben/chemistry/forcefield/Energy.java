package com.ruben.chemistry.forcefield;

/**
 * The individual energy contributions, in hartree.
 */
public record Energy(double nuclearNuclear, double nuclearElectron, double electronElectron, double xcElectronElectron, double xcElectronNuclear)
{
    public double naive()
    {
        return nuclearNuclear + nuclearElectron + electronElectron;
    }

    public double exchangeCorrelation()
    {
        return xcElectronElectron + xcElectronNuclear;
    }

    public double total()
    {
        return naive() + exchangeCorrelation();
    }
}
