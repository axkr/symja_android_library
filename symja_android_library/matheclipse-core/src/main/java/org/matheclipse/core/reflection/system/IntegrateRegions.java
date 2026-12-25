package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.List;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.MachineProfile;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.eval.util.RegionPrimitives;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.IntervalDataSym;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Exact integrals over regions: <code>Integrate(f, {x,y,...} ∈ region)</code>. A polynomial is
 * integrated with the moments of the region, any other function with iterated integrals over a
 * parametrization of the region or over its cylindrical cells, which {@link NIntegrateRegions}
 * finds. A lower dimensional region like a curve or a surface is measured by its arc length or
 * area.
 */
final class IntegrateRegions {

  /** The largest result which is simplified. */
  private static final int MAX_SIMPLIFY_LEAFCOUNT = 250;

  /** The time limit in milliseconds for the proof that a parametrization is one-to-one. */
  private static final long ONE_TO_ONE_MILLIS = 5_000L;

  /** The time limit in milliseconds for the projection of a region to a coordinate axis. */
  private static final long PROJECTION_MILLIS = 5_000L;

  private final IAST call;
  private final IExpr f;
  private final IAST variables;
  private final EvalEngine engine;

  private IntegrateRegions(IAST call, IExpr f, IAST variables, EvalEngine engine) {
    this.call = call;
    this.f = f;
    this.variables = variables;
    this.engine = engine;
  }

  /**
   * The integral <code>call</code> of <code>f</code> over the region specification
   * <code>spec</code>.
   *
   * @return {@link F#NIL} if the region or an iterated integral isn't supported
   */
  static @AllowNIL IExpr integrate(IAST call, IExpr f, IAST spec, EvalEngine engine) {
    final int dimension = RegionQ.isNoRegion(spec.arg2()) ? 0
        : engine.evalQuiet(F.unaryAST1(S.RegionEmbeddingDimension, spec.arg2())).toIntDefault();
    if (dimension > 0 && spec.arg1().isSymbol() && spec.arg2().isAST()) {
      return overVector(call, f, spec.arg1(), spec.arg2(), dimension, engine);
    }
    final IAST variables = spec.arg1().isList() ? (IAST) spec.arg1() : F.List(spec.arg1());
    if (dimension == 0 || dimension > 0 && dimension != variables.argSize()) {
      // Invalid integration variable or limit(s) in `1`.
      return Errors.printMessage(S.Integrate, "ilim", F.List(F.HoldForm(spec)), engine);
    }
    return new IntegrateRegions(call, f, variables, engine)
        .overRegion(RegionPrimitives.normalizedRegion(spec.arg2()));
  }

  /**
   * The integral over the points <code>x</code> of a region, which are vectors: a function with a
   * vector or matrix as value is integrated in each component.
   */
  private static @AllowNIL IExpr overVector(IAST call, IExpr f, IExpr x, IExpr region,
      int dimension, EvalEngine engine) {
    final IASTAppendable point = F.ListAlloc(dimension);
    for (int i = 1; i <= dimension; i++) {
      point.append(F.Dummy(x.toString() + i));
    }
    final IExpr integral =
        components(call, engine.evaluate(F.subst(f, x, point)), point, region, engine);
    return integral.isPresent() && integral.isFree(t -> point.exists(p -> p.equals(t)), true) ? integral : F.NIL;
  }

  private static @AllowNIL IExpr components(IAST call, IExpr value, IAST point, IExpr region,
      EvalEngine engine) {
    if (!value.isList()) {
      final IAST spec = F.Element(point, region);
      return integrate(call.setAtCopy(1, value).setAtCopy(2, spec), value, spec, engine);
    }
    final IASTAppendable result = F.ListAlloc(value.argSize());
    for (IExpr component : (IAST) value) {
      final IExpr integral = components(call, component, point, region, engine);
      if (integral.isNIL()) {
        return F.NIL;
      }
      result.append(integral);
    }
    return result;
  }

  /** The integral of <code>f</code> over a region with the names of its variables. */
  private static @AllowNIL IExpr integrate(IExpr f, IAST variables, IExpr region,
      EvalEngine engine) {
    final IAST spec = F.Element(variables, region);
    return new IntegrateRegions(F.Integrate(f, spec), f, variables, engine).overRegion(region);
  }

