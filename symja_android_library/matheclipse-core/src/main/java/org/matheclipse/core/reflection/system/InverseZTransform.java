package org.matheclipse.core.reflection.system;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.ISymbol;

public class InverseZTransform extends AbstractFunctionEvaluator {

  /** The largest degree of a denominator which is inverted through its numeric poles. */
  private static final int MAX_NUMERIC_DEGREE = 64;

  public InverseZTransform() {}

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    if (ast.arg1().isList()) {
      return ast.arg1().mapThread(ast, 1);
    }
    // see http://www.reduce-algebra.com/docs/ztrans.pdf
    final IExpr fx = ast.arg1();
    if (fx.isIndeterminate()) {
      return S.Indeterminate;
    }
    IExpr z = ast.arg2();
    if (!(z.isVariable() || z.isList())) {
      return Errors.printMessage(ast.topHead(), "ivar", F.list(z), engine);
    }
    IExpr n = ast.arg3();
    if (!(n.isVariable() || n.isList())) {
      return Errors.printMessage(ast.topHead(), "ivar", F.list(n), engine);
    }
    if (!z.isList() && !n.isList()) {

      if (fx.isNumber()) {
        // Inverse Z transform of a constant C is C * DiscreteDelta(n)
        return F.Times(fx, F.DiscreteDelta(n));
      }

      if (fx.isPlus()) {
        // InverseZTransform(a_+b_+c_,z_,n_) ->
        // InverseZTransform(a,z,n)+InverseZTransform(b,z,n)+InverseZTransform(c,z,n)
        return fx.mapThread(F.InverseZTransform(F.Slot1, z, n), 1);
      }

      // a pure delay: Z^-1{ z^-k } = DiscreteDelta(n-k)
      if (fx.isPower() && fx.base().equals(z) && fx.exponent().isInteger()
          && fx.exponent().isNegative()) {
        return F.DiscreteDelta(engine.evaluate(F.Plus(n, fx.exponent())));
      }

      // ========================================================================
      // Table Rules: Exponential Fractions E^(a / z^p)
      // Z^-1{ z^m * E^(a/z) } = a^(n+m) / Gamma(n+m+1)
      // Z^-1{ z^m * E^(a/z^2) } = a^((n+m)/2) * (1 + (-1)^(n+m)) / (2 * Gamma((n+m)/2 + 1))
      // ========================================================================
      IExpr mPow = F.C0;
      IExpr expTerm = fx;
      IExpr coeffTerm = F.C1;

      if (fx.isTimes()) {
        IASTAppendable rest = F.TimesAlloc();
        for (IExpr arg : (IAST) fx) {
          if (arg.isPower() && arg.first().equals(z) && arg.second().isInteger()) {
            mPow = arg.second();
          } else if (arg.isExp()) {
            expTerm = arg;
          } else {
            rest.append(arg);
          }
        }
        if (rest.argSize() > 0) {
          coeffTerm = rest.argSize() == 1 ? rest.arg1() : rest;
        }
      }

      if (expTerm.isPower() && expTerm.first() == S.E) {
        IExpr exponent = expTerm.second();
        IExpr aParam = F.C1;
        IExpr pPow = F.C0;

        if (exponent.isTimes()) {
          IASTAppendable aRest = F.TimesAlloc();
          for (IExpr arg : (IAST) exponent) {
            if (arg.isPower() && arg.first().equals(z) && arg.second().isInteger()) {
              pPow = arg.second();
            } else if (arg.equals(z)) {
              pPow = F.C1;
            } else {
              aRest.append(arg);
            }
          }
          aParam = aRest.argSize() == 1 ? aRest.arg1() : aRest;
        } else if (exponent.isPower() && exponent.first().equals(z)
            && exponent.second().isInteger()) {
          pPow = exponent.second();
        } else if (exponent.equals(z)) {
          pPow = F.C1;
        }

        if (pPow.isInteger() && pPow.isNegative()) {
          int p = -pPow.toIntDefault(); // p is positive denominator power
          IExpr nPlusM = engine.evaluate(F.Plus(n, mPow));

          if (p == 1) {
            IExpr num = engine.evaluate(F.Power(aParam, nPlusM));
            IExpr den = F.Gamma(F.Plus(nPlusM, F.C1));
            return engine.evaluate(F.Times(coeffTerm, F.Divide(num, den)));
          } else if (p == 2) {
            IExpr halfNPlusM = engine.evaluate(F.Divide(nPlusM, F.C2));
            IExpr num1 = engine.evaluate(F.Power(aParam, halfNPlusM));
            IExpr num2 = engine.evaluate(F.Plus(F.C1, F.Power(F.CN1, nPlusM)));
            IExpr den = F.Times(F.C2, F.Gamma(F.Plus(halfNPlusM, F.C1)));
            return engine.evaluate(F.Times(coeffTerm, F.Divide(F.Times(num1, num2), den)));
          }
        }
      }

      // ========================================================================
      // Single linear-pole base case (geometric and polynomial-geometric):
      // any F(z) whose F(z)/z has the shape numerator(z) / (b*z + a)^p is inverted
      // in closed form. Handles every sign/scaling variant of the pole (including a
      // symbolic pole such as (a - z)), which neither the pattern rules in
      // InverseZTransformRules.m nor Apart (for symbolic poles) can resolve.
      // ========================================================================
      IExpr geometric = inverseLinearPole(fx, z, n, engine);
      if (geometric.isPresent()) {
        return geometric;
      }
      if (z.isSymbol()) {
        IExpr numeric = inverseNumericPoles(fx, (ISymbol) z, n, engine);
        if (numeric == S.$Failed) {
          // a repeated numeric pole: the partial fractions must resolve completely, a numeric
          // answer with a transform left in it isn't of any use
          IExpr parts = inverseByParts(fx, z, n, engine);
          if (parts.isNIL()) {
            return F.NIL;
          }
          IExpr value = engine.evaluate(parts);
          return value.has(x -> x.isAST(S.InverseZTransform), true) ? F.NIL : value;
        }
        if (numeric.isPresent()) {
          return numeric;
        }
      }
      IExpr quadratic = inverseIrrationalPoles(fx, z, n, engine);
      if (quadratic.isPresent()) {
        return quadratic;
      }
      return inverseByParts(fx, z, n, engine);
    }

