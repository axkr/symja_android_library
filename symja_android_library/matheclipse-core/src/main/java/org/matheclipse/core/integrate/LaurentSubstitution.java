package org.matheclipse.core.integrate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISymbol;
import edu.jas.arith.BigRational;
import edu.jas.poly.AlgebraicNumber;
import edu.jas.poly.AlgebraicNumberRing;
import edu.jas.poly.ExpVector;
import edu.jas.poly.GenPolynomial;
import edu.jas.poly.GenPolynomialRing;
import edu.jas.poly.Monomial;
import edu.jas.poly.PolyUtil;
import edu.jas.structure.GcdRingElem;
import edu.jas.structure.NotInvertibleException;
import edu.jas.structure.RingFactory;
import edu.jas.ufd.FactorAbstract;
import edu.jas.ufd.FactorFactory;
import edu.jas.ufd.GCDFactory;
import edu.jas.ufd.GreatestCommonDivisorAbstract;
import edu.jas.ufd.Quotient;
import edu.jas.ufd.QuotientRing;
import edu.jas.ufd.SquarefreeFactory;

/**
 * Integrals of a rational function <code>f(x)</code> times a root <code>r(x)^(n/m)</code> of a
 * polynomial by a substitution with a Laurent polynomial:
 *
 * <pre>
 * f(x)*r(x)^(n/m) dx = A(u)*Q(u)^(n/m) du,   u = S(z)/z^k
 * </pre>
 *
 * Here <code>Q</code> has the degree 1 or 2, <code>S</code> is a polynomial with
 * <code>S(0) != 0</code> and <code>z</code> is <code>x</code> or a quotient of linear functions of
 * <code>x</code>. An example is <code>(x^2-1)/((x^2+1)*Sqrt(x^4+1))</code> with
 * <code>u = x^2+1/x^2</code>. The rules have elliptic integrals for such an integrand, or no
 * answer, although it has an elementary antiderivative.
 *
 * <p>
 * Nothing is searched for (see S. Blake, <a href="https://arxiv.org/abs/2004.04910">A Simple Method
 * for Computing Some Pseudo-Elliptic Integrals in Terms of Elementary Functions</a>):
 * <ol>
 * <li>The orders of the integrand at <code>z = 0</code> and <code>z = Infinity</code> determine the
 * orders <code>k</code> and <code>l</code> of the poles of <code>u</code> there, because
 * <code>(order(0)+1) : (order(Infinity)+1) == k : l</code>. If both orders are <code>-1</code>, two
 * residues give the quotient. Most integrands without such a substitution end here.</li>
 * <li>For a linear <code>Q</code> the substitution is <code>u = r/z^(m*w)</code>. For a quadratic
 * one <code>r = c*(S^2-delta*z^(2*k))</code>, so that <code>S</code> is the polynomial part of the
 * square root of <code>r</code>.</li>
 * <li><code>g = z^(w*n)*f/u'</code> has to be a function <code>A(u)</code>. Modulo
 * <code>S(z)-U*z^k</code>, the minimal polynomial of <code>z</code> over the field of the rational
 * functions of <code>U</code>, the numerator and the denominator of <code>g</code> are then
 * proportional, with the factor <code>A(U)</code>.</li>
 * <li>The integral over <code>u</code> is one of a rational function, or one of a rational function
 * and the square root of a quadratic without a linear term.</li>
 * <li>The new variable <code>z</code> has its zero and its pole in rational zeros and poles of the
 * integrand and in a few other points.</li>
 * </ol>
 *
 * <p>
 * The root stays <code>v = r^(1/m)/z^w</code> with the root of the integrand itself. It is never
 * replaced by <code>Q(u)^(1/m)</code>, which may be another branch, so the antiderivative holds
 * wherever the integrand is defined. An integrand without an answer has no substitution of this
 * form, but may have an elementary antiderivative.
 *
 * @param <C> the type of the coefficients: rational numbers, rational functions of parameters, or
 *        numbers <code>a+b*Sqrt(d)</code>
 */
public final class LaurentSubstitution<C extends GcdRingElem<C>> {

  /** the largest index of the root */
  private static final int MAX_INDEX = 24;

  /** the largest degree of a polynomial in the integrand */
  private static final int MAX_DEGREE = 200;

  /**
   * at most this many zeros and poles of the integrand are zeros or poles of the new variable
   * <code>z</code>
   */
  private static final int MAX_CENTERS = 5;

  /**
   * the largest degree of the denominator of a rational function whose logarithms and arctangents
   * are written out if it has roots in radicals
   */
  private static final int MAX_WRITTEN_OUT = 16;

  /** the digits of the roots in a sum over the roots of a polynomial for the check of an answer */
  private static final int CHECK_DIGITS = 60;

  /** the largest degree of a polynomial which is factored to write it shorter */
  private static final int MAX_FACTORED_DEGREE = 40;

  /** The field of the constants. */
  private abstract static class Field<C extends GcdRingElem<C>> {
    /** The ring of the constants. */
    abstract RingFactory<C> ring();

    /** The value of an atom or a root which is free of the variable, or <code>null</code>. */
    abstract C atom(IExpr expr);

    abstract IExpr toExpr(C c);

    /** The element as a rational number, or <code>null</code> if it isn't one. */
    abstract BigRational rational(C c);

    /** The expression with rational numbers for the parameters. */
    IExpr specialize(IExpr expr) {
      return expr;
    }

    final C rationalConstant(IRational value) {
      C numerator = ring().fromInteger(value.toBigNumerator());
      return numerator.divide(ring().fromInteger(value.toBigDenominator()));
    }
  }

  private static final class RationalNumbers extends Field<BigRational> {
    /** numbers without a simple relation between them */
    private static final BigRational[] VALUES =
        {new BigRational(17, 13), new BigRational(41, 19), new BigRational(97, 23)};

    /** the parameters which have one of the {@link #VALUES} */
    final List<IExpr> parameters;

    RationalNumbers(List<IExpr> parameters) {
      this.parameters = parameters;
    }

    @Override
    RingFactory<BigRational> ring() {
      return BigRational.ZERO;
    }

    @Override
    BigRational atom(IExpr expr) {
      int index = parameters.indexOf(expr);
      return index < 0 ? null : VALUES[index];
    }

    @Override
    IExpr toExpr(BigRational c) {
      return F.QQ(c.numerator(), c.denominator());
    }

    @Override
    BigRational rational(BigRational c) {
      return c;
    }
  }

  /** The rational functions of the parameters. */
  private static final class ParameterFunctions extends Field<Quotient<BigRational>> {
    final List<IExpr> parameters;
    final QuotientRing<BigRational> ring;

    ParameterFunctions(List<IExpr> parameters) {
      this.parameters = parameters;
      String[] names = new String[parameters.size()];
      for (int i = 0; i < names.length; i++) {
        names[i] = "p" + i;
      }
      this.ring = new QuotientRing<BigRational>(
          new GenPolynomialRing<BigRational>(BigRational.ZERO, names));
    }

    @Override
    RingFactory<Quotient<BigRational>> ring() {
      return ring;
    }

    @Override
    Quotient<BigRational> atom(IExpr expr) {
      int index = parameters.indexOf(expr);
      return index < 0 ? null
          : ring.create(ring.ring.valueOf(BigRational.ONE,
              ExpVector.create(parameters.size(), index, 1)));
    }

    @Override
    IExpr toExpr(Quotient<BigRational> c) {
      return F.Divide(toExpr(c.num), toExpr(c.den));
    }

    private IExpr toExpr(GenPolynomial<BigRational> p) {
      IASTAppendable sum = F.PlusAlloc(p.length() + 1);
      for (Monomial<BigRational> monomial : p) {
        IASTAppendable product = F.TimesAlloc(parameters.size() + 1);
        product.append(F.QQ(monomial.c.numerator(), monomial.c.denominator()));
        for (int i = 0; i < parameters.size(); i++) {
          product.append(F.Power(parameters.get(i), F.ZZ(monomial.e.getVal(i))));
        }
        sum.append(product);
      }
      return sum;
    }

    @Override
    BigRational rational(Quotient<BigRational> c) {
      return c.isConstant()
          ? c.num.leadingBaseCoefficient().divide(c.den.leadingBaseCoefficient())
          : null;
    }

    @Override
    IExpr specialize(IExpr expr) {
      IExpr result = expr;
      for (int i = 0; i < parameters.size(); i++) {
        result = F.subst(result, parameters.get(i), F.QQ(17 + 6 * i, 13));
      }
      return result;
    }
  }

  /** The numbers <code>a+b*Sqrt(d)</code>. */
  private static final class QuadraticNumbers extends Field<AlgebraicNumber<BigRational>> {
    final IExpr radicand;
    final AlgebraicNumberRing<BigRational> ring;

    QuadraticNumbers(IRational radicand) {
      this.radicand = radicand;
      GenPolynomialRing<BigRational> polynomials =
          new GenPolynomialRing<BigRational>(BigRational.ZERO, new String[] {"s"});
      GenPolynomial<BigRational> modul = polynomials.univariate(0, 2)
          .subtract(polynomials.getONE().multiply(quotient(
              radicand.toBigNumerator(), radicand.toBigDenominator())));
      this.ring = new AlgebraicNumberRing<BigRational>(modul, true);
    }

    @Override
    RingFactory<AlgebraicNumber<BigRational>> ring() {
      return ring;
    }

    @Override
    AlgebraicNumber<BigRational> atom(IExpr expr) {
      if (expr.isPower() && expr.base().equals(radicand) && expr.exponent().isFraction()) {
        IFraction exponent = (IFraction) expr.exponent();
        if (exponent.denominator().isNumEqualInteger(F.C2)) {
          int n = exponent.numerator().toIntDefault();
          if (F.isPresent(n) && Math.abs(n) < 100) {
            AlgebraicNumber<BigRational> power = ring.getONE();
            for (int i = 0; i < Math.abs(n); i++) {
              power = power.multiply(ring.getGenerator());
            }
            return n < 0 ? power.inverse() : power;
          }
        }
      }
      return null;
    }

    @Override
    IExpr toExpr(AlgebraicNumber<BigRational> c) {
      IASTAppendable sum = F.PlusAlloc(3);
      for (Monomial<BigRational> monomial : c.val) {
        sum.append(F.Times(F.QQ(monomial.c.numerator(), monomial.c.denominator()),
            F.Power(radicand, F.QQ(monomial.e.getVal(0), 2))));
      }
      return sum;
    }

    @Override
    BigRational rational(AlgebraicNumber<BigRational> c) {
      return c.val.isConstant() ? c.val.leadingBaseCoefficient() : null;
    }
  }

  /**
   * One summand <code>constant*f*(factor*root)^n</code> of the integrand with
   * <code>(factor*root)^m == r</code>.
   */
  private static final class Component<C extends GcdRingElem<C>> {
    final Quotient<C> f;
    final GenPolynomial<C> r;
    final int n;
    final int m;
    final IExpr root;
    final Quotient<C> factor;
    final IExpr constant;

