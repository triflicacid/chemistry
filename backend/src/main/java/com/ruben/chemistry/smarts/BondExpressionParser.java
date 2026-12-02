package com.ruben.chemistry.smarts;

import com.ruben.chemistry.core.BondDirection;
import com.ruben.chemistry.core.BondOrder;
import com.ruben.chemistry.notation.InvalidNotationException;
import com.ruben.chemistry.query.BondPredicate;
import com.ruben.chemistry.query.BondPredicates;

import java.util.Optional;
import java.util.Set;

/** Parses one bond's primitive-expression tokens, e.g. {@code -,=}, {@code -@}, {@code !@}, {@code /}. */
final class BondExpressionParser
{
    /** The result of parsing one bond. */
    public record Result(BondPredicate predicate, Optional<BondDirection> direction)
    {
    }

    /** Token types that continue an {@code &}-chain: the operator or a primitive start (implicit and). */
    private static final Set<TokenType> CONTINUES_AND_CHAIN = Set.of(TokenType.AND, TokenType.BOND, TokenType.NOT);

    private final TokenCursor cursor;
    private final String source;
    private BondDirection direction;

    public BondExpressionParser(TokenCursor cursor, String source)
    {
        this.cursor = cursor;
        this.source = source;
    }

    /**
     * Parses the bond expression tokens.
     *
     * @throws InvalidNotationException if the tokens don't form a valid bond expression
     */
    public Result parse()
    {
        if (!hasMore())
        {
            throw new InvalidNotationException("Bond expression must not be empty", source, 0);
        }

        BondPredicate predicate = parseSemiExpression();
        return new Result(predicate, Optional.ofNullable(direction));
    }

    /** Lowest precedence: {@code ;} is logical AND, so {@code -,=;@} is "(single or double) and a ring bond". */
    private BondPredicate parseSemiExpression()
    {
        BondPredicate result = parseOrExpression();
        while (hasMore() && peek().type() == TokenType.SEMI)
        {
            consume();
            result = result.and(parseOrExpression());
        }
        return result;
    }

    /** {@code ,} is logical OR, binding tighter than {@code ;} but looser than {@code &}. */
    private BondPredicate parseOrExpression()
    {
        BondPredicate result = parseAndExpression();
        while (hasMore() && peek().type() == TokenType.OR)
        {
            consume();
            result = result.or(parseAndExpression());
        }
        return result;
    }

    /** {@code &} is logical AND, implied between adjacent primitives, so {@code -&@} equals {@code -@}. */
    private BondPredicate parseAndExpression()
    {
        BondPredicate result = parseUnary();
        while (hasMore() && CONTINUES_AND_CHAIN.contains(peek().type()))
        {
            // the operator is optional
            if (peek().type() == TokenType.AND)
            {
                consume();
            }
            result = result.and(parseUnary());
        }
        return result;
    }

    /** Highest precedence: {@code !} negates a single primitive, so {@code !@} is a chain bond. */
    private BondPredicate parseUnary()
    {
        if (!hasMore())
        {
            throw new InvalidNotationException("Expected a bond primitive", source, source.length());
        }
        if (peek().type() == TokenType.NOT)
        {
            consume();
            return parseUnary().negate();
        }
        return parsePrimitive();
    }

    private BondPredicate parsePrimitive()
    {
        Token token = consume();
        if (token.type() != TokenType.BOND)
        {
            throw new InvalidNotationException("Unexpected token '" + token.text() + "' in bond expression", source, token.position());
        }

        char symbol = token.text().charAt(0);
        if (symbol == '~')
        {
            return BondPredicates.any();
        }
        if (symbol == '@')
        {
            return BondPredicates.ringBond();
        }
        if (BondDirection.isSymbol(symbol))
        {
            direction = BondDirection.fromSymbol(symbol);
            return BondPredicates.order(BondOrder.SINGLE);
        }
        return BondPredicates.order(BondOrder.fromSymbol(symbol));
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
