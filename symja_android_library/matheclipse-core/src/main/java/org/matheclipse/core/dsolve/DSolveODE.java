package org.matheclipse.core.dsolve;

import org.matheclipse.core.annotation.AllowNIL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import org.matheclipse.core.basic.MachineProfile;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.SpecialFunctionIdentities;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IComplex;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.reflection.system.DSolve;
import org.matheclipse.core.reflection.system.Eliminate;

/**
 * The scalar ordinary differential equation cascade of {@link DSolve}.
 */
final class DSolveODE {

  private DSolveODE() {}

  /**
   * Note: We set a maximum derivative order to prevent infinite recursion in pathological cases.
   * This is a safeguard and can be adjusted as needed.
   */
  /** Beyond this the relation raised to that power is larger than Solve can use. */
  private static final int MAX_EXPONENTIATION_POWER = 12;

  /**
   * How deep in the cascade an inhomogeneous equation is still solved through its homogeneous one.
   * The homogeneous equation has no forcing term, so the method cannot enter itself; this bounds
   * the work a nested equation does before it is declined.
   */
  private static final int MAX_VARIATION_DEPTH = 2;

  /** How long a condition at a point the solution does not reach may take to read as a limit. */
  private static final int LIMIT_AT_CONDITION_SECONDS = 3;

  /** Beyond this, deciding whether the exactness test vanishes costs more than it is worth. */
  private static final int MAX_EXACT_DIFFERENCE_LEAF_COUNT = 100;

  static final int MAX_DERIVATIVE_ORDER = 10;

  /** How deep in the cascade the reduction of a Riccati equation is still attempted. */
  private static final int MAX_RICCATI_DEPTH = 3;

  /** How big the coefficient of the equation that reduction leaves may be. */
  private static final int MAX_RICCATI_LEAF_COUNT = 60;

  /** How close to zero a guessed particular solution's residual must come at a sample point. */
  private static final double RICCATI_NUMERIC_TOLERANCE = 1.0e-9;

  /** Above this size the separable candidate is not offered to {@code Factor}. */
  private static final int MAX_SEPARABLE_FACTOR_LEAF_COUNT = 100;

  /** How long {@code Solve} may work on a separated equation. */
  private static final int SOLVE_SEPARATED_SECONDS = 3;

  static IExpr odeExact(EvalEngine engine, IExpr m, IExpr n, IExpr x, IExpr y, IExpr C_1) {
    IExpr f_xy_real = exactPotential(engine, m, n, x, y);
    if (f_xy_real.isPresent()) {
      IExpr equation = F.Equal(f_xy_real, C_1);

      // Attempt to extract explicit y(x) from the implicit equation
      return singleOrList(
          DSolveUtil.extractSolveResults(engine.evaluate(F.SolveDistinct(equation, F.List(y)))));
    }
    return F.NIL;
  }

  /**
   * The only element of <code>roots</code>, all of them as a list if there are more, or
   * {@link F#NIL} if there are none.
   */
  private static IExpr singleOrList(IAST roots) {
    if (roots.argSize() == 1) {
      return roots.arg1();
    } else if (roots.argSize() > 1) {
      return roots;
    }
    return F.NIL;
  }

  /**
   * The potential <code>f(x,y)</code> of an exact equation <code>M + N*y' == 0</code>, whose level
   * curves <code>f == C</code> are its solutions, or {@link F#NIL} if the equation is not exact or
   * an integral does not close.
   */
  // CPD-OFF root collection of two solution methods with different follow-up
  private static IExpr exactPotential(EvalEngine engine, IExpr m, IExpr n, IExpr x, IExpr y) {
    // Substitute y(x) with a dummy variable Y to treat it as an independent variable
    // for partial differentiation and integration without triggering the chain rule.
    IExpr yDummy = F.Dummy("Y");
    IExpr mDummy = F.subst(m, y, yDummy);
    IExpr nDummy = F.subst(n, y, yDummy);

    // Check for exactness: dM/dY == dN/dx
    IExpr dMdy = engine.evaluate(F.D(mDummy, yDummy));
    IExpr dNdx = engine.evaluate(F.D(nDummy, x));

    IExpr diff = engine.evaluate(F.Subtract(dMdy, dNdx));
    // CPD-ON

    // A pair can be exact without saying so in the form it arrives in, and the integrating factor
    // method hands this one a pair it has just multiplied by mu. The cheap test comes first.
    if (diff.isZero()
        || (diff.leafCount() < MAX_EXACT_DIFFERENCE_LEAF_COUNT && isVanishing(diff, engine))) {
      // f(x,Y) = Integrate(M, x)
      IExpr intM = DSolveContext.integrate(mDummy, x, engine);
      if (intM.isNIL()) {
        return F.NIL;
      }

      // N - d/dY(intM)
      IExpr dIntMdy = engine.evaluate(F.D(intM, yDummy));
      // Simplify before integrating: for an exact equation g'(Y) is free of `x`, but it is not
      // necessarily in that form yet - Integrate() may return the antiderivative of M as a power
      // of the linear factor (for example Integrate(Y^2+2*x*Y, x) as Y*(2*x+Y)^2/4), and
      // integrating the unexpanded difference over Y then adds an `x` dependent term to g(Y)
      // (here -2/3*x^3), which is not a constant of the Y integration and breaks the implicit
      // solution.
      IExpr gPrime = engine.evaluate(F.Simplify(F.Subtract(nDummy, dIntMdy)));

      // g(Y) = Integrate(gPrime, Y)
      IExpr gy = DSolveContext.integrate(gPrime, yDummy, engine);
      if (gy.isNIL()) {
        return F.NIL;
      }

      // The implicit solution is intM + gy = C_1
      IExpr f_xy = engine.evaluate(F.Plus(intM, gy));

      // Substitute y(x) back
      return F.subst(f_xy, yDummy, y);
    }
    return F.NIL;
  }

  /**
   * Solves homogeneous first-order ODEs by applying the substitution y = v * x to reduce the
   * equation to a separable form.
   */
  static IExpr odeHomogeneous(EvalEngine engine, IExpr m, IExpr n, IExpr x, IExpr y, IExpr C_1) {
    IExpr v = F.Dummy("v");
    IExpr normalizedM = homogeneousReduction(engine, m, n, x, y, v);
    if (normalizedM.isNIL()) {
      return F.NIL;
    }
    // Try to solve the transformed equation using the existing separable solver
    IExpr vSol = odeSeparable(engine, normalizedM, F.C1, x, v, C_1);

    if (vSol.isPresent()) {
      // odeSeparable has already solved for v, so undoing the substitution y == v*x is a
      // multiplication. Replacing v by y/x in a result which no longer contains v, and then asking
      // for y, left this method unable to return anything at all.
      IAST branches = DSolveUtil.stripConditionalExpression(vSol).makeList();
      IASTAppendable results = F.ListAlloc(branches.argSize());
      for (int i = 1; i <= branches.argSize(); i++) {
        IExpr branch = branches.get(i);
        if (!branch.isFree(v, true)) {
          continue;
        }
        results.append(engine.evaluate(F.Expand(F.Times(x, branch))));
      }
      return singleOrList(results);
    }
    return F.NIL;
  }

  /**
   * The equation <code>v' == -normalizedM</code> which the substitution <code>y == v*x</code>
   * leaves, or {@link F#NIL} if the equation is not homogeneous and the substitution does not
   * separate it.
   */
  private static IExpr homogeneousReduction(EvalEngine engine, IExpr m, IExpr n, IExpr x, IExpr y,
      IExpr v) {

    IExpr mSub = F.subst(m, y, F.Times(x, v));
    IExpr nSub = F.subst(n, y, F.Times(x, v));

    // Transform to separable: M_v dx + N_v dv = 0 => (mSub + v * nSub) dx + (x * nSub) dv = 0
    IExpr m_v = engine.evaluate(F.Plus(mSub, F.Times(v, nSub)));
    IExpr n_v = engine.evaluate(F.Times(x, nSub));

    // Normalize so that the coefficient of dv is exactly 1
    IExpr normalizedM = engine.evaluate(F.Factor(F.Divide(m_v, n_v)));

    // The substitution only separates the variables when the equation really is homogeneous, which
    // is the case exactly when x drops out of dv/dx == -normalizedM apart from the factor 1/x.
    // Without this test an equation which is not homogeneous is still handed to the separable
    // solver, whose integrand then contains both variables: y'(x) == Sqrt(y(x)^4/2 + C(1)) sent
    // Integrate into a surd rationalization it did not return from.
    IExpr scaled = engine.evaluate(F.Simplify(F.Times(x, normalizedM)));
    if (!scaled.isFree(x)) {
      // An equation homogeneous of degree zero has x*normalizedM a function of v alone, but a
      // radical does not collapse to one while x is still a symbol: Sqrt(x^2*(1+v^2))/x is
      // Sqrt(1+v^2) only where x is positive, which is what PowerExpand assumes and what the
      // substitution y == v*x is entitled to. Without this the equations whose reduction leaves a
      // radical -- x*y' == y + Sqrt(x^2+y^2) and its relatives -- looked inhomogeneous and were
      // left to methods which do not answer them.
      // Cancel, because what the expansion leaves need not have x cancelled out yet:
      // (-v^(3/2)*x)/(x - Sqrt(v)*x) from y' == y/(x - Sqrt(x*y)).
      IExpr expanded = engine.evaluate(F.Cancel(F.PowerExpand(scaled)));
      if (!expanded.isFree(x)) {
        return F.NIL;
      }
      scaled = expanded;
      // and the equation which is integrated below is written with them collapsed too
      normalizedM = engine.evaluate(F.Divide(scaled, x));
    }
    return normalizedM;
  }

  /**
   * Solves ODEs by finding an integrating factor to make the equation exact.
   */
  static IExpr odeIntegratingFactor(EvalEngine engine, IExpr m, IExpr n, IExpr x, IExpr y,
      IExpr C_1) {
    IExpr mu = integratingFactor(engine, m, n, x, y);
    if (mu.isNIL()) {
      return F.NIL;
    }
    IExpr exactM = engine.evaluate(F.Times(mu, m));
    IExpr exactN = engine.evaluate(F.Times(mu, n));
    // The equation is now exact, pass it back to our exact solver
    return odeExact(engine, exactM, exactN, x, y, C_1);
  }

  /**
   * An integrating factor of <code>M + N*y' == 0</code> depending on <code>x</code> alone or on
   * <code>y</code> alone, or {@link F#NIL}.
   */
  // CPD-OFF root collection of two solution methods with different follow-up
  private static IExpr integratingFactor(EvalEngine engine, IExpr m, IExpr n, IExpr x, IExpr y) {
    // Substitute y(x) with a dummy variable Y for partial derivatives
    IExpr yDummy = F.Dummy("Y");
    IExpr mDummy = F.subst(m, y, yDummy);
    IExpr nDummy = F.subst(n, y, yDummy);

    IExpr dMdy = engine.evaluate(F.D(mDummy, yDummy));
    IExpr dNdx = engine.evaluate(F.D(nDummy, x));

    // Case 1: Integrating factor depends only on x
    // Check if (dM/dy - dN/dx) / N == f(x)
    // Cancelled, because the ratio is a function of x alone only after the common factor goes:
    // CPD-ON
    // x^3 + y/x + (y^2 + Log(x))*y' == 0 is exact as it stands, but the coefficient of y' is
    // cleared of its denominator before it arrives here, and the pair which arrives is not. Its
    // integrating factor is 1/x, and the ratio which says so reads
    // (-Y^2 - Log(x))/(x*(Y^2 + Log(x))) until it is cancelled.
    IExpr diff1 = cancel(F.Divide(F.Subtract(dMdy, dNdx), nDummy), engine);

    if (diff1.isPresent() && diff1.isFree(yDummy)) {
      IExpr exponent1 = DSolveContext.integrate(diff1, x, engine);
      if (exponent1.isNIL()) {
        return F.NIL;
      }
      return engine.evaluate(F.Exp(exponent1));
    }

    // Case 2: Integrating factor depends only on y
    // Check if (dN/dx - dM/dy) / M == g(y)
    IExpr diff2 = cancel(F.Divide(F.Subtract(dNdx, dMdy), mDummy), engine);

    if (diff2.isPresent() && diff2.isFree(x)) {
      IExpr exponent2 = DSolveContext.integrate(diff2, yDummy, engine);
      if (exponent2.isNIL()) {
        return F.NIL;
      }
      IExpr muDummy = engine.evaluate(F.Exp(exponent2));

      // Substitute back y(x) into the integrating factor
      return engine.evaluate(F.subst(muDummy, yDummy, y));
    }

    return F.NIL;
  }

  /**
   * The integrating factor <code>x^p*y^q</code> which makes <code>M + N*y' == 0</code> exact, or
   * {@link F#NIL}.
   *
   * <p>
   * Exactness asks <code>M_y + q*M/y == N_x + p*N/x</code>, which is linear in the two exponents
   * and has to hold for every <code>x</code> and <code>y</code>: cleared of its denominators,
   * {@link S#SolveAlways} reads the exponents off the coefficients. This is the factor of the
   * textbook equations whose <code>M</code> and <code>N</code> are monomial sums, for example
   * <code>y + x*y^2 + (x - x^2*y)*y' == 0</code> with <code>1/(x^2*y^2)</code>.
   */
  private static IExpr powerIntegratingFactor(EvalEngine engine, IExpr m, IExpr n, IExpr dMdy,
      IExpr dNdx, IExpr x, IExpr yDummy, IExpr y) {
    if (m.isZero() || n.isZero()) {
      return F.NIL;
    }
    IExpr p = F.Dummy("p");
    IExpr q = F.Dummy("q");
    // x*y*(M_y - N_x) - p*y*N + q*x*M == 0
    IExpr equation = F.Equal(F.Plus(F.Times(x, yDummy, F.Subtract(dMdy, dNdx)), //
        F.Times(F.CN1, p, yDummy, n), //
        F.Times(q, x, m)), F.C0);
    IExpr solutions;
    try {
      // exponents which don't exist only mean that the factor has another form: no message
      solutions = engine.evalQuiet(F.binaryAST2(S.SolveAlways, equation, F.list(x, yDummy)));
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    }
    if (!solutions.isListOfLists() || solutions.isEmpty()) {
      return F.NIL;
    }
    IExpr exponents = solutions.first();
    IExpr pValue = engine.evaluate(F.subst(p, (IAST) exponents));
    IExpr qValue = engine.evaluate(F.subst(q, (IAST) exponents));
    if (!pValue.isNumber() || !qValue.isNumber() || (pValue.isZero() && qValue.isZero())) {
      return F.NIL;
    }
    return engine.evaluate(F.Times(F.Power(x, pValue), F.Power(y, qValue)));
  }

  /**
   * Sorts {@code quotient} into a factor free of {@code y} and one free of {@code x}, which is what
   * separating the variables needs.
   *
   * @return the two factors, or {@code null} if the expression does not split into them
   */
  private static IExpr[] separateFactors(EvalEngine engine, IExpr quotient, IExpr x, IExpr y) {
    if (quotient.isFree(y)) {
      return new IExpr[] {quotient, F.C1};
    }
    IAST timesAST = quotient.isTimes() ? (IAST) quotient : F.Times(quotient);
    IASTAppendable fx = F.TimesAlloc(timesAST.argSize());
    IASTAppendable gy = F.TimesAlloc(timesAST.argSize());
    timesAST.forEach(expr -> {
      if (expr.isFree(y)) {
        fx.append(expr);
      } else if (expr.isPower() && expr.exponent().isPlus() && expr.base().isFree(x)
          && expr.base().isFree(y)
          && ((IAST) expr.exponent()).forAll(term -> term.isFree(x) || term.isFree(y))) {
        // E^(2*x-y) is E^(2*x)*E^(-y)
        IAST[] terms = ((IAST) expr.exponent()).filter(term -> term.isFree(y));
        fx.append(F.Power(expr.base(), terms[0].oneIdentity0()));
        gy.append(F.Power(expr.base(), terms[1].oneIdentity0()));
      } else {
        gy.append(expr);
      }
    });
    IExpr fxExpr = engine.evaluate(fx);
    IExpr gyExpr = engine.evaluate(gy);
    if (fxExpr.isNIL() || gyExpr.isNIL() || !gyExpr.isFree(x)) {
      // A factor which contains both variables is not separated by sorting it into one side. Its
      // reciprocal would be integrated over y with x still in it, and the equation that came out
      // of that would not be the one that was asked about.
      return null;
    }
    return new IExpr[] {fxExpr, gyExpr};
  }

  /** Whether each factor of the expression is a function of <code>x</code> or of <code>y</code>. */
  static boolean isSeparated(IExpr expr, IExpr x, IExpr y, EvalEngine engine) {
    return separateFactors(engine, expr, x, y) != null;
  }

  /**
   * The two factors <code>{f(x), g(y)}</code> of <code>m/n == f(x)*g(y)</code>, or
   * <code>null</code> if the quotient does not separate.
   */
  private static IExpr[] separation(EvalEngine engine, IExpr m, IExpr n, IExpr x, IExpr y) {
    IExpr quotient = n.isOne() ? m : engine.evaluate(F.Divide(m, n));
    IExpr[] parts = separateFactors(engine, quotient, x, y);
    if (parts == null && quotient.leafCount() <= MAX_SEPARABLE_FACTOR_LEAF_COUNT) {
      // A sum never sorts into an x part and a y part, but the sum of a separable equation
      // factors into one: x^2*y'(x) == 1 - x^2 + y(x)^2 - x^2*y(x)^2 arrives fully expanded.
      IExpr factored = engine.evaluate(F.Factor(quotient));
      if (factored.isPresent() && !factored.equals(quotient)) {
        parts = separateFactors(engine, factored, x, y);
      }
      if (parts == null) {
        // A root of a product of the two is one factor as it stands and separates only where both
        // are positive, which is what PowerExpand assumes: y'(x) == 3*Sqrt(x*y(x)) is a separable
        // equation whose right hand side is a single Power.
        IExpr expanded = engine.evaluate(F.PowerExpand(quotient));
        if (expanded.isPresent() && !expanded.equals(quotient)) {
          parts = separateFactors(engine, expanded, x, y);
        }
      }
    }
    return parts;
  }

  static IExpr odeSeparable(EvalEngine engine, IExpr m, IExpr n, IExpr x, IExpr y, IExpr C_1) {
    return odeSeparable(engine, m, n, x, y, C_1, null);
  }

  /**
   * The separable solver, with the option of naming the constant of separation before the relation
   * is solved for <code>y</code> rather than after.
   *
   * @param point <code>{x0, y0}</code> of a condition <code>y(x0) == y0</code>, or
   *        <code>null</code> for the general solution. The relation reads
   *        <code>G(y) == F(x) + C</code>, so the condition names the constant by evaluation, and
   *        the inversion which follows has numbers where it would have had <code>C</code>. That is
   *        the difference between a cubic in <code>y</code> which can be solved and one which
   *        cannot: the constant is buried under a square root and inside a cube root, and asking
   *        for it back afterwards is what fails.
   */
  static IExpr odeSeparable(EvalEngine engine, IExpr m, IExpr n, IExpr x, IExpr y, IExpr C_1,
      IExpr[] point) {
    // y' == -m/n separates whenever the quotient does, so the coefficient of y' is divided out
    // first. Only the pair (m, n) as a whole is exact, which is why the division stays local to
    // this method and the other members of the cascade keep seeing the pair.
    IExpr[] parts = separation(engine, m, n, x, y);
    if (parts != null) {
      IExpr fxExpr = parts[0];
      IExpr gyExpr = parts[1];
      gyExpr = DSolveContext.integrate(gyExpr.inverse(), y, engine);
      // Separating the variables is only half of the method: the result still has to be solved
      // for y. An elliptic integral cannot be, and asking Eliminate to try is where
      // y''(x) == y(x)^3 with initial conditions used to run without ever returning.
      if (!DSolveContext.isUsable(gyExpr)) {
        return F.NIL;
      }
      IExpr fxIntegral = DSolveContext.integrate(F.Times(F.CN1, fxExpr), x, engine);
      if (fxIntegral.isNIL()) {
        return F.NIL;
      }
      IExpr constant =
          point == null ? C_1 : separationConstant(engine, gyExpr, fxIntegral, x, y, point);
      if (constant.isNIL()) {
        return F.NIL;
      }
      fxExpr = S.Plus.of(engine, fxIntegral, constant);
      if (!DSolveContext.isUsable(fxExpr)) {
        return F.NIL;
      }
      IExpr yEquation = S.Subtract.of(engine, gyExpr, fxExpr);
      // Every branch, not the first one. A relation of second degree in y is two functions, and
      // which of the two an initial condition picks is not known here: y'(x) == (2 - E^x)/(3 + 2y)
      // separates into (y + 3/2)^2 == ..., whose minus branch cannot meet y(0) == 0 and whose plus
      // branch can. Keeping one of them turned that equation, and six more of its kind, into an
      // equation with no solution.
      // Each attempt is filtered before the next is skipped. An inversion which answers with
      // something still carrying y is no answer, and letting it stand as one is what stopped the
      // methods below from ever being reached for the equations whose relation has a lone y in it
      // beside a logarithm.
      IExpr direct =
          usableBranches(engine, Eliminate.extractVariable(yEquation, y, true, engine), y);
      // An inverse function of a quotient with a radical in it, ArcTanh(y/Sqrt(a+y^2)) == x + c,
      // is solved as it stands by clearing the radical, and that answers with
      // Sqrt(a)*Tanh(x+c)/Sqrt(1-Tanh(x+c)^2). The inverse hyperbolic reading below gives
      // Sqrt(a)*Sinh(x+c) for it, so that reading is asked first and the direct answer is kept
      // for when it has none.
      boolean radicalInverse = direct.isPresent() && hasInverseOfRadical(gyExpr, y);
      IExpr result = radicalInverse ? F.NIL : direct;
      if (result.isNIL()) {
        // The antiderivative is not always in a form the equation can be solved for y in. A sum
        // of logarithms is the usual case: Integrate answers 1/(1-y^2) with
        // -Log(1-y)/2 + Log(1+y)/2, which nothing here can invert, while the ArcTanh(y) it is
        // equal to inverts at once. So the integral is collected once and the equation offered
        // again, which is what makes y'(x) == (y(x)^2 + x*y(x) - x^2)/x^2 solvable.
        IExpr collected = engine.evaluate(F.FullSimplify(gyExpr));
        // With a parameter in the radicand the antiderivative of 1/Sqrt(y^2 + a) is written
        // through ArcTanh(y/Sqrt(a + y^2)) - or the two logarithms it stands for - while the
        // ArcSinh(y/Sqrt(a)) it equals is inverted at once. The same for ArcTan and ArcSin, and
        // for ArcCosh.
        IExpr inverse = inverseHyperbolicForm(gyExpr, y, engine);
        if (inverse.isNIL() && collected.isPresent()) {
          inverse = inverseHyperbolicForm(collected, y, engine);
        }
        // That reading before the collected integral: the collected one is solved too, by
        // clearing the radical, and answers with the quotient of Tanh above.
        if (inverse.isPresent()) {
          result = usableBranches(engine,
              Eliminate.extractVariable(S.Subtract.of(engine, inverse, fxExpr), y, true, engine),
              y);
        }
        if (result.isNIL() && collected.isPresent() && !collected.equals(gyExpr)) {
          result = usableBranches(engine,
              Eliminate.extractVariable(S.Subtract.of(engine, collected, fxExpr), y, true, engine),
              y);
        }
      }
      if (result.isNIL()) {
        result = direct;
      }
      if (result.isNIL()) {
        result = solveSeparatedEquation(engine, yEquation, y);
      }
      if (result.isNIL()) {
        // Before the exponentiated attempt, because the relations this reads are ones the other
        // would hand to Solve as an exponential equation, and Solve answers one of those with a
        // root which does not satisfy it: E^(10*y)/(3/2+y) == E^(4*x) comes back as
        // -ProductLog(-10/E^(4*x))/10, whose residual at x == 1 is about -54. The formula below is
        // exact, so it is asked first.
        result = solveProductLogEquation(engine, gyExpr, fxExpr, y);
      }
      if (result.isNIL()) {
        result = solveExponentiatedEquation(engine, gyExpr, fxExpr, y);
      }
      return result;
    }
    return F.NIL;
  }

  /**
   * Whether a logarithm or an inverse trigonometric or hyperbolic function is applied to something
   * with a fractional power of <code>y</code> in it. The logarithm belongs here because the
   * antiderivative of <code>1/Sqrt(a+y^2)</code> arrives as
   * <code>Log(1+y/Sqrt(a+y^2))/2-Log(1-y/Sqrt(a+y^2))/2</code>, the inverse hyperbolic tangent
   * written out.
   */
  private static boolean hasInverseOfRadical(IExpr antiderivative, IExpr y) {
    return !antiderivative.isFree(
        part -> part.isAST1()
            && part.isFunctionID(ID.Log, ID.ArcTanh, ID.ArcCoth, ID.ArcTan, ID.ArcCot, ID.ArcSin,
                ID.ArcCos, ID.ArcSinh, ID.ArcCosh)
            && !part.first().isFree(
                x -> x.isPower() && x.exponent().isFraction() && !x.base().isFree(y), false),
        false);
  }

  /**
   * The antiderivative with <code>ArcTanh(u/Sqrt(a + u^2))</code> written as
   * <code>ArcSinh(u/Sqrt(a))</code>, <code>ArcTanh(u/Sqrt(u^2 - a))</code> as
   * <code>ArcCosh(u/Sqrt(a))</code> and <code>ArcTan(u/Sqrt(a - u^2))</code> as
   * <code>ArcSin(u/Sqrt(a))</code>, for an <code>a</code> free of <code>y</code>; a
   * <code>Log(1+v)/2 - Log(1-v)/2</code> is read as <code>ArcTanh(v)</code> first. The forms are
   * equal where the radicand is positive, which is where the equation is real. Every answer built
   * on this is put back into the equation by the callers.
   *
   * @return {@link F#NIL} if nothing was rewritten
   */
  private static IExpr inverseHyperbolicForm(IExpr antiderivative, IExpr y, EvalEngine engine) {
    IExpr rewritten = antiderivative.replaceAll(part -> {
      // Log(1+v)/2 - Log(1-v)/2, as the two terms or as half of their difference
      IExpr plusLog = F.NIL;
      IExpr minusLog = F.NIL;
      if (part.isPlus() && part.argSize() == 2) {
        for (int i = 1; i <= 2; i++) {
          IExpr term = part.getAt(i);
          if (term.isTimes() && term.argSize() == 2 && term.second().isLog()) {
            if (term.first().equals(F.C1D2)) {
              plusLog = term.second();
            } else if (term.first().equals(F.CN1D2)) {
              minusLog = term.second();
            }
          }
        }
      } else if (part.isTimes() && part.argSize() == 2 && part.first().equals(F.C1D2)
          && part.second().isPlus() && part.second().argSize() == 2) {
        for (int i = 1; i <= 2; i++) {
          IExpr term = part.second().getAt(i);
          if (term.isLog()) {
            plusLog = term;
          } else if (term.isTimes() && term.argSize() == 2 && term.first().isMinusOne()
              && term.second().isLog()) {
            minusLog = term.second();
          }
        }
      }
      if (plusLog.isPresent() && minusLog.isPresent()) {
        IExpr v = engine.evaluate(F.Subtract(plusLog.first(), F.C1));
        if (engine.evaluate(F.Expand(F.Plus(minusLog.first(), v, F.CN1))).isZero()) {
          return F.ArcTanh(v);
        }
        return F.NIL;
      }
      if ((part.isAST(S.ArcTanh, 2) || part.isAST(S.ArcTan, 2)) && part.first().isTimes()
          && part.first().argSize() == 2) {
        IAST quotient = (IAST) part.first();
        for (int i = 1; i <= 2; i++) {
          IExpr root = quotient.get(i);
          IExpr u = quotient.get(3 - i);
          if (root.isPower() && root.exponent().equals(F.CN1D2) && !u.isFree(y, true)) {
            IExpr base = root.base();
            IExpr squared = F.Sqr(u);
            if (part.isAST(S.ArcTanh, 2)) {
              IExpr a = engine.evaluate(F.Expand(F.Subtract(base, squared)));
              if (a.isFree(y, true) && !a.isZero()) {
                // u^2 - a under the root reads as ArcCosh(u/Sqrt(a)), the real form there
                return a.isNegativeSigned() ? F.ArcCosh(F.Divide(u, F.Sqrt(a.negate())))
                    : F.ArcSinh(F.Divide(u, F.Sqrt(a)));
              }
            } else {
              IExpr a = engine.evaluate(F.Expand(F.Plus(base, squared)));
              if (a.isFree(y, true) && !a.isZero()) {
                return F.ArcSin(F.Divide(u, F.Sqrt(a)));
              }
            }
          }
        }
      }
      return F.NIL;
    });
    if (rewritten.isNIL() || rewritten.equals(antiderivative)) {
      return F.NIL;
    }
    // a logarithm pair became an ArcTanh which may itself be one of the roots above
    IExpr again = inverseHyperbolicForm(rewritten, y, engine);
    return again.isPresent() ? again : rewritten;
  }

  /**
   * Solves the separated equation by raising both sides to the power of <code>E</code>.
   *
   * <p>
   * An autonomous equation separates into a sum of logarithms, which is what the antiderivative of
   * a rational function is, and nothing inverts a sum of logarithms as it stands. Exponentiating
   * turns that sum into a product of powers -- <code>E</code> is one to one, so the relation is the
   * same one -- and the product is algebraic in <code>y</code>: <code>y' == y*(y-2)*(y-1)</code>
   * separates into <code>Log(y^2-2*y)/2 - Log(1-y) == x + C</code>, whose exponential is a
   * quadratic in <code>y</code> over another, and it is solved outright.
   *
   * @param gyExpr the antiderivative in <code>y</code>
   * @param fxExpr the antiderivative in <code>x</code>, with the constant already in it
   */
  private static IExpr solveExponentiatedEquation(EvalEngine engine, IExpr gyExpr, IExpr fxExpr,
      IExpr y) {
    int power = exponentiationPower(gyExpr, y);
    if (power == 0) {
      return F.NIL;
    }
    // The relation is raised to the power which clears the denominators of the logarithms'
    // coefficients before it is exponentiated, so that what comes out is rational in y rather than
    // a radical. Solve answers (1-y)^2/(y^2-2*y) == E^(-2*x) and does not answer the same relation
    // written with a Sqrt underneath, which is what taking the exponential on its own leaves.
    // Both signs of the power, because Solve reads the two the same relation can be written in
    // differently: it answers (1-E^y)/E^y == E^x and leaves E^y/(1-E^y) == E^(-x) as it stands,
    // and which of the two the antiderivatives come out as is not settled here.
    IExpr solved = solveExponentiated(engine, gyExpr, fxExpr, y, power);
    return solved.isPresent() ? solved : solveExponentiated(engine, gyExpr, fxExpr, y, -power);
  }

  /** One attempt of {@link #solveExponentiatedEquation}, with the relation raised to `power`. */
  private static IExpr solveExponentiated(EvalEngine engine, IExpr gyExpr, IExpr fxExpr, IExpr y,
      int power) {
    IExpr lhs = engine.evaluate(F.PowerExpand(F.Exp(F.Times(F.ZZ(power), gyExpr))));
    IExpr rhs = engine.evaluate(F.PowerExpand(F.Exp(F.Times(F.ZZ(power), fxExpr))));
    if (lhs.isNIL() || rhs.isNIL() || !rhs.isFree(y, true) || !lhs.isFree(S.Log, true)) {
      return F.NIL;
    }
    IExpr solutions;
    try {
      solutions = engine.evaluate(F.TimeConstrained(F.SolveDistinct(F.Equal(lhs, rhs), y),
          F.ZZ(MachineProfile.seconds(SOLVE_SEPARATED_SECONDS)), S.$Aborted));
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    }
    if (solutions.isNIL() || solutions.equals(S.$Aborted)) {
      return F.NIL;
    }
    return usableBranches(engine, DSolveUtil.extractSolveResults(solutions), y);
  }

  /**
   * Solves a separated relation which mixes a linear form with its own logarithm.
   *
   * <p>
   * <code>p*u + q*Log(u) == T</code> is what a first order equation separates into whenever the
   * denominator of the integrand has a repeated factor or a factor the numerator shares, and
   * nothing algebraic inverts it. <code>ProductLog</code> does: the relation is
   * <code>(p/q)*u*E^((p/q)*u) == (p/q)*E^(T/q)</code>, whose left side is the function
   * <code>ProductLog</code> inverts by definition, so <code>u == (q/p)*ProductLog((p/q)*E^(T/q))
   * </code>. The reciprocal form <code>p/u + q*Log(u) == T</code> is the same relation in
   * <code>1/u</code>, and it is what a homogeneous equation such as
   * <code>y'(x) == (x + 3*y(x))/(x - y(x))</code> reduces to.
   *
   * <p>
   * The principal branch is taken, as everywhere else here; a branch which does not answer the
   * equation is refused by the verification the caller does.
   */
  private static IExpr solveProductLogEquation(EvalEngine engine, IExpr gyExpr, IExpr fxExpr,
      IExpr y) {
    IExpr[] form = productLogForm(engine, gyExpr, y);
    if (form == null) {
      return F.NIL;
    }
    IExpr p = form[0];
    IExpr q = form[1];
    IExpr linear = form[2];
    boolean reciprocal = form[3].isTrue();
    IExpr constant = form[4];
    // What is left on the other side once the terms free of the unknown have moved across.
    IExpr t = engine.evaluate(F.Subtract(fxExpr, constant));
    if (reciprocal) {
      // p/u + q*Log(u) == T is the same relation as p*s + (-q)*Log(s) == T in s == 1/u, so only
      // the coefficient of the logarithm changes sign. The right hand side does not: negating it
      // as well put the argument of ProductLog on the wrong side of -1/E, where it is complex for
      // every real x, and the verification then refused an answer which was nearly right.
      q = engine.evaluate(F.Negate(q));
    }
    IExpr ratio = engine.evaluate(F.Divide(p, q));
    IExpr s = engine.evaluate(
        F.Times(F.Power(ratio, F.CN1), F.ProductLog(F.Times(ratio, F.Exp(F.Divide(t, q))))));
    IExpr u = reciprocal ? engine.evaluate(F.Power(s, F.CN1)) : s;
    // linear is gamma*y + delta, so y is (u - delta)/gamma.
    IExpr gamma = engine.evaluate(F.Coefficient(linear, y, F.C1));
    IExpr delta = engine.evaluate(F.Coefficient(linear, y, F.C0));
    IExpr root = engine.evaluate(F.Divide(F.Subtract(u, delta), gamma));
    return usableBranches(engine, root, y);
  }

