package org.matheclipse.core.integrate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.builtin.AssumptionFunctions;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Definite integrals of piecewise defined integrands: <code>Piecewise, UnitStep, HeavisideTheta,
 * Abs, RealAbs, Sign, RealSign, Max, Min</code> (and <code>Boole</code> next to one of them).
 *
 * <p>
 * The interval <code>(lower, upper)</code> is split at the break points of these functions - the
 * real zeros and poles of their arguments, of the differences of the arguments of
 * <code>Max, Min</code> and of the two sides of the comparisons in the conditions of
 * <code>Piecewise, Boole</code>. On every sub-interval each of these functions is replaced by its
 * active branch, which is decided at the midpoint: <code>Abs(u)</code> becomes <code>u</code> or
 * <code>-u</code>, <code>UnitStep(u)</code> becomes <code>1</code> or <code>0</code>, a
 * <code>Piecewise</code> its active piece. The pieces are integrated with <code>Integrate</code>
 * and summed:
 *
 * <pre>
 * Integrate(Abs(x)*Cos(3*x), {x,-Pi,Pi})
 *   == Integrate(-x*Cos(3*x), {x,-Pi,0}) + Integrate(x*Cos(3*x), {x,0,Pi}) == -4/9
 * </pre>
 *
 * <p>
 * The limits have to be numeric, possibly infinite. One break point <code>p</code> may be
 * symbolic, if it's linear in a single parameter <code>a</code> and comes from an argument which
 * is linear in <code>x</code>. Then the integral is computed for every position of <code>p</code>
 * relative to the numeric break points and the values are combined with <code>UnitStep</code>
 * like WMA does:
 *
 * <pre>
 * Integrate(UnitStep(x-a)*x, {x,0,1}) == 1/2*UnitStep(1-a)*(1-a^2+a^2*UnitStep(-a))
 * </pre>
 *
 * If the assumptions decide the position of <code>p</code>, only that case is returned. Several
 * symbolic break points are left to the other methods.
 */
public final class PiecewiseIntegration {

  /** More break points than this are left to the other methods. */
  private static final int MAX_BREAK_POINTS = 64;

  /** Two break points closer than this (relative) are the same point. */
  private static final double EPSILON = 1.0e-12;

  /**
   * The result of {@link #integrate(IExpr, IExpr, IExpr, IExpr, EvalEngine)} if a piece of the
   * integral doesn't converge. Compared by identity.
   */
  public static final IExpr DIVERGENT = F.stringx("Integrate::idiv");

  /** The symbolic break point found while collecting the break points. */
  private static final class SymbolicPoint {
    /** The break point, linear in {@link #parameter}. */
    IExpr point = F.NIL;
    IExpr parameter = F.NIL;
  }

  private PiecewiseIntegration() {}

  /**
   * The box, triangle, ramp and clipping functions of <code>x</code> written with
   * <code>UnitStep, Abs, Max, Min</code>, else {@link F#NIL}.
   */
  @org.matheclipse.core.annotation.AllowNIL
  private static IExpr boxForm(IExpr e, IExpr x) {
    if (!e.isAST() || e.argSize() < 1 || ((IAST) e).arg1().isFree(x, true)) {
      return F.NIL;
    }
    IAST ast = (IAST) e;
    IExpr u = ast.arg1();
    if (ast.argSize() == 1) {
      if (ast.isAST(S.UnitBox) || ast.isAST(S.HeavisidePi)) {
        // 1 inside of (-1/2, 1/2)
        return F.Times(F.UnitStep(F.Plus(F.C1D2, u)), F.UnitStep(F.Subtract(F.C1D2, u)));
      }
      if (ast.isAST(S.UnitTriangle) || ast.isAST(S.HeavisideLambda)) {
        return F.Max(F.C0, F.Subtract(F.C1, F.Abs(u)));
      }
      if (ast.isAST(S.Ramp)) {
        return F.Max(F.C0, u);
      }
      if (ast.isAST(S.Clip)) {
        return F.Max(F.CN1, F.Min(F.C1, u));
      }
    } else if (ast.isAST(S.Clip, 3) && ast.arg2().isList2()) {
      IAST bounds = (IAST) ast.arg2();
      return F.Max(bounds.arg1(), F.Min(bounds.arg2(), u));
    } else if (ast.isAST(S.Clip, 4) && ast.arg2().isList2() && ast.arg3().isList2()) {
      // the values of the third argument outside of the bounds
      IAST bounds = (IAST) ast.arg2();
      return F.Piecewise(F.list(F.list(ast.arg3().first(), F.Less(u, bounds.arg1())),
          F.list(ast.arg3().second(), F.Greater(u, bounds.arg2()))), u);
    }
    return F.NIL;
  }

  /**
   * <code>Integrate(f, {x, lower, upper})</code> for a piecewise defined <code>f</code>.
   *
   * @return {@link F#NIL} if <code>f</code> isn't piecewise defined in <code>x</code>, a limit
   *         isn't numeric, the break points can't be determined or one of the pieces can't be
   *         integrated; {@link #DIVERGENT} if a piece doesn't converge
   */
  public static IExpr integrate(IExpr f, IExpr x, IExpr lower, IExpr upper, EvalEngine engine) {
    if (!x.isSymbol()) {
      return F.NIL;
    }
    if (f.has(e -> boxForm(e, x).isPresent(), true)) {
      f = engine.evaluate(F.subst(f, e -> boxForm(e, x)));
    }
    if (f.has(e -> isIfIn(e, x), true)) {
      // If(c, a, b) with a condition on x is the piecewise function Piecewise({{a, c}}, b)
      f = engine.evaluate(ifToPiecewise(f, x));
    }
    if (f.has(e -> isPeriodicStep(e, x), true)) {
      // Mod(u, m) is u-m*Floor(u/m)
      f = engine.evaluate(F.subst(f, e -> {
        if (!isPeriodicStep(e, x)) {
          return F.NIL;
        }
        IExpr floor = F.Floor(F.Divide(e.first(), e.second()));
        return e.head() == S.Mod ? F.Subtract(e.first(), F.Times(e.second(), floor)) : floor;
      }));
    }
    if (!isPiecewiseIn(f, x)) {
      return F.NIL;
    }
    try {
      final double low = limitValue(lower);
      final double up = limitValue(upper);
      if (Double.isNaN(low) || Double.isNaN(up)) {
        final IExpr decided = betweenDecidedLimits(f, x, lower, upper, engine);
        return decided.isPresent() ? decided
            : withNumericLimits(f, x, lower, upper, engine);
      }
      if (low == up) {
        return F.NIL;
      }
      if (low > up) {
        // Integrate(f, {x, b, a}) == -Integrate(f, {x, a, b})
        IExpr reversed = integrate(f, x, upper, lower, engine);
        return reversed.isPresent() && reversed != DIVERGENT
            ? engine.evaluate(F.Negate(reversed))
            : reversed;
      }
      TreeMap<Double, IExpr> points = new TreeMap<Double, IExpr>();
      points.put(low, lower);
      points.put(up, upper);
      SymbolicPoint symbolic = new SymbolicPoint();
      if (!collectBreakPoints(f, x, lower, upper, low, up, points, symbolic, engine)) {
        return Double.isInfinite(low) && Double.isInfinite(up) ? shifted(f, x, engine) : F.NIL;
      }
      List<IExpr> nodes = new ArrayList<IExpr>(points.values());
      if (symbolic.point.isNIL()) {
        return integratePieces(f, x, nodes, nodes, F.CEmptyList, engine);
      }
      return integrateSymbolicPoint(f, x, nodes, symbolic, engine);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
    }
    return F.NIL;
  }

  /**
   * The integral of a function with numeric break points only, whose order with the symbolic limits
   * follows from the assumptions: <code>Abs(x)</code> on <code>{x, a, b}</code> for
   * <code>a &lt; 0 &lt; b</code>.
   *
   * @return {@link F#NIL} if there is a symbolic break point or the order isn't decided
   */
  private static IExpr betweenDecidedLimits(IExpr f, IExpr x, IExpr lower, IExpr upper,
      EvalEngine engine) {
    if (engine.getAssumptions() == null || !isBelow(lower, upper, engine)) {
      return F.NIL;
    }
    final TreeMap<Double, IExpr> points = new TreeMap<Double, IExpr>();
    points.put(Double.NEGATIVE_INFINITY, F.CNInfinity);
    points.put(Double.POSITIVE_INFINITY, F.CInfinity);
    final SymbolicPoint symbolic = new SymbolicPoint();
    if (!collectBreakPoints(f, x, F.CNInfinity, F.CInfinity, Double.NEGATIVE_INFINITY,
        Double.POSITIVE_INFINITY, points, symbolic, engine) || symbolic.point.isPresent()) {
      return F.NIL;
    }
    final List<IExpr> nodes = new ArrayList<IExpr>();
    final List<IExpr> representatives = new ArrayList<IExpr>();
    IExpr below = F.CNInfinity;
    for (IExpr point : points.values()) {
      if (point.isDirectedInfinity() || isBelow(point, lower, engine)) {
        below = point.isInfinity() ? below : point;
      } else if (isBelow(lower, point, engine)) {
        if (nodes.isEmpty()) {
          nodes.add(lower);
          representatives.add(below);
        }
        if (isBelow(point, upper, engine)) {
          nodes.add(point);
        } else if (isBelow(upper, point, engine)) {
          nodes.add(upper);
        } else {
          return F.NIL;
        }
        representatives.add(point);
        if (nodes.get(nodes.size() - 1).equals(upper)) {
          return integratePieces(f, x, nodes, representatives, F.CEmptyList, engine);
        }
      } else {
        return F.NIL;
      }
    }
    if (nodes.isEmpty()) {
      nodes.add(lower);
      representatives.add(below);
    }
    nodes.add(upper);
    representatives.add(F.CInfinity);
    return integratePieces(f, x, nodes, representatives, F.CEmptyList, engine);
  }

