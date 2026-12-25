package org.matheclipse.core.integrate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleFunction;
import java.util.function.Supplier;
import org.hipparchus.complex.Complex;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.basic.MachineProfile;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.util.IAssumptions;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.numerics.integral.GaussKronrod;
import org.matheclipse.core.numerics.integral.Quadrature;

/**
 * The integral of a function along an oriented path in the complex plane, for
 * <code>ContourIntegrate</code>.
 *
 * <p>
 * Functions which are analytic up to isolated singularities are integrated by the residue theorem,
 * rational functions on any path by their partial fractions. Other functions are integrated over
 * the parameters of the path. An exact result is compared with a numerical integral where one can
 * be computed.
 */
public final class ContourIntegration {

  private ContourIntegration() {}

  /** The time one integral over the parameter of a piece may take, on the baseline machine. */
  private static final long INTEGRATE_MILLIS = 15000L;
  /** The time a residue at one singularity may take. */
  private static final long RESIDUE_MILLIS = 8000L;
  /** The time all simplifications of a result may take. */
  private static final long SIMPLIFY_MILLIS = 10000L;
  /** The time one numerical integral may take. */
  private static final long NUMERIC_MILLIS = 6000L;

  /** The most conditions on the position of singularities which may stay open. */
  private static final int MAX_UNDECIDED = 3;

  /** Closer than this to a singularity the numerical integral is no reference. */
  private static final double NEAR_PATH = 1e-3;

  /** Values of a parameter at which a result is compared with the numerical integral. */
  private static final IExpr[] SAMPLES = { //
      F.Plus(F.QQ(3, 10), F.Times(F.QQ(7, 10), F.CI)), //
      F.Plus(F.QQ(13, 10), F.Times(F.QQ(-2, 5), F.CI)), //
      F.QQ(1, 3), F.QQ(5, 2), F.ZZ(7), F.QQ(-1, 4), F.QQ(-9, 2), F.QQ(1, 10)};

  /** One call. */
  private static final class Call {
    final IExpr f;
    final ISymbol z;
    final ContourPath path;
    final boolean principalValue;
    final IAST call;
    final EvalEngine engine;
    final ResidueIntegration.Context ctx;
    /** the passages of the path through singularities, for the numerical principal value */
    final List<double[]> passages = new ArrayList<double[]>();
    /** a singularity lies very close to the path, but not on it */
    boolean nearPath = false;
    /** a removable singularity lies on the path: a quadrature node may fall on it */
    boolean removableOnPath = false;
    /** the integrand is rational with exact coefficients */
    boolean rational = false;

    Call(IExpr f, ISymbol z, ContourPath path, IExpr assumptions, boolean principalValue,
        IAST call, EvalEngine engine) {
      this.f = f;
      this.z = z;
      this.path = path;
      this.principalValue = principalValue;
      this.call = call;
      this.engine = engine;
      this.ctx = new ResidueIntegration.Context(f, z, assumptions, principalValue, engine);
      setParameters();
    }

    private void setParameters() {
      IASTAppendable expressions = F.ListAlloc(3 * path.pieces().size() + 1);
      expressions.append(f);
      for (ContourPath.Piece piece : path.pieces()) {
        expressions.append(F.subst(piece.z, piece.t, F.C1));
        expressions.append(piece.a);
        expressions.append(piece.b);
      }
      for (IExpr variable : new VariablesSet(expressions).getArrayList()) {
        if (!variable.equals(z)) {
          ctx.parameters.add(variable);
        }
      }
      // generic values: they only test whether an expression in the parameters vanishes
      // identically
      if (ctx.parameters.isEmpty()) {
        ctx.samples.add(F.CEmptyList);
        return;
      }
      for (int k = 0; k < 2; k++) {
        IASTAppendable rules = F.ListAlloc(ctx.parameters.size());
        for (int i = 0; i < ctx.parameters.size(); i++) {
          rules.append(F.Rule(ctx.parameters.get(i), F.Plus(F.QQ(17 + 13 * i + 6 * k, 23),
              F.Times(F.QQ(5 + 7 * i + 11 * k, 19), F.CI))));
        }
        ctx.samples.add(rules);
      }
    }

    IExpr eval(IExpr expr) {
      return ctx.eval(expr);
    }

    IExpr timed(Supplier<IExpr> work, long millis) {
      return IntegrateTimeBudget.runWithin(work, MachineProfile.millis(millis));
    }

    /**
     * A pole on the path: <code>Undefined</code> on a closed contour, otherwise a message and the
     * call stays unevaluated.
     */
    IExpr divergent() {
      if (!principalValue && path.isClosed(engine)) {
        return S.Undefined;
      }
      return Errors.printMessage(S.ContourIntegrate, "idiv", F.List(f, call.arg2()), engine);
    }
  }

