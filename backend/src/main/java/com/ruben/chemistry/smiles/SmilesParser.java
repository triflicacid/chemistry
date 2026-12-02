package com.ruben.chemistry.smiles;

import com.ruben.chemistry.core.Atom;
import com.ruben.chemistry.core.Bond;
import com.ruben.chemistry.core.BondDirection;
import com.ruben.chemistry.core.BondOrder;
import com.ruben.chemistry.core.Chirality;
import com.ruben.chemistry.core.Molecule;
import com.ruben.chemistry.notation.InvalidNotationException;
import com.ruben.chemistry.notation.NotationSymbols;
import com.ruben.chemistry.notation.StereoTracker;
import com.ruben.chemistry.util.CallGuard;
import com.ruben.chemistry.util.Span;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;

/** Parses a SMILES string into a {@link Molecule}, once only. */
public final class SmilesParser
{
    private final String source;
    private final Lexer lexer;
    private final Molecule.Builder builder = new Molecule.Builder();

    /** Guards {@link #parse()} against being called more than once. */
    private final CallGuard parseGuard = new CallGuard();

    /** The branches opened but not yet closed, innermost last. */
    private final Deque<OpenBranch> branchStack = new ArrayDeque<>();

    /** Collects the double bonds and directional bonds parsed so far, and declares their stereo. */
    private final StereoTracker<Atom> stereo = new StereoTracker<>(builder::setDoubleBondStereo);

    /** Stereocentre chirality, held until ring bonds are closed and bond order is known. */
    private final Map<Atom, Chirality> stereocentres = new IdentityHashMap<>();

    /** Ring-closure digits still waiting for their second occurrence, in the order they were opened. */
    private final Map<String, PendingRingClosure> openRingBonds = new LinkedHashMap<>();

    /** The atom the next one bonds to, or {@code null} at the start of a disconnected fragment. */
    private Atom previousAtom;

    /** Atom pairs joined by an unwritten bond taken to be aromatic, pending a ring check. */
    private final List<Atom[]> inferredAromatic = new ArrayList<>();

    /** A bond symbol read but not yet applied, since the atom it bonds to comes after it. */
    private String pendingBondSymbol;
    private int pendingBondPosition;

    /** A disconnection dot read but not yet followed by its atom, or {@code null}. */
    private Token pendingDot;

    /** Where each atom was written, by atom identity. */
    private final Map<Atom, Span> atomSpans = new IdentityHashMap<>();

    /** Every bond symbol written, against the atoms it joins, until the molecule is finished. */
    private final List<WrittenBond> writtenBonds = new ArrayList<>();

    /** Where each bond's symbols were written. */
    private final Map<Bond, List<Span>> bondSpans = new IdentityHashMap<>();

    public SmilesParser(String source)
    {
        this.source = source;
        this.lexer = new Lexer(source);
    }

    /** Where each atom of the parsed molecule was written, by atom identity. */
    public Map<Atom, Span> atomSpans()
    {
        return Collections.unmodifiableMap(atomSpans);
    }

    /**
     * Where each bond was written, by bond identity: a chain bond's symbol if written, and a ring-closure bond's two ends.
     */
    public Map<Bond, List<Span>> bondSpans()
    {
        return Collections.unmodifiableMap(bondSpans);
    }

    /**
     * Parses the source string into a molecule.
     *
     * @throws InvalidNotationException if the source is not valid SMILES
     * @throws IllegalStateException if called more than once
     */
    public Molecule parse()
    {
        parseGuard.call();

        if (lexer.isAtEnd())
        {
            throw new InvalidNotationException("SMILES string must not be empty", source, 0);
        }

        while (!lexer.isAtEnd())
        {
            parseNext();
        }

        if (!branchStack.isEmpty())
        {
            throw new InvalidNotationException("Unmatched '('", source, source.length());
        }
        if (pendingBondSymbol != null)
        {
            throw new InvalidNotationException("Bond symbol not followed by an atom", source, pendingBondPosition);
        }
        if (pendingDot != null)
        {
            throw new InvalidNotationException("Dot not followed by an atom", source, pendingDot.position());
        }
        if (!openRingBonds.isEmpty())
        {
            PendingRingClosure firstUnpaired = openRingBonds.values().iterator().next();
            throw new InvalidNotationException("Unpaired ring closure digit", source, firstUnpaired.position());
        }

        declareChirality();
        Molecule molecule = demoteAcyclicAromaticBonds();
        resolveBondSpans(molecule);
        return molecule;
    }