    Component(Quotient<C> f, GenPolynomial<C> r, int n, int m, IExpr root, Quotient<C> factor,
        IExpr constant) {
      this.f = f;
      this.r = r;
      this.n = n;
      this.m = m;
      this.root = root;
      this.factor = factor;
      this.constant = constant;
    }

    int size() {
      return (int) (f.num.degree() + f.den.degree());
    }
  }

  /** The new variable <code>z</code> with <code>x == (a*z+b)/(c*z+d)</code>. */
  private static final class Frame<C extends GcdRingElem<C>> {
    final C a;
    final C b;
    final C c;
    final C d;
    /** whether <code>u</code> may be a polynomial in <code>z</code> */
    final boolean polynomial;
    /** whether <code>u</code> may have a pole at <code>z == 0</code> */
    final boolean laurent;

    Frame(C a, C b, C c, C d, boolean polynomial, boolean laurent) {
      this.a = a;
      this.b = b;
      this.c = c;
      this.d = d;
      this.polynomial = polynomial;
      this.laurent = laurent;
    }
  }

  /**
   * The substitution <code>u = s/z^k</code> with <code>v^m == u</code> for the degree 1 and
   * <code>v^m == c*(u^2-delta)</code> for the degree 2, where <code>v</code> is the root divided by
   * <code>z^w</code>.
   */
  private static final class Substitution<C extends GcdRingElem<C>> {
    final int degree;
    final int k;
    final int w;
    final GenPolynomial<C> s;
    final C c;
    final C delta;

    Substitution(int degree, int k, int w, GenPolynomial<C> s, C c, C delta) {
      this.degree = degree;
      this.k = k;
      this.w = w;
      this.s = s;
      this.c = c;
      this.delta = delta;
    }
  }

  private final Field<C> field;
  private final RingFactory<C> cfac;
  private final GenPolynomialRing<C> ring;
  private final QuotientRing<C> functions;
  private final IExpr x;
  private final EvalEngine engine;
  /** whether to stop at a substitution and return {@link F#C1} for the integral */
  private final boolean onlySearch;

  private LaurentSubstitution(Field<C> field, IExpr x, boolean onlySearch, EvalEngine engine) {
    this.field = field;
    this.onlySearch = onlySearch;
    this.cfac = field.ring();
    this.ring = new GenPolynomialRing<C>(cfac, new String[] {"z"});
    this.functions = new QuotientRing<C>(ring);
    this.x = x;
    this.engine = engine;
  }

  /**
   * The antiderivative of <code>integrand</code>, or {@link F#NIL} if no substitution of this form
   * was found for it.
   *
   * @param onlyNew decline the square root of a quadratic and <code>x^k*(a+b*x^n)^p</code>, for
   *        which there are other methods
   */
  public static @AllowNIL IExpr integrate(IExpr integrand, IExpr x, boolean onlyNew,
      EvalEngine engine) {
    if (!Config.INTEGRATE_ALGORITHM_LAURENT_SUBSTITUTION || !x.isVariable()) {
      return F.NIL;
    }
    Radicals radicals = new Radicals(x);
    if (!radicals.collect(integrand) || radicals.radicand == null) {
      return F.NIL;
    }
    try {
      if (radicals.squareRoot != null) {
        return radicals.parameters.isEmpty()
            ? new LaurentSubstitution<AlgebraicNumber<BigRational>>(
                new QuadraticNumbers(radicals.squareRoot), x, false, engine).integrate(integrand,
                    radicals, onlyNew)
            : F.NIL;
      }
      if (!radicals.parameters.isEmpty()) {
        // The coefficients may get thousands of terms in the parameters. A substitution is one for
        // numbers in place of the parameters as well, so look for that first.
        if (new LaurentSubstitution<BigRational>(new RationalNumbers(radicals.parameters), x, true,
            engine).integrate(integrand, radicals, onlyNew).isNIL()) {
          return F.NIL;
        }
        return new LaurentSubstitution<Quotient<BigRational>>(
            new ParameterFunctions(radicals.parameters), x, false, engine).integrate(integrand, radicals,
                onlyNew);
      }
      return new LaurentSubstitution<BigRational>(new RationalNumbers(List.of()), x, false, engine)
          .integrate(integrand, radicals, onlyNew);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    }
  }

  /** The one radicand with the variable in it, and the constants of the integrand. */
  private static final class Radicals {
    final IExpr x;
    IExpr radicand = null;
    int index = 1;
    IRational squareRoot = null;
    final List<IExpr> parameters = new ArrayList<>();

    Radicals(IExpr x) {
      this.x = x;
    }

    /**
     * @return <code>false</code> if the integrand isn't built from rational functions and one root
     */
    boolean collect(IExpr expr) {
      if (expr.isRational() || expr.equals(x)) {
        return true;
      }
      if (expr.isVariable()) {
        if (!parameters.contains(expr)) {
          parameters.add(expr);
        }
        return parameters.size() <= 3;
      }
      if (expr.isPlus() || expr.isTimes()) {
        return ((IAST) expr).forAll(this::collect);
      }
      if (!expr.isPower()) {
        return false;
      }
      IExpr base = expr.base();
      if (expr.exponent().isInteger()) {
        return collect(base);
      }
      if (!expr.exponent().isFraction()) {
        return false;
      }
      IFraction exponent = (IFraction) expr.exponent();
      if (base.isFree(x, true)) {
        if (!base.isRational() || !exponent.denominator().isNumEqualInteger(F.C2)
            || (squareRoot != null && !squareRoot.equals(base))) {
          return false;
        }
        squareRoot = (IRational) base;
        return true;
      }
      if (radicand == null) {
        radicand = base;
        if (!base.isRationalFunctionShape(
            part -> part.isRational() || part.equals(x) || part.isVariable() || isSquareRoot(part))
            || !collect(base)) {
          return false;
        }
      } else if (!radicand.equals(base)) {
        return false;
      }
      int denominator = exponent.denominator().toIntDefault();
      if (denominator < 2 || denominator > MAX_INDEX) {
        return false;
      }
      index = F.ZZ(index).lcm(F.ZZ(denominator)).toIntDefault();
      return index > 1 && index <= MAX_INDEX;
    }

    private static boolean isSquareRoot(IExpr expr) {
      return expr.isPower() && expr.base().isRational() && expr.exponent().isFraction();
    }
  }

  private @AllowNIL IExpr integrate(IExpr integrand, Radicals radicals, boolean onlyNew) {
    final int index = radicals.index;
    Quotient<C> radicand = toFunction(radicals.radicand);
    if (radicand == null || radicand.isConstant()) {
      return F.NIL;
    }
    // the integrand as c_0 + c_1*y + ... with y^index == radicand
    GenPolynomialRing<Quotient<C>> inRoot =
        new GenPolynomialRing<Quotient<C>>(functions, new String[] {"y"});
    AlgebraicNumberRing<Quotient<C>> algebraic = new AlgebraicNumberRing<Quotient<C>>(
        inRoot.univariate(0, index).subtract(inRoot.valueOf(radicand)));
    final AlgebraicNumber<Quotient<C>> element;
    try {
      element = toAlgebraic(integrand, radicals.radicand, index, algebraic);
    } catch (NotInvertibleException nie) {
      return F.NIL;
    }
    if (element == null || element.isZERO()) {
      return F.NIL;
    }
    IASTAppendable sum = F.PlusAlloc(index + 1);
    boolean hasRoot = false;
    for (Monomial<Quotient<C>> monomial : element.val) {
      engine.checkTimeLimit();
      int j = (int) monomial.e.getVal(0);
      if (j == 0) {
        continue;
      }
      hasRoot = true;
      Component<C>[] components =
          normalize(monomial.c, j, index, radicand, radicals.radicand);
      if (components == null || (onlyNew && hasOtherMethod(components))) {
        return F.NIL;
      }
      IExpr part = F.NIL;
      for (Component<C> component : components) {
        part = integrate(component);
        if (part.isPresent()) {
          break;
        }
      }
      if (part.isNIL()) {
        return F.NIL;
      }
      sum.append(part);
    }
    if (!hasRoot) {
      return F.NIL;
    }
    if (onlySearch) {
      return F.C1;
    }
    Quotient<C> rational = element.val.trailingBaseCoefficient();
    if (!rational.isZERO()) {
      IExpr part = integrateRational(rational, x, 1);
      if (part.isNIL()) {
        return F.NIL;
      }
      sum.append(part);
    }
    IExpr result = engine.evaluate(sum);
    return result.isFreeAST(S.Integrate) && result.isSpecialsFree()
        && AntiderivativeCheck.agreesOffTheRealLine(withNumericRoots(field.specialize(result)),
            field.specialize(integrand), x, 4, engine) ? result : F.NIL;
  }

  /** The sums over the roots of polynomials with numbers for the roots. */
  private IExpr withNumericRoots(IExpr expr) {
    return expr.isFreeAST(S.RootSum) ? expr : F.subst(expr, part -> {
      if (!part.isAST(S.RootSum, 3) || !part.first().isAST(S.Function, 2)
          || !part.second().isAST(S.Function, 2)) {
        return F.NIL;
      }
      final ISymbol root = F.Dummy("ls$a");
      final int degree = engine.evaluate(F.Exponent(
          F.subst(part.first().first(), F.Slot1, root), root)).toIntDefault();
      IASTAppendable sum = F.PlusAlloc(Math.max(degree, 1));
      for (int i = 1; i <= degree; i++) {
        IExpr value = engine.evalQuiet(F.N(F.binaryAST2(S.Root, part.first(), F.ZZ(i)),
            F.ZZ(CHECK_DIGITS)));
        if (!value.isInexactNumber()) {
          return F.NIL;
        }
        sum.append(F.subst(part.second().first(), F.Slot1, value));
      }
      return sum;
    });
  }

  // ---- expressions and polynomials ------------------------------------------------------------

  private C constant(IExpr expr) {
    return expr.isRational() ? field.rationalConstant((IRational) expr) : field.atom(expr);
  }

  /** A rational function of <code>x</code>, or <code>null</code>. */
  private Quotient<C> toFunction(IExpr expr) {
    engine.checkTimeLimit();
    if (expr.equals(x)) {
      return functions.create(ring.univariate(0));
    }
    C value = constant(expr);
    if (value != null) {
      return functions.create(ring.valueOf(value));
    }
    if (expr.isPlus() || expr.isTimes()) {
      Quotient<C> result = null;
      for (IExpr arg : (IAST) expr) {
        Quotient<C> next = toFunction(arg);
        if (next == null) {
          return null;
        }
        result = result == null ? next : expr.isPlus() ? result.sum(next) : result.multiply(next);
        if (isLarge(result)) {
          return null;
        }
      }
      return result;
    }
    if (expr.isPower() && expr.exponent().isInteger()) {
      Quotient<C> base = toFunction(expr.base());
      int n = expr.exponent().toIntDefault();
      if (base == null || F.isNotPresent(n) || (n < 0 && base.isZERO())
          || Math.max(base.num.degree(), base.den.degree()) * Math.abs((long) n) > MAX_DEGREE
          || Math.abs((long) n) > MAX_DEGREE) {
        return null;
      }
      return power(base, n);
    }
    return null;
  }

