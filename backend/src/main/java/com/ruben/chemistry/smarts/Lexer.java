package com.ruben.chemistry.smarts;

import com.ruben.chemistry.notation.AbstractLexer;
import com.ruben.chemistry.notation.InvalidNotationException;
import com.ruben.chemistry.notation.NotationSymbols;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/** A lexer for SMARTS strings. */
public final class Lexer extends AbstractLexer<Token>
{
    /** Bracket-only structural primitive letters that aren't element symbols: {@code R r D v X h}. */
    private static final String STRUCTURAL_LETTERS = "RrDvXh";

    private final String source;

    /** Tokens lexed from a recursive primitive, handed out before scanning continues. */
    private final Deque<Token> pending = new ArrayDeque<>();

    private int position;
    /** Which token set to lex against, toggled by the brackets. */
    private boolean inBracket;

    public Lexer(String source)
    {
        this.source = source;
    }

    @Override
    protected boolean isEof(Token token)
    {
        return token.type() == TokenType.EOF;
    }

    @Override
    protected Token lexNext()
    {
        // drain tokens queued from a recursive primitive first
        if (!pending.isEmpty())
        {
            return pending.poll();
        }

        if (position >= source.length())
        {
            return new Token(TokenType.EOF, "", source.length());
        }

        char ch = source.charAt(position);

        if (inBracket && ch == ']')
        {
            Token token = emit(TokenType.BRACKET_CLOSE, "]");
            inBracket = false;
            return token;
        }

        // the logical operators mean the same in both modes
        Token logical = lexLogicalOperator(ch);
        if (logical != null)
        {
            return logical;
        }

        if (inBracket)
        {
            return lexBracketToken();
        }

        if (ch == '[')
        {
            Token token = emit(TokenType.BRACKET_OPEN, "[");
            inBracket = true;
            return token;
        }

        return lexOutsideBracketToken();
    }

    /** Lexes a logical operator, valid both inside and outside a bracket atom; {@code null} if {@code ch} isn't one. */
    private Token lexLogicalOperator(char ch)
    {
        return switch (ch)
        {
            case '!' -> emit(TokenType.NOT, "!");
            case ';' -> emit(TokenType.SEMI, ";");
            case '&' -> emit(TokenType.AND, "&");
            case ',' -> emit(TokenType.OR, ",");
            default -> null;
        };
    }

    private Token lexOutsideBracketToken()
    {
        char ch = source.charAt(position);

        if (ch == '(')
        {
            return emit(TokenType.BRANCH_OPEN, "(");
        }
        if (ch == ')')
        {
            return emit(TokenType.BRANCH_CLOSE, ")");
        }
        if (ch == '.')
        {
            return emit(TokenType.DOT, ".");
        }
        if (ch == '~' || ch == '@' || NotationSymbols.isBondSymbol(ch))
        {
            return emit(TokenType.BOND, String.valueOf(ch));
        }
        if (ch == '%')
        {
            return lexPercentRingBond();
        }
        if (Character.isDigit(ch))
        {
            return emit(TokenType.RING_BOND, String.valueOf(ch));
        }
        if (ch == '*')
        {
            return emit(TokenType.ATOM, "*");
        }
        // two-character symbols first, so Cl lexes as one atom
        if (NotationSymbols.startsWithTwoCharOrganicAtom(source, position))
        {
            return emit(TokenType.ATOM, source.substring(position, position + 2));
        }
        if (NotationSymbols.isSingleCharOrganicAtom(ch))
        {
            return emit(TokenType.ATOM, String.valueOf(ch));
        }

        throw new InvalidNotationException("Unexpected character '" + ch + "'", source, position);
    }

