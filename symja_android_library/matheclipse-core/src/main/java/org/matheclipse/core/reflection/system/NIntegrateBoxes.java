package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.List;
import org.hipparchus.analysis.integration.gauss.GaussIntegrator;
import org.hipparchus.analysis.integration.gauss.GaussIntegratorFactory;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.generic.MultiVariateNumerical;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Multidimensional <code>NIntegrate(f, {x1, a1, b1}, ..., {xn, an, bn})</code> over a box with
 * constant bounds, without nesting a rule per variable, which costs the product of the rules'
 * points:
 * <ul>
 * <li>a <b>separable</b> integrand - a product of factors in disjoint sets of variables, where
 * <code>E^(s1(x) + s2(y))</code> counts as <code>E^s1(x) * E^s2(y)</code> - is the product of the
 * integrals of its factors, each over its own variables; a variable which no factor contains
 * contributes the length of its range. A real integrand with one factor <code>Cos(s1(x) +
 * s2(y))</code> or <code>Sin(...)</code> of such a sum is the real or imaginary part of the product
 * of the integrals with <code>E^(I*s1(x))</code>, ...</li>
 * <li>a <b>polynomial</b> over a finite box is integrated exactly by the tensor product of
 * Gauss-Legendre rules with <code>d/2 + 1</code> points for a variable of degree
 * <code>d</code>.</li>
 * <li>an integrand which is singular at <b>single points</b> of a finite box in two or three
 * dimensions, see {@link NIntegrateSingularPoints}.</li>
 * </ul>
 */
final class NIntegrateBoxes {

  /** The most samples of the tensor product rule for a polynomial. */
  private static final int MAX_TENSOR_POINTS = 200000;

  /** The most points of the Gauss-Legendre rule of one variable. */
  private static final int MAX_RULE_POINTS = 64;

  /** Returned when a part of the integral was computed and failed: stop, unevaluated. */
  static final IExpr FAILED = S.Null;

  private NIntegrateBoxes() {}

  /**
   * The integral of the evaluated <code>integrand</code> over the iterators of <code>call</code>
   * at positions <code>2 .. argSize</code>.
   *
   * <p>
   * At a <code>WorkingPrecision</code> of <code>workingPrecision > 0</code> digits a polynomial
   * over bounds which are polynomials in the outer variables is integrated exactly and then
   * numericalized, and the parts of a separable or radial integrand are integrated with the option.
   *
   * @return the value; {@link F#NIL} if the integrand is neither separable nor a polynomial or the
   *         bounds are not constant; {@link #FAILED} if a factor's integral has no value
   */
  static @AllowNIL IExpr integrate(IAST call, IExpr integrand, int argSize, long workingPrecision,
      EvalEngine engine) {
    final int n = argSize - 1;
    IAST[] iterators = new IAST[n];
    IASTAppendable variables = F.ListAlloc(n);
    for (int i = 0; i < n; i++) {
      IExpr iterator = call.get(i + 2);
      if (!iterator.isList3() || !iterator.first().isSymbol()) {
        return F.NIL;
      }
      if (variables.contains(iterator.first())) {
        // a variable integrated twice is left to the nested rules and their message
        return F.NIL;
      }
      iterators[i] = (IAST) iterator;
      variables.append(iterator.first());
    }
    for (IAST iterator : iterators) {
      IExpr a = iterator.arg2();
      IExpr b = iterator.arg3();
      if (NIntegrate.isEmptyRange(a, b, a.evalfNaN(), b.evalfNaN(), workingPrecision, engine)) {
        // an empty range, also from Infinity to Infinity, whose length isn't a difference
        return NIntegrate.zeroOfPrecision(workingPrecision);
      }
    }
    if (workingPrecision > 0L) {
      IExpr exact = exactPolynomial(integrand, variables, iterators, workingPrecision, engine);
      if (exact.isPresent()) {
        return exact;
      }
    }
    for (IAST iterator : iterators) {
      for (int k = 2; k <= 3; k++) {
        IExpr bound = iterator.get(k);
        if (!bound.isFree(x -> variables.contains(x), true)
            || !(bound.isNumericFunction(true) || bound.isInfinity()
                || bound.isNegativeInfinity())) {
          return F.NIL;
        }
      }
    }
    IExpr separated = separable(call, integrand, variables, iterators, workingPrecision, engine);
    if (separated.isPresent()) {
      return separated;
    }
    if (workingPrecision == 0L) {
      IExpr exact = polynomial(integrand, variables, iterators, engine);
      if (exact.isPresent()) {
        return exact;
      }
    }
    if (workingPrecision == 0L) {
      IExpr singular =
          NIntegrateSingularPoints.integrate(call, integrand, variables, iterators, engine);
      if (singular.isPresent()) {
        return singular;
      }
    }
    return radial(call, integrand, variables, iterators, workingPrecision, engine);
  }

