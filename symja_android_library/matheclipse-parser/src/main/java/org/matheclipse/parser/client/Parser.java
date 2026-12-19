/*
 * Copyright 2005-2024 Axel Kramer (axelclk@gmail.com)
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License
 * is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express
 * or implied. See the License for the specific language governing permissions and limitations under
 * the License.
 */
package org.matheclipse.parser.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.matheclipse.parser.client.ast.ASTNode;
import org.matheclipse.parser.client.ast.FunctionNode;
import org.matheclipse.parser.client.ast.IConstantOperators;
import org.matheclipse.parser.client.ast.INodeParserFactory;
import org.matheclipse.parser.client.ast.IntegerNode;
import org.matheclipse.parser.client.ast.NumberNode;
import org.matheclipse.parser.client.ast.PatternNode;
import org.matheclipse.parser.client.ast.SymbolNode;
import org.matheclipse.parser.client.operator.ASTNodeFactory;
import org.matheclipse.parser.client.operator.InfixOperator;
import org.matheclipse.parser.client.operator.Operator;
import org.matheclipse.parser.client.operator.OperatorTable;
import org.matheclipse.parser.client.operator.PostfixOperator;
import org.matheclipse.parser.client.operator.Precedence;
import org.matheclipse.parser.client.operator.PrefixOperator;

/**
 * Create an expression of the <code>ASTNode</code> class-hierarchy from a math formulas string
 * representation.
 * 
 * <p>
 * See <a href="http://en.wikipedia.org/wiki/Operator-precedence_parser">Operator -precedence
 * parser</a> for the idea, how to parse the operators depending on their precedence.
 */
public class Parser extends Scanner {

  /**
   * The precedence of <code>?</code>, <code>PatternTest</code>.
   *
   * <p>
   * A <code>:</code> standing after a symbol names a pattern, and that reading is accepted even
   * where the operator's own precedence would not reach - <code>x*y:z</code> is
   * <code>x (y:z)</code>. A bare <code>_Symbol?test:default</code> is read that way too, as
   * <code>PatternTest[_Symbol, Pattern[test, default]]</code>, and <code>a::b:c</code> as
   * <code>MessageName[a, Pattern[b, c]]</code>. Only inside the pattern of a named
   * argument <code>name:_Symbol?test:default</code> does it not reach into the test: there the
   * second <code>:</code> gives the named argument its default (see {@link #fPatternNameLevel}).
   */
  private static final int PATTERN_TEST_PRECEDENCE = 680;

  /**
   * The bracket depth at which the pattern of a <code>name:pattern</code> is being read, or -1.
   */
  private int fPatternNameLevel = -1;

  /** The largest exponent of 10 in a literal <code>n*^e</code> which is multiplied out while parsing. */
  private static final int MAX_LITERAL_EXPONENT = 100000;

  /** The precedence of <code>;;</code>, <code>Span</code>. */
  private static final int SPAN_PRECEDENCE = 305;

  /** SymbolNode for <code>Derivative</code> corresponding to <code>F#Derivative</code> */
  public static final SymbolNode DERIVATIVE = new SymbolNode("Derivative");

  /** Use '('...')' as brackets for function arguments */
  private final boolean fRelaxedSyntax;

  protected INodeParserFactory fFactory;

  /** List of ASTNodes used for parsing packages */
  private List<ASTNode> fNodeList = null;

  public Parser() {
    this(ASTNodeFactory.MMA_STYLE_FACTORY, false, false);
  }

  /**
   * Create an expression of the <code>ASTNode</code> class-hierarchy from a math formulas string
   * representation
   *
   * <p>
   * See <a href="http://en.wikipedia.org/wiki/Operator-precedence_parser">Operator -precedence
   * parser</a> for the idea, how to parse the operators depending on their precedence.
   *
   * @param relaxedSyntax if <code>true</code>, use '('...')' as brackets for function arguments
   */
  public Parser(final boolean relaxedSyntax) {
    this(ASTNodeFactory.MMA_STYLE_FACTORY, relaxedSyntax);
  }

  /**
   * Create an expression of the <code>ASTNode</code> class-hierarchy from a math formulas string
   * representation
   *
   * <p>
   * See <a href="http://en.wikipedia.org/wiki/Operator-precedence_parser">Operator -precedence
   * parser</a> for the idea, how to parse the operators depending on their precedence.
   *
   * @param relaxedSyntax if <code>true</code>, use '('...')' as brackets for function arguments
   * @param scriptMode parse several expressions, separated by newlines, into an internal list of
   *        ASTNodes, instead of one expression
   */
  public Parser(final boolean relaxedSyntax, boolean scriptMode) {
    this(ASTNodeFactory.MMA_STYLE_FACTORY, relaxedSyntax, scriptMode);
  }

  /**
   * Create an expression of the <code>ASTNode</code> class-hierarchy from a math formulas string
   * representation
   *
   * <p>
   * See <a href="http://en.wikipedia.org/wiki/Operator-precedence_parser">Operator -precedence
   * parser</a> for the idea, how to parse the operators depending on their precedence.
   *
   * @param factory a parser factory
   * @param relaxedSyntax if <code>true</code>, use '('...')' as brackets for function arguments
   */
  public Parser(INodeParserFactory factory, final boolean relaxedSyntax) {
    this(factory, relaxedSyntax, false);
  }

  /**
   * Create an expression of the <code>ASTNode</code> class-hierarchy from a math formulas string
   * representation
   *
   * <p>
   * See <a href="http://en.wikipedia.org/wiki/Operator-precedence_parser">Operator -precedence
   * parser</a> for the idea, how to parse the operators depending on their precedence.
   *
   * @param factory a parser factory
   * @param relaxedSyntax if <code>true</code>, use '('...')' as brackets for function arguments
   * @param scriptMode parse several expressions, separated by newlines, into an internal list of
   *        ASTNodes, instead of one expression
   */
  public Parser(INodeParserFactory factory, final boolean relaxedSyntax, boolean scriptMode) {
    super(scriptMode, ParserConfig.EXPLICIT_TIMES_OPERATOR);
    this.fRelaxedSyntax = relaxedSyntax;
    this.fFactory = factory;
    if (scriptMode) {
      fNodeList = new ArrayList<ASTNode>(256);
    }
  }

  /**
   * Determine the current BinaryOperator
   *
   * @return <code>null</code> if no binary operator could be determined
   */
  private InfixOperator determineBinaryOperator() {
    Operator oper;
    for (int i = 0; i < fOperList.size(); i++) {
      oper = fOperList.get(i);
      if (oper instanceof InfixOperator) {
        return (InfixOperator) oper;
      }
    }
    return null;
  }

  /**
   * Determine the current PostfixOperator
   *
   * @return <code>null</code> if no postfix operator could be determined
   */
  private PostfixOperator determinePostfixOperator() {
    Operator oper;
    for (int i = 0; i < fOperList.size(); i++) {
      oper = fOperList.get(i);
      if (oper instanceof PostfixOperator) {
        return (PostfixOperator) oper;
      }
    }
    return null;
  }

  /**
   * Determine the current PrefixOperator
   *
   * @return <code>null</code> if no prefix operator could be determined
   */
  private PrefixOperator determinePrefixOperator() {
    Operator oper;
    for (int i = 0; i < fOperList.size(); i++) {
      oper = fOperList.get(i);
      if (oper instanceof PrefixOperator) {
        return (PrefixOperator) oper;
      }
    }
    return null;
  }

  /**
   * Whether the operator token the scanner is on is a comparison operator.
   *
   * <p>
   * Asks the operator, not the token text. A unicode spelling is registered as a second token for
   * the very same operator instance, so testing the text made the chaining loops skip
   * <code>a \u2264 b \u2264 c</code> while running for <code>a &lt;= b &lt;= c</code> - the first
   * nested, the second flattened.
   */
  private boolean isComparatorToken() {
    InfixOperator infixOperator = determineBinaryOperator();
    return infixOperator != null && infixOperator.isComparator();
  }

  /** construct the arguments for an expression */
  private void getArguments(final FunctionNode function) throws SyntaxError {
    do {
      if (fToken == TT_COMMA) {
        function.add(fFactory.createSymbol(IConstantOperators.Null));
      } else {
        function.add(parseExpression());
      }

      if (fToken != TT_COMMA) {
        break;
      }

      getNextToken();
      if (fToken == TT_PRECEDENCE_CLOSE || fToken == TT_ARGUMENTS_CLOSE) {
        function.add(fFactory.createSymbol(IConstantOperators.Null));
        break;
      }

    } while (true);
  }