  /**
   * Reads <code>gyExpr</code> as <code>p*u + q*Log(u) + constant</code>, or as
   * <code>p/u + q*Log(u) + constant</code>, with <code>u</code> a linear form in <code>y</code>.
   *
   * @return <code>{p, q, u, reciprocal, constant}</code>, or <code>null</code> when it is neither
   */
  private static IExpr[] productLogForm(EvalEngine engine, IExpr gyExpr, IExpr y) {
    IExpr logCoefficient = F.NIL;
    IExpr linear = F.NIL;
    IExpr algebraicCoefficient = F.NIL;
    boolean reciprocal = false;
    IASTAppendable rest = F.PlusAlloc(4);
    IAST terms = gyExpr.isPlus() ? (IAST) gyExpr : F.Plus(gyExpr);
    for (int i = 1; i <= terms.argSize(); i++) {
      IExpr term = terms.get(i);
      if (term.isFree(y, true)) {
        rest.append(term);
        continue;
      }
      IExpr[] split = term.splitFreeFactors(y);
      IExpr carried = split[1];
      IExpr coefficient = split[0];
      if (carried.isLog()) {
        if (logCoefficient.isPresent() || !isLinearIn(carried.first(), y, engine)) {
          return null;
        }
        logCoefficient = coefficient;
        linear = carried.first();
        continue;
      }
      if (algebraicCoefficient.isPresent()) {
        return null;
      }
      if (isLinearIn(carried, y, engine)) {
        algebraicCoefficient = coefficient;
        continue;
      }
      if (carried.isPower() && carried.exponent().isMinusOne()
          && isLinearIn(carried.base(), y, engine)) {
        algebraicCoefficient = coefficient;
        reciprocal = true;
        continue;
      }
      return null;
    }
    if (logCoefficient.isNIL() || algebraicCoefficient.isNIL() || logCoefficient.isZero()
        || algebraicCoefficient.isZero()) {
      return null;
    }

    // Both terms have to speak about the same linear form, so the algebraic one is rewritten in
    // terms of the logarithm's argument: a*y == (a/gamma)*(u - delta), and what that leaves over
    // is free of y and moves to the other side.
    IExpr algebraic = F.NIL;
    for (int i = 1; i <= terms.argSize(); i++) {
      IExpr term = terms.get(i);
      if (!term.isFree(y, true) && term.isFree(S.Log, true)) {
        algebraic = term;
      }
    }
    IExpr p;
    if (reciprocal) {
      IExpr scaled = engine.evaluate(F.Simplify(F.Times(algebraic, linear)));
      if (!scaled.isFree(y, true)) {
        return null;
      }
      p = scaled;
    } else {
      IExpr gamma = engine.evaluate(F.Coefficient(linear, y, F.C1));
      IExpr delta = engine.evaluate(F.Coefficient(linear, y, F.C0));
      IExpr slope = engine.evaluate(F.Coefficient(algebraic, y, F.C1));
      IExpr offset = engine.evaluate(F.Coefficient(algebraic, y, F.C0));
      if (gamma.isZero() || !slope.isFree(y, true) || !offset.isFree(y, true)) {
        return null;
      }
      p = engine.evaluate(F.Divide(slope, gamma));
      rest.append(engine.evaluate(F.Subtract(offset, F.Times(p, delta))));
    }
    IExpr constant = engine.evaluate(rest.oneIdentity0());
    if (p.isNIL() || p.isZero() || !p.isFree(y, true) || !constant.isFree(y, true)) {
      return null;
    }
    return new IExpr[] {p, logCoefficient, linear, F.booleSymbol(reciprocal), constant};
  }

  /** Whether <code>expr</code> is <code>gamma*y + delta</code> with a non-zero slope. */
  private static boolean isLinearIn(IExpr expr, IExpr y, EvalEngine engine) {
    if (expr.isFree(y, true) || !expr.isPolynomial(y)) {
      return false;
    }
    IExpr slope = engine.evaluate(F.Coefficient(expr, y, F.C1));
    IExpr offset = engine.evaluate(F.Coefficient(expr, y, F.C0));
    if (slope.isZero() || !slope.isFree(y, true) || !offset.isFree(y, true)) {
      return false;
    }
    return DSolveODE
        .isVanishing(engine.evaluate(F.Subtract(expr, F.Plus(F.Times(slope, y), offset))), engine);
  }

  /**
   * The power the relation is raised to before it is exponentiated /** The power the relation is
   * raised to before it is exponentiated, or <code>0</code> when exponentiating it gives nothing
   * algebraic in <code>y</code>.
   *
   * <p>
   * Every term has to be a logarithm, or <code>y</code> itself, or free of <code>y</code>: those
   * become a power, a power of <code>E^y</code>, and a factor. A term like <code>1/y</code>, which
   * a repeated root of the denominator leaves behind, becomes <code>E^(1/y)</code> and is no more
   * invertible than the sum was -- <code>y' == y^2*(y^2-1)</code> is of that kind, and this is
   * where it is declined rather than after a search which cannot end well.
   *
   * @return the least common multiple of the denominators of the logarithms' coefficients, which is
   *         what turns the fractional powers their exponential leaves into whole ones
   */
  /** <code>expr</code> with a common factor of its numerator and denominator taken out. */
  private static IExpr cancel(IExpr expr, EvalEngine engine) {
    IExpr cancelled = engine.evaluate(F.Cancel(expr));
    return cancelled.isPresent() ? cancelled : engine.evaluate(expr);
  }

  private static long gcd(long a, long b) {
    while (b != 0) {
      long r = a % b;
      a = b;
      b = r;
    }
    return a;
  }

  private static int exponentiationPower(IExpr gyExpr, IExpr y) {
    boolean anyLogarithm = false;
    long power = 1;
    IAST terms = gyExpr.isPlus() ? (IAST) gyExpr : F.Plus(gyExpr);
    for (int i = 1; i <= terms.argSize(); i++) {
      IExpr term = terms.get(i);
      if (term.isFree(y, true)) {
        continue;
      }
      IExpr[] split = term.splitFreeFactors(y);
      IExpr carried = split[1];
      IExpr coefficient = split[0];
      if (carried.equals(y)) {
        continue;
      }
      if (!carried.isLog() || !carried.first().isFree(S.Log, true)) {
        return 0;
      }
      anyLogarithm = true;
      if (coefficient.isRational()) {
        long denominator = ((IRational) coefficient).denominator().toLongDefault();
        if (denominator < 1) {
          return 0;
        }
        power = power / gcd(power, denominator) * denominator;
        if (power > MAX_EXPONENTIATION_POWER) {
          return 0;
        }
      } else if (!coefficient.isInteger()) {
        return 0;
      }
    }
    return anyLogarithm ? (int) power : 0;
  }

  /**
   * The constant of separation which the condition <code>y(x0) == y0</code> names. /** The constant
   * of separation which the condition <code>y(x0) == y0</code> names.
   *
   * <p>
   * The separated relation is <code>G(y) == F(x) + C</code>, so <code>C</code> is
   * <code>G(y0) - F(x0)</code>: it enters linearly, and naming it is an evaluation rather than
   * something to solve for.
   *
   * @return {@link F#NIL} when the condition names no usable constant, which is what a base point
   *         the antiderivative does not reach gives
   */
  private static IExpr separationConstant(EvalEngine engine, IExpr gyExpr, IExpr fxIntegral,
      IExpr x, IExpr y, IExpr[] point) {
    IExpr atValue = engine.evaluate(F.subst(gyExpr, y, point[1]));
    IExpr atPoint = engine.evaluate(F.subst(fxIntegral, x, point[0]));
    IExpr constant = engine.evaluate(F.Subtract(atValue, atPoint));
    if (constant.isNIL() || !constant.isFree(x) || !constant.isFree(y, true)
        || !constant.isSpecialsFree() || !DSolveContext.isUsable(constant)) {
      return F.NIL;
    }
    return constant;
  }

  /**
   * The branches of <code>result</code> which are solutions: free of the unknown, and of a shape
   * the rest of the cascade can use.
   *
   * <p>
   * An inversion which answers with several branches is answering with several functions, and one
   * of them being unusable does not make the others so. What comes back is a single branch as
   * itself and several as a list, which is what every caller of the separable solver reads.
   *
   * @return {@link F#NIL} if no branch is left
   */
  private static IExpr usableBranches(EvalEngine engine, IExpr result, IExpr y) {
    if (result.isNIL()) {
      return F.NIL;
    }
    IAST branches = DSolveUtil.stripConditionalExpression(result).makeList();
    IASTAppendable kept = F.ListAlloc(branches.argSize());
    for (int i = 1; i <= branches.argSize(); i++) {
      IExpr branch = engine.evaluate(DSolveUtil.stripConditionalExpression(branches.get(i)));
      if (branch.isPresent() && branch.isFree(y, true) && DSolveContext.isUsable(branch)) {
        kept.append(DSolveUtil.overCommonDenominator(branch, engine));
      }
    }
    if (kept.argSize() == 0) {
      return F.NIL;
    }
    return kept.argSize() == 1 ? kept.arg1() : kept;
  }

  /**
   * <code>q*Log(u)</code> for <code>Log(u^q)</code> with a negative <code>q</code>, and
   * <code>-Log(-u)</code> for <code>Log(-1/u)</code>.
   */
  private static @AllowNIL IExpr logOfReciprocal(IExpr expr) {
    if (!expr.isLog()) {
      return F.NIL;
    }
    IExpr argument = expr.first();
    if (argument.isTimes() && argument.argSize() == 2 && argument.first().isRational()
        && argument.second().isPower() && argument.second().exponent().isMinusOne()) {
      return F.Negate(F.Log(F.Expand(F.Divide(argument.second().base(), argument.first()))));
    }
    return argument.isPower() && argument.exponent().isRational()
        && argument.exponent().isNegative()
            ? F.Times(argument.exponent(), F.Log(argument.base()))
            : F.NIL;
  }

  /**
   * Solves the separated equation for <code>y</code> where {@link Eliminate#extractVariable} could
   * not, which is what an antiderivative that mixes a logarithm and a root needs.
   *
   * @return the branches <code>Solve</code> answers with, a list where there is more than one, or
   *         {@link F#NIL}
   */
  private static IExpr solveSeparatedEquation(EvalEngine engine, IExpr yEquation, IExpr y) {
    if (yEquation.isPlus() && DSolveUtil.hasRadical(yEquation)
        && !LinearODEForm.isRationalIn(yEquation, y, engine)) {
      // A sum with a fractional power of y in it is the one shape whose Solve does not come back;
      // the time limit below is only the second line of defence.
      return F.NIL;
    }
    IExpr solutions;
    try {
      solutions = engine.evaluate(F.TimeConstrained(F.SolveDistinct(F.Equal(yEquation, F.C0), y),
          F.ZZ(MachineProfile.seconds(SOLVE_SEPARATED_SECONDS)), S.$Aborted));
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    }
    if (solutions.isNIL() || solutions.equals(S.$Aborted)) {
      return F.NIL;
    }
    IAST roots = DSolveUtil.extractSolveResults(solutions);
    if (roots.argSize() < 1) {
      return F.NIL;
    }
    return usableBranches(engine, roots, y);
  }

  static IExpr odeSolve(EvalEngine engine, IExpr w, IExpr x, IExpr y, IExpr C_1) {
    return odeSolve(engine, w, x, y, C_1, null);
  }

  /**
   * The cascade of methods for <code>M + N*y' == 0</code>, with the option of naming the constant
   * of a separable equation from a condition before the relation is inverted.
   *
   * @param point <code>{x0, y0}</code> of a condition <code>y(x0) == y0</code>, or
   *        <code>null</code>. Only the separable method is offered it: the others do not write a
   *        relation this can be read off.
   */
  static IExpr odeSolve(EvalEngine engine, IExpr w, IExpr x, IExpr y, IExpr C_1, IExpr[] point) {
    IExpr[] p = odeTransform(engine, w, x, y);
    if (p != null) {
      IExpr m = p[0];
      IExpr n = p[1];
      // The methods below integrate and differentiate with respect to the unknown, and neither
      // Integrate nor D takes a function application for a variable: they answer nothing at all
      // for y(x), which left every one of them except odeHomogeneous -- which substitutes a symbol
      // of its own -- unable to solve anything it was given. So the unknown is carried as a symbol
      // here, and what comes back is an expression in x which must be free of it.
      IExpr yVar = y;
      if (!y.isSymbol()) {
        yVar = F.Dummy("y");
        m = engine.evaluate(F.subst(m, y, yVar));
        n = engine.evaluate(F.subst(n, y, yVar));
        if (!m.isFree(y, true) || !n.isFree(y, true)) {
          return F.NIL;
        }
      }

      // Try separable first
      IExpr[] separationPoint = point;
      if (separationPoint != null && !y.isSymbol()) {
        // The unknown is carried as the dummy symbol above, and the value the condition prescribes
        // has to be free of the unknown for the substitution below to mean anything.
        if (!separationPoint[1].isFree(y, true)) {
          separationPoint = null;
        }
      }
      IExpr f = odeSeparable(engine, m, n, x, yVar, C_1, separationPoint);
      if (isSolvedFor(f, yVar)) {
        return f;
      }

      f = odeExact(engine, m, n, x, yVar, C_1);
      if (isSolvedFor(f, yVar)) {
        return f;
      }

      f = odeIntegratingFactor(engine, m, n, x, yVar, C_1);
      if (isSolvedFor(f, yVar)) {
        return f;
      }

      f = odeHomogeneous(engine, m, n, x, yVar, C_1);
      if (isSolvedFor(f, yVar)) {
        return f;
      }
    }
    return F.NIL;
  }

  /**
   * The answer to a first order equation whose first integral does not solve for the unknown: the
   * relation <code>G(x, y(x)) == C(1)</code>, or with the constant named by a condition
   * <code>y(x0) == y0</code> as <code>G(x, y(x)) == G(x0, y0)</code>. The caller wraps it in
   * <code>Solve</code>.
   *
   * <p>
   * Only a last resort: every method which answers explicitly has declined before this is asked.
   * The first integral is found by the same separable, exact and homogeneous methods as
   * {@link #odeSolve}, and is only returned once it is shown to be one -- along a level curve of
   * <code>G</code> the slope is <code>-G_x/G_y</code>, so <code>M*G_y - N*G_x</code> has to vanish.
   *
   * @return {@link F#NIL} if no first integral is found or shown, or if the conditions are not a
   *         single value of the unknown which names the constant
   */
  static IExpr implicitSolution(IExpr equation, IExpr x, IExpr y, IExpr C_1, IAST conditions,
      EvalEngine engine) {
    IExpr[] p = odeTransform(engine, equation, x, y);
    if (p == null) {
      return F.NIL;
    }
    IExpr yVar = F.Dummy("y");
    IExpr m = engine.evaluate(F.subst(p[0], y, yVar));
    IExpr n = engine.evaluate(F.subst(p[1], y, yVar));
    if (!m.isFree(y.head(), true) || !n.isFree(y.head(), true)) {
      return F.NIL;
    }
    IExpr level = firstIntegral(engine, m, n, x, yVar);
    if (level.isNIL()) {
      return F.NIL;
    }
    // A potential found through an integrating factor keeps the factor's denominator:
    // (x*Log(y)*y + Sin(x)*y)/y where x*Log(y) + Sin(x) is meant.
    IExpr cancelled = engine.evaluate(F.Expand(F.Cancel(level)));
    if (cancelled.isPresent() && cancelled.leafCount() < level.leafCount()) {
      level = cancelled;
    }
    IExpr right = C_1;
    if (conditions.argSize() > 0) {
      IExpr[] point = valuePoint(conditions, y.head(), x, engine);
      if (point == null) {
        return F.NIL;
      }
      right = engine.evaluate(F.subst(F.subst(level, x, point[0]), yVar, point[1]));
      if (!right.isFree(x, true) || !right.isFree(yVar, true) || right.isIndeterminate()
          || right.isDirectedInfinity()
          || !right.isFreeOfInfinityOrIndeterminate()) {
        return F.NIL;
      }
    }
    return F.Equal(engine.evaluate(F.subst(level, yVar, y)), right);
  }

  /**
   * A first integral <code>G(x,y)</code> of <code>M + N*y' == 0</code> with no integral left
   * unevaluated in it, or {@link F#NIL}.
   */
  private static IExpr firstIntegral(EvalEngine engine, IExpr m, IExpr n, IExpr x, IExpr y) {
    // separable: dy/g(y) == -f(x) dx
    IExpr[] parts = separation(engine, m, n, x, y);
    if (parts != null) {
      IExpr gy = DSolveContext.integrate(parts[1].inverse(), y, engine);
      IExpr fx = gy.isNIL() ? F.NIL : DSolveContext.integrate(parts[0], x, engine);
      if (fx.isPresent()) {
        IExpr level = engine.evaluate(F.Plus(gy, fx));
        if (isFirstIntegral(level, m, n, x, y, engine)) {
          return level;
        }
      }
    }
    IExpr potential = exactPotential(engine, m, n, x, y);
    if (potential.isPresent() && isFirstIntegral(potential, m, n, x, y, engine)) {
      return potential;
    }
    // Clearing denominators on the way in can leave a pair which is exact only after it is
    // multiplied back: Cos(x) + Log(y) + (x/y + E^y)*y' == 0 arrives multiplied by y.
    IExpr mu = integratingFactor(engine, m, n, x, y);
    if (mu.isPresent()) {
      potential = exactPotential(engine, engine.evaluate(F.Times(mu, m)),
          engine.evaluate(F.Times(mu, n)), x, y);
      if (potential.isPresent() && isFirstIntegral(potential, m, n, x, y, engine)) {
        return potential;
      }
    }
    IExpr v = F.Dummy("v");
    IExpr normalizedM = homogeneousReduction(engine, m, n, x, y, v);
    if (normalizedM.isPresent()) {
      IExpr[] reduced = separation(engine, normalizedM, F.C1, x, v);
      if (reduced != null) {
        IExpr gv = DSolveContext.integrate(reduced[1].inverse(), v, engine);
        IExpr fx = gv.isNIL() ? F.NIL : DSolveContext.integrate(reduced[0], x, engine);
        if (fx.isPresent()) {
          IExpr level = engine.evaluate(F.subst(F.Plus(gv, fx), v, F.Divide(y, x)));
          if (isFirstIntegral(level, m, n, x, y, engine)) {
            return level;
          }
        }
      }
    }
    IExpr powerMu = powerIntegratingFactor(engine, m, n, engine.evaluate(F.D(m, y)),
        engine.evaluate(F.D(n, x)), x, y, y);
    if (powerMu.isPresent()) {
      IExpr powerPotential = exactPotential(engine, engine.evaluate(F.Times(powerMu, m)),
          engine.evaluate(F.Times(powerMu, n)), x, y);
      if (powerPotential.isPresent() && isFirstIntegral(powerPotential, m, n, x, y, engine)) {
        return powerPotential;
      }
    }
    IExpr parallel = parallelLinesLevel(engine, m, n, x, y);
    if (parallel.isPresent() && isFirstIntegral(parallel, m, n, x, y, engine)) {
      return parallel;
    }
    IExpr[] center = intersectionOfLines(engine, m, n, x, y);
    if (center != null) {
      // (a1*x + b1*y + c1) + (a2*x + b2*y + c2)*y' == 0 is homogeneous about the point where both
      // lines meet: moving the origin there removes c1 and c2.
      IASTAppendable shift = F.ListAlloc(2);
      shift.append(F.Rule(x, F.Plus(x, center[0])));
      shift.append(F.Rule(y, F.Plus(y, center[1])));
      IExpr shiftedM = engine.evaluate(F.Expand(F.subst(m, shift)));
      IExpr shiftedN = engine.evaluate(F.Expand(F.subst(n, shift)));
      IExpr shiftedLevel = firstIntegral(engine, shiftedM, shiftedN, x, y);
      if (shiftedLevel.isPresent()) {
        IASTAppendable back = F.ListAlloc(2);
        back.append(F.Rule(x, F.Subtract(x, center[0])));
        back.append(F.Rule(y, F.Subtract(y, center[1])));
        IExpr level = engine.evaluate(F.subst(shiftedLevel, back));
        if (isFirstIntegral(level, m, n, x, y, engine)) {
          return level;
        }
      }
    }
    IExpr linearArgument = linearArgumentLevel(engine, m, n, x, y);
    if (linearArgument.isPresent() && isFirstIntegral(linearArgument, m, n, x, y, engine)) {
      return linearArgument;
    }
    IExpr isobaric = isobaricLevel(engine, m, n, x, y);
    if (isobaric.isPresent() && isFirstIntegral(isobaric, m, n, x, y, engine)) {
      return isobaric;
    }
    return F.NIL;
  }

  /** Largest slope <code>-M/N</code> the substitutions below are tried on. */
  private static final int SUBSTITUTION_MAX_LEAVES = 250;

  /** The slope <code>F = -M/N</code> of <code>y' == F(x, y)</code>, or {@link F#NIL}. */
  private static IExpr slopeOf(EvalEngine engine, IExpr m, IExpr n, IExpr x, IExpr y) {
    if (n.isZero()) {
      return F.NIL;
    }
    IExpr slope = engine.evaluate(F.Together(F.Divide(F.Negate(m), n)));
    if (slope.isFree(x, true) || slope.isFree(y, true)
        || slope.leafCount() > SUBSTITUTION_MAX_LEAVES) {
      // free of x or of y: a separable equation, answered before
      return F.NIL;
    }
    return slope;
  }

  /** <code>expr</code>, or its simplification, if either is free of <code>x</code> and <code>y</code>. */
  private static IExpr constantOrNIL(EvalEngine engine, IExpr expr, IExpr x, IExpr y) {
    if (expr.isFree(x, true) && expr.isFree(y, true)) {
      return expr;
    }
    IExpr simplified = engine.evaluate(F.Simplify(expr));
    return simplified.isFree(x, true) && simplified.isFree(y, true) ? simplified : F.NIL;
  }

  /**
   * A first integral of <code>y' == F(x, y)</code> where <code>F</code> depends on <code>x</code>
   * and <code>y</code> only through <code>u == r*x + y</code> with a constant <code>r</code>, such
   * as <code>y' == Sqrt(x - y)</code> or <code>(x + y)^2*y' == a^2</code>: then
   * <code>F_x == r*F_y</code>, <code>u' == r + F(u)</code> separates, and
   * <code>x - Integrate(1/(r + F(u)), u)</code> is constant. Or {@link F#NIL}.
   */
  private static IExpr linearArgumentLevel(EvalEngine engine, IExpr m, IExpr n, IExpr x,
      IExpr y) {
    IExpr slope = slopeOf(engine, m, n, x, y);
    if (slope.isNIL()) {
      return F.NIL;
    }
    IExpr slopeY = engine.evaluate(F.D(slope, y));
    if (slopeY.isZero()) {
      return F.NIL;
    }
    IExpr r = constantOrNIL(engine,
        engine.evaluate(F.Together(F.Divide(F.D(slope, x), slopeY))), x, y);
    if (r.isNIL() || r.isZero()) {
      return F.NIL;
    }
    IExpr u = F.Dummy("u");
    IExpr slopeU = engine.evaluate(F.subst(slope, y, F.Subtract(u, F.Times(r, x))));
    if (!slopeU.isFree(x, true)) {
      slopeU = engine.evaluate(F.Simplify(slopeU));
      if (!slopeU.isFree(x, true)) {
        return F.NIL;
      }
    }
    IExpr integral =
        DSolveContext.integrate(engine.evaluate(F.Power(F.Plus(r, slopeU), F.CN1)), u, engine);
    if (integral.isNIL()) {
      return F.NIL;
    }
    return engine.evaluate(
        F.subst(F.Subtract(x, integral), u, F.Plus(F.Times(r, x), y)));
  }

  /**
   * A first integral of the isobaric equation <code>y' == F(x, y)</code>,
   * <code>F(t*x, t^k*y) == t^(k-1)*F(x, y)</code> (homogeneous of class G), such as
   * <code>2*y'^2 - 2*x^2*y' + 3*x*y == 0</code> with <code>k == 3</code>. The weight is read off
   * Euler's identity <code>x*F_x + k*y*F_y == (k-1)*F</code> at two points and has to agree; with
   * <code>y == x^k*u</code> the equation is <code>x*u' == F(1, u) - k*u</code>, and
   * <code>Log(x) - Integrate(1/(F(1, u) - k*u), u)</code> is constant. Or {@link F#NIL}.
   */
  private static IExpr isobaricLevel(EvalEngine engine, IExpr m, IExpr n, IExpr x, IExpr y) {
    IExpr slope = slopeOf(engine, m, n, x, y);
    if (slope.isNIL()) {
      return F.NIL;
    }
    // k == (F + x*F_x)/(F - y*F_y)
    IExpr weight = engine.evaluate(F.Divide(F.Plus(slope, F.Times(x, F.D(slope, x))),
        F.Subtract(slope, F.Times(y, F.D(slope, y)))));
    IRational k = null;
    int agreeing = 0;
    int[][] samples = {{7, 5, 3, 7}, {11, 13, 5, 3}, {9, 4, 2, 11}, {5, 3, 1, 9}, {3, 2, 5, 2}};
    IAST parameters = VariablesSet.getVariables(weight);
    for (int s = 0; s < samples.length; s++) {
      if (agreeing == 2) {
        break;
      }
      int[] sample = samples[s];
      // other values at every point: a weight which depends on a parameter differs
      IAST rules = sampleRules(x, y, sample, parameters, s);
      IExpr value;
      try {
        value = engine.evalN(F.subst(weight, rules));
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        return F.NIL;
      }
      if (!value.isReal()) {
        // a radical of the slope may be imaginary at this point
        continue;
      }
      double d = value.evalf();
      // a rational weight with a small denominator
      IRational candidate = null;
      for (int q = 1; q <= 12 && candidate == null; q++) {
        double p = Math.rint(d * q);
        if (Math.abs(d * q - p) < 1.0e-9 * Math.max(1.0, Math.abs(d * q))) {
          candidate = F.QQ((long) p, q);
        }
      }
      if (candidate == null || (k != null && !k.equals(candidate))) {
        return F.NIL;
      }
      k = candidate;
      agreeing++;
    }
    if (agreeing < 2 || k == null || k.isZero()) {
      // k == 0: x*y' == G(y), separable
      return F.NIL;
    }
    IExpr u = F.Dummy("u");
    IExpr atOne = engine.evaluate(F.subst(slope, F.list(F.Rule(x, F.C1), F.Rule(y, u))));
    IExpr denominator = engine.evaluate(F.Together(F.Subtract(atOne, F.Times(k, u))));
    if (denominator.isZero() || !denominator.isFree(x, true)) {
      return F.NIL;
    }
    IExpr integral =
        DSolveContext.integrate(engine.evaluate(F.Power(denominator, F.CN1)), u, engine);
    if (integral.isNIL()) {
      return F.NIL;
    }
    return engine.evaluate(F.subst(F.Subtract(F.Log(x), integral), u,
        F.Times(y, F.Power(x, k.negate()))));
  }

  /**
   * A first integral of <code>M + N*y' == 0</code> for <code>M</code> and <code>N</code> of the
   * first degree in <code>x</code> and <code>y</code> whose lines are <b>parallel</b>, or
   * {@link F#NIL}.
   *
   * <p>
   * There is no point to move the origin to, but the lines differ only by a constant:
   * <code>N == k*(a*x + b*y) + c2</code> where <code>M == a*x + b*y + c1</code>. In
   * <code>u == a*x + b*y</code> the equation is <code>u' == (a*N - b*M)/N</code>, a function of
   * <code>u</code> alone, and separates - <code>x - Integrate(N/(a*N - b*M), u)</code> is constant
   * along the solutions.
   */
  private static IExpr parallelLinesLevel(EvalEngine engine, IExpr m, IExpr n, IExpr x, IExpr y) {
    IExpr[] line1 = lineCoefficients(engine, m, x, y);
    IExpr[] line2 = line1 == null ? null : lineCoefficients(engine, n, x, y);
    if (line2 == null || line1[1].isZero()) {
      return F.NIL;
    }
    IExpr determinant =
        engine.evaluate(F.Subtract(F.Times(line1[0], line2[1]), F.Times(line1[1], line2[0])));
    if (!determinant.isZero()) {
      return F.NIL;
    }
    IExpr a = line1[0];
    IExpr b = line1[1];
    IExpr ratio = engine.evaluate(F.Divide(line2[1], b));
    IExpr u = F.Dummy("u");
    // M == u + c1 and N == ratio*u + c2 once u == a*x + b*y
    IExpr mOfU = F.Plus(u, line1[2]);
    IExpr nOfU = engine.evaluate(F.Plus(F.Times(ratio, u), line2[2]));
    IExpr slope = engine.evaluate(F.Subtract(F.Times(a, nOfU), F.Times(b, mOfU)));
    IExpr substitution = F.Plus(F.Times(a, x), F.Times(b, y));
    if (slope.isZero()) {
      // a*N == b*M everywhere: u is constant along the solutions
      return substitution;
    }
    IExpr integral = DSolveContext.integrate(F.Divide(nOfU, slope), u, engine);
    if (integral.isNIL()) {
      return F.NIL;
    }
    return engine.evaluate(F.Subtract(x, F.subst(integral, u, substitution)));
  }

  /**
   * The point <code>{h, k}</code> where the lines <code>M == 0</code> and <code>N == 0</code> meet,
   * for <code>M</code> and <code>N</code> of the first degree in <code>x</code> and <code>y</code>
   * with a constant term in at least one of them, or <code>null</code>. Parallel lines, which have
   * no such point, are <code>null</code> too.
   */
  private static IExpr[] intersectionOfLines(EvalEngine engine, IExpr m, IExpr n, IExpr x,
      IExpr y) {
    IExpr[] line1 = lineCoefficients(engine, m, x, y);
    IExpr[] line2 = line1 == null ? null : lineCoefficients(engine, n, x, y);
    if (line2 == null || (line1[2].isZero() && line2[2].isZero())) {
      return null;
    }
    IExpr determinant =
        engine.evaluate(F.Subtract(F.Times(line1[0], line2[1]), F.Times(line1[1], line2[0])));
    if (!determinant.isNumber() || determinant.isZero()) {
      return null;
    }
    // Cramer's rule for a1*h + b1*k == -c1, a2*h + b2*k == -c2
    IExpr h = engine.evaluate(F
        .Divide(F.Subtract(F.Times(line1[1], line2[2]), F.Times(line2[1], line1[2])), determinant));
    IExpr k = engine.evaluate(F
        .Divide(F.Subtract(F.Times(line2[0], line1[2]), F.Times(line1[0], line2[2])), determinant));
    return new IExpr[] {h, k};
  }

  /**
   * The numeric coefficients <code>{a, b, c}</code> of <code>a*x + b*y + c</code>, or
   * <code>null</code> if <code>expr</code> is not of that form.
   */
  private static IExpr[] lineCoefficients(EvalEngine engine, IExpr expr, IExpr x, IExpr y) {
    IExpr expanded = engine.evaluate(F.Expand(expr));
    IExpr a = engine.evaluate(F.D(expanded, x));
    IExpr b = engine.evaluate(F.D(expanded, y));
    if (!a.isNumber() || !b.isNumber() || (a.isZero() && b.isZero())) {
      return null;
    }
    IExpr c = engine.evaluate(F.Expand(F.Subtract(expanded, F.Plus(F.Times(a, x), F.Times(b, y)))));
    if (!c.isNumber()) {
      return null;
    }
    return new IExpr[] {a, b, c};
  }

  /** How close to zero <code>M*G_y - N*G_x</code> has to come, relative to its terms. */
  private static final double FIRST_INTEGRAL_TOLERANCE = 1.0e-8;

  /**
   * Whether <code>level</code> is constant along the solutions of <code>M + N*y' == 0</code>:
   * <code>M*G_y - N*G_x</code> vanishes at sample points of both variables, and <code>G</code> does
   * depend on <code>y</code>.
   */
  private static boolean isFirstIntegral(IExpr level, IExpr m, IExpr n, IExpr x, IExpr y,
      EvalEngine engine) {
    if (level.isNIL() || level.isFree(y, true) || !DSolveContext.isUsable(level)) {
      return false;
    }
    IExpr gy = engine.evaluate(F.D(level, y));
    IExpr gx = engine.evaluate(F.D(level, x));
    IExpr defect = F.Subtract(F.Times(m, gy), F.Times(n, gx));
    IExpr scale = F.Plus(F.Abs(F.Times(m, gy)), F.Abs(F.Times(n, gx)));
    int[][] samples = {{3, 10, 5, 11}, {7, 10, 2, 9}, {13, 10, 3, 7}, {23, 10, 7, 13}};
    // the parameters of the equation take values of their own, so that a level with a parameter
    // in it can be checked at all, and other ones at every point, so that a level which holds for
    // particular values of them only is not taken for one
    IAST parameters = VariablesSet.getVariables(defect);
    int zeros = 0;
    for (int s = 0; s < samples.length; s++) {
      int[] sample = samples[s];
      IAST rules = sampleRules(x, y, sample, parameters, s);
      IExpr size;
      IExpr magnitude;
      try {
        magnitude = engine.evalN(F.Abs(F.subst(defect, rules)));
        size = engine.evalN(F.subst(scale, rules));
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        continue;
      }
      if (!magnitude.isReal() || !size.isReal()) {
        continue;
      }
      double relative = magnitude.evalf() / (1.0 + size.evalf());
      if (relative > FIRST_INTEGRAL_TOLERANCE) {
        return false;
      }
      zeros++;
    }
    return zeros >= 2;
  }

  /** Whether one of the methods of {@link #odeSolve} has answered with the unknown eliminated. */
  private static boolean isSolvedFor(IExpr solution, IExpr yVar) {
    return solution.isPresent() && solution.isFree(yVar, true);
  }

  static IExpr[] odeTransform(EvalEngine engine, IExpr w, IExpr x, IExpr y) {
    // Convert equation to an expression (lhs - rhs)
    IExpr expr = w;
    if (w.isEqual()) {
      expr = S.Subtract.of(engine, w.first(), w.second());
    }

    IExpr v = S.Together.of(engine, expr);
    IExpr numerator = S.Numerator.of(engine, v);
    IExpr dyx = S.D.of(engine, y, x);

    // This splitting reads the equation as M + N*y' == 0, which only accounts for all of it when
    // the equation has no higher derivative and contains y' in the first power only. Without that
    // check x*y''(x) + 2*y'(x) - x*y(x) == Sin(x) was read as if its second derivative were part
    // of M, and an answer was built from the wrong equation.
    IExpr head = y.head();
    if (LinearODEForm.highestDerivativeOrder(numerator, head, x) != 1) {
      return null;
    }
    IExpr m = S.Coefficient.of(engine, numerator, dyx, F.C0);
    IExpr n = S.Coefficient.of(engine, numerator, dyx, F.C1);

    // Guard against degenerate input with no derivative term
    if (n.isZero()) {
      return null;
    }
    IExpr remainder =
        engine.evaluate(F.ExpandAll(F.Subtract(numerator, F.Plus(m, F.Times(n, dyx)))));
    if (!remainder.isZero() || !m.isFree(dyx, true) || !n.isFree(dyx, true)) {
      return null;
    }

    return new IExpr[] {m, n};
  }