    private Token lexBracketToken()
    {
        char ch = source.charAt(position);

        if (Character.isDigit(ch))
        {
            return lexNumberRun();
        }
        if (ch == '@')
        {
            return lexChirality();
        }
        if (ch == '+' || ch == '-')
        {
            return emit(TokenType.SIGN, String.valueOf(ch));
        }
        if (ch == ':')
        {
            return emit(TokenType.COLON, ":");
        }
        if (ch == '#')
        {
            return emit(TokenType.HASH, "#");
        }
        if (ch == '$')
        {
            return lexExpression();
        }
        if (ch == '*')
        {
            return emit(TokenType.ELEMENT, "*");
        }

        int elementLength = NotationSymbols.elementSymbolLengthAt(source, position);
        if (elementLength > 0)
        {
            return emit(TokenType.ELEMENT, source.substring(position, position + elementLength));
        }

        if (STRUCTURAL_LETTERS.indexOf(ch) >= 0)
        {
            return emit(TokenType.STRUCTURAL, String.valueOf(ch));
        }

        throw new InvalidNotationException("Unexpected character '" + ch + "' in bracket atom", source, position);
    }

    /**
     * Lexes a {@code $(...)} recursive primitive.
     *
     * @throws InvalidNotationException if {@code $} isn't followed by {@code (}, or its {@code )} is missing
     */
    private Token lexExpression()
    {
        int dollarPosition = position;
        if (position + 1 >= source.length() || source.charAt(position + 1) != '(')
        {
            throw new InvalidNotationException("Expected '(' after '$' in recursive SMARTS primitive", source, position + 1);
        }

        // find the matching ')', counting nesting
        int start = position + 2;
        int depth = 1;
        int end = start;
        while (end < source.length() && depth > 0)
        {
            char ch = source.charAt(end);
            if (ch == '(')
            {
                depth++;
            }
            else if (ch == ')')
            {
                depth--;
            }
            end++;
        }

        if (depth != 0)
        {
            throw new InvalidNotationException("Unterminated recursive SMARTS primitive, missing ')'", source, dollarPosition);
        }

        // queue the tokens inside $(...)
        String inner = source.substring(start, end - 1);
        List<Token> innerTokens = new Lexer(inner).tokenize();
        for (int i = 0; i < innerTokens.size() - 1; i++) // the trailing EOF is skipped
        {
            Token token = innerTokens.get(i);
            pending.add(new Token(token.type(), token.text(), token.position() + start));
        }
        pending.add(new Token(TokenType.EXPRESSION_END, ")", end - 1));

        position = end;
        return new Token(TokenType.EXPRESSION_START, "$(", dollarPosition);
    }

    private Token lexNumberRun()
    {
        int start = position;
        int end = start;
        while (end < source.length() && Character.isDigit(source.charAt(end)))
        {
            end++;
        }

        String text = source.substring(start, end);
        position = end;
        return new Token(TokenType.NUMBER, text, start);
    }

    private Token lexChirality()
    {
        int start = position;
        boolean doubled = start + 1 < source.length() && source.charAt(start + 1) == '@';
        String text = doubled ? "@@" : "@";
        position = start + text.length();
        return new Token(TokenType.CHIRALITY, text, start);
    }

    /**
     * Lexes a {@code %nn} ring-closure number into a {@link TokenType#RING_BOND} token without the {@code %}.
     *
     * @throws InvalidNotationException if {@code %} is not followed by exactly two digits
     */
    private Token lexPercentRingBond()
    {
        int start = position;
        if (start + 3 > source.length()
            || !Character.isDigit(source.charAt(start + 1))
            || !Character.isDigit(source.charAt(start + 2)))
        {
            throw new InvalidNotationException("Expected two digits after '%' in ring-closure number", source, start);
        }

        String text = source.substring(start + 1, start + 3);
        position = start + 3;
        return new Token(TokenType.RING_BOND, text, start);
    }

    /** Builds a token of the given text at the scan position and advances past it. */
    private Token emit(TokenType type, String text)
    {
        Token token = new Token(type, text, position);
        position += text.length();
        return token;
    }
}