  private ASTNode getFactor(final int min_precedence) throws SyntaxError {
    ASTNode temp = null;

    switch (fToken) {
      case TT_IDENTIFIER:
        final SymbolNode symbol = getSymbol();
        if (fToken >= TT_BLANK && fToken <= TT_BLANK_COLON) {
          temp = getBlankPatterns(symbol, min_precedence);
        } else {
          temp = symbol;
        }
        return parseArguments(temp);
      case TT_PRECEDENCE_OPEN:
        fRecursionDepth++;
        try {
          getNextToken();

          temp = parseExpression();

          if (fToken != TT_PRECEDENCE_CLOSE) {
            throwSyntaxError("\')\' expected.");
          }
        } finally {
          fRecursionDepth--;
        }
        getNextToken();
        if (fToken == TT_PRECEDENCE_OPEN) {
          if (!ParserConfig.EXPLICIT_TIMES_OPERATOR) {
            Operator oper = fFactory.get("Times");
            if (ParserConfig.DOMINANT_IMPLICIT_TIMES || oper.getPrecedence() >= min_precedence) {
              return getTimesImplicit(temp);
            }
          }
        }
        if (fToken == TT_ARGUMENTS_OPEN) {
          return getFunctionArguments(temp);
        }
        return temp;

      case TT_FLOOR_OPEN:
      case TT_CEILING_OPEN: {
        // ⌊x⌋ is Floor(x) and ⌈x⌉ is Ceiling(x)
        final boolean floor = fToken == TT_FLOOR_OPEN;
        fRecursionDepth++;
        try {
          getNextToken();
          temp = parseExpression();
          if (fToken != (floor ? TT_FLOOR_CLOSE : TT_CEILING_CLOSE)) {
            throwSyntaxError(floor ? "'\u230B' expected." : "'\u2309' expected.");
          }
        } finally {
          fRecursionDepth--;
        }
        getNextToken();
        final FunctionNode rounded =
            fFactory.createFunction(fFactory.createSymbol(floor ? "Floor" : "Ceiling"));
        rounded.add(temp);
        return rounded;
      }

      case TT_LIST_OPEN:
        return parseArguments(getList());

      case TT_ANGLE_OPEN:
      case TT_BRACKETING_BAR_OPEN:
      case TT_DOUBLE_BRACKETING_BAR_OPEN: {
        // \u2329a, b, ...\u232A is AngleBracket(a, b, ...), the bars BracketingBar(...) and
        // DoubleBracketingBar(...)
        final int open = fToken;
        final FunctionNode matchfix =
            fFactory.createFunction(fFactory.createSymbol(matchfixHead(open)));
        fRecursionDepth++;
        try {
          getNextToken();
          if (fToken != open + 1) {
            getArguments(matchfix);
          }
          if (fToken != open + 1) {
            throwSyntaxError("'" + matchfixClose(open) + "' expected.");
          }
        } finally {
          fRecursionDepth--;
        }
        getNextToken();
        return parseArguments(matchfix);
      }
      case TT_BLANK:
      case TT_BLANK_BLANK:
      case TT_BLANK_BLANK_BLANK:
      case TT_BLANK_OPTIONAL:
      case TT_BLANK_COLON:
        return getBlanks(temp, min_precedence);
      case TT_DIGIT: {
        // a number may be applied like a head: 10[2, 5]
        final ASTNode number = getNumber(false);
        if (fToken == TT_ARGUMENTS_OPEN) {
          return getFunctionArguments(number);
        }
        return number;
      }
      case TT_STRING:
        ASTNode str = getString();
        return parseArguments(str);
      case TT_BOX_ESCAPE: {
        // a box escape \!\( ... \) is read into an expression, which this parser doesn't build:
        // the node hands the text on to ToExpression, written with the characters a string keeps
        // for the delimiters
        final StringBuilder escape = new StringBuilder(fBoxText.length() + 3);
        if (fBoxInterpret) {
          escape.append(BOX_BANG);
        }
        escape.append(BOX_OPEN).append(fBoxText).append(BOX_CLOSE);
        final FunctionNode toExpression =
            fFactory.createFunction(fFactory.createSymbol("ToExpression"));
        toExpression.add(fFactory.createString(escape));
        getNextToken();
        return parseArguments(toExpression);
      }
      case TT_PERCENT:
        final FunctionNode out =
            fFactory.createFunction(fFactory.createSymbol(IConstantOperators.Out));

        int countPercent = 1;
        getNextToken();
        if (fToken == TT_DIGIT) {
          countPercent = getJavaInt();
          out.add(fFactory.createInteger(countPercent));
          return out;
        }

        while (fToken == TT_PERCENT) {
          countPercent++;
          getNextToken();
        }

        out.add(fFactory.createInteger(-countPercent));
        return parseArguments(out);
      case TT_SLOT: {
        // a slot number or name must follow the '#' directly
        final boolean adjacent = isSlotArgumentAdjacent();
        getNextToken();
        final FunctionNode slot =
            fFactory.createFunction(fFactory.createSymbol(IConstantOperators.Slot));
        if (!adjacent) {
          slot.add(fFactory.createInteger(1));
        } else if (fToken == TT_DIGIT) {
          slot.add(fFactory.createInteger(getJavaInt()));
        } else if (fToken == TT_IDENTIFIER) {
          // #name is Slot["name"]: the name is a key and no symbol, so a value assigned to a
          // symbol of that name doesn't matter
          scanIdentifier();
          slot.add(fFactory.createString(new StringBuilder(fIdentifier)));
          getNextToken();
        } else if (fToken == TT_STRING) {
          slot.add(getString());
        } else {
          slot.add(fFactory.createInteger(1));
        }
        return parseArguments(slot);
      }
      case TT_SLOTSEQUENCE: {
        final boolean adjacent = isSlotArgumentAdjacent();
        getNextToken();
        final FunctionNode slotSequencce =
            fFactory.createFunction(fFactory.createSymbol(IConstantOperators.SlotSequence));
        if (adjacent && fToken == TT_DIGIT) {
          slotSequencce.add(getNumber(false));
        } else {
          slotSequencce.add(fFactory.createInteger(1));
        }
        return parseArguments(slotSequencce);
      }
      case TT_ASSOCIATION_OPEN:
        final FunctionNode function =
            fFactory.createFunction(fFactory.createSymbol(IConstantOperators.List));
        fRecursionDepth++;
        try {
          getNextToken();
          if (fToken != TT_ASSOCIATION_CLOSE) {
            do {
              function.add(parseExpression());
              if (fToken != TT_COMMA) {
                break;
              }

              getNextToken();
            } while (true);

            if (fToken != TT_ASSOCIATION_CLOSE) {
              throwSyntaxError("\'|>\' expected.");
            }
          }
          final FunctionNode assoc =
              fFactory.createFunction(fFactory.createSymbol(IConstantOperators.Association));
          assoc.add(function);
          temp = assoc;
        } finally {
          fRecursionDepth--;
        }
        // read what follows `|>` only after the depth is back: in a script a newline there ends the
        // statement, and reading it while still counted as inside the association swallowed it, so
        // the next definition in the file was multiplied onto this one
        getNextToken();
        if (fToken == TT_PRECEDENCE_OPEN) {
          if (!fExplicitTimes) {
            Operator oper = fFactory.get("Times");
            if (ParserConfig.DOMINANT_IMPLICIT_TIMES || oper.getPrecedence() >= min_precedence) {
              return getTimesImplicit(temp);
            }
          }
        }
        if (fToken == TT_ARGUMENTS_OPEN) {
          return getFunctionArguments(temp);
        }
        return temp;

      case TT_PRECEDENCE_CLOSE:
        throwSyntaxError("Too much closing ) in factor.");
        break;
      case TT_LIST_CLOSE:
        throwSyntaxError("Too much closing } in factor.");
        break;
      case TT_ARGUMENTS_CLOSE:
        throwSyntaxError("Too much closing ] in factor.");
        break;
      case TT_ASSOCIATION_CLOSE:
        throwSyntaxError("Too much closing |> in factor.");
        break;
      default:
    }

    throwSyntaxError("Error in factor at character: '" + fCurrentChar + "' (Token:" + fToken
        + " \\u" + Integer.toHexString(fCurrentChar | 0x10000).substring(1) + ")");
    return null;
  }