  /**
   * A polynomial over finite bounds which are polynomials in the variables outside them,
   * integrated exactly and numericalized to <code>precision</code> digits.
   */
  private static @AllowNIL IExpr exactPolynomial(IExpr integrand, IAST variables,
      IAST[] iterators, long precision, EvalEngine engine) {
    if (!integrand.isPolynomial(variables)) {
      return F.NIL;
    }
    for (int i = 0; i < iterators.length; i++) {
      for (int k = 2; k <= 3; k++) {
        IExpr bound = iterators[i].get(k);
        if (bound.isDirectedInfinity() || !bound.isPolynomial(variables)
            || !isFreeOfLater(bound, variables, i)) {
          return F.NIL;
        }
      }
    }
    IASTAppendable integral = F.ast(S.Integrate, iterators.length + 1);
    integral.append(integrand);
    for (IAST iterator : iterators) {
      integral.append(iterator);
    }
    IExpr exact = engine.evalQuiet(integral);
    if (!exact.isNumericFunction(true) || !exact.isFree(S.Integrate)) {
      return F.NIL;
    }
    IExpr value = engine.evaluate(precision > 0L ? F.N(exact, F.ZZ(precision)) : F.N(exact));
    return value.isNumber() ? value : F.NIL;
  }

  /** Is <code>bound</code> free of the variable at index <code>i</code> and those after it. */
  private static boolean isFreeOfLater(IExpr bound, IAST variables, int i) {
    for (int j = i + 1; j <= variables.argSize(); j++) {
      if (!bound.isFree(variables.get(j))) {
        return false;
      }
    }
    return true;
  }

  /** The value of an evaluated product of numbers, numericalized if it is still exact. */
  private static IExpr numberValue(IExpr result, EvalEngine engine) {
    IExpr value = engine.evaluate(result);
    if (!value.isNumber() || value.isExactNumber()) {
      value = engine.evaluate(F.N(value));
    }
    return value.isNumber() ? value : FAILED;
  }

  /** The relative difference up to which samples of a radial integrand must agree. */
  private static final double RADIAL_TOLERANCE = 1.0e-12;

