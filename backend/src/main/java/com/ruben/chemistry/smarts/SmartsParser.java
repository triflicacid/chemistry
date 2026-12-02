package com.ruben.chemistry.smarts;

import com.ruben.chemistry.core.BondDirection;
import com.ruben.chemistry.core.BondOrder;
import com.ruben.chemistry.core.Chirality;
import com.ruben.chemistry.notation.InvalidNotationException;
import com.ruben.chemistry.notation.NotationSymbols;
import com.ruben.chemistry.notation.StereoTracker;
import com.ruben.chemistry.query.AtomPredicate;
import com.ruben.chemistry.query.AtomPredicates;
import com.ruben.chemistry.query.BondPredicate;
import com.ruben.chemistry.query.BondPredicates;
import com.ruben.chemistry.query.Query;
import com.ruben.chemistry.query.QueryAtom;
import com.ruben.chemistry.util.CallGuard;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Parses a SMARTS string into a {@link Query}, once only. */
public final class SmartsParser
{
    /** Token types that can appear in a bond expression written outside a bracket atom. */
    private static final Set<TokenType> BOND_EXPRESSION_TOKENS =
        Set.of(TokenType.BOND, TokenType.NOT, TokenType.SEMI, TokenType.AND, TokenType.OR);

    private final String source;
    private final TokenCursor cursor;
    private final Query.Builder builder = new Query.Builder();

    /** Guards {@link #parseQuery()} against being called more than once. */
    private final CallGuard parseGuard = new CallGuard();

    /** The atoms branches were opened from, innermost last, to return to as each one closes. */
    private final Deque<QueryAtom> branchStack = new ArrayDeque<>();

    /** Collects the double bonds and directional bonds parsed so far, and declares their stereo. */
    private final StereoTracker<QueryAtom> stereo = new StereoTracker<>(builder::setDoubleBondStereo);

    /** Stereocentre chirality, held until ring bonds are closed and bond order is known. */
    private final List<Stereocentre> stereocentres = new ArrayList<>();

    /** Ring-closure digits still waiting for their second occurrence, in the order they were opened. */
    private final Map<String, PendingRingClosure> openRingBonds = new LinkedHashMap<>();

    /** The atom the next one bonds to, or {@code null} at the start of a disconnected fragment. */
    private QueryAtom previousAtom;

    /** A bond expression read but not yet applied, since the atom it bonds to comes after it. */
    private BondExpressionParser.Result pendingBondResult;

    /** Whether {@link #pendingBondResult} is a plain {@code =}, which is the only form stereo can be declared for. */
    private boolean pendingIsDoubleBond;
    private int pendingBondPosition;

    public SmartsParser(String source)
    {
        this(new LexerCursor(new Lexer(source)), source);
    }

    /** Creates a parser that consumes from an existing cursor; {@code source} is only for error messages. */
    private SmartsParser(TokenCursor cursor, String source)
    {
        this.cursor = cursor;
        this.source = source;
    }

    /**
     * Parses the tokens into a query.
     *
     * @throws InvalidNotationException if the tokens do not form a valid SMARTS pattern
     * @throws IllegalStateException if called more than once
     */
    public Query parseQuery()
    {
        parseGuard.call();
        return parseUntil(TokenType.EOF);
    }

    /** Parses tokens up to and including the {@code terminator} token type. */
    private Query parseUntil(TokenType terminator)
    {
        if (peek().type() == terminator)
        {
            String what = terminator == TokenType.EOF ? "SMARTS string" : "Recursive SMARTS primitive";
            throw new InvalidNotationException(what + " must not be empty", source, peek().position());
        }

        while (peek().type() != terminator)
        {
            parseNext();
        }
        // do not consume EOF
        if (terminator != TokenType.EOF)
        {
            next();
        }

        if (!branchStack.isEmpty())
        {
            throw new InvalidNotationException("Unmatched '('", source, source.length());
        }
        if (pendingBondResult != null)
        {
            throw new InvalidNotationException("Bond expression not followed by an atom", source, pendingBondPosition);
        }
        if (!openRingBonds.isEmpty())
        {
            PendingRingClosure firstUnpaired = openRingBonds.values().iterator().next();
            throw new InvalidNotationException("Unpaired ring closure digit", source, firstUnpaired.position());
        }

        declareChirality();
        return builder.build();
    }

    /** Parses a single grammar element at the current token. */
    private void parseNext()
    {
        Token token = peek();

        switch (token.type())
        {
            case ATOM -> attachAtom(parseOrganicAtom());
            case BRACKET_OPEN -> attachAtom(parseBracketAtom());
            case BOND, NOT, SEMI, AND, OR -> parseBondExpression();
            case BRANCH_OPEN -> parseBranchOpen(token);
            case BRANCH_CLOSE -> parseBranchClose(token);
            case DOT -> parseDot();
            case RING_BOND -> parseRingBond(token);
            default -> throw new InvalidNotationException("Unexpected token '" + token.text() + "'", source, token.position());
        }
    }