  private ASTNode getBlanks(ASTNode temp, final int min_precedence) {
    if (fToken == TT_BLANK) {
      if (isWhitespace()) {
        getNextToken();
        temp = fFactory.createPattern(null, null);
      } else {
        getNextToken();
        if (isSymbolIdentifier()) {
          final ASTNode check = getSymbol();
          temp = fFactory.createPattern(null, check);
        } else {
          temp = fFactory.createPattern(null, null);
        }
      }
    } else if (fToken == TT_BLANK_BLANK) {
      // read '__'
      if (isWhitespace()) {
        getNextToken();
        temp = fFactory.createPattern2(null, null);
      } else {
        getNextToken();
        if (isSymbolIdentifier()) {
          final ASTNode check = getSymbol();
          temp = fFactory.createPattern2(null, check);
        } else {
          temp = fFactory.createPattern2(null, null);
        }
      }
    } else if (fToken == TT_BLANK_BLANK_BLANK) {
      // read '___'
      if (isWhitespace()) {
        getNextToken();
        temp = fFactory.createPattern3(null, null);
      } else {
        getNextToken();
        if (isSymbolIdentifier()) {
          final ASTNode check = getSymbol();
          temp = fFactory.createPattern3(null, check);
        } else {
          temp = fFactory.createPattern3(null, null);
        }
      }
    } else if (fToken == TT_BLANK_OPTIONAL) {
      // read '_.'
      if (isWhitespace()) {
        getNextToken();
        temp = fFactory.createPattern(null, null, true);
      } else {
        getNextToken();
        if (isSymbolIdentifier()) {
          final ASTNode check = getSymbol();
          temp = fFactory.createPattern(null, check, true);
        } else {
          temp = fFactory.createPattern(null, null, true);
        }
      }
    } else if (fToken == TT_BLANK_COLON) {
      // read '_:'
      getNextToken();
      ASTNode defaultValue = parseLookaheadOperator(OPTIONAL_PRECEDENCE);
      // temp = fFactory.createPattern(null, null, defaultValue);

      final FunctionNode function =
          fFactory.createAST(fFactory.createSymbol(IConstantOperators.Optional));
      function.add(fFactory.createPattern(null, null, false));
      function.add(defaultValue);
      temp = function;
    }

    if (fToken == TT_OPERATOR && fOperatorString.equals(":")) {
      getNextToken();
      ASTNode defaultValue = parseLookaheadOperator(OPTIONAL_PRECEDENCE);
      final FunctionNode function =
          fFactory.createAST(fFactory.createSymbol(IConstantOperators.Optional));
      function.add(temp);
      function.add(defaultValue);
      temp = function;
    }

    return parseArguments(temp);
  }

  private ASTNode getBlankPatterns(final SymbolNode symbol, final int min_precedence) {
    ASTNode temp = null;
    if (fToken == TT_BLANK) {
      // read '_'
      if (isWhitespace()) {
        temp = fFactory.createPattern(symbol, null);
        getNextToken();
      } else {
        getNextToken();
        if (isSymbolIdentifier()) {
          final ASTNode check = getSymbol();
          temp = fFactory.createPattern(symbol, check);
        } else {
          temp = fFactory.createPattern(symbol, null);
        }
      }
    } else if (fToken == TT_BLANK_BLANK) {
      // read '__'
      if (isWhitespace()) {
        temp = fFactory.createPattern2(symbol, null);
        getNextToken();
      } else {
        getNextToken();
        if (isSymbolIdentifier()) {
          final ASTNode check = getSymbol();
          temp = fFactory.createPattern2(symbol, check);
        } else {
          temp = fFactory.createPattern2(symbol, null);
        }
      }
    } else if (fToken == TT_BLANK_BLANK_BLANK) {
      // read '___'
      if (isWhitespace()) {
        temp = fFactory.createPattern3(symbol, null);
        getNextToken();
      } else {
        getNextToken();
        if (isSymbolIdentifier()) {
          final ASTNode check = getSymbol();
          temp = fFactory.createPattern3(symbol, check);
        } else {
          temp = fFactory.createPattern3(symbol, null);
        }
      }
    } else if (fToken == TT_BLANK_OPTIONAL) {
      // read '_.'
      if (isWhitespace()) {
        temp = fFactory.createPattern(symbol, null, true);
        getNextToken();
      } else {
        getNextToken();
        if (isSymbolIdentifier()) {
          final ASTNode check = getSymbol();
          temp = fFactory.createPattern(symbol, check, true);
        } else {
          temp = fFactory.createPattern(symbol, null, true);
        }
      }
    } else if (fToken == TT_BLANK_COLON) {
      // read '_:'
      getNextToken();
      ASTNode defaultValue = parseLookaheadOperator(OPTIONAL_PRECEDENCE);
      temp = fFactory.createFunction(fFactory.createSymbol(IConstantOperators.Optional), //
          fFactory.createPattern(symbol, null, false), //
          defaultValue);
    }

    if (fToken == TT_OPERATOR && fOperatorString.equals(":")) {
      getNextToken();
      ASTNode defaultValue = parseLookaheadOperator(OPTIONAL_PRECEDENCE);
      temp = fFactory.createFunction(fFactory.createSymbol(IConstantOperators.Optional), temp,
          defaultValue);
    }
    return temp;
  }

  /**
   * The current token is <code>TT_IDENTIFIER</code> and it is not followed by a <code>_</code>
   * &quot;pattern character&quot;.
   *
   * @return
   */
  private boolean isSymbolIdentifier() {
    return fToken == TT_IDENTIFIER && fCurrentPosition < fInputString.length
        && fInputString[fCurrentPosition] != '_';
  }

  public INodeParserFactory getFactory() {
    return fFactory;
  }

  /** Get a function f[...][...] */
  FunctionNode getFunction(final ASTNode head) throws SyntaxError {
    final FunctionNode function = fFactory.createAST(head);

    getNextToken();

    FunctionNode fun = functionNodeClosed(function);
    if (fun != null) {
      return fun;
    }
    fRecursionDepth++;
    try {
      getArguments(function);
    } finally {
      fRecursionDepth--;
    }
    fun = functionNodeClosed(function);
    if (fun != null) {
      return fun;
    }
    if (fRelaxedSyntax) {
      throwSyntaxError("')' expected.");
    } else {
      throwSyntaxError("']' expected.");
    }
    return null;
  }

  /**
   * Test if the current token is closing parenthesis.
   *
   * @param function
   * @return <code>null</code> if function wasn't closed
   */
  private FunctionNode functionNodeClosed(final FunctionNode function) {
    if (fRelaxedSyntax) {
      if (fToken == TT_PRECEDENCE_CLOSE) {
        getNextToken();
        if (fToken == TT_PRECEDENCE_OPEN) {
          return function;
        }
        if (fToken == TT_ARGUMENTS_OPEN) {
          return getFunctionArguments(function);
        }
        return function;
      }
    } else {
      if (fToken == TT_ARGUMENTS_CLOSE) {
        getNextToken();
        if (fToken == TT_ARGUMENTS_OPEN) {
          return getFunctionArguments(function);
        }
        return function;
      }
    }
    return null;
  }

  /** Get a function f[...][...] */
  FunctionNode getFunctionArguments(final ASTNode head) throws SyntaxError {
    final FunctionNode function = fFactory.createAST(head);
    fRecursionDepth++;

    getNextToken();
    if (fToken == TT_ARGUMENTS_CLOSE) {
      fRecursionDepth--;
      getNextToken();
      if (fToken == TT_ARGUMENTS_OPEN) {
        return getFunctionArguments(function);
      }
      return function;
    }
    getArguments(function);
    fRecursionDepth--;

    if (fToken == TT_ARGUMENTS_CLOSE) {
      getNextToken();
      if (fToken == TT_ARGUMENTS_OPEN) {
        return getFunctionArguments(function);
      }
      return function;
    }

    throwSyntaxError("']' expected.");
    return null;
  }

  @Override
  protected boolean isOperatorCharacters() {
    return fFactory.isOperatorChar(fCurrentChar);
  }

  @Override
  protected boolean isOperatorCharacters(char ch) {
    return fFactory.isOperatorChar(ch);
  }

  /**
   * protected List<Operator> getOperator()
   *
   * @return
   */
  @Override
  protected final List<Operator> getOperator() {
    char lastChar;
    final int startPosition = fCurrentPosition - 1;
    // Longest match wins: probe every prefix of the token through a view over the input rather
    // than building a String for each one.
    fOperatorWindow.set(startPosition, fCurrentPosition - startPosition);
    List<Operator> list = fFactory.getOperatorList(fOperatorWindow);
    List<Operator> lastList = null;
    int lastOperatorPosition = -1;
    if (list != null) {
      lastList = list;
      lastOperatorPosition = fCurrentPosition;
    }
    getChar();
    while (fFactory.isOperatorChar(fCurrentChar)) {
      if (fCurrentChar == '.' && isValidPosition() && Character.isDigit(charAtPosition())) {
        // special case "dot is start of floating number" -- 1/.2 => 0.5
        break;
      }
      lastChar = fCurrentChar;
      fOperatorWindow.set(startPosition, fCurrentPosition - startPosition);
      list = fFactory.getOperatorList(fOperatorWindow);
      if (list != null) {
        lastList = list;
        lastOperatorPosition = fCurrentPosition;
      }
      getChar();
      if (lastChar == ';' && fCurrentChar != ';') {
        break;
      }
    }
    if (lastOperatorPosition > 0) {
      fCurrentPosition = lastOperatorPosition;
      fOperatorStartPosition = startPosition;
      // Built from the prefix that actually matched - see the note in ExprParser#getOperator().
      fOperatorString =
          new String(fInputString, startPosition, lastOperatorPosition - startPosition);
      if (fOperatorString.equals("=")) {
        int unsetPosition = unsetDotPosition(lastOperatorPosition);
        if (unsetPosition > 0) {
          fCurrentPosition = unsetPosition;
          fOperatorString = "=.";
          fOperatorWindow.set(startPosition, 1);
          List<Operator> unset = fFactory.getOperatorList("=.");
          if (unset != null) {
            return unset;
          }
        }
      }
      return lastList;
    }
    final int endPosition = fCurrentPosition;
    fCurrentPosition = startPosition;
    throwSyntaxError("Operator token not found: "
        + new String(fInputString, startPosition, endPosition - 1 - startPosition));
    return null;
  }