    private Span pendingBondSpan()
    {
        return pendingBondSymbol == null
            ? null
            : new Span(pendingBondPosition, pendingBondPosition + pendingBondSymbol.length());
    }

    /** Records where a bond was written, ignoring one written without a symbol. */
    private void recordWrittenBond(Atom first, Atom second, Span span)
    {
        if (span != null)
        {
            writtenBonds.add(new WrittenBond(first, second, span));
        }
    }

    /** Maps the written bond symbols onto the bonds of the finished molecule, which {@link #demoteAcyclicAromaticBonds()} may have rebuilt. */
    private void resolveBondSpans(Molecule molecule)
    {
        for (WrittenBond written : writtenBonds)
        {
            Bond bond = molecule.bondBetween(written.first(), written.second()).orElseThrow();
            bondSpans.computeIfAbsent(bond, key -> new ArrayList<>()).add(written.span());
        }
        bondSpans.replaceAll((bond, spans) -> List.copyOf(spans));
    }

    /** Turns unwritten bonds between aromatic atoms into single bonds unless they lie on a ring, which is only known after the build. */
    private Molecule demoteAcyclicAromaticBonds()
    {
        Molecule molecule = builder.build();
        boolean changed = false;
        for (Atom[] pair : inferredAromatic)
        {
            if (molecule.bridges().contains(molecule.bondBetween(pair[0], pair[1]).orElseThrow()))
            {
                builder.setBondOrder(pair[0], pair[1], BondOrder.SINGLE);
                changed = true;
            }
        }
        return changed ? builder.build() : molecule;
    }

    /** Parses a single grammar element at the current token. */
    private void parseNext()
    {
        Token token = lexer.peek();

        switch (token.type())
        {
            case ATOM -> attachAtom(parseOrganicAtom());
            case BRACKET_OPEN -> attachAtom(parseBracketAtom());
            case BOND -> parseBond(token);
            case BRANCH_OPEN -> parseBranchOpen(token);
            case BRANCH_CLOSE -> parseBranchClose(token);
            case DOT -> parseDot(token);
            case RING_BOND -> parseRingBond(token);
            default -> throw new InvalidNotationException("Unexpected token '" + token.text() + "'", source, token.position());
        }
    }

    /** Parses an organic-subset atom token outside brackets. */
    private Atom parseOrganicAtom()
    {
        Token token = lexer.next();
        Atom atom = Atom.builder(NotationSymbols.canonicalElement(token.text()))
                .aromatic(NotationSymbols.isAromaticSymbol(token.text()))
                .build();
        builder.addAtom(atom);
        atomSpans.put(atom, spanOf(token));
        return atom;
    }

    /**
     * Parses a {@code [...]} bracket atom.
     *
     * @throws InvalidNotationException if the contents are not a valid bracket atom
     */
    private Atom parseBracketAtom()
    {
        Token open = lexer.next();

        // every component is optional but the order is fixed, so each step consumes its component or leaves the position alone
        OptionalInt isotope = parseOptionalIsotope();
        Token symbol = parseElementSymbol();

        Chirality asWritten = null;
        if (lexer.peek().type() == TokenType.CHIRALITY)
        {
            asWritten = Chirality.fromSymbol(lexer.next().text());
        }

        OptionalInt hydrogenCount = parseOptionalHydrogenCount();
        int charge = parseOptionalCharge();
        OptionalInt atomClass = parseOptionalAtomClass();

        if (lexer.peek().type() != TokenType.BRACKET_CLOSE)
        {
            Token unexpected = lexer.peek();
            throw new InvalidNotationException("Expected ']' to close bracket atom", source, unexpected.position());
        }
        Token close = lexer.next();

        Atom atom = Atom.builder(NotationSymbols.canonicalElement(symbol.text()))
            .aromatic(NotationSymbols.isAromaticSymbol(symbol.text()))
            .charge(charge)
            .isotope(isotope)
            .hydrogenCount(hydrogenCount)
            .atomClass(atomClass)
            .build();
        builder.addAtom(atom);
        atomSpans.put(atom, new Span(open.position(), close.position() + close.text().length()));

        if (asWritten != null)
        {
            stereocentres.put(atom, normaliseForStorage(asWritten, hydrogenCount));
        }

        return atom;
    }