  /**
   * An integrand which depends on <code>r = Sqrt(x1^2 + ... + xn^2)</code> only, over ranges which
   * are each the whole line or a half line from 0: the radial integral
   * <code>2*Pi^(n/2)/Gamma(n/2) * Integrate(g(r)*r^(n-1), {r, 0, Infinity})</code>, halved for each
   * half line. Whether the integrand is radial is decided at sample points.
   */
  private static @AllowNIL IExpr radial(IAST call, IExpr integrand, IAST variables,
      IAST[] iterators, long workingPrecision, EvalEngine engine) {
    final int n = variables.argSize();
    int halfLines = 0;
    // the half widths of finite ranges [-a, a], [0, a] or [-a, 0], 0.0 for an infinite one
    double[] widths = new double[n];
    // the smallest finite half width and its exact value
    double smallest = Double.POSITIVE_INFINITY;
    IExpr smallestExact = F.NIL;
    double corner = 0.0;
    for (int i = 0; i < n; i++) {
      IExpr a = iterators[i].arg2();
      IExpr b = iterators[i].arg3();
      if (a.isNegativeInfinity() && b.isInfinity()) {
        continue;
      }
      if ((a.isZero() && b.isInfinity()) || (a.isNegativeInfinity() && b.isZero())) {
        halfLines++;
        continue;
      }
      if (a.isDirectedInfinity() || b.isDirectedInfinity()) {
        return F.NIL;
      }
      double lo = a.evalfNaN();
      double hi = b.evalfNaN();
      IExpr width;
      if (lo == 0.0 && hi > 0.0) {
        halfLines++;
        width = b;
      } else if (hi == 0.0 && lo < 0.0) {
        halfLines++;
        width = F.Negate(a);
      } else if (hi > 0.0 && lo == -hi) {
        width = b;
      } else {
        return F.NIL;
      }
      widths[i] = Math.max(Math.abs(lo), Math.abs(hi));
      corner += widths[i] * widths[i];
      if (widths[i] < smallest) {
        smallest = widths[i];
        smallestExact = width;
      }
    }
    final boolean bounded = smallestExact.isPresent();
    if (bounded && (integrand.isFree(h -> h == S.Boole || h == S.UnitStep
        || h == S.HeavisideTheta || h == S.Piecewise, true) || !allFinite(iterators))) {
      // over a box the integrand has to vanish outside a ball inside it; samples cannot show that
      // it vanishes on an infinite range
      return F.NIL;
    }
    ISymbol r = F.Dummy("r");
    IASTAppendable axis = F.ListAlloc(n);
    for (int i = 1; i <= n; i++) {
      axis.append(F.Rule(variables.get(i), i == 1 ? r : F.C0));
    }
    IExpr g = F.subst(integrand, axis);
    double[][] samples = {{0.37, -1.21, 0.58, 2.3}, {-0.83, 0.44, -1.7, 0.9},
        {1.9, 0.26, 0.71, -0.4}, {0.12, 0.31, -0.22, 0.09}};
    List<double[]> signs = signPatterns(iterators);
    for (double[] sample : samples) {
      double[] point = new double[n];
      for (int i = 0; i < n; i++) {
        point[i] = sample[i % sample.length] * (1.0 + 0.1 * (i / sample.length));
        if (widths[i] > 0.0) {
          // a sample inside the finite range
          point[i] *= widths[i] / 2.5;
        }
      }
      for (double[] sign : signs) {
        if (!isRadialAt(integrand, variables, g, r, point, sign, engine)) {
          return F.NIL;
        }
      }
    }
    if (bounded && (!vanishesBeyond(g, r, smallest, corner, engine)
        || !isRadialAtJumps(integrand, variables, iterators, g, r, corner, engine))) {
      return F.NIL;
    }
    IASTAppendable part = F.ast(S.NIntegrate, call.argSize());
    part.append(F.Times(g, F.Power(r, F.ZZ(n - 1))));
    part.append(F.List(r, F.C0, bounded ? smallestExact : F.CInfinity));
    appendOptions(part, call, n, workingPrecision);
    IExpr value = engine.evaluate(part);
    if (!value.isNumber()) {
      return FAILED;
    }
    // the surface of the unit sphere in n dimensions, halved for each half line
    IExpr surface = F.Times(F.C2, F.Power(S.Pi, F.QQ(n, 2)), F.Power(F.Gamma(F.QQ(n, 2)), F.CN1),
        F.Power(F.C2, F.ZZ(-halfLines)));
    return numberValue(F.Times(surface, value), workingPrecision, engine);
  }

  /**
   * Whether the radial integrand <code>g(r)</code> is 0 beyond its last jump, which lies within
   * <code>radius</code>: then the integral over a box which contains the ball of that radius is the
   * integral over the ball. The last jump is found from the cut-off of <code>g</code>, and
   * <code>g</code> is sampled between it and <code>Sqrt(corner)</code>, the distance of the
   * corners of the box, or ten times the jump for an infinite range.
   */
  private static boolean vanishesBeyond(IExpr g, ISymbol r, double radius, double corner,
      EvalEngine engine) {
    double outer = Double.isFinite(corner) ? Math.sqrt(corner) : 10.0 * radius;
    double[] jumps = NIntegrate.breakPoints(g, r, 0.0, 2.0 * outer, engine);
    if (jumps.length == 0) {
      return false;
    }
    double last = jumps[jumps.length - 1];
    if (last > radius * (1.0 + 1.0e-12)) {
      return false;
    }
    double end = Math.max(outer, 1.5 * last);
    for (int k = 1; k <= 7; k++) {
      double sample = last + (end - last) * k / 7.0;
      IExpr value = engine.evalQuiet(F.N(F.subst(g, r, F.num(sample))));
      if (!value.isZero()) {
        return false;
      }
    }
    return true;
  }

  /** The factors of a jump radius at which {@link #isRadialAtJumps} samples. */
  private static final double[] JUMP_FACTORS = {0.9, 0.99, 1.01, 1.1};