  /**
   * The exact integral of <code>f</code> along the path.
   *
   * @param assumptions the assumptions as one expression, or {@link F#NIL}
   * @param principalValue <code>true</code> for the Cauchy principal value at simple poles on the
   *        path
   * @param generateConditions <code>false</code> forbids a result which depends on conditions
   * @param call the call, for messages
   * @return {@link F#NIL} if no value is found or the integral diverges
   */
  public static @AllowNIL IExpr integrate(IExpr f, ISymbol z, ContourPath path, IExpr assumptions,
      boolean principalValue, boolean generateConditions, IAST call, EvalEngine engine) {
    if (f.isZero()) {
      return F.C0;
    }
    if (hasUnknownFunction(f, z)) {
      return F.NIL;
    }
    final Call c = new Call(f, z, path, assumptions, principalValue, call, engine);
    final double[] disk = path.isNumeric() ? path.boundingDisk(engine) : null;
    final SingularityAnalysis analysis = SingularityAnalysis.analyze(f, z, disk, c.ctx);
    if (analysis.status != SingularityAnalysis.Status.ISOLATED) {
      // not analytic, or the singularities can't be listed: only an integral which is confirmed
      // numerically
      return byParametrization(c);
    }
    boolean symbolicPositions = !path.isNumeric();
    for (IExpr point : analysis.points.keySet()) {
      symbolicPositions |= !point.isNumericFunction(true);
    }
    if (symbolicPositions && !analysis.points.isEmpty()) {
      return symbolicCircles(c, analysis, assumptions, generateConditions);
    }
    final boolean closed = path.isClosed(engine);
    if (analysis.points.isEmpty()) {
      if (closed) {
        return F.C0;
      }
      return entireOnOpenPath(c);
    }
    return byResidues(c, analysis, closed);
  }

  /** Whether a function about which nothing is known is applied to the variable. */
  private static boolean hasUnknownFunction(IExpr f, ISymbol z) {
    return !f.isFree(x -> x.isAST() && !x.isFree(z) && !((IAST) x).head().isBuiltInSymbol(),
        false);
  }

  // --------------------------------------------------------------------------------------------
  // residues
  // --------------------------------------------------------------------------------------------

  private static @AllowNIL IExpr byResidues(Call c, SingularityAnalysis analysis, boolean closed) {
    final IExpr[] parts = ResidueIntegration.rational(c.ctx, c.f, c.z);
    ResidueIntegration.Poles poles = null;
    if (parts != null) {
      poles = ResidueIntegration.roots(c.ctx, parts[1], c.z);
      c.rational = poles != null && !ContourPath.hasInexactNumber(c.f);
    }

    final Map<IExpr, ContourPath.Location> locations = new HashMap<IExpr, ContourPath.Location>();
    final List<IExpr> points = new ArrayList<IExpr>();
    if (poles != null) {
      for (ResidueIntegration.Pole pole : poles) {
        points.add(pole.root);
      }
    } else {
      points.addAll(analysis.points.keySet());
    }
    final List<IExpr> regular = new ArrayList<IExpr>();
    for (int i = 0; i < points.size(); i++) {
      c.engine.checkTimeLimit();
      final IExpr point = points.get(i);
      final ContourPath.Location location = c.path.locate(point, c.engine);
      if (location == null) {
        return F.NIL;
      }
      if (location.onPath()) {
        final boolean essential = Boolean.TRUE.equals(analysis.points.get(point));
        final int order = essential ? Integer.MAX_VALUE : poleOrder(c, point, parts, poles, i);
        if (order < 0) {
          return F.NIL;
        }
        if (order > 0) {
          if (!c.principalValue) {
            return essential ? F.NIL : c.divergent();
          }
          if (order > 1 || location.atEnd) {
            return c.divergent();
          }
          c.passages.addAll(location.passages);
        } else {
          // a removable singularity on the path contributes nothing
          c.removableOnPath = true;
          regular.add(point);
          continue;
        }
      }
      if (!location.onPath() && location.distance < NEAR_PATH) {
        c.nearPath = true;
      }
      locations.put(point, location);
    }

    if (poles != null) {
      return partialFractions(c, parts, poles, locations);
    }
    if (!closed) {
      return byParametrization(c);
    }
    IASTAppendable sum = F.PlusAlloc(locations.size() + 1);
    sum.append(F.C0);
    for (IExpr point : points) {
      final ContourPath.Location location = locations.get(point);
      if (location == null || regular.contains(point)) {
        continue;
      }
      final IExpr change = location.argumentChange;
      if (change.isZero()) {
        continue;
      }
      final IExpr residue = residue(c, point);
      if (residue.isNIL()) {
        return F.NIL;
      }
      // 2*Pi*I*index*residue with index = change/(2*Pi)
      sum.append(F.Times(F.CI, change, residue));
    }
    return confirmed(c, simplify(c, sum), false);
  }

  /** The residue of the integrand at the point, or {@link F#NIL}. */
  private static @AllowNIL IExpr residue(Call c, IExpr point) {
    IExpr value = F.NIL;
    if (point.isFree(S.Root)) {
      value = c.timed(() -> c.eval(F.Residue(c.f, F.List(c.z, point))), RESIDUE_MILLIS);
      if (isValue(c, value, S.Residue)) {
        return value;
      }
    }
    // as at a Root object
    value = c.timed(() -> simplePoleResidue(c, point), RESIDUE_MILLIS);
    return isValue(c, value, S.Residue) ? value : F.NIL;
  }

  /** A simple pole of a quotient <code>g/h</code> with a simple zero of <code>h</code>. */
  private static @AllowNIL IExpr simplePoleResidue(Call c, IExpr point) {
    // not Together(), which writes Sin(z)/Cos(z) as Tan(z) again
    final IASTAppendable numerators = F.TimesAlloc(4);
    final IASTAppendable denominators = F.TimesAlloc(4);
    numerators.append(F.C1);
    denominators.append(F.C1);
    quotient(c.f, 1, numerators, denominators);
    IExpr denominator = c.eval(denominators);
    if (denominator.isFree(c.z)) {
      return F.NIL;
    }
    if (!ContourPath.isZero(F.subst(denominator, c.z, point), c.engine)) {
      return F.NIL;
    }
    IExpr derivative = c.eval(F.subst(c.eval(F.D(denominator, c.z)), c.z, point));
    if (!derivative.isSpecialsFree() || ContourPath.isZero(derivative, c.engine)) {
      return F.NIL;
    }
    return c.eval(F.Divide(F.subst(c.eval(numerators), c.z, point), derivative));
  }