    /** Converts chirality relative to the written neighbour order into the fixed order {@link Molecule} stores. */
    private Chirality normaliseForStorage(Chirality asWritten, OptionalInt hydrogenCount)
    {
        boolean hasPrecedingAtom = previousAtom != null;
        boolean hasImplicitHydrogen = hydrogenCount.orElse(0) > 0;
        return hasPrecedingAtom && hasImplicitHydrogen ? asWritten.flip() : asWritten;
    }

    /** Declares each stereocentre's chirality, flipped where its recorded bond order is an odd permutation of the written one. */
    private void declareChirality()
    {
        stereocentres.forEach((atom, chirality) ->
            builder.setChirality(atom, stereo.isOddlyReordered(atom) ? chirality.flip() : chirality));
    }

    /** Parses an optional leading isotope number inside a bracket atom. */
    private OptionalInt parseOptionalIsotope()
    {
        if (lexer.peek().type() == TokenType.NUMBER)
        {
            return OptionalInt.of(Integer.parseInt(lexer.next().text()));
        }
        return OptionalInt.empty();
    }

    /**
     * Parses the required element symbol of a bracket atom.
     *
     * @throws InvalidNotationException if the current token is not an element symbol
     */
    private Token parseElementSymbol()
    {
        if (lexer.peek().type() != TokenType.ELEMENT)
        {
            Token unexpected = lexer.peek();
            throw new InvalidNotationException("Expected element symbol in bracket atom", source, unexpected.position());
        }
        return lexer.next();
    }

    /**
     * Parses an optional {@code H} marker with an optional count.
     *
     * @return 0 without a marker, 1 for a bare {@code H}, otherwise the count
     */
    private OptionalInt parseOptionalHydrogenCount()
    {
        if (lexer.peek().type() == TokenType.ELEMENT && lexer.peek().text().equals("H"))
        {
            lexer.next();
            if (lexer.peek().type() == TokenType.NUMBER)
            {
                return OptionalInt.of(Integer.parseInt(lexer.next().text()));
            }
            return OptionalInt.of(1);
        }
        return OptionalInt.of(0);
    }

    /**
     * Parses an optional charge: a sign with a magnitude, or repeated signs worth one each.
     *
     * @return the signed charge, {@code 0} if no sign is present
     */
    private int parseOptionalCharge()
    {
        if (lexer.peek().type() != TokenType.SIGN)
        {
            return 0;
        }

        Token firstSign = lexer.next();
        int sign = firstSign.text().equals("+") ? 1 : -1;

        if (lexer.peek().type() == TokenType.NUMBER)
        {
            return sign * Integer.parseInt(lexer.next().text());
        }

        // no number, so this is the repeated-sign notation: [Ca++] means the same as [Ca+2]
        int magnitude = 1;
        while (lexer.peek().type() == TokenType.SIGN && lexer.peek().text().equals(firstSign.text()))
        {
            lexer.next();
            magnitude++;
        }
        return sign * magnitude;
    }

    /**
     * Parses an optional atom class: a colon followed by a digit run.
     *
     * @throws InvalidNotationException if a colon is not followed by a digit run
     */
    private OptionalInt parseOptionalAtomClass()
    {
        if (lexer.peek().type() != TokenType.COLON)
        {
            return OptionalInt.empty();
        }

        lexer.next();
        if (lexer.peek().type() != TokenType.NUMBER)
        {
            Token unexpected = lexer.peek();
            throw new InvalidNotationException("Expected a number after ':' in atom class", source, unexpected.position());
        }
        return OptionalInt.of(Integer.parseInt(lexer.next().text()));
    }

    /**
     * Consumes a bond token, recording its order for the atom that follows.
     *
     * @throws InvalidNotationException if a bond symbol is already pending
     */
    private void parseBond(Token token)
    {
        if (pendingBondSymbol != null)
        {
            throw new InvalidNotationException("Bond symbol immediately follows another bond symbol", source, token.position());
        }

        lexer.next();
        pendingBondSymbol = token.text();
        pendingBondPosition = token.position();
    }

    /** Consumes a branch-opening token, pushing the current atom as the branch point. */
    private void parseBranchOpen(Token token)
    {
        if (previousAtom == null)
        {
            throw new InvalidNotationException("Branch opened with no preceding atom", source, token.position());
        }

        lexer.next();
        branchStack.push(new OpenBranch(previousAtom, token.position(), atomSpans.size()));
    }

