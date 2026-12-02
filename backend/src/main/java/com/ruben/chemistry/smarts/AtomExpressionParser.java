package com.ruben.chemistry.smarts;

import com.ruben.chemistry.core.Chirality;
import com.ruben.chemistry.notation.InvalidNotationException;
import com.ruben.chemistry.notation.NotationSymbols;
import com.ruben.chemistry.query.AtomPredicate;
import com.ruben.chemistry.query.AtomPredicates;

import java.util.Optional;
import java.util.Set;
import java.util.function.IntFunction;

/** Parses one bracket atom's primitive-expression tokens, e.g. {@code [C,N]}, {@code [CH2]}, {@code [R;!X4]}, {@code [$(C=O)]}. */
final class AtomExpressionParser
{
    /** The result of parsing one bracket atom. */
    public record Result(AtomPredicate predicate, Optional<Chirality> chirality, boolean hasImplicitHydrogen)
    {
    }

    /** Token types that continue an {@code &}-chain: the operator, a primitive start (implicit and), or a chirality marker. */
    private static final Set<TokenType> CONTINUES_AND_CHAIN = Set.of(
        TokenType.AND, TokenType.ELEMENT, TokenType.HASH, TokenType.STRUCTURAL, TokenType.SIGN,
        TokenType.COLON, TokenType.NUMBER, TokenType.NOT, TokenType.EXPRESSION_START, TokenType.CHIRALITY);

    private final TokenCursor cursor;
    private final String source;
    private final SubPatternResolver subPatternResolver;
    private Chirality chirality;
    private boolean hasImplicitHydrogen;

    public AtomExpressionParser(TokenCursor cursor, String source, SubPatternResolver subPatternResolver)
    {
        this.cursor = cursor;
        this.source = source;
        this.subPatternResolver = subPatternResolver;
    }

    /**
     * Parses the atom expression tokens.
     *
     * @throws InvalidNotationException if the tokens don't form a valid atom expression
     */
    public Result parse()
    {
        if (!hasMore())
        {
            throw new InvalidNotationException("Atom expression must not be empty", source, 0);
        }

        AtomPredicate predicate = parseSemiExpression();
        return new Result(predicate, Optional.ofNullable(chirality), hasImplicitHydrogen);
    }

    /** Lowest precedence: {@code ;} is logical AND, so {@code [C,N;R]} is "(C or N) and in a ring". */
    private AtomPredicate parseSemiExpression()
    {
        AtomPredicate result = parseOrExpression();
        while (hasMore() && peek().type() == TokenType.SEMI)
        {
            consume();
            result = result.and(parseOrExpression());
        }
        return result;
    }

    /** {@code ,} is logical OR, binding tighter than {@code ;} but looser than {@code &}. */
    private AtomPredicate parseOrExpression()
    {
        AtomPredicate result = parseAndExpression();
        while (hasMore() && peek().type() == TokenType.OR)
        {
            consume();
            result = result.or(parseAndExpression());
        }
        return result;
    }

    /** {@code &} is logical AND, implied between adjacent primitives, so {@code [C&R]} equals {@code [CR]}. */
    private AtomPredicate parseAndExpression()
    {
        // a chirality marker is not a predicate
        absorbChiralityIfPresent();
        AtomPredicate result = parseUnary();
        while (hasMore() && CONTINUES_AND_CHAIN.contains(peek().type()))
        {
            if (!absorbChiralityIfPresent())
            {
                // the operator is optional
                if (peek().type() == TokenType.AND)
                {
                    consume();
                }
                result = result.and(parseUnary());
            }
        }
        return result;
    }

    /**
     * Consumes and records a chirality marker at the current position, if any.
     *
     * @throws InvalidNotationException if a chirality marker was already recorded
     */
    private boolean absorbChiralityIfPresent()
    {
        if (hasMore() && peek().type() == TokenType.CHIRALITY)
        {
            Token token = consume();
            if (chirality != null)
            {
                throw new InvalidNotationException("An atom cannot declare chirality twice", source, token.position());
            }
            chirality = Chirality.fromSymbol(token.text());
            return true;
        }
        return false;
    }