  private boolean isLarge(Quotient<C> f) {
    return f.num.degree() > MAX_DEGREE || f.den.degree() > MAX_DEGREE;
  }

  private Quotient<C> power(Quotient<C> base, int n) {
    Quotient<C> result = functions.create(base.num.power(Math.abs(n)), base.den.power(Math.abs(n)));
    return n < 0 ? result.inverse() : result;
  }

  private AlgebraicNumber<Quotient<C>> toAlgebraic(IExpr expr, IExpr radicand, int index,
      AlgebraicNumberRing<Quotient<C>> algebraic) {
    engine.checkTimeLimit();
    if (expr.isPower() && expr.exponent().isFraction() && expr.base().equals(radicand)) {
      int n = ((IFraction) expr.exponent()).multiply(F.ZZ(index)).toIntDefault();
      if (F.isNotPresent(n) || Math.abs(n) > MAX_DEGREE) {
        return null;
      }
      Quotient<C> base = algebraic.modul.trailingBaseCoefficient().negate();
      int whole = Math.floorDiv(n, index);
      if (Math.max(base.num.degree(), base.den.degree()) * Math.abs((long) whole) > MAX_DEGREE) {
        return null;
      }
      return new AlgebraicNumber<Quotient<C>>(algebraic,
          algebraic.ring.univariate(0, Math.floorMod(n, index)).multiply(power(base, whole)));
    }
    if (expr.isFree(e -> e.isPower() && e.exponent().isFraction() && e.base().equals(radicand),
        false)) {
      Quotient<C> function = toFunction(expr);
      return function == null ? null
          : new AlgebraicNumber<Quotient<C>>(algebraic, algebraic.ring.valueOf(function));
    }
    if (expr.isPlus() || expr.isTimes()) {
      AlgebraicNumber<Quotient<C>> result = null;
      for (IExpr arg : (IAST) expr) {
        AlgebraicNumber<Quotient<C>> next = toAlgebraic(arg, radicand, index, algebraic);
        if (next == null) {
          return null;
        }
        result = result == null ? next : expr.isPlus() ? result.sum(next) : result.multiply(next);
        for (Monomial<Quotient<C>> monomial : result.val) {
          if (isLarge(monomial.c)) {
            return null;
          }
        }
      }
      return result;
    }
    if (expr.isPower() && expr.exponent().isInteger()) {
      int n = expr.exponent().toIntDefault();
      if (F.isNotPresent(n) || Math.abs(n) > 8) {
        return null;
      }
      AlgebraicNumber<Quotient<C>> base = toAlgebraic(expr.base(), radicand, index, algebraic);
      if (base == null) {
        return null;
      }
      AlgebraicNumber<Quotient<C>> result = algebraic.getONE();
      for (int i = 0; i < Math.abs(n); i++) {
        result = result.multiply(base);
      }
      return n < 0 ? result.inverse() : result;
    }
    return null;
  }

  private IExpr toExpr(C c) {
    return engine.evaluate(field.toExpr(c));
  }

  private IExpr toExpr(GenPolynomial<C> p, IExpr variable) {
    IASTAppendable sum = F.PlusAlloc(p.length() + 1);
    for (Monomial<C> monomial : p) {
      sum.append(F.Times(field.toExpr(monomial.c), F.Power(variable, F.ZZ(monomial.e.getVal(0)))));
    }
    return engine.evaluate(sum);
  }

  private C coefficient(GenPolynomial<C> p, int exponent) {
    return p.coefficient(ExpVector.create(1, 0, exponent));
  }

  private GenPolynomial<C> monomial(C c, int exponent) {
    return ring.valueOf(c, ExpVector.create(1, 0, exponent));
  }

  /** The smallest exponent of a polynomial which isn't 0. */
  private static <C extends GcdRingElem<C>> int lowDegree(GenPolynomial<C> p) {
    return (int) p.trailingExpVector().getVal(0);
  }

  private GenPolynomial<C> shift(GenPolynomial<C> p, int exponent) {
    if (exponent >= 0) {
      return p.multiply(ExpVector.create(1, 0, exponent));
    }
    return p.divide(ring.univariate(0, -exponent));
  }

  private C[] coefficients(GenPolynomial<C> p, int degree) {
    @SuppressWarnings("unchecked")
    C[] result = (C[]) new GcdRingElem[degree + 1];
    for (int i = 0; i <= degree; i++) {
      result[i] = coefficient(p, i);
    }
    return result;
  }

  // ---- the integrand --------------------------------------------------------------------------

  /**
   * Write <code>c*radicand^(j/index)</code> with the root of a polynomial without factors to the
   * power <code>m</code> or more.
   *
   * @return the forms to try one after the other, or <code>null</code> if the root is no root of a
   *         squarefree polynomial
   */
  @SuppressWarnings("unchecked")
  private Component<C>[] normalize(Quotient<C> c, int j, int index, Quotient<C> radicand,
      IExpr radicandExpr) {
    int g = F.ZZ(j).gcd(F.ZZ(index)).toIntDefault();
    final int m = index / g;
    int n = j / g;
    IExpr root = F.Power(radicandExpr, F.QQ(1, m));
    // (p/q)^(1/m) is a root of p*q^(m-1) divided by q
    final Quotient<C> denominator = functions.create(radicand.den);
    final GenPolynomial<C> given = radicand.num.multiply(radicand.den.power(m - 1));
    if (given.degree() > MAX_DEGREE) {
      return null;
    }
    final Quotient<C> givenF = c.multiply(power(denominator, -n));

    SortedMap<GenPolynomial<C>, Long> squarefree =
        SquarefreeFactory.<C>getImplementation(cfac).squarefreeFactors(given);
    final C content = given.leadingBaseCoefficient();
    GenPolynomial<C> h = ring.getONE();
    GenPolynomial<C> reduced = ring.getONE();
    int common = 0;
    List<Map.Entry<GenPolynomial<C>, Integer>> rest = new ArrayList<>();
    for (Map.Entry<GenPolynomial<C>, Long> entry : squarefree.entrySet()) {
      if (entry.getKey().isConstant()) {
        continue;
      }
      GenPolynomial<C> factor = entry.getKey().monic();
      int e = entry.getValue().intValue();
      h = h.multiply(factor.power(e / m));
      int left = e % m;
      if (left > 0) {
        reduced = reduced.multiply(factor.power(left));
        common = F.ZZ(common).gcd(F.ZZ(left)).toIntDefault();
        rest.add(Map.entry(factor, left));
      }
    }
    if (rest.isEmpty()) {
      return null;
    }
    final Quotient<C> hf = functions.create(h);
    Quotient<C> f = givenF.multiply(power(hf, n));
    Quotient<C> factor = denominator.divide(hf);
    IExpr constant = F.C1;
    if (common > 1) {
      if (F.ZZ(common).gcd(F.ZZ(m)).toIntDefault() > 1) {
        return null;
      }
      // reduced == s^common, and a*common + b*m == 1: (root^a*s^b)^m == s up to a constant
      GenPolynomial<C> s = ring.getONE();
      for (Map.Entry<GenPolynomial<C>, Integer> entry : rest) {
        s = s.multiply(entry.getKey().power(entry.getValue() / common));
      }
      int a = 1;
      while ((a * common - 1) % m != 0) {
        a++;
      }
      int b = (1 - a * common) / m;
      constant = F.Power(toExpr(content), F.QQ(n, m));
      root = F.Times(F.Power(root, F.ZZ(a)), F.Power(toExpr(content), F.QQ(-a, m)));
      factor = power(factor, a).multiply(power(functions.create(s), b));
      reduced = s;
      n *= common;
    } else {
      reduced = reduced.multiply(content);
    }
    Component<C> result = new Component<C>(f, reduced, n, m, root, factor, constant);
    if (common == 1) {
      // f*r^(n/m) == (f*r)*r^((n-m)/m): the form of the smaller degree
      Component<C> other = new Component<C>(f.multiply(functions.create(reduced)), reduced, n - m,
          m, root, factor, constant);
      if (other.size() < result.size()) {
        result = other;
      }
    }
    if (common == 1 && !h.isConstant()) {
      return new Component[] {
          new Component<C>(givenF, given, n, m, root, denominator, F.C1), result};
    }
    return new Component[] {result};
  }

  /**
   * Whether this is the square root of a quadratic, or <code>x^k*(a+b*x^n)^p</code> written as
   * such.
   */
  private static <C extends GcdRingElem<C>> boolean hasOtherMethod(Component<C>[] components) {
    final Component<C> component = components[components.length - 1];
    return (component.m == 2 && component.r.degree() <= 2)
        || (components.length == 1 && component.f.num.length() == 1
            && component.f.den.length() == 1 && component.r.length() <= 2);
  }

  /**
   * The new variables which have their zero and pole in 0, 1, -1, Infinity, the center of the zeros
   * of the radicand, and rational zeros and poles of the integrand.
   */
  private List<Frame<C>> frames(Component<C> component) {
    final C zero = cfac.getZERO();
    final C one = cfac.getONE();
    List<C> centers = new ArrayList<>();
    centers.add(zero);
    FactorAbstract<C> factorizer = FactorFactory.<C>getImplementation(cfac);
    List<GenPolynomial<C>> polynomials =
        List.of(component.r, component.f.num, component.f.den);
    for (GenPolynomial<C> polynomial : polynomials) {
      if (polynomial.isConstant()) {
        continue;
      }
      for (GenPolynomial<C> factor : factorizer.baseFactors(polynomial).keySet()) {
        if (factor.degree() == 1 && centers.size() < (onlySearch ? 3 * MAX_CENTERS : MAX_CENTERS)) {
          C center = coefficient(factor, 0).negate().divide(coefficient(factor, 1));
          if (!centers.contains(center)) {
            centers.add(center);
          }
        }
      }
    }
    // points where the integrand may have neither a zero nor a pole: the center of the zeros of r,
    // and the fixed points of x -> 1/x
    final int degree = (int) component.r.degree();
    final List<C> others = field instanceof RationalNumbers //
        ? List.of(coefficient(component.r, degree - 1).negate().divide(
            component.r.leadingBaseCoefficient().multiply(cfac.fromInteger(degree))), one,
            one.negate())
        : List.of();
    for (C center : others) {
      if (!centers.contains(center)) {
        centers.add(center);
      }
    }
    List<Frame<C>> frames = new ArrayList<>();
    frames.add(new Frame<C>(one, zero, zero, one, true, true));
    frames.add(new Frame<C>(zero, one, one, zero, true, false));
    for (int i = 1; i < centers.size(); i++) {
      frames.add(new Frame<C>(one, centers.get(i), zero, one, false, true));
      frames.add(new Frame<C>(centers.get(i), one, one, zero, true, false));
    }
    for (int i = 0; i < centers.size(); i++) {
      for (int j = i + 1; j < centers.size(); j++) {
        // z == (x-c_i)/(x-c_j)
        frames.add(new Frame<C>(centers.get(j), centers.get(i).negate(), one, one.negate(), false,
            true));
      }
    }
    return frames;
  }