  /**
   * Whether the integrand agrees with the radial <code>g(r)</code> just inside and outside each
   * jump of <code>g</code> and between the jumps, in several directions: a cut-off which is not a
   * ball, like <code>Boole(x + y <= 1)</code>, agrees with a ball at points well inside or outside
   * of it. A thin region, like <code>Boole(x^2 + 3*y^2 < 0.1 && x > 0.3)</code>, lies between two
   * jumps close together, and the samples next to them see 0 on both sides; so at least one sample
   * has to be one where <code>g</code> doesn't vanish.
   */
  private static boolean isRadialAtJumps(IExpr integrand, IAST variables, IAST[] iterators,
      IExpr g, ISymbol r, double corner, EvalEngine engine) {
    final int n = variables.argSize();
    double[] jumps = NIntegrate.breakPoints(g, r, 0.0, 2.0 * Math.sqrt(corner), engine);
    List<double[]> signs = signPatterns(iterators);
    double[][] directions = new double[4][n];
    for (int i = 0; i < n; i++) {
      directions[0][i] = 1.0;
      directions[1][i] = i == 0 ? 1.0 : 0.15;
      directions[2][i] = 0.3 + 0.7 * ((i * 37) % 11) / 10.0;
      directions[3][i] = i == n - 1 ? 1.0 : 0.4 / (i + 1);
    }
    List<Double> radii = new ArrayList<Double>();
    double previous = 0.0;
    for (double jump : jumps) {
      for (double factor : JUMP_FACTORS) {
        radii.add(jump * factor);
      }
      // inside the piece before the jump
      radii.add(0.5 * (previous + jump));
      previous = jump;
    }
    int checked = 0;
    boolean nonzero = false;
    for (double radius : radii) {
      double onAxis = engine.evalQuiet(F.N(F.subst(g, r, F.num(radius)))).evalfNaN();
      boolean nonzeroAtRadius = Double.isFinite(onAxis) && onAxis != 0.0;
      for (double[] direction : directions) {
        double norm = 0.0;
        for (double c : direction) {
          norm += c * c;
        }
        norm = Math.sqrt(norm);
        double[] point = new double[n];
        boolean inside = true;
        for (int i = 0; i < n && inside; i++) {
          point[i] = radius * direction[i] / norm;
          double half = Math.max(Math.abs(iterators[i].arg2().evalfNaN()),
              Math.abs(iterators[i].arg3().evalfNaN()));
          inside = point[i] <= half;
        }
        if (!inside) {
          continue;
        }
        for (double[] sign : signs) {
          if (!isRadialAt(integrand, variables, g, r, point, sign, engine)) {
            return false;
          }
          checked++;
          nonzero |= nonzeroAtRadius;
        }
      }
    }
    return checked > 0 && nonzero;
  }

  /** Are all ranges finite. */
  private static boolean allFinite(IAST[] iterators) {
    for (IAST iterator : iterators) {
      if (iterator.arg2().isDirectedInfinity() || iterator.arg3().isDirectedInfinity()) {
        return false;
      }
    }
    return true;
  }

  /** The most coordinates whose signs {@link #signPatterns} varies in all combinations. */
  private static final int MAX_SIGN_COORDINATES = 6;

  /**
   * The signs which a sample's coordinates take: fixed for a half range from 0, and every
   * combination for a range on both sides of 0 - for more than {@link #MAX_SIGN_COORDINATES} of
   * them, each sign changed alone and all together. A cut-off on one side, like
   * <code>Boole(x < 0 && y < 0)</code>, is seen at one of them.
   */
  private static List<double[]> signPatterns(IAST[] iterators) {
    final int n = iterators.length;
    double[] fixed = new double[n];
    List<Integer> free = new ArrayList<Integer>();
    for (int i = 0; i < n; i++) {
      if (iterators[i].arg2().isZero()) {
        fixed[i] = 1.0;
      } else if (iterators[i].arg3().isZero()) {
        fixed[i] = -1.0;
      } else {
        fixed[i] = 1.0;
        free.add(i);
      }
    }
    List<double[]> result = new ArrayList<double[]>();
    if (free.size() <= MAX_SIGN_COORDINATES) {
      for (int mask = 0; mask < (1 << free.size()); mask++) {
        double[] sign = fixed.clone();
        for (int k = 0; k < free.size(); k++) {
          if ((mask & (1 << k)) != 0) {
            sign[free.get(k)] = -1.0;
          }
        }
        result.add(sign);
      }
      return result;
    }
    result.add(fixed.clone());
    double[] all = fixed.clone();
    for (int i : free) {
      double[] sign = fixed.clone();
      sign[i] = -1.0;
      result.add(sign);
      all[i] = -1.0;
    }
    result.add(all);
    return result;
  }

