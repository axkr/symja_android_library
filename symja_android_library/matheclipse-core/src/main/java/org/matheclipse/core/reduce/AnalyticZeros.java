package org.matheclipse.core.reduce;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import org.apfloat.Apcomplex;
import org.apfloat.ApcomplexMath;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.hipparchus.complex.Complex;
import org.hipparchus.util.CombinatoricsUtils;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.numerics.functions.ComplexGamma;
import org.matheclipse.core.numerics.functions.GammaJS;
import org.matheclipse.core.numerics.functions.HurwitzZetaKernel;
import org.matheclipse.external.apfloat.ApfloatNumbers;

/**
 * All solutions of one transcendental equation <code>f(z)==g(z)</code> in a bounded region of the
 * complex plane, as in <code>E^z==z&amp;&amp;Abs(z)&lt;3</code>, or in a bounded real interval.
 *
 * <p>
 * The difference has to be a quotient of entire functions, which are built from <code>z</code>,
 * numbers, sums, products, powers with a nonnegative integer exponent or a constant base,
 * <code>Sin, Cos, Sinh, Cosh</code> and <code>1/Gamma</code>. The number of the zeros in a rectangle is the
 * change of the argument of the function along its boundary divided by <code>2*Pi</code>. The
 * rectangle around the region is bisected until every part has one distinct zero, which Newton's
 * method then finds.
 *
 * <p>
 * See: <a href="https://en.wikipedia.org/wiki/Argument_principle">Wikipedia - Argument
 * principle</a>
 */
public final class AnalyticZeros {

  /** More zeros than this aren't listed. */
  private static final int MAX_ZEROS = 1000;

  /** The number of function values after which the search gives up. */
  private static final int MAX_EVALUATIONS = 4_000_000;

  private static final int MAX_DEPTH = 80;

  /** The positions at which a rectangle is cut; another one if a zero is too close to the cut. */
  private static final double[] CUTS = {0.5, 0.46, 0.54, 0.41, 0.59, 0.35, 0.65, 0.28, 0.72};

  /** The relative distance up to which two numbers aren't distinguished. */
  private static final double SAME = 1.0e-9;

  /** The digits with which a multiple zero is told from several ones next to each other. */
  private static final long PRECISE_DIGITS = 100L;

  /** The size of a number which counts as zero in a calculation with these digits. */
  private static final Apfloat PRECISE_ZERO = new Apfloat("1e-70", PRECISE_DIGITS);

  /** The imaginary part from which <code>1/Gamma</code> is computed with logarithms. */
  private static final double LOGARITHMIC = 10.0;

  /** More members of the periodic families aren't listed. */
  private static final int MAX_MEMBERS = 100_000;

  @FunctionalInterface
  private interface ComplexFunction {
    Complex value(Complex z);
  }

  /** The quantity of <code>z</code> which a condition compares with a real number. */
  private enum Quantity {
    ABS, RE, IM, REAL
  }

  /**
   * <code>quantity &lt; bound</code> for an upper bound, else <code>quantity &gt; bound</code>;
   * <code>ABS</code> is <code>Abs(z-center)</code>.
   *
   * @param difference an exact expression of the variable, positive inside of the condition and
   *        negative outside
   */
  private record Bound(Quantity quantity, Complex center, double bound, boolean upper,
      boolean strict, IExpr difference) {

    /** How far <code>z</code> is inside (positive) or outside (negative) of the condition. */
    double margin(Complex z) {
      final double value = switch (quantity) {
        case ABS -> z.subtract(center).norm();
        case IM -> z.getImaginary();
        default -> z.getReal();
      };
      return upper ? bound - value : value - bound;
    }

    /** Whether a condition on the imaginary part, which is exactly 0, holds on the real axis. */
    boolean containsAxis() {
      final double margin = upper ? bound : -bound;
      return margin > 0.0 || margin == 0.0 && !strict;
    }
  }

  /**
   * @param onAxis whether the zero is proved to be a real number
   * @param close whether there is another zero so close to it that machine numbers hardly tell them
   *        apart
   */
  private record Zero(Complex z, int multiplicity, boolean onAxis, boolean close) {

    Zero(Complex z, int multiplicity) {
      this(z, multiplicity, false, false);
    }
  }

  private record Rectangle(double x0, double x1, double y0, double y1) {

    boolean contains(Complex z) {
      return z.getReal() >= x0 && z.getReal() <= x1 && z.getImaginary() >= y0
          && z.getImaginary() <= y1;
    }

    /** Whether the distance of the rectangles is at most <code>tolerance</code>. */
    boolean meets(Rectangle r, double tolerance) {
      return x0 <= r.x1 + tolerance && r.x0 <= x1 + tolerance && y0 <= r.y1 + tolerance
          && r.y0 <= y1 + tolerance;
    }

    Complex center() {
      return new Complex(0.5 * (x0 + x1), 0.5 * (y0 + y1));
    }

    Rectangle[] cut(double position) {
      if (x1 - x0 >= y1 - y0) {
        final double x = x0 + position * (x1 - x0);
        return new Rectangle[] {new Rectangle(x0, x, y0, y1), new Rectangle(x, x1, y0, y1)};
      }
      final double y = y0 + position * (y1 - y0);
      return new Rectangle[] {new Rectangle(x0, x1, y0, y), new Rectangle(x0, x1, y, y1)};
    }
  }

  private final IExpr x;
  private final EvalEngine engine;
  private final List<Bound> bounds = new ArrayList<>();
  /** The values which an <code>Unequal</code> excludes. */
  private final List<IExpr> excluded = new ArrayList<>();
  private IExpr conditions = S.True;
  private IExpr equation = F.NIL;
  private boolean real;

  /** <code>f-g</code>, and its numerator and denominator which are entire functions. */
  private IExpr difference;
  private IExpr numerator;
  private ComplexFunction denominator;
  private IExpr denominatorTerm;

  /** The compiled numerator and its derivatives. */
  private final List<ComplexFunction> derivatives = new ArrayList<>();
  /** The expressions of {@link #derivatives}. */
  private final List<IExpr> derivativeTerms = new ArrayList<>();
  /** The arguments <code>u</code> of the functions <code>1/Gamma(u)</code>. */
  private final List<ComplexFunction> gammaArguments = new ArrayList<>();
  private Rectangle region;
  private double scale;
  private int evaluations;

  private AnalyticZeros(IExpr x, boolean real, EvalEngine engine) {
    this.x = x;
    this.real = real;
    this.engine = engine;
  }

  /**
   * The problem <code>system</code> for the variable <code>x</code>.
   *
   * @param system the conjunction (or list) of one equation and the conditions which bound the
   *        variable
   * @param real whether only real solutions are asked for
   * @return <code>null</code> if the system isn't a transcendental equation of this kind in a
   *         bounded region
   */
  public static AnalyticZeros of(IExpr system, IExpr x, boolean real, EvalEngine engine) {
    if (!x.isVariable() || x.isBuiltInSymbol()) {
      return null;
    }
    if (system.isList1()) {
      return of(system.first(), x, real, engine);
    }
    if (real && system.isAST(S.Equal, 3)) {
      final IExpr bound = boundOfRealZeros(system, x, engine);
      return bound.isNIL() ? null
          : of(F.And(system, F.Less(F.Negate(bound), x), F.Less(x, bound)), x, real, engine);
    }
    if (!(system.isAnd() || system.isNonEmptyList())) {
      return null;
    }
    final AnalyticZeros problem = new AnalyticZeros(x, real, engine);
    return problem.read(system) && problem.isTranscendental() ? problem : null;
  }