  /**
   * Sort the factors of <code>expr^exponent</code> into numerators and denominators, with
   * <code>Tan</code> and the other functions with poles as quotients of entire functions.
   */
  private static void quotient(IExpr expr, int exponent, IASTAppendable numerators,
      IASTAppendable denominators) {
    if (expr.isTimes()) {
      for (IExpr factor : (IAST) expr) {
        quotient(factor, exponent, numerators, denominators);
      }
      return;
    }
    if (expr.isPower()) {
      int n = expr.exponent().toIntDefault();
      if (n != Config.INVALID_INT && Math.abs(n) <= 1000) {
        quotient(expr.base(), exponent * n, numerators, denominators);
        return;
      }
    }
    IExpr top = expr;
    IExpr bottom = F.C1;
    if (expr.isAST1()) {
      final IExpr u = expr.first();
      if (expr.isAST(S.Tan)) {
        top = F.Sin(u);
        bottom = F.Cos(u);
      } else if (expr.isAST(S.Cot)) {
        top = F.Cos(u);
        bottom = F.Sin(u);
      } else if (expr.isAST(S.Sec)) {
        top = F.C1;
        bottom = F.Cos(u);
      } else if (expr.isAST(S.Csc)) {
        top = F.C1;
        bottom = F.Sin(u);
      } else if (expr.isAST(S.Tanh)) {
        top = F.Sinh(u);
        bottom = F.Cosh(u);
      } else if (expr.isAST(S.Coth)) {
        top = F.Cosh(u);
        bottom = F.Sinh(u);
      } else if (expr.isAST(S.Sech)) {
        top = F.C1;
        bottom = F.Cosh(u);
      } else if (expr.isAST(S.Csch)) {
        top = F.C1;
        bottom = F.Sinh(u);
      }
    }
    if (exponent < 0) {
      IExpr swap = top;
      top = bottom;
      bottom = swap;
    }
    final int power = Math.abs(exponent);
    if (!top.isOne()) {
      numerators.append(power == 1 ? top : F.Power(top, F.ZZ(power)));
    }
    if (!bottom.isOne()) {
      denominators.append(power == 1 ? bottom : F.Power(bottom, F.ZZ(power)));
    }
  }

  private static boolean isValue(Call c, IExpr value, IExpr unevaluatedHead) {
    return value.isPresent() && value.isFree(unevaluatedHead) && value.isFree(c.z)
        && value.isFree(S.SeriesCoefficient) && value.isFree(S.SeriesData)
        && value.isFree(S.ConditionalExpression) && value.isSpecialsFree()
        && !value.equals(S.$Aborted);
  }

  /**
   * The order of the pole at a point on the path: <code>0</code> for a removable singularity or one
   * which is integrable, <code>-1</code> if it can't be found.
   */
  private static int poleOrder(Call c, IExpr point, IExpr[] parts, ResidueIntegration.Poles poles,
      int index) {
    if (poles != null) {
      // the highest coefficient of the principal part which does not vanish
      for (int j = poles.get(index).multiplicity; j >= 1; j--) {
        IExpr coefficient = coefficient(c, parts[0], poles, index, j);
        if (coefficient.isNIL()) {
          return -1;
        }
        if (!ContourPath.isZero(coefficient, c.engine)) {
          return j;
        }
      }
      return 0;
    }
    // by the growth of the function near the point
    final IExpr direction = F.Plus(F.QQ(3, 5), F.Times(F.QQ(4, 5), F.CI));
    final double[] norm = new double[2];
    final int[] exponent = {8, 14};
    for (int k = 0; k < 2; k++) {
      IExpr near = F.Plus(point, F.Times(direction, F.Power(F.ZZ(10), F.ZZ(-exponent[k]))));
      IExpr value = c.engine.evalQuiet(F.N(F.subst(c.f, c.z, near), F.ZZ(40)));
      if (!(value instanceof INumber)) {
        return -1;
      }
      norm[k] = ((INumber) value).evalfc().norm();
      if (!Double.isFinite(norm[k])) {
        return -1;
      }
    }
    if (norm[0] == 0.0 || norm[1] == 0.0) {
      return 0;
    }
    double order = Math.log10(norm[1] / norm[0]) / (exponent[1] - exponent[0]);
    return order < 0.5 ? 0 : (int) Math.round(order);
  }

  /** The coefficient of <code>(z-root)^(-j)</code> of <code>numerator/denominator</code>. */
  private static @AllowNIL IExpr coefficient(Call c, IExpr numerator,
      ResidueIntegration.Poles poles, int index, int j) {
    IExpr shifted = j == 1 ? numerator
        : F.Times(numerator, F.Power(F.Subtract(c.z, poles.get(index).root), F.ZZ(j - 1)));
    return ResidueIntegration.residue(c.ctx, shifted, poles, index);
  }

