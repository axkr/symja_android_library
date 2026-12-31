package org.matheclipse.core.form.output;

import java.io.IOException;
import java.math.BigInteger;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.apache.commons.io.output.StringBuilderWriter;
import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.hipparchus.linear.RealMatrix;
import org.hipparchus.linear.RealVector;
import org.matheclipse.core.parser.BoxNotation;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.convert.AST2Expr;
import org.matheclipse.core.eval.AlgebraUtil;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TeXUtilities;
import org.matheclipse.core.eval.LinearAlgebraUtil;
import org.matheclipse.core.eval.steps.StepDescription;
import org.matheclipse.core.eval.steps.StepsTree;
import org.matheclipse.core.eval.util.PureFunctions;
import org.matheclipse.core.expression.ASTRealMatrix;
import org.matheclipse.core.expression.ASTRealVector;
import org.matheclipse.core.expression.ASTSeriesData;
import org.matheclipse.core.expression.ApcomplexNum;
import org.matheclipse.core.expression.ApfloatNum;
import org.matheclipse.core.expression.Context;
import org.matheclipse.core.expression.DataExpr;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.FormalSymbol;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.Num;
import org.matheclipse.core.expression.PatternNested;
import org.matheclipse.core.expression.RepeatedPattern;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.InterpolatingFunctionExpr;
import org.matheclipse.core.form.ApfloatToMMA;
import org.matheclipse.core.form.DoubleToMMA;
import org.matheclipse.core.form.NumberFormatter;
import org.matheclipse.core.form.OperatorFormLayout;
import org.matheclipse.core.interfaces.EvalFlags.Flag;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IComplex;
import org.matheclipse.core.interfaces.IComplexNum;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.INum;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IPatternObject;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.IStringX;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.external.fastutil.ints.IntList;
import org.matheclipse.parser.client.Characters;
import org.matheclipse.parser.client.Scanner;
import org.matheclipse.parser.client.ParserConfig;
import org.matheclipse.parser.client.operator.ASTNodeFactory;
import org.matheclipse.parser.client.operator.InfixOperator;
import org.matheclipse.parser.client.operator.Operator;
import org.matheclipse.parser.client.operator.PostfixOperator;
import org.matheclipse.parser.client.operator.Precedence;
import org.matheclipse.parser.client.operator.PrefixOperator;
import com.github.freva.asciitable.AsciiTable;

/** Converts an internal <code>IExpr</code> into a user readable string. */
public class OutputFormFactory {

  /** The conversion wasn't called with an operator preceding the <code>IExpr</code> object. */
  public static final boolean NO_PLUS_CALL = false;

  /**
   * The conversion was called with a &quot;+&quot; operator preceding the <code>IExpr</code>
   * object.
   */
  public static final boolean PLUS_CALL = true;

  /**
   * The precedence of a number as the head of a function call <code>head[args]</code>, which binds
   * tighter than every operator.
   */
  private static final int HEAD_PRECEDENCE = 1000;

  /** The precedence of <code>:</code> giving a pattern a default, <code>p:v</code>. */
  private static final int OPTIONAL_PRECEDENCE = 140;

  /**
   * If <code>true</code> use &quot;(&quot; and &quot;)&quot; as parenthesis for function arguments;
   * otherwise use &quot;[&quot; and &quot;]&quot;
   */
  private final boolean fRelaxedSyntax;

  /**
   * Write the arguments of a {@link S#Plus} expression in reversed order.
   */
  private final boolean fPlusReversed;

  /**
   * Write complex numbers as <code>re + im*I</code> instead of <code>re + I*im</code>
   */
  private final boolean fComplexReImI;

  private boolean fIgnoreNewLine = Config.DEFAULT_OUTPUT_FORM_IGNORE_NEW_LINE;

  /** If <code>true</code> print leading and trailing quotes in Symja strings */
  protected boolean fInputForm = false;

  /** The number of enclosing held expressions, whose nested sums and products keep parentheses. */
  private int fHeldDepth = 0;

  /**
   * In input form, print a {@link FormalSymbol} as its plain letter <code>k</code> instead of
   * <code>\[FormalK]</code>. Set by the definition listings, where a formal symbol is only the
   * local name of a pattern or of a bound variable of a built-in rule.
   */
  protected boolean fFormalSymbolsAsPlainLetters = false;

  private boolean fEmpty = true;

  private boolean fUseSignificantFiguresInApfloat = false;

  private int fColumnCounter = 0;

  /**
   * Use scientific notation for all numbers with exponents outside the range
   * <code>-exponentFigures</code> to <code>exponentFigures</code>
   */
  private int fExponentFigures;

  /**
   * The number of significant figures which should be printed for <code>double</code> floating
   * point numbers
   */
  private int fSignificantFigures;

  /**
   * Installed while converting the argument of a <code>ScientificForm, EngineeringForm,
   * NumberForm, AccountingForm, PaddedForm, DecimalForm</code> wrapper; <code>null</code>
   * otherwise.
   */
  private NumberFormatter fNumberFormatter = null;

  /**
   * Show <code>Graphics</code> and <code>Graphics3D</code> as the placeholder
   * <code>-Graphics-</code>. Off by default, because
   * {@link org.matheclipse.core.interfaces.IExpr#toString()} is a developer's view of an expression
   * and has to keep the contents of a picture; the printers which show a result to a user - a
   * console, <code>ToString</code> - turn it on.
   */
  private boolean fGraphicsPlaceholder = false;

  /** Display quantities with unit names; keep the default developer representation reparsable. */
  private boolean fQuantityUnitNames = false;

  public void setQuantityUnitNames(boolean quantityUnitNames) {
    this.fQuantityUnitNames = quantityUnitNames;
  }


  /**
   *
   * @param relaxedSyntax if <code>true</code> use &quot;(&quot; and &quot;)&quot; as parenthesis
   *        for function arguments; otherwise use &quot;[&quot; and &quot;]&quot;
   * @param plusReversed write the arguments of a {@link S#Plus} expression in reversed order
   * @param exponentFigures use scientific notation for all numbers with exponents outside the range
   *        <code>-exponentFigures</code> to <code>exponentFigures</code>
   * @param significantFigures the number of significant figures which should be printed for
   *        <code>double</code> floating point numbers
   */
  protected OutputFormFactory(final boolean relaxedSyntax, final boolean plusReversed,
      int exponentFigures, int significantFigures) {
    this(relaxedSyntax, plusReversed, false, exponentFigures, significantFigures);
  }

  /**
   * 
   * @param relaxedSyntax if <code>true</code> use &quot;(&quot; and &quot;)&quot; as parenthesis
   *        for function arguments; otherwise use &quot;[&quot; and &quot;]&quot;
   * @param plusReversed write the arguments of a {@link S#Plus} expression in reversed order.
   * @param complexReImI write complex numbers as <code>re + im*I</code> instead of
   *        <code>re + I*im</code>
   * @param exponentFigures use scientific notation for all numbers with exponents outside the range
   *        <code>-exponentFigures</code> to <code>exponentFigures</code>.
   * @param significantFigures the number of significant figures which should be printed for
   *        <code>double</code> floating point numbers
   */
  protected OutputFormFactory(final boolean relaxedSyntax, final boolean plusReversed,
      final boolean complexReImI, int exponentFigures, int significantFigures) {
    this.fRelaxedSyntax = relaxedSyntax;
    this.fPlusReversed = plusReversed;
    this.fExponentFigures = exponentFigures;
    this.fSignificantFigures = significantFigures;
    this.fComplexReImI = complexReImI;
  }

  /**
   * Show <code>Graphics</code> and <code>Graphics3D</code> as <code>-Graphics-</code> rather than
   * writing the whole picture out. See {@link #fGraphicsPlaceholder}.
   */
  public void setGraphicsPlaceholder(boolean graphicsPlaceholder) {
    this.fGraphicsPlaceholder = graphicsPlaceholder;
  }

  /**
   * Reset the column counter.
   *
   * @param useSignificantFiguresInApfloat shorten an Apfloat to the number of significantFigures if
   *        possible
   */
  public void reset(boolean useSignificantFiguresInApfloat) {
    fColumnCounter = 0;
    fUseSignificantFiguresInApfloat = useSignificantFiguresInApfloat;
  }

  /**
   * Get an <code>OutputFormFactory</code> for converting an internal expression to a user readable
   * string.
   *
   * @param relaxedSyntax If <code>true</code> use paranthesis instead of square brackets and ignore
   *        case for functions, i.e. sin() instead of Sin[]. If <code>true</code> use single square
   *        brackets instead of double square brackets for extracting parts of an expression, i.e.
   *        {a,b,c,d}[1] instead of {a,b,c,d}[[1]].
   * @return
   */
  public static OutputFormFactory get(final boolean relaxedSyntax) {
    return get(relaxedSyntax, false, false, -1, -1);
  }

  /**
   * Get an <code>OutputFormFactory</code> for converting an internal expression to a user readable
   * string.
   *
   * @param relaxedSyntax if <code>true</code> use paranthesis instead of square brackets and ignore
   *        case for functions, i.e. sin() instead of Sin[]. If <code>true</code> use single square
   *        brackets instead of double square brackets for extracting parts of an expression, i.e.
   *        {a,b,c,d}[1] instead of {a,b,c,d}[[1]].
   * @param plusReversed if <code>true</code> the arguments of the <code>Plus()</code> function will
   *        be printed in reversed order
   * @return
   */
  public static OutputFormFactory get(final boolean relaxedSyntax, final boolean plusReversed) {
    return get(relaxedSyntax, plusReversed, false, -1, -1);
  }

  /**
   * Get an <code>OutputFormFactory</code> for converting an internal expression to a user readable
   * string.
   *
   * @param relaxedSyntax if <code>true</code> use parenthesis instead of square brackets and ignore
   *        case for functions, i.e. sin() instead of Sin[]. If <code>true</code> use single square
   *        brackets instead of double square brackets for extracting parts of an expression, i.e.
   *        {a,b,c,d}[1] instead of {a,b,c,d}[[1]].
   * @param plusReversed if <code>true</code> the arguments of the <code>Plus()</code> function will
   *        be printed in reversed order
   * @param exponentFigures
   * @param significantFigures
   * @return
   */
  public static OutputFormFactory get(final boolean relaxedSyntax, final boolean plusReversed,
      int exponentFigures, int significantFigures) {
    return new OutputFormFactory(relaxedSyntax, plusReversed, false, exponentFigures,
        significantFigures);
  }

  /**
   * Get an <code>OutputFormFactory</code> for converting an internal expression to a user readable
   * string.
   *
   * @param relaxedSyntax if <code>true</code> use parenthesis instead of square brackets and ignore
   *        case for functions, i.e. sin() instead of Sin[]. If <code>true</code> use single square
   *        brackets instead of double square brackets for extracting parts of an expression, i.e.
   *        {a,b,c,d}[1] instead of {a,b,c,d}[[1]].
   * @param plusReversed if <code>true</code> the arguments of the <code>Plus()</code> function will
   *        be printed in reversed order
   * @param complexReImI write complex numbers as <code>re + im*I</code> instead of
   *        <code>re + I*im</code>
   * @param exponentFigures use scientific notation for all numbers with exponents outside the range
   *        <code>-exponentFigures</code> to <code>exponentFigures</code>.
   * @param significantFigures the number of significant figures which should be printed for
   *        <code>double</code> floating point numbers
   * @return
   */
  public static OutputFormFactory get(final boolean relaxedSyntax, final boolean plusReversed,
      final boolean complexReImI, int exponentFigures, int significantFigures) {
    return new OutputFormFactory(relaxedSyntax, plusReversed, complexReImI, exponentFigures,
        significantFigures);
  }

  /**
   * Get an <code>OutputFormFactory</code> for converting an internal expression to a user readable
   * string, with <code>relaxedSyntax</code> set to false.
   *
   * @return
   * @see #get(boolean)
   */
  public static OutputFormFactory get() {
    return get(false);
  }

  public void convertDouble(final Appendable buf, final INum d, final int precedence,
      boolean caller) throws IOException {
    final double doubleValue = d.doubleValue();
    convertDouble(buf, doubleValue, d, precedence, caller);
  }

  private void convertDouble(final Appendable buf, final double doubleValue, final INum d,
      final int precedence, boolean caller) throws IOException {
    final boolean isNegative = d.isNegative();
    if (d instanceof ApfloatNum) {
      Apfloat apfloat = ((ApfloatNum) d).apfloatValue();
      if (!isNegative && caller == PLUS_CALL) {
        append(buf, fInputForm ? " + " : "+");
      }
      final String zero = fInputForm ? null : ((ApfloatNum) d).zeroAccuracyOutputString();
      String str = fInputForm ? ((ApfloatNum) d).fullFormString()
          : zero != null ? zero
              : convertApfloatToFormattedString(apfloat,
                  ((ApfloatNum) d).isSignificanceTracked() ? apfloat.precision()
                      : Long.MAX_VALUE);
      convertDoubleString(buf, str, precedence, isNegative);
      return;
    }
    if (F.isZero(doubleValue, Config.ZERO_IN_OUTPUT_FORMAT)) {
      final String zero = fInputForm ? d.fullFormString() : convertDoubleToFormattedString(0.0);
      // A summand needs the "+" that the code below writes for a non-negative number. The output
      // form prints a zero as 0.0 whatever its sign, so the sign of the printed string decides,
      // not d.isNegative(): -0.0*y prints as +0.0*y. The input form keeps the sign in
      // fullFormString(), and a leading "-" separates the summand by itself.
      if (caller == PLUS_CALL && !zero.startsWith("-")) {
        append(buf, fInputForm ? " + " : "+");
      }
      convertDoubleString(buf, zero, precedence, false);
      return;
    }

    if (!isNegative && caller == PLUS_CALL) {
      append(buf, fInputForm ? " + " : "+");
    }
    if (d instanceof Num) {
      if (fInputForm) {
        convertDoubleString(buf, d.fullFormString(), precedence, isNegative);
      } else {
        convertDoubleString(buf, convertDoubleToFormattedString(doubleValue), precedence,
            isNegative);
      }
    }
  }

  private void convertDouble(final Appendable buf, final double doubleValue) throws IOException {
    if (fInputForm) {
      convertDouble(buf, F.num(doubleValue), Precedence.NO_PRECEDENCE, NO_PLUS_CALL);
      return;
    }
    if (F.isZero(doubleValue, Config.ZERO_IN_OUTPUT_FORMAT)) {
      convertDoubleString(buf, convertDoubleToFormattedString(0.0), Precedence.NO_PRECEDENCE,
          false);
      return;
    }
    convertDoubleString(buf, convertDoubleToFormattedString(doubleValue), Precedence.NO_PRECEDENCE,
        false);
  }

  /**
   * Write the display wrapper <code>Infix</code>, <code>Prefix</code> or <code>Postfix</code> as
   * the row of operands and operators {@link OperatorFormLayout} lays out. A string operator is
   * written as its characters, the sign of the default operator with a space on its outer side:
   * <code>a ~f~ b</code>, <code>f @ x</code>, <code>x // f</code>.
   *
   * @return <code>false</code> if the wrapper has arguments it can't be shown with; it is then
   *         written as it stands
   */
  private boolean convertOperatorForm(final Appendable buf, final IAST wrapper,
      final int precedence) throws IOException {
    OperatorFormLayout layout = OperatorFormLayout.of(wrapper);
    if (layout == null) {
      return false;
    }
    final boolean parenthesized = layout.isParenthesized(precedence);
    if (parenthesized) {
      append(buf, "(");
    }
    // the operator a ~f~ b has a space only on the outside of its two signs
    boolean opening = true;
    for (OperatorFormLayout.Piece piece : layout.pieces) {
      switch (piece.kind) {
        case SIGN:
          if (layout.defaultSign.equals("~")) {
            append(buf, opening ? " ~" : "~ ");
            opening = !opening;
          } else {
            append(buf, " " + layout.defaultSign + " ");
          }
          break;
        case OPERATOR:
          if (piece.isText()) {
            append(buf, piece.expr.toString());
          } else {
            convert(buf, piece.expr, Integer.MIN_VALUE, false);
          }
          break;
        default:
          convert(buf, piece.expr, piece.precedence, false);
          break;
      }
    }
    if (parenthesized) {
      append(buf, ")");
    }
    return true;
  }