  /** Whether <code>a &lt;= b</code> holds for numbers or follows from the assumptions. */
  private static boolean isBelow(IExpr a, IExpr b, EvalEngine engine) {
    if (a.isNegativeInfinity() || b.isInfinity()) {
      return true;
    }
    if (a.isDirectedInfinity() || b.isDirectedInfinity()) {
      return false;
    }
    return AssumptionFunctions
        .refineAssumptions(F.LessEqual(a, b), engine.getAssumptions(), engine).isTrue();
  }

  /**
   * Symbolic limits are mapped onto numeric ones by a linear change of the variable:
   * <code>x = lower + (upper-lower)*t</code> with <code>0 &lt;= t &lt;= 1</code>, or
   * <code>x = lower + t</code> resp. <code>x = upper - t</code> with <code>t &gt;= 0</code> for an
   * infinite limit. A break point <code>a</code> of <code>Integrate(f, {x, 0, 2*a})</code> becomes
   * the number <code>1/2</code>. The length of the interval has to be positive under the
   * assumptions.
   *
   * @return {@link F#NIL} if the order of the limits can't be decided
   */
  private static IExpr withNumericLimits(IExpr f, IExpr x, IExpr lower, IExpr upper,
      EvalEngine engine) {
    if (lower.isDirectedInfinity() && upper.isDirectedInfinity()) {
      return F.NIL;
    }
    ISymbol t = F.Dummy("t");
    IExpr transformed;
    IExpr newUpper;
    if (upper.isInfinity()) {
      transformed = F.subst(f, x, F.Plus(lower, t));
      newUpper = F.CInfinity;
    } else if (lower.isNegativeInfinity()) {
      transformed = F.subst(f, x, F.Subtract(upper, t));
      newUpper = F.CInfinity;
    } else if (lower.isDirectedInfinity() || upper.isDirectedInfinity()) {
      return F.NIL;
    } else {
      IExpr length = engine.evaluate(F.Subtract(upper, lower));
      if (length.isNegativeResult()) {
        IExpr reversed = withNumericLimits(f, x, upper, lower, engine);
        return reversed.isPresent() && reversed != DIVERGENT
            ? engine.evaluate(F.Negate(reversed))
            : reversed;
      }
      transformed = F.Times(length, F.subst(f, x, F.Plus(lower, F.Times(length, t))));
      newUpper = F.C1;
      if (!length.isPositiveResult()) {
        // The substitution holds for both signs of the length. The factors free of t are taken
        // out of Abs and Sign, so that their branches are decided by t alone:
        // Abs(3*b*t-b) == Abs(b)*Abs(3*t-1).
        transformed = separateConstantFactors(engine.evaluate(transformed), t, engine);
        if (transformed.isNIL()) {
          return F.NIL;
        }
      }
    }
    transformed = engine.evaluate(transformed);
    if (!isPiecewiseIn(transformed, t)) {
      return F.NIL;
    }
    IExpr result = integrate(transformed, t, F.C0, newUpper, engine);
    return result.isPresent() && result.isFree(t, true) ? result : F.NIL;
  }

  /**
   * <code>Abs(c*u)</code> as <code>Abs(c)*Abs(u)</code> and <code>Sign(c*u)</code> as
   * <code>Sign(c)*Sign(u)</code> (also for <code>RealAbs, RealSign</code>) for the factors
   * <code>c</code> of the argument which are free of <code>t</code>. <code>UnitStep(c*u)</code> is
   * <code>UnitStep(c)*UnitStep(u) + UnitStep(-c)*UnitStep(-u)</code> (also for
   * <code>HeavisideTheta</code>) up to the zeros of <code>c*u</code>, which don't change the
   * integral.
   *
   * @return {@link F#NIL} if a piecewise defined function of <code>t</code> still has a parameter
   *         in its argument afterwards
   */
  private static IExpr separateConstantFactors(IExpr f, IExpr t, EvalEngine engine) {
    IExpr separated = F.subst(f, e -> {
      if (e.isAST1() && !e.isFree(t) && (e.isAST(S.Abs) || e.isAST(S.RealAbs)
          || e.isAST(S.Sign) || e.isAST(S.RealSign) || e.isAST(S.UnitStep)
          || e.isAST(S.HeavisideTheta))) {
        IExpr factored = engine.evaluate(F.Factor(((IAST) e).arg1()));
        if (!factored.isTimes()) {
          return F.NIL;
        }
        IASTAppendable constant = F.TimesAlloc(factored.argSize());
        IASTAppendable variable = F.TimesAlloc(factored.argSize());
        for (IExpr factor : (IAST) factored) {
          (factor.isFree(t) ? constant : variable).append(factor);
        }
        if (constant.argSize() == 0) {
          return F.NIL;
        }
        IExpr head = e.head();
        IExpr c = constant.oneIdentity1();
        IExpr u = variable.oneIdentity1();
        if (head == S.UnitStep || head == S.HeavisideTheta) {
          return F.Plus(F.Times(F.unaryAST1(head, c), F.unaryAST1(head, u)),
              F.Times(F.unaryAST1(head, F.Negate(c)), F.unaryAST1(head, F.Negate(u))));
        }
        return F.Times(F.unaryAST1(head, c), F.unaryAST1(head, u));
      }
      return F.NIL;
    });
    separated = engine.evaluate(separated);
    if (separated.has(e -> e.isAST() && isPiecewiseHead(e.head()) && !e.isFree(t)
        && hasVariables(F.subst(e, t, F.C0)), true)) {
      return F.NIL;
    }
    return separated;
  }

  /**
   * <code>Integrate(f, {x, -Infinity, Infinity})</code> doesn't change by a shift
   * <code>x -&gt; x + s</code>. The shifts which make one side of a comparison
   * <code>c*x + e</code> of the conditions free of the parameters are tried: the break points of
   * <code>w-2 &lt;= x &lt;= w-1</code> become numeric for <code>x -&gt; x + w</code>.
   *
   * @return {@link F#NIL} if no shift leaves at most one symbolic break point
   */
  private static IExpr shifted(IExpr f, IExpr x, EvalEngine engine) {
    java.util.Set<IExpr> shifts = new java.util.LinkedHashSet<IExpr>();
    collectShifts(f, x, shifts, engine);
    for (IExpr shift : shifts) {
      IExpr transformed =
          engine.evaluate(differencesToZero(F.subst(f, x, F.Plus(x, shift)), engine));
      if (isPiecewiseIn(transformed, x)) {
        TreeMap<Double, IExpr> points = new TreeMap<Double, IExpr>();
        points.put(Double.NEGATIVE_INFINITY, F.CNInfinity);
        points.put(Double.POSITIVE_INFINITY, F.CInfinity);
        if (!collectBreakPoints(transformed, x, F.CNInfinity, F.CInfinity,
            Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY, points, new SymbolicPoint(),
            engine)) {
          continue;
        }
        IExpr result = integrate(transformed, x, F.CNInfinity, F.CInfinity, engine);
        if (result.isPresent()) {
          return result;
        }
      }
    }
    return F.NIL;
  }

  /**
   * The comparisons <code>a &lt;= b &lt;= c</code> in <code>expr</code> as
   * <code>a-b &lt;= 0 &amp;&amp; b-c &lt;= 0</code>, so that the parameter cancels from
   * <code>-2+w &lt;= -2+x+w</code>.
   */
  private static IExpr differencesToZero(IExpr expr, EvalEngine engine) {
    return F.subst(expr, e -> {
      if (e.isAST() && e.size() > 2 && (e.isAST(S.Less) || e.isAST(S.LessEqual)
          || e.isAST(S.Greater) || e.isAST(S.GreaterEqual))) {
        IAST comparison = (IAST) e;
        IASTAppendable and = F.ast(S.And, comparison.argSize());
        for (int i = 1; i < comparison.argSize(); i++) {
          IExpr difference =
              engine.evaluate(F.Expand(F.Subtract(comparison.get(i), comparison.get(i + 1))));
          and.append(F.binaryAST2(comparison.head(), difference, F.C0));
        }
        return and.oneIdentity1();
      }
      return F.NIL;
    });
  }