  /**
   * Applies multiple boundary/initial conditions to a general ODE solution by substituting the
   * solution into each boundary equation and solving for all integration constants simultaneously.
   * Handles both value conditions ({@code y(x0)==v0}) and derivative conditions
   * ({@code y'(x0)==v0}, {@code y''(x0)==v0}, etc.).
   *
   * <p>
   * This mirrors the approach used by {@link #applySystemBCs} for system ODEs.
   *
   * @param root the general solution expression (e.g., {@code C(1)*Cos(x) + C(2)*Sin(x)})
   * @param uFunction1Arg the target function application (e.g., {@code y(x)})
   * @param xVar the independent variable symbol
   * @param boundaryConditions list of boundary equations in subtracted form (each implicitly == 0)
   * @param engine the evaluation engine
   * @return the particular solution with constants determined, or {@code F.NIL} if the boundary
   *         conditions cannot be satisfied
   */
  /**
   * The condition read as a limit, for a solution which does not reach the point it is given at.
   *
   * <p>
   * A basis can be singular where the condition is: <code>t*x''(t) + (t-2)*x'(t) + x(t) == 0</code>
   * has a solution written with <code>ExpIntegralEi(t)</code>, and putting <code>t == 0</code> into
   * it gives <code>Indeterminate</code> from <code>0*(-Infinity)</code>, not because the condition
   * cannot be met but because that is not how to ask. The limit there is <code>-C(2)/3</code>,
   * which says <code>C(2) == 0</code>, and what is left solves the equation exactly.
   *
   * @return the one condition rewritten, or <code>null</code> when the limit does not exist, cannot
   *         be found, or the conditions are not a single prescribed value
   */
  private static IASTAppendable limitedConditions(IExpr root, IAST uFunction1Arg, IExpr xVar,
      IAST boundaryConditions, EvalEngine engine) {
    IExpr[] point = valuePoint(boundaryConditions, uFunction1Arg.head(), xVar, engine);
    if (point == null) {
      return null;
    }
    IExpr limit;
    try {
      limit = engine.evaluate(F.TimeConstrained(F.Limit(root, F.Rule(xVar, point[0])),
          F.ZZ(MachineProfile.seconds(LIMIT_AT_CONDITION_SECONDS)), S.$Aborted));
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return null;
    }
    if (limit.isNIL() || limit.equals(S.$Aborted) || limit.isIndeterminate()
        || !limit.isFree(e -> e == S.Indeterminate || e.isDirectedInfinity(), true)
        || !DSolveContext.isUsable(limit)) {
      return null;
    }
    IASTAppendable conditions = F.ListAlloc(1);
    conditions.append(engine.evaluate(F.Subtract(limit, point[1])));
    return conditions;
  }

  /**
   * The general solution <code>Sqrt(x)*(C(1)*BesselJ(n,u)+C(2)*BesselY(n,u))</code> with
   * <code>u=c*x^(1/(2*n))</code> of <code>y''(x)+k*x^m*y(x)==0</code>, <code>n=1/(m+2)</code>, in
   * the power series <code>Hypergeometric0F1(1-n,-u^2/4)</code> and
   * <code>x*Hypergeometric0F1(1+n,-u^2/4)</code>, which have values at <code>x==0</code>; with
   * <code>u^2/4</code> for <code>BesselI</code> and <code>BesselK</code>.
   *
   * @return {@link F#NIL} for another function
   */
  private static @AllowNIL IExpr regularAtZero(IExpr root, IExpr xVar, EvalEngine engine) {
    final IExpr expanded = engine.evaluate(F.Expand(root));
    if (!expanded.isPlus() || expanded.argSize() != 2) {
      return F.NIL;
    }
    IExpr order = F.NIL;
    IExpr square = F.NIL;
    final IExpr[] constants = new IExpr[2];
    for (int i = 0; i < 2; i++) {
      final IExpr term = ((IAST) expanded).get(i + 1);
      final IAST factors = term.isTimes() ? (IAST) term : F.unaryAST1(S.Times, term);
      final int bessel = factors.indexOf(e -> e.isAST(S.BesselJ, 3) || e.isAST(S.BesselY, 3)
          || e.isAST(S.BesselI, 3) || e.isAST(S.BesselK, 3));
      final int constant = factors.indexOf(e -> e.isAST(S.C, 2));
      if (bessel <= 0 || constant <= 0) {
        return F.NIL;
      }
      final IExpr function = factors.get(bessel);
      final IExpr others = engine.evaluate(
          F.Divide(term, F.Times(function, factors.get(constant), F.Sqrt(xVar))));
      if (!others.isFree(xVar)) {
        return F.NIL;
      }
      final boolean modified = function.isAST(S.BesselI) || function.isAST(S.BesselK);
      final IExpr u2 = engine.evaluate(F.PowerExpand(
          F.Times(modified ? F.C1D4 : F.CN1D4, F.Sqr(function.second()))));
      if (i == 1 && !(order.equals(function.first()) && square.equals(u2))) {
        return F.NIL;
      }
      order = function.first();
      square = u2;
      constants[i] = factors.get(constant);
    }
    final IExpr coefficient =
        order.isFraction() ? engine.evaluate(F.Divide(square, F.Power(xVar, order.inverse())))
            : F.NIL;
    if (coefficient.isNIL() || !order.inverse().isInteger() || !order.isPositive()
        || !coefficient.isFree(xVar)) {
      return F.NIL;
    }
    return engine.evaluate(F.Plus(
        F.Times(constants[0], F.Hypergeometric0F1(F.Subtract(F.C1, order), square)),
        F.Times(constants[1], xVar, F.Hypergeometric0F1(F.Plus(F.C1, order), square))));
  }

  private static boolean isStepAtZero(IExpr x) {
    return x.isAST(S.HeavisideTheta, 2) && x.first().isZero();
  }

  /** Each condition with the candidate solution put in place of the unknown function. */
  private static IASTAppendable evaluatedConditions(IExpr root, IAST uFunction1Arg, IExpr xVar,
      IAST boundaryConditions, EvalEngine engine) {
    IAST headRules = F.List(F.Rule(uFunction1Arg.head(), F.Function(F.List(xVar), root)));
    IASTAppendable evaluatedBCs = F.ListAlloc(boundaryConditions.argSize());
    for (int k = 1; k <= boundaryConditions.argSize(); k++) {
      // a HeavisideTheta(0) written in the condition is set aside and stays as it is
      final ISymbol written = F.Dummy("theta0$");
      IExpr condition =
          F.subst(boundaryConditions.get(k), x -> isStepAtZero(x) ? written : F.NIL);
      IExpr evaluatedBC = engine.evaluate(F.subst(condition, headRules));
      // a condition at the point of an impulse is the value before it: the left limit of the step
      evaluatedBC =
          engine.evaluate(F.subst(evaluatedBC, x -> isStepAtZero(x) ? F.C0 : F.NIL));
      evaluatedBC = engine.evaluate(F.subst(evaluatedBC,
          x -> x.equals(written) ? F.unaryAST1(S.HeavisideTheta, F.C0) : F.NIL));
      evaluatedBC = engine.evaluate(DSolveUtil.clearCorruptedIntegrals(evaluatedBC));
      evaluatedBCs.append(evaluatedBC);
    }
    return evaluatedBCs;
  }

  /**
   * Whether a branch which was fitted before it was written down does meet the conditions.
   *
   * <p>
   * There is no constant left to solve for here, so this is a check rather than a fit. It is not
   * the same check as the one {@link #applyUnaryBCs} makes on a branch with no constant in it,
   * because a branch which came out of solving a cubic is a difference of nested radicals whose
   * value is zero and whose form does not say so. What is asked instead is the measure the
   * differential equation itself is checked with: zero to rounding, against the size of the terms.
   * A branch which misses the condition by a whole unit -- the other two roots of that cubic are
   * <code>2</code> and <code>-2</code> where the condition asks for <code>0</code> -- is still
   * refused.
   */
  private static boolean refutedBy(IExpr root, IAST uFunction1Arg, IExpr xVar,
      IAST boundaryConditions, EvalEngine engine) {
    return anyOpenResidual(root, uFunction1Arg, xVar, boundaryConditions, engine,
        residual -> DSolveVerify.refutesCondition(residual, engine));
  }

  private static boolean meetsConditions(IExpr root, IAST uFunction1Arg, IExpr xVar,
      IAST boundaryConditions, EvalEngine engine) {
    return !anyOpenResidual(root, uFunction1Arg, xVar, boundaryConditions, engine,
        residual -> !DSolveVerify.acceptCondition(residual, engine));
  }

  /**
   * Whether the residual of a condition which is not already satisfied by <code>root</code>
   * matches <code>test</code>.
   */
  private static boolean anyOpenResidual(IExpr root, IAST uFunction1Arg, IExpr xVar,
      IAST boundaryConditions, EvalEngine engine, Predicate<IExpr> test) {
    IAST evaluatedBCs = evaluatedConditions(root, uFunction1Arg, xVar, boundaryConditions, engine);
    for (int k = 1; k <= evaluatedBCs.argSize(); k++) {
      IExpr bc = evaluatedBCs.get(k);
      IExpr residual = bc.isEqual() ? engine.evaluate(F.Subtract(bc.first(), bc.second())) : bc;
      if (residual.isZero() || (bc.isEqual() && engine.evaluate(bc).isTrue())) {
        continue;
      }
      if (test.test(residual)) {
        return true;
      }
    }
    return false;
  }

  /**
   * The point and the value of a single condition <code>y(x0) == y0</code>, or <code>null</code>.
   *
   * <p>
   * A condition on a derivative names no point of the solution itself, and two conditions on a
   * first order equation are one too many, so neither is answered here.
   */
  private static IExpr[] valuePoint(IAST conditions, IExpr head, IExpr xVar, EvalEngine engine) {
    if (conditions.argSize() != 1 || !head.isSymbol()) {
      return null;
    }
    IExpr point = conditionPoint(conditions, head, xVar, engine);
    if (point.isNIL() || !point.isFree(xVar)) {
      return null;
    }
    IExpr value = conditionValue(conditions, head, 0, point, engine);
    if (value.isNIL() || !value.isFree(xVar) || !value.isFree(head, true)) {
      return null;
    }
    return new IExpr[] {point, value};
  }

  /**
   * The solution of <code>y' == F(x, y)</code>, <code>y(x0) == y0</code> which is the tangent line
   * <code>y0 + F(x0, y0)*(x - x0)</code>, if that line solves the equation. With <code>F</code>
   * built from analytic functions and <code>F</code>, <code>F_y</code> finite at the point,
   * <code>F</code> is Lipschitz in <code>y</code> near the point and the solution through it is
   * unique, so the line is the answer even where no member of the general solution reaches the
   * point: the point lies on a solution the general solution divided out.
   * <code>y' == Sqrt(x - y)</code>, <code>y(2) == 1</code> is solved by <code>x - 1</code>.
   *
   * @param point <code>{x0, y0}</code> of the condition
   * @return the accepted solutions, an empty list if the line isn't one
   */
  private static IASTAppendable tangentLineSolution(IAST listOfEquations, IExpr arg2,
      IExpr xVar, IAST uFunction1Arg, IExpr c_n, IAST boundaryConditions, IExpr[] point,
      EvalEngine engine) {
    IExpr equation = listOfEquations.arg1();
    IExpr lhs = equation.isEqual() ? F.Subtract(equation.first(), equation.second()) : equation;
    IExpr[] parts = firstOrderParts(engine.evaluate(lhs), xVar, uFunction1Arg, engine);
    if (parts == null) {
      return F.ListAlloc();
    }
    ISymbol y = F.Dummy("y");
    IExpr slope = engine.evaluate(F.ReplaceAll(F.Divide(F.Negate(parts[1]), parts[0]),
        F.Rule(uFunction1Arg, y)));
    if (!slope.isFree(uFunction1Arg.head(), true)
        || !slope.isFree(x -> x.isAST() && NON_SMOOTH_HEADS.contains(x.head()), true)) {
      // y' == 1+Sign(y-x), y(0) == 0 is solved by x, and by x+Max(0,x-c) for every c >= 0
      return F.ListAlloc();
    }
    IAST atPoint = F.list(F.Rule(xVar, point[0]), F.Rule(y, point[1]));
    IExpr slope0 = engine.evalQuiet(F.ReplaceAll(slope, atPoint));
    IExpr slopeY0 = engine.evalQuiet(F.ReplaceAll(F.D(slope, y), atPoint));
    if (!isFiniteValue(slope0) || !isFiniteValue(slopeY0)) {
      return F.ListAlloc();
    }
    IExpr line =
        engine.evaluate(F.Plus(point[1], F.Times(slope0, F.Subtract(xVar, point[0]))));
    // the back substitution of acceptBranches() lets an undecided residual pass, so the line has to
    // be proven a solution here: with unknown functions in F, y' == u(x)*y + v(x), it isn't one
    IExpr residual = engine.evaluate(
        F.Subtract(F.ReplaceAll(slope, F.Rule(y, line)), F.D(line, xVar)));
    if (!residual.isFree(x -> x.isAST() && !x.head().isBuiltInSymbol(), true)
        || !(residual.isZero() || engine.evalQuiet(F.PossibleZeroQ(residual)).isTrue())) {
      return F.ListAlloc();
    }
    return acceptBranches(F.list(line), listOfEquations, uFunction1Arg, arg2, xVar,
        boundaryConditions, c_n, true, new boolean[1], engine);
  }

  /**
   * Functions which are not analytic where they are defined: with one of them in <code>F</code> a
   * finite <code>F_y</code> at a point says nothing about <code>F</code> next to it.
   */
  private static final Set<IExpr> NON_SMOOTH_HEADS = new HashSet<IExpr>(Arrays.asList(S.Abs,
      S.RealAbs, S.Sign, S.RealSign, S.UnitStep, S.HeavisideTheta, S.Max, S.Min, S.Floor,
      S.Ceiling, S.Round, S.IntegerPart, S.FractionalPart, S.Piecewise, S.Clip, S.Boole, S.If,
      S.Mod, S.Quotient, S.Ramp, S.UnitBox, S.UnitTriangle, S.Re, S.Im, S.Arg, S.Conjugate,
      S.KroneckerDelta, S.DiracDelta));

  /** A value which is finite and evaluated: no infinity and no unevaluated derivative. */
  private static boolean isFiniteValue(IExpr value) {
    return value.isPresent() && value.isFree(x -> x.isIndeterminate() || x.isDirectedInfinity()
        || x == S.ComplexInfinity || x == S.Derivative, true);
  }

  /**
   * The branch fitted to the conditions, the first of the candidates {@link #fitCandidates} finds.
   */
  static IExpr applyUnaryBCs(IExpr root, IAST uFunction1Arg, IExpr xVar, IAST boundaryConditions,
      EvalEngine engine) {
    IAST candidates = fitCandidates(root, uFunction1Arg, xVar, boundaryConditions, engine);
    return candidates.argSize() > 0 ? candidates.arg1() : F.NIL;
  }

  /**
   * Every way of fitting <code>root</code> to the conditions, one for each solution
   * <code>Solve</code> gives for the constants.
   *
   * <p>
   * All of them, because a condition can have more than one solution for the constant and only some
   * of those solve the equation. <code>y'(x) - 2*y(x) == 2*Sqrt(y(x))</code> has the general
   * solution <code>(C(1)*E^x - 1)^2</code>, and <code>y(0) == 1</code> asks for
   * <code>(C(1) - 1)^2 == 1</code>, which is <code>C(1) == 0</code> or <code>C(1) == 2</code>. The
   * first gives <code>y == 1</code>, which meets the condition and is not a solution at all -- the
   * squaring that wrote the general solution introduced it -- and taking the first root is what
   * returned it. The caller puts each candidate back into the equation and keeps one which solves
   * it.
   *
   * <p>
   * Fewer conditions than constants leave a family: <code>y''(x) == y'(x)</code> with
   * <code>y(0) == 0</code> asks for <code>C(1) + C(2) == 0</code>, which names one constant by the
   * other, and the answer keeps that other one. Such a candidate is taken when it meets the
   * conditions whatever the constants it kept are.
   *
   * @return the candidates, empty when the conditions cannot be met
   */
  static IAST fitCandidates(IExpr root, IAST uFunction1Arg, IExpr xVar, IAST boundaryConditions,
      EvalEngine engine) {
    return fitCandidates(root, uFunction1Arg, xVar, boundaryConditions, null, engine);
  }

  /**
   * @param provedEmpty set when the conditions are linear in the constants and contradict each
   *        other, so that no member of the family meets them; may be <code>null</code>
   */
  private static IAST fitCandidates(IExpr root, IAST uFunction1Arg, IExpr xVar,
      IAST boundaryConditions, boolean[] provedEmpty, EvalEngine engine) {
    IASTAppendable evaluatedBCs =
        evaluatedConditions(root, uFunction1Arg, xVar, boundaryConditions, engine);
    if (!evaluatedBCs.isFree(e -> e == S.Indeterminate || e.isDirectedInfinity(), true)) {
      IASTAppendable atLimit =
          limitedConditions(root, uFunction1Arg, xVar, boundaryConditions, engine);
      if (atLimit != null) {
        evaluatedBCs = atLimit;
      } else {
        final IExpr regular = regularAtZero(root, xVar, engine);
        if (regular.isPresent()) {
          return fitCandidates(regular, uFunction1Arg, xVar, boundaryConditions, provedEmpty,
              engine);
        }
      }
    }

    // Use the guaranteed recursive constant extractor
    IASTAppendable cVars = F.ListAlloc();
    DSolveUtil.extractCVars(evaluatedBCs, cVars);

    if (cVars.argSize() == 0) {
      return DSolveUtil.conditionsHold(evaluatedBCs, engine) ? F.list(root) : F.CEmptyList;
    }

    // Shield existing Equal expressions from being double-wrapped
    IAST evaluatedBCsEqualZero = evaluatedBCs.map(t -> {
      if (t.isEqual())
        return t;
      return F.Equal(t, F.C0);
    });

    final boolean quietMode = engine.isQuietMode();
    IExpr cSols;
    try {
      // Solving a boundary condition for the integration constants inverts the general solution, so
      // for a root like `-Sqrt(x^2-C(1))` this reports an `InverseFunction` warning. The caller
      // hands every branch of the general solution to this method and keeps the ones which can be
      // solved, so a branch failing here is a step of the algorithm and not something to report.
      engine.setQuietMode(true);
      cSols = F.NIL;
      if (evaluatedBCsEqualZero.argSize() < cVars.argSize()) {
        // Fewer conditions than constants: the constants named last are the ones to go, so that
        // the family is written in the first ones. Solve picks whichever it can isolate.
        cSols = solveInTurn(evaluatedBCsEqualZero, cVars, engine);
      }
      if (cSols.isNIL()) {
        cSols = engine.evaluate(F.SolveDistinct(evaluatedBCsEqualZero, cVars));
      }
      if (!cSols.isList() || ((IAST) cSols).argSize() == 0) {
        // More conditions than constants is not by itself a contradiction: a condition may already
        // have been used to determine a constant earlier, and Solve declines a system it has more
        // equations than unknowns for. Determining the constants from as many conditions as there
        // are, and then checking that the remaining conditions hold, solves those cases and still
        // rejects the ones which really are contradictory.
        cSols = solveFromSubset(evaluatedBCsEqualZero, cVars, engine);
        if (cSols.isNIL()) {
          // Solve declined the conditions as a system, or found them empty. One condition at a
          // time, each for one constant, is a question it does answer: C(2) + Log(1-C(1)) == 0
          // names C(2). For conditions of the first degree that is elimination, and running into
          // a contradiction there is the proof that nothing meets them - an empty answer of Solve
          // is not taken for one.
          cSols = solveInTurn(evaluatedBCsEqualZero, cVars, engine);
          if (cSols.isEmptyList() && provedEmpty != null
              && isLinearIn(evaluatedBCsEqualZero, cVars, engine)) {
            provedEmpty[0] = true;
          }
        }
      }
    } finally {
      engine.setQuietMode(quietMode);
    }
    IASTAppendable candidates = F.ListAlloc();
    if (cSols.isList()) {
      IAST solutions = (IAST) cSols;
      for (int i = 1; i <= solutions.argSize(); i++) {
        if (!solutions.get(i).isList()) {
          continue;
        }
        // Stripped like every other result Solve hands back here: inverting a periodic function
        // writes a whole number into the answer to choose a branch, and every value of it names
        // the same solution, so the principal one is taken rather than left standing where it
        // reads as a constant the conditions failed to determine.
        IAST cSol = (IAST) DSolveUtil.stripConditionalExpression(solutions.get(i));
        cSol = completeSolution(cSol, evaluatedBCsEqualZero, cVars, engine);
        IExpr fitted = DSolveUtil.togetherSolution(engine.evaluate(F.subst(root, cSol)), engine);
        if (!isFitted(fitted, cVars)) {
          // A constant is left standing. That is the answer when the conditions are fewer than
          // the constants, and it is nothing when Solve has merely left a constant out - which of
          // the two is said by the conditions themselves, asked of the family as it stands.
          if (!isFamily(fitted, cVars)
              || !meetsConditions(fitted, uFunction1Arg, xVar, boundaryConditions, engine)) {
            continue;
          }
        } else {
          fitted = DSolveUtil.hyperbolicForm(fitted, engine);
        }
        // Solving a condition for the constant answers formally, and formally is not always. The
        // minus branch of a solution written with a radical can be fitted to y(a) == b for every
        // b and meets it only for one sign of b, so the condition goes back in and is asked again.
        if (refutedBy(fitted, uFunction1Arg, xVar, boundaryConditions, engine)) {
          continue;
        }
        if (!candidates.contains(fitted)) {
          candidates.append(fitted);
        }
      }
    }
    return candidates;
  }

  /**
   * The rules of <code>cSol</code>, together with the ones for any constant it left undetermined.
   *
   * <p>
   * A constant which one of the conditions fixes on its own -- <code>y(0) == 0</code> makes
   * <code>C(1) == 0</code> outright -- can be missing from what <code>Solve</code> answers with,
   * and a general solution which still carries it is then refused as unfitted although the
   * conditions do determine it. What the first pass did find is put into the conditions and the
   * rest are asked about again.
   *
   * @return the rules to substitute, unchanged when nothing was missing
   */
  private static IAST completeSolution(IAST cSol, IAST conditions, IAST cVars, EvalEngine engine) {
    IASTAppendable missing = F.ListAlloc(cVars.argSize());
    for (int i = 1; i <= cVars.argSize(); i++) {
      IExpr cVar = cVars.get(i);
      if (cSol.isFree(x -> x.isRule() && x.first().equals(cVar), true)) {
        missing.append(cVar);
      }
    }
    if (missing.argSize() == 0) {
      return cSol;
    }
    IExpr rest = engine.evaluate(F.subst(conditions, cSol));
    IExpr more = engine.evaluate(F.SolveDistinct(rest, missing));
    if (!more.isList() || ((IAST) more).argSize() == 0 || !more.first().isList()) {
      return cSol;
    }
    IASTAppendable completed = cSol.copyAppendable();
    completed.appendArgs((IAST) DSolveUtil.stripConditionalExpression(more.first()));
    return completed;
  }

  /**
   * Whether the conditions really determined the constants.
   *
   * <p>
   * Solving for them can come back with something which is not a value -- <code>Undefined</code>
   * where a condition was imposed at a point the general solution does not reach, or a constant
   * left standing -- and putting that into the answer produces an expression which is not a
   * solution of anything. The branch is refused instead, which is what the caller already does for
   * a branch the conditions cannot be solved for at all.
   */
  private static boolean isFitted(IExpr fitted, IAST cVars) {
    for (int i = 1; i <= cVars.argSize(); i++) {
      if (!fitted.isFree(cVars.get(i), true)) {
        return false;
      }
    }
    return isFamily(fitted, cVars);
  }

  /**
   * Whether the fitted expression is one at all, with or without constants left in it, and has lost
   * at least one of the constants the conditions were solved for.
   */
  private static boolean isFamily(IExpr fitted, IAST cVars) {
    if (fitted.isNIL() || fitted.isIndeterminate() || fitted.isDirectedInfinity()) {
      return false;
    }
    boolean lostOne = false;
    for (int i = 1; i <= cVars.argSize() && !lostOne; i++) {
      lostOne = fitted.isFree(cVars.get(i), true);
    }
    return lostOne && fitted.isFree(x -> x == S.Undefined || x == S.Indeterminate
        || x == S.ComplexInfinity || x.isAST(S.ConditionalExpression), true);
  }

  /**
   * Whether every condition is of the first degree in the constants. A contradiction between such
   * conditions is a proof that no member of the family meets them, where one between conditions of
   * any other kind may only be something <code>Solve</code> did not find.
   */
  private static boolean isLinearIn(IAST conditions, IAST cVars, EvalEngine engine) {
    // D takes a symbol for its variable, and C(1) is not one
    IASTAppendable rules = F.ListAlloc(cVars.argSize());
    IASTAppendable symbols = F.ListAlloc(cVars.argSize());
    for (int i = 1; i <= cVars.argSize(); i++) {
      IExpr symbol = F.Dummy("fC" + i);
      symbols.append(symbol);
      rules.append(F.Rule(cVars.get(i), symbol));
    }
    for (int k = 1; k <= conditions.argSize(); k++) {
      IExpr condition = conditions.get(k);
      IExpr residual =
          condition.isEqual() ? F.Subtract(condition.first(), condition.second()) : condition;
      residual = engine.evaluate(F.subst(residual, rules));
      for (int i = 1; i <= symbols.argSize(); i++) {
        IExpr slope = engine.evaluate(F.D(residual, symbols.get(i)));
        for (int j = 1; j <= symbols.argSize(); j++) {
          if (!slope.isFree(symbols.get(j), true)) {
            return false;
          }
        }
      }
    }
    return true;
  }

  /**
   * Solves the conditions one after the other, each for a single constant, and puts what it found
   * into the ones which follow.
   *
   * <p>
   * The last constant a condition mentions is tried first, so that the constants an underdetermined
   * problem keeps are the first ones.
   *
   * @return a <code>Solve</code> style result with one solution; the empty list when a condition
   *         contradicts the ones before it; {@link F#NIL} when a condition is not solved, or has
   *         more than one solution
   */
  private static IExpr solveInTurn(IAST conditions, IAST unorderedCVars, EvalEngine engine) {
    // in the order of their numbers; they were collected in the order the conditions mention them
    IASTAppendable cVars = unorderedCVars.copyAppendable();
    cVars
        .sortInplace((a, b) -> Integer.compare(a.first().toIntDefault(), b.first().toIntDefault()));
    IASTAppendable rules = F.ListAlloc(conditions.argSize());
    for (int k = 1; k <= conditions.argSize(); k++) {
      IExpr condition = engine.evaluate(F.subst(conditions.get(k), rules));
      if (condition.isTrue()) {
        continue;
      }
      if (condition.isFalse()) {
        return F.CEmptyList;
      }
      IExpr found = F.NIL;
      for (int i = cVars.argSize(); i >= 1 && found.isNIL(); i--) {
        IExpr cVar = cVars.get(i);
        if (condition.isFree(cVar, true)) {
          continue;
        }
        IExpr solved = engine.evaluate(F.SolveDistinct(condition, cVar));
        if (!solved.isListOfLists() || ((IAST) solved).argSize() == 0) {
          continue;
        }
        if (((IAST) solved).argSize() > 1) {
          // every one of them is a candidate, and following them all is what the list form does
          return F.NIL;
        }
        IExpr first = DSolveUtil.stripConditionalExpression(((IAST) solved).arg1());
        if (first.isList1() && first.first().isRuleAST() && first.first().first().equals(cVar)
            && first.first().second().isFree(cVar, true)) {
          found = first.first();
        }
      }
      if (found.isNIL()) {
        return F.NIL;
      }
      for (int r = 1; r <= rules.argSize(); r++) {
        IAST rule = (IAST) rules.get(r);
        rules.set(r, F.Rule(rule.arg1(), engine.evaluate(F.subst(rule.arg2(), F.list(found)))));
      }
      rules.append(found);
    }
    return rules.argSize() == 0 ? F.NIL : F.list(rules);
  }

  /**
   * Determines the constants from the first <code>cVars.argSize()</code> conditions and keeps the
   * result only if the conditions which were left over hold for it.
   *
   * @return a <code>Solve</code> style result, or {@link F#NIL}
   */
  private static IExpr solveFromSubset(IAST conditions, IAST cVars, EvalEngine engine) {
    int wanted = cVars.argSize();
    if (conditions.argSize() <= wanted) {
      return F.NIL;
    }
    for (int start = 1; start + wanted - 1 <= conditions.argSize(); start++) {
      IASTAppendable subset = F.ListAlloc(wanted);
      for (int i = 0; i < wanted; i++) {
        subset.append(conditions.get(start + i));
      }
      IExpr solutions = engine.evaluate(F.SolveDistinct(subset, cVars));
      if (!solutions.isList() || ((IAST) solutions).argSize() == 0) {
        continue;
      }
      for (int candidate = 1; candidate <= ((IAST) solutions).argSize(); candidate++) {
        IExpr candidateRules = ((IAST) solutions).get(candidate);
        if (!candidateRules.isList()) {
          continue;
        }
        IAST rules = (IAST) candidateRules;
        boolean consistent = true;
        for (int i = 1; i <= conditions.argSize(); i++) {
          if (i >= start && i < start + wanted) {
            continue;
          }
          IExpr checked = engine.evaluate(F.Simplify(F.subst(conditions.get(i), rules)));
          if (checked.isFalse()) {
            consistent = false;
            break;
          }
        }
        if (consistent) {
          return F.list(rules);
        }
      }
    }
    return F.NIL;
  }

  /**
   * Recursively constructs the constant-coefficient operator for the t-domain transformed
   * Euler-Cauchy equation. Maps x^k * D(y, {x, k}) -> D_t(Op(k-1)) - (k-1)*Op(k-1)
   */
  static IExpr getEulerCauchyOperator(int k, IExpr uFunc, IExpr tVar, EvalEngine engine) {
    if (k == 0) {
      return uFunc;
    }
    IExpr prev = getEulerCauchyOperator(k - 1, uFunc, tVar, engine);
    IExpr dPrev = engine.evaluate(F.D(prev, tVar));
    return S.Subtract.of(engine, dPrev, F.Times(F.ZZ(k - 1), prev));
  }

  static IExpr linearODE(IExpr coefficient1, IExpr coefficient0, IExpr xVar, IExpr C_1,
      EvalEngine engine) {
    return linearODE(coefficient1, coefficient0, xVar, C_1, false, engine);
  }

  /**
   * The dummy variable <code>K(k)</code> of an inert integral, the name the inert quadratures of
   * {@link #autonomousRelation} use as well.
   */
  private static IExpr inertVariable(int k) {
    return F.unaryAST1(S.initFinalHiddenSymbol("K"), F.ZZ(k));
  }

  /** The number <code>k</code> of an inert variable <code>K(k)</code>, or <code>0</code>. */
  private static int inertIndex(IExpr expr) {
    if (expr.isAST(S.initFinalHiddenSymbol("K"), 2) && expr.first().isInteger()) {
      int k = expr.first().toIntDefault();
      return k > 0 ? k : 0;
    }
    return 0;
  }

  /**
   * The inert variables <code>K(k)</code> of <code>expr</code> renumbered by <code>offset</code>:
   * an expression with inert integrals which goes into the integrand of another one keeps its
   * variables apart from the ones of the new integral.
   */
  static IExpr shiftInertVariables(IExpr expr, int offset) {
    IExpr shifted = expr.replaceAll(e -> {
      int k = inertIndex(e);
      return k > 0 ? inertVariable(k + offset) : F.NIL;
    });
    return shifted.isPresent() ? shifted : expr;
  }

  /**
   * The inert variables <code>K(k)</code> of <code>expr</code> renumbered <code>1, 2, ...</code> in
   * the order of their numbers. Distinct numbers stay distinct, so no integral takes over the
   * variable of another.
   */
  static IExpr compactInertVariables(IExpr expr) {
    java.util.TreeSet<Integer> indices = new java.util.TreeSet<>();
    expr.isFree(e -> {
      int k = inertIndex(e);
      if (k > 0) {
        indices.add(k);
      }
      return false;
    }, true);
    if (indices.isEmpty() || indices.last() == indices.size()) {
      return expr;
    }
    java.util.Map<Integer, Integer> numbers = new java.util.HashMap<>();
    for (int k : indices) {
      numbers.put(k, numbers.size() + 1);
    }
    IExpr renumbered = expr.replaceAll(e -> {
      int k = inertIndex(e);
      return k > 0 ? inertVariable(numbers.get(k)) : F.NIL;
    });
    return renumbered.isPresent() ? renumbered : expr;
  }

  /**
   * The integral of <code>integrand</code> from <code>1</code> to <code>upper</code>, inert:
   * <code>Inactive(Integrate)[f(K(k)), {K(k), 1, upper}]</code>. The variable is renamed
   * everywhere in the integrand, so an inert integral inside it gets <code>K(k)</code> as its upper
   * limit.
   */
  static IExpr inertIntegral(IExpr integrand, IExpr variable, IExpr upper, int k) {
    return inertIntegral(integrand, variable, F.C1, upper, k);
  }

  /**
   * {@link #inertIntegral(IExpr, IExpr, IExpr, int)} from <code>lower</code>: the point of an
   * initial condition, where the integral is zero.
   */
  static IExpr inertIntegral(IExpr integrand, IExpr variable, IExpr lower, IExpr upper, int k) {
    IExpr dummy = inertVariable(k);
    EvalEngine engine = EvalEngine.get();
    // the factors free of the variable are taken out: -Inactive(Integrate)[g(K(1)), ...], not
    // Inactive(Integrate)[-g(K(1)), ...]
    IExpr together = engine.evaluate(F.Together(integrand));
    if (together.isPlus()) {
      // E^J*g - k*E^J*g has the common factor (1-k)*E^J*g
      IExpr factored = engine.evaluate(F.Factor(together));
      if (factored.isTimes()) {
        together = factored;
      }
    }
    IASTAppendable outside = F.TimesAlloc(2);
    IASTAppendable inside = F.TimesAlloc(2);
    IAST factors = together.isTimes() ? (IAST) together : F.Times(together);
    for (IExpr factor : factors) {
      (factor.isFree(variable) ? outside : inside).append(factor);
    }
    if (inside.argSize() == 0) {
      inside.append(F.C1);
    }
    IExpr body = engine.evaluate(F.subst(inside.oneIdentity1(), variable, dummy));
    IExpr integral =
        F.binaryAST2(F.Inactive(S.Integrate), body, F.list(dummy, lower, upper));
    return outside.argSize() == 0 ? integral
        : engine.evaluate(F.Times(outside.oneIdentity1(), integral));
  }

  /**
   * The solution of <code>y' + coefficient1*y + coefficient0 == 0</code>.
   *
   * @param inert whether an integral without a closed form stays in the solution, inert, in place
   *        of declining: <code>y' == E^(-Sin(x)) + Cos(x)*y</code> is
   *        <code>E^Sin(x)*(C(1) + Inactive(Integrate)[E^(-2*Sin(K(1))), {K(1), 1, x}])</code>
   */
  static IExpr linearODE(IExpr coefficient1, IExpr coefficient0, IExpr xVar, IExpr C_1,
      boolean inert, EvalEngine engine) {
    return linearODE(coefficient1, coefficient0, xVar, C_1, inert, F.C1, engine);
  }