  /**
   * A rational function on any path: the polynomial part and the higher powers of the principal
   * parts by their antiderivatives, <code>c/(z-p)</code> by the logarithm of the distance and the
   * change of the argument along the path.
   */
  private static @AllowNIL IExpr partialFractions(Call c, IExpr[] parts,
      ResidueIntegration.Poles poles, Map<IExpr, ContourPath.Location> locations) {
    final IExpr numerator = parts[0];
    final IExpr denominator = parts[1];
    final IExpr polynomial =
        c.eval(F.PolynomialQuotient(numerator, denominator, c.z));
    final IExpr remainder =
        c.eval(F.PolynomialRemainder(numerator, denominator, c.z));
    if (!polynomial.isPolynomial(c.z) || !remainder.isPolynomial(c.z)) {
      return F.NIL;
    }
    final IExpr antiderivative = polynomial.isZero() ? F.C0
        : c.eval(F.Integrate(polynomial, c.z));
    if (!antiderivative.isFree(S.Integrate)) {
      return F.NIL;
    }
    // the components which do not return to their start
    final List<IExpr[]> open = new ArrayList<IExpr[]>();
    for (List<ContourPath.Piece> component : c.path.components()) {
      IExpr start = component.get(0).start;
      IExpr end = component.get(component.size() - 1).end;
      if (!ContourPath.isZero(F.Subtract(end, start), c.engine)) {
        open.add(new IExpr[] {start, end});
      }
    }

    IASTAppendable sum = F.PlusAlloc();
    sum.append(F.C0);
    for (IExpr[] ends : open) {
      sum.append(F.Subtract(F.subst(antiderivative, c.z, ends[1]),
          F.subst(antiderivative, c.z, ends[0])));
    }
    for (int k = 0; k < poles.size(); k++) {
      c.engine.checkTimeLimit();
      final IExpr root = poles.get(k).root;
      final ContourPath.Location location = locations.get(root);
      if (location == null) {
        // removable
        continue;
      }
      final int multiplicity = poles.get(k).multiplicity;
      for (int j = 2; j <= multiplicity && !open.isEmpty(); j++) {
        IExpr coefficient = coefficient(c, remainder, poles, k, j);
        if (coefficient.isNIL()) {
          return F.NIL;
        }
        for (IExpr[] ends : open) {
          IExpr power = F.ZZ(1 - j);
          sum.append(F.Times(coefficient, F.Power(power, F.CN1),
              F.Subtract(F.Power(F.Subtract(ends[1], root), power),
                  F.Power(F.Subtract(ends[0], root), power))));
        }
      }
      boolean contributes = !location.argumentChange.isZero();
      IASTAppendable logarithm = F.PlusAlloc();
      logarithm.append(F.Times(F.CI, location.argumentChange));
      for (IExpr[] ends : open) {
        IExpr ratio = c.eval(F.Divide(F.Abs(F.Subtract(ends[1], root)),
            F.Abs(F.Subtract(ends[0], root))));
        if (!ratio.isOne()) {
          logarithm.append(F.Log(ratio));
          contributes = true;
        }
      }
      if (!contributes) {
        continue;
      }
      IExpr residue = coefficient(c, remainder, poles, k, 1);
      if (residue.isNIL()) {
        return F.NIL;
      }
      sum.append(F.Times(residue, logarithm));
    }
    return confirmed(c, simplify(c, sum), c.rational);
  }

  // --------------------------------------------------------------------------------------------
  // symbolic positions
  // --------------------------------------------------------------------------------------------

  /** A full circle: center, radius and orientation. */
  private static final class FullCircle {
    final IExpr center;
    final IExpr radius;
    final int orientation;

    FullCircle(IExpr center, IExpr radius, int orientation) {
      this.center = center;
      this.radius = radius;
      this.orientation = orientation;
    }
  }

