package org.matheclipse.core.eval.util;

import java.util.HashMap;
import java.util.Map;
import org.apfloat.Apfloat;
import org.hipparchus.complex.Complex;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.CompareUtil;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.eval.interfaces.IRealConstant;
import org.matheclipse.core.expression.ApfloatNum;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.IntervalDataSym;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;

public abstract class AbstractAssumptions implements IAssumptions {

  /** Maximum number of variables for which {@link #quadraticFormSign(IAST)} is attempted. */
  private static final int MAX_QUADRATIC_FORM_VARIABLES = 4;

  /** Maximum number of summands for which {@link #quadraticFormSign(IAST)} is attempted. */
  private static final int MAX_QUADRATIC_FORM_TERMS = 12;

  /**
   * Test if <code>expr</code> contains a squared factor, used as a cheap pre-filter before the
   * quadratic form of a {@link S#Plus} is built.
   */
  private static boolean isSquared(IExpr expr) {
    if (expr.isPower()) {
      return expr.exponent().isNumEqualInteger(F.C2);
    }
    if (expr.isTimes()) {
      return ((IAST) expr).exists(x -> x.isPower() && x.exponent().isNumEqualInteger(F.C2));
    }
    return false;
  }

  /**
   * Determine the sign of a real quadratic polynomial.
   *
   * <p>
   * A quadratic polynomial <code>q(x) = x^T*Q*x + c^T*x + d</code> can be written as
   * <code>q(x) == {x,1}^T*M*{x,1}</code> for the bordered matrix
   * <code>M = {{Q, c/2}, {c^T/2, d}}</code>. It is therefore greater equal <code>0</code> for all
   * real <code>x</code> exactly if <code>M</code> is positive semidefinite and greater
   * <code>0</code> for all real <code>x</code> exactly if <code>M</code> is positive definite.
   *
   * <p>
   * <code>Q</code> is read off the second derivatives, <code>c</code> off the first derivatives at
   * the origin and <code>d</code> is the value at the origin. If any of them isn't a number the
   * expression isn't a polynomial of total degree <code>2</code> and nothing is determined.
   *
   * @param ast a {@link S#Plus} expression
   * @return <code>1</code> if <code>ast</code> is positive for all real values of its variables,
   *         <code>0</code> if it is non negative for all of them, <code>-1</code> if nothing could
   *         be determined
   */
  private static int quadraticFormSign(IAST ast) {
    EvalEngine engine = EvalEngine.get();
    if (engine.getAssumptions() == null) {
      // the variables can only become known to be real through the assumptions
      return QuadraticForm.UNDETERMINED;
    }
    if (ast.argSize() > MAX_QUADRATIC_FORM_TERMS || !ast.exists(x -> isSquared(x))) {
      return QuadraticForm.UNDETERMINED;
    }
    IAST variables = new VariablesSet(ast).getVarList();
    if (variables.argSize() < 1 || variables.argSize() > MAX_QUADRATIC_FORM_VARIABLES) {
      return QuadraticForm.UNDETERMINED;
    }
    for (int i = 1; i < variables.size(); i++) {
      if (!variables.get(i).isRealResult()) {
        return QuadraticForm.UNDETERMINED;
      }
    }
    QuadraticForm form = QuadraticForm.of(ast, variables, engine);
    return form == null ? QuadraticForm.UNDETERMINED : form.sign(engine);
  }

  /**
   * Decide the sign of <code>c + a*x</code> from an assumed bound on the variable <code>x</code>,
   * e.g. <code>x-1</code> is positive for <code>x&gt;1</code>.
   *
   * @param positive test for a positive (non negative) instead of a negative (non positive) sum
   * @param strict test for a positive or negative sum instead of a non negative or non positive one
   */
  private static boolean linearBound(IAST ast, boolean positive, boolean strict) {
    if (ast.argSize() != 2 || !ast.arg1().isReal()) {
      return false;
    }
    IReal c = (IReal) ast.arg1();
    IExpr term = ast.arg2();
    IReal a = F.C1;
    IExpr x = term;
    if (term.isTimes() && term.size() == 3 && term.first().isReal()) {
      a = (IReal) term.first();
      x = term.second();
    }
    if (!x.isVariable() || a.isZero()) {
      return false;
    }
    IExpr bound = c.negate().divide(a);
    if (positive == a.isPositive()) {
      return strict ? assumeGreaterThan(x, bound) : assumeGreaterEqual(x, bound);
    }
    return strict ? assumeLessThan(x, bound) : assumeLessEqual(x, bound);
  }

  /**
   * Determine the range of <code>ast</code> over the region which the assumptions describe.
   *
   * @param ast a {@link S#Plus} expression
   * @return an {@link S#IntervalData} enclosure or {@link F#NIL}
   */
  private static IAST assumedRange(IAST ast) {
    EvalEngine engine = EvalEngine.get();
    if (engine.getAssumptions() == null //
        || ast.argSize() > MAX_QUADRATIC_FORM_TERMS //
        || !ast.exists(x -> isSquared(x))) {
      return F.NIL;
    }
    return AssumedRegion.rangeOf(ast, engine);
  }

  /**
   * <code>False</code> for the transcendental constants <code>E, EulerGamma, Khinchin, Pi</code>
   * and a <code>DirectedInfinity</code>, which are neither algebraic nor rational;
   * <code>Undefined</code> for <code>Undefined</code>.
   *
   * @return <code>null</code> for every other expression
   */
  private static ISymbol constantOrInfinityValue(final IExpr expr) {
    // the irrationality of EulerGamma and Khinchin is an open problem
    if (expr == S.E || expr == S.Pi
        || expr.isDirectedInfinity()) {
      return S.False;
    }
    if (expr == S.Undefined) {
      return S.Undefined;
    }
    return null;
  }