  /**
   * {@link #linearODE(IExpr, IExpr, IExpr, IExpr, boolean, EvalEngine)} with the inert integrals
   * starting at <code>lower</code>.
   */
  private static IExpr linearODE(IExpr coefficient1, IExpr coefficient0, IExpr xVar, IExpr C_1,
      boolean inert, IExpr lower, EvalEngine engine) {
    int dummy = 1;
    IExpr pExponent = DSolveContext.integrate(coefficient1, xVar, engine);
    if (pExponent.isNIL()) {
      if (!inert) {
        return F.NIL;
      }
      pExponent = inertIntegral(coefficient1, xVar, lower, xVar, dummy++);
    }
    IExpr pInt = engine.evaluate(F.Exp(pExponent));

    if (coefficient0.isZero()) {
      return F.Divide(C_1, pInt).eval(engine);
    } else {
      IExpr integrand = F.Times(F.CN1, coefficient0, pInt);
      IExpr qIntegral = DSolveContext.integrate(integrand, xVar, engine);
      if (qIntegral.isNIL()) {
        if (!inert) {
          return F.NIL;
        }
        qIntegral = inertIntegral(engine.evaluate(integrand), xVar, lower, xVar, dummy);
      }
      final IExpr base = pInt.isPower() && pInt.exponent().isInteger() ? pInt.base() : pInt;
      if (base.isPlus() && base.isPolynomial(xVar)) {
        // (x^2/2+x^3/3)/(1+x)^2+C(1)/(1+x)^2 without expanding the denominators
        return engine.evaluate(F.Plus(F.Divide(F.Expand(qIntegral), pInt), F.Divide(C_1, pInt)));
      }
      IExpr qInt = engine.evaluate(F.Plus(C_1, F.Expand(qIntegral)));
      return F.Expand(F.Divide(qInt, pInt)).eval(engine);
    }
  }

  /**
   * Solves Euler-Cauchy differential equations of the form: a_n * x^n * y^(n) + ... + a_1 * x * y'
   * + a_0 * y = f(x)
   */
  static IExpr solveEulerCauchyODE(LinearODEForm lf, IExpr yFunction, IExpr xVar, IExpr c_n,
      DSolveContext ctx) {
    EvalEngine engine = ctx.engine;
    int n = lf.order;
    if (n < 1 || lf.a[n].isZero()) {
      return F.NIL;
    }

    // The centre is read off the leading coefficient: c[n](x) == a[n]*(x-b)^n gives
    // n*c[n]/c[n]' == x-b. A leading coefficient which does not depend on x has no centre and
    // belongs to the constant coefficient solver.
    IExpr leadingDerivative = engine.evaluate(F.D(lf.a[n], xVar));
    if (leadingDerivative.isZero()) {
      return F.NIL;
    }
    IExpr centre = engine.evaluate(F.Cancel(
        F.Together(F.Subtract(xVar, F.Divide(F.Times(F.ZZ(n), lf.a[n]), leadingDerivative)))));
    if (!centre.isFree(xVar)) {
      return F.NIL;
    }
    IExpr shifted = engine.evaluate(F.Subtract(xVar, centre));

    IExpr[] a = new IExpr[n + 1];
    for (int k = 0; k <= n; k++) {
      if (lf.a[k].isZero()) {
        a[k] = F.C0;
        continue;
      }
      a[k] = engine.evaluate(F.Cancel(F.Together(F.Divide(lf.a[k], F.Power(shifted, F.ZZ(k))))));
      if (!a[k].isFree(xVar)) {
        // Not of the Cauchy-Euler shape about this centre.
        return F.NIL;
      }
    }
    if (a[n].isZero()) {
      return F.NIL;
    }

    // Substituting x - b == E^t turns (x-b)^k*y^(k) into a product of the operators t d/dt, so the
    // equation becomes one with constant coefficients.
    IExpr tVar = F.Dummy("t");
    IExpr uDummy = F.Dummy("u");
    IExpr uFunc = F.unaryAST1(uDummy, tVar);

    IASTAppendable newLhsTerms = F.PlusAlloc(n + 2);
    for (int k = 0; k <= n; k++) {
      if (!a[k].isZero()) {
        newLhsTerms.append(F.Times(a[k], getEulerCauchyOperator(k, uFunc, tVar, engine)));
      }
    }
    if (!lf.g.isZero()) {
      newLhsTerms
          .append(engine.evaluate(F.Negate(F.subst(lf.g, xVar, F.Plus(centre, F.Exp(tVar))))));
    }

    IExpr newLhs = engine.evaluate(newLhsTerms);
    LinearODEForm tForm = LinearODEForm.extract(newLhs, uFunc, tVar, engine);
    if (tForm == null || tForm.order != n) {
      return F.NIL;
    }
    IExpr tSol = solveLinearConstantCoefficients(tForm, tVar, c_n, ctx);
    if (tSol.isNIL()) {
      // Variation of parameters does not close every integral the transformed forcing leads to.
      // The transformed equation is an ordinary one with constant coefficients, so the rest of the
      // cascade, and the Laplace transform at the end of it, can be asked for it instead.
      IAST branches = solveSubODE(F.Equal(newLhs, F.C0), tVar, uFunc, c_n, ctx);
      if (branches.argSize() != 1) {
        return F.NIL;
      }
      tSol = branches.arg1();
    }
    return engine.evaluate(F.subst(tSol, tVar, F.Log(shifted)));
  }

  /**
   * Solves linear ODEs using the Laplace Transform method. Manually constructs the s-domain
   * algebraic equation.
   */
  static IExpr solveLaplaceODE(IExpr lhs, IExpr yFunction, IExpr xVar, int n, IExpr c_n,
      EvalEngine engine) {
    if (n < 1)
      return F.NIL;

    IExpr s = F.Dummy("s");
    IExpr Y = F.Dummy("Y");
    IExpr head = yFunction.head();

    // 1. Extract constant coefficients
    IExpr[] coeffs = new IExpr[n + 1];
    IExpr rest = lhs;
    for (int k = n; k >= 1; k--) {
      IExpr dyx = engine.evaluate(F.D(yFunction, F.List(xVar, F.ZZ(k))));
      IExpr c = engine.evaluate(F.Coefficient(rest, dyx));
      if (!c.isFree(xVar) || !c.isFree(head))
        return F.NIL;
      coeffs[k] = c;
      rest = engine.evaluate(F.Subtract(rest, F.Times(c, dyx)));
    }
    IExpr c0 = engine.evaluate(F.Coefficient(rest, yFunction));
    if (!c0.isFree(xVar) || !c0.isFree(head))
      return F.NIL;
    coeffs[0] = c0;

    IExpr freeTerm = engine.evaluate(F.Subtract(rest, F.Times(c0, yFunction)));

    // 2. Map Initial Conditions
    IExpr[] y0 = new IExpr[n];
    for (int k = 0; k < n; k++) {
      y0[k] = (k == 0) ? c_n : F.C(engine.incConstantCounter());
    }

    // 3. Construct s-domain Equation
    IASTAppendable sEq = F.PlusAlloc(n + 1);
    for (int k = 0; k <= n; k++) {
      if (coeffs[k].isZero())
        continue;

      IASTAppendable L_yk = F.PlusAlloc(k + 1);
      IExpr sPowY = (k == 0) ? Y : F.Times(F.Power(s, F.ZZ(k)), Y);
      L_yk.append(sPowY);

      for (int i = 0; i < k; i++) {
        IExpr sPow = (k - 1 - i == 0) ? F.C1 : F.Power(s, F.ZZ(k - 1 - i));
        L_yk.append(F.Times(F.CN1, sPow, y0[i]));
      }
      sEq.append(F.Times(coeffs[k], L_yk));
    }

    // 4. Transform Forcing Function (Now handled natively by rules!)
    // an impulse at the initial point x == 0 switches its response on there: it is transformed on
    // its own, so that the constants stay the values before the impulse
    IAST impulse = F.DiracDelta(xVar);
    IASTAppendable impulseTerms = F.PlusAlloc();
    if (!freeTerm.isZero()) {
      IExpr expanded = engine.evaluate(F.Expand(freeTerm));
      IASTAppendable otherTerms = F.PlusAlloc();
      for (IExpr term : expanded.isPlus() ? (IAST) expanded : F.List(expanded)) {
        (term.has(impulse) ? impulseTerms : otherTerms).append(term);
      }
      IExpr other = impulseTerms.argSize() == 0 ? freeTerm : otherTerms.oneIdentity0();
      if (!other.isZero()) {
        IExpr transFree = engine.evaluate(F.LaplaceTransform(other, xVar, s));
        if (!transFree.isFree(S.LaplaceTransform))
          return F.NIL;
        sEq.append(transFree);
      }
    }

    IExpr inverse = inverseLaplaceOfRoot(engine.evaluate(sEq), Y, s, xVar, engine);
    if (inverse.isNIL()) {
      return F.NIL;
    }
    if (impulseTerms.argSize() > 0) {
      IExpr transImpulse =
          engine.evaluate(F.LaplaceTransform(impulseTerms.oneIdentity0(), xVar, s));
      if (!transImpulse.isFree(S.LaplaceTransform)) {
        return F.NIL;
      }
      IASTAppendable response = F.PlusAlloc();
      for (int k = 0; k <= n; k++) {
        if (!coeffs[k].isZero()) {
          response.append(F.Times(coeffs[k], k == 0 ? Y : F.Times(F.Power(s, F.ZZ(k)), Y)));
        }
      }
      response.append(transImpulse);
      IExpr delayed = inverseLaplaceOfRoot(engine.evaluate(response), Y, s, xVar, engine);
      if (delayed.isNIL()) {
        return F.NIL;
      }
      return engine.evaluate(F.Plus(inverse, F.Times(F.HeavisideTheta(xVar), delayed)));
    }
    return inverse;
  }

  /** The inverse transform of the root <code>Y</code> of <code>algebraicEq == 0</code>. */
  @org.matheclipse.core.annotation.AllowNIL
  private static IExpr inverseLaplaceOfRoot(IExpr algebraicEq, IExpr Y, IExpr s, IExpr xVar,
      EvalEngine engine) {
    // 5. Solve for Y
    IExpr ySolList = engine.evaluate(F.SolveDistinct(F.Equal(algebraicEq, F.C0), Y));
    if (ySolList.isList() && ((IAST) ySolList).argSize() > 0) {
      IAST firstSol = (IAST) ((IAST) ySolList).arg1();
      IExpr y_s = firstSol.isList() ? firstSol.arg1().second() : firstSol.second();

      if (y_s.isPresent()) {
        if (y_s.isZero()) {
          return F.C0;
        }
        // 6. Inverse Transform (Now handled natively by rules!)
        IExpr inverse = engine.evaluate(F.InverseLaplaceTransform(y_s, s, xVar));
        if (inverse.isFree(S.InverseLaplaceTransform)) {
          return engine.evaluate(F.Simplify(inverse));
        }
      }
    }
    return F.NIL;
  }

  /**
   * Solves the reduced equation <code>newLhs == 0</code> of a reduction of order for
   * <code>vFunc</code>, a function of <code>var</code>, after normalizing the coefficient of its
   * highest derivative <code>highest</code> to <code>1</code>.
   *
   * @return the solutions for <code>vFunc</code>, or {@link F#NIL} if there are none
   */
  private static IAST solveReducedV(IExpr newLhs, IExpr highest, IExpr var, IExpr vFunc,
      IExpr c_n, DSolveContext ctx) {
    EvalEngine engine = ctx.engine;
    IExpr coefficient = engine.evaluate(F.Coefficient(newLhs, highest));
    if (!coefficient.isZero() && !coefficient.isOne()) {
      newLhs = engine.evaluate(F.Simplify(F.Divide(newLhs, coefficient)));
    }
    IExpr vSols = solveSingleODE(F.Equal(newLhs, F.C0), var, F.List(vFunc), c_n, ctx);
    if (vSols.isNIL()) {
      vSols = odeSolve(engine, F.Equal(newLhs, F.C0), var, vFunc, c_n);
    }
    if (vSols.isList()) {
      return vSols.argSize() > 0 ? (IAST) vSols : F.NIL;
    }
    return vSols.isPresent() ? F.List(vSols) : F.NIL;
  }

  /**
   * Applies Reduction of Order for Non-Linear ODEs of order n >= 2. Case 1: Missing dependent
   * variable y(x). Substitutes v(x) = y'(x). Case 2: Missing independent variable x (for n=2).
   * Substitutes y' = v(y) and y'' = v(y)*v'(y).
   */
  static IExpr solveReductionOfOrderODE(IExpr lhs, IExpr yFunction, IExpr xVar, int n, IExpr c_n,
      DSolveContext ctx) {
    EvalEngine engine = ctx.engine;
    if (n < 2)
      return F.NIL;

    // Case 1: Missing dependent variable y(x)
    IExpr p0 = F.Dummy("p0");
    IExpr testExpr = engine.evaluate(F.subst(lhs, yFunction, p0));

    if (testExpr.isFree(p0)) {
      IExpr vSym = F.Dummy("v");
      IExpr vFunc = F.unaryAST1(vSym, xVar);
      IASTAppendable rules = F.ListAlloc(n);

      for (int k = 1; k <= n; k++) {
        IExpr dky = engine.evaluate(F.D(yFunction, F.List(xVar, F.ZZ(k))));
        IExpr dkv = (k == 1) ? vFunc : engine.evaluate(F.D(vFunc, F.List(xVar, F.ZZ(k - 1))));
        rules.append(F.Rule(dky, dkv));
      }
      IExpr newLhs = engine.evaluate(F.subst(lhs, rules));

      IExpr highestV = engine.evaluate(F.D(vFunc, F.List(xVar, F.ZZ(n - 1))));
      IAST roots = solveReducedV(newLhs, highestV, xVar, vFunc, c_n, ctx);
      if (roots.isPresent()) {
        IASTAppendable resultList = F.ListAlloc();
        IExpr C_2 = F.C(engine.incConstantCounter());
        for (int r = 1; r <= roots.argSize(); r++) {
          IExpr vSol = roots.get(r);
          IExpr vIntegral = DSolveContext.integrate(vSol, xVar, engine);
          if (vIntegral.isNIL()) {
            continue;
          }
          IExpr ySol = engine.evaluate(F.Plus(vIntegral, C_2));
          resultList.append(ySol);
        }
        return resultList.argSize() == 1 ? resultList.arg1() : resultList;
      }
    }

    // Case 2: Missing independent variable x (Specifically for 2nd order ODEs)
    if (n == 2) {
      IExpr dyx = engine.evaluate(F.D(yFunction, xVar));
      IExpr d2yx = engine.evaluate(F.D(yFunction, F.List(xVar, F.C2)));

      IExpr p1 = F.Dummy("p1");
      IExpr p2 = F.Dummy("p2");
      IAST replaceRules2 = F.List(F.Rule(d2yx, p2), F.Rule(dyx, p1), F.Rule(yFunction, p0));
      IExpr testExprX = engine.evaluate(F.subst(lhs, replaceRules2));

      if (testExprX.isFree(xVar)) {
        IExpr vSym = F.Dummy("v");
        IExpr yDummy = F.Dummy("Y");
        IExpr vFunc = F.unaryAST1(vSym, yDummy);
        IExpr vPrime = engine.evaluate(F.D(vFunc, yDummy));

        IExpr newLhs = engine.evaluate(F.subst(testExprX,
            F.List(F.Rule(p2, F.Times(vFunc, vPrime)), F.Rule(p1, vFunc), F.Rule(p0, yDummy))));

        IAST roots = solveReducedV(newLhs, vPrime, yDummy, vFunc, c_n, ctx);
        if (roots.isPresent()) {
          IASTAppendable resultList = F.ListAlloc();
          IExpr C_2 = F.C(engine.incConstantCounter());

          for (int r = 1; r <= roots.argSize(); r++) {
            IExpr vSol = roots.get(r);
            // The first integral y'^2 == F(y) + C(1) is where an initial condition for y'(x0) can
            // still be used. Fitting the constant now often turns the second integration from an
            // elliptic one into an elementary one, which is how y''(x) == y(x)^3 with
            // y(0) == 5 and y'(0) == 25/Sqrt(2) becomes solvable at all.
            vSol = fitFirstIntegral(vSol, yDummy, yFunction.head(), xVar, c_n, ctx);
            if (vSol.isNIL()) {
              continue;
            }
            IExpr f_y = engine.evaluate(F.subst(vSol, yDummy, yFunction));

            // Formulate: y'(x) - f_y = 0. The coefficient of y' is naturally 1 here.
            IExpr firstOrderEq = F.Equal(S.Subtract.of(engine, dyx, f_y), F.C0);
            IExpr ySols = solveSingleODE(firstOrderEq, xVar, F.List(yFunction), C_2, ctx);
            if (ySols.isNIL()) {
              ySols = odeSolve(engine, firstOrderEq, xVar, yFunction, C_2);
            }

            if (ySols.isList()) {
              resultList.appendArgs((IAST) ySols);
            } else if (ySols.isPresent()) {
              resultList.append(ySols);
            }
          }
          if (resultList.argSize() > 0) {
            return resultList.argSize() == 1 ? resultList.arg1() : resultList;
          }
        }
      }
    }
    if (n >= 3) {
      return solveAutonomousHigherOrder(lhs, yFunction, xVar, n, c_n, ctx);
    }
    return F.NIL;
  }

  /**
   * An autonomous equation of order <code>n &gt;= 3</code>, <code>y^(n) == f(y, y', ...,
   * y^(n-1))</code> with no <code>x</code> in it, reduced by <code>p == y'</code> taken as a
   * function of <code>y</code>.
   *
   * <p>
   * Along a solution <code>d/dx == p*d/dy</code>, so the derivatives are <code>D_1 == p</code>,
   * <code>D_(k+1) == p*dD_k/dy</code> (<code>y'' == p*p'</code>, <code>y''' == p^2*p'' +
   * p*p'^2</code>, ...), and putting them in leaves an equation of order <code>n-1</code> in
   * <code>p(y)</code>, which the cascade is asked for. What is left, <code>y' == p(y)</code>, is
   * separable. The constants are numbered: those of <code>p</code> first, the one of the quadrature
   * last. For <code>n == 2</code> this is the second case of {@link #solveReductionOfOrderODE},
   * which is kept as it is. When the quadrature is not elementary the answer is the relation
   * {@link #autonomousRelation} gives, once nothing else in the cascade has answered the equation.
   *
   * @return the branches of the solution, or {@link F#NIL}
   */
  private static IExpr solveAutonomousHigherOrder(IExpr lhs, IExpr yFunction, IExpr xVar, int n,
      IExpr c_n, DSolveContext ctx) {
    EvalEngine engine = ctx.engine;
    if (ctx.conditions.argSize() > 0 || !c_n.isAST(S.C, 2)) {
      // the constants of the two stages are fitted by nobody
      return F.NIL;
    }
    IExpr[] reduction = autonomousReduction(lhs, yFunction, xVar, n, engine);
    if (reduction == null) {
      return F.NIL;
    }
    IExpr yDummy = reduction[0];
    IAST pBranches = firstStageBranches(reduction, n, c_n, ctx);
    IExpr dyx = engine.evaluate(F.D(yFunction, xVar));
    int first = c_n.first().toIntDefault();
    IASTAppendable resultList = F.ListAlloc(pBranches.argSize());
    for (int r = 1; r <= pBranches.argSize(); r++) {
      IExpr pBranch = pBranches.get(r);
      // The constants of the first stage are hidden in plain symbols while the second stage runs:
      // its DSolve names its own constant from the same supply, and would take one of them again.
      // Afterwards they are what they were, and the second stage's constant comes after them.
      IASTAppendable stageOne = F.ListAlloc();
      DSolveUtil.extractCVars(pBranch, stageOne);
      IASTAppendable toHidden = F.ListAlloc(n - 1);
      IASTAppendable fromHidden = F.ListAlloc(n - 1);
      IExpr[] hidden = new IExpr[n - 1];
      for (int i = 1; i <= n - 1; i++) {
        hidden[i - 1] = F.Dummy("cauto" + i);
        toHidden.append(F.Rule(stageOne.get(i), hidden[i - 1]));
        fromHidden.append(F.Rule(hidden[i - 1], stageOne.get(i)));
      }
      IExpr pHidden = F.subst(pBranch, toHidden);
      IExpr slope = engine.evaluate(F.subst(pHidden, yDummy, yFunction));
      IExpr firstOrderEq = F.Equal(F.Subtract(dyx, slope), F.C0);
      IExpr ySolution =
          ctx.evalTimeConstrained(F.DSolve(F.List(firstOrderEq), F.List(yFunction), xVar), 5);
      if (ySolution.isNIL()) {
        continue;
      }
      IAST bodies = DSolveUtil.extractSolveResults(ySolution);
      for (int b = 1; b <= bodies.argSize(); b++) {
        IExpr body = bodies.get(b);
        if (body.isAST(S.Function)) {
          body = engine.evaluate(F.unaryAST1(body, xVar));
        }
        IASTAppendable stageTwo = F.ListAlloc();
        DSolveUtil.extractCVars(body, stageTwo);
        if (stageTwo.argSize() != 1 || body.isFree(xVar, true)) {
          // a constant solution, or not the one-constant answer a first order equation has
          continue;
        }
        body = F.subst(F.subst(body, stageTwo.arg1(), F.C(first + n - 1)), fromHidden);
        IASTAppendable all = F.ListAlloc();
        DSolveUtil.extractCVars(body, all);
        boolean hiddenLeft = false;
        for (IExpr h : hidden) {
          hiddenLeft |= !body.isFree(h, true);
        }
        if (all.argSize() != n || hiddenLeft || !DSolveContext.isUsable(body)) {
          continue;
        }
        resultList.append(body);
      }
    }
    if (resultList.argSize() == 0) {
      return F.NIL;
    }
    return resultList.argSize() == 1 ? resultList.arg1() : resultList;
  }

  /**
   * The equation for <code>p(Y) == y'</code> an autonomous equation of order <code>n</code> reduces
   * to, as <code>{Y, p(Y), equation}</code>, or <code>null</code> if the equation has an
   * <code>x</code> in it or no <code>y</code>.
   */
  private static IExpr[] autonomousReduction(IExpr lhs, IExpr yFunction, IExpr xVar, int n,
      EvalEngine engine) {
    // y^(k) -> a marker, k = n..0, to see whether x is left
    IExpr[] markers = new IExpr[n + 1];
    IASTAppendable toMarkers = F.ListAlloc(n + 1);
    for (int k = n; k >= 1; k--) {
      markers[k] = F.Dummy("d" + k);
      toMarkers.append(F.Rule(engine.evaluate(F.D(yFunction, F.List(xVar, F.ZZ(k)))), markers[k]));
    }
    markers[0] = F.Dummy("d0");
    toMarkers.append(F.Rule(yFunction, markers[0]));
    IExpr marked = engine.evaluate(F.subst(lhs, toMarkers));
    if (!marked.isFree(xVar, true) || marked.isFree(markers[0], true)
        || !marked.isFree(yFunction.head(), true)) {
      return null;
    }
    // the chain D_1 == p(Y), D_(k+1) == p(Y)*dD_k/dY. The names are not Y and p: the methods the
    // reduced equation goes to make dummies of those names for their own use.
    IExpr yDummy = F.Dummy("Yauto");
    IExpr pFunc = F.unaryAST1(F.Dummy("pauto"), yDummy);
    IExpr[] chain = autonomousChain(pFunc, yDummy, n, engine);
    IASTAppendable toChain = F.ListAlloc(n + 1);
    for (int k = n; k >= 1; k--) {
      toChain.append(F.Rule(markers[k], chain[k]));
    }
    toChain.append(F.Rule(markers[0], yDummy));
    IExpr reduced = engine.evaluate(F.subst(marked, toChain));
    IExpr highest = engine.evaluate(F.D(pFunc, F.List(yDummy, F.ZZ(n - 1))));
    IExpr coefficient = engine.evaluate(F.Coefficient(reduced, highest));
    if (coefficient.isZero() || !reduced.isFree(xVar, true)) {
      return null;
    }
    if (!coefficient.isOne()) {
      // expanded, not simplified: Simplify writes p' - f/p as one quotient, which the first order
      // methods do not read as an equation linear in p'
      reduced = engine.evaluate(F.Expand(F.Divide(reduced, coefficient)));
    }
    return new IExpr[] {yDummy, pFunc, reduced};
  }

  /** The derivatives <code>D_1 == p, D_(k+1) == p*dD_k/dY</code>, indexed 1 to n. */
  private static IExpr[] autonomousChain(IExpr p, IExpr yDummy, int n, EvalEngine engine) {
    IExpr[] chain = new IExpr[n + 1];
    chain[1] = p;
    for (int k = 1; k < n; k++) {
      chain[k + 1] = engine.evaluate(F.Expand(F.Times(p, F.D(chain[k], yDummy))));
    }
    return chain;
  }

  /**
   * The solutions <code>p(Y)</code> of the reduced equation, with their constants numbered from
   * <code>c_n</code>; only those with all <code>n-1</code> constants are kept.
   */
  private static IAST firstStageBranches(IExpr[] reduction, int n, IExpr c_n, DSolveContext ctx) {
    IExpr yDummy = reduction[0];
    IExpr pFunc = reduction[1];
    IAST pBranches = solveSubODE(F.Equal(reduction[2], F.C0), yDummy, pFunc, c_n, ctx);
    IASTAppendable kept = F.ListAlloc(pBranches.argSize());
    for (int r = 1; r <= pBranches.argSize(); r++) {
      IExpr pBranch = DSolveUtil.stripConditionalExpression(pBranches.get(r));
      if (pBranch.isNIL() || !pBranch.isFree(pFunc.head(), true)
          || !DSolveContext.isUsable(pBranch)) {
        continue;
      }
      IASTAppendable constants = F.ListAlloc();
      DSolveUtil.extractCVars(pBranch, constants);
      if (constants.argSize() != n - 1) {
        continue;
      }
      kept.append(DSolveUtil.renumberConstants(pBranch, c_n, ctx.engine));
    }
    return kept;
  }

  /**
   * The answer to an autonomous equation of order <code>n &gt;= 2</code> whose reduction to
   * <code>y' == p(y)</code> works but whose quadrature does not: the relation
   * <code>Inactive(Integrate)[1/p(K(1)), {K(1), 1, y(x)}] == x + C(n)</code> for the equation to be
   * solved for <code>y(x)</code>. A pair of branches <code>+-p</code> is one relation, squared on
   * both sides. The integral is inert: it is not elementary, and integrating it would not end.
   *
   * <p>
   * Every <code>p</code> is put back into the equation before it is used: the derivatives it
   * implies, <code>y' == p</code>, <code>y'' == p*p'</code>, ..., have to satisfy the equation at
   * sample points, with the constants and parameters given values. One which does not is dropped.
   *
   * @return <code>Solve(relation, y(x))</code>, the inverse function of the quadrature if it has a
   *         closed form, or {@link F#NIL}
   */
  static IExpr autonomousRelation(IExpr equation, IExpr yFunction, IExpr xVar, IExpr c_n,
      DSolveContext ctx) {
    EvalEngine engine = ctx.engine;
    if (ctx.conditions.argSize() > 0 || !c_n.isAST(S.C, 2)) {
      return F.NIL;
    }
    IExpr lhs =
        equation.isEqual() ? S.Subtract.of(engine, equation.first(), equation.second()) : equation;
    lhs = engine.evaluate(F.ExpandAll(lhs));
    int n = LinearODEForm.highestDerivativeOrder(lhs, yFunction.head(), xVar);
    if (n < 2) {
      return F.NIL;
    }
    IExpr[] reduction = autonomousReduction(lhs, yFunction, xVar, n, engine);
    if (reduction == null) {
      return F.NIL;
    }
    IExpr yDummy = reduction[0];
    IAST pBranches = firstStageBranches(reduction, n, c_n, ctx);
    IASTAppendable verified = F.ListAlloc(pBranches.argSize());
    for (int r = 1; r <= pBranches.argSize(); r++) {
      if (solvesAutonomous(lhs, yFunction, xVar, n, pBranches.get(r), yDummy, engine)) {
        verified.append(pBranches.get(r));
      }
    }
    IExpr p;
    boolean squared;
    if (verified.argSize() == 1) {
      p = verified.arg1();
      squared = false;
    } else if (verified.argSize() == 2 && isVanishing(
        engine.evaluate(F.Together(F.Plus(verified.arg1(), verified.arg2()))), engine)) {
      p = verified.arg1().isNegativeSigned() ? verified.arg2() : verified.arg1();
      squared = true;
    } else {
      return F.NIL;
    }
    int first = c_n.first().toIntDefault();
    // a quadrature with a closed form G: y is the inverse function of it, and for the two
    // branches +-p the relation G(y)^2 == (x+C)^2 holds, which Solve may invert; the constant
    // G(1) of the definite integral from 1 is a shift of C
    IExpr antiderivative =
        DSolveContext.integrate(engine.evaluate(F.Power(p, F.CN1)), yDummy, engine);
    if (antiderivative.isPresent()
        && antiderivative.isFree(x -> x.isAST(S.Integrate) || x.isInactiveFunction(S.Integrate),
            true)) {
      if (!squared) {
        IExpr g = F.Function(F.subst(antiderivative, yDummy, F.Slot1));
        return F.list(F.list(F.Rule(yFunction,
            F.unaryAST1(F.unaryAST1(S.InverseFunction, g), F.Plus(xVar, F.C(first + n - 1))))));
      }
      final IAST relation = F.Equal(F.Sqr(F.subst(antiderivative, yDummy, yFunction)),
          F.Sqr(F.Plus(xVar, F.C(first + n - 1))));
      IExpr solved = TimeLimits.callOrNil(engine,
          () -> engine.evalQuiet(F.Solve(relation, yFunction)), MachineProfile.millis(5000));
      if (solved.isListOfLists()) {
        // squaring may add roots which solve neither branch
        IASTAppendable solutions = F.ListAlloc(solved.argSize());
        for (IExpr rules : (IAST) solved) {
          IExpr solution = ((IAST) rules).argSize() == 1 && rules.first().isRule()
              && rules.first().first().equals(yFunction) ? rules.first().second() : F.NIL;
          if (solution.isPresent() && solution.isFree(h -> h == S.Solve || h == S.InverseFunction
              || h == S.Integrate || h == S.Root, true)
              && solvesAt(lhs, yFunction, xVar, n, solution, engine)) {
            solutions.append(rules);
          }
        }
        if (solutions.argSize() > 0) {
          return solutions;
        }
      }
      // no root which is shown to solve the equation: the relation, with the integral inert
    }
    IExpr k1 = F.unaryAST1(S.initFinalHiddenSymbol("K"), F.C1);
    IExpr integrand = engine.evaluate(F.Power(F.subst(p, yDummy, k1), F.CN1));
    IExpr integral = F.binaryAST2(F.Inactive(S.Integrate), integrand, F.list(k1, F.C1, yFunction));
    IExpr right = F.Plus(xVar, F.C(first + n - 1));
    IExpr relation = squared ? F.Equal(F.Sqr(integral), F.Sqr(right)) : F.Equal(integral, right);
    return F.Solve(relation, yFunction);
  }

  /**
   * Whether <code>y(x) == solution</code> makes the left-hand side of an equation of order
   * <code>n</code> vanish at three sample points, with the constants and parameters given values; a
   * point where it can't be evaluated is skipped, and one point at least has to be evaluated.
   */
  private static boolean solvesAt(IExpr lhs, IExpr yFunction, IExpr xVar, int n, IExpr solution,
      EvalEngine engine) {
    IASTAppendable rules = F.ListAlloc(n + 1);
    for (int k = n; k >= 1; k--) {
      rules.append(F.Rule(engine.evaluate(F.D(yFunction, F.List(xVar, F.ZZ(k)))),
          engine.evaluate(F.D(solution, F.List(xVar, F.ZZ(k))))));
    }
    rules.append(F.Rule(yFunction, solution));
    IExpr residual = engine.evalQuiet(F.subst(lhs, rules));
    IExpr withConstants = withNumericConstants(residual);
    // the parameters of the equation
    IAST parameters = new VariablesSet(withConstants).getVarList();
    IASTAppendable parameterValues = F.ListAlloc(parameters.argSize());
    int index = 0;
    for (int i = 1; i <= parameters.argSize(); i++) {
      if (!parameters.get(i).equals(xVar)) {
        parameterValues.append(F.Rule(parameters.get(i), F.num(0.43 + 0.19 * (++index))));
      }
    }
    IExpr sampled = F.subst(withConstants, parameterValues);
    int evaluated = 0;
    for (double point : new double[] {0.29, 0.53, 0.71}) {
      IExpr value = engine.evalQuiet(F.N(F.subst(sampled, xVar, F.num(point))));
      if (!value.isNumber()) {
        continue;
      }
      double deviation = value.abs().evalfNaN();
      if (Double.isNaN(deviation) || Double.isInfinite(deviation)) {
        continue;
      }
      if (deviation > 1e-8) {
        return false;
      }
      evaluated++;
    }
    return evaluated > 0;
  }

  /** The expression with a different number for each integration constant <code>C(i)</code>. */
  private static IExpr withNumericConstants(IExpr expr) {
    IASTAppendable constants = F.ListAlloc();
    DSolveUtil.extractCVars(expr, constants);
    IASTAppendable values = F.ListAlloc(constants.argSize());
    for (int i = 1; i <= constants.argSize(); i++) {
      values.append(F.Rule(constants.get(i), F.num(0.37 + 0.11 * i)));
    }
    return F.subst(expr, values);
  }

  /**
   * Whether <code>y' == p(y)</code> solves the autonomous equation: the derivatives it implies are
   * put into the equation, the constants and parameters given values, and the result has to vanish
   * at every sample of <code>y</code> where it can be evaluated, and be evaluated at three at
   * least.
   */
  private static boolean solvesAutonomous(IExpr lhs, IExpr yFunction, IExpr xVar, int n, IExpr p,
      IExpr yDummy, EvalEngine engine) {
    IExpr[] chain = autonomousChain(p, yDummy, n, engine);
    IASTAppendable rules = F.ListAlloc(n + 1);
    for (int k = n; k >= 1; k--) {
      rules.append(F.Rule(engine.evaluate(F.D(yFunction, F.List(xVar, F.ZZ(k)))), chain[k]));
    }
    rules.append(F.Rule(yFunction, yDummy));
    IExpr residual = engine.evaluate(F.subst(lhs, rules));
    if (!residual.isFree(yFunction.head(), true) || !residual.isFree(xVar, true)) {
      return false;
    }
    IExpr withConstants = withNumericConstants(residual);
    IAST parameters = new org.matheclipse.core.convert.VariablesSet(withConstants).getVarList();
    IASTAppendable parameterValues = F.ListAlloc(parameters.argSize());
    int index = 0;
    for (int i = 1; i <= parameters.argSize(); i++) {
      if (!parameters.get(i).equals(yDummy)) {
        parameterValues.append(F.Rule(parameters.get(i), F.num(0.43 + 0.19 * (++index))));
      }
    }
    IExpr sampled = F.subst(withConstants, parameterValues);
    double[] points = {0.7, 1.3, 1.9, 2.6, 3.4};
    int evaluated = 0;
    for (double y : points) {
      IExpr value = engine.evaluate(F.N(F.Abs(F.subst(sampled, yDummy, F.num(y)))));
      if (!value.isReal()) {
        continue;
      }
      double magnitude = value.evalf();
      if (Double.isNaN(magnitude) || Double.isInfinite(magnitude)) {
        continue;
      }
      if (magnitude > 1.0e-6) {
        return false;
      }
      evaluated++;
    }
    return evaluated >= 3;
  }