  /** The largest interval in which the real zeros of an equation without conditions are looked for. */
  private static final double MAX_REAL_BOUND = 1000.0;

  /**
   * An integer which is larger than the absolute value of every real solution of
   * <code>p(x)+c1*Sin(u1)+c2*Cos(u2)+... == 0</code> with a polynomial <code>p</code> of a positive
   * degree and numbers <code>ci</code>: the bounded summands are at most
   * <code>Abs(c1)+Abs(c2)+...</code>, so every real solution lies in the interval of the bound of
   * Cauchy for the roots of <code>p(x)+c</code>.
   *
   * @return {@link F#NIL} for another equation
   */
  private static @AllowNIL IExpr boundOfRealZeros(IExpr equation, IExpr x, EvalEngine engine) {
    final IExpr expanded =
        engine.evalQuiet(F.Expand(F.Subtract(equation.first(), equation.second())));
    if (!expanded.isPlus() || expanded.isPolynomial(F.list(x))) {
      return F.NIL;
    }
    final IASTAppendable polynomial = F.PlusAlloc(expanded.argSize());
    double bounded = 0.0;
    for (IExpr summand : (IAST) expanded) {
      if (summand.isPolynomial(F.list(x))) {
        polynomial.append(summand);
        continue;
      }
      final boolean hasFactor =
          summand.isTimes() && summand.argSize() == 2 && summand.first().isFree(x);
      final IExpr factor = hasFactor ? summand.first() : F.C1;
      final IExpr function = hasFactor ? summand.second() : summand;
      if (!(function.isSin() || function.isCos()) || !factor.isNumericFunction(true)
          || !isRealPolynomial(function.first(), x, engine)) {
        return F.NIL;
      }
      bounded += Math.abs(factor.evalfNaN());
    }
    final IExpr p = polynomial.oneIdentity0();
    if (p.isFree(x) || !isRealPolynomial(p, x, engine)) {
      return F.NIL;
    }
    final IAST coefficients = (IAST) engine.evalQuiet(F.CoefficientList(p, x));
    double largest = Math.abs(coefficients.arg1().evalfNaN()) + bounded;
    for (int i = 2; i < coefficients.argSize(); i++) {
      largest = Math.max(largest, Math.abs(coefficients.get(i).evalfNaN()));
    }
    final double ratio = largest / Math.abs(coefficients.last().evalfNaN());
    final double bound = coefficients.argSize() == 2 ? ratio : 1.0 + ratio;
    return bound < MAX_REAL_BOUND ? F.ZZ((long) Math.ceil(bound) + 1L) : F.NIL;
  }

  /** Whether the expression is a polynomial of the variable with real numbers as coefficients. */
  private static boolean isRealPolynomial(IExpr polynomial, IExpr x, EvalEngine engine) {
    if (!polynomial.isPolynomial(F.list(x))) {
      return false;
    }
    final IExpr coefficients = engine.evalQuiet(F.CoefficientList(polynomial, x));
    return coefficients.isList()
        && ((IAST) coefficients).forAll(c -> c.isNumericFunction(true) && c.isRealResult());
  }

  /** The equation without the conditions on the region. */
  public IExpr equation() {
    return equation;
  }

  /** Whether the variable is restricted to real numbers. */
  public boolean isReal() {
    return real;
  }

  private boolean read(IExpr system) {
    final IASTAppendable rest = F.ast(S.And, system.argSize());
    for (IExpr term : (IAST) system) {
      if (term.isAnd() || term.isList()) {
        return false;
      }
      if (term.isAST(S.Equal, 3) && !term.isFree(x, true)) {
        if (equation.isPresent()) {
          return false;
        }
        equation = term;
      } else {
        if (!readCondition(term)) {
          return false;
        }
        rest.append(term);
      }
    }
    conditions = rest.oneIdentity(S.True);
    return equation.isPresent();
  }

  private boolean readCondition(IExpr term) {
    if (term.isAST(S.Unequal, 3) && term.first().equals(x)
        && term.second().isNumericFunction(true)) {
      excluded.add(term.second());
      return true;
    }
    if (term.isAST(S.Inequality) && (term.argSize() & 1) == 1) {
      final IAST chain = (IAST) term;
      for (int i = 1; i + 2 <= chain.argSize(); i += 2) {
        if (!readRelation(chain.get(i + 1), chain.get(i), chain.get(i + 2))) {
          return false;
        }
      }
      return true;
    }
    if (!isOrdering(term.head()) || term.argSize() < 2) {
      return false;
    }
    final IAST relation = (IAST) term;
    for (int i = 1; i < relation.argSize(); i++) {
      if (!readRelation(relation.head(), relation.get(i), relation.get(i + 1))) {
        return false;
      }
    }
    return true;
  }

  private static boolean isOrdering(IExpr head) {
    return head == S.Less || head == S.LessEqual || head == S.Greater || head == S.GreaterEqual;
  }

  private boolean readRelation(IExpr head, IExpr left, IExpr right) {
    if (!isOrdering(head)) {
      return false;
    }
    final boolean less = head == S.Less || head == S.LessEqual;
    final boolean strict = head == S.Less || head == S.Greater;
    if (left.isFree(x, true)) {
      return readBound(right, left, !less, strict);
    }
    return right.isFree(x, true) && readBound(left, right, less, strict);
  }

  /** <code>expr &lt; value</code> for an upper bound, else <code>expr &gt; value</code>. */
  private boolean readBound(IExpr expr, IExpr value, boolean upper, boolean strict) {
    if (!value.isNumericFunction(true)) {
      return false;
    }
    final double bound = value.evalfNaN();
    if (!Double.isFinite(bound) || bound == 0.0 && !value.isZero()) {
      return false;
    }
    final IExpr difference = upper ? F.Subtract(value, expr) : F.Subtract(expr, value);
    if (expr.equals(x)) {
      real = true;
      bounds.add(new Bound(Quantity.REAL, Complex.ZERO, bound, upper, strict,
          difference));
      return true;
    }
    if (expr.isAST(S.Re, 2) && expr.first().equals(x)) {
      bounds.add(new Bound(Quantity.RE, Complex.ZERO, bound, upper, strict,
          difference));
      return true;
    }
    if (expr.isAST(S.Im, 2) && expr.first().equals(x)) {
      bounds.add(new Bound(Quantity.IM, Complex.ZERO, bound, upper, strict,
          difference));
      return true;
    }
    if (!expr.isAST(S.Abs, 2) || !expr.first().isPolynomialOfMaxDegree(x, 1)) {
      return false;
    }
    final IExpr linear = expr.first();
    final Complex b = number(F.subst(linear, x, F.C0));
    final Complex a = number(F.Coefficient(linear, x));
    if (a == null || b == null || a.isZero()) {
      return false;
    }
    bounds.add(new Bound(Quantity.ABS, b.divide(a).negate(), bound / a.norm(), upper, strict,
        difference));
    return true;
  }

  /** The value of a numeric expression, or <code>null</code>. */
  private Complex number(IExpr expr) {
    final IExpr value = engine.evalQuiet(F.N(expr));
    if (!value.isNumber()) {
      return null;
    }
    final Complex z = value.evalfc();
    return isFinite(z) ? z : null;
  }