  /**
   * Read <code>= .</code> as the <code>=.</code> that means <code>Unset</code>.
   *
   * <p>
   * An operator token is one run of operator characters, so a space between the two and packages
   * write - made the <code>.</code> the start of a number instead. Only a <code>.</code> that
   * begins nothing else counts: <code>x = .5</code> is a number, and <code>x = ..</code> is not an
   * unset.
   *
   * @param afterOperator the position just after the <code>=</code>
   * @return the position just after the <code>.</code>, or <code>-1</code> if this is not an unset
   */
  private int unsetDotPosition(int afterOperator) {
    int position = afterOperator;
    while (position < fInputString.length
        && (fInputString[position] == ' ' || fInputString[position] == '\t')) {
      position++;
    }
    if (position >= fInputString.length || fInputString[position] != '.') {
      return -1;
    }
    int next = position + 1;
    if (next < fInputString.length
        && (Character.isDigit(fInputString[next]) || fInputString[next] == '.')) {
      return -1;
    }
    return next;
  }

  /** Get a list {...} */
  private ASTNode getList() throws SyntaxError {
    final FunctionNode function =
        fFactory.createFunction(fFactory.createSymbol(IConstantOperators.List));
    fRecursionDepth++;
    getNextToken();
    if (fToken == TT_LIST_CLOSE) {
      fRecursionDepth--;
      getNextToken();

      return function;
    }
    getArguments(function);
    fRecursionDepth--;
    if (fToken == TT_LIST_CLOSE) {
      getNextToken();

      return function;
    }

    throwSyntaxError("'}' expected.");
    return null;
  }

  /**
   * Method Declaration.
   *
   * @return
   * @see
   */
  private ASTNode getNumber(final boolean negative) throws SyntaxError {
    ASTNode temp = null;
    String numberStr = "";
    try {
      scanNumber();
      numberStr = fNumberString;
      int numFormat = fNumberFormat;
      String exponentStr = fNumberExponent;
      if (negative) {
        numberStr = '-' + numberStr;
      }
      final boolean integerMantissa = numFormat == 10 && fCurrentChar == '`';
      if (integerMantissa) {
        // an integer mantissa carrying a precision suffix is still a float - 8`30 - and without
        // this the backtick falls through to the identifier scanner, which reports it as the start
        // of a named unicode character. ExprParser in matheclipse-core already does this.
        numFormat = -1;
      }
      if (numFormat < 0) {
        if (fCurrentChar == '`' && isValidPosition()) {
          fCurrentPosition++;
          if (isValidPosition() && fInputString[fCurrentPosition] == '*') {
            fCurrentPosition++;
            if (isValidPosition() && fInputString[fCurrentPosition] == '^') {
              fCurrentPosition += 2;
              long exponent = getJavaLong();
              // Double d = Double.valueOf(number + "E" + exponent);
              return fFactory.createDouble(numberStr + "E" + exponent);
            }
          } else if (isValidPosition() && fInputString[fCurrentPosition] == '`') {
            fCurrentPosition += 2;
            // without the token, so that a *^ exponent following the accuracy can still be seen
            String precisionStr = getJavaDoubleStringWithoutToken();
            double doublePrecision = 0;
            try {
              doublePrecision = Double.parseDouble(precisionStr);
            } catch (final NumberFormatException e) {
              throwSyntaxError("Number format error (not a double type): " + precisionStr,
                  precisionStr.length());
            }
            String mantissaStr = withExponent(numberStr);
            getNextToken();
            // x``a: the accuracy, the number of digits behind the decimal point
            return fFactory.createDouble(mantissaStr + "``" + precisionStr);
          } else {
            if (isValidPosition() && Character.isDigit(fInputString[fCurrentPosition])) {
              fCurrentPosition++;
              // Without the token, so that a *^ exponent following the precision can still be
              // seen: getJavaDoubleString() would read past the '*' and leave the '^' standing
              // alone, which is why 1.5`20*^3 answered "Operator: ^ is no prefix operator" even
              // though 1.5*^3 parses. This is the form InputForm and FullForm print.
              String precisionStr = getJavaDoubleStringWithoutToken();
              double doublePrecision = 0;
              try {
                doublePrecision = Double.parseDouble(precisionStr);
              } catch (final NumberFormatException e) {
                throwSyntaxError("Number format error (not a double type): " + precisionStr,
                    precisionStr.length());
              }
              // a precision below the machine precision is kept: 1.5`5.497 has the precision 5.497
              String mantissaStr = withExponent(numberStr);
              getNextToken();
              if (integerMantissa && isIntegerZero(numberStr)) {
                // 0`20 is the exact zero
                return fFactory.createInteger(0);
              }
              return fFactory.createDouble(mantissaStr + "`" + precisionStr);
            } else {
              getNextToken();
              return fFactory.createDouble(numberStr);
            }
          }
          throwSyntaxError("Number format error: " + numberStr, numberStr.length());
        }
        temp = fFactory.createDouble(numberStr);
      } else {
        if (numberStr.indexOf('.') >= 0) {
          // b^^ddd.ddd*^e: the real number as a decimal string of the digits' precision
          java.math.BigInteger[] digits = baseFraction(numberStr, numFormat);
          int digitCount = Math.max(17, (int) Math.ceil(baseDigitsPrecision(digits[0])));
          java.math.BigInteger[] value = timesBasePower(digits, numFormat, exponentStr);
          temp = fFactory.createDouble(new java.math.BigDecimal(value[0])
              .divide(new java.math.BigDecimal(value[1]), new java.math.MathContext(digitCount))
              .toPlainString());
        } else if (exponentStr != null && numFormat != 10) {
          // b^^ddd*^e: the exact number ddd*b^e
          java.math.BigInteger[] value = timesBasePower(
              new java.math.BigInteger[] {new java.math.BigInteger(numberStr, numFormat),
                  java.math.BigInteger.ONE},
              numFormat, exponentStr);
          java.math.BigInteger gcd = value[0].gcd(value[1]);
          java.math.BigInteger numerator = value[0].divide(gcd);
          java.math.BigInteger denominator = value[1].divide(gcd);
          temp = denominator.equals(java.math.BigInteger.ONE)
              ? fFactory.createInteger(numerator.toString(), 10)
              : fFactory.createFraction(fFactory.createInteger(numerator.toString(), 10),
                  fFactory.createInteger(denominator.toString(), 10));
        } else if (exponentStr == null) {
          temp = fFactory.createInteger(numberStr, numFormat);
        } else {
          if (numFormat == 10) {
            try {
              // n*^e is the exact number n*10^e: 2*^2 is 200 and 6*^-1 is 3/5
              int exponent = Integer.parseInt(exponentStr, 10);
              if (Math.abs(exponent) > MAX_LITERAL_EXPONENT) {
                // a large power of 10 is left to the evaluation, which checks the size limit and
                // the time limit, instead of being computed while the input is read
                FunctionNode power = fFactory.createFunction(fFactory.createSymbol("Power"),
                    fFactory.createInteger(10), fFactory.createInteger(exponent));
                temp = fFactory.createFunction(fFactory.createSymbol("Times"),
                    fFactory.createInteger(numberStr, 10), power);
                getNextToken();
                return temp;
              }
              java.math.BigInteger mantissa = new java.math.BigInteger(numberStr, 10);
              java.math.BigInteger powerOf10 =
                  new java.math.BigInteger(createPowersOf10(Math.abs(exponent)).toString(), 10);
              if (exponent < 0) {
                java.math.BigInteger gcd = mantissa.gcd(powerOf10);
                java.math.BigInteger numerator = mantissa.divide(gcd);
                java.math.BigInteger denominator = powerOf10.divide(gcd);
                if (denominator.equals(java.math.BigInteger.ONE)) {
                  temp = fFactory.createInteger(numerator.toString(), 10);
                } else {
                  temp = fFactory.createFraction(fFactory.createInteger(numerator.toString(), 10),
                      fFactory.createInteger(denominator.toString(), 10));
                }
              } else {
                temp = fFactory.createInteger(mantissa.multiply(powerOf10).toString(), 10);
              }

            } catch (final NumberFormatException e) {
              throwSyntaxError("Number format error (not an int type): " + exponentStr,
                  exponentStr.length());
            }
          } else {
            throwSyntaxError("Number format error: " + numberStr, numberStr.length());
          }
        }
      }
    } catch (final SyntaxError e) {
      throwSyntaxError("Number format error: " + numberStr, numberStr.length());
    }
    getNextToken();
    return temp;
  }

  /** Get a <i>part [[..]]</i> of an expression <code>{a,b,c}[[2]]</code> &rarr; <code>b</code> */
  private ASTNode getPart(final int min_precedence) throws SyntaxError {
    return parseParts(getFactor(min_precedence));
  }