  /**
   * Write <code>Short[expr]</code> or <code>Short[expr, n]</code>.
   *
   * <p>
   * <code>Short</code> only changes how an expression is shown. Where this output has no page width
   * - {@link #setIgnoreNewLine(boolean) ignoreNewLine}, which is how <code>ToString</code> prints -
   * the expression is written whole, as <code>ToString[Short[expr], OutputForm]</code>. Where it
   * has one, the elements that do not fit into <code>n</code> lines of
   * {@link Config#MAX_OUTPUT_LINE} characters are replaced by <code>Skeleton[k]</code>.
   *
   * @return <code>false</code> if <code>n</code> is not a positive number; the wrapper is then
   *         written as it stands
   */
  private boolean convertShort(final Appendable buf, final IAST shortAST, final int precedence)
      throws IOException {
    IExpr shown;
    if (fIgnoreNewLine) {
      shown = shortLines(shortAST) > 0.0 ? shortAST.arg1() : F.NIL;
    } else {
      shown = shortened(shortAST);
    }
    if (shown.isNIL()) {
      return false;
    }
    convert(buf, shown, precedence, false);
    return true;
  }

  /**
   * What <code>Short[expr]</code> or <code>Short[expr, n]</code> shows where the output has a page
   * width - a console, a notebook cell: <code>expr</code> with the elements that do not fit into
   * <code>n</code> lines replaced by <code>Skeleton[k]</code>.
   *
   * @param shortAST the <code>Short</code> expression
   * @param relaxedSyntax how the elements are written while they are measured
   * @return {@link F#NIL} if <code>n</code> is not a positive number
   */
  public static IExpr shortForm(IAST shortAST, boolean relaxedSyntax) {
    return get(relaxedSyntax).shortened(shortAST);
  }

  private IExpr shortened(IAST shortAST) {
    double lines = shortLines(shortAST);
    if (!(lines > 0.0)) {
      return F.NIL;
    }
    int width = (int) Math.max(1L,
        Math.min(Integer.MAX_VALUE / 2, Math.round(lines * Config.MAX_OUTPUT_LINE)));
    return elide(shortAST.arg1(), width);
  }

  /** The <code>n</code> of <code>Short[expr, n]</code>, 1 for <code>Short[expr]</code>, else -1. */
  private static double shortLines(IAST shortAST) {
    if (shortAST.isAST1()) {
      return 1.0;
    }
    if (shortAST.isAST2()) {
      double lines = shortAST.arg2().evalfNaN();
      return lines > 0.0 ? lines : -1.0;
    }
    return -1.0;
  }

  /**
   * <code>expr</code> as <code>Short</code> shows it in <code>width</code> characters: whole if it
   * fits, otherwise in about four fifths of the width, with about twice as much kept from the front
   * as from the back. That is the shape it gives here: <code>Short[Range[100]]</code> is
   * <code>{1, ..., 10, &lt;&lt;85&gt;&gt;, 96, ..., 100}</code>, <code>Short[Range[100], 2]</code>
   * keeps 21 and 10, and a 300 character string keeps its first 36 and last 18 characters.
   *
   * <p>
   * The elements left out of an expression become <code>Skeleton[k]</code>; an atom that is too
   * long - a number, a string - is cut into characters, with <code>&lt;&lt;k&gt;&gt;</code> for the
   * <code>k</code> characters left out.
   */
  private IExpr elide(IExpr expr, int width) {
    boolean mayFit = !expr.isAST() || ((IAST) expr).argSize() <= width;
    if (mayFit && writtenLength(expr) <= width) {
      return expr;
    }
    int budget = Math.max(1, (int) Math.round(width * 0.8));
    if (!expr.isAST() || ((IAST) expr).argSize() == 0) {
      String text = writtenText(expr);
      if (text == null) {
        return expr;
      }
      // the marker takes about seven characters of the budget
      int keep = Math.max(3, budget - 7);
      int front = Math.min(text.length(), keep * 2 / 3);
      int back = Math.min(text.length() - front, keep - front);
      int left = text.length() - front - back;
      if (left <= 0) {
        return expr;
      }
      return F.stringx(
          text.substring(0, front) + "<<" + left + ">>" + text.substring(text.length() - back));
    }
    IAST ast = (IAST) expr;
    int n = ast.argSize();
    int front = 0;
    int back = 0;
    IExpr best = withSkeleton(ast, 0, 0);
    // two from the front for every one from the back
    int step = 0;
    while (front + back < n - 1) {
      boolean toFront = step % 3 != 2;
      int f = toFront ? front + 1 : front;
      int b = toFront ? back : back + 1;
      IExpr candidate = withSkeleton(ast, f, b);
      if (writtenLength(candidate) > budget) {
        break;
      }
      front = f;
      back = b;
      best = candidate;
      step++;
    }
    return best;
  }

  /** <code>head[e1, ..., e_front, Skeleton[k], ..., e_n]</code> with <code>k</code> left out. */
  private static IExpr withSkeleton(IAST ast, int front, int back) {
    int n = ast.argSize();
    IASTAppendable result = F.ast(ast.head(), front + back + 1);
    for (int i = 1; i <= front; i++) {
      result.append(ast.get(i));
    }
    result.append(F.unaryAST1(S.Skeleton, F.ZZ(n - front - back)));
    for (int i = n - back + 1; i <= n; i++) {
      result.append(ast.get(i));
    }
    return result;
  }

  /** The number of characters <code>expr</code> is written in on one line by this printer. */
  private int writtenLength(IExpr expr) {
    String text = writtenText(expr);
    return text == null ? Integer.MAX_VALUE : text.length();
  }

  /**
   * <code>expr</code> written on one line by this printer, or <code>null</code> if it cannot be.
   */
  private String writtenText(IExpr expr) {
    OutputFormFactory measure = new OutputFormFactory(fRelaxedSyntax, fPlusReversed, fComplexReImI,
        fExponentFigures, fSignificantFigures);
    measure.setIgnoreNewLine(true);
    measure.setGraphicsPlaceholder(fGraphicsPlaceholder);
    measure.setQuantityUnitNames(fQuantityUnitNames);
    StringBuilder text = new StringBuilder();
    try {
      return measure.convert(text, expr) ? text.toString() : null;
    } catch (RuntimeException rex) {
      return null;
    }
  }

  /**
   * Lay out a <code>TableForm</code> wrapper as the plain text table it displays as.
   *
   * <p>
   * <code>TableForm</code> is a display wrapper - it stays in the expression tree, so that
   * <code>Head(TableForm({{a,b}}))</code> is <code>TableForm</code> and the TeX and MathML
   * factories can render it as an array. This is where the text representation is built.
   */
  /**
   * The evaluation steps which <code>TraceForm(expr)</code> collected: the result, then one block
   * per step - the sentence which explains it, and the rewrite it performed - indented by how deep
   * the step is nested.
   *
   * @see org.matheclipse.core.eval.steps.StepsTree
   */
  private void convertTraceForm(final Appendable buf, final IAST traceForm) throws IOException {
    convert(buf, StepsTree.traceResult(traceForm), Integer.MIN_VALUE, false);
    convertTraceSteps(buf, StepsTree.steps(traceForm), 0);
  }

  private void convertTraceSteps(final Appendable buf, final IAST steps, final int indent)
      throws IOException {
    for (IAST stepAST : StepsTree.stepEntries(steps)) {
      String description = StepDescription.plainText(stepAST);
      if (!description.isEmpty()) {
        newLine(buf);
        appendIndent(buf, indent);
        append(buf, description);
      }
      if (!StepsTree.isTruncated(stepAST) && !StepsTree.isInfoStep(stepAST)) {
        newLine(buf);
        appendIndent(buf, indent);
        convert(buf, StepsTree.input(stepAST), Integer.MIN_VALUE, false);
        append(buf, " -> ");
        convert(buf, StepsTree.result(stepAST), Integer.MIN_VALUE, false);
      }
      convertTraceSteps(buf, StepsTree.subSteps(stepAST), indent + 1);
    }
  }

  private void appendIndent(final Appendable buf, final int indent) throws IOException {
    for (int i = 0; i < indent; i++) {
      append(buf, "  ");
    }
  }

  /** The OutputForm text of an expression. */
  private String text(IExpr expr) throws IOException {
    StringBuilder text = new StringBuilder();
    convert(text, expr, Integer.MIN_VALUE, false);
    return text.toString();
  }

  /**
   * The OutputForm of <code>AngleBracket</code>, <code>ColumnForm</code>, <code>PercentForm</code>
   * and <code>Shallow</code>.
   *
   * @return <code>false</code> if the wrapper isn't in a form which is shown specially
   */
  private boolean convertDisplayWrapper(final Appendable buf, final IAST list, final int precedence)
      throws IOException {
    switch (((IBuiltInSymbol) list.head()).ordinal()) {
      case ID.AngleBracket: {
        // the arguments between angle brackets
        StringBuilder text = new StringBuilder();
        text.append("\u2329");
        for (int i = 1; i < list.size(); i++) {
          if (i > 1) {
            text.append(',');
          }
          text.append(text(list.get(i)));
        }
        text.append("\u232A");
        append(buf, text.toString());
        return true;
      }
      case ID.ColumnForm:
        if (list.argSize() >= 1 && list.arg1().isList()) {
          IAST items = (IAST) list.arg1();
          String[] lines = new String[items.argSize()];
          int width = 0;
          for (int i = 0; i < lines.length; i++) {
            lines[i] = text(items.get(i + 1));
            width = Math.max(width, lines[i].length());
          }
          IExpr alignment = list.argSize() >= 2 ? list.arg2() : S.Left;
          for (int i = 0; i < lines.length; i++) {
            if (i > 0) {
              append(buf, "\n");
            }
            int gap = width - lines[i].length();
            int before = alignment == S.Right ? gap : alignment == S.Center ? gap / 2 : 0;
            append(buf, " ".repeat(before) + lines[i]);
          }
          return true;
        }
        return false;
      case ID.PercentForm:
        if ((list.argSize() == 1 || list.argSize() == 2)
            && (list.arg1().isInteger() || list.arg1().isReal() && !list.arg1().isRational())) {
          // integers and real numbers times 100; other expressions are shown as they are
          EvalEngine engine = EvalEngine.get();
          IExpr percent = engine.evaluate(F.Times(F.C100, list.arg1()));
          if (percent.isInteger()) {
            convert(buf, percent, Integer.MIN_VALUE, false);
          } else {
            IExpr digits = list.argSize() == 2 ? list.arg2() : F.C6;
            StringBuilder number = new StringBuilder();
            convertNumberForm(number, F.binaryAST2(S.NumberForm, percent, digits),
                Integer.MIN_VALUE);
            int last = number.length() - 1;
            if (last > 0 && number.charAt(last) == '.') {
              // 12. is shown as 12
              number.setLength(last);
            }
            append(buf, number.toString());
          }
          append(buf, "%");
          return true;
        }
        if (list.argSize() == 1 || list.argSize() == 2) {
          convert(buf, list.arg1(), precedence, false);
          return true;
        }
        return false;
      case ID.Shallow:
        if (list.argSize() == 1 || list.argSize() == 2) {
          int depth = 4;
          int length = 10;
          if (list.argSize() == 2) {
            IExpr spec = list.arg2();
            IExpr depthSpec = spec.isList2() ? spec.first() : spec;
            depth = depthSpec.isInfinity() ? Integer.MAX_VALUE : depthSpec.toIntDefault();
            if (spec.isList2()) {
              length = spec.second().isInfinity() ? Integer.MAX_VALUE
                  : spec.second().toIntDefault();
            }
            if (depth < 0 || length < 0) {
              return false;
            }
          }
          convert(buf, shallow(list.arg1(), depth, length), precedence, false);
          return true;
        }
        return false;
      default:
        return false;
    }
  }

  /**
   * The expression with <code>depth - 1</code> levels of heads, with at most <code>length</code>
   * arguments in each; a part which is left out is a <code>Skeleton(n)</code>.
   */
  private static IExpr shallow(IExpr expr, int depth, int length) {
    if (!expr.isAST()) {
      return expr;
    }
    if (depth <= 1) {
      return F.unaryAST1(S.Skeleton, F.C1);
    }
    IAST ast = (IAST) expr;
    final int argSize = ast.argSize();
    final int shown = Math.min(argSize, length);
    IASTAppendable result = F.ast(ast.head(), shown + 1);
    for (int i = 1; i <= shown; i++) {
      result.append(shallow(ast.get(i), depth - 1, length));
    }
    if (argSize > shown) {
      result.append(F.unaryAST1(S.Skeleton, F.ZZ(argSize - shown)));
    }
    return result;
  }

  private void convertTableForm(final Appendable buf, final IAST list) throws IOException {
    IExpr arg1 = list.arg1().normal(false);
    final String[][] tableData;
    if (arg1.isList()) {
      IAST rows = (IAST) arg1;
      tableData = new String[rows.argSize()][];
      for (int i = 1; i < rows.size(); i++) {
        IExpr row = rows.get(i);
        if (row.isList()) {
          IAST cells = (IAST) row;
          tableData[i - 1] = new String[cells.argSize()];
          for (int j = 1; j < cells.size(); j++) {
            tableData[i - 1][j - 1] = cells.get(j).toString();
          }
        } else {
          tableData[i - 1] = new String[] {row.toString()};
        }
      }
    } else {
      tableData = new String[][] {{arg1.toString()}};
    }
    buf.append(AsciiTable.builder() //
        .lineSeparator("\n") //
        .border(AsciiTable.NO_BORDERS) //
        .header(new String[] {}) //
        .footer(new String[] {}) //
        .data(tableData) //
        .asString());
  }

  /**
   * Convert the argument of a number form wrapper with the wrapper's {@link NumberFormatter}
   * installed, so that every real number in the subtree is reformatted.
   */
  private void convertNumberForm(final Appendable buf, final IAST list, final int precedence)
      throws IOException {
    NumberFormatter formatter = NumberFormatter.of(list, EvalEngine.get());
    NumberFormatter previous = fNumberFormatter;
    // a formatter of null simply leaves the default formatting in place
    String baseDigits = formatter == null ? null : NumberFormatter.baseFormDigits(list.arg1());
    if (baseDigits != null) {
      // BaseForm(n, b): the options format the digits; the base stays as it is, and a
      // NumberFormat function gives the whole output
      NumberFormatter.FormattedNumber formatted = formatter.formatDigits(baseDigits);
      fNumberFormatter = null;
      try {
        convert(buf, formatted.custom.isPresent() ? formatted.custom
            : F.Subscript(F.stringx(formatted.mantissa), list.arg1().second()), precedence, false);
      } finally {
        fNumberFormatter = previous;
      }
      return;
    }
    fNumberFormatter = formatter;
    try {
      convert(buf, list.arg1(), precedence, false);
    } finally {
      fNumberFormatter = previous;
    }
  }

  /**
   * Assemble a {@link NumberFormatter.FormattedNumber} in <code>OutputForm</code> notation.
   *
   * @return <code>null</code> if the value could not be formatted and the caller should fall back
   *         to the default formatting
   */
  private String assembleFormattedNumber(NumberFormatter.FormattedNumber formatted) {
    if (formatted == null) {
      return null;
    }
    if (formatted.custom.isPresent()) {
      StringBuilder sb = new StringBuilder();
      NumberFormatter previous = fNumberFormatter;
      fNumberFormatter = null;
      try {
        convert(sb, formatted.custom, Integer.MIN_VALUE, false);
        return sb.toString();
      } catch (IOException ioex) {
        return null;
      } finally {
        fNumberFormatter = previous;
      }
    }
    if (!formatted.scientific) {
      return formatted.mantissa;
    }
    return formatted.mantissa + fNumberFormatter.getMultiplier() + "10^" + formatted.exponent;
  }

  private String convertApfloatToFormattedString(Apfloat value) {
    return convertApfloatToFormattedString(value, Long.MAX_VALUE);
  }

  /**
   * @param maxDigits the most digits shown: the precision of a number which has one of its own,
   *        which the precision of the engine doesn't fill up with zeros
   */
  private String convertApfloatToFormattedString(Apfloat value, long maxDigits) {
    if (fNumberFormatter != null) {
      String formatted =
          assembleFormattedNumber(fNumberFormatter.format(value, fSignificantFigures));
      if (formatted != null) {
        return formatted;
      }
    }
    StringBuilder buf = new StringBuilder();
    int numericPrecision = (int) Math.min(EvalEngine.get().getNumericPrecision(), maxDigits);
    if (fUseSignificantFiguresInApfloat) {
      ApfloatToMMA.apfloatToMMA(buf, value, numericPrecision,
          (int) Math.min(fSignificantFigures, maxDigits), fUseSignificantFiguresInApfloat);
    } else {
      ApfloatToMMA.apfloatToMMA(buf, value, numericPrecision, numericPrecision,
          fUseSignificantFiguresInApfloat);
    }
    return buf.toString();
  }