  private static boolean isFinite(Complex z) {
    return Double.isFinite(z.getReal()) && Double.isFinite(z.getImaginary());
  }

  private boolean isTranscendental() {
    if (region() == null) {
      return false;
    }
    difference = engine.evaluate(F.Subtract(equation.first(), equation.second()));
    if (difference.isFree(x, true) || !difference.isFree(IExpr::isInexactNumber, true)
        || difference.isPolynomial(x)) {
      return false;
    }
    numerator = difference;
    ComplexFunction f = compile(numerator);
    if (f == null) {
      final IExpr[] quotient = quotient(difference);
      numerator = quotient[0];
      f = compile(numerator);
      denominator = f == null ? null : compile(quotient[1]);
      denominatorTerm = quotient[1];
      if (denominator == null || numerator.isPolynomial(x)) {
        return false;
      }
    }
    derivatives.add(f);
    derivativeTerms.add(numerator);
    return derivative(1) != null;
  }

  /**
   * The numerator and the denominator of <code>expr</code>, with quotients of the entire circular
   * and hyperbolic functions and of <code>1/Gamma</code> for the other ones:
   * <code>{Sin(x)-x*Cos(x), Cos(x)}</code> for <code>Tan(x)-x</code>.
   */
  private IExpr[] quotient(IExpr expr) {
    // the evaluation would write Sin(x)/Cos(x) as Tan(x) again
    final IExpr[] functions = {S.Sin, S.Cos, S.Sinh, S.Cosh};
    final IExpr[] names = {F.Dummy("sin"), F.Dummy("cos"), F.Dummy("sinh"), F.Dummy("cosh"),
        F.Dummy("reciprocalGamma")};
    final IExpr quotient = engine.evalQuiet(F.Together(inEntireFunctions(expr, names)));
    final IExpr[] result = {engine.evaluate(F.Numerator(quotient)),
        engine.evaluate(F.Denominator(quotient))};
    for (int i = 0; i < result.length; i++) {
      result[i] = F.subst(result[i], e -> {
        if (e.isAST1() && e.head().equals(names[4])) {
          return F.Power(F.Gamma(e.first()), F.CN1);
        }
        for (int k = 0; k < functions.length; k++) {
          if (e.equals(names[k])) {
            return functions[k];
          }
        }
        return F.NIL;
      });
    }
    return result;
  }

  private static IExpr inEntireFunctions(IExpr expr, IExpr[] names) {
    if (!expr.isAST()) {
      return expr;
    }
    final IAST ast = ((IAST) expr).map(e -> inEntireFunctions(e, names));
    if (!ast.isAST1()) {
      return ast;
    }
    final IExpr head = ast.head();
    if (head == S.Gamma) {
      return F.Power(F.unaryAST1(names[4], ast.arg1()), F.CN1);
    }
    if (head == S.Factorial) {
      return F.Power(F.unaryAST1(names[4], F.Plus(F.C1, ast.arg1())), F.CN1);
    }
    final boolean hyperbolic = head == S.Sinh || head == S.Cosh || head == S.Tanh
        || head == S.Coth || head == S.Sech || head == S.Csch;
    final IExpr sine = F.unaryAST1(names[hyperbolic ? 2 : 0], ast.arg1());
    final IExpr cosine = F.unaryAST1(names[hyperbolic ? 3 : 1], ast.arg1());
    if (head == S.Sin || head == S.Sinh) {
      return sine;
    }
    if (head == S.Cos || head == S.Cosh) {
      return cosine;
    }
    if (head == S.Tan || head == S.Tanh) {
      return F.Divide(sine, cosine);
    }
    if (head == S.Cot || head == S.Coth) {
      return F.Divide(cosine, sine);
    }
    if (head == S.Sec || head == S.Sech) {
      return F.Power(cosine, F.CN1);
    }
    return head == S.Csc || head == S.Csch ? F.Power(sine, F.CN1) : ast;
  }

  /** The entire function <code>expr</code> of the variable, or <code>null</code>. */
  private ComplexFunction compile(IExpr expr) {
    if (expr.isFree(x, true)) {
      if (!expr.isNumericFunction(true)) {
        return null;
      }
      final Complex c = number(expr);
      return c == null ? null : z -> c;
    }
    if (expr.equals(x)) {
      return z -> z;
    }
    if (expr.isPlus() || expr.isTimes()) {
      final IAST ast = (IAST) expr;
      final ComplexFunction[] parts = new ComplexFunction[ast.argSize()];
      for (int i = 0; i < parts.length; i++) {
        parts[i] = compile(ast.get(i + 1));
        if (parts[i] == null) {
          return null;
        }
      }
      return expr.isPlus() ? z -> {
        Complex sum = parts[0].value(z);
        for (int i = 1; i < parts.length; i++) {
          sum = sum.add(parts[i].value(z));
        }
        return sum;
      } : z -> {
        Complex product = parts[0].value(z);
        for (int i = 1; i < parts.length; i++) {
          product = product.multiply(parts[i].value(z));
        }
        return product;
      };
    }
    if (expr.isPower()) {
      return compilePower(expr.base(), expr.exponent());
    }
    if (expr.isAST(S.PolyGamma, 3) && !derivatives.isEmpty()) {
      // the poles of a derivative are cancelled by its factor 1/Gamma(u)
      return compilePolyGamma(expr.first(), expr.second());
    }
    if (expr.isAST1()) {
      final ComplexFunction u = compile(expr.first());
      if (u != null) {
        final IExpr head = expr.head();
        if (head == S.Sin) {
          return z -> u.value(z).sin();
        }
        if (head == S.Cos) {
          return z -> u.value(z).cos();
        }
        if (head == S.Sinh) {
          return z -> u.value(z).sinh();
        }
        if (head == S.Cosh) {
          return z -> u.value(z).cosh();
        }
      }
    }
    return null;
  }

  private ComplexFunction compilePower(IExpr base, IExpr exponent) {
    if (base.isAST(S.Gamma, 2) && exponent.isNegative() && exponent.isInteger()) {
      final ComplexFunction u = compile(base.first());
      final int n = exponent.negate().toIntDefault();
      if (u == null || F.isNotPresent(n)) {
        return null;
      }
      if (derivatives.isEmpty()) {
        gammaArguments.add(u);
      }
      return z -> reciprocalGamma(u.value(z)).pow(n);
    }
    if (base.isFree(x, true)) {
      final Complex logarithm = base == S.E ? Complex.ONE : number(F.Log(base));
      final ComplexFunction u = logarithm == null ? null : compile(exponent);
      return u == null ? null : z -> u.value(z).multiply(logarithm).exp();
    }
    final int n = exponent.toIntDefault();
    if (F.isNotPresent(n) || n < 0) {
      return null;
    }
    final ComplexFunction u = compile(base);
    return u == null ? null : z -> {
      Complex square = u.value(z);
      Complex result = Complex.ONE;
      for (int k = n; k > 0; k >>= 1) {
        if ((k & 1) == 1) {
          result = result.multiply(square);
        }
        square = k > 1 ? square.multiply(square) : square;
      }
      return result;
    };
  }

