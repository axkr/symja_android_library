package org.matheclipse.core.reflection.system;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ASTElementLimitExceeded;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * <pre>
 * ZTransform(expr, n, z)
 * </pre>
 */
public class ZTransform extends AbstractFunctionEvaluator {

  /** The number of terms which are subtracted from a transform at most. */
  private static final int MAX_INITIAL_TERMS = 20;

  public ZTransform() {}

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    if (ast.argSize() != 3) {
      return F.NIL;
    }

    IExpr expr = ast.arg1();
    IExpr n = ast.arg2();
    IExpr z = ast.arg3();

    if (!n.isVariable()) {
      return Errors.printMessage(ast.topHead(), "ivar", F.List(n), engine);
    }

    if (expr.isFree(n)) {
      // ZTransform(c, n, z) = c * z / (z - 1)
      return engine.evaluate(F.Times(expr, F.Divide(z, F.Subtract(z, F.C1))));
    }
    if (expr.equals(n)) {
      return F.Times(F.Power(F.Plus(F.CN1, z), F.CN2), z);
    }
    if (expr.isAST(S.UnitStep, 2) && expr.first().equals(n)) {
      // UnitStep(n) == 1 for n >= 0, so ZTransform(UnitStep(n), n, z) == ZTransform(1, n, z)
      return engine.evaluate(F.Divide(z, F.Subtract(z, F.C1)));
    }
    if (isStepPower(expr)) {
      // 0^k == 0 and 1^k == 1
      return engine.evaluate(F.ZTransform(expr.base(), n, z));
    }
    if (expr.isPlus()) {
      IExpr mapped = ((IAST) expr).mapThread(F.ZTransform(F.Slot1, n, z), 1);
      // For polynomial inputs in n, combine the partial results into a single
      // rational function (matches Mathematica's ZTransform output).
      if (engine.evaluate(F.PolynomialQ(expr, n)).isTrue()) {
        return engine.evaluate(F.Together(mapped));
      }
      return mapped;
    }

    IExpr impulse = impulseTransform(expr, n, z, engine);
    if (impulse.isPresent()) {
      return impulse;
    }

    ExponentialFactors exponentials = ExponentialFactors.split(expr, n, engine);
    if (exponentials != null && (exponentials.count > 1 || exponentials.offset)) {
      // like 3^(1+n) or 2^(1-n)*3^n, the forms of 3*3^n and 2*(3/2)^n
      IExpr scaled = exponentials.transform(n, z, engine);
      if (scaled.isPresent()) {
        return scaled;
      }
    }

    if (expr.isTimes()) {
      IExpr temp = times(engine, (IAST) expr, n, z);
      if (temp.isPresent()) {
        return temp;
      }
    } else if (expr.isPower()) {
      IExpr base = expr.base();
      IExpr exponent = expr.exponent();
      if (base.equals(n) && exponent.isInteger() && exponent.isPositive()) {
        // ZTransform(n^k, n, z) = (-z * d/dz)^k ZTransform(1, n, z) for integer k > 0
        int k = exponent.toIntDefault();
        if (k > 0) {
          return polynomialTransform(engine, k, F.C1, n, z);
        }
      }
      // Expand polynomial powers with a compound base, e.g. (1 + n)^2
      if (!expr.isExpanded()) {
        IExpr expanded = engine.evaluate(F.ExpandAll(expr));
        if (!expanded.equals(expr)) {
          return engine.evaluate(F.ZTransform(expanded, n, z));
        }
      }
    }

    // ==============================================================================
    // Time Shift Property - ZTransform(f(n + k)) and ZTransform(f(n - k))
    // Evaluates to: z^k * ZTransform(f(n)) - sum_{i=0}^{k-1} z^{k-i} * f(i) (for k > 0)
    // Evaluates to: z^k * ZTransform(f(n)) + sum_{i=0}^{-k-1} z^(-i) * f(i+k) (for k < 0)
    // ==============================================================================
    if (expr.isAST1()) {
      IAST function = (IAST) expr;
      if (function.arg1().isPlus()) {
        IAST plus = (IAST) function.arg1();
        IExpr nPart = F.C0;
        IExpr kPart = F.C0;
        boolean isValidShift = true;

        for (int i = 1; i < plus.size(); i++) {
          if (plus.get(i).equals(n)) {
            nPart = F.Plus(nPart, plus.get(i));
          } else if (plus.get(i).isInteger()) {
            kPart = F.Plus(kPart, plus.get(i));
          } else {
            isValidShift = false;
            break;
          }
        }

        if (isValidShift) {
          nPart = engine.evaluate(nPart);
          kPart = engine.evaluate(kPart);

          if (nPart.equals(n) && kPart.isInteger()) {
            int k = kPart.toIntDefault();
            if (k > 0) {
              IASTAppendable sum = F.PlusAlloc(k + 1);
              for (int i = 0; i < k; i++) {
                IExpr fi = function.setAtCopy(1, F.ZZ(i));
                sum.append(F.Times(F.CN1, F.Power(z, F.ZZ(k - i)), fi));
              }
              IExpr fn = function.setAtCopy(1, n);
              sum.append(F.Times(F.Power(z, F.ZZ(k)), F.ZTransform(fn, n, z)));
              return engine.evaluate(sum);
            } else if (k < 0) {
              IExpr initial = partialSum(function, n, z, -k, engine);
              if (initial.isPresent()) {
                IExpr fn = function.setAtCopy(1, n);
                return engine.evaluate(F.Plus(initial,
                    F.Times(F.Power(z, F.ZZ(k)), F.ZTransform(fn, n, z))));
              }
            }
          }
        }
      }
    }