  /**
   * Does the integrand at the point with the coordinates <code>sign[i]*|point[i]|</code> agree
   * with <code>g</code> at its distance from the origin.
   */
  private static boolean isRadialAt(IExpr integrand, IAST variables, IExpr g, ISymbol r,
      double[] point, double[] sign, EvalEngine engine) {
    IASTAppendable rules = F.ListAlloc(point.length);
    double square = 0.0;
    for (int i = 0; i < point.length; i++) {
      double value = sign[i] * Math.abs(point[i]);
      square += value * value;
      rules.append(F.Rule(variables.get(i + 1), F.num(value)));
    }
    double original = engine.evalQuiet(F.N(F.subst(integrand, rules))).evalfNaN();
    double onAxis = engine.evalQuiet(F.N(F.subst(g, r, F.num(Math.sqrt(square))))).evalfNaN();
    return Double.isFinite(original) && Double.isFinite(onAxis)
        && Math.abs(original - onAxis) <= RADIAL_TOLERANCE
            * Math.max(1.0e-300, Math.max(Math.abs(original), Math.abs(onAxis)));
  }

  /**
   * Append the options of <code>call</code> after its <code>n</code> iterators to a part; at a
   * working precision the part is integrated with guard digits, so that the product of the parts
   * keeps the precision.
   */
  private static void appendOptions(IASTAppendable part, IAST call, int n,
      long workingPrecision) {
    for (int i = n + 2; i < call.size(); i++) {
      IExpr option = call.get(i);
      if (workingPrecision > 0L && option.isRuleAST() && option.first() == S.WorkingPrecision) {
        option = F.Rule(S.WorkingPrecision, F.ZZ(workingPrecision + GUARD_DIGITS));
      }
      part.append(option);
    }
  }

  /** The digits beyond the working precision with which the parts of a product are integrated. */
  private static final long GUARD_DIGITS = 5L;

  /** {@link #numberValue(IExpr, EvalEngine)} rounded to the working precision, if one is given. */
  private static IExpr numberValue(IExpr result, long workingPrecision, EvalEngine engine) {
    IExpr value = numberValue(result, engine);
    if (workingPrecision > 0L && value.isNumber()) {
      value = engine.evaluate(F.N(value, F.ZZ(workingPrecision)));
    }
    return value;
  }

  /** A factor of the integrand with the variables it contains, as a bit set. */
  private static final class Factor {
    final IExpr expr;
    long mask;
    /** For a factor E^(I*s) taken from Cos(s) or Sin(s). */
    final boolean oscillating;

    Factor(IExpr expr, long mask, boolean oscillating) {
      this.expr = expr;
      this.mask = mask;
      this.oscillating = oscillating;
    }
  }

  private static long mask(IExpr expr, IAST variables) {
    long mask = 0L;
    for (int i = 1; i < variables.size(); i++) {
      if (!expr.isFree(variables.get(i))) {
        mask |= 1L << (i - 1);
      }
    }
    return mask;
  }

  /**
   * The terms of an exponent split by their variables: a list of sums, one per set of variables.
   */
  private static List<Factor> splitSum(IExpr sum, IAST variables, EvalEngine engine,
      boolean oscillating) {
    IExpr expanded = engine.evaluate(F.Expand(sum));
    IAST terms = expanded.isPlus() ? (IAST) expanded : F.Plus(expanded);
    List<Factor> parts = new ArrayList<Factor>();
    for (IExpr term : terms) {
      long m = mask(term, variables);
      Factor same = null;
      for (Factor part : parts) {
        if (part.mask == m) {
          same = part;
          break;
        }
      }
      if (same == null) {
        parts.add(new Factor(term, m, oscillating));
      } else {
        parts.set(parts.indexOf(same), new Factor(F.Plus(same.expr, term), m, oscillating));
      }
    }
    return parts;
  }