  /** The parts <code>[[...]]</code> which follow <code>temp</code>, if there are any. */
  private ASTNode parseParts(ASTNode temp) throws SyntaxError {
    FunctionNode function = null;
    // if (fToken == TT_COLON) {
    // getNextToken();
    // function = fFactory.createFunction(fFactory.createSymbol(IConstantOperators.Optional),
    // temp);
    // function.add(parseExpression());
    // return function;
    // }
    // A part may be followed by an application and that by another part - t[[i]]["key"][[2]] -
    // so each round reads one run of [[...]] and then whatever is applied to it.
    while (fToken == TT_PARTOPEN) {
      function = null;
      do {
        if (function == null) {
          function = fFactory.createFunction(fFactory.createSymbol(IConstantOperators.Part), temp);
        } else {
          function =
              fFactory.createFunction(fFactory.createSymbol(IConstantOperators.Part), function);
        }

        fRecursionDepth++;
        try {
          partArguments: do {
            getNextToken();

            if (fToken == TT_ARGUMENTS_CLOSE) {
              skipWhitespace();
              // scanner-step begin: (instead of getNextToken() call):
              if (fInputString.length > fCurrentPosition) {
                if (fInputString[fCurrentPosition] == ']') {
                  // empty brackets x[[]]; a part or an application may still follow
                  fCurrentPosition++;
                  fToken = TT_PARTCLOSE;
                  break partArguments;
                }
              }
              // scanner-step end
              // if (fInputString.length > fCurrentPosition && fInputString[fCurrentPosition] ==
              // ']')
              // {
              // throwSyntaxError("Statement (i.e. index) expected in [[ ]].");
              // }
            }

            function.add(parseExpression());
          } while (fToken == TT_COMMA);

          if (fToken == TT_ARGUMENTS_CLOSE) {
            skipWhitespace();
            // scanner-step begin: (instead of getNextToken() call):
            if (fInputString.length > fCurrentPosition) {
              if (fInputString[fCurrentPosition] == ']') {
                fCurrentPosition++;
                fToken = TT_PARTCLOSE;
              }
            }
            // scanner-step end
          }
          if (fToken != TT_PARTCLOSE) {
            throwSyntaxError("']]' expected.");
          }
        } finally {
          fRecursionDepth--;
        }
        getNextToken();
      } while (fToken == TT_PARTOPEN);

      // whatever is applied to the part, as in t[[i]]["key"]; the loop then reads a part applied
      // to that in turn
      temp = parseArguments(function);
    }

    return temp;
  }

  private ASTNode getString() throws SyntaxError {
    final StringBuilder ident = getStringBuilder();

    getNextToken();

    return fFactory.createString(ident);
  }

  /**
   * Read the current identifier from the expression factories table
   *
   * @return
   * @see
   */
  private SymbolNode getSymbol() throws SyntaxError {
    scanIdentifier();
    if (!fFactory.isValidIdentifier(fIdentifier)) {
      throwSyntaxError("Invalid identifier: " + fIdentifier + " detected.");
    }

    final SymbolNode symbol = fFactory.createSymbol(fIdentifier, fIdentifierContext);
    getNextToken();
    return symbol;
  }

  private ASTNode getTimesImplicit(ASTNode temp) throws SyntaxError {
    do {
      temp = parseExpression(temp, Precedence.TIMES);
      // parseExpression() has already called getNextToken() here:
    } while (fToken == TT_PRECEDENCE_OPEN);
    return temp;
  }

  /**
   * Parse the given <code>expression</code> String into an ASTNode.
   *
   * @param expression a formula string which should be parsed.
   * @return the parsed ASTNode representation of the given formula string
   * @throws SyntaxError
   */
  public ASTNode parse(final String expression) throws SyntaxError {
    initialize(expression);
    if (fToken == TT_EOF) {
      // empty expression string or only a comment available in the string
      return fFactory.createSymbol(IConstantOperators.Null);
    }
    final ASTNode temp = parseExpression();
    if (fToken != TT_EOF) {
      if (fToken == TT_PRECEDENCE_CLOSE) {
        throwSyntaxError("Too many closing ')'; End-of-file not reached.");
      }
      if (fToken == TT_LIST_CLOSE) {
        throwSyntaxError("Too many closing '}'; End-of-file not reached.");
      }
      if (fToken == TT_ARGUMENTS_CLOSE) {
        throwSyntaxError("Too many closing ']'; End-of-file not reached.");
      }

      throwSyntaxError("End-of-file not reached.");
    }

    return temp;
  }

  private ASTNode parseArguments(ASTNode lhs) {
    if (fRelaxedSyntax) {
      if (fToken == TT_ARGUMENTS_OPEN) {
        if (ParserConfig.PARSER_USE_STRICT_SYNTAX) {
          if (lhs instanceof SymbolNode || lhs instanceof PatternNode) {
            throwSyntaxError("'(' expected after symbol or pattern instead of '['.");
          }
        }
        lhs = getFunctionArguments(lhs);
      } else if (fToken == TT_PRECEDENCE_OPEN) {
        lhs = getFunction(lhs);
      }
    } else {
      if (fToken == TT_ARGUMENTS_OPEN) {
        lhs = getFunctionArguments(lhs);
      }
    }
    return lhs;
  }

  /**
   * Does the expression after a <code>;</code> end before it starts, because the token there cannot
   * begin one?
   *
   * <p>
   * An operator with no prefix reading - <code>&amp;</code>, <code>/</code>, <code>//</code> - can
   * only apply to what stands to its left, so the <code>;</code> has <code>Null</code> on its right
   * and the operator then takes the whole <code>CompoundExpression</code> as its left operand. That
   * is how <code>n[#] = a[#]; &amp;</code> is a pure function whose body ends in a semicolon.
   */
  private boolean compoundExpressionEndsHere() {
    // a run of prefix operators like !! begins an expression: a; !!b is a; Not(Not(b))
    return fToken == TT_OPERATOR && determinePrefixOperator() == null
        && (fOperatorString == null || !isPrefixOperatorRun(fOperatorString));
  }

  private ASTNode parseCompoundExpressionNull(InfixOperator infixOperator, ASTNode lhs) {
    if (infixOperator.isOperator(";")) {
      if (fToken == TT_EOF || fToken == TT_ARGUMENTS_CLOSE || fToken == TT_LIST_CLOSE
          || fToken == TT_PRECEDENCE_CLOSE || fToken == TT_COMMA) {
        return infixOperator.createFunction(fFactory, lhs,
            fFactory.createSymbol(IConstantOperators.Null));
      }
      if (fScriptMode && fRecursionDepth < 1) {
        return infixOperator.createFunction(fFactory, lhs,
            fFactory.createSymbol(IConstantOperators.Null));
      }
    }
    return null;
  }

