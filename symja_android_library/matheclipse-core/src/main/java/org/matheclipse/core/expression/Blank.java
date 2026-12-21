package org.matheclipse.core.expression;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.RuleConfig;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.util.SourceCodeProperties;
import org.matheclipse.core.form.output.WolframFormFactory;
import org.matheclipse.core.generic.GenericPair;
import org.matheclipse.core.interfaces.EvalFlags;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IAtomicEvaluate;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IPattern;
import org.matheclipse.core.interfaces.IPatternObject;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.patternmatching.IPatternMap;
import org.matheclipse.core.patternmatching.IPatternMatcher;
import org.matheclipse.core.patternmatching.PatternMatcher;
import org.matheclipse.core.visit.IVisitor;
import org.matheclipse.core.visit.IVisitorBoolean;
import org.matheclipse.core.visit.IVisitorInt;
import org.matheclipse.core.visit.IVisitorLong;
import org.matheclipse.parser.client.ParserConfig;

/**
 * Represents the <b>Blank</b> pattern object ({@code _} or {@code _Head}), which matches any single
 * expression.
 * <p>
 * The {@code Blank} class is the foundational "wildcard" in Symja pattern matching. It corresponds
 * to the symbol {@code Blank[]}. Unlike {@link Pattern} (e.g., {@code x_}), a {@code Blank} does
 * not bind the matched expression to a symbol name; it simply asserts that an expression exists
 * (and optionally checks its head).
 * </p>
 *
 * <h3>1. Syntax and Forms</h3>
 * <ul>
 * <li><b>{@code _} (Blank):</b> Matches any single expression (e.g., {@code 1}, {@code x},
 * {@code Sin[y]}). It does <i>not</i> match a sequence of expressions (e.g., {@code 1, 2}).</li>
 * <li><b>{@code _Head} (Blank with HeadTest):</b> Matches any single expression whose head is
 * exactly {@code Head}. For example, {@code _Integer} matches {@code 5} but not {@code 5.0} (Real)
 * or {@code x} (Symbol).</li>
 * </ul>
 *
 * <h3>2. Usage in Rules</h3>
 * <p>
 * Blanks are commonly used as anonymous placeholders in transformation rules where the specific
 * value of the argument is irrelevant, only its presence or type matters.
 * </p>
 *
 * <h3>3. Examples</h3>
 *
 * <h4>Basic Matching</h4>
 * 
 * <pre>
 * // Define a rule f[_] := "Matched"
 * // Matches f[1], f[x], f[List[1,2]]
 * // Does NOT match f[1, 2] (use BlankSequence "__" for that)
 * ISymbol f = F.Dummy("f");
 * F.SetDelayed(F.unary(f, F.$b()), F.stringx("Matched"));
 * </pre>
 *
 * <h4>Type-Constrained Matching</h4>
 * 
 * <pre>
 * // Define g[_Integer] := "Integer"
 * // Matches g[42]
 * // Does NOT match g[3.14] or g[x]
 * ISymbol g = F.Dummy("g");
 * F.SetDelayed(F.unary(g, F.$b(S.Integer)), F.stringx("Integer"));
 * </pre>
 *
 * @see org.matheclipse.core.interfaces.IPattern
 * @see org.matheclipse.core.expression.Pattern
 * @see org.matheclipse.core.expression.PatternSequence
 */
public class Blank implements IPattern, IAtomicEvaluate {

  /** */
  private static final long serialVersionUID = 1306007999071682207L;

  protected static final Blank BLANK_PATTERN = new Blank();

  /** The expression which should check the head of the matched expression */
  protected final IExpr fHeadTest;

  /** Use the default value, if no matching expression was found */
  protected final boolean fDefault;

  protected Blank() {
    this(null);
  }

  protected Blank(final IExpr condition) {
    this(condition, false);
  }

  protected Blank(final IExpr condition, boolean def) {
    super();
    this.fHeadTest = condition;
    this.fDefault = def;
  }