    // ==============================================================================
    // STRICT MUTUAL RECURSION VALIDATION
    // Check if the expression contains an unknown/user-defined function of n
    // (e.g., a(Sqrt(n)) or Derivative(1)(a)(n)). If so, block the Sum fallback.
    // ==============================================================================
    boolean containsUnknownSequence = !expr.isFree(x -> {
      if (x.isAST() && !x.isFree(n)) {
        IExpr head = x.head();
        // Check for simple non-builtin symbol (e.g., a(n))
        if (head.isSymbol() && !head.isBuiltInSymbol()) {
          return true;
        }
        // Check for compound non-builtin heads (e.g., Derivative(1)(a)(n))
        if (head.isAST() && !head.isFree(y -> y.isSymbol() && !y.isBuiltInSymbol(), false)) {
          return true;
        }
      }
      return false;
    }, false);

    if (exponentials != null) {
      IExpr scaled = exponentials.transform(n, z, engine);
      if (scaled.isPresent()) {
        return scaled;
      }
    }

    if (!containsUnknownSequence) {
      // Fallback to definition: ZTransform(expr, n, z) = Sum(expr * z^(-n), {n, 0, Infinity})
      IExpr sumTerm = F.Times(expr, F.Power(z, F.Negate(n)));
      IExpr sum = F.Sum(sumTerm, F.List(n, F.C0, S.Infinity));
      IExpr evSum = engine.evaluate(sum);

      if (evSum.isPresent() && !evSum.isAST(S.Sum)) {
        return evSum;
      }
    }