  private String convertDoubleToFormattedString(double dValue) {
    if (fNumberFormatter != null) {
      String formatted =
          assembleFormattedNumber(fNumberFormatter.format(dValue, fSignificantFigures));
      if (formatted != null) {
        return formatted;
      }
    }
    if (fSignificantFigures > 0) {
      StringBuilder buf = new StringBuilder();
      DoubleToMMA.doubleToMMA(buf, dValue, fExponentFigures, fSignificantFigures, fRelaxedSyntax);
      return buf.toString();
    }
    return Double.toString(dValue);
  }

  private void convertDoubleString(final Appendable buf, final String d, final int precedence,
      final boolean isNegative) throws IOException {
    // A number rendered in scientific notation ("1.5*10^30", see ApfloatToMMA and DoubleToMMA) is
    // a Times expression, not an atom, so it needs parentheses under every operator that binds
    // tighter than Times - Power and Divide. Without them the printed form denotes something else:
    // Power(2, 1.5*10^30) would print as 2^1.5*10^30, which reads as (2^1.5)*10^30.
    final boolean isProduct = d.indexOf("*10^") > 0;
    final boolean parenthesize = (isNegative && (Precedence.PLUS < precedence))
        || (isProduct && (Precedence.TIMES < precedence));
    if (parenthesize) {
      append(buf, "(");
    }
    append(buf, d);
    if (parenthesize) {
      append(buf, ")");
    }
  }

  public void convertDoubleComplex(final Appendable buf, final IComplexNum dc, final int precedence,
      boolean caller) throws IOException {
    convertDoubleComplex(buf, dc, precedence, caller, fComplexReImI);
  }

  /** Print a machine complex number with the imaginary unit last: <code>a+b*I</code>. */
  public void convertDoubleComplexReImI(final Appendable buf, final IComplexNum dc,
      final int precedence, boolean caller) throws IOException {
    convertDoubleComplex(buf, dc, precedence, caller, true);
  }

  /** The string of a machine double, the full precision one in input form. */
  private String formatDouble(double value) {
    return fInputForm ? Num.fullFormString(value) : convertDoubleToFormattedString(value);
  }

  /** Print a machine complex number in input form with both parts: <code>0. - 2.*I</code>. */
  private void convertDoubleComplexInputForm(final Appendable buf, final IComplexNum dc,
      final int precedence, boolean caller) throws IOException {
    final double realPart = dc.getRealPart();
    final double imaginaryPart = dc.getImaginaryPart();
    final boolean group = Precedence.PLUS < precedence;
    if (caller == PLUS_CALL) {
      append(buf, group || realPart >= 0.0 ? " + " : " - ");
    } else if (!group && realPart < 0.0) {
      append(buf, "-");
    }
    if (group) {
      append(buf, realPart < 0.0 ? "(-" : "(");
    }
    append(buf, formatDouble(Math.abs(realPart)));
    append(buf, imaginaryPart < 0.0 ? " - " : " + ");
    append(buf, formatDouble(Math.abs(imaginaryPart)));
    append(buf, "*I");
    if (group) {
      append(buf, ")");
    }
  }

  /**
   * @param reImI print the imaginary part as <code>b*I</code> instead of <code>I*b</code>
   */
  private void convertDoubleComplex(final Appendable buf, final IComplexNum dc,
      final int precedence, boolean caller, boolean reImI) throws IOException {
    if (dc instanceof ApcomplexNum) {
      convertApcomplex(buf, (ApcomplexNum) dc, precedence, caller, reImI);
      return;
    }
    if (fInputForm) {
      convertDoubleComplexInputForm(buf, dc, precedence, caller);
      return;
    }
    if (Precedence.PLUS < precedence) {
      if (caller == PLUS_CALL) {
        // CPD-OFF form factories without a common base for this conversion
        append(buf, "+");
        caller = false;
      }
      append(buf, "(");
    }

    double realPart = dc.getRealPart();
    double imaginaryPart = dc.getImaginaryPart();
    // a part is left out if it is zero - as for a real number, not below the machine epsilon
    boolean realZero = F.isZero(realPart, Config.ZERO_IN_OUTPUT_FORMAT);
    boolean imaginaryZero = F.isZero(imaginaryPart, Config.ZERO_IN_OUTPUT_FORMAT);
    if (realZero && imaginaryZero) {
      convertDoubleString(buf, convertDoubleToFormattedString(0.0), Precedence.PLUS, false);
    } else {
    // CPD-ON
      final boolean isNegative = imaginaryPart < 0;
      if (!realZero) {
        append(buf, formatDouble(realPart));
        if (!imaginaryZero) {
          if (reImI) {
            if (!isNegative) {
              append(buf, "+");
            }
            convertDoubleString(buf, formatDouble(imaginaryPart), Precedence.PLUS, isNegative);
            append(buf, "*I");
          } else {
            append(buf, "+I*");
            convertDoubleString(buf, formatDouble(imaginaryPart), Precedence.TIMES, isNegative);
          }
        }
      } else if (reImI) {
        // a negative imaginary part brings its own sign
        if (!isNegative && caller == PLUS_CALL) {
          append(buf, "+");
          caller = false;
        }
        convertDoubleString(buf, formatDouble(imaginaryPart), precedence, isNegative);
        append(buf, "*I");
      } else {
        if (caller == PLUS_CALL) {
          append(buf, "+");
          caller = false;
        }
        append(buf, "I*");
        convertDoubleString(buf, formatDouble(imaginaryPart), Precedence.TIMES, isNegative);
      }
    }

    if (Precedence.PLUS < precedence) {
      append(buf, ")");
    }
  }

  public void convertApcomplex(final Appendable buf, final Apcomplex dc, final int precedence,
      boolean caller) throws IOException {
    convertApcomplex(buf, dc, null, null, precedence, caller, fComplexReImI);
  }

  /** An arbitrary-precision complex number, whose parts show the digits they are known to. */
  public void convertApcomplex(final Appendable buf, final ApcomplexNum dc, final int precedence,
      boolean caller) throws IOException {
    convertApcomplex(buf, dc, precedence, caller, fComplexReImI);
  }

  /**
   * @param reImI print the imaginary part as <code>b*I</code> instead of <code>I*b</code>
   */
  private void convertApcomplex(final Appendable buf, final ApcomplexNum dc, final int precedence,
      boolean caller, boolean reImI) throws IOException {
    final IReal re = dc.isSignificanceTracked() ? dc.re() : null;
    final IReal im = dc.isSignificanceTracked() ? dc.im() : null;
    convertApcomplex(buf, dc.apcomplexValue(), re, im, precedence, caller, reImI);
  }

  /**
   * A part of a complex number: with the precision mark, or the digits shown, of the part with its
   * error if there is one. An exact integer has no mark.
   */
  private String partString(final Apfloat part, final IReal known) {
    if (known instanceof IInteger) {
      return known.toString();
    }
    if (known instanceof ApfloatNum && ((ApfloatNum) known).isSignificanceTracked()) {
      final ApfloatNum number = (ApfloatNum) known;
      return fInputForm ? number.fullFormString()
          : convertApfloatToFormattedString(number.apfloatValue(),
              number.apfloatValue().precision());
    }
    return fInputForm ? ApfloatNum.fullFormString(part) : convertApfloatToFormattedString(part);
  }

  public void convertApcomplexReImI(final Appendable buf, final Apcomplex dc, final int precedence,
      boolean caller) throws IOException {
    convertApcomplex(buf, dc, null, null, precedence, caller, true);
  }

  /**
   * @param knownRe the real part with its error, or <code>null</code>: the digits of a complex
   *        number with an error of its own are the ones its parts are known to
   * @param knownIm the imaginary part with its error, or <code>null</code>
   * @param reImI print the imaginary part as <code>b*I</code> instead of <code>I*b</code>
   */
  private void convertApcomplex(final Appendable buf, final Apcomplex dc, final IReal knownRe,
      final IReal knownIm, final int precedence, boolean caller, boolean reImI)
      throws IOException {
    if (Precedence.PLUS < precedence) {
      if (caller == PLUS_CALL) {
        // CPD-OFF form factories without a common base for this conversion
        append(buf, fInputForm ? " + " : "+");
        caller = false;
      }
      append(buf, "(");
    }
    Apfloat realPart = dc.real();
    Apfloat imaginaryPart = dc.imag();
    boolean realZero = realPart.equals(Apcomplex.ZERO);
    boolean imaginaryZero = imaginaryPart.equals(Apcomplex.ZERO);
    if (realZero && imaginaryZero) {
      convertDoubleString(buf, "0.0", Precedence.PLUS, false);
    } else {
    // CPD-ON
      final boolean isNegative = imaginaryPart.compareTo(Apcomplex.ZERO) < 0;
      // a real part which is zero to a given accuracy
      final boolean knownZero = realZero && fInputForm && knownRe instanceof ApfloatNum
          && ((ApfloatNum) knownRe).isSignificanceTracked();
      if (!realZero || knownZero) {
        append(buf, partString(realPart, knownRe));
        if (!imaginaryZero) {
          String str = partString(imaginaryPart, knownIm);
          if (reImI) {
            if (!isNegative) {
              append(buf, fInputForm ? " + " : "+");
            }
            convertDoubleString(buf, str, Precedence.PLUS, isNegative);
            append(buf, "*I");
          } else {
            append(buf, "+I*");
            convertDoubleString(buf, str, Precedence.TIMES, isNegative);
          }
        }
      } else if (reImI) {
        // a negative imaginary part brings its own sign
        if (!isNegative && caller == PLUS_CALL) {
          append(buf, fInputForm ? " + " : "+");
          caller = false;
        }
        convertDoubleString(buf, partString(imaginaryPart, knownIm), precedence, isNegative);
        append(buf, "*I");
      } else {
        if (caller == PLUS_CALL) {
          append(buf, fInputForm ? " + " : "+");
          caller = false;
        }
        append(buf, "I*");
        convertDoubleString(buf, partString(imaginaryPart, knownIm), Precedence.TIMES,
            isNegative);
      }
    }
    if (Precedence.PLUS < precedence) {
      append(buf, ")");
    }
  }

  // public static String convertApfloat(Apfloat num) {
  // final long precision = EvalEngine.get().getNumericPrecision();
  // final long scale = num.scale();
  // if (scale >= -precision && scale <= precision) {
  // return num.toString(true);
  // }
  // String str = num.toString();
  // int index = str.indexOf('e');
  // if (index > 0) {
  // StringBuilderWriter stw = new StringBuilderWriter();
  // try {
  // FormattingWriter.toMMA(num, stw, 15, false);
  // return stw.toString();
  // } catch (IOException e) {
  // }
  // // String exponentStr = str.substring(index + 1);
  // // String result = str.substring(0, index);
  // // return result + "*10^" + exponentStr;
  // }
  // return str;
  // }

  /**
   * Append the digits of a number, split into lines of 79 digits ending in a backslash if they do
   * not fit into the current line. Without line breaks the digits stay together: a backslash
   * which no line break follows would make the number unreadable.
   */
  private void appendWrappedDigits(final Appendable buf, final String str) throws IOException {
    if (!fIgnoreNewLine && (str.length() + getColumnCounter() > Config.MAX_OUTPUT_LINE)) {
      if (getColumnCounter() > 40) {
        newLine(buf);
      }
      final int len = str.length();
      for (int j = 0; j < len; j += 79) {
        if (j + 79 < len) {
          append(buf, str.substring(j, j + 79));
          append(buf, '\\');
          newLine(buf);
        } else {
          append(buf, str.substring(j, len));
        }
      }
    } else {
      append(buf, str);
    }
  }

  public void convertInteger(final Appendable buf, IInteger i, final int precedence, boolean caller)
      throws IOException {
    final boolean isNegative = i.isNegative();
    if (fNumberFormatter != null) {
      // exact integers only pick up DigitBlock, padding and sign options - never an exponent
      String formatted = assembleFormattedNumber(fNumberFormatter.format(i.toBigNumerator()));
      if (formatted != null) {
        if (!isNegative && caller == PLUS_CALL) {
          append(buf, fInputForm ? " + " : "+");
        }
        convertDoubleString(buf, formatted, precedence, isNegative);
        return;
      }
    }
    if (!isNegative && caller == PLUS_CALL) {
      append(buf, fInputForm ? " + " : "+");
    }
    if (isNegative && (Precedence.PLUS < precedence)) {
      append(buf, "(");
    }
    final String str;
    if (isNegative) {
      str = i.toString().substring(1);
      append(buf, fInputForm && (caller == PLUS_CALL) ? " - " : "-");
    } else {
      str = i.toString();
    }

    appendWrappedDigits(buf, str);
    if (isNegative && (Precedence.PLUS < precedence)) {
      append(buf, ")");
    }
  }

  public void convertFraction(final Appendable buf, final IRational f, final int precedence,
      boolean caller) throws IOException {
    convertFraction(buf, f.toBigNumerator(), f.toBigDenominator(), precedence, caller);
  }

  public void convertFraction(final Appendable buf, BigInteger numerator, BigInteger denominator,
      final int precedence, boolean caller) throws IOException {
    boolean isInteger = denominator.compareTo(BigInteger.ONE) == 0;
    final boolean isNegative = numerator.signum() < 0;
    final int prec = isNegative ? Precedence.PLUS : Precedence.TIMES;
    if (!isNegative) {
      if (caller == PLUS_CALL) {
        append(buf, fInputForm ? " + " : "+");
      }
    }

    if (prec < precedence) {
      append(buf, "(");
    }
    if (isNegative) {
      numerator = numerator.negate();
      append(buf, fInputForm && (caller == PLUS_CALL) ? " - " : "-");
    }
    String str = numerator.toString();
    appendWrappedDigits(buf, str);
    if (!isInteger) {
      append(buf, "/");
      str = denominator.toString();
      appendWrappedDigits(buf, str);
    }
    if (prec < precedence) {
      append(buf, ")");
    }
  }

  public void convertComplex(final Appendable buf, final IComplex c, final int precedence,
      boolean caller) throws IOException {
    convertComplex(buf, c, precedence, caller, fComplexReImI);
  }

  /** Print a complex number with the imaginary unit after the imaginary part: <code>b*I</code>. */
  public void convertComplexReImI(final Appendable buf, final IComplex c, final int precedence,
      boolean caller) throws IOException {
    convertComplex(buf, c, precedence, caller, true);
  }

  /**
   * Print an exact complex number in input form: <code>1/2 - I/2</code>, <code>2 + 3*I</code>. A
   * purely imaginary number is a group of its own as a factor: <code>(2*I)*x</code>,
   * <code>(I/2)*x</code>, <code>(-I)*x</code>.
   */
  private void convertComplexInputForm(final Appendable buf, final IComplex c, final int precedence,
      boolean caller) throws IOException {
    final IRational re = c.getRealPart();
    final IRational im = c.getImaginaryPart();
    final String imaginary = imaginaryInputForm(im.abs());
    if (re.isZero()) {
      final boolean isUnit = im.abs().isOne();
      final boolean isFactor = Precedence.TIMES <= precedence;
      if (caller == PLUS_CALL) {
        append(buf, im.isNegative() ? " - " : " + ");
        append(buf, isFactor && !isUnit ? "(" + imaginary + ")" : imaginary);
      } else {
        final String signed = im.isNegative() ? "-" + imaginary : imaginary;
        append(buf, isFactor && (im.isNegative() || !isUnit) ? "(" + signed + ")" : signed);
      }
      return;
    }
    final boolean group = Precedence.PLUS < precedence;
    if (group) {
      if (caller == PLUS_CALL) {
        append(buf, " + ");
        caller = NO_PLUS_CALL;
      }
      append(buf, "(");
    }
    convertFraction(buf, re, Precedence.PLUS, caller);
    append(buf, im.isNegative() ? " - " : " + ");
    append(buf, imaginary);
    if (group) {
      append(buf, ")");
    }
  }