  /**
   * The shifts <code>-e/c</code> of the sides <code>c*x + e</code> of the comparisons in
   * <code>expr</code> with a symbolic <code>e</code>.
   */
  private static void collectShifts(IExpr expr, IExpr x, java.util.Set<IExpr> shifts,
      EvalEngine engine) {
    if (!expr.isAST() || shifts.size() > MAX_BREAK_POINTS) {
      return;
    }
    IAST ast = (IAST) expr;
    boolean inequality = ast.isAST(S.Inequality);
    if (inequality || ast.isAST(S.Less) || ast.isAST(S.LessEqual) || ast.isAST(S.Greater)
        || ast.isAST(S.GreaterEqual)) {
      // the differences of neighbouring sides; Inequality(a, Less, b, ...) has its operators
      // between them
      int step = inequality ? 2 : 1;
      for (int i = 1; i + step < ast.size(); i += step) {
        IExpr difference = engine.evaluate(F.Subtract(ast.get(i), ast.get(i + step)));
        IExpr[] linear = difference.isFree(x) ? null : difference.linear(x);
        if (linear != null && !linear[1].isZero() && hasVariables(linear[0])) {
          shifts.add(engine.evaluate(F.Negate(F.Divide(linear[0], linear[1]))));
        }
      }
      return;
    }
    for (IExpr arg : ast) {
      collectShifts(arg, x, shifts, engine);
    }
  }

  /**
   * Integrate <code>f</code> piece by piece between the sorted <code>nodes</code>.
   *
   * @param nodes the sorted break points including the limits
   * @param representatives numeric values of the <code>nodes</code>, which decide the active
   *        branches (a symbolic node is represented by a numeric value in its case)
   * @param parameterRules the rule <code>{a -&gt; value}</code> for the parameter of a symbolic
   *        break point, or the empty list
   * @return {@link F#NIL} if a piece can't be integrated, {@link #DIVERGENT} if a piece doesn't
   *         converge
   */
  private static IExpr integratePieces(IExpr f, IExpr x, List<IExpr> nodes,
      List<IExpr> representatives, IAST parameterRules, EvalEngine engine) {
    IASTAppendable sum = F.PlusAlloc(nodes.size());
    for (int i = 1; i < nodes.size(); i++) {
      IExpr piece = branchBetween(f, x, representatives.get(i - 1), representatives.get(i),
          parameterRules, engine);
      if (piece.isNIL()) {
        return F.NIL;
      }
      IExpr integral = engine.evalQuiet(F.Integrate(piece, F.list(x, nodes.get(i - 1), nodes.get(i))));
      if (!integral.isFreeAST(S.Integrate) || !integral.isSpecialsFree()) {
        // a piece which doesn't converge makes the whole integral diverge, even if another piece
        // diverges with the opposite sign; any other piece which can't be integrated is left to
        // the other methods
        return isDivergentPiece(piece, x, nodes.get(i - 1), nodes.get(i), engine) ? DIVERGENT
            : F.NIL;
      }
      sum.append(integral);
    }
    return engine.evaluate(sum.oneIdentity0());
  }

  /**
   * Whether the integral of <code>piece</code> over <code>(a, b)</code> doesn't converge. The
   * interval is split at the real poles of <code>piece</code>; the integral diverges if its
   * antiderivative has an infinite one-sided limit at the end of a sub-interval.
   *
   * @return <code>false</code> if the divergence can't be shown
   */
  private static boolean isDivergentPiece(IExpr piece, IExpr x, IExpr a, IExpr b,
      EvalEngine engine) {
    final double low = limitValue(a);
    final double up = limitValue(b);
    if (Double.isNaN(low) || Double.isNaN(up)) {
      return false;
    }
    IExpr denominator = engine.evaluate(F.Denominator(engine.evaluate(F.Together(piece))));
    TreeMap<Double, IExpr> ends = new TreeMap<Double, IExpr>();
    ends.put(low, a);
    ends.put(up, b);
    SymbolicPoint symbolic = new SymbolicPoint();
    if (!addZeros(denominator, x, a, b, low, up, ends, symbolic, engine)
        || symbolic.point.isPresent()) {
      return false;
    }
    IExpr antiderivative = engine.evalQuiet(F.Integrate(piece, x));
    if (!antiderivative.isFreeAST(S.Integrate)) {
      return false;
    }
    List<IExpr> nodes = new ArrayList<IExpr>(ends.values());
    for (int i = 1; i < nodes.size(); i++) {
      engine.checkTimeLimit();
      if (isInfiniteLimit(antiderivative, x, nodes.get(i - 1), "FromAbove", engine)
          || isInfiniteLimit(antiderivative, x, nodes.get(i), "FromBelow", engine)) {
        return true;
      }
    }
    return false;
  }

  /** Whether the one-sided limit of <code>g</code> for <code>x -&gt; point</code> is infinite. */
  private static boolean isInfiniteLimit(IExpr g, IExpr x, IExpr point, String direction,
      EvalEngine engine) {
    IExpr limit = engine.evalQuiet(F.Limit(g, F.Rule(x, point),
        F.Rule(S.Direction, F.stringx(direction))));
    return limit.isDirectedInfinity();
  }

  /**
   * The expression <code>f</code> with its piecewise defined functions replaced by the branches
   * which are active between the break points <code>a</code> and <code>b</code>.
   *
   * @param parameterRules the rule <code>{a -&gt; value}</code> for the parameter of a symbolic
   *        break point, or the empty list
   * @return {@link F#NIL} if a branch can't be decided or changes between <code>a</code> and
   *         <code>b</code>
   */
  private static IExpr branchBetween(IExpr f, IExpr x, IExpr a, IExpr b, IAST parameterRules,
      EvalEngine engine) {
    IExpr piece = F.NIL;
    for (IExpr sample : samples(a, b, engine)) {
      IASTAppendable rules = F.ListAlloc(parameterRules.argSize() + 1);
      rules.append(F.Rule(x, sample));
      rules.appendArgs(parameterRules);
      IExpr branch = rewrite(f, x, rules, engine);
      if (branch.isNIL()) {
        return F.NIL;
      }
      if (piece.isNIL()) {
        piece = branch;
      } else if (!piece.equals(branch)) {
        // the branch changes inside the sub-interval: a break point is missing
        return F.NIL;
      }
    }
    if (isPiecewiseIn(piece, x)) {
      // nothing was decided for one of the functions; integrating the piece would come back here
      return F.NIL;
    }
    return piece;
  }

  /**
   * Is <code>e</code> a function of <code>x</code> which is defined for real values only and
   * switches between other functions, like <code>Max(0, x)</code>? The arguments of
   * <code>Abs</code>, <code>Sign</code> may be complex, and <code>UnitStep(x-a)</code> has an
   * antiderivative of its own.
   */
  private static boolean isRealSwitch(IExpr e, IExpr x) {
    if (!e.isAST() || e.argSize() < 1) {
      return false;
    }
    final IExpr head = e.head();
    if (head == S.RealAbs || head == S.RealSign) {
      // RealAbs(x) has the antiderivative x*RealAbs(x)/2
      return !e.isFree(x) && !e.first().isFree(y -> y.isPower() && !y.isFree(x), false);
    }
    return (head == S.Max || head == S.Min || head == S.Ramp || head == S.Clip
        || head == S.UnitBox || head == S.UnitTriangle || head == S.HeavisidePi
        || head == S.HeavisideLambda || head == S.Boole) && !e.isFree(x);
  }

  /** Does {@link #antiderivative(IExpr, IExpr, EvalEngine)} apply to <code>f</code>? */
  public static boolean hasSwitch(IExpr f, IExpr x) {
    return f.has(e -> e == S.Piecewise || e == S.If || isRealSwitch(e, x), true);
  }