  /**
   * Singularities or circles which depend on parameters: the residue theorem with the condition
   * <code>Abs(p - center) &lt; radius</code> for every singularity <code>p</code> which is not
   * decided by the assumptions.
   */
  private static @AllowNIL IExpr symbolicCircles(Call c, SingularityAnalysis analysis,
      IExpr assumptions, boolean generateConditions) {
    final List<FullCircle> circles = new ArrayList<FullCircle>();
    for (List<ContourPath.Piece> component : c.path.components()) {
      if (component.size() != 1) {
        return F.NIL;
      }
      ContourPath.Piece piece = component.get(0);
      IExpr[] circle = piece.fullCircle(c.engine);
      if (circle == null) {
        return F.NIL;
      }
      circles.add(new FullCircle(circle[0], circle[1], piece.reversed ? -1 : 1));
    }

    // the multiple of 2*Pi*I*residue for the decided circles, and the open conditions
    final List<IExpr> points = new ArrayList<IExpr>(analysis.points.keySet());
    final int[] decided = new int[points.size()];
    // {Abs(p-center)<radius, Abs(p-center)>=radius, Abs(p-center), radius} with the {singularity,
    // orientation} it decides: singularities like -I*a and I*a share one condition
    final List<IExpr[]> conditions = new ArrayList<IExpr[]>();
    final List<List<int[]>> undecided = new ArrayList<List<int[]>>();
    for (int i = 0; i < points.size(); i++) {
      for (FullCircle circle : circles) {
        c.engine.checkTimeLimit();
        IExpr distance =
            c.eval(F.Abs(c.eval(F.Subtract(points.get(i), circle.center))));
        IExpr inside = F.Less(distance, circle.radius);
        IExpr outside = F.Greater(distance, circle.radius);
        if (distance.isZero() || c.ctx.proves(inside)) {
          decided[i] += circle.orientation;
        } else if (!c.ctx.proves(outside)) {
          IExpr evaluated = c.eval(inside);
          int k = 0;
          while (k < conditions.size() && !conditions.get(k)[0].equals(evaluated)) {
            k++;
          }
          if (k == conditions.size()) {
            conditions.add(new IExpr[] {evaluated,
                c.eval(F.GreaterEqual(distance, circle.radius)), distance, circle.radius});
            undecided.add(new ArrayList<int[]>());
          }
          undecided.get(k).add(new int[] {i, circle.orientation});
        }
      }
    }
    if (undecided.size() > MAX_UNDECIDED) {
      return F.NIL;
    }
    final IExpr[] residues = new IExpr[points.size()];
    final List<IExpr> values = new ArrayList<IExpr>();
    final List<IExpr> cases = new ArrayList<IExpr>();
    for (int mask = (1 << undecided.size()) - 1; mask >= 0; mask--) {
      if (isImpossible(c, conditions, mask)) {
        continue;
      }
      final int[] index = decided.clone();
      IASTAppendable condition = F.ast(S.And, undecided.size());
      for (int k = 0; k < undecided.size(); k++) {
        boolean inside = (mask & (1 << k)) != 0;
        if (inside) {
          for (int[] singularity : undecided.get(k)) {
            index[singularity[0]] += singularity[1];
          }
        }
        condition.append(conditions.get(k)[inside ? 0 : 1]);
      }
      IASTAppendable sum = F.PlusAlloc(points.size() + 1);
      sum.append(F.C0);
      for (int i = 0; i < points.size(); i++) {
        if (index[i] == 0) {
          continue;
        }
        if (residues[i] == null) {
          IExpr residue = residue(c, points.get(i));
          if (residue.isNIL()) {
            return F.NIL;
          }
          residues[i] = residue;
        }
        sum.append(F.Times(F.ZZ(index[i]), residues[i]));
      }
      IExpr value = simplify(c, F.Times(F.C2, S.Pi, F.CI, sum));
      IExpr when = condition.argSize() == 0 ? S.True : c.eval(condition.oneIdentity1());
      if (when.isFalse()) {
        continue;
      }
      if (!when.isTrue() && !confirm(c, value, assumptions, when)) {
        return F.NIL;
      }
      int same = values.indexOf(value);
      if (same >= 0) {
        cases.set(same, c.eval(F.Or(cases.get(same), when)));
      } else {
        values.add(value);
        cases.add(when);
      }
    }
    if (values.isEmpty()) {
      return F.NIL;
    }
    // the cases with a value, and 0 for the others
    IExpr result = values.get(0);
    if (values.size() > 1) {
      IASTAppendable list = F.ListAlloc(values.size());
      for (int i = 0; i < values.size(); i++) {
        if (!values.get(i).isZero()) {
          list.append(F.List(values.get(i), cases.get(i)));
        }
      }
      result = c.engine.evaluate(F.binaryAST2(S.Piecewise, list, F.C0));
    } else if (undecided.isEmpty() && !confirm(c, result, assumptions, S.True)) {
      return F.NIL;
    }
    if (undecided.isEmpty() || !generateConditions) {
      return result;
    }
    // no singularity on a circle
    IASTAppendable off = F.ast(S.And, conditions.size());
    for (IExpr[] condition : conditions) {
      off.append(F.Unequal(condition[2], condition[3]));
    }
    return c.engine.evaluate(F.ConditionalExpression(result, off.oneIdentity1()));
  }

  /**
   * Whether a case puts a point inside of a circle and outside of a larger one around it, as for
   * the two circles of an annulus.
   */
  private static boolean isImpossible(Call c, List<IExpr[]> conditions, int mask) {
    for (int k = 0; k < conditions.size(); k++) {
      for (int l = 0; l < conditions.size(); l++) {
        if (k != l && (mask & (1 << k)) != 0 && (mask & (1 << l)) == 0
            && conditions.get(k)[2].equals(conditions.get(l)[2])
            && c.ctx.proves(F.LessEqual(conditions.get(k)[3], conditions.get(l)[3]))) {
          return true;
        }
      }
    }
    return false;
  }

  // --------------------------------------------------------------------------------------------
  // paths
  // --------------------------------------------------------------------------------------------

  /** An entire function along an open path: the difference of an entire antiderivative. */
  private static @AllowNIL IExpr entireOnOpenPath(Call c) {
    IExpr antiderivative =
        c.timed(() -> c.eval(F.Integrate(c.f, c.z)), INTEGRATE_MILLIS);
    if (antiderivative.isPresent() && antiderivative.isFree(S.Integrate)
        && !antiderivative.equals(S.$Aborted)) {
      SingularityAnalysis analysis = SingularityAnalysis.analyze(antiderivative, c.z,
          c.path.isNumeric() ? c.path.boundingDisk(c.engine) : null, c.ctx);
      if (analysis.status == SingularityAnalysis.Status.ISOLATED && analysis.points.isEmpty()) {
        IASTAppendable sum = F.PlusAlloc();
        sum.append(F.C0);
        for (List<ContourPath.Piece> component : c.path.components()) {
          sum.append(F.Subtract(
              F.subst(antiderivative, c.z, component.get(component.size() - 1).end),
              F.subst(antiderivative, c.z, component.get(0).start)));
        }
        IExpr result = confirmed(c, simplify(c, sum), false);
        if (result.isPresent()) {
          return result;
        }
      }
    }
    return byParametrization(c);
  }