  /** The positive imaginary number <code>value*I</code>: <code>I/2</code>, <code>(3*I)/2</code>. */
  private static String imaginaryInputForm(IRational value) {
    final String numerator = value.numerator().isOne() ? "I" : value.numerator() + "*I";
    if (value.denominator().isOne()) {
      return numerator;
    }
    return (value.numerator().isOne() ? numerator : "(" + numerator + ")") + "/"
        + value.denominator();
  }

  /**
   * @param imaginaryUnitLast print the imaginary part as <code>b*I</code> instead of
   *        <code>I*b</code>
   */
  private void convertComplex(final Appendable buf, final IComplex c, final int precedence,
      boolean caller, boolean imaginaryUnitLast) throws IOException {
    if (fInputForm) {
      convertComplexInputForm(buf, c, precedence, caller);
      return;
    }
    // CPD-OFF form factories without a common base for this conversion
    boolean isReZero = c.getRealPart().isZero();
    final boolean isImOne = c.getImaginaryPart().isOne();
    final boolean isImMinusOne = c.getImaginaryPart().isMinusOne();
    if (!isReZero && (Precedence.PLUS < precedence)) {
      if (caller == PLUS_CALL) {
        append(buf, "+");
        caller = false;
      }
      append(buf, "(");
    }
    if (!isReZero) {
      convertFraction(buf, c.getRealPart(), Precedence.PLUS, caller);
    }
    if (isImOne) {
      if (isReZero) {
        if (caller == PLUS_CALL) {
          append(buf, "+");
          caller = false;
        }
        append(buf, "I");
        return;
      } else {
        append(buf, "+I");
      }
    } else if (isImMinusOne) {
      append(buf, "-I");
    } else {
      // CPD-ON
      IRational im = c.getImaginaryPart();
      int oldColumnCounter = fColumnCounter;
      StringBuilder imagBuf = new StringBuilder();
      try {
        if (im.isNegative()) {
          if (isReZero && Precedence.TIMES < precedence) {
            if (caller == PLUS_CALL) {
              append(buf, "+");
            }
            append(buf, "(");
          }
          append(buf, "-");
          im = im.negate();
        } else if (isReZero) {
          if (caller == PLUS_CALL) {
            append(buf, "+");
          }
          if (Precedence.TIMES < precedence) {
            append(buf, "(");
          }
        } else {
          append(buf, "+");
        }
        oldColumnCounter = fColumnCounter;
        fColumnCounter = 0;
        if (!imaginaryUnitLast) {
          append(imagBuf, "I*");
        }
        convertFraction(imagBuf, im, Precedence.TIMES, NO_PLUS_CALL);
        if (imaginaryUnitLast) {
          append(imagBuf, "*I");
        }
      } finally {
        fColumnCounter = oldColumnCounter;
      }
      String str = imagBuf.toString();
      if ((str.length() + getColumnCounter() > Config.MAX_OUTPUT_LINE)) {
        newLine(buf);
      }
      append(buf, str);
      if (isReZero && Precedence.TIMES < precedence) {
        append(buf, ")");
      }
    }

    if (!isReZero && (Precedence.PLUS < precedence)) {
      append(buf, ")");
    }
  }

  public void convertString(final Appendable buf, String str) throws IOException {
    if (fInputForm) {
      // a string reads back as itself: quotes, backslashes and control characters are escaped
      str = escapeStringLiteral(str);
    }
    // a box escape in a string is written the way it is typed, not as the characters kept for it
    str = BoxNotation.writeEscapes(str);
    if (fInputForm) {
      append(buf, "\"");
      append(buf, str);
      append(buf, "\"");
    } else {
      appendUnicodeMapped(buf, str);
    }
  }

  /**
   * The text of a string literal for <code>str</code>, without the enclosing quotes:
   * <code>"</code> and <code>\</code> are written <code>\"</code> and <code>\\</code>, a control
   * character as in {@link Characters#appendControlEscape(StringBuilder, char)} and a private use
   * character with a name as the named character <code>\[Name]</code>. Inside a box
   * escape <code>\( ... \)</code> an operator of the linear box syntax like <code>\^</code> or
   * <code>\&amp;</code> is kept as it is.
   */
  public static String escapeStringLiteral(String str) {
    StringBuilder buf = null;
    // the nesting depth of the box escapes \( ... \)
    int boxDepth = 0;
    for (int i = 0; i < str.length(); i++) {
      char ch = str.charAt(i);
      if (ch == Scanner.BOX_OPEN) {
        boxDepth++;
      } else if (ch == Scanner.BOX_CLOSE) {
        boxDepth--;
      }
      String escape;
      if (ch == '"') {
        escape = "\\\"";
      } else if (ch == '\\') {
        // a named character \[Name] stands for one character and is kept as it is
        escape = isNamedCharacter(str, i) || (boxDepth > 0 && isBoxOperator(str, i)) ? null
            : "\\\\";
      } else if (Characters.isControlCharacter(ch)) {
        StringBuilder control = new StringBuilder(6);
        Characters.appendControlEscape(control, ch);
        escape = control.toString();
      } else {
        escape = privateUseEscape(ch);
      }
      if (escape != null && buf == null) {
        buf = new StringBuilder(str.length() + 16).append(str, 0, i);
      }
      if (buf != null) {
        if (escape != null) {
          buf.append(escape);
        } else {
          buf.append(ch);
        }
      }
    }
    return buf == null ? str : buf.toString();
  }

  /**
   * The named character <code>\[Name]</code> of a private use character, like
   * <code>\[ExponentialE]</code>: it has no glyph of its own outside of a notebook.
   *
   * @return <code>null</code> for any other character
   */
  private static String privateUseEscape(char ch) {
    if (ch >= '\uE000' && ch <= '\uF8FF') {
      String name = Characters.unicodeName(ch);
      if (name != null) {
        return "\\[" + name + "]";
      }
    }
    return null;
  }

  /** Whether an operator of the linear box syntax, <code>\^</code> or another, starts here. */
  private static boolean isBoxOperator(String str, int index) {
    return index + 1 < str.length() && "^_&%@/+".indexOf(str.charAt(index + 1)) >= 0;
  }

  /** Whether a named character <code>\[Name]</code> starts at <code>index</code>. */
  private static boolean isNamedCharacter(String str, int index) {
    if (index + 3 >= str.length() || str.charAt(index + 1) != '[') {
      return false;
    }
    int i = index + 2;
    if (!Character.isLetter(str.charAt(i))) {
      return false;
    }
    while (i < str.length() && Character.isLetterOrDigit(str.charAt(i))) {
      i++;
    }
    return i < str.length() && str.charAt(i) == ']';
  }

  public void convertSymbol(final Appendable buf, final ISymbol symbol) throws IOException {
    if (fInputForm && !fFormalSymbolsAsPlainLetters && symbol instanceof FormalSymbol) {
      // \[FormalK] reads back as the formal symbol, k as Global`k
      append(buf, ((FormalSymbol) symbol).inputFormString());
      return;
    }
    append(buf, ISymbol.toString(symbol.getContext(), symbol.getSymbolName(), EvalEngine.get()));
    // Context context = symbol.getContext();
    // if (context == Context.DUMMY) {
    // append(buf, symbol.getSymbolName());
    // return;
    // }
    // if (context.equals(Context.SYSTEM)) {
    // String str = AST2Expr.PREDEFINED_SYMBOLS_MAP.get(symbol.getSymbolName());
    // if (str != null) {
    // append(buf, str);
    // return;
    // }
    // }
    // if (EvalEngine.get().getContextPath().contains(context)) {
    // append(buf, symbol.getSymbolName());
    // } else {
    // append(buf, context.completeContextName() + symbol.getSymbolName());
    // }
  }

  public void convertPattern(final Appendable buf, final IPatternObject pattern)
      throws IOException {
    ISymbol symbol = pattern.getSymbol();
    if (fInputForm && pattern instanceof PatternNested && symbol != null
        && !(symbol instanceof FormalSymbol)) {
      // x:p with p printed as an expression, so that a string in it keeps its quotes
      convertSymbol(buf, symbol);
      append(buf, ":");
      convert(buf, ((PatternNested) pattern).getPatternExpr(), Precedence.PATTERN, false);
      return;
    }
    String str = pattern.toString();
    if (fInputForm && !fFormalSymbolsAsPlainLetters && symbol instanceof FormalSymbol) {
      // \[FormalZ]_ and not z_, which would read back as a pattern named Global`z
      String name = symbol.toString();
      if (str.startsWith(name)) {
        str = ((FormalSymbol) symbol).inputFormString() + str.substring(name.length());
      }
    }
    append(buf, str);
  }

  public void convertHead(final Appendable buf, final IExpr obj) throws IOException {
    convert(buf, obj, Integer.MIN_VALUE, false);
  }

  private void convertPlusOperator(final Appendable buf, final IAST plusAST,
      // CPD-OFF form factories without a common base for this conversion
      final InfixOperator oper, final int precedence) throws IOException {
    int operPrecedence = oper.getPrecedence();
    if (operPrecedence < precedence) {
      append(buf, "(");
    }

    IExpr plusArg;
    int size = plusAST.size();
    if (size > 0) {
      convertPlusArgument(buf, plusAST.arg1(), NO_PLUS_CALL);
      for (int i = 2; i < size; i++) {
        plusArg = plusAST.get(i);
        convertPlusArgument(buf, plusArg, PLUS_CALL);
      }
    }
    if (operPrecedence < precedence) {
      append(buf, ")");
    }
  }

  public void convertPlusArgument(final Appendable buf, IExpr plusArg, boolean caller)
  // CPD-ON
      throws IOException {
    if (plusArg.isTimes() && plusArg.isAST2() && plusArg.first().isReal()
        && plusArg.first().isNegative() && plusArg.second().isNumber()) {
      // a held subtraction of a number or a multiple of one, Times(-1, 3) in HoldForm(x - 3) and
      // Times(-2, I) in HoldForm(x - 2*I), prints as x-3 and x-2*I
      append(buf, caller == PLUS_CALL && fInputForm ? " - " : "-");
      IExpr factor = plusArg.first().negate();
      convert(buf, factor.isOne() ? plusArg.second() : ((IAST) plusArg).setAtCopy(1, factor),
          Precedence.TIMES, false);
      return;
    }
    if (plusArg.isTimes()) {
      final IAST timesAST = (IAST) plusArg;
      // IExpr arg1 = timesAST.arg1();
      final InfixOperator TIMES_OPERATOR =
          (InfixOperator) ASTNodeFactory.MMA_STYLE_FACTORY.get("Times");
      convertTimesFraction(buf, timesAST, TIMES_OPERATOR, Precedence.TIMES, caller);
    } else if (fInputForm && isComplexWithRealPart(plusArg)) {
      // the complex number stays one summand: (1 + I) + x
      if (caller == PLUS_CALL) {
        append(buf, " + ");
      }
      append(buf, "(");
      convert(buf, plusArg, Precedence.PLUS, false);
      append(buf, ")");
    } else if (caller == PLUS_CALL && plusArg.isAST(S.Subtract, 3)) {
      // a held subtraction after the first summand keeps its parentheses: a + (b - c)
      append(buf, fInputForm ? " + " : "+");
      append(buf, "(");
      convert(buf, plusArg, Precedence.NO_PRECEDENCE, false);
      append(buf, ")");
    } else {
      // a negative number separates itself with its own "-"; one that prints as an unsigned 0.0
      // has none, so it takes the "+" of a non-negative summand
      if (plusArg.isNegativeSigned() && !printsAsUnsignedZero(plusArg)) {
        // special case negative number or -Infinity...
        convert(buf, plusArg, Integer.MIN_VALUE, false);
      } else {
        if (caller == PLUS_CALL) {
          append(buf, fInputForm ? " + " : "+");
        }
        convertNested(buf, plusArg, S.Plus, Precedence.PLUS);
      }
    }
  }

  /**
   * Whether <code>expr</code> is a machine number which {@link #convertDouble} prints as
   * <code>0.0</code> without a sign: in the output form, any double within
   * {@link Config#ZERO_IN_OUTPUT_FORMAT} of zero, a negative one included. The input form prints
   * {@code fullFormString()}, which keeps the sign.
   */
  private boolean printsAsUnsignedZero(IExpr expr) {
    return !fInputForm && expr instanceof INum && !(expr instanceof ApfloatNum)
        && F.isZero(((INum) expr).doubleValue(), Config.ZERO_IN_OUTPUT_FORMAT);
  }

  private static boolean isComplexWithRealPart(IExpr expr) {
    if (expr instanceof IComplex) {
      return !((IComplex) expr).getRealPart().isZero();
    }
    return expr instanceof IComplexNum && !(expr instanceof ApcomplexNum);
  }

  /**
   * The negated coefficient of a summand in input form, if its real part is negative: the summand
   * is subtracted, <code>x - (1 + 2*I)*y</code>.
   *
   * @return {@link F#NIL} if the summand keeps the coefficient
   */
  private IExpr subtractedCoefficient(IExpr coefficient, boolean caller) {
    if (fInputForm && caller == PLUS_CALL && isComplexWithRealPart(coefficient)
        && ((INumber) coefficient).re().isNegative()) {
      return coefficient.negate();
    }
    return F.NIL;
  }

  // CPD-OFF form factories without a common base for this conversion
  private void convertTimesFraction(final Appendable buf, final IAST timesAST,
      final InfixOperator oper, final int precedence, boolean caller) throws IOException {
    Optional<IExpr[]> parts =
        AlgebraUtil.fractionalPartsTimesPower(timesAST, true, false, false, false, false, false);
    final boolean foldFraction = fInputForm && timesAST.arg1().isFraction() && timesAST.size() > 2;
    if (parts.isEmpty() && !foldFraction) {
      convertTimesOperator(buf, timesAST, oper, precedence, caller);
      return;
    }
    IExpr numerator = parts.isEmpty() ? timesAST.rest().oneIdentity1() : parts.get()[0];
    IExpr denominator = parts.isEmpty() ? F.C1 : parts.get()[1];
    IExpr fraction = parts.isEmpty() ? timesAST.arg1() : parts.get()[2];
    if (fraction != null && numerator.isOne() && !denominator.isOne()) {
      // Fold a rational coefficient into the printed fraction rather than emitting it as its own
      // factor: 6/5 * x^(-1) prints as 6/(5*x), not as 6/5*1/x.
      // fractionalPartsTimesPower() only folds the coefficient in on its own when its numerator is
      // 1 or -1, which is why 1/(5*x) always printed correctly but 2/(5*x) did not.
      final IRational rational = (IRational) fraction;
      numerator = rational.numerator();
      denominator = F.Times(rational.denominator(), denominator);
      fraction = null;
    }
    if (fInputForm && caller != PLUS_CALL && isMinusOneOver(timesAST.arg1(), denominator, fraction)) {
      // -1/2*x, also for a factor with parentheses: -1/2*(a->1)
      convertTimesOperator(buf, timesAST, oper, precedence, caller);
      return;
    }
    if (fInputForm && fraction != null && denominator.isOne() && !numerator.isOne()) {
      // (3*x)/2, not 3/2*x
      IRational rational = (IRational) fraction;
      if (rational.isNegative() && caller == PLUS_CALL) {
        append(buf, " - ");
        caller = NO_PLUS_CALL;
        rational = rational.negate();
      }
      denominator = rational.denominator();
      numerator = prependFactor(rational.numerator(), numerator);
      fraction = null;
    }
    if (!denominator.isOne()) {
      int currPrecedence = oper.getPrecedence();
      if (currPrecedence < precedence) {
        append(buf, "(");
      }
      if (fraction != null) {
        convertNumber(buf, (IReal) fraction, Precedence.PLUS, caller);
        append(buf, "*");
        caller = NO_PLUS_CALL;
      }
      if (numerator.isReal()) {
        convertNumber(buf, (IReal) numerator, Precedence.PLUS, caller);
      } else if (numerator.isComplex() || numerator.isComplexNumeric()) {
        final IExpr subtracted = subtractedCoefficient(numerator, caller);
        if (subtracted.isPresent()) {
          append(buf, " - ");
          convertNumber(buf, (INumber) subtracted, Precedence.DIVIDE, NO_PLUS_CALL);
        } else {
          convertNumber(buf, (INumber) numerator, Precedence.DIVIDE, caller);
        }
      } else {
        if (numerator.isTimes() && numerator.isAST2() && numerator.first().isMinusOne()) {
          append(buf, fInputForm && caller == PLUS_CALL ? " - " : "-");
          convert(buf, numerator.second(), Precedence.TIMES, false);
        } else {
          if (caller == PLUS_CALL) {
            append(buf, fInputForm ? " + " : "+");
          }
          // insert numerator in buffer:
          if (fHeldDepth > 0 && numerator.isTimes()
              && ((IAST) numerator).exists(OutputFormFactory::isQuotient)) {
            // a held quotient as numerator: a/b/c reads back as (a/b)/c
            convertTimesFraction(buf, (IAST) numerator, oper, Precedence.TIMES, NO_PLUS_CALL);
          } else if (numerator.isTimes()) {
            convertTimesOperator(buf, (IAST) numerator, oper, Precedence.DIVIDE, NO_PLUS_CALL);
          } else {
            convert(buf, numerator, Precedence.DIVIDE, false);
          }
        }
      }
      append(buf, "/");
      // insert denominator in buffer:
      if (fHeldDepth > 0 && denominator.isTimes()
          && ((IAST) denominator).exists(OutputFormFactory::isQuotient)) {
        // a held quotient as denominator: a/(b/c), not a/(b*1/c)
        append(buf, "(");
        convertTimesFraction(buf, (IAST) denominator, oper, Precedence.TIMES, NO_PLUS_CALL);
        append(buf, ")");
      } else if (denominator.isTimes()) {
        convertTimesOperator(buf, (IAST) denominator, oper, Precedence.DIVIDE, NO_PLUS_CALL);
      } else if (isQuotient(denominator)) {
        // a/(1/x), not a/1/x
        append(buf, "(");
        convert(buf, denominator, Precedence.NO_PRECEDENCE, false);
        append(buf, ")");
      } else {
        convert(buf, denominator, Precedence.DIVIDE, false);
      }
      if (currPrecedence < precedence) {
        append(buf, ")");
      }
      return;
    }
    convertTimesOperator(buf, timesAST, oper, precedence, caller);
  }
  // CPD-ON

