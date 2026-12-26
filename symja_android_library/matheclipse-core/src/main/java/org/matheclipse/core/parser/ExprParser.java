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
package org.matheclipse.core.parser;

import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Locale;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.convert.AST2Expr;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.ApfloatNum;
import org.matheclipse.core.expression.Context;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.NumStr;
import org.matheclipse.core.expression.RepeatedPattern;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.EvalFlags.Flag;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IStringX;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.parser.client.Characters;
import org.matheclipse.parser.client.ParserConfig;
import org.matheclipse.parser.client.Scanner;
import org.matheclipse.parser.client.SyntaxError;
import org.matheclipse.parser.client.ast.IParserFactory;
import org.matheclipse.parser.client.operator.InfixOperator;
import org.matheclipse.parser.client.operator.Operator;
import org.matheclipse.parser.client.operator.Precedence;

/**
 * Create an expression of the {@link IExpr} class-hierarchy from a math formula's string
 * representation.
 *
 * <p>
 * See <a href="http://en.wikipedia.org/wiki/Operator-precedence_parser">Operator -precedence
 * parser</a> for the idea, how to parse the operators depending on their precedence.
 */
public class ExprParser extends Scanner {

  /** The largest exponent of 10 in a literal <code>n*^e</code> which is multiplied out while parsing. */
  private static final int MAX_LITERAL_EXPONENT = 100000;


  static {
    F.initSymja();
  }

  public static final ISymbol DERIVATIVE = F.Derivative;

  /**
   * The number of characters from the start of the string which are correct syntax. An incomplete
   * input like <code>f[1,</code> has two more than the length of the string; an open string has
   * the length itself. An open comment ends the text after its <code>(</code>, unless there is only
   * the comment.
   */
  public static int syntaxLength(final String str, EvalEngine engine) {
    try {
      ExprParser parser = new ExprParser(engine);
      parser.parse(str);
    } catch (final SyntaxError e) {
      if (e.getError().equals(OPEN_COMMENT)) {
        final int start = e.getStartOffset();
        return str.substring(0, start).isBlank() ? str.length() : start + 1;
      }
      if (e.getError().equals(OPEN_STRING)) {
        return str.length();
      }
      return e.getStartOffset() < str.length() ? e.getStartOffset() : str.length() + 2;
    }
    return str.length();
  }

  /**
   * Check if the given string is valid Symja syntax for the given engine. This test is used for
   * {@link S#SyntaxQ}. In the case of an parser error, the method returns <code>false</code> and
   * doesn't print any syntax error message.
   * 
   * @param str
   * @param engine
   * @return <code>true</code> if the string is valid Symja syntax
   */
  public static boolean isSyntax(final String str, EvalEngine engine) {
    if (str.isEmpty()) {
      // no input at all is no expression, unlike a blank or a comment
      return false;
    }
    try {
      ExprParser fParser = new ExprParser(engine);
      final IExpr parsedExpression = fParser.parse(str);
      if (parsedExpression != null) {
        return true;
      }
    } catch (final SyntaxError e) {
      // syntax errors give false for SyntaxQ
    }
    return false;
  }

  /** Set to true if the expression shouldn't be evaluated on input */
  private boolean fHoldExpression;

  /**
   * If <code>true</code> (the default) a statement of the input which may change the context is
   * evaluated, together with the statements before it, before the statements after it are read,
   * see {@link #changesContext(IExpr)}.
   */
  private boolean fRunContextStatements = true;

  /**
   * If <code>true</code> the parser doesn't distinguish between lower- or uppercase symbols (i.e.
   * constants, function names,...), with the exception of symbols with only one character (i.e. the
   * variable &quot;i&quot; is different from the imaginary unit &quot;I&quot;)
   */
  private final boolean fRelaxedSyntax;

  /**
   * Set as soon as the expression being parsed contains something which
   * {@link IExpr#determinePrecision(boolean)} reacts to: a number which is not a plain integer, the
   * symbol <code>N</code>, a symbol with an assigned value, or a part which was not read by this
   * parser. Without one of these the walk over the result at the end of {@link #parse(String)} has
   * nothing to find.
   */
  private boolean fDeterminePrecision;

  /**
   * The bracket depth at which the pattern of a <code>name:pattern</code> is being read, or -1.
   *
   * <p>
   * A <code>:</code> standing after a symbol names a pattern, and that reading is accepted even
   * where the operator's own precedence would not reach - <code>x*y:z</code> is
   * <code>x (y:z)</code>, <code>a|b:v</code> is <code>a|(b:v)</code>, a bare
   * <code>_Symbol?test:default</code> is <code>PatternTest[_Symbol, Pattern[test, default]]</code>
   * and <code>a::b:c</code> is <code>MessageName[a, Pattern[b, c]]</code>. Only inside the pattern
   * of a named argument, at the bracket depth of its name, does a <code>:</code> neither name the
   * symbol nor give the blank before it a default: there it ends the pattern and gives the named
   * argument its default - <code>x:a|b:v</code> is <code>Optional[Pattern[x, a|b], v]</code> and
   * <code>x:a+_:c</code> is <code>Optional[Pattern[x, a+_], c]</code>.
   */
  private int fPatternNameLevel = -1;

  /** The precedence of <code>:</code> naming a pattern, <code>x:p</code>. */
  private static final int PATTERN_PRECEDENCE = 150;

  /**
   * The precedence of <code>:</code> giving a pattern a default, <code>p:v</code>. It binds less
   * tightly than the naming <code>:</code> - <code>a:b:c</code> is
   * <code>Optional[Pattern[a, b], c]</code> - and more tightly than <code>~~</code>,
   * <code>/;</code> and <code>-&gt;</code>: <code>x_:1 ~~ y</code> is
   * <code>StringExpression[Optional[x_, 1], y]</code>.
   */
  private static final int OPTIONAL_PRECEDENCE = 140;

  private final EvalEngine fEngine;

  /** The engine the parser converts pattern objects with. */
  EvalEngine getEngine() {
    return fEngine;
  }

  protected IParserFactory fFactory;

  public ExprParser(final EvalEngine engine) {
    this(engine, ExprParserFactory.MMA_STYLE_FACTORY, engine.isRelaxedSyntax(), false,
        ParserConfig.EXPLICIT_TIMES_OPERATOR);
  }

  /**
   * @param engine
   * @param relaxedSyntax if <code>true</code>, use '('...')' as brackets for arguments
   * @throws SyntaxError
   */
  public ExprParser(final EvalEngine engine, final boolean relaxedSyntax) {
    this(engine, ExprParserFactory.MMA_STYLE_FACTORY, relaxedSyntax);
  }

  /**
   * @param engine
   * @param factory
   * @param relaxedSyntax if <code>true</code>, use '('...')' as brackets for arguments
   * @throws SyntaxError
   */
  public ExprParser(final EvalEngine engine, IParserFactory factory, final boolean relaxedSyntax) {
    this(engine, factory, relaxedSyntax, false, ParserConfig.EXPLICIT_TIMES_OPERATOR);
  }

  public ExprParser(final EvalEngine engine, IParserFactory factory, final boolean relaxedSyntax,
      boolean scriptMode, boolean explicitTimes) {
    super(scriptMode, explicitTimes);
    this.fRelaxedSyntax = relaxedSyntax;
    this.fFactory = factory;
    this.fEngine = engine;
  }

  private IExpr convert(IAST ast) {
    int headID = ast.headID();
    if (headID >= ID.Blank && headID <= ID.Sqrt) {
      // ID.Blank is lowest and ID.Sqrt is highest integer ID in followinh switch statement
      IExpr expr = F.NIL;
      switch (headID) {
        // Get["file"] and Import["file"] are read as they are written. Running them here would
        // load the file while the input is read - also inside Hold, Unevaluated, a delayed
        // definition or a packet that LinkWrite sends to another kernel. A statement of the input
        // which loads a file is evaluated before the statements after it are read, see
        // changesContext()
        case ID.Exp:
          if (ast.isAST1() && !fHoldExpression) {
            // rewrite from input: Exp(x) => E^x; a held Exp(x) stays as it is written
            return F.Power(S.E, ast.getUnevaluated(1));
          }
          break;

        case ID.Hold:
        case ID.HoldComplete:
        case ID.HoldForm:
          return ast;

        // case ID.N:
        // if (ast.isAST(F.N, 3)) {
        // return convertN(ast);
        // }
        // break;

        case ID.Sqrt:
          if (!Config.USER_STEPS_PARSER) {
            if (ast.isAST1()) {
              // rewrite from input: Sqrt(x) => Power(x, 1/2)
              return F.Power(ast.getUnevaluated(1), F.C1D2);
            }
          }
          break;

        case ID.Power:
          if (!Config.USER_STEPS_PARSER) {
            if (ast.isPower() && ast.base().isPower() && ast.exponent().isMinusOne()) {
              IAST arg1Power = (IAST) ast.base();
              if (ExprParserFactory.isReciprocalRewritable(arg1Power)) {
                // Division operator
                // rewrite from input: Power(Power(x, <number>),-1) => Power(x,
                // - <number>)
                return F.Power(arg1Power.getUnevaluated(1), arg1Power.getUnevaluated(2).negate());
              }
            }
          }
          break;

        case ID.Blank:
          expr = S.Blank.getEvaluator().evaluate(ast, fEngine);
          break;
        case ID.BlankSequence:
          expr = S.BlankSequence.getEvaluator().evaluate(ast, fEngine);
          break;
        case ID.BlankNullSequence:
          expr = S.BlankNullSequence.getEvaluator().evaluate(ast, fEngine);
          break;
        case ID.Pattern:
          // Pattern[#, _] in the body of a function becomes a pattern only when the slot has been
          // filled in, see AST2Expr
          if (ast.isAST2() && ast.arg1().isSymbol() && !ast.arg2().isAST()) {
            // x:p with a compound p stays the expression Pattern[x, p] as it is written, which
            // Hold shows unchanged - p:_+1 is Pattern[p, Plus[Blank[], 1]]. It becomes a pattern
            // object when it is evaluated, which also computes x:(Alternatives @@ heads)
            expr = S.Pattern.getEvaluator().evaluate(ast, fEngine);
          }
          break;
        case ID.Optional:
          expr = S.Optional.getEvaluator().evaluate(ast, fEngine);
          break;
        case ID.OptionsPattern:
          // a pattern from the start, see AST2Expr
          expr = S.OptionsPattern.getEvaluator().evaluate(ast, fEngine);
          break;
        case ID.Repeated:
          expr = RepeatedPattern.whileParsing(ast, fEngine);
          break;
        case ID.Complex:
          // only two numbers make a complex number; HoldPattern[Complex[b__]] is a pattern
          if (!Config.USER_STEPS_PARSER && ast.isAST2() && isConstantArithmetic(ast.arg1())
              && isConstantArithmetic(ast.arg2())) {
            // Complex(3/4, -(6/7)*I): the parts are numbers once their arithmetic is done
            IExpr re = ast.arg1().isNumber() ? ast.arg1() : fEngine.evalQuiet(ast.arg1());
            IExpr im = ast.arg2().isNumber() ? ast.arg2() : fEngine.evalQuiet(ast.arg2());
            if (re.isNumber() && im.isNumber()) {
              expr = S.Complex.getEvaluator().evaluate(F.Complex(re, im), fEngine);
            }
          }
          break;

        case ID.Rational:
          if (!Config.USER_STEPS_PARSER) {
            expr = S.Rational.getEvaluator().evaluate(ast, fEngine);
          }
          break;
        default:
          break;
      }
      return expr.orElse(ast);
    }
    return ast;
  }