  /**
   * A head test which is an expression is evaluated: <code>Blank(Head(x))</code> is the blank of
   * the head of <code>x</code>. Inside of <code>Hold</code> the pattern stays as it is.
   */
  @Override
  public @AllowNIL IExpr evaluate(EvalEngine engine) {
    if (fHeadTest != null && fHeadTest.isAST()) {
      IExpr headTest = engine.evaluateNIL(fHeadTest);
      if (headTest.isPresent()) {
        return withHeadTest(headTest);
      }
    }
    return F.NIL;
  }

  /**
   * This pattern with another head test.
   *
   * @return {@link F#NIL} for a subclass without such a copy
   */
  protected @AllowNIL IExpr withHeadTest(IExpr headTest) {
    return getClass() == Blank.class ? new Blank(headTest, fDefault) : F.NIL;
  }

  /** {@inheritDoc} */
  @Override
  public IExpr accept(IVisitor visitor) {
    return visitor.visit(this);
  }

  /** {@inheritDoc} */
  @Override
  public boolean accept(IVisitorBoolean visitor) {
    return visitor.visit(this);
  }

  /** {@inheritDoc} */
  @Override
  public int accept(IVisitorInt visitor) {
    return visitor.visit(this);
  }

  /** {@inheritDoc} */
  @Override
  public long accept(IVisitorLong visitor) {
    return visitor.visit(this);
  }

  @Override
  public int[] addPattern(List<GenericPair<IExpr, IPatternObject>> patternIndexMap) {
    IPatternMap.addPattern(patternIndexMap, this);
    int[] result = new int[2];
    if (isPatternDefault()) {
      // the ast contains a pattern with default value (i.e. "_." or
      // "_:")
      result[0] = EvalFlags.Mask.CONTAINS_DEFAULT_PATTERN;
      result[1] = RuleConfig.PRIORITY_BLANK_OPTIONAL;
    } else {
      // the ast contains a pattern without default value (i.e. "_")
      result[0] = EvalFlags.Mask.CONTAINS_PATTERN;
      result[1] = RuleConfig.PRIORITY_BLANK;
    }
    if (fHeadTest != null) {
      result[1] += RuleConfig.PRIORITY_BLANK_HEADTEST;
    }
    return result;
  }

  @Override
  public int compareTo(final IExpr expr) {
    if (expr instanceof Blank) {
      Blank blank = ((Blank) expr);
      if (fDefault != blank.fDefault) {
        return fDefault ? 1 : -1;
      }
      if (fHeadTest == null) {
        if (blank.fHeadTest != null) {
          return -1;
        }
      } else {
        if (blank.fHeadTest == null) {
          return 1;
        }
        return fHeadTest.compareTo(blank.fHeadTest);
      }
      return 0;
    }
    return IPattern.super.compareTo(expr);
  }

  @Override
  public IExpr copy() {
    return this;
  }

  @Override
  public boolean equals(final Object obj) {
    if (this == obj) {
      return true;
    }
    if (obj instanceof Blank) {
      if (hashCode() != obj.hashCode()) {
        return false;
      }
      Blank blank = (Blank) obj;
      if ((fHeadTest != null) && (blank.fHeadTest != null)) {
        return fHeadTest.equals(blank.fHeadTest);
      }
      return fHeadTest == blank.fHeadTest;
    }
    return false;
  }

  /**
   * Check if the two left-hand-side pattern expressions are equivalent. (i.e. <code>f[x_,y_]</code>
   * is equivalent to <code>f[a_,b_]</code> )
   *
   * @param patternObject
   * @param pm1
   * @param pm2
   * @return
   */
  @Override
  public boolean equivalent(final IPatternObject patternObject, final IPatternMap pm1,
      IPatternMap pm2) {
    if (this == patternObject) {
      return true;
    }
    if (patternObject instanceof Blank) {
      // test if the "check" expressions are equal
      final IExpr o1 = getHeadTest();
      final IExpr o2 = patternObject.getHeadTest();
      if ((o1 == null) || (o2 == null)) {
        return o1 == o2;
      }
      return o1.equals(o2);
    }
    return false;
  }