  /**
   * TODO implement algebraic number conditions.
   *
   * @param expr
   * @return
   */
  public static ISymbol assumeAlgebraic(final IExpr expr) {
    if (expr.isInteger() //
        || expr.isRational() //
        || expr.isComplex()) {
      return S.True;
    }
    if (expr.isTrue()//
        || expr.isFalse() //
    ) {
      return S.False;
    }
    ISymbol known = constantOrInfinityValue(expr);
    if (known != null) {
      return known;
    }
    if (expr.isSymbol()) {
      if (expr == S.Degree) {
        return S.False;
      }
      if (expr == S.Pi) {
        return S.False;
      }
      if (expr == S.E) {
        return S.False;
      }
    }
    IAssumptions assumptions = EvalEngine.get().getAssumptions();
    if (assumptions != null) {
      if (assumptions.isAlgebraic(expr)) {
        return S.True;
      }
      if (assumptions.isRational(expr)) {
        return S.True;
      }
      if (assumptions.isInteger(expr)) {
        return S.True;
      }
      if (assumptions.isPrime(expr)) {
        return S.True;
      }
    }
    return null;
  }

  /**
   * Test if <code>expr</code> is assumed to be an <code>Arrays(list, domain, symmetry)</code>
   * expression.
   *
   * @param expr
   * @return
   */
  public static ISymbol assumeArray(final IExpr expr) {
    IAssumptions assumptions = EvalEngine.get().getAssumptions();
    if (assumptions != null) {
      IAST temp = assumptions.tensors(expr);
      if (temp.isAST(S.Arrays, 2, 4)) {
        return S.True;
      }
    }
    return null;
  }

  /**
   * Test if <code>expr</code> is assumed to be an boolean value.
   *
   * @param expr
   * @return <code>S.True</code> or <code>S.False</code> if <code>expr</code> is assumed to be a
   *         boolean value or no boolean value. In all other cases return <code>null</code>.
   */
  public static ISymbol assumeBoolean(final IExpr expr) {
    if (expr.isTrue() || expr.isFalse()) {
      return S.True;
    }
    if (expr.isNumericFunction()) {
      return S.False;
    }
    if (expr.isDirectedInfinity()) {
      return S.False;
    }
    if (expr == S.Undefined) {
      return S.Undefined;
    }
    IAssumptions assumptions = EvalEngine.get().getAssumptions();
    if (assumptions != null) {
      if (assumptions.isBoolean(expr)) {
        return S.True;
      }
    }
    return null;
  }

  /**
   * Test if <code>expr</code> is assumed to be a complex number.
   *
   * @param expr
   * @return <code>S.True</code> or <code>S.False</code> if <code>expr</code> is assumed to be a
   *         complex number or no complex number. In all other cases return <code>null</code>.
   */
  public static ISymbol assumeComplex(final IExpr expr) {
    if (expr.isNumber()) {
      return S.True;
    }
    if (expr.isRealConstant()) {
      return S.True;
    }
    if (expr.isDirectedInfinity()) {
      return S.False;
    }
    if (expr == S.Undefined) {
      return S.Undefined;
    }
    IAssumptions assumptions = EvalEngine.get().getAssumptions();
    if (assumptions != null) {
      if (assumptions.isComplex(expr)) {
        return S.True;
      }
      if (assumptions.isRational(expr)) {
        return S.True;
      }
      if (assumptions.isInteger(expr)) {
        return S.True;
      }
      if (assumptions.isPrime(expr)) {
        return S.True;
      }
      if (assumptions.isReal(expr)) {
        return S.True;
      }
      if (assumptions.isAlgebraic(expr)) {
        return S.True;
      }
    }
    if (expr.isNumericFunction()) {
      try {
        // side effect - throw ArgumentTypeException if no complex value can b evaluated
        expr.evalfc();
        return S.True;
      } catch (ArgumentTypeException ate) {

      }
    }
    return null;
  }