  /** The sum of the integrals over the parameters of the pieces. */
  private static @AllowNIL IExpr byParametrization(Call c) {
    if (!c.passages.isEmpty()) {
      // a principal value is only computed from residues and partial fractions
      return F.NIL;
    }
    final boolean realParts = !c.f.isFree(
        x -> x == S.Abs || x == S.Conjugate || x == S.Re || x == S.Im, true);
    IASTAppendable sum = F.PlusAlloc();
    sum.append(F.C0);
    for (ContourPath.Piece piece : c.path.pieces()) {
      c.engine.checkTimeLimit();
      // on each part between two branch cuts the integrand is smooth
      final List<IExpr> bounds = c.ctx.parameters.isEmpty()
          ? piece.splitAtBranchCuts(c.f, c.z, c.engine)
          : Arrays.asList(piece.a, piece.b);
      for (int i = 1; i < bounds.size(); i++) {
        final IExpr lower = bounds.get(i - 1);
        final IExpr upper = bounds.get(i);
        IExpr f = c.f;
        final int turn = piece.turnAroundOrigin(lower, upper, c.engine);
        if (turn != Config.INVALID_INT) {
          f = logarithmOnCircle(c, piece, turn);
        }
        IExpr g = piece.pullback(f, c.z, c.engine);
        IExpr simpler = F.NIL;
        if (realParts && c.ctx.parameters.isEmpty()) {
          g = c.eval(F.ComplexExpand(g));
          simpler = simplifiedRadicands(c, g, piece.t);
        } else {
          g = c.eval(g);
        }
        final IExpr integrand = g;
        final IExpr simplerIntegrand = simpler;
        final IAST range = F.List(piece.t, lower, upper);
        IExpr value = c.timed(() -> {
          if (simplerIntegrand.isPresent()) {
            IExpr result = integratePiece(c, simplerIntegrand, range);
            if (result.isPresent()) {
              return result;
            }
          }
          IExpr result = integratePiece(c, integrand, range);
          if (result.isPresent()) {
            return result;
          }
          IExpr expanded = c.eval(F.Expand(integrand));
          return expanded.equals(integrand) ? F.NIL : integratePiece(c, expanded, range);
        }, INTEGRATE_MILLIS);
        if (value.isNIL() || !isValue(c, value, S.Integrate)) {
          return F.NIL;
        }
        sum.append(piece.reversed ? F.Negate(value) : value);
      }
    }
    return confirmed(c, simplify(c, sum), false);
  }

  /**
   * <code>ComplexExpand</code> writes <code>Abs(u)</code> as <code>Sqrt(Re(u)^2+Im(u)^2)</code>:
   * <code>Sqrt((1-Cos(t))^2+Sin(t)^2)</code> on the unit circle, which is
   * <code>Sqrt(2-2*Cos(t))</code>. A simpler radicand shows the points where the antiderivative is
   * not smooth.
   *
   * @return {@link F#NIL} if no radicand became simpler
   */
  private static @AllowNIL IExpr simplifiedRadicands(Call c, IExpr g, ISymbol t) {
    final boolean[] changed = {false};
    IExpr result = F.subst(g, x -> {
      if (x.isPower() && !x.exponent().isInteger() && x.exponent().isFree(t)
          && !x.base().isFree(t)) {
        final IExpr base = x.base();
        IExpr simplified = c.timed(() -> c.eval(F.Simplify(base)), SIMPLIFY_MILLIS);
        if (simplified.isPresent() && simplified.leafCount() < base.leafCount()) {
          changed[0] = true;
          return F.Power(simplified, x.exponent());
        }
      }
      return F.NIL;
    });
    return changed[0] ? c.eval(result) : F.NIL;
  }

  private static @AllowNIL IExpr integratePiece(Call c, IExpr integrand, IAST range) {
    IExpr result = c.eval(F.Integrate(integrand, range));
    return isValue(c, result, S.Integrate) ? result : F.NIL;
  }

  /**
   * On a circle around the origin with <code>(2*k-1)*Pi &lt;= t &lt;= (2*k+1)*Pi</code> the
   * principal logarithm of <code>r*E^(I*t)</code> is <code>Log(r) + I*(t-2*k*Pi)</code>.
   */
  private static IExpr logarithmOnCircle(Call c, ContourPath.Piece piece, int turn) {
    final IExpr radius = piece.radius();
    final IExpr angle = turn == 0 ? piece.t : F.Subtract(piece.t, F.Times(F.ZZ(2 * turn), S.Pi));
    return F.subst(c.f, x -> {
      if (x.isLog() && x.first().equals(c.z)) {
        return F.Plus(F.Log(radius), F.Times(F.CI, angle));
      }
      if (x.isPower() && x.base().equals(c.z) && !x.exponent().isInteger()
          && x.exponent().isFree(c.z)) {
        return F.Times(F.Power(radius, x.exponent()),
            F.Exp(F.Times(F.CI, x.exponent(), angle)));
      }
      return F.NIL;
    });
  }

  private static IExpr simplify(Call c, IExpr result) {
    if (!result.isFree(S.Root)) {
      // a sum over the roots of a polynomial stays as it is
      return c.eval(result);
    }
    if (c.ctx.parameters.isEmpty()) {
      return ResidueIntegration.simplify(c.ctx, result);
    }
    c.ctx.simplifyDeadline =
        System.currentTimeMillis() + MachineProfile.millis(SIMPLIFY_MILLIS);
    IExpr evaluated = c.eval(result);
    IExpr simplified = ResidueIntegration.bounded(c.ctx, F.Simplify(evaluated));
    return simplified.isPresent() ? simplified : evaluated;
  }

  // --------------------------------------------------------------------------------------------
  // numerical check and numerical integration
  // --------------------------------------------------------------------------------------------

  /**
   * The result if it agrees with the numerical integral at a sample of the parameters.
   *
   * @param proven keep a result for which no numerical reference can be computed
   */
  private static @AllowNIL IExpr confirmed(Call c, IExpr result, boolean proven) {
    if (result.isNIL() || !result.isSpecialsFree() || !result.isFree(c.z)) {
      return F.NIL;
    }
    if (proven && c.nearPath) {
      return result;
    }
    for (ContourPath.Piece piece : c.path.pieces()) {
      if (!result.isFree(piece.t)) {
        return F.NIL;
      }
    }
    final List<IAST> samples = samples(c, c.ctx.assumptions, S.True);
    if (samples.isEmpty()) {
      return proven ? result : F.NIL;
    }
    final IExpr.COMPARE_TERNARY agrees = compare(c, result, samples.get(0));
    if (agrees == IExpr.COMPARE_TERNARY.UNDECIDABLE) {
      return proven ? result : F.NIL;
    }
    return agrees == IExpr.COMPARE_TERNARY.TRUE ? result : F.NIL;
  }