  /**
   * A first order Riccati equation, solved through a particular solution, when nothing else in the
   * cascade has answered it.
   *
   * <p>
   * Once one solution <code>y_p</code> of <code>y' == a*y^2 + b*y + c</code> is known,
   * <code>y == y_p + 1/v</code> leaves <code>v' + (2*a*y_p + b)*v == -a</code>, which is linear.
   * The Riccati equations of the textbooks are set so that one can be guessed:
   * <code>y' == 1 + x - (2*x + 1)*y + x*y^2</code> has <code>y == 1</code> and
   * <code>x^3*y' == -2*x^4 + 2*x^2*y + 2*y^2</code> has <code>y == x^2</code>.
   *
   * <p>
   * This runs after the separable, exact and homogeneous methods have declined, not with the other
   * Riccati strategies before them. Those methods answer in their own forms, and a Riccati answer
   * <code>y_p + 1/v</code> built on a particular solution is often a less readable way of writing
   * the same function -- for <code>y' == -(1 + y^2)*(1 - 1/x^2)</code> the particular solution is
   * the constant <code>-I</code>, and the answer through it is a complex exponential where the
   * separable method gives <code>-Tan(1/x + x - C(1))</code>.
   *
   * @return {@link F#NIL} if the equation is not a Riccati equation or no particular solution of
   *         the kinds tried is found
   */
  static IExpr solveRiccatiThroughParticular(IExpr equation, IExpr xVar, IExpr yFunction, IExpr C_1,
      EvalEngine engine) {
    return solveRiccatiThroughParticular(equation, xVar, yFunction, C_1, false, engine);
  }

  /**
   * {@link #solveRiccatiThroughParticular(IExpr, IExpr, IExpr, IExpr, EvalEngine)}, where the
   * linear equation for <code>v</code> may keep an integral inert if <code>inert</code> is set.
   */
  private static IExpr solveRiccatiThroughParticular(IExpr equation, IExpr xVar, IExpr yFunction,
      IExpr C_1, boolean inert, EvalEngine engine) {
    return solveRiccatiThroughParticular(equation, xVar, yFunction, C_1, inert, F.C1, engine);
  }

  private static IExpr solveRiccatiThroughParticular(IExpr equation, IExpr xVar, IExpr yFunction,
      IExpr C_1, boolean inert, IExpr lower, EvalEngine engine) {
    IExpr[] abc = riccatiCoefficients(equation, xVar, yFunction, engine);
    if (abc == null) {
      return F.NIL;
    }
    IExpr a = abc[0];
    IExpr b = abc[1];
    IExpr c = abc[2];
    IExpr particular = riccatiParticular(a, b, c, xVar, engine);
    if (particular.isNIL()) {
      return F.NIL;
    }
    IExpr coefficient = engine.evaluate(F.Plus(F.Times(F.C2, a, particular), b));
    IExpr v = linearODE(coefficient, a, xVar, C_1, inert, lower, engine);
    if (v.isNIL() || v.isZero() || !DSolveContext.isUsable(v)) {
      return F.NIL;
    }
    return engine.evaluate(F.Plus(particular, F.Power(v, F.CN1)));
  }

  /**
   * The last methods for an equation nothing has answered explicitly: the ones whose answer may
   * keep an integral without a closed form, inert, as <code>Inactive(Integrate)[f(K(1)), {K(1), 1,
   * x}]</code>. A linear equation of the first order, a Bernoulli equation, a Riccati equation with
   * a particular solution of the kinds that are guessed, and a linear equation of a higher order
   * through variation of parameters are answered explicitly with such integrals. The separable
   * equations are {@link #separableRelationWithInertIntegrals}'s.
   *
   * <p>
   * This runs after every method which answers without them, so it never replaces a closed form.
   *
   * @return {@link F#NIL} if the equation is of none of these kinds
   */
  static IExpr solveWithInertIntegrals(IExpr equation, IExpr xVar, IAST yFunction, IExpr C_1,
      DSolveContext ctx) {
    return solveWithInertIntegrals(equation, xVar, yFunction, C_1, F.C1, ctx);
  }

  /**
   * {@link #solveWithInertIntegrals(IExpr, IExpr, IAST, IExpr, DSolveContext)} with the inert
   * integrals of a first order equation starting at <code>lower</code>.
   */
  private static IExpr solveWithInertIntegrals(IExpr equation, IExpr xVar, IAST yFunction,
      IExpr C_1, IExpr lower, DSolveContext ctx) {
    EvalEngine engine = ctx.engine;
    IExpr lhs = equation.isEqual() ? F.Subtract(equation.first(), equation.second()) : equation;
    lhs = engine.evaluate(F.ExpandAll(lhs));
    int order = LinearODEForm.highestDerivativeOrder(lhs, yFunction.head(), xVar);
    if (order < 1) {
      return F.NIL;
    }
    if (order == 1 && !isPowerSumIn(lhs, yFunction, xVar)) {
      // y in another function, as in Sin(y): none of the equations below
      return F.NIL;
    }
    LinearODEForm lf = LinearODEForm.extract(lhs, yFunction, xVar, engine);
    if (order >= 2) {
      // Constant coefficients only: with variable ones the basis can be of Bessel functions, and
      // the integrals over their Wronskian are slow to fail and large when they stay.
      if (lf == null || lf.g.isZero() || !lf.constantCoefficients) {
        return F.NIL;
      }
      boolean before = ctx.setInertIntegrals(true);
      try {
        IExpr solution = solveLinearConstantCoefficients(lf, xVar, C_1, ctx);
        if (solution.isNIL() || solution.isFree(x -> x.isInactiveFunction(S.Integrate), true)) {
          return F.NIL;
        }
        return consecutiveConstants(solution, C_1, engine);
      } finally {
        ctx.setInertIntegrals(before);
      }
    }
    if (lf != null) {
      // a1*y' + a0*y == g
      IExpr p = engine.evaluate(F.Together(F.Divide(lf.a[0], lf.a[1])));
      IExpr q = engine.evaluate(F.Together(F.Divide(F.Negate(lf.g), lf.a[1])));
      return linearODE(p, q, xVar, C_1, true, lower, engine);
    }
    IExpr bernoulli = bernoulliWithInertIntegrals(lhs, xVar, yFunction, C_1, lower, engine);
    if (bernoulli.isPresent()) {
      return bernoulli;
    }
    return solveRiccatiThroughParticular(equation, xVar, yFunction, C_1, true, lower, engine);
  }

  /**
   * A separable equation of the first order whose integrals have no closed form: the inverse
   * function of the inert integral in <code>y</code> applied to the one in <code>x</code>, or, if
   * the one in <code>y</code> has a closed form, the relation of the two for <code>Solve</code>.
   *
   * @return {@link F#NIL} if the equation is not separable or both integrals have closed forms
   */
  static IExpr separableRelationWithInertIntegrals(IExpr equation, IExpr xVar, IAST yFunction,
      IExpr C_1, EvalEngine engine) {
    IExpr lhs = equation.isEqual() ? F.Subtract(equation.first(), equation.second()) : equation;
    lhs = engine.evaluate(F.ExpandAll(lhs));
    if (LinearODEForm.highestDerivativeOrder(lhs, yFunction.head(), xVar) != 1) {
      return F.NIL;
    }
    return separableWithInertIntegrals(lhs, xVar, yFunction, C_1, engine);
  }

  /**
   * The constants of <code>solution</code> renamed to <code>C_1</code> and the ones after it, in
   * the order of their numbers: the methods which declined before used numbers up.
   */
  private static IExpr consecutiveConstants(IExpr solution, IExpr C_1, EvalEngine engine) {
    IASTAppendable constants = F.ListAlloc();
    DSolveUtil.extractCVars(solution, constants);
    int first = C_1.first().toIntDefault();
    if (first == Integer.MIN_VALUE || constants.argSize() == 0) {
      return solution;
    }
    java.util.List<IExpr> sorted = new java.util.ArrayList<>();
    for (IExpr c : constants) {
      sorted.add(c);
    }
    sorted.sort((u, v) -> Integer.compare(u.first().toIntDefault(), v.first().toIntDefault()));
    IASTAppendable rules = F.ListAlloc(sorted.size());
    for (int i = 0; i < sorted.size(); i++) {
      rules.append(F.Rule(sorted.get(i), F.C(first + i)));
    }
    return engine.evaluate(F.subst(solution, rules));
  }

  /**
   * Whether <code>y</code>, its derivative <code>y'</code> and their powers are all the equation
   * has of them, in sums and products: <code>x*y' + y^k*f(x)</code> but not <code>Sin(y)</code>
   * or <code>1/(2 - Sin(y))</code>.
   */
  private static boolean isPowerSumIn(IExpr expr, IAST yFunction, IExpr xVar) {
    if (expr.isFree(yFunction.head(), true)) {
      return true;
    }
    if (expr.equals(yFunction)) {
      return true;
    }
    if (expr.isAST1() && expr.head().isAST()
        && ((IAST) expr.head()).arg1().equals(yFunction.head())
        && ((IAST) expr).arg1().equals(xVar)) {
      // a derivative y'(x)
      return true;
    }
    if (expr.isPower()) {
      return isPowerSumIn(expr.base(), yFunction, xVar)
          && expr.exponent().isFree(yFunction.head(), true);
    }
    if (expr.isPlus() || expr.isTimes()) {
      for (IExpr arg : (IAST) expr) {
        if (!isPowerSumIn(arg, yFunction, xVar)) {
          return false;
        }
      }
      return true;
    }
    return false;
  }

  /**
   * The coefficient of <code>y'</code>, the rest of the equation, and whether the equation is
   * linear in <code>y'</code>; <code>null</code> if it is not.
   */
  private static IExpr[] firstOrderParts(IExpr lhs, IExpr xVar, IAST yFunction,
      EvalEngine engine) {
    IExpr yPrime = engine.evaluate(F.D(yFunction, xVar));
    IExpr coeffDyx = engine.evaluate(F.Coefficient(lhs, yPrime, F.C1));
    IExpr rest = engine.evaluate(F.Coefficient(lhs, yPrime, F.C0));
    if (coeffDyx.isZero() || !coeffDyx.isFree(yFunction.head(), true)
        || !rest.isFree(yPrime) || !engine
            .evaluate(F.ExpandAll(F.Subtract(lhs, F.Plus(F.Times(coeffDyx, yPrime), rest))))
            .isZero()) {
      return null;
    }
    return new IExpr[] {coeffDyx, rest};
  }

  /**
   * <code>c*y' + P*y + Q*y^n == 0</code> through <code>v == y^(1-n)</code>, with inert integrals in
   * the linear equation for <code>v</code>.
   */
  private static IExpr bernoulliWithInertIntegrals(IExpr lhs, IExpr xVar, IAST yFunction,
      IExpr C_1, IExpr lower, EvalEngine engine) {
    IExpr[] parts = firstOrderParts(lhs, xVar, yFunction, engine);
    if (parts == null) {
      return F.NIL;
    }
    IExpr coeffDyx = parts[0];
    IExpr rest = engine.evaluate(F.ExpandAll(parts[1]));
    IExpr coeffY = engine.evaluate(F.Coefficient(rest, yFunction, F.C1));
    IExpr nonLinear = engine.evaluate(F.Expand(F.Subtract(rest, F.Times(coeffY, yFunction))));
    if (nonLinear.isZero() || !coeffY.isFree(yFunction.head(), true)) {
      return F.NIL;
    }
    IExpr first = nonLinear.isPlus() ? nonLinear.first() : nonLinear;
    IExpr n = F.NIL;
    IAST factors = first.isTimes() ? (IAST) first : F.Times(first);
    for (IExpr factor : factors) {
      if (factor.isPower() && factor.base().equals(yFunction)) {
        n = factor.exponent();
      }
    }
    if (n.isNIL() || !n.isFree(xVar) || n.isOne() || n.isZero()) {
      return F.NIL;
    }
    IExpr coeffYn =
        engine.evaluate(F.Together(F.Divide(nonLinear, F.Power(yFunction, n))));
    if (!coeffYn.isFree(yFunction.head(), true)) {
      return F.NIL;
    }
    IExpr oneMinusN = engine.evaluate(F.Subtract(F.C1, n));
    IExpr p = engine.evaluate(F.Times(oneMinusN, F.Divide(coeffY, coeffDyx)));
    IExpr q = engine.evaluate(F.Times(oneMinusN, F.Divide(coeffYn, coeffDyx)));
    IExpr v = linearODE(p, q, xVar, C_1, true, lower, engine);
    if (v.isNIL()) {
      return F.NIL;
    }
    return DSolveUtil.bernoulliRoots(v, oneMinusN, engine);
  }

  /**
   * <code>y' == X(x)*Y(y)</code> answered by the relation
   * <code>Integrate(1/Y(y), y) == Integrate(X(x), x) + C(1)</code> for <code>Solve</code>, with
   * the integrals which have no closed form inert.
   */
  private static IExpr separableWithInertIntegrals(IExpr lhs, IExpr xVar, IAST yFunction,
      IExpr C_1, EvalEngine engine) {
    IExpr[] parts = firstOrderParts(lhs, xVar, yFunction, engine);
    if (parts == null) {
      return F.NIL;
    }
    IExpr yDummy = F.Dummy("Y");
    IExpr slope = engine.evaluate(F.Factor(F.Together(
        F.subst(F.Divide(F.Negate(parts[1]), parts[0]), yFunction, yDummy))));
    if (!slope.isFree(yFunction.head(), true)) {
      return F.NIL;
    }
    IASTAppendable xPart = F.TimesAlloc(4);
    IASTAppendable yPart = F.TimesAlloc(4);
    IAST factors = slope.isTimes() ? (IAST) slope : F.Times(slope);
    for (IExpr factor : factors) {
      boolean hasX = !factor.isFree(xVar);
      boolean hasY = !factor.isFree(yDummy);
      if (hasX && hasY) {
        return F.NIL;
      }
      (hasY ? yPart : xPart).append(factor);
    }
    IExpr xFactor = engine.evaluate(xPart.oneIdentity1());
    IExpr yFactor = engine.evaluate(yPart.oneIdentity1());
    if (yFactor.isFree(yDummy)) {
      return F.NIL;
    }
    IExpr yIntegrand = engine.evaluate(F.Power(yFactor, F.CN1));
    IExpr yIntegral = DSolveContext.integrate(yIntegrand, yDummy, engine);
    IExpr xIntegral = DSolveContext.integrate(xFactor, xVar, engine);
    if (yIntegral.isPresent() && xIntegral.isPresent()) {
      // both have a closed form: this is the separable method's equation, not this one's
      return F.NIL;
    }
    if (xIntegral.isNIL()) {
      xIntegral = inertIntegral(xFactor, xVar, xVar, 2);
    }
    if (yIntegral.isNIL()) {
      // y == G^(-1)(C(1) + F(x)) for the inert integral G(y) of 1/Y(y)
      IExpr g = F.Function(inertIntegral(yIntegrand, yDummy, F.Slot1, 1));
      return F.unaryAST1(F.unaryAST1(S.InverseFunction, g), F.Plus(C_1, xIntegral));
    }
    return F.Solve(F.Equal(F.subst(yIntegral, yDummy, yFunction), F.Plus(xIntegral, C_1)),
        yFunction);
  }

  /** The inert integrals over an empty interval, <code>{K(k), a, a}</code>, replaced by 0. */
  private static IExpr emptyIntegralsToZero(IExpr expr, EvalEngine engine) {
    IExpr replaced = expr.replaceAll(x -> x.isInactiveFunction(S.Integrate) && x.second().isList3()
        && engine.evaluate(F.Subtract(((IAST) x.second()).arg2(), ((IAST) x.second()).arg3()))
            .isZero() ? F.C0 : F.NIL);
    return replaced.isPresent() ? engine.evaluate(replaced) : expr;
  }

  /**
   * A first order equation with one condition <code>y(x0) == y0</code>, answered with inert
   * integrals from <code>x0</code> to <code>x</code>: they are zero at the point, so the constant
   * is fitted to the condition directly.
   *
   * @return the branches of the solution as rules, or {@link F#NIL}
   */
  private static IExpr initialValueWithInertIntegrals(IASTAppendable listOfEquations, IExpr arg2,
      IExpr xVar, IAST uFunction1Arg, IExpr c_n, IAST boundaryConditions, DSolveContext ctx) {
    EvalEngine engine = ctx.engine;
    IExpr equation = listOfEquations.arg1();
    if (LinearODEForm.highestDerivativeOrder(equation, uFunction1Arg.head(), xVar) != 1) {
      return F.NIL;
    }
    IExpr[] point = valuePoint(boundaryConditions, uFunction1Arg.head(), xVar, engine);
    if (point == null) {
      return F.NIL;
    }
    IExpr general =
        solveWithInertIntegrals(equation, xVar, uFunction1Arg, c_n, point[0], ctx);
    if (general.isNIL() || general.isFree(x -> x.isInactiveFunction(S.Integrate), true)) {
      return F.NIL;
    }
    IAST branches = general.makeList();
    for (IExpr branch : branches) {
      IExpr atPoint = emptyIntegralsToZero(engine.evaluate(F.subst(branch, xVar, point[0])), engine);
      IExpr solutions = engine.evalQuiet(F.SolveDistinct(F.Equal(atPoint, point[1]), F.list(c_n)));
      if (!solutions.isList()) {
        continue;
      }
      for (IExpr rules : (IAST) solutions) {
        if (!rules.isListOfRules()) {
          continue;
        }
        IExpr fitted = engine.evaluate(F.ReplaceAll(branch, rules));
        IExpr check = emptyIntegralsToZero(engine.evaluate(F.subst(fitted, xVar, point[0])), engine);
        if (!isVanishing(engine.evaluate(F.Subtract(check, point[1])), engine)
            || !DSolveVerify.acceptODE(listOfEquations, uFunction1Arg, xVar, fitted, engine)) {
          continue;
        }
        // (1 + J)/E^(2*x) rather than 1/E^(2*x) + J/E^(2*x)
        IExpr together = engine.evaluate(F.Together(fitted));
        if (together.leafCount() < fitted.leafCount()) {
          fitted = together;
        } else {
          IExpr factored = engine.evaluate(F.Factor(fitted));
          if (factored.leafCount() < fitted.leafCount()) {
            fitted = factored;
          }
        }
        IExpr body = arg2.isSymbol() && xVar.isSymbol() ? F.Function(F.list(xVar), fitted) : fitted;
        return F.list(F.list(F.Rule(arg2, body)));
      }
    }
    return F.NIL;
  }

  /**
   * A first order Riccati equation <code>y' == a*y^2 + b*y + c</code> whose coefficients are
   * rational functions of <code>x</code>, solved through <code>y == -u'/(a*u)</code> and the
   * linear equation of the second order this leaves for <code>u</code>, when nothing else in the
   * cascade has answered it: <code>x*y' + x^2 + y^2 == 0</code> leaves the Bessel equation
   * <code>u'' + u'/x + u == 0</code>.
   *
   * <p>
   * It runs last, and not with the other Riccati strategies, because the linear equation can take
   * long to solve, and a separable or homogeneous equation is answered faster and in a simpler
   * form by its own method.
   *
   * @return {@link F#NIL} if the equation is not a Riccati equation with rational coefficients, or
   *         the linear equation is not solved
   */
  static IExpr solveRiccatiByLinearization(IExpr equation, IExpr xVar, IExpr yFunction,
      IExpr C_1, DSolveContext ctx) {
    IExpr[] abc = riccatiCoefficients(equation, xVar, yFunction, ctx.engine);
    if (abc == null) {
      return F.NIL;
    }
    return solveRiccati(abc[0], abc[1], abc[2], xVar, yFunction, C_1, ctx, true);
  }

  /**
   * The coefficients <code>{a, b, c}</code> of <code>y' == a*y^2 + b*y + c</code>, or
   * <code>null</code> if the equation is not of that form with <code>a</code> and <code>c</code>
   * different from zero.
   */
  private static IExpr[] riccatiCoefficients(IExpr equation, IExpr xVar, IExpr yFunction,
      EvalEngine engine) {
    IExpr lhs = equation.isEqual() ? F.Subtract(equation.first(), equation.second()) : equation;
    lhs = engine.evaluate(F.ExpandAll(lhs));
    IExpr yPrime = engine.evaluate(F.D(yFunction, xVar));
    IExpr coeffDyx = engine.evaluate(F.Coefficient(lhs, yPrime, F.C1));
    IExpr rest = engine.evaluate(F.Coefficient(lhs, yPrime, F.C0));
    if (coeffDyx.isZero() || !coeffDyx.isFree(yPrime) || !rest.isFree(yPrime)
        || !coeffDyx.isFree(yFunction)
        || !engine.evaluate(F.ExpandAll(F.Subtract(lhs, F.Plus(F.Times(coeffDyx, yPrime), rest))))
            .isZero()) {
      return null;
    }
    IExpr[] q = quadraticInY(engine.evaluate(F.ExpandAll(rest)), yFunction, engine);
    if (q == null || q[0].isZero()) {
      return null;
    }
    return new IExpr[] {engine.evaluate(F.Divide(F.Negate(q[2]), coeffDyx)),
        engine.evaluate(F.Divide(F.Negate(q[1]), coeffDyx)),
        engine.evaluate(F.Divide(F.Negate(q[0]), coeffDyx))};
  }

  /**
   * The coefficients <code>{q0, q1, q2}</code> of <code>expandedRest == q0 + q1*y + q2*y^2</code>
   * with <code>q2</code> different from zero, or <code>null</code> if <code>expandedRest</code> is
   * not of that form with coefficients free of <code>y</code>.
   */
  private static IExpr[] quadraticInY(IExpr expandedRest, IExpr yFunction, EvalEngine engine) {
    IExpr q0 = engine.evaluate(F.Coefficient(expandedRest, yFunction, F.C0));
    IExpr q1 = engine.evaluate(F.Coefficient(expandedRest, yFunction, F.C1));
    IExpr q2 = engine.evaluate(F.Coefficient(expandedRest, yFunction, F.C2));
    IExpr remainder = engine.evaluate(F.ExpandAll(F.Subtract(expandedRest,
        F.Plus(q0, F.Times(q1, yFunction), F.Times(q2, F.Sqr(yFunction))))));
    if (!remainder.isZero() || q2.isZero() || !q0.isFree(yFunction) || !q1.isFree(yFunction)
        || !q2.isFree(yFunction)) {
      return null;
    }
    return new IExpr[] {q0, q1, q2};
  }

  /**
   * Is <code>expr</code> numerically not zero at <code>xVar == point</code>? <code>false</code> also
   * where the value is no number because a parameter or an unknown function of the equation is left
   * in it.
   */
  private static boolean nonzeroAt(IExpr expr, IExpr xVar, IExpr point, EvalEngine engine) {
    try {
      IExpr value = engine.evalN(F.subst(expr, xVar, point));
      if (!value.isNumber()) {
        return false;
      }
      // not below the tolerance, NaN included
      return !(((org.matheclipse.core.interfaces.INumber) value).abs()
          .evalf() < RICCATI_NUMERIC_TOLERANCE);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return true;
    }
  }

  /**
   * A particular solution of <code>y' == a*y^2 + b*y + c</code> of the form <code>k*m(x)</code>,
   * for /** A particular solution of <code>y' == a*y^2 + b*y + c</code> of the form
   * <code>k*m(x)</code>, for a constant <code>k</code> and <code>m</code> one of a few simple
   * functions, or {@link F#NIL}.
   *
   * <p>
   * The candidates for <code>m</code> are the low powers of <code>x</code>, the simplest
   * exponentials, and the square root of <code>c/a</code> or <code>-c/a</code>, which is where a
   * particular solution has to balance the two outer terms when the middle one is small. For each,
   * <code>k*m' - a*k^2*m^2 - b*k*m - c</code> is solved for <code>k</code> at one point, and a
   * <code>k</code> is only used if it makes that expression vanish identically.
   */
  private static IExpr riccatiParticular(IExpr a, IExpr b, IExpr c, IExpr xVar, EvalEngine engine) {
    IASTAppendable candidates = F.ListAlloc();
    candidates.append(F.C1);
    candidates.append(xVar);
    candidates.append(F.Sqr(xVar));
    candidates.append(F.Power(xVar, F.CN1));
    candidates.append(F.Power(xVar, F.CN2));
    candidates.append(F.Exp(xVar));
    candidates.append(F.Exp(F.Negate(xVar)));
    for (IExpr ratio : new IExpr[] {F.Divide(c, a), F.Negate(F.Divide(c, a))}) {
      IExpr root = engine.evaluate(F.PowerExpand(F.Simplify(F.Sqrt(ratio))));
      if (root.isPresent() && !root.isFree(xVar) && root.isFree(x -> x.isAST(S.C, 2), true)
          && root.leafCount() <= MAX_RICCATI_LEAF_COUNT) {
        candidates.append(root);
      }
    }
    // A particular solution is often a function the equation is written in: y == Sin(x) for
    // y' == Cos(x) - (Sin(x) - y)*y, and y == x^2 + 1 for y' == 2*x - (x^2 + 1)*y + y^2, the
    // coefficient of y.
    IExpr ratio = engine.evaluate(F.Together(F.Divide(b, a)));
    if (!ratio.isFree(xVar) && ratio.leafCount() <= MAX_RICCATI_LEAF_COUNT) {
      appendCandidate(candidates, ratio);
    }
    for (IExpr coefficient : new IExpr[] {a, b, c}) {
      collectKernels(coefficient, xVar, candidates);
    }
    IExpr k = F.Dummy("k");
    IExpr point = F.QQ(7, 10);
    for (int i = 1; i <= candidates.argSize(); i++) {
      IExpr m = candidates.get(i);
      IExpr guess = F.Times(k, m);
      IExpr residual = engine.evaluate(
          F.Subtract(F.D(guess, xVar), F.Plus(F.Times(a, F.Sqr(guess)), F.Times(b, guess), c)));
      IExpr exact = constantOfParticular(residual, k, xVar, engine);
      if (exact.isPresent()) {
        return engine.evaluate(F.Times(exact, m));
      }
      IExpr atPoint = engine.evaluate(F.subst(residual, xVar, point));
      if (!atPoint.isFree(xVar) || atPoint.isFree(k)) {
        continue;
      }
      if (!atPoint.isFree(x -> x.isSymbol() && !x.equals(k) && !x.isBuiltInSymbol(), true)) {
        // Solve writes the root k == 1 of (1-k)*((1+k)*f^2 - f') as a square root of a square
        atPoint = engine.evaluate(F.Factor(atPoint));
      }
      IAST roots = DSolveUtil
          .extractSolveResults(engine.evaluate(F.SolveDistinct(F.Equal(atPoint, F.C0), F.List(k))));
      for (int j = 1; j <= roots.argSize(); j++) {
        IExpr value = roots.get(j);
        if (value.isZero() || !value.isFree(xVar) || !value.isFree(k)) {
          continue;
        }
        IExpr fitted = engine.evaluate(F.subst(residual, k, value));
        // A cheap look first. Nearly every candidate is wrong, and deciding symbolically that a
        // wrong one does not vanish is where the time goes: Simplify on a rational function with
        // an irrational k in it can run for minutes. A candidate which is not zero at two points
        // is not zero, and only one which is gets the symbolic check.
        if (nonzeroAt(fitted, xVar, F.QQ(13, 10), engine)
            || nonzeroAt(fitted, xVar, F.QQ(23, 10), engine)) {
          continue;
        }
        if (isVanishing(fitted, engine)) {
          return engine.evaluate(F.Times(value, m));
        }
      }
    }
    return riccatiPolynomialParticular(a, b, c, xVar, engine);
  }

  /**
   * The constant <code>k</code> which makes the residual <code>A2*k^2 + A1*k + A0</code> of the
   * guess <code>k*m</code> vanish for every <code>x</code>: a root of
   * <code>k^2 + (A1/A2)*k + A0/A2</code> when both quotients are free of <code>x</code>, or
   * <code>-A0/A1</code> without a square. Found this way the constant has no trace of a sample
   * point: <code>k</code> fitted at <code>x == 7/10</code> for <code>m == x^(-n-1)</code> is written
   * with <code>(7/10)^n</code>, and is the constant on a principal branch only.
   *
   * @return {@link F#NIL} if the quotients depend on <code>x</code> or the only root is 0
   */
  @AllowNIL
  private static IExpr constantOfParticular(IExpr residual, IExpr k, IExpr xVar,
      EvalEngine engine) {
    // ExpandAll: the exponent 2*(-1-n)+n of x in a*k^2*x^(2*(-1-n)+n) is -2-n
    IExpr expanded = engine.evaluate(F.ExpandAll(residual));
    IExpr a2 = engine.evaluate(F.Coefficient(expanded, k, F.C2));
    IExpr a1 = engine.evaluate(F.Coefficient(expanded, k, F.C1));
    IExpr a0 = engine.evaluate(F.Coefficient(expanded, k, F.C0));
    if (!engine.evaluate(F.Expand(F.Subtract(expanded,
        F.Plus(F.Times(a2, F.Sqr(k)), F.Times(a1, k), a0)))).isZero()) {
      return F.NIL;
    }
    if (a2.isZero()) {
      if (a1.isZero()) {
        return F.NIL;
      }
      IExpr value = engine.evaluate(F.Together(F.Divide(F.Negate(a0), a1)));
      return value.isFree(xVar) && !value.isZero() ? value : F.NIL;
    }
    IExpr p = engine.evaluate(F.Together(F.Divide(a1, a2)));
    IExpr q = engine.evaluate(F.Together(F.Divide(a0, a2)));
    if (!p.isFree(xVar) || !q.isFree(xVar)) {
      return F.NIL;
    }
    IAST roots = DSolveUtil.extractSolveResults(engine.evaluate(
        F.SolveDistinct(F.Equal(F.Plus(F.Sqr(k), F.Times(p, k), q), F.C0), F.List(k))));
    for (IExpr root : roots) {
      if (!root.isZero() && root.isFree(k) && root.isFree(xVar)) {
        return root;
      }
    }
    return F.NIL;
  }

  /** Whether <code>expr</code> is a quotient of two polynomials in <code>xVar</code>. */
  private static boolean isRationalIn(IExpr expr, IExpr xVar, EvalEngine engine) {
    IExpr together = engine.evaluate(F.Together(expr));
    return engine.evaluate(F.Numerator(together)).isPolynomial(xVar)
        && engine.evaluate(F.Denominator(together)).isPolynomial(xVar);
  }

  /** The most functions of the coefficients which are tried as a particular solution. */
  private static final int MAX_RICCATI_KERNELS = 8;

  /** The highest degree of the polynomial particular solutions which are tried. */
  private static final int MAX_RICCATI_POLYNOMIAL_DEGREE = 4;

  private static void appendCandidate(IASTAppendable candidates, IExpr candidate) {
    if (!candidates.contains(candidate) && candidates.argSize() < 16 + MAX_RICCATI_KERNELS) {
      candidates.append(candidate);
    }
  }

  /**
   * The trigonometric and hyperbolic functions of <code>x</code> in a coefficient, appended to
   * <code>candidates</code>. An unknown function <code>f(x)</code> is not one: the particular
   * solution <code>f(x)</code> of <code>y' + f(x)^2 == f'(x) + y^2</code> is not looked for.
   */
  private static void collectKernels(IExpr coefficient, IExpr xVar, IASTAppendable candidates) {
    if (!coefficient.isAST() || coefficient.isFree(xVar)) {
      return;
    }
    IAST ast = (IAST) coefficient;
    IExpr head = ast.head();
    if (ast.isFree(y -> y.isAST(S.C, 2), true)) {
      boolean elementary = ast.isAST1() && (head == S.Sin || head == S.Cos || head == S.Tan
          || head == S.Cot || head == S.Sec || head == S.Csc || head == S.Sinh || head == S.Cosh
          || head == S.Tanh || head == S.Coth);
      if (elementary) {
        appendCandidate(candidates, ast);
        return;
      }
    }
    for (int i = 1; i < ast.size(); i++) {
      collectKernels(ast.get(i), xVar, candidates);
    }
  }

  /**
   * A polynomial particular solution <code>p0 + p1*x + ... + pd*x^d</code> of
   * <code>y' == a*y^2 + b*y + c</code> for polynomial coefficients, or {@link F#NIL}.
   *
   * <p>
   * The degree balances the highest terms: <code>a*y^2</code> against <code>c</code>, or against
   * <code>b*y</code>. For <code>y' == 1 + 2*x - x^4 + 2*x^2*y - y^2</code> that is the degree 2,
   * and the coefficients of the powers of <code>x</code> give <code>y == x^2 + 1</code>.
   */
  private static IExpr riccatiPolynomialParticular(IExpr a, IExpr b, IExpr c, IExpr xVar,
      EvalEngine engine) {
    if (!xVar.isSymbol() || !a.isPolynomial(xVar) || !b.isPolynomial(xVar)
        || !c.isPolynomial(xVar)) {
      return F.NIL;
    }
    int degA = engine.evaluate(F.Exponent(a, xVar)).toIntDefault(-1);
    int degB = b.isZero() ? -1 : engine.evaluate(F.Exponent(b, xVar)).toIntDefault(-1);
    int degC = engine.evaluate(F.Exponent(c, xVar)).toIntDefault(-1);
    if (degA < 0 || degC < 0) {
      return F.NIL;
    }
    java.util.TreeSet<Integer> degrees = new java.util.TreeSet<>();
    if ((degC - degA) % 2 == 0 && degC >= degA) {
      degrees.add((degC - degA) / 2);
    }
    if (degB >= degA) {
      degrees.add(degB - degA);
    }
    for (int d : degrees) {
      if (d < 1 || d > MAX_RICCATI_POLYNOMIAL_DEGREE) {
        continue;
      }
      IASTAppendable unknowns = F.ListAlloc(d + 1);
      IASTAppendable terms = F.PlusAlloc(d + 1);
      for (int i = 0; i <= d; i++) {
        IExpr p = F.Dummy("p" + i);
        unknowns.append(p);
        terms.append(F.Times(p, F.Power(xVar, F.ZZ(i))));
      }
      IExpr residual = engine.evaluate(F.Expand(F.Subtract(F.D(terms, xVar),
          F.Plus(F.Times(a, F.Sqr(terms)), F.Times(b, terms), c))));
      IExpr coefficients = engine.evaluate(F.CoefficientList(residual, xVar));
      if (!coefficients.isList()) {
        continue;
      }
      IASTAppendable equations = F.ListAlloc(((IAST) coefficients).argSize());
      for (IExpr cf : (IAST) coefficients) {
        equations.append(F.Equal(cf, F.C0));
      }
      // a polynomial which does not solve the equation is no reason for a message
      IExpr solutions = engine.evalQuiet(F.SolveDistinct(equations, unknowns));
      if (!solutions.isList()) {
        continue;
      }
      for (IExpr solution : (IAST) solutions) {
        if (!solution.isListOfRules()) {
          continue;
        }
        IExpr particular = engine.evaluate(F.ReplaceAll(terms, solution));
        if (!particular.isFree(xVar) && particular.isFree(y -> unknowns.contains(y), true)) {
          return particular;
        }
      }
    }
    return F.NIL;
  }

  /**
   * Solves a Riccati equation of the form: y' = a*y^2 + b*y + c
   */
  static IExpr solveRiccati(IExpr a, IExpr b, IExpr c, IExpr xVar, IExpr yFunction, IExpr C_1,
      DSolveContext ctx) {
    return solveRiccati(a, b, c, xVar, yFunction, C_1, ctx, false);
  }