  /**
   * The integral <code>Integrate(f*Boole(condition), {x,a,b}, {y,c,d}, ...)</code> with a condition
   * on more than one of the variables.
   *
   * @param ranges the integral with the ranges of the variables
   * @return {@link F#NIL} if the integrand isn't of this form or the integral isn't found
   */
  static @AllowNIL IExpr integrateBoole(IExpr integrand, IAST ranges, IAST options,
      EvalEngine engine) {
    final IAST factors = integrand.isTimes() ? (IAST) integrand : F.Times(integrand);
    final int index = factors.indexOf(x -> x.isAST(S.Boole, 2));
    if (index < 0) {
      return F.NIL;
    }
    final IExpr condition = factors.get(index).first();
    final IExpr f = factors.removeAtCopy(index).oneIdentity1();
    final IASTAppendable variables = F.ListAlloc(ranges.argSize());
    final IASTAppendable conditions = F.And();
    conditions.append(condition);
    int dependent = 0;
    boolean negative = false;
    for (int i = 2; i < ranges.size(); i++) {
      final IExpr range = engine.evaluate(ranges.get(i));
      if (!range.isList3() || !range.first().isVariable()) {
        return F.NIL;
      }
      IExpr lower = range.second();
      IExpr upper = range.getAt(3);
      if (!engine.evalTrue(F.LessEqual(lower, upper))) {
        if (!engine.evalTrue(F.Greater(lower, upper))) {
          return F.NIL;
        }
        // the integral with the bounds in the other order has the other sign
        lower = upper;
        upper = range.second();
        negative = !negative;
      }
      final IExpr x = range.first();
      if (!condition.isFree(x)) {
        dependent++;
      }
      variables.append(x);
      if (!lower.isNegativeInfinity()) {
        conditions.append(F.GreaterEqual(x, lower));
      }
      if (!upper.isInfinity()) {
        conditions.append(F.LessEqual(x, upper));
      }
    }
    if (dependent < 2 || !f.isFree(S.Boole)) {
      return F.NIL;
    }
    final IAST region = F.binaryAST2(S.ImplicitRegion, conditions, variables);
    final IASTAppendable call = F.ast(S.Integrate, options.argSize() + 2);
    call.append(f);
    call.append(F.Element(variables, region));
    call.appendArgs(options);
    final IExpr result = new IntegrateRegions(call, f, variables, engine).overRegion(region);
    return negative && result.isPresent() ? engine.evaluate(F.Negate(result)) : result;
  }

  /**
   * The measure of an <code>ImplicitRegion</code> or <code>ParametricRegion</code>.
   *
   * @param dimension the needed number of variables or parameters, or <code>0</code> for any one
   */
  static @AllowNIL IExpr measure(IExpr region, int dimension, EvalEngine engine) {
    final IAST names = names(region, engine);
    if (names.isNIL() || dimension > 0 && !(region.second().isList()
        && region.second().argSize() == dimension)) {
      return F.NIL;
    }
    return integrate(F.C1, names, region, engine);
  }

  /** The centroid of an <code>ImplicitRegion</code> or <code>ParametricRegion</code>. */
  static @AllowNIL IExpr centroid(IExpr region, EvalEngine engine) {
    final IAST names = names(region, engine);
    if (names.isNIL()) {
      return F.NIL;
    }
    final IExpr measure = integrate(F.C1, names, region, engine);
    if (measure.isNIL() || measure.isZero() || !measure.isSpecialsFree()) {
      return F.NIL;
    }
    final IASTAppendable result = F.ListAlloc(names.argSize());
    for (IExpr name : names) {
      final IExpr moment = integrate(name, names, region, engine);
      if (moment.isNIL()) {
        return F.NIL;
      }
      result.append(F.Simplify(F.Divide(moment, measure)));
    }
    return engine.evaluate(result);
  }