  /**
   * The continuous antiderivative <code>Integrate(f, x)</code> of an integrand with
   * <code>Piecewise</code> or <code>If(c, a, b)</code> functions, or with functions like
   * <code>Max(0, x)</code> and <code>Clip(x)</code>, which switch at numeric points
   * <code>b1 &lt; b2 &lt; ... &lt; bk</code> or at one point with a parameter. The antiderivative of the branch left
   * of <code>b1</code> is taken as it is, the one of every other branch gets the constant which
   * makes the result continuous at its left break point:
   *
   * <pre>
   * Integrate(If(x &lt; 1, 2*x, 2), x) == Piecewise({{x^2, x &lt;= 1}}, -1 + 2*x)
   * </pre>
   *
   * @return {@link F#NIL} if <code>f</code> has no such function, a break point isn't numeric or
   *         a branch can't be integrated
   */
  public static IExpr antiderivative(IExpr f, IExpr x, EvalEngine engine) {
    if (!x.isSymbol()) {
      return F.NIL;
    }
    if (f.has(e -> isIfIn(e, x), true)) {
      f = engine.evaluate(ifToPiecewise(f, x));
    }
    final boolean realSwitch;
    {
      final IExpr integrand = f;
      realSwitch = integrand.has(e -> isRealSwitch(e, x), true);
      if (realSwitch) {
        f = engine.evaluate(F.subst(integrand, e -> boxForm(e, x)));
      }
    }
    if (realSwitch ? !isPiecewiseIn(f, x) && f.isFree(S.Boole, true)
        : !f.has(e -> e.isAST(S.Piecewise) && !e.isFree(x), true)
        || f.has(e -> e.isAST() && isPiecewiseHead(e.head()) && e.head() != S.Piecewise
            && !e.isFree(x), true)
        || f.has(e -> e.isAST(S.Piecewise) && !hasIntervalConditions((IAST) e, x), true)) {
      // only Piecewise functions whose conditions are intervals of x; the others are integrated
      // branch by branch
      return F.NIL;
    }
    try {
      TreeMap<Double, IExpr> points = new TreeMap<Double, IExpr>();
      points.put(Double.NEGATIVE_INFINITY, F.CNInfinity);
      points.put(Double.POSITIVE_INFINITY, F.CInfinity);
      SymbolicPoint symbolic = new SymbolicPoint();
      if (!collectBreakPoints(f, x, F.CNInfinity, F.CInfinity, Double.NEGATIVE_INFINITY,
          Double.POSITIVE_INFINITY, points, symbolic, engine)
          || (symbolic.point.isPresent() ? points.size() != 2 || !realSwitch
              : points.size() < 3)) {
        return F.NIL;
      }
      List<IExpr> nodes = new ArrayList<IExpr>(points.values());
      List<IExpr> representatives = nodes;
      IAST parameterRules = F.CEmptyList;
      if (symbolic.point.isPresent()) {
        // the branches don't depend on the position of the only break point
        final IExpr p = symbolic.point;
        final IExpr a = symbolic.parameter;
        final IExpr zero = engine.evaluate(F.Subtract(a, F.Divide(p, F.D(p, a))));
        parameterRules = F.list(F.Rule(a, zero));
        nodes = List.of(F.CNInfinity, p, F.CInfinity);
        representatives = List.of(F.CNInfinity, F.C0, F.CInfinity);
      }
      IASTAppendable rows = F.ListAlloc(nodes.size());
      IExpr previous = F.NIL;
      IExpr leftBoundary = F.NIL;
      for (int i = 1; i < nodes.size(); i++) {
        engine.checkTimeLimit();
        IExpr piece = branchBetween(f, x, representatives.get(i - 1), representatives.get(i),
            parameterRules, engine);
        if (piece.isNIL()) {
          return F.NIL;
        }
        IExpr integral = engine.evalQuiet(F.Integrate(piece, x));
        if (!integral.isFreeAST(S.Integrate) || !integral.isSpecialsFree()) {
          return F.NIL;
        }
        if (previous.isPresent()) {
          // the constant which joins the antiderivatives at the break point
          IExpr b = nodes.get(i - 1);
          IExpr left = valueAt(previous, x, b, true, engine);
          IExpr right = valueAt(integral, x, b, false, engine);
          if (left.isNIL() || right.isNIL()) {
            return F.NIL;
          }
          integral = engine.evaluate(F.Plus(F.Subtract(left, right), integral));
          if (integral.equals(previous)) {
            // the same function on both sides of the break point
            continue;
          }
          rows.append(F.list(previous, condition(x, leftBoundary, b)));
          leftBoundary = b;
        }
        previous = integral;
      }
      if (rows.argSize() == 0) {
        return previous;
      }
      return F.Piecewise(rows, previous);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
    }
    return F.NIL;
  }

  /** <code>x &lt;= b</code>, or <code>a &lt; x &lt;= b</code> if there is a left boundary. */
  private static IExpr condition(IExpr x, IExpr a, IExpr b) {
    return a.isNIL() ? F.LessEqual(x, b) : F.Inequality(a, S.Less, x, S.LessEqual, b);
  }

  /**
   * Are the conditions of <code>piecewise</code> intervals of <code>x</code>: comparisons of
   * <code>x</code> with numbers, combined with <code>And</code>?
   */
  private static boolean hasIntervalConditions(IAST piecewise, IExpr x) {
    if (piecewise.argSize() < 1 || !piecewise.arg1().isList()) {
      return false;
    }
    for (IExpr row : (IAST) piecewise.arg1()) {
      if (!row.isList2() || !isIntervalCondition(row.second(), x)) {
        return false;
      }
    }
    return true;
  }

  private static boolean isIntervalCondition(IExpr condition, IExpr x) {
    if (condition.isTrue() || condition.isFalse()) {
      return true;
    }
    if (condition.isAnd()) {
      return ((IAST) condition).forAll(c -> isIntervalCondition(c, x));
    }
    if (condition.isAST(S.Inequality) && condition.argSize() >= 3
        && (condition.argSize() & 1) != 0) {
      IAST inequality = (IAST) condition;
      for (int i = 1; i <= inequality.argSize(); i += 2) {
        if (!isIntervalBound(inequality.get(i), x)) {
          return false;
        }
      }
      for (int i = 2; i < inequality.argSize(); i += 2) {
        IExpr relation = inequality.get(i);
        if (relation != S.Less && relation != S.LessEqual && relation != S.Greater
            && relation != S.GreaterEqual) {
          return false;
        }
      }
      return true;
    }
    if (condition.argSize() >= 2 && (condition.isAST(S.Less) || condition.isAST(S.LessEqual)
        || condition.isAST(S.Greater) || condition.isAST(S.GreaterEqual))) {
      return ((IAST) condition).forAll(arg -> isIntervalBound(arg, x));
    }
    return false;
  }

  /** <code>x</code> itself or a real number. */
  private static boolean isIntervalBound(IExpr arg, IExpr x) {
    return arg.equals(x) || (arg.isRealResult() && arg.isNumericFunction(true));
  }

  /**
   * The value of the antiderivative <code>g</code> at the break point <code>b</code>, the limit
   * from the side of its branch if it isn't defined there.
   *
   * @return {@link F#NIL} if the value isn't finite
   */
  private static IExpr valueAt(IExpr g, IExpr x, IExpr b, boolean fromBelow, EvalEngine engine) {
    IExpr value = engine.evalQuiet(F.subst(g, x, b));
    if (!value.isSpecialsFree() || !value.isFree(S.Indeterminate)) {
      value = engine.evalQuiet(F.Limit(g, F.Rule(x, b),
          F.Rule(S.Direction, fromBelow ? F.stringx("FromBelow") : F.stringx("FromAbove"))));
    }
    return value.isSpecialsFree() && value.isFreeAST(S.Limit) ? value : F.NIL;
  }

  /**
   * Integrate <code>f</code> with one symbolic break point <code>p</code> for every position of
   * <code>p</code> relative to the numeric break points <code>n0 < n1 < ... < nm</code> (the first
   * and last are the limits): <code>p &lt;= n0</code>, <code>n(i-1) &lt; p &lt;= n(i)</code> and
   * <code>p &gt; nm</code>. With the values <code>V0, V1,..., V(m+1)</code> of these cases the
   * integral is
   *
   * <pre>
   * V(m+1) + UnitStep(nm-p)*(V(m)-V(m+1) + UnitStep(n(m-1)-p)*(V(m-1)-V(m) + ...))
   * </pre>
   */
  private static IExpr integrateSymbolicPoint(IExpr f, IExpr x, List<IExpr> numericNodes,
      SymbolicPoint symbolic, EvalEngine engine) {
    final IExpr p = symbolic.point;
    final IExpr a = symbolic.parameter;
    // p == alpha*a + beta
    IExpr alpha = engine.evaluate(F.Coefficient(p, a));
    IExpr beta = engine.evaluate(F.Expand(F.Subtract(p, F.Times(alpha, a))));
    final int m = numericNodes.size() - 1;
    final IExpr lower = numericNodes.get(0);
    final IExpr upper = numericNodes.get(m);

    // the cases: the representative position of p and the right boundary of the case
    List<IExpr> representatives = new ArrayList<IExpr>();
    List<IExpr> rightBoundaries = new ArrayList<IExpr>();
    List<IExpr> leftBoundaries = new ArrayList<IExpr>();
    List<Integer> insertAt = new ArrayList<Integer>();
    List<IExpr> conditions = new ArrayList<IExpr>();
    if (!lower.isNegativeInfinity()) {
      representatives.add(engine.evaluate(F.Subtract(lower, F.C1)));
      leftBoundaries.add(F.NIL);
      rightBoundaries.add(lower);
      insertAt.add(-1);
      conditions.add(F.LessEqual(p, lower));
    }
    for (int i = 1; i <= m; i++) {
      IExpr left = numericNodes.get(i - 1);
      IExpr right = numericNodes.get(i);
      representatives.add(midpoint(left, right, engine));
      leftBoundaries.add(left.isNegativeInfinity() ? F.NIL : left);
      rightBoundaries.add(right.isInfinity() ? F.NIL : right);
      insertAt.add(i);
      conditions.add(left.isNegativeInfinity() ? F.LessEqual(p, right)
          : right.isInfinity() ? F.Less(left, p) : F.And(F.Less(left, p), F.LessEqual(p, right)));
    }
    if (!upper.isInfinity()) {
      representatives.add(engine.evaluate(F.Plus(upper, F.C1)));
      leftBoundaries.add(upper);
      rightBoundaries.add(F.NIL);
      insertAt.add(-1);
      conditions.add(F.Less(upper, p));
    }

    if (engine.getAssumptions() != null) {
      // the assumptions may decide the position of p
      for (int c = 0; c < conditions.size(); c++) {
        if (engine.evalTrue(conditions.get(c))) {
          return caseValue(f, x, numericNodes, p, a, alpha, beta, representatives.get(c),
              insertAt.get(c), engine);
        }
      }
    }

    List<IExpr> values = new ArrayList<IExpr>();
    for (int c = 0; c < representatives.size(); c++) {
      IExpr value = caseValue(f, x, numericNodes, p, a, alpha, beta, representatives.get(c),
          insertAt.get(c), engine);
      if (value.isNIL() || value == DIVERGENT) {
        return F.NIL;
      }
      values.add(engine.evaluate(F.Together(F.Expand(value))));
    }
    if (!f.has(e -> (e.isAST(S.UnitStep) || e.isAST(S.HeavisideTheta)) && !e.isFree(x), true)) {
      // like WMA a Piecewise for the other functions: Integrate(Max(x,a), {x,0,2}) gives
      // Piecewise({{2,a<=0},{2*a,a>=2}},(4+a^2)/2)
      return piecewiseForm(values, leftBoundaries, rightBoundaries, a, alpha, beta, engine);
    }
    // like WMA the differences of neighbouring cases are nested from the left for UnitStep
    final int last = values.size() - 1;
    IExpr inner = F.NIL;
    for (int c = 0; c < last; c++) {
      IExpr difference =
          engine.evaluate(F.Together(F.Expand(F.Subtract(values.get(c), values.get(c + 1)))));
      if (inner.isNIL()) {
        inner = difference;
      } else {
        IExpr step = F.UnitStep(F.Subtract(rightBoundaries.get(c - 1), p));
        inner = engine.evaluate(F.Plus(difference, F.Times(step, inner)));
      }
    }
    if (inner.isNIL()) {
      return values.get(last);
    }
    IExpr step = F.UnitStep(F.Subtract(rightBoundaries.get(last - 1), p));
    inner = engine.evaluate(F.Together(inner));
    IExpr result = engine.evaluate(F.Plus(values.get(last), F.Times(step, inner)));
    if (values.get(last).isZero()) {
      return result;
    }
    // over a common denominator, collected in the steps like WMA:
    // (1+(-1+E^a)*UnitStep(-a))/E^a
    IExpr together = engine.evaluate(F.Together(result));
    IExpr numerator = engine.evaluate(F.Numerator(together));
    IExpr denominator = engine.evaluate(F.Denominator(together));
    IASTAppendable steps = F.ListAlloc(last);
    for (int c = 0; c < last; c++) {
      steps.append(engine.evaluate(F.UnitStep(F.Subtract(rightBoundaries.get(c), p))));
    }
    numerator = engine.evaluate(F.Collect(numerator, steps));
    return engine.evaluate(F.Divide(numerator, denominator));
  }