  /**
   * Solves a Riccati equation of the form: y' = a*y^2 + b*y + c
   *
   * @param rationalReduction whether the reduction to a linear equation of the second order is
   *        also made when the coefficient of <code>u'</code> in it is a rational function of
   *        <code>x</code>, not only a constant
   */
  private static IExpr solveRiccati(IExpr a, IExpr b, IExpr c, IExpr xVar, IExpr yFunction,
      IExpr C_1, DSolveContext ctx, boolean rationalReduction) {
    EvalEngine engine = ctx.engine;
    // Strategy 1: Constants Coefficients (Separation of Variables)
    if (a.isFree(xVar) && b.isFree(xVar) && c.isFree(xVar)) {
      IExpr ySym = F.Dummy("Y");
      IExpr denominator = F.Plus(c, F.Times(b, ySym), F.Times(a, F.Sqr(ySym)));
      IExpr integral = DSolveContext.integrate(F.Divide(F.C1, denominator), ySym, engine);
      if (integral.isNIL()) {
        return F.NIL;
      }

      IExpr eq = F.Equal(integral, F.Plus(xVar, C_1));
      IExpr ySols = engine.evaluate(F.SolveDistinct(eq, F.List(ySym)));
      IAST extracted = DSolveUtil.extractSolveResults(ySols);
      if (extracted.argSize() > 0) {
        // Solving for Y distributes the numerator over the denominator: y' == -k*(y-1)^2 came
        // back as three fractions with the same denominator, where (1+k*x+k*C(1))/(k*x+k*C(1))
        // is meant. Only taken when it is not bigger, so a Tan or a Tanh stays as it is.
        return DSolveUtil.togetherSolution(engine.evaluate(extracted.arg1()), engine);
      }
    }

    // Strategy 2: Substitution into Second-Order Linear ODE
    // Projection: y = -u' / (a * u)
    IExpr uSym = F.Dummy("u");
    IExpr u = F.unaryAST1(uSym, xVar);
    IExpr uPrime = F.D(u, xVar);
    IExpr uDoublePrime = F.D(uPrime, xVar);

    // With y == -u'/(a*u), y' == a*y^2 + b*y + c becomes u'' - (b + a'/a)*u' + a*c*u == 0. The sign
    // of a'/a used to be the other one, which agrees only when a is constant: y' == y^2/E^x + 4*y +
    // 2*E^x came out as u'' - 5*u' + 2*u == 0 in place of u'' - 3*u' + 2*u == 0, whose solutions
    // E^x and E^(2*x) are the ones -E^x and -2*E^x come from. The verification refused the answer
    // that gave, so it declined rather than answered wrongly.
    IExpr aPrime = engine.evaluate(F.D(a, xVar));
    IExpr coeffUPrime = engine.evaluate(F.Plus(b, F.Divide(aPrime, a)));

    IExpr uEq =
        F.Equal(F.Plus(uDoublePrime, F.Times(F.CN1, coeffUPrime, uPrime), F.Times(a, c, u)), F.C0);

    // The equation this leaves is linear, and the methods for those do not lead back here, so a
    // coefficient which depends on the variable is no reason to decline: the Riccati equation
    // q'(r) == -(1 + r^2*q(r)^2)/2/r^2 leaves the Cauchy-Euler equation u''(r) + u(r)/(4*r^2) == 0.
    // The depth is bounded because the reduction of order of a second order equation can produce
    // a first order one which arrives back here.
    IExpr product = engine.evaluate(F.Times(a, c));
    // A coefficient of u' which is a rational function of x leaves an equation of the Bessel or
    // Cauchy-Euler kind: x*y' + x^2 + y^2 == 0 is u'' + u'/x + u == 0.
    boolean rationalCoefficient = coeffUPrime.isFree(xVar)
        || (rationalReduction && coeffUPrime.leafCount() <= MAX_RICCATI_LEAF_COUNT
            && isRationalIn(coeffUPrime, xVar, engine) && isRationalIn(product, xVar, engine));
    if (rationalCoefficient && ctx.depth() <= MAX_RICCATI_DEPTH
        && product.leafCount() <= MAX_RICCATI_LEAF_COUNT) {
      IExpr uSols = engine.evaluate(F.DSolve(F.List(uEq), F.List(u), xVar));
      IAST extracted = DSolveUtil.extractSolveResults(uSols);
      if (extracted.argSize() > 0) {
        IExpr uSolExpr = extracted.arg1();
        if (uSolExpr.isAST(S.Function)) {
          uSolExpr = engine.evaluate(F.unaryAST1(uSolExpr, xVar));
        }

        IExpr uSolPrime = engine.evaluate(F.D(uSolExpr, xVar));
        IExpr ySol = engine.evaluate(F.Divide(F.Negate(uSolPrime), F.Times(a, uSolExpr)));

        // Homogeneous Riccati reduction yields one redundant arbitrary constant. Let's strictly
        // absorb.
        IExpr cVarsList = engine.evaluate(F.Cases(ySol, F.C(F.$b()), F.Infinity));
        cVarsList = engine.evaluate(F.DeleteDuplicates(cVarsList));

        if (cVarsList.isList() && ((IAST) cVarsList).argSize() >= 1) {
          IAST list = (IAST) cVarsList;
          IASTAppendable replaceRules = F.ListAlloc(list.argSize());
          IExpr cFirst = list.arg1();
          replaceRules.append(F.Rule(cFirst, C_1));
          if (list.argSize() >= 2) {
            IExpr cSecond = list.arg2();
            replaceRules.append(F.Rule(cSecond, F.C1));
          }
          ySol = engine.evaluate(F.subst(ySol, replaceRules));
        }

        return DSolveUtil.togetherSolution(engine.evaluate(ySol), engine);
      }
    }

    return F.NIL;
  }

  static IExpr solveSingleODE(IExpr equation, IExpr xVar, IAST listOfVariables, IExpr C_1,
      DSolveContext ctx) {
    ctx.enter();
    try {
      return solveSingleODEImpl(equation, xVar, listOfVariables, C_1, ctx);
    } finally {
      ctx.leave();
    }
  }

  /**
   * Solves the equation which one of the sub-solvers has produced, and returns its branches.
   *
   * <p>
   * A method which reduces an equation to a simpler one hands that one back to the cascade, exactly
   * as {@link #unaryODE} does for the equation the user asked about, including the fallback to
   * {@link #odeSolve} for a first order equation the cascade does not recognize.
   *
   * @return the branches of the solution, empty if there are none
   */
  static IAST solveSubODE(IExpr equation, IExpr xVar, IExpr yFunction, IExpr constant,
      DSolveContext ctx) {
    IExpr solution = solveSingleODE(equation, xVar, F.List(yFunction), constant, ctx);
    if (solution.isNIL()) {
      solution = odeSolve(ctx.engine, equation, xVar, yFunction, constant);
    }
    if (solution.isNIL()
        && LinearODEForm.highestDerivativeOrder(equation, yFunction.head(), xVar) == 1) {
      solution = solveRiccatiThroughParticular(equation, xVar, yFunction, constant, ctx.engine);
      if (solution.isNIL()) {
        solution = solveRiccatiByLinearization(equation, xVar, yFunction, constant, ctx);
      }
    }
    if (solution.isNIL()) {
      return F.CEmptyList;
    }
    IAST branches = DSolveUtil.stripConditionalExpression(solution).makeList();
    IASTAppendable usable = F.ListAlloc(branches.argSize());
    for (int i = 1; i <= branches.argSize(); i++) {
      IExpr branch = DSolveUtil.stripConditionalExpression(branches.get(i));
      if (branch.isPresent()) {
        usable.append(branch);
      }
    }
    return usable;
  }

  /**
   * Clairaut's equation in the implicit form <code>F(y-x*y', y') == 0</code>, e.g.
   * <code>(y-x*y')^2 == 1+y'^2</code>. Every straight line <code>y == C*x+u</code> with
   * <code>F(u, C) == 0</code> solves it, so the families are the roots <code>u(C)</code>.
   *
   * @param lhs the expanded equation <code>F(y-x*y', y') == 0</code> as <code>lhs == 0</code>
   * @param lhsP <code>lhs</code> with <code>y'</code> replaced by <code>p</code>
   * @return the list of families <code>C*x+u(C)</code> or {@link F#NIL}
   */
  private static IExpr clairautRelation(IExpr lhs, IExpr lhsP, IExpr p, IExpr yFunction, IExpr head,
      IExpr xVar, IExpr C_1, EvalEngine engine) {
    if (LinearODEForm.highestDerivativeOrder(lhs, head, xVar) != 1 || lhsP.isFree(p)) {
      return F.NIL;
    }
    IExpr u = F.Dummy("u");
    IExpr relation =
        engine.evaluate(F.ExpandAll(F.subst(lhsP, yFunction, F.Plus(F.Times(xVar, p), u))));
    if (!relation.isFree(xVar) || relation.isFree(u) || !relation.isFree(head, true)
        || !relation.isPolynomial(F.list(u))) {
      return F.NIL;
    }
    IExpr content = engine.evaluate(F.Apply(S.PolynomialGCD, F.CoefficientList(relation, u)));
    if (!content.isFree(p)) {
      // a factor free of u, like p-1 in (p-1)*u == 0, is a family no root u(p) describes
      return F.NIL;
    }
    IExpr roots = engine.evaluate(F.SolveDistinct(F.Equal(relation, F.C0), u));
    if (!roots.isListOfLists() || roots.argSize() == 0) {
      return F.NIL;
    }
    IASTAppendable families = F.ListAlloc(roots.argSize());
    for (int i = 1; i <= roots.argSize(); i++) {
      IAST rules = (IAST) roots.getAt(i);
      if (!rules.isList1() || !rules.arg1().isRuleAST() || !rules.arg1().first().equals(u)) {
        return F.NIL;
      }
      IExpr root = rules.arg1().second();
      if (!root.isFree(u) || !root.isFree(xVar)) {
        return F.NIL;
      }
      families.append(engine.evaluate(F.Plus(F.Times(C_1, xVar), F.subst(root, p, C_1))));
    }
    return families;
  }

  private static IExpr solveSingleODEImpl(IExpr equation, IExpr xVar, IAST listOfVariables,
      IExpr C_1, DSolveContext ctx) {
    EvalEngine engine = ctx.engine;
    IExpr yFunction = listOfVariables.arg1();
    IExpr head = yFunction.head();

    IExpr lhs = equation;
    if (equation.isEqual()) {
      lhs = S.Subtract.of(engine, equation.first(), equation.second());
    }
    lhs = engine.evaluate(F.ExpandAll(lhs));

    IExpr dyx = S.D.of(engine, yFunction, xVar);

    // Attempt: Clairaut's Equation
    // Substitute y'(x) with a dummy variable `p`.
    IExpr pClairaut = F.Dummy("p");
    IExpr lhsP = engine.evaluate(F.subst(lhs, dyx, pClairaut));

    // Matches forms where y - x*p - f(p) = 0 or -y + x*p + f(p) = 0
    IExpr clairautTest1 = engine
        .evaluate(F.ExpandAll(F.Subtract(lhsP, F.Subtract(yFunction, F.Times(xVar, pClairaut)))));
    IExpr clairautTest2 =
        engine.evaluate(F.ExpandAll(F.Plus(lhsP, F.Subtract(yFunction, F.Times(xVar, pClairaut)))));

    if (clairautTest1.isFree(xVar) && clairautTest1.isFree(yFunction)) {
      IExpr f_c = F.subst(clairautTest1, pClairaut, C_1);
      return engine.evaluate(F.Expand(F.Subtract(F.Times(C_1, xVar), f_c)));
    } else if (clairautTest2.isFree(xVar) && clairautTest2.isFree(yFunction)) {
      IExpr f_c = F.subst(clairautTest2, pClairaut, C_1);
      return engine.evaluate(F.Expand(F.Plus(F.Times(C_1, xVar), f_c)));
    }

    int n = LinearODEForm.highestDerivativeOrder(lhs, head, xVar);
    if (n < 0) {
      return F.NIL;
    }

    // No derivative present — solve as a pure algebraic equation for yFunction
    if (n == 0) {
      IExpr solutions = engine.evaluate(F.SolveDistinct(F.Equal(lhs, F.C0), F.List(yFunction)));
      return singleOrList(DSolveUtil.extractSolveResults(solutions));
    }

    // A product is split before the methods below are asked to recognize it whole: anything
    // solving one factor solves the product.
    IExpr factoredSol = DSolveFactorable.solve(lhs, yFunction, xVar, n, C_1, ctx);
    if (factoredSol.isPresent()) {
      return factoredSol;
    }
    // after the factored equations: (x*y'-y)*(y'-1) == 0 is a relation in y-x*y' and y' too, but
    // the factor y'-1 is a second family, which a root of the relation cannot express
    IExpr clairautFamilies =
        clairautRelation(lhs, lhsP, pClairaut, yFunction, head, xVar, C_1, engine);
    if (clairautFamilies.isPresent()) {
      return clairautFamilies;
    }

    // The one place which decides whether the equation is linear in the function it is solved
    // for. Reading coefficients off an equation which is not makes the solvers below answer
    // confidently with something wrong instead of declining.
    LinearODEForm lf = LinearODEForm.extract(lhs, yFunction, xVar, engine);

    // Route higher-order and first-order to their specific solvers
    if (n > 1) {
      if (lf != null) {
        // Clearing denominators and a common factor is worth doing on the equation which was
        // asked about, and only there: inside a recursion it costs time and hands the inner
        // method a form it did not ask for.
        LinearODEForm normalized = ctx.mayRewrite() ? lf.normalized(xVar, engine) : lf;

        IExpr linearSol = solveLinearConstantCoefficients(normalized, xVar, C_1, ctx);
        if (linearSol.isPresent())
          return linearSol;

        IExpr eulerCauchySol = solveEulerCauchyODE(normalized, yFunction, xVar, C_1, ctx);
        if (eulerCauchySol.isPresent())
          return eulerCauchySol;

        if (n == 3) {
          IExpr symmetricSquare = DSolveSymmetricSquare.solve(normalized, xVar, C_1, ctx);
          if (symmetricSquare.isPresent())
            return symmetricSquare;
        }

        if (n >= 3) {
          IExpr powerPotential = DSolvePowerPotential.solve(normalized, xVar, C_1, ctx);
          if (powerPotential.isPresent())
            return powerPotential;
        }
      }

      IExpr reductionOfOrderSol = solveReductionOfOrderODE(lhs, yFunction, xVar, n, C_1, ctx);
      if (reductionOfOrderSol.isPresent())
        return reductionOfOrderSol;

      if (lf != null && n >= 3) {
        // The operator which makes the equation may split off a factor of the first order, and
        // what is left of it is an equation of one order less which the cascade is asked about.
        IExpr operatorSol = DSolveOperatorFactor.solve(lf, yFunction, xVar, C_1, ctx);
        if (operatorSol.isPresent())
          return operatorSol;
      }

      if (lf != null && n == 2) {
        IExpr specialSol = DSolveSpecialFunctions.solve(lf, yFunction, xVar, C_1, ctx);
        if (specialSol.isPresent())
          return specialSol;

        // The coefficients may become rational, and the equation one of those above, in another
        // variable. This runs after them because it asks them about the equation it produces.
        IExpr changedSol = DSolveChangeOfVariable.solve(lf, yFunction, xVar, C_1, ctx);
        if (changedSol.isPresent())
          return changedSol;

        // Nothing above recognized the equation as one with a name, so ask the general question
        // of what kind of function a solution of it is. This runs last of the second order
        // methods: it answers more equations than they do, but in a form which is theirs when
        // they own it.
        IExpr kovacicSol = DSolveKovacic.solve(lf, yFunction, xVar, C_1, ctx);
        if (kovacicSol.isPresent())
          return kovacicSol;

        // Last of all, the equations which are one of the named ones only after being rewritten.
        // After Kovacic and not with the rows it belongs to, because several of them have
        // elementary solutions which Kovacic writes out and this would answer with a
        // hypergeometric function instead.
        IExpr rewrittenSol = DSolveSpecialFunctions.solveByRewriting(lf, yFunction, xVar, C_1, ctx);
        if (rewrittenSol.isPresent())
          return rewrittenSol;

        // Every method above answers a homogeneous equation, and an inhomogeneous one whose
        // coefficients are constant has its own path. What is left is the inhomogeneous equation
        // with variable coefficients, and the homogeneous one beside it may well be one of theirs.
        IExpr forcedSol = solveByVariationOfParameters(lf, yFunction, xVar, C_1, ctx);
        if (forcedSol.isPresent())
          return forcedSol;

        // An exact equation, (p*y' + q*y)' == g, whose first order equation has no elementary
        // solution: none of the methods above owns it, and the reduced equation is answered with
        // its quadrature left unevaluated. a2*y'' + a1*y' + a0*y is a derivative exactly when
        // a2'' - a1' + a0 vanishes, which is asked before anything is integrated.
        IExpr exactness =
            engine.evaluate(F.Together(F.Plus(F.D(lf.coefficient(2), F.List(xVar, F.C2)),
                F.Negate(F.D(lf.coefficient(1), xVar)), lf.coefficient(0))));
        if (isVanishing(exactness, engine)) {
          IExpr exactSol = DSolveTotalDerivative.solve(lhs, yFunction, xVar, n, C_1, true, ctx);
          if (exactSol.isPresent())
            return exactSol;
        }
      }

      if (lf == null && n == 2) {

        // Nothing above recognized it, so look for a symmetry of it. Only a nonlinear equation is
        // worth the search: a linear one of the second order has an eight dimensional symmetry
        // algebra, so the search always succeeds and costs a great deal without answering anything
        // the methods above do not already own.
        IExpr symmetrySol = DSolveSymmetry.solveSecondOrder(lhs, yFunction, xVar, C_1, ctx);
        if (symmetrySol.isPresent())
          return symmetrySol;

        // An equation which can be integrated once is, and what is left is of the first order.
        // After the symmetry search rather than before it: the two answer some of the same
        // equations, and where they do, the search writes the answer with the two constants the
        // equation should have while this one carries the constant of the quadrature besides
        // them.
        IExpr integratedSol = DSolveIntegratingFactor.solve(lhs, yFunction, xVar, C_1, ctx);
        if (integratedSol.isPresent()) {
          return integratedSol;
        }
      }

      if (lf == null) {
        // A left side which is the derivative of something is integrated, and what is left is of
        // one order less. Last of the methods for a nonlinear equation: the ones above know the
        // equations they answer by their form, and write the answer the way it is expected.
        IExpr totalSol = DSolveTotalDerivative.solve(lhs, yFunction, xVar, n, C_1, ctx);
        if (totalSol.isPresent()) {
          return totalSol;
        }
      }

      IExpr algebraicSol = solveForHighestDerivative(lhs, yFunction, xVar, n, C_1, ctx);
      if (algebraicSol.isPresent())
        return algebraicSol;

    } else {
      // --- FIRST ORDER SOLVERS (n == 1) ---
      IExpr coeffDyx = engine.evaluate(F.Coefficient(lhs, dyx));

      if (!coeffDyx.isZero() && coeffDyx.isFree(head, true)
          && isLinearInDerivative(lhs, dyx, engine)) {
        IExpr rest = engine.evaluate(F.Subtract(lhs, F.Times(coeffDyx, dyx)));
        IExpr coeffY = engine.evaluate(F.Coefficient(rest, yFunction));

        // Attempt 1: Standard First-Order Linear ODE
        if (coeffY.isFree(head)) {
          // Expanded, or the coefficient which was just read off does not cancel against the term
          // it came from: -y(x) - x*y(x) + (1+x)*y(x) is zero without being written that way, and
          // an unexpanded difference still mentions the unknown, which reads as a forcing term
          // that is not free of it and sends the equation past this method.
          IExpr freeTerm = engine.evaluate(F.Expand(F.Subtract(rest, F.Times(coeffY, yFunction))));

          if (freeTerm.isFree(head)) {
            if (!freeTerm.isFree(
                x -> x.isFunctionID(ID.DiracDelta, ID.HeavisideTheta, ID.UnitStep, ID.Piecewise),
                false)) {
              // Defer discontinuous forcing functions to the Laplace Transform solver. A step or a
              // piecewise function belongs there as much as an impulse: the integral of E^t times
              // it does not close here, and this method used to return that failure, which kept
              // y'(t) + y(t) == Piecewise({{2, 0 <= t <= 1}}, 0) from ever reaching the transform.
            } else {
              IExpr p = engine.evaluate(F.Divide(coeffY, coeffDyx));
              IExpr q = engine.evaluate(F.Divide(freeTerm, coeffDyx));
              return linearODE(p, q, xVar, C_1, engine);
            }
          }
        }

        // Attempt 1.5: General Bernoulli Equation
        IExpr nonLinearPart =
            engine.evaluate(F.Expand(F.Subtract(rest, F.Times(coeffY, yFunction))));
        IExpr nExpr = F.NIL;
        IExpr coeffYn = F.NIL;

        if (!nonLinearPart.isZero()) {
          if (nonLinearPart.isPower() && nonLinearPart.first().equals(yFunction)) {
            coeffYn = F.C1;
            nExpr = nonLinearPart.second();
          } else if (nonLinearPart.isTimes()) {
            IASTAppendable remainingCoeff = F.TimesAlloc();
            for (int i = 1; i <= nonLinearPart.argSize(); i++) {
              IExpr arg = ((IAST) nonLinearPart).get(i);
              if (arg.isPower() && arg.first().equals(yFunction)) {
                nExpr = arg.second();
              } else {
                remainingCoeff.append(arg);
              }
            }
            if (nExpr.isPresent()) {
              coeffYn = remainingCoeff.argSize() == 1 ? remainingCoeff.arg1() : remainingCoeff;
            }
          } else if (nonLinearPart.isPlus()) {
            // Expanded, a*(1+x^2)*y^3 is a sum of two terms: the power is read off the first one,
            // and the coefficient is what is left when the sum is divided by it.
            IExpr first = nonLinearPart.first();
            IExpr power = F.NIL;
            if (first.isPower() && first.first().equals(yFunction)) {
              power = first.second();
            } else if (first.isTimes()) {
              for (IExpr factor : (IAST) first) {
                if (factor.isPower() && factor.first().equals(yFunction)) {
                  power = factor.second();
                }
              }
            }
            if (power.isPresent()) {
              IExpr quotient = engine
                  .evaluate(F.Together(F.Divide(nonLinearPart, F.Power(yFunction, power))));
              if (quotient.isFree(head)) {
                nExpr = power;
                coeffYn = quotient;
              }
            }
          }

          if (nExpr.isPresent() && coeffYn.isFree(head) && nExpr.isFree(head)
              && nExpr.isFree(xVar)) {
            IExpr oneMinusN = engine.evaluate(F.Subtract(F.C1, nExpr));
            IExpr p_u = engine.evaluate(F.Times(oneMinusN, F.Divide(coeffY, coeffDyx)));
            IExpr q_u = engine.evaluate(F.Times(oneMinusN, F.Divide(coeffYn, coeffDyx)));

            IExpr cConstant = C_1;
            if (p_u.isZero()) {
              cConstant = engine.evaluate(F.Times(F.CN1, C_1));
            }

            IExpr uSol = linearODE(p_u, q_u, xVar, cConstant, engine);
            if (uSol.isPresent()) {
              return DSolveUtil.bernoulliRoots(uSol, oneMinusN, engine);
            }
          }
        }

        // Attempt 2: Riccati or Bernoulli Polynomial Extraction
        IExpr[] q = quadraticInY(engine.evaluate(F.ExpandAll(rest)), yFunction, engine);
        if (q != null) {
          IExpr a = engine.evaluate(F.Divide(F.Negate(q[2]), coeffDyx));
          IExpr b = engine.evaluate(F.Divide(F.Negate(q[1]), coeffDyx));
          IExpr c = engine.evaluate(F.Divide(F.Negate(q[0]), coeffDyx));

          if (c.isZero()) {
            IExpr cConstant = C_1;
            if (b.isZero()) {
              cConstant = engine.evaluate(F.Times(F.CN1, C_1));
            }
            IExpr uSol = linearODE(b, a, xVar, cConstant, engine);
            if (uSol.isPresent()) {
              return engine.evaluate(F.Power(uSol, F.CN1));
            }
          } else {
            IExpr riccatiSol = solveRiccati(a, b, c, xVar, yFunction, C_1, ctx);
            if (riccatiSol.isPresent()) {
              return riccatiSol;
            }
          }
        }
      }
    }

    if (n == 1) {
      // A power of something linear in the unknown whose exponent is a fraction is a shape none
      // of the methods above produces, so asking about it here costs them nothing and saves the
      // searches below the budget they would spend on a radical of the unknown.
      IExpr shiftedSol = DSolvePolynomialShift.solve(lhs, yFunction, xVar, C_1, ctx);
      if (shiftedSol.isPresent()) {
        return shiftedSol;
      }

      // A change of the variables can make the equation one of the kinds already solved: seen
      // through one linear combination of x and y it may lose its x, and a ratio of two linear
      // expressions loses its constant terms when the origin moves to where the two lines meet.
      IExpr reducedSol = DSolveFirstOrderReduction.solve(lhs, yFunction, xVar, C_1, ctx);
      if (reducedSol.isPresent()) {
        return reducedSol;
      }

      // A substitution u == phi(y) can make an equation linear which is not linear as it stands.
      // This runs before the M + N*y' == 0 solvers: it produces
      // an explicit y for the equations whose right hand side is transcendental in y, and gets
      // there before an integrating factor search can spin on one of those.
      IExpr linearizableSol = DSolveLinearizable.solve(lhs, yFunction, xVar, C_1, ctx);
      if (linearizableSol.isPresent()) {
        return linearizableSol;
      }

      IExpr algebraicSol = solveForHighestDerivative(lhs, yFunction, xVar, n, C_1, ctx);
      if (algebraicSol.isPresent()) {
        return algebraicSol;
      }
    }

    // Attempt Laplace Transform as the ultimate linear fallback (handles BOTH n=1 and n>=2)
    // If we reach this point, all specific solvers above have failed.
    if (lf != null) {
      IExpr laplaceSol = solveLaplaceODE(lhs, yFunction, xVar, n, C_1, engine);
      if (laplaceSol.isPresent()) {
        return laplaceSol;
      }
    }

    return F.NIL;
  }

  /**
   * Whether the equation contains the derivative <code>dyx</code> in the first power only, so that
   * reading a coefficient of it accounts for every term it appears in.
   */
  static boolean isLinearInDerivative(IExpr lhs, IExpr dyx, EvalEngine engine) {
    IExpr expanded = engine.evaluate(F.ExpandAll(lhs));
    IExpr remainder =
        engine.evaluate(F.ExpandAll(F.Subtract(expanded, F.Plus(F.Coefficient(expanded, dyx, F.C0),
            F.Times(F.Coefficient(expanded, dyx, F.C1), dyx)))));
    return remainder.isZero();
  }

  /**
   * The first fitted candidate which solves the equation, or {@link F#NIL}.
   *
   * <p>
   * The general solution was checked against the equation before it was fitted, and fitting it does
   * not keep that true: a constant which meets the condition can pick the part of a squared
   * relation which was never a solution. So the fitted candidate is checked again, in the same way,
   * and one which the equation refutes is passed over for the next.
   */
  private static IExpr firstSolvingCandidate(IAST candidates, IAST listOfEquations,
      IAST uFunction1Arg, IExpr xVar, EvalEngine engine) {
    for (int i = 1; i <= candidates.argSize(); i++) {
      IExpr candidate = candidates.get(i);
      if (DSolveVerify.acceptODE(listOfEquations, uFunction1Arg, xVar, candidate, engine)) {
        return candidate;
      }
    }
    return F.NIL;
  }

  /**
   * Rules <code>{{y(x) -> body}}</code> as <code>{{y -> Function({x}, body)}}</code> if the function
   * <code>y</code> was asked for. Any other answer is returned as it is.
   */
  private static IExpr inRequestedForm(IExpr answer, IExpr arg2, IExpr xVar) {
    if (!answer.isListOfLists() || !arg2.isSymbol() || !xVar.isSymbol()) {
      return answer;
    }
    return ((IAST) answer).map(S.List, rules -> ((IAST) rules).map(S.List,
        rule -> F.Rule(arg2, F.Function(F.list(xVar), rule.second()))));
  }

  /**
   * The branches which answer the equation, written the way <code>DSolve</code> returns them. /**
   * The branches which answer the equation, written the way <code>DSolve</code> returns them.
   *
   * @param fitted whether the branches already have the conditions in them, in which case there is
   *        no constant to solve for and what is left is to check that they do
   * @param bcUnsatisfiable set when a branch was ruled out by the conditions, which is only worth
   *        reporting once no branch is left. An array of two has its second entry set when a branch
   *        went without a proof that no member of it meets the conditions.
   */
  private static IASTAppendable acceptBranches(IAST roots, IAST listOfEquations, IAST uFunction1Arg,
      IExpr arg2, IExpr xVar, IAST boundaryConditions, IExpr c_n, boolean fitted,
      boolean[] bcUnsatisfiable, EvalEngine engine) {
    IASTAppendable resultList = F.ListAlloc();
    for (int r = 1; r <= roots.argSize(); r++) {
      IExpr root = roots.get(r);
      root = DSolveUtil.stripConditionalExpression(root);
      // -Log(u) for Log(1/u): the answer is verified below
      root = engine.evaluate(F.subst(root, DSolveODE::logOfReciprocal));
      root = DSolveUtil.constantOutOfExponent(root, engine);
      root = DSolveUtil.absorbConstants(root, F.list(c_n), false, engine);
      // absorbing the constants expands, which distributes a numerator over its denominator
      root = DSolveUtil.overCommonDenominator(root, engine);

      if (!DSolveVerify.acceptODE(listOfEquations, uFunction1Arg, xVar, root, engine)) {
        // The equation was recognized by a method it does not actually belong to. Putting
        // the answer back into it is what catches that.
        if (bcUnsatisfiable.length > 1) {
          bcUnsatisfiable[1] = true;
        }
        continue;
      }

      if (boundaryConditions.argSize() > 0) {
        if (fitted && root.isFree(c_n, true)) {
          if (!meetsConditions(root, uFunction1Arg, xVar, boundaryConditions, engine)) {
            bcUnsatisfiable[0] = true;
            if (bcUnsatisfiable.length > 1) {
              bcUnsatisfiable[1] = true;
            }
            continue;
          }
        } else {
          boolean[] provedEmpty = new boolean[1];
          root = firstSolvingCandidate(
              fitCandidates(root, uFunction1Arg, xVar, boundaryConditions, provedEmpty, engine),
              listOfEquations, uFunction1Arg, xVar, engine);
          if (!root.isPresent()) {
            // Skip this root branch if the BCs cannot be satisfied. A general solution with
            // more than one branch normally has branches which the conditions rule out, so this
            // is only worth reporting once none of them is left.
            bcUnsatisfiable[0] = true;
            if (!provedEmpty[0] && bcUnsatisfiable.length > 1) {
              bcUnsatisfiable[1] = true;
            }
            continue;
          }
        }
      }

      if (arg2.isSymbol() && xVar.isSymbol()) {
        resultList.append(F.list(F.Rule(arg2, F.Function(F.list(xVar), root))));
      } else {
        resultList.append(F.list(F.Rule(arg2, root)));
      }
      if (fitted) {
        // An initial value problem has one solution, and the branches of the relation it was
        // inverted from are the same solution written for different parts of the plane.
        break;
      }
    }
    return resultList;
  }

  /**
   * The relation <code>G(x, y(x)) == C</code> inside an unevaluated <code>Solve</code>, for an
   * equation whose explicit branches are no answer, or {@link F#NIL}.
   *
   * <p>
   * With conditions, only a relation which <code>Solve</code> cannot invert is offered. One it can
   * invert comes back as explicit branches, and which of them holds at the point of a condition is
   * the question the explicit path has just failed to answer: the cubic relation of
   * <code>y'(x) == (2*x + y)/(3 - x + 3*y^2)</code> with <code>y(0) == 0</code> gave a branch which
   * does not solve the equation. Without conditions every branch of the relation is a solution, so
   * the inversion is welcome.
   */
  private static IExpr uninvertibleRelation(IASTAppendable listOfEquations, IExpr arg2, IExpr xVar,
      IAST uFunction1Arg, IExpr c_n, IAST boundaryConditions, EvalEngine engine) {
    IExpr relation = implicitSolution(listOfEquations.arg1(), xVar, uFunction1Arg, c_n,
        boundaryConditions, engine);
    if (relation.isNIL()) {
      return F.NIL;
    }
    IAST solve = F.Solve(relation, uFunction1Arg);
    if (boundaryConditions.argSize() == 0) {
      return solve;
    }
    IExpr inverted = engine.evaluate(solve);
    if (!inverted.isList()) {
      return solve;
    }
    // The relation inverts, so the answer can be explicit - but which branch passes through the
    // point is what the explicit path has just failed to say, so every branch is verified here,
    // against the equation and against the conditions, exactly as an explicit answer is.
    IASTAppendable bodies = F.ListAlloc(inverted.size());
    for (int i = 1; i <= ((IAST) inverted).argSize(); i++) {
      IExpr branch = ((IAST) inverted).get(i);
      IAST rules = branch.isList() ? (IAST) branch : F.list(branch);
      for (int r = 1; r <= rules.argSize(); r++) {
        if (rules.get(r).isRule() && rules.get(r).first().equals(uFunction1Arg)) {
          bodies.append(rules.get(r).second());
        }
      }
    }
    if (bodies.argSize() == 0) {
      return F.NIL;
    }
    IASTAppendable verified = acceptBranches(bodies, listOfEquations, uFunction1Arg, arg2, xVar,
        boundaryConditions, c_n, true, new boolean[1], engine);
    return verified.argSize() > 0 ? verified : F.NIL;
  }

  /** Whether the equation is linear in the unknown function and its derivatives. */
  private static boolean isLinearODE(IExpr equation, IAST uFunction1Arg, IExpr xVar,
      EvalEngine engine) {
    IExpr lhs = equation.isEqual() ? F.Subtract(equation.first(), equation.second()) : equation;
    lhs = engine.evaluate(F.ExpandAll(lhs));
    return LinearODEForm.extract(lhs, uFunction1Arg, xVar, engine) != null;
  }

