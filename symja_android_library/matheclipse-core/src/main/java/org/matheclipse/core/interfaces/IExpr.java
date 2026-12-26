package org.matheclipse.core.interfaces;

import org.matheclipse.core.annotation.EnsuresPresent;
import java.io.Serializable;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.hipparchus.CalculusFieldElement;
import org.hipparchus.Field;
import org.hipparchus.complex.Complex;
import org.hipparchus.exception.MathIllegalArgumentException;
import org.hipparchus.exception.MathRuntimeException;
import org.hipparchus.linear.Array2DRowRealMatrix;
import org.hipparchus.linear.ArrayRealVector;
import org.hipparchus.linear.RealMatrix;
import org.hipparchus.linear.RealVector;
import org.hipparchus.util.Binary64;
import org.hipparchus.util.FieldSinCos;
import org.hipparchus.util.FieldSinhCosh;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.CompareUtil;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.AlgebraUtil;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.PlusOp;
import org.matheclipse.core.eval.TimesOp;
import org.matheclipse.core.eval.exception.ASTElementLimitExceeded;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.eval.interfaces.ICoreFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.IRealConstant;
import org.matheclipse.core.eval.util.AbstractAssumptions;
import org.matheclipse.core.eval.util.SourceCodeProperties;
import org.matheclipse.core.expression.ASTRealMatrix;
import org.matheclipse.core.expression.ASTRealVector;
import org.matheclipse.core.expression.AbstractAST.NILPointer;
import org.matheclipse.core.expression.ApcomplexNum;
import org.matheclipse.core.expression.ApfloatNum;
import org.matheclipse.core.expression.BuiltInDummy;
import org.matheclipse.core.expression.BuiltInSymbol;
import org.matheclipse.core.expression.ComplexNum;
import org.matheclipse.core.expression.DefaultDict;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.Num;
import org.matheclipse.core.expression.NumberUtil;
import org.matheclipse.core.expression.Pair;
import org.matheclipse.core.expression.RealNumberComparison;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.UniformFlags;
import org.matheclipse.core.expression.WildPattern;
import org.matheclipse.core.form.output.WolframFormFactory;
import org.matheclipse.core.generic.Functors;
import org.matheclipse.core.generic.Predicates;
import org.matheclipse.core.interfaces.statistics.IContinuousDistribution;
import org.matheclipse.core.numbertheory.GaussianInteger;
import org.matheclipse.core.patternmatching.IPatternMap;
import org.matheclipse.core.patternmatching.IPatternMatcher;
import org.matheclipse.core.patternmatching.PatternMatcher;
import org.matheclipse.core.patternmatching.WildMatcher;
import org.matheclipse.core.polynomials.longexponent.ExprRingFactory;
import org.matheclipse.core.sympy.core.Add;
import org.matheclipse.core.sympy.core.Mul;
import org.matheclipse.core.visit.IVisitor;
import org.matheclipse.core.visit.IVisitorBoolean;
import org.matheclipse.core.visit.IVisitorInt;
import org.matheclipse.core.visit.IVisitorLong;
import org.matheclipse.core.visit.VisitorBooleanLevelSpecification;
import org.matheclipse.core.visit.VisitorReplaceAll;
import org.matheclipse.core.visit.VisitorReplacePart;
import org.matheclipse.parser.client.ParserConfig;
import edu.jas.structure.ElemFactory;
import edu.jas.structure.GcdRingElem;

/**
 * 
 * The root interface for all mathematical expressions in the Symja computer algebra system.
 * 
 * <p>
 * 
 * {@code IExpr} (Interface for Expression) represents the fundamental data type for symbolic
 * manipulation. Every object in Symja—whether it is an atomic number, a symbol, or a complex
 * function call—implements this interface.
 * 
 * </p>
 * 
 * <h3>1. The Data Model: Atoms and ASTs</h3>
 * 
 * <p>
 * 
 * Symja expressions are structured as trees. {@code IExpr} serves as the common type for both nodes
 * and leaves in this tree structure:
 * 
 * </p>
 * 
 * <ul>
 * <li><b>Atoms:</b> Indivisible elements such as numbers ({@link IInteger}, {@link IFraction},
 * {@link IComplexNum}),
 * 
 * symbols ({@link ISymbol}), and strings ({@link IStringX}).</li>
 * 
 * <li><b>ASTs (Abstract Syntax Trees):</b> Composite expressions representing function calls or
 * lists.
 * 
 * An AST consists of a <b>Head</b> (the function operator) and a sequence of <b>Arguments</b>.
 * 
 * For example, {@code Sin(x)} is an AST where the head is {@code Sin} and the first argument is
 * {@code x}.
 * 
 * These implement the {@link org.matheclipse.core.interfaces.IAST} interface.</li>
 * </ul>
 * 
 * <h3>2. Type Hierarchy</h3>
 * 
 * <p>
 * This interface sits at the top of a rich hierarchy, integrating with external libraries like
 * <b>Hipparchus</b> for calculus fields and <b>JAS</b> (Java Algebra System) for ring elements.
 * </p>
 * 
 * <ul>
 * 
 * <li>{@code IExpr} extends {@link org.hipparchus.CalculusFieldElement} allowing expressions to be
 * used in
 * 
 * Hipparchus numerical algorithms (matrices, solvers).</li>
 * 
 * <li>{@code IExpr} extends {@link edu.jas.structure.GcdRingElem} for algebraic structural
 * operations.</li>
 * 
 * </ul>
 * 
 * <h3>3. Core Capabilities</h3>
 * 
 * <p>
 * 
 * The interface defines operations essential for symbolic algebra:
 * 
 * </p>
 * 
 * <ul>
 * 
 * <li><b>Arithmetic:</b> Methods like {@link #plus(IExpr)}, {@link #times(IExpr)}, and
 * {@link #power(IExpr)}
 * 
 * perform symbolic arithmetic.</li>
 * 
 * <li><b>Evaluation:</b> Methods like {@link #eval(EvalEngine)} and {@link #evalf()} trigger the
 * simplification or numerical approximation of the expression.</li>
 * 
 * <li><b>Pattern Matching & Inspection:</b> Methods like {@link #matchWild(IExpr)},
 * {@link #isFree(IExpr)},
 * 
 * and {@link #isAST(IExpr)} allow inspecting the structure and determining if an expression matches
 * a specific form.</li>
 * 
 * </ul>
 * 
 * <h3>4. Usage Examples</h3>
 * 
 * <h4>Creating and Manipulating Expressions</h4>
 * 
 * <pre>
 * // Create symbolic expression: 1 + x
 * IExpr expr = F.Plus(F.C1, F.x);
 * // Create a function call: Sin(x)
 * IExpr fn = F.Sin(F.x);
 * // Symbolic substitution: replace x with 2 in (1 + x)
 * // Result: 1 + 2 -> 3
 * IExpr result = expr.replaceAll(F.Rule(F.x, F.C2));
 * </pre>
 * 
 * <h4>Numerical Evaluation</h4>
 * 
 * <pre>
 * // Create: Pi * 2
 * IExpr expr = F.Times(S.Pi, F.C2);
 * // Evaluate to Java double (approx 6.28...)
 * try {
 *   double value = expr.evalf();
 * } catch (ArgumentTypeException e) {
 *   // Handle conversion errors
 * }
 * </pre>
 * 
 * <h4>Structure Inspection</h4>
 * 
 * <pre>
 * IExpr expr = F.Plus(F.a, F.b);
 * if (expr.isAST()) {
 *   IExpr head = expr.head(); // Returns S.Plus
 *   int size = expr.size(); // Returns 3 (Head + 2 args)
 *   IExpr arg1 = expr.get(1); // Returns F.a
 * }
 * </pre>
 * 
 * @see org.matheclipse.core.expression.F
 * @see org.matheclipse.core.interfaces.IAST
 * @see org.matheclipse.core.interfaces.ISymbol
 * @see org.matheclipse.core.interfaces.INumber
 */
