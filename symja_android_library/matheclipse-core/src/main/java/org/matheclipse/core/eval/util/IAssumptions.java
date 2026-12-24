package org.matheclipse.core.eval.util;

import java.util.Map;
import java.util.function.Supplier;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.external.fastutil.ints.IntArrayList;

public interface IAssumptions {

  /**
   * The assumptions <code>oldAssumptions</code> extended by <code>assumptionExpr</code>. The old
   * assumptions are copied and not modified.
   *
   * @param oldAssumptions the current assumptions, may be <code>null</code>
   * @param assumptionExpr the assumptions which should be added
   * @return <code>oldAssumptions</code> if <code>assumptionExpr</code> assumes nothing or
   *         contradicts them
   */
  public static IAssumptions extend(IAssumptions oldAssumptions, IExpr assumptionExpr) {
    if (!assumptionExpr.isAST()) {
      return oldAssumptions;
    }
    if (oldAssumptions == null) {
      return Assumptions.getInstance(assumptionExpr);
    }
    IAssumptions extended = oldAssumptions.copy().addAssumption(assumptionExpr);
    return extended.isContradictory() ? oldAssumptions : extended;
  }

  /**
   * Run <code>body</code> with the <code>assumptions</code> in force and restore the previous ones
   * afterwards.
   *
   * @param assumptions <code>null</code> for no assumptions
   */
  public static <T> T with(IAssumptions assumptions, EvalEngine engine, Supplier<T> body) {
    final IAssumptions oldAssumptions = engine.getAssumptions();
    try {
      engine.setAssumptions(assumptions);
      return body.get();
    } finally {
      engine.setAssumptions(oldAssumptions);
    }
  }

  /**
   * Run <code>body</code> with the assumptions of the expression <code>assumptionExpr</code> in
   * force, which replace the previous ones for that time. If the expression assumes nothing, the
   * previous ones stay in force.
   */
  public static <T> T with(IExpr assumptionExpr, EvalEngine engine, Supplier<T> body) {
    if (assumptionExpr.isAST()) {
      final IAssumptions assumptions = Assumptions.getInstance(assumptionExpr, engine);
      if (assumptions != null) {
        return with(assumptions, engine, body);
      }
    }
    return body.get();
  }

  /**
   * Run <code>body</code> with the assumptions of the expression <code>assumptionExpr</code> in
   * force in addition to the previous ones.
   */
  public static <T> T withExtended(IExpr assumptionExpr, EvalEngine engine, Supplier<T> body) {
    final IAssumptions oldAssumptions = engine.getAssumptions();
    final IAssumptions assumptions = extend(oldAssumptions, assumptionExpr);
    return assumptions == oldAssumptions ? body.get() : with(assumptions, engine, body);
  }

  /**
   * Add more assumptions from the given <code>expr</code>. If <code>expr</code> is not a valid
   * assumption,+ return <code>this</code> unmodified
   *
   * @param expr the assumptions which should be added to the <code>assumptions</code> instance.
   * @return <code>this</code>
   */
  public IAssumptions addAssumption(IExpr expr);

  /**
   * Copy the assumptions to a new instance.
   *
   * @return
   */
  public IAssumptions copy();

  public IAST intervalData(IExpr x);

  /**
   * Get the expressions which are assumed to be an element of the given <code>domain</code>.
   *
   * @param domain one of the domains for which {@link S#isDomain(ISymbol)} is <code>true</code>
   * @return an empty {@link S#List} if no expression is assumed to be in the <code>domain</code>
   */
  public IAST domainElements(ISymbol domain);

  /**
   * Get the expressions which are assumed to be equal <code>0</code>.
   *
   * <p>
   * An assumption which pins an expression to a single value, e.g. <code>a+b == 0</code> or
   * <code>x == 5</code>, is returned as the expression <code>a+b</code> resp. <code>x-5</code>
   * which the assumption forces to vanish.
   *
   * @return an empty {@link S#List} if no expression is assumed to be <code>0</code>
   */
  public IAST zeroPolynomials();