  /** <code>p((a*z+b)/(c*z+d))*(c*z+d)^degree(p)</code> */
  private GenPolynomial<C> compose(GenPolynomial<C> p, Frame<C> frame) {
    GenPolynomial<C> numerator = monomial(frame.a, 1).sum(ring.valueOf(frame.b));
    GenPolynomial<C> denominator = monomial(frame.c, 1).sum(ring.valueOf(frame.d));
    GenPolynomial<C> result = ring.getZERO();
    GenPolynomial<C> power = ring.getONE();
    for (int i = (int) p.degree(); i >= 0; i--) {
      result = result.multiply(numerator).sum(power.multiply(coefficient(p, i)));
      power = power.multiply(denominator);
    }
    return result;
  }

  private @AllowNIL IExpr integrate(Component<C> component) {
    for (Frame<C> frame : frames(component)) {
      engine.checkTimeLimit();
      IExpr result = integrate(component, frame);
      if (result.isPresent()) {
        return result;
      }
    }
    return F.NIL;
  }

  private @AllowNIL IExpr integrate(Component<C> component, Frame<C> frame) {
    final int n = component.n;
    final int m = component.m;
    final int degree = (int) component.r.degree();
    final Quotient<C> z = functions.create(ring.univariate(0));
    GenPolynomial<C> r = component.r;
    Quotient<C> f = component.f;
    Quotient<C> zOfX = z;
    Quotient<C> lambda = functions.getONE();
    if (!frame.c.isZERO()) {
      final int e = (degree + m - 1) / m;
      final Quotient<C> denominator =
          functions.create(monomial(frame.c, 1).sum(ring.valueOf(frame.d)));
      final C determinant = frame.a.multiply(frame.d).subtract(frame.b.multiply(frame.c));
      r = compose(component.r, frame).multiply(denominator.num.power(e * m - degree));
      f = functions.create(compose(component.f.num, frame), compose(component.f.den, frame))
          .multiply(power(denominator,
              (int) (component.f.den.degree() - component.f.num.degree()) - 2 - e * n))
          .multiply(determinant);
      final Quotient<C> back = functions
          .create(ring.valueOf(frame.a).subtract(monomial(frame.c, 1))).inverse();
      zOfX = functions.create(monomial(frame.d, 1).subtract(ring.valueOf(frame.b))).multiply(back);
      lambda = power(back.multiply(determinant), e);
    } else if (!frame.b.isZERO()) {
      r = compose(component.r, frame);
      f = functions.create(compose(component.f.num, frame), compose(component.f.den, frame));
      zOfX = functions.create(ring.univariate(0).subtract(ring.valueOf(frame.b)));
    }
    if (r.isConstant()) {
      return F.NIL;
    }
    for (Substitution<C> substitution : substitutions(f, r, n, m, frame)) {
      engine.checkTimeLimit();
      final GenPolynomial<C> s = substitution.s;
      final int k = substitution.k;
      // u' = (z*s'-k*s)/z^(k+1)
      GenPolynomial<C> derivative = k == 0 ? PolyUtil.<C>baseDerivative(s)
          : shift(PolyUtil.<C>baseDerivative(s), 1).subtract(s.multiply(cfac.fromInteger(k)));
      if (derivative.isZERO()) {
        continue;
      }
      Quotient<C> g = f.divide(functions.create(derivative))
          .multiply(power(z, substitution.w * n + (k == 0 ? 0 : k + 1)));
      Quotient<C> a = descend(g, s, k);
      if (a == null) {
        continue;
      }
      if (onlySearch) {
        return F.C1;
      }
      // the root in the new variable: v = root/z^w
      Quotient<C> v =
          component.factor.multiply(lambda).multiply(power(zOfX, -substitution.w));
      Quotient<C> u = functions.getZERO();
      for (int i = (int) s.degree(); i >= 0; i--) {
        u = u.multiply(zOfX).sum(functions.create(ring.valueOf(coefficient(s, i))));
      }
      u = u.multiply(power(zOfX, -k));
      IExpr result = m == 2 //
          ? integrateSquareRoot(a, substitution, n, new Root(component.root, v), u)
          : integrateRoot(a, substitution, n, m, new Root(component.root, v));
      if (result.isPresent()) {
        return F.Times(component.constant, result);
      }
    }
    return F.NIL;
  }

  // ---- the substitution -----------------------------------------------------------------------

  /** The substitutions which the orders of <code>f*r^(n/m) dz</code> allow. */
  private List<Substitution<C>> substitutions(Quotient<C> f, GenPolynomial<C> r, int n, int m,
      Frame<C> frame) {
    List<Substitution<C>> result = new ArrayList<>();
    final int degree = (int) r.degree();
    final int low = lowDegree(r);
    // the orders at 0 and Infinity plus 1, times m
    final int orderAtZero = m * (lowDegree(f.num) - lowDegree(f.den) + 1) + n * low;
    final int orderAtInfinity = m * (int) (f.den.degree() - f.num.degree() - 1) - n * degree;
    for (int q = 1; q <= 2; q++) {
      if (frame.polynomial && degree % q == 0 && degree / q >= 2) {
        // the degree of A is -(orderAtInfinity)/(degree/q) - 1 - q*n/m
        final int numerator = -orderAtInfinity * q - q * n * degree;
        if (numerator % (m * degree) == 0) {
          if (q == 1) {
            result.add(new Substitution<C>(1, 0, 0, r, cfac.getONE(), cfac.getZERO()));
          } else {
            C lc = r.leadingBaseCoefficient();
            GenPolynomial<C> monic = r.monic();
            GenPolynomial<C> s = squareRoot(monic);
            GenPolynomial<C> delta = s.multiply(s).subtract(monic);
            if (!delta.isZERO() && delta.isConstant()) {
              result.add(
                  new Substitution<C>(2, 0, 0, s, lc, delta.leadingBaseCoefficient()));
            }
          }
        }
      }
      if (frame.laurent && (degree - low) % q == 0 && (degree - low) / q >= 2) {
        final int d = (degree - low) / q;
        final int k = poleOrder(f, r, n, m, q, d, orderAtZero, orderAtInfinity);
        if (k >= 1 && k < d && (q * k + low) % m == 0) {
          final int w = (q * k + low) / m;
          final GenPolynomial<C> r0 = low == 0 ? r : shift(r, -low);
          if (q == 1) {
            result.add(new Substitution<C>(1, k, w, r0, cfac.getONE(), cfac.getZERO()));
          } else {
            addQuadratic(r0, k, d, w, result);
          }
        }
      }
    }
    return result;
  }

  /**
   * The order <code>k</code> of the pole of <code>u</code> at 0, where <code>d</code> is the sum of
   * the orders of the poles at 0 and Infinity.
   *
   * @return <code>-1</code> if there is none
   */
  private int poleOrder(Quotient<C> f, GenPolynomial<C> r, int n, int m, int q, int d,
      int orderAtZero, int orderAtInfinity) {
    final int total = orderAtZero + orderAtInfinity;
    if (total != 0) {
      // the degree -total/(m*d) - 1 - q*n/m of A has to be an integer
      return (total + q * n * d) % (m * d) == 0 && (d * orderAtZero) % total == 0
          ? d * orderAtZero / total
          : -1;
    }
    if (orderAtZero != 0 || m != 2 || q != 2) {
      return -1;
    }
    // two poles of order 1, with (k/l)^2 the quotient of the squares of the residues
    C atZero = coefficient(f.num, lowDegree(f.num)).divide(coefficient(f.den, lowDegree(f.den)));
    C atInfinity = f.num.leadingBaseCoefficient().divide(f.den.leadingBaseCoefficient());
    C quotient = atZero.divide(atInfinity);
    quotient = quotient.multiply(quotient);
    C ends = coefficient(r, lowDegree(r)).divide(r.leadingBaseCoefficient());
    quotient = n > 0 ? quotient.multiply(ends) : quotient.divide(ends);
    if (Math.abs(n) != 1) {
      return -1;
    }
    BigRational root = squareRoot(field.rational(quotient));
    if (root == null) {
      return -1;
    }
    BigRational k = new BigRational(d).multiply(root).divide(root.sum(BigRational.ONE));
    return k.denominator().equals(java.math.BigInteger.ONE) ? k.numerator().intValueExact() : -1;
  }

  private static BigRational quotient(java.math.BigInteger numerator,
      java.math.BigInteger denominator) {
    return new BigRational(new edu.jas.arith.BigInteger(numerator),
        new edu.jas.arith.BigInteger(denominator));
  }

  /** The positive rational square root, or <code>null</code>. */
  private static BigRational squareRoot(BigRational value) {
    if (value == null || value.signum() <= 0) {
      return null;
    }
    java.math.BigInteger[] numerator = value.numerator().sqrtAndRemainder();
    java.math.BigInteger[] denominator = value.denominator().sqrtAndRemainder();
    return numerator[1].signum() == 0 && denominator[1].signum() == 0
        ? quotient(numerator[0], denominator[0])
        : null;
  }

  /** The square root of a constant in the field of the constants, or <code>null</code>. */
  private C squareRootInField(C value) {
    BigRational rational = field.rational(value);
    if (rational != null) {
      BigRational root = squareRoot(rational);
      if (root != null) {
        return cfac.fromInteger(root.numerator()).divide(cfac.fromInteger(root.denominator()));
      }
      if (field instanceof RationalNumbers || field instanceof ParameterFunctions) {
        return null;
      }
    }
    GenPolynomial<C> square = ring.univariate(0, 2).subtract(ring.valueOf(value));
    for (GenPolynomial<C> factor : FactorFactory.<C>getImplementation(cfac).baseFactors(square)
        .keySet()) {
      if (factor.degree() == 1) {
        return coefficient(factor, 0).divide(coefficient(factor, 1));
      }
    }
    return null;
  }

  /**
   * The monic polynomial <code>s</code> of half the degree of the monic polynomial <code>p</code>
   * for which <code>p-s^2</code> has a smaller degree than <code>s</code>.
   */
  private GenPolynomial<C> squareRoot(GenPolynomial<C> p) {
    final int d = (int) p.degree() / 2;
    final C half = cfac.fromInteger(2).inverse();
    C[] c = coefficients(p, 2 * d);
    C[] s = coefficients(ring.getZERO(), d);
    s[d] = cfac.getONE();
    for (int i = 1; i <= d; i++) {
      C sum = c[2 * d - i];
      for (int a = 1; a < i; a++) {
        sum = sum.subtract(s[d - a].multiply(s[d - i + a]));
      }
      s[d - i] = sum.multiply(half);
    }
    GenPolynomial<C> result = ring.getZERO();
    for (int i = 0; i <= d; i++) {
      result = result.sum(monomial(s[i], i));
    }
    return result;
  }