public interface IExpr
    extends Comparable<IExpr>, GcdRingElem<IExpr>, Serializable, CalculusFieldElement<IExpr> {

  /**
   * A three-state &quot;boolean&quot; value. If a comparison can not be evaluated to <code>S.True
   * </code> (&quot;state&quot; <code>TRUE</code>) or <code>S.False</code> (&quot;state&quot; <code>
   * FALSE</code>) it can get the &quot;state&quot; <code>UNDECIDABLE</code>.
   *
   * <p>
   * See: <a href"https://en.wikipedia.org/wiki/Three-valued_logic">Three-valued logic</a>
   */
  public static enum COMPARE_TERNARY {
    TRUE, FALSE, UNDECIDABLE;

    /**
     * Three-valued (Kleene) conjunction: <code>FALSE</code> if either value is <code>FALSE</code>,
     * <code>TRUE</code> if both are <code>TRUE</code>, otherwise <code>UNDECIDABLE</code>.
     */
    public COMPARE_TERNARY and(COMPARE_TERNARY other) {
      if (this == FALSE || other == FALSE) {
        return FALSE;
      }
      return this == TRUE && other == TRUE ? TRUE : UNDECIDABLE;
    }

    /**
     * Three-valued (Kleene) disjunction: <code>TRUE</code> if either value is <code>TRUE</code>,
     * <code>FALSE</code> if both are <code>FALSE</code>, otherwise <code>UNDECIDABLE</code>.
     */
    public COMPARE_TERNARY or(COMPARE_TERNARY other) {
      if (this == TRUE || other == TRUE) {
        return TRUE;
      }
      return this == FALSE && other == FALSE ? FALSE : UNDECIDABLE;
    }

    /**
     * Three-valued negation: <code>TRUE</code> and <code>FALSE</code> swap,
     * <code>UNDECIDABLE</code> stays.
     */
    public COMPARE_TERNARY not() {
      return this == TRUE ? FALSE : this == FALSE ? TRUE : UNDECIDABLE;
    }

    /** <code>TRUE</code> or <code>FALSE</code> for a decided boolean. */
    public static COMPARE_TERNARY of(boolean value) {
      return value ? TRUE : FALSE;
    }
  }

  public static final int ASTID = 1024;

  public static final int BLANKID = 4096;

  public static final int COMPLEXID = 32;

  public static final int DOUBLECOMPLEXID = 4;

  public static final int DOUBLEID = 2;

  public static final int FRACTIONID = 16;

  public static final int INTEGERID = 8;

  public static final int METHODSYMBOLID = 8192;

  public static final int PATTERNID = BLANKID + 1;

  public static final int PATTERNSEQUENCEID = BLANKID + 2;

  public static final int PATTERNNESTEDID = 65536;

  public static final int INTERVALSETID = 64;

  public static final int INTERVALID = 65;

  public static final int CONDITIONID = 80;

  public static final int SERIESID = 128;

  public static final int STRINGID = 256;

  public static final int SYMBOLID = 512;

  public static final int DATASETID = 16384;

  public static final int DATAID = 32786;

  public static final int BYTEARRAYID = DATAID + 1;

  public static final int COMPILEFUNCTONID = DATAID + 2;

  public static final int GEOPOSITIONID = DATAID + 3;

  public static final int GRAPHEXPRID = DATAID + 4;

  public static final int DATEOBJECTEXPRID = DATAID + 5;

  public static final int TIMEOBJECTEXPRID = DATAID + 6;

  public static final int FITTEDMODELID = DATAID + 7;

  public static final int INTERPOLATEDFUNCTONID = DATAID + 8;

  public static final int SPARSEARRAYID = DATAID + 9;

  public static final int NUMERICARRAYID = DATAID + 10;

  public static final int DISPATCHID = DATAID + 11;

  public static final int TESTREPORTOBJECT = DATAID + 12;

  public static final int TESTRESULTOBJECT = DATAID + 13;

  public static final int FILEEXPRID = DATAID + 15;

  public static final int OUTPUTSTREAMEXPRID = DATAID + 16;

  public static final int INPUTSTREAMEXPRID = DATAID + 17;

  public static final int JAVACLASSEXPRID = DATAID + 18;

  public static final int JAVAOBJECTEXPRID = DATAID + 19;

  public static final int LINEARSOLVEUNCTONID = DATAID + 20;

  public static final int BIOSEQUENCEID = DATAID + 21;

  public static final int IMAGEID = DATAID + 22;

  public static final int BDDEXPRID = DATAID + 23;

  public static final int BEZIERFUNCTONID = DATAID + 24;

  public static final int ARRAYSYMBOLID = DATAID + 25;

  public static final int MATRIXSYMBOLID = DATAID + 26;

  public static final int VECTORSYMBOLID = DATAID + 27;

  /**
   * A chemical structure. The wrapping <code>MoleculeExpr</code> lives in the
   * <code>matheclipse-chem</code> module; only the id is owned here, like {@link #BIOSEQUENCEID}.
   */
  public static final int MOLECULEID = DATAID + 28;

  /**
   * Compares {@code a} expressions {@link #hierarchy()} number with the {@link #hierarchy()} number
   * of {@code b}. Returns -1,0,1 as {@code a} expressions {@link #hierarchy()} number is canonical
   * less than, equal to, or greater than the {@link #hierarchy()} number of {@code b}.
   * 
   */
  /* private */ static int compareHierarchy(IExpr a, IExpr b) {
    if (b.isAssociation() && !a.isAssociation()) {
      // an association orders itself against everything else
      return -b.compareTo(a);
    }
    return Integer.compare(a.hierarchy(), b.hierarchy());
  }

  public static IExpr convertToExpr(COMPARE_TERNARY temp) {
    if (temp == COMPARE_TERNARY.TRUE) {
      return S.True;
    }
    if (temp == COMPARE_TERNARY.FALSE) {
      return S.False;
    }
    return F.NIL;
  }

  static IExpr freeQ(IExpr expr, IExpr form, EvalEngine engine) {
    final IExpr arg1 = expr.isAtomicConstant() ? expr : engine.evaluate(expr);
    final IExpr arg2 = form.isAtomicConstant() ? form : engine.evalPattern(form);
    if (containsNumberWithHead(arg1, arg2, true)) {
      return S.False;
    }
    if ((arg1.isSymbol() || arg1.isAtomicConstant())
        && (arg2.isSymbol() || arg2.isAtomicConstant())) {
      return F.booleSymbol(!PatternMatcher.isSameLiteral(arg2, arg1));
    }
    if (!arg1.isFreeOfPatterns() && occursInPatternParts(arg1, arg2)) {
      return S.False;
    }
    return F.booleSymbol(arg1.isFree(arg2, true));
  }

  /**
   * Does <code>form</code> occur in the full form of a pattern in <code>expr</code>? A pattern is
   * an atom here, but its full form is an expression: <code>x_</code> is
   * <code>Pattern[x, Blank[]]</code>, so <code>FreeQ[{x_}, Blank]</code> and
   * <code>FreeQ[{x_}, x]</code> are <code>False</code>. Packages test with exactly that whether
   * the arguments of a call are patterns, before they treat it as a real call.
   */
  static boolean occursInPatternParts(IExpr expr, IExpr form) {
    return !expr.isFree(x -> x instanceof IPatternObject
        && occursInPatternFullForm(((IPatternObject) x).toFullFormAST(), form), true);
  }

  private static boolean occursInPatternFullForm(IAST fullForm, IExpr form) {
    if (!fullForm.isFree(form, true)) {
      return true;
    }
    // the parts of the full form may be patterns again: Pattern[x, Blank[]] holds the atom _
    return occursInPatternParts(fullForm, form);
  }

  /**
   * Only <code>FreeQ</code>, not <code>MemberQ</code>, <code>Position</code> or <code>Cases</code>
   * - sees the head of a complex or rational number atom: <code>FreeQ(1+2*I, Complex)</code> and
   * <code>FreeQ(1/2, Rational)</code> are <code>False</code>. The parts stay invisible
   * (<code>FreeQ(1/2, 2)</code> is <code>True</code>), and so do the heads of the other atoms
   * (<code>FreeQ(1.5, Real)</code> is <code>True</code>).
   *
   * <p>
   * Only a literal <code>Complex</code> or <code>Rational</code>, or an alternative of them, is
   * tested here, so the usual <code>FreeQ(u, x)</code> costs nothing more.
   *
   * @param expr the evaluated expression
   * @param form the evaluated form
   * @param heads whether heads are searched (the <code>Heads</code> option)
   */
  static boolean containsNumberWithHead(IExpr expr, IExpr form, boolean heads) {
    if (!heads) {
      return false;
    }
    boolean complexHead = form == S.Complex;
    boolean rationalHead = form == S.Rational;
    if (!complexHead && !rationalHead) {
      if (!form.isAlternatives()) {
        return false;
      }
      complexHead = ((IAST) form).exists(x -> x == S.Complex);
      rationalHead = ((IAST) form).exists(x -> x == S.Rational);
      if (!complexHead && !rationalHead) {
        return false;
      }
    }
    final boolean complex = complexHead;
    final boolean rational = rationalHead;
    return !expr.isFree(
        x -> (complex && (x.isComplex() || x.isComplexNumeric())) || (rational && x.isFraction()),
        true);
  }

  public static IASTAppendable join(IExpr head, IAST... lists) {
    final IASTAppendable result = F.ast(head, lists.length);
    for (int i = 0; i < lists.length; i++) {
      result.appendArgs(lists[i]);
    }
    return result;
  }

  /**
   * Returns an {@code IExpr} describing the specified value, if non-null, otherwise returns {@code
   * F.NIL} .
   *
   * @param value the possibly-null value to describe
   * @return an {@code IExpr} with a present value if the specified value is non-null, otherwise an
   *         empty {@code Optional}
   */
  public static IExpr ofNullable(IExpr value) {
    return value == null ? F.NIL : value;
  }

  /**
   * Operator overloading for Scala operator <code>/</code>. Calls <code>divide(that)</code>.
   *
   * @param that the expression to divide by
   * @return {@link #divide(IExpr)} {@code this / that}}
   */
  default IExpr $div(final IExpr that) {
    return divide(that);
  }

  /**
   * Operator overloading for Scala operator <code>-</code>. Calls <code>minus(that)</code>.
   *
   * @param that the expression to subtract
   * @return {@link #minus(IExpr)} {@code this - that}}
   */
  default IExpr $minus(final IExpr that) {
    return minus(that);
  }

  /**
   * Operator overloading for Scala operator <code>+</code>. Calls <code>plus(that)</code>.
   *
   * @param that the expression to add
   * @return {@link #plus(IExpr)} {@code this + that}}
   */
  default IExpr $plus(final IExpr that) {
    return plus(that);
  }

  /**
   * Operator overloading for Scala operator <code>*</code>. Calls <code>times(that)</code>.
   *
   * @param that the expression to multiply by
   * @return {@link #times(IExpr)} {@code this * that}}
   */
  default IExpr $times(final IExpr that) {
    return times(that);
  }

  /**
   * Operator overloading for Scala operator <code>^</code>. Calls <code>power(that)</code>.
   *
   * @param that the expression to raise to the power of
   * @return {@link #power(IExpr)} {@code this ^ that}}
   */
  default IExpr $up(final IExpr that) {
    return power(that);
  }

  /**
   * Evaluate the absolute value of this.
   *
   * @return the absolute value of this
   */
  @Override
  default IExpr abs() {
    return F.eval(F.Abs(this));
  }

  /**
   * Accept a visitor with return type T
   *
   * @param visitor
   * @return {@link F#NIL} if no evaluation was necessary
   */
  public IExpr accept(IVisitor visitor);

  /**
   * Accept a visitor with return type <code>boolean</code>. The visitor should return
   * <code>true</code> if one of it's members fulfills the specific condition of the visitor.
   *
   * @param visitor the visitor to accept
   * @return <code>true</code> if one of it's members fulfills the specific condition of the visitor
   */
  public boolean accept(IVisitorBoolean visitor);

  /**
   * Accept a visitor with return type <code>int</code>.
   * <p>
   * <b>Example</b>: the visitor can calculate a hash value of the expression.
   *
   * @param visitor the visitor to accept
   * @return the result of the visitor
   */
  public int accept(IVisitorInt visitor);

  /**
   * Accept a visitor with return type <code>long</code>.
   * <p>
   * <b>Example</b>: the visitor can calculate a leaf counter of all the atomic expressions visited
   * in <code>this^</code> expression.
   *
   * @param visitor the visitor to accept
   * @return the result of the visitor
   */
  public long accept(IVisitorLong visitor);

  @Override
  default IExpr acos() {
    return S.ArcCos.of(this);
  }

  @Override
  default IExpr acosh() {
    return S.ArcCosh.of(this);
  }

  @Override
  default IExpr add(double that) {
    return plus(F.num(that));
  }


  /**
   * Add two expressions.
   * <p>
   * Because of the ambiguity between {@link java.util.List#add(Object)} for appending objects to a
   * list and the addition of numbers in {@link INumber#add(IExpr)} for addition of two values,
   * avoid using this method (especially with an {@link IAST} object). Use {@link #plus(IExpr)}
   * instead.
   * 
   * @deprecated use {@link #plus(IExpr)}
   * @param that the expression to add
   */
  @Override
  @Deprecated
  default IExpr add(IExpr that) {
    return plus(that);
  }

  /**
   * Is the given evaluation flag set for this expression?
   *
   * @param flag the flag to test
   * @return <code>true</code> if the flag is set
   */
  default boolean hasFlag(EvalFlags.Flag flag) {
    return false;
  }

  /**
   * Is the given evaluation flag cleared for this expression?
   *
   * @param flag the flag to test
   * @return <code>true</code> if the flag is not set
   */
  default boolean hasNoFlag(EvalFlags.Flag flag) {
    return !hasFlag(flag);
  }

  /**
   * Is <b>at least one</b> of the flags of the given group set for this expression?
   *
   * @param group the group to test
   * @return <code>true</code> if any flag of the group is set
   */
  default boolean hasAnyFlag(EvalFlags.Group group) {
    return false;
  }

  /**
   * Are <b>all</b> of the flags of the given group set for this expression?
   *
   * @param group the group to test
   * @return <code>true</code> if every flag of the group is set
   */
  default boolean hasAllFlags(EvalFlags.Group group) {
    return false;
  }

  /**
   * Is <b>none</b> of the flags of the given group set for this expression?
   *
   * @param group the group to test
   * @return <code>true</code> if no flag of the group is set
   */
  default boolean hasNoFlag(EvalFlags.Group group) {
    return true;
  }

  /**
   * Set an evaluation flag, if supported.
   * <p>
   * <b>Note</b> only certain data structures like {@link IAST} and {@link ISparseArray} support
   * evaluation flags, otherwise <code>this</code> is returned unmodified. {@link IAST} overrides
   * this to additionally clear the flags which contradict the one being set.
   *
   * @param flag the flag to set
   * @return the object with the flag set
   */
  default IExpr addFlag(EvalFlags.Flag flag) {
    return this;
  }

  /**
   * Set two evaluation flags, if supported.
   *
   * @param first the first flag to set
   * @param second the second flag to set
   * @return the object with both flags set
   */
  default IExpr addFlags(EvalFlags.Flag first, EvalFlags.Flag second) {
    return addFlag(first).addFlag(second);
  }

  /**
   * Set every flag of the given group, if supported.
   *
   * @param group the group of flags to set
   * @return the object with the flags set
   */
  default IExpr addFlags(EvalFlags.Group group) {
    return this;
  }

  /**
   * Calculate the arithmetic-geometric mean.
   * 
   * @param b
   * @return the arithmetic-geometric mean of this and b
   */
  default IExpr agm(IExpr b) {
    return F.NIL;
  }

  /**
   * Numeric airy function Ai.
   *
   * @return Ai(x)
   */
  default IExpr airyAi() {
    return F.NIL;
  }

  /**
   * Numeric derivative of the Airy function Ai.
   * 
   * @return Ai′(x)
   */
  default IExpr airyAiPrime() {
    return F.NIL;
  }

  /**
   * Numeric airy function Bi.
   *
   * @return Bi(x)
   */
  default IExpr airyBi() {
    return F.NIL;
  }

  /**
   * Numeric derivative of the Airy function Bi.
   *
   * @return Bi′(x)
   */
  default IExpr airyBiPrime() {
    return F.NIL;
  }

  /**
   * Apply the <code>And</code> operator
   *
   * @param that
   * @return
   * @deprecated use {@link F#And(IExpr, IExpr)}
   */
  @Deprecated
  default IExpr and(final IExpr that) {
    return F.And(this, that);
  }

  /**
   * Numeric AngerJ function.
   *
   * @param arg2
   * @return J(this, arg2)
   */
  default IExpr angerJ(IExpr arg2) {
    return F.NIL;
  }

  /**
   * @param leaves
   * @return an IExpr instance with the current expression as head(), and leaves as leaves().
   */
  default IExpr apply(IExpr... leaves) {
    return F.ast(leaves, head());
  }

  /**
   * @param leaves
   * @return an IExpr instance with the current expression as head(), and leaves as leaves().
   */
  default IExpr apply(List<? extends IExpr> leaves) {
    return F.ast(leaves.toArray(new IExpr[leaves.size()]), head());
    // final IASTMutable ast = F.ast(head() );
    // for (int i = 0; i < leaves.size(); i++) {
    // ast.append(leaves.get(i));
    // }
    // return ast;
  }

  /**
   * Returns the <b>number of arguments</b> in this {@code IAST}. The <b>number of arguments</b>
   * equals <code>size() - 1</code> (i.e. the <b>number of elements</b> minus 1). If this is an atom
   * return size <code>-1</code>.
   *
   * @return the number of arguments in this {@code IAST}.
   * @see #size()
   */
  default int argSize() {
    return -1;
  }

  /**
   * Ported from SymPy: Return (c, args) where self is written as an Add. c is a Rational added to
   * any terms independent of deps.
   */
  default Pair as_coeff_add(IExpr... deps) {
    if (deps.length > 0) {
      if (!this.hasFree(deps)) {
        return F.pair(this, F.CEmptyList);
      }
    }
    if (isAST(S.Plus)) {
      return Add.as_coeff_add((IAST) this, deps);
    }
    return F.pair(F.C0, F.List(this));
  }

  default Pair asCoeffMul() {
    if (isAST(S.Times)) {
      return Mul.asCoeffMul((IAST) this, false);
    }
    return F.pair(F.C1, this);
  }

  default Pair asCoeffMul(boolean rational) {
    // Default behavior ignoring the rational flag for non-numbers
    return asCoeffMul();
  }

  default Pair as_coeff_mul(IExpr... deps) {
    return as_coeff_mul(true, deps);
  }

  default Pair as_coeff_mul(boolean rational, IExpr... deps) {
    if (deps.length > 0) {
      if (!this.has(deps)) {
        return F.pair(this, F.CEmptyList);
      }
      if (isAST(S.Times)) {
        return Mul.as_coeff_mul((IAST) this, rational, deps);
      }
      return F.pair(F.C1, F.List(this));
    }
    if (isAST(S.Times)) {
      return Mul.as_coeff_mul((IAST) this, rational);
    }
    return F.pair(F.C1, F.List(this));
  }

  default Pair asBaseExp() {
    // a -> b ^ e
    if (isPower()) {
      IExpr b = base();
      IExpr e = exponent();
      if (b.isFraction() && b.isPositive()) {
        IFraction frac = (IFraction) b;
        if (frac.isLT(F.C1)) {
          return F.pair(frac.inverse(), e.negate());
        }
      }
      return F.pair(b, e);
    }
    if (isTimes()) {
      IExpr e1 = F.NIL;
      IAST args = (IAST) this;
      IASTAppendable bases = F.TimesAlloc(args.argSize());
      for (int i = 1; i < args.size(); i++) {
        IExpr m = args.get(i);
        Pair list = m.asBaseExp();
        IExpr b = list.first();
        IExpr e = list.second();
        if (e1.isNIL()) {
          e1 = e;
        } else if (!e.equals(e1)) {
          return F.pair(this, F.C1);
        }
        bases.append(b);
      }
      return F.pair(bases, e1);
    }
    return F.pair(this, F.C1);
  }



  @Override
  default IExpr asin() {
    return S.ArcSin.of(this);
  }

  @Override
  default IExpr asinh() {
    return S.ArcSinh.of(this);
  }

  /**
   * Symja style version of as_coeff_add.
   */
  default Pair asCoeffAdd() {
    return asCoeffAdd(false);
  }

  /**
   * @param rational if true, only rational numbers are considered coefficients.
   * @return a pair of (IExpr, IAST)
   */
  default Pair asCoeffAdd(boolean rational) {
    if (this.isAST(S.Plus)) {
      return Add.asCoeffAdd((IAST) this, rational);
    }
    return F.pair(F.C0, this);
  }

  /**
   * Expression <code>a/b -> [a, b]</code>
   * 
   * @return
   */
  default Pair asNumerDenom() {
    return F.pair(this, F.C1);
  }

  default public DefaultDict<IExpr> asPowersDict() {
    DefaultDict<IExpr> dict = new DefaultDict<IExpr>(() -> F.C0);
    dict.put(this, F.C1);
    return dict;
  }

  default Object asType(Class<?> clazz) {
    if (clazz.equals(Boolean.class)) {
      if (isTrue()) {
        return Boolean.TRUE;
      }
      if (isFalse()) {
        return Boolean.FALSE;
      }
    } else if (clazz.equals(Integer.class)) {
      if (isReal()) {
        try {
          return Integer.valueOf(((IReal) this).toInt());
        } catch (final ArithmeticException e) {
        }
      }
    } else if (clazz.equals(java.math.BigInteger.class)) {
      if (this instanceof IInteger) {
        return new java.math.BigInteger(((IInteger) this).toByteArray());
      }
    } else if (clazz.equals(String.class)) {
      return toString();
    }
    throw new UnsupportedOperationException("ExprImpl.asType() - cast not supported.");
  }

  @Override
  default IExpr atan() {
    return S.ArcTan.of(this);
  }

  @Override
  default IExpr atan2(IExpr that) throws MathIllegalArgumentException {
    // Beware of the order or arguments! As this is based on a two-arguments functions, in order to
    // be consistent with arguments order, the instance is the first argument and the single
    // provided argument is the second argument. In order to be consistent with programming
    // languages Math.atan2, this method computes Math.atan2(y, x).

    // The arguments of the Symja ArcTan() function is defined the other way round
    return S.ArcTan.of(that, this);
  }

  @Override
  default IExpr atanh() {
    return S.ArcTanh.of(this);
  }

  default IExpr barnesG() {
    return F.NIL;
  }

  /**
   * Get the first element of this <code>AST</code> list (i.e. get(1)). Return <code>F.NIL</code> if
   * this object isn't an <code>AST</code>. Use this method if the AST gives <code>true</code> for
   * the <code>isPower()</code> method.
   *
   * @return the first argument of the function represented by this <code>AST</code> or <code>F.NIL
   *     </code> if this object isn't an AST.
   */
  default IExpr base() {
    if (Config.FUZZ_TESTING) {
      if (!isAST(S.Power) && !isAST(S.Surd)) {
        throw new NullPointerException();
      }
    }
    return first();
  }

  /**
   * Modified Bessel function of the first kind.
   * 
   * @param x The argument.
   *
   * @return <i>I<sub>this</sub>(x)</i>
   */
  default IExpr besselI(IExpr x) {
    return F.NIL;
  }

  /**
   * Bessel function of the first kind.
   * 
   * @param x The argument.
   *
   * @return <i>J<sub>this</sub>(x)</i>
   */
  default IExpr besselJ(IExpr x) {
    return F.NIL;
  }

  /**
   * Modified Bessel function of the second kind.
   * 
   * @param x The argument.
   *
   * @return <i>K<sub>this</sub>(x)</i>
   *
   * @throws ArithmeticException If <code>x</code> is &le; 0.
   *
   * @since 1.13.0
   */
  default IExpr besselK(IExpr x) {
    return F.NIL;
  }

  /**
   * Bessel function of the second kind.
   * 
   * @param x The argument.
   *
   * @return <i>Y<sub>this</sub>(x)</i>
   */
  default IExpr besselY(IExpr x) {
    return F.NIL;
  }

  /**
   * Beta function.
   * 
   * @param b The second argument.
   *
   * @return B(a, b)
   */
  default IExpr beta(IExpr b) {
    return F.NIL;
  }

  /**
   * Incomplete beta function.
   * 
   * @param a The second argument.
   * @param b The third argument.
   *
   * @return B<sub>x</sub>(a, b)
   */
  default IExpr beta(IExpr a, IExpr b) {
    return F.NIL;
  }

  /**
   * Generalized incomplete beta function.
   * 
   * @param x2 The second argument.
   * @param a The third argument.
   * @param b The fourth argument.
   *
   * @return B<sub>(x1, x2)</sub>(a, b)
   */
  default IExpr beta(IExpr x2, IExpr a, IExpr b) {
    return F.NIL;
  }

  default IExpr cancel() {
    if (isPlusTimesPower()) {
      return F.eval(F.Cancel(this));
    }
    return this;
  }

  @Override
  default IExpr cbrt() {
    return S.Power.of(this, F.C1D3);
  }

  @Override
  default IExpr ceil() {
    return S.Ceiling.of(this);
  }

  default IExpr chebyshevT(IExpr arg2) {
    return F.NIL;
  }

  default IExpr chebyshevU(IExpr arg2) {
    return F.NIL;
  }

  /**
   * Compares this "left-hand-side" expression with the specified "right-hand-side" expression for
   * canonical order. Returns a negative integer, zero, or a positive integer as this expression is
   * canonical less than, equal to, or greater than the specified expression.
   * <p>
   * See: "Computer Algebra and Symbolic Computation: Mathematical Methods" by Joel S. Cohen page 84
   * "The &#9665; order relation"
   * 
   * @param rhsExpr the right-hand-side expression to be compared
   * @see S#Order
   * @see S#NumericalOrder
   */
  @Override
  default int compareTo(IExpr rhsExpr) {
    if (rhsExpr.isAST()) {
      return -1 * rhsExpr.compareTo(this);
    }
    return compareHierarchy(this, rhsExpr);
  }

  /**
   * Compares this expression with the specified expression for numerical order. Returns a negative
   * integer, zero, or a positive integer as this expression is numerical less than, equal to, or
   * greater than the specified expression. If numerical order could not determined switch to
   * canonical order.
   * 
   * @see S#NumericalOrder
   * @see S#Order
   */
  default int compareToNumerical(IExpr expr) {
    if (!isReal() || !expr.isReal()) {
      // Pi and N(Pi) have the same value
      int c = CompareUtil.compareNumeric(this, expr, EvalEngine.get());
      if (c != CompareUtil.NOT_COMPARABLE) {
        return c;
      }
      final INumber x = isNumber() ? (INumber) this : isNumericFunction(true) ? evalNumber() : null;
      final INumber y =
          expr.isNumber() ? (INumber) expr : expr.isNumericFunction(true) ? expr.evalNumber() : null;
      if (x != null && y != null) {
        // a complex value: by the real part, then by the size and the sign of the imaginary
        // part, so that 1. sorts before 1-I and 1-I before 1+I. Numbers and numeric expressions
        // are ordered by the same rule; equal values are equal, as two real numbers are.
        c = RealNumberComparison.compare(x.re(), y.re());
        if (c == 0) {
          c = RealNumberComparison.compare(x.im().abs(), y.im().abs());
        }
        if (c == 0) {
          c = RealNumberComparison.compare(x.im(), y.im());
        }
        return Integer.signum(c);
      }
    }
    if (greater(expr).isTrue()) {
      return 1;
    }
    if (less(expr).isTrue()) {
      return -1;
    }
    if (equals(expr) || (isReal() && expr.isReal())) {
      // two real numbers which are neither greater nor less have the same value: 3/2 and 1.5
      return 0;
    }
    return compareTo(expr);
  }

  /**
   * Return the argument of a complex number.
   *
   * @return the argument of a complex number
   */
  default IExpr complexArg() {
    return F.eval(F.Arg(this));
  }

  /**
   * Conjugate this (complex-) number.
   *
   * @return the conjugate complex number
   */
  default IExpr conjugate() {
    return F.eval(F.Conjugate(this));
  }

  /**
   * Get a nested list with <code>this</code> expression set as a value.
   *
   * <pre>
   * v.constantArray(2, 3) -> {{v, v, v}, {v, v, v}}
   * </pre>
   *
   * @param head the head for the new <code>IASTAppendable</code> objects.
   * @param startPosition the position from there to create the constant array recusively.
   * @param arr the nested lists dimensions. <code>arr.length</code> must be greater <code>0</code>
   * @return <code>F.NIL</code> if <code>arr</code> has length 0.
   */
  default IASTAppendable constantArray(IExpr head, final int startPosition, int... arr) {
    final int size = arr[startPosition];
    if (Config.MAX_AST_SIZE < size) {
      ASTElementLimitExceeded.throwIt(size);
    }
    if (startPosition == 0) {
      final long[] lengths = new long[arr.length];
      for (int i = 0; i < arr.length; i++) {
        lengths[i] = arr[i];
      }
      ASTElementLimitExceeded.checkAllocation(lengths);
    }
    if (arr.length - 1 == startPosition) {
      IExpr[] exprArr = new IExpr[size];
      for (int i = 0; i < size; i++) {
        exprArr[i] = this;
      }
      return F.ast(exprArr, head);
    }
    IExpr[] exprArr = new IExpr[size];
    for (int i = 0; i < size; i++) {
      exprArr[i] = constantArray(head, startPosition + 1, arr);
    }
    return F.ast(exprArr, head);
  }

  @Override
  default IExpr copySign(double that) {
    return copySign(F.num(that));
  }

  @Override
  default IExpr copySign(IExpr that) {
    return abs().times(that.sign());
  }

  /**
   * Return <code>negate()</code> if <code>number.complexSign() < 0</code>, otherwise return
   * <code>this</code>
   *
   * @param number the number to copy the sign from
   * @return <code>negate()</code> if <code>number.complexSign() < 0</code>, otherwise return
   *         <code>this</code>
   */
  default IExpr copySign(IReal number) {
    return number.complexSign() < 0 ? negate() : this;
  }

  @Override
  default IExpr cos() {
    return S.Cos.of(this);
  }

  @Override
  default IExpr cosh() {
    return S.Cosh.of(this);
  }

  /**
   * Numeric hyperbolic cosine integral.
   * <p>
   *
   * @return Chi(z)
   */
  default IExpr coshIntegral() {
    return F.NIL;
  }

  /**
   * Numeric cosine integral.
   * <p>
   *
   * @return Ci(z)
   */
  default IExpr cosIntegral() {
    return F.NIL;
  }

  default IExpr dawsonF() {
    return F.NIL;
  }

  /**
   * Returns an <code>IExpr</code> whose value is <code>(this - 1)</code>. Calculates <code>
   * F.eval(F.Subtract(this, C1))</code> in the common case and uses a specialized implementation
   * for derived number classes.
   *
   * @return <code>(this - 1)</code>
   */
  default IExpr dec() {
    return plus(F.CN1);
  }

  /**
   * Calculates the depth of an expression. Atomic expressions (no sublists) have depth <code>1
   * </code> Example: the nested list <code>[x,[y]]</code> has depth <code>3</code>
   * 
   * @param includeHeads if <code>true</code>, include the depth of heads
   */
  default int depth(boolean includeHeads) {
    return 1;
  }

  /**
   * Determine precision of this expression
   * 
   * @param postParserProcessing if <code>true</code> only the numeric input values are considered
   *        for the precision calculation. if <code>false</code> the precision of the exact number
   *        type is also considered.
   *
   * @return the precision of this expression
   */
  default long determinePrecision(boolean postParserProcessing) {
    return -1;
  }

  default IExpr diff(IExpr x) {
    return F.D.of(this, x);
  }

  default IExpr digamma() {
    return F.NIL;
  }

  @Override
  default IExpr divide(double arg0) {
    return divide(F.num(arg0));
  }

  /**
   * Returns an <code>IExpr</code> whose value is <code>(this / that)</code>. Calculates <code>
   * F.eval(F.Times(this, F.Power(that, F.CN1)))</code> in the common case and uses a specialized
   * implementation for derived number classes.
   *
   * @param that
   * @return <code>(this / that)</code>
   */
  @Override
  default IExpr divide(IExpr that) {
    if (that.isOne()) {
      return this;
    }
    if (that.isMinusOne()) {
      return negate();
    }

    IExpr inverse = that.inverse();
    if (this.isOne()) {
      return inverse;
    }
    if (this.isMinusOne()) {
      return inverse.negate();
    }
    // if (this.isPlus()) {
    // IExpr plusAST = ((IAST) this).mapThread(F.binaryAST2(S.Times, F.Slot1, inverse), 1);
    // return engine.evaluate(plusAST);
    // }
    EvalEngine engine = EvalEngine.get();
    if (engine.isTogetherMode() && (this.isPlusTimesPower() || inverse.isPlusTimesPower())) {
      if (this.isNumber() && inverse.isPlus()) {
        return F.Expand(F.Times(this, inverse))//
            .eval(engine);
      }
      if (inverse.isNumber() && this.isPlus()) {
        return F.Expand(F.Times(inverse, this))//
            .eval(engine);
      }
      if ((this.isNumber() && inverse.isTimes()) || (inverse.isNumber() && this.isTimes())) {
        return F.Times(this, inverse)//
            .eval(engine);
      }
      return engine
          .evaluate(AlgebraUtil.togetherExpr(engine.evaluate(F.Times(this, inverse)), engine));
    }
    return F.Times(this, inverse)//
        .eval(engine);
  }

  @Override
  default IExpr[] egcd(IExpr b) {
    throw new UnsupportedOperationException(toString());
  }

  default IExpr ellipticE() {
    return F.NIL;
  }

  default IExpr ellipticK() {
    return F.NIL;
  }

  /**
   * Check if this expression and that expression are both {@link IAST}s with the same number of
   * arguments, where all arguments from position <code>1</code> to the end position are equals each
   * other.
   * 
   * @param expr the expression to compare with
   * @return <code>true</code> if all arguments of <code>this</code> expression and
   *         <code>that</code> expression are equal.
   */
  default boolean equalsArgs(final IExpr that) {
    return equalsArgs(that, 1, size());
  }

  /**
   * Check if this expression and that expression are both {@link IAST}s with the same number of
   * arguments, where all arguments are equals each other.
   * 
   * @param expr the expression to compare with
   * @param startPosition (inclusive)
   * @param endPosition (exclusive)
   * @return <code>true</code> if the specified arguments of <code>this</code> expression and
   *         <code>that</code> expression are equal.
   */
  default boolean equalsArgs(final IExpr that, int startPosition, int endPosition) {
    return false;
  }

  /**
   * Calls <code>get(position).equals(expr)</code> if <code>this</code> is an <code>IAST</code>.
   * Returns <code>false</code> otherwise.
   *
   * @param position the position in the <code>IAST</code> which should be tested for equality
   * @param expr the expression which should be tested for equality
   * @return <code>true</code> if the expression at the specified position is equal to the specified
   *         expression
   */
  public default boolean equalsAt(int position, final IExpr expr) {
    return false;
  }

  /**
   * Check if this expression and that expression are <i>ternary equal</i>. Returns one of the
   * <code>COMPARE_TERNARY</code> values <code>TRUE, FALSE</code> or <code>UNDECIDABLE</code>
   * 
   * @param that the expression to compare with
   * @param engine the evaluation engine
   * @return one of the <code>COMPARE_TERNARY</code> values <code>TRUE, FALSE</code> or
   *         <code>UNDECIDABLE</code>.
   */
  default IExpr.COMPARE_TERNARY equalTernary(IExpr that, EvalEngine engine) {
    if (isIndeterminate() || that.isIndeterminate()) {
      return IExpr.COMPARE_TERNARY.UNDECIDABLE;
    }
    if (this == that) {
      return IExpr.COMPARE_TERNARY.TRUE;
    }

    if (!isNumber() && equals(that)) {
      return IExpr.COMPARE_TERNARY.TRUE;
    }
    // two real numeric operands: the same three-way comparison as Less and Greater use, so that
    // a==b and a<b never both hold
    int c = CompareUtil.compareNumeric(this, that, engine);
    if (c != CompareUtil.NOT_COMPARABLE) {
      return c == 0 ? IExpr.COMPARE_TERNARY.TRUE : IExpr.COMPARE_TERNARY.FALSE;
    }

    IExpr arg1 = this;
    IExpr arg2 = that;
    if (!arg1.isNumber() && arg1.isNumericFunction(x -> x.isDirectedInfinity() ? "" : null)) {
      arg1 = engine.evalNumericFunction(arg1, false);
    }
    if (!arg2.isNumber() && arg2.isNumericFunction(x -> x.isDirectedInfinity() ? "" : null)) {
      arg2 = engine.evalNumericFunction(arg2, false);
    }
    if (arg2.isInexactNumber() && arg1.isExactNumber()) {
      arg1 = engine.evalNumericFunction(arg1);
    }
    if (arg1.isInexactNumber() && arg2.isExactNumber()) {
      arg2 = engine.evalNumericFunction(arg2);
    }

    if (isSame(that)) {
      return IExpr.COMPARE_TERNARY.TRUE;
    } else {
      if (isConstantAttribute() && that.isConstantAttribute()) {
        return IExpr.COMPARE_TERNARY.FALSE;
      }
      if (isString() && that.isString()) {
        return IExpr.COMPARE_TERNARY.FALSE;
      }
    }
    if (arg2.isDirectedInfinity()) {
      if (arg1.isNumber()) {
        return IExpr.COMPARE_TERNARY.FALSE;
      }
      if (arg1.isDirectedInfinity()) {
        return arg1.equals(arg2) ? IExpr.COMPARE_TERNARY.TRUE : IExpr.COMPARE_TERNARY.FALSE;
      }
    }
    if (arg1.isDirectedInfinity()) {
      if (arg2.isNumber()) {
        return IExpr.COMPARE_TERNARY.FALSE;
      }
      if (arg2.isDirectedInfinity()) {
        return arg1.equals(arg2) ? IExpr.COMPARE_TERNARY.TRUE : IExpr.COMPARE_TERNARY.FALSE;
      }
    }

    if (arg1.isNumber() && arg2.isNumber()
        && (arg1 instanceof ApcomplexNum || arg2 instanceof ApcomplexNum
            || !(isFree(x -> x.isInexactNumber(), false)
                && that.isFree(x -> x.isInexactNumber(), false)))) {
      // Complex numbers, at least one of them inexact: the relative tolerance of the real numbers.
      // Two exact operands keep the absolute tolerance below, which takes the machine residue of
      // an identity for zero - unless the machine value underflowed and an arbitrary precision
      // value was computed for it, as for (Pi+I)^(-1000).
      return CompareUtil.isEqualWithTolerance((INumber) arg1, (INumber) arg2)
          ? IExpr.COMPARE_TERNARY.TRUE
          : IExpr.COMPARE_TERNARY.FALSE;
    }
    IExpr difference = engine.evaluate(F.Subtract(arg1, arg2));
    if (difference.isNumber()) {
      if (((INumber) difference).isZero(Config.DEFAULT_EQUALS_TOLERANCE)) {// Config.SPECIAL_FUNCTIONS_TOLERANCE))
        // the exact difference may be a tiny number: I*Pi == I*Pi+10^-20 is False
        final IExpr exactDifference = engine.evaluate(F.Subtract(this, that));
        return exactDifference.isExactNumber() && !exactDifference.isZero()
            ? IExpr.COMPARE_TERNARY.FALSE
            : IExpr.COMPARE_TERNARY.TRUE;
      }
      return IExpr.COMPARE_TERNARY.FALSE;
    }
    if (difference.isConstantAttribute()) {
      return IExpr.COMPARE_TERNARY.FALSE;
    }

    if (arg1.isNumber() && arg2.isNumber()) {
      return IExpr.COMPARE_TERNARY.FALSE;
    }

    return IExpr.COMPARE_TERNARY.UNDECIDABLE;
  }

  /**
   * Compare if <code>this == that</code>. Numerical values are not exactly compared.
   * <ul>
   * <li>return S.True if the comparison is <code>true</code></li>
   * <li>return S.False if the comparison is <code>false</code></li>
   * <li>return F.NIL if the comparison is undetermined (i.e. could not be evaluated)</li>
   * </ul>
   *
   * @param that the expression to compare with
   * @return <code>S.True, S.False</code> or <code>F.NIL</code>
   */
  default IExpr equalTo(IExpr that) {
    COMPARE_TERNARY temp = this.equalTernary(that, EvalEngine.get());
    return convertToExpr(temp);
  }

  /**
   * Numeric error function.
   * 
   * @return <i>erf(x)</i>
   */
  default IExpr erf() {
    return F.NIL;
  }

  /**
   * Numeric complementary error function.
   *
   * @return <i>erfc(x)</i>
   */
  default IExpr erfc() {
    return F.NIL;
  }

  /**
   * Numeric imaginary error function.
   *
   * @return <i>erfi(x)</i>
   */
  default IExpr erfi() {
    return F.NIL;
  }

  /**
   * Evaluate the expression in symbolic mode with the {@link EvalEngine} associated with the
   * current thread.
   * 
   * @return the evaluated expression or <code>this</code> if no evaluation was possible.
   */
  default IExpr eval() {
    return eval(EvalEngine.get());
  }

  /**
   * Evaluate the expression in symbolic mode with the specified {@link EvalEngine}.
   * 
   * @param engine
   * @return the evaluated expression or <code>this</code> if no evaluation was possible.
   */
  default IExpr eval(EvalEngine engine) {
    return engine.evaluate(this);
  }

  /**
   * Evaluate the expression to a Java <code>double</code> value and wrap the result in a
   * {@link Binary64} object.
   * 
   * @throws ArgumentTypeException
   */
  default Binary64 evalBinary64() throws ArgumentTypeException {
    return new Binary64(evalf());
  }

  /**
   * Evaluate the expression to a <code>org.hipparchus.complex.Complex</code> complex float value.
   * 
   * @return the complex float value
   * @throws ArgumentTypeException
   * @deprecated use {@link #evalfc()}
   */
  @Deprecated
  default Complex evalComplex() throws ArgumentTypeException {
    return EvalEngine.get().evalComplex(this);
  }

  /**
   * Evaluate the expression to a Java <code>double</code> value.
   * 
   * @return the double value
   * @throws ArgumentTypeException
   * @deprecated use {@link #evalf()}
   */
  @Deprecated
  default double evalDouble() throws ArgumentTypeException {
    return evalf();
  }

  /**
   * Evaluate the expression to a Java <code>double</code> value.
   *
   * @return the double value
   * @throws ArgumentTypeException
   */
  default double evalf() throws ArgumentTypeException {
    return EvalEngine.get().evalDouble(this);
  }

  /**
   * Evaluate the expression to a Java <code>double</code> value.
   * 
   * @param function maybe <code>null</code>; returns a substitution value for some expressions
   * @throws ArgumentTypeException
   */
  default double evalf(final Function<IExpr, IExpr> function) throws ArgumentTypeException {
    return EvalEngine.get().evalDouble(this, function);
  }

  /**
   * Evaluate the expression to a Java <code>double</code> value. In contrast to {@link #evalf()}
   * this method doesn't throw an {@link ArgumentTypeException}, but returns {@link Double#NaN} if
   * this expression cannot be converted into a machine-sized double value.
   *
   * <p>
   * Note that {@link Double#NaN} is also a legal result of a successful conversion (for example for
   * <code>Indeterminate</code>), so <code>Double.isNaN(...)</code> tests &quot;no usable numeric
   * value&quot; rather than &quot;conversion failed&quot;.
   *
   * @return the double value or {@link Double#NaN} if this expression cannot be converted
   */
  default double evalfNaN() {
    return EvalEngine.get().evalDoubleNaN(this);
  }

  /**
   * Evaluate the expression to a Java <code>double</code> value. In contrast to
   * {@link #evalf(Function)} this method doesn't throw an {@link ArgumentTypeException}, but
   * returns {@link Double#NaN} if this expression cannot be converted into a machine-sized double
   * value.
   *
   * @param function maybe <code>null</code>; returns a substitution value for some expressions
   * @return the double value or {@link Double#NaN} if this expression cannot be converted
   */
  default double evalfNaN(final Function<IExpr, IExpr> function) {
    return EvalEngine.get().evalDoubleNaN(this, function);
  }

  /**
   * Evaluate the expression to a <code>org.hipparchus.complex.Complex</code> complex float value.
   *
   * @return the complex float value
   * @throws ArgumentTypeException
   */
  default Complex evalfc() throws ArgumentTypeException {
    return EvalEngine.get().evalComplex(this);
  }

  /**
   * Evaluate the expression to a <code>org.hipparchus.complex.Complex</code> complex float value.
   *
   * @param function maybe <code>null</code>; returns a substitution value for some expressions
   * @return the complex float value
   * @throws ArgumentTypeException
   */
  default Complex evalfc(final Function<IExpr, IExpr> function) throws ArgumentTypeException {
    return EvalEngine.get().evalComplex(this, function);
  }

  /**
   * Evaluate the expression to a <code>org.hipparchus.complex.Complex</code> complex float value.
   * In contrast to {@link #evalfc()} this method doesn't throw an {@link ArgumentTypeException},
   * but returns {@link Complex#NaN} if this expression cannot be converted into a machine-sized
   * complex value.
   *
   * @return the complex float value or {@link Complex#NaN} if this expression cannot be converted
   */
  default Complex evalfcNaN() {
    return EvalEngine.get().evalComplexNaN(this);
  }

  /**
   * Evaluate the expression to a <code>org.hipparchus.complex.Complex</code> complex float value.
   * In contrast to {@link #evalfc(Function)} this method doesn't throw an
   * {@link ArgumentTypeException}, but returns {@link Complex#NaN} if this expression cannot be
   * converted into a machine-sized complex value.
   *
   * @param function maybe <code>null</code>; returns a substitution value for some expressions
   * @return the complex float value or {@link Complex#NaN} if this expression cannot be converted
   */
  default Complex evalfcNaN(final Function<IExpr, IExpr> function) {
    return EvalEngine.get().evalComplexNaN(this, function);
  }

  /**
   * Evaluate the expression in symbolic mode with the specified {@link EvalEngine}.
   * 
   * @param engine the evaluation engine
   * @return {@link F#NIL} if no evaluation was possible.
   */
  default IExpr evalNIL(EvalEngine engine) {
    return engine.evaluateNIL(this);
  }

  /**
   * Evaluate the expression to a <code>INumber</code> value.
   *
   * @return <code>null</code> if the conversion is not possible.
   */
  default INumber evalNumber() {
    if (isNumber()) {
      IExpr result = EvalEngine.get().evalNumericFunction(this, false);
      if (result.isNumber()) {
        return (INumber) result;
      }
    }
    return null;
  }

  /**
   * Evaluate the expression to a <code>IReal</code> value.
   *
   * @return <code>null</code> if the conversion is not possible.
   */
  default IReal evalReal() {
    if (isReal()) {
      return (IReal) this;
    }
    return null;
  }

  /**
   * Evaluate <code>this</code> expression. If the engine is in numerical mode, exact numeric
   * numbers are converted into numerical expressions. If the engine is in arbitrary precision mode,
   * the numbers are converted to {@link ApfloatNum} or {@link ApcomplexNum} objects.
   * 
   * @param engine the evaluation engine
   * @return the evaluated object or <code>F.NIL</code> if the evaluation is not possible (i.e. the
   *         evaluation doesn't change the object).
   */
  default IExpr evaluate(EvalEngine engine) {
    return F.NIL;
  }

  default IExpr evaluateHead(IAST ast, EvalEngine engine) {
    IExpr result = engine.evaluateNIL(this);
    if (result.isPresent()) {
      // set the new evaluated header !
      return ast.apply(result);
    }
    return F.NIL;
  }

  /**
   * Evaluate an expression if unequal {@link F#NIL} or otherwise return <code>other</code>
   * 
   * @param engine the evaluation engine
   * @param other the other expression
   * @return the evaluated expression or <code>other</code>, if <code>this</code> is
   *         <code>F.NIL</code>
   */
  default IExpr evaluateOrElse(EvalEngine engine, final IExpr other) {
    return engine.evaluate(this);
  }

  /**
   * If this expr is an {@link IAST}, check all elements by applying the <code>predicate</code> to
   * each argument in this {@link IAST} and return <code>true</code> if <b>one</b> of the arguments
   * starting from index <code>1</code> satisfy the predicate.
   *
   * @param predicate the predicate which filters each argument in this <code>AST</code>
   * @return the <code>true</code> if the predicate is true the first time or <code>false</code>
   *         otherwise
   */
  default boolean exists(Predicate<? super IExpr> predicate) {
    return false;
  }

  default boolean existsValue(Predicate<? super IExpr> predicate) {
    return false;
  }

  @Override
  default IExpr exp() {
    return S.Exp.of(this);
  }

  /**
   * Exponential integral E.
   * <p>
   * 
   * @param z The second argument.
   *
   * @return <i>E<sub>ν</sub>(z)</i>
   */
  default IExpr expIntegralE(IExpr z) {
    return F.NIL;
  }

  /**
   * Numerical exponential integral Ei.
   *
   * @return Ei(z)
   */
  default IExpr expIntegralEi() {
    return F.NIL;
  }

  @Override
  default IExpr expm1() {
    return S.Exp.of(this).subtract(F.C1);
  }

  /**
   * Get the second element of this <code>AST</code> list (i.e. get(2)). Return <code>F.NIL</code>
   * if this object isn't an <code>AST</code>. Use this method if the AST gives <code>true</code>
   * for the <code>isPower()</code> method.
   *
   * @return the second argument of the function represented by this <code>AST</code> or <code>F.NIL
   *     </code> if this object isn't an AST.
   */
  default IExpr exponent() {
    if (Config.FUZZ_TESTING) {
      if (!isAST(S.Power) && !isAST(S.Surd)) {
        throw new NullPointerException();
      }
    }
    return second();
  }

  default IExpr factorial() {
    return F.NIL;
  }

  @Override
  default ElemFactory<IExpr> factory() {
    return ExprRingFactory.CONST;
  }

  default IExpr fibonacci(IExpr arg2) {
    return F.NIL;
  }

  /**
   * Get the first element of this <code>AST</code> list (i.e. get(1)). Return {@link F#NIL} if this
   * object isn't an <code>AST</code>.
   *
   * @return the first argument of the function represented by this <code>AST</code> or
   *         {@link F#NIL}.
   * @throws IndexOutOfBoundsException if this is an <code>AST</code> without arguments
   * @see #last()
   * @see #rest()
   */
  default IExpr first() {
    if (size() > 1) {
      return get(1);
    }
    return F.NIL;
  }

  @Override
  default IExpr floor() {
    return S.Floor.of(this);
  }

  /**
   * <p>
   * If this expression is an {@link IAST}, check all elements by applying the
   * <code>predicate</code> to each {@link IAST#getRule(int)} argument in this {@link IAST} and
   * return <code>true</code> if <b>all</b> of the arguments starting from index <code>1</code>
   * satisfy the predicate.
   * <p>
   * If this expression is an {@link ISparseArray}, check all elements and if necessary the default
   * element by applying the <code>predicate</code> to each leaf in this {@link ISparseArray} and
   * return <code>true</code> if <b>all</b> of the leaves satisfy the predicate.
   *
   * @param predicate the predicate which filters each argument in this <code>AST</code>
   * @return <code>true</code> if the predicate is true for <b>all</b> elements or
   *         <code>false</code> otherwise
   */
  default boolean forAll(Predicate<? super IExpr> predicate) {
    return false;
  }

  /**
   * <p>
   * If this expression is an {@link IAST}, check all elements by applying the
   * <code>predicate</code> to each {@link IAST#get(int)} argument in this {@link IAST} and return
   * <code>true</code> if <b>all</b> of the arguments starting from index <code>1</code> satisfy the
   * predicate.
   * <p>
   * If this expression is an {@link ISparseArray}, check all elements and if necessary the default
   * element by applying the <code>predicate</code> to each leaf in this {@link ISparseArray} and
   * return <code>true</code> if <b>all</b> of the leaves satisfy the predicate.
   *
   * @param predicate the predicate which filters each argument in this <code>AST</code>
   * @return <code>true</code> if the predicate is true for <b>all</b> elements or
   *         <code>false</code> otherwise
   */
  default boolean forAllValues(Predicate<? super IExpr> predicate) {
    return false;
  }

  default boolean forAllLeaves(Predicate<? super IExpr> predicate) {
    return predicate.test(this);
  }

  /**
   * Numeric fresnel integral C.
   *
   * @return <i>C(x)</i>
   */
  default IExpr fresnelC() {
    return F.NIL;
  }

  /**
   * Numeric fresnel integral S.
   *
   * @return <i>S(x)</i>
   */
  default IExpr fresnelS() {
    return F.NIL;
  }

  /**
   * Return the {@link S#FullForm} of this expression
   *
   * @return the <code>FullForm()</code> of this expression
   */
  default String fullFormString() {
    return toString();
  }

  /**
   * Numeric gamma function.
   * 
   *
   * @return <code>&Gamma;(z)</code>.
   */
  default IExpr gamma() {
    return F.NIL;
  }

  /**
   * Numeric incomplete gamma function.
   * 
   * @param x The second operand.
   *
   * @return <code>&Gamma;(a, x)</code>.
   */
  default IExpr gamma(IExpr x) {
    return F.NIL;
  }

  /**
   * Numeric generalized incomplete gamma function.
   * 
   * @param x0 The second operand.
   * @param x1 The third operand.
   *
   * @return <code>&Gamma;(a, x0)</code> - <code>&Gamma;(a, x1)</code>.
   */
  default IExpr gamma(IExpr x0, IExpr x1) {
    return F.NIL;
  }

  /**
   * Return the Gaussian integer. If this is not a Gaussian integer return
   * <code>Optional.empty()</code>.
   * 
   * @return <code>Optional.empty()</code> if this is not a Gaussian integer
   */
  default Optional<GaussianInteger> gaussianInteger() {
    return Optional.empty();
  }

  /**
   * Return the Gaussian integers real and imaginary parts. If this is not a Gaussian integer return
   * <code>Optional.empty()</code>
   *
   * @return <code>Optional.empty()</code> if this is not a Gaussian integer
   */
  default Optional<IInteger[]> gaussianIntegers() {
    return Optional.empty();
  }

  @Override
  default IExpr gcd(IExpr that) {
    if (equals(that)) {
      return this;
    }
    // This is the ring-level GCD that JAS calls on polynomial coefficients, not the GCD() builtin,
    // which stays unevaluated on irrational arguments exactly as Wolfram's does. Take the rational
    // content first: without it 2 and 2*Sqrt(3) have no common divisor, and the content of
    // 2*x^2+2*Sqrt(3) is lost.
    IExpr content = NumberUtil.rationalContentGCD(this, that);
    if (!content.isOne()) {
      return content;
    }
    IExpr gcd = S.GCD.of(this, that);
    // An unevaluated GCD(...) node is not a ring element, and dividing a polynomial by it would
    // produce nonsense; report "no common divisor" instead.
    return gcd.isAST(S.GCD) ? F.C1 : gcd;
  }

  /**
   * @param arg2 the second argument
   * @return <code>GegenbauerC(this, arg2)</code>
   */
  default IExpr gegenbauerC(IExpr arg2) {
    return F.NIL;
  }

  /**
   * 
   * @param arg2 the second argument
   * @param arg3 the third argument
   * @return <code>GegenbauerC(this, arg2, arg3)</code>
   */
  default IExpr gegenbauerC(IExpr arg2, IExpr arg3) {
    return F.NIL;
  }

  /**
   * This implementation throws {@link IndexOutOfBoundsException}. Subclasses have to implement this
   * method, if their {@link #size()} method could be greater than 0.
   * <p>
   * Returns the element at the specified location in this {@code IAST}. If this is an
   * {@link IAssociation} return the value of the rule at the specified location.
   *
   * @param location the index of the element to return.
   * @return the element at the specified location.
   * @throws IndexOutOfBoundsException if {@code location < 0 || >= size()}
   */
  default IExpr get(int location) throws IndexOutOfBoundsException {
    throw new IndexOutOfBoundsException("Index: " + location + ", Size: " + size());
  }

  @Override
  default IExpr getAddendum() {
    return isFinite() ? subtract(re()) : zero();
  }

  /**
   * Return <code>this.get(position)</code> if <code>argSize() >= position</code>, otherwise return
   * <code>defaultValue</code>
   *
   * @return <code>this.get(position)</code> if <code>argSize() >= position</code>, otherwise return
   *         <code>defaultValue</code>
   */
  default IExpr getArg(int position, IExpr defaultValue) {
    return defaultValue;
  }


  /**
   * Get the element at the specified <code>index</code> if this object is of type
   * <code>IAST</code>. Otherwise return <code>Part(this, index)</code>.
   *
   * @param index the index of the element to return
   * @return the element at the specified <code>index</code>
   */
  default IExpr getAt(final int index) {
    return S.Part.of(this, F.ZZ(index));
  }

  @Override
  public default Field<IExpr> getField() {
    return F.EXPR_FIELD;
  }

  default IExpr getOptionalValue() {
    return null;
  }

  @Override
  default IExpr getPi() {
    return S.Pi;
  }

  /**
   * Evaluate the expression to a Java <code>double</code> value. If the conversion to a double
   * value is not possible, the method throws an exception.
   *
   * @return this expression converted to a Java <code>double</code> value.
   */
  @Override
  default double getReal() throws ArgumentTypeException {
    if (isInfinity()) {
      return Double.POSITIVE_INFINITY;
    } else if (isNegativeInfinity()) {
      return Double.NEGATIVE_INFINITY;
    }
    return evalf();
  }

  /**
   * Evaluate {@link S#Greater} directly if both arguments are real numbers, otherwise evaluate the
   * built-in <code>Greater</code> function.
   *
   * <ul>
   * <li>return {@link S#True} if the comparison is <code>true</code></li>
   * <li>return {@link S#False} if the comparison is <code>false</code></li>
   * </ul>
   * 
   * @param that the second argument
   * @return <code>S.True, S.False</code> or <code>Greater(this, that)</code>
   */
  default IExpr greater(final IExpr that) {
    if (isReal() && that.isReal()) {
      return ((IReal) this).isGT(((IReal) that)) ? S.True : S.False;
    }
    return F.Greater(this, that)//
        .eval();
  }

  /**
   * Evaluate {@link S#GreaterEqual} directly if both arguments are real numbers, otherwise evaluate
   * the built-in <code>GreaterEqual</code> function.
   * 
   * <ul>
   * <li>return {@link S#True} if the comparison is <code>true</code></li>
   * <li>return {@link S#False} if the comparison is <code>false</code></li>
   * </ul>
   * 
   * @param that the second argument
   * @return <code>S.True, S.False</code> or <code>GreaterEqual(this, that)</code>
   */
  default IExpr greaterEqual(final IExpr that) {
    if (isReal() && that.isReal()) {
      return ((IReal) this).isGE(((IReal) that)) ? S.True : S.False;
    }
    return F.GreaterEqual(this, that)//
        .eval();
  }

  /**
   * Compare if <code>this >= that</code:
   * <ul>
   * <li>return {@link S#True} if the comparison is <code>true</code></li>
   * <li>return {@link S#False} if the comparison is <code>false</code></li>
   * <li>return {@link F#NIL}if the comparison is undetermined (i.e. could not be evaluated)</li>
   * </ul>
   *
   * @param that the second argument
   * @return <code>S.True, S.False or F.NIL</code>
   */
  public default IExpr greaterEqualThan(IExpr that) {
    COMPARE_TERNARY temp =
        CompareUtil.CONST_GREATER_EQUAL.prepareCompare(this, that, EvalEngine.get());
    return convertToExpr(temp);
  }

  /**
   * Compare if <code>this >= that</code:
   * <ul>
   * <li>return {@link S#True} if the comparison is <code>true</code></li>
   * <li>return {@link S#False} if the comparison is <code>false</code></li>
   * <li>return {@link F#NIL}if the comparison is undetermined (i.e. could not be evaluated)</li>
   * </ul>
   * 
   * @param that the second argument
   * @return <code>S.True, S.False or F.NIL</code>
   */
  public default IExpr greaterEqualThan(int that) {
    return greaterEqualThan(F.ZZ(that));
  }

  /**
   * Compare if <code>this > that</code:
   * <ul>
   * <li>return {@link S#True} if the comparison is <code>true</code></li>
   * <li>return {@link S#False} if the comparison is <code>false</code></li>
   * <li>return {@link F#NIL}if the comparison is undetermined (i.e. could not be evaluated)</li>
   * </ul>
   *
   * @param that
   * @return <code>S.True, S.False or F.NIL</code>
   */
  public default IExpr greaterThan(IExpr that) {
    COMPARE_TERNARY temp = CompareUtil.CONST_GREATER.prepareCompare(this, that, EvalEngine.get());
    return convertToExpr(temp);
  }

  /**
   * Compare if <code>this > that</code:
   * <ul>
   * <li>return {@link S#True} if the comparison is <code>true</code></li>
   * <li>return {@link S#False} if the comparison is <code>false</code></li>
   * <li>return {@link F#NIL}if the comparison is undetermined (i.e. could not be evaluated)</li>
   * </ul>
   * 
   * @param that
   * @return <code>S.True, S.False or F.NIL</code>
   */
  public default IExpr greaterThan(int that) {
    return greaterThan(F.ZZ(that));
  }

  /**
   * @return <code>harmonicNumber(this)</code>
   */
  default IExpr harmonicNumber() {
    return F.NIL;
  }

  /**
   * @return <code>harmonicNumber(this, that)</code>
   */
  default IExpr harmonicNumber(IExpr that) {
    return F.NIL;
  }

  /**
   * Returns <code>true</code>, if <b>one of the elements</b> in the subexpressions or the
   * expression itself, match the collection of pattern-matching expressions. Calls
   * {@link #has(Predicate, boolean)} for each element in the collection.
   * 
   * @param collection a collection of pattern-matching expressions
   * @return <code>true</code> if one of the elements did match the pattern
   */
  default boolean has(Collection<IExpr> collection) {
    for (IExpr expr : collection) {
      if (has(expr, true)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Returns <code>true</code>, if <b>one of the elements</b> in the subexpressions or the
   * expression itself, did match the given pattern. Calls {@link #has(IExpr, boolean)}.
   *
   * @param pattern a pattern-matching expression
   * @return <code>true</code> if one of the elements did match the pattern
   */
  default boolean has(IExpr pattern) {
    return has(pattern, true);
  }

  default boolean has(IExpr... collection) {
    for (IExpr expr : collection) {
      if (has(expr, true)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Returns <code>true</code>, if <b>at least one of the elements</b> in the subexpressions or the
   * expression itself, match the given pattern.
   *
   * @param pattern a pattern-matching expression
   * @param heads if set to <code>false</code>, only the arguments of an IAST should be tested and
   *        not the <code>Head[]</code> element.
   * @return <code>true</code> if one of the elements did match the pattern
   */
  default boolean has(IExpr pattern, boolean heads) {
    if (pattern.isSymbol() || pattern.isNumber() || pattern.isString()) {
      return has(x -> x.equals(pattern), heads);
    }
    final IPatternMatcher matcher = new PatternMatcher(pattern);
    return has(matcher, heads);
  }

  /**
   * Returns <code>true</code>, if <b>at least one of the elements</b> in the subexpressions or the
   * expression itself, satisfy the given unary predicate.
   *
   * @param predicate a unary predicate
   * @param heads if set to <code>false</code>, only the arguments of an IAST should be tested and
   *        not the <code>Head[]</code> element.
   * @return <code>true</code> if one of the elements did match the pattern
   */
  default boolean has(Predicate<IExpr> predicate, boolean heads) {
    return predicate.test(this);
  }

  /**
   * Returns <code>false</code>, if <b>all of the elements</b> in the subexpressions or the
   * expression itself, aren't a symbolic or numerical complex number or a structure with complex
   * number arguments.
   *
   * @return <code>true</code> if this expression is a complex number or a structure with complex
   *         number arguments.
   */
  default boolean hasComplexNumber() {
    return !isFree(x -> (x.isComplex() || x.isComplexNumeric() || x == S.I || x.isAST(S.Complex)), //
        false);
  }

  default boolean hasFree(IExpr pattern) {
    return has(pattern, true);
  }

  default boolean hasFree(IExpr... collection) {
    for (IExpr expr : collection) {
      if (hasFree(expr)) {
        return true;
      }
    }
    return false;
  }

  /**
   * If this object is an instance of <code>IAST</code> get the first element (offset 0) of the
   * <code>IAST</code> list (i.e. <code>#get(0)</code> ). Otherwise return the specific header, i.e.
   * for <code>
   * integer number type => S.Integer, fraction number type => S.Rational, complex number type => S.Complex, ...
   * </code>
   *
   * @return the head of the expression, which must not be null.
   */
  public IExpr head();

  /**
   * Get the head of an expression and if it is a built-in symbol return the ID of this symbol,
   * otherwise return <code>-1</code> (ID.UNKNOWN)
   *
   * @return the ID of this built-in header symbol or <code>-1</code>
   */
  default int headID() {
    return isBuiltInFunction() ? //
        ((IBuiltInSymbol) head()).ordinal() : //
        ID.UNKNOWN;
  }

  default int validHeadID() {
    return isValidBuiltInFunction() ? //
        ((IBuiltInSymbol) head()).ordinal() : //
        ID.UNKNOWN;
  }

  /**
   * Test if <code>this</code> is an {@link IAST} and the <code>head</code> of this AST is a
   * {@link IBuiltInSymbol} those {@link IBuiltInSymbol#getEvaluator()} implements the interface
   * class and return the evaluator casted to type <code>T</code>.
   * 
   * @param interfaceClass the interface to check against.
   * @return the evaluator if it implements the interface, otherwise <code>null</code>
   */
  default <T> T headInstanceOf(Class<T> interfaceClass) {
    return null;
  }

  default IExpr hermiteH(IExpr arg2) {
    return F.NIL;
  }

  /**
   * A unique integer ID for the implementation of this expression
   *
   * @return a unique integer id for the implementation of this expression
   */
  public int hierarchy();

  /**
   * Numeric confluent hypergeometric function <i><sub>0</sub>F<sub>1</sub></i>.
   * 
   * @param x The second argument.
   *
   * @return <i><sub>0</sub>F<sub>1</sub>(; this; x)</i>
   */
  default IExpr hypergeometric0F1(IExpr x) {
    return F.NIL;
  }

  /**
   * Numeric regularized confluent hypergeometric function <i><sub>0</sub>F̃<sub>1</sub></i>.
   *
   * @param a The first argument.
   * @param x The second argument.
   *
   * @return <i><sub>0</sub>F̃<sub>1</sub>(; a; x)</i>
   */
  default IExpr hypergeometric0F1Regularized(IExpr arg2) {
    return F.NIL;
  }

  /**
   * Numeric Kummer confluent hypergeometric function <i><sub>1</sub>F<sub>1</sub></i>.
   * 
   * @param b The second argument.
   * @param x The third argument.
   *
   * @return <i><sub>1</sub>F<sub>1</sub>(this; b; x)</i>
   */
  default IExpr hypergeometric1F1(IExpr b, IExpr x) {
    return F.NIL;
  }

  /**
   * Numeric regularized Kummer confluent hypergeometric function <i><sub>1</sub>F̃<sub>1</sub></i>.
   *
   * @param a The first argument.
   * @param b The second argument.
   * @param x The third argument.
   *
   * @return <i><sub>1</sub>F̃<sub>1</sub>(a; b; x)</i>
   * @since 1.13.0
   */
  default IExpr hypergeometric1F1Regularized(IExpr b, IExpr x) {
    return F.NIL;
  }

  /**
   * Numeric hypergeometric function <i><sub>2</sub>F<sub>1</sub></i>.
   *
   * @param b The second argument.
   * @param c The third argument.
   * @param x The fourth argument.
   *
   * @return <i><sub>2</sub>F<sub>1</sub>(this, b; c; x)</i>
   */
  default IExpr hypergeometric2F1(IExpr b, IExpr c, IExpr x) {
    return F.NIL;
  }

  /**
   * Numeric regularized hypergeometric function <i><sub>2</sub>F̃<sub>1</sub></i>.
   *
   * @param a The first argument.
   * @param b The second argument.
   * @param c The third argument.
   * @param x The fourth argument.
   *
   * @return <i><sub>2</sub>F̃<sub>1</sub>(a, b; c; x)</i>
   */
  default IExpr hypergeometric2F1Regularized(IExpr b, IExpr c, IExpr x) {
    return F.NIL;
  }

  /**
   * Numeric Tricomi's confluent hypergeometric function <i>U</i>.
   * 
   * @param b The second argument.
   * @param x The third argument.
   *
   * @return <i>U(this, b, x)</i>
   */
  default IExpr hypergeometricU(IExpr b, IExpr x) {
    return F.NIL;
  }

  @Override
  default IExpr hypot(IExpr y) throws MathIllegalArgumentException {
    return S.Sqrt.of(F.Plus(F.Sqr(this), F.Sqr(y)));
  }

  /**
   * If this expression unequals <code>F.NIL</code>, invoke the specified consumer with the <code>
   * this</code> object, otherwise return <code>F#NIL</code>.
   *
   * @param function function to be executed if this expression unequals <code>F.NIL</code>
   * @see java.util.Optional#ifPresent(Consumer)
   */
  default IExpr ifPresent(Function<? super IExpr, IExpr> function) {
    return this.isPresent() ? function.apply(this) : F.NIL;
  }

  /**
   * Return the imaginary part of this expression if possible. Otherwise return <code>Im(this)
   * </code>.
   *
   * @return real part
   */
  public default IExpr im() {
    return S.Im.of(this);
  }

  /**
   * Returns an <code>IExpr</code> whose value is <code>(this + 1)</code>. Calculates <code>
   * F.eval(F.Plus(this, C1))</code> in the common case and uses a specialized implementation for
   * derived number classes.
   *
   * @return <code>this + 1</code>
   */
  default IExpr inc() {
    return plus(F.C1);
  }

  /**
   * If this is of type {@link IAST}, find the first argument position, which equals <code>expr
   * </code>. The search starts at index <code>1</code>. Otherwise return <code>-1</code>.
   *
   * <p>
   * <b>Note</b>: If this is an <code>IAssociation</code> the position of the rule will be searched.
   *
   * @param expr
   * @return <code>-1</code> if no position was found
   */
  default int indexOf(final IExpr expr) {
    return -1;
  }

  /**
   * If this is of type {@link IAST}, find the first argument position, which fulfills the <code>
   * predicate</code>. The search starts at index <code>1</code>. Otherwise return <code>-1</code>.
   *
   * <p>
   * <b>Note</b>: If this is an <code>IAssociation</code> the position of the rule will be searched.
   *
   * @param predicate
   * @return the index of the first occurrence of the specified predicate, or <code>-1</code> if no
   *         position was found
   */
  default int indexOf(Predicate<? super IExpr> predicate) {
    return indexOf(predicate, 1);
  }

  /**
   * If this is of type {@link IAST}, find the first argument position, which fulfills the <code>
   * predicate</code>. The search starts at index <code>fromIndex</code>. Otherwise return <code>-1
   * </code>.
   *
   * @param predicate
   * @param fromIndex
   * @return the index of the first occurrence of the specified predicate, starting at the specified
   *         index, or <code>-1</code> if no position was found
   */
  default int indexOf(Predicate<? super IExpr> predicate, int fromIndex) {
    return -1;
  }

  /**
   * Return the internal Java form of this expression.
   *
   * @param symbolsAsFactoryMethod if <code>true</code> use the <code>F.symbol()</code> method,
   *        otherwise print the symbol name.
   * @param depth the recursion depth of this call. <code>0</code> indicates &quot;recurse without a
   *        limit&quot;.
   * @return the internal Java form of this expression
   */
  default CharSequence internalFormString(boolean symbolsAsFactoryMethod, int depth) {
    return toString();
  }

  /**
   * Return the internal Java form of this expression.
   *
   * @param properties the settings to use for code generation.
   * @param depth the recursion depth of this call. <code>0</code> indicates &quot;recurse without a
   *        limit&quot;.
   * @param variables TODO
   * @return the internal Java form of this expression
   */
  default CharSequence internalJavaString(SourceCodeProperties properties, int depth,
      Function<ISymbol, ? extends CharSequence> variables) {
    return toString();
  }

  /**
   * Return the internal Scala form of this expression.
   *
   * @param symbolsAsFactoryMethod if <code>true</code> use the <code>F.symbol()</code> method,
   *        otherwise print the symbol name.
   * @param depth the recursion depth of this call. <code>0</code> indicates &quot;recurse without a
   *        limit&quot;.
   * @return the internal Scala form of this expression
   */
  default CharSequence internalScalaString(boolean symbolsAsFactoryMethod, int depth) {
    return toString();
  }

  /**
   * If this is a slot return the slot number, otherwise return {@link F#CN1} (value -1)
   * 
   */
  default IInteger intSlot() {
    return F.CN1;
  }

  /**
   * Returns the multiplicative inverse of this object. It is the object such as <code>
   * this.times(this.inverse()) == ONE </code>, with <code>ONE</code> being the multiplicative
   * identity. Calculates <code>F.eval(F.Power(this, F.CN1))</code> in the common case and uses a
   * specialized implmentation for derived number classes.
   *
   * @return <code>ONE / this</code>.
   */
  @Override
  default IExpr inverse() {
    return power(F.CN1);
  }

  /**
   * Inverse error function.
   *
   * @param x The argument.
   *
   * @return erf<sup>−1</sup>(x) or {@link F#NIL} if <code>|x|</code> is &ge; 1.
   */
  default IExpr inverseErf() {
    if (isOne()) {
      return F.CInfinity;
    }
    if (isMinusOne()) {
      return F.CNInfinity;
    }
    return F.NIL;
  }

  /**
   * Inverse complementary error function.
   *
   * @param x The argument.
   *
   * @return erfc<sup>−1</sup>(x) or {@link F#NIL} if <code>x</code> is &le; 0 or &ge; 2.
   * 
   */
  default IExpr inverseErfc() {
    if (isZero()) {
      return F.CInfinity;
    }
    if (isNumEqualInteger(F.C2)) {
      return F.CNInfinity;
    }
    return F.NIL;
  }

  /**
   * Test if this expression is the function <code>Abs(&lt;arg&gt;)</code> by checking the head is
   * equal to {@link S#Abs} and the function contains only one argument.
   *
   */
  default boolean isAbs() {
    return false;
  }

  default COMPARE_TERNARY isAlgebraic() {
    return COMPARE_TERNARY.UNDECIDABLE;
  }

  /**
   * Test if this expression and all subexpressions are already expanded i.e. all <code>
   * Plus, Times, Power</code> (sub-)expressions are expanded.
   *
   */
  default boolean isAllExpanded() {
    return true;
  }

  /**
   * Test if this expression is the <code>Alternatives</code> function <code>
   * Alternatives[&lt;pattern1&gt;, &lt;pattern2&gt;, ...]</code>
   *
   * @return <code>true</code> if this expression is the <code>Alternatives()</code> function
   */
  default boolean isAlternatives() {
    return false;
  }

  /**
   * Test if this expression is the function <code>And[&lt;arg&gt;,...]</code> and has at least 2
   * arguments.
   *
   */
  default boolean isAnd() {
    return false;
  }

  /**
   * Test if this expression is the function <code>ArcCos[&lt;arg&gt;]</code>
   *
   */
  default boolean isArcCos() {
    return false;
  }

  /**
   * Test if this expression is the function <code>ArcCosh[&lt;arg&gt;]</code>
   *
   */
  default boolean isArcCosh() {
    return false;
  }

  /**
   * Test if this expression is the function <code>ArcSin[&lt;arg&gt;]</code>
   *
   */
  default boolean isArcSin() {
    return false;
  }

  /**
   * Test if this expression is the function <code>ArcSinh[&lt;arg&gt;]</code>
   *
   */
  default boolean isArcSinh() {
    return false;
  }

  /**
   * Test if this expression is the function <code>ArcTan[&lt;arg&gt;]</code>
   *
   */
  default boolean isArcTan() {
    return false;
  }

  /**
   * Test if this expression is the function <code>ArcTanh[&lt;arg&gt;]</code>
   *
   */
  default boolean isArcTanh() {
    return false;
  }

  /**
   * Test if this AST is an association <code>&lt;|a-&gt;b, c-&gt;d|&gt;</code>(i.e. type <code>
   * AssociationAST</code>)
   *
   */
  default boolean isAssociation() {
    return false;
  }

  /**
   * Test if this expression is an AST function, which contains a <b>header element</b> (i.e. the
   * function name) at index position <code>0</code> and some optional <b>argument elements</b> at
   * the index positions <code>1..n</code>. Therefore this expression is no <b>atomic
   * expression</b>.
   *
   * @see #isAtom()
   */
  default boolean isAST() {
    return false;
  }

  /**
   * Test if this expression is an AST function, which contains the given <b>header element</b> at
   * index position <code>0</code> and some optional <b>argument elements</b> at the index positions
   * <code>1..argSize()</code>. Therefore this expression is not an <b>atomic expression</b>.
   *
   * @param header the header element at position 0, which should be tested
   * 
   * @see #isAST(IExpr)
   */
  default boolean isAST(final IBuiltInSymbol header) {
    return false;
  }

  /**
   * Test if this expression is an {@link IAST} function, which contains the given <b>header
   * element</b> at index position <code>0</code> and optional <b>argument elements</b> at the index
   * positions <code>1..(length-1)</code>. If this test gives <code>true</code> this expression is
   * not an <b>atomic expression</b>.
   *
   * @param header the header element at position 0, which should be tested
   * @param length the size the AST expression must have (<b>inclusive head element</b>)
   * 
   * @see #isAtom()
   */
  default boolean isAST(final IBuiltInSymbol header, int length) {
    return false;
  }

  /**
   * Test if this expression is an AST function, which contains the given <b>header element</b> at
   * index position <code>0</code> and some optional <b>argument elements</b> at the index positions
   * <code>1..argSize()</code>. Therefore this expression is not an <b>atomic expression</b>.
   *
   * @param header the header element at position 0, which should be tested
   * 
   * @see #isAtom()
   */
  default boolean isAST(IExpr header) {
    return false;
  }

  /**
   * Test if this expression is an {@link IAST} function, which contains the given <b>header
   * element</b> at index position <code>0</code> and optional <b>argument elements</b> at the index
   * positions <code>1..(length-1)</code>. If this test gives <code>true</code> this expression is
   * not an <b>atomic expression</b>.
   *
   * @param header the header element at position 0, which should be tested
   * @param length the size the AST expression must have (<b>inclusive head element</b>)
   * 
   * @see #isAtom()
   */
  default boolean isAST(IExpr header, int length) {
    return false;
  }

  /**
   * Test if this expression is an {@link IAST} function, which contains the given <b>header
   * element</b> at index position <code>0</code> and optional <b>argument elements</b> at the index
   * positions <code>1..(length-1)</code>. If this test gives <code>true</code> this expression is
   * not an <b>atomic expression</b>.
   * <p>
   * <b>Note:</b> If the arguments length <code>argLength</code> is shorter than the tested
   * <code>IAST</code> length only the first <code>argLength</code> arguments are compared with
   * {@link #equals(Object)}. A <code>null</code> value argument skips the equals test.
   *
   * @param header the header element at position 0, which should be tested
   * @param length the size the AST expression must have
   * @param args the arguments of this AST which should be tested, if they are equal, a <code>null
   *     </code> value argument skips the equals check.
   * 
   * @see #isAtom()
   */
  default boolean isAST(IExpr header, int length, IExpr... args) {
    return false;
  }

  /**
   * Test if this expression is an {@link IAST} function, which contains the given <b>header
   * element</b> at index position <code>0</code> and optional <b>argument elements</b> at the index
   * positions <code>1..(length-1)</code>. If this test gives <code>true</code> this expression is
   * not an <b>atomic expression</b>.
   *
   * @param header the header element at position 0, which should be tested
   * @param minLength the minimum size the AST expression must have
   * @param maxLength the maximum size the AST expression must have
   * 
   * @see #isAtom()
   */
  default boolean isAST(IExpr header, int minLength, int maxLength) {
    return false;
  }

  default boolean isAST(IExpr header, int length, Predicate<IExpr> pred) {
    return false;
  }

  /**
   * Test if this expression is an {@link IAST} function, where the string representation of the
   * <b>header element</b> at index position <code>0</code> equals the given <code>symbol</code> and
   * some optional <b>argument elements</b> at the index positions <code>1..(size()-1)</code>. If
   * this test gives <code>true</code> this expression is not an <b>atomic expression</b>.
   *
   * <p>
   * Example: <code>isAST("Sin")</code> gives <code>true</code> for <code>Sin(Pi/2)</code>.
   *
   * <p>
   * <b>Note:</b> this is a performance critical method, only use it in special cases like for
   * example UI handling etc.
   *
   * @param headerStr string representation of the <b>header element</b> at index position <code>0
   *     </code>
   * 
   * @see #isAtom()
   */
  default boolean isAST(String headerStr) {
    return false;
  }

  /**
   * Test if this expression is an {@link IAST} function, where the string representation of the
   * <b>header element</b> at index position <code>0</code> equals the given <code>symbol</code> and
   * some optional <b>argument elements</b> at the index positions <code>1..(length-1)</code>.<br>
   * Therefore this expression is no <b>atomic expression</b>. <br>
   * Example: <code>isAST("Sin", 2)</code> gives <code>true</code> for <code>Sin(0)</code>.
   *
   * @param headerStr string representation of the <b>header element</b> at index position <code>0
   *     </code>
   * @param length the size the AST expression must have
   * 
   * @see #isAtom()
   */
  default boolean isAST(String headerStr, int length) {
    return false;
  }

  /**
   * Test if this expression is an {@link IAST} function, which contains a <b>header element</b>
   * (i.e. the function name) at index position <code>0</code> and no <b>argument elements</b>. <br>
   * Therefore this expression is no <b>atomic expression</b>.
   *
   * @see #isAtom()
   */
  default boolean isAST0() {
    return false;
  }

  /**
   * Test if this expression is an {@link IAST} function, which contains a <b>header element</b>
   * (i.e. the function name) at index position <code>0</code> and one <b>argument element</b> at
   * the index position <code>1</code>.<br>
   * Therefore this expression is no <b>atomic expression</b>.
   *
   * @see #isAtom()
   */
  default boolean isAST1() {
    return false;
  }

  /**
   * Test if this expression is an {@link IAST} function, which contains a <b>header element</b>
   * (i.e. the function name) at index position <code>0</code> and two <b>argument elements</b> at
   * the index positions <code>1, 2</code>.<br>
   * Therefore this expression is no <b>atomic expression</b>.
   *
   * @see #isAtom()
   */
  default boolean isAST2() {
    return false;
  }

  /**
   * Test if this expression is an {@link IAST} function, which contains a <b>header element</b>
   * (i.e. the function name) at index position <code>0</code> and three <b>argument elements</b> at
   * the index positions <code>1, 2, 3</code>.<br>
   * Therefore this expression is no <b>atomic expression</b>.
   * 
   * @see #isAtom()
   */
  default boolean isAST3() {
    return false;
  }

  /**
   * Test if this expression is an {@link IAST} function or an {@link IAssociation}, which contains
   * a <b>header element</b> (i.e. the function name) at index position <code>0</code> and some
   * optional <b>argument elements</b> at the index positions <code>1..n</code>.
   * 
   */
  default boolean isASTOrAssociation() {
    return false;
  }

  /**
   * Test if this expression is an {@link IAST} function, which contains the given <b>header
   * element</b> at index position <code>0</code> and optional <b>argument elements</b> at the index
   * positions <code>1..n</code>. <code>n</code> must be greater equal than the given
   * <code>length</code>.<br>
   * Therefore this expression is no <b>atomic expression</b>.
   *
   * @param header the header element at position 0, which should be tested
   * @param length the size the AST expression must have
   * 
   * @see #isAtom()
   */
  default boolean isASTSizeGE(IExpr header, int length) {
    return false;
  }

  /**
   * Test if this expression is an atomic expression (i.e. no AST expression)
   */
  default boolean isAtom() {
    return true;
  }

  /**
   * Test if this expression is an atomic constant (i.e. {@link INumber} or {@link IStringX} object)
   */
  default boolean isAtomicConstant() {
    return this instanceof IAtomicConstant;
  }

  /**
   * Test if this expression is the symbol {@link S#Automatic}
   */
  default boolean isAutomatic() {
    return false;
  }

  /**
   * Test if this expression is a <code>Blank[]</code> object
   */
  default boolean isBlank() {
    return false;
  }

  /**
   * Test if this expression is a <code>Block</code>, <code>Module</code>, <code>With</code> or
   * <code>CompoundExpression</code> whose value ends in a condition <code>value /; test</code>,
   * through nested scopes and statement sequences: <code>(s; value /; test)</code>,
   * <code>Module({..}, s; value /; test)</code>. As the right-hand side of a delayed rule such an
   * expression applies only where the test gives <code>True</code>.
   */
  default boolean isBlockModuleOrWithCondition() {
    return false;
  }

  /**
   * Test if this expression is a boolean formula (i.e. a symbol or a boolean function <code>
   * And, Equivalent, Nand, Nor, Not, Or, Xor</code> where all arguments are also &quot;boolean
   * formulas&quot;)
   *
   * @return <code>true</code>, if the given expression is a boolean formula or a symbol.
   * @see #isRealResult()
   */
  default boolean isBooleanFormula() {
    return false;
  }

  /**
   * Test if this expression is a <code>IBuiltInSymbol</code> symbol and the evaluator implements
   * <code>IBooleanFormula</code>.
   */
  default boolean isBooleanFormulaSymbol() {
    return false;
  }

  /**
   * Test if this expression is a boolean function with head <code>
   * And, Equivalent, Nand, Nor, Not, Or, Xor</code>.
   */
  default boolean isBooleanFunction() {
    return false;
  }

  /**
   * Test if this expression is a boolean function (i.e. a symbol or a boolean function like for
   * example <code>
   * And, Equivalent, Equal, Greater, GreaterEqual, Less, LessEqual, Nand, Nor, Not, Or, Xor,...
   * </code> where all arguments are also &quot;boolean functions&quot;) or a symbol or some builtin
   * predicates like for example <code>IntegerQ, EvenQ, PrimeQ,....</code>
   *
   * @return <code>true</code>, if the given expression is a boolean function or a symbol.
   * @see #isRealResult()
   */
  default boolean isBooleanResult() {
    if (AbstractAssumptions.assumeBoolean(this) == S.True) {
      return true;
    }
    return isBooleanFormula();
  }

  /**
   * Test if this expression is a built-in function (i.e. <code>this instanceof IAST</code> and
   * <code>head() instanceof IBuiltInSymbol</code>)
   */
  default boolean isBuiltInFunction() {
    return false;
  }

  /**
   * Test if this expression is a built-in function (i.e. <code>this instanceof IAST</code> and
   * <code>head() instanceof IBuiltInSymbol</code>) and the number of arguments are allowed for this
   * function.
   */
  default boolean isValidBuiltInFunction() {
    return false;
  }

  /**
   * Test if this expression is a symbol (instanceof {@link BuiltInSymbol}, {@link BuiltInDummy},
   * {@link IBuiltInSymbol})
   */
  default boolean isBuiltInSymbol() {
    return this instanceof IBuiltInSymbol;
  }

  /**
   * Test if this expression is a symbol, which has an int ID number in {@link ID} (also instanceof
   * {@link BuiltInSymbol})
   */
  default boolean isBuiltInSymbolID() {
    return this instanceof BuiltInSymbol;
  }

  /**
   * Test if this expression is a comparator function (i.e. a function with head <code>
   * Equal, Equivalent, Greater, GreaterEqual, Less, LessEqual, Inequlity, SameQ, Unequal, UnsameQ
   * </code> and size greater 2)
   *
   * @return <code>true</code>, if the given expression is a comparator function.
   */
  default boolean isComparatorFunction() {
    return false;
  }

  /**
   * Test if this expression is a <code>IBuiltInSymbol</code> symbol and the evaluator implements
   * <code>IComparatorFunction</code>.
   */
  default boolean isComparatorFunctionSymbol() {
    return false;
  }

  /**
   * Test if this expression is a symbolic complex number (i.e. <code>instanceof IComplex</code>)
   */
  default boolean isComplex() {
    return this instanceof IComplex;
  }

  /**
   * Test if this expression is representing ComplexInfinity (i.e. DirectedInfinity[])
   */
  default boolean isComplexInfinity() {
    return false;
  }

  /**
   * Test if this expression is a numeric complex number (i.e. <code>instanceof IComplexNum</code>)
   */
  default boolean isComplexNumeric() {
    return this instanceof IComplexNum;
  }

  /**
   * Test if this expression is the Condition function <code>Condition[&lt;arg1&gt;, &lt;arg2&gt;]
   * </code>
   */
  default boolean isCondition() {
    return false;
  }

  /**
   * Test if this expression is the ConditionalExpression function <code>
   * ConditionalExpression[&lt;arg1&gt;, &lt;arg2&gt;]</code>
   */
  default boolean isConditionalExpression() {
    return false;
  }

  /**
   * Test if this expression is the function <code>Conjugate[&lt;arg&gt;]</code>
   */
  default boolean isConjugate() {
    return false;
  }

  /**
   * Test if this expression is a symbol with attribute <code>Constant</code>. Therefore numbers
   * return <code>false</code> for this method!
   * 
   * @see #isRealResult()
   * @see #isNumericFunction(boolean)
   */
  default boolean isConstantAttribute() {
    return false;
  }

  /**
   * Test if this expression is a continuous distribution AST (i.e. evakuator is instanceof
   * {@link IContinuousDistribution}
   */
  default boolean isContinuousDistribution() {
    return false;
  }

  /**
   * Test if this expression is a {@link IBuiltInSymbol} symbol and the evaluator implements
   * {@link ICoreFunctionEvaluator}.
   */
  default boolean isCoreFunctionSymbol() {
    return false;
  }

  /**
   * Test if this expression is the function <code>Cos[&lt;arg&gt;]</code>
   *
   */
  default boolean isCos() {
    return false;
  }

  /**
   * Test if this expression is the function <code>Cosh[&lt;arg&gt;]</code>
   */
  default boolean isCosh() {
    return false;
  }

  /**
   * Test if this AST is a <code>Dataset</code> (i.e. instance of <code>IASTDataset</code>).
   */
  default boolean isDataset() {
    return this instanceof IASTDataset;
  }

  /**
   * Test if this expression is the function <code>Defer[&lt;arg&gt;]</code>
   */
  default boolean isDefer() {
    return false;
  }

  /**
   * Test if this expression is a <code>Derivative[number, ...][symbol][arg,...]</code> or <code>
   * Derivative[number][symbol]</code> expression and return the corresponding <code>IAST</code>
   * structures.
   *
   * <ul>
   * <li>The expression at index <code>[0]</code> contains the <code>Derivative[number, ...]
   *       </code> AST part.
   * <li>The expression at index <code>[1]</code> contains the <code>Derivative[...][symbol]
   *       </code> AST part.
   * <li>The expression at index <code>[2]</code> contains the <code>
   *       Derivative[...][...][arg, ...]</code> AST part, if available.
   * </ul>
   *
   * <p>
   * <b>Note:</b> the result at index <code>[2]</code> maybe <code>null</code> , if no argument is
   * available.
   *
   * @return <code>null</code> if the expression is not a <code>
   *     Derivative[number, ...][symbol][arg, ...]</code> or <code>Derivative[number, ...][symbol]
   *     </code> expression.
   */
  default IAST[] isDerivative() {
    return null;
  }

  /**
   * Test if this expression is a <code>Derivative[number][symbol][arg]</code> or <code>
   * Derivative[number][symbol]</code> expression with one argument and return the corresponding
   * <code>IAST</code> structures.
   *
   * <ul>
   * <li>The expression at index <code>[0]</code> contains the <code>Derivative[number,...]</code>
   * AST part.
   * <li>The expression at index <code>[1]</code> contains the <code>Derivative[...][symbol]
   *       </code> AST part.
   * <li>The expression at index <code>[2]</code> contains the <code>Derivative[...][...][arg]
   *       </code> AST part, if available.
   * </ul>
   *
   * <p>
   * <b>Note:</b> the result at index <code>[2]</code> maybe <code>null</code> , if no argument is
   * available.
   *
   * @return <code>null</code> if the expression is not a <code>Derivative[number][symbol][arg]
   *     </code> or <code>Derivative[number][symbol]</code> expression.
   */
  default IAST[] isDerivativeAST1() {
    return null;
  }

  /**
   * Test if this expression is representing a DirectedInfinity (i.e. <code>
   * Infinity->DirectedInfinity[1]</code>, <code>-Infinity->DirectedInfinity[-1]</code>, <code>
   * ComplexInfinity->DirectedInfinity[]</code>)
   */
  default boolean isDirectedInfinity() {
    return false;
  }

  /**
   * Test if this expression is representing a {@link S#DirectedInfinity} which is a positive real
   * multiple of the complex number <code>x</code>.
   *
   * @param x
   */
  default boolean isDirectedInfinity(INumber x) {
    return false;
  }

  /**
   * Test if this expression is a discrete distribution AST (i.e. BinomialDistribution(),
   * PoissonDistribution(),...)
   */
  default boolean isDiscreteDistribution() {
    return false;
  }

  /**
   * Test if this expression is a distribution AST (i.e. NormalDistribution(),
   * PoissonDistribution(),...)
   */
  default boolean isDistribution() {
    return false;
  }

  /**
   * Test if this expression equals <code>E</code> (base of the natural logarithm; approximately
   * equal to 2.71828...) in symbolic or numeric mode. <br>
   * See <a href="http://en.wikipedia.org/wiki/E_%28mathematical_constant%29">e (mathematical
   * constant)</a>
   */
  default boolean isE() {
    return false;
  }

  /**
   * Test if this expression is an DirectedEdge, UndirectedEdge, Rule, TwoWayRule.
   */
  default boolean isEdge() {
    return false;
  }

  /**
   * Test if this expression is an {@link IAST} and contains no argument
   */
  default public boolean isEmpty() {
    return false;
  }

  default boolean isEmptyIntervalData() {
    return false;
  }

  /**
   * Test if this expression is an empty list (i.e. a list <code>{}</code>)
   */
  default boolean isEmptyList() {
    return false;
  }

  /**
   * Test if this expression is the function <code>Equal[&lt;arg1&gt;, &lt;arg2&gt;]</code>
   */
  default boolean isEqual() {
    return false;
  }

  /**
   * Check if this is an even {@link IInteger}.
   *
   * @return <code>true</code> if this is an even {@link IInteger}.
   */
  default boolean isEven() {
    return false;
  }

  /**
   * Check if this expression is an even integer result otherwise return false.
   *
   * @return <code>true</code> if this is an even integer result.
   */
  default boolean isEvenResult() {
    if (isInteger()) {
      return ((IInteger) this).isEven();
    }
    if (isIntegerResult()) {
      if (isTimes()) {
        IAST timesAST = (IAST) this;
        if (timesAST.exists(x -> x.isInteger() && ((IInteger) x).isEven())) {
          return true;
        }
        // two integer factors which differ by an odd number: one of them is even
        for (int i = 1; i < timesAST.size(); i++) {
          IExpr f = timesAST.get(i);
          if (!f.isPlus() && !f.isSymbol()) {
            continue;
          }
          for (int j = i + 1; j < timesAST.size(); j++) {
            IExpr g = timesAST.get(j);
            if (g.isPlus() || g.isSymbol()) {
              IExpr difference = g.subtract(f);
              if (difference.isInteger() && ((IInteger) difference).isOdd()) {
                return true;
              }
            }
          }
        }
      }
    }
    IExpr value = AbstractAssumptions.assumeFunctionValue(F.Mod(this, F.C2));
    if (value.isZero()) {
      return true;
    }

    return false;
  }

  /**
   * Test if this expression is an exact number. I.e. an instance of type <code>IRational</code> or
   * <code>IComplex</code>.
   */
  default boolean isExactNumber() {
    return this instanceof IRational || this instanceof IComplex;
  }

  /**
   * Test if this expression is the <code>Except</code> function <code>Except(&lt;pattern1&gt;)
   * </code> or <code>Except(&lt;pattern1&gt;, &lt;pattern2&gt;)</code>
   */
  default boolean isExcept() {
    return false;
  }

  /**
   * Test if this expression is the function <code>E^&lt;x&gt;</code> or in full form <code>
   * Power[E, &lt;x&gt;]</code>
   */
  default boolean isExp() {
    return isPower() && first().isE();
  }

  /**
   * Test if this expression is already expanded i.e. <code>Plus, Times, Power</code> expression is
   * expanded.
   */
  default boolean isExpanded() {
    return true;
  }

  /**
   * Test if this expression is the function <code>Power[&lt;arg1&gt;, 1/2]</code> (i.e. <code>
   * Sqrt[&lt;arg1&gt;]</code>) or <code>-Power[&lt;arg1&gt;, 1/2]</code> (i.e. <code>
   * -Sqrt[&lt;arg1&gt;]</code>)
   *
   * @return <code>true</code> if this expression is a square root function
   */
  default boolean isFactorSqrtExpr() {
    if (isSqrt()) {
      IExpr base = first();
      if (base.isRational() && base.isPositive()) {
        return true;
      }
      return false;
    }
    if (isTimes() && first().isRational() && size() == 3) {
      IExpr factor2 = second();
      if (factor2.isSqrt() && factor2.first().isRational() && factor2.first().isPositive()) {
        return true;
      }
    }
    return false;
  }

  /**
   * Test if this expression equals the symbol {@link S#False}.
   *
   * @return <code>true</code> if the expression equals symbol {@link S#False} and <code>false
   *     </code> in all other cases.
   */
  default boolean isFalse() {
    return false;
  }

  /**
   * Test if <code>this</code> is representing a symbolic or numeric finite expression.
   * 
   * @see #isInfinite()
   * @see #isInfinity()
   * @see #isNegativeInfinity()
   */
  @Override
  default boolean isFinite() {
    return !isDirectedInfinity();
  }

  /**
   * Test if this expression is an {@link IAST} list, which contains a <b>header element</b> (i.e. a
   * function symbol like for example <code>Dot, Plus or Times</code>) with attribute
   * {@link ISymbol#FLAT} at index position <code>0</code> and some optional <b>argument
   * elements</b> at the index positions <code>1..(size()-1)</code>.
   * <p>
   * Examples for <code>Flat</code> functions are <code>
   * Dot[], Plus[] or Times[]</code>. Therefore this expression is no <b>atomic expression</b>.
   *
   * @see #isAtom()
   */
  default boolean isFlatAST() {
    return false;
  }

  /**
   * Test if this expression is a fractional number, but no integer number.
   *
   */
  default boolean isFraction() {
    return this instanceof IFraction;
  }

  /**
   * Returns <code>true</code>, if <b>all of the elements</b> (including the head expression) in the
   * subexpressions or the expression itself, did not match the given pattern. Calls <code>
   * isFree(pattern, true)</code>.
   *
   * @param pattern a pattern-matching expression
   * @return <code>true</code> if the expression is free of the given pattern.
   */
  default boolean isFree(IExpr pattern) {
    return isFree(pattern, true);
  }

  /**
   * Test if this expression is built from sums, products and positive integer powers of atoms which
   * fulfill <code>atom</code>: the shape of a polynomial whose variables and coefficients are what
   * <code>atom</code> accepts. A negative or a non-integer exponent, or any other function, isn't
   * accepted. <code>atom</code> is tested first, so an expression it accepts is accepted whole.
   *
   * @param atom the test for the parts which aren't taken apart
   * @return <code>true</code> if this expression has the shape of a polynomial over the accepted
   *         atoms
   * @see #isRationalFunctionShape(Predicate)
   */
  default boolean isPolynomialShape(Predicate<? super IExpr> atom) {
    if (atom.test(this)) {
      return true;
    }
    if (isPlus() || isTimes()) {
      return ((IAST) this).forAll(x -> x.isPolynomialShape(atom));
    }
    return isPower() && exponent().isInteger() && exponent().isPositive()
        && base().isPolynomialShape(atom);
  }

  /**
   * Test if this expression is built from sums, products and integer powers, negative ones
   * included, of atoms which fulfill <code>atom</code>: the shape of a rational function whose
   * variables and coefficients are what <code>atom</code> accepts. <code>atom</code> is tested
   * first, so an expression it accepts is accepted whole, e.g. any subexpression free of the
   * variable.
   *
   * @param atom the test for the parts which aren't taken apart
   * @return <code>true</code> if this expression has the shape of a rational function over the
   *         accepted atoms
   * @see #isPolynomialShape(Predicate)
   */
  default boolean isRationalFunctionShape(Predicate<? super IExpr> atom) {
    if (atom.test(this)) {
      return true;
    }
    if (isPlus() || isTimes()) {
      return ((IAST) this).forAll(x -> x.isRationalFunctionShape(atom));
    }
    return isPower() && exponent().isInteger() && base().isRationalFunctionShape(atom);
  }

  /**
   * Test if a power with a rational, non-integer exponent of something which depends on
   * <code>variable</code> occurs in this expression: <code>Sqrt(x)</code> or
   * <code>(1+x)^(2/3)</code>, but not <code>Sqrt(2)</code>.
   *
   * @param variable the variable
   * @return <code>true</code> if such a radical occurs
   */
  default boolean hasRadicalIn(IExpr variable) {
    return !isFree(e -> e.isPower() && e.exponent().isRational() && !e.exponent().isInteger()
        && !e.base().isFree(variable, true), true);
  }

  /**
   * Test if a power with a fraction exponent of even denominator of something which depends on
   * <code>variable</code> occurs in this expression: <code>Sqrt(x)</code> or
   * <code>x^(3/4)</code>, which have a branch cut, but not <code>x^(1/3)</code>.
   *
   * @param variable the variable
   * @return <code>true</code> if such an even root occurs
   */
  default boolean hasEvenRootIn(IExpr variable) {
    return has(e -> e.isPower() && e.exponent().isFraction()
        && ((IFraction) e.exponent()).denominator().isEven() && !e.base().isFree(variable, true),
        true);
  }

  /**
   * Test if neither a <code>DirectedInfinity()</code> nor <code>Indeterminate</code>, also as a
   * machine <code>NaN</code>, occurs in this expression, heads included: a result which is a value
   * rather than a way of saying there is none.
   *
   * @return <code>true</code> if no infinity and nothing indeterminate occurs
   */
  default boolean isFreeOfInfinityOrIndeterminate() {
    return isFree(x -> x.isIndeterminate() || x.isDirectedInfinity(), true);
  }

  /**
   * Test if this expression is a power with a half-integer exponent <code>b^(k/2)</code>, an odd
   * <code>k</code>: <code>Sqrt(b)</code>, <code>1/Sqrt(b)</code> or <code>b^(3/2)</code>.
   *
   * @return <code>true</code> if this is a power with a half-integer exponent
   */
  default boolean isHalfIntegerPower() {
    return isPower() && exponent().isFraction()
        && ((IFraction) exponent()).denominator().equals(F.C2);
  }

  /**
   * Test if this expression is a radical of a rational number, a power with a rational base and a
   * non-integer rational exponent: <code>Sqrt(2)</code> or <code>3^(-1/3)</code>.
   *
   * @return <code>true</code> if this is a radical of a rational number
   */
  default boolean isRationalRadical() {
    return isPowerFraction() && base().isRational();
  }

  /**
   * The exponent <code>e</code> if this expression is a power <code>x^e</code> of the variable with
   * an exponent free of <code>x</code>, <code>1</code> if this is <code>x</code> itself.
   *
   * @param x the variable
   * @return the exponent, or {@link F#NIL} if this is no such power of <code>x</code>
   */
  default IExpr powerExponentOf(IExpr x) {
    if (equals(x)) {
      return F.C1;
    }
    return isPower() && base().equals(x) && exponent().isFree(x, true) ? exponent() : F.NIL;
  }

  /**
   * Test if this expression is one of the circular functions <code>Sin, Cos, Tan, Cot, Sec</code>
   * or <code>Csc</code> with one argument.
   *
   * @return <code>true</code> if this is a circular function of one argument
   */
  default boolean isCircularFunction() {
    return isAST1() && isFunctionID(ID.Sin, ID.Cos, ID.Tan, ID.Cot, ID.Sec, ID.Csc);
  }

  /**
   * Test if a power whose exponent depends on <code>x</code>, like <code>2^x</code> or
   * <code>x^x</code>, occurs in this expression, heads included.
   *
   * @param x the variable
   * @return <code>true</code> if such a power occurs
   */
  default boolean hasVariableExponent(IExpr x) {
    return has(e -> e.isPower() && !e.exponent().isFree(x, true), true);
  }

  /**
   * Test if this expression is a power <code>b^f</code> with a base free of <code>x</code> and an
   * exponent which depends on <code>x</code>, like <code>2^x</code> or <code>E^(x^2)</code>.
   *
   * @param x the variable
   * @return <code>true</code> if this is an exponential in <code>x</code>
   */
  default boolean isExponentialIn(IExpr x) {
    return isPower() && base().isFree(x, true) && !exponent().isFree(x, true);
  }

  /**
   * Test if this expression is a power with a negative number as exponent, like <code>1/x</code>
   * or <code>x^(-3/2)</code>.
   *
   * @return <code>true</code> if this is such a power
   */
  default boolean isNegativeNumberPower() {
    return isPower() && exponent().isNumber() && exponent().isNegative();
  }

  /**
   * Test if this expression is a power with an even integer exponent, like <code>x^2</code> or
   * <code>x^(-4)</code>.
   *
   * @return <code>true</code> if this is such a power
   */
  default boolean isEvenIntegerPower() {
    return isPowerInteger() && ((IInteger) exponent()).isEven();
  }

  /**
   * Test if this expression is an inactive call of <code>symbol</code>,
   * <code>Inactive(symbol)[...]</code>.
   *
   * @param symbol the function symbol
   * @return <code>true</code> if this is an inactive call of <code>symbol</code>
   */
  default boolean isInactiveFunction(ISymbol symbol) {
    return isAST() && head().isAST(S.Inactive, 2) && head().first() == symbol;
  }

  /**
   * Test if this expression is a call of a symbol which isn't built in, like <code>f(x)</code>.
   *
   * @return <code>true</code> if the head is a symbol which isn't built in
   */
  default boolean isUserSymbolFunction() {
    return isAST() && head().isSymbol() && !head().isBuiltInSymbol();
  }

  /**
   * Test if this expression is a rule, or a list of rules with at least one rule: an option
   * specification.
   *
   * @return <code>true</code> if this is a rule or a non-empty list of rules
   */
  default boolean isRuleOrNonEmptyListOfRules() {
    return isRuleAST() || (isListOfRules(false) && argSize() > 0);
  }

  /**
   * Split this expression into the product of its factors which are free of <code>variable</code>
   * and the product of the other factors. An expression which isn't a <code>Times()</code> is a
   * single factor.
   *
   * @param variable the variable (or any pattern) the factors are tested against with
   *        {@link #isFree(IExpr, boolean)}, heads included
   * @return <code>{free, rest}</code>; either is <code>1</code> if it has no factors
   */
  default IExpr[] splitFreeFactors(IExpr variable) {
    if (isTimes()) {
      IASTAppendable[] parts = ((IAST) this).filter(factor -> factor.isFree(variable, true));
      return new IExpr[] {parts[0].oneIdentity1(), parts[1].oneIdentity1()};
    }
    return isFree(variable, true) ? new IExpr[] {this, F.C1} : new IExpr[] {F.C1, this};
  }

  /**
   * Returns <code>true</code>, if <b>all of the elements</b> in the subexpressions or the
   * expression itself, did not match the given pattern.
   *
   * @param pattern a pattern-matching expression
   * @param heads if set to <code>false</code>, only the arguments of an IAST should be tested and
   *        not the <code>Head[]</code> element.
   * @return <code>true</code> if the expression is free of the given pattern.
   */
  default boolean isFree(IExpr pattern, boolean heads) {
    Predicate<IExpr> matcher = Predicates.toFreeQ(pattern);
    return isFree(matcher, heads);
  }

  /**
   * Returns <code>true</code>, if <b>all of the elements</b> in the subexpressions or the
   * expression itself, did not satisfy the given unary predicate.
   *
   * @param predicate a unary predicate
   * @param heads if set to <code>false</code>, only the arguments of an IAST should be tested and
   *        not the <code>Head[]</code> element.
   * @return <code>true</code> if the expression is free of the given
   */
  default boolean isFree(IPatternMatcher predicate, boolean heads) {
    return !predicate.test(this);
  }

  /**
   * Returns <code>true</code>, if <b>all of the elements</b> in the subexpressions or the
   * expression itself, did not satisfy the given unary predicate.
   *
   * @param predicate a unary predicate
   * @param heads if set to <code>false</code>, only the arguments of an IAST should be tested and
   *        not the <code>Head[]</code> element.
   * @return <code>true</code> if the expression is free of the given
   */
  default boolean isFree(Predicate<IExpr> predicate, boolean heads) {
    return !predicate.test(this);
  }

  /**
   * Returns <code>true</code>, if <b>all of the elements</b> in the subexpressions or the
   * expression itself, aren't ASTs with a head which match the given pattern.
   *
   * @param pattern a pattern-matching expression
   * @return <code>true</code> if the expression contains no <code>IPatternObject</code>.
   */
  default boolean isFreeAST(IExpr pattern) {
    return true;
  }

  /**
   * Returns <code>true</code>, if <b>all of the elements</b> in the subexpressions or the
   * expression itself, aren't ASTs with a head which match the given predicate.
   *
   * @param predicate a unary predicate
   * @return <code>true</code> if the expression contains no <code>IPatternObject</code>.
   */
  default boolean isFreeAST(Predicate<IExpr> predicate) {
    return true;
  }

  /**
   * Returns <code>true</code>, if <b>all of the elements</b> in the subexpressions or the
   * expression itself, are no pattern objects.
   * <p>
   * Sets the following flags: {@link IAST#CONTAINS_PATTERN}, {@link IAST#CONTAINS_NO_PATTERN},
   * {@link IAST#CONTAINS_DEFAULT_PATTERN}, {@link IAST#CONTAINS_PATTERN_SEQUENCE}
   *
   * @return <code>true</code> if the expression contains no <code>IPatternObject</code>.
   */
  default boolean isFreeOfPatterns() {
    return true;
  }

  /**
   * Test if this expression is a <code>Function( arg1 )</code> or <code>Function( arg1, arg2 )
   * </code> expression with at least 1 argument.
   *
   * @see #isPureFunction()
   */
  default boolean isFunction() {
    return false;
  }

  /**
   * Test if this expression is an {@link IAST} function with one of the built-in head IDs.
   *
   * @see #isPureFunction()
   */
  default boolean isFunctionID(int... builtinIDs) {
    return false;
  }

  /**
   * Compares this expression with the specified expression for order. Returns true if this
   * expression is canonical greater than or equal to the specified expression (&lt;= relation).
   *
   * @param expr an expression to compare with
   * @return true if this expression is canonical greater than or equal to the specified expression.
   */
  default boolean isGEOrdered(IExpr expr) {
    return compareTo(expr) >= 0;
  }

  /**
   * Check if the expression is a {@link S#Graphics} or {@link S#GraphicsRow} or a list of
   * {@link S#Graphics} AST's.
   *
   * <p>
   * An {@link S#Overlay} counts only when it actually holds graphics. It is a general purpose
   * display wrapper, so <code>Overlay({1, 2, 3})</code> has to keep printing as itself rather than
   * being handed to the SVG converter, which would return a blank picture.
   *
   * <p>
   * A display wrapper around a whole picture is a picture: <code>Tooltip(Plot(...), "s")</code>
   * draws what it wraps, with the annotation applied to the drawing. The same guard as
   * <code>Overlay</code> applies - <code>Tooltip(1, "s")</code> annotates a number and has no
   * picture in it - and the recursion covers a nest of them.
   *
   * @return <code>true</code> if the expression is a graphics object
   */
  default boolean isGraphicsObject() {
    if (!(this instanceof IAST)) {
      return false;
    }
    if (isAST(S.Graphics) || isAST(S.GraphicsColumn) || isAST(S.GraphicsGrid)
        || isAST(S.GraphicsRow) || isListOf(S.Graphics)) {
      return true;
    }
    if (isAST(S.Overlay) && ((IAST) this).argSize() >= 1) {
      IExpr layers = ((IAST) this).arg1();
      // any graphic is enough: a non graphic item is dropped, as it is in a GraphicsRow
      return layers.isList() && ((IAST) layers).exists(x -> x.isGraphicsObject());
    }
    if (isPictureWrapperHead(head()) && ((IAST) this).argSize() >= 1) {
      return ((IAST) this).arg1().isGraphicsObject();
    }
    return false;
  }

  /**
   * Whether a head annotates what it wraps without replacing it, so that a picture inside one is
   * still a picture.
   *
   * <p>
   * This is {@link #isDisplayWrapperHead(IExpr)} without {@link S#Style}: a style has a converter
   * of its own that recurses into the expression and applies the directives, and treating it as a
   * picture here would route it past that converter and lose them. {@link S#Button},
   * {@link S#Highlighted} and {@link S#Callout} are left out for the same reason - each draws
   * something of its own around what it wraps.
   */
  static boolean isPictureWrapperHead(IExpr head) {
    if (!head.isBuiltInSymbol()) {
      return false;
    }
    switch (((IBuiltInSymbol) head).ordinal()) {
      case ID.Tooltip:
      case ID.Labeled:
      case ID.Legended:
      case ID.Annotation:
      case ID.StatusArea:
      case ID.Mouseover:
        return true;
      default:
        return false;
    }
  }

  /**
   * Compares this expression with the specified expression for order. Returns true if this
   * expression is canonical greater than the specified expression (&lt; relation).
   *
   * @param expr an expression to compare with
   * @return true if this expression is canonical greater than the specified expression.
   */
  default boolean isGTOrdered(IExpr expr) {
    return compareTo(expr) > 0;
  }

  /**
   * Test if this expression is an AST list, which contains a <b>header element</b> with attribute
   * {@link ISymbol#HOLDALLCOMPLETE} at index position <code>0</code>.
   *
   */
  default boolean isHoldAllCompleteAST() {
    return false;
  }

  /**
   * Test if this expression is the symbol <code>Hold</code> or <code>HoldForm</code>
   *
   */
  default boolean isHoldOrHoldFormOrDefer() {
    return false;
  }

  /**
   * Test if this expression is the <code>HoldPattern</code> function <code>
   * HoldPattern[&lt;expression&gt;]</code> or the deprecated <code>Literal[&lt;expression&gt;]
   * </code> form.
   *
   */
  default boolean isHoldPatternOrLiteral() {
    return false;
  }

  /**
   * Test if this expression is a hyperbolic function.
   *
   * <p>
   * <b> Note</b>: All detected function types have 1 argument.
   *
   */
  default boolean isHyperbolicFunction() {
    return false;
  }

  /**
   * Test if this expression is the function <code>Im(arg)</code> by checking the head is equal to
   * {@link S#Im} and the function has one argument.
   *
   */
  default boolean isIm() {
    return false;
  }

  /**
   * Test if this expression is representing <code>I</code>.
   *
   */
  default boolean isImaginaryUnit() {
    return false;
  }

  /**
   * Test if this expression is representing <code>Indeterminate</code>
   *
   */
  default boolean isIndeterminate() {
    return false;
  }

  /**
   * Test if this expression is an inexact number. I.e. an instance of type <code>INum</code> or
   * <code>IComplexNum</code>.
   *
   */
  default boolean isInexactNumber() {
    return this instanceof IInexactNumber;
  }

  default int isInexactVector() {
    // default: no vector
    return -1;
  }

  /**
   * Test if this expression is representing symbolic or numeric infinities.
   * 
   * @see #isFinite()
   * @see #isInfinity()
   * @see #isNegativeInfinity()
   */
  @Override
  default boolean isInfinite() {
    return isDirectedInfinity();
  }

  /**
   * Test if this expression is representing symbolic <code>Infinity</code>(represented in Java as
   * {@link F#CInfinity}. It does not test for &quot;numeric infinity&quot; (e.g. like in
   * {@link Double#POSITIVE_INFINITY}
   */
  default boolean isInfinity() {
    return false;
  }

  default Optional<IEvaluator> isInstance(Class<?> clazz) {
    return Optional.empty();
  }

  /**
   * Test if this expression is a integer number (i.e. instance of type {@link IInteger}).
   *
   * @return <code>true</code>, if the given expression is of type {@link IInteger}.
   */
  default boolean isInteger() {
    return this instanceof IInteger;
  }

  /**
   * Test if this expression is a integer function (i.e. a number, a symbolic constant or an integer
   * function where all arguments are also &quot;integer functions&quot;)
   *
   * @return <code>true</code>, if the given expression is a integer function or value.
   * @see #isRealResult()
   */
  default boolean isIntegerResult() {
    if (AbstractAssumptions.assumeInteger(this) == S.True) {
      return true;
    }
    return this instanceof IInteger;
  }

  /**
   * Test if this expression is a closed interval expression with one or more
   * <code>List[min, max]</code> arguments <code>Interval[{min1, max1}, {min2, max2}, ...]</code>
   * which represent the union of the interval ranges.
   *
   */
  default boolean isInterval() {
    return false;
  }

  /**
   * Test if this expression is a closed/open ended interval expression with one
   * <code>List[min, max]</code> argument <code>Interval[{min, max}]</code>
   *
   */
  default boolean isInterval1() {
    return false;
  }

  /**
   * Test if this expression is a mixed opened/closed interval set expression with zero or more
   * <code>{min, Less/LessEqual, Less/LessEqual, max}</code> list arguments which represent the
   * union set of the interval ranges. The empty interval set {@link F#CEmptyIntervalData} returns
   * also <code>true</code>.
   * 
   */
  default boolean isIntervalData() {
    return false;
  }


  default COMPARE_TERNARY isIrrational() {
    return COMPARE_TERNARY.UNDECIDABLE;
  }

  /**
   * Test if this expression is the function <code>Key(&lt;key&gt;)</code> by checking the head is
   * equal to {@link S#Key} and the function contains only one argument.
   * 
   */
  default boolean isKey() {
    return false;
  }

  /**
   * Compares this expression with the specified expression for order. Returns true if this
   * expression is canonical less than or equal to the specified expression (&lt;= relation).
   *
   * @param expr an expression to compare with
   * @return true if this expression is canonical less than or equal to the specified expression.
   */
  default boolean isLEOrdered(IExpr expr) {
    return compareTo(expr) <= 0;
  }

  /**
   * Test if this expression is a list (i.e. an AST with head {@link S#List})
   * 
   */
  default boolean isList() {
    return false;
  }

  /**
   * Test if this expression is a nested list with the dimensions.
   *
   * @param dimensions the dimensions of the tensor
   */
  default boolean isList(int[] dimensions) {
    return false;
  }

  /**
   * Test if this expression is a list (i.e. an AST with head {@link S#List}) with all arguments
   * fulfill the predicate.
   *
   * @param predicate
   */
  default boolean isList(Predicate<IExpr> predicate) {
    return false;
  }

  /**
   * Test if this expression is a list (i.e. an AST with head {@link S#List} with exactly 1
   * argument.
   * <p>
   * Example list with one argument a: <code>{a}</code>
   * 
   * @return <code>true</code>, if the given expression is a list with exactly 1 argument.
   */
  default boolean isList1() {
    return isList() && size() == 2;
  }

  /**
   * Test if this expression is a list (i.e. an AST with head {@link S#List}) with exactly 2
   * arguments
   * <p>
   * Example list with two arguments a,b: <code>{a, b}</code>
   * 
   * @return <code>true</code>, if the given expression is a list with exactly 2 arguments.
   */
  default boolean isList2() {
    return isList() && size() == 3;
  }

  /**
   * Test if this expression is a list (i.e. an AST with head {@link S#List}) with exactly 3
   * arguments
   * <p>
   * Example list with three arguments a,b,c: <code>{a, b, c}</code>
   * 
   * @return <code>true</code>, if the given expression is a list with exactly 3 arguments.
   */
  default boolean isList3() {
    return isList() && size() == 4;
  }

  /**
   * Test if this expression is a list (i.e. an AST with head {@link S#List}) with exactly 4
   * arguments
   * <p>
   * Example list with four arguments a,b,c,d: <code>{a, b, c, d}</code>
   * 
   * @return <code>true</code>, if the given expression is a list with exactly 4 arguments.
   */
  default boolean isList4() {
    return isList() && size() == 5;
  }

  /**
   * Test if this expression is an {@link IAST} list, which contains a <b>header element</b> (i.e. a
   * function symbol at index position <code>0</code> and some optional <b>argument elements</b> at
   * the index positions <code>1..n</code>. Examples for <code>Listable</code> functions are <code>
   * Cos[], Plus[] or Times[]
   * </code>. Therefore this expression is no <b>atomic expression</b>.
   *
   * @return <code>true</code>, if the given expression is an IAST with attribute
   *         {@link ISymbol#LISTABLE}
   * @see #isAtom()
   */
  default boolean isListableAST() {
    return false;
  }

  /**
   * Test if this expression is a list with the given pattern-head symbol.
   * <p>
   * The special built-in symbols {@link S#Integer}, {@link S#Rational}, {@link S#Real},
   * {@link S#String}, {@link S#Symbol} are used the same way as in pattern-matching
   * <code>_Symbol</code>.
   * 
   * @param patternHead
   * @return
   */
  default boolean isListOf(IBuiltInSymbol patternHead) {
    return false;
  }

  /**
   * Test if this expression is a list of DirectedEdge or UndirectedEdge expressions
   *
   * @return the kind of graph the edges describe, or <code>null</code> if this expression is not a
   *         list of edges
   */
  default EdgeListType isListOfEdges() {
    return null;
  }

  /**
   * Test if this expression is a list of lists <code>{{...},{...},...}</code> and contains at least
   * 1 sublist. The sublists are allowed to be empty lists.
   *
   * @return <code>true</code>, if the given expression is a list of lists
   * @see #isList()
   * @see #isMatrix(boolean)
   * @see #isVector()
   */
  default boolean isListOfLists() {
    return false;
  }

  /**
   * Test if this expression is a list of matrices and contains at least 1 matrix.
   *
   * @return <code>true</code>, if the given expression is a list of matrices
   */
  default boolean isListOfMatrices() {
    return false;
  }

  /**
   * The datum inside any display wrappers it is dressed in.
   *
   * <p>
   * A plot's data may arrive wrapped in {@code Style}, {@code Labeled}, {@code Tooltip},
   * {@code Annotation}, {@code StatusArea} or {@code Legended}, at any of the levels the Wolfram
   * Language allows - around one value, around one point, around a whole dataset, or around a
   * collection of them - and the wrappers may nest. Every one of them says something about how a
   * datum is <i>shown</i> and nothing about what it <i>is</i>, so anything asking what the data
   * looks like has to see through them first. Getting that wrong is not a missing decoration: a
   * single unrecognised wrapper used to make a whole list stop counting as a list of points, and
   * the plot then read the coordinates as bare heights.
   *
   * <p>
   * The wrapper that is applied last - the outermost - is the one that shows, so a caller that
   * wants to know what a wrapper said should peel the layers itself rather than only asking for the
   * payload. {@code org.matheclipse.core.graphics.PlotWrapper} does that.
   *
   * @return the innermost payload, which is never itself a display wrapper; {@code this} when there
   *         is nothing to take off
   */
  default IExpr stripDisplayWrappers() {
    IExpr datum = this;
    // a nest deeper than this is not a spelling anyone means, and the cap keeps a cyclic or
    // pathological expression from spinning here
    for (int depth = 0; depth < 8; depth++) {
      if (!datum.isAST() || !isDisplayWrapperHead(datum.head())) {
        return datum;
      }
      IAST wrapper = (IAST) datum;
      if (wrapper.argSize() < 1) {
        return datum;
      }
      datum = wrapper.arg1();
    }
    return datum;
  }

  /**
   * Whether a head is one of the display wrappers {@link #stripDisplayWrappers()} sees through.
   *
   * <p>
   * The last four carry no meaning Symja implements. They are listed anyway because recognising a
   * wrapper is what keeps it from being mistaken for data, which is the failure that actually hurts
   * - a plot that draws nothing is harder to explain than one that ignores a decoration.
   */
  static boolean isDisplayWrapperHead(IExpr head) {
    if (!head.isBuiltInSymbol()) {
      return false;
    }
    switch (((IBuiltInSymbol) head).ordinal()) {
      case ID.Style:
      case ID.Labeled:
      case ID.Tooltip:
      case ID.Annotation:
      case ID.StatusArea:
      case ID.Legended:
      case ID.Button:
      case ID.Mouseover:
      case ID.Highlighted:
      case ID.Callout:
        return true;
      default:
        return false;
    }
  }

  /**
   * Test if <code>this</code> is a list of points in the given dimension. The points may be dressed
   * in any of the display wrappers {@link #stripDisplayWrappers()} sees through.
   * 
   * @param pointDimension the dimension of the points
   * @return <code>true</code>, if the given expression is a list of points
   */
  default boolean isListOfPoints(int pointDimension) {
    return false;
  }

  /**
   * Test if this expression is a list of rules (head {@link S#Rule} or {@link S#RuleDelayed})
   *
   * @return <code>true</code>, if the given expression is a list of rules
   * @see #isList()
   * @see #isMatrix(boolean)
   * @see #isVector()
   */
  default boolean isListOfRules() {
    return isListOfRules(false);
  }

  /**
   * Test if this expression is a list of rules (head {@link S#Rule} or {@link S#RuleDelayed})
   *
   * @param ignoreEmptySublists if <code>true</code>, ignore elements which equals an empty list
   *        <code>{ }</code>
   * @return <code>true</code>, if the given expression is a list of rules
   * @see #isList()
   * @see #isMatrix(boolean)
   * @see #isVector()
   */
  default boolean isListOfRules(boolean ignoreEmptySublists) {
    return false;
  }

  /**
   * Test if this expression is a list of rules (head {@link S#Rule} or {@link S#RuleDelayed}) or an
   * {@link S#Association}
   *
   * @param ignoreEmptySublists if <code>true</code>, ignore elements which equals an empty list
   *        <code>{ }</code> but only in lists.
   * @return <code>true</code>, if the given expression is a list of rules or an Association
   */
  default boolean isListOfRulesOrAssociation(boolean ignoreEmptySublists) {
    return false;
  }

  /**
   * Test if this expression is a list of strings and contains at least 1 element.
   *
   * @return <code>true</code>, if the given expression is a list of strings
   * @see #isList()
   * @see #isMatrix(boolean)
   * @see #isVector()
   */
  default boolean isListOfStrings() {
    return false;
  }

  /**
   * Test if this expression is a list (i.e. an AST with head (head {@link S#List}) or an
   * Association
   *
   * @return <code>true</code>, if the given expression is a list or an Association
   */
  default boolean isListOrAssociation() {
    return isList();
  }

  /**
   * Determine the container type over which a function with the {@link ISymbol#LISTABLE} attribute
   * threads this expression, if this expression appears as one of its arguments.
   * <p>
   * This is a single virtual call which replaces the {@link #isList()}, {@link #isAssociation()}
   * and {@link #isSparseArray()} sequence in
   * {@link org.matheclipse.core.eval.EvalEngine#threadASTListArgs(IAST, ISymbol, String)}.
   *
   * @return {@link S#List}, {@link S#Association} or {@link S#SparseArray}; <code>null</code> if
   *         this expression is not threaded over by a {@link ISymbol#LISTABLE} function
   */
  default ISymbol listableContainerHead() {
    return null;
  }

  /**
   * Test if this expression is the function <code>Log(&lt;z&gt;)</code>
   *
   * @return <code>true</code>, if the given expression is the function <code>Log(&lt;z&gt;)</code>
   */
  default boolean isLog() {
    return false;
  }

  /**
   * Test if this expression is the function <code>Log(&lt;base&gt;,&lt;z&gt;)</code>
   * 
   * @return <code>true</code>, if the given expression is the function
   *         <code>Log(&lt;base&gt;, &lt;z&gt;)</code>
   */
  default boolean isLog2() {
    return isAST(S.Log, 3);
  }

  /**
   * Compares this expression with the specified expression for order. Returns true if this
   * expression is canonical less than the specified expression (&lt; relation).
   *
   * @param expr an expression to compare with
   * @return true if this expression is canonical less than the specified expression.
   */
  default boolean isLTOrdered(IExpr expr) {
    return compareTo(expr) < 0;
  }

  /**
   * Test if this expression is an arbitrary precision real or complex number, an
   * <code>ApfloatNum</code> or an <code>ApcomplexNum</code>.
   *
   * @return <code>true</code>, if this expression is an arbitrary precision number
   */
  default boolean isArbitraryPrecisionNumber() {
    return false;
  }

  /**
   * Test if this expression is a <code>double</code> based real or complex number, a
   * <code>Num</code> (also a <code>NumStr</code> with more digits than a machine number) or a
   * <code>ComplexNum</code>, finite or not. Unlike {@link #isMachineNumber()} it does not look at the
   * precision of the number.
   *
   * @return <code>true</code>, if this expression is a <code>double</code> based number
   */
  default boolean isDoubleNumber() {
    return false;
  }

  /**
   * Test if this expression is a <code>double</code> based number, see {@link #isDoubleNumber()},
   * with an infinite or <code>NaN</code> real or imaginary part.
   *
   * @return <code>true</code>, if this expression is a <code>double</code> based number which isn't
   *         finite
   */
  default boolean isNonFiniteDoubleNumber() {
    return false;
  }

  /**
   * Test if this expression is a <code>DateObject</code> or a <code>TimeObject</code> data object.
   *
   * @return <code>true</code>, if this expression is a date or a time object
   */
  default boolean isDateOrTimeObject() {
    return false;
  }

  /**
   * Test if this expression is a machine-precision (Java <code>double</code> type) real or complex
   * number. I.e. an instance of type <code>Num</code> or <code>ComplexNum</code>.
   *
   * @return <code>true</code>, if the given expression is a machine-precision number.
   */
  default boolean isMachineNumber() {
    return (this instanceof Num && ((Num) this).precision() <= ParserConfig.MACHINE_PRECISION)
        || this instanceof ComplexNum;
  }

  /**
   * If this object mathematical has a negative integer number as the result return
   * <code>true</code>.
   * 
   * @return <code>true</code>, if the result is a negative integer number.
   */
  default boolean isMathematicalIntegerNegative() {
    return isIntegerResult() && isNegativeResult();
  }

  /**
   * If this object mathematical has a non-negative integer number as the result return
   * <code>true</code>.
   * 
   * @return <code>true</code>, if the result is a non-negative integer number.
   */
  default boolean isMathematicalIntegerNonNegative() {
    return isIntegerResult() && isNonNegativeResult();
  }

  /**
   * Test if this expression is a matrix and return the lengths as array [row-length,
   * column-length]. This expression is only a matrix, if it is a <code>ASTRealMatrix</code> or a
   * <code>List(...)</code> where all elements are lists with the header <code>List</code> and have
   * the same size or a <code>SparseArray(...)</code> of dimension <code>2</code>;
   *
   * @return <code>null</code> if the expression is not a matrix
   */
  default int[] isMatrix() {
    return isMatrix(true);
  }

  /**
   * Test if this expression is a matrix and return the dimensions as array [row-dimension,
   * column-dimension]. This expression is only a matrix, if it is a <code>ASTRealMatrix</code> or a
   * <code>List(...)</code> where all elements are lists with the header <code>List</code> and have
   * the same size.
   *
   * @param setMatrixFormat set the <code>IAST.IS_MATRIX</code> flag for formatting as a matrix.
   * @return <code>null</code> if the expression is not a matrix
   */
  default int[] isMatrix(boolean setMatrixFormat) {
    // default: no matrix
    return null;
  }

  /**
   * Test if this expression is a matrix and return the dimensions as array [row-dimension,
   * column-dimension]. This expression is a matrix, if it is a <code>ASTRealMatrix</code> or a
   * <code>List(...)</code> where elements which could not be converted to a row vector are ignored.
   *
   * @return <code>null</code> if the expression is not a matrix
   */
  default int[] isMatrixIgnore() {
    // default: no matrix
    return isMatrix(true);
  }

  /**
   * Returns <code>true</code>, if <b>at least one of the elements</b> in the subexpressions, match
   * the given pattern. By default <code>isMember()</code> only operates at level 1.
   *
   * @param pattern a pattern-matching expression
   */
  default boolean isMember(IExpr pattern) {
    return isMember(pattern, false, null);
  }

  /**
   * Returns <code>true</code>, if <b>at least one of the elements</b> in the subexpressions, match
   * the given pattern. If <code>visitor==null</code> the <code>isMember()</code> method only
   * operates at level 1.
   *
   * @param pattern a pattern-matching expression
   * @param heads if set to <code>false</code>, only the arguments of an IAST should be tested and
   *        not the <code>Head[]</code> element.
   * @param visitor if <code>null</code> use <code>
   *     VisitorBooleanLevelSpecification(predicate, 1, heads)</code>
   */
  default boolean isMember(IExpr pattern, boolean heads, IVisitorBoolean visitor) {
    Predicate<IExpr> predicate;
    if (pattern.isSymbol()) {
      predicate = x -> x == pattern;
    } else if (pattern.isAtomicConstant()) {
      predicate = x -> x.equals(pattern);
    } else {
      predicate = new PatternMatcher(pattern);
    }

    if (visitor == null) {
      visitor = new VisitorBooleanLevelSpecification(predicate, 1, heads);
    }
    return accept(visitor);
  }

  /**
   * Test if this expression equals <code>-1</code> in symbolic or numeric mode.
   * 
   */
  default boolean isMinusOne() {
    return false;
  }

  /**
   * Test if this expression is the Module function <code>Module[&lt;arg1&gt;, &lt;arg2&gt;]</code>
   * 
   */
  default boolean isModule() {
    return false;
  }

  @Override
  default boolean isNaN() {
    return false;
  }

  /**
   * Test if this object is a negative signed number. For an <code>IAST</code> object the method
   * checks, if it is a numeric constant. If the <code>IAST</code> object evaluates to a negative
   * numeric expression this method returns <code>true</code>.
   *
   * @return <code>true</code>, if <code>this < 0</code>; <code>false</code> in all other case.
   */
  default boolean isNegative() {
    return false;
  }

  /**
   * Test if this expression is representing <code>-I</code>.
   * 
   */
  default boolean isNegativeImaginaryUnit() {
    return false;
  }

  /**
   * Test if this expression is representing symbolic <code>-Infinity</code> (represented in Java as
   * {@link F#CNInfinity}. It does not test for &quot;numeric infinity&quot; (e.g. like in
   * {@link Double#NEGATIVE_INFINITY}).
   */
  default boolean isNegativeInfinity() {
    return false;
  }

  /**
   * Test if this expression has a negative result (i.e. less than 0) or is assumed to be negative.
   *
   * @return <code>true</code>, if the given expression is a negative function or value.
   * @see #isRealResult()
   */
  default boolean isNegativeResult() {
    return AbstractAssumptions.assumeNegative(this);
  }

  /**
   * <p>
   * Check if the expression is a negative signed expression. This method is used in output forms of
   * <code>Plus[...]</code> expressions.
   * 
   * <p>
   * Note: For numbers the method {@link INumber#complexSign()} is used.
   *
   * @return <code>true</code> if the expression is a negative signed expression
   */
  default boolean isNegativeSigned() {
    if (isNumber()) {
      if (((INumber) this).complexSign() < 0) {
        return true;
      }
    } else if (isTimes()) {
      IExpr arg1 = this.first();
      if (arg1.isNumber()) {
        if (((INumber) arg1).complexSign() < 0) {
          return true;
        }
      } else if (arg1.isNegativeInfinity()) {
        return true;
      }
    } else if (isPlus()) {
      IExpr arg1 = this.first();
      if (arg1.isNumber()) {
        if (((INumber) arg1).complexSign() < 0) {
          return true;
        }
      } else if (arg1.isNegativeInfinity()) {
        return true;
      }
    } else if (isNegativeInfinity()) {
      return true;
    }

    return false;
  }

  /**
   * Checks if the expression equals the {@link F#NIL} <i>Not In List</i> expression. Often
   * {@link F#NIL} is returned for a functions expression which couldn't be evaluated. {@link F#NIL}
   * is used to define a value similar to the Java value <code>null</code>.
   * <p>
   * Return {@code true} if this expression equals {@link F#NIL}, otherwise {@code false}.
   *
   * @return {@code true} if the expression equals {@link F#NIL}, otherwise {@code false}.
   * @see java.util.Optional#isPresent()
   */
  @EnsuresPresent(false)
  default boolean isNIL() {
    return false;
  }

  /**
   * Test if this expression is the symbol {@link S#None}
   */
  default boolean isNone() {
    return false;
  }

  /**
   * Test if this expression is a list with at least one element (i.e. a list <code>{element, ...}
   * </code>)
   * 
   */
  default boolean isNonEmptyList() {
    return false;
  }

  /**
   * Test if this object is a non-negative signed number. For an <code>IAST</code> object the method
   * checks, if it is a numeric constant. If the <code>IAST</code> object evaluates to a negative
   * numeric expression this method returns <code>true</code>.
   *
   * @return <code>true</code>, if <code>this >= 0</code>; <code>false</code> in all other case.
   */
  default boolean isNonNegative() {
    return false;
  }

  /**
   * Test if this expression has a non-negative result (i.e. greater equal 0) or is assumed to be
   * non-negative.
   *
   * @return <code>true</code>, if the given expression is a non-negative function or value.
   * @see #isRealResult()
   */
  default boolean isNonNegativeResult() {
    return AbstractAssumptions.assumeNonNegative(this);
  }

  /**
   * Test if this expression has a non-positive result (i.e. less equal 0) or is assumed to be
   * non-positive.
   *
   * @return <code>true</code>, if the given expression is a non-positive function or value.
   * @see #isRealResult()
   */
  default boolean isNonPositiveResult() {
    return AbstractAssumptions.assumeNonPositive(this);
  }

  /**
   * Test if this expression unequals <code>0</code> and is a numeric complex value or is assumed to
   * be a negative or positive value.
   *
   */
  default boolean isNonZeroComplexResult() {
    if (isZero()) {
      return false;
    }
    if (isNonZeroRealResult()) {
      return true;
    }
    if (isNumber()) {
      return true;
    }
    if (isUnequalResult(F.C0)) {
      return true;
    }
    return false;
  }

  /**
   * Test if this expression unequals <code>0</code> and is a numeric real value or is assumed to be
   * a negative or positive value.
   * 
   */
  default boolean isNonZeroRealResult() {
    if (isZero()) {
      return false;
    }
    if (isReal()) {
      return true;
    }
    if (isNumber()) {
      return false;
    }
    if (isNegativeResult() || isPositiveResult()) {
      return true;
    }
    if (isNegativeInfinity() || isInfinity()) {
      return true;
    }
    return false;
  }

  /**
   * Test if this expression is the function <code>Not[&lt;arg&gt;]</code>.
   * 
   */
  default boolean isNot() {
    return false;
  }


  default boolean isNotDefined() {
    return isIndeterminate() || isDirectedInfinity();
  }

  /**
   * Test if this expression is an {@link IAST} and contains at least 1 argument
   * 
   */
  default public boolean isNotEmpty() {
    return false;
  }

  /**
   * Test if this expression is a number. I.e. an instance of type <code>INumber</code>.
   * 
   */
  default boolean isNumber() {
    return false;
  }

  /**
   * Test if this expression is a number an {@link S#Interval}, {@link S#IntervalData} or
   * {@link S#Quantity} expression.
   * 
   */
  default boolean isNumberLike() {
    return isNumber();
  }

  /**
   * Test if this expression is a number or +/- Infinity.
   * 
   */
  default boolean isNumberOrInfinity() {
    return isNumber();
  }

  /**
   * Check if this expression equals an <code>IInteger</code> value. The value of an <code>INum
   * </code> or the value of an <code>IInteger</code> object can be equal to <code>value</code>.
   *
   * @param value
   * @throws ArithmeticException
   */
  default boolean isNumEqualInteger(IInteger value) throws ArithmeticException {
    return false;
  }

  /**
   * Check if this expression equals an <code>IRational</code> value. The value of an <code>IInteger
   * </code>, <code>IFraction</code> or the value of an <code>INum</code> object can be equal to
   * <code>value</code>.
   *
   * @param value
   * @throws ArithmeticException
   * @see #isRational()
   */
  default boolean isNumEqualRational(IRational value) throws ArithmeticException {
    return false;
  }

  /**
   * Test if this expression is a numeric number (i.e. an instance of type <code>INum</code> or type
   * <code>IComplexNum</code>.
   * 
   * @deprecated use {@link #isInexactNumber()}
   */
  @Deprecated
  default boolean isNumeric() {
    return isInexactNumber();
  }

  /**
   * Test if this expression is a numeric number (i.e. an instance of type <code>INum</code> or type
   * <code>IComplexNum</code>), an <code>ASTRealVector</code> or an <code>ASTRealMatrix</code>.
   * 
   */
  default boolean isNumericArgument() {
    return isNumericArgument(true);
  }

  /**
   * Test if this expression is a numeric number (i.e. an instance of type <code>INum</code> or type
   * <code>IComplexNum</code>), an <code>ASTRealVector</code> or an <code>ASTRealMatrix</code>.
   * 
   * @param allowLists additional to numeric functions and numeric numbers allow lists to have
   *        inexact values
   */
  default boolean isNumericArgument(boolean allowList) {
    return this instanceof INum || this instanceof IComplexNum || this instanceof ASTRealVector
        || this instanceof ASTRealMatrix;
  }

  /**
   * Test if this expression is an instance of NumericArrayExpr
   * 
   */
  default boolean isNumericArray() {
    return false;
  }

  /**
   * Test if this expression is an IAST and contains at least one numeric argument.
   * 
   */
  default boolean isNumericAST() {
    return false;
  }

  /**
   * Test if this expression is a numeric function (i.e. a number, a symbolic constant or a function
   * (with attribute NumericFunction) where all arguments are also &quot;numeric functions&quot;)
   * Calls <code>isNumericFunction(false)</code>.
   *
   * @return <code>true</code>, if the given expression is a numeric function or value.
   * @see #isRealResult()
   */
  default boolean isNumericFunction() {
    return isNumericFunction(false);
  }

  /**
   * Test if this expression is a numeric function (i.e. a number, a symbolic constant or a function
   * (with attribute NumericFunction) where all arguments are also &quot;numeric functions&quot;)
   *
   * @param allowList if <code>true</code> a <code>List(...)</code> AST is seen, as if it has
   *        attribute {@link ISymbol#NUMERICFUNCTION}
   * @return <code>true</code>, if the given expression is a numeric function or value.
   * @see #isRealResult()
   */
  default boolean isNumericFunction(boolean allowList) {
    return false;
  }

  /**
   * Test if this expression is a numeric constant (i.e. a number or a symbolic function with
   * attribute {@link ISymbol#NUMERICFUNCTION} and all arguments are also numeric constants).
   * 
   * @return <code>true</code>, if the given expression is a numeric constant.
   */
  default boolean isNumericConstant() {
    return false;
  }

  /**
   * Test if this expression is a numeric function (i.e. a number, a symbolic constant or a function
   * (with attribute NumericFunction) where all arguments are also &quot;numeric functions&quot;)
   * under the assumption, that all variables contained in <code>list</code> are also numeric.
   *
   * @param list a list of variable symbols
   */
  default boolean isNumericFunction(Function<IExpr, String> list) {
    return isNumericFunction(true) || list.apply(this) != null;
  }

  /**
   * Test if this expression is a numeric function (i.e. a number, a symbolic constant or a function
   * (with attribute NumericFunction) where all arguments are also &quot;numeric functions&quot;)
   * under the assumption, that the <code>variable</code> is also numeric.
   *
   * @param variable
   */
  default boolean isNumericFunction(IExpr variable) {
    return isNumericFunction(true) || variable.equals(this);
  }

  /**
   * Test if this expression is a numeric function (i.e. a number, a symbolic constant or a function
   * (with attribute NumericFunction) where all arguments are also &quot;numeric functions&quot;)
   * under the assumption, that all variables contained in <code>varSet</code> are also numeric.
   *
   * @return <code>true</code>, if the given expression is a numeric function or value, assuming all
   *         variables contained in <code>varSet</code> are also numeric.
   */
  default boolean isNumericFunction(VariablesSet varSet) {
    return isNumericFunction(true) || varSet.contains(this);
  }

  /**
   * Test if this expression is an {@link IAST} which contains a <b>header element</b> (i.e. a
   * function symbol like for example <code>ArcSin, Cos, Plus or Times</code>) with attribute
   * {@link ISymbol#NUMERICFUNCTION} at index position <code>0</code>.
   *
   * @return <code>true</code>, if the given expression is an IAST with attribute
   *         {@link ISymbol#NUMERICFUNCTION}
   * @see #isAtom()
   */
  default boolean isNumericFunctionAST() {
    return false;
  }

  /**
   * Test if this expression contains a numeric number (i.e. of type <code>INum</code> or <code>
   * IComplexNum</code>.
   *
   * @return <code>true</code>, if the given expression contains numeric number (i.e. of type <code>
   *     INum</code> or <code>IComplexNum</code>.
   * @see #isRealResult()
   */
  default boolean isNumericMode() {
    return isInexactNumber();
  }

  /**
   * Check if this expression represents an <code>int</code> value. The value of an <code>INum
   * </code> object can be an <code>int</code> value.
   * 
   */
  default boolean isNumIntValue() {
    return false;
  }

  /**
   * Check if this is an odd {@link IInteger}.
   *
   * @return <code>true</code> if this is an odd {@link IInteger}.
   */
  default boolean isOdd() {
    return false;
  }

  /**
   * Check if this expression is an odd integer result otherwise return <code>false</code>.
   *
   * @return <code>true</code> if this is an odd integer result.
   */
  default boolean isOddResult() {
    if (isInteger()) {
      return ((IInteger) this).isOdd();
    }
    IExpr value = AbstractAssumptions.assumeFunctionValue(F.Mod(this, F.C2));
    if (value.isOne()) {
      return true;
    }
    return false;
  }

  /**
   * Test if this expression equals <code>1</code> in symbolic or numeric mode.
   * 
   */
  default boolean isOne() {
    return false;
  }

  /**
   * {@inheritDoc}
   *
   * @deprecated use {@link #isOne()} instead.
   */
  @Deprecated
  @Override
  default boolean isONE() {
    return isOne();
  }

  /**
   * Test if this expression is an AST list, which contains a <b>header element</b> (i.e. a function
   * symbol like for example <code>Plus or Times</code>) with attribute <code>OneIdentity</code> at
   * index position <code>0</code> and exactly <b>one argument</b> at the index position <code>1
   * </code>. Examples for <code>OneIdentity</code> functions are <code>Plus[] or Times[]</code>.
   * Therefore this expression is no <b>atomic expression</b>.
   * 
   * @see #isAtom()
   */
  default boolean isOneIdentityAST() {
    return false;
  }


  /**
   * @deprecated use {@link #isOneIdentityAST()} instead.
   */
  @Deprecated
  default boolean isOneIdentityAST1() {
    return isOneIdentityAST();
  }

  /**
   * Test if this expression is the <code>Optional</code> function <code>Optional[&lt;pattern&gt;]
   * </code> or <code>Optional[&lt;pattern&gt;, &lt;value&gt;]</code>
   * 
   */
  default boolean isOptional() {
    return false;
  }

  /**
   * Test if this expression is the <code>OptionsPattern</code> function <code>OptionsPattern()
   * </code> or <code>OptionsPattern(&lt;symbol&gt;)</code>
   * 
   */
  default boolean isOptionsPattern() {
    return false;
  }

  /**
   * Test if this expression is the function <code>Or[&lt;arg&gt;,...]</code> and has at least 2
   * arguments.
   * 
   */
  default boolean isOr() {
    return false;
  }

  /**
   * Test if this is an order expression <code>O(...)</code>
   */
  default boolean isOrder() {
    return isAST(S.Order);
  }

  /**
   * Test if this expression is an {@link IAST} list, which contains a <b>header element</b> (i.e. a
   * function symbol like for example <code>Plus or Times</code>) with attribute
   * {@link ISymbol#ORDERLESS} at index position <code>0</code> and some optional <b>argument
   * elements</b> at the index positions <code>1..n</code>. Examples for <code>Orderless</code>
   * functions are <code>Plus[] or Times[]
   * </code>. Therefore this expression is no <b>atomic expression</b>.
   *
   * @return <code>true</code>, if the given expression is an IAST with attribute Orderless.
   * @see #isAtom()
   */
  default boolean isOrderlessAST() {
    return false;
  }

  /**
   * Test if this expression is the function <code>Overflow( )</code> by checking the head is equal
   * to {@link S#Overflow} and the function contains no arguments.
   * 
   */
  default boolean isOverflow() {
    return false;
  }

  /**
   * Test if this expression is <code>Overflow()</code> or <code>Underflow()</code>: an approximate
   * number whose magnitude is beyond the range of numbers.
   */
  default boolean isOutOfRange() {
    return isOverflow() || isUnderflow();
  }

  /**
   * Test if this expression is a <code>Pattern[symbol]</code> object
   * 
   */
  default boolean isPattern() {
    return false;
  }

  /**
   * Return <code>true</code>, if the expression is a pattern object with an associated default
   * value (for example <code>0</code> is the default value for the addition expression <code>x_+y_.
   * </code>) or if the expression is a {@link S#Optional} expression.
   * 
   */
  default boolean isPatternDefault() {
    return false;
  }

  /**
   * Test if this expression or a subexpression is a pattern object. Used in pattern-matching;
   * checks flags in <code>IAST</code> with flag <code>IAST.CONTAINS_PATTERN_EXPR</code>.
   * 
   */
  default boolean isPatternExpr() {
    return false;
  }

  /**
   * Test if this expression is a special pattern-matching function (i.e. Alternatives, Except,...)
   * 
   */
  default boolean isPatternMatchingFunction() {
    return false;
  }

  /**
   * Return <code>true</code>, if the expression is a pattern object with an associated optional
   * value (for example <code>value</code> is the default value for the expression <code>
   * f[x_, y_:value]</code>)
   * 
   * @deprecated use {@link #isPatternDefault()}
   */
  @Deprecated
  default boolean isPatternOptional() {
    return false;
  }

  /**
   * Test if this expression is a pattern sequence object <code>__</code> or null pattern sequence
   * object <code>___</code>
   *
   * @param testNullSequence test if a sequence with no element is allowed
   */
  default boolean isPatternSequence(boolean testNullSequence) {
    return false;
  }

  /**
   * Test if this expression is the <code>PatternTest</code> function <code>
   * PatternTest[&lt;pattern&gt;, &lt;test&gt;]</code>
   * 
   */
  default boolean isPatternTest() {
    return false;
  }

  /**
   * Test if this expression equals <code>Pi</code> (the ratio of a circle's circumference to its
   * diameter, approx. 3.141592...) in symbolic or numeric mode. <br>
   * See <a href="http://en.wikipedia.org/wiki/Pi">Pi</a>
   * 
   */
  default boolean isPi() {
    return false;
  }

  /**
   * Test if this expression is a <code>Piecewise({{...}}},...)</code> function and the first
   * argument is a matrix with dimension <code>[row-dimension, 2]</code> and <code>row-dimension > 0
   * </code>. Return the dimensions of the matrix as array <code>[row-dimension, column-dimension]
   * </code>. The first argument is only a matrix, if it is a <code>List(...)</code> where all
   * elements are lists with the header <code>List</code> and have the same size.
   *
   * @return <code>null</code> if the expression is not a <code>Piecewise({{...}}},...)</code>
   *         function or if the first argument is not a matrix
   */
  default int[] isPiecewise() {
    return null;
  }

  /**
   * Test if this expression is the addition function <code>Plus[&lt;arg1&gt;, &lt;arg2&gt;, ...]
   * </code> with at least 2 arguments.
   * 
   */
  default boolean isPlus() {
    return false;
  }

  /**
   * Test if this expression is the {@link S#Plus} function <code>
   * Plus[&lt;arg1&gt;, &lt;arg2&gt;]</code> with exactly 2 arguments.
   * 
   */
  default boolean isPlus2() {
    return false;
  }

  /**
   * Test if this expression is the {@link S#Plus} function <code>
   * Plus[&lt;arg1&gt;, &lt;arg2&gt;, &lt;arg3&gt;]</code> with exactly 3 arguments.
   *
   * @return
   */
  default boolean isPlus3() {
    return false;
  }

  /**
   * Test if this expression is an &quot;arithmetic&quot; function with head {@link S#Plus},
   * {@link S#Power} or {@link S#Times}.
   *
   * @return
   */
  default boolean isPlusTimesPower() {
    return false;
  }

  /**
   * Test if this expression is a polynomial for the given list of <code>variables</code>.
   * <b>Note:</b> if the list contains no argument, this method returns <code>true</code> for a
   * <code>Symbol</code> expression.
   *
   * @param variables a list of variables or an empty list
   * @return <code>true</code> if this expression is a polynomial; <code>false</code>otherwise
   */
  default boolean isPolynomial(IAST variables) {
    return isNumber();
  }

  /**
   * Test if this expression is a polynomial for the given <code>variable</code>. <b>Note:</b> if
   * the variable is set to <code>null</code>, this method returns <code>true</code> for a <code>
   * Symbol</code> expression.
   *
   * @param variable the variable of the polynomial
   * @return
   */
  default boolean isPolynomial(IExpr variable) {
    return isNumber();
  }

  /**
   * Test if this expression is a polynomial of <code>maxDegree</code> (i.e. the maximum exponent
   * &lt;= maxDegree) for the given <code>variable</code>.
   *
   * @param variable the variable of the polynomial
   * @param maxDegree the maximum degree of the polynomial; maxDegree must be greater 0
   * @return
   */
  default boolean isPolynomialOfMaxDegree(IExpr variable, long maxDegree) {
    return isPolynomial(F.List(variable));
  }

  /**
   * Test if this expression has a polynomial structiure, i.e. no built-in function as head
   *
   * @return <code>true</code> if this expression has a polynomial structure; <code>false</code>
   *         otherwise
   */
  default boolean isPolynomialStruct() {
    return isExactNumber();
  }

  /**
   * Test if this object is a positive signed number. For an <code>IAST</code> object the method
   * checks, if it is a numeric constant. If the <code>IAST</code> object evaluates to a positive
   * numeric expression this method returns <code>true</code>.
   *
   * @return <code>true</code>, if <code>this > 0</code>; <code>false</code> in all other case.
   */
  default boolean isPositive() {
    return false;
  }

  /**
   * Test if this expression has a positive result (i.e. greater than 0) or is assumed to be
   * positive.
   *
   * @return <code>true</code>, if the given expression is a positive function or value.
   * @see #isRealResult()
   */
  default boolean isPositiveResult() {
    return AbstractAssumptions.assumePositive(this);
  }

  /**
   * Test if this expression equals <code>0</code> in symbolic or numeric mode. For the numeric test
   * multiple random numbers with a <code>Chop()</code> function test are used.
   * 
   * @param fastTest checks only numerical; no symbolic tests are tried.
   * @return
   */
  default boolean isPossibleZero(boolean fastTest) {
    return isPossibleZero(fastTest, Config.SPECIAL_FUNCTIONS_TOLERANCE);
  }

  /**
   * Test if this expression equals <code>0</code> in symbolic or numeric mode. For the numeric test
   * multiple random numbers with a <code>Chop()</code> function test are used.
   * Config.SPECIAL_FUNCTIONS_TOLERANCE
   * 
   * @param fastTest checks only numerical; no symbolic tests are tried.
   * @param tolerance the tolerance for the numerical test, typically
   *        {@link Config#SPECIAL_FUNCTIONS_TOLERANCE}
   */
  default boolean isPossibleZero(boolean fastTest, double tolerance) {
    if (isInexactNumber()) {
      // what a calculation leaves of a zero is a possible zero
      return ((INumber) this).isFuzzyZero();
    }
    return isZero();
  }

  /**
   * Test if this expression is the function <code>Power(&lt;base&gt;, &lt;exponent&gt;)</code>
   *
   */
  default boolean isPower() {
    return false;
  }

  /**
   * Test if this expression is the function <code>Power(&lt;base&gt;, &lt;exponent&gt;)</code> with
   * exponent of type {@link IFraction}.
   *
   */
  default boolean isPowerFraction() {
    return isPower() && exponent().isFraction();
  }

  /**
   * Test if this expression is the function <code>Power(&lt;base&gt;, &lt;exponent&gt;)</code> with
   * exponent of type {@link IInteger}.
   *
   */
  default boolean isPowerInteger() {
    return isPower() && exponent().isInteger();
  }

  /**
   * Test if this expression is the function <code>Power[&lt;arg1&gt;, -1]</code> (i.e. <code>
   * 1 / &lt;arg1&gt;</code>). See:
   * <a href="https://en.wikipedia.org/wiki/Multiplicative_inverse">Wikipedia - Multiplicative
   * inverse</a>
   *
   */
  default boolean isPowerReciprocal() {
    return isPower() && second().isMinusOne();
  }

  /**
   * Test if this expression is a <code>IBuiltInSymbol</code> symbol and the evaluator implements
   * <code>IPrediacte</code>.
   *
   * @return
   */
  default boolean isPredicateFunctionSymbol() {
    return false;
  }

  /**
   * Return {@code true} if this expression unequals <code>F.NIL</code>, otherwise {@code false}.
   * This method is similar to <code>java.util.Optional#isPresent()</code>.
   *
   * @return {@code true} if the expression unequals <code>F.NIL</code>, otherwise {@code false}.
   * @see java.util.Optional#isPresent()
   */
  @EnsuresPresent(true)
  default boolean isPresent() {
    return true;
  }

  default boolean isProbablePrime() {
    return false;
  }

  default boolean isProbablePrimeResult() {
    return isProbablePrime() || AbstractAssumptions.assumePrime(this).isTrue();
  }

  /**
   * Test if this expression is a &quot;pure&quot; or &quot;anonymous&quot; <code>Function( arg1 )
   * </code> expression with exactly 1 argument.
   *
   * @return
   * @see #isFunction()
   */
  default boolean isPureFunction() {
    return false;
  }

  /**
   * Test if this expression is a <code>Quantity(magnitude, unit)</code> expression, i.e. an AST
   * with head {@link S#Quantity} and exactly two arguments. The unit expression is not validated
   * here; use the units engine for validity checks.
   *
   * @return
   */
  default boolean isQuantity() {
    return isAST(S.Quantity, 3);
  }

  /**
   * Test if this expression is a symbolic rational number, i.e. integer or fraction number.
   *
   * @return
   * @see #isNumEqualRational(IRational)
   */
  default boolean isRational() {
    return this instanceof IRational;
  }

  /**
   * Test if this expression is a symbolic rational function (i.e. a number, a symbolic constant or
   * an rational function where all arguments are also &quot;rational functions&quot;)
   *
   * @return <code>true</code>, if the given expression is a rational function or value.
   * @see #isRealResult()
   */
  default boolean isRationalResult() {
    if (AbstractAssumptions.assumeRational(this) == S.True) {
      return true;
    }
    return this instanceof IRational;
  }

  /**
   * Test if this expression equals the rational number <code>value</code> in symbolic or numeric
   * mode.
   *
   * @param value the rational number
   * @return
   */
  default boolean isRationalValue(IRational value) {
    return false;
  }

  /**
   * Test if this expression is the function <code>Re(arg)</code> by checking the head is equal to
   * {@link S#Re} and the function has one argument.
   *
   * @return
   */
  default boolean isRe() {
    return false;
  }

  /**
   * Test if this expression is a signed real number. I.e. an instance of type <code>IFraction
   * </code> for exact number values or <code>INum</code> for approximated numbers.
   *
   * @return
   */
  default boolean isReal() {
    return this instanceof IReal;
  }

  /**
   * Test if this expression is a {@link IBuiltInSymbol} symbol and the evaluator implements the
   * {@link IRealConstant}.
   *
   */
  default boolean isRealConstant() {
    return false;
  }

  /**
   * Test if this expression is a real matrix (i.e. an instance of {@link ASTRealMatrix} or a <code>
   * List[List[...],...,List[...]]</code> matrix with elements of type <code>
   * org.matheclipse.core.expression.Num</code>.
   *
   * @return
   */
  default boolean isRealMatrix() {
    return false;
  }

  /**
   * Test if this expression is a number with no imaginary component. I.e. an instance of type
   * <code>IRational</code> or <code>INum</code>.
   *
   * @return
   * @deprecated use {@link isReal()}
   */
  @Deprecated
  default boolean isRealNumber() {
    return isReal();
  }

  /**
   * Test if this expression is a real function (i.e. a number, a symbolic constant or an integer
   * function where all arguments are also &quot;reals functions&quot;)
   *
   * @return <code>true</code>, if the given expression is a real function or value.
   * @see #isIntegerResult
   */
  default boolean isRealResult() {
    if (AbstractAssumptions.assumeReal(this) == S.True) {
      return true;
    }
    return this instanceof IReal;
  }

  /**
   * Test if this expression is a real vector (i.e. an instance of {@link ASTRealVector} or a
   * <code>List(...)</code> with real number elements and at least one of type
   * <code>org.matheclipse.core.expression.Num</code>.
   *
   * @return
   */
  default boolean isRealVector() {
    return false;
  }

  /**
   * Test if this expression is a relational operation for {@link S#Equal},{@link S#Unequal},@link
   * S#GreaterEqual},{@link S#LessEqual},@link S#Greater} or {@link S#Less} or ternary operation
   * for @link S#GreaterEqual},{@link S#LessEqual},@link S#Greater} or {@link S#Less} or quaterny
   * operation for {@link S#Inequality}
   * 
   * @return
   */
  default boolean isRelational() {
    return false;
  }

  /**
   * Test if this expression is a relational binary operation {@link S#Equal}, {@link S#Unequal},
   * {@link S#GreaterEqual}, {@link S#LessEqual}, {@link S#Greater} or {@link S#Less}
   * 
   * @return
   */
  default boolean isRelationalBinary() {
    return false;
  }

  /**
   * Test if this expression has a negative result (i.e. <code>Re(this)<0</code>) for it's real part
   * or is assumed to have a negative real part.
   *
   * @return <code>true</code>, if the given expression is a negative real part function or value.
   */
  default boolean isReNegativeResult() {
    return AbstractAssumptions.assumeReNegative(this);
  }

  /**
   * Test if this expression is the <code>Repetead</code> function <code>Repetead(&lt;pattern1&gt;)
   * </code>.
   *
   * @return
   */
  default boolean isRepeated() {
    return false;
  }

  /**
   * Test if this expression has a positive result (i.e. <code>Re(this)>0</<code></code>) for it's
   * real part or is assumed to have a positive real part.
   *
   * @return <code>true</code>, if the given expression is a positive real part function or value.
   */
  default boolean isRePositiveResult() {
    return AbstractAssumptions.assumeRePositive(this);
  }

  default boolean isRGBColor() {
    return isAST(S.RGBColor, 4, 5)
        || (isAST(S.RGBColor, 1) && ((IAST) this).arg1().isAST(S.List, 4, 5));
  }

  /**
   * Test if this expression is of the form <code>Rule[&lt;arg1&gt;, &lt;arg2&gt;]</code>.
   *
   * @return
   */
  default boolean isRule() {
    return false;
  }

  /**
   * Test if this expression is of the form <code>Rule[&lt;lhs&gt;, ...]</code>.
   * 
   * @param lhs
   * @return
   */
  default boolean isRule(IExpr lhs) {
    return false;
  }

  /**
   * Test if this expression is of the form <code>Rule[&lt;arg1&gt;, &lt;arg2&gt;]</code> or <code>
   * RuleDelayed[&lt;arg1&gt;, &lt;arg2&gt;]</code>.
   *
   * @return
   */
  default boolean isRuleAST() {
    return false;
  }

  /**
   * Test if this expression is of the form <code>Rule[&lt;lhs&gt;, ...]</code> or <code>
   * RuleDelayed[&lt;lhs&gt;, ...]</code>.
   *
   * @return
   */
  default boolean isRuleAST(IExpr lhs) {
    return false;
  }

  /**
   * Test if this expression is of the form <code>RuleDelayed[&lt;arg1&gt;, &lt;arg2&gt;]</code>.
   *
   * @return
   */
  default boolean isRuleDelayed() {
    return false;
  }

  /**
   * Test if this expression equals the given expression. If the compared expressions are of the
   * same numeric type, they are equal to {@link Config#DOUBLE_TOLERANCE}.
   *
   * @param expression
   * @return
   */
  default boolean isSame(IExpr expression) {
    return isSame(expression, Config.DOUBLE_TOLERANCE);
  }

  /**
   * Test if this expression equals the given expression. If the compared expressions are of the
   * same numeric type, they are equal to a given EPSILON
   *
   * @param expression
   * @param epsilon
   * @return
   */
  default boolean isSame(IExpr expression, double epsilon) {
    return equals(expression);
  }

  /**
   * Check if the object at index 0 (i.e. the head of the list) is the same object as <code>head
   * </code> and if the size of the list is greater or equal <code>length</code>.
   *
   * @param head object to compare with element at location <code>0</code>
   * @param length
   * @return
   */
  default boolean isSameHeadSizeGE(ISymbol head, int length) {
    return false;
  }

  /**
   * Test if this expression is a sequence (i.e. an AST with head Sequence)
   *
   * @return
   */
  default boolean isSequence() {
    return false;
  }

  /**
   * Test if this expression is the function <code>Sin[&lt;arg&gt;]</code>
   *
   * @return
   */
  default boolean isSin() {
    return false;
  }

  /**
   * Test if this expression is the function <code>Sinh[&lt;arg&gt;]</code>
   *
   * @return
   */
  default boolean isSinh() {
    return false;
  }

  /**
   * Test if this expression is the function <code>Slot[&lt;integer-value&gt;]</code> (i.e. #1, #2,
   * #3,....)
   *
   * @return
   */
  default boolean isSlot() {
    return false;
  }

  /**
   * Test if this expression is the function <code>SlotSequence[&lt;integer-value&gt;]</code>
   *
   * @return
   */
  default boolean isSlotSequence() {
    return false;
  }

  /**
   * Test if this expression is the function <code>Span[...]</code> with 2 or 3 arguments.
   *
   * @param size the size of an AST for which <code>Span[]</code> should be applied.
   * @return <code>null</code> if this is no <code>Span[...]</code> expression.
   */
  default int[] isSpan(int size) {
    return null;
  }

  /**
   * Test if this expression is a instance of SparseArrayExpr
   *
   * @return
   */
  default boolean isSparseArray() {
    return false;
  }

  /**
   * Returns <code>true</code> if <code>this</code> is {@link #isPresent()} and free of any special
   * symbols/functions {@link S#Indeterminate}, {@link S#DirectedInfinity},
   * {@link S#ComplexInfinity}.
   */
  default boolean isSpecialsFree() {
    Predicate<IExpr> predicate = x -> x == S.DirectedInfinity || x == S.Indeterminate;
    return isFree(predicate, true);
  }

  /**
   * Returns <code>true</code> if <code>this</code> is {@link #isPresent()} and free of any special
   * symbols/functions {@link S#Indeterminate}, {@link S#DirectedInfinity},
   * {@link S#ComplexInfinity}.
   */
  default boolean isIndeterminateFree() {
    Predicate<IExpr> predicate = x -> x == S.Indeterminate;
    return isFree(predicate, true);
  }

  /**
   * Test if this expression is the function <code>Power[&lt;arg1&gt;, 1/2]</code> (i.e. <code>
   * Sqrt[&lt;arg1&gt;]</code>).
   *
   * @return
   */
  default boolean isSqrt() {
    if (isPower() && second().isNumEqualRational(F.C1D2)) {
      return true;
    }
    return false;
  }

  /**
   * Test if this expression is the function <code>Power[&lt;arg1&gt;, 1/2]</code> (i.e. <code>
   * Sqrt[&lt;arg1&gt;]</code>) or <code>-Power[&lt;arg1&gt;, 1/2]</code> (i.e. <code>
   * -Sqrt[&lt;arg1&gt;]</code>)
   *
   * @return the pair <code[{1,Sqrt(....)}</code> or <code>{-1,Sqrt(...))</code> if it's a
   *         <code>Power()</code> form or {@link F#NIL} if it's not a <code>Power()</code> form.
   */
  default IPair isSqrtExpr() {
    if (isSqrt()) {
      return F.pair(F.C1, this);
    }
    if (isTimes() && first().equals(F.CN1) && size() == 3) {
      if (second().isPower() && second().second().isNumEqualRational(F.C1D2)) {
        return F.pair(F.CN1, second());
      }
    }
    return F.NIL;
  }

  /**
   * Test if this expression is a string (instanceof IStringX)
   *
   * @return
   */
  default boolean isString() {
    return this instanceof IStringX;
  }

  /**
   * Test if this expression is a string (instanceof IStringX) and equals <code>str</code>
   *
   * @return
   */
  default boolean isString(String str) {
    return this instanceof IStringX && toString().equals(str);
  }

  default boolean isStringIgnoreCase(String str) {
    return this instanceof IStringX && toString().equalsIgnoreCase(str);
  }

  /**
   * Test if this expression is the function <code>Subscript[var, index1, index2, ...]</code> with
   * at least one index, such as <code>Subscript[x, 1]</code> or <code>Subscript[Y, 4, 0]</code>.
   * <code>var</code> has to be a variable.
   *
   * @return
   */
  default boolean isSubscript() {
    return false;
  }

  /**
   * Test if this expression is a symbol (instanceof ISymbol)
   *
   * @return
   */
  default boolean isSymbol() {
    return this instanceof ISymbol;
  }

  /**
   * Test if this expression is a symbol (instanceof ISymbol) or a pattern object (instanceof
   * IPatternObject)
   *
   * @return
   */
  default boolean isSymbolOrPattern() {
    return this instanceof ISymbol || this instanceof IPatternObject;
  }

  /**
   * Test if this expression is the function <code>Tan[&lt;arg&gt;]</code>
   *
   * @return
   */
  default boolean isTan() {
    return false;
  }

  /**
   * Test if this expression is the function <code>Tanh[&lt;arg&gt;]</code>
   *
   * @return
   */
  default boolean isTanh() {
    return false;
  }

  /**
   * Test if this expression is the multiplication function <code>
   * Times[&lt;arg1&gt;, &lt;arg2&gt;, ...]</code> with at least 2 arguments.
   *
   * @return
   */
  default boolean isTimes() {
    return false;
  }

  /**
   * Test if this expression is the {@link S#Times} function <code>
   * Times[&lt;arg1&gt;, &lt;arg2&gt;]</code> with exactly 2 arguments.
   *
   * @return
   */
  default boolean isTimes2() {
    return false;
  }

  /**
   * Test if this expression is the {@link S#Times} function <code>
   * Times[&lt;arg1&gt;, &lt;arg2&gt;, &lt;arg3&gt;]</code> with exactly 3 arguments.
   *
   * @return
   */
  default boolean isTimes3() {
    return false;
  }

  default COMPARE_TERNARY isTranscendental() {
    return COMPARE_TERNARY.UNDECIDABLE;
  }

  /**
   * Test if this expression is a trigonometric function.
   *
   * <p>
   * <b> Note</b>: ArcTan(x,y) can have 2 arguments and is considered as a trigonometric function.
   * All other detected function types have 1 argument.
   *
   */
  default boolean isTrigFunction() {
    return false;
  }

  /**
   * Test if this expression is a trigonometric function which will be transformed by
   * {@link S#TrigToExp} to an exponential function.
   * 
   */
  default boolean isTrigToExpFunction() {
    return false;
  }

  /**
   * Test if this expression equals the symbol {@link S#True}.
   *
   * @return <code>true</code> if the expression equals symbol {@link S#True} and <code>false
   *     </code> in all other cases
   */
  default boolean isTrue() {
    return false;
  }

  /**
   * Test if this expression is representing <code>Undefined</code>
   *
   * @return
   */
  default boolean isUndefined() {
    return false;
  }

  /**
   * Test if this expression is the function <code>Underflow( )</code> by checking the head is equal
   * to {@link S#Underflow} and the function contains no arguments.
   *
   * @return
   */
  default boolean isUnderflow() {
    return false;
  }

  default boolean isUnequalResult(INumber num) {
    return AbstractAssumptions.assumeUnequal(this, num);
  }

  /**
   * Test if this expression is the function <code>Unevaluated[&lt;arg&gt;]</code>
   *
   * @return
   */
  default boolean isUnevaluated() {
    return false;
  }

  /** {@inheritDoc} */
  @Override
  default boolean isUnit() {
    return true;
  }

  /**
   * Returns <code>true</code>, if this symbol or ast expression is bound to a value (i.e. the
   * evaluation returns an <i>assigned</i> value).
   * 
   * @param method TODO
   * @return
   */
  default boolean isValue(int method) {
    return false;
  }

  /**
   * <p>
   * Test if this expression is a variable which doesn't has attribute {@link ISymbol#CONSTANT}.
   * Calls {@link #isVariable(boolean)} as {@code isVariable(false)}.
   *
   */
  default boolean isVariable() {
    return isVariable(false);
  }

  /**
   * <p>
   * Test if this expression is a variable which doesn't has attribute {@link ISymbol#CONSTANT}.
   * <p>
   * If <code>polynomialQTest==true</code> this method tests, as if function {@link S#PolynomialQ}
   * for the polynomials variable was called, where especially {@link IAST} function expressions
   * other than sums, products, and integer powers can be used as polynomial variables.
   * 
   * @param polynomialQTest do a more relaxed variable test for {@link S#PolynomialQ}
   *
   * @return
   * @see #isConstantAttribute()
   * @see #isSymbol()
   */
  default boolean isVariable(boolean polynomialQTest) {
    return false;
  }

  /**
   * Test if this expression is a vector and return the length of the vector. This expression is
   * only a vector, if the expression is a <code>ASTRealVector</code> or a <code>List(...)</code>
   * and no element is itself a <code>List(...)</code> or a <code>SparseArray(...)</code> of
   * dimension <code>1</code>;
   *
   * @return <code>-1</code> if the expression is no vector or <code>size()-1</code> of this vector
   *         AST.
   */
  default int isVector() {
    // default: no vector
    return -1;
  }

  /**
   * Test if this expression is the With function <code>With[&lt;arg1&gt;, &lt;arg2&gt;]</code>
   *
   * @return
   */
  default boolean isWith() {
    return false;
  }

  /**
   * Test if this expression equals <code>0</code> in symbolic or numeric mode.
   *
   * @return
   */
  @Override
  default boolean isZero() {
    return false;
  }

  /**
   * {@inheritDoc}
   *
   * <p>
   * Calls <code>PossibleZeroQ()</code>
   */
  @Override
  default boolean isZERO() {
    if (isNumber()) {
      return isZero();
    }
    return isAST() && CompareUtil.isPossibleZeroQ((IAST) this, false,
        Config.SPECIAL_FUNCTIONS_TOLERANCE, EvalEngine.get());
    // PredicateQ.isZeroTogether(this, EvalEngine.get());
  }

  /**
   * Test if this expression equals <code>0</code> in symbolic or numeric mode or an assumption is
   * set that the expression equals <code>0</code>.
   * 
   * @return
   */
  default boolean isZeroResult() {
    return isZero() || AbstractAssumptions.assumeEqual(this, F.C0);
  }

  /**
   * Jacobi function. For nonnegative integer values of <code>ν</code> gives the Jacobi polynomial.
   * <p>
   *
   * @param b
   * @param c
   * @param x
   * @return
   */
  default IExpr jacobiP(IExpr a, IExpr b, IExpr z) {
    return F.NIL;
  }

  default IExpr laguerreL(IExpr arg2) {
    return F.NIL;
  }

  default IExpr laguerreL(IExpr arg2, IExpr arg3) {
    return F.NIL;
  }

  /**
   * Get the last element of the <code>AST</code> list (i.e. get(size()-1). Return {@link F#NIL} if
   * this object isn't an <code>AST</code>.
   *
   * @return the last argument of the function represented by this <code>AST</code> or {@link F#NIL}
   * @throws IndexOutOfBoundsException if this is an <code>AST</code> without arguments
   * @see #first()
   * @see #rest()
   */
  default IExpr last() {
    if (size() > 1) {
      return get(size() - 1);
    }
    return F.NIL;
  }

  /**
   * If this is of type {@link IAST}, find the last argument position, which fulfills the <code>
   * predicate</code>. The search starts at index <code>argSize()</code>. Otherwise return
   * <code>-1</code>.
   *
   * <p>
   * <b>Note</b>: If this is an <code>IAssociation</code> the position of the rule will be searched.
   *
   * @param predicate
   * @return the index of the last occurrence of the specified predicate, or <code>-1</code> if no
   *         position was found
   */
  default int lastIndexOf(IExpr object) {
    return -1;
  }

  /**
   * If this is of type {@link IAST}, find the last argument position, which fulfills the <code>
   * predicate</code>. The search starts at the last index <code>argSize()</code>. Otherwise return
   * <code>-1</code>.
   *
   * <p>
   * <b>Note</b>: If this is an <code>IAssociation</code> the position of the rule will be searched.
   *
   * @param predicate
   * @return the index of the last occurrence of the specified predicate, or <code>-1</code> if no
   *         position was found
   */
  default int lastIndexOf(final Predicate<? super IExpr> test) {
    return -1;
  }

  default IExpr lcm(IExpr that) {
    return S.LCM.of(this, that);
  }

  /**
   * Count the number of indivisible subexpressions (atoms/leaves) of this expression.
   *
   * @return
   */
  default long leafCount() {
    return isAtom() ? 1L : 0L;
  }

  /**
   * Count the number of leaves of this expression; for integer numbers in exact integer, fractional
   * and complex numbers count the digits of the integers. This function is used in <code>Simplify
   * </code> as the default &quot;complexity function&quot;. <b>Note:</b>: {@link S#Indeterminate}
   * returns value <code>Long.MAX_VALUE</code>
   *
   * @return
   */
  default long leafCountSimplify() {
    return leafCount();
  }

  default IExpr legendreP(IExpr arg2) {
    return F.NIL;
  }

  default IExpr legendreP(IExpr arg2, IExpr arg3) {
    return F.NIL;
  }

  default IExpr legendreQ(IExpr arg2) {
    return F.NIL;
  }

  default IExpr legendreQ(IExpr arg2, IExpr arg3) {
    return F.NIL;
  }



  /**
   * Evaluate {@link S#Less} directly if both arguments are real numbers, otherwise evaluate the
   * built-in <code>Less</code> function.
   * <ul>
   * <li>return {@link S#True} if the comparison is <code>true</code></li>
   * <li>return {@link S#False} if the comparison is <code>false</code></li>
   * </ul>
   * 
   * @param a1
   * @return
   */
  default IExpr less(final IExpr a1) {
    if (isReal() && a1.isReal()) {
      return ((IReal) this).isLT(((IReal) a1)) ? S.True : S.False;
    }
    return F.Less(this, a1)//
        .eval();
  }

  /**
   * Evaluate {@link S#LessEqual} directly if both arguments are real numbers, otherwise evaluate
   * the built-in <code>LessEqual</code> function.
   *
   * <ul>
   * <li>return {@link S#True} if the comparison is <code>true</code></li>
   * <li>return {@link S#False} if the comparison is <code>false</code></li>
   * </ul>
   * * @param a1
   * 
   * @return
   */
  default IExpr lessEqual(final IExpr a1) {
    if (isReal() && a1.isReal()) {
      return ((IReal) this).isLE(((IReal) a1)) ? S.True : S.False;
    }
    return F.LessEqual(this, a1)//
        .eval();
  }

  /**
   * Compare if <code>this <= that</code:
   * <ul>
   * <li>return {@link S#True} if the comparison is <code>true</code></li>
   * <li>return {@link S#False} if the comparison is <code>false</code></li>
   * <li>return {@link F#NIL}if the comparison is undetermined (i.e. could not be evaluated)</li>
   * </ul>
   *
   * @param that
   * @return <code>S.True, S.False or F.NIL</code
   */
  public default IExpr lessEqualThan(IExpr that) {
    COMPARE_TERNARY temp =
        CompareUtil.CONST_LESS_EQUAL.prepareCompare(this, that, EvalEngine.get());
    return convertToExpr(temp);
  }

  /**
   * Compare if <code>this <= other</code:
   * <ul>
   * <li>return {@link S#True} if the comparison is <code>true</code></li>
   * <li>return {@link S#False} if the comparison is <code>false</code></li>
   * <li>return {@link F#NIL}if the comparison is undetermined (i.e. could not be evaluated)</li>
   * </ul>
   * 
   * @param other
   * @return
   */
  public default IExpr lessEqualThan(int other) {
    return lessEqualThan(F.ZZ(other));
  }

  /**
   * Compare if <code>this < that</code:
   * <ul>
   * <li>return {@link S#True} if the comparison is <code>true</code></li>
   * <li>return {@link S#False} if the comparison is <code>false</code></li>
   * <li>return {@link F#NIL}if the comparison is undetermined (i.e. could not be evaluated)</li>
   * </ul>
   *
   * @param that
   * @return <code>S.True, S.False or F.NIL</code
   */
  public default IExpr lessThan(IExpr that) {
    COMPARE_TERNARY temp = CompareUtil.CONST_LESS.prepareCompare(this, that, EvalEngine.get());
    return convertToExpr(temp);
  }

  /**
   * Compare if <code>this < that</code:
   * <ul>
   * <li>return S.True if the comparison is <code>true</code></li>
   * <li>return S.False if the comparison is <code>false</code></li>
   * <li>return F.NIL if the comparison is undetermined (i.e. could not be evaluated)</li>
   * </ul>
   * 
   * @param other
   * @return
   */
  public default IExpr lessThan(int other) {
    return lessThan(F.ZZ(other));
  }

  /**
   * Compute limit x->xlim.
   * 
   * @param x
   * @param xlim
   * @param dir
   * @return
   */
  default IExpr limit(IExpr x, IExpr xlim) {
    return limit(x, xlim, "+");
  }

  /**
   * Compute limit x->xlim.
   * 
   * @param x
   * @param xlim
   * @param dir
   * @return
   */
  default IExpr limit(IExpr x, IExpr xlim, String dir) {
    IAST direction = F.Rule(xlim, S.Reals);
    if (dir.equals("+")) {
      direction = F.Rule(xlim, F.CN1);
    } else if (dir.equals("-")) {
      direction = F.Rule(xlim, F.C1);
    }
    return F.Limit.of(this, F.Rule(x, xlim), direction);
  }

  /**
   * If this is a linear expression <code>a + b * x</code> return the addend <code>a</code> at index
   * <code>0</code> and the multiplicant <code>b</code> at index <code>1</code>
   *
   * @param variable the variable <code>x</code> to check for linearity
   * @return <code>null</code> if this is not a linear expression
   */
  default IExpr[] linear(IExpr variable) {
    return null;
  }

  @Override
  default IExpr linearCombination(double a1, IExpr b1, double a2, IExpr b2) {
    return linearCombination(new double[] {a1, a2}, new IExpr[] {b1, b2});
  }

  @Override
  default IExpr linearCombination(double a1, IExpr b1, double a2, IExpr b2, double a3, IExpr b3) {
    return linearCombination(new double[] {a1, a2, a3}, new IExpr[] {b1, b2, b3});
  }

  @Override
  default IExpr linearCombination(double a1, IExpr b1, double a2, IExpr b2, double a3, IExpr b3,
      double a4, IExpr b4) {
    return linearCombination(new double[] {a1, a2, a3, a4}, new IExpr[] {b1, b2, b3, b4});
  }

  @Override
  default IExpr linearCombination(double[] a, IExpr[] b) throws MathIllegalArgumentException {
    INumber number = F.C0;
    if (a.length == 0) {
      return number;
    }
    int k = 0;
    if (b[0] instanceof Num) {
      double sum = 0.0;
      for (k = 0; k < a.length; k++) {
        IExpr bk = b[k];
        if (bk instanceof Num) {
          sum = Math.fma(a[k], bk.evalfNaN(), sum);
        } else {
          break;
        }
      }
      number = F.num(sum);
      if (k >= a.length) {
        return number;
      }
    }
    IASTAppendable result = F.PlusAlloc(a.length);
    result.append(number);
    for (int i = k; i < a.length; i++) {
      IExpr bi = b[i];
      if (bi.isNumber()) {
        number = number.plus(F.num(a[i]).times(((INumber) bi)));
      } else {
        result.append(F.Times(F.num(a[i]), bi));
      }
    }
    if (result.argSize() == 1) {
      return number;
    }
    result.set(1, number);
    return result;
  }

  @Override
  default IExpr linearCombination(IExpr a1, IExpr b1, IExpr a2, IExpr b2) {
    return linearCombination(new IExpr[] {a1, a2}, new IExpr[] {b1, b2});
  }

  @Override
  default IExpr linearCombination(IExpr a1, IExpr b1, IExpr a2, IExpr b2, IExpr a3, IExpr b3) {
    return linearCombination(new IExpr[] {a1, a2, a3}, new IExpr[] {b1, b2, b3});
  }

  @Override
  default IExpr linearCombination(IExpr a1, IExpr b1, IExpr a2, IExpr b2, IExpr a3, IExpr b3,
      IExpr a4, IExpr b4) {
    return linearCombination(new IExpr[] {a1, a2, a3, a4}, new IExpr[] {b1, b2, b3, b4});
  }

  @Override
  default IExpr linearCombination(IExpr[] a, IExpr[] b) throws MathIllegalArgumentException {
    INumber number = F.C0;
    if (a.length == 0) {
      return number;
    }
    int k = 0;
    if (a[0] instanceof Num && b[0] instanceof Num) {
      double sum = 0.0;
      for (k = 0; k < a.length; k++) {
        IExpr ak = a[k];
        IExpr bk = b[k];
        if (ak instanceof Num && bk instanceof Num) {
          sum = Math.fma(a[k].evalfNaN(), bk.evalfNaN(), sum);
        } else {
          break;
        }
      }
      number = F.num(sum);
      if (k >= a.length) {
        return number;
      }
    }
    IASTAppendable result = F.PlusAlloc(a.length);
    result.append(number);
    for (int i = 0; i < a.length; i++) {
      IExpr ai = a[i];
      IExpr bi = b[i];
      if (ai.isNumber() && bi.isNumber()) {
        number = number.plus(((INumber) ai).times((INumber) bi));
      } else {
        result.append(F.Times(a[i], b[i]));
      }
    }
    if (result.argSize() == 1) {
      return number;
    }
    result.set(1, number);
    return result;
  }

  /**
   * If this is an expression of the form <code>a + b * x^n</code> with <code>n</code> integer,
   * return the addend at index <code>0</code> and the multiplicant at index <code>1</code> and the
   * exponent <code>n</code> at index <code>2</code>.
   *
   * @param variable the variable <code>x</code> in the formula
   * @return <code>null</code> if this is not an expression of the form <code>a+b*x^n</code>
   */
  default IExpr[] linearPower(IExpr variable) {
    return null;
  }

  @Override
  default IExpr log() {
    return S.Log.of(this);
  }

  default IExpr log(final IExpr base) {
    return F.NIL;
  }

  @Override
  default IExpr log10() {
    return S.Log.of(F.C10, this);
  }

  @Override
  default IExpr log1p() {
    return S.Log.of(this.inc());
  }

  default IExpr logBarnesG() {
    return F.NIL;
  }

  /**
   * Numeric logarithm of the gamma function.
   *
   * @param z The argument.
   *
   * @return <code>log&Gamma;(z)</code>
   */
  default IExpr logGamma() {
    return F.NIL;
  }

  /**
   * Numeric logarithmic integral.
   * <p>
   *
   * @return li(z)
   */
  default IExpr logIntegral() {
    return F.NIL;
  }

  /**
   * Logistic sigmoid.
   *
   * @return &sigma;(z)
   */
  default IExpr logisticSigmoid() {
    return F.NIL;
  }

  /**
   * If this is a <code>Interval[{lower, upper}]</code> expression return the <code>lower</code>
   * value. If this is a <code>IReal</code> expression return <code>this</code>.
   *
   * @return <code>F.NIL</code> if this expression is no interval and no signed number.
   */
  public default IExpr lower() {
    return F.NIL;
  }

  /**
   * Return <code>this</code> if <code>isAST(head)==true</code>, otherwise create a new list <code>
   * {this}</code> from this (i.e. return <code>F.unaryAST1(head, this)</code>).
   *
   * @return <code>this</code> if <code>isAST(head)==true</code>, otherwise return
   *         <code>F.unaryAST1(head, this)
   *     </code>.
   */
  default IAST makeAST(IExpr head) {
    return F.unaryAST1(head, this);
  }

  /**
   * Return <code>this</code> if <code>isList()==true</code>, otherwise create a new list <code>
   * {this}</code> from this (i.e. return <code>F.List(this)</code>).
   *
   * @return <code>this</code> if <code>isList()==true</code>, otherwise return <code>F.List(this)
   *     </code>.
   */
  default IAST makeList() {
    return F.List(this);
  }

  /**
   * If a value is present (i.e. this unequals F.NIL), apply the provided mapping function to it,
   * and if the result is non-NIL, return the result. Otherwise return <code>F.NIL</code>
   *
   * @param mapper a mapping function to apply to the value, if present
   * @return an IExpr describing the result of applying a mapping function to the value of this
   *         object, if a value is present, otherwise return <code>F.NIL</code>.
   */
  default IExpr mapExpr(Function<? super IExpr, ? extends IExpr> mapper) {
    return mapper.apply(this);
  }

  /**
   * This method assumes that <code>this</code> is a list of lists in matrix form. It combines the
   * column values in a list as argument for the given <code>function</code>. <b>Example</b> a
   * matrix <code>{{x1, y1,...}, {x2, y2, ...}, ...}</code> will be converted to <code>
   * {f.apply({x1, x2,...}), f.apply({y1, y2, ...}), ...}</code>
   *
   * @param dim the dimension of the matrix
   * @param f a unary function
   * @return
   */
  default IExpr mapMatrixColumns(int[] dim, Function<IExpr, IExpr> f) {
    return F.NIL;
  }

  /**
   * <p>
   * If <code>this</code> is an {@link IAST}:
   * <p>
   * Maps the elements of this {@link IAST} on the first level of arguments with the code
   * <code>replacement.setAtCopy(position, this)</code>, there <code>replacement</code> is an IAST
   * at which the argument at the given position will be replaced by the currently mapped element.
   * This can be used to create an effect as if &quot;the <code>position</code>-th argument of an
   * IAST object would be <code>Listable</code>&quot;.
   *
   * <p>
   * If <code>this</code> is an {@link IExpr}:
   * 
   * <p>
   * Return <code>replacement.setAtCopy(position, this)</code>
   *
   * <p>
   * Example for mapping, where the argument at the given position will be replaced by the current
   * argument of this AST:
   *
   * <pre>
   * plusAST.mapThread(F.D(F.Slot1, F.x), 1);
   * </pre>
   *
   * @param replacement an IAST there the argument at the given position is replaced by the
   *        currently mapped argument of this {@link IAST}.
   * @param position the position in <code>replacement</code> which should be replaced by the
   *        corresponding argument of this {@link IAST}
   * @return
   * @see IAST#map(Function, int)
   */
  default IASTMutable mapThread(final IAST replacement, int position) {
    return replacement.setAtCopy(position, this);
  }

  /**
   * A pattern match method that uses an {@link IPatternMatcher} to match <code>this</code> against
   * a given <code>pattern</code>. If the match is successful, a map with the matched pattern
   * variables as keys and the corresponding matched pattern objects as values is returned. If the
   * match fails, <code>null</code> is returned.
   *
   * @param pattern the pattern to match against this expression
   * @param engine the evaluation engine to use for pattern matching
   * @return a map with the matched pattern variables as keys and the corresponding matched pattern
   *         objects as values, or <code>null</code> if the match fails.
   */
  default Map<ISymbol, IExpr> match(final IExpr pattern, EvalEngine engine) {
    IPatternMatcher matcher = engine.evalPatternMatcher(pattern);
    if (matcher.test(this, engine)) {
      Map<ISymbol, IExpr> result = new HashMap<ISymbol, IExpr>();
      IPatternMap patternMap = matcher.getPatternMap();
      if (patternMap != null) {
        for (int i = 0; i < patternMap.size(); i++) {
          IExpr key = patternMap.getKey(i);
          IExpr value = patternMap.getValue(i);
          if (key.isSymbol() && value != null) {
            result.put((ISymbol) key, value);
          }
        }
      }
      return result;
    }
    return null;
  }

  /**
   * A pattern match method that uses {@link WildMatcher} a SymPy-like wildcard matcher with
   * semantics including support for commutative matching and exclusion constraints. This is
   * designed to be used with {@link WildPattern} objects that can carry exclusion conditions. The
   * matcher recursively traverses the pattern and expression trees, handling literal matches,
   * wildcard matches, and commutative structures like {@link S#Plus} and {@link S#Times}. It builds
   * a replacement dictionary that maps pattern wildcards to matched subexpressions.
   * 
   * @param wildPattern a pattern which can contain {@link WildPattern} objects. The pattern is
   *        matched against <code>this</code> and if the match is successful a map with the matched
   *        pattern variables as keys and the corresponding matched pattern objects as values is
   *        returned. If the match fails <code>null</code> is returned.
   * @param engine
   * @return a map with the matched pattern variables as keys and the corresponding matched pattern
   *         objects as values, or <code>null</code> if the match fails.
   */
  default Map<IExpr, IExpr> matchWild(final IExpr wildPattern, EvalEngine engine) {
    WildMatcher wildMatcher = new WildMatcher(wildPattern);
    return wildMatcher.match(wildPattern, this, engine);
  }


  /**
   * A pattern match method that uses {@link WildMatcher} a SymPy-like wildcard matcher with
   * semantics including support for commutative matching and exclusion constraints. This is
   * designed to be used with {@link WildPattern} objects that can carry exclusion conditions. The
   * matcher recursively traverses the pattern and expression trees, handling literal matches,
   * wildcard matches, and commutative structures like {@link S#Plus} and {@link S#Times}. It builds
   * a replacement dictionary that maps pattern wildcards to matched subexpressions.
   * 
   * @param wildPattern a pattern which can contain {@link WildPattern} objects. The pattern is
   *        matched against <code>this</code> and if the match is successful a map with the matched
   *        pattern variables as keys and the corresponding matched pattern objects as values is
   *        returned. If the match fails <code>null</code> is returned.
   */
  default Map<IExpr, IExpr> matchWild(final IExpr wildPattern) {
    return matchWild(wildPattern, EvalEngine.get());
  }

  /**
   * Returns an <code>IExpr</code> whose value is <code>(this - that)</code>. Calculates <code>
   * F.eval(F.Plus(this, F.Times(F.CN1, that)))</code> in the common case and uses a specialized
   * implementation for derived number classes.
   *
   * @param that
   * @return
   */
  default IExpr minus(final IExpr that) {
    return subtract(that);
  }

  default IExpr mod(final IExpr that) {
    return S.Mod.of(this, that);
  }

  /**
   * Get the elements of the <code>AST</code> or <code>ASTAssociation
   * </code> list with the last element removed. Return <code>F.NIL</code> if this object isn't an
   * <code>AST</code> or <code>ASTAssociation
   * </code>.
   *
   * @return the argument of the function represented by this <code>AST</code> with the last element
   *         removed or {@link F#NIL}
   * @see IExpr#head()
   */
  default IExpr most() {
    int size = size();
    if (size > 1) {
      return subList(1, size - 1);
    }
    return F.NIL;
  }

  @Override
  default IExpr multiply(double that) {
    return times(F.num(that));
  }

  /**
   * Additional multiply method which works with overriden <code>JAS</code> method.
   *
   * @param that
   * @return
   * @see IExpr#times(IExpr)
   */
  @Override
  default IExpr multiply(final IExpr that) {
    if ((isPlus() || that.isPlus()) && EvalEngine.get().isExpandCoefficientsMode()) {
      // JAS uses this method for polynomial coefficient arithmetic. Ordinary evaluation leaves a
      // product with a Plus argument undistributed, so a coefficient built by a chain of
      // pseudo-remainder steps keeps every intermediate product and grows without bound; expanding
      // collapses e.g. 11+10*Sqrt(2)-2*Sqrt(2)*(6+2*Sqrt(2)) back to 3-2*Sqrt(2). The mode is set
      // only around such a computation, because every other caller of this method wants the plain
      // evaluated product that #times(IExpr) returns. #multiply(int) distributes unconditionally.
      return F.evalExpand(times(that));
    }
    return times(that);
  }

  @Override
  public default IExpr multiply(int n) {
    if (isPlus()) {
      return F.evalExpand(times(F.ZZ(n)));
    }
    return times(F.ZZ(n));
  }

  /**
   * Multiply <code>this * that</code>. If oneof the arguments is a <code>Plus</code> expression,
   * distribute the other expression other <code>Plus</code>.
   *
   * @param that
   * @return
   */
  default IExpr multiplyDistributed(final IExpr that) {
    if (isZero()) {
      return this;
    }
    if (that.isZero()) {
      return that;
    }
    if (isOne()) {
      return that;
    }
    if (that.isOne()) {
      return this;
    }
    if (isPlus()) {
      if (that.isPlus()) {
        IExpr temp = ((IAST) this).map(x -> x.multiplyDistributed(that), 1);
        return EvalEngine.get().evaluate(temp);
      }
      IExpr temp = mapThread(F.binaryAST2(S.Times, F.Slot1, that), 1);
      return EvalEngine.get().evaluate(temp);
    } else if (that.isPlus()) {
      IExpr temp = that.mapThread(F.binaryAST2(S.Times, this, F.Slot1), 2);
      return EvalEngine.get().evaluate(temp);
    }
    return times(that);
  }

  /** {@inheritDoc} */
  @Override
  default IExpr negate() {
    return opposite();
  }

  /**
   * Additional negative method, which works like opposite to fulfill groovy's method signature
   *
   * @return
   * @see #opposite()
   */
  default IExpr negative() {
    return opposite();
  }

  @Override
  default IExpr newInstance(double arg) {
    return F.num(arg);
  }

  /**
   * Converts a <b>special expression</b> (like a series, association, dataset, sparse array, ...)
   * into a standard <i>normalized</i> expression.
   *
   * <pre>
   * &gt;&gt; Normal(SeriesData(x, 0, {1, 0, -1, -4, -17, -88, -549}, -1, 6, 1))
   * 1/x-x-4*x^2-17*x^3-88*x^4-549*x^5
   * </pre>
   *
   * @param nilIfUnevaluated if <code>true</code> return <code>F.NIL</code>, if no evaluation is
   *        necessary, otherwise <code>this</code>.
   * @return the standard expression for <b>special expression</b> or <code>F.NIL</code> otherwise
   */
  default IExpr normal(boolean nilIfUnevaluated) {
    return nilIfUnevaluated ? F.NIL : this;
  }

  default IExpr one() {
    return F.C1;
  }

  default IExpr oneIdentity0() {
    return this;
  }

  default IExpr oneIdentity1() {
    return this;
  }

  /**
   * Returns an <code>IExpr</code> whose value is <code>(-1) * this</code>. Calculates <code>
   * F.eval(F.Times(F.CN1, this))</code> in the common case and uses a specialized implementation
   * for derived number classes.
   *
   * @return
   * @see #negative()
   */
  default IExpr opposite() {
    return times(F.CN1);
  }

  /**
   * The <code>F.NIL#optional()</code> method always returns <code>that</code>. All other objects
   * which implement this method returns <code>that</code> if <code>that!=null</code> or <code>this
   * </code> if <code>that==null</code>
   *
   * @return <code>that</code> if <code>that!=null</code> or <code>this</code> in all other cases.
   * @see NILPointer#optional(IExpr)
   */
  default IExpr optional() {
    return S.exprID(this);
  }

  /**
   * Apply the <code>Or</code> operator
   *
   * @param that
   * @return
   * @deprecated use {@link F#Or(IExpr, IExpr)}
   */
  @Deprecated
  default IExpr or(final IExpr that) {
    return F.Or(this, that);
  }

  /**
   * Return <code>this</code> if <code>this</code> unequals <code>F.NIL</code> , otherwise return
   * <code>other</code>.
   *
   * @param other
   * @return <code>this</code> if <code>this</code> unequals <code>F.NIL</code>, otherwise return
   *         <code>other</code>.
   * @see java.util.Optional#orElse(Object)
   */
  default IExpr orElse(final IExpr other) {
    return this;
  }

  /**
   * Return <code>this</code> if <code>this</code> unequals <code>F.NIL</code> , otherwise invoke
   * {@code other} and return the result of that invocation.
   *
   * @param other a {@code Supplier} whose result is returned if no value is present
   * @return <code>this</code> if <code>this</code> unequals <code>F.NIL</code>, otherwise the
   *         result of {@code other.get()}
   */
  default IExpr orElseGet(Supplier<? extends IExpr> other) {
    return this;
  }

  /**
   * Return <code>this</code> if <code>this</code> unequals <code>F.NIL</code> , otherwise throw an
   * exception to be created by the provided supplier.
   *
   * @apiNote A method reference to the exception constructor with an empty argument list can be
   *          used as the supplier. For example, {@code IllegalStateException::new}
   * @param <X> Type of the exception to be thrown
   * @param exceptionSupplier The supplier which will return the exception to be thrown
   * @return <code>this</code> if <code>this</code> unequals <code>F.NIL</code> or throw an
   *         exception
   * @throws X if there is no value present
   */
  default <X extends Throwable> IExpr orElseThrow(Supplier<? extends X> exceptionSupplier)
      throws X {
    return this;
  }

  /**
   * Select all elements by applying the <code>predicate</code> to each argument in this <code>AST
   * </code> and append the arguments which satisfy the predicate to the <code>1st element</code> of
   * the resulting AST, or otherwise append it to the <code>2nd element</code> of the resulting AST.
   *
   * <p>
   * See: <a href= "https://people.eecs.berkeley.edu/~fateman/papers/partition.pdf">Fateman -
   * Partitioning of Algebraic Subexpressions in Computer Algebra Systems</a>
   *
   * @param operator the if the head of this expression equals <code>operator</code>, otherwise
   *        return <code>F.NIL</code>.
   * @param predicate the predicate which filters each element in this AST
   * @param initTrue the result for the 1st result element, if the predicate doesn't give <code>true
   *     </code> for any of the arguments in this AST.
   * @param initFalse the result for the 2nd result element, if the predicate doesn't give <code>
   *     false</code> for any of the arguments in this AST.
   * @param combiner the 1st and 2md results element head
   * @return <code>F.NIL</code> if partitioning wasn't possible
   */
  default IAST partition(ISymbol operator, Predicate<? super IExpr> predicate, IExpr initTrue,
      IExpr initFalse, ISymbol combiner, ISymbol action) {
    return F.NIL;
  }

  /**
   * Select all elements by applying the <code>predicate</code> to each argument in this <code>
   * Plus(...)</code> expression and append the arguments which satisfy the predicate to the <code>
   * 1st element</code> of the resulting AST, or otherwise append it to the <code>2nd element</code>
   * of the resulting AST.
   *
   * <p>
   * See: <a href= "https://people.eecs.berkeley.edu/~fateman/papers/partition.pdf">Fateman -
   * Partitioning of Algebraic Subexpressions in Computer Algebra Systems</a>
   *
   * @param predicate the predicate which filters each element in this AST
   * @param initTrue the result for the 1st result element, if the predicate doesn't give <code>true
   *     </code> for any of the arguments in this AST.
   * @param initFalse the result for the 2nd result element, if the predicate doesn't give <code>
   *     false</code> for any of the arguments in this AST.
   * @return <code>F.NIL</code> if partitioning wasn't possible
   */
  default IAST partitionPlus(Predicate<? super IExpr> predicate, IExpr initTrue, IExpr initFalse,
      ISymbol action) {
    return F.NIL;
  }

  /**
   * Select all elements by applying the <code>predicate</code> to each argument in this <code>
   * Times(...)</code> expression and append the arguments which satisfy the predicate to the <code>
   * 1st element</code> of the resulting AST, or otherwise append it to the <code>2nd element</code>
   * of the resulting AST.
   *
   * <p>
   * See: <a href= "https://people.eecs.berkeley.edu/~fateman/papers/partition.pdf">Fateman -
   * Partitioning of Algebraic Subexpressions in Computer Algebra Systems</a>
   *
   * @param predicate the predicate which filters each element in this AST
   * @param initTrue the result for the 1st result element, if the predicate doesn't give <code>true
   *     </code> for any of the arguments in this AST.
   * @param initFalse the result for the 2nd result element, if the predicate doesn't give <code>
   *     false</code> for any of the arguments in this AST.
   * @return <code>F.NIL</code> if partitioning wasn't possible
   */
  default IAST partitionTimes(Predicate<? super IExpr> predicate, IExpr initTrue, IExpr initFalse,
      ISymbol action) {
    return F.NIL;
  }

  /**
   * Returns an <code>IExpr</code> whose value is <code>(this + that)</code>. Calculates <code>
   * F.eval(F.Plus(this, that))</code> in the common case and uses a specialized implementation for
   * derived number classes.
   *
   * @param that
   */
  default IExpr plus(final IExpr that) {
    return plus(that, false);
  }

  /**
   * Returns an <code>IExpr</code> whose value is <code>(this + that)</code>. Calculates <code>
   * F.eval(F.Plus(this, that))</code> in the common case and uses a specialized implementation for
   * derived number classes.
   *
   * @param that
   * @param returnNilIfUnevaluated if <code>true</code> and the expression is not evaluated, return
   *        {@link F#NIL}
   */
  default IExpr plus(final IExpr that, boolean returnNilIfUnevaluated) {
    if (that.isZero()) {
      return this;
    }
    if (this.isZero()) {
      return that;
    }

    IExpr basicPlus = PlusOp.numberLikePlus(this, that, returnNilIfUnevaluated);
    if (basicPlus.isPresent()) {
      return basicPlus;
    } else if (returnNilIfUnevaluated) {
      return F.NIL;
    }
    EvalEngine engine = EvalEngine.get();
    if (engine.isTogetherMode() && (this.isPlusTimesPower() || that.isPlusTimesPower())) {
      // the arithmetic of the together mode keeps the multiplied out form of a fraction
      return engine.evaluate(AlgebraUtil.togetherExpr(engine.evaluate(F.Plus(this, that)), engine));
    }
    return F.Plus(this, that)//
        .eval(engine);
  }

  default IExpr pochhammer(IExpr that) {
    return F.NIL;
  }

  /**
   * Numeric polygamma function.
   *
   * @param n The order.
   *
   * @return <code>&psi;<sup>(n)</sup>(x)</code>
   */
  default IExpr polyGamma(long n) {
    return F.NIL;
  }

  default IExpr polyLog(IExpr x) {
    return F.NIL;
  }

  @Override
  default IExpr pow(double n) {
    return S.Power.of(this, F.num(n));
  }

  @Override
  default IExpr pow(IExpr n) throws MathIllegalArgumentException {
    return S.Power.of(this, n);
  }

  @Override
  default IExpr pow(int n) {
    return S.Power.of(this, F.ZZ(n));
  }

  /**
   * Returns an <code>IExpr</code> whose value is <code>(this ^ that)</code>. Calculates <code>
   * F.eval(F.Power(this, that))</code> in the common case and uses a specialized implementation for
   * derived number classes.
   *
   * @param that
   * @return <code>(this ^ that)</code>
   */
  default IExpr power(final IExpr that) {
    if (that.isZero()) {
      if (!this.isZero()) {
        return F.C1;
      }
    } else if (that.isOne()) {
      return this;
    } else if (that.isMinusOne()) {
      if (this.isPlus() && this.size() == 3
          && (this.first().isRational() || this.first().isFactorSqrtExpr())
          && this.second().isFactorSqrtExpr()) {
        // rat1 + rat2 * Sqrt( rat3 );
        // or: rat1 * Sqrt( rat2 ) + rat3 * Sqrt( rat4 );
        IExpr p1 = first();
        IExpr p2 = second();

        IExpr denominator = F.Subtract.of(p1.sqr(), p2.sqr());
        if (denominator.isNumber()) {
          denominator = denominator.inverse();
          p1 = denominator.multiply(p1);
          p2 = denominator.multiply(p2);
          return p1.subtract(p2);
        }
      }
      if (this.isFactorSqrtExpr()) {
        if (isSqrt()) {
          return F.Times.of(first().inverse(), this);
        }
        if (isTimes()) {
          // rat1 * Sqrt( rat2 );
          IRational rat1 = (IRational) first();
          IRational rat2 = (IRational) second().first();
          return F.Times.of(rat1.inverse(), rat2.inverse(), second());
        }
      }
    }
    EvalEngine engine = EvalEngine.get();
    if (engine.isTogetherMode() && (this.isPlusTimesPower() || that.isPlusTimesPower())) {
      return engine.evaluate(AlgebraUtil.togetherExpr(engine.evaluate(F.Power(this, that)), engine));
    }
    return S.Power.of(engine, this, that);
  }

  /**
   * Returns an <code>IExpr</code> whose value is <code>(this ^ n)</code>. Calculates <code>
   * F.eval(F.Power(this, that))</code> in the common case and uses a specialized implementation for
   * derived number classes.
   *
   * @param n the exponent
   * @return <code>(this ^ n)</code>
   */
  @Override
  default IExpr power(final long n) {
    if (n == 0L) {
      if (!this.isZero()) {
        return F.C1;
      }
      // don't return F.Indeterminate here! The evaluation of F.Power()
      // returns Indeterminate
      return F.Power(this, F.C0);
    } else if (n == 1L) {
      return this;
    } else if (this.isNumber()) {
      if (isMinusOne()) {
        return n % 2 == 0 ? F.C1 : F.CN1;
      }
      long exp = n;
      if (n < 0) {
        exp *= -1;
      }
      int b2pow = 0;

      while ((exp & 1) == 0) {
        b2pow++;
        exp >>= 1;
      }

      INumber r = (INumber) this;
      INumber x = r;

      while ((exp >>= 1) > 0) {
        x = x.times(x);
        if ((exp & 1) != 0) {
          r = r.times(x);
        }
      }

      while (b2pow-- > 0) {
        r = r.times(r);
      }
      if (n < 0) {
        return r.inverse();
      }
      return r;
    }
    return F.Power(this, F.ZZ(n));
  }

  /**
   * Return the real part of this expression if possible. Otherwise return <code>Re(this)</code>.
   *
   * @return real part
   */
  public default IExpr re() {
    return S.Re.of(this);
  }

  @Override
  public default IExpr reciprocal() throws MathRuntimeException {
    return inverse();
  }

  @Override
  default IExpr remainder(double arg0) {
    return S.Mod.of(this);
  }

  @Override
  default IExpr remainder(IExpr that) {
    if (equals(that)) {
      return F.C0;
    }
    return this;
  }

  /**
   * Replace all (sub-) expressions with the given unary function. If no substitution matches, the
   * method returns <code>F.NIL</code>.
   *
   * @param function if the unary functions <code>apply()</code> method returns <code>F.NIL</code>
   *        the expression isn't substituted.
   * @return <code>F.NIL</code> if no substitution of a (sub-)expression was possible.
   */
  default IExpr replaceAll(final Function<IExpr, IExpr> function) {
    try {
      return accept(new VisitorReplaceAll(function));
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      if (Config.SHOW_STACKTRACE) {
        rex.printStackTrace();
      }
    }
    return F.NIL;
  }

  /**
   * Replace all (sub-) expressions with the given rule set. If no substitution matches, the method
   * returns <code>F.NIL</code>.
   *
   * @param listOfRules rules of the form <code>x-&gt;y</code> or <code>{a-&gt;b, c-&gt;d}</code>;
   *        the left-hand-side of the rule can contain pattern objects.
   * @return <code>F.NIL</code> if no substitution of a (sub-)expression was possible.
   */
  default IExpr replaceAll(final IAST listOfRules) {
    try {
      return accept(new VisitorReplaceAll(listOfRules));
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      if (Config.SHOW_STACKTRACE) {
        rex.printStackTrace();
      }
    }
    return F.NIL;
  }

  default IExpr replaceAll(ISymbol x, IExpr y) {
    return F.NIL;
  }

  default IExpr replaceAll(ISymbol[] x, IExpr[] y) {
    return F.NIL;
  }

  /**
   * Replace all (sub-) expressions with the given <code>java.util.Map</code>n. If no substitution
   * matches, the method returns <code>F.NIL</code>.
   *
   * @param map if the maps <code>get()</code> method returns <code>F.NIL</code> the expression
   *        isn't substituted.
   * @return <code>F.NIL</code> if no substitution of a (sub-)expression was possible.
   */
  default IExpr replaceAll(final Map<? extends IExpr, ? extends IExpr> map) {
    try {
      return accept(new VisitorReplaceAll(map));
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      if (Config.SHOW_STACKTRACE) {
        rex.printStackTrace();
      }
    }
    return F.NIL;
  }

  /**
   * Replace all subexpressions with the given rule set. A rule must contain the position of the
   * subexpression which should be replaced on the left-hand-side. If no substitution matches, the
   * method returns {@link F#NIL}.
   *
   * @param astRules rules of the form <code>position-&gt;y</code> or <code>
   *     {position1-&gt;b, position2-&gt;d}</code>
   * @param heads if <code>TRUE</code> also replace the heads of expressions
   * @return <code>F.NIL</code> if no substitution of a subexpression was possible.
   */
  default IExpr replacePart(final IAST astRules, IExpr.COMPARE_TERNARY heads) {
    try {
      return this.accept(new VisitorReplacePart(astRules, heads));
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      if (Config.SHOW_STACKTRACE) {
        rex.printStackTrace();
      }
    }
    return F.NIL;
  }

  /**
   * All subexpressions whose positions matches the left-hand-side (<code>lhs</code>) are replaced
   * with the right-hand-side (<code>rhs</code>). If no substitution matches, the method returns
   * {@link F#NIL}.
   * 
   * @param lhs the left-hand-side of the rule
   * @param rhs the right-hand-side of the rule
   * @param heads if <code>TRUE</code> also replace the heads of expressions
   * @return
   */
  default IExpr replacePart(final IExpr lhs, IExpr rhs, IExpr.COMPARE_TERNARY heads) {
    try {
      return this.accept(new VisitorReplacePart(lhs, rhs, heads));
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      if (Config.SHOW_STACKTRACE) {
        rex.printStackTrace();
      }
    }
    return F.NIL;
  }

  /**
   * Repeatedly replace all (sub-) expressions with the given unary function. If no substitution
   * matches, the method returns <code>this</code>.
   *
   * @param function if the unary functions <code>apply()</code> method returns <code>null</code>
   *        the expression isn't substituted.
   * @return <code>this</code> if no substitution of a (sub-)expression was possible.
   */
  default IExpr replaceRepeated(final Function<IExpr, IExpr> function) {
    return replaceRepeated(new VisitorReplaceAll(function), -1);
  }


  /**
   * Repeatedly replace all (sub-) expressions with the given rule set. If no substitution matches,
   * the method returns <code>this</code>.
   *
   * @param astRules rules of the form <code>x-&gt;y</code> or <code>{a-&gt;b, c-&gt;d}</code>; the
   *        left-hand-side of the rule can contain pattern objects.
   * @return <code>this</code> if no substitution of a (sub-)expression was possible.
   */
  default IExpr replaceRepeated(final IAST astRules) {
    return replaceRepeated(new VisitorReplaceAll(astRules), -1);
  }

  /**
   * Repeatedly replace all (sub-) expressions with the given visitor. If no substitution matches,
   * the method returns <code>this</code>.
   *
   * @param visitor
   * @param maxIterations the maximum number of iterations
   * @return <code>this</code> if no substitution of a (sub-)expression was possible.
   */
  default IExpr replaceRepeated(VisitorReplaceAll visitor, int maxIterations) {
    try {
      IExpr result = this;
      IExpr temp = accept(visitor);
      final EvalEngine engine = EvalEngine.get();
      int iterationLimit = engine.getIterationLimit();
      if (maxIterations > 0 && (iterationLimit < 0 || maxIterations < iterationLimit)) {
        iterationLimit = maxIterations;
      }
      int iterationCounter = 0;
      while (temp.isPresent()) {
        IExpr previous = result;
        result = engine.evaluate(temp);
        if (result.equals(previous)) {
          // a rule matched, but the expression is what it was: ReplaceRepeated ends when the
          // expression no longer changes, not when no rule matches any more. Rules such as
          // SUNF :> tosunf, whose function evaluates back to SUNF, used to go round until the
          // iteration limit.
          return result;
        }
        if (iterationLimit >= 0 && iterationLimit <= ++iterationCounter) {
          // Exiting after `1` scanned `2` times.
          Errors.printMessage(S.ReplaceRepeated, "rrlim", F.List(this, F.ZZ(iterationLimit)),
              engine);
          return result;
        }

        temp = result.accept(visitor);
      }
      return result;
    } catch (org.matheclipse.core.eval.exception.FlowControlException fce) {
      // Throw, Return and Abort leave ReplaceRepeated like any other evaluation; a limit hit in a
      // replacement step leaves the expression as it was
      if (!(fce instanceof org.matheclipse.core.eval.exception.LimitException)) {
        throw fce;
      }
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      if (Config.SHOW_STACKTRACE) {
        rex.printStackTrace();
      }
    }
    return this;
  }

  /**
   * Get the rest of the elements of this <code>AST</code> or <code>ASTAssociation</code> list.
   * Return {@link F#NIL} if this object isn't an <code>AST</code>.
   *
   * @return the rest arguments of the function represented by this <code>AST</code> with the first
   *         argument removed or {@link F#NIL}
   * @see #first()
   * @see #last()
   */
  default IExpr rest() {
    int size = size();
    if (size > 1) {
      return subList(2, size);
    }
    return F.NIL;
  }

  default IExpr rewrite(int functionID) {
    return F.NIL;
  }

  @Override
  default IExpr rint() {
    return S.IntegerPart.of(this);
  }

  @Override
  default IExpr rootN(int n) {
    return S.Power.of(this, F.QQ(1, n));
  }

  default IExpr roundExpr() {
    return S.Round.of(this);
  }

  @Override
  default IExpr scalb(int n) {
    return times(F.C2.pow(n));
  }

  /**
   * Get the second element of this <code>AST</code> list (i.e. get(2)). Return <code>F.NIL</code>
   * if this object isn't an <code>AST</code>.
   *
   * @return the second argument of the function represented by this <code>AST</code> or <code>F.NIL
   *     </code> if this object isn't an AST.
   */
  default IExpr second() {
    return F.NIL;
  }

  @Override
  default IExpr sign() {
    return S.Sign.of(this);
  }

  /**
   * Signum functionality is used in JAS toString() method, don't use it as math signum function.
   * Use {@link #sign()} for the mathematical sign.
   */
  @Override
  default int signum() {
    if (isZero()) {
      return 0;
    }
    if (this instanceof INumber) {
      return ((INumber) this).complexSign();
    }
    return 1;
  }

  @Override
  default IExpr sin() {
    return S.Sin.of(this);
  }

  /**
   * The <code>Sinc</code> function is defined as <code>Sin(z)/z</code> and
   * <code>Sinc(0) == 1</code>
   * 
   * @return sinc(z)
   */
  default IExpr sinc() {
    return F.NIL;
  }

  @Override
  default FieldSinCos<IExpr> sinCos() {
    return new FieldSinCos<IExpr>(sin(), cos());
  }

  @Override
  default IExpr sinh() {
    return S.Sinh.of(this);
  }

  @Override
  default FieldSinhCosh<IExpr> sinhCosh() {
    return new FieldSinhCosh<IExpr>(sinh(), cosh());
  }

  /**
   * Numeric hyperbolic sine integral.
   * <p>
   *
   * @return Shi(z)
   */
  default IExpr sinhIntegral() {
    return F.NIL;
  }

  /**
   * Numeic sine integral.
   * <p>
   *
   * @return Si(z)
   */
  default IExpr sinIntegral() {
    return F.NIL;
  }

  /**
   * Returns the <b>number of elements</b> in this {@code IAST}.The <b>number of elements</b> equals
   * <code>argSize() + 1</code> (i.e. the <b>number of arguments</b> plus 1). If this is an atom
   * return size <code>0</code>.
   *
   * @return the <b>number of elements</b> in this {@code IAST}.
   * @see #argSize()
   */
  default int size() {
    return 0;
  }

  default IExpr sqr() {
    if (isPower()) {
      return F.Power(base(), F.Times(F.C2, exponent()));
    }
    if (isTimes()) {
      IAST times = (IAST) this;
      int size = times.size();
      IASTAppendable timesSqr = F.TimesAlloc(size);
      IASTAppendable timesRest = F.TimesAlloc(size);
      for (int i = 1; i < size; i++) {
        final IExpr arg = times.get(i);
        if (arg.isPower()) {
          timesRest.append( //
              F.Power(arg.base(), //
                  F.Times(F.C2, arg.exponent())) //
          );
        } else {
          timesSqr.append(arg);
        }
      }
      return F.Times(timesRest, F.Sqr(timesSqr));
    }
    return F.Sqr(this);
  }

  /**
   * Generate <code>Sqrt(this)</code>.
   *
   * @return <code>Sqrt(this)</code>
   */
  @Override
  default IExpr sqrt() {
    if (isPower()) {
      return F.Power(base(), F.Times(F.C1D2, exponent()));
    }
    if (isTimes()) {
      // see github issue #2: Get only real results
      IAST times = (IAST) this;
      int size = times.size();
      IASTAppendable timesSqrt = F.TimesAlloc(size);
      IASTAppendable timesRest = F.TimesAlloc(size);
      for (int i = 1; i < size; i++) {
        final IExpr arg = times.get(i);
        if (arg.isPower()) {
          timesRest.append( //
              F.Power(arg.base(), //
                  F.Times(F.C1D2, arg.exponent())) //
          );
        } else {
          timesSqrt.append(arg);
        }
      }
      return F.Times(timesRest, F.Sqrt(timesSqrt));
    }
    return F.Sqrt(this);
  }

  /**
   * Struve function H.
   * 
   * @param z
   *
   * @return <i>H<sub>this</sub>(z)</i>
   */
  default IExpr struveH(IExpr z) {
    return F.NIL;
  }

  /**
   * Struve function L.
   * 
   * @param z
   *
   * @return <i>L<sub>this</sub>(z)</i>
   */
  default IExpr struveL(IExpr z) {
    return F.NIL;
  }

  /**
   * This implementation throws {@link IndexOutOfBoundsException}. Subclasses have to implement this
   * method, if their {@link #size()} method could be greater than 0.
   * <p>
   * Create a copy of this expression, which contains the same head and all elements from the given
   * <code>startPosition</code> (inclusive) to the <code>endPosition</code> (exclusive).
   * 
   * @param startPosition the position to start copying the elements (inclusive)
   * @param endPosition the position to end copying the elements (exclusive)
   * @return a copy of this expressions instance from the given <code>startPosition</code>
   *         (inclusive) to the <code>endPosition</code> (exclusive)
   * @throws IndexOutOfBoundsException
   */
  default IExpr subList(int startPosition, int endPosition) throws IndexOutOfBoundsException {
    throw new IndexOutOfBoundsException(
        "Start: " + startPosition + " End: " + startPosition + ", Size: " + size());
  }

  /**
   * The subs method replaces all the substitution rules in {@code listOfRules}.
   * <p>
   * The <code>subs</code> method is Sympy style for <code>replaceAll</code> with automatic
   * evaluation of the substituted result expression.
   * </p>
   * 
   * <p>
   * The method attempts to match {@code this} against each rule in {@code listOfRules} (rules are
   * expected to be of the form {@code lhs->rhs} or {@code lhs:>rhs} stored as an {@link IAST}).
   * Matching proceeds in order and supports:
   * <ul>
   * <li>Exact matches: if a rule's left-hand side equals {@code this}, the corresponding right-hand
   * side is returned immediately.</li>
   * <li>Associative additions ({@link S#Plus}) when a rule LHS is a sum, occurrences of its
   * summands are removed from the target sum and replaced by the RHS (including
   * multiplicities).</li>
   * <li>Multiplicative matches ({@link S#Times}): when a rule LHS is a product, occurrences of its
   * factors are removed from the target product and replaced by the RHS (including multiplicities
   * and rational factors)</li>
   * <li>({@link S#Power}): when a rule LHS is a power, exponents in the target expression are
   * inspected and appropriately reduced or transformed according to the rule's exponent.</li>
   * </ul>
   * </p>
   * 
   * @param listOfRules
   * @see #xreplace(IAST)
   * @see #replaceAll(IAST)
   */
  default IExpr subs(IAST listOfRules) {
    IAST list = listOfRules.makeList();
    Function<IExpr, IExpr> subsFunction = Functors.subsFunction(list);
    IExpr replaceAll = replaceAll(subsFunction);
    if (replaceAll.isPresent()) {
      return EvalEngine.get().evaluate(replaceAll);
    }
    return this;
  }

  /**
   * The subs method replaces all instances of <code>x</code> in an expression with an
   * <code>y</code> expression.
   * <p>
   * The <code>subs</code> method is Sympy style for <code>replaceAll</code> with automatic
   * evaluation of the substituted result expression.
   * </p>
   *
   * <p>
   * The method attempts to match {@code this} against each rule in {@code listOfRules} (rules are
   * expected to be of the form {@code lhs->rhs} or {@code lhs:>rhs} stored as an {@link IAST}).
   * Matching proceeds in order and supports:
   * <ul>
   * <li>Exact matches: if a rule's left-hand side equals {@code this}, the corresponding right-hand
   * side is returned immediately.</li>
   * <li>Associative additions ({@link S#Plus}) when a rule LHS is a sum, occurrences of its
   * summands are removed from the target sum and replaced by the RHS (including
   * multiplicities).</li>
   * <li>Multiplicative matches ({@link S#Times}): when a rule LHS is a product, occurrences of its
   * factors are removed from the target product and replaced by the RHS (including multiplicities
   * and rational factors)</li>
   * <li>({@link S#Power}): when a rule LHS is a power, exponents in the target expression are
   * inspected and appropriately reduced or transformed according to the rule's exponent.</li>
   * </ul>
   * </p>
   * 
   * @param x
   * @param y
   * @see #xreplace(IExpr, IExpr)
   * @see #replaceAll(IAST)
   */
  default IExpr subs(IExpr x, IExpr y) {
    if (x.isSymbol()) {
      IExpr replaceAll = replaceAll((ISymbol) x, y);
      if (replaceAll.isPresent()) {
        return EvalEngine.get().evaluate(replaceAll);
      }
      return this;
    }
    return subs(F.List(F.Rule(x, y)));
  }

  @Override
  default IExpr subtract(double arg0) {
    return subtract(F.num(arg0));
  }

  /**
   * Evaluate <code>F.Subtract(this,that)</code>
   */
  @Override
  default IExpr subtract(IExpr that) {
    // not for an inexact number: a machine number counts as zero below 10^-15, which is not
    // nothing next to a difference of the size of 10^-12
    if (that.isZero() && !that.isInexactNumber()) {
      return this;
    }
    return plus(that.negate());
  }

  @Override
  default IExpr sum(final IExpr that) {
    return plus(that);
  }

  @Override
  default IExpr tan() {
    return S.Tan.of(this);
  }

  @Override
  default IExpr tanh() {
    return S.Tanh.of(this);
  }

  /**
   * The cotangent of this expression.
   *
   * @return <code>Cot(this)</code>
   */
  default IExpr cot() {
    return S.Cot.of(this);
  }

  /**
   * The secant of this expression.
   *
   * @return <code>Sec(this)</code>
   */
  default IExpr sec() {
    return S.Sec.of(this);
  }

  /**
   * The cosecant of this expression.
   *
   * @return <code>Csc(this)</code>
   */
  default IExpr csc() {
    return S.Csc.of(this);
  }

  /**
   * The hyperbolic cotangent of this expression.
   *
   * @return <code>Coth(this)</code>
   */
  default IExpr coth() {
    return S.Coth.of(this);
  }

  /**
   * The hyperbolic secant of this expression.
   *
   * @return <code>Sech(this)</code>
   */
  default IExpr sech() {
    return S.Sech.of(this);
  }

  /**
   * The hyperbolic cosecant of this expression.
   *
   * @return <code>Csch(this)</code>
   */
  default IExpr csch() {
    return S.Csch.of(this);
  }

  /**
   * The inverse cotangent of this expression.
   *
   * @return <code>ArcCot(this)</code>
   */
  default IExpr acot() {
    return S.ArcCot.of(this);
  }

  /**
   * The inverse secant of this expression.
   *
   * @return <code>ArcSec(this)</code>
   */
  default IExpr asec() {
    return S.ArcSec.of(this);
  }

  /**
   * The inverse cosecant of this expression.
   *
   * @return <code>ArcCsc(this)</code>
   */
  default IExpr acsc() {
    return S.ArcCsc.of(this);
  }

  /**
   * The inverse hyperbolic cotangent of this expression.
   *
   * @return <code>ArcCoth(this)</code>
   */
  default IExpr acoth() {
    return S.ArcCoth.of(this);
  }

  /**
   * The inverse hyperbolic secant of this expression.
   *
   * @return <code>ArcSech(this)</code>
   */
  default IExpr asech() {
    return S.ArcSech.of(this);
  }

  /**
   * The inverse hyperbolic cosecant of this expression.
   *
   * @return <code>ArcCsch(this)</code>
   */
  default IExpr acsch() {
    return S.ArcCsch.of(this);
  }

  /**
   * Returns an <code>IExpr</code> whose value is <code>(this * that)</code>. Calculates <code>
   * F.eval(F.Times(this, that))</code> in the common case and uses a specialized implementation for
   * derived number classes.
   *
   * @param that the multiplier expression
   * @return <code>(this * that)</code>
   */
  default IExpr times(final IExpr that) {
    return times(that, false);
  }

  /**
   * Returns an <code>IExpr</code> whose value is <code>(this * that)</code>. Calculates <code>
   * F.eval(F.Times(this, that))</code> in the common case and uses a specialized implementation for
   * derived number classes.
   *
   * @param that the multiplier expression
   * @param returnNilIfUnevaluated if <code>true</code> and the expression is not evaluated, return
   *        {@link F#NIL}
   * @return <code>(this * that)</code> or {@link F#NIL}
   */
  default IExpr times(final IExpr that, boolean returnNilIfUnevaluated) {
    if (that.isZero()) {
      return F.C0;
    }
    if (that.isOne() && !that.isInexactNumber()) {
      // an inexact one makes a numeric constant like Sqrt(2) inexact
      return this;
    }
    IExpr basicTimes = TimesOp.numberLikeTimes(this, that, returnNilIfUnevaluated);
    if (basicTimes.isPresent()) {
      return basicTimes;
    } else if (returnNilIfUnevaluated) {
      return F.NIL;
    }
    EvalEngine engine = EvalEngine.get();
    if (engine.isTogetherMode() && (this.isPlusTimesPower() || that.isPlusTimesPower())) {
      if (this.isNumber() && that.isPlus()) {
        return F.Expand(F.Times(this, that)) //
            .eval(engine);
      }
      if (that.isNumber() && this.isPlus()) {
        return F.Expand(F.Times(that, this)) //
            .eval(engine);
      }
      if ((this.isNumber() && that.isTimes()) || (that.isNumber() && this.isTimes())) {
        return F.Times(that, this)//
            .eval(engine);
      }
      return engine
          .evaluate(AlgebraUtil.togetherExpr(engine.evaluate(F.Times(this, that)), engine));
    }
    return F.Times(this, that).eval(engine);
  }

  /**
   * Returns an <code>IExpr</code> whose value is <code>(this * that)</code>. Calculates <code>
   * F.eval(F.Times(this, that))</code> in the common case and uses a specialized implementation for
   * derived number classes.
   *
   * @param that the multiplier expression
   * @return <code>(this * that)</code>
   */
  public default IExpr timesDistributed(final IExpr that) {
    return times(that);
  }

  default boolean[][] toBooleanMatrix() {
    return null;
  }

  /**
   * Convert this {@link IAST} to a boolean vector. The elements of this {@link IAST} can be
   * {@link S#True} or {@link S#False} values.
   * 
   * @return
   */
  default boolean[] toBooleanVector() {
    return null;
  }

  /**
   * Convert this {@link IAST} to a boolean vector. The elements of this {@link IAST} can be
   * <code>1</code> (for <code>true</code>) and <code>0</code> (for <code>false</code>).
   * 
   * @return
   */
  default boolean[] toBooleValueVector() {
    return null;
  }

  /**
   * Convert this object into a <code>byte[][]</code> matrix.
   *
   * @return <code>null</code> if this object can not be converted into a <code>byte[][]</code>
   *         matrix
   */
  default byte[][] toByteMatrix() {
    return null;
  }

  default Complex[][] toComplexMatrix() {
    return null;
  }

  /**
   * Convert this object into a <code>Complex[]</code> vector.
   *
   * @return <code>null</code> if this object can not be converted into a <code>Complex[]</code>
   *         vector
   */
  default Complex[] toComplexVector() {
    return null;
  }

  @Override
  default IExpr toDegrees() {
    // radians * (180 / Pi)
    return F.Times(this, F.ZZ(180), F.Inverse(S.Pi));
  }

  /**
   * Converts this number to a <code>doube</code> value; this method returns
   * {@link Double#MIN_VALUE} if the value of this expression isn't in the range <code>
   * Double.MIN_VALUE</code> to <code>Double.MAX_VALUE</code> or the expression is not convertible
   * to the <code>double</code> range.
   *
   * @return the numeric value represented by this expression after conversion to type <code>double
   *     </code> or {@link Double#MIN_VALUE} if this expression cannot be converted.
   */
  default double toDoubleDefault() {
    return EvalEngine.get().evalDouble(this, null, Double.MIN_VALUE);
  }

  /**
   * Converts this number to a <code>doube</code> value; this method returns <code>defaultValue
   * </code> if the value of this expression isn't in the range <code>
   * Double.MIN_VALUE</code> to <code>Double.MAX_VALUE</code> or the expression is not convertible
   * to the <code>double</code> range.
   *
   * @param defaultValue
   * @return the numeric value represented by this expression after conversion to type <code>double
   *     </code> or <code>defaultValue</code> if this expression cannot be converted.
   * @return
   */
  default double toDoubleDefault(double defaultValue) {
    return EvalEngine.get().evalDouble(this, null, defaultValue);
  }

  /**
   * Convert this object into a <code>double[][]</code> matrix.
   * 
   * @return
   */
  default double[][] toDoubleMatrix() {
    return toDoubleMatrix(true);
  }

  /**
   * Convert this object into a <code>double[][]</code> matrix.
   * 
   * @param setMatrixFormat set matrix {@link IAST#IS_MATRIX} in this object
   * @return <code>null</code> if this object can not be converted into a <code>double[]</code>
   *         matrix
   */
  default double[][] toDoubleMatrix(boolean setMatrixFormat) {
    return null;
  }

  /**
   * Convert this object into a <code>double[]</code> matrix, if a row is not convertible to double
   * vector ignore the row.
   *
   * @return <code>null</code> if this object can not be converted into a <code>double[]</code>
   *         matrix
   */
  default double[][] toDoubleMatrixIgnore() {
    return toDoubleMatrix(true);
  }

  /**
   * Convert this object into a <code>double[]</code> vector.
   *
   * @return <code>null</code> if this object can not be converted into a <code>double[]</code>
   *         vector
   */
  default double[] toDoubleVector() {
    return null;
  }

  /**
   * Convert this object into a <code>double[]</code> vector, if an argument is not convertible to
   * double ignore the value.
   *
   * @return <code>null</code> if this object can not be converted into a <code>double[]</code>
   *         vector
   */
  default double[] toDoubleVectorIgnore() {
    return toDoubleVector();
  }

  default IExpr together() {
    if (isPlusTimesPower()) {
      return F.eval(F.Together(this));
    }
    return this;
  }

  /**
   * Converts this number to an <code>int</code> value; unlike {@link #intValue} this method returns
   * <code>{@link Config#INVALID_INT} if the value of this integer isn't in the range <code>
   * Integer.MIN_VALUE+1</code> to <code>Integer.MAX_VALUE</code> or the expression is not
   * convertible to the <code>int</code> range.
   *
   * @return the numeric value represented by this expression after conversion to type <code>int
   *     </code> or <code>Config.INVALID_INT</code> if this expression cannot be converted.
   */
  default int toIntDefault() {
    return toIntDefault(Config.INVALID_INT);
  }

  /**
   * Converts this number to an <code>int</code> value; unlike {@link #intValue} this method returns
   * <code>defaultValue</code> if the value of this integer isn't in the range <code>
   * Integer.MIN_VALUE+1</code> to <code>Integer.MAX_VALUE</code> or the expression is not
   * convertible to the int range.
   *
   * @param defaultValue the default value, if this integer is not in the <code>int</code> range
   * @return the numeric value represented by this integer after conversion to type <code>int</code>
   */
  default int toIntDefault(int defaultValue) {
    return defaultValue;
  }

  /**
   * Converts this number to an <code>int</code> value; unlike {@link #toIntDefault} this method
   * returns <code>Config.INVALID_INT</code> if the value of this integer isn't in the range <code>
   * Integer.MIN_VALUE+1</code> to <code>Integer.MAX_VALUE</code> or the expression is not of type
   * IInteger.
   * 
   * @return the numeric value represented by this integer after conversion to type <code>int</code>
   */
  default int toMachineInt() {
    return isInteger() ? toIntDefault() : Config.INVALID_INT;
  }

  /**
   * Convert this object into a <code>byte[][]</code> matrix.
   *
   * @return <code>null</code> if this object can not be converted into a <code>byte[][]</code>
   *         matrix
   */
  default int[][] toIntMatrix() {
    return null;
  }

  /**
   * Convert this object into a <code>int[]</code> vector.
   *
   * @return <code>null</code> if the conversion is not possible
   */
  default int[] toIntVector() {
    return null;
  }

  /**
   * Converts this number to a <code>long</code> value; unlike {@link #longValue} this method
   * returns {@link Config#INVALID_LONG} if the value of this integer isn't in the range <code>
   * Long.MIN_VALUE+1</code> to <code>Long.MAX_VALUE</code> or the expression is not convertible to
   * the <code>long</code> range.
   *
   * @return the numeric value represented by this expression after conversion to type <code>long
   *     </code> or <code>Long.MIN_VALUE</code> if this expression cannot be converted.
   */
  default long toLongDefault() {
    return toLongDefault(Config.INVALID_LONG);
  }

  /**
   * Converts this number to a <code>long</code> value; unlike {@link #longValue} this method
   * returns <code>defaultValue</code> if the value of this integer isn't in the range <code>
   * Long.MIN_VALUE+1</code> to <code>Long.MAX_VALUE</code> or the expression is not convertible to
   * the <code>long</code> range.
   *
   * @param defaultValue the default value, if this integer is not in the <code>long</code> range
   * @return the numeric value represented by this integer after conversion to type <code>long
   *     </code>
   */
  default long toLongDefault(long defaultValue) {
    return defaultValue;
  }

  /**
   * Return the <code>Mathematica</code> form of this expression
   *
   */
  default String toMMA() {
    return WolframFormFactory.get().toString(this);
  }

  default Number toNumber() {
    return toNumber(Double.NaN);
  }

  default Number toNumber(Number defaultValue) {
    return evalf();
  }

  /**
   * The 'highest level' head of the expression, before Symbol, Integer, Real or String. for example
   * while the head of a[b][c] is a[b], the top head is a.
   *
   * @return the 'highest level' head of the expression.
   */
  default ISymbol topHead() {
    return (ISymbol) head();
  }

  @Override
  default IExpr toRadians() {
    // degrees * (Pi / 180)
    return F.Times(F.QQ(1L, 180L), this, S.Pi);
  }

  /**
   * Convert this object into a RealMatrix. Sparse arrays and list matrices will be converted.
   *
   * @return <code>null</code> if this object can not be converted into a RealMatrix
   */
  default RealMatrix toRealMatrix() {
    final double[][] elements = toDoubleMatrix(true);
    if (elements != null && elements.length > 0 && elements[0].length > 0) {
      return new Array2DRowRealMatrix(elements, false);
    }
    return null;
  }

  /**
   * Convert this object into a RealMatrix.
   *
   * @return <code>null</code> if this object can not be converted into a RealMatrix
   */
  default RealMatrix toRealMatrixIgnore() {
    return null;
  }

  /**
   * Convert this object into a RealVector.
   *
   * @return <code>null</code> if this object can not be converted into a RealVector
   */
  default RealVector toRealVector() {
    final double[] elements = toDoubleVector();
    if (elements != null) {
      return new ArrayRealVector(elements, false);
    }
    return null;
  }

  @Override
  default String toScript() {
    return toString();
  }

  @Override
  default String toScriptFactory() {
    throw new UnsupportedOperationException(toString());
  }

  default String toWolframString() {
    return toString();
  }

  default IExpr trigsimp() {
    if (isAST()) {
      return F.eval(F.TrigSimplifyFu(this));
    }
    return this;
  }

  @Override
  default IExpr ulp() {
    return F.C0;
  }

  /**
   * Compare if <code>this != that</code:
   * <ul>
   * <li>return S.True if the comparison is <code>true</code></li>
   * <li>return S.False if the comparison is <code>false</code></li>
   * <li>return F.NIL if the comparison is undetermined (i.e. could not be evaluated)</li>
   * </ul>
   *
   * @param that
   * @return <code>S.True, S.False or F.NIL</code
   */
  public default IExpr unequalTo(IExpr that) {
    COMPARE_TERNARY temp = this.equalTernary(that, EvalEngine.get());
    if (temp == COMPARE_TERNARY.TRUE) {
      return S.False;
    }
    if (temp == COMPARE_TERNARY.FALSE) {
      return S.True;
    }
    return F.NIL;
  }

  /**
   * Get the type flags for this expression to support {@link IAST#isUniform(int)}.
   * 
   * @return default value {@link UniformFlags#NONE} and specialized flags for sub-types
   * @see IAST#isUniform(int)
   */
  public default int uniformFlags() {
    return UniformFlags.NONE;
  }

  /**
   * Return <code>0</code> if this is less than <code>0</code>. Return <code>1</code> if this is
   * greater equal than <code>0</code>. Return <code>F.UnitStep(this)</code> for all other cases.
   *
   * @return
   */
  public default IExpr unitStep() {
    if (isNegativeResult()) {
      return F.C0;
    }
    if (isNonNegativeResult()) {
      return F.C1;
    }
    return F.UnitStep(this);
  }

  /**
   * If this is a <code>Interval({lower, upper})</code> expression return the <code>upper</code>
   * value. If this is a <code>IReal</code> expression return <code>this</code>.
   *
   * @return <code>F.NIL</code> if this expression is no interval and no signed number.
   */
  public default IExpr upper() {
    return F.NIL;
  }

  default Set<ISymbol> variables() {
    VariablesSet varSet = new VariablesSet();
    return varSet.toSymbolSet();
  }

  /**
   * Convert the variables (i.e. expressions of type <code>ISymbol</code> which aren't constants) in
   * this expression into Slot[] s.
   *
   * @param map for every given symbol argument return the associated unique slot from this map
   * @param variableCollector collects the variables which are used in the replacement process
   * @return <code>F.NIL</code> if no variable symbol was found.
   */
  default IExpr variables2Slots(final Map<IExpr, IExpr> map,
      final Collection<IExpr> variableCollector) {
    return this;
  }


  /**
   * Replaces all instances of the <code>left-hand-side</code> of the rules in list with the
   * <code>right-hand-side</code> of the correponding rule or returns <code>this</code>.
   * <p>
   * The <code>xreplace</code> method is Sympy style for <code>replaceAll</code> with returning
   * <code>this</code> if no substitution was possible. The result won't be evaluated.
   * </p>
   * 
   * @param listOfRules
   * @see #subs(IAST)
   * @see #replaceAll(IAST)
   */
  default IExpr xreplace(IAST listOfRules) {
    return replaceAll(listOfRules).orElse(this);
  }

  /**
   * Replaces all instances of <code>x</code> in an expression with an <code>y</code> expression or
   * returns <code>this</code>.
   * <p>
   * The <code>xreplace</code> method is Sympy style for <code>replaceAll</code> with returning
   * <code>this</code> if no substitution was possible. The result won't be evaluated.
   * </p>
   * 
   * @param x
   * @param y
   * @see #subs(IExpr, IExpr)
   * @see #replaceAll(IAST)
   */
  default IExpr xreplace(IExpr x, IExpr y) {
    if (x.isSymbol()) {
      return replaceAll((ISymbol) x, y).orElse(this);
    }
    return replaceAll(F.Rule(x, y)).orElse(this);
  }

  default IExpr zero() {
    return F.C0;
  }

}