  /** The smallest and the largest coordinates of an <code>ImplicitRegion</code>. */
  static @AllowNIL IExpr bounds(IExpr region, EvalEngine engine) {
    final IAST names = names(region, engine);
    if (names.isNIL() || !region.isAST(S.ImplicitRegion)) {
      return F.NIL;
    }
    final IASTAppendable result = F.ListAlloc(names.argSize());
    for (IExpr name : names) {
      final IASTAppendable range = F.ListAlloc(2);
      for (IExpr head : new IExpr[] {S.MinValue, S.MaxValue}) {
        final IExpr value =
            engine.evalQuiet(F.binaryAST2(head, F.List(name, region.first()), names));
        if (!isBound(value, engine)) {
          break;
        }
        range.append(value);
      }
      final IExpr interval =
          range.argSize() == 2 ? range : projection(region.first(), name, names, engine);
      if (interval.isNIL()) {
        return F.NIL;
      }
      result.append(interval);
    }
    return result;
  }

  private static boolean isBound(IExpr value, EvalEngine engine) {
    return value.isInfinity() || value.isNegativeInfinity()
        || value.isNumericFunction(true) && engine.evalN(value).isReal();
  }

  /** The bounds of the values of one coordinate for which the other coordinates exist. */
  private static @AllowNIL IExpr projection(IExpr condition, IExpr name, IAST names,
      EvalEngine engine) {
    final IAST others = names.removeIf(x -> x.equals(name));
    if (others.isEmpty()) {
      return F.NIL;
    }
    final IExpr shadow = TimeLimits.callOrNil(engine,
        () -> engine.evalQuiet(F.Reduce(F.Exists(others, condition), name, S.Reals)),
        MachineProfile.millis(PROJECTION_MILLIS));
    if (shadow.isTrue()) {
      return F.List(F.CNInfinity, F.CInfinity);
    }
    if (!shadow.isPresent() || !shadow.isFree(S.Reduce) || !shadow.isFree(S.Exists)) {
      return F.NIL;
    }
    final IAST intervals = IntervalDataSym.toIntervalData(shadow, name, engine, false);
    if (!intervals.isPresent() || !intervals.isIntervalData() || intervals.isEmpty()) {
      return F.NIL;
    }
    final IExpr lower = intervals.arg1().first();
    final IExpr upper = intervals.last().getAt(4);
    return isBound(lower, engine) && isBound(upper, engine) ? F.List(lower, upper) : F.NIL;
  }

  private static @AllowNIL IAST names(IExpr region, EvalEngine engine) {
    if (region.isAST(S.ImplicitRegion, 3) && region.second().isList()
        && ((IAST) region.second()).forAll(x -> x.isVariable())) {
      return (IAST) region.second();
    }
    if (region.isAST(S.ParametricRegion, 3)) {
      final int n =
          engine.evalQuiet(F.unaryAST1(S.RegionEmbeddingDimension, region)).toIntDefault();
      if (n > 0) {
        final IASTAppendable names = F.ListAlloc(n);
        for (int i = 0; i < n; i++) {
          names.append(F.Dummy("x" + i));
        }
        return names;
      }
    }
    return F.NIL;
  }

  private @AllowNIL IExpr overRegion(IExpr region) {
    if (!region.isAST()) {
      return F.NIL;
    }
    final int n = variables.argSize();
    final IAST reg = (IAST) region;
    if (reg.isAST(S.EmptyRegion, 2)) {
      return F.C0;
    }
    if (reg.isAST(S.Point, 2)) {
      return overPoints(reg);
    }
    if (reg.isAST(S.Interval) && n == 1) {
      final IASTAppendable sum = F.PlusAlloc(reg.argSize());
      for (IExpr part : reg) {
        if (!part.isList2()) {
          return F.NIL;
        }
        sum.append(iterated(f, F.List(variables.arg1(), part.first(), part.second())));
      }
      return value(sum);
    }
    if (reg.isAST(S.FullRegion, 2)) {
      final IExpr[] ranges = new IExpr[n];
      for (int i = 0; i < n; i++) {
        ranges[i] = F.List(variables.get(i + 1), F.CNInfinity, F.CInfinity);
      }
      return value(iterated(f, ranges));
    }
    if (reg.isAST(S.Circle, 3) && reg.arg2().isList2() && f.isFree(variables::contains, true)) {
      return engine
          .evaluate(F.Times(f, RegionPrimitives.ellipsePerimeter(reg.arg2(), engine)));
    }
    final IExpr byMoments = moments(reg);
    if (byMoments.isPresent()) {
      return byMoments;
    }
    if (f.has(x -> x.isAST() && !(x.topHead() instanceof IBuiltInSymbol)
        && !x.isFree(variables::contains, true), false)) {
      // an unknown function of the variables
      return F.NIL;
    }
    final IExpr parametrized = parametrized(reg);
    if (parametrized.isPresent()) {
      return value(parametrized);
    }
    if (reg.isAST(S.ParametricRegion, 3) && !isCoveredOnce(reg)) {
      return F.NIL;
    }
    final List<IAST> pieces =
        NIntegrateRegions.pieces(withIntegrand(), f, variables, region, engine);
    if (pieces == null) {
      return F.NIL;
    }
    final IASTAppendable sum = F.PlusAlloc(pieces.size());
    for (IAST piece : pieces) {
      final IASTMutable simpler = piece.copy();
      simpler.set(1, F.Simplify(piece.arg1()));
      sum.append(simpler);
    }
    return value(sum);
  }