  /** Whether a product is <code>-1/d</code> times factors which have no denominator. */
  private static boolean isMinusOneOver(IExpr coefficient, IExpr denominator, IExpr fraction) {
    if (!coefficient.isFraction() || !((IRational) coefficient).numerator().isMinusOne()) {
      return false;
    }
    return fraction != null ? denominator.isOne()
        : denominator.equals(((IRational) coefficient).denominator());
  }

  /** <code>factor*expr</code> without a nested product. */
  private static IExpr prependFactor(IExpr factor, IExpr expr) {
    if (factor.isOne()) {
      return expr;
    }
    if (expr.isTimes()) {
      IASTAppendable times = F.TimesAlloc(expr.size() + 1);
      times.append(factor);
      times.appendArgs((IAST) expr);
      return times;
    }
    return F.Times(factor, expr);
  }

  private void convertTimesOperator(final Appendable buf, final IAST timesAST,
      final InfixOperator oper, final int precedence, boolean caller) throws IOException {
    int size = timesAST.size();
    boolean showOperator = true;
    int currPrecedence = oper.getPrecedence();
    if (currPrecedence < precedence) {
      append(buf, "(");
    }

    if (size > 1) {
      IExpr arg1 = timesAST.arg1();
      if (arg1.isReal() && size > 2 && !timesAST.arg2().isNumber()) {
        if (arg1.isMinusOne()) {
          append(buf, fInputForm && (caller == PLUS_CALL) ? " - " : "-");
          showOperator = false;
        } else {
          convertNumber(buf, (IReal) arg1, Precedence.PLUS, caller);
        }
      } else if (subtractedCoefficient(arg1, caller).isPresent()) {
        append(buf, " - ");
        convert(buf, subtractedCoefficient(arg1, caller), oper.getPrecedence(), false);
      } else if (arg1.isComplex() && size > 2) {
        convertComplex(buf, (IComplex) arg1, oper.getPrecedence(), caller);
      } else {
        if (caller == PLUS_CALL) {
          append(buf, fInputForm ? " + " : "+");
        }
        convertNested(buf, arg1, S.Times, oper.getPrecedence());
      }
    }
    for (int i = 2; i < size; i++) {
      if (showOperator) {
        append(buf, oper.getOperatorString());
      } else {
        showOperator = true;
      }
      convertNested(buf, timesAST.get(i), S.Times, oper.getPrecedence());
    }
    if (currPrecedence < precedence) {
      append(buf, ")");
    }
  }

  /**
   * Convert an argument of a sum or product. Inside a held expression an argument with the same
   * <code>head</code> keeps its parentheses, <code>HoldForm(a*b*(c*d))</code>, so that it reads
   * back as the nested expression.
   */
  private void convertNested(final Appendable buf, final IExpr arg, final ISymbol head,
      final int precedence) throws IOException {
    if (fHeldDepth > 0 && arg.isAST(head) && arg.size() > 2) {
      append(buf, "(");
      convert(buf, arg, Precedence.NO_PRECEDENCE, false);
      append(buf, ")");
      return;
    }
    convert(buf, arg, precedence, false);
  }

  // public void convertApplyOperator(final Appendable buf, final IAST list, final InfixOperator
  // oper,
  // final int precedence) throws IOException {
  // IExpr arg2 = list.arg2();
  // if (arg2.isNumber()) {
  // INumber exp = (INumber) arg2;
  // if (exp.complexSign() < 0) {
  // if (ASTNodeFactory.APPLY_PRECEDENCE < precedence) {
  // append(buf, "(");
  // }
  // append(buf, "1/");
  // if (exp.isMinusOne()) {
  // convert(buf, list.arg1(), ASTNodeFactory.DIVIDE_PRECEDENCE, false);
  // if (ASTNodeFactory.DIVIDE_PRECEDENCE < precedence) {
  // append(buf, ")");
  // }
  // return;
  // }
  // // flip presign of the exponent
  // IAST pow = list.setAtCopy(2, exp.opposite());
  // convertPowerOperator(buf, pow, oper, ASTNodeFactory.DIVIDE_PRECEDENCE);
  // if (ASTNodeFactory.APPLY_PRECEDENCE < precedence) {
  // append(buf, ")");
  // }
  // return;
  // }
  // }
  // convertInfixOperator(buf, list, oper, precedence);
  // }

  public void convertPowerOperator(final Appendable buf, final IAST list, final InfixOperator oper,
      final int precedence) throws IOException {
    IExpr arg2 = list.arg2();
    if (arg2.isNumber()) {
      INumber exp = (INumber) arg2;
      if (exp.isNumEqualRational(F.C1D2)) {
        append(buf, "Sqrt");
        if (fRelaxedSyntax) {
          append(buf, "(");
        } else {
          append(buf, "[");
        }
        // CPD-OFF form factories without a common base for this conversion
        convert(buf, list.arg1(), Precedence.NO_PRECEDENCE, false);
        if (fRelaxedSyntax) {
          append(buf, ")");
        } else {
          append(buf, "]");
        }
        return;
      }
      if (exp.complexSign() < 0) {
        if (Precedence.DIVIDE < precedence) {
          append(buf, "(");
        }
        append(buf, "1/");
        if (exp.isMinusOne()) {
        // CPD-ON
          // the reciprocal of a reciprocal is 1/(1/x), not 1/1/x; of -I it is 1/(-I)
          final boolean quotient =
              isQuotient(list.arg1()) || isNegativeImaginaryUnitBase(list.arg1());
          if (quotient) {
            append(buf, "(");
          }
          convert(buf, list.arg1(), quotient ? Precedence.NO_PRECEDENCE : Precedence.DIVIDE,
              false);
          if (quotient) {
            append(buf, ")");
          }
          if (Precedence.DIVIDE < precedence) {
            append(buf, ")");
          }
          return;
        }
        // flip presign of the exponent
        IAST pow = list.setAtCopy(2, exp.opposite());
        convertPowerOperator(buf, pow, oper, Precedence.DIVIDE);
        if (Precedence.DIVIDE < precedence) {
          append(buf, ")");
        }
        return;
      }
    }
    convertInfixOperator(buf, list, oper, precedence);
  }

  /**
   * Whether the base of a power gets parentheses of its own: a postfix operator,
   * <code>(x!)^2</code>, or the unit <code>-I</code>, which without them reads as
   * <code>-(I^v)</code>.
   */
  private boolean isParenthesizedPowerBase(IExpr base) {
    return isNegativeImaginaryUnitBase(base)
        || getOperator(base.topHead(), base.argSize()) instanceof PostfixOperator;
  }

  /**
   * Whether <code>base</code> is the exact unit <code>-I</code>, which the output form writes
   * without parentheses of its own: <code>(-I)^v</code>. The input form and a machine number write
   * them themselves.
   */
  private boolean isNegativeImaginaryUnitBase(IExpr base) {
    return !fInputForm && base.isComplex() && base.isNegativeImaginaryUnit();
  }

  /** Whether <code>expr</code> prints as a quotient <code>1/...</code>. */
  private static boolean isQuotient(IExpr expr) {
    return expr.isPower() && expr.exponent().isNumber()
        && ((INumber) expr.exponent()).complexSign() < 0;
  }

  /**
   * Whether {@link #convertPowerOperator(Appendable, IAST, InfixOperator, int)} delimits the power
   * itself as the base of another power: as <code>Sqrt(x)</code>, or in parentheses as
   * <code>(1/x)</code>.
   */
  private static boolean isDelimitedPower(IExpr expr) {
    if (expr.isPower() && expr.exponent().isNumber()) {
      INumber exponent = (INumber) expr.exponent();
      return exponent.isNumEqualRational(F.C1D2) || exponent.complexSign() < 0;
    }
    return false;
  }

  public void convertInfixOperator(final Appendable buf, final IAST list, final InfixOperator oper,
      final int precedence) throws IOException {
    final boolean isOr = list.isOr();
    String operatorString = oper.getOperatorString();
    if (list.isAST2()) {
      IExpr arg1 = list.arg1();
      IExpr arg2 = list.arg2();
      if (oper.getPrecedence() < precedence) {
        append(buf, "(");
      }
      final boolean groupArg1 = (oper.getGrouping() == InfixOperator.RIGHT_ASSOCIATIVE
          && isSameLevelOperator(list, arg1, oper) && !isDelimitedPower(arg1))
          || isNestedSameOperator(list, arg1, oper)
          // a sum on the left of a held subtraction: (a + b) - c
          || (list.isAST(S.Subtract) && arg1.isPlus() && arg1.argSize() >= 2);
      if (groupArg1) {
        append(buf, "(");
      } else {
        if (operatorString.equals("^") && isParenthesizedPowerBase(arg1)) {
          append(buf, "(");
        }
      }
      if (isOr && arg1.isAnd()) {
        append(buf, "(");
      }
      final IExpr numeratorObject =
          list.isAST(S.Divide) ? numberObjectLongForm(arg1) : F.NIL;
      if (numeratorObject.isPresent()) {
        // a fraction or complex number over a denominator is written in its long form:
        // Rational(-5,2)/b, (Complex(0,2))/b
        final boolean complex = !arg1.isFraction();
        if (complex) {
          append(buf, "(");
        }
        convertAST(buf, (IAST) numeratorObject);
        if (complex) {
          append(buf, ")");
        }
      } else {
        // a negative number over a denominator needs no parentheses: -5/b, a*-5/b, -I/b
        final boolean signedNumerator = list.isAST(S.Divide) && (isNegativeIntegerOrReal(arg1)
            || (arg1.isComplex() && arg1.isNegativeImaginaryUnit()));
        convert(buf, arg1, signedNumerator ? Precedence.PLUS : oper.getPrecedence(), false);
      }
      if (isOr && arg1.isAnd()) {
        append(buf, ")");
      }
      if (groupArg1) {
        append(buf, ")");
      } else {
        if (operatorString.equals("^") && isParenthesizedPowerBase(arg1)) {
          append(buf, ")");
        }
      }

      final boolean isSubtract = list.isAST(S.Subtract);
      final IExpr numberObject = isSubtract ? numberObjectLongForm(arg2) : F.NIL;
      appendUnicodeMapped(buf, fInputForm && isSubtract ? " - " : operatorString);

      final boolean groupArg2 = (oper.getGrouping() == InfixOperator.LEFT_ASSOCIATIVE
          && (arg2.head().equals(list.head()) || isInfixOfPrecedence(arg2, oper.getPrecedence())))
          || isNestedSameOperator(list, arg2, oper)
          // an implication on the right of an implication keeps its parentheses:
          // Implies(a, Implies(b, c)) is a\[Implies](b\[Implies]c)
          || (list.isAST(S.Implies, 3) && arg2.isAST(S.Implies, 3))
          // a - (Complex(1,2)), a - (Complex(0.0,2.0)): no complex number with a real part, which
          // is not an exact zero, directly after the minus
          || (isSubtract && numberObject.isPresent()
              && (arg2.isComplexNumeric() || isComplexWithRealPart(arg2)));
      if (groupArg2) {
        append(buf, "(");
      }
      if (isOr && arg2.isAnd()) {
        append(buf, "(");
      }
      if (numberObject.isPresent()) {
        // a - Rational(5,2), a - Complex(0,2): the number object is written in its long form
        convertAST(buf, (IAST) numberObject);
      } else if (isSubtract && arg2.isTimes() && arg2.first().isComplex()
          && arg2.first().isNegativeImaginaryUnit()) {
        // a - (-I)*b: the factor -I keeps its parentheses
        append(buf, "(-I)*");
        convert(buf, ((IAST) arg2).rest().oneIdentity1(), Precedence.TIMES, false);
      } else if (isSubtract && !groupArg2 && !fInputForm) {
        // a second minus is separated from the first one: a- -b, not the decrement a--b
        StringBuilder subtrahend = new StringBuilder();
        convert(subtrahend, arg2, oper.getPrecedence(), false);
        if (subtrahend.length() > 0 && subtrahend.charAt(0) == '-') {
          buf.append(' ');
          fColumnCounter++;
        }
        buf.append(subtrahend);
      } else {
        convert(buf, arg2, oper.getPrecedence(), false);
      }
      if (isOr && arg2.isAnd()) {
        append(buf, ")");
      }
      if (groupArg2) {
        append(buf, ")");
      }

      if (oper.getPrecedence() < precedence) {
        append(buf, ")");
      }
      return;
    }

    if (oper.getPrecedence() < precedence) {
      append(buf, "(");
    }
    for (int i = 1; i < list.size(); i++) {
      if (i > 1) {
        appendUnicodeMapped(buf, operatorString);
      }
      final IExpr arg = list.get(i);
      final boolean group = (isOr && arg.isAnd()) || isNestedSameOperator(list, arg, oper);
      if (group) {
        append(buf, "(");
      }
      convert(buf, arg, oper.getPrecedence(), false);
      if (group) {
        append(buf, ")");
      }
    }
    if (oper.getPrecedence() < precedence) {
      append(buf, ")");
    }
  }

  /**
   * The long form <code>Rational(n, d)</code> or <code>Complex(re, im)</code> of a fraction or a
   * complex number, which is written so on the right of a binary minus and as the numerator of a
   * quotient. The exact imaginary units <code>I</code> and <code>-I</code> keep their short form.
   *
   * @return {@link F#NIL} for any other expression
   */
  private static IExpr numberObjectLongForm(IExpr expr) {
    if (expr.isFraction()) {
      final IRational fraction = (IRational) expr;
      return F.binaryAST2(S.Rational, fraction.numerator(), fraction.denominator());
    }
    if (expr.isComplex() && (expr.isImaginaryUnit() || expr.isNegativeImaginaryUnit())) {
      return F.NIL;
    }
    if (expr.isComplex() || expr.isComplexNumeric()) {
      final INumber number = (INumber) expr;
      return F.binaryAST2(S.Complex, number.re(), number.im());
    }
    return F.NIL;
  }

  /** Whether <code>expr</code> is a negative integer or a negative real number, no fraction. */
  private static boolean isNegativeIntegerOrReal(IExpr expr) {
    return expr.isReal() && !expr.isFraction() && expr.isNegative();
  }

  /**
   * Whether <code>arg</code> prints as an infix operator of precedence <code>precedence</code>. On
   * the right of a left associative operator it needs parentheses: <code>a - (b + c)</code>.
   */
  private static boolean isInfixOfPrecedence(IExpr arg, int precedence) {
    if (arg.isAST() && arg.argSize() >= 2 && arg.head().isSymbol()) {
      final Operator operator = getOperator((ISymbol) arg.head(), arg.argSize());
      return operator instanceof InfixOperator && operator.getPrecedence() == precedence;
    }
    return false;
  }