  private static Complex reciprocalGamma(Complex z) {
    if (z.getReal() >= 0.5) {
      final Complex logarithm = ComplexGamma.logGamma(z);
      return logarithm == null ? Complex.NaN : logarithm.negate().exp();
    }
    // Gamma(1-z)*Sin(Pi*z)/Pi with a reduced argument, which keeps the digits near a zero
    final double n = Math.rint(z.getReal());
    if (Math.abs(z.getImaginary()) > LOGARITHMIC) {
      // the sine may overflow, and Sin(w) is I/2*E^(-I*w)*(1-E^(2*I*w)) above the real axis
      final boolean above = z.getImaginary() > 0.0;
      final Complex upper = above ? z : z.conjugate();
      final Complex w = upper.subtract(n).multiply(Math.PI);
      final Complex logGamma = ComplexGamma.logGamma(Complex.ONE.subtract(upper));
      if (logGamma == null) {
        return Complex.NaN;
      }
      final Complex iw = w.multiply(Complex.I);
      final Complex product = logGamma.subtract(iw).exp()
          .multiply(Complex.ONE.subtract(iw.multiply(2.0).exp()))
          .multiply(new Complex(0.0, (n % 2.0 == 0.0 ? 0.5 : -0.5) / Math.PI));
      return above ? product : product.conjugate();
    }
    final Complex gamma = ComplexGamma.gamma(Complex.ONE.subtract(z));
    if (gamma == null) {
      return Complex.NaN;
    }
    final Complex sine = z.subtract(n).multiply(Math.PI).sin().multiply(1.0 / Math.PI);
    return gamma.multiply(n % 2.0 == 0.0 ? sine : sine.negate());
  }

  /** <code>PolyGamma(n, u)</code> of a derivative of <code>1/Gamma(u)</code>. */
  private ComplexFunction compilePolyGamma(IExpr order, IExpr argument) {
    final ComplexFunction u = compile(argument);
    if (u == null || !order.isInteger()) {
      return null;
    }
    if (order.isZero()) {
      return z -> GammaJS.digamma(u.value(z));
    }
    final int n = order.toIntDefault();
    return n < 1 || n > MAX_POLYGAMMA ? null : z -> polyGamma(n, u.value(z));
  }

  /** The derivative of the greatest order which is needed, {@link #newton(Complex, int)}. */
  private static final int MAX_POLYGAMMA = 10;

  /** <code>PolyGamma(n, z)</code>, <code>NaN</code> at a pole or far away from the origin. */
  private static Complex polyGamma(int n, Complex z) {
    // PolyGamma(n, z) = PolyGamma(n, z+1) - (-1)^n*n!/z^(n+1)
    Complex sum = Complex.ZERO;
    if (!(z.getReal() > -1.0e4)) {
      return Complex.NaN;
    }
    while (z.getReal() < 1.0) {
      sum = sum.add(z.pow(n + 1).reciprocal());
      z = z.add(1.0);
    }
    final Complex value = HurwitzZetaKernel.polyGamma(n, z);
    final double factorial = CombinatoricsUtils.factorialDouble(n);
    return value == null ? Complex.NaN
        : value.subtract(sum.multiply((n & 1) == 0 ? factorial : -factorial));
  }

  /** The derivative of the given order of the numerator, or <code>null</code>. */
  private ComplexFunction derivative(int order) {
    while (derivatives.size() <= order) {
      final IExpr term =
          engine.evaluate(F.D(derivativeTerms.get(derivativeTerms.size() - 1), x));
      final ComplexFunction f = compile(term);
      if (f == null) {
        return null;
      }
      derivatives.add(f);
      derivativeTerms.add(term);
    }
    return derivatives.get(order);
  }

  /** The bounding box of the region, or <code>null</code> if the region isn't bounded. */
  private Rectangle region() {
    double x0 = Double.NEGATIVE_INFINITY;
    double x1 = Double.POSITIVE_INFINITY;
    double y0 = Double.NEGATIVE_INFINITY;
    double y1 = Double.POSITIVE_INFINITY;
    for (Bound b : bounds) {
      if (b.quantity() == Quantity.ABS) {
        if (b.upper()) {
          final Complex c = b.center();
          x0 = Math.max(x0, c.getReal() - b.bound());
          x1 = Math.min(x1, c.getReal() + b.bound());
          y0 = Math.max(y0, c.getImaginary() - b.bound());
          y1 = Math.min(y1, c.getImaginary() + b.bound());
        }
      } else if (b.quantity() == Quantity.IM) {
        y0 = b.upper() ? y0 : Math.max(y0, b.bound());
        y1 = b.upper() ? Math.min(y1, b.bound()) : y1;
      } else {
        x0 = b.upper() ? x0 : Math.max(x0, b.bound());
        x1 = b.upper() ? Math.min(x1, b.bound()) : x1;
      }
    }
    if (real) {
      y0 = 0.0;
      y1 = 0.0;
    }
    return Double.isFinite(x1 - x0) && Double.isFinite(y1 - y0) ? new Rectangle(x0, x1, y0, y1)
        : null;
  }

  /**
   * The exact solutions, sorted by the real and then by the imaginary part. A solution without
   * another exact form is <code>Root({f-g, start})</code>.
   *
   * @param values the solutions of the equation alone, if they are known: expressions which may
   *        depend linearly on the integer <code>C(1)</code>. They are used if all the solutions
   *        in the region are among them.
   * @return {@link F#NIL} if the solutions can't be isolated or it can't be decided whether one of
   *         them is in the region
   */
  public @AllowNIL IAST exactSolutions(IAST values) {
    return solutions(values, this::root);
  }

  /**
   * The solutions with the given number of digits in the order of {@link #exactSolutions(IAST)}.
   *
   * @return {@link F#NIL} as {@link #exactSolutions(IAST)}
   */
  public @AllowNIL IAST preciseSolutions(IAST values, long digits) {
    final IAST solutions = solutions(values, zero -> {
      final Apcomplex start = toApcomplex(zero.z());
      if (digits <= PRECISE_DIGITS - 30L) {
        final Apcomplex z = refine(start, zero.multiplicity());
        return z == null ? F.NIL
            : zero.onAxis() ? F.num(z.real().precision(digits))
                : F.complexNum(z.precision(digits));
      }
      return root(zero);
    });
    return solutions.isNIL() ? F.NIL : solutions.map(z -> engine.evaluate(F.N(z, digits)));
  }

  /**
   * <code>Root({f-g, z})</code>, or {@link F#NIL} if a pole is next to the solution, so that the
   * machine number <code>z</code> doesn't determine it.
   */
  private @AllowNIL IExpr root(Zero zero) {
    final IExpr start = toExpr(zero.z());
    if (number(F.subst(difference, x, start)) == null) {
      return F.NIL;
    }
    return F.unaryAST1(S.Root,
        F.list(F.Function(F.subst(vanishingFactor(difference, zero.z()), x, F.Slot1)), start));
  }

  /** @param unknown gives the solutions which have no other exact form */
  private @AllowNIL IAST solutions(IAST values, Function<Zero, IExpr> unknown) {
    final List<Zero> zeros = zeros();
    if (zeros == null || zeros.stream().anyMatch(Zero::close)) {
      return F.NIL;
    }
    final IExpr[] exact = new IExpr[zeros.size()];
    boolean allKnown = true;
    for (int i = 0; i < exact.length && allKnown; i++) {
      exact[i] = knownValue(values, zeros.get(i).z());
      allKnown = exact[i] != null;
    }
    final IASTAppendable result = F.ListAlloc(exact.length);
    for (int i = 0; i < exact.length; i++) {
      final Complex z = zeros.get(i).z();
      IExpr value = allKnown ? exact[i] : simpleValue(z);
      final int inside = isInside(zeros.get(i), value);
      if (inside < 0) {
        return F.NIL;
      }
      if (inside > 0) {
        if (value == null) {
          value = unknown.apply(zeros.get(i));
          if (value.isNIL()) {
            return F.NIL;
          }
        }
        result.append(value);
      }
    }
    return result;
  }