  /** Whether the value of one case agrees with the numerical integral at a point of the case. */
  private static boolean confirm(Call c, IExpr result, IExpr assumptions, IExpr condition) {
    final List<IAST> samples = samples(c, assumptions, condition);
    if (samples.isEmpty()) {
      return true;
    }
    return compare(c, result, samples.get(0)) != IExpr.COMPARE_TERNARY.FALSE;
  }

  /** Values of the parameters which satisfy the assumptions and the condition. */
  private static List<IAST> samples(Call c, IExpr assumptions, IExpr condition) {
    if (c.ctx.parameters.isEmpty()) {
      return Collections.singletonList((IAST) F.CEmptyList);
    }
    final IAssumptions engineAssumptions = c.engine.getAssumptions();
    try {
      c.engine.setAssumptions(null);
      final int size = c.ctx.parameters.size();
      for (int attempt = 0; attempt < 4 * SAMPLES.length; attempt++) {
        IASTAppendable rules = F.ListAlloc(size);
        for (int i = 0; i < size; i++) {
          int index = (attempt + 3 * i + (attempt / SAMPLES.length) * i) % SAMPLES.length;
          rules.append(F.Rule(c.ctx.parameters.get(i), SAMPLES[index]));
        }
        if (holds(c, assumptions, rules) && holds(c, condition, rules)) {
          return Collections.singletonList((IAST) rules);
        }
      }
      return Collections.emptyList();
    } finally {
      c.engine.setAssumptions(engineAssumptions);
    }
  }

  private static boolean holds(Call c, IExpr condition, IAST rules) {
    return !condition.isPresent() || c.eval(F.subst(condition, rules)).isTrue();
  }

  /**
   * Whether <code>result</code> agrees with the numerical integral at <code>sample</code>;
   * <code>UNDECIDABLE</code> if there is no numerical value of one of the two sides.
   */
  private static IExpr.COMPARE_TERNARY compare(Call c, IExpr result, IAST sample) {
    final Complex value = c.ctx.numeric(result, sample);
    if (value == null) {
      return IExpr.COMPARE_TERNARY.UNDECIDABLE;
    }
    final Complex reference = quadrature(c, sample);
    if (reference == null) {
      return IExpr.COMPARE_TERNARY.UNDECIDABLE;
    }
    final double tolerance = c.passages.isEmpty() ? 1e-6 : 5e-3;
    return value.subtract(reference).norm() <= tolerance * (1.0 + reference.norm())
        ? IExpr.COMPARE_TERNARY.TRUE
        : IExpr.COMPARE_TERNARY.FALSE;
  }

  private static Complex quadrature(Call c, IAST sample) {
    final Complex[] result = new Complex[1];
    c.timed(() -> {
      result[0] = quadrature(c.f, c.z, c.path, sample, c.passages, c.removableOnPath, c.engine);
      return F.NIL;
    }, NUMERIC_MILLIS);
    return result[0];
  }

  /**
   * The integral along the path by an adaptive quadrature in machine precision.
   *
   * @param passages <code>{piece, parameter}</code> of singularities whose neighbourhood is left
   *        out on both sides, for a principal value
   * @param removable take the value next to a node at which the integrand has none
   * @return <code>null</code> if the quadrature does not converge
   */
  private static Complex quadrature(IExpr f, ISymbol z, ContourPath path, IAST sample,
      List<double[]> passages, boolean removable, EvalEngine engine) {
    final double distance = 1e-4;
    Complex sum = Complex.ZERO;
    final List<ContourPath.Piece> pieces = path.pieces();
    for (int i = 0; i < pieces.size(); i++) {
      final ContourPath.Piece piece = pieces.get(i);
      final IExpr g = F.subst(piece.pullback(f, z, engine), sample);
      final Complex lower = ContourPath.numeric(F.subst(piece.a, sample), engine);
      final Complex upper = ContourPath.numeric(F.subst(piece.b, sample), engine);
      if (lower == null || upper == null) {
        return null;
      }
      final Map<Double, Complex> cache = new HashMap<Double, Complex>();
      final DoubleFunction<Complex> integrand = t -> cache.computeIfAbsent(t, x -> {
        engine.checkTimeLimit();
        Complex value = ContourPath.numeric(F.subst(g, piece.t, F.num(x)), engine);
        if (value == null) {
          value = removable ? ContourPath.numeric(F.subst(g, piece.t, F.num(x + 1e-7)), engine)
              : boundedLimit(g, piece.t, x, engine);
        }
        return value == null ? Complex.NaN : value;
      });
      // the parts of the parameter range between the neighbourhoods which are left out
      final List<double[]> cuts = new ArrayList<double[]>();
      for (double[] passage : passages) {
        if ((int) passage[0] == i) {
          IExpr speed = F.subst(engine.evaluate(F.D(piece.z, piece.t)), piece.t,
              F.num(passage[1]));
          Complex v = ContourPath.numeric(F.subst(speed, sample), engine);
          if (v == null || v.norm() == 0.0) {
            return null;
          }
          double width = distance / v.norm();
          cuts.add(new double[] {passage[1] - width, passage[1] + width});
        }
      }
      // split at the branch cuts, where the integrand jumps
      for (double crossing : piece.branchCrossings(F.subst(f, sample), z, engine)) {
        cuts.add(new double[] {crossing, crossing});
      }
      cuts.sort((x, y) -> Double.compare(x[0], y[0]));
      Complex total = Complex.ZERO;
      double from = lower.getReal();
      for (int k = 0; k <= cuts.size(); k++) {
        double to = k == cuts.size() ? upper.getReal() : cuts.get(k)[0];
        if (to > from) {
          Complex part = integrate(integrand, from, to);
          if (part == null) {
            return null;
          }
          total = total.add(part);
        }
        if (k < cuts.size()) {
          from = Math.max(from, cuts.get(k)[1]);
        }
      }
      sum = piece.reversed ? sum.subtract(total) : sum.add(total);
    }
    return sum;
  }

