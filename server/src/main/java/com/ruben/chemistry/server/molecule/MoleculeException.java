package com.ruben.chemistry.server.molecule;

/** A request about a molecule could not be carried out. */
public final class MoleculeException extends RuntimeException
{
    private final String code;

    /** @param code a short machine-readable reason */
    public MoleculeException(String code, String message)
    {
        super(message);
        this.code = code;
    }

    public String code()
    {
        return code;
    }
}