  /**
   * The solutions as machine numbers in the order of {@link #exactSolutions(IAST)}.
   *
   * @param values the solutions of the equation alone as in {@link #exactSolutions(IAST)}; they are
   *        asked for if a solution may lie on the boundary of the region or if the zeros can't be
   *        isolated
   * @return {@link F#NIL} if they can't be isolated
   */
  public @AllowNIL IAST numericSolutions(Supplier<IAST> values) {
    final List<Zero> zeros = zeros();
    if (zeros == null) {
      return members(values.get());
    }
    IAST known = F.NIL;
    final IASTAppendable result = F.ListAlloc(zeros.size());
    for (Zero zero : zeros) {
      int inside = isInside(zero, zero.close() ? null : simpleValue(zero.z()));
      if (inside < 0 && !zero.close()) {
        if (known.isNIL()) {
          known = values.get();
        }
        inside = isInside(zero, knownValue(known, zero.z()));
      }
      if (inside < 0) {
        return F.NIL;
      }
      if (inside > 0) {
        result.append(toExpr(zero.z()));
      }
    }
    return result;
  }

  /** Whether the region has no inner points. */
  public boolean isPoint() {
    final Rectangle region = region();
    return region.x1() <= region.x0() && region.y1() <= region.y0();
  }

  /**
   * The members in the region of the solutions <code>values</code>, if each of them is a periodic
   * family: a solution which isn't one may be a single branch of infinitely many.
   *
   * @return {@link F#NIL} for other solutions and for too many members
   */
  private @AllowNIL IAST members(IAST values) {
    final Rectangle region = region();
    if (values.isEmpty() || isPoint()) {
      return F.NIL;
    }
    final double radius =
        0.5 * Math.hypot(region.x1() - region.x0(), region.y1() - region.y0());
    scale = Math.max(region.center().norm() + 2.0 * radius, 1.0e-3);
    final List<Zero> members = new ArrayList<>();
    for (IExpr value : values) {
      final Family family = family(value);
      if (family == null) {
        return F.NIL;
      }
      final double middle =
          region.center().subtract(family.start()).divide(family.period()).getReal();
      final double reach = radius / family.period().norm();
      if (Math.abs(middle) > 1.0e9 || 2.0 * reach + members.size() > MAX_MEMBERS) {
        return F.NIL;
      }
      final long last = (long) Math.ceil(middle + reach);
      for (long k = (long) Math.floor(middle - reach); k <= last; k++) {
        if ((k & 0xFF) == 0) {
          engine.checkTimeLimit();
        }
        final Zero zero = new Zero(family.start().add(family.period().multiply(k)), 1);
        int inside = isInside(zero, null);
        if (inside < 0) {
          inside = isInside(zero, family.member(k, engine));
        }
        if (inside < 0) {
          return F.NIL;
        }
        if (inside > 0) {
          members.add(zero);
        }
      }
    }
    sort(members);
    final IASTAppendable result = F.ListAlloc(members.size());
    for (int i = 0; i < members.size(); i++) {
      // two families may have members in common
      if (i == 0 || !isSame(members.get(i - 1).z(), members.get(i).z())) {
        result.append(toExpr(members.get(i).z()));
      }
    }
    return result;
  }

  /**
   * The factor of <code>expr</code> which is zero at <code>z</code>, without its exponent: a
   * multiple zero can't be refined well.
   */
  private IExpr vanishingFactor(IExpr expr, Complex z) {
    if (expr.isPower() && expr.exponent().isInteger() && expr.exponent().isPositive()) {
      return vanishingFactor(expr.base(), z);
    }
    if (!expr.isTimes()) {
      return expr;
    }
    IExpr factor = expr;
    double smallest = 1.0e-6;
    for (IExpr e : (IAST) expr) {
      final Complex value = number(F.subst(e, x, F.complexNum(z)));
      if (value == null) {
        return expr;
      }
      if (value.norm() < smallest) {
        smallest = value.norm();
        factor = e;
      }
    }
    return factor == expr ? expr : vanishingFactor(factor, z);
  }

  private static IExpr toExpr(Complex z) {
    return z.getImaginary() == 0.0 ? F.num(z.getReal()) : F.complexNum(z);
  }

  /** @return 1 for a solution in the region, 0 for another one, -1 if that isn't decided */
  private int isInside(Zero zero, IExpr exact) {
    final Complex z = zero.z();
    boolean onBoundary = false;
    for (Bound b : bounds) {
      if (zero.onAxis() && b.quantity() == Quantity.IM) {
        if (!b.containsAxis()) {
          return 0;
        }
        continue;
      }
      final double margin = b.margin(z);
      if (margin < -SAME * scale) {
        return 0;
      }
      onBoundary |= margin <= SAME * scale;
    }
    for (IExpr value : excluded) {
      final Complex c = number(value);
      if (c == null) {
        return -1;
      }
      onBoundary |= c.subtract(z).norm() <= SAME * scale;
    }
    if (!onBoundary) {
      return 1;
    }
    if (exact == null) {
      return isPreciselyInside(zero);
    }
    final IExpr decided = engine.evalQuiet(F.subst(conditions, x, exact));
    return decided.isTrue() ? 1 : decided.isFalse() ? 0 : -1;
  }

  /**
   * {@link #isInside(Zero, IExpr)} with {@link #digits(Apcomplex)} for a solution next to the
   * boundary: <code>Gamma(z)==3</code> has one at a distance of <code>10^(-8)</code> from
   * <code>-11</code>.
   */
  private int isPreciselyInside(Zero zero) {
    final Apcomplex z = refine(toApcomplex(zero.z()), zero.multiplicity());
    if (z == null) {
      return -1;
    }
    final Apfloat nothing = preciseZero(digits(z));
    for (Bound b : bounds) {
      if (zero.onAxis() && b.quantity() == Quantity.IM) {
        // decided by isInside
        continue;
      }
      final Apcomplex margin = preciseValue(b.difference(), z);
      if (margin == null || ApcomplexMath.abs(margin).compareTo(nothing) <= 0) {
        return -1;
      }
      if (margin.real().signum() < 0) {
        return 0;
      }
    }
    for (IExpr value : excluded) {
      final Apcomplex distance = preciseValue(F.Subtract(x, value), z);
      if (distance == null || ApcomplexMath.abs(distance).compareTo(nothing) <= 0) {
        return -1;
      }
    }
    return 1;
  }

  private boolean isSame(Complex a, Complex b) {
    return a.subtract(b).norm() <= SAME * Math.max(1.0, b.norm());
  }

  /** The element of <code>values</code> at <code>z</code>, or <code>null</code>. */
  private IExpr knownValue(IAST values, Complex z) {
    for (IExpr value : values) {
      if (value.isNumericFunction(true)) {
        final Complex c = number(value);
        if (c != null && isSame(c, z)) {
          return value;
        }
        continue;
      }
      final Family family = family(value);
      if (family == null) {
        continue;
      }
      final double k = z.subtract(family.start()).divide(family.period()).getReal();
      if (Math.abs(k) < 1.0e9 && isSame(
          family.start().add(family.period().multiply(Math.rint(k))), z)) {
        return family.member((long) Math.rint(k), engine);
      }
    }
    return null;
  }

