package com.ruben.chemistry.render;

/** How much of a molecule a depiction spells out. */
public enum DepictionStyle
{
    /** Every atom is written out as its symbol. */
    EXPLICIT,

    /** Carbon is a bare vertex and its hydrogens go unwritten. */
    SKELETAL
}