  public static boolean assumeEqual(final IExpr expr, final IExpr number) {
    if (expr.isNumber()) {
      return expr.equals(number);
    }
    if (expr.isRealConstant()) {
      double numberDouble = number.evalfNaN();
      return !Double.isNaN(numberDouble)
          && F.isFuzzyEquals(((IRealConstant) ((IBuiltInSymbol) expr).getEvaluator()).evalReal(),
              numberDouble, Config.MACHINE_EPSILON);
    }
    IAssumptions assumptions = EvalEngine.get().getAssumptions();
    if (assumptions != null) {
      if (assumptions.isEqual(expr, number)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Test if <code>function</code> is assumed to have a value.
   *
   * @param function
   * @return the value of the function or <code>F.NIL</code> if no value is assumed.
   */
  public static IExpr assumeFunctionValue(IAST function) {
    return assumeFunctionValue(function, true);
  }

  /**
   * Test if <code>function</code> is assumed to have a value.
   *
   * @param function
   * @param toSinglePoint if <code>true</code> return a single point value, if <code>false</code>
   *        return an interval data object.
   * @return the value of the function or <code>F.NIL</code> if no value is assumed.
   */
  public static IExpr assumeFunctionValue(IAST function, boolean toSinglePoint) {
    IAssumptions assumptions = EvalEngine.get().getAssumptions();
    if (assumptions != null) {
      IExpr hasFunctionValue = assumptions.substituteValues(function);
      if (hasFunctionValue.isPresent()) {
        if (toSinglePoint) {
          if (hasFunctionValue.isIntervalData()) {
            return IntervalDataSym.toSinglePoint((IAST) hasFunctionValue);
          } else if (hasFunctionValue.isNumber()) {
            return hasFunctionValue;
          }
        } else {
          if (hasFunctionValue.isNumber() || hasFunctionValue.isIntervalData()) {
            return hasFunctionValue;
          }
        }
      }
    }
    return F.NIL;
  }

  public static boolean assumeGreaterEqual(final IExpr expr, final IExpr number) {
    EvalEngine engine = EvalEngine.get();
    if (expr.isNumericFunction(false)) {
      // CPD-OFF comparison twins with their own sign tests
      boolean evaled = engine.evalGreaterEqual(expr, number);
      if (evaled) {
        return true;
      }
    }
    if (expr.isNumber()) {
      return false;
    }
    if (expr.isRealConstant()) {
      double numberDouble = number.evalfNaN();
      return !Double.isNaN(numberDouble)
          && ((IRealConstant) ((IBuiltInSymbol) expr).getEvaluator()).evalReal() >= numberDouble;
          // CPD-ON
    }
    IAssumptions assumptions = EvalEngine.get().getAssumptions();
    if (assumptions != null) {
      if (assumptions.isGreaterEqual(expr, number)) {
        return true;
      }
    }
    return false;
  }

  public static boolean assumeGreaterThan(final IExpr expr, final IExpr number) {
    EvalEngine engine = EvalEngine.get();
    if (expr.isNumericFunction(false)) {
      // CPD-OFF comparison twins with their own sign tests
      boolean evaled = engine.evalGreater(expr, number);
      if (evaled) {
        return true;
      }
    }
    if (expr.isNumber()) {
      return false;
    }
    if (expr.isRealConstant()) {
      double numberDouble = number.evalfNaN();
      return !Double.isNaN(numberDouble)
          && ((IRealConstant) ((IBuiltInSymbol) expr).getEvaluator()).evalReal() > numberDouble;
          // CPD-ON
    }
    IAssumptions assumptions = EvalEngine.get().getAssumptions();
    if (assumptions != null) {
      if (assumptions.isGreaterThan(expr, number)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Test if the machine value <code>c</code> is a real number within the rounding errors of a few
   * operations of an integer: <code>1024</code> units in the last place of its size, at most
   * <code>10^-6</code>.
   */
  private static boolean nearInteger(Complex c) {
    double re = c.getReal();
    double im = c.getImaginary();
    if (!Double.isFinite(re) || !Double.isFinite(im)) {
      return false;
    }
    double tolerance = Math.min(1.0e-6, 1024.0 * Math.ulp(Math.max(1.0, Math.abs(re))));
    return Math.abs(im) <= tolerance && Math.abs(re - Math.rint(re)) <= tolerance;
  }

  /**
   * Test if <code>expr</code> is assumed to be an integer.
   *
   * @param expr
   * @return <code>S.True</code> or <code>S.False</code> if <code>expr</code> is assumed to be an
   *         integer or no integer. In all other cases return <code>null</code>.
   */
  public static ISymbol assumeInteger(final IExpr expr) {
    if (expr.isTrue()//
        || expr.isFalse() //
        || expr.isFraction() //
        || expr.isComplex()) {
      return S.False;
    }
    if (expr.isInteger()) {
      return S.True;
    }
    if (Config.ACCEPT_NUMERIC_INTEGER_IN_INTEGERS_DOMAIN) {
      if (expr instanceof ApfloatNum) {
        Apfloat x = ((ApfloatNum) expr).apfloatValue();
        if (x.isInteger()) {
          return S.True;
        }
        return S.False;
      }
    }
    if (expr.isNumericFunction()) {
      try {
        Complex c = expr.evalfc();
        // a value next to an integer may be one which rounding hides: no decision
        if (!c.isMathematicalInteger() && !nearInteger(c)) {
          return S.False;
        }
      } catch (ArgumentTypeException ate) {
        // fall through
      }
    }
    if (expr.isDirectedInfinity()) {
      return S.False;
    }
    if (expr == S.Undefined) {
      return S.Undefined;
    }
    IAssumptions assumptions = EvalEngine.get().getAssumptions();
    if (assumptions != null) {
      if (assumptions.isInteger(expr)) {
        return S.True;
      }
      if (assumptions.isPrime(expr)) {
        return S.True;
      }
    }
    return null;
  }

  public static boolean assumeLessEqual(final IExpr expr, final IExpr number) {
    EvalEngine engine = EvalEngine.get();
    if (expr.isNumericFunction(false)) {
      // CPD-OFF comparison twins with their own sign tests
      boolean evaled = engine.evalLessEqual(expr, number);
      if (evaled) {
        return true;
      }
    }
    if (expr.isNumber()) {
      return false;
    }
    if (expr.isRealConstant()) {
      double numberDouble = number.evalfNaN();
      return !Double.isNaN(numberDouble)
          && ((IRealConstant) ((IBuiltInSymbol) expr).getEvaluator()).evalReal() <= numberDouble;
          // CPD-ON
    }
    IAssumptions assumptions = EvalEngine.get().getAssumptions();
    if (assumptions != null) {
      if (assumptions.isLessEqual(expr, number)) {
        return true;
      }
      if (expr.isAbs() && number.isReal()) {
        // a bound on both sides of the argument
        return assumptions.isLessEqual(expr.first(), number)
            && assumptions.isGreaterEqual(expr.first(), number.negate());
      }
    }
    return false;
  }

  public static boolean assumeLessThan(final IExpr expr, IExpr number) {
    EvalEngine engine = EvalEngine.get();
    if (expr.isNumericFunction(false)) {
      // CPD-OFF comparison twins with their own sign tests
      boolean evaled = engine.evalLess(expr, number);
      if (evaled) {
        return true;
      }
    }
    if (expr.isNumber()) {
      return false;
    }
    if (expr.isRealConstant()) {
      double numberDouble = number.evalfNaN();
      return !Double.isNaN(numberDouble)
          && ((IRealConstant) ((IBuiltInSymbol) expr).getEvaluator()).evalReal() < numberDouble;
          // CPD-ON
    }
    IAssumptions assumptions = EvalEngine.get().getAssumptions();
    if (assumptions != null) {
      if (assumptions.isLessThan(expr, number)) {
        return true;
      }
      if (expr.isAbs() && number.isReal()) {
        // a bound on both sides of the argument
        return assumptions.isLessThan(expr.first(), number)
            && assumptions.isGreaterThan(expr.first(), number.negate());
      }
    }
    return false;
  }

  public static ISymbol assumeMatrices(final IExpr expr) {
    IAssumptions assumptions = EvalEngine.get().getAssumptions();
    if (assumptions != null) {
      IAST temp = assumptions.tensors(expr);
      if (temp.isAST(S.Matrices, 3, 4)) {
        return S.True;
      }
    }
    return null;
  }

  /**
   * Test if <code>expr</code> is assumed to be an negative number.
   *
   * @param expr
   * @return <code>true</code> if <code>expr</code> is assumed to be a negative number. Return
   *         <code>false</code> in all other cases.
   */
  public static boolean assumeNegative(final IExpr expr) {
    if (expr.isReal()) {
      return expr.isNegative();
    }
    if (expr.isNumber()) {
      return false;
    }
    if (expr.isRealConstant()) {
      return ((IRealConstant) ((IBuiltInSymbol) expr).getEvaluator()).evalReal() < 0.0;
    }
    IAssumptions assumptions = EvalEngine.get().getAssumptions();
    if (assumptions != null) {
      if (assumptions.isNegative(expr)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Test if <code>expr</code> is assumed to be an non negative number.
   *
   * @param expr
   * @return <code>true</code> if <code>expr</code> is assumed to be a non negative number. Return
   *         <code>false</code> in all other cases.
   */
  public static boolean assumeNonNegative(final IExpr expr) {
    if (expr.isReal()) {
      return ((IReal) expr).isNonNegativeResult();
    }
    if (expr.isNumber()) {
      return false;
    }
    if (expr.isRealConstant()) {
      return ((IRealConstant) ((IBuiltInSymbol) expr).getEvaluator()).evalReal() >= 0.0;
    }
    IAssumptions assumptions = EvalEngine.get().getAssumptions();
    if (assumptions != null) {
      if (assumptions.isNonNegative(expr)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Test if <code>expr</code> is assumed to be a real value in the open interval
   * <code>(-1, 1)</code>.
   *
   * <p>
   * The identities <code>(a^b)^c == a^(b*c)</code> and <code>Log(a^b) == b*Log(a)</code> hold if
   * <code>-Pi &lt; Im(b*Log(a)) &lt;= Pi</code>. For a real <code>b</code> that imaginary part is
   * <code>b*Arg(a)</code> with <code>Arg(a)</code> in <code>(-Pi, Pi]</code>, so
   * <code>-1 &lt; b &lt; 1</code> is sufficient for every complex <code>a</code>.
   *
   * @param expr
   * @return <code>true</code> if <code>expr</code> is assumed to be greater than <code>-1</code>
   *         and less than <code>1</code>. Return <code>false</code> in all other cases.
   */
  public static boolean assumeAbsLessThanOne(final IExpr expr) {
    return assumeGreaterThan(expr, F.CN1) && assumeLessThan(expr, F.C1);
  }

  /**
   * Test if <code>expr</code> is assumed to be a non positive number.
   *
   * @param expr
   * @return <code>true</code> if <code>expr</code> is assumed to be a non positive number. Return
   *         <code>false</code> in all other cases.
   */
  public static boolean assumeNonPositive(final IExpr expr) {
    if (expr.isReal()) {
      return !((IReal) expr).isPositive();
    }
    if (expr.isNumber()) {
      return false;
    }
    if (expr.isRealConstant()) {
      return ((IRealConstant) ((IBuiltInSymbol) expr).getEvaluator()).evalReal() <= 0.0;
    }
    IAssumptions assumptions = EvalEngine.get().getAssumptions();
    if (assumptions != null) {
      if (assumptions.isNonPositive(expr)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Test if <code>expr</code> is assumed to be an positive number.
   *
   * @param expr
   * @return <code>true</code> if <code>expr</code> is assumed to be a positive number. Return
   *         <code>false</code> in all other cases.
   */
  public static boolean assumePositive(final IExpr expr) {
    if (expr.isReal()) {
      return ((IReal) expr).isPositive();
    }
    if (expr.isNumber()) {
      return false;
    }
    if (expr.isRealConstant()) {
      return ((IRealConstant) ((IBuiltInSymbol) expr).getEvaluator()).evalReal() > 0.0;
    }
    IAssumptions assumptions = EvalEngine.get().getAssumptions();
    if (assumptions != null) {
      if (assumptions.isPositive(expr)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Test if <code>expr</code> is assumed to be an prime number.
   *
   * @param expr
   * @return <code>S.True</code> or <code>S.False</code> if <code>expr</code> is assumed to be a
   *         prime number or no prime number. In all other cases return <code>F.NIL</code>.
   */
  public static IExpr assumePrime(final IExpr expr) {
    if (expr.isInteger() && expr.isPositive() && ((IInteger) expr).isProbablePrime()) {
      // PrimeQ(-3) is True, but the domain has positive numbers only
      return S.True;
    }
    if (expr.isTrue()//
        || expr.isFalse() //
        || expr.isNumber()) {
      return S.False;
    }
    if (expr.isDirectedInfinity()) {
      return S.False;
    }
    if (expr == S.Undefined) {
      return S.Undefined;
    }
    IAssumptions assumptions = EvalEngine.get().getAssumptions();
    if (assumptions != null) {
      if (assumptions.isPrime(expr)) {
        return S.True;
      }
    }
    if (expr.isNumericFunction()) {
      try {
        Complex c = expr.evalfc();
        if (!c.isMathematicalInteger()) {
          return S.False;
        }
      } catch (ArgumentTypeException ate) {

      }
    }
    return F.NIL;
  }

  /**
   * Test if <code>expr</code> is assumed to be a rational number.
   *
   * @param expr
   * @return <code>S.True</code> or <code>S.False</code> if <code>expr</code> is assumed to be a
   *         rational number or no rational number. In all other cases return <code>null</code>.
   */
  public static ISymbol assumeRational(final IExpr expr) {
    if (expr.isRational()) {
      return S.True;
    }
    if (expr.isTrue()//
        || expr.isFalse() //
        || expr.isComplex()) {
      return S.False;
    }
    if (expr.isNumber()) {
      return S.False;
    }
    ISymbol known = constantOrInfinityValue(expr);
    if (known != null) {
      return known;
    }
    if (expr.isNumericFunction()) {
      try {
        Complex c = expr.evalfc();
        if (!F.isZero(c.getImaginary())) {
          return S.False;
        }
      } catch (ArgumentTypeException ate) {

      }
    }
    IAssumptions assumptions = EvalEngine.get().getAssumptions();
    if (assumptions != null) {
      if (assumptions.isRational(expr)) {
        return S.True;
      }
      if (assumptions.isInteger(expr)) {
        return S.True;
      }
      if (assumptions.isPrime(expr)) {
        return S.True;
      }
    }
    if (expr.isNumericFunction()) {
      //
    }
    return null;
  }

  /**
   * Test if <code>expr</code> is assumed to be a real number.
   *
   * @param expr
   * @return <code>S.True</code> or <code>S.False</code> if <code>expr</code> is assumed to be a
   *         real number or no real number. In all other cases return <code>null</code>.
   */
  public static ISymbol assumeReal(final IExpr expr) {
    if (expr.isReal()) {
      return S.True;
    }
    if (expr.isNumber()) {
      return S.False;
    }
    if (expr.isRealConstant()) {
      return S.True;
    }
    if (expr.isDirectedInfinity()) {
      return S.False;
    }
    if (expr == S.Undefined) {
      return S.Undefined;
    }
    IAssumptions assumptions = EvalEngine.get().getAssumptions();
    if (assumptions != null) {
      if (assumptions.isReal(expr)) {
        return S.True;
      }
      if (assumptions.isInteger(expr)) {
        return S.True;
      }
      if (assumptions.isPrime(expr)) {
        return S.True;
      }
      if (assumptions.isRational(expr)) {
        return S.True;
      }
      if (expr.isVariable()) {
        // an imaginary part of known sign, Im(c)>0
        final IExpr im = F.Im(expr);
        if (assumptions.isPositive(im) || assumptions.isNegative(im)) {
          return S.False;
        }
      }
    }
    if (expr.isNumericFunction()) {
      try {
        INumber c = expr.evalNumber();
        if (c != null) {
          if (c.isReal()) {
            return S.True;
          }
          return S.False;
        }
      } catch (ArgumentTypeException ate) {

      }
    }
    return null;
  }

  /**
   * Test if <code>expr</code> is assumed to have a negative real part.
   *
   * @param expr
   * @return <code>true</code> if <code>expr</code> is assumed to be a negative real part. Return
   *         <code>false</code> in all other cases.
   */
  public static boolean assumeReNegative(final IExpr expr) {
    if (assumeNegative(expr)) {
      return true;
    }
    IAssumptions assumptions = EvalEngine.get().getAssumptions();
    if (assumptions != null) {
      IExpr temp = expr.re();
      if (assumptions.isNegative(temp)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Test if <code>expr</code> is assumed to have a positive real part.
   *
   * @param expr
   * @return <code>true</code> if <code>expr</code> is assumed to be a positive real part. Return
   *         <code>false</code> in all other cases.
   */
  public static boolean assumeRePositive(final IExpr expr) {
    if (assumePositive(expr)) {
      return true;
    }
    IAssumptions assumptions = EvalEngine.get().getAssumptions();
    if (assumptions != null) {
      IExpr temp = expr.re();
      if (assumptions.isPositive(temp)) {
        return true;
      }
    }
    return false;
  }

  public static boolean assumeUnequal(final IExpr expr, final INumber number) {
    if (expr.isNumber()) {
      return !expr.equals(number);
    }
    // if (expr.isRealConstant()) {
    // return F.isFuzzyEquals(((IRealConstant) ((IBuiltInSymbol) expr).getEvaluator()).evalReal(),
    // number.doubleValue(), Config.MACHINE_EPSILON);
    // }
    IAssumptions assumptions = EvalEngine.get().getAssumptions();
    if (assumptions != null) {
      if (assumptions.isUnequal(expr, number)) {
        return true;
      }
    }
    return false;
  }

  public static ISymbol assumeVectors(final IExpr expr) {
    IAssumptions assumptions = EvalEngine.get().getAssumptions();
    if (assumptions != null) {
      IAST temp = assumptions.tensors(expr);
      if (temp.isAST(S.Vectors, 3, 4)) {
        return S.True;
      }
    }
    return null;
  }

  /**
   * The sign of a product whose factors are each known to be positive or negative: a product is
   * negative if no factor can be 0 and an odd number of them is negative. A factor which is only
   * known to be non-negative, like x for x>=0, may make it 0.
   *
   * @return <code>1</code> or <code>-1</code>, or <code>0</code> if the sign of a factor is unknown
   */
  private static int strictProductSign(IAST times) {
    int sign = 1;
    for (int i = 1; i < times.size(); i++) {
      IExpr x = times.get(i);
      if (x.isPositiveResult() || assumePositive(x)) {
        continue;
      }
      if (!x.isNegativeResult() && !assumeNegative(x)) {
        return 0;
      }
      sign = -sign;
    }
    return sign;
  }

  /**
   * The sign of the numeric expression <code>ast</code> with the machine value <code>value</code>:
   * for an exact expression the machine value may be a rounding error of a cancellation, as in
   * <code>-E^40+(1+E^120)^(1/3)</code>, which is positive; its sign is decided with extra precision,
   * the same way as for <code>Sign</code> and <code>Positive</code>.
   *
   * @return <code>-1, 0, 1</code>, or {@link Integer#MIN_VALUE} if the sign is not certain
   */
  private static int numberSign(IAST ast, IReal value) {
    if (value.isNaN()) {
      return Integer.MIN_VALUE;
    }
    if (!ast.isFree(x -> x.isInexactNumber(), true)) {
      return value.complexSign();
    }
    final int sign = CompareUtil.numericSign(ast, EvalEngine.get());
    return sign == -1 || sign == 0 || sign == 1 ? sign : Integer.MIN_VALUE;
  }

  public static boolean isNegativeResult(IAST ast) {
    // evalReal "chops" imaginary parts to 0
    INumber e = ast.evalNumber();
    // IReal e = ast.evalReal();
    if (e != null) {
      if (e.isReal()) {
        return numberSign(ast, (IReal) e) == -1;
      }
      return false;
    }
    IAssumptions wholeExpr = EvalEngine.get().getAssumptions();
    if (wholeExpr != null && wholeExpr.isNegative(ast)) {
      // the complete expression is the key of a relational assumption, e.g. the assumption
      // a>b is recorded for the key a-b
      return true;
    }

    if (ast.isBuiltInFunction()) {
      IBuiltInSymbol symbol = (IBuiltInSymbol) ast.head();
      int ordinal = symbol.ordinal();
      if (ordinal >= ID.Log && ordinal <= ID.Times) {
        int size = ast.size();
        if (ast.isLog()) {
          IExpr arg1 = ast.arg1();
          if (assumePositive(arg1) && assumeLessThan(arg1, F.C1)) {
            return true;
          }
        }
        if (ast.isPlus()) {
          // a sum is negative if every summand is non positive and at least one of them is
          // strictly negative, e.g. y-x is negative for the assumptions x>=0 && y<0
          boolean strict = false;
          boolean summandsDecided = true;
          for (int i = 1; i < size; i++) {
            IExpr x = ast.get(i);
            if (x.isNegativeResult() || assumeNegative(x)) {
              strict = true;
              continue;
            }
            if (x.isNonPositiveResult() || assumeNonPositive(x)) {
              continue;
            }
            summandsDecided = false;
            break;
          }
          if (summandsDecided && strict) {
            return true;
          }
          if (linearBound(ast, false, true)) {
            return true;
          }
          IAST negativeRange = assumedRange(ast);
          return negativeRange.isPresent() && IntervalDataSym.isNegativeResult(negativeRange);
        }
        if (ast.isTimes()) {
          return strictProductSign(ast) < 0;
        }
        if (ast.isPower()) {
          IExpr base = ast.base();
          IExpr exponent = ast.exponent();
          if (base.isNegativeResult() && exponent.isInteger()) {
            IInteger iArg2 = (IInteger) exponent;
            if (iArg2.isOdd()) {
              return true;
            }
          }
          return false;
        }
      }
    }
    IExpr value = assumeFunctionValue(ast, false);
    if (value.isIntervalData()) {
      if (IntervalDataSym.isNegativeResult((IAST) value)) {
        return true;
      }
    }
    return false;
  }

  public static boolean isNonNegativeResult(IAST ast) {
    // evalReal "chops" imaginary parts to 0
    INumber e = ast.evalNumber();
    // IReal e = ast.evalReal();
    if (e != null) {
      if (e.isReal()) {
        final int sign = numberSign(ast, (IReal) e);
        return sign == 0 || sign == 1;
      }
      return false;
    }
    IAssumptions wholeExpr = EvalEngine.get().getAssumptions();
    if (wholeExpr != null && wholeExpr.isNonNegative(ast)) {
      // the complete expression is the key of a relational assumption, e.g. the assumption
      // a>b is recorded for the key a-b
      return true;
    }
    IExpr head = ast.head();
    if (head.isSymbol()) {
      ISymbol symbol = (ISymbol) head;
      int size = ast.size();
      if (size == 2) {
        IExpr arg1 = ast.arg1();
        if (symbol == S.Abs) {
          return true;
        }
        if (symbol == S.Log && assumeGreaterEqual(arg1, F.C1)) {
          return true;
        }
      }
      if (ast.isPlus()) {
        boolean summandsDecided = true;
        for (int i = 1; i < size; i++) {
          IExpr x = ast.get(i);
          if (x.isNonNegativeResult() || assumeNonNegative(x)) {
            continue;
          }
          summandsDecided = false;
          break;
        }
        if (summandsDecided) {
          return true;
        }
        // e.g. a^2-a*b+b^2 is non negative for all real a and b
        if (quadraticFormSign(ast) >= QuadraticForm.POSITIVE_SEMIDEFINITE) {
          return true;
        }
        if (linearBound(ast, true, false)) {
          return true;
        }
        IAST nonNegativeRange = assumedRange(ast);
        return nonNegativeRange.isPresent()
            && IntervalDataSym.isNonNegativeResult(nonNegativeRange);
      }
      if (ast.isTimes()) {
        boolean flag = true;
        for (int i = 1; i < size; i++) {
          IExpr x = ast.get(i);
          if (x.isNonNegativeResult() || assumeNonNegative(x)) {
          } else {
            if (!x.isNegativeResult() && !assumeNegative(x) && !x.isNonPositiveResult()
                && !assumeNonPositive(x)) {
              return false;
            }
            flag = !flag;
          }
        }
        return flag;
      }
      if (ast.isPower()) {
        IExpr base = ast.base();
        IExpr exponent = ast.exponent();
        if (base.isRealResult() && exponent.isInteger()) {
          IInteger iArg2 = (IInteger) exponent;
          if (iArg2.isEven()) {
            return true;
          }
        }
        if (base.isE()) {
          if (exponent.isRealResult()) {
            return true;
          }
        }
        // 0^r is 0 for a positive r only; 1/a is non negative for a>0, not for a>=0
        return ((base.isNonNegativeResult() || assumeNonNegative(base))
            && exponent.isPositiveResult()) || isPositiveResult(ast);
      }
    }
    IExpr value = assumeFunctionValue(ast, false);
    if (value.isIntervalData()) {
      if (IntervalDataSym.isNonNegativeResult((IAST) value)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Test if the <code>ast</code> is assumed to have a value less equal <code>0</code>.
   *
   * <p>
   * This is the mirror image of {@link #isNonNegativeResult(IAST)}: a {@link S#Plus} is non
   * positive if all summands are non positive and a {@link S#Times} is non positive if the sign of
   * every factor is known and an odd number of them is non positive.
   *
   * @param ast
   * @return <code>true</code> if <code>ast</code> is assumed to be non positive. Return
   *         <code>false</code> in all other cases.
   */
  public static boolean isNonPositiveResult(IAST ast) {
    // evalReal "chops" imaginary parts to 0
    INumber e = ast.evalNumber();
    if (e != null) {
      if (e.isReal()) {
        final int sign = numberSign(ast, (IReal) e);
        return sign == 0 || sign == -1;
      }
      return false;
    }
    IAssumptions wholeExpr = EvalEngine.get().getAssumptions();
    if (wholeExpr != null && wholeExpr.isNonPositive(ast)) {
      // the complete expression is the key of a relational assumption, e.g. the assumption
      // a>b is recorded for the key a-b
      return true;
    }
    if (ast.isPlus()) {
      boolean summandsDecided = true;
      for (int i = 1; i < ast.size(); i++) {
        IExpr x = ast.get(i);
        if (x.isNonPositiveResult() || assumeNonPositive(x)) {
          continue;
        }
        summandsDecided = false;
        break;
      }
      if (summandsDecided) {
        return true;
      }
      if (linearBound(ast, false, false)) {
        return true;
      }
      IAST range = assumedRange(ast);
      return range.isPresent() && IntervalDataSym.isNonPositiveResult(range);
    }
    if (ast.isTimes()) {
      // parity of the factors which are known to be less equal 0
      boolean nonNegative = true;
      for (int i = 1; i < ast.size(); i++) {
        IExpr x = ast.get(i);
        if (x.isNonNegativeResult() || assumeNonNegative(x)) {
          continue;
        }
        if (x.isNonPositiveResult() || assumeNonPositive(x)) {
          nonNegative = !nonNegative;
          continue;
        }
        return false;
      }
      return !nonNegative;
    }
    if (ast.isPower()) {
      IExpr base = ast.base();
      IExpr exponent = ast.exponent();
      if (exponent.isInteger() && ((IInteger) exponent).isOdd()) {
        if (base.isNonPositiveResult() || assumeNonPositive(base)) {
          return true;
        }
      }
      return false;
    }
    IExpr value = assumeFunctionValue(ast, false);
    if (value.isIntervalData()) {
      if (IntervalDataSym.isNonPositiveResult((IAST) value)) {
        return true;
      }
    }
    return false;
  }

  public static boolean isPositiveResult(IAST ast) {
    INumber e = ast.evalNumber();
    // IReal e = ast.evalReal();
    if (e != null) {
      if (e.isReal()) {
        return numberSign(ast, (IReal) e) == 1;
      }
      return false;
    }
    IAssumptions wholeExpr = EvalEngine.get().getAssumptions();
    if (wholeExpr != null && wholeExpr.isPositive(ast)) {
      // the complete expression is the key of a relational assumption, e.g. the assumption
      // a>b is recorded for the key a-b
      return true;
    }
    IExpr head = ast.head();
    if (head.isSymbol()) {

      ISymbol symbol = (ISymbol) head;
      int size = ast.size();
      if (size == 2) {
        IExpr arg1 = ast.arg1();
        if (symbol == S.Abs && (assumeNegative(arg1) || assumePositive(arg1))) {
          return true;
        }
        if (symbol == S.Abs && arg1.isNonZeroComplexResult()) {
          // Abs(z) > 0 <=> z != 0
          return true;
        }
        if (symbol == S.Log && assumeGreaterThan(arg1, F.C1)) {
          return true;
        }
      }
      if (ast.isPlus()) {
        // a sum is positive if every summand is non negative and at least one of them is
        // strictly positive, e.g. x-y is positive for the assumptions x>=0 && y<0
        boolean strict = false;
        boolean summandsDecided = true;
        for (int i = 1; i < size; i++) {
          IExpr x = ast.get(i);
          if (x.isPositiveResult() || assumePositive(x)) {
            strict = true;
            continue;
          }
          if (x.isNonNegativeResult() || assumeNonNegative(x)) {
            continue;
          }
          summandsDecided = false;
          break;
        }
        if (summandsDecided && strict) {
          return true;
        }
        // the summands alone don't decide it, e.g. x^2-x*y+y^2+1 has the indefinite summand
        // -x*y although the sum is positive for all real x and y
        if (quadraticFormSign(ast) == QuadraticForm.POSITIVE_DEFINITE) {
          return true;
        }
        if (linearBound(ast, true, true)) {
          return true;
        }
        IAST positiveRange = assumedRange(ast);
        return positiveRange.isPresent() && IntervalDataSym.isPositiveResult(positiveRange);
      }
      if (ast.isTimes()) {
        return strictProductSign(ast) > 0;
      }
      if (ast.isPower()) {
        // base ^ exponent
        IExpr base = ast.base();
        IExpr exponent = ast.exponent();
        if (exponent.isInteger()) {
          IInteger iArg2 = (IInteger) exponent;
          if (base.isNegativeResult()) {
            if (iArg2.isEven()) {
              return true;
            }
          }
          if (base.isRealResult() && base.isUnequalResult(F.C0) && exponent.isInteger()) {
            if (iArg2.isEven()) {
              return true;
            }
          }
        }
        if (base.isE()) {
          if (exponent.isRealResult()) {
            return true;
          }
        }
        // a positive base to a real power, e.g. x^3 for x>0
        if ((base.isPositiveResult() || assumePositive(base)) && exponent.isRealResult()) {
          return true;
        }
        return false;
      }
    }
    IExpr value = assumeFunctionValue(ast, false);
    if (value.isIntervalData()) {
      if (IntervalDataSym.isPositiveResult((IAST) value)) {
        return true;
      }
    }
    return false;
  }

  @Override
  public IAssumptions addAssumption(IExpr expr) {
    return null;
  }

  @Override
  public IAST distribution(IExpr expr) {
    return F.NIL;
  }

  @Override
  public Map<IExpr, IAST> getTensorsMap() {
    return new HashMap<IExpr, IAST>();
  }

  @Override
  public IExpr substituteValues(IAST function) {
    return F.NIL;
  }

  @Override
  public IAST intervalData(IExpr expr) {
    return F.NIL;
  }

  @Override
  public IAST domainElements(ISymbol domain) {
    return F.CEmptyList;
  }

  @Override
  public IAST zeroPolynomials() {
    return F.CEmptyList;
  }

  @Override
  public IAST relationalKeys() {
    return F.CEmptyList;
  }

  @Override
  public boolean isAlgebraic(IExpr expr) {
    return false;
  }

  @Override
  public boolean isBoolean(IExpr expr) {
    return false;
  }

  @Override
  public boolean isComplex(IExpr expr) {
    return false;
  }

  @Override
  public boolean isContradictory() {
    return false;
  }

  @Override
  public boolean isEqual(IExpr expr, IExpr number) {
    return false;
  }


  @Override
  public boolean isGreaterEqual(IExpr expr, IExpr number) {
    return false;
  }

  @Override
  public boolean isGreaterThan(IExpr expr, IExpr number) {
    return false;
  }

  @Override
  public boolean isInteger(IExpr expr) {
    return false;
  }

  @Override
  public boolean isLessEqual(IExpr expr, IExpr number) {
    return false;
  }

  @Override
  public boolean isLessThan(IExpr expr, IExpr number) {
    return false;
  }

  @Override
  public boolean isNegative(IExpr expr) {
    return false;
  }

  @Override
  public boolean isNegativeRational(IExpr expr) {
    return false;
  }

  @Override
  public boolean isNegativeReal(IExpr expr) {
    return false;
  }

  @Override
  public boolean isNonNegative(IExpr expr) {
    return false;
  }

  @Override
  public boolean isNonNegativeRational(IExpr expr) {
    return false;
  }

  @Override
  public boolean isNonNegativeReal(IExpr expr) {
    return false;
  }

  @Override
  public boolean isNonPositive(IExpr expr) {
    return false;
  }


  @Override
  public boolean isPositive(IExpr expr) {
    return false;
  }

  @Override
  public boolean isPositiveRational(IExpr expr) {
    return false;
  }

  @Override
  public boolean isPositiveReal(IExpr expr) {
    return false;
  }

  @Override
  public boolean isPrime(IExpr expr) {
    return false;
  }

  @Override
  public boolean isRational(IExpr expr) {
    return false;
  }

  @Override
  public boolean isReal(IExpr expr) {
    return false;
  }

  @Override
  public boolean isUnequal(IExpr expr, INumber number) {
    return false;
  }

  @Override
  public IAST tensors(IExpr expr) {
    return F.NIL;
  }
}