  /** The solutions <code>start+k*period</code> for all integers <code>k</code>. */
  private record Family(IExpr value, ISymbol k, Complex start, Complex period) {

    IExpr member(long n, EvalEngine engine) {
      return engine.evaluate(F.Expand(F.subst(value, k, F.ZZ(n))));
    }
  }

  /** The family of a value which depends linearly on <code>C(1)</code>, or <code>null</code>. */
  private Family family(IExpr value) {
    final ISymbol constant = F.Dummy("k");
    final IExpr family = F.subst(value, F.C(1), constant);
    if (family.isFree(constant, true) || !family.isPolynomialOfMaxDegree(constant, 1)) {
      return null;
    }
    final Complex start = number(F.subst(family, constant, F.C0));
    final Complex period = number(F.Coefficient(family, constant));
    return start == null || period == null || period.isZero() ? null
        : new Family(family, constant, start, period);
  }

  /**
   * The number <code>p+q*I</code> or <code>(p+q*I)*Pi</code> with fractions of a small denominator
   * at <code>z</code> which solves the equation, or <code>null</code>.
   */
  private IExpr simpleValue(Complex z) {
    for (int unit = 0; unit < 2; unit++) {
      final double size = unit == 0 ? 1.0 : Math.PI;
      for (int q = 1; q <= 12; q++) {
        final double re = z.getReal() / size * q;
        final double im = z.getImaginary() / size * q;
        final Complex nearest = new Complex(Math.rint(re), Math.rint(im));
        if (nearest.norm() > 1.0e9 || !isSame(new Complex(re, im), nearest)) {
          continue;
        }
        final IExpr gaussian = F.CC(F.QQ((long) nearest.getReal(), q),
            F.QQ((long) nearest.getImaginary(), q));
        final IExpr value =
            engine.evaluate(unit == 0 ? gaussian : F.Times(gaussian, S.Pi));
        final IExpr at = engine.evalQuiet(F.subst(difference, x, value));
        if (at.isZero() || at.isNumericFunction(true)
            && engine.evalQuiet(F.PossibleZeroQ(at)).isTrue()) {
          return value;
        }
        break;
      }
    }
    return null;
  }

  private List<Zero> zeros() {
    region = region();
    final double width = region.x1() - region.x0();
    final double height = region.y1() - region.y0();
    final List<Zero> found = new ArrayList<>();
    if (width < 0.0 || height < 0.0) {
      return found;
    }
    final Complex center = region.center();
    final double size = Math.max(width, height);
    scale = Math.max(center.norm() + size, 1.0e-3);
    if (size <= SAME * scale) {
      return null;
    }
    try {
      for (double margin = 0.03; margin < 0.2; margin += 0.027) {
        // the center is a little off, so that the first cuts don't meet the axes
        final double dx = 0.5 * width + margin * size;
        final double dy = 0.5 * height + margin * size;
        final double cx = center.getReal() + 1.234567e-3 * size;
        final double cy = center.getImaginary() + 0.987654e-3 * size;
        final Rectangle box = new Rectangle(cx - dx, cx + dx, cy - dy, cy + dy);
        final int count = count(box);
        if (count > MAX_ZEROS) {
          return null;
        }
        if (count >= 0) {
          found.clear();
          if (search(box, count, 0, found)) {
            return checked(found);
          }
        }
      }
    } catch (ArithmeticException ex) {
      Errors.rethrowsInterruptException(ex);
    }
    return null;
  }

  private Complex value(ComplexFunction f, Complex z) {
    evaluations++;
    if ((evaluations & 0xFFF) == 0) {
      engine.checkTimeLimit();
      if (evaluations > MAX_EVALUATIONS) {
        throw new ArithmeticException("too many function values");
      }
    }
    return f.value(z);
  }

  /** The number of zeros in the rectangle, or <code>-1</code> if one is too close to a side. */
  private int count(Rectangle r) {
    return count(derivatives.get(0), derivatives.get(1), r);
  }

  private int count(ComplexFunction f, ComplexFunction df, Rectangle r) {
    final Complex[] corners = {new Complex(r.x0(), r.y0()), new Complex(r.x1(), r.y0()),
        new Complex(r.x1(), r.y1()), new Complex(r.x0(), r.y1())};
    final int steps = 8;
    double total = 0.0;
    for (int k = 0; k < 4; k++) {
      final Complex a = corners[k];
      final Complex side = corners[(k + 1) % 4].subtract(a);
      Complex p = a;
      Complex fp = value(f, p);
      double gp = value(df, p).norm() / fp.norm();
      for (int s = 1; s <= steps; s++) {
        final Complex q = s == steps ? corners[(k + 1) % 4] : a.add(side.multiply(s / 8.0));
        final Complex fq = value(f, q);
        final double gq = value(df, q).norm() / fq.norm();
        final double change = argumentChange(f, df, p, fp, gp, q, fq, gq, 40);
        if (Double.isNaN(change)) {
          return -1;
        }
        total += change;
        p = q;
        fp = fq;
        gp = gq;
      }
    }
    final double turns = total / (2.0 * Math.PI);
    final double rounded = Math.rint(turns);
    return Math.abs(turns - rounded) < 0.1 && rounded >= 0.0 ? (int) rounded : -1;
  }

  /**
   * The change of the argument of <code>f</code> from <code>a</code> to <code>b</code>, or
   * <code>NaN</code> if the function almost vanishes in between. The step is halved until it is
   * short compared with <code>Abs(f/f')</code>: the argument turns by less than <code>1</code>
   * then, and no full turn is missed.
   *
   * @param ga the value of <code>Abs(f'/f)</code> at <code>a</code>
   * @param gb the value of <code>Abs(f'/f)</code> at <code>b</code>
   */
  private double argumentChange(ComplexFunction f, ComplexFunction df, Complex a, Complex fa,
      double ga, Complex b, Complex fb, double gb, int depth) {
    if (!Double.isFinite(ga) || !Double.isFinite(gb)) {
      return Double.NaN;
    }
    final Complex m = a.add(b).multiply(0.5);
    final Complex fm = value(f, m);
    final double gm = value(df, m).norm() / fm.norm();
    if (!Double.isFinite(gm)) {
      return Double.NaN;
    }
    if (Math.max(ga, Math.max(gm, gb)) * b.subtract(a).norm() <= 1.0) {
      return angle(fa, fm) + angle(fm, fb);
    }
    if (depth == 0) {
      return Double.NaN;
    }
    return argumentChange(f, df, a, fa, ga, m, fm, gm, depth - 1)
        + argumentChange(f, df, m, fm, gm, b, fb, gb, depth - 1);
  }

  /** The argument of <code>b/a</code>. */
  private static double angle(Complex a, Complex b) {
    final double na = a.norm();
    final double nb = b.norm();
    final double ar = a.getReal() / na;
    final double ai = a.getImaginary() / na;
    final double br = b.getReal() / nb;
    final double bi = b.getImaginary() / nb;
    return Math.atan2(bi * ar - br * ai, br * ar + bi * ai);
  }