  /**
   * <code>Piecewise({{V(first), a &lt;= b0}, {V(last), a &gt;= bm}, ...}, V(middle))</code> with the
   * conditions of the cases written for the parameter <code>a</code> of the break point
   * <code>p == alpha*a + beta</code>.
   */
  private static IExpr piecewiseForm(List<IExpr> values, List<IExpr> leftBoundaries,
      List<IExpr> rightBoundaries, IExpr a, IExpr alpha, IExpr beta, EvalEngine engine) {
    final int size = values.size();
    if (size == 1) {
      return values.get(0);
    }
    final boolean increasing = alpha.isPositiveResult();
    List<IExpr> conditions = new ArrayList<IExpr>();
    for (int c = 0; c < size; c++) {
      IExpr left = leftBoundaries.get(c);
      IExpr right = rightBoundaries.get(c);
      // p == n  <==>  a == (n - beta)/alpha
      IExpr aLeft = left.isNIL() ? F.NIL : engine.evaluate(F.Divide(F.Subtract(left, beta), alpha));
      IExpr aRight =
          right.isNIL() ? F.NIL : engine.evaluate(F.Divide(F.Subtract(right, beta), alpha));
      IExpr condition;
      if (aLeft.isNIL()) {
        condition = increasing ? F.LessEqual(a, aRight) : F.GreaterEqual(a, aRight);
      } else if (aRight.isNIL()) {
        condition = increasing ? F.GreaterEqual(a, aLeft) : F.LessEqual(a, aLeft);
      } else {
        condition = increasing ? F.And(F.Less(aLeft, a), F.LessEqual(a, aRight))
            : F.And(F.LessEqual(aRight, a), F.Less(a, aLeft));
      }
      conditions.add(condition);
    }
    IASTAppendable pieces = F.ListAlloc(size);
    pieces.append(F.list(values.get(0), conditions.get(0)));
    if (size == 2) {
      return engine.evaluate(F.Piecewise(pieces, values.get(1)));
    }
    pieces.append(F.list(values.get(size - 1), conditions.get(size - 1)));
    for (int c = 1; c < size - 2; c++) {
      pieces.append(F.list(values.get(c), conditions.get(c)));
    }
    return engine.evaluate(F.Piecewise(pieces, values.get(size - 2)));
  }

  /**
   * The integral if the symbolic break point <code>p</code> lies in one case.
   *
   * @param representative a numeric position of <code>p</code> in this case
   * @param insertAt the index of the numeric node before which <code>p</code> is inserted, or
   *        <code>-1</code> if <code>p</code> lies outside the limits
   */
  private static IExpr caseValue(IExpr f, IExpr x, List<IExpr> numericNodes, IExpr p, IExpr a,
      IExpr alpha, IExpr beta, IExpr representative, int insertAt, EvalEngine engine) {
    IExpr parameterValue = engine.evaluate(F.Divide(F.Subtract(representative, beta), alpha));
    List<IExpr> nodes = new ArrayList<IExpr>(numericNodes);
    List<IExpr> representatives = new ArrayList<IExpr>(numericNodes);
    if (insertAt > 0) {
      nodes.add(insertAt, p);
      representatives.add(insertAt, representative);
    }
    return integratePieces(f, x, nodes, representatives, F.list(F.Rule(a, parameterValue)),
        engine);
  }

  /** Is <code>e</code> an <code>If(c, a, b)</code> whose condition <code>c</code> depends on x? */
  /** <code>Mod(u, m)</code> or <code>Quotient(u, m)</code> with a real number <code>m</code>. */
  private static boolean isPeriodicStep(IExpr e, IExpr x) {
    return e.isAST2() && (e.head() == S.Mod || e.head() == S.Quotient) && !e.first().isFree(x)
        && e.second().isNumericFunction(true) && e.second().isRealResult()
        && !e.second().isZero();
  }

  private static boolean isIfIn(IExpr e, IExpr x) {
    return e.isAST(S.If, 4) && !e.first().isFree(x);
  }

  /**
   * Replace every <code>If(c, a, b)</code> whose condition depends on <code>x</code> by
   * <code>Piecewise({{a, c}}, b)</code>, also inside the branches. A condition which isn't made of
   * comparisons of real values makes the break point search fail later.
   */
  private static IExpr ifToPiecewise(IExpr f, IExpr x) {
    if (isIfIn(f, x)) {
      IAST ifAST = (IAST) f;
      return F.Piecewise(F.list(F.list(ifToPiecewise(ifAST.arg2(), x), ifAST.arg1())),
          ifToPiecewise(ifAST.arg3(), x));
    }
    if (f.isAST() && f.has(e -> isIfIn(e, x), true)) {
      return ((IAST) f).map(arg -> ifToPiecewise(arg, x));
    }
    return f;
  }

  /** Does <code>f</code> contain one of the piecewise defined functions of <code>x</code>? */
  private static boolean isPiecewiseIn(IExpr f, IExpr x) {
    return f.has(e -> e.isAST() && isPiecewiseHead(e.head()) && !e.isFree(x), true);
  }

  private static boolean isPiecewiseHead(IExpr head) {
    return head == S.Piecewise || head == S.UnitStep || head == S.HeavisideTheta
        || head == S.Abs || head == S.RealAbs || head == S.Sign || head == S.RealSign
        || head == S.Max || head == S.Min || isStepHead(head);
  }

  /**
   * The step functions <code>Floor, Ceiling, Round, IntegerPart, FractionalPart</code>: they jump
   * where their argument is an integer (a half-integer for <code>Round</code>) and are constant
   * (<code>FractionalPart(u)</code>: <code>u</code> plus a constant) between the jumps.
   */
  private static boolean isStepHead(IExpr head) {
    return head == S.Floor || head == S.Ceiling || head == S.Round || head == S.IntegerPart
        || head == S.FractionalPart;
  }

  /**
   * The numeric value of an integration limit.
   *
   * @return {@link Double#NaN} if the limit isn't numeric
   */
  private static double limitValue(IExpr limit) {
    if (limit.isInfinity()) {
      return Double.POSITIVE_INFINITY;
    }
    if (limit.isNegativeInfinity()) {
      return Double.NEGATIVE_INFINITY;
    }
    if (!limit.isRealResult() || !limit.isNumericFunction(true)) {
      return Double.NaN;
    }
    double value = limit.evalf();
    return Double.isInfinite(value) ? Double.NaN : value;
  }

  /** A point strictly inside the (possibly unbounded) interval <code>(a, b)</code>. */
  private static IExpr midpoint(IExpr a, IExpr b, EvalEngine engine) {
    if (a.isNegativeInfinity()) {
      return b.isInfinity() ? F.C0 : engine.evaluate(F.Subtract(b, F.C1));
    }
    if (b.isInfinity()) {
      return engine.evaluate(F.Plus(a, F.C1));
    }
    return engine.evaluate(F.Times(F.C1D2, F.Plus(a, b)));
  }