  /** The coefficient if <code>p</code> is a monomial of the degree, <code>null</code> otherwise. */
  private C monomialCoefficient(GenPolynomial<C> p, int degree) {
    return p.length() == 1 && p.degree() == degree ? p.leadingBaseCoefficient() : null;
  }

  private GenPolynomial<C> reverse(GenPolynomial<C> p) {
    final int d = (int) p.degree();
    GenPolynomial<C> result = ring.getZERO();
    for (Monomial<C> monomial : p) {
      result = result.sum(monomial(monomial.c, d - (int) monomial.e.getVal(0)));
    }
    return result;
  }

  /**
   * Add the substitutions with <code>r == c*(s^2-delta*z^(2*k))</code>, where the degree of
   * <code>r</code> is <code>2*d</code>.
   */
  private void addQuadratic(GenPolynomial<C> r, int k, int d, int w,
      List<Substitution<C>> result) {
    final int l = d - k;
    if (k > l) {
      // the terms of s above z^k come last in the square root: take the one of the reversal
      C c = coefficient(r, 0);
      GenPolynomial<C> reversal = reverse(r).monic();
      GenPolynomial<C> s = squareRoot(reversal);
      C delta = monomialCoefficient(s.multiply(s).subtract(reversal), 2 * l);
      if (delta != null) {
        result.add(new Substitution<C>(2, k, w, reverse(s), c, delta));
      }
      return;
    }
    final C c = r.leadingBaseCoefficient();
    final GenPolynomial<C> monic = r.monic();
    GenPolynomial<C> s = squareRoot(monic);
    if (k < l) {
      C delta = monomialCoefficient(s.multiply(s).subtract(monic), 2 * k);
      if (delta != null) {
        result.add(new Substitution<C>(2, k, w, s, c, delta));
      }
      return;
    }
    // k == l: delta*z^d is a term in the middle of r, which the constant term of s has to leave
    final GenPolynomial<C> upper = s.subtract(ring.valueOf(coefficient(s, 0)));
    final GenPolynomial<C> rest = monic.subtract(upper.multiply(upper));
    List<C> constants = new ArrayList<>();
    for (int j = 1; j < d; j++) {
      C upperJ = coefficient(upper, j);
      if (!upperJ.isZERO()) {
        constants.add(
            coefficient(rest, j).divide(upperJ.multiply(cfac.fromInteger(2))));
        break;
      }
    }
    if (constants.isEmpty()) {
      C root = squareRootInField(coefficient(monic, 0));
      if (root != null) {
        constants.add(root);
        constants.add(root.negate());
      }
    }
    for (C constant : constants) {
      if (constant.isZERO()) {
        continue;
      }
      GenPolynomial<C> candidate = upper.sum(ring.valueOf(constant));
      C delta = monomialCoefficient(candidate.multiply(candidate).subtract(monic), d);
      if (delta != null) {
        result.add(new Substitution<C>(2, k, w, candidate, c, delta));
      }
    }
  }

  /**
   * The rational function <code>A</code> with <code>g(z) == A(s(z)/z^k)</code>, or
   * <code>null</code> if there is none.
   */
  private Quotient<C> descend(Quotient<C> g, GenPolynomial<C> s, int k) {
    final int d = (int) s.degree();
    final int degree = (int) Math.max(g.num.degree(), g.den.degree());
    if (d < 1 || g.isZERO() || degree % d != 0) {
      return null;
    }
    if (degree == 0) {
      return g;
    }
    GenPolynomial<C>[] numerator = remainder(g.num, s, k);
    GenPolynomial<C>[] denominator = remainder(g.den, s, k);
    int j = d - 1;
    while (j >= 0 && denominator[j].isZERO()) {
      j--;
    }
    if (j < 0) {
      return null;
    }
    for (int i = 0; i < d; i++) {
      if (i != j && !numerator[i].multiply(denominator[j])
          .equals(numerator[j].multiply(denominator[i]))) {
        return null;
      }
    }
    return numerator[j].isZERO() ? null : functions.create(numerator[j], denominator[j]);
  }

  /**
   * The coefficients of <code>z^0, z^1, ...</code> of <code>p</code> modulo
   * <code>s(z)-U*z^k</code>, polynomials in <code>U</code>.
   */
  private GenPolynomial<C>[] remainder(GenPolynomial<C> p, GenPolynomial<C> s, int k) {
    final int d = (int) s.degree();
    final C inverse = s.leadingBaseCoefficient().inverse();
    @SuppressWarnings("unchecked")
    GenPolynomial<C>[] lower = new GenPolynomial[d];
    @SuppressWarnings("unchecked")
    GenPolynomial<C>[] result = new GenPolynomial[d];
    for (int i = 0; i < d; i++) {
      lower[i] = ring.valueOf(coefficient(s, i).multiply(inverse));
      if (i == k) {
        lower[i] = lower[i].subtract(monomial(inverse, 1));
      }
      result[i] = ring.getZERO();
    }
    for (int e = (int) p.degree(); e >= 0; e--) {
      engine.checkTimeLimit();
      final GenPolynomial<C> top = result[d - 1];
      for (int i = d - 1; i > 0; i--) {
        result[i] = result[i - 1].subtract(top.multiply(lower[i]));
      }
      result[0] = ring.valueOf(coefficient(p, e)).subtract(top.multiply(lower[0]));
    }
    return result;
  }

  // ---- the integral in the new variable -------------------------------------------------------

  /** The function <code>v == factor*root</code> of <code>x</code>. */
  private final class Root {
    final IExpr root;
    final Quotient<C> factor;

    Root(IExpr root, Quotient<C> factor) {
      this.root = root;
      this.factor = factor;
    }

    IExpr toExpr() {
      return F.Times(quotient(factor), root);
    }
  }

  /** The quotient of two polynomials with integer coefficients for rational constants. */
  private IExpr quotient(Quotient<C> f) {
    if (field instanceof RationalNumbers && !f.isZERO()) {
      final C top = content(f.num);
      final C bottom = content(f.den);
      final BigRational content = field.rational(top.divide(bottom));
      return engine.evaluate(F.Divide(
          factored(f.num.divide(top).multiply(cfac.fromInteger(content.numerator()))),
          factored(f.den.divide(bottom).multiply(cfac.fromInteger(content.denominator())))));
    }
    return engine.evaluate(F.Divide(factored(f.num), factored(f.den)));
  }

  /** The polynomial with its repeated factors as powers. */
  private IExpr factored(GenPolynomial<C> p) {
    IExpr expanded = toExpr(p, x);
    if (field instanceof RationalNumbers && p.degree() > 1 && p.degree() <= MAX_FACTORED_DEGREE) {
      IExpr result = engine.evaluate(F.Factor(expanded));
      if (result.leafCount() < expanded.leafCount()) {
        return result;
      }
    }
    return expanded;
  }

  /**
   * The antiderivative of a rational function over the constants.
   *
   * @param index the index of the root <code>variable</code> stands for. The logarithms of a root
   *        with a high index are a sum over the roots of a polynomial.
   */
  private @AllowNIL IExpr integrateRational(Quotient<C> f, IExpr variable, int index) {
    if (f.isZERO()) {
      return F.C0;
    }
    IExpr integrand = engine.evaluate(F.Divide(toExpr(f.num, variable), toExpr(f.den, variable)));
    final boolean rational = field instanceof RationalNumbers;
    IExpr result = rational && index < PolynomialRadicalSubstitution.ROOT_SUM_INDEX //
        ? RationalIntegration.integrate(integrand, variable, engine,
            RationalIntegration.RootSumMode.DEFER)
        : F.NIL;
    if (result.isNIL() && f.den.degree() <= MAX_WRITTEN_OUT
        && (!rational || index < PolynomialRadicalSubstitution.ROOT_SUM_INDEX)) {
      result = engine.evaluateNIL(F.Integrate(integrand, variable));
    }
    if (result.isPresent() && result.isFreeAST(S.Integrate) && result.isSpecialsFree()) {
      return result;
    }
    return rational //
        ? RationalIntegration.integrate(integrand, variable, engine,
            RationalIntegration.RootSumMode.EMIT)
        : F.NIL;
  }

  /**
   * <code>Integrate(A(u)*v^n, u)</code> for <code>v^m == Q(u)</code> with <code>m &gt;= 3</code>.
   */
  private @AllowNIL IExpr integrateRoot(Quotient<C> a, Substitution<C> substitution, int n, int m,
      Root v) {
    final GenPolynomial<C> square;
    final C scale;
    final GenPolynomial<C> numerator;
    final GenPolynomial<C> denominator;
    if (substitution.degree == 1) {
      // u == t^m, du == m*t^(m-1) dt
      square = ring.univariate(0, m);
      scale = cfac.fromInteger(m);
      numerator = a.num;
      denominator = a.den;
    } else {
      // A(u) == u*B(u^2), u^2 == delta+t^m/c, 2*u*du == m*t^(m-1)/c dt
      GenPolynomial<C> top = a.num;
      GenPolynomial<C> bottom = a.den;
      if (parity(bottom) == 1) {
        top = shift(top, 1);
        bottom = shift(bottom, 1);
      }
      if (parity(bottom) != 0 || parity(top) != 1) {
        return F.NIL;
      }
      final C inverse = substitution.c.inverse();
      square = monomial(inverse, m).sum(ring.valueOf(substitution.delta));
      scale = cfac.fromInteger(m).multiply(inverse).divide(cfac.fromInteger(2));
      numerator = halfExponents(shift(top, -1));
      denominator = halfExponents(bottom);
    }
    if (Math.max(numerator.degree(), denominator.degree()) * m > MAX_DEGREE) {
      return F.NIL;
    }
    Quotient<C> integrand = functions
        .create(substitute(numerator, square), substitute(denominator, square))
        .multiply(power(functions.create(ring.univariate(0)), n + m - 1)).multiply(scale);
    final ISymbol t = F.Dummy("ls$t");
    IExpr result = integrateRational(integrand, t, m);
    return result.isPresent() ? inRoot(result, t, v) : F.NIL;
  }

  /** 0 for an even polynomial, 1 for an odd one, -1 otherwise. */
  private static <C extends GcdRingElem<C>> int parity(GenPolynomial<C> p) {
    int parity = -1;
    for (Monomial<C> monomial : p) {
      int next = (int) (monomial.e.getVal(0) % 2);
      if (parity >= 0 && parity != next) {
        return -1;
      }
      parity = next;
    }
    return parity;
  }