  private static @AllowNIL IExpr separable(IAST call, IExpr integrand, IAST variables,
      IAST[] iterators, long workingPrecision, EvalEngine engine) {
    final int n = variables.argSize();
    if (n > 60) {
      return F.NIL;
    }
    IAST product = integrand.isTimes() ? (IAST) integrand : F.Times(integrand);
    List<Factor> factors = new ArrayList<Factor>();
    IExpr constant = F.C1;
    // E^(I*c) of the term c without a variable in the argument of Cos or Sin
    IExpr phase = F.C1;
    // 0: no Cos/Sin of a sum; 1: Cos, 2: Sin
    int trig = 0;
    for (IExpr factor : product) {
      long m = mask(factor, variables);
      if (m == 0L) {
        constant = F.Times(constant, factor);
      } else if (factor.isPower() && factor.base() == S.E && Long.bitCount(m) > 1) {
        for (Factor part : splitSum(factor.exponent(), variables, engine, false)) {
          if (part.mask == 0L) {
            // the terms without a variable, as in E^(-(x - 1)^2 - (y - 2)^2)
            constant = F.Times(constant, F.Exp(part.expr));
          } else {
            factors.add(new Factor(F.Exp(part.expr), part.mask, false));
          }
        }
      } else if ((factor.isCos() || factor.isSin()) && trig == 0 && Long.bitCount(m) > 1) {
        List<Factor> parts = splitSum(factor.first(), variables, engine, true);
        if (parts.stream().filter(part -> part.mask != 0L).count() < 2) {
          factors.add(new Factor(factor, m, false));
          continue;
        }
        trig = factor.isCos() ? 1 : 2;
        for (Factor part : parts) {
          if (part.mask == 0L) {
            phase = F.Exp(F.Times(F.CI, part.expr));
          } else {
            factors.add(new Factor(F.Exp(F.Times(F.CI, part.expr)), part.mask, true));
          }
        }
      } else {
        factors.add(new Factor(factor, m, false));
      }
    }
    // merge the factors which share a variable
    boolean merged = true;
    while (merged) {
      merged = false;
      for (int i = 0; i < factors.size() && !merged; i++) {
        for (int j = i + 1; j < factors.size(); j++) {
          if ((factors.get(i).mask & factors.get(j).mask) != 0L) {
            Factor a = factors.get(i);
            Factor b = factors.get(j);
            factors.set(i, new Factor(F.Times(a.expr, b.expr), a.mask | b.mask,
                a.oscillating || b.oscillating));
            factors.remove(j);
            merged = true;
            break;
          }
        }
      }
    }
    long used = 0L;
    for (Factor factor : factors) {
      used |= factor.mask;
    }
    // n <= 60, so the shift doesn't overflow
    long all = (1L << n) - 1L;
    if (factors.size() <= 1 && used == all) {
      return F.NIL;
    }
    if (trig != 0 && !isRealValued(constant, factors, variables, iterators, engine)) {
      return F.NIL;
    }
    IExpr result = F.Times(constant, phase);
    for (int i = 0; i < n; i++) {
      if ((used & (1L << i)) == 0L && (iterators[i].arg2().isDirectedInfinity()
          || iterators[i].arg3().isDirectedInfinity())) {
        if (engine.evalQuiet(constant).isZero()) {
          return NIntegrate.zeroOfPrecision(workingPrecision);
        }
        // a variable no factor contains over an infinite range: the integrand doesn't decay in it
        // Integral of `1` does not converge on `2`.
        Errors.printMessage(S.NIntegrate, "idiv", F.List(call.arg1(), iterators[i]), engine);
        return FAILED;
      }
    }
    for (int i = 0; i < n; i++) {
      if ((used & (1L << i)) == 0L) {
        // a variable no factor contains: the length of its range
        result = F.Times(result, F.Subtract(iterators[i].arg3(), iterators[i].arg2()));
      }
    }
    for (Factor factor : factors) {
      engine.checkTimeLimit();
      IASTAppendable part = F.ast(S.NIntegrate, call.argSize());
      part.append(factor.expr);
      for (int i = 0; i < n; i++) {
        if ((factor.mask & (1L << i)) != 0L) {
          part.append(iterators[i]);
        }
      }
      appendOptions(part, call, n, workingPrecision);
      IExpr value = engine.evaluate(part);
      if (!value.isNumber()) {
        return FAILED;
      }
      result = F.Times(result, value);
    }
    if (trig == 1) {
      result = F.Re(result);
    } else if (trig == 2) {
      result = F.Im(result);
    }
    return numberValue(result, workingPrecision, engine);
  }