  /** Where in a bounded sub-interval the branches are decided; the first is the midpoint. */
  private static final IExpr[] SAMPLE_POSITIONS =
      {F.C1D2, F.QQ(1, 16), F.QQ(15, 16), F.QQ(5, 17), F.QQ(12, 17)};

  /**
   * How far from the finite end of an unbounded sub-interval the branches are decided. Not far: a
   * decaying argument like <code>x/E^x^2</code> is numerically zero there, which decides nothing.
   */
  private static final IExpr[] SAMPLE_DISTANCES = {F.C1, F.QQ(1, 16), F.QQ(1, 3), F.QQ(17, 5)};

  /**
   * Points strictly inside the (possibly unbounded) interval <code>(a, b)</code>. The break points
   * are meant to be the boundaries of the sub-intervals, so that a function has one branch on all
   * of it. That is tested at more than one point, because a break point can be missing - a zero
   * <code>Solve</code> didn't return, a jump of the argument itself.
   */
  private static List<IExpr> samples(IExpr a, IExpr b, EvalEngine engine) {
    List<IExpr> samples = new ArrayList<IExpr>();
    if (a.isNegativeInfinity() && b.isInfinity()) {
      samples.add(F.C0);
      for (IExpr distance : SAMPLE_DISTANCES) {
        samples.add(distance);
        samples.add(distance.negate());
      }
    } else if (a.isNegativeInfinity()) {
      for (IExpr distance : SAMPLE_DISTANCES) {
        samples.add(engine.evaluate(F.Subtract(b, distance)));
      }
    } else if (b.isInfinity()) {
      for (IExpr distance : SAMPLE_DISTANCES) {
        samples.add(engine.evaluate(F.Plus(a, distance)));
      }
    } else {
      IExpr length = F.Subtract(b, a);
      for (IExpr position : SAMPLE_POSITIONS) {
        samples.add(engine.evaluate(F.Plus(a, F.Times(position, length))));
      }
    }
    return samples;
  }

  /**
   * The functions which jump where their argument has neither a zero nor a pole. An argument of a
   * piecewise defined function which contains one of them has break points which aren't found.
   */
  private static boolean hasJumps(IExpr u, IExpr x) {
    return u.has(e -> e.isAST() && !e.isFree(x) && (isStepHead(e.head()) || e.head() == S.Mod
        || e.head() == S.Quotient), true);
  }

  /**
   * An argument <code>u</code> which depends on <code>x</code> only through step functions, like
   * <code>Floor(x)-1</code>, is constant between their jumps: its break points are these jumps.
   *
   * @return <code>false</code> if <code>u</code> has another form or a jump can't be located
   */
  private static boolean addStepArgumentJumps(IExpr u, IExpr x, IExpr lower, IExpr upper,
      double low, double up, TreeMap<Double, IExpr> points, SymbolicPoint symbolic,
      EvalEngine engine) {
    if (!F.subst(u, e -> e.isAST() && isStepHead(e.head()) && !e.isFree(x) ? F.C0 : F.NIL)
        .isFree(x)) {
      return false;
    }
    if (u.has(e -> e.isAST() && (e.head() == S.Mod || e.head() == S.Quotient) && !e.isFree(x),
        true)) {
      return false;
    }
    return collectBreakPoints(u, x, lower, upper, low, up, points, symbolic, engine);
  }

  /**
   * The jumps of a step function with a polynomial argument <code>u</code> with numeric
   * coefficients inside the finite interval <code>(low, up)</code>: the points where
   * <code>u</code> is an integer, or a half-integer if <code>halfIntegers</code> is set.
   *
   * @return <code>false</code> if <code>u</code> has another form, the interval isn't finite or
   *         there are too many jumps
   */
  private static boolean addJumps(IExpr u, IExpr x, boolean halfIntegers, IExpr lower,
      IExpr upper, double low, double up, TreeMap<Double, IExpr> points, EvalEngine engine) {
    if (u.isFree(x)) {
      return !hasVariables(u);
    }
    if (Double.isInfinite(low) || Double.isInfinite(up)) {
      return false;
    }
    if (!u.isPolynomial(F.list(x))) {
      return isElementaryFunction(u, x)
          && addPolynomialJumps(u, x, halfIntegers, lower, upper, low, up, points, engine);
    }
    if (!engine.evaluate(F.Exponent(u, x)).isOne()) {
      return addPolynomialJumps(u, x, halfIntegers, lower, upper, low, up, points, engine);
    }
    final IExpr p = engine.evaluate(F.Coefficient(u, x, F.C1));
    final IExpr q = engine.evaluate(F.Coefficient(u, x, F.C0));
    if (!p.isNumericFunction(true) || !p.isRealResult() || !q.isNumericFunction(true)
        || !q.isRealResult() || p.isZero()) {
      return false;
    }
    final double pValue = p.evalf();
    final double qValue = q.evalf();
    final double offset = halfIntegers ? 0.5 : 0.0;
    final double first = Math.min(pValue * low, pValue * up) + qValue - offset;
    final double last = Math.max(pValue * low, pValue * up) + qValue - offset;
    final double kStart = Math.ceil(first);
    final double kEnd = Math.floor(last);
    if (kEnd - kStart + 1 + points.size() > MAX_BREAK_POINTS) {
      return false;
    }
    final IExpr shift = halfIntegers ? F.C1D2 : F.C0;
    for (long k = (long) kStart; k <= (long) kEnd; k++) {
      engine.checkTimeLimit();
      IExpr point = engine.evaluate(F.Divide(F.Subtract(F.Plus(F.ZZ(k), shift), q), p));
      double value = point.evalf();
      if (low < value && value < up && !containsPoint(points, value)) {
        points.put(value, point);
      }
    }
    return true;
  }

  /**
   * Whether <code>u</code> is composed of rational powers, <code>E^v, Log, Sin, Cos, Sinh, Cosh,
   * Tanh</code> and <code>ArcTan</code>: it is continuous between the poles and zeros of its
   * derivative.
   */
  private static boolean isElementaryFunction(IExpr u, IExpr x) {
    if (u.isFree(x)) {
      return u.isNumericFunction(true) && u.isRealResult();
    }
    if (u.equals(x)) {
      return true;
    }
    if (u.isPlus() || u.isTimes()) {
      return ((IAST) u).forAll(arg -> isElementaryFunction(arg, x));
    }
    if (u.isPower()) {
      return u.exponent().isRational() && isElementaryFunction(u.base(), x)
          || u.base().isFree(x) && u.base().isNumericFunction(true) && u.base().isPositiveResult()
              && isElementaryFunction(u.exponent(), x);
    }
    return u.isAST1() && u.isFunctionID(ID.Log, ID.Sin, ID.Cos, ID.Sinh, ID.Cosh, ID.Tanh,
        ID.ArcTan) && isElementaryFunction(u.first(), x);
  }

  /**
   * The jumps of a step function with a polynomial argument <code>u</code> of degree 2 or more, or
   * another elementary function which is continuous on the interval:
   * the range of <code>u</code> on <code>[low, up]</code> is spanned by its values at the ends and
   * at the zeros of its derivative, and every integer (half-integer) <code>k</code> in that range
   * adds the zeros of <code>u-k</code>.
   *
   * @return <code>false</code> if <code>u</code> has symbolic coefficients, a zero can't be located
   *         or there are too many jumps
   */
  private static boolean addPolynomialJumps(IExpr u, IExpr x, boolean halfIntegers, IExpr lower,
      IExpr upper, double low, double up, TreeMap<Double, IExpr> points, EvalEngine engine) {
    if (hasVariables(F.subst(u, x, F.C0)) || hasVariables(lower) || hasVariables(upper)) {
      return false;
    }
    TreeMap<Double, IExpr> extrema = new TreeMap<Double, IExpr>();
    extrema.put(low, lower);
    extrema.put(up, upper);
    SymbolicPoint symbolic = new SymbolicPoint();
    final IExpr derivative = engine.evaluate(F.D(u, x));
    // a pole of u is one of its derivative, with an infinite value below
    final boolean hasExtrema = u.isPolynomial(F.list(x))
        ? addZeros(derivative, x, lower, upper, low, up, extrema, symbolic, engine)
        : addZerosAndPoles(derivative, x, lower, upper, low, up, extrema, symbolic, engine);
    if (!hasExtrema || symbolic.point.isPresent()) {
      return false;
    }
    double min = Double.POSITIVE_INFINITY;
    double max = Double.NEGATIVE_INFINITY;
    for (IExpr extremum : extrema.values()) {
      double value = engine.evalDouble(F.subst(u, x, extremum));
      if (Double.isNaN(value) || Double.isInfinite(value)) {
        return false;
      }
      min = Math.min(min, value);
      max = Math.max(max, value);
    }
    final IExpr shift = halfIntegers ? F.C1D2 : F.C0;
    final double offset = halfIntegers ? 0.5 : 0.0;
    final double kStart = Math.ceil(min - offset);
    final double kEnd = Math.floor(max - offset);
    if (kEnd - kStart + 1 + points.size() > MAX_BREAK_POINTS) {
      return false;
    }
    for (long k = (long) kStart; k <= (long) kEnd; k++) {
      engine.checkTimeLimit();
      IExpr level = engine.evaluate(F.Subtract(u, F.Plus(F.ZZ(k), shift)));
      if (!addZeros(level, x, lower, upper, low, up, points, symbolic, engine)
          || symbolic.point.isPresent()) {
        return false;
      }
    }
    return true;
  }