  private ASTNode parseExpression() {
    if (fToken == TT_SPAN) {
      FunctionNode span = fFactory.createFunction(fFactory.createSymbol(IConstantOperators.Span));
      span.add(fFactory.createInteger(1));
      getNextToken();
      if (fToken == TT_SPAN) {
        span.add(fFactory.createSymbol(IConstantOperators.All));
        getNextToken();
        if (fToken == TT_COMMA || fToken == TT_PARTCLOSE || fToken == TT_ARGUMENTS_CLOSE
            || fToken == TT_PRECEDENCE_CLOSE) {
          return span;
        }
      } else if (fToken == TT_COMMA || fToken == TT_PARTCLOSE || fToken == TT_ARGUMENTS_CLOSE
          || fToken == TT_PRECEDENCE_CLOSE) {
        span.add(fFactory.createSymbol(IConstantOperators.All));
        return span;
      } else if (fToken == TT_OPERATOR) {
        InfixOperator infixOperator = determineBinaryOperator();
        if (infixOperator != null //
            && infixOperator.getOperatorString().equals(";")) {
          span.add(fFactory.createSymbol(IConstantOperators.All));
          getNextToken();
          ASTNode compoundExpressionNull = parseCompoundExpressionNull(infixOperator, span);
          if (compoundExpressionNull != null) {
            return compoundExpressionNull;
          }
          while (fToken == TT_NEWLINE) {
            getNextToken();
          }
          return parseInfixOperator(span, infixOperator);
        }
      }
      span.add(parseExpression(parsePrimary(0), SPAN_PRECEDENCE + 1));
      if (fToken == TT_SPAN) {
        getNextToken();
        if (fToken == TT_COMMA || fToken == TT_PARTCLOSE || fToken == TT_ARGUMENTS_CLOSE
            || fToken == TT_PRECEDENCE_CLOSE) {
          return span;
        }
        span.add(parseExpression(parsePrimary(0), SPAN_PRECEDENCE + 1));
      }
      // a looser operator after the span takes it as its left operand: (1 ;; b); d
      return parseExpression(span, 0);
    }
    ASTNode temp = parseExpression(parsePrimary(0), 0);

    if (fToken == TT_SPAN) {
      // `;;` binds tighter than an operator such as `->`, so in `"sep" -> 2 ;;` the span is the
      // right-hand side of the rule and not the whole rule. The token turns up only once the
      // expression is complete, so the expression is walked back down its right edge to the part
      // the span really applies to.
      final FunctionNode spanOwner = spanOwner(temp);
      FunctionNode span = fFactory.createFunction(fFactory.createSymbol(IConstantOperators.Span));
      span.add(spanOwner == null ? temp : spanOwner.get(spanOwner.size() - 1));
      getNextToken();
      if (fToken == TT_SPAN) {
        span.add(fFactory.createSymbol(IConstantOperators.All));
        getNextToken();
        if (fToken == TT_COMMA || fToken == TT_PARTCLOSE || fToken == TT_ARGUMENTS_CLOSE
            || fToken == TT_PRECEDENCE_CLOSE) {
          return withSpan(spanOwner, temp, span);
        } else if (fToken == TT_OPERATOR) {
          FunctionNode times = fFactory.createAST(new SymbolNode("Times"));
          times.add(span);
          span = fFactory.createFunction(fFactory.createSymbol(IConstantOperators.Span));
          span.add(fFactory.createInteger(1));
          span.add(fFactory.createSymbol(IConstantOperators.All));
          times.add(span);
          return parseExpression(times, 0);
        }
      } else if (fToken == TT_COMMA || fToken == TT_PARTCLOSE || fToken == TT_ARGUMENTS_CLOSE
          || fToken == TT_PRECEDENCE_CLOSE) {
        span.add(fFactory.createSymbol(IConstantOperators.All));
        return withSpan(spanOwner, temp, span);
      } else if (fToken == TT_OPERATOR) {
        InfixOperator infixOperator = determineBinaryOperator();
        if (infixOperator != null && //
            infixOperator.getOperatorString().equals(";")) {
          span.add(fFactory.createSymbol(IConstantOperators.All));
          getNextToken();
          ASTNode compoundExpressionNull = parseCompoundExpressionNull(infixOperator, span);
          if (compoundExpressionNull != null) {
            return compoundExpressionNull;
          }
          while (fToken == TT_NEWLINE) {
            getNextToken();
          }
          return parseInfixOperator(span, infixOperator);
        }
      }
      if (fToken == TT_NEWLINE || fToken == TT_EOF) {
        span.add(new SymbolNode("All"));
        getNextToken();
      } else {
        span.add(parseExpression(parsePrimary(0), SPAN_PRECEDENCE + 1));
      }
      if (fToken == TT_SPAN) {
        getNextToken();
        if (fToken == TT_COMMA || fToken == TT_PARTCLOSE || fToken == TT_ARGUMENTS_CLOSE
            || fToken == TT_PRECEDENCE_CLOSE) {
          return withSpan(spanOwner, temp, span);
        }
        span.add(parseExpression(parsePrimary(0), SPAN_PRECEDENCE + 1));
      }
      // a looser operator after the span takes the whole expression as its left operand:
      // (a ;; b); d
      return parseExpression(withSpan(spanOwner, temp, span), 0);
    }
    return temp;
  }

  /**
   * The node whose last argument a trailing <code>;;</code> belongs to, or <code>null</code> when
   * it belongs to the whole expression.
   *
   * <p>
   * Only an operator that binds looser than a span can own one: <code>a -> b ;;</code> is
   * <code>a -> (b ;;)</code>, while <code>a * b ;;</code> is <code>(a b) ;;</code>.
   */
  private FunctionNode spanOwner(ASTNode expr) {
    FunctionNode owner = null;
    ASTNode current = expr;
    while (current instanceof FunctionNode) {
      FunctionNode function = (FunctionNode) current;
      if (function.size() < 3 || !(function.get(0) instanceof SymbolNode)) {
        break;
      }
      final String head = ((SymbolNode) function.get(0)).getString();
      Operator operator = fFactory.get(head);
      // a parse-only operator, like the one of VerticalSeparator, isn't registered under its head
      final int precedence = operator == null ? OperatorTable.parseOnlyInfixPrecedence(head)
          : operator instanceof InfixOperator ? operator.getPrecedence() : -1;
      if (precedence < 0 || precedence >= SPAN_PRECEDENCE) {
        break;
      }
      owner = function;
      current = function.get(function.size() - 1);
    }
    return owner;
  }

  /** Put the span back where it belongs, and answer the expression it is part of. */
  private static ASTNode withSpan(FunctionNode spanOwner, ASTNode whole, FunctionNode span) {
    if (spanOwner == null) {
      return span;
    }
    spanOwner.set(spanOwner.size() - 1, span);
    return whole;
  }

  /**
   * See <a href="http://en.wikipedia.org/wiki/Operator-precedence_parser">Operator -precedence
   * parser</a> for the idea, how to parse the operators depending on their precedence.
   *
   * @param lhs the already parsed left-hand-side of the operator
   * @param min_precedence
   * @return
   */
  /**
   * Whether the current token could begin an operand, and so stands next to the expression already
   * parsed rather than combining with it - which is what makes {@code 2 x} a product.
   *
   * <p>
   * {@code TT_ASSOCIATION_OPEN} is absent, where {@code ExprParser} includes it, so
   * <code>a &lt;|b-&gt;1|&gt;</code> is not an implicit product here. That is existing behaviour on
   * both paths of this parser and is left alone.
   */
  private boolean isOperandStart() {
    return fToken == TT_LIST_OPEN || fToken == TT_PRECEDENCE_OPEN || fToken == TT_IDENTIFIER
        || fToken == TT_STRING || fToken == TT_DIGIT || fToken == TT_SLOT
        || fToken == TT_SLOTSEQUENCE || fToken == TT_FLOOR_OPEN || fToken == TT_CEILING_OPEN
        || fToken == TT_ANGLE_OPEN || fToken == TT_BRACKETING_BAR_OPEN
        || fToken == TT_DOUBLE_BRACKETING_BAR_OPEN || fToken == TT_BOX_ESCAPE || isBlankToken()
        || isDifferentialDToken();
  }

  /** <code>f \uF74Cx</code> is the product of <code>f</code> and <code>DifferentialD(x)</code>. */
  private boolean isDifferentialDToken() {
    return fToken == TT_OPERATOR && "\uF74C".equals(fOperatorString);
  }

  /** A blank starts an operand: <code>_. _f</code> and <code>_Integer _</code> are products. */
  private boolean isBlankToken() {
    return fToken == TT_BLANK || fToken == TT_BLANK_BLANK || fToken == TT_BLANK_BLANK_BLANK
        || fToken == TT_BLANK_OPTIONAL || fToken == TT_BLANK_COLON;
  }

  private ASTNode parseExpression(ASTNode lhs, final int min_precedence) {
    return climbOperators(lhs, min_precedence, true);
  }