  /**
   * Whether the product of the factors which are not taken from <code>Cos</code> or
   * <code>Sin</code> is real at a few points of the box, so that the real or imaginary part of the
   * integral with <code>E^(I*s)</code> is the integral with <code>Cos(s)</code> or
   * <code>Sin(s)</code>.
   */
  private static boolean isRealValued(IExpr constant, List<Factor> factors, IAST variables,
      IAST[] iterators, EvalEngine engine) {
    IASTAppendable rest = F.TimesAlloc(factors.size() + 1);
    rest.append(constant);
    for (Factor factor : factors) {
      if (!factor.oscillating) {
        rest.append(factor.expr);
      }
    }
    if (!rest.isFree(x -> x == S.I || x.isComplex() || x.isComplexNumeric(), true)) {
      return false;
    }
    double[][] fractions = {{0.31, 0.62}, {0.73, 0.17}, {0.52, 0.89}};
    for (double[] fraction : fractions) {
      IASTAppendable rules = F.ListAlloc(variables.argSize());
      for (int i = 0; i < iterators.length; i++) {
        double a = engine.evalN(iterators[i].arg2()).evalfNaN();
        double b = engine.evalN(iterators[i].arg3()).evalfNaN();
        double t = fraction[i % 2];
        double value = Double.isFinite(a) && Double.isFinite(b) ? a + t * (b - a)
            : Double.isFinite(a) ? a + t / (1.0 - t) : Double.isFinite(b) ? b - t / (1.0 - t)
                : (2.0 * t - 1.0) / (t * (1.0 - t));
        rules.append(F.Rule(variables.get(i + 1), F.num(value)));
      }
      IExpr sample = engine.evalQuiet(F.N(F.subst(rest, rules)));
      if (!sample.isReal()) {
        return false;
      }
    }
    return true;
  }

  /** A polynomial over a finite box by the exact tensor product of Gauss-Legendre rules. */
  private static @AllowNIL IExpr polynomial(IExpr integrand, IAST variables, IAST[] iterators,
      EvalEngine engine) {
    if (!integrand.isPolynomial(variables)) {
      return F.NIL;
    }
    if (!integrand.isFree(x -> x == S.I || x.isComplex() || x.isComplexNumeric(), true)) {
      // complex coefficients: the samples of the rule are real, so integrate exactly
      return exactPolynomial(integrand, variables, iterators, 0L, engine);
    }
    final int n = variables.argSize();
    GaussIntegrator[] rules = new GaussIntegrator[n];
    long total = 1L;
    GaussIntegratorFactory factory = new GaussIntegratorFactory();
    for (int i = 0; i < n; i++) {
      double a = engine.evalN(iterators[i].arg2()).evalfNaN();
      double b = engine.evalN(iterators[i].arg3()).evalfNaN();
      if (!Double.isFinite(a) || !Double.isFinite(b)) {
        return F.NIL;
      }
      int degree = engine.evaluate(F.Exponent(integrand, variables.get(i + 1))).toIntDefault(-1);
      if (degree < 0 || degree / 2 + 1 > MAX_RULE_POINTS) {
        return F.NIL;
      }
      int points = degree / 2 + 1;
      total *= points;
      if (total > MAX_TENSOR_POINTS) {
        return F.NIL;
      }
      rules[i] = factory.legendre(points, Math.min(a, b), Math.max(a, b));
    }
    MultiVariateNumerical f = new MultiVariateNumerical(integrand, variables);
    double sign = 1.0;
    for (int i = 0; i < n; i++) {
      double a = engine.evalN(iterators[i].arg2()).evalfNaN();
      double b = engine.evalN(iterators[i].arg3()).evalfNaN();
      if (a > b) {
        sign = -sign;
      }
    }
    int[] index = new int[n];
    double[] point = new double[n];
    double sum = 0.0;
    double compensation = 0.0;
    for (long k = 0; k < total; k++) {
      if ((k & 1023L) == 0L) {
        engine.checkTimeLimit();
      }
      double weight = 1.0;
      for (int i = 0; i < n; i++) {
        point[i] = rules[i].getPoint(index[i]);
        weight *= rules[i].getWeight(index[i]);
      }
      double value = f.value(point);
      if (!Double.isFinite(value)) {
        return F.NIL;
      }
      // Kahan summation
      double term = weight * value - compensation;
      double next = sum + term;
      compensation = (next - sum) - term;
      sum = next;
      for (int i = n - 1; i >= 0; i--) {
        if (++index[i] < rules[i].getNumberOfPoints()) {
          break;
        }
        index[i] = 0;
      }
    }
    return F.num(sign * sum);
  }
}