    /** Highest precedence: {@code !} negates a single primitive, so {@code [!C]} is "not carbon". */
    private AtomPredicate parseUnary()
    {
        if (!hasMore())
        {
            throw new InvalidNotationException("Expected an atom primitive", source, source.length());
        }
        if (peek().type() == TokenType.NOT)
        {
            consume();
            return parseUnary().negate();
        }
        return parsePrimitive();
    }

    private AtomPredicate parsePrimitive()
    {
        Token token = consume();
        return switch (token.type())
        {
            case NUMBER -> AtomPredicates.isotope(Integer.parseInt(token.text()));
            case ELEMENT -> elementPrimitive(token.text());
            case HASH -> AtomPredicates.atomicNumber(requireNumber('#'));
            case STRUCTURAL -> structuralPrimitive(token.text());
            case SIGN -> chargePrimitive(token);
            case COLON -> AtomPredicates.atomClass(requireNumber(':'));
            case EXPRESSION_START -> AtomPredicates.recursive(subPatternResolver.resolve(cursor));
            default -> throw new InvalidNotationException(
                "Unexpected token '" + token.text() + "' in atom expression", source, token.position());
        };
    }

    private AtomPredicate elementPrimitive(String text)
    {
        if (text.equals("*"))
        {
            return AtomPredicates.any();
        }
        // H inside brackets is the hydrogen count, not the element (even just [H])
        // TODO this is what Daylight does, but feels off
        if (text.equals("H"))
        {
            int count = hasNumberNext() ? consumeNumber() : 1;
            // a hydrogen counts as a neighbour for chirality
            hasImplicitHydrogen = count > 0;
            return AtomPredicates.hydrogenCount(count);
        }
        if (NotationSymbols.isAromaticSymbol(text))
        {
            return AtomPredicates.aromatic(NotationSymbols.canonicalElement(text));
        }
        return AtomPredicates.element(text);
    }

    private AtomPredicate structuralPrimitive(String letter)
    {
        // R and h also stand alone, the others require a count
        return switch (letter)
        {
            case "R" -> hasNumberNext() ? AtomPredicates.ringCount(consumeNumber()) : AtomPredicates.inRing();
            case "h" -> countedPrimitive(AtomPredicates::implicitHydrogenCount, 1);
            case "r" -> AtomPredicates.ringSize(requireNumber('r'));
            case "D" -> AtomPredicates.degree(requireNumber('D'));
            case "v" -> AtomPredicates.valence(requireNumber('v'));
            case "X" -> AtomPredicates.connectivity(requireNumber('X'));
            default -> throw new IllegalStateException("Unreachable structural letter '" + letter + "'");
        };
    }

    private AtomPredicate chargePrimitive(Token firstSign)
    {
        int sign = firstSign.text().equals("+") ? 1 : -1;

        if (hasNumberNext())
        {
            return AtomPredicates.charge(sign * consumeNumber());
        }

        // repeated signs: [Ca++] means [Ca+2]
        int magnitude = 1;
        while (hasMore() && peek().type() == TokenType.SIGN && peek().text().equals(firstSign.text()))
        {
            consume();
            magnitude++;
        }
        return AtomPredicates.charge(sign * magnitude);
    }

    /** Builds the predicate from the count written, or from {@code defaultCount} if none follows. */
    private AtomPredicate countedPrimitive(IntFunction<AtomPredicate> factory, int defaultCount)
    {
        return factory.apply(hasNumberNext() ? consumeNumber() : defaultCount);
    }

    /**
     * Consumes the number following a primitive.
     *
     * @throws InvalidNotationException if the next token isn't a {@link TokenType#NUMBER}
     */
    private int requireNumber(char primitiveLetter)
    {
        if (!hasNumberNext())
        {
            int position = hasMore() ? peek().position() : source.length();
            throw new InvalidNotationException("Expected a number after '" + primitiveLetter + "'", source, position);
        }
        return consumeNumber();
    }

    private boolean hasNumberNext()
    {
        return hasMore() && peek().type() == TokenType.NUMBER;
    }

    private int consumeNumber()
    {
        return Integer.parseInt(consume().text());
    }

    private boolean hasMore()
    {
        return !cursor.isAtEnd();
    }

    private Token peek()
    {
        return cursor.peek();
    }

    private Token consume()
    {
        return cursor.next();
    }
}