  /**
   * Whether <code>arg</code> has the head of <code>list</code> or another binary operator of the
   * same precedence: <code>(a := b) = c</code> reads back differently without parentheses.
   */
  private static boolean isSameLevelOperator(IAST list, IExpr arg, InfixOperator oper) {
    if (arg.head().equals(list.head())) {
      return true;
    }
    if (arg.isAST2() && arg.head().isSymbol()) {
      final Operator operator = getOperator((ISymbol) arg.head(), 2);
      return operator instanceof InfixOperator && operator.getPrecedence() == oper.getPrecedence();
    }
    return false;
  }

  /**
   * Whether <code>arg</code> of the n-ary operator expression <code>list</code> has the same
   * operator. Written without parentheses it would read back as one flat expression, for example
   * <code>Dot(a, Dot(b, c))</code> as <code>a.b.c</code>.
   */
  private static boolean isNestedSameOperator(IAST list, IExpr arg, InfixOperator oper) {
    return oper.getGrouping() == InfixOperator.NONE && arg.isAST() && arg.argSize() >= 2
        && arg.head().equals(list.head());
  }

  private void appendUnicodeMapped(final Appendable buf, String operatorString) throws IOException {
    operatorString = Characters.mapWLUnicodeToEquivalent(operatorString);
    append(buf, operatorString);
  }

  public void convertPrefixOperator(final Appendable buf, final IAST list,
      final PrefixOperator oper, final int precedence) throws IOException {
    if (oper.getPrecedence() <= precedence) {
      append(buf, "(");
    }
    final String operatorString = oper.getOperatorString();
    append(buf, operatorString);
    IExpr operand = list.arg1();
    if (operand.isAST1() && operand.head().equals(list.head()) && operatorString.length() == 1
        && operatorString.charAt(0) > 127) {
      // a repeated prefix operator like ⊗⊗p needs no parentheses; ASCII operators such as - or !
      // would scan as another operator when doubled
      convertPrefixOperator(buf, (IAST) operand, oper, Integer.MIN_VALUE);
    } else {
      convert(buf, operand, oper.getPrecedence(), false);
    }
    if (oper.getPrecedence() <= precedence) {
      append(buf, ")");
    }
  }

  public void convertPostfixOperator(final Appendable buf, final IAST list,
      final PostfixOperator oper, final int precedence) throws IOException {
    if (oper.getPrecedence() <= precedence) {
      append(buf, "(");
    }
    final String operatorString = oper.getOperatorString();
    if (operatorString.startsWith(".")) {
      // _.. would read as the optional blank _. followed by a dot: _ .. and _Integer.. instead
      StringBuilder operand = new StringBuilder();
      convert(operand, list.arg1(), oper.getPrecedence(), false);
      // the columns of the operand are counted by its conversion
      buf.append(operand);
      if (operand.length() > 0 && operand.charAt(operand.length() - 1) == '_') {
        append(buf, " ");
      }
    } else {
      convert(buf, list.arg1(), oper.getPrecedence(), false);
    }
    append(buf, operatorString);
    if (oper.getPrecedence() <= precedence) {
      append(buf, ")");
    }
  }

  public String toString(final IExpr o, boolean useSignificantFigures) {
    reset(useSignificantFigures);
    StringBuilder buf = new StringBuilder();
    try {
      convert(buf, o, Integer.MIN_VALUE, false);
    } catch (IOException e) {
    }
    return buf.toString();
  }

  public String toString(final IExpr o) {
    reset(false);
    StringBuilder buf = new StringBuilder();
    try {
      convert(buf, o, Integer.MIN_VALUE, false);
    } catch (IOException e) {
    }
    return buf.toString();
  }

  public boolean convert(final Appendable buf, final IExpr o) {
    try {
      convert(buf, o, Integer.MIN_VALUE, false);
      if (buf instanceof CharSequence) {
        if (((CharSequence) buf).length() >= Config.MAX_OUTPUT_SIZE) {
          return false;
        }
      }
      return true;
    } catch (IOException | RuntimeException | OutOfMemoryError rex) {
      // rex.printStackTrace();
    }
    return false;
  }

  private void convertNumber(final Appendable buf, final INumber o, final int precedence,
      boolean caller) throws IOException {
    if (o instanceof INum) {
      convertDouble(buf, (INum) o, precedence, caller);
    } else if (o instanceof IComplexNum) {
      convertDoubleComplex(buf, (IComplexNum) o, precedence, caller);
    } else if (o instanceof IInteger) {
      convertInteger(buf, (IInteger) o, precedence, caller);
    } else if (o instanceof IFraction) {
      convertFraction(buf, (IFraction) o, precedence, caller);
    } else if (o instanceof IComplex) {
      convertComplex(buf, (IComplex) o, precedence, caller);
    } else {
    }
  }

  private void convert(final Appendable buf, final IExpr o, final int precedence, boolean isASTHead)
      throws IOException {
    if (o instanceof IAST) {
      final IAST list = (IAST) o;
      if (list.isNIL()) {
        append(buf, "NIL");
        return;
      }
      if (o.isQuantity()) {
        convertQuantityData(buf, (IAST) o, precedence);
        return;
      }
      if (o.isAST(S.QuantityArray, 3) || o.isAST(S.QuantityDistribution, 3)) {
        // the unit argument keeps its quotes so the output re-parses
        buf.append(o.head().toString());
        buf.append(ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS ? '(' : '[');
        convert(buf, ((IAST) o).arg1());
        buf.append(',');
        convertUnitExpr(buf, ((IAST) o).arg2());
        buf.append(ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS ? ')' : ']');
        return;
      }
      if (o.isDataset()) {
        // TODO improve output
        buf.append(o.toString());
        return;
      } else if (o.isAssociation()) {
        convertAssociation(buf, (IAssociation) o);
        return;
      } else if (o.isAST(S.Association, 1)) {
        buf.append("<||>");
        return;
      } else if (o.isAST(S.Association) && ((IAST) o).forAll(x -> x.isRuleAST())) {
        // an association whose rules aren't evaluated
        append(buf, "<|");
        final IAST rules = (IAST) o;
        for (int i = 1; i < rules.size(); i++) {
          if (i > 1) {
            append(buf, ",");
          }
          convert(buf, rules.get(i), Integer.MIN_VALUE, false);
        }
        append(buf, "|>");
        return;
      }

      IExpr header = list.head();
      if (!header.isSymbol()) {
        // print expressions like: f(#1, y)& [x]

        IAST[] derivStruct = list.isDerivativeAST1();
        if (derivStruct != null) {
          IAST a1Head = derivStruct[0];
          IAST headAST = derivStruct[1];
          if (a1Head.isAST1() && a1Head.arg1().isInteger() && headAST.isAST1()
              && (headAST.arg1().isSymbol() || headAST.arg1().isAST()) && derivStruct[2] != null) {
            try {
              int n = ((IInteger) a1Head.arg1()).toInt();
              if (n == 1 || n == 2) {
                IExpr symbolOrAST = headAST.arg1();
                // (a+b)'[x]: the prime binds tighter than an operator of the base
                convert(buf, symbolOrAST, Precedence.DERIVATIVE, false);
                if (n == 1) {
                  append(buf, "'");
                } else if (n == 2) {
                  append(buf, "''");
                }
                convertArgs(buf, symbolOrAST, list);
                return;
              }
            } catch (ArithmeticException ae) {

            }
          }
        }

        // a negative, fractional or complex number as head is parenthesized: (-2)[a], (1/2)[a]
        convert(buf, header, header.isNumber() ? HEAD_PRECEDENCE : Integer.MIN_VALUE, true);
        // An interpolating function already prints as a call - InterpolatingFunction({{0.,1.}},<>)
        // - so applying it reads better in the same syntax as the rest of the output. Other
        // non-symbol heads keep the brackets, which is also what tells a reader that
        // f(#1,y)&[x] applies a pure function rather than multiplying by one. Neither form can be
        // read back: in the relaxed syntax `expr(x)` parses as a product and `expr[x]` as a part,
        // so the choice is about which is clearer, not about round tripping.
        final boolean relaxedApplication = fRelaxedSyntax //
            && (header instanceof InterpolatingFunctionExpr //
                || header.isDateOrTimeObject());
        // avoid fast StackOverflow
        append(buf, relaxedApplication ? "(" : "[");
        for (int i = 1; i < list.size(); i++) {
          convert(buf, list.get(i), Integer.MIN_VALUE, false);
          if (i < list.argSize()) {
            append(buf, ",");
          }
        }
        append(buf, relaxedApplication ? ")" : "]");
        return;
      }
      if (header.isSymbol()) {
        ISymbol head = (ISymbol) header;
        int functionID = head.ordinal();
        if (functionID > ID.UNKNOWN) {
          switch (functionID) {
            case ID.TagSet:
            case ID.TagSetDelayed:
              // f /: lhs = rhs - the tag and the left side are one operator, the assignment another
              if (list.isAST3()) {
                final boolean parens = precedence > Precedence.TAGSET;
                if (parens) {
                  append(buf, "(");
                }
                convert(buf, list.arg1(), Precedence.TAGSET + 1, false);
                append(buf, "/:");
                convert(buf, list.arg2(), Precedence.TAGSET + 1, false);
                append(buf, list.isAST(S.TagSet) ? "=" : ":=");
                convert(buf, list.arg3(), Precedence.TAGSET, false);
                if (parens) {
                  append(buf, ")");
                }
                return;
              }
              // TagSet(a, b, c, d) has no operator form
              convertAST(buf, list);
              return;
            case ID.TwoWayRule:
            case ID.UndirectedEdge:
              if (list.isAST2()) {
                if (Precedence.TWOWAYRULE < precedence) {
                  append(buf, "(");
                }
                // the operator groups to the right: (a<->b)<->c and a<->(b->c) keep their
                // parentheses, a<->b<->c needs none
                convert(buf, list.arg1(), Precedence.TWOWAYRULE + 1, false);
                buf.append("<->");
                convert(buf, list.arg2(), Precedence.TWOWAYRULE, false);
                if (Precedence.TWOWAYRULE < precedence) {
                  append(buf, ")");
                }
                return;
              }
              break;
            case ID.DirectedEdge:
              if (list.isAST2()) {
                if (Precedence.RULE < precedence) {
                  append(buf, "(");
                }
                // printed like a rule, the operator groups to the right: (a->b)->c and
                // (a:>b)->c keep their parentheses
                convert(buf, list.arg1(), Precedence.RULE + 1, false);
                buf.append("->");
                convert(buf, list.arg2(), Precedence.RULE, false);
                if (Precedence.RULE < precedence) {
                  append(buf, ")");
                }
                return;
              }
              break;
          }
        }

        final Operator operator = getOperator(head, list.argSize());
        if (operator != null) {
          if (operator instanceof PostfixOperator) {
            if (list.isAST1()) {
              convertPostfixOperator(buf, list, (PostfixOperator) operator, precedence);
              return;
            }
          } else {
            if (convertOperator(operator, list, buf, isASTHead ? Integer.MAX_VALUE : precedence,
                head)) {
              return;
            }
          }
        }

        if (functionID > ID.UNKNOWN) {
          switch (functionID) {
            case ID.Inequality:
              // inside an operator the input form is the function, 2*Inequality(a,Less,b,Less,c)
              if (list.size() > 3 && !(fInputForm && Precedence.EQUAL < precedence)
                  && convertInequality(buf, list, precedence)) {
                return;
              }
              break;
            // case ID.Quantity:
            // // if (head.equals(F.SeriesData) && (list.size() == 7)) {
            // if (list instanceof IQuantity) {
            // if (convertQuantityData(buf, (IQuantity) list, precedence)) {
            // return;
            // }
            // }
            // break;
            case ID.SeriesData:
              // if (head.equals(F.SeriesData) && (list.size() == 7)) {
              if (list instanceof ASTSeriesData) {
                if (convertSeriesData(buf, (ASTSeriesData) list, precedence)) {
                  return;
                }
              }
              break;
            case ID.Parenthesis:
              convertArgs(buf, S.Parenthesis, list);
              return;
            case ID.List:
              convertList(buf, list, false);
              return;
            case ID.MatrixForm:
              if (list.isASTOrAssociation() && list.size() > 1) {
                // see also MatrixForm in MathML or TeX format for "graphical representation".
                IExpr normal = list.arg1().normal(false);
                if (normal.isList()) { // && normal.isMatrix() != null) {
                  IntList dims = LinearAlgebraUtil.dimensions((IAST) normal, S.List);
                  convertList(buf, (IAST) normal, dims.size() >= 2);
                  return;
                }
                convert(buf, normal, Integer.MIN_VALUE, false);
                return;
              }
              break;
            case ID.Graphics:
            case ID.Graphics3D:
            case ID.Sound:
              if (fGraphicsPlaceholder && !fInputForm) {
                // a picture or a sound has no text representation - OutputForm shows a
                // placeholder, while InputForm still writes the whole expression so that it can be
                // read back
                append(buf, functionID == ID.Graphics3D ? "-Graphics3D-"
                    : functionID == ID.Sound ? "-Sound-" : "-Graphics-");
                return;
              }
              break;
            case ID.StringSkeleton:
            case ID.Skeleton:
              if (!fInputForm && list.isAST1()) {
                // a run of elements Short left out
                append(buf, "<<");
                convert(buf, list.arg1(), Integer.MIN_VALUE, false);
                append(buf, ">>");
                return;
              }
              break;
            case ID.Short:
              if (!fInputForm && convertShort(buf, list, precedence)) {
                return;
              }
              break;
            case ID.Infix:
            case ID.Prefix:
            case ID.Postfix:
              if (!fInputForm && convertOperatorForm(buf, list, precedence)) {
                return;
              }
              break;
            case ID.Style:
              if (!fInputForm && list.size() > 1) {
                // Style only changes how an expression looks, so OutputForm shows the expression
                convert(buf, list.arg1(), precedence, false);
                return;
              }
              break;
            case ID.Row:
              if (!fInputForm && list.argSize() >= 1 && list.arg1().isList()) {
                // Row places its elements side by side, with an optional separator; style options
                // at the end don't change the text
                int args = list.argSize();
                while (args > 1 && list.get(args).isRuleAST()) {
                  args--;
                }
                if (args <= 2) {
                  IAST row = (IAST) list.arg1();
                  for (int i = 1; i < row.size(); i++) {
                    if (i > 1 && args == 2) {
                      convert(buf, list.arg2(), Integer.MIN_VALUE, false);
                    }
                    convert(buf, row.get(i), Integer.MIN_VALUE, false);
                  }
                  return;
                }
              }
              break;
            case ID.TableForm:
              if (list.size() > 1) {
                convertTableForm(buf, list);
                return;
              }
              break;
            case ID.AngleBracket:
            case ID.ColumnForm:
            case ID.PercentForm:
            case ID.Shallow:
              if (!fInputForm && convertDisplayWrapper(buf, list, precedence)) {
                return;
              }
              break;
            case ID.TraceForm:
              if (StepsTree.isTraceForm(list)) {
                convertTraceForm(buf, list);
                return;
              }
              break;
            case ID.AccountingForm:
            case ID.DecimalForm:
            case ID.EngineeringForm:
            case ID.NumberForm:
            case ID.PaddedForm:
            case ID.ScientificForm:
              if (list.size() > 1 && !fInputForm) {
                // InputForm keeps the wrapper, so that it can be read back
                convertNumberForm(buf, list, precedence);
                return;
              }
              break;
            case ID.Out:
              if (list.isAST1() && list.arg1().isInteger()) {
                int lineNumber = list.arg1().toIntDefault();
                if (lineNumber == -1) {
                  buf.append("%");
                  return;
                } else if (lineNumber == -2) {
                  buf.append("%%");
                  return;
                }
              }
              break;
            case ID.Part:
              // Part[x] without indices prints as x[[]]
              if (list.size() >= 2) {
                convertPart(buf, list);
                return;
              }
              break;
            case ID.PrecedenceForm:
              if (list.size() == 3) {
                convertPrecedenceForm(buf, list, precedence);
                return;
              }
              break;
            case ID.Slot:
            case ID.SlotSequence:
              if (convertSlot(buf, list)) {
                return;
              }
              break;
            case ID.TeXForm:
              // in a held expression, TeXForm(x) is evaluated to a string otherwise
              if (list.isAST1() && !fInputForm) {
                final StringBuilderWriter tex = new StringBuilderWriter();
                new TeXUtilities(EvalEngine.get(), fRelaxedSyntax).toTeX(list.arg1(), tex, false);
                append(buf, tex.toString());
                return;
              }
              break;
            case ID.CForm:
            case ID.FortranForm:
              // the display wrapper shows the C or Fortran text; InputForm keeps the wrapper
              if (list.isAST1() && !fInputForm) {
                append(buf, list.isAST(S.CForm) ? CodeFormPrinter.cForm(list.arg1())
                    : CodeFormPrinter.fortranForm(list.arg1()));
                return;
              }
              break;
            case ID.Defer:
            case ID.HoldForm:
            case ID.HoldCompleteForm:
            case ID.Hold:
            case ID.HoldComplete:
              // the arguments of a held expression keep the nesting of their sums and products
              fHeldDepth++;
              try {
                // InputForm shows HoldForm(...), so it reads back held
                if (list.isAST1()
                    && (list.isAST(S.Defer) || list.isAST(S.HoldForm)
                        || list.isAST(S.HoldCompleteForm))
                    && !(fInputForm && (list.isAST(S.HoldForm) || list.isAST(S.HoldCompleteForm)))) {
                  convert(buf, list.arg1(), Integer.MIN_VALUE, false);
                } else {
                  convertAST(buf, list);
                }
              } finally {
                fHeldDepth--;
              }
              return;
            case ID.DirectedInfinity:
              if (list.isDirectedInfinity()) { // head.equals(F.DirectedInfinity))
                if (list.isAST0()) {
                  append(buf, "ComplexInfinity");
                  return;
                }
                // InputForm writes Infinity, -Infinity, I*Infinity and -I*Infinity only for an exact
                // direction: they read back as DirectedInfinity(1), ... and an inexact direction such
                // as 1.0+2.4*10^-73*I is only close to these
                if (list.isAST1() && !(fInputForm && list.arg1().isInexactNumber())) {
                  IExpr arg1 = list.arg1();
                  if (arg1.isOne()) {
                    append(buf, "Infinity");
                    return;
                  } else if (arg1.isMinusOne()) {
                    if (Precedence.PLUS < precedence) {
                      append(buf, "(");
                    }
                    append(buf, "-Infinity");
                    if (Precedence.PLUS < precedence) {
                      append(buf, ")");
                    }
                    return;
                  } else if (arg1.isImaginaryUnit()) {
                    append(buf, "I*Infinity");
                    return;
                  } else if (arg1.isNegativeImaginaryUnit()) {
                    append(buf, "-I*Infinity");
                    return;
                  }
                }
              }
              break;
            case ID.Optional:
              if (list.isAST2() && (list.arg1().isBlank() || list.arg1().isPattern())) {
                // p:v binds weaker than every operator a pattern is an operand of: (_:1)|2
                final boolean parenthesize = fInputForm && OPTIONAL_PRECEDENCE < precedence;
                if (parenthesize) {
                  append(buf, "(");
                }
                convert(buf, list.arg1(), Integer.MIN_VALUE, false);
                buf.append(":");
                convert(buf, list.arg2(), Integer.MIN_VALUE, false);
                if (parenthesize) {
                  append(buf, ")");
                }
                return;
              }
              break;
            case ID.Complex:
              if (list.isAST2()) {
                // used for visual comparison of steps
                boolean isZeroRealPart = list.arg1().isZero();
                final int prec = isZeroRealPart ? Precedence.TIMES : Precedence.PLUS;
                if (prec < precedence) {
                  append(buf, "(");
                }
                if (isZeroRealPart) {
                  buf.append("I*");
                  convert(buf, list.arg2(), Precedence.TIMES, false);
                } else {
                  convert(buf, list.arg1(), Precedence.PLUS, false);
                  buf.append("+I*");
                  convert(buf, list.arg2(), Precedence.TIMES, false);
                }
                if (prec < precedence) {
                  append(buf, ")");
                }
                return;
              }
              break;
            case ID.Rational:
              if (list.isAST2() && list.arg1().isInteger() && list.arg2().isInteger()) {
                // used for visual comparison of steps; Rational(a, b*c) of other arguments is no
                // number and is written as the call
                IExpr numerator = list.arg1();
                final boolean isNegative = numerator.isNegative();
                final int prec = isNegative ? Precedence.PLUS : Precedence.TIMES;
                if (prec < precedence) {
                  append(buf, "(");
                }
                convert(buf, list.arg1(), Precedence.DIVIDE, false);
                buf.append("/");
                convert(buf, list.arg2(), Precedence.DIVIDE, false);
                if (prec < precedence) {
                  append(buf, ")");
                }
                return;
              }
              break;
          }
        } else {
          if (list instanceof ASTRealVector || list instanceof ASTRealMatrix) {
            convertList(buf, list, false);
            return;
          }
        }
      }

      convertAST(buf, list);
    } else if (o instanceof IReal) {
      convertNumber(buf, (IReal) o, precedence, NO_PLUS_CALL);
    } else if (o instanceof IComplexNum) {
      convertDoubleComplex(buf, (IComplexNum) o, precedence, NO_PLUS_CALL);
    } else if (o instanceof IComplex) {
      convertComplex(buf, (IComplex) o, precedence, NO_PLUS_CALL);
    } else if (o instanceof ISymbol) {
      convertSymbol(buf, (ISymbol) o);
    } else if (o instanceof RepeatedPattern) {
      // p.. and p... are postfix operators, whose operand is parenthesized by its precedence:
      // (a->b).., (x_)..
      convert(buf, ((RepeatedPattern) o).toFullFormAST(), precedence, false);
    } else if (o instanceof IPatternObject) {
      // a named pattern x_ or x:p and a pattern with a default _. are operators themselves, which
      // bind weaker than the operators they are an operand of: 2*(a_), (x_)|(y_), (_.)+1
      final IPatternObject patternObject = (IPatternObject) o;
      final boolean parenthesize = fInputForm
          && (patternObject.getSymbol() != null ? Precedence.PATTERN < precedence
              : patternObject.isPatternDefault() && OPTIONAL_PRECEDENCE < precedence);
      if (parenthesize) {
        append(buf, "(");
      }
      convertPattern(buf, (IPatternObject) o);
      if (parenthesize) {
        append(buf, ")");
      }
    } else if (o.isQuantity()) {
      convertQuantityData(buf, (IAST) o, precedence);
    } else if (o.isDateOrTimeObject()) {
      // date and time objects are printed as DateObject(...) / TimeObject(...) expressions, so that
      // the numerical components use the same number formatting as everywhere else
      IAST fullForm = ((DataExpr) o).fullForm();
      if (fullForm.isPresent()) {
        convert(buf, fullForm);
        return;
      }
      convertString(buf, o.toString());
    } else {
      // includes (o instanceof IStringX)
      if (fInputForm && (o instanceof DataExpr)) {
        IAST fullForm = ((DataExpr) o).fullForm();
        if (fullForm.isPresent()) {
          convert(buf, fullForm);
          return;
        }
      }

      convertString(buf, o.toString());
    }
  }