  private boolean search(Rectangle r, int count, int depth, List<Zero> found) {
    if (count == 0 || !r.meets(region, 10.0 * SAME * scale)) {
      return true;
    }
    final Complex z = newton(r.center(), count);
    if (z != null && r.contains(z)) {
      if (count == 1) {
        found.add(new Zero(z, count));
        return true;
      }
      if (isMultipleZero(z, count) && addCluster(z, count, found)) {
        return true;
      }
    }
    if (depth >= MAX_DEPTH) {
      return false;
    }
    for (double position : CUTS) {
      final Rectangle[] parts = r.cut(position);
      final int first = count(parts[0]);
      if (first < 0 || first > count) {
        continue;
      }
      if (count(parts[1]) == count - first) {
        return search(parts[0], first, depth + 1, found)
            && search(parts[1], count - first, depth + 1, found);
      }
    }
    return false;
  }

  /**
   * Newton's method for a zero of the given multiplicity <code>m</code>, which is a simple zero of
   * the derivative of order <code>m-1</code>.
   */
  private Complex newton(Complex z, int multiplicity) {
    if (multiplicity > 8) {
      return null;
    }
    final ComplexFunction g = derivative(multiplicity - 1);
    final ComplexFunction dg = derivative(multiplicity);
    if (g == null || dg == null) {
      return null;
    }
    double last = Double.POSITIVE_INFINITY;
    for (int i = 0; i < 60; i++) {
      final Complex v = value(g, z);
      if (v.isZero()) {
        return z;
      }
      Complex slope = value(dg, z);
      if (!isFinite(slope)) {
        // PolyGamma has no value at a pole of Gamma, but the derivative is continuous there
        slope = value(dg, z.add(1.0e-7));
      }
      final Complex step = v.divide(slope);
      if (!isFinite(step)) {
        return null;
      }
      z = z.subtract(step);
      final double size = step.norm();
      // the steps stop to decrease at the rounding error
      if (size <= 1.0e-15 * Math.max(z.norm(), 1.0e-3 * scale)
          || size <= 1.0e-11 * scale && size >= last) {
        return z;
      }
      last = size;
    }
    return null;
  }

  /**
   * Add the only zeros near <code>z</code>, whose multiplicities have the sum <code>count</code>:
   * one multiple zero or two simple ones next to each other.
   *
   * @return <code>false</code> if they are other ones
   */
  private boolean addCluster(Complex z, int count, List<Zero> found) {
    final Apcomplex center = refine(toApcomplex(z), count);
    if (center == null) {
      return false;
    }
    boolean multiple = true;
    for (int k = count - 2; k >= 0 && multiple; k--) {
      multiple = vanishes(derivativeTerms.get(k), center, derivativeTerms.get(count));
    }
    if (multiple) {
      found.add(new Zero(z, count));
      return true;
    }
    if (count != 2) {
      return false;
    }
    final Apcomplex value = preciseValue(derivativeTerms.get(0), center);
    final Apcomplex curvature = preciseValue(derivativeTerms.get(2), center);
    if (value == null || curvature == null || ApfloatNumbers.isZero(curvature)) {
      return false;
    }
    // f(center+d) is f(center)+f''(center)*d^2/2 up to higher powers of d
    final Apcomplex distance =
        ApcomplexMath.sqrt(value.multiply(new Apfloat(-2L)).divide(curvature));
    final Apcomplex first = refine(center.subtract(distance), 1);
    final Apcomplex second = refine(center.add(distance), 1);
    if (first == null || second == null || ApcomplexMath.abs(second.subtract(first))
        .compareTo(ApcomplexMath.abs(distance)) < 0) {
      return false;
    }
    final Zero a = closeZero(first);
    final Zero b = closeZero(second);
    if (a.z().equals(b.z())) {
      return false;
    }
    found.add(a);
    found.add(b);
    return true;
  }

  private static Zero closeZero(Apcomplex z) {
    final boolean onAxis = ApfloatMath.abs(z.imag()).compareTo(PRECISE_ZERO) <= 0;
    final double im = onAxis ? 0.0 : z.imag().doubleValue();
    return new Zero(new Complex(z.real().doubleValue(), im), 1, onAxis, true);
  }

  private static Apcomplex toApcomplex(Complex z) {
    return new Apcomplex(new Apfloat(z.getReal(), PRECISE_DIGITS),
        new Apfloat(z.getImaginary(), PRECISE_DIGITS));
  }

  /**
   * The digits of the calculation near <code>z</code>: {@link #PRECISE_DIGITS}, and as many as
   * <code>n!</code> has if a <code>Gamma</code> has the argument <code>-n</code> there, since a
   * solution may be as close as <code>1/n!</code> to the pole.
   */
  private long digits(Apcomplex z) {
    double digits = 0.0;
    for (ComplexFunction argument : gammaArguments) {
      final Complex u = argument.value(new Complex(z.real().doubleValue(), z.imag().doubleValue()));
      if (u.getReal() < 0.0 && u.getReal() > -1.0e4) {
        digits += CombinatoricsUtils.factorialLog((int) Math.ceil(-u.getReal())) / Math.log(10.0);
      }
    }
    return PRECISE_DIGITS + (long) Math.ceil(digits);
  }

  /** The size of a number which counts as zero in a calculation with these digits. */
  private static Apfloat preciseZero(long digits) {
    return ApfloatMath.scale(PRECISE_ZERO.precision(digits), PRECISE_DIGITS - digits);
  }

  /** The value with {@link #digits(Apcomplex)}, or <code>null</code>. */
  private Apcomplex preciseValue(IExpr term, Apcomplex z) {
    return preciseValue(term, z, digits(z));
  }

  private Apcomplex preciseValue(IExpr term, Apcomplex z, long digits) {
    final IExpr number = z.imag().signum() == 0 ? F.num(z.real()) : F.complexNum(z);
    final int figures = engine.getSignificantFigures();
    try {
      final IExpr value = engine
          .withQuietMode(() -> engine.evalN(F.subst(term, x, number), digits));
      return value.isNumber() ? ((INumber) value).apcomplexValue().precision(digits)
          : null;
    } finally {
      // N(expr, digits) leaves its digits as the number of figures to display
      engine.setSignificantFigures(figures);
    }
  }

  /** The correct digits of a derivative, whose <code>PolyGamma</code> functions are slow. */
  private static final long SLOPE_DIGITS = 30L;

  /**
   * The value of a derivative with at least {@link #SLOPE_DIGITS}/2 correct digits.
   * <code>PolyGamma</code> has no value at a pole of <code>Gamma</code>, but the derivative is
   * continuous there.
   */
  private Apcomplex preciseDerivative(IExpr term, Apcomplex z) {
    final long digits = digits(z) - PRECISE_DIGITS + SLOPE_DIGITS;
    final Apcomplex rounded =
        new Apcomplex(z.real().precision(digits), z.imag().precision(digits));
    final Apcomplex value = preciseValue(term, rounded, digits);
    return value != null ? value
        : preciseValue(term,
            rounded.add(ApfloatMath.scale(new Apfloat(1L, digits), -SLOPE_DIGITS / 2)), digits);
  }

  /** Whether <code>term</code> is 0 at <code>z</code>, compared with the size of another one. */
  private boolean vanishes(IExpr term, Apcomplex z, IExpr other) {
    final Apcomplex value = preciseValue(term, z);
    if (value != null && ApfloatNumbers.isZero(value)) {
      return true;
    }
    final Apcomplex size = preciseDerivative(other, z);
    if (value == null || size == null) {
      return false;
    }
    final Apfloat nothing = ApfloatMath.max(ApcomplexMath.abs(size), Apfloat.ONE)
        .multiply(preciseZero(digits(z)));
    return ApcomplexMath.abs(value).compareTo(nothing) <= 0;
  }