  /**
   * The one operator-climbing loop, shared by both halves of the parser - the same shape as
   * {@code ExprParser#climbOperators}.
   *
   * <p>
   * <code>foldEqualPrecedence</code> is what distinguished them. Continuing from a left-hand side
   * folds an operator of exactly {@code min_precedence} into what is already there; looking ahead
   * for a right-hand side must leave such an operator for the caller, or both would claim it and
   * left-associative operators would come out right-associative.
   */
  private ASTNode climbOperators(ASTNode lhs, final int min_precedence,
      final boolean foldEqualPrecedence) {
    while (true) {
      if (fToken == TT_NEWLINE) {
        return lhs;
      }
      if (isOperandStart()) {
        if (ParserConfig.EXPLICIT_TIMES_OPERATOR) {
          break;
        }
        // Juxtaposition is a product. Times is registered with grouping NONE, so the
        // right-associative branch this replaced could never fire.
        final InfixOperator timesOperator = (InfixOperator) fFactory.get("Times");
        final int timesPrecedence = timesOperator.getPrecedence();
        if (ParserConfig.DOMINANT_IMPLICIT_TIMES //
            || (foldEqualPrecedence ? timesPrecedence >= min_precedence
                : timesPrecedence > min_precedence)) {
          if (foldEqualPrecedence) {
            lhs = fFactory.createFunction(fFactory.createSymbol(timesOperator.getFunctionName()),
                lhs, parseLookaheadOperator(timesPrecedence));
          } else {
            lhs = climbOperators(lhs, timesPrecedence, true);
          }
          continue;
        }
        break;
      }
      if (fToken == TT_DERIVATIVE) {
        if (Precedence.DERIVATIVE < min_precedence) {
          // an operand of a tighter operator ends before the ': ++f', g@f' and g/@f' are the
          // derivatives of ++f, g@f and g/@f
          break;
        }
        lhs = parseDerivative(lhs);
        // f'[x] may be followed by a juxtaposed factor (f'[x] g[x]), another operator or a span,
        // so the climb starts over; falling through to the operator test made f'[x] g[x] a syntax
        // error and f'[x] == g'[x] h[x] the product (f'[x] == g'[x])*h[x]
        continue;
      }
      if (fToken != TT_OPERATOR) {
        break;
      }
      final InfixOperator infixOperator = determineBinaryOperator();
      if (infixOperator != null) {
        final int precedence = infixOperator.getPrecedence();
        final boolean accept = foldEqualPrecedence //
            ? precedence >= min_precedence
            : precedence > min_precedence //
                || (fOperatorString.equals(":") && (lhs instanceof SymbolNode)
                    && (min_precedence < PATTERN_TEST_PRECEDENCE
                        || fPatternNameLevel != fRecursionDepth))
                || (precedence == min_precedence
                    && (infixOperator.getGrouping() == InfixOperator.RIGHT_ASSOCIATIVE
                        // f[x_] := x /: g[x] := 1 is SetDelayed[f[x_], TagSetDelayed[x, g[x], 1]]:
                        // the /: of an upvalue belongs to the right-hand side of := and =
                        || "TagSet".equals(infixOperator.getFunctionName())));
        if (!accept) {
          break;
        }
        if (!foldEqualPrecedence) {
          // A ';' at the top level of a package ends the statement, with an implicit Null after it.
          if (infixOperator.isOperator(";") && fScriptMode && fRecursionDepth < 1) {
            return infixOperator.createFunction(fFactory, lhs,
                fFactory.createSymbol(IConstantOperators.Null));
          }
          lhs = climbOperators(lhs, precedence, true);
          continue;
        }
        if ("Put".equals(infixOperator.getFunctionName())
            || "PutAppend".equals(infixOperator.getFunctionName())) {
          // >> and >>> are followed by a file name, as << is
          String fileName = scanPutFileName();
          if (fileName != null) {
            getNextToken();
            lhs = infixOperator.createFunction(fFactory, lhs,
                fFactory.createString(new StringBuilder(fileName)));
            continue;
          }
        }
        getNextToken();
        if (infixOperator.isOperator(";") && compoundExpressionEndsHere()) {
          // the `;` has Null on its right; the loop goes round again so the operator standing
          // there applies to the whole CompoundExpression
          lhs = infixOperator.createFunction(fFactory, lhs,
              fFactory.createSymbol(IConstantOperators.Null));
          continue;
        }
        ASTNode compoundExpressionNull = parseCompoundExpressionNull(infixOperator, lhs);
        if (compoundExpressionNull != null) {
          return compoundExpressionNull;
        }
        while (fToken == TT_NEWLINE) {
          getNextToken();
        }
        lhs = parseInfixOperator(lhs, infixOperator);
        continue;
      }
      final PostfixOperator postfixOperator = determinePostfixOperator();
      if (postfixOperator != null && postfixOperator.getPrecedence() >= min_precedence) {
        lhs = parsePostfixOperator(lhs, postfixOperator);
        continue;
      }
      break;
    }
    return lhs;
  }

  private final ASTNode parsePostfixOperator(ASTNode lhs, PostfixOperator postfixOperator) {
    getNextToken();
    lhs = postfixOperator.createFunction(fFactory, lhs);
    // m\[Transpose][[2]] is a part of the transposed m
    lhs = parseParts(lhs);
    lhs = parseArguments(lhs);
    if (fToken == TT_ARGUMENTS_OPEN) {
      return getFunctionArguments(lhs);
    }
    return lhs;
  }

  private final ASTNode parseInfixOperator(ASTNode lhs, InfixOperator infixOperator) {
    ASTNode rhs;
    if (infixOperator.isOperator(":") && lhs instanceof SymbolNode) {
      final int patternNameLevel = fPatternNameLevel;
      fPatternNameLevel = fRecursionDepth;
      try {
        rhs = parseLookaheadOperator(infixOperator.getPrecedence());
      } finally {
        fPatternNameLevel = patternNameLevel;
      }
    } else {
      rhs = parseLookaheadOperator(infixOperator.getPrecedence());
      if ("Function".equals(infixOperator.getFunctionName()) && fToken == TT_OPERATOR) {
        // x |-> y = 1 has the assignment in its body
        final InfixOperator next = determineBinaryOperator();
        if (next != null && next.getPrecedence() == Precedence.SET) {
          rhs = climbOperators(rhs, Precedence.SET, false);
        }
      }
    }
    lhs = infixOperator.createFunction(fFactory, lhs, rhs);
    if (lhs instanceof FunctionNode) {
      FunctionNode ast = ((FunctionNode) lhs);
      String infixOperatorString = infixOperator.getOperatorString();
      if (isComparatorOperator(infixOperatorString)) {
        while (fToken == TT_OPERATOR && infixOperator.getGrouping() == InfixOperator.NONE
            && isComparatorToken()) {
          if (infixOperator != determineBinaryOperator()) {
            // rewrite to Inequality
            return parseInequality(ast, infixOperator);
          }
          getNextToken();
          while (fToken == TT_NEWLINE) {
            getNextToken();
          }
          rhs = parseLookaheadOperator(infixOperator.getPrecedence());
          ast.add(rhs);
        }
        return ast;
      }

      // Operator identity, not token text: a unicode spelling is a second token for the same
      // operator instance, so comparing the text made "a \u2227 b \u2227 c" nest where
      // "a && b && c" flattens.
      while (fToken == TT_OPERATOR && infixOperator.getGrouping() == InfixOperator.NONE
          && infixOperator == determineBinaryOperator()) {
        getNextToken();
        if (";".equals(infixOperatorString)) {
          if (fToken == TT_EOF || fToken == TT_ARGUMENTS_CLOSE || fToken == TT_LIST_CLOSE
              || fToken == TT_PRECEDENCE_CLOSE || fToken == TT_COMMA) {
            ((FunctionNode) lhs).add(fFactory.createSymbol(IConstantOperators.Null));
            break;
          }
          if (compoundExpressionEndsHere()) {
            // (a; b; -> c): the operator after the last `;` applies to the whole
            // CompoundExpression, which ends in Null
            ((FunctionNode) lhs).add(fFactory.createSymbol(IConstantOperators.Null));
            break;
          }
        }
        while (fToken == TT_NEWLINE) {
          getNextToken();
        }
        rhs = parseLookaheadOperator(infixOperator.getPrecedence());
        ast.add(rhs);
      }
      lhs = infixOperator.endFunction(fFactory, ast, this);
    } else {
      if (fToken == TT_OPERATOR && infixOperator.getGrouping() == InfixOperator.NONE
          && infixOperator == determineBinaryOperator()) {
        throwSyntaxError(
            "Operator: \'" + fOperatorString + "\' not created properly (no grouping defined)");
      }
    }
    return lhs;
  }

  /**
   * Rewrite a chain of different comparator operators to an <code>Inequality(...)</code>
   * expression.
   *
   * @param ast the ast which should be rewritten
   * @param infixOperator
   * @return
   */
  private ASTNode parseInequality(final FunctionNode ast, final InfixOperator infixOperator) {
    // rewrite to Inequality
    SymbolNode head = (SymbolNode) ast.get(0);
    final FunctionNode result =
        fFactory.createFunction(fFactory.createSymbol(IConstantOperators.Inequality));
    for (int i = 1; i < ast.size(); i++) {
      result.add(ast.get(i));
      result.add(head);
    }
    InfixOperator compareOperator = determineBinaryOperator();
    result.set(result.size() - 1, fFactory.createSymbol(compareOperator.getFunctionName()));
    getNextToken();
    while (fToken == TT_NEWLINE) {
      getNextToken();
    }
    int precedence = infixOperator.getPrecedence();
    result.add(parseLookaheadOperator(precedence));

    while (fToken == TT_OPERATOR && isComparatorToken()) {
      compareOperator = determineBinaryOperator();
      result.add(fFactory.createSymbol(compareOperator.getFunctionName()));
      getNextToken();
      while (fToken == TT_NEWLINE) {
        getNextToken();
      }
      result.add(parseLookaheadOperator(precedence));
    }
    return result;
  }

  /**
   * The precedence of the default value of an optional pattern, <code>x_:v</code>: the default
   * ends before <code>~~</code>, <code>/;</code>, <code>-&gt;</code> and <code>:&gt;</code>, so
   * <code>x_:0 :&gt; x + 1</code> is <code>RuleDelayed[Optional[x_, 0], x + 1]</code>.
   */
  private static final int OPTIONAL_PRECEDENCE = 140;

  private ASTNode parseLookaheadOperator(final int min_precedence) {
    ASTNode rhs = climbOperators(parsePrimary(min_precedence), min_precedence, false);
    if (fToken == TT_ARGUMENTS_OPEN) {
      rhs = parseArguments(rhs);
    }
    return rhs;
  }

  private ASTNode parseDerivative(ASTNode expr) {
    int derivativeCounter = 1;
    getNextToken();
    while (fToken == TT_DERIVATIVE) {
      derivativeCounter++;
      getNextToken();
    }
    FunctionNode head = fFactory.createFunction(DERIVATIVE, new IntegerNode(derivativeCounter));
    FunctionNode deriv = fFactory.unaryAST(head, expr);
    expr = parseArguments(deriv);
    // a part of the derivative: f'[[1]] and f[x]'[[1]]
    return parseParts(expr);
  }