    /** Parses an organic-subset atom token outside brackets. */
    private QueryAtom parseOrganicAtom()
    {
        Token token = next();
        QueryAtom atom = new QueryAtom(organicAtomPredicate(token.text()));
        builder.addAtom(atom);
        return atom;
    }

    private AtomPredicate organicAtomPredicate(String rawSymbol)
    {
        if (rawSymbol.equals("*"))
        {
            return AtomPredicates.any();
        }
        String element = NotationSymbols.canonicalElement(rawSymbol);
        return NotationSymbols.isAromaticSymbol(rawSymbol) ? AtomPredicates.aromatic(element) : AtomPredicates.element(element);
    }

    /**
     * Parses a {@code [...]} bracket atom.
     *
     * @throws InvalidNotationException if the matching {@link TokenType#BRACKET_CLOSE} is never found
     */
    private QueryAtom parseBracketAtom()
    {
        next();
        AtomExpressionParser.Result result = new AtomExpressionParser(cursor, source, this::resolveSubPattern).parse();

        if (peek().type() != TokenType.BRACKET_CLOSE)
        {
            throw new InvalidNotationException("Expected ']' to close bracket atom", source, peek().position());
        }
        next();

        QueryAtom atom = new QueryAtom(result.predicate());
        builder.addAtom(atom);
        result.chirality().ifPresent(chirality -> stereocentres.add(new Stereocentre(
            atom, normaliseForStorage(chirality, result.hasImplicitHydrogen()), result.hasImplicitHydrogen())));
        return atom;
    }

    /** Converts chirality relative to the written neighbour order into the fixed order {@link Query} stores. */
    private Chirality normaliseForStorage(Chirality asWritten, boolean hasImplicitHydrogen)
    {
        return previousAtom != null && hasImplicitHydrogen ? asWritten.flip() : asWritten;
    }

    /** Declares each stereocentre's chirality, flipped where its recorded bond order is an odd permutation of the written one. */
    private void declareChirality()
    {
        for (Stereocentre centre : stereocentres)
        {
            Chirality chirality = stereo.isOddlyReordered(centre.atom()) ? centre.chirality().flip() : centre.chirality();
            builder.setChirality(centre.atom(), chirality, centre.hasImplicitHydrogen());
        }
    }

    /** Resolves a recursive SMARTS primitive into the query it denotes. */
    private Query resolveSubPattern(TokenCursor sharedCursor)
    {
        return new SmartsParser(sharedCursor, source).parseUntil(TokenType.EXPRESSION_END);
    }

    /**
     * Parses a bond expression written outside a bracket atom.
     *
     * @throws InvalidNotationException if a bond expression is already pending
     */
    private void parseBondExpression()
    {
        if (pendingBondResult != null)
        {
            throw new InvalidNotationException("Bond expression immediately follows another bond expression", source, peek().position());
        }

        // only a bare '=' must be a double bond; '=,#' or '=&@' cannot carry stereo
        Token first = peek();
        boolean isDoubleCandidate = first.type() == TokenType.BOND
                && first.text().equals("=")
                && !BOND_EXPRESSION_TOKENS.contains(peek(1).type());

        pendingBondResult = new BondExpressionParser(cursor, source).parse();
        pendingIsDoubleBond = isDoubleCandidate;
        pendingBondPosition = first.position();
    }

    /** Consumes a branch-opening token, pushing the current atom as the branch point. */
    private void parseBranchOpen(Token token)
    {
        if (previousAtom == null)
        {
            throw new InvalidNotationException("Branch opened with no preceding atom", source, token.position());
        }

        next();
        branchStack.push(previousAtom);
    }

    /** Consumes a branch-closing token, restoring the atom the branch was opened from. */
    private void parseBranchClose(Token token)
    {
        if (branchStack.isEmpty())
        {
            throw new InvalidNotationException("Unmatched ')'", source, token.position());
        }

        next();
        previousAtom = branchStack.pop();
    }

    /** Consumes a disconnection dot. */
    private void parseDot()
    {
        next();
        if (pendingBondResult != null)
        {
            throw new InvalidNotationException("Bond expression not followed by an atom", source, pendingBondPosition);
        }

        previousAtom = null;
    }

    /** Consumes a ring-closure digit or {@code %nn} number, opening or closing a ring. */
    private void parseRingBond(Token token)
    {
        next();
        if (previousAtom == null)
        {
            throw new InvalidNotationException("Ring closure not preceded by an atom", source, token.position());
        }

        // the pending expression belongs to this closure, not to whatever atom comes next
        BondExpressionParser.Result bondResultHere = pendingBondResult;
        boolean isDoubleHere = pendingIsDoubleBond;
        pendingBondResult = null;
        pendingIsDoubleBond = false;

        // a digit's first occurrence opens a ring, its second closes the one it opened
        PendingRingClosure opened = openRingBonds.remove(token.text());
        if (opened == null)
        {
            int place = stereo.openRingBond(previousAtom);
            openRingBonds.put(token.text(), new PendingRingClosure(previousAtom, place, bondResultHere, isDoubleHere, token.position()));
            return;
        }

        if (opened.atom() == previousAtom)
        {
            throw new InvalidNotationException("Ring closure bonds an atom to itself", source, token.position());
        }

        BondPredicate predicate = resolveRingBondPredicate(opened.bondResult(), bondResultHere);
        builder.addBond(opened.atom(), previousAtom, predicate);
        stereo.recordRingBond(opened.atom(), opened.place(), previousAtom, opened.isDoubleBond() || isDoubleHere);

        registerRingClosureDirectionalEdges(opened.atom(), previousAtom, opened.bondResult(), bondResultHere, token);
    }