    /**
     * Consumes a branch-closing token, restoring the atom the branch was opened from.
     *
     * @throws InvalidNotationException if there is no open branch, it holds no atom, or it ends on a dot
     */
    private void parseBranchClose(Token token)
    {
        if (branchStack.isEmpty())
        {
            throw new InvalidNotationException("Unmatched ')'", source, token.position());
        }
        if (pendingDot != null)
        {
            throw new InvalidNotationException("Dot not followed by an atom", source, pendingDot.position());
        }

        lexer.next();
        OpenBranch branch = branchStack.pop();
        // a branch is a chain, so it holds at least one atom
        if (atomSpans.size() == branch.atomsBefore())
        {
            throw new InvalidNotationException("Branch holds no atom", source, branch.position());
        }
        previousAtom = branch.atom();
    }

    /**
     * Consumes a disconnection dot, so the next atom begins a new fragment.
     *
     * @throws InvalidNotationException if a bond symbol is pending, or there is no preceding atom
     */
    private void parseDot(Token token)
    {
        if (pendingBondSymbol != null)
        {
            throw new InvalidNotationException("Bond symbol not followed by an atom", source, pendingBondPosition);
        }
        if (previousAtom == null)
        {
            throw new InvalidNotationException("Dot not preceded by an atom", source, token.position());
        }

        lexer.next();
        pendingDot = token;
        previousAtom = null;
    }

    /**
     * Consumes a ring-closure digit or {@code %nn} number, opening or closing a ring.
     *
     * @throws InvalidNotationException if there is no preceding atom, the closure would bond an atom
     *     to itself, or its bond symbol doesn't match the one it was opened with
     */
    private void parseRingBond(Token token)
    {
        lexer.next();
        if (previousAtom == null)
        {
            throw new InvalidNotationException("Ring closure not preceded by an atom", source, token.position());
        }

        // the pending symbol belongs to this closure, not to whatever atom comes next
        String symbolHere = pendingBondSymbol;
        Span writtenHere = ringBondEnd(pendingBondSpan(), token);
        pendingBondSymbol = null;

        // a digit's first occurrence opens a ring, its second closes the one it opened
        PendingRingClosure opened = openRingBonds.remove(token.text());
        if (opened == null)
        {
            int place = stereo.openRingBond(previousAtom);
            openRingBonds.put(token.text(), new PendingRingClosure(previousAtom, place, symbolHere, writtenHere, token.position()));
            return;
        }

        if (opened.atom() == previousAtom)
        {
            throw new InvalidNotationException("Ring closure bonds an atom to itself", source, token.position());
        }

        BondOrder order = resolveRingBondOrder(opened.bondSymbol(), symbolHere, opened.atom(), previousAtom, token);
        builder.addBond(opened.atom(), previousAtom, order);
        stereo.recordRingBond(opened.atom(), opened.place(), previousAtom, order == BondOrder.DOUBLE);
        // a ring bond is written at both ends, as paired digits
        recordWrittenBond(opened.atom(), previousAtom, opened.writtenSpan());
        recordWrittenBond(opened.atom(), previousAtom, writtenHere);

        registerRingClosureDirectionalEdges(opened.atom(), previousAtom, opened.bondSymbol(), symbolHere, token);
    }

    /**
     * Resolves a ring-closure bond's order from the symbols at its opening and closing.
     *
     * @param first one endpoint, used to infer a default order if neither symbol is present
     * @throws InvalidNotationException if both symbols are present and resolve to different orders
     */
    private BondOrder resolveRingBondOrder(String openingSymbol, String closingSymbol, Atom first, Atom second, Token closingToken)
    {
        BondOrder openingOrder = openingSymbol != null ? bondOrderOf(openingSymbol) : null;
        BondOrder closingOrder = closingSymbol != null ? bondOrderOf(closingSymbol) : null;

        if (openingOrder != null && closingOrder != null && openingOrder != closingOrder)
        {
            throw new InvalidNotationException("Ring closure bond symbol '" + closingSymbol
                + "' does not match its opening symbol '" + openingSymbol + "'", source, closingToken.position());
        }

        if (openingOrder != null)
        {
            return openingOrder;
        }
        return closingOrder != null ? closingOrder : BondOrder.inferredBetween(first, second);
    }

