package com.ruben.chemistry.smiles;

import com.ruben.chemistry.notation.AbstractLexer;
import com.ruben.chemistry.notation.InvalidNotationException;
import com.ruben.chemistry.notation.NotationSymbols;

/** A lexer for SMILES strings. */
public final class Lexer extends AbstractLexer<Token>
{
    private final String source;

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
        if (position >= source.length())
        {
            return new Token(TokenType.EOF, "", source.length());
        }

        if (inBracket)
        {
            // brackets are recognised in both modes as they switch between them
            if (source.charAt(position) == ']')
            {
                Token token = emit(TokenType.BRACKET_CLOSE, "]");
                inBracket = false;
                return token;
            }
            return lexBracketToken();
        }

        if (source.charAt(position) == '[')
        {
            Token token = emit(TokenType.BRACKET_OPEN, "[");
            inBracket = true;
            return token;
        }

        return lexOutsideBracketToken();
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
        if (NotationSymbols.isBondSymbol(ch))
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
        if (ch == '*')
        {
            return emit(TokenType.ELEMENT, "*");
        }

        int elementLength = NotationSymbols.elementSymbolLengthAt(source, position);
        if (elementLength > 0)
        {
            return emit(TokenType.ELEMENT, source.substring(position, position + elementLength));
        }

        throw new InvalidNotationException("Unexpected character '" + ch + "' in bracket atom", source, position);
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