  /** <code>q</code> with <code>q(z^2) == p(z)</code> for an even polynomial <code>p</code>. */
  private GenPolynomial<C> halfExponents(GenPolynomial<C> p) {
    GenPolynomial<C> result = ring.getZERO();
    for (Monomial<C> monomial : p) {
      result = result.sum(monomial(monomial.c, (int) monomial.e.getVal(0) / 2));
    }
    return result;
  }

  private GenPolynomial<C> substitute(GenPolynomial<C> p, GenPolynomial<C> value) {
    GenPolynomial<C> result = ring.getZERO();
    for (int i = (int) p.degree(); i >= 0; i--) {
      result = result.multiply(value).sum(ring.valueOf(coefficient(p, i)));
    }
    return result;
  }

  /**
   * Write the root for <code>t</code>. The argument of a logarithm is multiplied with the power of
   * the denominator of <code>v</code> which makes it a polynomial.
   */
  private IExpr inRoot(IExpr antiderivative, ISymbol t, Root v) {
    final IExpr value = v.toExpr();
    final boolean reciprocal = v.root.isPower() && v.root.exponent().isMinusOne();
    final IExpr top = reciprocal ? toExpr(v.factor.num, x)
        : engine.evaluate(F.Times(toExpr(v.factor.num, x), v.root));
    final IExpr bottom = reciprocal
        ? engine.evaluate(F.Times(toExpr(v.factor.den, x), v.root.base()))
        : toExpr(v.factor.den, x);
    final ISymbol logarithmOfBottom = F.Dummy("ls$log");
    IExpr result = F.subst(antiderivative, part -> {
      if (part.isAST(S.RootSum, 3) && part.second().isAST(S.Function, 2)) {
        return F.RootSum(part.first(),
            F.Function(engine.evaluate(F.subst(part.second().first(), t, value))));
      }
      if (part.isLog() && !part.first().isFree(t, true) && part.first().isPolynomial(t)) {
        IExpr argument = part.first();
        int degree = engine.evaluate(F.Exponent(argument, t)).toIntDefault();
        IASTAppendable sum = F.PlusAlloc(degree + 1);
        for (int i = 0; i <= degree; i++) {
          sum.append(F.Times(F.Coefficient(argument, t, F.ZZ(i)), F.Power(top, F.ZZ(i)),
              F.Power(bottom, F.ZZ(degree - i))));
        }
        return F.Subtract(F.Log(engine.evaluate(sum)),
            F.Times(F.ZZ(degree), logarithmOfBottom));
      }
      if (part.isAST(S.ArcTan, 2) || part.isAST(S.ArcTanh, 2)) {
        IExpr factor = engine.evaluate(F.Divide(part.first(), t));
        if (factor.isFree(t, true) && prefersReciprocal(v.factor)) {
          return F.Times(part.isAST(S.ArcTan, 2) ? F.CN1 : F.C1,
              F.unaryAST1(part.head(), F.Times(F.Power(factor, F.CN1),
                  quotient(v.factor.inverse()), F.Power(v.root, F.CN1))));
        }
        return F.unaryAST1(part.head(),
            cancelInteger(engine.evaluate(F.Together(F.subst(part.first(), t, value)))));
      }
      return F.NIL;
    });
    result = engine.evaluate(distribute(engine.evaluate(F.subst(result, t, value))));
    if (result.isFree(logarithmOfBottom, true)) {
      return result;
    }
    // the logarithms of the denominator cancel if the residues do; the sum is linear in them
    IASTAppendable residues = F.PlusAlloc(8);
    for (IExpr term : result.isPlus() ? (IAST) result : F.list(result)) {
      if (!term.isFree(logarithmOfBottom, true)) {
        residues.append(F.Subtract(F.subst(term, logarithmOfBottom, F.C1),
            F.subst(term, logarithmOfBottom, F.C0)));
      }
    }
    final IExpr residue = engine.evaluate(residues);
    result = engine.evaluate(F.subst(result, logarithmOfBottom, F.C0));
    return residue.isPossibleZero(true) ? result
        : engine.evaluate(F.Plus(result, F.Times(residue, F.Log(bottom))));
  }

  /** Cancel the common integer factor of a sum and its denominator. */
  private IExpr cancelInteger(IExpr quotient) {
    final IExpr top = engine.evaluate(F.Numerator(quotient));
    final IExpr bottom = engine.evaluate(F.Denominator(quotient));
    if (!top.isPlus()) {
      return quotient;
    }
    IInteger divisor = integerFactor(bottom);
    for (IExpr term : (IAST) top) {
      divisor = divisor.gcd(integerFactor(term));
    }
    if (divisor.isOne()) {
      return quotient;
    }
    final IExpr factor = F.QQ(F.C1, divisor);
    return F.Divide(((IAST) top).map(term -> engine.evaluate(F.Times(factor, term))),
        engine.evaluate(F.Times(factor, bottom)));
  }

  private static IInteger integerFactor(IExpr term) {
    IExpr factor = term.isTimes() ? term.first() : term;
    return factor.isInteger() && !factor.isZero() ? ((IInteger) factor).abs() : F.C1;
  }

  /** Multiply the sums of functions out with the constants before them. */
  private IExpr distribute(IExpr expr) {
    if (expr.isPlus()) {
      return ((IAST) expr).map(this::distribute);
    }
    if (expr.isTimes()) {
      IAST product = (IAST) expr;
      int sum = product.indexOf(factor -> factor.isPlus() && !factor.isFree(
          part -> part.isLog() || part.isAST(S.ArcTan, 2) || part.isAST(S.ArcTanh, 2), false));
      if (sum > 0 && product.removeAtCopy(sum).isFree(x, true)) {
        IAST constant = product.removeAtCopy(sum);
        return ((IAST) product.get(sum)).map(term -> distribute(
            engine.evaluate(F.Times(constant, term))));
      }
    }
    return expr;
  }

  /**
   * <code>Integrate(A(u)*v^n, u)</code> for <code>v^2 == Q(u)</code>, a linear or quadratic
   * polynomial: the integrand is <code>N/(D*v)</code>, whose repeated poles, poles at zeros of
   * <code>Q</code> and polynomial part are the derivative of a rational function times
   * <code>v</code>. The poles of order 1 which are left give the logarithms.
   */
  private @AllowNIL IExpr integrateSquareRoot(Quotient<C> a, Substitution<C> substitution, int n,
      Root v, Quotient<C> u) {
    final GenPolynomial<C> q = substitution.degree == 1 ? ring.univariate(0)
        : ring.univariate(0, 2).subtract(ring.valueOf(substitution.delta))
            .multiply(substitution.c);
    final GenPolynomial<C> dq = PolyUtil.<C>baseDerivative(q);
    final C half = cfac.fromInteger(2).inverse();
    // v^n == Q^((n+1)/2)/v
    Quotient<C> integrand = a.multiply(power(functions.create(q), Math.floorDiv(n + 1, 2)));
    Quotient<C> algebraic = functions.getZERO();

    GenPolynomial<C> polynomial = integrand.num.divide(integrand.den);
    GenPolynomial<C> proper = integrand.num.subtract(polynomial.multiply(integrand.den));
    IASTAppendable sum = F.PlusAlloc(8);
    if (!proper.isZERO()) {
      final GenPolynomial<C> all = integrand.den;
      for (Map.Entry<GenPolynomial<C>, Long> entry : FactorFactory.<C>getImplementation(cfac)
          .baseFactors(all).entrySet()) {
        engine.checkTimeLimit();
        if (entry.getKey().isConstant()) {
          continue;
        }
        final GenPolynomial<C> d = entry.getKey().monic();
        final int e = entry.getValue().intValue();
        // the partial fraction c/d^e
        final GenPolynomial<C> power = d.power(e);
        final GenPolynomial<C> cofactor = all.divide(power);
        GenPolynomial<C> c =
            proper.multiply(cofactor.modInverse(power)).remainder(power);
        final GenPolynomial<C> dd = PolyUtil.<C>baseDerivative(d);
        final boolean zeroOfQ = q.remainder(d).isZERO();
        final int last = zeroOfQ ? 0 : 1;
        final GenPolynomial<C> dq2 =
            zeroOfQ ? dd.multiply(q.divide(d)) : dd.multiply(q);
        final GenPolynomial<C> inverse = dq2.modInverse(d);
        for (int j = e; j > last; j--) {
          // subtract the derivative of t*v/d^i, which has the pole of order j
          final int i = zeroOfQ ? j : j - 1;
          C factor = cfac.fromInteger(-i);
          if (zeroOfQ) {
            factor = factor.sum(half);
          }
          final GenPolynomial<C> t =
              c.multiply(inverse).multiply(factor.inverse()).remainder(d);
          algebraic = algebraic
              .sum(functions.create(t, d.power(i)));
          final GenPolynomial<C> regular = PolyUtil.<C>baseDerivative(t).multiply(q)
              .sum(t.multiply(dq).multiply(half));
          if (zeroOfQ) {
            c = c.subtract(regular)
                .sum(t.multiply(dq2).multiply(cfac.fromInteger(i))).divide(d);
          } else {
            c = c.sum(t.multiply(dq2).multiply(cfac.fromInteger(i))).divide(d).subtract(regular);
          }
        }
        // c/d^last: a polynomial and a pole of order 1
        GenPolynomial<C> remainder = c;
        if (last == 0) {
          polynomial = polynomial.sum(c);
          continue;
        }
        if (c.degree() >= d.degree()) {
          polynomial = polynomial.sum(c.divide(d));
          remainder = c.remainder(d);
        }
        if (!remainder.isZERO()) {
          IExpr logarithm = logarithms(remainder, d, dd, substitution, v, u);
          if (logarithm.isNIL()) {
            return F.NIL;
          }
          sum.append(logarithm);
        }
      }
    }
    // the derivative of u^j*v is (j*u^(j-1)*Q+u^j*Q'/2)/v
    while (!polynomial.isZERO() && (substitution.degree == 1 || polynomial.degree() > 0)) {
      engine.checkTimeLimit();
      final int j = (int) polynomial.degree() - substitution.degree + 1;
      GenPolynomial<C> derivative = shift(dq, j).multiply(half);
      if (j > 0) {
        derivative = derivative.sum(shift(q, j - 1).multiply(cfac.fromInteger(j)));
      }
      C c = polynomial.leadingBaseCoefficient().divide(derivative.leadingBaseCoefficient());
      polynomial = polynomial.subtract(derivative.multiply(c));
      algebraic = algebraic.sum(functions.create(monomial(c, j)));
    }
    if (!polynomial.isZERO()) {
      // Integrate(1/v, u) == ArcTanh(Sqrt(c)*u/v)/Sqrt(c)
      final C c = substitution.c;
      final C delta = substitution.delta;
      final IExpr logarithm;
      if (field instanceof RationalNumbers && v.factor.isONE() && sign(c) > 0 && sign(delta) < 0) {
        // v == Sqrt(c)*Sqrt(u^2-delta) without another factor, positive for a real u
        logarithm = F.Times(F.Power(toExpr(c), F.CN1D2),
            F.ArcSinh(F.Times(F.Power(toExpr(delta.negate()), F.CN1D2), quotient(u))));
      } else {
        logarithm = inverseTangent(u.divide(v.factor), v.root, false, c, cfac.getONE());
      }
      sum.append(F.Times(toExpr(polynomial.leadingBaseCoefficient()), logarithm));
    }
    if (!algebraic.isZERO()) {
      sum.append(F.Times(quotient(compose(algebraic, u).multiply(v.factor)), v.root));
    }
    return sum.argSize() == 0 ? F.NIL : engine.evaluate(sum);
  }