  /**
   * The rules <code>x -&gt; c</code> for the variables <code>x</code> which are assumed to be
   * equal to the number <code>c</code>.
   *
   * @return an empty list if there are no such variables
   */
  default IAST pointValues() {
    return F.CEmptyList;
  }

  /**
   * Get the expressions for which a relation against a bound is assumed, i.e. the keys for which
   * {@link #intervalData(IExpr)} returns an interval.
   *
   * @return an empty {@link S#List} if no relational assumption was made
   */
  public IAST relationalKeys();

  // public IExpr get$Assumptions();

  /**
   * Get the distribution which is associated with the expression
   *
   * @param expr the expression
   * @return <code>F.NIL</code> if no distribution is associated
   */
  public IAST distribution(IExpr expr);

  public Map<IExpr, IAST> getTensorsMap();

  public IExpr substituteValues(IAST function);

  /**
   * Gives <code>true</code>, if the expression is assumed to be an algebraic value (i.e. an element
   * of the <code>Algebraics</code> domain), <code>false</code> in all other cases.
   *
   * @param expr
   * @return
   */
  public boolean isAlgebraic(IExpr expr);

  /**
   * Gives <code>true</code>, if the expression is assumed to be a boolean value (i.e. an element of
   * the <code>Booleans</code> domain), <code>false</code> in all other cases.
   *
   * @param expr
   * @return
   */
  public boolean isBoolean(IExpr expr);

  /**
   * Gives <code>true</code>, if the expression is assumed to be a complex value (i.e. an element of
   * the <code>Complexes</code> domain), <code>false</code> in all other cases.
   *
   * @param expr
   * @return
   */
  public boolean isComplex(IExpr expr);

  /**
   * Gives <code>true</code>, if the assumption seems to be contradictory value, <code>false</code>
   * in all other cases.
   *
   * @return
   */
  public boolean isContradictory();

  /**
   * Test if nothing is assumed about an expression which contains <code>x</code>.
   */
  default boolean isFree(IExpr x) {
    return true;
  }

  /**
   * Test if the assumptions contain equal, unequal or inequality relations.
   *
   * @return <code>false</code> if there are no such relations
   */
  default boolean hasRelations() {
    return false;
  }

  /**
   * Gives <code>true</code>, if the expression is assumed to equal the number, <code>false
   * </code> in all other cases.
   * 
   * @param expr
   * @param number
   * @return
   */
  public boolean isEqual(IExpr expr, IExpr number);

  /**
   * Gives <code>true</code>, if the expression is assumed to be greater equal number, <code>false
   * </code> in all other cases.
   *
   * @param expr
   * @param number
   * @return
   */
  public boolean isGreaterEqual(IExpr expr, IExpr number);

  /**
   * Gives <code>true</code>, if the expression is assumed to be greater than number, <code>false
   * </code> in all other cases.
   *
   * @param expr
   * @param number
   * @return
   */
  public boolean isGreaterThan(IExpr expr, IExpr number);

  /**
   * Gives <code>true</code>, if the expression is assumed to be an integer value (i.e. an element
   * of the <code>Integers</code> domain), <code>false</code> in all other cases.
   *
   * @param expr
   * @return
   */
  public boolean isInteger(IExpr expr);

  /**
   * Gives <code>true</code>, if the expression is assumed to be less equal number, <code>false
   * </code> in all other cases.
   *
   * @param expr
   * @param number
   * @return
   */
  public boolean isLessEqual(IExpr expr, IExpr number);

  /**
   * Gives <code>true</code>, if the expression is assumed to be less than number, <code>false
   * </code> in all other cases.
   *
   * @param expr
   * @param number
   * @return
   */
  public boolean isLessThan(IExpr expr, IExpr number);

  /**
   * Gives <code>true</code>, if the expression is assumed to be a negative value, <code>false
   * </code> in all other cases.
   *
   * @param expr
   * @return
   */
  public boolean isNegative(IExpr expr);