  static IExpr unaryODE(IAST uFunction1Arg, IExpr arg2, IExpr xVar, IASTAppendable listOfEquations,
      IAST boundaryConditions, DSolveContext ctx) {
    EvalEngine engine = ctx.engine;
    IAST listOfVariables = F.list(uFunction1Arg);

    if (listOfEquations.argSize() == 1) {
      IExpr c_n = F.C(engine.incConstantCounter());
      try {
        IExpr equation = listOfEquations.arg1();
        IExpr temp = solveSingleODE(equation, xVar, listOfVariables, c_n, ctx);

        if (temp.isNIL()
            && LinearODEForm.highestDerivativeOrder(equation, uFunction1Arg.head(), xVar) == 1) {
          // The M + N*y' == 0 solvers read the equation as a first order one, so offering them an
          // equation of a higher order lets them answer from a part of it.
          temp = odeSolve(engine, equation, xVar, uFunction1Arg, c_n);
          if (temp.isNIL()) {
            temp = solveRiccatiThroughParticular(equation, xVar, uFunction1Arg, c_n, engine);
          }
          if (temp.isNIL()) {
            temp = solveRiccatiByLinearization(equation, xVar, uFunction1Arg, c_n, ctx);
          }
          if (temp.isNIL() && boundaryConditions.argSize() > 0) {
            // no general solution, but the one through the point may be a line:
            // y' == x*Log(y), y(1) == 1 is solved by y == 1
            IExpr[] point = valuePoint(boundaryConditions, uFunction1Arg.head(), xVar, engine);
            if (point != null) {
              IASTAppendable line = tangentLineSolution(listOfEquations, arg2, xVar,
                  uFunction1Arg, c_n, boundaryConditions, point, engine);
              if (line.argSize() > 0) {
                return line;
              }
            }
          }
          if (temp.isNIL() && boundaryConditions.argSize() == 0) {
            // Nothing answers the equation with closed forms: an answer with an integral which has
            // none, inert.
            temp = solveWithInertIntegrals(equation, xVar, uFunction1Arg, c_n, ctx);
          } else if (temp.isNIL()) {
            IExpr answer = initialValueWithInertIntegrals(listOfEquations, arg2, xVar,
                uFunction1Arg, c_n, boundaryConditions, ctx);
            if (answer.isPresent()) {
              return answer;
            }
          }
          if (temp.isNIL() && boundaryConditions.argSize() == 0) {
            // An equation of a higher degree in y' is several equations, and each may have a
            // first integral where none has an explicit solution.
            IExpr answer = derivativeRootRelations(listOfEquations, arg2, xVar, uFunction1Arg, c_n,
                boundaryConditions, engine);
            if (answer.isPresent()) {
              return answer;
            }
          }
          if (temp.isNIL()) {
            // Nothing answers the equation explicitly. Its first integral may still be found, and
            // the answer is then that relation left for Solve.
            IExpr answer = uninvertibleRelation(listOfEquations, arg2, xVar, uFunction1Arg, c_n,
                boundaryConditions, engine);
            if (answer.isPresent()) {
              return answer;
            }
          }
          if (temp.isNIL() && boundaryConditions.argSize() == 0) {
            // A separable equation whose integrals have no closed form: the inverse of the one in
            // y, or the relation of the two for Solve.
            IExpr separable =
                separableRelationWithInertIntegrals(equation, xVar, uFunction1Arg, c_n, engine);
            if (separable.isAST(S.Solve)) {
              return separable;
            }
            if (separable.isPresent()) {
              IASTAppendable answer = acceptBranches(F.list(separable), listOfEquations,
                  uFunction1Arg, arg2, xVar, boundaryConditions, c_n, false, new boolean[2],
                  engine);
              if (answer.argSize() > 0) {
                return answer;
              }
            }
          }
          if (temp.isNIL() && boundaryConditions.argSize() == 0) {
            // y' == F(a*x + b*y) or x*y' == F(a*y + b*Log(x)) whose quadrature in the combination
            // has no closed form
            IExpr lhs = equation.isEqual() ? F.Subtract(equation.first(), equation.second())
                : equation;
            IExpr reduced = DSolveFirstOrderReduction.solveWithInertIntegrals(lhs, uFunction1Arg,
                xVar, c_n, ctx);
            if (reduced.isAST(S.Solve)) {
              return reduced;
            }
            if (reduced.isPresent()) {
              IASTAppendable answer = acceptBranches(reduced.makeList(), listOfEquations,
                  uFunction1Arg, arg2, xVar, boundaryConditions, c_n, false, new boolean[2],
                  engine);
              if (answer.argSize() > 0) {
                return answer;
              }
            }
          }
        }

        if (temp.isNIL() && boundaryConditions.argSize() == 0) {
          // Nothing answers the equation explicitly. An autonomous one may still reduce to a
          // quadrature which is not elementary, and the answer is then that quadrature, inert.
          IExpr relation = autonomousRelation(equation, uFunction1Arg, xVar, c_n, ctx);
          if (relation.isPresent()) {
            return inRequestedForm(relation, arg2, xVar);
          }
          if (LinearODEForm.highestDerivativeOrder(equation, uFunction1Arg.head(), xVar) >= 2) {
            // a linear equation whose variation of parameters has integrals without a closed form
            temp = solveWithInertIntegrals(equation, xVar, uFunction1Arg, c_n, ctx);
          }
        }
        if (temp.isPresent()) {
          boolean[] bcUnsatisfiable = new boolean[2];
          // Wrap in a list if it's a single root to uniformize processing
          IASTAppendable resultList = acceptBranches(temp.makeList(), listOfEquations,
              uFunction1Arg, arg2, xVar, boundaryConditions, c_n, false, bcUnsatisfiable, engine);
          if (resultList.argSize() > 0) {
            return resultList;
          }
          if (bcUnsatisfiable[0]) {
            // Every branch was ruled out by the conditions, which happens for a real reason and
            // also happens when the constant is somewhere the general solution cannot be solved
            // for it -- under a square root and inside a cube root, for the equations whose
            // relation is a cubic in y. Naming the constant from the condition first and inverting
            // afterwards asks the same question in the order it can be answered in.
            IExpr[] point = valuePoint(boundaryConditions, uFunction1Arg.head(), xVar, engine);
            if (point != null && LinearODEForm.highestDerivativeOrder(listOfEquations.arg1(),
                uFunction1Arg.head(), xVar) == 1) {
              IExpr fitted =
                  odeSolve(engine, listOfEquations.arg1(), xVar, uFunction1Arg, c_n, point);
              if (fitted.isPresent()) {
                resultList = acceptBranches(fitted.makeList(), listOfEquations, uFunction1Arg, arg2,
                    xVar, boundaryConditions, c_n, true, new boolean[1], engine);
                if (resultList.argSize() > 0) {
                  return resultList;
                }
              }
            }
            if (LinearODEForm.highestDerivativeOrder(listOfEquations.arg1(), uFunction1Arg.head(),
                xVar) == 1) {
              // No branch of the explicit solution passes through the point - the relation the
              // branches were inverted from still does. y(-1/6) == 0 on
              // 2*x + y + (4*x + 2*y + 1)*y' == 0 asks its ProductLog branch for the value -2,
              // which that function does not take, while the relation is satisfied there.
              IExpr answer = uninvertibleRelation(listOfEquations, arg2, xVar, uFunction1Arg, c_n,
                  boundaryConditions, engine);
              if (answer.isPresent()) {
                return answer;
              }
            }
            int order = LinearODEForm.highestDerivativeOrder(equation, uFunction1Arg.head(), xVar);
            if (point != null && order == 1) {
              // An equilibrium y == y0 can pass through the point although no member of the
              // general solution does: y' == x^2*y^2, y(1) == 0 is solved by y == 0 alone. The back
              // substitution in acceptBranches() refuses a constant which doesn't solve the
              // equation. Only where the one condition determines the solution: of a second order
              // equation the equilibrium through the point is one member of a family, and
              // returning it alone would pass that member off as the answer.
              resultList = acceptBranches(F.list(point[1]), listOfEquations, uFunction1Arg, arg2,
                  xVar, boundaryConditions, c_n, true, new boolean[1], engine);
              if (resultList.argSize() > 0) {
                return resultList;
              }
              // y' == 1+(y-x)^2, y(0) == 0: the family x+1/(C(1)-x) misses the line y == x
              resultList = tangentLineSolution(listOfEquations, arg2, xVar, uFunction1Arg, c_n,
                  boundaryConditions, point, engine);
              if (resultList.argSize() > 0) {
                return resultList;
              }
            }
            if (!bcUnsatisfiable[1] && isLinearODE(equation, uFunction1Arg, xVar, engine)) {
              // The general solution of a linear equation is all of its solutions, and the
              // conditions contradict each other in its constants: there is no solution.
              ctx.addMessage("bvnul", F.CEmptyList);
              return F.CEmptyList;
            }
            ctx.addMessage("bvfail", F.CEmptyList);
            return F.NIL;
          }
          // Every branch a method offered was refused by the back substitution. The relation those
          // branches were inverted from can still be the answer, so ask for it rather than
          // declining here: the equations whose integrating factor is x^p*y^q arrive with an
          // inversion which does not solve them, and their relation does.
          if (LinearODEForm.highestDerivativeOrder(listOfEquations.arg1(), uFunction1Arg.head(),
              xVar) == 1) {
            IExpr answer = uninvertibleRelation(listOfEquations, arg2, xVar, uFunction1Arg, c_n,
                boundaryConditions, engine);
            if (answer.isPresent()) {
              return answer;
            }
          } else if (boundaryConditions.argSize() == 0) {
            IExpr relation = autonomousRelation(equation, uFunction1Arg, xVar, c_n, ctx);
            if (relation.isPresent()) {
              return inRequestedForm(relation, arg2, xVar);
            }
          }
          return F.NIL;
        }
      } finally {
        engine.decConstantCounter();
      }
    }
    return F.NIL;
  }

  /**
   * Solves a linear differential equation with constant coefficients through the roots of its
   * characteristic polynomial <code>a[n]*r^n + ... + a[1]*r + a[0] == 0</code>.
   *
   * <p>
   * A root <code>rho</code> of multiplicity <code>m</code> contributes the solutions
   * <code>x^j*E^(rho*x)</code> for <code>j &lt; m</code>, and a pair of conjugate complex roots
   * <code>alpha +- I*beta</code> contributes <code>E^(alpha*x)*Cos(beta*x)</code> and
   * <code>E^(alpha*x)*Sin(beta*x)</code> instead, so that a real equation keeps a real solution. An
   * inhomogeneous equation gets a particular solution by
   * {@link #variationOfParameters(IExpr[], LinearODEForm, IExpr, DSolveContext)}.
   *
   * <p>
   * This replaces solving the equivalent first order system with a matrix exponential, which was
   * where equations of order three and above used to hang: the matrix exponential of the companion
   * matrix of <code>y'''(x) - 6*y''(x) + 11*y'(x) - 6*y(x) == 0</code> alone runs for minutes,
   * while its characteristic polynomial has the roots <code>1</code>, <code>2</code>,
   * <code>3</code>.
   *
   * @param c_n the first arbitrary constant to use
   * @return {@link F#NIL} if the equation has non constant coefficients, or if the characteristic
   *         polynomial cannot be solved in closed form
   */
  static IExpr solveLinearConstantCoefficients(LinearODEForm lf, IExpr xVar, IExpr c_n,
      DSolveContext ctx) {
    EvalEngine engine = ctx.engine;
    int n = lf.order;
    if (n < 1 || !lf.constantCoefficients || lf.a[n].isZero()) {
      return F.NIL;
    }
    // A discontinuous forcing function is better served by the Laplace transform, which maps an
    // impulse to a delayed response instead of leaving an unevaluated integral behind.
    if (!lf.g.isFree(x -> x.isFunctionID(ID.DiracDelta, ID.HeavisideTheta), false)) {
      return F.NIL;
    }
    IExpr[] basis = characteristicBasis(lf, xVar, engine);
    if (basis == null || basis.length != n) {
      return F.NIL;
    }
    if (n == 2 && isDampedOscillation(basis[0], basis[1], xVar)
        && !isSixthRootsOfUnity(lf, engine)) {
      // the first constant of a damped oscillation E^(alpha*x)*(C(2)*Cos(beta*x) +
      // C(1)*Sin(beta*x)) goes with the sine, except for the characteristic roots
      // (1 +- I*Sqrt(3))/2, the primitive sixth roots of unity, which keep it at the cosine
      basis = new IExpr[] {basis[1], basis[0]};
    }
    IASTAppendable homogeneous = F.PlusAlloc(n);
    for (int i = 0; i < n; i++) {
      homogeneous.append(F.Times(i == 0 ? c_n : ctx.nextConstant(), basis[i]));
    }
    IExpr solution = engine.evaluate(homogeneous);
    if (!lf.g.isZero()) {
      // Undetermined coefficients first: where the right hand side is one of the shapes it covers
      // it answers from a linear system, while variation of parameters has to integrate a product
      // of the basis with the forcing function. Those integrals are the expensive part -- the
      // integrand of x''(t) + 3*x'(t) + 3*x(t) == 8*Cos(10*t) + 6*Sin(10*t) takes a minute and a
      // half of them -- and they come back in a form which needs collecting afterwards.
      IExpr particular = undeterminedCoefficients(lf, xVar, ctx);
      // a piecewise forcing function belongs to the Laplace transform: the integrals here close,
      // but the derivatives of their piecewise result have no value at a jump for initial values
      if (particular.isNIL() && lf.g.isFree(S.Piecewise)) {
        particular = variationOfParameters(basis, lf, xVar, ctx);
      }
      if (particular.isNIL()) {
        return F.NIL;
      }
      solution = engine.evaluate(F.Expand(F.Plus(solution, particular)));
    }
    return solution;
  }

  /**
   * Test if the characteristic polynomial of the second order equation <code>lf</code> is a
   * multiple of <code>r^2 - r + 1</code>, whose roots are <code>(1 +- I*Sqrt(3))/2</code>.
   */
  private static boolean isSixthRootsOfUnity(LinearODEForm lf, EvalEngine engine) {
    return engine.evaluate(F.Plus(lf.a[1], lf.a[2])).isZero()
        && engine.evaluate(F.Subtract(lf.a[0], lf.a[2])).isZero();
  }

  /**
   * Test if <code>cosine</code> and <code>sine</code> are
   * <code>E^(alpha*x)*Cos(beta*x)</code> and <code>E^(alpha*x)*Sin(beta*x)</code> with
   * <code>alpha != 0</code>.
   */
  private static boolean isDampedOscillation(IExpr cosine, IExpr sine, IExpr xVar) {
    java.util.function.Predicate<IExpr> exponential =
        x -> x.isPower() && x.base().isE() && !x.exponent().isFree(xVar);
    return !cosine.isFree(x -> x.isCos() && !x.isFree(xVar), false)
        && !sine.isFree(x -> x.isSin() && !x.isFree(xVar), false)
        && !cosine.isFree(exponential, false) && !sine.isFree(exponential, false);
  }

  /**
   * The fundamental system of a linear equation with constant coefficients, or <code>null</code> if
   * the characteristic polynomial cannot be solved in closed form or its roots do not account for
   * the order of the equation.
   */
  private static IExpr[] characteristicBasis(LinearODEForm lf, IExpr xVar, EvalEngine engine) {
    int n = lf.order;
    IExpr r = F.Dummy("r");
    IASTAppendable polynomial = F.PlusAlloc(n + 1);
    for (int k = 0; k <= n; k++) {
      if (!lf.a[k].isZero()) {
        polynomial.append(F.Times(lf.a[k], F.Power(r, F.ZZ(k))));
      }
    }
    IExpr characteristic = engine.evaluate(polynomial);
    java.util.List<IExpr> roots = new java.util.ArrayList<>();
    IAST factors = symbolicFactors(characteristic, r, engine);
    for (int f = 1; f <= factors.argSize(); f++) {
      IExpr solved = engine.evaluate(F.RootsDistinct(F.Equal(factors.get(f), F.C0), r));
      IAST equations = solved.isOr() ? (IAST) solved : F.Or(solved);
      equations = principalRootFirst(factors.get(f), equations, r, engine);
      for (int i = 1; i <= equations.argSize(); i++) {
        IExpr equation = equations.get(i);
        if (!equation.isEqual() || !equation.first().equals(r)) {
          return null;
        }
        IExpr root = equation.second();
        // A root which is only expressible as a Root object cannot be put into an exponent.
        if (!root.isFree(S.Root, true) || !root.isFree(r, true)) {
          return null;
        }
        root = rectangular(root, engine);
        if (!roots.contains(root)) {
          roots.add(root);
        }
      }
    }
    if (roots.isEmpty()) {
      return null;
    }

    // Roots reports every root once, so the multiplicities have to be recovered by division.
    int[] multiplicities = new int[roots.size()];
    IExpr remaining = characteristic;
    int total = 0;
    for (int i = 0; i < roots.size(); i++) {
      IExpr divisor = engine.evaluate(F.Subtract(r, roots.get(i)));
      while (total < n) {
        IExpr rest = engine.evaluate(F.PolynomialRemainder(remaining, divisor, r));
        if (!isVanishing(rest, engine)
            && !isRoundingResidual(rest, remaining, roots.get(i), r, engine)) {
          break;
        }
        remaining = engine.evaluate(F.PolynomialQuotient(remaining, divisor, r));
        multiplicities[i]++;
        total++;
      }
      if (multiplicities[i] == 0) {
        return null;
      }
    }
    if (total != n) {
      return null;
    }

    java.util.List<IExpr> basis = new java.util.ArrayList<>(n);
    boolean[] used = new boolean[roots.size()];
    for (int i = 0; i < roots.size(); i++) {
      if (used[i]) {
        continue;
      }
      used[i] = true;
      IExpr root = roots.get(i);
      int partner = conjugatePartner(roots, multiplicities, used, i, engine);
      if (partner >= 0) {
        used[partner] = true;
        IExpr[] parts = realAndImaginaryPart(root, engine);
        IExpr alpha = parts[0];
        // the frequency is written without a sign: Cos(w*x) and Sin(w*x) for the roots +-I*w
        IExpr beta = parts[1].isRealResult() ? engine.evaluate(F.Abs(parts[1]))
            : parts[1].isNegativeSigned() ? engine.evaluate(F.Negate(parts[1])) : parts[1];
        for (int j = 0; j < multiplicities[i]; j++) {
          IExpr factor =
              engine.evaluate(F.Times(F.Power(xVar, F.ZZ(j)), F.Exp(F.Times(alpha, xVar))));
          basis.add(engine.evaluate(F.Times(factor, F.Cos(F.Times(beta, xVar)))));
          basis.add(engine.evaluate(F.Times(factor, F.Sin(F.Times(beta, xVar)))));
        }
      } else {
        for (int j = 0; j < multiplicities[i]; j++) {
          basis.add(engine.evaluate(F.Times(F.Power(xVar, F.ZZ(j)), F.Exp(F.Times(root, xVar)))));
        }
      }
    }
    return basis.toArray(new IExpr[0]);
  }

  /**
   * The roots <code>r == +-s</code> of a quadratic factor <code>A*r^2 + C</code> with symbolic
   * coefficients in the order <code>s, -s</code>, so that the first constant goes with the growing
   * exponential <code>E^(s*x)</code>; the roots of a factor with a linear term keep the order
   * <code>(-B - Sqrt(D))/(2*A), (-B + Sqrt(D))/(2*A)</code>.
   */
  private static IAST principalRootFirst(IExpr factor, IAST equations, IExpr r,
      EvalEngine engine) {
    if (equations.argSize() != 2 || !equations.arg1().isEqual() || !equations.arg2().isEqual()) {
      return equations;
    }
    IExpr coefficients = engine.evaluate(F.CoefficientList(factor, r));
    if (coefficients.argSize() != 3 || !coefficients.second().isZero()
        || ((IAST) coefficients).forAll(x -> x.isNumber())) {
      return equations;
    }
    if (equations.arg1().second().isNegativeSigned()
        && !equations.arg2().second().isNegativeSigned()) {
      return F.Or(equations.arg2(), equations.arg1());
    }
    return equations;
  }

  /**
   * The root written as <code>a + b*I</code> when it was given as a power of <code>-1</code>.
   *
   * <p>
   * The roots of <code>r^4 + 4</code> come back as <code>(-1)^(1/4)*Sqrt(2)</code> and its
   * relatives. Those are <code>1+I</code>, <code>-1-I</code>, <code>-1+I</code> and
   * <code>1-I</code>, but the conjugate of one is not recognizably the same number as another in
   * that spelling, so no pair was found and the basis came out as complex exponentials. A root
   * which is already written with its real and imaginary parts apart, or which is real, is returned
   * as it is.
   */
  private static IExpr rectangular(IExpr root, EvalEngine engine) {
    if (root.isFree(x -> x.isPower() && x.base().isMinusOne() && x.exponent().isRational(), true)) {
      return root;
    }
    IExpr expanded = engine.evaluate(F.ComplexExpand(root));
    if (expanded.isPresent()
        && expanded.isFree(x -> x.isAST(S.Re) || x.isAST(S.Im) || x.isAST(S.Arg) || x.isAST(S.Abs)
            || x.isAST(S.ComplexExpand) || (x.isPower() && x.base().isMinusOne()), true)) {
      return expanded;
    }
    return root;
  }

  /**
   * The factors of the characteristic polynomial, each to be solved on its own, when its
   * coefficients are not all numbers; the polynomial itself otherwise.
   *
   * <p>
   * <code>r^4 + 5*w^2*r^2 + 4*w^4</code> is <code>(r^2+w^2)*(r^2+4*w^2)</code> with the roots
   * <code>+-I*w</code> and <code>+-2*I*w</code>. Asked about the whole polynomial, the formula for
   * a quartic answers with <code>Sqrt(-5*w^2-3*Sqrt(w^4))/Sqrt(2)</code>, which is the same number
   * and says nothing about being imaginary. A polynomial with numbers for coefficients is left to
   * <code>Roots</code> as it is, which factors it itself.
   */
  private static IAST symbolicFactors(IExpr characteristic, IExpr r, EvalEngine engine) {
    IExpr coefficients = engine.evaluate(F.CoefficientList(characteristic, r));
    if (!coefficients.isList() || ((IAST) coefficients).forAll(x -> x.isNumber())) {
      return F.list(characteristic);
    }
    IExpr factorList = engine.evaluate(F.FactorList(characteristic));
    if (!factorList.isListOfLists()) {
      return F.list(characteristic);
    }
    IASTAppendable factors = F.ListAlloc(factorList.argSize());
    for (int i = 1; i <= factorList.argSize(); i++) {
      IExpr factor = ((IAST) factorList).get(i).first();
      if (!factor.isFree(r, true)) {
        factors.append(factor);
      }
    }
    return factors.argSize() == 0 ? F.list(characteristic) : factors;
  }

  /**
   * The real and the imaginary part of a root, or <code>null</code> if they are not explicit.
   *
   * <p>
   * A root written with numbers has them outright. One written with symbols - <code>-a+I*b</code>,
   * <code>I*Sqrt(w)</code> - has them once the symbols are read as real numbers, which is how the
   * coefficients of an equation are meant unless something says otherwise: the roots of
   * <code>r^2 + w^2</code> are then the conjugate pair <code>+-I*w</code>, and the solutions are
   * <code>Cos(w*x)</code> and <code>Sin(w*x)</code>. A part which does not come apart that way, the
   * square root of a discriminant with an unknown sign, is not explicit.
   */
  private static IExpr[] realAndImaginaryPart(IExpr root, EvalEngine engine) {
    IExpr imaginary = engine.evaluate(F.Im(root));
    if (imaginary.isFree(S.Im, true) && imaginary.isFree(S.Re, true) && imaginary.isRealResult()) {
      return new IExpr[] {engine.evaluate(F.Re(root)), imaginary};
    }
    if (root.isNumericFunction(true)) {
      return null;
    }
    IExpr[] split = splitAtImaginaryUnit(root, engine);
    if (split != null) {
      return split;
    }
    IExpr real = engine.evaluate(F.ComplexExpand(F.Re(root)));
    imaginary = engine.evaluate(F.ComplexExpand(F.Im(root)));
    if (!isExplicitPart(real) || !isExplicitPart(imaginary)) {
      return null;
    }
    return new IExpr[] {real, imaginary};
  }

  /**
   * The parts <code>{a, b}</code> of a root written as <code>a+I*b</code> with <code>a, b</code>
   * free of <code>I</code>, every symbol and every root of a symbol read as real:
   * <code>{0, Sqrt(w)}</code> for <code>I*Sqrt(w)</code>.
   *
   * @return <code>null</code> if the root isn't linear in <code>I</code> that way
   */
  private static IExpr[] splitAtImaginaryUnit(IExpr root, EvalEngine engine) {
    if (root.isFree(x -> x.isComplex() || x.isComplexNumeric() || x == S.I, true)) {
      return null;
    }
    ISymbol unit = F.Dummy("i");
    IExpr linear = engine.evaluate(F.Expand(F.subst(root, x -> {
      if (x == S.I) {
        return unit;
      }
      if (x.isComplex()) {
        return F.Plus(((IComplex) x).re(), F.Times(((IComplex) x).im(), unit));
      }
      return F.NIL;
    })));
    if (!linear.isPolynomial(F.list(unit))) {
      return null;
    }
    IExpr real = engine.evaluate(F.Coefficient(linear, unit, F.C0));
    IExpr imaginary = engine.evaluate(F.Coefficient(linear, unit, F.C1));
    IExpr rest = engine.evaluate(
        F.Subtract(linear, F.Plus(real, F.Times(imaginary, unit))));
    if (!rest.isZero() || !isExplicitPart(real) || !isExplicitPart(imaginary)
        || !real.isFree(unit) || !imaginary.isFree(unit)) {
      return null;
    }
    return new IExpr[] {real, imaginary};
  }

  private static boolean isExplicitPart(IExpr part) {
    return part.isPresent() && part.isFree(x -> x.isAST(S.Re) || x.isAST(S.Im) || x.isAST(S.Arg)
        || x.isAST(S.Abs) || x.isAST(S.Conjugate) || x.isAST(S.ComplexExpand) || x.isComplex()
        || x.isComplexNumeric(), true);
  }

  /**
   * The index of the complex conjugate of <code>roots.get(index)</code>, or <code>-1</code> if the
   * root is real, if its real and imaginary parts are not explicit, or if no unused partner of the
   * same multiplicity is present.
   */
  private static int conjugatePartner(java.util.List<IExpr> roots, int[] multiplicities,
      boolean[] used, int index, EvalEngine engine) {
    IExpr[] parts = realAndImaginaryPart(roots.get(index), engine);
    if (parts == null || parts[1].isZero()) {
      return -1;
    }
    if (!parts[0].isZero() && !parts[1].isNumericFunction(true)) {
      // A symbolic frequency beside a damping term stays the pair of exponentials
      // E^((-a-I*b)*x) and E^((-a+I*b)*x). The roots +-I*w, and -a+-I, are written
      // with Cos and Sin.
      return -1;
    }
    IExpr conjugate = engine.evaluate(F.Subtract(parts[0], F.Times(F.CI, parts[1])));
    for (int j = 0; j < roots.size(); j++) {
      if (!used[j] && multiplicities[j] == multiplicities[index]
          && isVanishing(engine.evaluate(F.Subtract(roots.get(j), conjugate)), engine)) {
        return j;
      }
    }
    return -1;
  }

  /** How many undetermined coefficients an ansatz may carry. */
  private static final int MAX_UNDETERMINED_COEFFICIENTS = 12;

  /**
   * One shape of forcing term: <code>x^degree * E^(rate*x) * Cos(frequency*x)</code> or the same
   * with <code>Sin</code>, which is what an ansatz is written for. A frequency of zero means the
   * term carries no trigonometric factor, a rate of zero none exponential.
   */
  private static final class ForcingShape {
    final IExpr rate;
    final IExpr frequency;
    int degree;

    ForcingShape(IExpr rate, IExpr frequency, int degree) {
      this.rate = rate;
      this.frequency = frequency;
      this.degree = degree;
    }

    boolean sameFamilyAs(IExpr otherRate, IExpr otherFrequency) {
      return rate.equals(otherRate) && frequency.equals(otherFrequency);
    }
  }

  /**
   * The coefficient <code>c</code> of an argument which is <code>c*x</code>, or {@link F#NIL} if
   * the argument is not a multiple of the variable.
   *
   * <p>
   * A constant term is refused rather than absorbed: <code>Cos(2*x + 1)</code> would need the
   * ansatz to carry the phase as well, and variation of parameters answers it as it stands.
   */
  private static IExpr multipleOfVariable(IExpr argument, IExpr xVar, EvalEngine engine) {
    IExpr coefficient = engine.evaluate(F.Coefficient(argument, xVar));
    if (coefficient.isZero() || !coefficient.isFree(xVar, true)) {
      return F.NIL;
    }
    return engine.evaluate(F.Subtract(argument, F.Times(coefficient, xVar))).isZero() //
        ? coefficient
        : F.NIL;
  }

  /**
   * Reads one term of the forcing function as a shape an ansatz can be written for, and records it
   * among <code>shapes</code>.
   *
   * @return <code>false</code> if the term is not a power of the variable times an exponential
   *         times a sine or cosine, in which case there is no ansatz to write
   */
  /**
   * The forcing function with <code>Sinh</code> and <code>Cosh</code> of the variable written as
   * the exponentials they are made of.
   *
   * <p>
   * Undetermined coefficients reads a forcing term as a power of the variable, an exponential and a
   * cosine or sine. A hyperbolic function is two such terms and not a new kind of one, so
   * <code>Sinh(x)*Cos(x) - Cosh(x)*Sin(x)</code> is four ordinary terms once it is written out;
   * left as it was, it made the method decline and handed the equation to variation of parameters,
   * whose integrals do not close at the fourth order.
   */
  private static IExpr hyperbolicAsExponentials(IExpr forcing, IExpr xVar) {
    IExpr rewritten = forcing.replaceAll(f -> {
      if (f.isAST1() && (f.isSinh() || f.isCosh()) && !f.first().isFree(xVar, true)) {
        IExpr up = F.Exp(f.first());
        IExpr down = F.Exp(F.Negate(f.first()));
        return F.Times(F.C1D2, f.isSinh() ? F.Subtract(up, down) : F.Plus(up, down));
      }
      return F.NIL;
    });
    return rewritten.isPresent() ? rewritten : forcing;
  }

  private static boolean readForcingTerm(IExpr term, IExpr xVar, List<ForcingShape> shapes,
      EvalEngine engine) {
    IExpr rate = F.C0;
    IExpr frequency = F.C0;
    int degree = 0;
    IAST factors = term.isTimes() ? (IAST) term : F.Times(term);
    for (int i = 1; i <= factors.argSize(); i++) {
      IExpr factor = factors.get(i);
      if (factor.isFree(xVar, true)) {
        continue;
      }
      if (factor.equals(xVar)) {
        degree++;
        continue;
      }
      if (factor.isPower()) {
        IExpr base = factor.base();
        IExpr exponent = factor.exponent();
        if (base.equals(xVar)) {
          int power = exponent.toIntDefault();
          if (power < 1 || power > MAX_DERIVATIVE_ORDER) {
            return false;
          }
          degree += power;
          continue;
        }
        if (base == S.E) {
          IExpr newRate = multipleOfVariable(exponent, xVar, engine);
          if (newRate.isNIL() || (!rate.isZero() && !rate.equals(newRate))) {
            return false;
          }
          rate = newRate;
          continue;
        }
        return false;
      }
      if (factor.isAST1() && (factor.isCos() || factor.isSin())) {
        IExpr newFrequency = multipleOfVariable(factor.first(), xVar, engine);
        if (newFrequency.isNIL()) {
          return false;
        }
        // Cos and Sin of the same multiple are one family, and the sign of the multiple does not
        // make a second one: the ansatz for it carries both of them anyway.
        if (newFrequency.isNegative()) {
          newFrequency = engine.evaluate(F.Negate(newFrequency));
        }
        if (!frequency.isZero() && !frequency.equals(newFrequency)) {
          return false;
        }
        frequency = newFrequency;
        continue;
      }
      return false;
    }
    for (ForcingShape shape : shapes) {
      if (shape.sameFamilyAs(rate, frequency)) {
        shape.degree = Math.max(shape.degree, degree);
        return true;
      }
    }
    shapes.add(new ForcingShape(rate, frequency, degree));
    return true;
  }

  /**
   * How often <code>rate + I*frequency</code> is a root of the characteristic polynomial, which is
   * the power of <code>x</code> the ansatz for that shape has to be multiplied by.
   */
  private static int resonance(LinearODEForm lf, IExpr rate, IExpr frequency, EvalEngine engine) {
    IExpr r = F.Dummy("r");
    IASTAppendable polynomial = F.PlusAlloc(lf.order + 1);
    for (int k = 0; k <= lf.order; k++) {
      if (!lf.a[k].isZero()) {
        polynomial.append(F.Times(lf.a[k], F.Power(r, F.ZZ(k))));
      }
    }
    IExpr characteristic = engine.evaluate(polynomial);
    IExpr root = frequency.isZero() //
        ? rate
        : engine.evaluate(F.Plus(rate, F.Times(F.CI, frequency)));
    int multiplicity = 0;
    IExpr derivative = characteristic;
    while (multiplicity <= lf.order) {
      if (!isVanishing(engine.evaluate(F.subst(derivative, r, root)), engine)) {
        return multiplicity;
      }
      multiplicity++;
      // The derivative is evaluated before the root is substituted into it: substituting into an
      // unevaluated D() would replace the variable it differentiates for.
      derivative = engine.evaluate(F.D(derivative, r));
    }
    return -1;
  }

  /**
   * A particular solution of an inhomogeneous linear equation with constant coefficients by
   * undetermined coefficients.
   *
   * <p>
   * The forcing function is read as a sum of terms <code>x^k*E^(a*x)*Cos(b*x)</code>, an ansatz of
   * the same shape is written for each family <code>(a, b)</code> that occurs -- multiplied by
   * <code>x^s</code> where <code>a + I*b</code> is an <code>s</code>-fold root of the
   * characteristic polynomial, which is the case the plain ansatz cannot answer -- and the
   * coefficients come out of the linear system which says that the two sides agree. Replacing the
   * exponential and the two trigonometric functions by symbols of their own is what turns "the two
   * sides agree as functions" into "the coefficients of a polynomial vanish".
   *
   * @return {@link F#NIL} if the forcing function is not of that shape, or if the system it leads
   *         to has no solution, and then variation of parameters is asked instead
   */
  private static IExpr undeterminedCoefficients(LinearODEForm lf, IExpr xVar, DSolveContext ctx) {
    EvalEngine engine = ctx.engine;
    IExpr g = engine.evaluate(F.ExpandAll(hyperbolicAsExponentials(lf.g, xVar)));
    if (g.isZero() || !g.isFree(S.Integrate, true)) {
      return F.NIL;
    }
    IAST terms = g.isPlus() ? (IAST) g : F.Times(g);
    List<ForcingShape> shapes = new ArrayList<>();
    for (int i = 1; i <= terms.argSize(); i++) {
      if (!readForcingTerm(terms.get(i), xVar, shapes, engine)) {
        return F.NIL;
      }
    }

    List<IExpr> unknowns = new ArrayList<>();
    IASTAppendable ansatzTerms = F.PlusAlloc(8);
    IASTAppendable atomRules = F.ListAlloc(3 * shapes.size());
    List<IExpr> atoms = new ArrayList<>();
    atoms.add(xVar);
    for (ForcingShape shape : shapes) {
      int s = resonance(lf, shape.rate, shape.frequency, engine);
      if (s < 0) {
        return F.NIL;
      }
      IExpr exponential = shape.rate.isZero() //
          ? F.C1
          : engine.evaluate(F.Exp(F.Times(shape.rate, xVar)));
      if (!shape.rate.isZero()) {
        IExpr symbol = F.Dummy("exp" + atoms.size());
        atomRules.append(F.Rule(exponential, symbol));
        atoms.add(symbol);
      }
      IExpr cosine = F.NIL;
      IExpr sine = F.NIL;
      if (!shape.frequency.isZero()) {
        cosine = engine.evaluate(F.Cos(F.Times(shape.frequency, xVar)));
        sine = engine.evaluate(F.Sin(F.Times(shape.frequency, xVar)));
        IExpr cosineSymbol = F.Dummy("cos" + atoms.size());
        IExpr sineSymbol = F.Dummy("sin" + atoms.size());
        atomRules.append(F.Rule(cosine, cosineSymbol));
        atomRules.append(F.Rule(sine, sineSymbol));
        atoms.add(cosineSymbol);
        atoms.add(sineSymbol);
      }
      for (int j = 0; j <= shape.degree; j++) {
        IExpr power = F.Power(xVar, F.ZZ(s + j));
        if (shape.frequency.isZero()) {
          appendAnsatzTerm(F.Times(power, exponential), unknowns, ansatzTerms);
        } else {
          appendAnsatzTerm(F.Times(power, exponential, cosine), unknowns, ansatzTerms);
          appendAnsatzTerm(F.Times(power, exponential, sine), unknowns, ansatzTerms);
        }
      }
      if (unknowns.size() > MAX_UNDETERMINED_COEFFICIENTS) {
        return F.NIL;
      }
    }
    if (unknowns.isEmpty()) {
      return F.NIL;
    }

    IExpr ansatz = engine.evaluate(ansatzTerms);
    IASTAppendable residual = F.PlusAlloc(lf.order + 2);
    for (int k = 0; k <= lf.order; k++) {
      if (!lf.a[k].isZero()) {
        IExpr derivative = k == 0 //
            ? ansatz
            : engine.evaluate(F.D(ansatz, F.List(xVar, F.ZZ(k))));
        residual.append(F.Times(lf.a[k], derivative));
      }
    }
    residual.append(F.Negate(g));
    IExpr polynomial = engine.evaluate(F.Expand(F.subst(engine.evaluate(residual), atomRules)));
    if (!polynomial.isFree(x -> x.isCos() || x.isSin() || x.isPower() && x.base() == S.E, true)) {
      // A function which the substitution did not reach means the ansatz does not span what the
      // equation produces, and the coefficients read off below would not be the whole condition.
      return F.NIL;
    }

    IAST equations = coefficientEquations(polynomial, atoms, engine);
    if (equations.isEmpty()) {
      return F.NIL;
    }
    IASTAppendable variables = F.ListAlloc(unknowns.size());
    for (IExpr unknown : unknowns) {
      variables.append(unknown);
    }
    IExpr rules = engine.evaluate(F.SolveDistinct(equations, variables));
    if (!rules.isList() || rules.isEmpty() || !rules.first().isList()) {
      return F.NIL;
    }
    IAST assignment = (IAST) rules.first();
    // The system may be solvable without the ansatz being right, so what it answers is put back.
    // A coefficient which came out as a ratio -- which is what a forcing function with a symbol in
    // it leads to, as 100*Cos(om*t) does -- cancels only once the terms are over one denominator.
    IExpr check = engine.evaluate(F.Expand(F.subst(polynomial, assignment)));
    if (!check.isZero()) {
      check = engine.evaluate(F.Together(check));
      if (!check.isZero()) {
        return F.NIL;
      }
    }
    IExpr particular = engine.evaluate(F.Expand(F.subst(ansatz, assignment)));
    for (IExpr unknown : unknowns) {
      if (!particular.isFree(unknown, true)) {
        return F.NIL;
      }
    }
    return particular;
  }