    /**
     * Hands any direction written at either end of a just-closed ring-closure bond to {@link #stereo}.
     *
     * @throws InvalidNotationException if both ends are directional with the same character
     */
    private void registerRingClosureDirectionalEdges(Atom openingAtom, Atom closingAtom, String openingSymbol, String closingSymbol, Token closingToken)
    {
        boolean openingIsDirectional = isDirectional(openingSymbol);
        boolean closingIsDirectional = isDirectional(closingSymbol);
        if (!openingIsDirectional && !closingIsDirectional)
        {
            return;
        }
        // both ends describe one bond, so the same character at both is a contradiction
        if (openingIsDirectional && closingIsDirectional && openingSymbol.charAt(0) == closingSymbol.charAt(0))
        {
            throw new InvalidNotationException("Ring closure direction symbol '" + closingSymbol
                + "' must be the opposite of its opening symbol '" + openingSymbol + "', not the same", source, closingToken.position());
        }

        if (openingIsDirectional && !stereo.recordRingClosureDirection(openingAtom, closingAtom, BondDirection.fromSymbol(openingSymbol.charAt(0))))
        {
            throw new InvalidNotationException("Ring closure direction '" + openingSymbol
                + "' contradicts a direction already written at the same atom", source, closingToken.position());
        }
        if (closingIsDirectional && !stereo.recordRingClosureDirection(closingAtom, openingAtom, BondDirection.fromSymbol(closingSymbol.charAt(0))))
        {
            throw new InvalidNotationException("Ring closure direction '" + closingSymbol
                + "' contradicts a direction already written at the same atom", source, closingToken.position());
        }
    }

    /**
     * A branch opened but not yet closed.
     *
     * @param atom the atom to return to when it closes
     * @param atomsBefore how many atoms had been parsed when it opened, to tell whether it holds any
     */
    private record OpenBranch(Atom atom, int position, int atomsBefore)
    {
    }

    /**
     * An unmatched ring-closure digit, recorded at the atom it was opened on.
     *
     * @param place the ring bond's position among the atom's bonds
     * @param bondSymbol the bond symbol written just before the digit, or {@code null}
     * @param writtenSpan this end's digits, with any symbol before them
     */
    private record PendingRingClosure(Atom atom, int place, String bondSymbol, Span writtenSpan, int position)
    {
    }

    /** A bond symbol held against the atoms it joins, since the bonds do not survive {@link #demoteAcyclicAromaticBonds()}. */
    private record WrittenBond(Atom first, Atom second, Span span)
    {
    }

    /** Bonds the atom to the preceding atom, if any, consuming any pending bond symbol. */
    private void attachAtom(Atom atom)
    {
        if (previousAtom == null)
        {
            if (pendingBondSymbol != null)
            {
                throw new InvalidNotationException("Bond symbol not preceded by an atom", source, pendingBondPosition);
            }
        }
        else
        {
            BondOrder order = pendingBondSymbol != null
                ? bondOrderOf(pendingBondSymbol)
                : BondOrder.inferredBetween(previousAtom, atom);
            if (pendingBondSymbol == null && order == BondOrder.AROMATIC)
            {
                inferredAromatic.add(new Atom[] {previousAtom, atom});
            }
            builder.addBond(previousAtom, atom, order);
            stereo.recordBond(previousAtom, atom, order == BondOrder.DOUBLE);
            recordWrittenBond(previousAtom, atom, pendingBondSpan());

            // a direction is only written on a single bond flanking a double bond
            if (order != BondOrder.DOUBLE && isDirectional(pendingBondSymbol))
            {
                BondDirection direction = BondDirection.fromSymbol(pendingBondSymbol.charAt(0));
                if (!stereo.recordDirection(previousAtom, atom, direction))
                {
                    throw new InvalidNotationException("Bond direction '" + pendingBondSymbol
                        + "' contradicts a direction already written at the same atom", source, pendingBondPosition);
                }
            }
        }

        pendingBondSymbol = null;
        pendingDot = null;
        previousAtom = atom;
    }

    private static Span spanOf(Token token)
    {
        return new Span(token.position(), token.position() + token.text().length());
    }

    /** Where one end of a ring bond was written: the symbol, if any, and the digits. */
    private static Span ringBondEnd(Span symbol, Token digits)
    {
        Span span = spanOf(digits);
        return symbol == null ? span : new Span(symbol.start(), span.end());
    }

    /** Whether the symbol is directional, {@code /} or {@code \}. */
    private static boolean isDirectional(String bondSymbol)
    {
        return bondSymbol != null && BondDirection.isSymbol(bondSymbol.charAt(0));
    }

    /** Maps a bond symbol, one of {@code - = # $ : / \}, to its {@link BondOrder}. */
    private BondOrder bondOrderOf(String symbol)
    {
        return isDirectional(symbol) ? BondOrder.SINGLE : BondOrder.fromSymbol(symbol.charAt(0));
    }
}