  /**
   * Whether <code>expr</code> is a number, or numbers combined by <code>Plus</code>,
   * <code>Times</code> and <code>Power</code> only, like <code>-(6/7)*I</code>.
   */
  private static boolean isConstantArithmetic(IExpr expr) {
    if (expr.isNumber()) {
      return true;
    }
    if (expr.isPlus() || expr.isTimes() || expr.isPower()) {
      for (IExpr arg : (IAST) expr) {
        if (!isConstantArithmetic(arg)) {
          return false;
        }
      }
      return true;
    }
    return false;
  }

  /**
   * <code>name.toLowerCase(Locale.ENGLISH)</code>, with a short path for the names which are
   * written in ASCII characters.
   */
  private static String toLowerCase(final String name) {
    final int length = name.length();
    int firstUpperCase = -1;
    for (int i = 0; i < length; i++) {
      final char ch = name.charAt(i);
      if (ch >= 128) {
        return name.toLowerCase(Locale.ENGLISH);
      }
      if (firstUpperCase < 0 && ch >= 'A' && ch <= 'Z') {
        firstUpperCase = i;
      }
    }
    if (firstUpperCase < 0) {
      return name;
    }
    final byte[] lowerCase = new byte[length];
    for (int i = 0; i < length; i++) {
      final char ch = name.charAt(i);
      lowerCase[i] = (byte) (ch >= 'A' && ch <= 'Z' ? ch + ('a' - 'A') : ch);
    }
    return new String(lowerCase, StandardCharsets.ISO_8859_1);
  }

  protected IExpr convertSymbolOnInput(final String nodeStr, final String context,
      boolean convertOnSymbol) {
    if (fRelaxedSyntax) {
      if (nodeStr.length() == 1) {
        if (convertOnSymbol && nodeStr.equals("I")) {
          // special - convert on input
          return F.CI;
        }
        return F.symbol(nodeStr, context, null, fEngine);
      }
      String lowercaseStr = toLowerCase(nodeStr);
      if (convertOnSymbol) {
        if (lowercaseStr.equals("infinity")) {
          // special - convert on input
          return F.CInfinity;
        } else if (lowercaseStr.equals("complexinfinity")) {
          // special - convert on input
          return F.CComplexInfinity;
        }
      }
      String temp = AST2Expr.PREDEFINED_ALIASES_MAP.get(lowercaseStr);
      if (temp != null) {
        return F.symbol(temp, context, null, fEngine);
      }
      if (context.length() == 0) {
        // the name is in lower case already
        return fEngine.getContextPath().symbol(lowercaseStr, fEngine.getContext(), false);
      }
      return F.symbol(lowercaseStr, context, null, fEngine);
    } else {
      String lowercaseStr = nodeStr;
      if (Config.RUBI_CONVERT_SYMBOLS) {
        Integer num = AST2Expr.RUBI_STATISTICS_MAP.get(lowercaseStr);
        if (num == null) {
          AST2Expr.RUBI_STATISTICS_MAP.put(lowercaseStr, 1);
        } else {
          AST2Expr.RUBI_STATISTICS_MAP.put(lowercaseStr, num + 1);
        }
      }

      if (convertOnSymbol) {
        if (lowercaseStr.equals("I")) {
          // special - convert on input
          return F.CI;
        } else if (lowercaseStr.equals("Infinity")) {
          // special - convert on input
          return F.CInfinity;
        } else if (lowercaseStr.equals("ComplexInfinity")) {
          // special - convert on input
          return F.CComplexInfinity;
        }
      }
      return F.symbol(lowercaseStr, context, null, fEngine);
    }
  }

  protected IExpr convertSymbolOnInput(final ISymbol symbol) {
    if (symbol == S.I) {
      return F.CI;
    } else if (symbol == S.Infinity) {
      return F.CInfinity;
    } else if (symbol == S.ComplexInfinity) {
      return F.CComplexInfinity;
    }
    return symbol;
  }

  private IExpr createInfixFunction(InfixExprOperator infixOperator, IExpr lhs, IExpr rhs) {
    IASTMutable temp = infixOperator.createFunction(fFactory, this, lhs, rhs);
    if (temp.isAST()) {
      return convert(temp);
    }
    return temp;
  }

  /**
   * The infix, prefix and postfix reading of the operator token the scanner is currently on, or
   * <code>null</code> where the token has no reading of that kind.
   *
   * <p>
   * A token can stand for more than one operator - <code>+</code> is Plus or PrePlus,
   * <code>-</code> is Subtract or PreMinus, <code>!</code> is Factorial or Not - so the parser has
   * to pick the reading that fits the position. It used to pick by walking {@link #fOperList} and
   * testing each entry with <code>instanceof</code>, once per question asked, and the questions are
   * asked up to three times for a single token. The walk now happens once, in
   * {@link #classifyOperators(List)}, when the scanner produces the token.
   */
  private InfixExprOperator fInfixOperator;

  private PrefixExprOperator fPrefixOperator;

  private PostfixExprOperator fPostfixOperator;

  /**
   * Split the operators a token can stand for into the three positions they can be read in. Called
   * once per operator token, from {@link #getOperator()}.
   */
  private void classifyOperators(final List<Operator> operators) {
    fInfixOperator = null;
    fPrefixOperator = null;
    fPostfixOperator = null;
    for (int i = 0; i < operators.size(); i++) {
      Operator oper = operators.get(i);
      if (oper instanceof InfixExprOperator) {
        if (fInfixOperator == null) {
          fInfixOperator = (InfixExprOperator) oper;
        }
      } else if (oper instanceof PrefixExprOperator) {
        if (fPrefixOperator == null) {
          fPrefixOperator = (PrefixExprOperator) oper;
        }
      } else if (oper instanceof PostfixExprOperator) {
        if (fPostfixOperator == null) {
          fPostfixOperator = (PostfixExprOperator) oper;
        }
      }
    }
  }

  /**
   * The infix reading of the current operator token.
   *
   * @return <code>null</code> if the token cannot be read as an infix operator
   */
  private InfixExprOperator determineBinaryOperator() {
    return fInfixOperator;
  }

  /**
   * The postfix reading of the current operator token.
   *
   * @return <code>null</code> if the token cannot be read as a postfix operator
   */
  private PostfixExprOperator determinePostfixOperator() {
    return fPostfixOperator;
  }

  /**
   * The prefix reading of the current operator token.
   *
   * @return <code>null</code> if the token cannot be read as a prefix operator
   */
  private PrefixExprOperator determinePrefixOperator() {
    return fPrefixOperator;
  }

  /**
   * Whether the operator token the scanner is on is a comparison operator.
   *
   * <p>
   * Asks the operator, not the token text. A unicode spelling is registered as a second token for
   * the very same operator instance, so testing the text made the chaining loops skip
   * <code>a \u2264 b \u2264 c</code> while running for <code>a &lt;= b &lt;= c</code> - the first
   * nested, the second flattened, for what is treated as one expression.
   */
  private boolean isComparatorToken() {
    return fInfixOperator != null && fInfixOperator.isComparator();
  }


  /** construct the arguments for an expression */
  private void getArguments(final IASTAppendable function) throws SyntaxError {
    do {
      if (fToken == TT_COMMA) {
        function.append(S.Null);
      } else {
        function.append(parseExpression());
      }

      if (fToken != TT_COMMA) {
        break;
      }

      getNextToken();
      if (isArgumentsEnd()) {
        function.append(S.Null);
        break;
      }
    } while (true);
  }

  /** Whether the current token closes a list of arguments, so that nothing follows a comma. */
  private boolean isArgumentsEnd() {
    return fToken == TT_PRECEDENCE_CLOSE || fToken == TT_ARGUMENTS_CLOSE
        || fToken == TT_LIST_CLOSE || fToken == TT_ASSOCIATION_CLOSE;
  }

  /**
   * Construct the function <code>head(arg1, arg2, ...)</code> from the arguments which follow. A
   * function with up to three arguments, which is nearly every one, is built directly in its final
   * form.
   */
  private IAST getArguments(final IExpr head) throws SyntaxError {
    final IExpr arg1 = fToken == TT_COMMA ? S.Null : parseExpression();
    if (fToken != TT_COMMA) {
      return F.unaryAST1(head, arg1);
    }
    getNextToken();
    final IExpr arg2 = getNextArgument();
    if (fToken != TT_COMMA) {
      return F.binaryAST2(head, arg1, arg2);
    }
    getNextToken();
    final IExpr arg3 = getNextArgument();
    if (fToken != TT_COMMA) {
      return F.ternaryAST3(head, arg1, arg2, arg3);
    }
    final IASTAppendable function = F.ast(head, 8);
    function.append(arg1);
    function.append(arg2);
    function.append(arg3);
    do {
      getNextToken();
      function.append(getNextArgument());
    } while (fToken == TT_COMMA);
    return function;
  }

  /** The argument after a comma: nothing between the comma and the next one or the end is Null. */
  private IExpr getNextArgument() throws SyntaxError {
    if (fToken == TT_COMMA || isArgumentsEnd()) {
      return S.Null;
    }
    return parseExpression();
  }