  private void convertAssociation(final Appendable buf, final IAssociation association)
      throws IOException {
    append(buf, "<|");
    final int size = association.size();
    if (size > 1) {
      convert(buf, association.getRule(1), Integer.MIN_VALUE, false);
    }
    for (int i = 2; i < size; i++) {
      append(buf, ",");
      convert(buf, association.getRule(i), Integer.MIN_VALUE, false);
    }
    append(buf, "|>");
  }

  private boolean convertInequality(final Appendable buf, final IAST inequality,
      final int precedence) throws IOException {
    if (inequality.size() < 4 || (inequality.size() & 1) != 0) {
      // only an odd number of at least 3 arguments is an operator chain
      return false;
    }
    StringBuilder tempBuffer = new StringBuilder();
    if (Precedence.EQUAL < precedence) {
      append(tempBuffer, "(");
    }
    final int listSize = inequality.size();
    int i = 1;
    while (i < listSize) {
      convert(tempBuffer, inequality.get(i++), Integer.MIN_VALUE, false);
      if (i == listSize) {
        if (Precedence.EQUAL < precedence) {
          append(tempBuffer, ")");
        }
        buf.append(tempBuffer);
        return true;
      }
      IExpr head = inequality.get(i++);
      if (head.isBuiltInSymbol()) {
        int id = ((IBuiltInSymbol) head).ordinal();
        switch (id) {
          case ID.Equal:
            tempBuffer.append("==");
            break;
          case ID.Greater:
            tempBuffer.append(">");
            break;
          case ID.GreaterEqual:
            tempBuffer.append(">=");
            break;
          case ID.Less:
            tempBuffer.append("<");
            break;
          case ID.LessEqual:
            tempBuffer.append("<=");
            break;
          case ID.Unequal:
            tempBuffer.append("!=");
            break;
          default:
            return false;
        }
      } else {
        return false;
      }
    }
    if (Precedence.EQUAL < precedence) {
      append(tempBuffer, ")");
    }
    buf.append(tempBuffer);
    return true;
  }

  // CPD-OFF operator dispatch of form factories without a common base
  /**
   * <code>MessageName(f, "usage")</code> prints as <code>f::usage</code>: the parser reads the tags
   * after <code>::</code> as strings, so a tag with the syntax of a name is printed without quotes.
   *
   * @return <code>false</code> if a tag isn't such a string
   */
  private boolean convertMessageName(final Appendable buf, final IAST list,
      final InfixOperator oper, final int precedence) throws IOException {
    for (int i = 2; i < list.size(); i++) {
      if (!(list.get(i) instanceof IStringX) || !isMessageTagName(list.get(i).toString())) {
        return false;
      }
    }
    if (oper.getPrecedence() < precedence) {
      append(buf, "(");
    }
    convert(buf, list.arg1(), oper.getPrecedence(), false);
    for (int i = 2; i < list.size(); i++) {
      append(buf, "::");
      append(buf, list.get(i).toString());
    }
    if (oper.getPrecedence() < precedence) {
      append(buf, ")");
    }
    return true;
  }

  /** A letter or <code>$</code> followed by letters, digits or <code>$</code>. */
  private static boolean isMessageTagName(String tag) {
    if (tag.isEmpty()) {
      return false;
    }
    for (int i = 0; i < tag.length(); i++) {
      final char ch = tag.charAt(i);
      if (!(Character.isLetter(ch) || ch == '$' || (i > 0 && Character.isDigit(ch)))) {
        return false;
      }
    }
    return true;
  }

  private boolean convertOperator(final Operator operator, final IAST list, final Appendable buf,
      final int precedence, ISymbol head) throws IOException {
    if ((operator instanceof PrefixOperator) && (list.isAST1())) {
      convertPrefixOperator(buf, list, (PrefixOperator) operator, precedence);
      return true;
    }
    if ((operator instanceof InfixOperator) && (list.size() > 2)) {
      InfixOperator infixOperator = (InfixOperator) operator;
      if (head == S.Plus) {
        IAST plusAST = list;
        if (fPlusReversed) {
          plusAST = plusAST.reverse(F.NIL);
        }
        convertPlusOperator(buf, plusAST, infixOperator, precedence);
        return true;
      } else if (head == S.Times) {
        convertTimesFraction(buf, list, infixOperator, precedence, NO_PLUS_CALL);
        return true;
      } else if (list.isPower()) {
        convertPowerOperator(buf, list, infixOperator, precedence);
        return true;
      } else if (head == S.MessageName && convertMessageName(buf, list, infixOperator,
          precedence)) {
        return true;
      } else if (list.isAST(S.Apply)) {
        if (list.size() == 3) {
          convertInfixOperator(buf, list, ASTNodeFactory.APPLY_OPERATOR, precedence);
          return true;
        }
        if (list.size() == 4 && list.arg2().equals(F.CListC1)) {
          convertInfixOperator(buf, list, ASTNodeFactory.MAPAPPLY_OPERATOR, precedence);
          return true;
        }
        return false;
      } else if (list.size() != 3 && infixOperator.getGrouping() != InfixOperator.NONE) {
        return false;
      }
      convertInfixOperator(buf, list, (InfixOperator) operator, precedence);
      return true;
    }
    if ((operator instanceof PostfixOperator) && (list.isAST1())) {
      convertPostfixOperator(buf, list, (PostfixOperator) operator, precedence);
      return true;
    }
    return false;
  }

  /**
   * The operator form of a head, or <code>null</code> if it has none.
   *
   * <p>
   * A head can have several operators - Function is the postfix <code>&amp;</code> and the infix
   * <code>|-&gt;</code>, PlusMinus is a prefix and an infix <code>\u00b1</code> - so the choice
   * depends on the arity of the call being printed. The preferred reading is the prefix or postfix
   * one, which is what a one-argument call prints as. A call with more arguments upgrades to an
   * infix reading only when that reading is <em>spelled the same way</em>: PlusMinus's two readings
   * share <code>\u00b1</code>, so <code>PlusMinus(a,b)</code> prints as <code>a\u00b1b</code>,
   * while Function's readings are spelled <code>&amp;</code> and <code>|-&gt;</code>, so
   * <code>Function({x},body)</code> deliberately does <em>not</em> print as
   * <code>{x}|-&gt;body</code> - the caller falls back to the functional form, which is what the
   * test suite pins.
   *
   * <p>
   * The token-list search below additionally recovers an infix operator of a <em>different</em>
   * head sharing the winner's spelling (PreMinus's <code>-</code> finds Subtract). No printable
   * head is known to rely on that, but it is what the previous two-step lookup did, so it is kept.
   */
  public static Operator getOperator(ISymbol head, int argSize) {
    String headerStr = head.getSymbolName();
    if (!head.getContext().equals(Context.SYSTEM)) {
      // the operator of a name belongs to the System` built-in of that name: Internal`Square
      // doesn't print as the prefix operator of System`Square
      String key = ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS && headerStr.length() > 1
          ? headerStr.toLowerCase(Locale.ENGLISH)
          : headerStr;
      ISymbol systemSymbol = Context.SYSTEM.get(key);
      if (systemSymbol != null && systemSymbol != head) {
        return null;
      }
    }
    if (ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS && head.getContext().equals(Context.SYSTEM)) {
      String str = AST2Expr.PREDEFINED_SYMBOLS_MAP.get(headerStr);
      if (str != null) {
        headerStr = str;
      }
    }
    List<Operator> operators = ASTNodeFactory.MMA_STYLE_FACTORY.getOperatorsByHead(headerStr);
    if (operators == null || operators.isEmpty()) {
      return null;
    }
    Operator preferred = null;
    for (int i = 0; i < operators.size(); i++) {
      if (!(operators.get(i) instanceof InfixOperator)) {
        preferred = operators.get(i);
        break;
      }
    }
    if (preferred == null) {
      preferred = operators.get(0);
    }
    if (argSize > 1 && !(preferred instanceof InfixOperator)) {
      List<Operator> sameSpelling =
          ASTNodeFactory.MMA_STYLE_FACTORY.getOperatorList(preferred.getOperatorString());
      if (sameSpelling != null) {
        for (int i = 0; i < sameSpelling.size(); i++) {
          if (sameSpelling.get(i) instanceof InfixOperator) {
            return sameSpelling.get(i);
          }
        }
      }
    }
    return preferred;
  }
  // CPD-ON

  /**
   * Write a <code>Slot</code> or <code>SlotSequence</code> in its short form.
   *
   * @return <code>false</code> if it has no short form and must be printed as an ordinary function
   */
  public boolean convertSlot(final Appendable buf, final IAST list) throws IOException {
    String token = PureFunctions.slotToken(list);
    if (token == null) {
      return false;
    }
    append(buf, token);
    return true;
  }