  private Quotient<C> compose(Quotient<C> f, Quotient<C> value) {
    return compose(f.num, value).divide(compose(f.den, value));
  }

  private Quotient<C> compose(GenPolynomial<C> p, Quotient<C> value) {
    Quotient<C> result = functions.getZERO();
    for (int i = (int) p.degree(); i >= 0; i--) {
      result = result.multiply(value).sum(functions.create(ring.valueOf(coefficient(p, i))));
    }
    return result;
  }

  /** The sign of a constant, 1 if it depends on a parameter. */
  private int sign(C c) {
    BigRational rational = field.rational(c);
    if (rational != null) {
      return rational.signum();
    }
    if (field instanceof QuadraticNumbers) {
      double value = engine.evalQuiet(F.N(toExpr(c))).evalfNaN();
      return value < 0.0 ? -1 : 1;
    }
    return 1;
  }

  /**
   * The antiderivative <code>ArcTanh(Sqrt(s)*w)/(e*Sqrt(s))</code> of
   * <code>1/(e*(1-s*w^2))</code>, or the <code>ArcTan</code> of it for a negative <code>s</code>,
   * where <code>w</code> is <code>argument*root</code> or <code>argument/root</code>.
   */
  private IExpr inverseTangent(Quotient<C> argument, IExpr root, boolean rootOnTop, C s, C e) {
    // ArcTanh(Sqrt(s)*c*w)/Sqrt(s) == c*ArcTanh(Sqrt(s*c^2)*w)/Sqrt(s*c^2)
    final C content = content(argument.num).divide(content(argument.den));
    final C scaled = s.multiply(content).multiply(content);
    final boolean negative = sign(scaled) < 0;
    final boolean flip = prefersReciprocal(argument);
    final IExpr[] sqrt = squareRootQuotient(negative ? scaled.negate() : scaled);
    final Quotient<C> shown = functions.create(argument.num.divide(content(argument.num)),
        argument.den.divide(content(argument.den)));
    final IExpr rootPower = rootOnTop != flip ? root : F.Power(root, F.CN1);
    final IExpr w = engine.evaluate(F.Times(F.Divide(sqrt[flip ? 1 : 0], sqrt[flip ? 0 : 1]),
        quotient(flip ? shown.inverse() : shown), rootPower));
    final C sign = cfac.fromInteger(flip && negative ? -1 : 1);
    final IExpr function = negative ? F.ArcTan(w) : F.ArcTanh(w);
    final C over = content.divide(e).multiply(sign);
    // 1/Sqrt(c) == Sqrt(c)/c: the one with a rational number as the other factor
    final C times = over.divide(negative ? scaled.negate() : scaled);
    if (field.rational(over) == null && field.rational(times) != null) {
      return F.Times(toExpr(times), sqrt[0], F.Power(sqrt[1], F.CN1), function);
    }
    return F.Times(toExpr(over), sqrt[1], F.Power(sqrt[0], F.CN1), function);
  }

  /**
   * Two expressions whose quotient has the square <code>c</code>. The quotient of two roots avoids
   * the root of a quotient.
   */
  @SuppressWarnings("unchecked")
  private IExpr[] squareRootQuotient(C c) {
    if (field instanceof ParameterFunctions) {
      final ParameterFunctions functionField = (ParameterFunctions) (Object) field;
      final Quotient<BigRational> quotient = (Quotient<BigRational>) (Object) c;
      final GreatestCommonDivisorAbstract<BigRational> rationalGcd =
          GCDFactory.getImplementation(BigRational.ZERO);
      final BigRational top = rationalGcd.baseContent(quotient.num);
      final BigRational bottom = rationalGcd.baseContent(quotient.den);
      final BigRational number = top.divide(bottom);
      return new IExpr[] {
          engine.evaluate(F.Sqrt(functionField.toExpr(quotient.num.divide(top)
              .multiply(new BigRational(new edu.jas.arith.BigInteger(number.numerator())))))),
          engine.evaluate(F.Sqrt(functionField.toExpr(quotient.den.divide(bottom)
              .multiply(new BigRational(new edu.jas.arith.BigInteger(number.denominator()))))))};
    }
    if (field instanceof QuadraticNumbers) {
      // the one of c and 1/c without denominators
      C inverse = c.inverse();
      if (!isIntegral(c) && isIntegral(inverse)) {
        return new IExpr[] {F.C1, engine.evaluate(F.Sqrt(toExpr(inverse)))};
      }
    }
    return new IExpr[] {engine.evaluate(F.Sqrt(toExpr(c))), F.C1};
  }

  @SuppressWarnings("unchecked")
  private boolean isIntegral(C c) {
    for (Monomial<BigRational> monomial : ((AlgebraicNumber<BigRational>) (Object) c).val) {
      if (!monomial.c.denominator().equals(java.math.BigInteger.ONE)) {
        return false;
      }
    }
    return true;
  }

  /**
   * The constant to divide a polynomial by: the rational number which leaves coprime integers, or
   * the leading coefficient over the other fields.
   */
  private C content(GenPolynomial<C> p) {
    if (!(field instanceof RationalNumbers)) {
      return p.leadingBaseCoefficient();
    }
    java.math.BigInteger numerator = java.math.BigInteger.ZERO;
    java.math.BigInteger denominator = java.math.BigInteger.ONE;
    for (Monomial<C> monomial : p) {
      BigRational c = field.rational(monomial.c);
      numerator = numerator.gcd(c.numerator());
      denominator =
          denominator.divide(denominator.gcd(c.denominator())).multiply(c.denominator());
    }
    C content = cfac.fromInteger(numerator).divide(cfac.fromInteger(denominator));
    return p.leadingBaseCoefficient().signum() < 0 ? content.negate() : content;
  }

  /**
   * The poles at real points where the root isn't 0 make the <code>ArcTan</code> jump: the one of
   * the reciprocal argument, which has none, is the antiderivative on the whole line.
   */
  private boolean prefersReciprocal(Quotient<C> argument) {
    final int zeros = realZeros(argument.num);
    final int poles = realZeros(argument.den);
    return poles != zeros ? poles > zeros : argument.num.degree() > argument.den.degree();
  }

  /** The number of different real zeros of a polynomial with rational coefficients, or 0. */
  private int realZeros(GenPolynomial<C> p) {
    if (p.isConstant() || !(field instanceof RationalNumbers)) {
      return lowDegree(p) > 0 ? 1 : 0;
    }
    IExpr count = engine.evalQuiet(F.binaryAST2(S.CountRoots, toExpr(p, x), x));
    int value = count.toIntDefault();
    return F.isPresent(value) ? value : 0;
  }

  /**
   * <code>Integrate(c/(d*v), u)</code> for an irreducible polynomial <code>d</code> which is no
   * factor of <code>Q</code>.
   */
  private @AllowNIL IExpr logarithms(GenPolynomial<C> c, GenPolynomial<C> d, GenPolynomial<C> dd,
      Substitution<C> substitution, Root v, Quotient<C> u) {
    if (d.degree() == 1) {
      final C a = coefficient(d, 0).negate();
      final C residue = c.leadingBaseCoefficient();
      if (substitution.degree == 1) {
        // 2*dv/(v^2-a)
        return F.Times(toExpr(residue), F.CN2,
            inverseTangent(v.factor, v.root, true, a.inverse(), a));
      }
      // the value of Q at a, and (Q(a)+Q'(a)*(u-a)/2)/v
      final C value = a.multiply(a).subtract(substitution.delta).multiply(substitution.c);
      final Quotient<C> line = u.multiply(a)
          .subtract(functions.create(ring.valueOf(substitution.delta))).multiply(substitution.c);
      if (line.isZERO()) {
        return F.NIL;
      }
      // -1/Sqrt(value)*ArcTanh(line/(Sqrt(value)*v))
      return F.Times(F.CN1, toExpr(residue),
          inverseTangent(line.divide(v.factor), v.root, false, value.inverse(), value));
    }
    if (d.degree() == 2 && coefficient(d, 1).isZERO() && substitution.degree == 2) {
      // d == u^2-e
      final C e = coefficient(d, 0).negate();
      final C kappa = substitution.delta.subtract(e).multiply(substitution.c);
      IASTAppendable sum = F.PlusAlloc(2);
      final C odd = coefficient(c, 1);
      if (!odd.isZERO()) {
        // u*du/((u^2-e)*v) == dv/(v^2+kappa)
        sum.append(F.Times(toExpr(odd), inverseTangent(v.factor, v.root, true,
            kappa.inverse().negate(), kappa)));
      }
      final C even = coefficient(c, 0);
      if (!even.isZERO()) {
        // du/((u^2-e)*v) == -dw/(kappa*w^2+e) for w == u/v
        sum.append(F.Times(F.CN1, toExpr(even), inverseTangent(u.divide(v.factor), v.root, false,
            kappa.divide(e).negate(), e)));
      }
      return sum;
    }
    if (d.degree() == 2) {
      final C half = coefficient(d, 1).divide(cfac.fromInteger(-2));
      final C square = half.multiply(half).subtract(coefficient(d, 0));
      if (sign(square) > 0) {
        return logarithmsOfTwoRoots(c, dd, half, square, substitution, v, u);
      }
      if (substitution.degree == 1) {
        return logarithmsOfConjugateRoots(c, d, v, u);
      }
    }
    if (substitution.degree == 2 && parity(d) == 0) {
      IExpr result = logarithmsOfEvenDenominator(c, d, substitution, v, u);
      if (result.isPresent()) {
        return result;
      }
    }
    return logarithmsOfRoots(c, d, dd, substitution, v, u);
  }