    /** Resolves a ring-closure bond's predicate from the expressions at its opening and closing, either may be {@code null}. */
    private BondPredicate resolveRingBondPredicate(BondExpressionParser.Result opening, BondExpressionParser.Result closing)
    {
        if (opening == null && closing == null)
        {
            return defaultBondPredicate();
        }
        if (opening == null)
        {
            return closing.predicate();
        }
        if (closing == null)
        {
            return opening.predicate();
        }
        return opening.predicate().and(closing.predicate());
    }

    /**
     * Hands any direction declared at either end of a just-closed ring-closure bond to {@link #stereo}.
     *
     * @throws InvalidNotationException if both occurrences declare the same direction
     */
    private void registerRingClosureDirectionalEdges(
        QueryAtom openingAtom,
        QueryAtom closingAtom,
        BondExpressionParser.Result openingResult,
        BondExpressionParser.Result closingResult,
        Token closingToken)
    {
        Optional<BondDirection> openingDirection = openingResult != null ? openingResult.direction() : Optional.empty();
        Optional<BondDirection> closingDirection = closingResult != null ? closingResult.direction() : Optional.empty();
        if (openingDirection.isEmpty() && closingDirection.isEmpty())
        {
            return;
        }
        // both ends describe one bond, so the same direction at both is a contradiction
        if (openingDirection.isPresent() && closingDirection.isPresent() && openingDirection.get() == closingDirection.get())
        {
            throw new InvalidNotationException(
                "Ring closure direction must be the opposite of its opening direction, not the same", source, closingToken.position());
        }

        if (openingDirection.isPresent() && !stereo.recordRingClosureDirection(openingAtom, closingAtom, openingDirection.get()))
        {
            throw new InvalidNotationException("Ring closure direction '" + openingDirection.get().symbol()
                + "' contradicts a direction already written at the same atom", source, closingToken.position());
        }
        if (closingDirection.isPresent() && !stereo.recordRingClosureDirection(closingAtom, openingAtom, closingDirection.get()))
        {
            throw new InvalidNotationException("Ring closure direction '" + closingDirection.get().symbol()
                + "' contradicts a direction already written at the same atom", source, closingToken.position());
        }
    }

    /**
     * An unmatched ring-closure digit, recorded at the atom it was opened on.
     *
     * @param place the ring bond's position among the atom's bonds
     * @param bondResult the bond expression written just before the digit, or {@code null}
     * @param position source position of the opening digit
     */
    private record PendingRingClosure(QueryAtom atom, int place, BondExpressionParser.Result bondResult, boolean isDoubleBond, int position)
    {
    }

    /**
     * A chiral atom not yet declared to the builder.
     *
     * @param chirality with any implicit hydrogen already accounted for
     */
    private record Stereocentre(QueryAtom atom, Chirality chirality, boolean hasImplicitHydrogen)
    {
    }

    /** Bonds the atom to the preceding atom, if any, consuming any pending bond expression. */
    private void attachAtom(QueryAtom atom)
    {
        if (previousAtom == null)
        {
            if (pendingBondResult != null)
            {
                throw new InvalidNotationException("Bond expression not preceded by an atom", source, pendingBondPosition);
            }
        }
        else
        {
            BondPredicate predicate = pendingBondResult != null ? pendingBondResult.predicate() : defaultBondPredicate();
            builder.addBond(previousAtom, atom, predicate);
            stereo.recordBond(previousAtom, atom, pendingIsDoubleBond);

            // a direction is only written on a single bond flanking a double bond, never on the double bond itself
            if (!pendingIsDoubleBond && pendingBondResult != null && pendingBondResult.direction().isPresent())
            {
                BondDirection direction = pendingBondResult.direction().get();
                if (!stereo.recordDirection(previousAtom, atom, direction))
                {
                    throw new InvalidNotationException("Bond direction '" + direction.symbol()
                        + "' contradicts a direction already written at the same atom", source, pendingBondPosition);
                }
            }
        }

        pendingBondResult = null;
        pendingIsDoubleBond = false;
        previousAtom = atom;
    }

    /** The predicate for an unwritten bond: single or aromatic. */
    private static BondPredicate defaultBondPredicate()
    {
        return BondPredicates.order(BondOrder.SINGLE).or(BondPredicates.order(BondOrder.AROMATIC));
    }

    private Token peek()
    {
        return cursor.peek();
    }

    private Token peek(int distance)
    {
        return cursor.peek(distance);
    }

    private Token next()
    {
        return cursor.next();
    }
}