  /**
   * Add the poles of <code>Tan, Sec, Cot, Csc</code> (and their hyperbolic counterparts with a pole
   * on the real axis) in <code>u</code>: <code>Together</code> doesn't write them as a quotient, so
   * they aren't zeros of a denominator, but the sign of <code>u</code> changes there:
   * <code>Integrate(Sign(Tan(x)), {x,0,3}) == Pi-3</code>.
   */
  private static boolean addTrigPoles(IExpr u, IExpr x, IExpr lower, IExpr upper, double low,
      double up, TreeMap<Double, IExpr> points, SymbolicPoint symbolic, EvalEngine engine) {
    if (!u.isAST() || u.isFree(x)) {
      return true;
    }
    IAST ast = (IAST) u;
    if (ast.isAST1()) {
      IExpr head = ast.head();
      IExpr denominator = F.NIL;
      if (head == S.Tan || head == S.Sec) {
        denominator = F.Cos(ast.arg1());
      } else if (head == S.Cot || head == S.Csc) {
        denominator = F.Sin(ast.arg1());
      } else if (head == S.Coth || head == S.Csch) {
        denominator = F.Sinh(ast.arg1());
      }
      if (denominator.isPresent()
          && !addZeros(denominator, x, lower, upper, low, up, points, symbolic, engine)) {
        return false;
      }
    }
    for (IExpr arg : ast) {
      if (!addTrigPoles(arg, x, lower, upper, low, up, points, symbolic, engine)) {
        return false;
      }
    }
    return true;
  }

  /**
   * Collect the break points of the piecewise defined functions in <code>expr</code> which are
   * strictly inside <code>(low, up)</code>.
   *
   * @return <code>false</code> if a break point can't be determined
   */
  private static boolean collectBreakPoints(IExpr expr, IExpr x, IExpr lower, IExpr upper,
      double low, double up, TreeMap<Double, IExpr> points, SymbolicPoint symbolic,
      EvalEngine engine) {
    if (!expr.isAST() || expr.isFree(x)) {
      return true;
    }
    IAST ast = (IAST) expr;
    IExpr head = ast.head();
    if (head == S.Abs || head == S.RealAbs || head == S.Sign || head == S.RealSign
        || head == S.UnitStep || head == S.HeavisideTheta) {
      for (IExpr arg : ast) {
        if (!addZerosAndPoles(arg, x, lower, upper, low, up, points, symbolic, engine)) {
          return false;
        }
      }
    } else if (head == S.Max || head == S.Min) {
      IAST args = ast.isAST1() && ast.arg1().isList() ? (IAST) ast.arg1() : ast;
      if (args.argSize() > 5) {
        return false;
      }
      for (int i = 1; i < args.size(); i++) {
        for (int j = i + 1; j < args.size(); j++) {
          if (!addZerosAndPoles(F.Subtract(args.get(i), args.get(j)), x, lower, upper, low, up,
              points, symbolic, engine)) {
            return false;
          }
        }
      }
    } else if (isStepHead(head)) {
      return ast.isAST1()
          && addJumps(ast.arg1(), x, head == S.Round, lower, upper, low, up, points, engine);
    } else if (ast.isAST(S.Boole, 2)) {
      return addComparisonPoints(ast.arg1(), x, lower, upper, low, up, points, symbolic, engine);
    } else if (head == S.Piecewise) {
      if (ast.argSize() < 1 || !ast.arg1().isList()) {
        return false;
      }
      for (IExpr pair : (IAST) ast.arg1()) {
        if (!pair.isList2() || !addComparisonPoints(pair.second(), x, lower, upper, low, up,
            points, symbolic, engine)) {
          return false;
        }
        if (!collectBreakPoints(pair.first(), x, lower, upper, low, up, points, symbolic,
            engine)) {
          return false;
        }
      }
      return ast.argSize() < 2 || collectBreakPoints(ast.arg2(), x, lower, upper, low, up, points,
          symbolic, engine);
    }
    for (IExpr arg : ast) {
      if (!collectBreakPoints(arg, x, lower, upper, low, up, points, symbolic, engine)) {
        return false;
      }
    }
    return true;
  }

  /** The points where the two sides of the comparisons in <code>condition</code> are equal. */
  private static boolean addComparisonPoints(IExpr condition, IExpr x, IExpr lower, IExpr upper,
      double low, double up, TreeMap<Double, IExpr> points, SymbolicPoint symbolic,
      EvalEngine engine) {
    if (condition.isFree(x)) {
      // a condition on a parameter alone could change inside a sub-interval of the parameter
      return !hasVariables(condition);
    }
    if (!condition.isAST()) {
      return false;
    }
    IAST ast = (IAST) condition;
    if (ast.isAnd() || ast.isOr() || ast.isNot() || ast.isAST(S.Xor)) {
      for (IExpr arg : ast) {
        if (!addComparisonPoints(arg, x, lower, upper, low, up, points, symbolic, engine)) {
          return false;
        }
      }
      return true;
    }
    if (ast.isAST(S.Inequality) && ast.argSize() >= 3 && (ast.argSize() & 1) != 0) {
      // Inequality(a, Less, b, LessEqual, c,...)
      for (int i = 1; i + 2 < ast.size(); i += 2) {
        if (!addZerosAndPoles(F.Subtract(ast.get(i), ast.get(i + 2)), x, lower, upper, low, up,
            points, symbolic, engine)) {
          return false;
        }
      }
      return true;
    }
    if (ast.argSize() >= 2 && (ast.isAST(S.Less) || ast.isAST(S.LessEqual)
        || ast.isAST(S.Greater) || ast.isAST(S.GreaterEqual) || ast.isAST(S.Equal)
        || ast.isAST(S.Unequal))) {
      // also chained comparisons like a < x < b
      for (int i = 1; i < ast.argSize(); i++) {
        if (!addZerosAndPoles(F.Subtract(ast.get(i), ast.get(i + 1)), x, lower, upper, low, up,
            points, symbolic, engine)) {
          return false;
        }
      }
      return true;
    }
    return false;
  }

  /** Does <code>expr</code> contain a variable (a parameter)? */
  private static boolean hasVariables(IExpr expr) {
    return !new VariablesSet(expr).isEmpty();
  }

  /** Add the real zeros and poles of <code>u</code> inside <code>(low, up)</code>. */
  private static boolean addZerosAndPoles(IExpr u, IExpr x, IExpr lower, IExpr upper,
      double low, double up, TreeMap<Double, IExpr> points, SymbolicPoint symbolic,
      EvalEngine engine) {
    if (u.isFree(x)) {
      // a sign which depends on a parameter alone could change inside a sub-interval of it
      return !hasVariables(u);
    }
    if (hasJumps(u, x)) {
      return addStepArgumentJumps(u, x, lower, upper, low, up, points, symbolic, engine);
    }
    if (!addTrigPoles(u, x, lower, upper, low, up, points, symbolic, engine)) {
      return false;
    }
    IExpr together = engine.evaluate(F.Together(u));
    IExpr numerator = engine.evaluate(F.Numerator(together));
    IExpr denominator = engine.evaluate(F.Denominator(together));
    return addZeros(numerator, x, lower, upper, low, up, points, symbolic, engine)
        && addZeros(denominator, x, lower, upper, low, up, points, symbolic, engine);
  }

  /** Add the real zeros of <code>u</code> inside <code>(low, up)</code>. */
  private static boolean addZeros(IExpr u, IExpr x, IExpr lower, IExpr upper, double low,
      double up, TreeMap<Double, IExpr> points, SymbolicPoint symbolic, EvalEngine engine) {
    if (u.isFree(x)) {
      return true;
    }
    if ((Double.isInfinite(low) || Double.isInfinite(up))
        && u.has(y -> y.isTrigFunction() && !y.isFree(x), true)
        && F.subst(u, y -> y.isTrigFunction() && !y.isFree(x) ? F.C0 : F.NIL).isFree(x)) {
      // a function of x only through periodic functions has infinitely many zeros on an
      // infinite interval, which Solve doesn't list: Abs(Sin(x)) isn't Sin(x) on (0, Infinity)
      return false;
    }
    if (hasVariables(F.subst(u, x, F.C0))) {
      if (u.isPolynomial(F.list(x)) && engine.evaluate(F.Exponent(u, x)).isOne()) {
        // c1*x + c0 with symbolic coefficients can still have a numeric zero
        IExpr c1 = engine.evaluate(F.Coefficient(u, x, F.C1));
        IExpr c0 = engine.evaluate(F.Coefficient(u, x, F.C0));
        IExpr zero = engine.evaluate(F.Together(F.Divide(F.Negate(c0), c1)));
        if (zero.isNumericFunction(true) && zero.isRealResult()
            && !engine.evaluate(F.PossibleZeroQ(c1)).isTrue()) {
          double value = zero.evalf();
          if (low < value && value < up && !containsPoint(points, value)) {
            if (points.size() >= MAX_BREAK_POINTS) {
              return false;
            }
            points.put(value, zero);
          }
          return true;
        }
      }
      return addSymbolicZero(u, x, symbolic, engine);
    }
    IAST constraints = F.list(F.Equal(u, F.C0));
    if (!lower.isNegativeInfinity()) {
      constraints = constraints.appendClone(F.Less(lower, x));
    }
    if (!upper.isInfinity()) {
      constraints = constraints.appendClone(F.Less(x, upper));
    }
    // quiet - the messages are about a search the caller never sees
    IExpr solved = engine.evalQuiet(F.SolveDistinct(constraints, x, S.Reals));
    if (!solved.isList()) {
      return false;
    }
    for (IExpr solution : (IAST) solved) {
      if (!solution.isList()) {
        return false;
      }
      IExpr point = ((IAST) solution).ruleValue(x);
      if (point.isNIL() || !point.isFree(x) || !point.isNumericFunction(true)) {
        return false;
      }
      double value = point.evalf();
      if (Double.isNaN(value) || Double.isInfinite(value)) {
        return false;
      }
      if (low < value && value < up && !containsPoint(points, value)) {
        if (points.size() >= MAX_BREAK_POINTS) {
          return false;
        }
        points.put(value, point);
      }
    }
    return true;
  }