  /**
   * Newton's method with {@link #digits(Apcomplex)} for a zero of the given multiplicity, see
   * {@link #newton(Complex, int)}.
   */
  private Apcomplex refine(Apcomplex z, int multiplicity) {
    if (derivative(multiplicity) == null) {
      return null;
    }
    final IExpr g = derivativeTerms.get(multiplicity - 1);
    final IExpr dg = derivativeTerms.get(multiplicity);
    final long digits = digits(z);
    z = new Apcomplex(z.real().precision(digits), z.imag().precision(digits));
    final Apfloat size =
        ApfloatMath.max(ApcomplexMath.abs(z), new Apfloat(1.0e-3 * scale, digits));
    final Apfloat small = ApfloatMath.scale(size, 20L - digits);
    Apcomplex slope = null;
    Apfloat last = size;
    for (int i = 0; i < 40; i++) {
      engine.checkTimeLimit();
      final Apcomplex value = preciseValue(g, z);
      if (value == null) {
        return null;
      }
      if (ApfloatNumbers.isZero(value)) {
        return z;
      }
      if (slope == null) {
        slope = preciseDerivative(dg, z);
        if (slope == null || ApfloatNumbers.isZero(slope)) {
          return null;
        }
      }
      final Apcomplex step = value.divide(new Apcomplex(slope.real().precision(digits),
          slope.imag().precision(digits)));
      final Apfloat length = ApcomplexMath.abs(step);
      if (length.compareTo(ApfloatMath.scale(last, -8L)) > 0) {
        // too far from the solution for the same slope again
        slope = null;
      }
      last = length;
      z = z.subtract(step).precision(digits);
      if (length.compareTo(small) <= 0) {
        return z;
      }
    }
    return null;
  }

  /**
   * Whether a small square around <code>z</code> has the given number of zeros, which are the same
   * one or next to each other.
   */
  private boolean isMultipleZero(Complex z, int multiplicity) {
    // the values on the square have to stay well above the rounding error
    final double h = scale * Math.pow(10.0, -12.0 / multiplicity);
    final ComplexFunction f = derivatives.get(0);
    // the zeros are close together in the square, if the value at its center is a small one
    if (!(value(f, z).norm() <= 1.0e-2 * value(f, z.add(new Complex(h, h))).norm())) {
      return false;
    }
    for (int k = 0; k < 4; k++) {
      // c*w^m at the distance w: a square with separate zeros may have the same number of them
      final Complex w = new Complex((k & 1) == 0 ? h : -h, (k & 2) == 0 ? h : -h);
      final Complex corner = z.add(w);
      final Complex order =
          value(derivatives.get(1), corner).divide(value(f, corner)).multiply(w);
      if (!(order.subtract(multiplicity).norm() <= 0.25 * multiplicity)) {
        return false;
      }
    }
    return count(square(z, h)) == multiplicity;
  }

  private static Rectangle square(Complex z, double h) {
    return new Rectangle(z.getReal() - h, z.getReal() + h, z.getImaginary() - h,
        z.getImaginary() + h);
  }

  /** Remove the poles and the rounding errors of the real solutions, and sort the solutions. */
  private List<Zero> checked(List<Zero> found) {
    final boolean symmetric = isConjugateSymmetric();
    final List<Zero> result = new ArrayList<>(found.size());
    for (Zero zero : found) {
      Complex z = zero.z();
      final int multiplicity = zero.multiplicity();
      boolean onAxis = zero.onAxis();
      if (symmetric && !zero.close() && Math.abs(z.getImaginary()) <= 1.0e-7 * scale) {
        // the only zero in a square which is symmetric to the real axis is real
        final Complex nearest = new Complex(z.getReal(), 0.0);
        final double h = Math.max(4.0 * Math.abs(z.getImaginary()),
            scale * Math.pow(10.0, -12.0 / (multiplicity + 1)));
        if (count(square(nearest, h)) == multiplicity) {
          final Complex better = newton(nearest, multiplicity);
          z = better != null && isSame(better, nearest) ? new Complex(better.getReal(), 0.0)
              : nearest;
          onAxis = true;
        } else if (real) {
          return null;
        }
      }
      if (real && (!symmetric || z.getImaginary() != 0.0)) {
        if (!symmetric) {
          return null;
        }
        continue;
      }
      if (denominator != null && denominator.value(z).norm() <= 1.0e-8) {
        // the quotient has no value at the common zeros of the numerator and the denominator
        final Apcomplex precise = refine(toApcomplex(z), multiplicity);
        if (precise == null) {
          return null;
        }
        if (vanishes(denominatorTerm, precise, derivativeTerms.get(multiplicity))) {
          continue;
        }
      }
      if (Math.abs(z.getReal()) <= 1.0e-14 * z.norm()) {
        z = new Complex(0.0, z.getImaginary());
      }
      if (!zero.close() && z.norm() <= 1.0e-14 * scale
          && value(derivatives.get(0), Complex.ZERO).norm() == 0.0) {
        // the rounding error of the solution 0
        z = Complex.ZERO;
      }
      result.add(new Zero(z, multiplicity, onAxis, zero.close()));
    }
    if (symmetric) {
      mirror(result);
    }
    sort(result);
    return result;
  }

  /** Sort by the real part and, if these are the same ones, by the imaginary part. */
  private void sort(List<Zero> zeros) {
    sort(zeros, Zero::z, SAME * scale);
  }

  /**
   * Sort by the real part of the <code>number</code> of each element. The ones whose real parts
   * follow each other within the <code>tolerance</code> are sorted by the imaginary part. To
   * compare two elements with the tolerance would be no transitive order.
   */
  static <T> void sort(List<T> list, Function<T, Complex> number, double tolerance) {
    list.sort(Comparator.comparingDouble(x -> number.apply(x).getReal()));
    int first = 0;
    for (int i = 1; i <= list.size(); i++) {
      if (i == list.size() || number.apply(list.get(i)).getReal()
          - number.apply(list.get(i - 1)).getReal() > tolerance) {
        list.subList(first, i)
            .sort(Comparator.comparingDouble(x -> number.apply(x).getImaginary()));
        first = i;
      }
    }
  }

  /** Give the solutions below the real axis the digits of the conjugate ones above it. */
  private void mirror(List<Zero> zeros) {
    for (int i = 0; i < zeros.size(); i++) {
      final Zero zero = zeros.get(i);
      if (zero.z().getImaginary() < 0.0) {
        for (Zero other : zeros) {
          if (other.z().getImaginary() > 0.0 && isSame(other.z().conjugate(), zero.z())) {
            zeros.set(i, new Zero(other.z().conjugate(), zero.multiplicity(), false,
                zero.close()));
            break;
          }
        }
      }
    }
  }

  /** Whether the numerator is real for real numbers. */
  private boolean isConjugateSymmetric() {
    final ComplexFunction f = derivatives.get(0);
    final double[][] points = {{0.31, 0.47}, {-0.72, 0.29}, {0.58, -0.83}};
    for (double[] p : points) {
      final Complex a = f.value(new Complex(p[0], p[1]));
      final Complex b = f.value(new Complex(p[0], -p[1])).conjugate();
      if (!(a.subtract(b).norm() <= 1.0e-12 * Math.max(a.norm(), 1.0e-3))) {
        return false;
      }
    }
    return true;
  }
}