  private IExpr getFactor(final int min_precedence) throws SyntaxError {
    IExpr temp = null;
    switch (fToken) {
      case TT_IDENTIFIER:
        temp = getSymbol(false);
        if (temp.isSymbol()) {
          ISymbol symbol = (ISymbol) temp;
          if (fToken >= TT_BLANK && fToken <= TT_BLANK_COLON) {
            temp = getBlankPatterns(symbol, min_precedence);
          } else {
            temp = convertSymbolOnInput(symbol);
          }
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
          if (!fExplicitTimes) {
            // Operator oper = fFactory.get("Times");
            if (ParserConfig.DOMINANT_IMPLICIT_TIMES || Precedence.TIMES >= min_precedence) {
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
        return F.unaryAST1(floor ? S.Floor : S.Ceiling, temp);
      }

      case TT_LIST_OPEN:
        fRecursionDepth++;
        try {
          return parseArguments(getList());
        } finally {
          fRecursionDepth--;
        }

      case TT_ANGLE_OPEN:
      case TT_BRACKETING_BAR_OPEN:
      case TT_DOUBLE_BRACKETING_BAR_OPEN: {
        // \u2329a, b, ...\u232A is AngleBracket(a, b, ...), the bars BracketingBar(...) and
        // DoubleBracketingBar(...)
        final int open = fToken;
        IASTAppendable matchfix =
            F.ast(convertSymbolOnInput(matchfixHead(open), "", false), 4);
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
        final IExpr number = getNumber(false);
        if (fToken == TT_ARGUMENTS_OPEN) {
          return convert(getFunctionArguments(number));
        }
        return number;
      }

      case TT_STRING:
        IStringX str = getString();
        return parseArguments(str);
      case TT_BOX_ESCAPE:
        fDeterminePrecision = true;
        temp = getBoxEscape();
        getNextToken();
        return parseArguments(temp);
      case TT_PERCENT:
        int countPercent = 1;
        getNextToken();
        if (fToken == TT_DIGIT) {
          countPercent = getJavaInt();
          return F.Out(countPercent);
        }

        while (fToken == TT_PERCENT) {
          countPercent++;
          getNextToken();
        }
        return parseArguments(F.Out(-countPercent));
      case TT_SLOT: {
        // a slot number or name must follow the '#' directly
        final boolean adjacent = isSlotArgumentAdjacent();
        getNextToken();
        if (!adjacent) {
          return parseArguments(F.Slot1);
        }
        if (fToken == TT_DIGIT) {
          int slotNumber = getJavaInt();
          if (slotNumber == 1) {
            return parseArguments(F.Slot1);
          } else if (slotNumber == 2) {
            return parseArguments(F.Slot2);
          }
          return parseArguments(F.Slot(slotNumber));
        } else if (fToken == TT_IDENTIFIER) {
          scanIdentifier();
          final IAST slot = F.Slot(fIdentifier);
          getNextToken();
          return parseArguments(slot);
        } else if (fToken == TT_STRING) {
          return parseArguments(F.Slot(getString()));
        }
        return parseArguments(F.Slot1);
      }
      case TT_SLOTSEQUENCE: {
        final boolean adjacent = isSlotArgumentAdjacent();
        getNextToken();
        final IASTAppendable slotSequencce = F.ast(S.SlotSequence);
        if (adjacent && fToken == TT_DIGIT) {
          slotSequencce.append(getNumber(false));
        } else {
          slotSequencce.append(F.C1);
        }
        return parseArguments(slotSequencce);
      }
      case TT_ASSOCIATION_OPEN:
        final IASTAppendable function = F.ListAlloc();
        fRecursionDepth++;
        try {
          getNextToken();
          if (fToken != TT_ASSOCIATION_CLOSE) {
            getArguments(function);
            if (fToken != TT_ASSOCIATION_CLOSE) {
              throwSyntaxError("\'|>\' expected.");
            }
          }
          // try {
          // temp = F.assoc(function);
          // } catch (MathException mex) {
          // // fallback if no rules were parsed
          function.set(0, S.Association);
          temp = function;
          // }
        } finally {
          fRecursionDepth--;
        }
        // read what follows `|>` only after the depth is back: in a script a newline there ends the
        // statement, and reading it while still counted as inside the association swallowed it
        getNextToken();
        if (fToken == TT_PRECEDENCE_OPEN) {
          if (!fExplicitTimes) {
            if (ParserConfig.DOMINANT_IMPLICIT_TIMES || Precedence.TIMES >= min_precedence) {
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
        break;
    }

    throwSyntaxError("Error in factor at character: '" + fCurrentChar + "' (Token:" + fToken
        + " \\u" + Integer.toHexString(fCurrentChar | 0x10000).substring(1) + ")");
    return null;
  }

  /**
   * Parse '_' expressions.
   *
   * @param temp
   * @return
   */
  private IExpr getBlanks(IExpr temp, final int min_precedence) {
    switch (fToken) {
      case TT_BLANK:
        if (isWhitespace()) {
          getNextToken();
          temp = F.$b();
        } else {
          getNextToken();
          if (fToken == TT_IDENTIFIER) {
            final IExpr check = getSymbol(true);
            temp = F.$b(check);
          } else {
            temp = F.$b();
          }
        }
        break;
      case TT_BLANK_BLANK:
        // read '__'
        if (isWhitespace()) {
          getNextToken();
          temp = F.$ps(null, null);
        } else {
          getNextToken();
          if (fToken == TT_IDENTIFIER) {
            final IExpr check = getSymbol(true);
            temp = F.$ps(null, check);
          } else {
            temp = F.$ps(null, null);
          }
        }
        break;
      case TT_BLANK_BLANK_BLANK:
        // read '___'
        if (isWhitespace()) {
          getNextToken();
          temp = F.$ps(null, null, false, true);
        } else {
          getNextToken();
          if (fToken == TT_IDENTIFIER) {
            final IExpr check = getSymbol(true);
            temp = F.$ps(null, check, false, true);
          } else {
            temp = F.$ps(null, null, false, true);
          }
        }
        break;
      case TT_BLANK_OPTIONAL:
        // read '_.'
        if (isWhitespace()) {
          getNextToken();
          temp = F.$b(null, true);
        } else {
          getNextToken();
          if (fToken == TT_IDENTIFIER) {
            final IExpr check = getSymbol(true);
            temp = F.$b(check, true);
          } else {
            temp = F.$b(null, true);
          }
        }
        break;
      case TT_BLANK_COLON:
        // read '_:'
        if (fPatternNameLevel == fRecursionDepth) {
          rescanBlankColon();
          temp = F.$b();
          break;
        }
        getNextToken();
        IExpr defaultValue = parseLookaheadOperator(OPTIONAL_PRECEDENCE);
        temp = F.Optional(F.$b(), defaultValue);
        break;
      default:
        break;
    }

    if (fToken == TT_OPERATOR && fOperatorString.equals(":")
        && fPatternNameLevel != fRecursionDepth) {
      getNextToken();
      IExpr defaultValue = parseLookaheadOperator(OPTIONAL_PRECEDENCE);
      temp = F.Optional(temp, defaultValue);
    }
    return parseArguments(temp);
  }

  /**
   * Give the <code>:</code> of a <code>_:</code> token back to the scanner and read it again as an
   * operator of its own. Inside the pattern of <code>name:pattern</code> that <code>:</code> does
   * not give the blank a default: it ends the pattern and gives the named argument its default.
   */
  private void rescanBlankColon() {
    fCurrentPosition--;
    getNextToken();
  }

  /**
   * Parse 'symbol_' pattern expressions.
   *
   * @param head
   * @return
   */
  private IExpr getBlankPatterns(final IExpr head, final int min_precedence) {
    IExpr temp = head;
    final ISymbol symbol = (ISymbol) head;
    switch (fToken) {
      case TT_BLANK:
        // read '_'
        if (isWhitespace()) {
          temp = F.$p(symbol, null);
          getNextToken();
        } else {
          getNextToken();
          if (fToken == TT_IDENTIFIER) {
            final IExpr check = getSymbol(true);
            temp = F.$p(symbol, check);
          } else {
            temp = F.$p(symbol, null);
          }
        }
        break;
      case TT_BLANK_BLANK:
        // read '__'
        if (isWhitespace()) {
          temp = F.$ps(symbol, null);
          getNextToken();
        } else {
          getNextToken();
          if (fToken == TT_IDENTIFIER) {
            final IExpr check = getSymbol(true);
            temp = F.$ps(symbol, check);
          } else {
            temp = F.$ps(symbol, null);
          }
        }
        break;
      case TT_BLANK_BLANK_BLANK:
        // read '___'
        if (isWhitespace()) {
          temp = F.$ps(symbol, null, false, true);
          getNextToken();
        } else {
          getNextToken();
          if (fToken == TT_IDENTIFIER) {
            final IExpr check = getSymbol(true);
            temp = F.$ps(symbol, check, false, true);
          } else {
            temp = F.$ps(symbol, null, false, true);
          }
        }
        break;
      case TT_BLANK_OPTIONAL:
        // read '_.'
        if (isWhitespace()) {
          temp = F.$p(symbol, null, true);
          getNextToken();
        } else {
          getNextToken();
          if (fToken == TT_IDENTIFIER) {
            final IExpr check = getSymbol(true);
            temp = F.$p(symbol, check, true);
          } else {
            temp = F.$p(symbol, null, true);
          }
        }
        break;
      case TT_BLANK_COLON:
        // read '_:'
        if (fPatternNameLevel == fRecursionDepth) {
          rescanBlankColon();
          temp = F.$p(symbol);
          break;
        }
        getNextToken();
        IExpr defaultValue = parseLookaheadOperator(OPTIONAL_PRECEDENCE);
        temp = F.Optional(F.$p(symbol), defaultValue);
        break;
      default:
        break;
    }
    if (fToken == TT_OPERATOR && fOperatorString.equals(":")
        && fPatternNameLevel != fRecursionDepth) {
      getNextToken();
      IExpr defaultValue = parseLookaheadOperator(OPTIONAL_PRECEDENCE);
      temp = F.Optional(temp, defaultValue);
    }
    return temp;
  }

  public IParserFactory getFactory() {
    return fFactory;
  }

  /** Get a function f[...][...] */
  IAST getFunction(final IExpr head) throws SyntaxError {

    getNextToken();

    if (fRelaxedSyntax) {
      if (fToken == TT_PRECEDENCE_CLOSE) {
        getNextToken();
        if (fToken == TT_PRECEDENCE_OPEN) {
          return F.headAST0(head);
        }
        if (fToken == TT_ARGUMENTS_OPEN) {
          return getFunctionArguments(F.headAST0(head));
        }
        return F.headAST0(head);
      }
    } else {
      if (fToken == TT_ARGUMENTS_CLOSE) {
        getNextToken();
        if (fToken == TT_ARGUMENTS_OPEN) {
          return getFunctionArguments(F.headAST0(head));
        }
        return F.headAST0(head);
      }
    }

    final IAST function;
    fRecursionDepth++;
    try {
      function = getArguments(head);
    } finally {
      fRecursionDepth--;
    }
    if (fRelaxedSyntax) {
      if (fToken == TT_PRECEDENCE_CLOSE) {
        getNextToken();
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

    throwSyntaxError(fRelaxedSyntax ? "')' expected." : "']' expected.");
    return null;
  }

  /** Get a function f[...][...] */
  IAST getFunctionArguments(final IExpr head) throws SyntaxError {

    fRecursionDepth++;

    getNextToken();

    if (fToken == TT_ARGUMENTS_CLOSE) {
      fRecursionDepth--;
      getNextToken();
      if (fToken == TT_ARGUMENTS_OPEN) {
        return getFunctionArguments(F.headAST0(head));
      }
      return F.headAST0(head);
    }

    final IAST function = getArguments(head);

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

  /** Get a list {...} */
  private IExpr getList() throws SyntaxError {
    fRecursionDepth++;
    IASTAppendable function = null;
    try {
      getNextToken();
      if (fToken == TT_LIST_CLOSE) {
        getNextToken();
        return F.CEmptyList;
      }
      // most lists are short
      function = F.ListAlloc(4);
      getArguments(function);
    } finally {
      fRecursionDepth--;
    }
    if (fToken == TT_LIST_CLOSE) {
      getNextToken();

      return function;
    }

    throwSyntaxError("'}' expected.");
    return null;
  }

  /**
   * Read a decimal integer of at most 9 digits, which is what most numbers of an input are, without
   * creating a string for it. The scanner is left at the character after the last digit.
   *
   * @return <code>null</code> if the number is something else; nothing has been read then
   */
  private IExpr scanShortInteger() {
    final char[] input = fInputString;
    final int length = input.length;
    final int start = fCurrentPosition - 1;
    int end = start;
    int value = 0;
    char ch = ' ';
    while (end < length && (ch = input[end]) >= '0' && ch <= '9') {
      if (end - start == 9) {
        return null;
      }
      value = value * 10 + (ch - '0');
      end++;
    }
    if (end == start) {
      return null;
    }
    if (end < length) {
      if (ch >= 128 || ch == '.' || ch == '`' || ch == '\\') {
        // a digit of another script, a real number, a precision mark, a line continuation
        return null;
      }
      if ((ch == '^' || ch == '*') && end + 1 < length && input[end + 1] == '^') {
        // base^^digits or mantissa*^exponent
        return null;
      }
    } else {
      ch = ' ';
    }
    fCurrentPosition = end;
    fCurrentChar = ch;
    return F.ZZ(value);
  }

  /**
   * The number <code>x`</code>: a trailing backtick without a precision marks a machine number,
   * also when a long literal elsewhere in the input has put the engine into arbitrary precision
   * mode. <code>InputForm</code> writes every machine real this way, so this is what lets
   * <code>ToExpression(ToString(e, InputForm))</code> give back the machine numbers of
   * <code>e</code>.
   */
  private static IExpr machineNumber(String numberStr) {
    return F.num(Double.parseDouble(numberStr));
  }

  /**
   * Method Declaration.
   *
   * @return
   * @see
   */
  private IExpr getNumber(final boolean negative) throws SyntaxError {
    if (!negative && !fExplicitTimes) {
      final IExpr integer = scanShortInteger();
      if (integer != null) {
        getNextToken();
        return integer;
      }
    }
    fDeterminePrecision = true;
    IExpr temp = null;
    scanNumber();
    String numberStr = fNumberString;
    int numFormat = fNumberFormat;
    String exponentStr = fNumberExponent;
    try {
      if (negative) {
        numberStr = '-' + numberStr;
      }
      final boolean integerMantissa = numFormat == 10 && fCurrentChar == '`';
      if (integerMantissa) {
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
              Double d = Double.valueOf(numberStr + "E" + exponent);
              return F.num(d);
            }
            // A '*' that does not start a *^ exponent is the Times operator after a machine
            // number, as in 2.5`*x - the form InputForm prints for 2.5*x. Step back so that the
            // '*' is read as the next token, and return the machine number as the plain x`
            // branch below does.
            fCurrentPosition--;
            getNextToken();
            return machineNumber(numberStr);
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
            return F.numAccuracy(mantissaStr, doublePrecision);
            // long precision = getJavaLong();
            // if (precision < ParserConfig.MACHINE_PRECISION) {
            // precision = ParserConfig.MACHINE_PRECISION;
            // }
            // return F.num(numberStr, precision);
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
                return F.C0;
              }
              if (isIntegerZero(numberStr.replace(".", ""))) {
                // a zero has no significant digits: 0.`20 is the machine zero
                return F.CD0;
              }
              return F.num(mantissaStr, doublePrecision);
              // long precision = getJavaLong();
              // if (precision < ParserConfig.MACHINE_PRECISION) {
              // precision = ParserConfig.MACHINE_PRECISION;
              // }
              // return F.num(numberStr, precision);
            } else {
              getNextToken();
              return machineNumber(numberStr);
            }
          }
          // every branch above returns; the "Number format error" thrown here was only reached by
          // x`* without a following ^, which is now read as x` times the next factor
        }
        temp = new NumStr(numberStr);
        if (Double.isInfinite(((NumStr) temp).doubleValue())) {
          // a literal beyond the double range, like 1.*^400, is an arbitrary precision number of
          // machine precision; one below it, like 1.*^-400, underflows to the machine zero
          temp = ((NumStr) temp).promoted();
        }
      } else {
        if (numberStr.indexOf('.') >= 0) {
          // b^^ddd.ddd*^e: a real number of the digits' precision
          java.math.BigInteger[] digits = baseFraction(numberStr, numFormat);
          double precision = baseDigitsPrecision(digits[0]);
          java.math.BigInteger[] value = timesBasePower(digits, numFormat, exponentStr);
          if (precision <= ParserConfig.MACHINE_PRECISION) {
            temp = F.num(F.QQ(F.ZZ(value[0]), F.ZZ(value[1])).doubleValue());
          } else {
            // a few guard digits; the precision mark is the real number of the digits
            long digitCount = (long) Math.ceil(precision) + 5L;
            temp = ApfloatNum.valueOf(new org.apfloat.Apfloat(value[0], digitCount)
                .divide(new org.apfloat.Apfloat(value[1], digitCount)), precision);
          }
        } else if (exponentStr != null && numFormat != 10) {
          // b^^ddd*^e: the exact number ddd*b^e
          java.math.BigInteger[] value = timesBasePower(
              new java.math.BigInteger[] {new java.math.BigInteger(numberStr, numFormat),
                  java.math.BigInteger.ONE},
              numFormat, exponentStr);
          temp = F.QQ(F.ZZ(value[0]), F.ZZ(value[1])).normalize();
        } else if (exponentStr == null) {
          temp = F.ZZ(numberStr, numFormat);
        } else {
          if (numFormat == 10) {
            try {
              // n*^e is the exact number n*10^e: 2*^2 is 200 and 6*^-1 is 3/5
              int exponent = Integer.parseInt(exponentStr, numFormat);
              IInteger mantissa = F.ZZ(numberStr, numFormat);
              if (Math.abs(exponent) > MAX_LITERAL_EXPONENT
                  || Math.abs((double) exponent) * 3.3219280948873626 > Config.MAX_BIT_LENGTH) {
                // a large power of 10 is left to the evaluation, which checks the size limit and
                // the time limit, instead of being computed while the input is read
                temp = F.Times(mantissa, F.Power(F.C10, F.ZZ(exponent)));
                getNextToken();
                return temp;
              }
              IInteger powerOf10 = F.ZZ(createPowersOf10(Math.abs(exponent)).toString(), numFormat);
              if (exponent < 0) {
                temp = F.QQ(mantissa, powerOf10).normalize();
              } else {
                temp = mantissa.multiply(powerOf10);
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
    } catch (final RuntimeException rex) {
      throwSyntaxError("Number format error: " + numberStr, numberStr.length());
    }
    getNextToken();
    return temp;
  }

  @Override
  protected boolean isOperatorCharacters() {
    return fFactory.isOperatorChar(fCurrentChar);
  }

  @Override
  protected boolean isOperatorCharacters(char ch) {
    return fFactory.isOperatorChar(ch);
  }

  @Override
  protected final List<Operator> getOperator() {
    char lastChar = fCurrentChar;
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
      // Built from the prefix that actually matched. Previously fOperatorString was left holding
      // whichever prefix was probed last, which is a longer, unmatched one whenever the scan
      // overshot - so for an input like "a&&&b" the parser went on to compare "&&&" against the
      // operator it had really selected for "&&".
      fOperatorString =
          new String(fInputString, startPosition, lastOperatorPosition - startPosition);
      if (fOperatorString.equals("=")) {
        int unsetPosition = unsetDotPosition(lastOperatorPosition);
        if (unsetPosition > 0) {
          fCurrentPosition = unsetPosition;
          fOperatorString = "=.";
          List<Operator> unset = fFactory.getOperatorList("=.");
          if (unset != null) {
            classifyOperators(unset);
            return unset;
          }
        }
      }
      classifyOperators(lastList);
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
   * An operator token is one run of operator characters, so a space between the two - made the
   * <code>.</code> the start of a number instead. Only a <code>.</code> that begins nothing else
   * counts: <code>x = .5</code> is a number, and <code>x = ..</code> is not an unset.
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

  /** Get a <i>part [[..]]</i> of an expression <code>{a,b,c}[[2]]</code> &rarr; <code>b</code> */
  private IExpr getPart(final int min_precedence) throws SyntaxError {
    return parseParts(getFactor(min_precedence));
  }

  /** The parts <code>[[...]]</code> which follow <code>temp</code>, if there are any. */
  private IExpr parseParts(IExpr temp) throws SyntaxError {
    IASTAppendable function = null;
    // A part may be followed by an application and that by another part - t[[i]]["key"][[2]] -
    // so each round reads one run of [[...]] and then whatever is applied to it.
    while (fToken == TT_PARTOPEN) {
      function = null;
      do {
        if (function == null) {
          function = F.Part(2, temp);
        } else {
          function = F.Part(2, function);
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

            temp = parseExpression();
            function.append(temp);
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
          // }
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

  /**
   * Get the string as IStringX.
   *
   * @return
   * @throws SyntaxError
   */
  private IStringX getString() throws SyntaxError {
    final StringBuilder ident = getStringBuilder();

    getNextToken();

    return F.stringx(ident);
  }

  /** How deep this parser is nested in the box escapes of the parsers which created it. */
  private int fBoxEscapeDepth;

  /** Box escapes nested deeper than this are a syntax error; the text is input of a user. */
  private static final int MAX_BOX_ESCAPE_DEPTH = 64;

  /**
   * The boxes of <code>\( ... \)</code>, or the expression which <code>\!\( ... \)</code> is the
   * typeset form of - a formula or an image which was copied out of a notebook. An escape which has
   * no reading stays as its text in <code>HoldComplete</code>.
   *
   * @see BoxNotation
   */
  private IExpr getBoxEscape() throws SyntaxError {
    if (fBoxEscapeDepth >= MAX_BOX_ESCAPE_DEPTH) {
      throwSyntaxError("box escape - nested too deep.");
    }
    final String text = fBoxText;
    final boolean interpret = fBoxInterpret;
    // the text of a box is wmasyntax, also where the input around it is relaxed syntax
    final BoxNotation.SourceParser parser = source -> {
      ExprParser sourceParser = new ExprParser(fEngine, fFactory, false, false, fExplicitTimes);
      sourceParser.fBoxEscapeDepth = fBoxEscapeDepth + 1;
      return sourceParser.parse(source);
    };
    IExpr result =
        interpret ? BoxNotation.interpret(text, parser) : BoxNotation.boxes(text, parser);
    return result == null ? BoxNotation.unread(text, interpret) : result;
  }

  /**
   * Read the current identifier from the expression factories table
   * 
   * @param convertOnInput TODO
   *
   * @return
   * @see
   */
  private IExpr getSymbol(boolean convertOnInput) throws SyntaxError {
    fSystemNameSlot = -1;
    IExpr symbol = convertOnInput ? null : scanSystemName();
    if (symbol == null) {
      final int systemNameSlot = fSystemNameSlot;
      scanIdentifier();
      if (!fFactory.isValidIdentifier(fIdentifier)) {
        throwSyntaxError("Invalid identifier: " + fIdentifier + " detected.");
      }

      symbol = convertSymbolOnInput(fIdentifier, fIdentifierContext, convertOnInput);
      if (systemNameSlot >= 0 && symbol.isBuiltInSymbol()) {
        rememberSystemName(systemNameSlot, fIdentifier, (ISymbol) symbol);
      }
    }
    if (symbol == S.N || (symbol.isSymbol() && ((ISymbol) symbol).assignedValue() != null)) {
      fDeterminePrecision = true;
    }
    getNextToken();
    return symbol;
  }

  /** A name as it was written in an input, and the built-in symbol it stands for. */
  private static final class SystemName {
    final String name;
    final ISymbol symbol;
    /** {@link Context#systemChanges()} at the time the symbol was looked up */
    final int systemChanges;

    SystemName(String name, ISymbol symbol, int systemChanges) {
      this.name = name;
      this.symbol = symbol;
      this.systemChanges = systemChanges;
    }
  }

  private static final int SYSTEM_NAMES_MASK = 0x1FFF;

  /**
   * The built-in names which were read before, one table for the strict and one for the relaxed
   * syntax. A name has one possible place in its table and a new name replaces what is there, so
   * the tables need no lock: an entry is immutable, and a reader gets a whole one or none.
   *
   * <p>
   * Most identifiers of an input are the names of built-in functions. Reading one of them again is
   * a comparison with the characters of the input: no string is created, and the name is neither
   * converted to lower case nor looked up in the system context.
   */
  private static final SystemName[][] SYSTEM_NAMES = new SystemName[2][SYSTEM_NAMES_MASK + 1];

  /**
   * The place in {@link #SYSTEM_NAMES} of the name which {@link #scanSystemName()} did not find,
   * <code>-1</code> if the identifier is not a candidate.
   */
  private int fSystemNameSlot;

  /**
   * Read an identifier which is known as the name of a built-in symbol. The scanner is left at the
   * character after the name.
   *
   * @return <code>null</code> if the identifier has to be read the general way; nothing has been
   *         read then
   */
  private ISymbol scanSystemName() {
    final char[] input = fInputString;
    final int length = input.length;
    final int start = fCurrentPosition - 1;
    int end = start;
    int hash = 0;
    char ch = ' ';
    while (end < length && isAsciiLetterOrDigit(ch = input[end])) {
      hash = 31 * hash + ch;
      end++;
    }
    final int nameLength = end - start;
    if (nameLength < 2) {
      return null;
    }
    if (end < length) {
      if (ch >= 128 || ch == '\\' || Characters.isSymjaIdentifierPart(ch)) {
        // the name goes on: another script, a line continuation, a context mark, a `$`
        return null;
      }
    } else {
      ch = ' ';
    }
    final int slot = (hash ^ (hash >>> 13)) & SYSTEM_NAMES_MASK;
    final SystemName entry = SYSTEM_NAMES[fRelaxedSyntax ? 1 : 0][slot];
    if (entry != null && entry.name.length() == nameLength) {
      final String name = entry.name;
      int i = 0;
      while (i < nameLength && name.charAt(i) == input[start + i]) {
        i++;
      }
      if (i == nameLength && entry.systemChanges == Context.systemChanges()
          && isSystemNameLookup()) {
        fCurrentPosition = end;
        fCurrentChar = ch;
        return entry.symbol;
      }
    }
    fSystemNameSlot = slot;
    return null;
  }

  /**
   * Test if a name which the system context knows is answered by the system context: it is the
   * first context on the path, and the engine reads names the way this parser does.
   */
  private boolean isSystemNameLookup() {
    return fEngine.isRelaxedSyntax() == fRelaxedSyntax && !Config.RUBI_CONVERT_SYMBOLS
        && fEngine.getContextPath().isSystemFirst();
  }

  private static boolean isAsciiLetterOrDigit(final char ch) {
    return (ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z') || (ch >= '0' && ch <= '9');
  }

  /**
   * Remember <code>name</code> for {@link #scanSystemName()}, if it is the system context which
   * answered it under its own spelling. An alias is left to the general way.
   */
  private void rememberSystemName(final int slot, final String name, final ISymbol symbol) {
    if (!isSystemNameLookup()) {
      return;
    }
    final int systemChanges = Context.systemChanges();
    if (fRelaxedSyntax) {
      final String lowerCaseName = toLowerCase(name);
      if (AST2Expr.PREDEFINED_ALIASES_MAP.get(lowerCaseName) != null
          || Context.SYSTEM.get(lowerCaseName) != symbol) {
        return;
      }
    } else if (Context.SYSTEM.get(name) != symbol) {
      return;
    }
    SYSTEM_NAMES[fRelaxedSyntax ? 1 : 0][slot] = new SystemName(name, symbol, systemChanges);
  }

  /**
   * Precondition <code>fToken == TT_PRECEDENCE_OPEN</code>
   * 
   * @param temp
   * @return
   * @throws SyntaxError
   */
  private IExpr getTimesImplicit(IExpr temp) throws SyntaxError {
    do {
      temp = parseExpression(temp, Precedence.TIMES);// parseExpression();
      // parseExpression() has already called getNextToken() here:
    } while (fToken == TT_PRECEDENCE_OPEN);
    return temp;
  }

  /**
   * Test if the current expression shouldn't be evaluated on input
   *
   * @return <code>true</code> if the current expression shouldn't be evaluated on input
   */
  public boolean isHoldOrHoldFormOrDefer() {
    return fHoldExpression;
  }

  /**
   * Whether a statement of the input which may change the context is evaluated, together with the
   * statements before it, before the statements after it are read. Switch it off where the input is
   * read without being evaluated.
   *
   * @param runContextStatements <code>false</code> reads the input as it is written
   * @return this parser
   */
  public ExprParser setRunContextStatements(boolean runContextStatements) {
    fRunContextStatements = runContextStatements;
    return this;
  }

  /**
   * The symbols of a statement which may load a package or change <code>$Context</code> or
   * <code>$ContextPath</code>.
   */
  private static boolean isContextSymbol(IExpr x) {
    return x == S.Get || x == S.Needs || x == S.Import || x == S.BeginPackage
        || x == S.EndPackage || x == S.Begin || x == S.End || x == S.$Context
        || x == S.$ContextPath;
  }

  /**
   * Must the statements of the input up to <code>statement</code> be evaluated before the next one
   * is read?
   *
   * <p>
   * The symbols of a statement are found when it is read. A statement which loads a package -
   * <code>Get["pkg.m"]</code>, also as <code>Quiet[Get["pkg.m"]]</code> or inside a
   * <code>Block</code> - puts the package's context on <code>$ContextPath</code>, so the statements
   * after it are read only after it has been evaluated: <code>Get["pkg.m"]; f[1]</code> calls the
   * <code>f</code> of the package and not a new <code>Global`f</code>. The statements before it are
   * evaluated first, in the order they are written.
   *
   * <p>
   * This applies to the statements of the input's outermost <code>CompoundExpression</code> only.
   * A load inside brackets - in <code>Hold</code>, <code>Unevaluated</code>, a delayed definition,
   * the branch of an <code>If</code> or a packet for another kernel - is read as it is written. It
   * applies only where files can be read: without them no package is loaded.
   */
  private boolean changesContext(IExpr statement) {
    return fRunContextStatements && fRecursionDepth < 1 && Config.isFileSystemEnabled(fEngine)
        && statement.has(ExprParser::isContextSymbol, true);
  }

  /**
   * Evaluate a statement of the input before the statements after it are read, see
   * {@link #changesContext(IExpr)}.
   *
   * @return <code>Null</code>, which takes the statement's place in the input
   */
  private IExpr evaluateStatement(IExpr statement) {
    fDeterminePrecision = true;
    fEngine.evaluate(statement);
    return S.Null;
  }

  /**
   * Parse the given <code>expression</code> String into an IExpr.
   *
   * @param expression a formula string which should be parsed.
   * @return the parsed IExpr representation of the given formula string
   * @throws SyntaxError
   */
  public IExpr parse(final String expression) throws SyntaxError {
    fDeterminePrecision = false;
    initialize(expression);
    if (fToken == TT_EOF) {
      // empty expression string or only a comment available in the string
      return S.Null;
    }
    final IExpr temp = parseExpression();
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
    if (fDeterminePrecision) {
      fEngine.setDeterminePrecision(temp, true);
    }
    cacheHashCodes(temp);
    return temp;
  }

  /**
   * Compute the hash code of every compound subexpression of the parsed input. The evaluation sorts
   * the arguments of an <code>Orderless</code> expression in place only while its hash code isn't
   * computed, see {@link EvalEngine#evalAttributes(ISymbol, IASTMutable)}. The input is still held
   * by the caller - as the right-hand side of <code>Set</code>, a <code>Function</code> body, the
   * held argument of <code>RecurrenceTable</code> or <code>Hold</code> - so it must not be
   * reordered by its own evaluation.
   */
  private static void cacheHashCodes(final IExpr expr) {
    if (!(expr instanceof IAST)) {
      return;
    }
    final ArrayDeque<IAST> stack = new ArrayDeque<IAST>();
    stack.push((IAST) expr);
    while (!stack.isEmpty()) {
      final IAST ast = stack.pop();
      final int size = ast.size();
      for (int i = 0; i < size; i++) {
        final IExpr arg = ast.get(i);
        if (arg instanceof IAST) {
          stack.push((IAST) arg);
        }
      }
      ast.hashCode();
    }
  }

  private IExpr parseArguments(IExpr head) {
    boolean localHoldExpression = fHoldExpression;
    try {
      if (head.isHoldOrHoldFormOrDefer()) {
        fHoldExpression = true;
      }
      if (fRelaxedSyntax) {
        if (fToken == TT_ARGUMENTS_OPEN) {
          if (ParserConfig.PARSER_USE_STRICT_SYNTAX) {
            if (head.isSymbolOrPattern()) {
              throwSyntaxError("'(' expected after symbol or pattern instead of '['.");
            }
          }
          IAST ast = getFunctionArguments(head);
          return convert(ast);
        } else if (fToken == TT_PRECEDENCE_OPEN) {
          IAST ast = getFunction(head);
          return convert(ast);
        }
      } else {
        if (fToken == TT_ARGUMENTS_OPEN) {
          IAST ast = getFunctionArguments(head);
          return convert(ast);
        }
      }
      return head;
    } finally {
      fHoldExpression = localHoldExpression;
    }
  }

  /**
   * Does the expression after a <code>;</code> end before it starts, because the token there cannot
   * begin one?
   *
   * <p>
   * An operator with no prefix reading - <code>&amp;</code>, <code>/</code>, <code>//</code> - can
   * only apply to what stands to its left, so the <code>;</code> has <code>Null</code> on its right
   * and the operator then takes the whole <code>CompoundExpression</code> as its left operand. That
   * is how <code>n[#] = a[#]; &amp;</code> is a pure function whose body ends in a semicolon. A run
   * of prefix operators like <code>!!</code> begins one: <code>a; !!b</code> is
   * <code>CompoundExpression(a, Not(Not(b)))</code>.
   */
  private boolean compoundExpressionEndsHere() {
    return fToken == TT_OPERATOR && determinePrefixOperator() == null
        && (fOperatorString == null || !isPrefixOperatorRun(fOperatorString));
  }

  /** <code>Put</code> (<code>&gt;&gt;</code>) or <code>PutAppend</code> (<code>&gt;&gt;&gt;</code>). */
  private static boolean isPutOperator(String functionName) {
    return "Put".equals(functionName) || "PutAppend".equals(functionName);
  }

  private IExpr parseCompoundExpressionNull(InfixExprOperator infixOperator, IExpr lhs) {
    if (infixOperator.headSymbol() == S.CompoundExpression) {
      if (fToken == TT_EOF || fToken == TT_ARGUMENTS_CLOSE || fToken == TT_LIST_CLOSE
          || fToken == TT_PRECEDENCE_CLOSE || fToken == TT_COMMA) {
        return createInfixFunction(infixOperator, lhs, S.Null);
      }
      if (fScriptMode && fRecursionDepth < 1 && fToken == TT_NEWLINE) {
        // A line of a script which ends in `;` ends there: what comes after the newline is the
        // next expression, not the right hand side of this one. Without this the whole script
        // collapses into one CompoundExpression, and an expression which changes the context
        // cannot be evaluated before the expressions after it are parsed.
        //
        // The newline is what ends it, not the `;` on its own:
        // {@link org.matheclipse.parser.client.Parser} ends the expression at every `;` written
        // outside brackets, so it reads `a = 1; b = 2` on one line as two expressions.
        return createInfixFunction(infixOperator, lhs, S.Null);
      }
    }
    return null;
  }

  /**
   * The tokens which end a {@code Span} where a further part could have stood - a comma or a
   * closing bracket. {@code a[[2;;]]} and {@code {1,2;;3}} both reach a Span this way.
   */
  private boolean isSpanEnd() {
    return fToken == TT_COMMA || fToken == TT_PARTCLOSE || fToken == TT_ARGUMENTS_CLOSE
        || fToken == TT_PRECEDENCE_CLOSE;
  }

  /**
   * Finish a {@code Span} whose next token is the {@code ;} operator, as in {@code a[[1;;]]; rest}
   * - the Span takes {@code All} as its missing part and becomes the first argument of the
   * CompoundExpression.
   *
   * @return <code>null</code> if the current token is not {@code ;}, in which case the caller
   *         carries on parsing the Span's next part
   */
  private IExpr parseSpanCompoundExpression(IASTAppendable span) {
    InfixExprOperator infixOperator = determineBinaryOperator();
    if (infixOperator == null || !infixOperator.getOperatorString().equals(";")) {
      return null;
    }
    span.append(S.All);
    getNextToken();
    IExpr compoundExpressionNull = parseCompoundExpressionNull(infixOperator, span);
    if (compoundExpressionNull != null) {
      return compoundExpressionNull;
    }
    while (fToken == TT_NEWLINE) {
      getNextToken();
    }
    return parseInfixOperator(span, infixOperator);
  }

  /**
   * Parse a {@code Span} which begins with {@code ;;}, so that its first part is implicitly
   * {@code 1} - {@code ;;3} is {@code Span(1, 3)}.
   */
  private IExpr parseSpanWithoutFirstPart() {
    IASTAppendable span = F.ast(S.Span);
    span.append(F.C1);
    getNextToken();
    if (fToken == TT_SPAN) {
      span.append(S.All);
      getNextToken();
      if (isSpanEnd()) {
        return span;
      }
    } else if (isSpanEnd()) {
      span.append(S.All);
      return span;
    } else if (fToken == TT_OPERATOR) {
      IExpr compoundExpression = parseSpanCompoundExpression(span);
      if (compoundExpression != null) {
        return compoundExpression;
      }
    }
    // ;;x;;3 is Span(1, x, 3) and not Span(1, Span(x, 3))
    return parseSpanLastPartAndStep(span);
  }

  /**
   * Parse the rest of a {@code Span} whose first part has already been read - {@code 1;;3} arrives
   * here with {@code 1} in hand and the scanner on {@code ;;}.
   */
  private IExpr parseSpanAfterFirstPart(IExpr firstPart) {
    IASTAppendable span = F.ast(S.Span);
    span.append(firstPart);
    getNextToken();
    if (fToken == TT_SPAN) {
      span.append(S.All);
      getNextToken();
      if (isSpanEnd()) {
        return span;
      } else if (fToken == TT_OPERATOR) {
        return parseExpression(F.Times(span, F.Span(F.C1, S.All)), 0);
      }
    } else if (isSpanEnd()) {
      span.append(S.All);
      return span;
    } else if (fToken == TT_OPERATOR) {
      IExpr compoundExpression = parseSpanCompoundExpression(span);
      if (compoundExpression != null) {
        return compoundExpression;
      }
    }
    if (fToken == TT_NEWLINE || fToken == TT_EOF) {
      span.append(S.All);
      getNextToken();
    } else {
      // Precedence.SPAN + 1, not 0: `;;` is scanned as its own TT_SPAN token, so a 0 here let
      // every weaker operator bind into the Span's own operand -- `1 ;; 2 -> b` parsed as
      // Span(1, Rule(2, b)) rather than Rule(Span(1,2), b). The +1 leaves a following `;;` of
      // equal precedence to the step handling below, so `1;;-1;;2` stays a three-part Span
      // instead of nesting into Span(1, Span(-1, 2)).
      return parseSpanLastPartAndStep(span);
    }
    return parseSpanStep(span);
  }

  /** Parse the last part of a {@code Span} and an optional step. */
  private IExpr parseSpanLastPartAndStep(IASTAppendable span) {
    span.append(parseExpression(parsePrimary(0), Precedence.SPAN + 1));
    return parseSpanStep(span);
  }

  /** Parse the optional step of a {@code Span}, as in {@code a[[1;;10;;2]]}. */
  private IExpr parseSpanStep(IASTAppendable span) {
    if (fToken == TT_SPAN) {
      getNextToken();
      if (isSpanEnd()) {
        return span;
      }
      span.append(parseExpression(parsePrimary(0), Precedence.SPAN + 1));
    }
    return span;
  }

  protected IExpr parseExpression() {
    // A finished Span is handed back to the climbing loop rather than returned outright: it is a
    // normal operand of anything weaker, so `1 ;; 2 -> b` can still become Rule(Span(1, 2), b).
    if (fToken == TT_SPAN) {
      return parseExpression(parseSpanWithoutFirstPart(), 0);
    }
    IExpr temp = parseExpression(parsePrimary(0), 0);
    if (fToken == TT_SPAN) {
      return parseExpression(parseSpanAfterFirstPart(temp), 0);
    }
    return temp;
  }

  /**
   * Whether the current token could begin an operand, and so stands next to the expression already
   * parsed rather than combining with it - which is what makes {@code 2 x} a product.
   *
   * <p>
   * {@code ##} ({@code TT_SLOTSEQUENCE}) is included. The two climbing loops used to disagree about
   * it - only {@link #parseExpression(IExpr, int)} counted it - so {@code a ##} was an implicit
   * product while the {@code a + b ##} which reaches {@link #parseLookaheadOperator(int)} was not.
   */
  private boolean isOperandStart() {
    return fToken == TT_LIST_OPEN || fToken == TT_PRECEDENCE_OPEN || fToken == TT_ASSOCIATION_OPEN
        || fToken == TT_IDENTIFIER || fToken == TT_STRING || fToken == TT_DIGIT || fToken == TT_SLOT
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

  /**
   * Climb operators while they bind at least as tightly as <code>min_precedence</code>, folding
   * each into <code>lhs</code>.
   *
   * <p>
   * This and {@link #parseLookaheadOperator(int)} are the two halves of one precedence-climbing
   * parser: this one is the "loop while the operator binds at least this tightly" half, the other
   * is the "read an operand, then recurse while the operator binds more tightly" half, and they
   * call each other. Merging them into a single loop over an explicit operand/operator stack is the
   * point of the shunting-yard rewrite; what follows is where they actually differ, which is the
   * specification that merge has to satisfy.
   *
   * <table border="1">
   * <caption>differences between the two halves</caption>
   * <tr>
   * <th></th>
   * <th>parseExpression(IExpr,int)</th>
   * <th>parseLookaheadOperator(int)</th>
   * </tr>
   * <tr>
   * <td>entry</td>
   * <td>takes an already-parsed lhs</td>
   * <td>calls parsePrimary first</td>
   * </tr>
   * <tr>
   * <td>newline</td>
   * <td>returns lhs</td>
   * <td>breaks, then still checks for a trailing <code>[</code></td>
   * </tr>
   * <tr>
   * <td>operand start</td>
   * <td>counts <code>##</code></td>
   * <td>does not</td>
   * </tr>
   * <tr>
   * <td>implicit times</td>
   * <td><code>TIMES &gt;= min</code>; builds <code>Times(lhs,rhs)</code> and sets
   * TIMES_PARSED_IMPLICIT</td>
   * <td><code>TIMES &gt; min</code>; recurses and lets the other half build the Times</td>
   * </tr>
   * <tr>
   * <td>leaving the loop</td>
   * <td><code>fToken != TT_OPERATOR</code></td>
   * <td>also accepts a token which <em>was</em> an operator before a Derivative was folded in</td>
   * </tr>
   * <tr>
   * <td>infix accepted when</td>
   * <td><code>prec &gt;= min</code></td>
   * <td><code>prec &gt;
   * min</code>, or <code>:</code> after a symbol, or <code>prec == min</code> and
   * right-associative</td>
   * </tr>
   * <tr>
   * <td>infix action</td>
   * <td>checks for a trailing <code>;</code>, skips newlines, then parseInfixOperator - which is
   * where flat chains and the Inequality rewrite happen</td>
   * <td>recurses; none of that</td>
   * </tr>
   * <tr>
   * <td>postfix action</td>
   * <td>parsePostfixOperator, which also handles arguments and a following <code>[</code></td>
   * <td>inline, and does neither</td>
   * </tr>
   * </table>
   *
   * <p>
   * The last row looks like a latent bug rather than a deliberate difference, and the {@code ##}
   * row likewise; see {@link #isOperandStart()}. Neither is changed here, because changing them is
   * a language change and not a refactoring.
   *
   * @param lhs the already parsed left-hand-side of the operator
   * @param min_precedence the loosest operator this call may fold in
   */
  private IExpr parseExpression(IExpr lhs, final int min_precedence) {
    return climbOperators(lhs, min_precedence, true);
  }

  /**
   * The one operator-climbing loop, shared by both halves of the parser.
   *
   * <p>
   * <code>foldEqualPrecedence</code> is what used to distinguish them. Reading a left-hand side and
   * continuing from it folds an operator of exactly {@code min_precedence} into what is already
   * there; looking ahead for a right-hand side must leave such an operator for the caller, or the
   * two would both claim it and left-associative operators would come out right-associative. The
   * remaining difference - how an accepted operator is applied - follows from that same distinction
   * and is spelled out below.
   *
   * <p>
   * The lookahead half also used to keep a <code>lookahead</code> copy of the token from the top of
   * the iteration and carry on when <em>either</em> it or the current token was an operator. That
   * condition could never differ from testing the current token alone: the only thing which moves
   * the scanner between the two reads is a derivative, and that branch is reached only when the
   * token is {@code TT_DERIVATIVE}, which is not {@code TT_OPERATOR}. The variable is gone.
   */
  private IExpr climbOperators(IExpr lhs, final int min_precedence,
      final boolean foldEqualPrecedence) {
    // the product this loop is building: a b c and a*b c are one Times(a,b,c), a factor in
    // parentheses, (a b) c, keeps its own node
    IASTAppendable openProduct = null;
    // the sum this loop is building from + and -, in the same way
    IASTAppendable openSum = null;
    while (true) {
      if (fToken == TT_NEWLINE) {
        return lhs;
      }
      if (isOperandStart()) {
        if (fExplicitTimes) {
          break;
        }
        // Juxtaposition is a product. The lookahead half stops at an equal precedence here too.
        if (ParserConfig.DOMINANT_IMPLICIT_TIMES //
            || (foldEqualPrecedence ? Precedence.TIMES >= min_precedence
                : Precedence.TIMES > min_precedence)) {
          if (foldEqualPrecedence) {
            if (openProduct != null && lhs == openProduct) {
              openProduct.append(parseLookaheadOperator(Precedence.TIMES));
            } else {
              openProduct = F.ast(S.Times, 4);
              openProduct.append(lhs);
              openProduct.append(parseLookaheadOperator(Precedence.TIMES));
              lhs = openProduct;
            }
            ((IAST) lhs).addFlag(Flag.TIMES_PARSED_IMPLICIT);
          } else {
            lhs = climbOperators(lhs, Precedence.TIMES, true);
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
      if (fToken == TT_SPAN) {
        // `;;` is scanned as its own token, so it never reaches the operator table below and the
        // loop used to stop here - leaving the Span to be built around whatever had already been
        // parsed. That made `s = 2;;4` into Span(Set(s, 2), 4). Climbing it like any other infix
        // operator of Precedence.SPAN puts it where the table says it belongs.
        if (foldEqualPrecedence ? Precedence.SPAN >= min_precedence
            : Precedence.SPAN > min_precedence) {
          lhs = parseSpanAfterFirstPart(lhs);
          continue;
        }
        break;
      }
      if (fToken != TT_OPERATOR) {
        break;
      }
      final InfixExprOperator infixOperator = determineBinaryOperator();
      if (infixOperator != null) {
        final int precedence = infixOperator.getPrecedence();
        final boolean accept = foldEqualPrecedence //
            ? precedence >= min_precedence
            : precedence > min_precedence //
                || (fOperatorString.equals(":") && lhs.isSymbol()
                    && fPatternNameLevel != fRecursionDepth
                    // in a:b:c the second : gives a:b a default and doesn't name b
                    && min_precedence != PATTERN_PRECEDENCE)
                || (precedence == min_precedence
                    && (infixOperator.getGrouping() == InfixExprOperator.RIGHT_ASSOCIATIVE
                        // f[x_] := x /: g[x] := 1 is SetDelayed[f[x_], TagSetDelayed[x, g[x], 1]]:
                        // the /: of an upvalue belongs to the right-hand side of := and =
                        || "TagSet".equals(infixOperator.getFunctionName())));
        if (!accept) {
          break;
        }
        if (!foldEqualPrecedence) {
          // Hand the operator to a fold, which reads its right-hand side and builds the node.
          lhs = climbOperators(lhs, precedence, true);
          continue;
        }
        if (isPutOperator(infixOperator.getFunctionName())) {
          // >> and >>> are followed by a file name, as << is
          String fileName = scanPutFileName();
          if (fileName != null) {
            getNextToken();
            lhs = createInfixFunction(infixOperator, lhs, F.stringx(fileName));
            continue;
          }
        }
        getNextToken();
        if (infixOperator.getOperatorString().equals(";") && compoundExpressionEndsHere()) {
          // the `;` has Null on its right; the loop goes round again so the operator standing
          // there applies to the whole CompoundExpression
          lhs = createInfixFunction(infixOperator, lhs, S.Null);
          continue;
        }
        IExpr compoundExpressionNull = parseCompoundExpressionNull(infixOperator, lhs);
        if (compoundExpressionNull != null) {
          return compoundExpressionNull;
        }
        while (fToken == TT_NEWLINE) {
          getNextToken();
        }
        final ISymbol head = infixOperator.headSymbol();
        if (head == S.Plus || (head == S.Subtract && !Config.USER_STEPS_PARSER)) {
          // a + b - c is one sum Plus(a, b, -c) in the order written, z - a is Plus(z, -a); a sum
          // in parentheses, (a - b) + c, keeps its own node
          IExpr term = parseLookaheadOperator(infixOperator.getPrecedence());
          if (head == S.Subtract) {
            term = ExprParserFactory.SubtractExprOperator.negateTerm(term);
          }
          if (openSum != null && lhs == openSum) {
            openSum.append(term);
          } else {
            openSum = F.ast(S.Plus, 4);
            openSum.append(lhs);
            openSum.append(term);
            lhs = openSum;
          }
          openProduct = null;
          continue;
        }
        final boolean star = infixOperator.getOperatorString().equals("*");
        final IASTAppendable product = star && lhs == openProduct ? openProduct : null;
        lhs = parseInfixOperator(lhs, infixOperator);
        openProduct = null;
        if (star && lhs.isTimes() && lhs instanceof IASTAppendable) {
          if (product != null && lhs.first() == product) {
            // a b*c: the factors after the * belong to the product of the juxtaposition
            product.appendAll((IAST) lhs, 2, lhs.size());
            lhs = product;
          }
          openProduct = (IASTAppendable) lhs;
        }
        continue;
      }
      final PostfixExprOperator postfixOperator = determinePostfixOperator();
      if (postfixOperator != null && postfixOperator.getPrecedence() >= min_precedence) {
        lhs = parsePostfixOperator(lhs, postfixOperator);
        continue;
      }
      break;
    }
    return lhs;
  }

  private final IExpr parseInfixOperator(IExpr lhs, InfixExprOperator infixOperator) {
    IExpr rhs;
    // the first statement of a CompoundExpression which has not been evaluated while reading
    int unevaluated = 1;
    if (infixOperator.headSymbol() == S.Pattern && !lhs.isSymbol()) {
      // p:v after anything but a symbol is the default of p
      rhs = parseLookaheadOperator(OPTIONAL_PRECEDENCE);
    } else if (infixOperator.headSymbol() == S.Pattern) {
      final int patternNameLevel = fPatternNameLevel;
      fPatternNameLevel = fRecursionDepth;
      try {
        rhs = parseLookaheadOperator(infixOperator.getPrecedence());
      } finally {
        fPatternNameLevel = patternNameLevel;
      }
    } else if (infixOperator.headSymbol() == S.MessageName) {
      rhs = parseMessageNameTag(infixOperator.getPrecedence());
    } else {
      if (infixOperator.headSymbol() == S.CompoundExpression && changesContext(lhs)) {
        lhs = evaluateStatement(lhs);
        unevaluated = 2;
      }
      rhs = parseLookaheadOperator(infixOperator.getPrecedence());
      if (infixOperator.headSymbol() == S.Function && fToken == TT_OPERATOR) {
        // x |-> y = 1 has the assignment in its body
        final InfixExprOperator next = determineBinaryOperator();
        if (next != null && next.getPrecedence() == Precedence.SET) {
          rhs = climbOperators(rhs, Precedence.SET, false);
        }
      }
    }
    lhs = createInfixFunction(infixOperator, lhs, rhs);
    if (lhs instanceof IASTAppendable) {
      IASTAppendable ast = (IASTAppendable) lhs;
      int headID = ast.headID();
      if ((headID >= ID.Equal && headID <= ID.Unequal) && //
          (headID == ID.Equal || headID == ID.Greater || headID == ID.GreaterEqual
              || headID == ID.Less || headID == ID.LessEqual || headID == ID.Unequal)) {
        while (fToken == TT_OPERATOR && infixOperator.getGrouping() == InfixOperator.NONE
            && isComparatorToken()) {
          if (infixOperator != fInfixOperator) {
            // rewrite to Inequality
            return parseInequality(ast, infixOperator);
          }
          getNextToken();
          while (fToken == TT_NEWLINE) {
            getNextToken();
          }
          rhs = parseLookaheadOperator(infixOperator.getPrecedence());
          ast.append(rhs);
        }
        return ast;
      }
      while (fToken == TT_OPERATOR && infixOperator.getGrouping() == InfixOperator.NONE
          && infixOperator == fInfixOperator) {
        getNextToken();
        if (infixOperator.headSymbol() == S.CompoundExpression) {
          if (fToken == TT_EOF || fToken == TT_ARGUMENTS_CLOSE || fToken == TT_LIST_CLOSE
              || fToken == TT_PRECEDENCE_CLOSE || fToken == TT_COMMA) {
            ast.append(S.Null);
            break;
          }
          if (fScriptMode && fRecursionDepth < 1 && fToken == TT_NEWLINE) {
            // the `;` which ends a line ends the expression, the same way it does for the first
            // one in {@link #parseCompoundExpressionNull}. This is the second and later `;` of a
            // line such as `a = 1; b = 2;`, which this loop collects into one flat node.
            ast.append(S.Null);
            break;
          }
          if (compoundExpressionEndsHere()) {
            // (a; b; -> c): the operator after the last `;` applies to the whole
            // CompoundExpression, which ends in Null
            ast.append(S.Null);
            break;
          }
        }
        while (fToken == TT_NEWLINE) {
          getNextToken();
        }
        if (infixOperator.headSymbol() == S.CompoundExpression && changesContext(ast.last())) {
          for (int i = unevaluated; i < ast.size(); i++) {
            ast.set(i, evaluateStatement(ast.get(i)));
          }
          unevaluated = ast.size();
        }
        if (infixOperator.headSymbol() == S.MessageName) {
          rhs = parseMessageNameTag(infixOperator.getPrecedence());
        } else {
          rhs = parseLookaheadOperator(infixOperator.headSymbol() == S.Pattern
              ? OPTIONAL_PRECEDENCE
              : infixOperator.getPrecedence());
        }
        ast.append(rhs);
      }

      return infixOperator.endFunction(fFactory, ast, this);
    } else {
      if (fToken == TT_OPERATOR && infixOperator.getGrouping() == InfixOperator.NONE
          && infixOperator == fInfixOperator) {
        if (infixOperator.headSymbol() == S.Pattern) {
          // `name : pattern : default`, where `name : pattern` has already collapsed into a
          // pattern object. An object cannot be appended to, so the default is read here.
          getNextToken();
          while (fToken == TT_NEWLINE) {
            getNextToken();
          }
          return F.binaryAST2(S.Optional, lhs,
              parseLookaheadOperator(OPTIONAL_PRECEDENCE));
        }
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
  private IExpr parseInequality(final IAST ast, final InfixExprOperator infixOperator) {
    // rewrite to Inequality
    IBuiltInSymbol head = (IBuiltInSymbol) ast.head();
    IASTAppendable result = F.ast(S.Inequality, ast.size() + 8);
    ast.forEach(x -> {
      result.append(x);
      result.append(head);
    });
    InfixExprOperator compareOperator = determineBinaryOperator();
    result.set(result.argSize(), compareOperator.headSymbol());
    getNextToken();
    while (fToken == TT_NEWLINE) {
      getNextToken();
    }
    int precedence = infixOperator.getPrecedence();
    result.append(parseLookaheadOperator(precedence));

    while (fToken == TT_OPERATOR && isComparatorToken()) {
      compareOperator = determineBinaryOperator();
      result.append(compareOperator.headSymbol());
      getNextToken();
      while (fToken == TT_NEWLINE) {
        getNextToken();
      }
      result.append(parseLookaheadOperator(precedence));
    }
    return result;
  }

  private final IExpr parsePostfixOperator(IExpr lhs, PostfixExprOperator postfixOperator) {
    getNextToken();
    lhs = convert(postfixOperator.createFunction(fFactory, lhs));
    // m\[Transpose][[2]] is a part of the transposed m
    lhs = parseParts(lhs);
    lhs = parseArguments(lhs);
    if (fToken == TT_ARGUMENTS_OPEN) {
      return getFunctionArguments(lhs);
    }
    return lhs;
  }

  /**
   * Read one operand and then climb operators which bind more tightly than
   * <code>min_precedence</code>. The other half of the parser described on
   * {@link #parseExpression(IExpr, int)}, where the differences between the two are tabulated.
   */
  /**
   * Read the operand after <code>::</code>. A plain name there is the message tag or the language
   * of a <code>MessageName</code> and becomes a string, as in the script parser: reading it as a
   * symbol would create that symbol in the current context, so every <code>f::tag</code> read by
   * <code>ToExpression</code> inside a package would add a symbol <code>tag</code> to the package.
   * A name which goes on as a pattern (<code>a::b_</code>, <code>a::b:c</code>), carries a context
   * or is called, is read as a symbol, as before.
   */
  private IExpr parseMessageNameTag(final int min_precedence) {
    if (fToken != TT_IDENTIFIER) {
      return parseLookaheadOperator(min_precedence);
    }
    scanIdentifier();
    final String name = fIdentifier;
    final String context = fIdentifierContext;
    getNextToken();
    final boolean continuesAsSymbol = (fToken >= TT_BLANK && fToken <= TT_BLANK_COLON)
        || fToken == TT_ARGUMENTS_OPEN || (fToken == TT_OPERATOR && fOperatorString.equals(":"));
    if ((context == null || context.isEmpty()) && !continuesAsSymbol) {
      return F.$str(name);
    }
    IExpr temp = convertSymbolOnInput(name, context, false);
    if (temp.isSymbol()) {
      ISymbol symbol = (ISymbol) temp;
      if (fToken >= TT_BLANK && fToken <= TT_BLANK_COLON) {
        temp = getBlankPatterns(symbol, min_precedence);
      } else {
        temp = convertSymbolOnInput(symbol);
      }
    }
    temp = parseArguments(temp);
    IExpr rhs = climbOperators(temp, min_precedence, false);
    if (fToken == TT_ARGUMENTS_OPEN) {
      rhs = parseArguments(rhs);
    }
    return rhs;
  }

  private IExpr parseLookaheadOperator(final int min_precedence) {
    IExpr rhs = climbOperators(parsePrimary(min_precedence), min_precedence, false);
    if (fToken == TT_ARGUMENTS_OPEN) {
      rhs = parseArguments(rhs);
    }
    return rhs;
  }

  /**
   * Parse expressions like <code>expr''[x]</code>
   *
   * @param expr
   * @return
   */
  private IExpr parseDerivative(IExpr expr) {
    int derivativeCounter = 1;
    getNextToken();
    while (fToken == TT_DERIVATIVE) {
      derivativeCounter++;
      getNextToken();
    }
    IAST deriv = F.$(DERIVATIVE, F.ZZ(derivativeCounter));
    expr = F.$(deriv, expr);
    expr = parseArguments(expr);
    // a part of the derivative: f'[[1]] and f[x]'[[1]]
    return parseParts(expr);
  }

  /**
   * Start reading an input which holds several expressions, separated by newlines.
   *
   * <p>
   * Call {@link #nextScriptExpression()} until it returns {@link F#NIL}. The parser has to have
   * been created with <code>scriptMode</code>, or a newline is read as whitespace and the whole
   * input comes back as one expression.
   *
   * @param expression the input to read
   */
  public void beginScript(final String expression) throws SyntaxError {
    initialize(expression);
  }

  /**
   * The next expression of the input given to {@link #beginScript(String)}, or {@link F#NIL} once
   * the input is used up.
   *
   * <p>
   * One expression at a time rather than all of them at once, so that the caller can evaluate each
   * before the next is parsed. That is what lets a <code>Begin</code> take effect: this parser
   * resolves a name to a context while it parses, so an expression which changes the context has to
   * have been evaluated before the expressions after it are read.
   */
  public IExpr nextScriptExpression() throws SyntaxError {
    while (fToken == TT_NEWLINE) {
      getNextToken();
    }
    if (fToken == TT_EOF) {
      return F.NIL;
    }
    if (fToken == TT_PRECEDENCE_CLOSE) {
      throwSyntaxError("Too many closing ')'; End-of-file not reached.");
    }
    if (fToken == TT_LIST_CLOSE) {
      throwSyntaxError("Too many closing '}'; End-of-file not reached.");
    }
    if (fToken == TT_ARGUMENTS_CLOSE) {
      throwSyntaxError("Too many closing ']'; End-of-file not reached.");
    }
    return parseExpression();
  }

  /** Read and evaluate every expression of a script, in the order they are written. */
  public void parseScript(final String expression) throws SyntaxError {
    beginScript(expression);
    IExpr expr = nextScriptExpression();
    while (expr.isPresent()) {
      expr.eval(fEngine);
      expr = nextScriptExpression();
    }
  }

  private IExpr parsePrimary(final int min_precedence) {
    if (fToken == TT_OPERATOR) {
      if (fOperatorString.equals(".")) {
        fCurrentChar = '.';
        return getNumber(false);
      }
      PrefixExprOperator prefixOperator = determinePrefixOperator();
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
  private PrefixExprOperator leadingPrefixOperator() {
    final String token = fOperatorString;
    if (token == null || fCurrentPosition - fOperatorStartPosition != token.length()) {
      return null;
    }
    for (int length = token.length() - 1; length > 0; length--) {
      final String part = token.substring(0, length);
      final PrefixExprOperator prefix = prefixOperator(fFactory.getOperatorList(part));
      if (prefix != null && isPrefixOperatorRun(token.substring(length))) {
        final List<Operator> list = fFactory.getOperatorList(part);
        fCurrentPosition = fOperatorStartPosition + length;
        fOperatorString = part;
        fOperList = list;
        classifyOperators(list);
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
  private static PrefixExprOperator prefixOperator(final List<Operator> list) {
    if (list != null) {
      for (int i = 0; i < list.size(); i++) {
        if (list.get(i) instanceof PrefixExprOperator) {
          return (PrefixExprOperator) list.get(i);
        }
      }
    }
    return null;
  }

  private final IExpr parsePrefixOperator(final PrefixExprOperator prefixOperator) {
    if ("Get".equals(prefixOperator.getFunctionName())) {
      // << reads a name, not an expression: <<Foo`Bar` and <<dir/file.wl are file names
      String fileName = scanFileName();
      if (fileName != null) {
        getNextToken();
        return F.Get(F.stringx(fileName));
      }
    }
    getNextToken();
    final IExpr temp = parseLookaheadOperator(prefixOperator.getPrecedence());
    if ("\u222B".equals(prefixOperator.getOperatorString())) {
      return integral(temp);
    }
    if (prefixOperator.getFunctionName().equals("PreMinus")) {
      // special cases for negative numbers
      if (temp.isNumber()) {
        return ExprParserFactory.SubtractExprOperator.negateNumber(temp);
      }
    }
    return prefixOperator.createFunction(fFactory, temp);
  }

  /**
   * <code>\u222B f \uF74Cx</code> is read as the integral sign before the product of
   * <code>f</code> and <code>DifferentialD(x)</code>: it is <code>Integrate(f, x)</code>.
   */
  private IExpr integral(final IExpr body) {
    if (body.isAST(S.DifferentialD, 2)) {
      return F.Integrate(F.C1, body.first());
    }
    if (body.isTimes() && body.argSize() > 1 && body.last().isAST(S.DifferentialD, 2)) {
      IAST times = (IAST) body;
      return F.Integrate(times.removeAtClone(times.argSize()).oneIdentity1(),
          times.last().first());
    }
    throwSyntaxError("'\uF74C' expected.");
    return F.NIL;
  }

  public void setFactory(final IParserFactory factory) {
    this.fFactory = factory;
  }
}