  /**
   * The zero of <code>u == c1*x + c0</code> with a numeric <code>c1</code> and a <code>c0</code>
   * which is linear in a single parameter <code>a</code> is the symbolic break point
   * <code>-c0/c1</code>. Only one symbolic break point is supported.
   *
   * @return <code>false</code> if <code>u</code> isn't of this form or a second, different
   *         symbolic break point was found
   */
  private static boolean addSymbolicZero(IExpr u, IExpr x, SymbolicPoint symbolic,
      EvalEngine engine) {
    if (!u.isPolynomial(F.list(x)) || !engine.evaluate(F.Exponent(u, x)).isOne()) {
      return false;
    }
    IExpr c1 = engine.evaluate(F.Coefficient(u, x, F.C1));
    IExpr c0 = engine.evaluate(F.Coefficient(u, x, F.C0));
    if (!c1.isNumericFunction(true) || c1.isZero()) {
      return false;
    }
    IExpr point = engine.evaluate(F.Expand(F.Divide(F.Negate(c0), c1)));
    IAST variables = new VariablesSet(point).getVarList();
    if (variables.argSize() != 1) {
      return false;
    }
    IExpr a = variables.arg1();
    if (!point.isPolynomial(F.list(a)) || !engine.evaluate(F.Exponent(point, a)).isOne()
        || !engine.evaluate(F.Coefficient(point, a)).isNumericFunction(true)) {
      return false;
    }
    if (symbolic.point.isNIL()) {
      symbolic.point = point;
      symbolic.parameter = a;
      return true;
    }
    return engine.evaluate(F.Subtract(symbolic.point, point)).isZero();
  }

  private static boolean containsPoint(TreeMap<Double, IExpr> points, double value) {
    double tolerance = EPSILON * Math.max(1.0, Math.abs(value));
    Double floor = points.floorKey(value);
    if (floor != null && value - floor <= tolerance) {
      return true;
    }
    Double ceiling = points.ceilingKey(value);
    return ceiling != null && ceiling - value <= tolerance;
  }

  /**
   * Replace the piecewise defined functions in <code>expr</code> by their branch which is active
   * at the point given by the <code>rules</code> <code>{x -&gt; midpoint, a -&gt; value}</code>.
   * The break points are the boundaries of the sub-interval, so the branch is the same on all of
   * it.
   *
   * @return {@link F#NIL} if a branch can't be decided
   */
  private static IExpr rewrite(IExpr expr, IExpr x, IAST rules, EvalEngine engine) {
    if (!expr.isAST() || expr.isFree(x)) {
      return expr;
    }
    IAST ast = (IAST) expr;
    if (ast.isAST(S.Piecewise)) {
      if (ast.argSize() < 1 || !ast.arg1().isList()) {
        return F.NIL;
      }
      for (IExpr pair : (IAST) ast.arg1()) {
        if (!pair.isList2()) {
          return F.NIL;
        }
        IExpr condition = engine.evaluate(substitute(pair.second(), rules));
        if (condition.isTrue()) {
          return rewrite(pair.first(), x, rules, engine);
        }
        if (!condition.isFalse()) {
          return F.NIL;
        }
      }
      return ast.argSize() >= 2 ? rewrite(ast.arg2(), x, rules, engine) : F.C0;
    }
    if (ast.isAST(S.Boole, 2)) {
      IExpr condition = engine.evaluate(substitute(ast.arg1(), rules));
      if (condition.isTrue()) {
        return F.C1;
      }
      return condition.isFalse() ? F.C0 : F.NIL;
    }

    IASTMutable result = F.NIL;
    for (int i = 1; i < ast.size(); i++) {
      IExpr arg = rewrite(ast.get(i), x, rules, engine);
      if (arg.isNIL()) {
        return F.NIL;
      }
      if (arg != ast.get(i)) {
        if (result.isNIL()) {
          result = ast.copy();
        }
        result.set(i, arg);
      }
    }
    IAST rewritten = result.orElse(ast);
    IExpr head = rewritten.head();
    if (rewritten.isFree(x)) {
      // the arguments became constants, like Abs(-1+Floor(x)) == Abs(0) between 1 and 2
      return rewritten;
    }
    if ((head == S.Abs || head == S.RealAbs) && rewritten.isAST1()) {
      int sign = sign(rewritten.arg1(), rules, engine);
      if (sign == 0) {
        return F.NIL;
      }
      return sign > 0 ? rewritten.arg1() : F.Negate(rewritten.arg1());
    }
    if (isStepHead(head) && rewritten.isAST1()) {
      // constant between the jumps; FractionalPart(u) == u - IntegerPart(u)
      final IExpr stepHead = head == S.FractionalPart ? S.IntegerPart : head;
      IExpr value =
          engine.evaluate(F.unaryAST1(stepHead, substitute(rewritten.arg1(), rules)));
      if (!value.isInteger()) {
        return F.NIL;
      }
      return head == S.FractionalPart ? F.Subtract(rewritten.arg1(), value) : value;
    }
    if ((head == S.Sign || head == S.RealSign) && rewritten.isAST1()) {
      int sign = sign(rewritten.arg1(), rules, engine);
      return sign == 0 ? F.NIL : F.ZZ(sign);
    }
    if ((head == S.UnitStep || head == S.HeavisideTheta) && rewritten.argSize() >= 1) {
      // UnitStep(u1, u2,...) is 1 if all arguments are non-negative
      for (IExpr arg : rewritten) {
        int sign = sign(arg, rules, engine);
        if (sign == 0) {
          return F.NIL;
        }
        if (sign < 0) {
          return F.C0;
        }
      }
      return F.C1;
    }
    if ((head == S.Max || head == S.Min) && rewritten.argSize() >= 1) {
      IAST args = rewritten.isAST1() && rewritten.arg1().isList() ? (IAST) rewritten.arg1()
          : rewritten;
      if (args.argSize() < 1) {
        return F.NIL;
      }
      IExpr extremum = F.NIL;
      double extremumValue = 0.0;
      boolean symbolicValues = false;
      for (IExpr arg : args) {
        double value = numericValue(arg, rules, engine);
        if (Double.isNaN(value)) {
          symbolicValues = true;
          break;
        }
        if (extremum.isNIL() || (head == S.Max ? value > extremumValue : value < extremumValue)) {
          extremum = arg;
          extremumValue = value;
        }
      }
      if (symbolicValues) {
        // values with a parameter: compare them by the sign of their differences
        extremum = args.arg1();
        for (int i = 2; i < args.size(); i++) {
          int sign = sign(F.Subtract(args.get(i), extremum), rules, engine);
          if (sign == 0) {
            return F.NIL;
          }
          if (head == S.Max ? sign > 0 : sign < 0) {
            extremum = args.get(i);
          }
        }
      }
      return extremum;
    }
    return rewritten;
  }

  private static IExpr substitute(IExpr expr, IAST rules) {
    return expr.replaceAll(rules).orElse(expr);
  }

  /**
   * The sign of <code>u</code> at the point given by the <code>rules</code>.
   *
   * @return <code>0</code> if it's zero or not real
   */
  private static int sign(IExpr u, IAST rules, EvalEngine engine) {
    double value = numericValue(u, rules, engine);
    if (Double.isNaN(value)) {
      // a value with a parameter in it takes its sign from the assumptions
      IExpr symbolicValue = engine.evaluate(substitute(u, rules));
      if (symbolicValue.isPositiveResult()) {
        return 1;
      }
      if (symbolicValue.isNegativeResult()) {
        return -1;
      }
      return 0;
    }
    if (Math.abs(value) < EPSILON) {
      return 0;
    }
    return value > 0.0 ? 1 : -1;
  }

  /**
   * The value of the real <code>u</code> at the point given by the <code>rules</code>.
   *
   * @return {@link Double#NaN} if it isn't a real number
   */
  private static double numericValue(IExpr u, IAST rules, EvalEngine engine) {
    IExpr value = engine.evalN(substitute(u, rules));
    if (!value.isReal()) {
      return Double.NaN;
    }
    return value.evalf();
  }
}