  /**
   * The value of <code>g</code> next to a parameter <code>x</code> at which it has none, if
   * <code>x</code> looks like a removable singularity: the values on both sides agree and don't grow
   * when <code>x</code> is approached.
   *
   * @return <code>null</code> at a pole or a jump
   */
  private static Complex boundedLimit(IExpr g, ISymbol t, double x, EvalEngine engine) {
    final double[] steps = {1e-5, 1e-7};
    Complex[] left = new Complex[2];
    Complex[] right = new Complex[2];
    for (int k = 0; k < 2; k++) {
      left[k] = ContourPath.numeric(F.subst(g, t, F.num(x - steps[k])), engine);
      right[k] = ContourPath.numeric(F.subst(g, t, F.num(x + steps[k])), engine);
      if (left[k] == null || right[k] == null) {
        return null;
      }
    }
    final Complex value = left[1].add(right[1]).divide(2.0);
    final double scale = 1.0 + value.norm();
    if (left[1].subtract(right[1]).norm() > 1e-4 * scale
        || left[0].subtract(value).norm() > 1e-3 * scale
        || right[0].subtract(value).norm() > 1e-3 * scale) {
      return null;
    }
    return value;
  }

  private static Complex integrate(DoubleFunction<Complex> f, double a, double b) {
    final GaussKronrod rule = new GaussKronrod(1e-11, 1e-11, 20000);
    final Quadrature.QuadratureResult re = rule.integrate(t -> f.apply(t).getReal(), a, b);
    final Quadrature.QuadratureResult im = rule.integrate(t -> f.apply(t).getImaginary(), a, b);
    if (!accepted(re, im) || !accepted(im, re)) {
      return null;
    }
    return new Complex(re.estimate, im.estimate);
  }

  private static boolean accepted(Quadrature.QuadratureResult result,
      Quadrature.QuadratureResult other) {
    if (!Double.isFinite(result.estimate)) {
      return false;
    }
    double scale = 1.0 + Math.abs(result.estimate)
        + (Double.isFinite(other.estimate) ? Math.abs(other.estimate) : 0.0);
    return result.error <= 1e-7 * scale
        && result.status != Quadrature.QuadratureResult.STATUS_DIVERGENT;
  }

  /**
   * The numerical integral along the path.
   *
   * @param precision the decimal digits of an arbitrary precision computation, or <code>-1</code>
   *        for machine numbers
   * @return {@link F#NIL} if the integral can't be computed
   */
  public static @AllowNIL IExpr numeric(IExpr f, ISymbol z, ContourPath path, long precision,
      EvalEngine engine) {
    if (precision <= 0) {
      Complex value =
          quadrature(f, z, path, F.CEmptyList, Collections.<double[]>emptyList(), false, engine);
      if (value == null) {
        return F.NIL;
      }
      double im = value.getImaginary();
      double re = value.getReal();
      double scale = 1e-13 * Math.max(1.0, value.norm());
      if (Math.abs(re) < scale) {
        re = 0.0;
      }
      return Math.abs(im) < scale ? F.num(re) : F.complexNum(re, im);
    }
    IASTAppendable sum = F.PlusAlloc(path.pieces().size());
    for (ContourPath.Piece piece : path.pieces()) {
      engine.checkTimeLimit();
      IExpr g = engine.evaluate(piece.pullback(f, z, engine));
      IExpr value = engine.evaluate(F.ternaryAST3(S.NIntegrate, g,
          F.List(piece.t, piece.a, piece.b), F.Rule(S.WorkingPrecision, F.ZZ(precision))));
      if (!value.isNumber()) {
        return F.NIL;
      }
      sum.append(piece.reversed ? F.Negate(value) : value);
    }
    return engine.evaluate(sum.oneIdentity0());
  }

  /**
   * Whether a pole of the exact integrand lies on the exact path, which makes the integral
   * divergent.
   */
  public static boolean isDivergent(IExpr f, ISymbol z, ContourPath path, EvalEngine engine) {
    Call c = new Call(f, z, path, F.NIL, false, F.CEmptyList, engine);
    if (!c.ctx.parameters.isEmpty()) {
      return false;
    }
    IExpr[] parts = ResidueIntegration.rational(c.ctx, f, z);
    if (parts == null) {
      return false;
    }
    ResidueIntegration.Poles poles = ResidueIntegration.roots(c.ctx, parts[1], z);
    if (poles == null) {
      return false;
    }
    for (int i = 0; i < poles.size(); i++) {
      ContourPath.Location location = path.locate(poles.get(i).root, engine);
      if (location != null && location.onPath() && poleOrder(c, poles.get(i).root, parts, poles, i) > 0) {
        return true;
      }
    }
    return false;
  }
}