  /** Whether the map of the region is proved to reach every point only once. */
  private boolean isCoveredOnce(IAST region) {
    final NIntegrateRegions.ParametricMap parametric = NIntegrateRegions.parametricMap(region);
    return parametric != null && TimeLimits.callOrNil(engine,
        () -> F.booleSymbol(Parametrization.isOneToOne(parametric.map, parametric.parameters,
            parametric.ranges, engine)),
        MachineProfile.millis(ONE_TO_ONE_MILLIS)).isTrue();
  }

  private IAST withIntegrand() {
    return call.setAtCopy(1, f);
  }

  /** The value of the iterated integrals, if all of them have one. */
  private @AllowNIL IExpr value(IExpr integrals) {
    final IExpr result = engine.evalQuiet(integrals);
    if (result.isNIL() || !result.isFreeAST(S.Integrate) || result.isIndeterminate()
        || !result.isFree(variables::contains, true)) {
      return F.NIL;
    }
    return result.leafCount() > MAX_SIMPLIFY_LEAFCOUNT ? result
        : engine.evaluate(F.Simplify(result));
  }

  /** The iterated integral with the options of the call. */
  private IExpr iterated(IExpr integrand, IExpr... ranges) {
    final IASTAppendable integral = F.ast(S.Integrate, ranges.length + call.argSize());
    integral.append(integrand);
    for (IExpr range : ranges) {
      integral.append(range);
    }
    for (int i = 3; i < call.size(); i++) {
      integral.append(call.get(i));
    }
    return integral;
  }

  /** The sum over the points. */
  private @AllowNIL IExpr overPoints(IAST reg) {
    IAST points = RegionPrimitives.multiPoints(reg);
    if (points.isNIL()) {
      if (!reg.arg1().isList()) {
        return F.NIL;
      }
      points = F.List(reg.arg1());
    }
    final IASTAppendable sum = F.PlusAlloc(points.argSize());
    for (IExpr point : points) {
      if (!point.isList() || point.argSize() != variables.argSize()) {
        return F.NIL;
      }
      sum.append(at((IAST) point));
    }
    return engine.evaluate(sum);
  }

  private IExpr at(IAST point) {
    final IASTAppendable rules = F.ListAlloc(variables.argSize());
    for (int i = 1; i < variables.size(); i++) {
      rules.append(F.Rule(variables.get(i), point.get(i)));
    }
    return F.subst(f, rules);
  }

  /** The integral of a polynomial by the moments of the region. */
  private @AllowNIL IExpr moments(IAST region) {
    if (!engine.evalTrue(F.PolynomialQ(f, variables))) {
      return F.NIL;
    }
    final IExpr rules = engine.evaluate(F.binaryAST2(S.CoefficientRules, f, variables));
    if (!rules.isListOfRules(false)) {
      return F.NIL;
    }
    final IASTAppendable sum = F.PlusAlloc(rules.argSize());
    for (IExpr rule : (IAST) rules) {
      final int[] exponents = RegionMoment.toExponents(rule.first());
      final IExpr moment = exponents == null ? F.NIL
          : RegionPrimitives.regionMoment(region, exponents, engine);
      if (moment.isNIL()) {
        return F.NIL;
      }
      sum.append(F.Times(rule.second(), moment));
    }
    final IExpr integral = engine.evaluate(sum);
    // a polynomial in the parameters of the region is written with all its terms
    return engine.evalTrue(F.PolynomialQ(integral, new VariablesSet(integral).getVarList()))
        ? engine.evaluate(F.Expand(integral))
        : integral;
  }

