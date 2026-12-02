package com.ruben.chemistry.render.annotate;

import com.ruben.chemistry.core.Atom;
import com.ruben.chemistry.core.Bond;
import com.ruben.chemistry.util.IdentityMap;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Per-atom and per-bond restyling of a depiction. */
public final class Annotations
{
    private static final Annotations EMPTY = new Builder().build();

    private final Map<Atom, AtomLook> atoms;
    private final Map<Bond, BondLook> bonds;
    private final AtomLook defaultAtom;
    private final BondLook defaultBond;
    private final Optional<AnnotationStyle> style;

    private Annotations(Map<Atom, AtomLook> atoms, Map<Bond, BondLook> bonds, AtomLook defaultAtom, BondLook defaultBond, Optional<AnnotationStyle> style)
    {
        this.atoms = IdentityMap.copyOf(atoms);
        this.bonds = IdentityMap.copyOf(bonds);
        this.defaultAtom = defaultAtom;
        this.defaultBond = defaultBond;
        this.style = style;
    }

    /** Annotations that change nothing. */
    public static Annotations none()
    {
        return EMPTY;
    }

    /** How halos and badges are drawn, {@link AnnotationStyle#defaults()} unless a style was given. */
    public AnnotationStyle style()
    {
        return style.orElseGet(AnnotationStyle::defaults);
    }

    /** The look of an atom, by reference, resolved against the default atom look. */
    public AtomLook lookOf(Atom atom)
    {
        return atoms.getOrDefault(atom, AtomLook.NONE).over(defaultAtom);
    }

    /** The look of a bond, by reference, resolved against the default bond look. */
    public BondLook lookOf(Bond bond)
    {
        return bonds.getOrDefault(bond, BondLook.NONE).over(defaultBond);
    }

    public Set<Atom> annotatedAtoms()
    {
        return atoms.keySet();
    }

    public Set<Bond> annotatedBonds()
    {
        return bonds.keySet();
    }

    /** Combines these with {@code other}, where each aspect {@code other} sets wins, including the style. */
    public Annotations merge(Annotations other)
    {
        Builder builder = toBuilder();
        other.atoms.forEach(builder::atom);
        other.bonds.forEach(builder::bond);
        other.style.ifPresent(builder::style);
        return builder.defaultAtom(other.defaultAtom).defaultBond(other.defaultBond).build();
    }

    public Builder toBuilder()
    {
        Builder builder = new Builder();
        atoms.forEach(builder::atom);
        bonds.forEach(builder::bond);
        style.ifPresent(builder::style);
        return builder.defaultAtom(defaultAtom).defaultBond(defaultBond);
    }

    public static final class Builder
    {
        private final Map<Atom, AtomLook> atoms = new IdentityHashMap<>();
        private final Map<Bond, BondLook> bonds = new IdentityHashMap<>();
        private AtomLook defaultAtom = AtomLook.NONE;
        private BondLook defaultBond = BondLook.NONE;
        private Optional<AnnotationStyle> style = Optional.empty();

        public Builder style(AnnotationStyle style)
        {
            this.style = Optional.of(style);
            return this;
        }

        /** Layers a look over any already given for the atom. */
        public Builder atom(Atom atom, AtomLook look)
        {
            atoms.merge(atom, look, (earlier, later) -> later.over(earlier));
            return this;
        }

        /** Layers a look over any already given for the bond. */
        public Builder bond(Bond bond, BondLook look)
        {
            bonds.merge(bond, look, (earlier, later) -> later.over(earlier));
            return this;
        }

        /** Layers a look for every atom without its own over any default already given. */
        public Builder defaultAtom(AtomLook look)
        {
            defaultAtom = look.over(defaultAtom);
            return this;
        }

        /** Layers a look for every bond without its own over any default already given. */
        public Builder defaultBond(BondLook look)
        {
            defaultBond = look.over(defaultBond);
            return this;
        }

        /** Shows {@code text} as the atom's badge. */
        public Builder label(Atom atom, String text)
        {
            return atom(atom, AtomLook.NONE.withBadge(Badge.of(text)));
        }

        /** Shows {@code text} as the bond's badge. */
        public Builder label(Bond bond, String text)
        {
            return bond(bond, BondLook.NONE.withBadge(Badge.of(text)));
        }

        public Annotations build()
        {
            return new Annotations(atoms, bonds, defaultAtom, defaultBond, style);
        }
    }
}