  // CPD-OFF form factories without a common base for this conversion
  public void convertList(final Appendable buf, final IAST list, boolean isMatrix)
      throws IOException {
    if (list instanceof ASTRealVector) {
      try {
        RealVector vector = ((ASTRealVector) list).getRealVector();
        buf.append('{');
        int size = vector.getDimension();
        for (int i = 0; i < size; i++) {
          convertDouble(buf, vector.getEntry(i));
          if (i < size - 1) {
            buf.append(",");
          }
        }
        buf.append('}');
      } catch (IOException e) {
      }
      return;
    }
    if (list instanceof ASTRealMatrix) {
      try {
        RealMatrix matrix = ((ASTRealMatrix) list).getRealMatrix();
        buf.append('{');

        int rows = matrix.getRowDimension();
        int cols = matrix.getColumnDimension();
        for (int i = 0; i < rows; i++) {
          if (i != 0) {
            buf.append(" ");
          }
          buf.append("{");
          for (int j = 0; j < cols; j++) {
            convertDouble(buf, matrix.getEntry(i, j));
            if (j < cols - 1) {
              buf.append(",");
            }
          }
          buf.append('}');
          if (i < rows - 1) {
            buf.append(",");
            buf.append('\n');
          }
        }
        buf.append('}');
      } catch (IOException e) {
      }
      return;
    }
    if (list.hasFlag(Flag.IS_MATRIX) || isMatrix) {
      if (!fEmpty) {
        newLine(buf);
      }
    }
    append(buf, "{");
    final int listSize = list.size();
    if (listSize > 1) {
      convert(buf, list.arg1(), Integer.MIN_VALUE, false);
    }
    for (int i = 2; i < listSize; i++) {
      append(buf, ",");
      if (list.hasFlag(Flag.IS_MATRIX) || isMatrix) {
        newLine(buf);
        append(buf, ' ');
      }
      convert(buf, list.get(i), Integer.MIN_VALUE, false);
    }
    append(buf, "}");
  }
  // CPD-ON

  /**
   * This method will only be called if <code>list.isAST2()==true</code> and the head equals "Part".
   *
   * @param buf
   * @param list
   * @throws IOException
   */
  public void convertPart(final Appendable buf, final IAST list) throws IOException {
    IExpr arg1 = list.arg1();

    boolean parentheses = false;
    if (arg1.isASTOrAssociation()) {
      final Operator operator = getOperator(arg1.topHead(), arg1.argSize());
      if (operator != null) {
        parentheses = true;
      }
    } else if (!arg1.isSymbol()) {
      parentheses = true;
    }
    if (parentheses) {
      append(buf, "(");
    }
    convert(buf, arg1, Integer.MIN_VALUE, false);
    if (parentheses) {
      append(buf, ")");
    }
    append(buf, "[[");
    for (int i = 2; i < list.size(); i++) {
      convert(buf, list.get(i), Integer.MIN_VALUE, false);
      if (i < list.argSize()) {
        append(buf, ",");
      }
    }
    append(buf, "]]");
  }

  public void convertPrecedenceForm(final Appendable buf, final IAST list, int precedence)
      throws IOException {
    final IExpr arg1 = list.arg1();
    final int formPrecedence = list.arg2().toIntDefault();
    if (formPrecedence > 0 && precedence >= formPrecedence) {
      append(buf, "(");
      convert(buf, arg1, Integer.MIN_VALUE, false);
      append(buf, ")");
    } else {
      convert(buf, arg1, precedence, false);
    }
  }

  /**
   * Convert a <code>SeriesData(...)</code> expression.
   *
   * @param buf
   * @param seriesData <code>SeriesData[x, x0, list, nmin, nmax, den]</code> expression
   * @param precedence the precedence of the parent expression
   * @return <code>true</code> if the conversion was successful
   * @throws IOException
   */
  public boolean convertSeriesData(final Appendable buf, final ASTSeriesData seriesData,
      final int precedence) throws IOException {
    if (fInputForm) {
      IAST series = seriesData.toSeriesData();
      append(buf, series.toString());
      return true;
    }
    StringBuilder tempBuffer = new StringBuilder();
    if (Precedence.PLUS < precedence) {
      append(tempBuffer, "(");
    }

    try {
      IExpr plusArg;
      // SeriesData[x, x0, list, nmin, nmax, den]
      IExpr expansionVariable = seriesData.expansionVariable();
      IExpr expansionPoint = seriesData.expansionPoint();
      int minExponent = seriesData.minExponent();
      int exponentBound = seriesData.exponentBound();
      int truncateOrder = seriesData.truncateOrder();
      long puiseuxDenominator = seriesData.puiseuxDenominator();
      IExpr base;
      if (expansionPoint.isDirectedInfinity()) {
        // For expansions at Infinity or -Infinity, the base is always 1/x
        base = F.Power(expansionVariable, F.CN1);
      } else if (expansionPoint.isZero()) {
        base = expansionVariable;
      } else {
        base = F.Subtract(expansionVariable, expansionPoint);
      }
      boolean call = NO_PLUS_CALL;
      if (exponentBound > minExponent) {
        INumber exp = F.QQ(minExponent, puiseuxDenominator).normalize();
        IExpr pow = base.power(exp);
        call = convertSeriesDataArg(tempBuffer, seriesData.coefficient(minExponent), pow, call);
        for (int i = minExponent + 1; i < exponentBound; i++) {
          exp = F.QQ(i, puiseuxDenominator).normalize();
          pow = base.power(exp);
          call = convertSeriesDataArg(tempBuffer, seriesData.coefficient(i), pow, call);
        }
      }
      INumber order = F.QQ(truncateOrder, puiseuxDenominator).normalize();
      if (order.isNegative() || !order.isInteger()) {
        // O(x)^(-2) and O(x)^(1/2), not 1/O(x)^2 and Sqrt(O(x)) as the powers print
        if (call == PLUS_CALL) {
          append(tempBuffer, "+");
        }
        convert(tempBuffer, F.O(base), Precedence.POWER, false);
        append(tempBuffer, "^(");
        convert(tempBuffer, order, Precedence.NO_PRECEDENCE, false);
        append(tempBuffer, ")");
        call = PLUS_CALL;
        plusArg = F.C0;
      } else {
        plusArg = F.Power(F.O(base), order);
      }
      if (!plusArg.isZero()) {
        convertPlusArgument(tempBuffer, plusArg, call);
        call = PLUS_CALL;
      }
    } catch (Exception ex) {
      Errors.rethrowsInterruptException(ex);
      return false;
    }
    if (Precedence.PLUS < precedence) {
      append(tempBuffer, ")");
    }
    buf.append(tempBuffer);
    return true;
  }

  public boolean convertQuantityData(final Appendable buf, final IAST quantity,
      final int precedence) throws IOException {
    if (fQuantityUnitNames && !fInputForm
        && org.matheclipse.core.units.Units.isKnownUnit(quantity.arg2())) {
      IExpr magnitude = quantity.arg1();
      // the two words bind like a product
      final boolean parenthesized = Precedence.TIMES <= precedence;
      if (parenthesized) {
        buf.append('(');
      }
      convert(buf, magnitude, magnitude.isReal() ? Integer.MIN_VALUE : Precedence.TIMES, false);
      buf.append(' ');
      buf.append(org.matheclipse.core.units.Units.renderUnit(quantity.arg2(),
          magnitude.isOne() || magnitude.isMinusOne() ? "SingularForm" : "LongForm"));
      if (parenthesized) {
        buf.append(')');
      }
      return true;
    }
    // by design the output of a quantity looks like the InputForm - Quantity(3,"Meters") - so
    // that unit strings keep their quotes and the output re-parses
    try {
      buf.append("Quantity");
      buf.append(ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS ? '(' : '[');
      convert(buf, quantity.arg1());
      buf.append(',');
      convertUnitExpr(buf, quantity.arg2());
      buf.append(ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS ? ')' : ']');
    } catch (RuntimeException ex) {
      Errors.rethrowsInterruptException(ex);
      return false;
    }
    return true;
  }

  /** Prints a unit expression with explicitly quoted strings, so the output re-parses. */
  private void convertUnitExpr(final Appendable buf, final IExpr unit) throws IOException {
    if (unit.isString()) {
      buf.append('"');
      buf.append(unit.toString());
      buf.append('"');
      return;
    }
    if (unit.isAST(S.IndependentUnit, 2) && unit.first().isString()) {
      buf.append("IndependentUnit");
      buf.append(ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS ? '(' : '[');
      convertUnitExpr(buf, unit.first());
      buf.append(ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS ? ')' : ']');
      return;
    }
    if (unit.isList()) {
      IAST components = (IAST) unit;
      buf.append('{');
      for (int i = 1; i < components.size(); i++) {
        if (i > 1) {
          buf.append(',');
        }
        convertUnitExpr(buf, components.get(i));
      }
      buf.append('}');
      return;
    }
    if (unit.isAST(S.MixedUnit, 2) && unit.first().isList()) {
      IAST components = (IAST) unit.first();
      buf.append("MixedUnit");
      buf.append(ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS ? '(' : '[');
      buf.append('{');
      for (int i = 1; i < components.size(); i++) {
        if (i > 1) {
          buf.append(',');
        }
        convertUnitExpr(buf, components.get(i));
      }
      buf.append('}');
      buf.append(ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS ? ')' : ']');
      return;
    }
    if (unit.isPower()) {
      IExpr base = unit.base();
      IExpr exponent = unit.exponent();
      if (exponent.isNegative()) {
        // a lone reciprocal unit, e.g. Quantity(3, 1/"Seconds"); the Times case is handled by
        // convertUnitTimes
        IExpr positive = exponent.negate();
        buf.append("1/");
        convertUnitExpr(buf, positive.isOne() ? base : F.Power(base, positive));
        return;
      }
      if (base.isString()) {
        convertUnitExpr(buf, base);
      } else {
        buf.append('(');
        convertUnitExpr(buf, base);
        buf.append(')');
      }
      buf.append('^');
      if (exponent.isInteger() && !exponent.isNegative()) {
        convert(buf, exponent);
      } else {
        buf.append('(');
        convert(buf, exponent);
        buf.append(')');
      }
      return;
    }
    if (unit.isTimes()) {
      convertUnitTimes(buf, (IAST) unit);
      return;
    }
    convert(buf, unit);
  }

  /**
   * A product of units, with the negative powers collected into a denominator:
   * <code>"Kilograms"/("Meters"*"Seconds"^2)</code> rather than
   * <code>"Kilograms"*"Meters"^(-1)*"Seconds"^(-2)</code>. This is what the same expression prints
   * as outside a <code>Quantity</code>, and what {@code InputForm} makes of it.
   */
  private void convertUnitTimes(final Appendable buf, final IAST times) throws IOException {
    IASTAppendable numerator = F.ListAlloc(times.argSize());
    IASTAppendable denominator = F.ListAlloc(times.argSize());
    for (int i = 1; i < times.size(); i++) {
      IExpr factor = times.get(i);
      if (factor.isPower() && factor.exponent().isNegative()) {
        IExpr exponent = factor.exponent().negate();
        denominator.append(exponent.isOne() ? factor.base() : F.Power(factor.base(), exponent));
      } else {
        numerator.append(factor);
      }
    }
    if (denominator.isEmpty()) {
      convertUnitFactors(buf, numerator);
      return;
    }
    if (numerator.isEmpty()) {
      buf.append('1');
    } else {
      boolean parenthesize = numerator.argSize() > 1;
      if (parenthesize) {
        buf.append('(');
      }
      convertUnitFactors(buf, numerator);
      if (parenthesize) {
        buf.append(')');
      }
    }
    buf.append('/');
    boolean parenthesize = denominator.argSize() > 1;
    if (parenthesize) {
      buf.append('(');
    }
    convertUnitFactors(buf, denominator);
    if (parenthesize) {
      buf.append(')');
    }
  }

  /** The factors of one side of a unit product, joined by <code>*</code>. */
  private void convertUnitFactors(final Appendable buf, final IAST factors) throws IOException {
    for (int i = 1; i < factors.size(); i++) {
      if (i > 1) {
        buf.append('*');
      }
      IExpr factor = factors.get(i);
      if (factor.isString() || factor.isPower() || !factor.isAST()
          || factor.isAST(S.IndependentUnit, 2)) {
        convertUnitExpr(buf, factor);
      } else {
        buf.append('(');
        convertUnitExpr(buf, factor);
        buf.append(')');
      }
    }
  }

  /**
   * Convert a factor of a <code>SeriesData</code> object.
   *
   * @param buf
   * @param coefficient the coefficient expression of the factor
   * @param pow the power expression of the factor
   * @param call
   * @return the current call status
   * @throws IOException
   */
  private boolean convertSeriesDataArg(StringBuilder buf, IExpr coefficient, IExpr pow,
      boolean call) throws IOException {
    IExpr plusArg;
    if (coefficient.isZero()) {
      return call;
    }
    if (coefficient.isOne()) {
      if (pow.isPlus()) {
        if (call == PLUS_CALL) {
          append(buf, fInputForm ? " + " : "+");
        }
        append(buf, "(");
        convertPlusArgument(buf, pow, NO_PLUS_CALL);
        append(buf, ")");
        call = PLUS_CALL;
        return call;
      }
      plusArg = pow;
    } else {
      if (pow.isOne()) {
        if (coefficient.isPlus()) {
          // -b+c after a/x is printed as a/x-b+c
          final int column = fColumnCounter;
          final StringBuilder sum = new StringBuilder();
          convertPlusArgument(sum, coefficient, NO_PLUS_CALL);
          fColumnCounter = column;
          convertPlusArgument(buf, coefficient, sum.charAt(0) == '-' ? NO_PLUS_CALL : call);
          return PLUS_CALL;
        }
        plusArg = coefficient;
      } else {
        IASTAppendable times;
        if (coefficient.isTimes()) {
          IAST timesCoefficients = (IAST) coefficient;
          times = timesCoefficients.copyAppendable(1);
        } else {
          times = F.TimesAlloc(2);
          times.append(coefficient);
        }
        times.append(pow);
        plusArg = times;
      }
    }
    if (!plusArg.isZero()) {
      convertPlusArgument(buf, plusArg, call);
      call = PLUS_CALL;
    }
    return call;
  }

  /**
   * Write a function into the given <code>Appendable</code>.
   *
   * @param buf
   * @param function
   * @throws IOException
   */
  public void convertAST(final Appendable buf, final IAST function) throws IOException {
    IExpr head = function.head();
    convert(buf, head, Integer.MIN_VALUE, false);
    convertArgs(buf, head, function);
  }

  public void convertArgs(final Appendable buf, IExpr head, final IAST function)
      throws IOException {
    if (head.isAST()) {
      append(buf, "[");
    } else {
      append(buf, fRelaxedSyntax ? "(" : "[");
    }
    final int functionSize = function.size();
    if (functionSize > 1) {
      convert(buf, function.arg1(), Integer.MIN_VALUE, false);
    }
    for (int i = 2; i < functionSize; i++) {
      append(buf, ",");
      convert(buf, function.get(i), Integer.MIN_VALUE, false);
    }
    if (head.isAST()) {
      append(buf, "]");
    } else {
      append(buf, fRelaxedSyntax ? ")" : "]");
    }
  }

  /** this resets the columnCounter to offset 0 */
  private void newLine(Appendable buf) throws IOException {
    if (!fIgnoreNewLine) {
      append(buf, '\n');
    }
    fColumnCounter = 0;
    fEmpty = false;
  }

  protected void append(Appendable buf, String str) throws IOException {
    buf.append(str);
    fColumnCounter += str.length();
    fEmpty = false;
  }

  private void append(Appendable buf, char c) throws IOException {
    buf.append(c);
    fColumnCounter += 1;
    fEmpty = false;
  }

  /** @param ignoreNewLine The ignoreNewLine to set. */
  public void setIgnoreNewLine(final boolean ignoreNewLine) {
    fIgnoreNewLine = ignoreNewLine;
  }

  /**
   * If <code>true</code> print leading and trailing quotes in Symja strings
   *
   * @param inputForm
   */
  public void setInputForm(final boolean inputForm) {
    fInputForm = inputForm;
  }

  /**
   * If <code>true</code> print a {@link FormalSymbol} as its plain letter <code>k</code> in input
   * form too, instead of <code>\[FormalK]</code>.
   *
   * @param plainLetters
   */
  public void setFormalSymbolsAsPlainLetters(final boolean plainLetters) {
    fFormalSymbolsAsPlainLetters = plainLetters;
  }

  public void setSignificantFigures(int significantFigures) {
    fSignificantFigures = significantFigures;
  }

  public void setEmpty(final boolean empty) {
    fEmpty = empty;
  }

  /** @return Returns the columnCounter. */
  public int getColumnCounter() {
    return fColumnCounter;
  }

  public int getSignificantFigures() {
    return fSignificantFigures;
  }

  /** @param columnCounter The columnCounter to set. */
  public void setColumnCounter(final int columnCounter) {
    fColumnCounter = columnCounter;
  }
}