    return F.NIL;
  }

  /**
   * The factors <code>c^(a*n+b)</code> of a product, with <code>c, a, b</code> free of
   * <code>n</code>: <code>expr == constant * ratio^n * rest</code>.
   */
  private static final class ExponentialFactors {
    final IExpr constant;
    final IExpr ratio;
    final IExpr rest;
    /** The number of exponential factors. */
    final int count;
    /** Whether an exponent has a constant part <code>b != 0</code>. */
    final boolean offset;

    private ExponentialFactors(IExpr constant, IExpr ratio, IExpr rest, int count,
        boolean offset) {
      this.constant = constant;
      this.ratio = ratio;
      this.rest = rest;
      this.count = count;
      this.offset = offset;
    }

    /** {@code null} if <code>expr</code> has no exponential factor. */
    static ExponentialFactors split(IExpr expr, IExpr n, EvalEngine engine) {
      if (!expr.isTimes() && !expr.isPower()) {
        return null;
      }
      IAST factors = expr.isTimes() ? (IAST) expr : F.Times(expr);
      IASTAppendable constant = F.TimesAlloc(factors.size());
      IASTAppendable ratio = F.TimesAlloc(factors.size());
      IASTAppendable rest = F.TimesAlloc(factors.size());
      int count = 0;
      boolean offset = false;
      for (int i = 1; i < factors.size(); i++) {
        IExpr factor = factors.get(i);
        if (factor.isFree(n)) {
          constant.append(factor);
          continue;
        }
        if (factor.isPower() && factor.base().isFree(n) && !factor.base().isZero()) {
          IExpr exponent = factor.exponent();
          IExpr a = engine.evaluate(F.D(exponent, n));
          if (a.isFree(n) && !a.isZero()) {
            IExpr b = engine.evaluate(F.subst(exponent, n, F.C0));
            count++;
            offset |= !b.isZero();
            constant.append(F.Power(factor.base(), b));
            ratio.append(F.Power(factor.base(), a));
            continue;
          }
        }
        rest.append(factor);
      }
      if (count == 0) {
        return null;
      }
      return new ExponentialFactors(engine.evaluate(constant.oneIdentity1()),
          engine.evaluate(ratio.oneIdentity1()), rest.oneIdentity1(), count, offset);
    }

    /**
     * <code>ZTransform(constant*ratio^n*rest(n)) = constant*G(z/ratio)</code>, where
     * <code>G</code> is the transform of <code>rest</code>.
     */
    @AllowNIL
    IExpr transform(IExpr n, IExpr z, EvalEngine engine) {
      IExpr g = engine.evaluate(F.ZTransform(rest, n, z));
      if (!g.isFree(x -> x.isAST(S.ZTransform) || x.isAST(S.Sum), true)) {
        return F.NIL;
      }
      return engine.evaluate(
          F.Together(F.Times(constant, F.subst(g, z, F.Divide(z, ratio)))));
    }
  }

  /**
   * <code>Sum(f*z^(-n), {n, 0, m-1})</code>
   *
   * @return {@link F#NIL} if a value of <code>f</code> isn't finite
   */
  private static @AllowNIL IExpr partialSum(IExpr f, IExpr n, IExpr z, int m, EvalEngine engine) {
    if (m > Config.MAX_AST_SIZE) {
      ASTElementLimitExceeded.throwIt(m);
    }
    IASTAppendable sum = F.PlusAlloc(m);
    for (int i = 0; i < m; i++) {
      engine.checkTimeLimit();
      IExpr value = engine.evaluate(F.subst(f, n, F.ZZ(i)));
      if (value.isIndeterminate() || value.isDirectedInfinity()) {
        return F.NIL;
      }
      sum.append(F.Times(value, F.Power(z, F.ZZ(-i))));
    }
    return engine.evaluate(sum);
  }

  /**
   * The transform of <code>f(n)*DiscreteDelta(n-m)</code>, also with <code>KroneckerDelta(n-m)</code>
   * or <code>KroneckerDelta(n,m)</code>, for an integer <code>m</code>: the single term
   * <code>f(m)*z^(-m)</code>, or <code>0</code> for a negative <code>m</code>. The difference may have
   * a numeric factor, <code>DiscreteDelta(a*n-b)</code> is <code>0</code> if <code>b/a</code> is no
   * integer. For a symbol <code>m</code> free of <code>n</code> the term has the factor
   * <code>UnitStep(m)</code>.
   */
  private static @AllowNIL IExpr impulseTransform(IExpr expr, IExpr n, IExpr z,
      EvalEngine engine) {
    final IAST factors = expr.isTimes() ? (IAST) expr : F.Times(expr);
    for (int i = 1; i < factors.size(); i++) {
      final IExpr factor = factors.get(i);
      IExpr difference;
      if (factor.isAST(S.DiscreteDelta, 2) || factor.isAST(S.KroneckerDelta, 2)) {
        difference = factor.first();
      } else if (factor.isAST(S.KroneckerDelta, 3)) {
        difference = F.Subtract(factor.first(), factor.second());
      } else {
        continue;
      }
      // difference == slope*n + constant
      final IExpr constant = engine.evaluate(F.subst(difference, n, F.C0));
      final IExpr slope = engine.evaluate(F.Expand(F.Divide(F.Subtract(difference, constant), n)));
      if (!slope.isFree(n) && difference.isPolynomial(n)) {
        final IExpr sum = impulsesAtRoots(factors.removeAtCopy(i).oneIdentity1(),
            engine.evaluate(difference), n, z, engine);
        if (sum.isPresent()) {
          return sum;
        }
      }
      if (!slope.isRational() || slope.isZero()) {
        continue;
      }
      final IExpr position =
          engine.evaluate(F.Expand(F.Divide(F.Negate(constant), slope)));
      if (position.isRational() && (position.isNegative() || !position.isInteger())) {
        return F.C0;
      }
      if (!position.isInteger() && !position.isVariable()) {
        continue;
      }
      final IExpr value =
          engine.evaluate(F.subst(factors.removeAtCopy(i).oneIdentity1(), n, position));
      if (value.isIndeterminate() || value.isDirectedInfinity()) {
        return F.NIL;
      }
      final IExpr term = F.Times(value, F.Power(z, F.Negate(position)));
      return engine.evaluate(position.isInteger() ? term : F.Times(term, F.UnitStep(position)));
    }
    return F.NIL;
  }

  /**
   * The transform of <code>f(n)*DiscreteDelta(p(n))</code> for a polynomial <code>p</code> with
   * rational coefficients: the sum of <code>f(m)*z^(-m)</code> over the integer roots
   * <code>m &gt;= 0</code> of <code>p</code>, which are the roots of its linear factors.
   *
   * @return {@link F#NIL} if a coefficient isn't rational or <code>f</code> has no value at a root
   */
  private static @AllowNIL IExpr impulsesAtRoots(IExpr f, IExpr polynomial, IExpr n, IExpr z,
      EvalEngine engine) {
    final IExpr coefficients = engine.evaluate(F.CoefficientList(polynomial, n));
    if (!coefficients.isList() || !((IAST) coefficients).forAll(IExpr::isRational)) {
      return F.NIL;
    }
    final IExpr factored = engine.evaluate(F.Factor(polynomial));
    final IASTAppendable sum = F.PlusAlloc(4);
    for (IExpr factor : factored.isTimes() ? (IAST) factored : F.Times(factored)) {
      final IExpr base = factor.isPower() ? factor.base() : factor;
      final IExpr[] linear = base.linear(n);
      if (linear == null || linear[1].isZero()) {
        continue;
      }
      final IExpr root = engine.evaluate(F.Divide(F.Negate(linear[0]), linear[1]));
      if (root.isInteger() && !root.isNegative()) {
        final IExpr value = engine.evaluate(F.subst(f, n, root));
        if (value.isIndeterminate() || value.isDirectedInfinity()) {
          return F.NIL;
        }
        sum.append(F.Times(value, F.Power(z, F.Negate(root))));
      }
    }
    return engine.evaluate(sum.oneIdentity0());
  }

  private IExpr times(EvalEngine engine, IAST timesAST, IExpr n, IExpr z) {
    IASTAppendable constantArgs = F.TimesAlloc();
    IASTAppendable nArgs = F.TimesAlloc();
    for (int indx = 1; indx < timesAST.size(); indx++) {
      IExpr arg = timesAST.get(indx);
      if (arg.isFree(n)) {
        constantArgs.append(arg);
      } else {
        nArgs.append(arg);
      }
    }

    if (constantArgs.argSize() > 0) {
      IExpr constantPart = constantArgs.argSize() == 1 ? constantArgs.arg1() : constantArgs;
      IExpr nPart = nArgs.argSize() == 1 ? nArgs.arg1() : nArgs;
      return engine.evaluate(F.Times(constantPart, F.ZTransform(nPart, n, z)));
    }

    // ==============================================================================
    // Higher-Order Polynomial Transform
    // ZTransform(n^k * f(n), n, z) = (-z * d/dz)^k ZTransform(f(n), n, z)
    // ==============================================================================
    int kExponent = 0;
    IASTAppendable restNArgs = F.TimesAlloc();
    for (int i = 1; i <= timesAST.argSize(); i++) {
      IExpr arg = timesAST.get(i);
      if (kExponent == 0 && arg.equals(n)) {
        kExponent = 1;
      } else if (kExponent == 0 && arg.isPower() && arg.first().equals(n)
          && arg.second().isInteger()) {
        int k = arg.second().toIntDefault();
        // Only trigger derivative expansion for positive integer powers (n^1, n^2, n^3...)
        if (k > 0) {
          kExponent = k;
        } else {
          restNArgs.append(arg);
        }
      } else {
        restNArgs.append(arg);
      }
    }

    if (kExponent > 0) {
      IExpr f_n;
      if (restNArgs.argSize() == 0) {
        f_n = F.C1;
      } else if (restNArgs.argSize() == 1) {
        f_n = restNArgs.arg1();
      } else {
        f_n = restNArgs;
      }
      return polynomialTransform(engine, kExponent, f_n, n, z);
    }

    IExpr delayed = delayedTransform(engine, timesAST, n, z);
    if (delayed.isPresent()) {
      return delayed;
    }

    // Expand polynomials multiplied by functions (e.g., (1+n)^2 * f(n))
    // So ZTransformRules.m can properly match n^2 * f(n) and calculate the derivatives
    if (!timesAST.isExpanded()) {
      IExpr expanded = engine.evaluate(F.ExpandAll(timesAST));
      if (expanded.equals(timesAST)) {
        // Expansion did not change the expression, avoid infinite recursion
        return F.NIL;
      }
      return engine.evaluate(F.ZTransform(expanded, n, z));
    }
    return F.NIL;
  }

  /** Whether the transform is evaluated and has neither a special function nor a sum. */
  private static boolean isElementary(IExpr transform) {
    return transform.isFree(x -> x.isAST(S.ZTransform) || x.isAST(S.Sum) || x.isAST(S.Gamma)
        || x.isAST(S.HurwitzLerchPhi) || x.isAST(S.LerchPhi) || x.isAST(S.PolyLog)
        || x.isAST(S.Hypergeometric1F1) || x.isAST(S.Hypergeometric2F1)
        || x.isAST(S.HypergeometricPFQ), true);
  }

  /** <code>UnitStep(x)^k</code> for a positive integer <code>k</code>, which is the step itself. */
  private static boolean isStepPower(IExpr expr) {
    return expr.isPower() && expr.base().isAST(S.UnitStep, 2) && expr.exponent().isInteger()
        && expr.exponent().isPositive();
  }

  /**
   * The transform of a product with a factor <code>UnitStep(n-m)</code>, for an integer
   * <code>m</code>: <code>ZTransform(f(n)*UnitStep(n-m), n, z) == z^(-m)*ZTransform(f(n+m), n, z)
   * </code>. A step at <code>m &lt;= 0</code> is 1 for all <code>n &gt;= 0</code>.
   */
  private static @AllowNIL IExpr delayedTransform(EvalEngine engine, IAST timesAST, IExpr n,
      IExpr z) {
    int m = Config.INVALID_INT;
    IASTAppendable rest = F.TimesAlloc(timesAST.argSize());
    for (int i = 1; i < timesAST.size(); i++) {
      IExpr factor = timesAST.get(i);
      IExpr step = isStepPower(factor) ? factor.base() : factor;
      if (step.isAST(S.UnitStep, 2)) {
        IExpr offset = engine.evaluate(F.Subtract(n, step.first()));
        int start = offset.isInteger() ? offset.toIntDefault() : Config.INVALID_INT;
        if (F.isPresent(start)) {
          // the last step decides
          m = Math.max(m, Math.max(start, 0));
          continue;
        }
      }
      rest.append(factor);
    }
    if (F.isNotPresent(m)) {
      return F.NIL;
    }
    IExpr f = rest.oneIdentity1();
    if (m == 0) {
      return engine.evaluate(F.ZTransform(f, n, z));
    }
    IExpr delay = F.Power(z, F.ZZ(-m));
    IExpr transform =
        engine.evaluate(F.ZTransform(engine.evaluate(F.subst(f, n, F.Plus(n, F.ZZ(m)))), n, z));
    if (m <= MAX_INITIAL_TERMS && !isElementary(transform)) {
      // the full transform without its first terms, like E^(1/z)-1-1/z for UnitStep(n-2)/n!
      IExpr full = engine.evaluate(F.ZTransform(f, n, z));
      if (isElementary(full)) {
        IExpr initial = partialSum(f, n, z, m, engine);
        if (initial.isPresent()) {
          return engine.evaluate(F.Subtract(full, initial));
        }
      }
    }
    return engine.evaluate(transform.isPlus() //
        ? ((IAST) transform).map(term -> F.Times(delay, term))
        : F.Times(delay, transform));
  }

  /**
   * Apply the polynomial-multiplication property
   * <code>ZTransform(n^k * f(n), n, z) == (-z * d/dz)^k ZTransform(f(n), n, z)</code>.
   *
   * @param k a positive integer exponent
   * @param f_n the remaining factor <code>f(n)</code> (or {@link F#C1})
   */
  private IExpr polynomialTransform(EvalEngine engine, int k, IExpr f_n, IExpr n, IExpr z) {
    // Use a secure dummy variable for differentiation.
    // If 'z' is a compound fractional expression like (1/s), D(..., 1/s) is invalid!
    IExpr zSym = z.isSymbol() ? z : F.Dummy("zDummy");
    IExpr result = engine.evaluate(F.ZTransform(f_n, n, zSym));

    // Iteratively apply the (-z * D(..., z)) operator k times
    for (int i = 0; i < k; i++) {
      result = engine.evaluate(F.Times(F.CN1, zSym, F.D(result, zSym)));
    }

    // Safely project the solved derivative result back onto the original compound variable
    if (!zSym.equals(z)) {
      result = engine.evaluate(F.subst(result, zSym, z));
    }
    if (f_n.isOne()) {
      // Pure power ZTransform(n^k, n, z) is a rational function of z. Together first so that
      // higher-order derivatives (n^4, ...) collapse into a single fraction that Simplify alone
      // would otherwise leave expanded. (Only for the pure-power case, to avoid reshuffling the
      // symbolic D(ZTransform(f(n),...)) forms produced when f(n) is an unknown sequence.)
      result = engine.evaluate(F.Together(result));
    }
    return engine.evaluate(F.Simplify(result));
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return IFunctionEvaluator.ARGS_3_3;
  }

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    super.setUp(newSymbol);
  }
}