  /**
   * <code>Integrate(c/(d*v), u)</code> for a polynomial <code>d</code> in <code>u^2</code>. With
   * <code>v^2 == a*(u^2-delta)</code> two rational integrals are left: the odd part of
   * <code>c</code> has <code>u*du/v == dv/a</code>, the even one has <code>w = u/v</code> with
   * <code>u^2 == a*delta*w^2/(a*w^2-1)</code> and <code>du/v == dw/(1-a*w^2)</code>.
   */
  private @AllowNIL IExpr logarithmsOfEvenDenominator(GenPolynomial<C> c, GenPolynomial<C> d,
      Substitution<C> substitution, Root v, Quotient<C> u) {
    GenPolynomial<C> even = ring.getZERO();
    GenPolynomial<C> odd = ring.getZERO();
    for (Monomial<C> monomial : c) {
      final int exponent = (int) monomial.e.getVal(0);
      if (exponent % 2 == 0) {
        even = even.sum(monomial(monomial.c, exponent / 2));
      } else {
        odd = odd.sum(monomial(monomial.c, exponent / 2));
      }
    }
    final C a = substitution.c;
    final GenPolynomial<C> half = halfExponents(d);
    IASTAppendable sum = F.PlusAlloc(2);
    if (!odd.isZERO()) {
      final Quotient<C> square = functions.create(
          monomial(a.inverse(), 2).sum(ring.valueOf(substitution.delta)));
      final ISymbol t = F.Dummy("ls$t");
      IExpr result = integrateRational(compose(functions.create(odd, half), square)
          .multiply(functions.create(ring.valueOf(a.inverse()))), t, 2);
      if (result.isNIL()) {
        return F.NIL;
      }
      sum.append(inRoot(result, t, v));
    }
    if (!even.isZERO()) {
      final GenPolynomial<C> bottom = monomial(a, 2).subtract(ring.getONE());
      final Quotient<C> square =
          functions.create(monomial(a.multiply(substitution.delta), 2), bottom);
      final ISymbol t = F.Dummy("ls$t");
      IExpr result = integrateRational(compose(functions.create(even, half), square)
          .multiply(functions.create(ring.getONE().negate(), bottom)), t, 2);
      if (result.isNIL()) {
        return F.NIL;
      }
      sum.append(inRoot(result, t,
          new Root(F.Power(v.root, F.CN1), u.divide(v.factor))));
    }
    return engine.evaluate(sum);
  }

  /**
   * <code>Integrate(2*(c1*v^2+c0)/(v^4+p*v^2+q), v)</code> for a <code>v^4+p*v^2+q</code> without
   * real zeros. With <code>s = Sqrt(q), a = Sqrt(2*s-p), b = Sqrt(2*s+p)</code> it is
   *
   * <pre>
   * (c0/s-c1)/a*ArcTanh(a*v/(v^2+s)) + (c0/s+c1)/b*ArcTan((v^2-s)/(b*v))
   * </pre>
   */
  private IExpr logarithmsOfConjugateRoots(GenPolynomial<C> c, GenPolynomial<C> d, Root v,
      Quotient<C> u) {
    final IExpr p = toExpr(coefficient(d, 1));
    final IExpr s = engine.evaluate(F.Sqrt(toExpr(coefficient(d, 0))));
    final IExpr a = engine.evaluate(F.Sqrt(F.Subtract(F.Times(F.C2, s), p)));
    final IExpr b = engine.evaluate(F.Sqrt(F.Plus(F.Times(F.C2, s), p)));
    final IExpr c0 = engine.evaluate(F.Divide(toExpr(coefficient(c, 0)), s));
    final IExpr c1 = toExpr(coefficient(c, 1));
    // v^2 == u: with u == top/bottom and v == numerator/denominator*root
    final IExpr top = toExpr(u.num, x);
    final IExpr bottom = toExpr(u.den, x);
    final Quotient<C> scaled = v.factor.multiply(functions.create(u.den));
    final IExpr vBottom = F.Times(quotient(scaled), v.root);
    return F.Plus(
        F.Times(F.Subtract(c0, c1), F.Power(a, F.CN1),
            F.ArcTanh(F.Divide(F.Times(a, vBottom), F.Plus(top, F.Times(s, bottom))))),
        F.Times(F.Plus(c0, c1), F.Power(b, F.CN1), F.ArcTan(
            F.Divide(F.Subtract(top, F.Times(s, bottom)), F.Times(b, vBottom)))));
  }

  /**
   * The two logarithms of the real zeros <code>half+Sqrt(square)</code> and
   * <code>half-Sqrt(square)</code> of the denominator.
   */
  private IExpr logarithmsOfTwoRoots(GenPolynomial<C> c, GenPolynomial<C> dd, C half, C square,
      Substitution<C> substitution, Root v, Quotient<C> u) {
    final IExpr root = engine.evaluate(F.Sqrt(toExpr(square)));
    final IExpr scale = toExpr(substitution.c);
    final IExpr delta = toExpr(substitution.delta);
    IASTAppendable sum = F.PlusAlloc(2);
    for (int sign = 1; sign >= -1; sign -= 2) {
      final IExpr a = engine.evaluate(F.Plus(toExpr(half), F.Times(F.ZZ(sign), root)));
      final boolean linear = substitution.degree == 1;
      final IExpr value = linear ? a
          : engine.evaluate(F.Expand(F.Times(scale, F.Subtract(F.Sqr(a), delta))));
      final boolean negative = engine.evalQuiet(F.N(value)).evalfNaN() < 0.0;
      final IExpr[] rootAndInverse = rootOfConjugate(half, square, sign, negative, substitution);
      final IExpr rootOfValue = rootAndInverse != null ? rootAndInverse[0]
          : engine.evaluate(F.Sqrt(negative ? F.Negate(value) : value));
      final IExpr residue = engine.evaluate(F.Together(
          F.Divide(F.Expand(F.subst(toExpr(c, x), x, a)),
              F.Expand(F.subst(toExpr(dd, x), x, a)))));
      final IExpr argument;
      final IExpr factor;
      if (linear) {
        // 2*dv/(v^2-a)
        final boolean flip = prefersReciprocal(v.factor);
        argument = flip
            ? F.Times(rootOfValue, quotient(v.factor.inverse()), F.Power(v.root, F.CN1))
            : F.Times(F.Power(rootOfValue, F.CN1), quotient(v.factor), v.root);
        factor = negative && !flip ? F.C2 : F.CN2;
      } else {
        // -ArcTanh((Q(a)+Q'(a)*(u-a)/2)/(Sqrt(Q(a))*v))/Sqrt(Q(a))
        final Quotient<C> over = v.factor.inverse();
        final IExpr line = F.Subtract(F.Times(a, quotient(u.multiply(over))),
            F.Times(delta, quotient(over)));
        argument = rootAndInverse != null
            ? F.Divide(F.Together(F.Divide(F.Times(scale, line), rootOfValue)), v.root)
            : F.Divide(F.Times(scale, F.Together(line)), F.Times(rootOfValue, v.root));
        factor = negative ? F.C1 : F.CN1;
      }
      final IExpr constant = rootAndInverse != null
          ? engine.evaluate(F.Expand(F.Times(factor, residue, rootAndInverse[1])))
          : F.Times(factor, residue, F.Power(rootOfValue, F.CN1));
      sum.append(F.Times(constant, negative ? F.ArcTan(argument) : F.ArcTanh(argument)));
    }
    return sum;
  }

  /**
   * The square root of <code>Abs(Q(a))</code>, or of <code>Abs(a)</code> for a linear
   * <code>Q</code>, at <code>a = half+sign*Sqrt(square)</code>, and its reciprocal, as sums of two
   * square roots of rational numbers: <code>Sqrt(p+q*Sqrt(d))</code> is
   * <code>Sqrt((p+s)/2)+Sqrt((p-s)/2)</code> if <code>s = Sqrt(p^2-q^2*d)</code> is rational.
   * 
   * @return <code>null</code> if the root is no such sum
   */
  private IExpr[] rootOfConjugate(C half, C square, int sign, boolean negative,
      Substitution<C> substitution) {
    C p = half;
    C q = cfac.fromInteger(sign);
    if (substitution.degree != 1) {
      p = half.multiply(half).sum(square).subtract(substitution.delta).multiply(substitution.c);
      q = q.multiply(half).multiply(cfac.fromInteger(2)).multiply(substitution.c);
    }
    if (negative) {
      p = p.negate();
      q = q.negate();
    }
    final BigRational rational = field.rational(p);
    final BigRational norm =
        field.rational(p.multiply(p).subtract(q.multiply(q).multiply(square)));
    if (rational == null || norm == null || norm.signum() <= 0) {
      return null;
    }
    final BigRational s = squareRoot(norm);
    if (s == null) {
      return null;
    }
    final BigRational half1 = rational.sum(s).multiply(new BigRational(1, 2));
    final BigRational half2 = rational.subtract(s).multiply(new BigRational(1, 2));
    final IExpr first = F.Sqrt(F.QQ(half1.numerator(), half1.denominator()));
    final IExpr second =
        F.Times(F.ZZ(sign(q)), F.Sqrt(F.QQ(half2.numerator(), half2.denominator())));
    return new IExpr[] {engine.evaluate(F.Plus(first, second)), engine.evaluate(F.Expand(
        F.Times(F.QQ(s.denominator(), s.numerator()), F.Subtract(first, second))))};
  }

  /**
   * The sum of <code>c(a)/(d'(a)*Sqrt(Q(a)))*Log((u-a)/(L+Sqrt(Q(a))*v))</code> with
   * <code>L = Q(a)+Q'(a)*(u-a)/2</code> over the roots <code>a</code> of <code>d</code>, or for
   * <code>u == v^2</code> the sum of <code>c(a^2)/(a*d'(a^2))*Log(v-a)</code> over the roots of
   * <code>d(a^2)</code>.
   */
  private IExpr logarithmsOfRoots(GenPolynomial<C> c, GenPolynomial<C> d, GenPolynomial<C> dd,
      Substitution<C> substitution, Root v, Quotient<C> u) {
    final IExpr uExpr = quotient(u);
    final IExpr vExpr = v.toExpr();
    final IExpr scale = toExpr(substitution.c);
    final IExpr delta = toExpr(substitution.delta);
    if (substitution.degree == 1) {
      // 2*c(v^2)*dv/d(v^2)
      final IExpr root = F.Slot1;
      final IExpr square = F.Sqr(root);
      return F.RootSum(F.Function(engine.evaluate(F.subst(toExpr(d, x), x, square))),
          F.Function(engine.evaluate(F.Times(F.subst(toExpr(c, x), x, square),
              F.Power(F.Times(root, F.subst(toExpr(dd, x), x, square)), F.CN1),
              F.Log(F.Subtract(vExpr, root))))));
    }
    final IExpr a = F.Slot1;
    final IExpr rootOfValue = F.Sqrt(F.Times(scale, F.Subtract(F.Sqr(a), delta)));
    final IExpr line = F.Times(scale, F.Subtract(F.Times(a, uExpr), delta));
    return F.RootSum(F.Function(engine.evaluate(F.subst(toExpr(d, x), x, a))),
        F.Function(engine.evaluate(F.Times(F.subst(toExpr(c, x), x, a),
            F.Power(F.Times(F.subst(toExpr(dd, x), x, a), rootOfValue), F.CN1),
            F.Log(F.Divide(F.Subtract(uExpr, a),
                F.Plus(line, F.Times(rootOfValue, vExpr))))))));
  }
}