    return F.NIL;
  }

  /**
   * Inverse Z transform of an <code>F(z)</code> whose <code>F(z)/z</code> is
   * <code>(A*z+B)/(a*z^2+b*z+c)</code> with exact real numbers as coefficients and a quadratic
   * without rational roots, which partial fractions over the rationals don't split. The simple poles
   * <code>r1, r2</code> give <code>(A*r1+B)/(a*(r1-r2))*r1^n + (A*r2+B)/(a*(r2-r1))*r2^n</code>,
   * for complex conjugate poles in the real form with <code>Cos</code> and <code>Sin</code>.
   *
   * @return {@link F#NIL} if <code>F(z)</code> has another form
   */
  private static @AllowNIL IExpr inverseIrrationalPoles(IExpr fx, IExpr z, IExpr n,
      EvalEngine engine) {
    if (fx.isFree(z)) {
      return F.NIL;
    }
    IExpr fxOverZ = engine.evaluate(F.Together(F.Divide(fx, z)));
    IExpr num = engine.evaluate(F.Expand(F.Numerator(fxOverZ)));
    IExpr den = engine.evaluate(F.Expand(F.Denominator(fxOverZ)));
    if (!engine.evaluate(F.PolynomialQ(num, z)).isTrue()
        || !engine.evaluate(F.PolynomialQ(den, z)).isTrue()
        || engine.evaluate(F.Exponent(den, z)).toIntDefault() != 2
        || engine.evaluate(F.Exponent(num, z)).toIntDefault() > 1) {
      return F.NIL;
    }
    IExpr a = engine.evaluate(F.Coefficient(den, z, F.C2));
    IExpr b = engine.evaluate(F.Coefficient(den, z, F.C1));
    IExpr c = engine.evaluate(F.Coefficient(den, z, F.C0));
    IExpr numA = engine.evaluate(F.Coefficient(num, z, F.C1));
    IExpr numB = engine.evaluate(F.Coefficient(num, z, F.C0));
    if (c.isZero() || !isExactReal(a) || !isExactReal(b) || !isExactReal(c) || !isExactReal(numA)
        || !isExactReal(numB)) {
      return F.NIL;
    }
    if (a.isNegativeResult()) {
      // the imaginary part of r1 is positive for a > 0
      a = engine.evaluate(F.Negate(a));
      b = engine.evaluate(F.Expand(F.Negate(b)));
      c = engine.evaluate(F.Expand(F.Negate(c)));
      numA = engine.evaluate(F.Expand(F.Negate(numA)));
      numB = engine.evaluate(F.Expand(F.Negate(numB)));
    }
    IExpr discriminant = engine.evaluate(F.Simplify(F.Subtract(F.Sqr(b), F.Times(F.C4, a, c))));
    IExpr sqrt = engine.evaluate(F.Sqrt(discriminant));
    if (discriminant.isZero() || sqrt.isRational()) {
      // a double or a rational root: partial fractions over the rationals split it
      return F.NIL;
    }
    if (!discriminant.isNegativeResult() && !(a.isRational() && b.isRational() && c.isRational())
        && isSplitByApart(fx, z, engine)) {
      // the poles Sqrt(2) and 1 are shorter than the ones with the root of 3-2*Sqrt(2)
      return F.NIL;
    }
    IExpr r1 = engine.evaluate(F.Expand(F.Divide(F.Plus(F.Negate(b), sqrt), F.Times(F.C2, a))));
    IExpr r2 =
        engine.evaluate(F.Expand(F.Divide(F.Subtract(F.Negate(b), sqrt), F.Times(F.C2, a))));
    // a*(r1-r2) == sqrt
    IExpr c1 = engine.evaluate(F.Together(F.Divide(F.Plus(F.Times(numA, r1), numB), sqrt)));
    if (discriminant.isNegativeResult()) {
      // conjugate poles r1 = rho*E^(I*theta) and r2: c1*r1^n + Conjugate(c1*r1^n) is
      // 2*rho^n*(Re(c1)*Cos(n*theta) - Im(c1)*Sin(n*theta))
      IExpr p = engine.evaluate(F.unaryAST1(S.Re, r1));
      IExpr q = engine.evaluate(F.unaryAST1(S.Im, r1));
      IExpr rho = engine.evaluate(F.Sqrt(F.Divide(c, a)));
      IExpr theta = engine.evaluate(F.ArcTan(p, q));
      if (!theta.isFree(S.ArcTan, true)) {
        // q > 0: Cos(Pi/5) is recognized where the quotient for ArcTan isn't
        IExpr arcCos = engine.evaluate(F.ArcCos(F.RootReduce(F.Divide(p, rho))));
        theta = arcCos.isFree(S.ArcCos, true) ? arcCos : theta;
      }
      IExpr u = engine.evaluate(F.unaryAST1(S.Re, c1));
      IExpr v = engine.evaluate(F.unaryAST1(S.Im, c1));
      return engine.evaluate(F.Times(F.C2, F.Power(rho, n), F.Subtract(
          F.Times(u, F.Cos(F.Times(n, theta))), F.Times(v, F.Sin(F.Times(n, theta))))));
    }
    IExpr c2 =
        engine.evaluate(F.Together(F.Divide(F.Plus(F.Times(numA, r2), numB), F.Negate(sqrt))));
    return engine.evaluate(F.Plus(F.Times(c1, F.Power(r1, n)), F.Times(c2, F.Power(r2, n))));
  }

  /** Whether the partial fractions of <code>F(z)/z</code> have only linear denominators. */
  private static boolean isSplitByApart(IExpr fx, IExpr z, EvalEngine engine) {
    IExpr apart = engine.evaluate(F.Apart(F.Divide(fx, z), z));
    return apart.isPlus() && ((IAST) apart).forAll(
        x -> engine.evaluate(F.Exponent(F.Denominator(x), z)).toIntDefault() <= 1);
  }

  private static boolean isExactReal(IExpr x) {
    return x.isRational() || (x.isNumericFunction(true) && x.isFree(IExpr::isInexactNumber, false)
        && x.isRealResult());
  }

  /**
   * Split off the factors which are free of <code>z</code>, or expand <code>F(z)/z</code> into
   * partial fractions, and transform the parts.
   *
   * @return {@link F#NIL} if there is nothing to split
   */
  private static @AllowNIL IExpr inverseByParts(IExpr fx, IExpr z, IExpr n, EvalEngine engine) {
    if (fx.isTimes()) {
      IAST function = (IAST) fx;
      IASTAppendable constantArgs = F.TimesAlloc();
      IASTAppendable zArgs = F.TimesAlloc();

      // Safely separate variables without mutating the source AST
      for (int indx = 1; indx < function.size(); indx++) {
        IExpr arg = function.get(indx);
        if (arg.isFree(z)) {
          constantArgs.append(arg);
        } else {
          zArgs.append(arg);
        }
      }

      if (constantArgs.argSize() > 0) {
        IExpr constantPart = constantArgs.argSize() == 1 ? constantArgs.arg1() : constantArgs;
        if (zArgs.argSize() == 0) {
          return F.Times(constantPart, F.DiscreteDelta(n));
        }
        IExpr zPart = zArgs.argSize() == 1 ? zArgs.arg1() : zArgs;
        return F.Times(constantPart, F.InverseZTransform(zPart, z, n));
      }
    }

    // ========================================================================
    // Partial Fraction Expansion: F(z) = z * Apart(F(z)/z, z)
    // Splits complex rational polynomials into simple transformable table pairs
    // ========================================================================
    if (!fx.isFree(z)) {
      IAST apart = F.Apart(F.Divide(fx, z), z);
      IExpr fxOverZ = engine.evaluate(apart);

      // If Apart successfully broke the expression into a Sum
      if (fxOverZ.isPlus()) {
        IASTAppendable sum = F.PlusAlloc(fxOverZ.argSize());
        for (IExpr arg : (IAST) fxOverZ) {
          // Re-multiply by z
          IExpr zTerm = engine.evaluate(F.Times(z, arg));
          sum.append(F.InverseZTransform(zTerm, z, n));
        }
        return sum;
      } else {
        // Apart may have simplified it to a single factored term (e.g. extracting a constant
        // denominator)
        IExpr zTerm = engine.evaluate(F.Times(z, fxOverZ));

        // Prevent infinite recursion if Apart did not change the structure
        if (!zTerm.equals(fx)) {
          return F.InverseZTransform(zTerm, z, n);
        }
      }
    }
    return F.NIL;
  }

  /**
   * Inverse Z transform of any <code>F(z)</code> whose <code>F(z)/z</code> is a proper rational
   * function with a single linear pole, i.e. <code>numerator(z) / (b*z + a)^p</code> where
   * <code>b</code>, <code>a</code> are free of <code>z</code> and <code>p</code> is a positive
   * integer.
   *
   * <p>
   * The numerator is re-expanded in powers of the pole <code>L = b*z + a</code> via the
   * substitution <code>z -> (w - a)/b</code>, splitting <code>F(z)/z</code> into simple partial
   * fractions <code>d_j * L^(j-p)</code>. Multiplying back by <code>z</code> maps each term through
   * the elementary pair
   *
   * <pre>
   * Z^-1{ z / (b*z + a)^k } = b^(-k) * Binomial(n, k-1) * r^(n-k+1),   r = -a/b
   * </pre>
   *
   * This covers every sign and scaling variant of the pole (e.g. <code>z/(z-1)^2</code>,
   * <code>z/(1-z)^2</code>, <code>(3*z)/(-1+3*z)</code>, <code>-(z/(a-z))</code>) and non-trivial
   * numerators over a symbolic pole (e.g. <code>-(a*z*(a+z))/(a-z)^3</code>), which neither the
   * fixed pattern rules nor {@link org.matheclipse.core.expression.S#Apart} (for symbolic poles)
   * resolve.
   *
   * @return the inverse transform, or {@link F#NIL} if <code>fx</code> is not of this shape
   */
  private static IExpr inverseLinearPole(IExpr fx, IExpr z, IExpr n, EvalEngine engine) {
    if (fx.isFree(z)) {
      return F.NIL;
    }
    // Read numerator/denominator from the raw input so a factored pole such as (z - 1)^3
    // stays factored (Together would expand it into -1 + 3*z - 3*z^2 + z^3).
    IExpr num = engine.evaluate(F.Numerator(fx));
    IExpr den = engine.evaluate(F.Denominator(fx));
    if (den.isOne()) {
      return F.NIL;
    }
    // numG = numerator(F(z)/z): F(z)/z is the standard quotient used in the inverse transform,
    // and a genuine Z-transform carries a factor z in the numerator that must cancel cleanly.
    IExpr numG = engine.evaluate(F.Cancel(F.Divide(num, z)));
    if (!engine.evaluate(F.PolynomialQ(numG, z)).isTrue()) {
      return F.NIL;
    }
    // Recover a factored form if the denominator arrived expanded.
    if (den.isPlus()) {
      den = engine.evaluate(F.Factor(den));
    }
    // Peel off any factor free of z (e.g. Factor may yield 9*(z - 1/3)^2), folding it into numG.
    if (den.isTimes()) {
      IASTAppendable constPart = F.TimesAlloc();
      IASTAppendable rest = F.TimesAlloc();
      for (IExpr factor : (IAST) den) {
        (factor.isFree(z) ? constPart : rest).append(factor);
      }
      if (constPart.argSize() > 0 && rest.argSize() > 0) {
        numG = engine.evaluate(F.Divide(numG, constPart.oneIdentity1()));
        den = engine.evaluate(rest.oneIdentity1());
      }
    }
    // denominator must be linear(z)^p with p a positive integer
    IExpr base;
    int p;
    if (den.isPower() && den.exponent().isInteger() && den.exponent().isPositive()) {
      base = den.base();
      p = den.exponent().toIntDefault();
    } else {
      base = den;
      p = 1;
    }
    if (p < 1) {
      return F.NIL;
    }
    // base must be linear in z: b*z + a (b, a free of z, a != 0 so the pole r = -a/b != 0)
    IExpr b = engine.evaluate(F.Coefficient(base, z, F.C1));
    IExpr a = engine.evaluate(F.Coefficient(base, z, F.C0));
    if (b.isZero() || a.isZero() || !b.isFree(z) || !a.isFree(z)) {
      return F.NIL;
    }
    if (!engine.evaluate(F.Subtract(base, F.Plus(F.Times(b, z), a))).isZero()) {
      return F.NIL;
    }
    IExpr r = engine.evaluate(F.Divide(F.Negate(a), b));

    // Re-expand numG as a polynomial in w = base, via z -> (w - a)/b:
    // numG(z) = Sum_j d_j * base^j, so F(z)/z = Sum_j d_j * base^(j - p).
    IExpr w = F.Dummy("w");
    IExpr q = engine.evaluate(F.ExpandAll(F.subst(numG, z, F.Divide(F.Subtract(w, a), b))));
    int degQ = engine.evaluate(F.Exponent(q, w)).toIntDefault();
    if (degQ < 0 || degQ >= p) {
      // improper: a polynomial part would contribute DiscreteDelta terms - not handled here
      return F.NIL;
    }
    IASTAppendable sum = F.PlusAlloc(degQ + 1);
    for (int j = 0; j <= degQ; j++) {
      IExpr dj = engine.evaluate(F.Coefficient(q, w, F.ZZ(j)));
      if (dj.isZero()) {
        continue;
      }
      long k = p - j; // k >= 1 because j <= degQ < p
      // Z^-1{ z / base^k } = b^(-k) * Binomial(n, k-1) * r^(n-k+1)
      sum.append(F.Times(dj, //
          F.Power(b, F.ZZ(-k)), //
          F.Binomial(n, F.ZZ(k - 1L)), //
          F.Power(r, F.Plus(n, F.ZZ(1L - k)))));
    }
    return engine.evaluate(F.Simplify(F.FunctionExpand(sum)));
  }

  /**
   * Inverse Z transform of a rational function of <code>z</code> with machine number coefficients,
   * through its numeric poles. Every simple pole <code>p != 0</code> of <code>F(z)/z</code> gives a
   * term <code>c*p^n</code>, the pole at the origin gives delayed <code>DiscreteDelta</code> terms.
   *
   * @return {@link S#$Failed} if there is a repeated pole other than the origin; {@link F#NIL} if
   *         <code>fx</code> isn't a rational function with real coefficients, some of them inexact,
   *         of a degree in the numerator which is at most the one of the denominator
   */
  private static @AllowNIL IExpr inverseNumericPoles(IExpr fx, ISymbol z, IExpr n,
      EvalEngine engine) {
    if (!fx.has(IExpr::isInexactNumber, false)
        || !new VariablesSet(fx).getVarList().equals(F.list(z))) {
      return F.NIL;
    }
    // with exact coefficients common factors cancel reliably
    IExpr exact = engine.evaluate(F.Together(F.binaryAST2(S.SetPrecision, fx, F.CInfinity)));
    IExpr numerator = engine.evaluate(F.Numerator(exact));
    IExpr denominator = engine.evaluate(F.Denominator(exact));
    if (!numerator.isPolynomial(F.list(z)) || !denominator.isPolynomial(F.list(z))) {
      return F.NIL;
    }
    IExpr numeratorList = engine.evaluate(F.CoefficientList(numerator, z));
    IExpr denominatorList = engine.evaluate(F.CoefficientList(denominator, z));
    if (!numeratorList.isList() || !denominatorList.isList()
        || !((IAST) numeratorList).forAll(IExpr::isRational)
        || !((IAST) denominatorList).forAll(IExpr::isRational)) {
      return F.NIL;
    }
    final IAST top = (IAST) numeratorList;
    final IAST bottom = (IAST) denominatorList;
    final int degree = bottom.argSize() - 1;
    if (degree < 1 || degree > MAX_NUMERIC_DEGREE || top.argSize() - 1 > degree) {
      return F.NIL;
    }
    // the order of the pole at the origin
    int m = 0;
    while (bottom.get(m + 1).isZero()) {
      m++;
    }
    IASTAppendable sum = F.PlusAlloc(degree + 1);
    if (m < degree) {
      IExpr reduced = engine.evaluate(F.Expand(F.Divide(denominator, F.Power(z, F.ZZ(m)))));
      IExpr roots = engine.evaluate(F.binaryAST2(S.NSolve, F.Equal(reduced, F.C0), z));
      if (!roots.isList() || roots.argSize() != degree - m) {
        return F.NIL;
      }
      IExpr derivative = engine.evaluate(F.D(reduced, z));
      INumber[] poles = new INumber[degree - m];
      for (int i = 0; i < poles.length; i++) {
        engine.checkTimeLimit();
        IExpr root = ((IAST) roots).get(i + 1);
        if (!root.isList1() || !root.first().isRuleAST() || !root.first().second().isNumber()) {
          return F.NIL;
        }
        poles[i] = (INumber) root.first().second();
        for (int j = 0; j < i; j++) {
          if (isSamePole(poles[i], poles[j])) {
            return S.$Failed;
          }
        }
      }
      // all poles are compared first: the derivative is zero at a repeated one
      for (int i = 0; i < poles.length; i++) {
        engine.checkTimeLimit();
        IExpr residue = engine.evaluate(F.Divide(F.subst(numerator, z, poles[i]),
            F.Times(F.Power(poles[i], F.ZZ(m + 1)), F.subst(derivative, z, poles[i]))));
        if (!residue.isNumber()) {
          return F.NIL;
        }
        if (!residue.isZero()) {
          sum.append(F.Times(residue, F.Power(poles[i], n)));
        }
      }
    }
    // the Taylor coefficients of numerator/reduced at the origin
    IExpr[] taylor = new IExpr[m + 1];
    for (int k = 0; k <= m; k++) {
      engine.checkTimeLimit();
      IExpr value = k < top.argSize() ? top.get(k + 1) : F.C0;
      for (int j = 1; j <= k && m + j <= degree; j++) {
        value = F.Subtract(value, F.Times(bottom.get(m + j + 1), taylor[k - j]));
      }
      taylor[k] = engine.evaluate(F.Divide(value, bottom.get(m + 1)));
      if (!taylor[k].isZero()) {
        sum.append(F.Times(F.num(taylor[k].evalf()),
            F.DiscreteDelta(engine.evaluate(F.Subtract(n, F.ZZ(m - k))))));
      }
    }
    return engine.evaluate(sum);
  }

  private static boolean isSamePole(INumber a, INumber b) {
    double distance = Math.hypot(a.reDoubleValue() - b.reDoubleValue(),
        a.imDoubleValue() - b.imDoubleValue());
    return distance <= 1.0e-6 * Math.max(1.0, Math.hypot(a.reDoubleValue(), a.imDoubleValue()));
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return IFunctionEvaluator.ARGS_3_3;
  }

}