  /**
   * Gives <code>true</code>, if the expression is assumed to be a positive rational value (i.e. an
   * element of the {@link S#NegativeRationals} domain), <code>false</code> in all other cases.
   * 
   * @param expr
   * @return
   */
  public boolean isNegativeRational(IExpr expr);

  /**
   * Gives <code>true</code>, if the expression is assumed to be a negative real value (i.e. an
   * element of the {@link S#NegativeReals} domain), <code>false</code> in all other cases.
   * 
   * @param expr
   * @return
   */
  public boolean isNegativeReal(IExpr expr);

  /**
   * Gives <code>true</code>, if the expression is assumed to be a non-negative value, <code>false
   * </code> in all other cases.
   *
   * @param expr
   * @return
   */
  public boolean isNonNegative(IExpr expr);

  /**
   * Gives <code>true</code>, if the expression is assumed to be a positive rational value (i.e. an
   * element of the {@link S#NonNegativeRationals} domain), <code>false</code> in all other cases.
   * 
   * @param expr
   * @return
   */
  public boolean isNonNegativeRational(IExpr expr);

  /**
   * Gives <code>true</code>, if the expression is assumed to be a non negative real value (i.e. an
   * element of the {@link S#NonNegativeReals} domain), <code>false</code> in all other cases.
   * 
   * @param expr
   * @return
   */
  public boolean isNonNegativeReal(IExpr expr);

  /**
   * Gives <code>true</code>, if the expression is assumed to be a non positive value, <code>false
   * </code> in all other cases.
   *
   * @param expr
   * @return
   */
  public boolean isNonPositive(IExpr expr);

  /**
   * Gives <code>true</code>, if the expression is assumed to be a positive value, <code>false
   * </code> in all other cases.
   *
   * @param expr
   * @return
   */
  public boolean isPositive(IExpr expr);

  /**
   * Gives <code>true</code>, if the expression is assumed to be a positive rational value (i.e. an
   * element of the {@link S#PositiveRationals} domain), <code>false</code> in all other cases.
   * 
   * @param expr
   * @return
   */
  public boolean isPositiveRational(IExpr expr);

  /**
   * Gives <code>true</code>, if the expression is assumed to be a positive real value (i.e. an
   * element of the {@link S#PositiveReals} domain), <code>false</code> in all other cases.
   * 
   * @param expr
   * @return
   */
  public boolean isPositiveReal(IExpr expr);

  /**
   * Gives <code>true</code>, if the expression is assumed to be a prime number (i.e. an element of
   * the <code>Primes</code> domain), <code>false</code> in all other cases.
   *
   * @param expr
   * @return
   */
  public boolean isPrime(IExpr expr);

  /**
   * Gives <code>true</code>, if the expression is assumed to be a rational value (i.e. an element
   * of the <code>Rationals</code> domain), <code>false</code> in all other cases.
   *
   * @param expr
   * @return
   */
  public boolean isRational(IExpr expr);

  /**
   * Gives <code>true</code>, if the expression is assumed to be an integer value (i.e. an element
   * of the <code>Reals</code> domain), <code>false</code> in all other cases.
   *
   * @param expr
   * @return
   */
  public boolean isReal(IExpr expr);

  /**
   * Gives <code>true</code>, if the expression is assumed to unequal the number, <code>false
   * </code> in all other cases.
   * 
   * @param expr
   * @param number
   * @return
   */
  public boolean isUnequal(IExpr expr, INumber number);

  // public void set$Assumptions(IExpr expr);

  /**
   * Reduce the integer range according to the assumptions.
   *
   * @param range
   * @return <code>null</code> if no interval can be determined
   */
  public int[] reduceRange(IExpr x, final int[] range);

  /**
   * Get some assumptions about tensor symbols
   *
   * @param expr
   * @return <code>F.NIL</code> if no tensor property is associated
   */
  public IAST tensors(IExpr expr);
}