  /**
   * Parse a package.
   *
   * @param expression
   * @return
   * @throws SyntaxError
   */
  public List<ASTNode> parseScript(final String expression) throws SyntaxError {
    String input = expression.trim();
    initialize(input);
    if (fToken == TT_EOF) {
      // empty expression string or only a comment available in the string
      return new ArrayList<ASTNode>(1);
    }

    while (fToken == TT_NEWLINE) {
      getNextToken();
    }
    ASTNode temp = parseExpression();
    fNodeList.add(temp);
    while (fToken != TT_EOF) {
      if (fToken == TT_PRECEDENCE_CLOSE) {
        throwSyntaxError("Too many closing ')'; End-of-file not reached.");
      }
      if (fToken == TT_LIST_CLOSE) {
        throwSyntaxError("Too many closing '}'; End-of-file not reached.");
      }
      if (fToken == TT_ARGUMENTS_CLOSE) {
        throwSyntaxError("Too many closing ']'; End-of-file not reached.");
      }
      while (fToken == TT_NEWLINE) {
        getNextToken();
      }
      if (fToken == TT_EOF) {
        return fNodeList;
      }
      temp = parseExpression();
      fNodeList.add(temp);
    }

    return fNodeList;
  }

  /**
   * Parse the input as a script and go on reading after a syntax error, as <code>Get</code> does:
   * the error is handed to <code>errorHandler</code> and parsing resumes at the start of the line
   * after the error, outside of any bracket.
   *
   * @param expression the script
   * @param errorHandler receives each syntax error
   * @return the statements which could be parsed, in their order
   */
  public List<ASTNode> parseScript(final String expression,
      final Consumer<SyntaxError> errorHandler) {
    final List<ASTNode> nodes = fNodeList != null ? fNodeList : new ArrayList<ASTNode>();
    int resumePosition = -1;
    boolean readToken = false;
    try {
      initialize(expression.trim());
    } catch (final SyntaxError se) {
      errorHandler.accept(se);
      if (!skipToNextLine(resumePosition)) {
        return nodes;
      }
      resumePosition = fCurrentPosition;
      readToken = true;
    }
    while (true) {
      try {
        if (readToken) {
          readToken = false;
          getNextToken();
        }
        while (fToken == TT_NEWLINE) {
          getNextToken();
        }
        if (fToken == TT_EOF) {
          return nodes;
        }
        nodes.add(parseExpression());
        if (fToken == TT_PRECEDENCE_CLOSE) {
          throwSyntaxError("Too many closing ')'; End-of-file not reached.");
        }
        if (fToken == TT_LIST_CLOSE) {
          throwSyntaxError("Too many closing '}'; End-of-file not reached.");
        }
        if (fToken == TT_ARGUMENTS_CLOSE) {
          throwSyntaxError("Too many closing ']'; End-of-file not reached.");
        }
      } catch (final SyntaxError se) {
        errorHandler.accept(se);
        if (!skipToNextLine(resumePosition)) {
          return nodes;
        }
        resumePosition = fCurrentPosition;
        readToken = true;
      }
    }
  }

  /**
   * Move the scanner to the start of the line after the current position, outside of any bracket.
   *
   * @param lastResumePosition the position parsing resumed at after the previous error
   * @return <code>false</code> if there is no further line, or if it would not get past
   *         <code>lastResumePosition</code>
   */
  private boolean skipToNextLine(int lastResumePosition) {
    if (fInputString == null) {
      return false;
    }
    int position = Math.max(fCurrentPosition - 1, 0);
    while (position < fInputString.length && fInputString[position] != '\n') {
      position++;
    }
    position++;
    if (position >= fInputString.length || position <= lastResumePosition) {
      return false;
    }
    int rows = 0;
    for (int i = 0; i < position; i++) {
      if (fInputString[i] == '\n') {
        rows++;
      }
    }
    fRowCounter = rows;
    fCurrentPosition = position;
    fCurrentColumnStartPosition = position;
    fRecursionDepth = 0;
    fToken = TT_EOF;
    return true;
  }

  private ASTNode parsePrimary(final int min_precedence) {
    if (fToken == TT_OPERATOR) {
      if (".".equals(fOperatorString)) {
        fCurrentChar = '.';
        return getNumber(false);
      }
      PrefixOperator prefixOperator = determinePrefixOperator();
      if (prefixOperator == null) {
        prefixOperator = leadingPrefixOperator();
      }
      if (prefixOperator != null) {
        return parsePrefixOperator(prefixOperator);
      }
      throwSyntaxError("Operator: " + fOperatorString + " is no prefix operator.");
    }
    return getPart(min_precedence);
  }

  /**
   * The longest leading part of the current operator token which is a prefix operator, for a token
   * which has no prefix reading of its own but is a run of prefix operators. The longest match
   * makes <code>!!</code> one token, but in front of an operand it is no <code>Factorial2</code>:
   * <code>!!a</code> is <code>Not(Not(a))</code>. The scanner continues right after the part which
   * is used. A token like <code>!=</code>, whose rest is no prefix operator, is not split.
   *
   * @return <code>null</code> if the token is no run of prefix operators
   */
  private PrefixOperator leadingPrefixOperator() {
    final String token = fOperatorString;
    if (token == null || fCurrentPosition - fOperatorStartPosition != token.length()) {
      return null;
    }
    for (int length = token.length() - 1; length > 0; length--) {
      final String part = token.substring(0, length);
      final PrefixOperator prefix = prefixOperator(fFactory.getOperatorList(part));
      if (prefix != null && isPrefixOperatorRun(token.substring(length))) {
        fCurrentPosition = fOperatorStartPosition + length;
        fOperatorString = part;
        fOperList = fFactory.getOperatorList(part);
        return prefix;
      }
    }
    return null;
  }

  /** Whether the text is one prefix operator or a run of them. */
  private boolean isPrefixOperatorRun(final String text) {
    if (prefixOperator(fFactory.getOperatorList(text)) != null) {
      return true;
    }
    for (int length = text.length() - 1; length > 0; length--) {
      if (prefixOperator(fFactory.getOperatorList(text.substring(0, length))) != null
          && isPrefixOperatorRun(text.substring(length))) {
        return true;
      }
    }
    return false;
  }

  /** The prefix reading among the operators of a token, or <code>null</code>. */
  private static PrefixOperator prefixOperator(final List<Operator> list) {
    if (list != null) {
      for (int i = 0; i < list.size(); i++) {
        if (list.get(i) instanceof PrefixOperator) {
          return (PrefixOperator) list.get(i);
        }
      }
    }
    return null;
  }

  private final ASTNode parsePrefixOperator(final PrefixOperator prefixOperator) {
    if ("Get".equals(prefixOperator.getFunctionName())) {
      // << reads a name, not an expression: <<Foo`Bar` and <<dir/file.wl are file names
      String fileName = scanFileName();
      if (fileName != null) {
        getNextToken();
        return fFactory.createFunction(fFactory.createSymbol("Get"),
            fFactory.createString(new StringBuilder(fileName)));
      }
    }
    getNextToken();
    final ASTNode temp = parseLookaheadOperator(prefixOperator.getPrecedence());
    if ("\u222B".equals(prefixOperator.getOperatorString())) {
      return integral(temp);
    }
    if ("PreMinus".equals(prefixOperator.getFunctionName()) && temp instanceof NumberNode) {
      // special cases for negative numbers
      ((NumberNode) temp).toggleSign();
      return temp;
    }
    return prefixOperator.createFunction(fFactory, temp);
  }

  /**
   * <code>\u222B f \uF74Cx</code> is read as the integral sign before the product of
   * <code>f</code> and <code>DifferentialD(x)</code>: it is <code>Integrate(f, x)</code>.
   */
  private ASTNode integral(final ASTNode body) {
    ASTNode integrand = null;
    ASTNode differential = null;
    if (isDifferential(body)) {
      integrand = fFactory.createInteger(1);
      differential = body;
    } else if (body instanceof FunctionNode && ((FunctionNode) body).size() > 2
        && "Times".equals(((FunctionNode) body).get(0).getString())) {
      FunctionNode times = (FunctionNode) body;
      differential = times.get(times.size() - 1);
      if (isDifferential(differential)) {
        if (times.size() == 3) {
          integrand = times.get(1);
        } else {
          FunctionNode rest = fFactory.createFunction((SymbolNode) times.get(0));
          for (int i = 1; i < times.size() - 1; i++) {
            rest.add(times.get(i));
          }
          integrand = rest;
        }
      }
    }
    if (integrand == null) {
      throwSyntaxError("'\uF74C' expected.");
    }
    return fFactory.createFunction(fFactory.createSymbol("Integrate"), integrand,
        ((FunctionNode) differential).get(1));
  }

  private static boolean isDifferential(final ASTNode node) {
    return node instanceof FunctionNode && ((FunctionNode) node).size() == 2
        && "DifferentialD".equals(((FunctionNode) node).get(0).getString());
  }

  public void setFactory(final INodeParserFactory factory) {
    this.fFactory = factory;
  }
}