  /** Adds one member of the ansatz, with an undetermined coefficient of its own. */
  private static void appendAnsatzTerm(IExpr function, List<IExpr> unknowns,
      IASTAppendable ansatzTerms) {
    IExpr unknown = F.Dummy("uc" + (unknowns.size() + 1));
    unknowns.add(unknown);
    ansatzTerms.append(F.Times(unknown, function));
  }

  /**
   * The equations which say that <code>polynomial</code> vanishes identically: its terms are
   * gathered by the monomial they carry in <code>atoms</code>, and each of those coefficients has
   * to be zero.
   */
  private static IAST coefficientEquations(IExpr polynomial, List<IExpr> atoms, EvalEngine engine) {
    IAST plus = polynomial.isPlus() ? (IAST) polynomial : F.Times(polynomial);
    Map<IExpr, IASTAppendable> byMonomial = new LinkedHashMap<>();
    for (int i = 1; i <= plus.argSize(); i++) {
      IExpr term = plus.get(i);
      IAST factors = term.isTimes() ? (IAST) term : F.Times(term);
      IASTAppendable monomial = F.TimesAlloc(factors.argSize());
      IASTAppendable coefficient = F.TimesAlloc(factors.argSize());
      for (int k = 1; k <= factors.argSize(); k++) {
        IExpr factor = factors.get(k);
        boolean carriesAtom = false;
        for (IExpr atom : atoms) {
          if (!factor.isFree(atom, true)) {
            carriesAtom = true;
            break;
          }
        }
        if (carriesAtom) {
          monomial.append(factor);
        } else {
          coefficient.append(factor);
        }
      }
      byMonomial.computeIfAbsent(engine.evaluate(monomial), key -> F.PlusAlloc(4))
          .append(engine.evaluate(coefficient));
    }
    IASTAppendable equations = F.ListAlloc(byMonomial.size());
    for (IASTAppendable coefficient : byMonomial.values()) {
      equations.append(F.Equal(engine.evaluate(coefficient), F.C0));
    }
    return equations;
  }

  /**
   * An inhomogeneous linear equation with variable coefficients, solved through the homogeneous
   * equation beside it.
   *
   * <p>
   * The methods which find the solutions of a linear equation with variable coefficients --
   * Kovacic, the special functions, the changes of variable -- are written for the homogeneous
   * equation and decline a forcing term. But a basis of the homogeneous equation is all variation
   * of parameters needs. <code>t^2*y'' - t*(t+2)*y' + (t+2)*y == 2*t^3</code> has the homogeneous
   * basis <code>{t, t*E^t}</code>, which the cascade finds, and the particular solution
   * <code>-2*t^2 - 2*t</code> follows from it by two elementary integrals; the equation used to be
   * declined because nothing asked for the one and then the other.
   *
   * <p>
   * The basis is read off the general solution as the coefficients of its arbitrary constants, and
   * only a general solution which is exactly a combination of them is used.
   *
   * @return {@link F#NIL} if the homogeneous equation is not solved, or the integrals are not ones
   *         the cascade can use
   */
  private static IExpr solveByVariationOfParameters(LinearODEForm lf, IExpr yFunction, IExpr xVar,
      IExpr C_1, DSolveContext ctx) {
    EvalEngine engine = ctx.engine;
    if (lf.g.isZero() || lf.constantCoefficients || ctx.depth() > MAX_VARIATION_DEPTH) {
      return F.NIL;
    }
    int n = lf.order;
    IASTAppendable homogeneous = F.PlusAlloc(n + 1);
    for (int k = 0; k <= n; k++) {
      if (!lf.a[k].isZero()) {
        IExpr derivative = k == 0 ? yFunction : F.D(yFunction, F.List(xVar, F.ZZ(k)));
        homogeneous.append(F.Times(lf.a[k], derivative));
      }
    }
    // The homogeneous equation is written down here rather than rewritten from anything, so the
    // methods which rewrite an equation once may treat it as the one they were asked about. Several
    // of them -- the normal form which removes the first derivative, above all -- solve it and
    // nothing else does.
    int rewriting = ctx.enterUnrewritten();
    IAST branches;
    try {
      branches =
          solveSubODE(F.Equal(engine.evaluate(homogeneous), F.C0), xVar, yFunction, C_1, ctx);
    } finally {
      ctx.leaveUnrewritten(rewriting);
    }
    if (branches.argSize() != 1) {
      return F.NIL;
    }
    IExpr general = engine.evaluate(F.Expand(branches.arg1()));
    IASTAppendable constants = F.ListAlloc();
    DSolveUtil.extractCVars(general, constants);
    if (constants.argSize() != n) {
      return F.NIL;
    }
    IExpr[] basis = new IExpr[n];
    IASTAppendable recombined = F.PlusAlloc(n);
    for (int i = 0; i < n; i++) {
      IExpr constant = constants.get(i + 1);
      IExpr member = engine.evaluate(F.Coefficient(general, constant, F.C1));
      if (member.isZero() || !member.isFree(x -> x.isAST(S.C, 2), true)) {
        return F.NIL;
      }
      basis[i] = member;
      recombined.append(F.Times(constant, member));
    }
    if (!isVanishing(engine.evaluate(F.Subtract(general, recombined)), engine)) {
      // Something in the general solution is not a multiple of a constant, so this is not the
      // basis it looks like.
      return F.NIL;
    }
    IExpr particular = variationOfParameters(basis, lf, xVar, ctx);
    if (particular.isNIL() || !DSolveContext.isUsable(particular)) {
      // The integrals of variation of parameters don't close, but the equation may still have a
      // rational solution: x^2*y''+x*y'+(x^2-1)*y == x is solved by 1/x.
      particular = rationalParticularSolution(lf, xVar, engine);
      if (particular.isNIL()) {
        return F.NIL;
      }
    }
    return engine.evaluate(F.Plus(general, particular));
  }

  /** The number of unknown coefficients the rational particular solution is searched with. */
  private static final int MAX_RATIONAL_PARTICULAR_UNKNOWNS = 16;

  /**
   * A rational particular solution <code>N(x)/D(x)</code> of a linear equation whose coefficients
   * are polynomials and whose forcing is a rational function. A pole of a rational solution can
   * only be at a zero of the leading coefficient or at a pole of the forcing, so <code>D</code> is
   * a power of the square-free product of those factors, and <code>N</code> a polynomial whose
   * coefficients solve the linear equations the substitution leaves.
   *
   * <p>
   * The bounds: a pole of the forcing of order <code>r</code> needs at most order <code>r+n</code>
   * in the solution's denominator, and <code>L(x^d)</code> has degree <code>d+delta</code> with
   * <code>delta == Max(Exponent(a(k),x)-k)</code>, so the polynomial part has degree
   * <code>deg(forcing)-delta</code>, plus <code>n</code> for the degrees where the leading terms
   * cancel.
   *
   * @return {@link F#NIL} if no such solution of the searched degrees exists
   */
  private static IExpr rationalParticularSolution(LinearODEForm lf, IExpr xVar, EvalEngine engine) {
    final int n = lf.order;
    IAST variables = F.list(xVar);
    for (int k = 0; k <= n; k++) {
      if (!lf.a[k].isPolynomial(variables)) {
        return F.NIL;
      }
    }
    IExpr forcing = engine.evaluate(F.Together(lf.g));
    IExpr forcingNumerator = engine.evaluate(F.Numerator(forcing));
    IExpr forcingDenominator = engine.evaluate(F.Denominator(forcing));
    if (!forcingNumerator.isPolynomial(variables) || !forcingDenominator.isPolynomial(variables)) {
      return F.NIL;
    }
    IExpr poles = engine.evaluate(F.Times(lf.a[n], forcingDenominator));
    IExpr squareFree =
        engine.evaluate(F.Cancel(F.Divide(poles, F.PolynomialGCD(poles, F.D(poles, xVar)))));
    int poleDegree =
        squareFree.isFree(xVar) ? 0 : engine.evaluate(F.Exponent(squareFree, xVar)).toIntDefault();
    int forcingDegree = engine.evaluate(F.Exponent(forcingNumerator, xVar)).toIntDefault();
    int forcingPoleDegree = forcingDenominator.isFree(xVar) ? 0
        : engine.evaluate(F.Exponent(forcingDenominator, xVar)).toIntDefault();
    if (poleDegree < 0 || forcingDegree < 0 || forcingPoleDegree < 0) {
      return F.NIL;
    }
    int delta = Integer.MIN_VALUE;
    for (int k = 0; k <= n; k++) {
      if (!lf.a[k].isZero()) {
        int degree =
            lf.a[k].isFree(xVar) ? 0 : engine.evaluate(F.Exponent(lf.a[k], xVar)).toIntDefault();
        if (degree < 0) {
          return F.NIL;
        }
        delta = Math.max(delta, degree - k);
      }
    }
    int poleOrder = forcingPoleDegree + n;
    IExpr denominator =
        poleDegree == 0 ? F.C1 : engine.evaluate(F.Power(squareFree, F.ZZ(poleOrder)));
    int numeratorDegree = (poleDegree == 0 ? 0 : poleDegree * poleOrder)
        + Math.max(0, forcingDegree - forcingPoleDegree - delta) + n;
    if (numeratorDegree + 1 > MAX_RATIONAL_PARTICULAR_UNKNOWNS) {
      return F.NIL;
    }
    IASTAppendable unknowns = F.ListAlloc(numeratorDegree + 1);
    IASTAppendable numerator = F.PlusAlloc(numeratorDegree + 1);
    for (int i = 0; i <= numeratorDegree; i++) {
      IExpr unknown = F.Dummy("r" + i);
      unknowns.append(unknown);
      numerator.append(F.Times(unknown, F.Power(xVar, F.ZZ(i))));
    }
    IExpr candidate = F.Divide(numerator, denominator);
    IASTAppendable residual = F.PlusAlloc(n + 2);
    for (int k = 0; k <= n; k++) {
      if (!lf.a[k].isZero()) {
        residual
            .append(F.Times(lf.a[k], k == 0 ? candidate : F.D(candidate, F.List(xVar, F.ZZ(k)))));
      }
    }
    residual.append(F.Negate(lf.g));
    IExpr residualNumerator = engine.evaluate(F.Expand(F.Numerator(F.Together(residual))));
    IExpr equations = engine.evaluate(F.CoefficientList(residualNumerator, xVar));
    if (!equations.isList()) {
      return F.NIL;
    }
    IASTAppendable system = F.ListAlloc(equations.argSize());
    for (int i = 1; i <= equations.argSize(); i++) {
      system.append(F.Equal(((IAST) equations).get(i), F.C0));
    }
    IExpr solutions = engine.evaluate(F.SolveDistinct(system, unknowns));
    if (!solutions.isListOfLists() || solutions.argSize() == 0) {
      return F.NIL;
    }
    // unknowns which the equations leave free belong to a rational solution of the homogeneous
    // equation, which the general solution already contains
    IExpr particular = engine.evaluate(F.ReplaceAll(candidate, solutions.first()));
    IASTAppendable zeros = F.ListAlloc(unknowns.argSize());
    for (int i = 1; i <= unknowns.argSize(); i++) {
      zeros.append(F.Rule(unknowns.get(i), F.C0));
    }
    final IExpr result = engine.evaluate(F.Together(F.ReplaceAll(particular, zeros)));
    if (result.isZero() || unknowns.exists(unknown -> !result.isFree(unknown))) {
      return F.NIL;
    }
    particular = result;
    IASTAppendable check = F.PlusAlloc(n + 2);
    for (int k = 0; k <= n; k++) {
      if (!lf.a[k].isZero()) {
        check
            .append(F.Times(lf.a[k], k == 0 ? particular : F.D(particular, F.List(xVar, F.ZZ(k)))));
      }
    }
    check.append(F.Negate(lf.g));
    if (!isVanishing(engine.evaluate(F.Together(check)), engine)) {
      return F.NIL;
    }
    return particular;
  }

  /**
   * A particular solution of an inhomogeneous linear equation by variation of parameters:
   * <code>y_p == Sum(y_i*Integrate(W_i/W, x))</code>, where <code>W</code> is the determinant of
   * the fundamental matrix and <code>W_i</code> that determinant with its i-th column replaced by
   * the forcing function.
   *
   * @return {@link F#NIL} if one of the integrals is not one the caller can go on working with
   */
  private static IExpr variationOfParameters(IExpr[] basis, LinearODEForm lf, IExpr xVar,
      DSolveContext ctx) {
    EvalEngine engine = ctx.engine;
    int n = basis.length;
    IExpr[][] derivatives = new IExpr[n][n];
    for (int row = 0; row < n; row++) {
      for (int column = 0; column < n; column++) {
        derivatives[row][column] = row == 0 //
            ? basis[column]
            : engine.evaluate(F.D(basis[column], F.List(xVar, F.ZZ(row))));
      }
    }
    IASTAppendable fundamental = F.ListAlloc(n);
    for (int i = 0; i < n; i++) {
      fundamental.append(basis[i]);
    }
    IExpr wronskian = engine.evaluate(F.Simplify(S.Wronskian.of(engine, fundamental, xVar)));
    if (wronskian.isZero() || !wronskian.isFree(S.Wronskian, true)) {
      // A vanishing determinant means the basis is not one, so there is nothing to vary.
      return F.NIL;
    }
    IExpr forcing = engine.evaluate(F.Divide(lf.g, lf.a[n]));
    IASTAppendable particular = F.PlusAlloc(n);
    for (int i = 0; i < n; i++) {
      IExpr replaced = engine.evaluate(F.Det(matrix(derivatives, i, forcing)));
      IExpr integrand = engine.evaluate(F.Simplify(F.Divide(replaced, wronskian)));
      IExpr integral = ctx.integrate(integrand, xVar);
      if (integral.isNIL()) {
        // Simplify expands a square in the denominator: x*E^x/(1+E^x)^2 integrates, and
        // x*E^x/(1+2*E^x+E^(2*x)) does not
        IExpr factored = engine.evaluate(F.Factor(F.Together(integrand)));
        if (factored.isPresent() && !factored.equals(integrand)
            && hasRepeatedFactor(engine.evaluate(F.Denominator(factored)), xVar)) {
          integral = ctx.integrate(factored, xVar);
        }
      }
      if (integral.isNIL() && ctx.allowsInertIntegrals()) {
        // Cos(x)*Sin(x) as Sin(2*x)/2
        IExpr reduced = engine.evaluate(F.TrigReduce(integrand));
        // a few leaves more for the factor 1/2 and the double angle
        integral = inertIntegral(
            reduced.leafCount() <= integrand.leafCount() + 4 ? reduced : integrand, xVar, xVar,
            i + 1);
      }
      if (integral.isNIL()) {
        return F.NIL;
      }
      particular.append(F.Times(basis[i], integral));
    }
    // Variation of parameters produces the particular solution in whatever form the integrals came
    // out in. Reducing the products of trigonometric functions makes the terms which are multiples
    // of a solution of the homogeneous equation recognizable, so that the arbitrary constants can
    // absorb them instead of the answer carrying them along.
    IExpr result = engine.evaluate(F.Expand(particular));
    // a Casoratian of the basis, like Pi/2*(J1*Y0-J0*Y1) == 1/x for Bessel functions, collapses
    IExpr identities = SpecialFunctionIdentities.simplify(result, engine);
    if (identities.isPresent() && identities.leafCount() < result.leafCount()) {
      result = identities;
    }
    IExpr reduced = engine.evaluate(F.Expand(F.TrigReduce(result)));
    return reduced.isPresent() && reduced.leafCount() <= result.leafCount() ? reduced : result;
  }

  /**
   * Whether a factored denominator has a factor depending on <code>xVar</code> to an integer power
   * above 1. Only then is the factored integrand worth a second integration: a failed integral is
   * often slow to fail, and failing twice doubled the time of some equations.
   */
  private static boolean hasRepeatedFactor(IExpr denominator, IExpr xVar) {
    IAST factors = denominator.isTimes() ? (IAST) denominator : F.Times(denominator);
    for (IExpr factor : factors) {
      if (factor.isPower() && !factor.base().isFree(xVar) && factor.exponent().isInteger()
          && factor.exponent().toIntDefault() > 1) {
        return true;
      }
    }
    return false;
  }

  /**
   * The matrix of the given rows, with column <code>replaceColumn</code> replaced by the vector
   * <code>(0, ..., 0, forcing)</code> when that column index is not negative.
   */
  private static IAST matrix(IExpr[][] rows, int replaceColumn, IExpr forcing) {
    int n = rows.length;
    IASTAppendable result = F.ListAlloc(n);
    for (int row = 0; row < n; row++) {
      IASTAppendable rowAST = F.ListAlloc(n);
      for (int column = 0; column < n; column++) {
        if (column == replaceColumn) {
          rowAST.append(row == n - 1 ? forcing : F.C0);
        } else {
          rowAST.append(rows[row][column]);
        }
      }
      result.append(rowAST);
    }
    return result;
  }

  /**
   * Test if the inexact remainder <code>rest</code> of a division by <code>r - root</code> is a
   * rounding error: it is below <code>1.0e-9</code> times the sum of the absolute values of the
   * terms of the divided <code>polynomial</code> at <code>root</code>. The roots of a polynomial
   * with machine number coefficients are approximations, so the remainder of their linear factor
   * is rarely exactly zero.
   */
  private static boolean isRoundingResidual(IExpr rest, IExpr polynomial, IExpr root, IExpr r,
      EvalEngine engine) {
    if (!rest.isNumber() || !rest.isInexactNumber()) {
      return false;
    }
    double bound = 0.0;
    IAST terms = polynomial.isPlus() ? (IAST) polynomial : F.list(polynomial);
    for (IExpr term : terms) {
      bound += engine.evalQuiet(F.Abs(F.subst(term, r, root))).evalfNaN();
    }
    double residual = engine.evalQuiet(F.Abs(rest)).evalfNaN();
    return Double.isFinite(bound) && Double.isFinite(residual)
        && residual <= ROUNDING_RESIDUAL * Math.max(bound, Double.MIN_NORMAL);
  }

  /** The relative size of a remainder which {@link #isRoundingResidual} takes for a rounding error. */
  private static final double ROUNDING_RESIDUAL = 1.0e-9;

  /** Whether the expression is zero, allowing for a form which needs simplification first. */
  static boolean isVanishing(IExpr expr, EvalEngine engine) {
    if (expr.isZero()) {
      return true;
    }
    if (expr.isNumber()) {
      return false;
    }
    return engine.evaluate(F.Simplify(expr)).isZero();
  }

  /**
   * Solves an equation which is not linear in its highest derivative by solving for that derivative
   * algebraically first, and then solving each of the resulting equations.
   *
   * <p>
   * This is what lets <code>y'(x) + x*y'(x)^2 == 1</code> be solved: reading a coefficient of
   * <code>y'(x)</code> off it produces the wrong answer <code>x + C(1)</code>, while solving the
   * quadratic for <code>y'(x)</code> gives two equations which are plain quadratures.
   *
   * <p>
   * An equation of the first order is also solved where the roots contain the unknown function:
   * <code>y'(x)^2 + y(x)^2 == 1</code> is <code>y'(x) == Sqrt(1-y(x)^2)</code> or its negative,
   * both separable. There every root has to be answered, because each is a family of its own and
   * leaving one out would pass a part of the solution off as the whole.
   *
   * @return {@link F#NIL} if the equation is linear in the highest derivative, if solving for it
   *         fails, or if none of the resulting equations can be solved
   */
  static IExpr solveForHighestDerivative(IExpr lhs, IExpr yFunction, IExpr xVar, int n, IExpr c_n,
      DSolveContext ctx) {
    EvalEngine engine = ctx.engine;
    if (n < 1) {
      return F.NIL;
    }
    IExpr highest = engine.evaluate(F.D(yFunction, F.List(xVar, F.ZZ(n))));
    IExpr dummy = F.Dummy("d");
    IAST extracted = highestDerivativeRoots(lhs, highest, dummy, engine);
    if (extracted.argSize() == 0) {
      return F.NIL;
    }
    if (n == 1 && !extracted.isFree(yFunction.head(), true)) {
      return solveForFirstDerivative(extracted, highest, dummy, yFunction, xVar, c_n, ctx);
    }
    IASTAppendable roots = F.ListAlloc(extracted.argSize());
    for (int i = 1; i <= extracted.argSize(); i++) {
      IExpr value = extracted.get(i);
      if (!value.isFree(dummy, true) || !value.isFree(yFunction.head(), true)) {
        continue;
      }
      IExpr reduced = F.Equal(F.Subtract(highest, value), F.C0);
      IExpr solved = solveSingleODE(reduced, xVar, F.list(yFunction), c_n, ctx);
      if (solved.isPresent()) {
        if (solved.isList()) {
          roots.appendArgs((IAST) solved);
        } else {
          roots.append(solved);
        }
      }
    }
    if (roots.argSize() == 0) {
      return F.NIL;
    }
    return roots.argSize() == 1 ? roots.arg1() : roots;
  }

  /**
   * What the highest derivative is equal to, for an equation which is not of the first degree in
   * it. Empty for one which is, and where <code>Solve</code> does not answer.
   *
   * @param highest the highest derivative
   * @param dummy the symbol a root still containing the derivative is written with
   */
  private static IAST highestDerivativeRoots(IExpr lhs, IExpr highest, IExpr dummy,
      EvalEngine engine) {
    IExpr substituted = engine.evaluate(F.ExpandAll(F.subst(lhs, highest, dummy)));
    IExpr linearPart = engine.evaluate(
        F.ExpandAll(F.Subtract(substituted, F.Plus(F.Coefficient(substituted, dummy, F.C0),
            F.Times(F.Coefficient(substituted, dummy, F.C1), dummy)))));
    if (linearPart.isZero()) {
      // Linear in the highest derivative, so the ordinary solvers already had their chance.
      return F.CEmptyList;
    }
    IExpr solutions = engine.evaluate(F.SolveDistinct(F.Equal(substituted, F.C0), F.List(dummy)));
    return DSolveUtil.extractSolveResults(solutions);
  }

  /** Whether a root <code>y'(x) == f(x, y)</code> is one a method here could do anything with. */
  private static boolean isDerivativeRoot(IExpr value, IExpr dummy) {
    return value.isFree(dummy, true) && value.leafCount() <= MAX_DERIVATIVE_ROOT_LEAVES
        && value.isFree(x -> x.isAST(S.Root) || x.isAST(S.InverseFunction), true);
  }

  /**
   * The first integrals of every equation <code>y'(x) == root</code> of an equation which is not of
   * the first degree in <code>y'(x)</code>, each left for <code>Solve</code>, or {@link F#NIL} if
   * one of the roots has none.
   *
   * <p>
   * <code>x == y(x) - y'(x)^3</code> has three roots and none of them an explicit solution; the
   * answer is the list of the three relations. Where every relation inverts, the answer is the
   * explicit branches, checked against the equation like any other. A mixture is declined: a list
   * which is half relations and half rules is not something <code>DSolve</code> returns, and
   * leaving out either half would pass a part of the solution off as the whole.
   */
  private static IExpr derivativeRootRelations(IAST listOfEquations, IExpr arg2, IExpr xVar,
      IAST uFunction1Arg, IExpr c_n, IAST boundaryConditions, EvalEngine engine) {
    IExpr equation = listOfEquations.arg1();
    IExpr lhs = equation.isEqual() ? F.Subtract(equation.first(), equation.second()) : equation;
    lhs = engine.evaluate(F.ExpandAll(lhs));
    IExpr derivative = engine.evaluate(F.D(uFunction1Arg, xVar));
    IExpr dummy = F.Dummy("d");
    IAST derivativeRoots = highestDerivativeRoots(lhs, derivative, dummy, engine);
    if (derivativeRoots.argSize() < 2 || derivativeRoots.argSize() > MAX_DERIVATIVE_ROOTS) {
      return F.NIL;
    }
    IASTAppendable relations = F.ListAlloc(derivativeRoots.argSize());
    IASTAppendable bodies = F.ListAlloc(derivativeRoots.argSize());
    for (int i = 1; i <= derivativeRoots.argSize(); i++) {
      IExpr value = derivativeRoots.get(i);
      if (!isDerivativeRoot(value, dummy)) {
        return F.NIL;
      }
      IExpr relation = implicitSolution(F.Equal(F.Subtract(derivative, value), F.C0), xVar,
          uFunction1Arg, c_n, boundaryConditions, engine);
      if (relation.isNIL()) {
        return F.NIL;
      }
      IExpr solved = engine.evaluate(F.SolveDistinct(relation, uFunction1Arg));
      if (solved.isAST(S.Solve)) {
        relations.append(solved);
        continue;
      }
      if (!solved.isListOfLists()) {
        return F.NIL;
      }
      for (int j = 1; j <= solved.argSize(); j++) {
        IAST rules = (IAST) ((IAST) solved).get(j);
        if (!rules.isList1() || !rules.arg1().isRuleAST()
            || !rules.arg1().first().equals(uFunction1Arg)) {
          return F.NIL;
        }
        bodies.append(rules.arg1().second());
      }
    }
    if (bodies.argSize() == 0) {
      return relations;
    }
    if (relations.argSize() > 0) {
      return F.NIL;
    }
    IASTAppendable verified = acceptBranches(bodies, listOfEquations, uFunction1Arg, arg2, xVar,
        boundaryConditions, c_n, false, new boolean[1], engine);
    return verified.argSize() == bodies.argSize() ? verified : F.NIL;
  }

  /** How many roots <code>y'(x) == f(x, y)</code> of an equation are worth following. */
  private static final int MAX_DERIVATIVE_ROOTS = 4;

  /** How big one of those roots may be; the roots of a cubic are beyond every method here. */
  private static final int MAX_DERIVATIVE_ROOT_LEAVES = 60;

  /**
   * The solutions of every equation <code>y'(x) == root</code>, or {@link F#NIL} if one of the
   * roots is not answered.
   */
  private static IExpr solveForFirstDerivative(IAST derivativeRoots, IExpr derivative, IExpr dummy,
      IExpr yFunction, IExpr xVar, IExpr c_n, DSolveContext ctx) {
    EvalEngine engine = ctx.engine;
    if (derivativeRoots.argSize() > MAX_DERIVATIVE_ROOTS) {
      return F.NIL;
    }
    IASTAppendable roots = F.ListAlloc(derivativeRoots.argSize());
    int firstConstant = engine.getConstantCounter();
    int lastConstant = firstConstant;
    try {
      for (int i = 1; i <= derivativeRoots.argSize(); i++) {
        IExpr value = derivativeRoots.get(i);
        if (!isDerivativeRoot(value, dummy) || ctx.expired()) {
          return F.NIL;
        }
        // The roots are alternatives, so each names its constant from the same place.
        engine.setConstantCounter(firstConstant);
        IAST branches =
            solveSubODE(F.Equal(F.Subtract(derivative, value), F.C0), xVar, yFunction, c_n, ctx);
        lastConstant = Math.max(lastConstant, engine.getConstantCounter());
        if (branches.argSize() == 0) {
          return F.NIL;
        }
        for (int j = 1; j <= branches.argSize(); j++) {
          if (!roots.contains(branches.get(j))) {
            roots.append(branches.get(j));
          }
        }
      }
    } finally {
      engine.setConstantCounter(lastConstant);
    }
    return roots.argSize() == 1 ? roots.arg1() : roots;
  }

  /**
   * Determines the constant of the first integral <code>y' == v(y)</code> from the initial
   * conditions <code>y(x0)</code> and <code>y'(x0)</code>, if the context carries both of them.
   *
   * @param vSol the first integral, an expression in <code>yDummy</code> containing
   *        <code>c_n</code>
   * @return the first integral with <code>c_n</code> replaced, the unchanged first integral when
   *         the conditions do not determine it, or {@link F#NIL} when they contradict this branch
   */
  private static IExpr fitFirstIntegral(IExpr vSol, IExpr yDummy, IExpr head, IExpr xVar, IExpr c_n,
      DSolveContext ctx) {
    EvalEngine engine = ctx.engine;
    if (ctx.conditions.argSize() < 2 || vSol.isFree(c_n, true)) {
      return vSol;
    }
    IExpr point = conditionPoint(ctx.conditions, head, xVar, engine);
    if (point.isNIL()) {
      return vSol;
    }
    IExpr value = conditionValue(ctx.conditions, head, 0, point, engine);
    IExpr slope = conditionValue(ctx.conditions, head, 1, point, engine);
    if (value.isNIL() || slope.isNIL()) {
      return vSol;
    }
    IExpr atPoint = engine.evaluate(F.subst(vSol, yDummy, value));
    IExpr solved = engine.evaluate(F.SolveDistinct(F.Equal(atPoint, slope), F.List(c_n)));
    IAST extracted = DSolveUtil.extractSolveResults(solved);
    if (extracted.argSize() == 0) {
      // This branch of the first integral cannot meet the condition; another one may.
      return solved.isEmptyList() ? F.NIL : vSol;
    }
    IExpr fitted = engine.evaluate(F.subst(vSol, c_n, extracted.arg1()));
    // With the constant known the radical usually collapses, e.g. Sqrt(y^4) to y^2, and only then
    // is the remaining integration an elementary one.
    IExpr expanded = engine.evaluate(F.PowerExpand(fitted));
    return expanded.isPresent() && expanded.leafCount() <= fitted.leafCount() ? expanded : fitted;
  }

  /** The point the conditions are given at, or {@link F#NIL} if they do not agree on one. */
  private static IExpr conditionPoint(IAST conditions, IExpr head, IExpr xVar, EvalEngine engine) {
    IExpr point = F.NIL;
    for (int i = 1; i <= conditions.argSize(); i++) {
      IExpr found = applicationPoint(conditions.get(i), head, xVar);
      if (found.isPresent()) {
        if (point.isPresent() && !point.equals(found)) {
          return F.NIL;
        }
        point = found;
      }
    }
    return point;
  }

  /** The argument the unknown function is applied to inside a condition. */
  private static IExpr applicationPoint(IExpr expr, IExpr head, IExpr xVar) {
    if (!expr.isAST()) {
      return F.NIL;
    }
    IAST[] derivative = expr.isDerivativeAST1();
    if (derivative != null && derivative[2] != null && derivative[1].isAST1()
        && derivative[1].arg1().equals(head) && derivative[2].isAST1()) {
      return derivative[2].first().isFree(xVar) ? derivative[2].first() : F.NIL;
    }
    if (expr.isAST1() && expr.head().equals(head) && expr.first().isFree(xVar)) {
      return expr.first();
    }
    IAST ast = (IAST) expr;
    for (int i = 0; i < ast.size(); i++) {
      IExpr found = applicationPoint(ast.get(i), head, xVar);
      if (found.isPresent()) {
        return found;
      }
    }
    return F.NIL;
  }

  /**
   * The value the conditions prescribe for the <code>order</code>-th derivative at
   * <code>point</code>, or {@link F#NIL} if none of them does.
   */
  private static IExpr conditionValue(IAST conditions, IExpr head, int order, IExpr point,
      EvalEngine engine) {
    if (!head.isSymbol()) {
      return F.NIL;
    }
    IExpr term = org.matheclipse.core.eval.util.ODEUtils
        .derivative((org.matheclipse.core.interfaces.ISymbol) head, order, point);
    for (int i = 1; i <= conditions.argSize(); i++) {
      IExpr condition = conditions.get(i);
      if (condition.isFree(term, true)) {
        continue;
      }
      IExpr solved = engine.evaluate(F.SolveDistinct(F.Equal(condition, F.C0), F.List(term)));
      IAST extracted = DSolveUtil.extractSolveResults(solved);
      if (extracted.argSize() == 1 && extracted.arg1().isFree(term, true)) {
        return extracted.arg1();
      }
    }
    return F.NIL;
  }

  /**
   * The substitution of one sample point: <code>x</code> and <code>y</code> by the fractions
   * <code>sample[0]/sample[1]</code> and <code>sample[2]/sample[3]</code>, and every other
   * parameter by a value which changes with the sample index <code>s</code>.
   */
  private static IAST sampleRules(IExpr x, IExpr y, int[] sample, IAST parameters, int s) {
    IASTAppendable rules = F.ListAlloc(2 + parameters.argSize());
    rules.append(F.Rule(x, F.QQ(sample[0], sample[1])));
    rules.append(F.Rule(y, F.QQ(sample[2], sample[3])));
    for (int p = 1; p <= parameters.argSize(); p++) {
      IExpr parameter = parameters.get(p);
      if (!parameter.equals(x) && !parameter.equals(y)) {
        rules.append(F.Rule(parameter, F.QQ(2L * p + 3 + s, 4L * p + 7)));
      }
    }
    return rules;
  }
}