  /** The iterated integral over a parametrization with symbolic centers and radii. */
  private @AllowNIL IExpr parametrized(IAST reg) {
    final int n = variables.argSize();
    final ISymbol rho = F.Dummy("ρ");
    final ISymbol theta = F.Dummy("θ");
    final ISymbol phi = F.Dummy("φ");
    final IAST turn = F.List(theta, F.C0, F.C2Pi);
    final IAST unit = F.List(rho, F.C0, F.C1);

    if (reg.isAST(S.Rectangle) || reg.isAST(S.Cuboid)) {
      final IAST corners = RegionPrimitives.boxCorners(reg);
      if (corners == null || !corners.isPresent() || !corners.isList2()
          || corners.first().argSize() != n) {
        return F.NIL;
      }
      final IExpr[] ranges = new IExpr[n];
      for (int i = 0; i < n; i++) {
        ranges[i] = F.List(variables.get(i + 1), corners.first().getAt(i + 1),
            corners.second().getAt(i + 1));
      }
      return iterated(f, ranges);
    }

    if (n == 2 && (reg.isAST(S.Disk) || reg.isAST(S.Circle))) {
      final RegionPrimitives.DiskSpec disk = RegionPrimitives.parseDisk(reg);
      if (disk == null || !disk.center.isList2()) {
        return F.NIL;
      }
      final IExpr from = disk.t1 == null || disk.t1.isNIL() ? F.C0 : disk.t1;
      final IExpr to = disk.t2 == null || disk.t2.isNIL() ? F.C2Pi : disk.t2;
      return planar(disk.center, disk.r1, disk.r2, F.List(theta, from, to), unit,
          reg.isAST(S.Circle));
    }

    if (reg.isAST(S.Ball) || reg.isAST(S.Sphere) || reg.isAST(S.Ellipsoid)) {
      IExpr center = F.NIL;
      IExpr radius = F.C1;
      if (reg.isAST(S.Ellipsoid)) {
        if (reg.argSize() != 2) {
          return F.NIL;
        }
        center = reg.arg1();
        radius = reg.arg2();
      } else {
        final RegionPrimitives.BallSpec ball = RegionPrimitives.parseBall(reg);
        if (ball == null) {
          return F.NIL;
        }
        center = ball.center;
        radius = ball.radius;
      }
      if (!center.isList() || center.argSize() != n || radius.isList()
          && (radius.argSize() != n || reg.isAST(S.Sphere) || radius.isListOfLists())) {
        return F.NIL;
      }
      final IExpr[] radii = new IExpr[n];
      for (int i = 0; i < n; i++) {
        radii[i] = radius.isList() ? radius.getAt(i + 1) : radius;
      }
      if (n == 2) {
        return planar(center, radii[0], radii[1], turn, unit, reg.isAST(S.Sphere));
      }
      if (n != 3) {
        return F.NIL;
      }
      final boolean surface = reg.isAST(S.Sphere);
      final IExpr r = surface ? F.C1 : rho;
      final IAST point = F.List(
          F.Plus(center.getAt(1), F.Times(radii[0], r, F.Sin(phi), F.Cos(theta))),
          F.Plus(center.getAt(2), F.Times(radii[1], r, F.Sin(phi), F.Sin(theta))),
          F.Plus(center.getAt(3), F.Times(radii[2], r, F.Cos(phi))));
      if (surface) {
        return iterated(integrand(point, F.Times(F.Sqr(radii[0]), F.Sin(phi)), rho, phi),
            F.List(phi, F.C0, S.Pi), turn);
      }
      return iterated(
          integrand(point, F.Times(radii[0], radii[1], radii[2], F.Sqr(rho), F.Sin(phi)), rho,
              phi),
          unit, F.List(phi, F.C0, S.Pi), turn);
    }

    if (n == 3 && (reg.isAST(S.Cylinder) || reg.isAST(S.Cone))) {
      final RegionPrimitives.AxisSpec axis = RegionPrimitives.parseAxisRegion(reg);
      if (axis == null || !axis.base.isList3() || !axis.tip.isList3()) {
        return F.NIL;
      }
      final IExpr direction = engine.evaluate(F.Subtract(axis.tip, axis.base));
      final IAST[] frame = frame(direction);
      if (frame == null) {
        return F.NIL;
      }
      final ISymbol h = F.Dummy("h");
      final IExpr shrink = reg.isAST(S.Cone) ? F.Subtract(F.C1, h) : F.C1;
      final IExpr radius = F.Times(axis.radius, shrink);
      final IExpr point = engine.evaluate(F.Plus(axis.base, F.Times(h, direction),
          F.Times(radius, rho, F.Cos(theta), frame[0]),
          F.Times(radius, rho, F.Sin(theta), frame[1])));
      if (!point.isList3()) {
        return F.NIL;
      }
      return iterated(
          integrand((IAST) point, F.Times(F.Norm(direction), F.Sqr(radius), rho), rho, phi),
          F.List(h, F.C0, F.C1), unit, turn);
    }

    if ((reg.isAST(S.Parallelogram, 3) || reg.isAST(S.Parallelepiped, 3))
        && reg.arg1().argSize() == n && reg.arg2().isList() && reg.arg2().argSize() <= n) {
      final List<IAST> pieces =
          NIntegrateRegions.parallelepiped(withIntegrand(), f, variables, reg, engine);
      return pieces == null || pieces.isEmpty() ? F.NIL : pieces.get(0);
    }
    return F.NIL;
  }