  @Override
  public String fullFormString() {
    StringBuilder buf = new StringBuilder();
    if (fDefault) {
      buf.append("Optional");
      if (ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS) {
        buf.append('(');
      } else {
        buf.append('[');
      }
    }
    buf.append("Blank");
    if (ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS) {
      buf.append('(');
    } else {
      buf.append('[');
    }
    if (fHeadTest != null) {
      buf.append(fHeadTest.fullFormString());
    }
    if (ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS) {
      buf.append(')');
    } else {
      buf.append(']');
    }
    if (fDefault) {
      if (ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS) {
        buf.append(')');
      } else {
        buf.append(']');
      }
    }
    return buf.toString();
  }

  @Override
  public IExpr getHeadTest() {
    return fHeadTest;
  }

  @Override
  public int getIndex(IPatternMap pm) {
    if (pm != null) {
      return pm.indexOf(this);
    }
    return -1;
  }

  @Override
  public ISymbol getSymbol() {
    return null;
  }

  @Override
  public int hashCode() {
    return (fHeadTest == null) ? 193 : 23 + fHeadTest.hashCode();
  }

  @Override
  public ISymbol head() {
    // "_." is Optional(Blank())
    return fDefault ? S.Optional : S.Blank;
  }

  @Override
  public int hierarchy() {
    return BLANKID;
  }

  @Override
  public CharSequence internalJavaString(SourceCodeProperties properties, int depth,
      Function<ISymbol, ? extends CharSequence> variables) {
    String prefix = SourceCodeProperties.getPrefixF(properties);
    final StringBuilder buffer = new StringBuilder(prefix).append("$b(");
    if (fHeadTest != null) {
      buffer.append(fHeadTest.internalJavaString(properties, 0, variables));
    }
    return buffer.append(')');
  }

  /** {@inheritDoc} */
  @Override
  public boolean isBlank() {
    return true;
  }

  /**
   * SymjaMMA operator overloading
   *
   * @param that
   * @return
   */
  public boolean isCase(IExpr that) {
    final IPatternMatcher matcher = new PatternMatcher(this);
    if (matcher.test(that)) {
      return true;
    }
    return false;
  }

  @Override
  public boolean isConditionMatched(final IExpr expr, IPatternMap patternMap) {
    if (fHeadTest == null || expr.head().equals(fHeadTest)) {
      return patternMap.setValue(this, expr);
      // return true;
    }
    return false;
  }

  /** {@inheritDoc} */
  @Override
  public boolean isFreeOfPatterns() {
    return false;
  }

  /** {@inheritDoc} */
  @Override
  public boolean isPatternDefault() {
    return fDefault;
  }

  /** {@inheritDoc} */
  @Override
  public final boolean isPatternExpr() {
    return true;
  }

  @Override
  public boolean matchPattern(final IExpr expr, IPatternMap patternMap) {
    return isConditionMatched(expr, patternMap);
  }

  /** {@inheritDoc} */
  @Override
  public IAST toFullFormAST() {
    if (fDefault) {
      // "_." is Optional(Blank())
      return F.Optional(fHeadTest == null ? F.$b() : F.$b(fHeadTest));
    }
    return fHeadTest == null ? F.headAST0(S.Blank) : F.Blank(fHeadTest);
  }

  @Override
  public String toString() {
    final StringBuilder buffer = new StringBuilder();
    buffer.append('_');
    if (fDefault) {
      buffer.append('.');
    }
    if (fHeadTest != null) {
      buffer.append(fHeadTest.toString());
    }
    return buffer.toString();
  }

  @Override
  public String toWolframString() {
    final StringBuilder buffer = new StringBuilder();
    buffer.append('_');
    if (fDefault) {
      buffer.append('.');
    }
    if (fHeadTest != null) {
      buffer.append(WolframFormFactory.get().toString(fHeadTest));
    }
    return buffer.toString();
  }

  /** {@inheritDoc} */
  @Override
  public IExpr variables2Slots(final Map<IExpr, IExpr> map,
      final Collection<IExpr> variableCollector) {
    return F.NIL;
  }

  private Object writeReplace() {
    return optional();
  }
}