  /** An ellipse or, as <code>curve</code>, its boundary. */
  private IExpr planar(IExpr center, IExpr rx, IExpr ry, IAST angles, IAST unit, boolean curve) {
    final IExpr theta = angles.arg1();
    final IExpr rho = unit.arg1();
    final IExpr r = curve ? F.C1 : rho;
    final IAST point = F.List(F.Plus(center.first(), F.Times(rx, r, F.Cos(theta))),
        F.Plus(center.second(), F.Times(ry, r, F.Sin(theta))));
    if (curve) {
      final IExpr element = rx.equals(ry) ? rx
          : F.Sqrt(F.Plus(F.Sqr(F.Times(rx, F.Sin(theta))), F.Sqr(F.Times(ry, F.Cos(theta)))));
      return iterated(integrand(point, element, rho, rho), angles);
    }
    return iterated(integrand(point, F.Times(rx, ry, rho), rho, rho), unit, angles);
  }

  /** The integrand at <code>point</code> times the volume element. */
  private IExpr integrand(IAST point, IExpr element, IExpr rho, IExpr phi) {
    return engine.evaluate(F.Simplify(F.Times(at(point), element),
        F.And(F.Greater(rho, F.C0), F.Greater(phi, F.C0))));
  }

  /** Two unit vectors orthogonal to the direction and to each other. */
  private IAST[] frame(IExpr direction) {
    if (!direction.isList3() || !((IAST) direction).forAll(x -> x.isNumericFunction(true))) {
      return null;
    }
    // the coordinate axis which is the farthest from the direction
    int smallest = 1;
    double size = Double.POSITIVE_INFINITY;
    for (int i = 1; i <= 3; i++) {
      final double component = Math.abs(engine.evalN(direction.getAt(i)).evalfNaN());
      if (component < size) {
        size = component;
        smallest = i;
      }
    }
    final IExpr first = engine.evaluate(F.unaryAST1(S.Normalize,
        F.Cross(direction, F.List(smallest == 1 ? F.C1 : F.C0, smallest == 2 ? F.C1 : F.C0,
            smallest == 3 ? F.C1 : F.C0))));
    final IExpr second = engine.evaluate(F.unaryAST1(S.Normalize, F.Cross(direction, first)));
    return first.isList3() && second.isList3() ? new IAST[] {(IAST) first, (IAST) second} : null;
  }
}
