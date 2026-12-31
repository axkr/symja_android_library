package org.matheclipse.core.reflection.system;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.DoubleUnaryOperator;
import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.apfloat.ApcomplexMath;
import org.apfloat.ApfloatMath;
import org.hipparchus.analysis.CalculusFieldUnivariateFunction;
import org.hipparchus.analysis.integration.IterativeLegendreGaussIntegrator;
import org.hipparchus.analysis.integration.RombergIntegrator;
import org.hipparchus.analysis.integration.SimpsonIntegrator;
import org.hipparchus.analysis.integration.TrapezoidIntegrator;
import org.hipparchus.analysis.integration.gauss.GaussIntegrator;
import org.hipparchus.analysis.integration.gauss.GaussIntegratorFactory;
import org.hipparchus.complex.Complex;
import org.hipparchus.complex.ComplexUnivariateIntegrator;
import org.hipparchus.exception.LocalizedCoreFormats;
import org.hipparchus.exception.MathIllegalArgumentException;
import org.hipparchus.exception.MathIllegalStateException;
import org.hipparchus.exception.MathRuntimeException;
import org.hipparchus.util.Precision;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.builtin.RootsFunctions;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.AssignedSymbols;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.expression.ApcomplexNum;
import org.matheclipse.core.expression.ApfloatNum;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.Num;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.generic.MultiVariateNumerical;
import org.matheclipse.core.generic.UnaryNumerical;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.patternmatching.IPatternMatcher;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.external.apfloat.ApfloatAccuracy;
import org.matheclipse.external.apfloat.ApfloatDoubleExponential;
import org.matheclipse.core.numerics.integral.ClenshawCurtis;
import org.matheclipse.core.numerics.integral.GaussKronrod;
import org.matheclipse.core.numerics.integral.GaussLobatto;
import org.matheclipse.core.numerics.integral.NewtonCotes;
import org.matheclipse.core.numerics.integral.OscillatoryTail;
import org.matheclipse.core.numerics.integral.Quadrature;
import org.matheclipse.core.numerics.integral.Quadrature.QuadratureResult;
import org.matheclipse.core.numerics.integral.QuasiMonteCarlo;
import org.matheclipse.core.numerics.integral.SphericalQuadrature;
import org.matheclipse.core.numerics.integral.TanhSinh;
import org.matheclipse.external.apfloat.ApfloatGaussLegendre;
import org.matheclipse.external.apfloat.ApfloatPeriodicQuadrature;
import org.matheclipse.parser.client.ParserConfig;

/**
 * <pre>
 * <code>NIntegrate(f, {x,a,b})
 * </code>
 * </pre>
 *
 * <p>
 * computes the numerical univariate real integral of <code>f</code> with respect to <code>x</code>
 * from <code>a</code> to <code>b</code>.
 * </p>
 *
 * <p>
 * See:
 * </p>
 * <ul>
 * <li><a href="https://en.wikipedia.org/wiki/Numerical_integration">Wikipedia - Numerical
 * integration</a></li>
 * <li><a href="https://en.wikipedia.org/wiki/Trapezoidal_rule">Wikipedia - Trapezoidal
 * rule</a></li>
 * <li><a href="https://en.wikipedia.org/wiki/Romberg%27s_method">Wikipedia - Romberg's
 * method</a></li>
 * <li><a href="https://en.wikipedia.org/wiki/Riemann_sum">Wikipedia - Riemann sum</a></li>
 * <li><a href="https://en.wikipedia.org/wiki/Simpson%27s_rule">Wikipedia - Simpson's rule</a></li>
 * <li><a href="https://en.wikipedia.org/wiki/Truncation_error_(numerical_integration)">Wikipedia -
 * Truncation error (numerical integration)</a></li>
 * <li><a href="https://en.wikipedia.org/wiki/Gauss%E2%80%93Kronrod_quadrature_formula">Wikipedia -
 * Gauss-Kronrod quadrature formula)</a></li>
 * </ul>
 * <h3>Examples</h3>
 *
 * <pre>
 * <code>&gt;&gt; NIntegrate((x-1)*(x-0.5)*x*(x+0.5)*(x+1), {x,0,1})
 * -0.0208333333333333
 * </code>
 * </pre>
 * <p>
 * <code>Method -&gt; Automatic</code> splits the interval where the symbolic integrand has a kink,
 * a jump or a pole, sums the half periods of an oscillatory factor on an infinite interval with
 * Wynn epsilon acceleration, and integrates the pieces with the globally adaptive Gauss-Kronrod
 * rule of QUADPACK (<code>QAGS</code>, <code>QAGI</code>), switching to the tanh-sinh rule and then
 * to symbolic integration for a piece which fails without looking divergent. An explicit method is
 * used as requested. LegendreGauss is a fixed-order rule without a convergence test, it returns a
 * finite number even for a divergent integral.
 * </p>
 *
 * <pre>
 * <code>&gt;&gt; NIntegrate((x-1)*(x-0.5)*x*(x+0.5)*(x+1), {x,0,1}, Method-&gt;LegendreGauss)
 * -0.0208333333333333
 *
 * &gt;&gt; NIntegrate((x-1)*(x-0.5)*x*(x+0.5)*(x+1), {x,0,1}, Method-&gt;Simpson)
 * -0.0208333320915699
 *
 * &gt;&gt; NIntegrate((x-1)*(x-0.5)*x*(x+0.5)*(x+1), {x,0,1}, Method-&gt;Trapezoid)
 * -0.0208333271245165
 *
 * &gt;&gt; NIntegrate((x-1)*(x-0.5)*x*(x+0.5)*(x+1), {x,0,1}, Method-&gt;Romberg)
 * -0.0208333333333333
 *
 * &gt;&gt; NIntegrate(Exp(-x^2),{x,-Infinity,Infinity}, Method-&gt;GaussKronrod)
 * 1.772453850905516
 *
 * &gt;&gt; NIntegrate(Cos(200*x),{x,0,1}, Method-&gt;GaussKronrod)
 * -0.004366486486070
 * </code>
 * </pre>
 * <p>
 * Other options include <code>MaxIterations</code> and <code>MaxPoints</code>.
 * <code>EvaluationMonitor :&gt; expr</code> evaluates <code>expr</code> with the variable at each
 * abscissa the integrand is sampled at.
 * </p>
 *
 * <pre>
 * <code>&gt;&gt; NIntegrate((x-1)*(x-0.5)*x*(x+0.5)*(x+1), {x,0,1}, Method-&gt;Trapezoid, MaxIterations-&gt;5000)
 * -0.0208333271245165
 * </code>
 * </pre>
 * <p>
 * Integrate along a complex line:
 * </p>
 *
 * <pre>
 * <code>&gt;&gt; NIntegrate(1.25+I*2.0+(-3.25+I*0.125)*x+(I*3.0)*x^2,{x, -1.75+I*4.0, 1.5+I*(-12.0)})
 * -1427.4921875+I*(-709.06640625)
 * </code>
 * </pre>
 */
public class NIntegrate extends AbstractFunctionOptionEvaluator {

  public static final int DEFAULT_MAX_POINTS = 100;
  public static final int DEFAULT_MAX_ITERATIONS = 10000;

  /** Highest degree of a polynomial whose roots are used as break points. */
  private static final int MAX_BREAK_POINT_DEGREE = 20;

  /** How often the Automatic strategy splits a range at a sample it could not evaluate. */
  private static final int MAX_SAMPLE_SPLITS = 10;

  /** Most integer crossings of a <code>Floor()</code>-like argument used as break points. */
  private static final int MAX_STEP_BREAK_POINTS = 100;

  /**
   * Relative and absolute error tolerance for
   * <code>PrecisionGoal</code>/<code>AccuracyGoal -> Automatic</code>.
   */
  private static final double DEFAULT_TOLERANCE = Config.SPECIAL_FUNCTIONS_TOLERANCE;

  /**
   * The smallest absolute tolerance per unit length of the outer integral of a nest whose inner
   * integrals are small: they are accurate to the size of their integrands, not of their values.
   */
  private static final double NEST_NOISE_TOLERANCE = 1.0e-15;

  /** QUADPACK rejects a relative tolerance below <code>50</code> machine epsilons. */
  private static final double MIN_RELATIVE_TOLERANCE = 50.0 * Math.ulp(1.0);

  /** The message of <code>Integrate</code> for an integral which doesn't converge. */
  private static final Set<String> INTEGRATE_DIVERGENT = Set.of("Integrate::idiv");

  /** The number of enclosing outer integrals of a multidimensional integral on this thread. */
  private static final ThreadLocal<int[]> NEST_DEPTH = ThreadLocal.withInitial(() -> new int[1]);

  /** A {@link QuadratureResult} which did not converge, reported by the caller as a message. */
  private static final class NonConvergence extends RuntimeException {
    private static final long serialVersionUID = 1L;

    final transient QuadratureResult result;

    NonConvergence(QuadratureResult result) {
      super(null, null, false, false);
      this.result = result;
    }
  }

  /**
   * Integrate a function numerically.
   *
   * @param function the function which should be integrated.
   * @param variable the integration variable
   * @param min Lower bound of the integration interval.
   * @param max Upper bound of the integration interval.
   * @param method the following methods are possible: LegendreGauss, Simpson, Romberg, Trapezoid,
   *        GaussKronrod (or GlobalAdaptive), ClenshawCurtisRule, DoubleExponential,
   *        GaussLobattoRule, NewtonCotesRule
   * @param maxPoints maximum number of points
   * @param maxIterations maximum number of iterations
   * @param rest a list of the form <code>{lowerBound, upperBound}</code> used in the
   *        non-convergence message
   * @param engine the evaluation engine
   *
   * @throws MathIllegalStateException
   */
  public static double integrateDouble(IExpr function, IExpr variable, final double min,
      final double max, String method, int maxPoints, int maxIterations, IAST rest,
      EvalEngine engine) throws MathIllegalStateException {
    if (!variable.isSymbol()) {
      // `1` is not a valid variable.
      String str = Errors.getMessage("ivar", F.list(variable), EvalEngine.get());
      throw new ArgumentTypeException(str);
    }
    ISymbol xVar = (ISymbol) variable;
    UnaryNumerical f = createSampler(function, xVar, engine);
    return integrateDouble(f, xVar, min, max, method, maxPoints, maxIterations, rest,
        DEFAULT_TOLERANCE, DEFAULT_TOLERANCE);
  }

  /**
   * Create the numeric sampling function for the integrand. An inner {@link S#NIntegrate} (the
   * multidimensional case) must not be pre-evaluated symbolically - it is evaluated per sample
   * point, after the outer variable has been substituted with a numeric value.
   */
  private static UnaryNumerical createSampler(IExpr function, ISymbol xVar, EvalEngine engine) {
    IExpr tempFunction = function.isAST(S.NIntegrate) ? function
        : withoutCosineCancellation(
            AssignedSymbols.replaceIn(F.eval(function), F.list(xVar)));
    return new UnaryNumerical(tempFunction, xVar, Double.NaN, engine);
  }

  /**
   * Rewrite every sum <code>p + w1*Cos(t1) + ... + wn*Cos(tn) + r</code> with numbers
   * <code>p = -(w1 + ... + wn) != 0</code> as <code>-2*w1*Sin(t1/2)^2 - ... + r</code>. Where all
   * the <code>t</code> are small, the cosines are all close to <code>1</code> and the sum keeps
   * none of their digits; the half angle form is exact to the last bit there.
   */
  private static IExpr withoutCosineCancellation(IExpr function) {
    return function.replaceAll(e -> e.isPlus() ? halfAngleForm((IAST) e) : F.NIL)
        .orElse(function);
  }

  private static IExpr halfAngleForm(IAST plus) {
    List<IExpr[]> terms = new ArrayList<IExpr[]>();
    if (!linearTerms(plus, F.C1, terms, 0)) {
      return F.NIL;
    }
    IExpr constant = F.C0;
    IExpr weights = F.C0;
    IASTAppendable result = F.PlusAlloc(terms.size());
    int cosines = 0;
    for (IExpr[] term : terms) {
      IExpr weight = term[0];
      IExpr factor = term[1];
      if (factor.isNumber()) {
        constant = constant.plus(weight.times(factor));
      } else if (factor.isCos()) {
        cosines++;
        weights = weights.plus(weight);
        result.append(F.Times(weight.times(F.CN2), F.Sqr(F.Sin(F.Times(F.C1D2, factor.first())))));
      } else {
        result.append(F.Times(weight, factor));
      }
    }
    if (cosines == 0 || constant.isZero() || !constant.plus(weights).isZero()) {
      return F.NIL;
    }
    return result.oneIdentity0();
  }

  /**
   * Collect the terms of a sum with their numeric weights, distributing numeric factors over
   * nested sums.
   *
   * @return <code>false</code> if a weight isn't a number
   */
  private static boolean linearTerms(IExpr expr, IExpr weight, List<IExpr[]> terms, int depth) {
    if (depth < 8 && expr.isPlus()) {
      for (IExpr arg : (IAST) expr) {
        if (!linearTerms(arg, weight, terms, depth + 1)) {
          return false;
        }
      }
      return true;
    }
    if (depth < 8 && expr.isTimes() && expr.first().isNumber()) {
      return linearTerms(((IAST) expr).rest().oneIdentity1(), weight.times(expr.first()), terms,
          depth + 1);
    }
    if (!weight.isNumber()) {
      return false;
    }
    terms.add(new IExpr[] {weight, expr});
    return true;
  }

  /**
   * Integrate with the explicitly requested <code>method</code>.
   *
   * @throws NonConvergence if the QUADPACK rule did not converge
   */
  private static double integrateDouble(UnaryNumerical f, ISymbol xVar, final double min,
      final double max, String method, int maxPoints, int maxIterations, IAST rest, double epsabs,
      double epsrel) throws MathIllegalStateException {
    if ("Simpson".equalsIgnoreCase(method)) {
      return new SimpsonIntegrator().integrate(maxIterations, f, min, max);
    }
    if ("Romberg".equalsIgnoreCase(method)) {
      return new RombergIntegrator().integrate(maxIterations, f, min, max);
    }
    if ("Trapezoid".equalsIgnoreCase(method)) {
      return new TrapezoidIntegrator().integrate(maxIterations, f, min, max);
    }
    if ("GaussKronrod".equalsIgnoreCase(method) || "GlobalAdaptive".equalsIgnoreCase(method)) {
      return quadpack(f::value, min, max, epsabs, epsrel, maxIterations);
    }
    Quadrature quadrature = null;
    if ("ClenshawCurtisRule".equalsIgnoreCase(method)) {
      quadrature = new ClenshawCurtis(epsrel, maxIterations);
    } else if ("DoubleExponential".equalsIgnoreCase(method)) {
      quadrature = new TanhSinh(epsrel, maxIterations);
    } else if ("GaussLobattoRule".equalsIgnoreCase(method)) {
      quadrature = new GaussLobatto(epsrel, maxIterations);
    } else if ("NewtonCotesRule".equalsIgnoreCase(method)) {
      quadrature = new NewtonCotes(epsrel, maxIterations);
    }
    if (quadrature != null) {
      QuadratureResult result = quadrature.integrate(f::value, min, max);
      if (result.converged) {
        return result.estimate;
      }
      // NIntegrate failed to converge after `1` refinements in `2` in the region `3`.
      throw new ArgumentTypeException("ncvi", F.List(F.ZZ(result.evaluations), xVar, rest));
    }
    // default: LegendreGauss
    if (maxPoints > 1000) {
      // github 150 - avoid StackOverflow from recursion
      // see also https://github.com/Hipparchus-Math/hipparchus/issues/61
      throw new MathIllegalArgumentException(LocalizedCoreFormats.NUMBER_TOO_LARGE, maxPoints,
          1000);
    }
    if (min == Double.NEGATIVE_INFINITY || max == Double.POSITIVE_INFINITY) {
      return quadpack(f::value, min, max, epsabs, epsrel, maxIterations);
    }
    GaussIntegrator gaussIntegrator = new GaussIntegratorFactory().legendre(maxPoints, min, max);
    return gaussIntegrator.integrate(f);
  }

  /**
   * Integrate over <code>[min, max]</code> piece by piece between the <code>breakPoints</code>, so
   * that no rule has to step over a kink or a pole of the integrand.
   *
   * @param breakPoints sorted points strictly inside <code>(min, max)</code>
   */
  private static double integratePieces(UnaryNumerical f, ISymbol xVar, double min, double max,
      double[] breakPoints, String method, int maxPoints, int maxIterations, IAST rest,
      double epsabs, double epsrel) throws MathIllegalStateException {
    double sum = 0.0;
    double lower = min;
    for (int i = 0; i <= breakPoints.length; i++) {
      double upper = i < breakPoints.length ? breakPoints[i] : max;
      double piece = integrateDouble(f, xVar, lower, upper, method, maxPoints, maxIterations, rest,
          epsabs, epsrel);
      if (!Double.isFinite(piece)) {
        return piece;
      }
      sum += piece;
      lower = upper;
    }
    return sum;
  }

  /**
   * The points strictly inside <code>(min, max)</code> where the integrand has a kink, a jump or a
   * pole which the symbolic form reveals - the pre-splitting a quadrature rule cannot do itself:
   * <ul>
   * <li>the real zeros and poles of the arguments of <code>Abs, RealAbs, Sign, UnitStep,
   * HeavisideTheta</code>, of the differences of the arguments of <code>Max, Min</code>, of an
   * argument of <code>Clip</code> minus its bounds, and of <code>lhs - rhs</code> for the
   * comparisons in the conditions of <code>Piecewise</code> and <code>Boole</code>, where these are
   * rational in <code>x</code>;</li>
   * <li>where a linear argument of <code>Floor, Ceiling, Round, IntegerPart, FractionalPart</code>
   * crosses an integer (a half integer for <code>Round</code>);</li>
   * <li>the real poles of the integrand itself, if its denominator is a polynomial in
   * <code>x</code>. A pole which becomes an endpoint is one the QUADPACK extrapolation can either
   * integrate or recognize as divergent.</li>
   * </ul>
   * A rule steps over a kink when none of its nodes falls where the argument changes sign: all 21
   * Gauss-Kronrod nodes of <code>Abs(x^2-2*x)</code> on <code>[-10, 10]</code> miss
   * <code>(0, 2)</code>, the rule integrates <code>x^2-2*x</code> exactly and the error estimate
   * says it converged.
   *
   * @return the sorted break points, possibly empty
   */
  static double[] breakPoints(IExpr function, ISymbol x, double min, double max,
      EvalEngine engine) {
    return breakPoints(function, x, min, max, null, engine);
  }

  /**
   * The break points of <code>function</code> in <code>(min, max)</code>.
   *
   * @param complete if not <code>null</code>, <code>complete[0]</code> is set to
   *        <code>false</code> if the search was cut short and points may be missing
   */
  private static double[] breakPoints(IExpr function, ISymbol x, double min, double max,
      boolean[] complete, EvalEngine engine) {
    TreeSet<Double> points = new TreeSet<Double>();
    // N(Integrate(...)) arrives in numeric mode, where Together(x^2-2*x) turns into the
    // non-polynomial -2.0*x+x^2.0
    boolean numericMode = engine.isNumericMode();
    try {
      engine.setNumericMode(false);
      collectBreakPoints(function, x, min, max, points, engine);
      if (function.isFree(S.NIntegrate) && function.leafCount() < 300 && Double.isFinite(min)
          && Double.isFinite(max)) {
        IExpr together = engine.evaluate(F.Together(function));
        addRealRoots(engine.evaluate(F.Denominator(together)), x, min, max, points, engine);
      }
    } catch (RuntimeException rex) {
      // integrate without the break points found so far
      Errors.rethrowsInterruptException(rex);
      if (complete != null) {
        complete[0] = false;
      }
    } finally {
      engine.setNumericMode(numericMode);
    }
    double[] result = new double[points.size()];
    int i = 0;
    for (Double point : points) {
      result[i++] = point.doubleValue();
    }
    return result;
  }

  private static void collectBreakPoints(IExpr expr, ISymbol x, double min, double max,
      Set<Double> points, EvalEngine engine) {
    visitBreaks(expr, x, new BreakVisitor() {
      @Override
      public boolean zerosAndPoles(IExpr arg) {
        addZerosAndPoles(arg, x, min, max, points, engine);
        return false;
      }

      @Override
      public boolean integerCrossings(IExpr arg, double offset) {
        addIntegerCrossings(arg, x, min, max, offset, points, engine);
        return false;
      }

      @Override
      public boolean comparison(IExpr condition) {
        // the indicator jumps where its condition changes
        addComparisonPoints(condition, x, min, max, points, engine);
        return false;
      }
    });
  }

  /**
   * The parts of an integrand where it may jump or have a kink, which {@link #visitBreaks} hands
   * over; each method returns <code>true</code> to stop the walk.
   */
  private interface BreakVisitor {
    /** The zeros and poles of <code>expr</code> are breaks. */
    boolean zerosAndPoles(IExpr expr);

    /** The points where <code>arg</code> crosses <code>n + offset</code> are breaks. */
    boolean integerCrossings(IExpr arg, double offset);

    /** The points where a comparison in <code>condition</code> changes are breaks. */
    boolean comparison(IExpr condition);
  }

  /**
   * Walk the integrand: the arguments of <code>Abs</code>, <code>RealAbs</code>, <code>Sign</code>,
   * <code>UnitStep</code>, <code>HeavisideTheta</code>, the differences of the arguments of
   * <code>Max</code>, <code>Min</code> and of <code>Clip</code> and its bounds, the arguments of
   * <code>Floor</code>, ..., the bases of powers which aren't integer and the arguments of
   * <code>Log</code>, and the conditions of <code>Boole</code>, <code>If</code>,
   * <code>Which</code> and <code>Piecewise</code>.
   *
   * @return <code>true</code> if the visitor stopped the walk
   */
  private static boolean visitBreaks(IExpr expr, ISymbol x, BreakVisitor visitor) {
    if (!expr.isAST() || expr.isFree(x)) {
      return false;
    }
    IAST ast = (IAST) expr;
    IExpr head = ast.head();
    if (head == S.Abs || head == S.RealAbs || head == S.Sign || head == S.UnitStep
        || head == S.HeavisideTheta) {
      for (IExpr arg : ast) {
        if (visitor.zerosAndPoles(arg)) {
          return true;
        }
      }
    } else if ((head == S.Max || head == S.Min) && ast.argSize() <= 5) {
      IAST args = ast.isAST1() && ast.arg1().isList() ? (IAST) ast.arg1() : ast;
      for (int i = 1; i < args.size(); i++) {
        for (int j = i + 1; j < args.size(); j++) {
          if (visitor.zerosAndPoles(F.Subtract(args.get(i), args.get(j)))) {
            return true;
          }
        }
      }
    } else if (head == S.Clip && ast.argSize() >= 1) {
      IExpr lower = F.CN1;
      IExpr upper = F.C1;
      if (ast.argSize() >= 2 && ast.arg2().isList2()) {
        lower = ast.arg2().first();
        upper = ast.arg2().second();
      }
      if (visitor.zerosAndPoles(F.Subtract(ast.arg1(), lower))
          || visitor.zerosAndPoles(F.Subtract(ast.arg1(), upper))) {
        return true;
      }
    } else if ((head == S.Floor || head == S.Ceiling || head == S.Round || head == S.IntegerPart
        || head == S.FractionalPart) && ast.isAST1()) {
      if (visitor.integerCrossings(ast.arg1(), head == S.Round ? 0.5 : 0.0)) {
        return true;
      }
    } else if (ast.isAST(S.Boole, 2)) {
      if (visitor.comparison(ast.arg1())) {
        return true;
      }
    } else if (ast.isAST(S.NIntegrate) && ast.argSize() >= 2 && ast.arg2().isList3()
        && ast.arg2().first().isSymbol() && !ast.arg2().first().equals(x)) {
      // an inner integral of a nest
      return visitInnerIntegral(ast, x, visitor);
    } else if (ast.isAST(S.Piecewise) && ast.arg1().isList()) {
      for (IExpr pair : (IAST) ast.arg1()) {
        if (pair.isList2() && visitor.comparison(pair.second())) {
          return true;
        }
      }
    } else if (ast.isPower() && ast.exponent().isNumericFunction(true)
        && !ast.exponent().isInteger() || ast.isLog()) {
      // a branch point: Sqrt(x - 1/10) is imaginary on one side
      if (visitor.zerosAndPoles(ast.arg1())) {
        return true;
      }
    } else if (head == S.If && ast.argSize() >= 2) {
      if (visitor.comparison(ast.arg1())) {
        return true;
      }
    } else if (head == S.Which) {
      for (int i = 1; i < ast.size(); i += 2) {
        if (visitor.comparison(ast.get(i))) {
          return true;
        }
      }
    }
    for (IExpr arg : ast) {
      if (visitBreaks(arg, x, visitor)) {
        return true;
      }
    }
    return false;
  }

  /**
   * The breaks of an inner integral <code>NIntegrate(g, {z, a, b}, ...)</code> as a function of
   * the outer variable <code>x</code>: a jump or kink of <code>g</code> at <code>z0(x)</code> is
   * smoothed by the inner integration, except where it enters or leaves the range, at
   * <code>z == a</code> and <code>z == b</code>, or where a condition quadratic in <code>z</code>
   * gets a double root (a zero of the discriminant): the inner integral of
   * <code>Boole(x^2+y^2+z^2 &lt; 1)</code> over <code>z</code> has its kink at
   * <code>x^2+y^2 == 1</code>.
   *
   * @return <code>true</code> if the visitor stopped the walk
   */
  private static boolean visitInnerIntegral(IAST integral, ISymbol x, BreakVisitor visitor) {
    final IAST iterator = (IAST) integral.arg2();
    final IExpr z = iterator.arg1();
    final IExpr[] ends = {iterator.arg2(), iterator.arg3()};
    // NIntegrate(g, {z, a, b}, {w, c, d}, ...) integrates NIntegrate(g, {w, c, d}, ...) over z
    final IExpr g = integral.argSize() >= 3 && integral.arg3().isList()
        ? integral.removeAtCopy(2)
        : integral.arg1();
    if (!ends[0].isFree(z) || !ends[1].isFree(z)) {
      return false;
    }
    // the curves in the (x, z) plane where g breaks; where two of them cross, the inner integral
    // breaks too
    final List<IExpr> curves = new ArrayList<IExpr>();
    // a deeper inner integral hands its projected breaks to this visitor, which projects them
    // once more
    boolean stopped = visitBreaks(g, x, new BreakVisitor() {
      @Override
      public boolean zerosAndPoles(IExpr arg) {
        if (arg.isFree(z)) {
          return visitor.zerosAndPoles(arg);
        }
        curves.add(arg);
        for (IExpr end : ends) {
          if (end.isNumericFunction(true) && visitor.zerosAndPoles(F.subst(arg, z, end))) {
            return true;
          }
        }
        return doubleRoots(arg, z, visitor);
      }

      @Override
      public boolean integerCrossings(IExpr arg, double offset) {
        if (arg.isFree(z)) {
          return visitor.integerCrossings(arg, offset);
        }
        for (IExpr end : ends) {
          if (end.isNumericFunction(true)
              && visitor.integerCrossings(F.subst(arg, z, end), offset)) {
            return true;
          }
        }
        return false;
      }

      @Override
      public boolean comparison(IExpr condition) {
        if (condition.isFree(z)) {
          return visitor.comparison(condition);
        }
        for (IExpr end : ends) {
          if (end.isNumericFunction(true) && visitor.comparison(F.subst(condition, z, end))) {
            return true;
          }
        }
        return condition.has(c -> {
          if (c.isAST2() && isOrdering(c) && !c.isFree(z)) {
            IExpr difference = F.Subtract(c.first(), c.second());
            curves.add(difference);
            return doubleRoots(difference, z, visitor);
          }
          return false;
        }, true);
      }
    });
    return stopped || crossings(curves, z, visitor)
        || z.isSymbol() && visitMovingEnds(g, (ISymbol) z, ends, x, visitor);
  }

  /**
   * The points <code>x</code> at which an end of the inner range, which depends on <code>x</code>,
   * is at a break of <code>g</code>: the integral of <code>If(z&gt;1/2,z,0)</code> over
   * <code>z</code> from <code>0</code> to <code>1-x</code> has a kink at <code>x == 1/2</code>.
   *
   * @return <code>true</code> if the visitor stopped the walk
   */
  private static boolean visitMovingEnds(IExpr g, ISymbol z, IExpr[] ends, ISymbol x,
      BreakVisitor visitor) {
    for (IExpr end : ends) {
      if (end.isFree(x)) {
        continue;
      }
      if (visitBreaks(end, x, visitor) || visitBreaks(g, z, new BreakVisitor() {
        @Override
        public boolean zerosAndPoles(IExpr arg) {
          return !arg.isFree(z) && visitor.zerosAndPoles(F.subst(arg, z, end));
        }

        @Override
        public boolean integerCrossings(IExpr arg, double offset) {
          return !arg.isFree(z) && visitor.integerCrossings(F.subst(arg, z, end), offset);
        }

        @Override
        public boolean comparison(IExpr condition) {
          return !condition.isFree(z) && visitor.comparison(F.subst(condition, z, end));
        }
      })) {
        return true;
      }
    }
    return false;
  }

  /**
   * The integrand with other names for the variables of its inner integrals which have the name of
   * an integration variable: the value of the outer <code>x</code> isn't meant for the inner one
   * in <code>NIntegrate(NIntegrate(x,{x,0,1}),{x,0,2})</code>.
   *
   * @return {@link F#NIL} if there are none
   */
  private static @AllowNIL IExpr withInnerVariables(IExpr integrand, IAST ast, int argSize) {
    return integrand.replaceAll(inner -> {
      if (!inner.isAST(S.NIntegrate) || inner.argSize() < 2) {
        return F.NIL;
      }
      IExpr result = inner;
      for (int i = 2; i < inner.size() && inner.getAt(i).isList(); i++) {
        final IExpr z = inner.getAt(i).first();
        // an end x of the range of x is the outer variable
        if (z.isSymbol() && ((IAST) inner.getAt(i)).rest().isFree(z, true)) {
          for (int j = 2; j <= argSize; j++) {
            if (ast.get(j).isList() && ast.get(j).first().equals(z)) {
              result = F.subst(result, z, F.Dummy(EvalEngine.uniqueName(z.toString() + "$")));
              break;
            }
          }
        }
      }
      return result == inner ? F.NIL : result;
    });
  }

  /** At most so many curves are crossed pairwise in {@link #crossings}. */
  private static final int MAX_CROSSING_CURVES = 6;

  /** The largest degree in the inner variable of a curve {@link #crossings} takes. */
  private static final int MAX_CROSSING_DEGREE = 6;

  /** The time limit of one resultant in {@link #crossings}. */
  private static final long RESULTANT_MILLIS = 1000L;

  /**
   * Hand the resultants in <code>z</code> of each pair of polynomial <code>curves</code> to the
   * visitor: where two break curves of the integrand cross, the inner integral over
   * <code>z</code> changes the number of its pieces.
   *
   * @return <code>true</code> if the visitor stopped the walk
   */
  private static boolean crossings(List<IExpr> curves, IExpr z, BreakVisitor visitor) {
    if (curves.size() < 2 || curves.size() > MAX_CROSSING_CURVES) {
      return false;
    }
    EvalEngine engine = EvalEngine.get();
    IAST variables = F.list(z);
    List<IExpr> polynomials = new ArrayList<IExpr>();
    for (IExpr curve : curves) {
      IExpr expanded = engine.evalQuiet(F.Expand(curve));
      if (expanded.isPolynomial(variables) && !polynomials.contains(expanded)
          && engine.evalQuiet(F.Exponent(expanded, z)).toIntDefault() <= MAX_CROSSING_DEGREE) {
        polynomials.add(expanded);
      }
    }
    for (int i = 0; i < polynomials.size(); i++) {
      for (int j = i + 1; j < polynomials.size(); j++) {
        IExpr resultant = TimeLimits.evaluateOrNil(
            F.Resultant(polynomials.get(i), polynomials.get(j), z), RESULTANT_MILLIS);
        if (resultant.isPresent() && resultant.isFree(z) && !resultant.isZero()
            && !resultant.isNumber() && visitor.zerosAndPoles(resultant)) {
          return true;
        }
      }
    }
    return false;
  }

  /**
   * Hand the discriminant of <code>p</code>, a polynomial of degree 2 in <code>z</code>, to the
   * visitor: where it vanishes the two roots in <code>z</code> appear or disappear.
   *
   * @return <code>true</code> if the visitor stopped the walk
   */
  private static boolean doubleRoots(IExpr p, IExpr z, BreakVisitor visitor) {
    EvalEngine engine = EvalEngine.get();
    IExpr expanded = engine.evalQuiet(F.Expand(p));
    if (expanded.isPolynomial(F.list(z))
        && engine.evalQuiet(F.Exponent(expanded, z)).equals(F.C2)) {
      IExpr discriminant = engine.evalQuiet(F.Discriminant(expanded, z));
      return discriminant.isFree(z) && visitor.zerosAndPoles(discriminant);
    }
    return false;
  }

  /**
   * Whether <code>expr</code> depends on <code>x</code> only through <code>Boole</code> of
   * comparisons of polynomials in <code>x</code> alone, combined by <code>Plus</code>,
   * <code>Times</code> and <code>Power</code>: a step function, whose steps are all among the
   * break points.
   */
  private static boolean isStepFunction(IExpr expr, ISymbol x) {
    if (expr.isFree(x)) {
      return true;
    }
    if (expr.isAST(S.Boole, 2)) {
      return isPolynomialCondition(expr.first(), x);
    }
    if (expr.isPlus() || expr.isTimes() || expr.isPower()) {
      return ((IAST) expr).forAll(arg -> isStepFunction(arg, x));
    }
    return false;
  }

  /**
   * Whether <code>condition</code> combines comparisons of polynomials in <code>x</code> alone,
   * of a degree whose roots {@link #addRealRoots} finds, by <code>And</code>, <code>Or</code>,
   * <code>Not</code> and <code>Xor</code>.
   */
  private static boolean isPolynomialCondition(IExpr condition, ISymbol x) {
    if (condition.isFree(x)) {
      return true;
    }
    if (condition.isAnd() || condition.isOr() || condition.isNot() || condition.isAST(S.Xor)) {
      return ((IAST) condition).forAll(arg -> isPolynomialCondition(arg, x));
    }
    if (isOrdering(condition)) {
      IAST comparison = (IAST) condition;
      IAST variables = F.list(x);
      EvalEngine engine = EvalEngine.get();
      for (int i = 1; i < comparison.size(); i++) {
        IExpr side = comparison.get(i);
        if (!side.isPolynomial(variables) || !side.isFree(y -> y.isVariable() && y != x, true)
            || engine.evalQuiet(F.Exponent(side, x)).toIntDefault() > MAX_BREAK_POINT_DEGREE) {
          return false;
        }
      }
      return true;
    }
    return false;
  }

  /**
   * The integral of a step function over <code>[min, max]</code> with its steps among the
   * <code>breakPoints</code>: the sum of its value inside each piece times the width of the
   * piece. The value has to be the same at a quarter and three quarters of each piece.
   *
   * @return {@link Double#NaN} if a piece is not constant
   */
  private static double stepIntegral(UnaryNumerical sampler, double min, double max,
      double[] breakPoints) {
    double sum = 0.0;
    double left = min;
    for (int i = 0; i <= breakPoints.length; i++) {
      double right = i < breakPoints.length ? breakPoints[i] : max;
      if (right > left) {
        double width = right - left;
        double value = sampler.value(left + 0.5 * width);
        if (!Double.isFinite(value) || value != sampler.value(left + 0.25 * width)
            || value != sampler.value(left + 0.75 * width)) {
          return Double.NaN;
        }
        sum += value * width;
      }
      left = Math.max(left, right);
    }
    return sum;
  }

  /** The points where the two sides of the comparisons in <code>condition</code> are equal. */
  private static void addComparisonPoints(IExpr condition, ISymbol x, double min, double max,
      Set<Double> points, EvalEngine engine) {
    if (!condition.isAST() || condition.isFree(x)) {
      return;
    }
    IAST ast = (IAST) condition;
    if (ast.isAST2() && isComparison(ast)) {
      addZerosAndPoles(F.Subtract(ast.arg1(), ast.arg2()), x, min, max, points, engine);
      return;
    }
    if (isOrdering(ast)) {
      // a < p(x) < b changes its value where neighbouring sides are equal
      for (int i = 1; i < ast.size() - 1; i++) {
        addZerosAndPoles(F.Subtract(ast.get(i), ast.get(i + 1)), x, min, max, points, engine);
      }
      return;
    }
    for (IExpr arg : ast) {
      addComparisonPoints(arg, x, min, max, points, engine);
    }
  }

  /** The most points {@link #peakPoints} adds. */
  private static final int MAX_PEAK_POINTS = 60;

  /**
   * The multiples of a peak's width at which {@link #peakPoints} splits beside its maximum: 12
   * widths out the peak has dropped by a factor of at least <code>E^-144</code>.
   */
  private static final double[] PEAK_OFFSETS =
      {0.0, -1.0, 1.0, -3.0, 3.0, -6.0, 6.0, -12.0, 12.0};

  /** The coefficients of <code>p(c + t)</code> in <code>t</code>, from those of <code>p(x)</code>. */
  private static double[] taylorShift(double[] coefficients, double c) {
    double[] b = coefficients.clone();
    int n = b.length - 1;
    for (int k = 0; k < n; k++) {
      for (int j = n - 1; j >= k; j--) {
        b[j] += c * b[j + 1];
      }
    }
    return b;
  }

  /**
   * The points around the peaks of the factors <code>E^p</code> of the integrand, <code>p</code> a
   * polynomial in <code>x</code> of degree 2 or more: each maximum <code>c</code> of
   * <code>p</code> inside <code>(min, max)</code>, and the points one and five widths
   * <code>w = 1/Sqrt(-p''(c))</code> to each side of it. A peak much narrower than the range falls
   * between the nodes of every rule - <code>Exp(-10^6*(x-0.123456)^2)</code> on <code>[0, 10]</code>
   * samples as <code>0.0</code> everywhere - unless the range is split there.
   *
   * @return the sorted points, possibly empty
   */
  private static double[] peakPoints(IExpr function, ISymbol x, double min, double max,
      EvalEngine engine) {
    TreeSet<Double> points = new TreeSet<Double>();
    boolean numericMode = engine.isNumericMode();
    try {
      engine.setNumericMode(false);
      collectPeaks(function, x, min, max, points, engine);
    } catch (RuntimeException rex) {
      // integrate without the peaks found so far
      Errors.rethrowsInterruptException(rex);
    } finally {
      engine.setNumericMode(numericMode);
    }
    return points.stream().mapToDouble(Double::doubleValue).toArray();
  }

  private static void collectPeaks(IExpr expr, ISymbol x, double min, double max,
      Set<Double> points, EvalEngine engine) {
    if (!expr.isAST() || expr.isFree(x) || points.size() > MAX_PEAK_POINTS
        || expr.isAST(S.NIntegrate)) {
      return;
    }
    if (expr.isPower() && expr.base() == S.E) {
      addPeaks(expr.exponent(), x, min, max, points, engine);
    } else if (expr.isAST(S.Exp, 2)) {
      addPeaks(expr.first(), x, min, max, points, engine);
    }
    for (IExpr arg : (IAST) expr) {
      collectPeaks(arg, x, min, max, points, engine);
    }
  }

  /** The maxima of the polynomial <code>p</code> inside the range, with the points beside them. */
  private static void addPeaks(IExpr p, ISymbol x, double min, double max, Set<Double> points,
      EvalEngine engine) {
    if (!p.isPolynomial(F.list(x)) || !new VariablesSet(p).isSize(1)) {
      return;
    }
    double[] c = doubleCoefficients(engine.evaluate(F.Expand(p)), x, engine);
    if (c == null || c.length < 3 || c.length > MAX_BREAK_POINT_DEGREE + 1) {
      return;
    }
    // the coefficients of p'
    double[] d = new double[c.length - 1];
    for (int i = 0; i < d.length; i++) {
      d[i] = (i + 1) * c[i + 1];
    }
    List<Double> critical = new ArrayList<Double>();
    if (d.length == 2) {
      critical.add(-d[0] / d[1]);
    } else {
      IAST roots = RootsFunctions.roots(engine.evaluate(F.D(p, x)), true, F.list(x), engine);
      if (roots.isNIL()) {
        return;
      }
      for (IExpr root : roots) {
        if (root.isReal()) {
          critical.add(polish(d, root.evalf()));
        }
      }
    }
    double[] absolute = new double[c.length];
    for (int i = 0; i < c.length; i++) {
      absolute[i] = Math.abs(c[i]);
    }
    for (double point : critical) {
      if (!(point > min && point < max)) {
        continue;
      }
      // p(c + t) = p(c) + b2*t^2 + ...: a maximum if the first coefficient above the rounding
      // noise of the shift has an even index and is negative; the width is where p has dropped by 1
      double[] b = taylorShift(c, point);
      double[] noise = taylorShift(absolute, Math.abs(point));
      double width = Double.NaN;
      for (int k = 2; k < b.length; k++) {
        if (Math.abs(b[k]) > 1.0e-10 * noise[k]) {
          if (k % 2 == 0 && b[k] < 0.0) {
            width = Math.pow(-b[k], -1.0 / k);
          }
          break;
        }
      }
      if (!(width > 0.0) || !Double.isFinite(width)) {
        continue;
      }
      for (double offset : PEAK_OFFSETS) {
        double split = point + offset * width;
        if (split > min && split < max && Double.isFinite(split)) {
          points.add(split);
        }
      }
    }
  }

  /** The real zeros and poles of <code>expr</code>, if it is rational in <code>x</code>. */
  private static void addZerosAndPoles(IExpr expr, ISymbol x, double min, double max,
      Set<Double> points, EvalEngine engine) {
    if (expr.isFree(x)) {
      return;
    }
    if (expr.isPolynomial(F.list(x))) {
      // Together would pull a rationalized factor out of inexact coefficients
      addRealRoots(engine.evaluate(F.Expand(expr)), x, min, max, points, engine);
      return;
    }
    IExpr together = engine.evaluate(F.Together(expr));
    IExpr numerator = engine.evaluate(F.Numerator(together));
    IExpr denominator = engine.evaluate(F.Denominator(together));
    if (numerator.isPolynomial(F.list(x)) && denominator.isPolynomial(F.list(x))) {
      addRealRoots(numerator, x, min, max, points, engine);
      addRealRoots(denominator, x, min, max, points, engine);
    } else {
      addSignChanges(expr, x, min, max, points, engine);
    }
  }

  /** The grid on which {@link #addSignChanges} looks for the zeros. */
  private static final int SIGN_CHANGE_GRID = 256;

  /** The grid of {@link #addSignChanges} for the inner integrals of a nest. */
  private static final int NESTED_SIGN_CHANGE_GRID = 48;

  /**
   * The points where an <code>expr</code> which isn't rational in <code>x</code> changes its sign,
   * as <code>E^x - 2</code> does: the sign changes between neighbouring points of a grid, and those
   * beside a minimum of the absolute value on the grid, each found by bisection. None if there are
   * more than {@link #MAX_STEP_BREAK_POINTS}.
   */
  private static void addSignChanges(IExpr expr, ISymbol x, double min, double max,
      Set<Double> points, EvalEngine engine) {
    if (!new VariablesSet(expr).isSize(1)) {
      return;
    }
    final UnaryNumerical g = new UnaryNumerical(expr, x, Double.NaN, engine);
    final int n = NEST_DEPTH.get()[0] > 0 ? NESTED_SIGN_CHANGE_GRID : SIGN_CHANGE_GRID;
    double[] at = new double[n + 1];
    double[] values = new double[n + 1];
    for (int i = 0; i <= n; i++) {
      // the ends themselves may be singular
      double t = i == 0 ? 1.0e-9 : i == n ? 1.0 - 1.0e-9 : (double) i / n;
      at[i] = pointOfRange(min, max, t);
      values[i] = g.value(at[i]);
    }
    engine.checkTimeLimit();
    TreeSet<Double> zeros = new TreeSet<Double>();
    for (int i = 0; i < n; i++) {
      if (values[i] * values[i + 1] < 0.0) {
        zeros.add(signChange(g, at[i], at[i + 1], values[i]));
      } else if (values[i] == 0.0 && i > 0 && values[i - 1] * values[i + 1] < 0.0) {
        zeros.add(at[i]);
      } else if (i > 0 && values[i - 1] * values[i + 1] > 0.0 && values[i - 1] * values[i] > 0.0
          && Math.abs(values[i]) <= Math.abs(values[i - 1])
          && Math.abs(values[i]) <= Math.abs(values[i + 1])) {
        // two zeros between the points of the grid
        double inside = oppositeSign(g, at[i - 1], at[i + 1], values[i]);
        if (!Double.isNaN(inside)) {
          zeros.add(signChange(g, at[i - 1], inside, values[i - 1]));
          zeros.add(signChange(g, at[i + 1], inside, values[i + 1]));
        }
      }
    }
    if (zeros.size() <= MAX_STEP_BREAK_POINTS) {
      for (double zero : zeros) {
        if (isInsideRange(zero, min, max)) {
          points.add(zero);
        }
      }
    }
  }

  /**
   * The point between <code>from</code>, where <code>g</code> has the sign of <code>value</code>,
   * and <code>to</code>, where it has the other one, at which the sign changes.
   */
  private static double signChange(UnaryNumerical g, double from, double to, double value) {
    double a = from;
    double b = to;
    while (true) {
      double middle = 0.5 * (a + b);
      if (middle == a || middle == b) {
        return b;
      }
      double v = g.value(middle);
      if (v == 0.0) {
        return middle;
      }
      if (v * value > 0.0) {
        a = middle;
      } else {
        b = middle;
      }
    }
  }

  /**
   * A point in <code>(a, b)</code> at which <code>g</code> doesn't have the sign of
   * <code>value</code>, searched in the direction of the minimum of <code>|g|</code>;
   * {@link Double#NaN} if there is none.
   */
  private static double oppositeSign(UnaryNumerical g, double a, double b, double value) {
    final double ratio = 0.5 * (Math.sqrt(5.0) - 1.0);
    for (int k = 0; k < 40; k++) {
      double m1 = b - ratio * (b - a);
      double m2 = a + ratio * (b - a);
      double v1 = g.value(m1);
      double v2 = g.value(m2);
      if (v1 * value < 0.0) {
        return m1;
      }
      if (v2 * value < 0.0) {
        return m2;
      }
      if (Math.abs(v1) <= Math.abs(v2)) {
        b = m2;
      } else {
        a = m1;
      }
    }
    return Double.NaN;
  }

  /**
   * Whether a break point lies inside of a range, by more than the rounding of a finite end: a jump
   * at <code>10^(-15)</code> is inside of <code>[0, 1]</code>.
   */
  private static boolean isInsideRange(double value, double min, double max) {
    final double width = Double.isInfinite(max - min) ? 1.0 : max - min;
    return value > min + endMargin(min, width) && value < max - endMargin(max, width);
  }

  private static double endMargin(double end, double width) {
    return Double.isInfinite(end) ? 0.0 : Math.max(8.0 * Math.ulp(end), 1.0e-30 * width);
  }

  /** The point of a range, an infinite end of which is mapped, at <code>t</code> in (0, 1). */
  private static double pointOfRange(double min, double max, double t) {
    if (min == Double.NEGATIVE_INFINITY && max == Double.POSITIVE_INFINITY) {
      return Math.tan(Math.PI * (t - 0.5));
    }
    if (max == Double.POSITIVE_INFINITY) {
      return min + t / (1.0 - t);
    }
    if (min == Double.NEGATIVE_INFINITY) {
      return max - (1.0 - t) / t;
    }
    return min + (max - min) * t;
  }

  /**
   * The points where the linear <code>arg</code> crosses <code>n + offset</code> for an integer
   * <code>n</code>. None if there are more than {@link #MAX_STEP_BREAK_POINTS}.
   */
  private static void addIntegerCrossings(IExpr arg, ISymbol x, double min, double max,
      double offset, Set<Double> points, EvalEngine engine) {
    if (Double.isInfinite(min) || Double.isInfinite(max)) {
      return;
    }
    IExpr[] linear = arg.linear(x);
    if (linear == null) {
      addRationalCrossings(arg, x, min, max, offset, points, engine);
      return;
    }
    double l0 = linear[0].evalfNaN();
    double l1 = linear[1].evalfNaN();
    if (!Double.isFinite(l0) || !Double.isFinite(l1) || l1 == 0.0) {
      return;
    }
    double from = Math.min(l0 + l1 * min, l0 + l1 * max) - offset;
    double to = Math.max(l0 + l1 * min, l0 + l1 * max) - offset;
    if (to - from > MAX_STEP_BREAK_POINTS) {
      return;
    }
    double margin = 1.0e-12 * (max - min);
    for (double n = Math.ceil(from); n <= to; n++) {
      double point = (n + offset - l0) / l1;
      if (point > min + margin && point < max - margin) {
        points.add(point);
      }
    }
  }

  /** The samples from which {@link #addRationalCrossings} takes the range of the argument. */
  private static final int CROSSING_SAMPLES = 256;

  /**
   * The points where the rational <code>arg = p/q</code> crosses <code>n + offset</code> for an
   * integer <code>n</code>: the real roots of <code>p - (n + offset)*q</code> for the integers in
   * the range the samples of <code>arg</code> span, widened by 1; for an <code>arg</code> which
   * isn't rational the sign changes of <code>arg - (n + offset)</code>. None if there are more
   * than {@link #MAX_STEP_BREAK_POINTS}.
   */
  private static void addRationalCrossings(IExpr arg, ISymbol x, double min, double max,
      double offset, Set<Double> points, EvalEngine engine) {
    if (!Double.isFinite(min) || !Double.isFinite(max) || !new VariablesSet(arg).isSize(1)) {
      return;
    }
    IExpr together = engine.evaluate(F.Together(arg));
    IExpr numerator = engine.evaluate(F.Numerator(together));
    IExpr denominator = engine.evaluate(F.Denominator(together));
    final boolean rational =
        numerator.isPolynomial(F.list(x)) && denominator.isPolynomial(F.list(x));
    UnaryNumerical g = new UnaryNumerical(arg, x, Double.NaN, engine);
    double low = Double.POSITIVE_INFINITY;
    double high = Double.NEGATIVE_INFINITY;
    for (int i = 0; i <= CROSSING_SAMPLES; i++) {
      double value = g.value(min + (max - min) * i / CROSSING_SAMPLES);
      if (Double.isFinite(value)) {
        low = Math.min(low, value);
        high = Math.max(high, value);
      }
    }
    if (!(low <= high) || high - low > MAX_STEP_BREAK_POINTS) {
      return;
    }
    IExpr shift = offset == 0.5 ? F.C1D2 : F.C0;
    for (long n = (long) Math.floor(low - offset) - 1; n <= (long) Math.ceil(high - offset)
        + 1; n++) {
      engine.checkTimeLimit();
      IExpr level = engine.evaluate(F.Plus(F.ZZ(n), shift));
      if (!rational) {
        if (n + offset > low && n + offset < high) {
          addSignChanges(F.Subtract(arg, level), x, min, max, points, engine);
        }
        continue;
      }
      addRealRoots(engine.evaluate(F.Expand(F.Subtract(numerator, F.Times(level, denominator)))),
          x, min, max, points, engine);
    }
  }

  private static void addRealRoots(IExpr polynomial, ISymbol x, double min, double max,
      Set<Double> points, EvalEngine engine) {
    if (polynomial.isFree(x) || !polynomial.isPolynomial(F.list(x))
        || !new VariablesSet(polynomial).isSize(1)) {
      // other variables (the outer variable of a nested NIntegrate) leave no numeric roots
      return;
    }
    if (engine.evaluate(F.Exponent(polynomial, x)).toIntDefault() > MAX_BREAK_POINT_DEGREE) {
      return;
    }
    double[] coefficients = doubleCoefficients(polynomial, x, engine);
    if (coefficients != null && coefficients.length == 3 && coefficients[2] != 0.0) {
      // a quadratic in closed form: the roots of a Boole(p^2 + q^2 < 1) condition have to be
      // exact to machine precision, or the outer integral of a nested NIntegrate sees noise
      double c = coefficients[0];
      double b = coefficients[1];
      double a = coefficients[2];
      double discriminant = b * b - 4.0 * a * c;
      if (discriminant > 0.0) {
        double q = -0.5 * (b + Math.copySign(Math.sqrt(discriminant), b));
        for (double value : new double[] {q / a, c / q}) {
          // a root at an endpoint needs no split
          if (isInsideRange(value, min, max)) {
            points.add(value);
          }
        }
      }
      return;
    }
    IAST roots = RootsFunctions.roots(polynomial, true, F.list(x), engine);
    if (roots.isNIL()) {
      return;
    }
    for (IExpr r : roots) {
      // an exact root like 2^(1/3)
      final IExpr root = r.isNumber() ? r : engine.evalN(r);
      if (root.isReal()) {
        double value = polish(coefficients, root.evalf());
        if (isInsideRange(value, min, max)) {
          points.add(value);
        }
      }
    }
  }

  /**
   * The coefficients <code>{c0, c1, ...}</code> of a univariate polynomial as doubles, or
   * <code>null</code>.
   */
  private static double[] doubleCoefficients(IExpr polynomial, ISymbol x, EvalEngine engine) {
    IExpr list = engine.evaluate(F.CoefficientList(polynomial, x));
    if (!list.isList() || list.argSize() == 0) {
      return null;
    }
    double[] coefficients = new double[list.argSize()];
    for (int i = 0; i < coefficients.length; i++) {
      coefficients[i] = list.getAt(i + 1).evalfNaN();
      if (!Double.isFinite(coefficients[i])) {
        return null;
      }
    }
    return coefficients;
  }

  /** A few Newton steps on the polynomial, keeping the root when they do not improve it. */
  private static double polish(double[] coefficients, double root) {
    if (coefficients == null || coefficients.length < 2) {
      return root;
    }
    double best = root;
    double bestValue = Math.abs(horner(coefficients, root, false));
    for (int i = 0; i < 4; i++) {
      double derivative = horner(coefficients, root, true);
      if (derivative == 0.0) {
        break;
      }
      root -= horner(coefficients, root, false) / derivative;
      double value = Math.abs(horner(coefficients, root, false));
      if (!(value < bestValue)) {
        break;
      }
      best = root;
      bestValue = value;
    }
    return best;
  }

  /** The polynomial, or its derivative, at <code>x</code>. */
  private static double horner(double[] coefficients, double x, boolean derivative) {
    double result = 0.0;
    for (int i = coefficients.length - 1; i >= (derivative ? 1 : 0); i--) {
      result = result * x + (derivative ? i * coefficients[i] : coefficients[i]);
    }
    return result;
  }

  /**
   * QAGS on a finite, QAGI on an infinite range.
   *
   * @throws NonConvergence if the rule did not converge
   */
  private static double quadpack(DoubleUnaryOperator f, double min, double max, double epsabs,
      double epsrel, int maxEvaluations) {
    QuadratureResult result =
        new GaussKronrod(epsabs, epsrel, maxEvaluations).integrate(f, min, max);
    if (result.status != QuadratureResult.STATUS_OK) {
      throw new NonConvergence(result);
    }
    return result.estimate;
  }

  /**
   * The <code>Method -> Automatic</code> strategy over <code>[min, max]</code>, piece by piece
   * between the <code>breakPoints</code>: QAGS or QAGI (the QUADPACK port in {@link GaussKronrod}).
   * <ul>
   * <li>A piece which stops at a sample that cannot be evaluated inside it - the pole of
   * <code>1/Sin(x)</code> is the centre node of <code>[-1, 1]</code> - is split there, so the point
   * becomes an endpoint the extrapolation can judge (at most {@link #MAX_SAMPLE_SPLITS}
   * times).</li>
   * <li>A piece which fails with anything but "divergent" gets a second try with the tanh-sinh
   * rule, which copes with endpoint behaviour it was not told about.</li>
   * </ul>
   *
   * @return the sum over the pieces; its status is the first failure, which stops the loop
   */
  private static QuadratureResult integrateAutomatic(UnaryNumerical sampler, double min, double max,
      double[] breakPoints, double epsabs, double epsrel, int maxEvaluations) {
    // value() turns a sample which cannot be evaluated into NaN, applyAsDouble() rethrows
    DoubleUnaryOperator f = sampler::value;
    GaussKronrod qags = new GaussKronrod(epsabs, epsrel, maxEvaluations);
    ArrayDeque<double[]> pieces = new ArrayDeque<double[]>();
    double lower = min;
    for (int i = 0; i <= breakPoints.length; i++) {
      double upper = i < breakPoints.length ? breakPoints[i] : max;
      pieces.add(new double[] {lower, upper});
      lower = upper;
    }
    double sum = 0.0;
    double error = 0.0;
    int evaluations = 0;
    int sampleSplits = 0;
    while (!pieces.isEmpty()) {
      double[] range = pieces.poll();
      QuadratureResult piece = qags.integrate(f, range[0], range[1]);
      evaluations += piece.evaluations;
      if (piece.status == QuadratureResult.STATUS_BAD_INTEGRAND && sampleSplits < MAX_SAMPLE_SPLITS
          && piece.worstPoint > range[0] && piece.worstPoint < range[1]) {
        sampleSplits++;
        pieces.addFirst(new double[] {piece.worstPoint, range[1]});
        pieces.addFirst(new double[] {range[0], piece.worstPoint});
        continue;
      }
      if (piece.status != QuadratureResult.STATUS_OK && Double.isFinite(piece.estimate)) {
        // a narrow interior peak looks like roundoff, a bad integrand or even divergence to QAGS:
        // bisect without its stopping tests (a divergent integral only exhausts the budget)
        QuadratureResult plain =
            GaussKronrod.adaptive(f, range[0], range[1], epsabs, epsrel, maxEvaluations);
        evaluations += plain.evaluations;
        if (plain.status == QuadratureResult.STATUS_OK && Double.isFinite(plain.estimate)) {
          piece = plain;
        }
      }
      if (piece.status != QuadratureResult.STATUS_OK
          && piece.status != QuadratureResult.STATUS_DIVERGENT) {
        QuadratureResult tanhSinh =
            new TanhSinh(Math.max(epsrel, epsabs), maxEvaluations).integrate(f, range[0], range[1]);
        evaluations += tanhSinh.evaluations;
        if (tanhSinh.converged && Double.isFinite(tanhSinh.estimate)) {
          piece = new QuadratureResult(tanhSinh.estimate, piece.error, piece.evaluations,
              QuadratureResult.STATUS_OK, Double.NaN);
        }
      }
      if (piece.status != QuadratureResult.STATUS_OK) {
        return new QuadratureResult(sum + piece.estimate, error + piece.error, evaluations,
            piece.status, piece.worstPoint);
      }
      sum += piece.estimate;
      error += piece.error;
    }
    return new QuadratureResult(sum, error, evaluations, QuadratureResult.STATUS_OK, Double.NaN);
  }

  /**
   * <code>g(x)*Sin(w*x+c)</code> or <code>g(x)*Cos(w*x+c)</code> over an infinite range, with
   * numeric <code>w != 0</code> and <code>c</code> and a <code>g</code> which tends to
   * <code>0</code> towards each infinite limit: sum the half periods with {@link OscillatoryTail}.
   *
   * @return <code>null</code> if the integrand does not have that shape
   */
  private static QuadratureResult integrateOscillatory(IExpr function, ISymbol x, UnaryNumerical f,
      double min, double max, double epsabs, double epsrel, int maxEvaluations, EvalEngine engine) {
    if (Double.isFinite(min) && Double.isFinite(max)) {
      return null;
    }
    IAST factors = function.isTimes() ? (IAST) function : F.Times(function);
    for (int i = 1; i < factors.size(); i++) {
      IExpr factor = factors.get(i);
      if (!(factor.isSin() || factor.isCos())) {
        continue;
      }
      IExpr[] linear = factor.first().linear(x);
      if (linear == null) {
        continue;
      }
      double c = linear[0].evalfNaN();
      double w = linear[1].evalfNaN();
      if (!Double.isFinite(c) || !Double.isFinite(w) || w == 0.0) {
        continue;
      }
      IExpr g = factors.removeAtCopy(i).oneIdentity1();
      if (g.isFree(S.Sin) && g.isFree(S.Cos)) {
        boolean cosine = factor.isCos();
        return oscillatoryRange(g, x, f, min, max, w, c, cosine, epsabs, epsrel, maxEvaluations,
            engine);
      }
    }
    return null;
  }

  private static QuadratureResult oscillatoryRange(IExpr g, ISymbol x, UnaryNumerical f, double min,
      double max, double w, double c, boolean cosine, double epsabs, double epsrel,
      int maxEvaluations, EvalEngine engine) {
    boolean upperInfinite = max == Double.POSITIVE_INFINITY;
    boolean lowerInfinite = min == Double.NEGATIVE_INFINITY;
    if ((upperInfinite && !limitIsZero(g, x, F.CInfinity, engine))
        || (lowerInfinite && !limitIsZero(g, x, F.CNInfinity, engine))) {
      // Wynn acceleration would give the divergent Integrate(Sin(x),{x,0,Infinity}) the value 1
      return null;
    }
    if (upperInfinite && lowerInfinite) {
      QuadratureResult right =
          OscillatoryTail.integrate(f::value, 0.0, w, c, cosine, epsabs, epsrel, maxEvaluations);
      if (right.status != QuadratureResult.STATUS_OK) {
        return right;
      }
      QuadratureResult left = OscillatoryTail.integrate(t -> f.value(-t), 0.0, -w, c, cosine,
          epsabs, epsrel, maxEvaluations);
      return sum(right, left);
    }
    if (upperInfinite) {
      return OscillatoryTail.integrate(f::value, min, w, c, cosine, epsabs, epsrel, maxEvaluations);
    }
    // Integrate(f(x), {x, -Infinity, b}) == Integrate(f(-t), {t, -b, Infinity})
    return OscillatoryTail.integrate(t -> f.value(-t), -max, -w, c, cosine, epsabs, epsrel,
        maxEvaluations);
  }

  /** The trigonometric heads whose argument sets the period of a periodic integrand. */
  private static final Set<IExpr> PERIODIC_HEADS =
      Set.of(S.Sin, S.Cos, S.Tan, S.Cot, S.Sec, S.Csc);

  /**
   * An integrand over an infinite range in which <code>x</code> appears in trigonometric functions
   * of <code>w*x+c</code> with commensurate frequencies, and otherwise only in an envelope which
   * decays - <code>1/((2+Sin(x))*(1+x^2))</code>: integrate period by period and extrapolate with
   * {@link OscillatoryTail#integratePeriods}.
   *
   * @return <code>null</code> if the integrand does not have that shape, or if the integrals over
   *         periods far out do not decay faster than <code>1/x</code>
   */
  private static QuadratureResult integratePeriodic(IExpr function, ISymbol x, UnaryNumerical f,
      double min, double max, double epsabs, double epsrel, int maxEvaluations,
      EvalEngine engine) {
    if (Double.isFinite(min) && Double.isFinite(max)) {
      return null;
    }
    double period = commonPeriod(function, x, engine);
    if (!(period > 0.0) || !Double.isFinite(period)) {
      return null;
    }
    DoubleUnaryOperator right = f::value;
    DoubleUnaryOperator left = t -> f.value(-t);
    if (min == Double.NEGATIVE_INFINITY && max == Double.POSITIVE_INFINITY) {
      if (!decaysFast(right, 0.0, period, epsabs, epsrel, maxEvaluations)
          || !decaysFast(left, 0.0, period, epsabs, epsrel, maxEvaluations)) {
        return null;
      }
      QuadratureResult upper =
          OscillatoryTail.integratePeriods(right, 0.0, period, epsabs, epsrel, maxEvaluations,
              engine);
      if (upper.status != QuadratureResult.STATUS_OK) {
        return upper;
      }
      return sum(upper,
          OscillatoryTail.integratePeriods(left, 0.0, period, epsabs, epsrel, maxEvaluations,
              engine));
    }
    // Integrate(f(x), {x, -Infinity, b}) == Integrate(f(-t), {t, -b, Infinity})
    DoubleUnaryOperator g = max == Double.POSITIVE_INFINITY ? right : left;
    double a = max == Double.POSITIVE_INFINITY ? min : -max;
    if (!decaysFast(g, a, period, epsabs, epsrel, maxEvaluations)) {
      return null;
    }
    return OscillatoryTail.integratePeriods(g, a, period, epsabs, epsrel, maxEvaluations, engine);
  }

  /**
   * The period <code>2*Pi/w</code> of the trigonometric functions of <code>w*x+c</code> in the
   * function, for the largest <code>w</code> of which all their frequencies are integer
   * multiples.
   *
   * @return <code>NaN</code> if there is no such period
   * @see #commonPeriodExpr(IExpr, ISymbol, EvalEngine)
   */
  private static double commonPeriod(IExpr function, ISymbol x, EvalEngine engine) {
    IExpr period = commonPeriodExpr(function, x, engine);
    return period.isPresent() ? period.evalfNaN() : Double.NaN;
  }

  /**
   * The exact period <code>2*Pi/w</code> of the trigonometric functions of <code>w*x+c</code> in
   * the function, for the largest <code>w</code> of which all their frequencies are integer
   * multiples.
   *
   * @return {@link F#NIL} if <code>x</code> appears in no such function, in one of a non-linear
   *         argument, or the frequencies are not commensurate
   */
  private static @AllowNIL IExpr commonPeriodExpr(IExpr function, ISymbol x, EvalEngine engine) {
    List<IExpr> frequencies = new ArrayList<IExpr>();
    if (!collectFrequencies(function, x, frequencies) || frequencies.isEmpty()) {
      return F.NIL;
    }
    IExpr base = frequencies.get(0);
    IInteger numerators = F.C0;
    IInteger denominators = F.C1;
    for (IExpr w : frequencies) {
      IExpr ratio = engine.evaluate(F.Divide(w, base));
      if (!ratio.isRational()) {
        return F.NIL;
      }
      IRational r = (IRational) ratio;
      numerators = numerators.gcd(r.numerator().abs());
      denominators = denominators.lcm(r.denominator());
    }
    IExpr period = engine.evaluate(
        F.Abs(F.Divide(F.Times(F.C2Pi, denominators), F.Times(base, numerators))));
    double value = period.evalfNaN();
    return value > 0.0 && Double.isFinite(value) ? period : F.NIL;
  }

  /**
   * Add the frequencies <code>w</code> of the trigonometric functions of <code>w*x+c</code> in the
   * expression.
   *
   * @return <code>false</code> if <code>x</code> appears in a trigonometric function of another
   *         argument
   */
  private static boolean collectFrequencies(IExpr expr, ISymbol x, List<IExpr> frequencies) {
    if (!expr.isAST() || expr.isFree(x)) {
      return true;
    }
    if (expr.isAST1() && PERIODIC_HEADS.contains(expr.head())) {
      IExpr[] linear = expr.first().linear(x);
      if (linear == null || !linear[0].isFree(x) || !linear[1].isNumericFunction()
          || linear[1].isZero()) {
        return false;
      }
      frequencies.add(linear[1]);
      return true;
    }
    IAST ast = (IAST) expr;
    for (int i = 0; i < ast.size(); i++) {
      if (!collectFrequencies(ast.get(i), x, frequencies)) {
        return false;
      }
    }
    return true;
  }

  /**
   * The integrals over a period near <code>a+100*period</code> and near
   * <code>a+10000*period</code> fall at least like <code>x^(-3/2)</code>: their series converges,
   * whether they alternate or not. A positive integrand which decays like <code>1/Sqrt(x)</code>
   * diverges, and the Levin transformation would still give it a value.
   */
  private static boolean decaysFast(DoubleUnaryOperator f, double a, double period, double epsabs,
      double epsrel, int maxEvaluations) {
    GaussKronrod rule = new GaussKronrod(epsabs * 1.0e-6, epsrel, maxEvaluations);
    // out to the right of a, 100 times as far for the second period
    double x1 = Math.abs(a) + 100.0 * period;
    double x2 = 100.0 * x1;
    QuadratureResult near = rule.integrate(f, x1, x1 + period);
    QuadratureResult far = rule.integrate(f, x2, x2 + period);
    if (near.status != QuadratureResult.STATUS_OK || far.status != QuadratureResult.STATUS_OK
        || !Double.isFinite(near.estimate) || !Double.isFinite(far.estimate)) {
      return false;
    }
    double i1 = Math.abs(near.estimate);
    double i2 = Math.abs(far.estimate);
    if (i2 == 0.0) {
      return true;
    }
    if (i1 == 0.0) {
      return false;
    }
    return Math.log(i1 / i2) / Math.log(100.0) >= 1.5;
  }

  private static QuadratureResult sum(QuadratureResult first, QuadratureResult second) {
    QuadratureResult worse = first.status >= second.status ? first : second;
    return new QuadratureResult(first.estimate + second.estimate, first.error + second.error,
        first.evaluations + second.evaluations, worse.status, worse.worstPoint);
  }

  /** Grid of the search for real zeros of a denominator along the inner range. */
  private static final int SINGULARITY_GRID = 256;

  /**
   * A point where the integrand of a two-dimensional integral is singular on an end of the outer
   * range, inside the inner range: a zero of its denominator with the outer variable at that end.
   * Near the end the inner integrand has a peak there, which gets narrower towards the end while
   * its area stays - once no node of a rule lands on it, the inner integral jumps. Split at the
   * point, the peak lies next to an end of a piece, where the bisections go.
   *
   * @return the inner iterator <code>{y, c, y1, ..., d}</code> through the points, or
   *         {@link F#NIL}
   */
  private static IExpr boundarySingularities(IExpr integrand, IAST outer, IAST inner,
      EvalEngine engine) {
    if (!inner.isList3() || !outer.isList3() || !inner.arg1().isSymbol()
        || !outer.arg1().isSymbol()) {
      return F.NIL;
    }
    final ISymbol x = (ISymbol) outer.arg1();
    final ISymbol y = (ISymbol) inner.arg1();
    final double c = inner.arg2().evalfNaN();
    final double d = inner.arg3().evalfNaN();
    if (!Double.isFinite(c) || !Double.isFinite(d) || !(c < d)) {
      return F.NIL;
    }
    if (!integrand.has(e -> e.isPower() && !(e.exponent().isReal() && !e.exponent().isNegative())
        && !(e.base().isFree(x) && e.base().isFree(y)), true)) {
      // no power can bring in a denominator with a zero. The integral over an inner range is
      // evaluated for every outer abscissa
      return F.NIL;
    }
    try {
      IExpr denominator = engine.evalQuiet(F.Denominator(F.Together(integrand)));
      if (denominator.isFree(y) || denominator.isFree(x)) {
        return F.NIL;
      }
      TreeSet<Double> points = new TreeSet<Double>();
      for (IExpr end : new IExpr[] {outer.arg2(), outer.arg3()}) {
        if (!Double.isFinite(end.evalfNaN())) {
          continue;
        }
        IExpr g = engine.evalQuiet(F.subst(denominator, x, end));
        if (g.isFree(y)) {
          continue;
        }
        realZeros(new UnaryNumerical(g, y, Double.NaN, engine), c, d, points);
      }
      if (points.isEmpty()) {
        return F.NIL;
      }
      IASTAppendable iterator = F.ListAlloc(points.size() + 3);
      iterator.append(y);
      iterator.append(inner.arg2());
      for (Double point : points) {
        iterator.append(F.num(point));
      }
      iterator.append(inner.arg3());
      return iterator;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    }
  }

  /**
   * Add the real zeros of <code>g</code> strictly inside <code>(c, d)</code>, found as the minima
   * of <code>|g|</code> on a grid, refined by a golden section search and snapped to
   * <code>0</code> or the midpoint where these are at least as good.
   */
  private static void realZeros(UnaryNumerical g, double c, double d, TreeSet<Double> points) {
    final double h = (d - c) / SINGULARITY_GRID;
    double[] values = new double[SINGULARITY_GRID + 1];
    double scale = 0.0;
    for (int i = 0; i <= SINGULARITY_GRID; i++) {
      values[i] = Math.abs(g.value(c + i * h));
      if (Double.isFinite(values[i])) {
        scale = Math.max(scale, values[i]);
      }
    }
    if (!(scale > 0.0)) {
      return;
    }
    for (int i = 1; i < SINGULARITY_GRID; i++) {
      if (!(values[i] <= values[i - 1] && values[i] <= values[i + 1])) {
        continue;
      }
      double lo = c + (i - 1) * h;
      double hi = c + (i + 1) * h;
      final double ratio = 0.5 * (Math.sqrt(5.0) - 1.0);
      for (int k = 0; k < 100 && hi - lo > 4.0 * Math.ulp(Math.max(Math.abs(lo), Math.abs(hi))); k++) {
        double m1 = hi - ratio * (hi - lo);
        double m2 = lo + ratio * (hi - lo);
        if (Math.abs(g.value(m1)) <= Math.abs(g.value(m2))) {
          hi = m2;
        } else {
          lo = m1;
        }
      }
      double zero = 0.5 * (lo + hi);
      double best = Math.abs(g.value(zero));
      for (double nice : new double[] {0.0, 0.5 * (c + d)}) {
        if (Math.abs(nice - zero) < 1.0e-6 * (d - c) && Math.abs(g.value(nice)) <= best) {
          zero = nice;
          best = Math.abs(g.value(nice));
        }
      }
      if (best <= 1.0e-10 * scale && zero - c > 1.0e-8 * (d - c) && d - zero > 1.0e-8 * (d - c)) {
        points.add(zero);
      }
    }
  }

  private static boolean limitIsZero(IExpr g, ISymbol x, IExpr point, EvalEngine engine) {
    try {
      return engine.evalQuiet(F.Limit(g, F.Rule(x, point))).isZero();
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return false;
    }
  }

  public NIntegrate() {
    // default ctor
  }

  /**
   * A multidimensional integral over a box with numeric limits whose integrand has a variable
   * which is no integration variable can't be sampled: print <code>NIntegrate::inumr</code> for
   * the whole region once, instead of a message for every inner integral.
   *
   * @param ast <code>NIntegrate(f, {x, x0, x1}, {y, y0, y1}, ...)</code>
   * @param argSize the number of arguments without the options
   * @param integrand the evaluated integrand
   * @return <code>true</code> if the message was printed
   */
  private static boolean isNonNumericIntegrand(IAST ast, int argSize, IExpr integrand,
      EvalEngine engine) {
    IASTAppendable boundaries = F.ListAlloc(argSize - 1);
    for (int i = 2; i <= argSize; i++) {
      IAST iterator = (IAST) ast.get(i);
      if (!Double.isFinite(iterator.arg2().evalfNaN())
          || !Double.isFinite(iterator.arg3().evalfNaN())) {
        return false;
      }
      boundaries.append(F.List(iterator.arg2(), iterator.arg3()));
    }
    IAST variables = new VariablesSet(integrand).getVarList();
    if (!variables.exists(v -> {
      for (int i = 2; i <= argSize; i++) {
        if (ast.get(i).first().equals(v)) {
          return false;
        }
      }
      return true;
    })) {
      return false;
    }
    // a variable bound inside the integrand, as k of an unevaluated Sum(f(k, x), {k, 1, n}), is
    // not free: the integrand is non-numerical only if its value at the centre of the box is
    IASTAppendable centre = F.ListAlloc(argSize - 1);
    for (int i = 2; i <= argSize; i++) {
      IAST iterator = (IAST) ast.get(i);
      centre.append(F.Rule(iterator.arg1(),
          F.num((iterator.arg2().evalf() + iterator.arg3().evalf()) / 2.0)));
    }
    try {
      IExpr sample = engine.evalN(F.subst(integrand, centre));
      if (sample.isNumber()) {
        return false;
      }
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return false;
    }
    // The integrand `1` has evaluated to non-numerical values for all sampling points in the
    // region with boundaries `2`.
    Errors.printMessage(ast.topHead(), "inumr", F.List(integrand, boundaries), engine);
    return true;
  }

  /**
   * Whether <code>spec</code> is <code>Element({x, y, z}, region)</code> with three distinct
   * variables and a <code>Sphere</code> or <code>Ball</code> of <code>0</code> to <code>2</code>
   * arguments as the region.
   */
  private static boolean isSphericalRegionSpec(IExpr spec) {
    if (!spec.isAST(S.Element, 3) || !spec.first().isList() || spec.first().argSize() != 3) {
      return false;
    }
    IAST variables = (IAST) spec.first();
    if (!variables.forAll(x -> x.isVariable() && !x.isBuiltInSymbol())
        || variables.arg1().equals(variables.arg2()) || variables.arg1().equals(variables.arg3())
        || variables.arg2().equals(variables.arg3())) {
      return false;
    }
    IExpr region = spec.second();
    return (region.isAST(S.Sphere) || region.isAST(S.Ball)) && region.argSize() <= 2;
  }

  /**
   * A unit vector in no symmetry plane of the Lebedev rules: the point where the integrand is first
   * sampled is no node of the rules, which contain the points on the axes.
   */
  private static final double[] SAMPLE_DIRECTION = {0.6, 0.48, 0.64};

  /**
   * <code>NIntegrate(f, Element({x, y, z}, Sphere(c, r)))</code> over the surface of the sphere or
   * <code>NIntegrate(f, Element({x, y, z}, Ball(c, r)))</code> over the ball. The center
   * <code>c</code> is <code>{0, 0, 0}</code> and the radius <code>r</code> is <code>1</code> by
   * default.
   *
   * <p>
   * The Lebedev rules on the sphere integrate a smooth integrand in machine precision; a
   * <code>WorkingPrecision</code> above it gives message <code>precgt</code>. An integrand with a
   * value which isn't finite at a node, and a sphere or ball on which the rules don't converge,
   * take the iterated integral in spherical coordinates instead.
   */
  private static IExpr sphericalRegionIntegral(IAST ast, IExpr function, IAST spec, double epsrel,
      double epsabs, IExpr workingPrecision, IAST originalAST, EvalEngine engine) {
    IAST variables = (IAST) spec.first();
    IAST region = (IAST) spec.second();
    final boolean sphere = region.isAST(S.Sphere);
    IExpr exactCenter = region.argSize() >= 1 ? region.arg1() : F.List(F.C0, F.C0, F.C0);
    IExpr exactRadius = region.argSize() == 2 ? region.arg2() : F.C1;
    IExpr c = engine.evalN(exactCenter);
    if (c.isList() && c.argSize() != 3) {
      // The number of variables `1` should match the region embedding dimension `2`.
      return Errors.printMessage(ast.topHead(), "vedim", F.List(F.C3, F.ZZ(c.argSize())),
          engine);
    }
    if (!c.isList()) {
      // Invalid integration variable or limit(s) in `1`.
      return Errors.printMessage(ast.topHead(), "ilim", F.List(spec), engine);
    }
    double[] center = new double[3];
    for (int i = 0; i < 3; i++) {
      center[i] = c.getAt(i + 1).evalfNaN();
    }
    double radius = exactRadius.evalfNaN();
    if (!Double.isFinite(center[0]) || !Double.isFinite(center[1]) || !Double.isFinite(center[2])
        || !(radius > 0.0) || !Double.isFinite(radius)) {
      // Invalid integration variable or limit(s) in `1`.
      return Errors.printMessage(ast.topHead(), "ilim", F.List(spec), engine);
    }
    if (workingPrecision != S.MachinePrecision && !workingPrecision.isAutomatic()) {
      double digits = workingPrecision.evalfNaN();
      if (!Double.isFinite(digits) || digits <= 0.0) {
        // The value of the option WorkingPrecision -> `1` is not a positive machine-sized real or
        // integer.
        return Errors.printMessage(ast.topHead(), "wprec", F.List(workingPrecision), engine);
      }
      if (digits > ParserConfig.MACHINE_PRECISION) {
        // the rules only exist in machine precision, and the iterated integral in a higher
        // precision takes minutes
        // Requested precision `1` is greater than `2`.
        Errors.printMessage(ast.topHead(), "precgt",
            F.List(workingPrecision, S.MachinePrecision), engine);
      }
    }
    IExpr integrand = engine.evaluate(function);
    IExpr sample = engine.evalN(F.subst(integrand,
        F.List(F.Rule(variables.arg1(), F.num(center[0] + radius * SAMPLE_DIRECTION[0])),
            F.Rule(variables.arg2(), F.num(center[1] + radius * SAMPLE_DIRECTION[1])),
            F.Rule(variables.arg3(), F.num(center[2] + radius * SAMPLE_DIRECTION[2])))));
    if (!sample.isNumber()) {
      // The integrand `1` has evaluated to non-numerical values for all sampling points in the
      // region with boundaries `2`.
      return Errors.printMessage(ast.topHead(), "inumr", F.List(integrand, F.List(region)),
          engine);
    }
    MultiVariateNumerical numerical = new MultiVariateNumerical(integrand, variables);
    double[] point = new double[3];
    SphericalQuadrature.Integrand f = (x, y, z) -> {
      point[0] = x;
      point[1] = y;
      point[2] = z;
      return numerical.complexValue(point);
    };
    SphericalQuadrature.Result result = sphere
        ? SphericalQuadrature.sphere(f, center[0], center[1], center[2], radius, epsrel, epsabs)
        : SphericalQuadrature.ball(f, center[0], center[1], center[2], radius, epsrel, epsabs);
    if (result.converged) {
      return machineNumber(result.value);
    }
    // a singular point at a node, or an integrand which isn't smooth enough for the rules: the
    // adaptive rules of the iterated integral
    IExpr iterated = iteratedSphericalIntegral(integrand, variables, sphere, exactCenter,
        exactRadius, originalAST, engine);
    if (iterated.isNumber()) {
      return iterated;
    }
    if (!result.isFinite()) {
      // The integrand `1` has evaluated to non-numerical values for all sampling points in the
      // region with boundaries `2`.
      return Errors.printMessage(ast.topHead(), "inumr", F.List(integrand, F.List(region)),
          engine);
    }
    // Numerical integration converging too slowly; suspect one of the following: singularity,
    // value of the integration is 0, highly oscillatory integrand, or WorkingPrecision too small.
    Errors.printMessage(ast.topHead(), "slwcon", F.CEmptyList, engine);
    return machineNumber(result.value);
  }

  /** A real machine number for a value with the imaginary part 0, else a complex one. */
  private static INumber machineNumber(Complex value) {
    return value.getImaginary() == 0.0 ? F.num(value.getReal()) : F.complexNum(value);
  }

  /**
   * The integral of <code>function</code> of the <code>variables</code> over the surface of the
   * sphere (<code>sphere == true</code>) or over the ball with the center <code>center</code> and
   * the radius <code>radius</code>, as the iterated <code>NIntegrate</code> in spherical
   * coordinates with the polar axis along the first variable, with the options of
   * <code>originalAST</code> except <code>WorkingPrecision</code>.
   */
  private static IExpr iteratedSphericalIntegral(IExpr function, IAST variables, boolean sphere,
      IExpr center, IExpr radius, IAST originalAST, EvalEngine engine) {
    ISymbol theta = F.Dummy("theta");
    ISymbol phi = F.Dummy("phi");
    ISymbol rho = F.Dummy("rho");
    IExpr r = sphere ? radius : rho;
    IExpr integrand = F.subst(function,
        F.List(F.Rule(variables.arg1(), F.Plus(center.first(), F.Times(r, F.Cos(theta)))),
            F.Rule(variables.arg2(),
                F.Plus(center.second(), F.Times(r, F.Sin(theta), F.Cos(phi)))),
            F.Rule(variables.arg3(),
                F.Plus(center.getAt(3), F.Times(r, F.Sin(theta), F.Sin(phi))))));
    IASTAppendable call = F.ast(S.NIntegrate, originalAST.argSize() + 2);
    call.append(F.Times(F.Sqr(r), F.Sin(theta), integrand));
    if (!sphere) {
      call.append(F.List(rho, F.C0, radius));
    }
    call.append(F.List(theta, F.C0, F.Pi));
    call.append(F.List(phi, F.C0, F.C2Pi));
    for (int i = 3; i <= originalAST.argSize(); i++) {
      // in machine precision like the rules on the sphere
      if (originalAST.get(i).isRuleAST() && originalAST.get(i).first() != S.WorkingPrecision) {
        call.append(originalAST.get(i));
      }
    }
    return engine.evaluate(call);
  }

  /**
   * The call with a new symbol in place of each indexed variable of integration, such as
   * <code>K(1)</code> in <code>NIntegrate(f, {K(1), a, b})</code>. The substitution also reaches
   * the limits of the other iterators, which may depend on an outer variable.
   *
   * @return {@link F#NIL} if every variable of integration is a symbol
   */
  @AllowNIL
  private static IAST withSymbolVariables(IAST ast, int argSize) {
    IASTMutable result = F.NIL;
    for (int i = 2; i <= argSize; i++) {
      IExpr iterator = ast.get(i);
      if (iterator.isList() && iterator.argSize() >= 3 && isIndexedVariable(iterator.first())) {
        IExpr variable = iterator.first();
        ISymbol dummy = F.Dummy("t");
        if (result.isNIL()) {
          result = ast.copy();
        }
        for (int j = 1; j <= argSize; j++) {
          result.set(j, F.subst(result.get(j), variable, dummy));
        }
      }
    }
    return result;
  }

  /**
   * Whether <code>expr</code> is an indexed variable <code>x(i, ...)</code>: a call of a symbol
   * which isn't built in.
   */
  static boolean isIndexedVariable(IExpr expr) {
    return expr.isAST() && !expr.isList() && expr.head().isSymbol()
        && !expr.head().isBuiltInSymbol();
  }

  /**
   * Function for <a href="http://en.wikipedia.org/wiki/Numerical_integration">numerical
   * integration</a> of univariate real functions.
   *
   * <p>
   * See the class description for the <code>Method -&gt; Automatic</code> strategy.
   */
  /**
   * Rewrite <code>If(c, a, b)</code> with a relation or a logical combination of relations
   * <code>c</code> into <code>a*Boole(c)+b*Boole(!c)</code>, the form whose region is known:
   * <code>If(z &lt; x+y, 1, 0)</code> is <code>Boole(z &lt; x+y)</code>.
   *
   * @return {@link F#NIL} if <code>function</code> has no such <code>If</code>
   */
  @AllowNIL
  private static IExpr ifAsBoole(IExpr function) {
    if (!function.has(S.If, true)) {
      return F.NIL;
    }
    return function.replaceAll(x -> {
      if (x.isAST(S.If, 4) && isRelationalCondition(x.first()) && x.second().isFree(S.If, true)
          && ((IAST) x).arg3().isFree(S.If, true)) {
        IExpr condition = x.first();
        IExpr then = x.second();
        IExpr otherwise = ((IAST) x).arg3();
        IExpr thenPart = then.isZero() ? F.C0 : F.Times(then, F.Boole(condition));
        IExpr otherwisePart =
            otherwise.isZero() ? F.C0 : F.Times(otherwise, F.Boole(F.Not(condition)));
        return F.Plus(thenPart, otherwisePart);
      }
      return F.NIL;
    });
  }

  /**
   * The sum of the integrals over the segments of the range <code>{x, x0, x1, ..., xn}</code> at
   * position <code>i</code> of the call.
   *
   * @return {@link F#NIL} if the integral over a segment has no value
   */
  private static @AllowNIL IExpr sumOfSegments(IAST call, int i, EvalEngine engine) {
    final IAST range = (IAST) call.get(i);
    IExpr sum = F.C0;
    for (int j = 2; j < range.argSize(); j++) {
      IExpr segment = engine
          .evaluate(call.setAtCopy(i, F.list(range.arg1(), range.get(j), range.get(j + 1))));
      if (!segment.isNumber()) {
        return F.NIL;
      }
      sum = engine.evaluate(F.Plus(sum, segment));
    }
    return sum;
  }

  /** The most cells which <code>MinRecursion</code> divides a region into. */
  private static final int MAX_MIN_RECURSION_CELLS = 64;

  /** The value of <code>MaxRecursion -> Automatic</code> for one variable. */
  private static final int AUTOMATIC_MAX_RECURSION = 9;

  /** Is <code>name</code> the name of the option <code>MinRecursion</code>. */
  private static boolean isMinRecursion(IExpr name) {
    return name.isStringIgnoreCase("MinRecursion")
        || (name.isSymbol() && ((ISymbol) name).getSymbolName().equalsIgnoreCase("MinRecursion"));
  }

  /**
   * The integral with the rule <code>MinRecursion -> r</code> at position <code>i</code>: the
   * finite ranges with numeric limits are halved <code>r</code> times beforehand, as far as this
   * gives at most {@link #MAX_MIN_RECURSION_CELLS} cells. An integrand with step functions is split
   * where these jump instead.
   */
  private static @AllowNIL IExpr withMinRecursion(IAST call, int i, EvalEngine engine) {
    final IExpr value = engine.evaluate(call.get(i).second());
    final int recursion = value.isAutomatic() ? 0 : value.toIntDefault(-1);
    if (recursion < 0) {
      // Inappropriate parameter: `1`.
      return Errors.printMessage(S.NIntegrate, "par", F.List(call.get(i)), engine);
    }
    // the automatic limit of the iterated range of more variables isn't fixed
    int maxRecursion = call.argSize() > 2 && call.get(3).isList() ? Integer.MAX_VALUE
        : AUTOMATIC_MAX_RECURSION;
    for (int k = 3; k < call.size(); k++) {
      if (call.get(k).isRuleAST() && (call.get(k).first() == S.MaxRecursion
          || call.get(k).first().isStringIgnoreCase("MaxRecursion"))) {
        IExpr max = engine.evaluate(call.get(k).second());
        if (!max.isAutomatic()) {
          maxRecursion = max.toIntDefault(Integer.MAX_VALUE);
        }
      }
    }
    if (maxRecursion >= 0 && recursion > maxRecursion) {
      // MinRecursion (`1`) is greater than MaxRecursion (`2`).
      return Errors.printMessage(S.NIntegrate, "minmax",
          F.List(F.ZZ(recursion), F.ZZ(maxRecursion)), engine);
    }
    IASTMutable result = call.removeAtCopy(i);
    if (recursion > 0 && result.arg1().isFree(h -> h == S.Boole || h == S.UnitStep
        || h == S.HeavisideTheta || h == S.Piecewise || h == S.If, true)) {
      List<Integer> ranges = new ArrayList<Integer>();
      for (int k = 2; k < result.size(); k++) {
        IExpr range = result.get(k);
        if (range.isList3() && Double.isFinite(range.second().evalfNaN())
            && Double.isFinite(((IAST) range).arg3().evalfNaN())) {
          ranges.add(k);
        }
      }
      int cells = 1;
      while (!ranges.isEmpty() && cells < (1 << Math.min(recursion, 16))
          && Math.pow(2.0 * cells, ranges.size()) <= MAX_MIN_RECURSION_CELLS) {
        cells *= 2;
      }
      if (cells > 1) {
        for (int k : ranges) {
          IAST range = (IAST) result.get(k);
          IASTAppendable points = F.ListAlloc(cells + 2);
          points.append(range.arg1());
          points.append(range.arg2());
          for (int j = 1; j < cells; j++) {
            points.append(engine.evaluate(F.Plus(range.arg2(),
                F.Times(F.QQ(j, cells), F.Subtract(range.arg3(), range.arg2())))));
          }
          points.append(range.arg3());
          result.set(k, points);
        }
      }
    }
    return engine.evaluate(result);
  }

  /**
   * Rewrite the comparisons of a square root in the step functions of an integrand with real
   * variables into comparisons of polynomials: <code>UnitStep(r - Sqrt(x^2+y^2))</code> is
   * <code>UnitStep(r^2 - x^2 - y^2)</code>, whose region is known.
   *
   * @return {@link F#NIL} if there is no such comparison
   */
  private static @AllowNIL IExpr stepsWithoutRoots(IExpr function, EvalEngine engine) {
    if (function.isFree(x -> x.isPower() && x.exponent().equals(F.C1D2), true)
        || function.isFree(h -> h == S.Boole || h == S.UnitStep || h == S.HeavisideTheta, true)) {
      return F.NIL;
    }
    return function.replaceAll(x -> {
      if (x.isAST(S.UnitStep) || x.isAST(S.HeavisideTheta)) {
        IASTMutable result = null;
        for (int i = 1; i < x.size(); i++) {
          IExpr squared = signedSquares(((IAST) x).get(i));
          if (squared.isPresent()) {
            result = result == null ? ((IAST) x).copy() : result;
            result.set(i, squared);
          }
        }
        return result == null ? F.NIL : result;
      }
      if (x.isAST(S.Boole, 2)) {
        IExpr condition = x.first().replaceAll(c -> comparisonWithoutRoots(c, engine));
        return condition.isPresent() ? F.Boole(condition) : F.NIL;
      }
      return F.NIL;
    });
  }

  /** A chain of comparisons with the square roots removed, else {@link F#NIL}. */
  private static @AllowNIL IExpr comparisonWithoutRoots(IExpr c, EvalEngine engine) {
    if (!isOrdering(c) || c.argSize() < 2) {
      return F.NIL;
    }
    final IAST chain = (IAST) c;
    IASTAppendable pairs = F.ast(S.And, chain.argSize());
    boolean changed = false;
    for (int i = 1; i < chain.argSize(); i++) {
      IExpr squared =
          signedSquares(engine.evalQuiet(F.Subtract(chain.get(i), chain.get(i + 1))));
      changed |= squared.isPresent();
      pairs.append(squared.isPresent() ? F.binaryAST2(chain.head(), squared, F.C0)
          : F.binaryAST2(chain.head(), chain.get(i), chain.get(i + 1)));
    }
    return changed ? pairs.oneIdentity1() : F.NIL;
  }

  /**
   * An expression with the sign of the sum <code>a + b</code> of two terms, each a real number or
   * a real multiple of the square root of a sum of squares: <code>Sign(a)*a^2 +
   * Sign(b)*b^2</code>.
   *
   * @return {@link F#NIL} if <code>sum</code> is no such sum
   */
  private static @AllowNIL IExpr signedSquares(IExpr sum) {
    if (!sum.isPlus2() || sum.isFree(IExpr::isSqrt, false)) {
      return F.NIL;
    }
    IExpr a = signedSquare(sum.first());
    IExpr b = signedSquare(sum.second());
    return a.isPresent() && b.isPresent() ? F.Plus(a, b) : F.NIL;
  }

  private static @AllowNIL IExpr signedSquare(IExpr term) {
    IExpr factor = F.C1;
    IExpr root = term;
    if (term.isTimes2() && term.first().isReal()) {
      factor = term.first();
      root = term.second();
    }
    IExpr square = factor.isNegative() ? F.Negate(F.Sqr(factor)) : F.Sqr(factor);
    if (root.isSqrt() && isSumOfSquares(root.base())) {
      return F.Times(square, root.base());
    }
    if (term.isReal() || (term.isNumericFunction(true) && term.isRealResult())) {
      return term.isNegativeResult() ? F.Negate(F.Sqr(term)) : F.Sqr(term);
    }
    return F.NIL;
  }

  /** Is <code>expr</code> not negative for real variables, by its form. */
  private static boolean isSumOfSquares(IExpr expr) {
    if (expr.isPlus() || expr.isTimes()) {
      return ((IAST) expr).forAll(NIntegrate::isSumOfSquares);
    }
    return (expr.isReal() && !expr.isNegative())
        || (expr.isPower() && expr.exponent().isInteger() && expr.exponent().isEvenResult()
            && expr.base().isFree(x -> x.isPower() && !x.exponent().isInteger()
                || x == S.I || x.isComplex() || x.isComplexNumeric(), true));
  }

  /**
   * The value of an integrand which calls a function defined by the user, if that shows conditions
   * whose changes split the range: <code>f(x)</code> for
   * <code>f(x_) := If(x &lt; 1/3, 1, 0)</code>.
   *
   * @return {@link F#NIL} if the integrand calls no such function or its value has no condition
   */
  private static @AllowNIL IExpr valueWithConditions(IExpr function, ISymbol x,
      EvalEngine engine) {
    if (function.isFree(e -> e.isAST() && e.head().isSymbol() && !e.head().isBuiltInSymbol()
        && !e.isFree(x, true), false)) {
      return F.NIL;
    }
    IExpr value =
        AssignedSymbols.replaceIn(engine.evalQuiet(function), F.list(x));
    return value.equals(function) || value.isFree(h -> h == S.If || h == S.Which
        || h == S.Piecewise || h == S.Boole || h == S.UnitStep || h == S.HeavisideTheta
        || h == S.Sign || h == S.Abs || h == S.Floor, true) ? F.NIL : value;
  }

  /** Is <code>expr</code> a chain of <code>&lt;, &lt;=, &gt;, &gt;=</code>? */
  private static boolean isOrdering(IExpr expr) {
    return expr.isAST(S.Less) || expr.isAST(S.LessEqual) || expr.isAST(S.Greater)
        || expr.isAST(S.GreaterEqual);
  }

  /** Is <code>expr</code> an ordering, an equation or an inequation? */
  private static boolean isComparison(IExpr expr) {
    return isOrdering(expr) || expr.isAST(S.Equal) || expr.isAST(S.Unequal);
  }

  /** Is <code>condition</code> a relation or a logical combination of relations? */
  private static boolean isRelationalCondition(IExpr condition) {
    if (condition.isComparatorFunction() || condition.isAST(S.Inequality)) {
      return true;
    }
    if (condition.isAnd() || condition.isOr() || condition.isNot()) {
      return ((IAST) condition).forAll(NIntegrate::isRelationalCondition);
    }
    return false;
  }

  @Override
  public IExpr evaluate(IAST ast, final int argSize, final IExpr[] option, final EvalEngine engine,
      IAST originalAST) {
    for (int i = argSize; i > 2; i--) {
      if (ast.get(i).isRuleAST() && isMinRecursion(ast.get(i).first())) {
        return withMinRecursion(originalAST, i, engine);
      }
    }
    final boolean regionSpec = argSize == 2 && isSphericalRegionSpec(ast.arg2());
    if (argSize == 2 && !regionSpec && NIntegrateRegions.isRegionSpec(ast.arg2())) {
      // NIntegrate(f, {x, y, ...} ∈ region)
      return NIntegrateRegions.integrate(originalAST, engine);
    }
    if (!ast.arg2().isList() && !regionSpec) {
      // Invalid integration variable or limit(s) in `1`.
      return Errors.printMessage(ast.topHead(), "ilim", F.List(ast.arg2()), engine);
    }
    // an unknown method or sub-option leaves the call unevaluated
    final String explicitMethod = explicitMethod(option[0], ast, engine);
    if (explicitMethod == null) {
      return F.NIL;
    }
    IAST list = (IAST) ast.arg2();
    if (isPrincipalValueMethod(option[0]) && argSize > 2) {
      // PrincipalValue can be used for one-dimensional integrals only.
      return Errors.printMessage(ast.topHead(), "pvdim", F.CEmptyList, engine);
    }
    if (isPrincipalValueMethod(option[0]) && list.isList() && list.argSize() <= 3) {
      // Singular points must be specified in the integration range in order to use
      // PrincipalValue.
      return Errors.printMessage(ast.topHead(), "pvrng", F.CEmptyList, engine);
    }
    IExpr function = ast.arg1();
    if (function.isList()) {
      // a list of integrands is integrated element by element
      final IAST call = originalAST;
      return F.mapList((IAST) function, f -> engine.evaluate(call.setAtCopy(1, f)));
    }
    IAST withSymbols = withSymbolVariables(originalAST, argSize);
    if (withSymbols.isPresent()) {
      return engine.evaluate(withSymbols);
    }
    if (argSize == 2 && list.argSize() >= 3 && list.arg1().isSymbol()
        && !((ISymbol) list.arg1()).hasAssignedSymbolValue()) {
      IExpr definition = valueWithConditions(function, (ISymbol) list.arg1(), engine);
      if (definition.isPresent()) {
        return engine.evaluate(originalAST.setAtCopy(1, definition));
      }
    }
    final IExpr renamed = withInnerVariables(function, ast, argSize);
    if (renamed.isPresent()) {
      return engine.evaluate(originalAST.setAtCopy(1, renamed));
    }
    if (!option[5].isAutomatic() && option[5].evalfNaN() > ParserConfig.MACHINE_PRECISION
        && !function.isFree(x -> x.isInexactNumber() || x.isAST(S.N, 3), true)) {
      // a jump at a number with less digits than the working precision isn't found otherwise
      final IExpr exact = F.subst(function,
          x -> x.isInexactNumber() || x.isAST(S.N, 3) && engine.evaluate(x).isInexactNumber()
              ? S.SetPrecision.of(engine, x, F.CInfinity)
              : F.NIL);
      if (exact.isFree(IExpr::isInexactNumber, true)) {
        return engine.evaluate(originalAST.setAtCopy(1, exact));
      }
    }
    IExpr withBoole = ifAsBoole(function);
    if (withBoole.isPresent()) {
      // the indicator of a region is integrated over the region
      return engine.evaluate(originalAST.setAtCopy(1, withBoole));
    }
    IExpr withoutRoots = stepsWithoutRoots(function, engine);
    if (withoutRoots.isPresent()) {
      return engine.evaluate(originalAST.setAtCopy(1, withoutRoots));
    }
    int maxPoints = DEFAULT_MAX_POINTS;
    if (!option[1].isAutomatic()) {
      maxPoints = option[1].toIntDefault(DEFAULT_MAX_POINTS);
    }
    int maxIterations = DEFAULT_MAX_ITERATIONS;
    if (!option[2].isAutomatic()) {
      maxIterations = option[2].toIntDefault(DEFAULT_MAX_ITERATIONS);
    }
    if (!option[7].isAutomatic() && !option[7].isInfinity()) {
      // MaxRecursion -> r: at most 2^r pieces of the range, each sampled by one 21 point rule
      int recursion = option[7].toIntDefault(-1);
      if (recursion < 0) {
        // `1` is not a valid value of the option `2`.
        return Errors.printMessage(ast.topHead(), "par", F.List(F.Rule(S.MaxRecursion, option[7])),
            engine);
      }
      if (recursion < 16) {
        maxIterations = Math.min(maxIterations, 42 << recursion);
      }
    }
    int precisionGoal = 16; // automatic scale value
    double epsrel = DEFAULT_TOLERANCE;
    if (!option[3].isAutomatic()) {
      precisionGoal = option[3].toIntDefault(-1);
      if (precisionGoal <= 0) {
        // Inappropriate parameter: `1`.
        return Errors.printMessage(ast.topHead(), "par", F.List(S.PrecisionGoal), engine);
      }
      epsrel = Math.max(Math.pow(10.0, -precisionGoal), MIN_RELATIVE_TOLERANCE);
    }
    double epsabs = DEFAULT_TOLERANCE;
    if (!option[4].isAutomatic()) {
      if (option[4].isInfinity()) {
        epsabs = 0.0;
      } else {
        int accuracyGoal = option[4].toIntDefault(-1);
        if (accuracyGoal <= 0) {
          // Inappropriate parameter: `1`.
          return Errors.printMessage(ast.topHead(), "par", F.List(S.AccuracyGoal), engine);
        }
        epsabs = Math.pow(10.0, -accuracyGoal);
      }
    }

    if (regionSpec) {
      return sphericalRegionIntegral(ast, function, (IAST) ast.arg2(), epsrel, epsabs,
          option[5], originalAST, engine);
    }

    if (argSize > 2) {
      // NIntegrate(f, {x,...}, {y,...}, ...) - multidimensional integration by nesting: the
      // first iterator is the outermost integral (its integrand is the NIntegrate() over the
      // remaining iterators, whose limits may depend on the outer variable)
      for (int i = 2; i <= argSize; i++) {
        IExpr iterator = ast.get(i);
        if (iterator.isList() && iterator.argSize() > 3 && iterator.first().isSymbol()
            && !isPrincipalValueMethod(option[0])) {
          // points inside the range of a variable split the range
          return sumOfSegments(originalAST, i, engine);
        }
        if (!iterator.isList3() || !((IAST) iterator).arg1().isSymbol()) {
          // Invalid integration variable or limit(s) in `1`.
          return Errors.printMessage(ast.topHead(), "ilim", F.List(iterator), engine);
        }
        for (int j = 2; j < i; j++) {
          if (ast.get(j).first().equals(iterator.first())) {
            // Duplicate variable `1` found in `2`.
            return Errors.printMessage(ast.topHead(), "dupv",
                F.List(iterator.first(), originalAST), engine);
          }
        }
      }
      // the integrand is evaluated once with symbolic variables: substituting the outer value
      // into it unevaluated would also replace a bound variable of the same name, as in
      // Function({k1, k2}, ...)(k1, k2), and leave an integrand without numeric values
      IASTMutable inner = ast.removeAtCopy(2);
      // not if a variable has a value, which the evaluation would put in its place
      if (!ast.arg1().isAST(S.NIntegrate) && !ast.exists(iterator -> iterator.isList()
          && iterator.first().isSymbol() && ((ISymbol) iterator.first()).hasAssignedSymbolValue(),
          2)) {
        IExpr integrand = engine.evaluate(ast.arg1());
        if (isNonNumericIntegrand(ast, argSize, integrand, engine)) {
          return F.NIL;
        }
        if (isComplexInBox(ast, argSize, integrand, engine)) {
          IExpr parts = iteratedComplexParts(originalAST, integrand, engine);
          if (parts.isPresent()) {
            return parts;
          }
        }
        long boxPrecision = 0L;
        if (option[5] != S.MachinePrecision && !option[5].isAutomatic()) {
          double digits = option[5].evalfNaN();
          boxPrecision = Double.isFinite(digits) && digits > ParserConfig.MACHINE_PRECISION
              ? (long) Math.ceil(digits)
              : -1L;
        }
        final String methodName = methodName(option[0]);
        final boolean monteCarlo = MONTE_CARLO_METHODS.contains(methodName)
            || QUASI_MONTE_CARLO_METHODS.contains(methodName);
        if (monteCarlo && boxPrecision == 0L && option[6].isNone()) {
          // Method -> "QuasiMonteCarlo" or "MonteCarlo" runs as requested
          IExpr sampled =
              monteCarloBox(ast, integrand, argSize, option, methodName, false, engine);
          if (sampled.isPresent()) {
            return sampled;
          }
        }
        if (explicitMethod.isEmpty() && boxPrecision >= 0L && option[6].isNone()) {
          // a separable integrand or a polynomial over a box, without nesting the rules
          IExpr box = NIntegrateBoxes.integrate(ast, integrand, argSize, boxPrecision, engine);
          if (box == NIntegrateBoxes.FAILED) {
            return F.NIL;
          }
          if (box.isPresent()) {
            return box;
          }
        }
        if (explicitMethod.isEmpty() && boxPrecision > 0L && option[6].isNone()
            && option[8].isNone()) {
          // a smooth integrand in a higher working precision: product Gauss-Legendre rules
          // evaluate it far less often than the nested double exponential rules
          IExpr gauss = apfloatIteratedGauss(ast, argSize, integrand,
              Math.min(boxPrecision, Config.MAX_PRECISION_APFLOAT), engine);
          if (gauss.isPresent()) {
            return gauss;
          }
        }
        if (methodName.isEmpty() && argSize - 1 >= QUASI_MONTE_CARLO_DIMENSION
            && boxPrecision == 0L && option[6].isNone() && option[8].isNone()
            && quasiMonteCarloReaches(option[3])) {
          // the cost of nested rules grows exponentially with the dimension, the one of
          // quasi-Monte Carlo points does not; without convergence the nested rules follow
          IExpr sampled = monteCarloBox(ast, integrand, argSize, option,
              "quasimontecarlo", true, engine);
          if (sampled.isPresent()) {
            return sampled;
          }
        }
        if (integrand.isFree(S.Function, true)) {
          // the half angle form before the outer value is substituted: Cos(0.001) is a number
          inner.set(1, withoutCosineCancellation(integrand));
          if (argSize == 3) {
            IExpr innerIterator =
                boundarySingularities(integrand, (IAST) ast.arg2(), (IAST) ast.arg3(), engine);
            if (innerIterator.isPresent()) {
              inner.set(2, innerIterator);
            }
          }
        }
      }
      function = inner;
    } else if (list.isList() && list.argSize() > 3 && list.arg1().isSymbol()) {
      if (isPrincipalValueMethod(option[0])) {
        return principalValue(ast, list, engine);
      }
      // NIntegrate(f, {x, x0, x1, ..., xn}) - along the path through the points, straight
      // segments between complex ones (a contour integral), split points on the real line
      IExpr sum = F.C0;
      for (int i = 2; i < list.argSize(); i++) {
        IExpr segment =
            engine.evaluate(ast.setAtCopy(2, F.list(list.arg1(), list.get(i), list.get(i + 1))));
        if (!segment.isNumber()) {
          return F.NIL;
        }
        sum = engine.evaluate(F.Plus(sum, segment));
      }
      return sum;
    } else if (!list.isAST3() || !list.arg1().isSymbol()) {
      if (list.argSize() > 0 && (list.arg1().isNumber() || list.arg1().isString())) {
        // Raw object `1` cannot be used as an iterator.
        return Errors.printMessage(ast.topHead(), "itraw", F.List(list.arg1()), engine);
      }
      if (list.argSize() < 3 || !list.arg1().isVariable()) {
        // Invalid integration variable or limit(s) in `1`.
        return Errors.printMessage(ast.topHead(), "ilim", F.List(list), engine);
      }
      return F.NIL;
    }

    if (function.isEqual()) {
      IAST equalAST = (IAST) function;
      function = F.Plus(equalAST.arg1(), F.Negate(equalAST.arg2()));
    }
    final IExpr x = list.arg1();
    int workingPrecision = -1;
    if (option[5] != S.MachinePrecision && !option[5].isAutomatic()) {
      double digits = option[5].evalfNaN();
      if (!Double.isFinite(digits) || digits <= 0.0) {
        // The value of the option WorkingPrecision -> `1` is not a positive machine-sized real or
        // integer.
        return Errors.printMessage(ast.topHead(), "wprec", F.List(option[5]), engine);
      }
      workingPrecision = (int) Math.ceil(digits);
    }
    double minDouble = list.arg2().evalfNaN();
    double maxDouble = list.arg3().evalfNaN();
    if (isEmptyRange(list.arg2(), list.arg3(), minDouble, maxDouble, workingPrecision, engine)) {
      if (isFreeOfOtherVariables(function, x)) {
        return zeroOfPrecision(workingPrecision);
      }
    } else if (workingPrecision <= ParserConfig.MACHINE_PRECISION && x.isSymbol()
        && Double.isFinite(minDouble) && minDouble == maxDouble && isNumericLimit(list.arg2())
        && isNumericLimit(list.arg3())) {
      // exact bounds closer than machine numbers tell apart: the width w of the range is exact,
      // the integral is Integrate(w*f(a + w*t), {t, 0, 1})
      final IExpr width = engine.evalN(F.Subtract(list.arg3(), list.arg2()));
      if (width.isNumber() && !width.isZero()) {
        final ISymbol t = F.Dummy("t");
        final IExpr scaled =
            F.Times(width, F.subst(function, x, F.Plus(list.arg2(), F.Times(width, t))));
        IASTMutable unit = ast.setAtCopy(1, scaled);
        unit.set(2, F.list(t, F.C0, F.C1));
        return engine.evaluate(unit.removeIf(arg -> arg.isRuleAST() && arg.first() == S.Exclusions));
      }
    }
    // the exact points of the option Exclusions, for a working precision
    final List<IExpr> exactExclusions = new ArrayList<IExpr>();
    final double[] exclusions = x.isSymbol()
        ? exclusionPoints(option[8], (ISymbol) x, Math.min(minDouble, maxDouble),
            Math.max(minDouble, maxDouble), exactExclusions, engine)
        : new double[0];
    if (exclusions == null) {
      // Inappropriate parameter: `1`.
      return Errors.printMessage(ast.topHead(), "par", F.List(F.Rule(S.Exclusions, option[8])),
          engine);
    }
    if (argSize == 2 && minDouble != 0.0 && minDouble == -maxDouble && option[6] == S.None
        && x.isSymbol() && isSymmetricRange(list.arg2(), list.arg3(), engine)
        && isOddIntegrand(function, (ISymbol) x, engine)) {
      // an odd integrand over a range symmetric about 0 is 0; the integral over the right half
      // tells whether the integral exists: NIntegrate(1/x, {x, -1, 1}) is reported. Whether it
      // converges is a question for machine precision, which also gives up on a divergent half
      // much sooner than a higher working precision.
      final IAST half = originalAST.setAtCopy(2, F.list(x, F.C0, list.arg3()))
          .removeIf(arg -> arg.isRuleAST() && arg.first() == S.WorkingPrecision);
      if (!engine.evaluate(half).isNumber()) {
        // The odd integrand `1` is being considered as zero over the specified region but may
        // actually be divergent.
        Errors.printMessage(ast.topHead(), "oidiv", F.list(originalAST.arg1()), engine);
      }
      return zeroOfPrecision(workingPrecision);
    }
    if (workingPrecision > ParserConfig.MACHINE_PRECISION && x.isSymbol()) {
      final int nested = function.isAST(S.NIntegrate) ? 1 : 0;
      final IExpr result;
      NEST_DEPTH.get()[0] += nested;
      try {
        result = apfloatIntegral(function, (ISymbol) x, list.arg2(), list.arg3(),
            exactExclusions, Math.min(workingPrecision, Config.MAX_PRECISION_APFLOAT), engine);
      } finally {
        NEST_DEPTH.get()[0] -= nested;
      }
      if (result.isPresent()) {
        return result;
      }
    }
    // without interior points a principal value is the ordinary integral
    final String method = explicitMethod.isEmpty() ? null : explicitMethod;
    if (Double.isNaN(minDouble) || Double.isNaN(maxDouble)) {
      return integrateComplexOrPrintInvalidLimits(ast, function, list, maxIterations, maxPoints,
          engine);
    }
    double sign = 1.0;
    if (minDouble > maxDouble) {
      // Integrate(f, {x, a, b}) == -Integrate(f, {x, b, a}); some backends require a <= b
      double swap = minDouble;
      minDouble = maxDouble;
      maxDouble = swap;
      sign = -1.0;
    }
    // an inner integral of a nest is not rounded to the goal: the steps of the rounding would be
    // noise in the outer integrand
    final int roundingDigits = NEST_DEPTH.get()[0] > 0 ? 0 : precisionGoal;
    // the outer integral of a nest: its inner integrals are sampled at every outer abscissa
    final boolean outerOfNest = function.isAST(S.NIntegrate);
    if (outerOfNest) {
      NEST_DEPTH.get()[0]++;
    }
    try {
      if (!function.isFreeAST(h -> h == S.Boole)) {
        IExpr temp = Integrate.integrateBooleTimesFxRegion(function, list, true, engine);
        if (temp.isPresent()) {
          return temp;
        }
      }
      if (!x.isSymbol()) {
        // `1` is not a valid variable.
        return Errors.printMessage(ast.topHead(), "ivar", F.list(x), engine);
      }
      final ISymbol xSymbol = (ISymbol) x;
      double[] breakPoints;
      final boolean[] breaksComplete = {true};
      if (minDouble == Double.NEGATIVE_INFINITY && maxDouble == Double.POSITIVE_INFINITY) {
        // QAGI folds (-Infinity, Infinity) into f(x)+f(-x), which cancels the divergent halves
        // of an odd integrand like x to 0 - integrate the halves separately
        breakPoints = withExtraPoints(
            breakPoints(function, xSymbol, minDouble, maxDouble, breaksComplete, engine),
            new double[] {0.0}, minDouble, maxDouble);
      } else {
        breakPoints =
            breakPoints(function, xSymbol, minDouble, maxDouble, breaksComplete, engine);
      }
      // one pass of samples for the test of complex values and the scale of the integrand
      final IExpr[] samples = argSize <= 2 || option[4].isAutomatic()
          ? sampleValues(function, xSymbol, minDouble, maxDouble, breakPoints, engine)
          : new IExpr[0];
      if (argSize <= 2 && isComplexValued(samples)) {
        IExpr parts = integrateComplexParts(ast, function, xSymbol, minDouble, maxDouble,
            breakPoints, samples, engine);
        if (parts.isPresent()) {
          return parts;
        }
        // a part which isn't integrated numerically: the integral of the whole integrand below
      }
      if (option[4].isAutomatic() && Double.isFinite(minDouble) && Double.isFinite(maxDouble)) {
        // the default absolute goal is relative to the integrand's size below 1: a tiny integrand
        // meets it with any estimate
        double scale = integrandScale(samples, maxDouble - minDouble);
        if (scale > 0.0 && scale < 1.0) {
          epsabs *= scale;
          if (outerOfNest) {
            // inner integrals which vanish, like those of an odd integrand, are rounding noise:
            // a goal relative to the noise is never met
            double inner = nestIntegrandScale(function, xSymbol, minDouble, maxDouble, 0, engine);
            if (inner > 0.0) {
              epsabs = Math.max(epsabs, NEST_NOISE_TOLERANCE * inner * (maxDouble - minDouble));
            }
          }
        }
      }
      UnaryNumerical sampler = createSampler(function, xSymbol, engine);
      final IExpr monitor = option[6];
      // a multidimensional integral nests NIntegrate calls, which carry the option inwards: the
      // innermost one runs the monitor, when every variable has its value
      if (argSize <= 2 && !monitor.isNone() && !monitor.isAutomatic()) {
        // EvaluationMonitor :> expr is evaluated with the variable at each sampled abscissa
        sampler.setMonitor(xValue -> engine.evaluate(F.subst(monitor, xSymbol, F.num(xValue))));
      }
      breakPoints = withExtraPoints(breakPoints,
          peakPoints(function, xSymbol, minDouble, maxDouble, engine), minDouble, maxDouble);
      breakPoints = withExtraPoints(breakPoints, exclusions, minDouble, maxDouble);
      if (method == null && Double.isFinite(minDouble) && Double.isFinite(maxDouble)
          && (monitor.isNone() || monitor.isAutomatic()) && breaksComplete[0]
          && isStepFunction(function, xSymbol)) {
        // constant between the break points, as the innermost integral of Boole(region) is
        double steps = stepIntegral(sampler, minDouble, maxDouble, breakPoints);
        if (Double.isFinite(steps)) {
          return Num.valueOf(sign * roundToGoal(steps, roundingDigits));
        }
      }

      QuadratureResult failed = null;
      RuntimeException failure = null;
      if (method != null) {
        // an explicit method runs as requested, without switching
        try {
          double result = integratePieces(sampler, xSymbol, minDouble, maxDouble, breakPoints,
              method, maxPoints, maxIterations, list.rest(), epsabs, epsrel);
          if (Double.isFinite(result)) {
            return Num.valueOf(sign * roundToGoal(result, roundingDigits));
          }
        } catch (NonConvergence nc) {
          failed = nc.result;
        } catch (MathRuntimeException | ArgumentTypeException e) {
          failure = e;
        }
      } else {
        // Automatic: an oscillatory factor on an infinite range, else QAGS/QAGI piece by piece
        // with a switch to tanh-sinh for pieces which fail without looking divergent
        QuadratureResult result = integrateOscillatory(function, xSymbol, sampler, minDouble,
            maxDouble, epsabs, epsrel, maxIterations, engine);
        if (result == null || result.status != QuadratureResult.STATUS_OK) {
          result = integrateAutomatic(sampler, minDouble, maxDouble, breakPoints, epsabs, epsrel,
              maxIterations);
        }
        if (result.status != QuadratureResult.STATUS_OK) {
          // a periodic integrand with a decaying envelope, which the mapping of QAGI turns into
          // an ever faster oscillation near the mapped end
          QuadratureResult periodic = integratePeriodic(function, xSymbol, sampler, minDouble,
              maxDouble, epsabs, epsrel, maxIterations, engine);
          if (periodic != null && periodic.status == QuadratureResult.STATUS_OK) {
            result = periodic;
          }
        }
        if (result.status == QuadratureResult.STATUS_OK && Double.isFinite(result.estimate)
            && sampler.complexCount() == 0) {
          return Num.valueOf(sign * roundToGoal(result.estimate, roundingDigits));
        }
        failed = result;
      }

      if (argSize > 2 && sampler.complexCount() > 0 && NEST_DEPTH.get()[0] == 1) {
        IExpr parts = iteratedComplexParts(originalAST, engine.evaluate(ast.arg1()), engine);
        if (parts.isPresent()) {
          return parts;
        }
      }
      if (argSize <= 2 && (sampler.complexCount() > 0 || mayBeComplexValued(function))) {
        // the sample points of the test above found real values only, but the quadrature met a
        // complex one: integrate the real and imaginary parts before trying it symbolically. No
        // part is taken for noise
        IExpr parts = integrateComplexParts(ast, function, xSymbol, minDouble, maxDouble,
            breakPoints, sampler.complexCount() > 0 ? new IExpr[] {S.Indeterminate}
                : sampleValues(function, xSymbol, minDouble, maxDouble, breakPoints, engine),
            engine);
        if (parts.isPresent()) {
          return parts;
        }
      }

      // CAS "SymbolicProcessing" fallback for oscillatory/infinite integrals: solve
      // symbolically, then evaluate the result numerically. Not in numeric mode: from
      // N(Integrate(...)) Integrate would delegate straight back to NIntegrate. Quiet: the
      // NIntegrate message below says what went wrong, an Integrate::idiv beside it only
      // repeats it
      // Not inside a nest of integrals either: a symbolic attempt for every outer abscissa costs
      // far more than the numerical rules
      // The symbolic attempt also tells a divergent integral: Integrate::idiv
      final IAST symbolicIntegral = F.Integrate(function, list);
      final boolean[] divergent = new boolean[1];
      IExpr symbolic = NEST_DEPTH.get()[0] > 0 ? F.NIL
          : Errors.listenQuietly(engine, INTEGRATE_DIVERGENT, divergent,
              () -> engine.evaluateNonNumeric(symbolicIntegral));
      if (symbolic.isPresent() && symbolic.isFree(S.Integrate)) {
        IExpr numeric = engine.evalQuiet(F.N(symbolic));
        if (numeric.isNumber()) {
          if (numeric.isReal()) {
            double val = numeric.evalfNaN();
            if (Double.isFinite(val)) {
              return Num.valueOf(roundToGoal(val, roundingDigits));
            }
          } else {
            // the integral has a complex value
            return numeric;
          }
        }
      }

      if (sampler.failureCount() > 0 && sampler.failureCount() == sampler.sampleCount()) {
        // The integrand `1` has evaluated to non-numerical values for all sampling points in
        // the region with boundaries `2`.
        return Errors.printMessage(ast.topHead(), "inumr",
            F.List(function, F.List(list.arg2(), list.arg3())), engine);
      }
      if (divergent[0] && !symbolic.isNumber()) {
        // the estimates of a divergent integral are noise, an extrapolation even changes the sign
        // Integral of `1` does not converge on `2`.
        return Errors.printMessage(ast.topHead(), "idiv", F.List(originalAST.arg1(), list),
            engine);
      }
      if (failed != null) {
        return printNonConvergence(ast.topHead(), failed, xSymbol, engine);
      }
      if (failure instanceof MathRuntimeException && ((MathRuntimeException) failure)
          .getSpecifier() == LocalizedCoreFormats.MAX_COUNT_EXCEEDED) {
        // NIntegrate failed to converge after `1` refinements in `2` in the region `3`.
        return Errors.printMessage(ast.topHead(), "ncvi",
            F.List(F.ZZ(maxIterations), x, list.rest()), engine);
      }
      if (failure != null) {
        return Errors.printMessage(ast.topHead(), failure, engine);
      }
      // NIntegrate failed to converge after `1` refinements in `2` in the region `3`.
      return Errors.printMessage(ast.topHead(), "ncvi", F.List(F.ZZ(maxIterations), x, list.rest()),
          engine);
    } catch (RuntimeException e) {
      Errors.rethrowsInterruptException(e);
      return Errors.printMessage(ast.topHead(), e, engine);
    } finally {
      if (outerOfNest) {
        NEST_DEPTH.get()[0]--;
      }
    }
  }

  /** The names of <code>Method</code> which sample pseudorandom points, in lower case. */
  private static final Set<String> MONTE_CARLO_METHODS =
      Set.of("montecarlo", "adaptivemontecarlo", "montecarlorule");

  /** The names of <code>Method</code> which sample randomly shifted Sobol points, in lower case. */
  private static final Set<String> QUASI_MONTE_CARLO_METHODS =
      Set.of("quasimontecarlo", "adaptivequasimontecarlo");

  /**
   * The dimension from which a box without an explicit <code>Method</code> is integrated by
   * quasi-Monte Carlo points instead of nested rules.
   */
  static final int QUASI_MONTE_CARLO_DIMENSION = 5;

  /**
   * The largest <code>PrecisionGoal</code> for which a box without an explicit <code>Method</code>
   * is integrated by quasi-Monte Carlo points: their error falls about as the inverse of their
   * number, so more digits need too many points.
   */
  private static final int QUASI_MONTE_CARLO_PRECISION_GOAL = 6;

  /**
   * Whether the automatic quasi-Monte Carlo points reach the <code>PrecisionGoal</code> within the
   * default number of evaluations.
   */
  private static boolean quasiMonteCarloReaches(IExpr precisionGoal) {
    if (precisionGoal.isAutomatic()) {
      return true;
    }
    final double goal = precisionGoal.evalfNaN();
    return Double.isFinite(goal) && goal <= QUASI_MONTE_CARLO_PRECISION_GOAL;
  }

  /** The default largest number of integrand evaluations of the Monte Carlo rules. */
  private static final long MONTE_CARLO_MAX_EVALUATIONS = 1L << 20;

  /** The seed of the Monte Carlo rules without the sub-option <code>RandomSeed</code>. */
  private static final long MONTE_CARLO_SEED = 0x5EED_2026L;

  /**
   * The lower case name of the option <code>Method -> name</code> or <code>Method -> {name,
   * subOptions}</code>; <code>""</code> for <code>Automatic</code>.
   */
  private static String methodName(IExpr method) {
    IExpr name = method.isList() && method.argSize() > 0 ? method.first() : method;
    if ((name.isString() || name.isSymbol()) && !name.isAutomatic()) {
      return name.toString().toLowerCase(java.util.Locale.ROOT);
    }
    return "";
  }

  /**
   * The value of the sub-option <code>key</code> of <code>Method -> {name, key -> value, ...}
   * </code>.
   *
   * @return {@link F#NIL} if there is no such sub-option
   */
  private static @AllowNIL IExpr subOption(IExpr method, String key) {
    if (method.isList()) {
      for (IExpr subOption : ((IAST) method).rest()) {
        if (subOption.isRuleAST() && key.equalsIgnoreCase(subOption.first().toString())) {
          return subOption.second();
        }
      }
    }
    return F.NIL;
  }

  /** The machine value of a limit, also <code>Infinity</code> or <code>-Infinity</code>. */
  private static double limitValue(IExpr limit, EvalEngine engine) {
    IExpr value = engine.evalN(limit);
    if (value.isInfinity()) {
      return Double.POSITIVE_INFINITY;
    }
    if (value.isNegativeInfinity()) {
      return Double.NEGATIVE_INFINITY;
    }
    return value.isReal() ? value.evalfNaN() : Double.NaN;
  }

  /**
   * The integral over a box of numeric limits by Monte Carlo or quasi-Monte Carlo points, see
   * {@link QuasiMonteCarlo}. Without a <code>PrecisionGoal</code> the relative goal is
   * <code>10^-4</code> for quasi-Monte Carlo points and <code>10^-2</code> for pseudorandom points.
   * The option <code>MaxPoints</code>, or the sub-option of <code>Method</code> of that name, bounds
   * the number of integrand evaluations; the sub-option <code>RandomSeed</code> sets the seed.
   *
   * @param ast the call with the iterators from the second argument on
   * @param integrand the integrand, evaluated with symbolic variables
   * @param name the lower case name of the method
   * @param automatic the method wasn't asked for: no result without convergence
   * @return {@link F#NIL} if a limit depends on a variable or isn't real, the integrand has a
   *         value which isn't a finite real number, or an automatic estimate doesn't converge
   */
  private static @AllowNIL IExpr monteCarloBox(IAST ast, IExpr integrand, int argSize,
      IExpr[] option, String name, boolean automatic, EvalEngine engine) {
    final boolean quasi = !MONTE_CARLO_METHODS.contains(name);
    final int dimension = argSize - 1;
    if (dimension > QuasiMonteCarlo.MAX_DIMENSION) {
      return F.NIL;
    }
    final IASTAppendable variables = F.ListAlloc(dimension);
    for (int i = 2; i <= argSize; i++) {
      variables.append(ast.get(i).first());
    }
    final double[] lower = new double[dimension];
    final double[] upper = new double[dimension];
    double sign = 1.0;
    for (int i = 0; i < dimension; i++) {
      final IAST iterator = (IAST) ast.get(i + 2);
      if (!iterator.arg2().isFree(variables::contains, true)
          || !iterator.arg3().isFree(variables::contains, true)) {
        // a limit depends on an outer variable: no box
        return F.NIL;
      }
      double a = limitValue(iterator.arg2(), engine);
      double b = limitValue(iterator.arg3(), engine);
      if (Double.isNaN(a) || Double.isNaN(b)) {
        return F.NIL;
      }
      if (a == b) {
        // an empty range, also from Infinity to Infinity
        return F.CD0;
      }
      if (a > b) {
        double swap = a;
        a = b;
        b = swap;
        sign = -sign;
      }
      lower[i] = a;
      upper[i] = b;
    }
    double epsrel = quasi ? 1.0e-4 : 1.0e-2;
    if (!option[3].isAutomatic()) {
      epsrel = Math.max(Math.pow(10.0, -option[3].toIntDefault(16)), MIN_RELATIVE_TOLERANCE);
    }
    double epsabs = quasi ? 1.0e-10 : 1.0e-6;
    if (!option[4].isAutomatic()) {
      epsabs = option[4].isInfinity() ? 0.0 : Math.pow(10.0, -option[4].toIntDefault(10));
    }
    long maxEvaluations = MONTE_CARLO_MAX_EVALUATIONS;
    IExpr maxPoints = subOption(option[0], "MaxPoints");
    if (maxPoints.isNIL() && !option[1].isAutomatic()) {
      maxPoints = option[1];
    }
    if (maxPoints.isPresent()) {
      maxEvaluations = maxPoints.isInfinity() ? Long.MAX_VALUE : maxPoints.toLongDefault();
      if (maxEvaluations <= 0) {
        maxEvaluations = MONTE_CARLO_MAX_EVALUATIONS;
      }
    }
    long seed = MONTE_CARLO_SEED;
    final IExpr randomSeed = subOption(option[0], "RandomSeed");
    if (randomSeed.isInteger()) {
      seed = ((IInteger) randomSeed).toBigNumerator().longValue();
    }
    final MultiVariateNumerical f = new MultiVariateNumerical(integrand, variables);
    final QuasiMonteCarlo.Result result = QuasiMonteCarlo.integrate(f::value, lower, upper, quasi,
        epsabs, epsrel, maxEvaluations, seed, engine);
    if (result == null) {
      return F.NIL;
    }
    if (!result.converged) {
      if (automatic) {
        return F.NIL;
      }
      // The integral failed to converge after `1` integrand evaluations. NIntegrate obtained `2`
      // and `3` for the integral and error estimates.
      Errors.printMessage(ast.topHead(), "maxp", F.List(F.ZZ(result.evaluations),
          F.num(sign * result.estimate), F.num(result.error)), engine);
    }
    return F.num(sign * result.estimate);
  }

  private static boolean isPrincipalValueMethod(IExpr method) {
    return (method.isString() || method.isSymbol()) && "PrincipalValue".equals(method.toString());
  }

  /**
   * The single rules which an explicit <code>Method</code> runs as requested, by their lower case
   * names: the canonical name which {@link #integrateDouble(UnaryNumerical, ISymbol, double, double,
   * String, int, int, IAST, double, double)} knows.
   */
  private static final Map<String, String> RULE_METHODS = Map.of("legendregauss", "LegendreGauss",
      "simpson", "Simpson", "romberg", "Romberg", "trapezoid", "Trapezoid", "clenshawcurtisrule",
      "ClenshawCurtisRule", "doubleexponential", "DoubleExponential", "gausslobattorule",
      "GaussLobattoRule", "newtoncotesrule", "NewtonCotesRule");

  /**
   * The strategies, rules and preprocessors of an explicit <code>Method</code> which run as the
   * default strategy does, by their lower case names: it chooses an adaptive rule with an error
   * estimate for each piece, and the oscillatory and singular treatments itself.
   */
  private static final Set<String> STRATEGY_METHODS = Set.of("globaladaptive", "localadaptive",
      "gausskronrod", "gausskronrodrule", "lobattokronrodrule", "levinrule",
      "doubleexponentialoscillatory", "extrapolatingoscillatory", "symbolicpreprocessing",
      "unitcuberescaling", "oscillatoryselection", "duffycoordinates", "multidimensionalrule",
      "cartesianrule", "riemannrule", "trapezoidal", "trapezoidalrule", "montecarlo", "quasimontecarlo", "adaptivemontecarlo",
      "adaptivequasimontecarlo", "multiperiodic", "principalvalue", "evenoddsubdivision",
      "symbolicpiecewisesubdivision", "interpolationpointssubdivision", "montecarlorule",
      "multipanelrule", "gaussberntsenespelidrule", "automatic");

  /** The names of the sub-options of a <code>Method -> {name, opts}</code> which are accepted. */
  private static final IAST SUB_OPTION_NAMES = F.List(F.stringx("Method"),
      F.stringx("MinRecursion"), F.stringx("MaxRecursion"), F.stringx("MaxPoints"),
      F.stringx("Points"), F.stringx("Partitioning"), F.stringx("SingularityDepth"),
      F.stringx("SingularityHandler"), F.stringx("MaxErrorIncreases"),
      F.stringx("InitialEstimateRelaxation"), F.stringx("SymbolicProcessing"),
      F.stringx("RandomSeed"), F.stringx("EvenOddSubdivision"),
      F.stringx("SymbolicPiecewiseSubdivision"), F.stringx("OscillatorySelection"),
      F.stringx("FunctionalRangeChange"));

  /** <code>true</code> if the string or symbol names a rule or strategy of the option Method. */
  private static boolean isMethodName(IExpr name) {
    String key = name.toString().toLowerCase(java.util.Locale.ROOT);
    return RULE_METHODS.containsKey(key) || STRATEGY_METHODS.contains(key);
  }

  /** The sub-options of a <code>Method -> {name, opts}</code> which take True or False. */
  private static final Set<String> BOOLEAN_SUB_OPTIONS = Set.of("evenoddsubdivision",
      "symbolicpiecewisesubdivision", "oscillatoryselection", "functionalrangechange");

  /**
   * The rule which the option <code>Method -> method</code> asks for: a name, or a list
   * <code>{name, subOption -> value, ...}</code>. A sub-option <code>Method -> rule</code> names
   * the rule of a strategy and is checked the same way.
   *
   * @return the canonical name of a single rule which runs as requested; <code>""</code> for the
   *         default strategy; <code>null</code> after a message for an unknown method, an unknown
   *         sub-option or a sub-option with an invalid value
   */
  private static String explicitMethod(IExpr method, IAST ast, EvalEngine engine) {
    if (method.isAutomatic()) {
      return "";
    }
    IExpr name = method;
    IAST subOptions = F.CEmptyList;
    if (method.isList()) {
      if (method.argSize() == 0) {
        // `1` is not a known value of the option Method.
        Errors.printMessage(ast.topHead(), "badmtd", F.List(method), engine);
        return null;
      }
      name = method.first();
      subOptions = ((IAST) method).rest();
    }
    String result;
    if (name.isAutomatic()) {
      result = "";
    } else if (name.isString() || name.isSymbol()) {
      String key = name.toString().toLowerCase(java.util.Locale.ROOT);
      if (RULE_METHODS.containsKey(key)) {
        result = RULE_METHODS.get(key);
      } else if (STRATEGY_METHODS.contains(key)) {
        result = "";
      } else {
        // `1` is not a known value of the option Method.
        Errors.printMessage(ast.topHead(), "badmtd", F.List(name), engine);
        return null;
      }
    } else {
      // `1` is not a known value of the option Method.
      Errors.printMessage(ast.topHead(), "badmtd", F.List(name), engine);
      return null;
    }
    for (IExpr subOption : subOptions) {
      if (!subOption.isRuleAST()) {
        // `1` is not a known value of the option Method.
        Errors.printMessage(ast.topHead(), "badmtd", F.List(method), engine);
        return null;
      }
      IExpr lhs = subOption.first();
      IExpr value = subOption.second();
      String key = lhs.isString() || lhs.isSymbol() ? lhs.toString().toLowerCase(java.util.Locale.ROOT)
          : "";
      boolean valid;
      switch (key) {
        case "method":
          IExpr rule = value.isList() && value.argSize() > 0 ? value.first() : value;
          if ((rule.isString() || rule.isSymbol()) && !rule.isAutomatic() && !isMethodName(rule)) {
            // `1` is not a known value of the option Method.
            Errors.printMessage(ast.topHead(), "badmtd", F.List(rule), engine);
            // `1` is not a valid specification of an integration strategy or rule.
            Errors.printMessage(ast.topHead(), "nsr", F.List(rule), engine);
            return null;
          }
          if (explicitMethod(value, ast, engine) == null) {
            return null;
          }
          valid = true;
          break;
        case "singularityhandler":
          valid = value.isAutomatic() || value.isNone() || (value.isString()
              && Set.of("IMT", "DoubleExponential", "SidiSin").contains(value.toString()));
          break;
        case "singularitydepth":
        case "maxerrorincreases":
        case "partitioning":
        case "points":
        case "maxpoints":
          valid = value.isAutomatic() || value.isInfinity()
              || (value.isInteger() && !((IInteger) value).isNegative());
          break;
        case "minrecursion":
        case "maxrecursion":
          valid = value.isAutomatic() || (value.isInteger() && !((IInteger) value).isNegative());
          break;
        case "symbolicprocessing":
        case "randomseed":
        case "initialestimaterelaxation":
          valid = true;
          break;
        default:
          if (BOOLEAN_SUB_OPTIONS.contains(key)) {
            if (value.isTrue() || value.isFalse() || value.isAutomatic()) {
              valid = true;
              break;
            }
            // Value of option `1` -> `2` should be True, False or Automatic.
            Errors.printOptionValue(ast.topHead(), "opttfa", lhs, value, engine);
            return null;
          }
          // The option `1` of the method `2` is not one of `3`.
          Errors.printMessage(ast.topHead(), "moptxn", F.List(lhs, name, SUB_OPTION_NAMES), engine);
          return null;
      }
      if (!valid) {
        // Inappropriate parameter: `1`.
        Errors.printMessage(ast.topHead(), "par", F.List(subOption), engine);
        return null;
      }
    }
    return result;
  }

  /**
   * The points in the variable <code>x</code> of the option <code>Exclusions -> {c1, x == c2, ...}
   * </code> where the integrand is split, as numbers. An equation <code>lhs == rhs</code> in
   * <code>x</code> excludes the real zeros and poles of <code>lhs - rhs</code> in <code>(min,
   * max)</code>. Equations in other variables belong to the other levels of a multidimensional
   * integral and are skipped, and so are those which became <code>True</code> or
   * <code>False</code> with the value of an outer variable.
   *
   * @param exact collects the points <code>c</code> as exact numbers, an inexact one rationalized
   * @return the points, empty for <code>None</code> or <code>Automatic</code>; <code>null</code> if
   *         the value has another form
   */
  private static double[] exclusionPoints(IExpr exclusions, ISymbol x, double min, double max,
      List<IExpr> exact, EvalEngine engine) {
    if (exclusions.isNone() || exclusions.isAutomatic()) {
      return new double[0];
    }
    IAST list = exclusions.isList() ? (IAST) exclusions : F.List(exclusions);
    TreeSet<Double> points = new TreeSet<Double>();
    for (int i = 1; i < list.size(); i++) {
      IExpr point = list.get(i);
      if (point.isTrue() || point.isFalse()) {
        continue;
      }
      if (point.isEqual()) {
        if (point.first().equals(x)) {
          point = point.second();
        } else if (point.second().equals(x)) {
          point = point.first();
        } else {
          if (!point.isFree(x) && Double.isFinite(min) && Double.isFinite(max)) {
            addZerosAndPoles(F.Subtract(point.first(), point.second()), x, min, max, points,
                engine);
          }
          continue;
        }
        if (!point.isNumericFunction(true)) {
          // a point which depends on another variable
          continue;
        }
      }
      double value = engine.evalN(point).evalfNaN();
      if (!Double.isFinite(value)) {
        return null;
      }
      points.add(value);
      if (point.isFree(IExpr::isInexactNumber, true)) {
        exact.add(point);
      } else {
        IExpr rational = engine.evaluate(F.Rationalize(F.num(value), F.C0));
        if (rational.isRational()) {
          exact.add(rational);
        }
      }
    }
    return points.stream().mapToDouble(Double::doubleValue).toArray();
  }

  /** The sorted union of <code>breakPoints</code> and the <code>extra</code> points inside the range. */
  private static double[] withExtraPoints(double[] breakPoints, double[] extra, double min,
      double max) {
    if (extra.length == 0) {
      return breakPoints;
    }
    TreeSet<Double> points = new TreeSet<Double>();
    for (double point : breakPoints) {
      points.add(point);
    }
    for (double point : extra) {
      if (point > min && point < max) {
        points.add(point);
      }
    }
    return points.stream().mapToDouble(Double::doubleValue).toArray();
  }

  /**
   * The Cauchy principal value of <code>NIntegrate(f, {x, x0, x1, ..., xn})</code> with
   * singularities at the interior points <code>x1, ..., x(n-1)</code> of increasing real points,
   * the first and last of which may be infinite:
   * around each interior point <code>c</code> the symmetric integral
   * <code>Integrate(f(c+t)+f(c-t), {t, 0, r})</code>, in which a simple pole cancels, and the
   * ordinary integral over the rest of the range.
   *
   * @return {@link F#NIL} if the points aren't increasing real numbers or a piece has no numeric
   *         value
   */
  private static @AllowNIL IExpr principalValue(IAST pvAST, IAST list, EvalEngine engine) {
    // the pieces are ordinary integrals: without the Method option
    final IAST ast = pvAST.filter(F.ast(pvAST.head()),
        arg -> !(arg.isRuleAST() && arg.first() == S.Method));
    final int points = list.argSize() - 1;
    double[] p = new double[points];
    for (int i = 0; i < points; i++) {
      p[i] = list.get(i + 2).evalfNaN();
      // only the first and the last point may be infinite
      if (Double.isNaN(p[i]) || Double.isInfinite(p[i]) && i > 0 && i < points - 1
          || (i > 0 && !(p[i] > p[i - 1]))) {
        return F.NIL;
      }
    }
    // half of the distance to the nearer neighbour: the symmetric ranges don't overlap
    double[] radius = new double[points];
    for (int k = 1; k < points - 1; k++) {
      radius[k] = 0.5 * Math.min(p[k] - p[k - 1], p[k + 1] - p[k]);
      if (Double.isInfinite(radius[k])) {
        // the only singular point between two infinite ends
        radius[k] = 1.0;
      }
    }
    final IExpr x = list.arg1();
    final IExpr f = ast.arg1();
    IASTAppendable sum = F.PlusAlloc(2 * points);
    for (int k = 0; k < points - 1; k++) {
      IExpr piece = engine.evaluate(ast.setAtCopy(2,
          F.list(x, rangeEnd(p[k] + radius[k]), rangeEnd(p[k + 1] - radius[k + 1]))));
      if (!piece.isNumber()) {
        return F.NIL;
      }
      sum.append(piece);
    }
    final ISymbol t = F.Dummy("t");
    for (int k = 1; k < points - 1; k++) {
      final IExpr c = list.get(k + 2);
      IExpr symmetric = F.Plus(F.subst(f, x, F.Plus(c, t)), F.subst(f, x, F.Subtract(c, t)));
      IASTMutable integral = ast.setAtCopy(1, symmetric);
      integral.set(2, F.list(t, F.C0, F.num(radius[k])));
      IExpr piece = engine.evaluate(integral);
      if (!piece.isNumber()) {
        return F.NIL;
      }
      sum.append(piece);
    }
    return engine.evaluate(sum);
  }

  /** The end of a range as an expression. */
  private static IExpr rangeEnd(double end) {
    return Double.isInfinite(end) ? (end > 0.0 ? F.CInfinity : F.CNInfinity) : F.num(end);
  }

  /**
   * Whether the range from <code>a</code> to <code>b</code> of numeric bounds is empty: the same
   * bounds, also <code>Infinity</code> twice, or bounds whose difference is zero. The exact
   * difference of exact bounds decides, so that bounds which differ in the 20th digit enclose a
   * range also at machine precision; for a bound which is a machine number at machine precision
   * the equal machine numbers suffice.
   *
   * @return <code>false</code> if a bound isn't a number or <code>Infinity</code> or
   *         <code>-Infinity</code>
   */
  static boolean isEmptyRange(IExpr a, IExpr b, double aDouble, double bDouble,
      long workingPrecision, EvalEngine engine) {
    if (!isNumericLimit(a) || !isNumericLimit(b)) {
      return false;
    }
    if (a.equals(b)) {
      return true;
    }
    if (!Double.isFinite(aDouble) || !Double.isFinite(bDouble) || aDouble != bDouble) {
      return false;
    }
    final boolean exact = a.isFree(IExpr::isInexactNumber, true)
        && b.isFree(IExpr::isInexactNumber, true);
    if (!exact && workingPrecision <= ParserConfig.MACHINE_PRECISION) {
      return true;
    }
    return engine.evalQuiet(F.Subtract(b, a)).isZero();
  }

  /** Whether the only variable of <code>function</code> is <code>x</code>. */
  private static boolean isFreeOfOtherVariables(IExpr function, IExpr x) {
    return new VariablesSet(function).getVarList().forAll(v -> v.equals(x));
  }

  /** A numeric limit of integration: a numeric expression, <code>Infinity</code> or its negation. */
  private static boolean isNumericLimit(IExpr limit) {
    return limit.isInfinity() || limit.isNegativeInfinity() || limit.isNumericFunction(true);
  }

  /**
   * The value <code>0</code> of an integral at <code>workingPrecision</code> digits: a zero known
   * to the working precision behind the decimal point, or <code>0.0</code> at machine precision.
   */
  static IExpr zeroOfPrecision(long workingPrecision) {
    if (workingPrecision > ParserConfig.MACHINE_PRECISION) {
      return ApfloatNum.zero(Math.min(workingPrecision, Config.MAX_PRECISION_APFLOAT));
    }
    return F.CD0;
  }

  /**
   * Message <code>ncvb</code> for a subdivision limit or a divergent-looking integral, else message
   * <code>slwcon</code>.
   */
  private static IExpr printNonConvergence(ISymbol head, QuadratureResult failed, ISymbol x,
      EvalEngine engine) {
    if (failed.status == QuadratureResult.STATUS_LIMIT
        || failed.status == QuadratureResult.STATUS_DIVERGENT
        || failed.status == QuadratureResult.STATUS_BAD_INTEGRAND) {
      // each bisection adds one subinterval for 42 more samples of the 21 point rule
      int bisections = Math.max(0, (failed.evaluations + 21) / 42 - 1);
      IExpr near = numOrIndeterminate(failed.worstPoint);
      IExpr estimate = numOrIndeterminate(failed.estimate);
      IExpr error = numOrIndeterminate(failed.error);
      // NIntegrate failed to converge to prescribed accuracy after `1` recursive bisections in
      // `2` near `3` = `4`. NIntegrate obtained `5` and `6` for the integral and error estimates.
      return Errors.printMessage(head, "ncvb",
          F.List(F.ZZ(bisections), x, F.List(x), F.List(near), estimate, error), engine);
    }
    // Numerical integration converging too slowly; suspect one of the following: singularity,
    // value of the integration is 0, highly oscillatory integrand, or WorkingPrecision too small.
    return Errors.printMessage(head, "slwcon", F.CEmptyList, engine);
  }

  private static IExpr numOrIndeterminate(double value) {
    return Double.isFinite(value) ? F.num(value) : S.Indeterminate;
  }

  /**
   * The values of <code>function</code> at the sample points of the interval
   * <code>[min, max]</code> with the <code>breakPoints</code>.
   */
  private static IExpr[] sampleValues(IExpr function, ISymbol x, double min, double max,
      double[] breakPoints, EvalEngine engine) {
    double[] points = samplePoints(min, max, breakPoints);
    IExpr[] values = new IExpr[points.length];
    for (int i = 0; i < points.length; i++) {
      values[i] = engine.evalQuiet(F.N(F.subst(function, x, F.num(points[i]))));
    }
    return values;
  }

  /**
   * Integrate the real and the imaginary part of <code>function</code> separately, since the
   * quadrature rules sample real values; Newton-Leibniz on a complex antiderivative may jump across
   * a branch cut. A part which vanishes at every sample point, or is only rounding noise there
   * compared to the size of the integrand, isn't integrated: a relative error goal can't be met
   * for a zero integral. A part which evaluates back to the integrand isn't integrated either: it
   * would come back here.
   *
   * @param ast the <code>NIntegrate(function, {x, a, b})</code> call
   * @param samples the values of <code>function</code> at the sample points; if one isn't a finite
   *        number both parts are integrated, whatever their values at the sample points are
   * @return {@link F#NIL} if a part isn't integrated numerically
   */
  private static @AllowNIL IExpr integrateComplexParts(IAST ast, IExpr function, ISymbol x,
      double min, double max, double[] breakPoints, IExpr[] samples, EvalEngine engine) {
    // the largest size of the real and of the imaginary part at the sample points
    double reMax = 0.0;
    double imMax = 0.0;
    for (IExpr value : samples) {
      double re = value.isNumber() ? ((INumber) value).reDoubleValue() : Double.NaN;
      double im = value.isNumber() ? ((INumber) value).imDoubleValue() : Double.NaN;
      if (!Double.isFinite(re) || !Double.isFinite(im)) {
        // also a number beyond the double range: the sizes of the parts can't be compared
        reMax = imMax = Double.NaN;
        breakPoints = null;
        break;
      }
      reMax = Math.max(reMax, Math.abs(re));
      imMax = Math.max(imMax, Math.abs(im));
    }
    final double noise = 64.0 * Math.ulp(1.0) * Math.max(reMax, imMax);
    IExpr re = integratePart(ast, function, F.Re(function), reMax <= noise, x, min, max,
        breakPoints, engine);
    IExpr im = integratePart(ast, function, F.Im(function), imMax <= noise, x, min, max,
        breakPoints, engine);
    if (re.isReal() && im.isReal()) {
      return engine.evaluate(F.Plus(re, F.Times(F.CI, im)));
    }
    return F.NIL;
  }

  /**
   * Whether the integrand of an iterated integral has a complex value at one of some points inside
   * the ranges, the limits of which may depend on the outer variables.
   */
  private static boolean isComplexInBox(IAST ast, int argSize, IExpr integrand,
      EvalEngine engine) {
    if (!mayBeComplexValued(integrand)
        && integrand.isFree(e -> e.isPower() && !e.exponent().isInteger() && !e.isExp()
            || e.isAST(S.Log), false)) {
      return false;
    }
    final double[] unit = {0.5, 0.1307, 0.8913, 0.3119, 0.6731};
    for (int k = 0; k < 2 * unit.length; k++) {
      IExpr value = integrand;
      IAST iterators = ast;
      for (int i = 2; i <= argSize; i++) {
        final IAST iterator = (IAST) iterators.get(i);
        double lower = iterator.arg2().evalfNaN();
        double upper = iterator.arg3().evalfNaN();
        if (Double.isNaN(lower) || Double.isNaN(upper)) {
          return false;
        }
        // the diagonal points, then points off the diagonal
        int j = k < unit.length ? k : (k + (i - 1) * (k - unit.length + 1)) % unit.length;
        final IExpr point = F.num(pointOfRange(lower, upper, unit[j]));
        value = F.subst(value, iterator.arg1(), point);
        iterators = (IAST) F.subst(iterators, iterator.arg1(), point);
      }
      if (isComplexValued(new IExpr[] {engine.evalQuiet(F.N(value))})) {
        return true;
      }
    }
    return false;
  }

  /**
   * An iterated integral of a complex <code>integrand</code>: the integrals of its real and
   * imaginary part.
   *
   * @return {@link F#NIL} if a part isn't integrated numerically
   */
  private static @AllowNIL IExpr iteratedComplexParts(IAST originalAST, IExpr integrand,
      EvalEngine engine) {
    IExpr re = engine.evaluate(originalAST.setAtCopy(1, realForm(F.Re(integrand), engine)));
    if (!re.isReal()) {
      return F.NIL;
    }
    IExpr im = engine.evaluate(originalAST.setAtCopy(1, realForm(F.Im(integrand), engine)));
    return im.isReal() ? engine.evaluate(F.Plus(re, F.Times(F.CI, im))) : F.NIL;
  }

  /** The time for writing the real or imaginary part of an integrand without complex numbers. */
  private static final long REAL_FORM_MILLIS = 1000L;

  /**
   * The real or imaginary <code>part</code> of an integrand with real variables, written without
   * complex numbers if possible: such an integrand is sampled faster, and its regions are known.
   */
  private static IExpr realForm(IExpr part, EvalEngine engine) {
    IExpr complexExpanded = TimeLimits.callOrNil(engine,
        () -> engine.evalQuiet(F.ComplexExpand(part)), REAL_FORM_MILLIS);
    // Boole() is 0 or 1
    IExpr expanded = complexExpanded.isNIL() ? F.NIL
        : engine.evaluate(F.subst(complexExpanded,
            e -> (e.isAST(S.Re, 2) || e.isAST(S.Im, 2)) && e.first().isAST(S.Boole, 2)
                ? (e.head() == S.Re ? e.first() : F.C0)
                : F.NIL));
    return expanded.isPresent() && expanded.isFree(e -> e.isComplex() || e.isComplexNumeric()
        || e == S.Re || e == S.Im || e == S.Arg || e == S.Conjugate || e == S.ComplexExpand, true)
            ? expanded
            : part;
  }

  /**
   * The integral of the real or imaginary <code>part</code> of <code>function</code>: 0 if it is
   * <code>noise</code> or vanishes at the sample points, {@link F#NIL} if it evaluates back to
   * <code>function</code>.
   */
  private static @AllowNIL IExpr integratePart(IAST ast, IExpr function, IExpr part,
      boolean noise, ISymbol x, double min, double max, double[] breakPoints, EvalEngine engine) {
    if (noise
        || breakPoints != null && isZeroAtSamples(part, x, min, max, breakPoints, engine)) {
      return F.CD0;
    }
    IExpr evaluated = engine.evaluate(part);
    if (evaluated.equals(function)) {
      return F.NIL;
    }
    return engine.evaluate(ast.setAtCopy(1, evaluated));
  }

  /**
   * <code>true</code> if <code>function</code> has a complex number or a <code>Conjugate</code>,
   * so that it may have complex values, and isn't already the real or imaginary part of one.
   */
  private static boolean mayBeComplexValued(IExpr function) {
    if (function.isAST(S.Re, 2) || function.isAST(S.Im, 2) || function.isAST(S.Abs, 2)) {
      return false;
    }
    if (function.isAST()) {
      return function.head() == S.Conjugate || mayBeComplexValued(function.head())
          || ((IAST) function).exists(NIntegrate::mayBeComplexValued);
    }
    return function.isComplex() || function.isComplexNumeric() || function == S.Conjugate;
  }

  /** Test if one of the sample values is a number which isn't real. */
  private static boolean isComplexValued(IExpr[] values) {
    for (IExpr value : values) {
      if (value.isNumber() && !value.isReal()) {
        double im = ((INumber) value).imDoubleValue();
        if (im != 0.0 && Double.isFinite(im)) {
          return true;
        }
      }
    }
    return false;
  }

  /**
   * Test if <code>function</code> is <code>0</code> at the sample points of the interval
   * <code>[min, max]</code> with the <code>breakPoints</code>.
   */
  private static boolean isZeroAtSamples(IExpr function, ISymbol x, double min, double max,
      double[] breakPoints, EvalEngine engine) {
    for (double point : samplePoints(min, max, breakPoints)) {
      IExpr value = engine.evalQuiet(F.N(F.subst(function, x, F.num(point))));
      if (!value.isNumber() || !value.isZero()) {
        return false;
      }
    }
    return true;
  }

  /**
   * <code>length</code> times the largest absolute sample value, or <code>NaN</code> if a value
   * isn't a finite number.
   */
  private static double integrandScale(IExpr[] values, double length) {
    double largest = 0.0;
    for (IExpr value : values) {
      if (!value.isNumber()) {
        return Double.NaN;
      }
      double abs = Math.hypot(((INumber) value).reDoubleValue(), ((INumber) value).imDoubleValue());
      if (!Double.isFinite(abs)) {
        return Double.NaN;
      }
      largest = Math.max(largest, abs);
    }
    return largest * length;
  }

  /** The deepest nest {@link #nestIntegrandScale} samples. */
  private static final int MAX_NEST_SCALE_DEPTH = 3;

  /**
   * The size of the innermost integrand of a nest of <code>NIntegrate</code> calls, as the error of
   * an inner integral which vanishes is: the largest value at sample points of every variable, an
   * inner integral replaced by the size of its integrand times the length of its range.
   *
   * @return the size or <code>NaN</code> if no sample has a numeric value
   */
  private static double nestIntegrandScale(IExpr function, ISymbol x, double min, double max,
      int depth, EvalEngine engine) {
    if (!Double.isFinite(min) || !Double.isFinite(max)) {
      return Double.NaN;
    }
    double largest = Double.NaN;
    try {
      for (double point : samplePoints(min, max)) {
        engine.checkTimeLimit();
        IExpr at = F.subst(function, x, F.num(point));
        double size;
        if (at.isAST(S.NIntegrate) && at.size() >= 3 && at.second().isList()
            && ((IAST) at.second()).size() >= 4 && ((IAST) at.second()).arg1().isSymbol()) {
          if (depth >= MAX_NEST_SCALE_DEPTH) {
            return Double.NaN;
          }
          IAST range = (IAST) at.second();
          double a = engine.evalQuiet(F.N(range.arg2())).toDoubleDefault(Double.NaN);
          double b = engine.evalQuiet(F.N(range.last())).toDoubleDefault(Double.NaN);
          if (!Double.isFinite(a) || !Double.isFinite(b)) {
            continue;
          }
          size = nestIntegrandScale(at.first(), (ISymbol) range.arg1(), Math.min(a, b),
              Math.max(a, b), depth + 1, engine) * Math.abs(b - a);
        } else {
          IExpr value = engine.evalQuiet(F.N(at));
          if (!value.isNumber()) {
            continue;
          }
          size = Math.hypot(((INumber) value).reDoubleValue(), ((INumber) value).imDoubleValue());
        }
        if (Double.isFinite(size)) {
          largest = Double.isNaN(largest) ? size : Math.max(largest, size);
        }
      }
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return Double.NaN;
    }
    return largest;
  }

  /**
   * <code>value</code> rounded to <code>digits</code> places behind the decimal point, and a value
   * below <code>1</code> to <code>digits</code> significant digits, so that a small value isn't
   * rounded to <code>0</code>.
   */
  private static double roundToGoal(double value, int digits) {
    if (digits <= 0 || value == 0.0 || !Double.isFinite(value)) {
      return value;
    }
    int places = digits - 1 - (int) Math.floor(Math.log10(Math.abs(value)));
    places = Math.max(places, digits);
    if (places > 300) {
      return value;
    }
    return Precision.round(value, places);
  }

  /** Five inner points of <code>[min, max]</code>, an infinite end mapped from the unit interval. */
  private static double[] samplePoints(double min, double max) {
    double[] unit = {0.1307, 0.3119, 0.5, 0.6731, 0.8913};
    double[] points = new double[unit.length];
    for (int i = 0; i < unit.length; i++) {
      // the points of (-Infinity, max) mirror those of (min, Infinity)
      points[i] = pointOfRange(min, max,
          min == Double.NEGATIVE_INFINITY && max != Double.POSITIVE_INFINITY ? 1.0 - unit[i]
              : unit[i]);
    }
    return points;
  }

  /**
   * The points of {@link #samplePoints(double, double)} and one inside each piece between the
   * <code>breakPoints</code>, where the integrand may have a value of another kind.
   */
  private static double[] samplePoints(double min, double max, double[] breakPoints) {
    double[] points = samplePoints(min, max);
    if (breakPoints.length == 0) {
      return points;
    }
    double[] result = Arrays.copyOf(points, points.length + breakPoints.length + 1);
    double lower = min;
    for (int i = 0; i <= breakPoints.length; i++) {
      double upper = i < breakPoints.length ? breakPoints[i] : max;
      result[points.length + i] = pointOfRange(lower, upper, 0.4871);
      lower = upper;
    }
    return result;
  }

  /**
   * Fallback when a limit of integration has no real double value: integrate along a complex line,
   * or print the message <code>nlim</code> if a limit is not numeric at all.
   */
  private static IExpr integrateComplexOrPrintInvalidLimits(IAST ast, IExpr function, IAST list,
      int maxIterations, int maxPoints, final EvalEngine engine) {
    Complex min = null;
    Complex max = null;
    IExpr invalidLimit = F.NIL;
    try {
      min = list.arg2().evalfc();
    } catch (ArgumentTypeException atex) {
      invalidLimit = list.arg2();
    }
    if (invalidLimit.isNIL()) {
      try {
        max = list.arg3().evalfc();
      } catch (ArgumentTypeException atex) {
        invalidLimit = list.arg3();
      }
    }
    if (invalidLimit.isPresent()) {
      // `1` = `2` is not a valid limit of integration.
      return Errors.printMessage(ast.topHead(), "nlim", F.List(list.arg1(), invalidLimit), engine);
    }
    try {
      Complex complexResult =
          integrateComplex(function, list.arg1(), min, max, maxIterations, maxPoints, engine);
      return F.complexNum(complexResult);
    } catch (MathIllegalArgumentException | MathIllegalStateException miae) {
      // especially max iterations exceeded
      return Errors.printMessage(ast.topHead(), miae, engine);
    } catch (MathRuntimeException mre) {
      return Errors.printMessage(ast.topHead(), mre, engine);
    } catch (RuntimeException e) {
      Errors.rethrowsInterruptException(e);
      return Errors.printMessage(ast.topHead(), e, engine);
    }
  }

  private static Complex integrateComplex(IExpr function, IExpr variable, Complex min, Complex max,
      int maxIterations, int maxPoints, EvalEngine engine) {
    if (!variable.isSymbol()) {
      // `1` is not a valid variable.
      String str = Errors.getMessage("ivar", F.list(variable), EvalEngine.get());
      throw new ArgumentTypeException(str);
    }
    ISymbol xVar = (ISymbol) variable;
    IExpr tempFunction = F.eval(function);
    UnaryNumerical f = new UnaryNumerical(tempFunction, xVar, Double.NaN, engine);

    if (maxPoints > 0) {
      maxPoints = maxPoints / 4;
    }
    return integrateComplex(f, min, max, maxIterations, maxPoints);
  }

  private static Complex integrateComplex(final CalculusFieldUnivariateFunction<Complex> function,
      final Complex min, final Complex max, int maxEval, int maxPoints) {
    ComplexUnivariateIntegrator integrator = new ComplexUnivariateIntegrator(
        new IterativeLegendreGaussIntegrator(maxPoints, 1.0e-12, 1.0e-12));
    return integrator.integrate(maxEval, function, min, max);
  }

  /**
   * The integration variables are local: <code>x = 0.3; NIntegrate(x^2, {x, 0, 1})</code>
   * integrates over <code>x</code> and not over the value of <code>x</code>.
   */
  @Override
  public boolean localIterators() {
    return true;
  }

  /** The integrand stays held, as an inner <code>NIntegrate()</code> is only sampled. */
  @Override
  protected boolean samplesFirstArgument() {
    return true;
  }

  /** The variables of all ranges, also of the path <code>{x, x0, x1, ..., xn}</code>. */
  @Override
  protected IAST localVariables(IAST held) {
    IASTAppendable variables = F.ListAlloc();
    for (int i = 2; i < held.size(); i++) {
      IExpr arg = held.get(i);
      if (arg.isList() && arg.argSize() >= 2) {
        appendLocalVariable(arg.first(), variables);
      } else if (arg.isAST(S.Element, 3)) {
        // the variables of a region {x, y, ...} ∈ region
        IExpr regionVariables = arg.first();
        if (regionVariables.isList()) {
          for (IExpr variable : (IAST) regionVariables) {
            appendLocalVariable(variable, variables);
          }
        } else {
          appendLocalVariable(regionVariables, variables);
        }
      }
    }
    return variables;
  }

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return IFunctionEvaluator.ARGS_2_INFINITY;
  }

  /**
   * Is the range from <code>min</code> to <code>max</code> symmetric about 0: <code>min + max</code>
   * is exactly 0, or the limits are the two infinities. Limits which agree only in their machine
   * values, like <code>-1</code> and <code>1 + 10^-20</code>, or which are too large for a machine
   * number, like <code>-10^400</code> and <code>10^401</code>, are no symmetric range.
   */
  private static boolean isSymmetricRange(IExpr min, IExpr max, EvalEngine engine) {
    if (min.isInfinity() || min.isNegativeInfinity() || max.isInfinity()
        || max.isNegativeInfinity()) {
      return (min.isNegativeInfinity() && max.isInfinity())
          || (min.isInfinity() && max.isNegativeInfinity());
    }
    return engine.evalQuiet(F.Plus(min, max)).isZero();
  }

  /** The time for deciding that an integrand is odd. */
  private static final long ODD_TEST_MILLIS = 1000L;

  /**
   * Is <code>f</code> a numeric function of <code>x</code> with <code>f(-x) == -f(x)</code>: the sum
   * <code>f(x)+f(-x)</code> evaluates to <code>0</code>, as it is or put together.
   */
  private static boolean isOddIntegrand(IExpr f, ISymbol x, EvalEngine engine) {
    if (f.isFree(x) || !f.isNumericFunction(new VariablesSet(x))) {
      return false;
    }
    final IExpr sum = F.Plus(f, F.subst(f, x, F.Negate(x)));
    final IExpr zero = TimeLimits.callOrNil(engine, () -> {
      IExpr value = engine.evalQuiet(sum);
      return value.isZero() ? value : engine.evalQuiet(F.Together(value));
    }, ODD_TEST_MILLIS);
    return zero.isZero();
  }

  private static IBuiltInSymbol[] defaultOptionKeys() {
    return new IBuiltInSymbol[] {//
        S.Method, S.MaxPoints, S.MaxIterations, S.PrecisionGoal, S.AccuracyGoal,
        S.WorkingPrecision, S.EvaluationMonitor, S.MaxRecursion, S.Exclusions};
  }

  /** Is the end of a range a number which is not real, like <code>1 + I</code>. */
  private static boolean isComplexEnd(IExpr end, EvalEngine engine) {
    if (end.isDirectedInfinity() || !end.isNumericFunction(true)) {
      return false;
    }
    IExpr value = engine.evalN(end);
    return value.isNumber() && !value.isReal();
  }

  /**
   * Is <code>end</code> an exact real number other than 0 at which the integrand has no finite
   * value, like the end <code>1/7</code> of <code>1/Sqrt(x - 1/7)</code>.
   */
  private static boolean isShiftableSingularEnd(IExpr function, ISymbol x, IExpr end,
      EvalEngine engine) {
    if (end.isZero() || end.isDirectedInfinity() || !end.isNumericFunction(true)
        || !end.isFree(IExpr::isInexactNumber, true)) {
      return false;
    }
    IExpr value = engine.evalN(end);
    if (!value.isReal()) {
      return false;
    }
    IExpr atEnd = TimeLimits.callOrNil(engine,
        () -> engine.evalQuiet(F.subst(function, x, end)), ODD_TEST_MILLIS);
    return atEnd.isPresent() && (atEnd.isDirectedInfinity() || atEnd.isComplexInfinity()
        || atEnd.isIndeterminate());
  }

  /** The ratio of the size of the ends to their distance from which a range counts as narrow. */
  private static final double NARROW_RANGE_RATIO = 1000.0;

  /** The digits of the distance of the ends of a range in {@link #isNarrowExactRange}. */
  private static final long NARROW_RANGE_DIGITS = 30L;

  /**
   * Whether the exact real ends <code>min != 0</code> and <code>max</code> are more than
   * {@link #NARROW_RANGE_RATIO} times farther from 0 than from each other.
   */
  private static boolean isNarrowExactRange(IExpr min, IExpr max, EvalEngine engine) {
    if (min.isZero() || !isFiniteEnd(min, engine) || !isFiniteEnd(max, engine)
        || !min.isFree(IExpr::isInexactNumber, true) || !max.isFree(IExpr::isInexactNumber, true)) {
      return false;
    }
    IExpr width = engine.evalQuiet(F.Subtract(max, min));
    if (width.isZero() || !width.isNumericFunction(true)) {
      return false;
    }
    // the difference of nearly equal exact ends needs more than machine digits
    double size = Math.max(Math.abs(min.evalfNaN()), Math.abs(max.evalfNaN()));
    IExpr distance = engine.evalQuiet(F.N(F.Abs(width), F.ZZ(NARROW_RANGE_DIGITS)));
    if (!distance.isReal() || !Double.isFinite(size)) {
      return false;
    }
    double d = distance.evalfNaN();
    return d >= 0.0 && size > NARROW_RANGE_RATIO * d;
  }

  /** The time for expanding an integrand shifted to a singular end. */
  private static final long SHIFT_EXPAND_MILLIS = 1000L;

  /**
   * The integrand with <code>x -> shift</code>, expanded completely if that stays small: the
   * expanded <code>1 - (t - 1)^2</code> is <code>2*t - t^2</code>, which keeps its digits for a
   * small <code>t</code>.
   */
  private static IExpr shiftedIntegrand(IExpr function, ISymbol x, IExpr shift,
      EvalEngine engine) {
    IExpr shifted = engine.evaluate(F.subst(function, x, shift));
    IExpr expanded = TimeLimits.callOrNil(engine, () -> engine.evalQuiet(F.ExpandAll(shifted)),
        SHIFT_EXPAND_MILLIS);
    return expanded.isPresent() && expanded.leafCount() <= Math.max(50, 4 * shifted.leafCount())
        ? expanded
        : shifted;
  }

  /** Is the end of a range a finite number. */
  private static boolean isFiniteEnd(IExpr end, EvalEngine engine) {
    if (end.isDirectedInfinity() || !end.isNumericFunction(true)) {
      return false;
    }
    IExpr value = engine.evalN(end);
    return value.isNumber() && value.isFinite();
  }

  private static IExpr[] defaultOptionValues() {
    return new IExpr[] {//
        S.Automatic, S.Automatic, S.Automatic, S.Automatic, S.Automatic, S.MachinePrecision,
        S.None, S.Automatic, S.None};
  }

  /**
   * The integral in arbitrary precision by double exponential quadrature, for a
   * <code>WorkingPrecision</code> above machine precision.
   *
   * @return {@link F#NIL} if the ends or the integrand have no numerical value, or the estimates
   *         don't converge
   */
  private static @AllowNIL IExpr apfloatIntegral(IExpr function, ISymbol x, IExpr min,
      IExpr max, List<IExpr> exclusions, long precision, EvalEngine engine) {
    if (!isComplexEnd(min, engine) && !isComplexEnd(max, engine) && isFiniteEnd(min, engine)
        && isFiniteEnd(max, engine)) {
      double lo = min.evalfNaN();
      double hi = max.evalfNaN();
      if (lo > hi) {
        IExpr reversed = apfloatIntegral(function, x, max, min, exclusions, precision, engine);
        return reversed.isPresent() ? engine.evaluate(F.Negate(reversed)) : F.NIL;
      }
      List<IExpr> points =
          apfloatSplitPoints(function, x, lo, hi, exclusions, precision, engine);
      if (!points.isEmpty()) {
        // each piece between jumps, kinks and near poles is smooth for the double exponential rule
        IExpr sum = F.C0;
        IExpr lower = min;
        points.add(max);
        for (IExpr upper : points) {
          engine.checkTimeLimit();
          IExpr piece = apfloatPiece(function, x, lower, upper, precision, engine);
          if (piece.isNIL()) {
            return F.NIL;
          }
          if (!piece.isZero() || !isZeroBetween(function, x, lower, upper, engine)) {
            sum = engine.evaluate(F.Plus(sum, piece));
          }
          lower = upper;
        }
        return sum.isExactNumber() ? zeroOfPrecision(precision) : sum;
      }
    }
    return apfloatPiece(function, x, min, max, precision, engine);
  }

  /**
   * Whether the integrand is the exact number <code>0</code> between two neighbouring break points.
   * Such a piece adds nothing to the error of the integral, a value which is <code>0</code> by
   * quadrature does. An integrand which is an integral itself is <code>0</code> if its own
   * integrand is.
   */
  private static boolean isZeroBetween(IExpr function, ISymbol x, IExpr lower, IExpr upper,
      EvalEngine engine) {
    for (int numerator : new int[] {17, 41, 73}) {
      final IExpr point =
          F.Plus(lower, F.Times(F.QQ(numerator, 101), F.Subtract(upper, lower)));
      final IExpr atPoint = F.subst(function, x, engine.evalQuiet(point));
      if (atPoint.isAST(S.NIntegrate) && atPoint.argSize() > 1 && atPoint.second().isList3()
          && atPoint.second().first().isSymbol()) {
        final IAST range = (IAST) atPoint.second();
        final IExpr inner = atPoint.argSize() > 2 && atPoint.getAt(3).isList()
            ? ((IAST) atPoint).removeAtCopy(2)
            : atPoint.first();
        if (!isZeroBetween(inner, (ISymbol) range.arg1(), range.arg2(), range.arg3(), engine)) {
          return false;
        }
        continue;
      }
      final IExpr value = engine.evalQuiet(atPoint);
      if (!value.isExactNumber() || !value.isZero()) {
        return false;
      }
    }
    return true;
  }

  /** The most pieces {@link #apfloatSplitPoints} splits a range into. */
  private static final int MAX_APFLOAT_PIECES = 64;

  /** The largest denominator of a rational split point which is taken as exact. */
  private static final long MAX_SPLIT_DENOMINATOR = 1000000L;

  /**
   * The exact points inside <code>(lo, hi)</code> where an arbitrary precision integral is split:
   * the jumps and kinks of {@link #breakPoints}, which have to be exact rationals with a small
   * denominator or known to the working precision, and the maxima of peaks - those of
   * <code>E^p</code> and the real parts of the complex poles near the range - which may be rounded
   * to a rational.
   *
   * <p>
   * A rational jump is taken only if the integrand has a jump or kink exactly there, as
   * {@link #isExactBreakPoint} decides: a jump at <code>1/3 + 10^-14</code> must not be moved to
   * <code>1/3</code>. Another jump, like the one at <code>2 - x</code> for the value of an outer
   * variable <code>x</code>, is refined by {@link #refinedBreakPoint}.
   *
   * @param exclusions exact points of the option <code>Exclusions</code>, always split at
   * @return the sorted points; only the exclusions if a jump isn't found with enough digits
   */
  private static List<IExpr> apfloatSplitPoints(IExpr function, ISymbol x, double lo, double hi,
      List<IExpr> exclusions, long precision, EvalEngine engine) {
    List<IExpr> result = new ArrayList<IExpr>();
    double margin = 1.0e-10 * (hi - lo);
    TreeMap<Double, IExpr> exact = new TreeMap<Double, IExpr>();
    for (IExpr point : exclusions) {
      exact.put(point.evalfNaN(), point);
    }
    if (!splitPoints(function, x, lo, hi, margin, exact, precision, engine)) {
      // only the exclusions
      exact.clear();
      for (IExpr point : exclusions) {
        exact.put(point.evalfNaN(), point);
      }
    }
    for (Map.Entry<Double, IExpr> entry : exact.entrySet()) {
      if (isInsideRange(entry.getKey(), lo, hi)) {
        result.add(entry.getValue());
      }
    }
    return result;
  }

  /**
   * Add the exact jumps, kinks and peaks of {@link #apfloatSplitPoints} to <code>exact</code>.
   *
   * @return <code>false</code> if a jump isn't found with enough digits, or there are too many
   */
  private static boolean splitPoints(IExpr function, ISymbol x, double lo, double hi,
      double margin, TreeMap<Double, IExpr> exact, long precision, EvalEngine engine) {
    TreeSet<Double> peaks = new TreeSet<Double>();
    TreeSet<Double> jumps = new TreeSet<Double>();
    try {
      for (double point : breakPoints(function, x, lo, hi, engine)) {
        jumps.add(point);
      }
      for (double point : peakPoints(function, x, lo, hi, engine)) {
        peaks.add(point);
      }
      addNearPoles(function, x, lo, hi, peaks, engine);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return false;
    }
    if (jumps.size() + peaks.size() + exact.size() + 1 > MAX_APFLOAT_PIECES) {
      return false;
    }
    for (double point : jumps) {
      IExpr q = rationalPoint(point, 1.0e-13 * Math.max(1.0, Math.abs(point)), engine);
      if (q.isNIL() || !isExactBreakPoint(function, x, q, engine)) {
        q = refinedBreakPoint(function, x, point, Math.max(Math.abs(lo), Math.abs(hi)), precision,
            engine);
        if (q.isNIL()) {
          return false;
        }
      }
      exact.put(q.evalfNaN(), q);
    }
    for (double point : peaks) {
      if (exact.floorKey(point + margin) != null
          && exact.floorKey(point + margin) > point - margin) {
        continue;
      }
      IExpr q = rationalPoint(point, 1.0e-13 * Math.max(1.0, Math.abs(point)), engine);
      if (q.isNIL()) {
        q = engine.evaluate(F.Rationalize(F.num(point), F.num(1.0e-6 * (hi - lo))));
      }
      if (q.isRational()) {
        exact.put(q.evalfNaN(), q);
      }
    }
    return true;
  }

  /**
   * Has the integrand a jump, kink or pole exactly at the rational <code>q</code>: a zero or pole
   * of an argument of <code>Abs</code>, <code>Sign</code>, <code>UnitStep</code>, ..., of a
   * difference of the arguments of <code>Max</code>, <code>Min</code>, <code>Clip</code> or of
   * the sides of a condition of <code>Boole</code> or <code>Piecewise</code>, an argument of
   * <code>Floor</code>, ... at an integer (<code>Round</code>: at a half integer), or a pole of the
   * integrand. Inexact coefficients define a point only up to rounding, which is accepted.
   */
  private static boolean isExactBreakPoint(IExpr function, ISymbol x, IExpr q,
      EvalEngine engine) {
    boolean numericMode = engine.isNumericMode();
    try {
      engine.setNumericMode(false);
      return hasBreakAt(function, x, q, engine)
          || isZeroOrPoleAt(F.Power(function, F.CN1), x, q, engine);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return false;
    } finally {
      engine.setNumericMode(numericMode);
    }
  }

  /** The most steps of Newton's method in {@link #refinedZero}. */
  private static final int MAX_REFINE_STEPS = 12;

  /**
   * The jump, kink or pole of the integrand next to <code>point</code>, as an exact number or with
   * more digits than the working precision.
   *
   * @param size the larger absolute value of the ends of the range
   * @return {@link F#NIL} if it isn't a simple zero of an argument at which the integrand breaks
   */
  private static @AllowNIL IExpr refinedBreakPoint(IExpr function, ISymbol x, double point,
      double size, long precision, EvalEngine engine) {
    final IExpr[] refined = {F.NIL};
    final BreakVisitor visitor = new BreakVisitor() {
      @Override
      public boolean zerosAndPoles(IExpr arg) {
        refined[0] = refinedZero(arg, x, point, size, precision, engine);
        if (refined[0].isNIL()) {
          final IExpr denominator = engine.evalQuiet(F.Denominator(F.Together(arg)));
          refined[0] = refinedZero(denominator, x, point, size, precision, engine);
        }
        return refined[0].isPresent();
      }

      @Override
      public boolean integerCrossings(IExpr arg, double offset) {
        final double value = engine.evalQuiet(F.subst(arg, x, F.num(point))).evalfNaN() - offset;
        if (!Double.isFinite(value) || Math.abs(value) > 1.0e15) {
          return false;
        }
        final IExpr level = F.ZZ(Math.round(value));
        return zerosAndPoles(
            F.Subtract(arg, offset == 0.0 ? level : F.Plus(level, F.C1D2)));
      }

      @Override
      public boolean comparison(IExpr condition) {
        if (!condition.isAST() || condition.isFree(x)) {
          return false;
        }
        final IAST ast = (IAST) condition;
        if (isComparison(ast)) {
          for (int i = 1; i < ast.argSize(); i++) {
            if (zerosAndPoles(F.Subtract(ast.get(i), ast.get(i + 1)))) {
              return true;
            }
          }
          return false;
        }
        return ast.exists(this::comparison);
      }
    };
    final boolean numericMode = engine.isNumericMode();
    final long oldPrecision = engine.getNumericPrecision();
    final int significantFigures = engine.getSignificantFigures();
    try {
      engine.setNumericMode(false);
      if (!visitBreaks(function, x, visitor) && function.isFree(S.NIntegrate)) {
        // a pole of the integrand
        visitor.zerosAndPoles(F.Power(function, F.CN1));
      }
      return refined[0];
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    } finally {
      engine.setNumericMode(numericMode, oldPrecision, significantFigures);
    }
  }

  /**
   * The simple zero of <code>g</code> next to <code>point</code>: exact for a linear polynomial with
   * exact coefficients, else by Newton's method.
   *
   * @return {@link F#NIL} if there is none within the rounding of <code>point</code>
   */
  private static @AllowNIL IExpr refinedZero(IExpr g, ISymbol x, double point, double size,
      long precision, EvalEngine engine) {
    if (g.isFree(x)) {
      return F.NIL;
    }
    final double tolerance = 1.0e-9 * Math.abs(point) + 1.0e-20 * size;
    final IExpr expanded = engine.evalQuiet(F.Expand(g));
    if (expanded.isPolynomial(F.list(x))
        && engine.evalQuiet(F.Exponent(expanded, x)).isOne()) {
      final IExpr root = engine.evalQuiet(F.Divide(F.Negate(F.Coefficient(expanded, x, F.C0)),
          F.Coefficient(expanded, x, F.C1)));
      if (root.isNumericFunction(true) && root.isFree(IExpr::isInexactNumber, true)) {
        return Math.abs(root.evalfNaN() - point) <= tolerance ? root : F.NIL;
      }
    }
    final IExpr derivative = engine.evalQuiet(F.D(g, x));
    if (!derivative.isFree(S.D, true)) {
      return F.NIL;
    }
    final boolean numericMode = engine.isNumericMode();
    final long oldPrecision = engine.getNumericPrecision();
    final int significantFigures = engine.getSignificantFigures();
    final long digits = precision + 20L;
    final double goal = Math.pow(10.0, -Math.min(300, precision + 6L)) * size;
    try {
      Apfloat z = new Apfloat(point, digits);
      for (int i = 0; i < MAX_REFINE_STEPS; i++) {
        final Apcomplex value = apfloatSample(g, x, z, digits, significantFigures, engine);
        final Apcomplex slope =
            apfloatSample(derivative, x, z, digits, significantFigures, engine);
        if (value == null || slope == null || value.imag().signum() != 0
            || slope.imag().signum() != 0 || slope.real().signum() == 0) {
          return F.NIL;
        }
        final Apfloat step = value.real().divide(slope.real());
        // the digits lost by a cancellation are filled with zeros
        z = z.subtract(step).precision(digits);
        if (Math.abs(z.doubleValue() - point) > tolerance) {
          return F.NIL;
        }
        if (Math.abs(step.doubleValue()) <= goal) {
          return F.num(z);
        }
      }
      return F.NIL;
    } finally {
      engine.setNumericMode(numericMode, oldPrecision, significantFigures);
    }
  }

  private static boolean hasBreakAt(IExpr expr, ISymbol x, IExpr q, EvalEngine engine) {
    return visitBreaks(expr, x, new BreakVisitor() {
      @Override
      public boolean zerosAndPoles(IExpr arg) {
        return isZeroOrPoleAt(arg, x, q, engine);
      }

      @Override
      public boolean integerCrossings(IExpr arg, double offset) {
        IExpr level = offset == 0.0 ? arg : F.Subtract(arg, F.C1D2);
        IExpr value = engine.evalQuiet(F.subst(level, x, q));
        if (value.isInteger() || isInfiniteValue(value)) {
          return true;
        }
        if (value.isReal() && !value.isExactNumber()) {
          double v = value.evalfNaN();
          return Math.abs(v - Math.rint(v)) < 1.0e-14 * Math.max(1.0, Math.abs(v));
        }
        return false;
      }

      @Override
      public boolean comparison(IExpr condition) {
        return hasComparisonAt(condition, x, q, engine);
      }
    });
  }

  /** Is <code>q</code> a point where the two sides of a comparison in the condition meet. */
  private static boolean hasComparisonAt(IExpr condition, ISymbol x, IExpr q, EvalEngine engine) {
    if (!condition.isAST() || condition.isFree(x)) {
      return false;
    }
    IAST ast = (IAST) condition;
    if (isComparison(ast)) {
      for (int i = 1; i < ast.size(); i++) {
        for (int j = i + 1; j < ast.size(); j++) {
          if (isZeroOrPoleAt(F.Subtract(ast.get(i), ast.get(j)), x, q, engine)) {
            return true;
          }
        }
      }
      return false;
    }
    for (IExpr arg : ast) {
      if (hasComparisonAt(arg, x, q, engine)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Is <code>expr</code> exactly 0 or infinite at <code>x = q</code>; with inexact coefficients,
   * is it 0 up to rounding.
   */
  private static boolean isZeroOrPoleAt(IExpr expr, ISymbol x, IExpr q, EvalEngine engine) {
    if (expr.isFree(x)) {
      return false;
    }
    IExpr value = engine.evalQuiet(F.subst(expr, x, q));
    if (value.isZero() || isInfiniteValue(value)) {
      return true;
    }
    if (value.isNumber() && !value.isExactNumber()) {
      // the rounding of the coefficients: x - 0.6 at x = 3/5
      double scale = Math.abs(q.evalfNaN()) + 1.0;
      return Math.abs(value.evalfNaN()) < 1.0e-14 * scale;
    }
    return false;
  }

  private static boolean isInfiniteValue(IExpr value) {
    return value.isDirectedInfinity() || value.isComplexInfinity() || value.isIndeterminate();
  }

  /** The rational within <code>tolerance</code> of <code>point</code>, if its denominator is small. */
  private static @AllowNIL IExpr rationalPoint(double point, double tolerance, EvalEngine engine) {
    IExpr q = engine.evaluate(F.Rationalize(F.num(point), F.num(tolerance)));
    if (q.isInteger()) {
      return q;
    }
    if (q.isFraction() && ((IFraction) q).denominator().isLT(F.ZZ(MAX_SPLIT_DENOMINATOR))) {
      return q;
    }
    return F.NIL;
  }

  /**
   * The real parts inside <code>(lo, hi)</code> of the complex poles of a rational integrand which
   * lie within a tenth of the range from the real line, where the integrand has a narrow peak.
   */
  private static void addNearPoles(IExpr function, ISymbol x, double lo, double hi,
      Set<Double> points, EvalEngine engine) {
    if (!function.isFree(S.NIntegrate) || function.leafCount() >= 300) {
      return;
    }
    boolean numericMode = engine.isNumericMode();
    try {
      engine.setNumericMode(false);
      IExpr denominator = engine.evaluate(F.Denominator(engine.evaluate(F.Together(function))));
      if (denominator.isFree(x) || !denominator.isPolynomial(F.list(x))
          || !new VariablesSet(denominator).isSize(1)
          || engine.evaluate(F.Exponent(denominator, x)).toIntDefault() > MAX_BREAK_POINT_DEGREE) {
        return;
      }
      IAST roots = RootsFunctions.roots(denominator, true, F.list(x), engine);
      if (roots.isNIL()) {
        return;
      }
      for (IExpr root : roots) {
        IExpr value = engine.evalN(root);
        double re = value.re().evalfNaN();
        double im = value.im().evalfNaN();
        if (im != 0.0 && Math.abs(im) < 0.1 * (hi - lo) && re > lo && re < hi) {
          points.add(re);
        }
      }
    } finally {
      engine.setNumericMode(numericMode);
    }
  }

  /**
   * One piece of {@link #apfloatIntegral}, without split points inside.
   *
   * @return {@link F#NIL} if the ends or the integrand have no numerical value, or the estimates
   *         don't converge
   */
  private static @AllowNIL IExpr apfloatPiece(IExpr function, ISymbol x, IExpr min, IExpr max,
      long precision, EvalEngine engine) {
    if (isComplexEnd(min, engine) || isComplexEnd(max, engine)) {
      // the straight segment from min to max: (max - min)*f(min + t*(max - min)) over [0, 1]
      if (!isFiniteEnd(min, engine) || !isFiniteEnd(max, engine)) {
        return F.NIL;
      }
      ISymbol t = F.Dummy("t");
      IExpr delta = F.Subtract(max, min);
      IExpr segment = F.Times(F.subst(function, x, F.Plus(min, F.Times(t, delta))), delta);
      return apfloatPiece(segment, t, F.C0, F.C1, precision, engine);
    }
    if (isNarrowExactRange(min, max, engine)) {
      // exact ends far from 0 compared with their distance: the abscissas min + t*(max - min)
      // rounded to the working precision keep only its digits beyond those of the distance. The
      // integrand f(min + t) over [0, max - min] keeps them all
      ISymbol t = F.Dummy("t");
      return apfloatPiece(shiftedIntegrand(function, x, F.Plus(min, t), engine), t, F.C0,
          engine.evaluate(F.Subtract(max, min)), precision, engine);
    }
    boolean lowerSingular = isShiftableSingularEnd(function, x, min, engine);
    boolean upperSingular = isShiftableSingularEnd(function, x, max, engine);
    if (lowerSingular || upperSingular) {
      // an exact end c != 0 where the integrand is singular, like 1/7 for 1/Sqrt(x - 1/7): the
      // abscissas next to it are c + t with a rounded c, which leaves no digit of x - c. The
      // integrand f(c + t) evaluated symbolically cancels c exactly. Each half of the range is
      // integrated from its own end.
      IExpr middle = engine.evaluate(F.Times(F.C1D2, F.Plus(min, max)));
      ISymbol t = F.Dummy("t");
      IExpr left = lowerSingular
          ? apfloatPiece(shiftedIntegrand(function, x, F.Plus(min, t), engine), t, F.C0,
              engine.evaluate(F.Subtract(middle, min)), precision, engine)
          : apfloatPiece(function, x, min, middle, precision, engine);
      IExpr right = upperSingular
          ? apfloatPiece(shiftedIntegrand(function, x, F.Subtract(max, t), engine), t, F.C0,
              engine.evaluate(F.Subtract(max, middle)), precision, engine)
          : apfloatPiece(function, x, middle, max, precision, engine);
      if (left.isNIL() || right.isNIL()) {
        return F.NIL;
      }
      return engine.evaluate(F.Plus(left, right));
    }
    // a periodic integrand over an infinite range: double exponential quadrature does not converge
    final IExpr period = min.isDirectedInfinity() || max.isDirectedInfinity()
        ? periodicTailPeriod(function, x, min, max, engine)
        : F.NIL;
    final boolean oldNumericMode = engine.isNumericMode();
    final long oldPrecision = engine.getNumericPrecision();
    final int oldSignificantFigures = engine.getSignificantFigures();
    final boolean quietMode = engine.isQuietMode();
    try {
      engine.setNumericMode(true, precision + 15, oldSignificantFigures);
      int sign = 1;
      Apfloat a = apfloatEnd(min, precision + 15, engine);
      Apfloat b = apfloatEnd(max, precision + 15, engine);
      boolean aInfinite = min.isNegativeInfinity() || min.isInfinity();
      boolean bInfinite = max.isNegativeInfinity() || max.isInfinity();
      if ((a == null && !aInfinite) || (b == null && !bInfinite)) {
        return F.NIL;
      }
      if (min.isInfinity() || max.isNegativeInfinity()
          || (a != null && b != null && a.compareTo(b) > 0)) {
        // the integral from b to a
        sign = -1;
        Apfloat swap = a;
        a = b;
        b = swap;
      }
      if (a != null && b != null && a.compareTo(b) == 0) {
        return F.C0;
      }
      engine.setQuietMode(true);
      final long samplePrecision = precision + 15;
      // the largest scale of an abscissa at which the integrand lost no digits
      final long[] safeScale = {LARGE_ABSCISSA_SCALE};
      ApfloatDoubleExponential.Sampler sampler = z -> {
        // a point next to an end carries more digits than the working precision; the integrand
        // is evaluated with all of them, or 1-y cancels to 0 there
        // an exact abscissa like 0 has infinite precision
        long digits = Math.max(samplePrecision, Math.min(z.precision(), 3 * samplePrecision));
        Apcomplex value = apfloatSample(function, x, z, digits, oldSignificantFigures, engine);
        if (value == null || z.scale() <= safeScale[0]) {
          return value;
        }
        // at a large abscissa an integrand like Log(1 + 1/x^2) cancels digits of the order of
        // those of x: it is evaluated with more digits until two values agree. If the first two
        // agree, the abscissas up to this one need no check
        long extra = 2L * z.scale() + 10L;
        for (int round = 0; round < 3; round++) {
          Apcomplex finer = apfloatSample(function, x, z, digits + extra, oldSignificantFigures,
              engine);
          if (finer == null) {
            return value;
          }
          Apfloat difference = ApcomplexMath.abs(finer.subtract(value));
          Apfloat size = ApcomplexMath.abs(finer);
          value = finer;
          if (difference.signum() == 0
              || size.signum() != 0 && difference.scale() < size.scale() - precision - 5L) {
            if (round == 0 && size.signum() != 0) {
              safeScale[0] = z.scale();
            }
            break;
          }
          extra *= 2L;
        }
        return value;
      };
      Apcomplex result = null;
      if (period.isPresent()) {
        result = ApfloatPeriodicQuadrature.integrate(sampler, a, b,
            apfloatEnd(period, samplePrecision + 30, engine), precision, engine::checkTimeLimit);
        if (result == null) {
          return F.NIL;
        }
      } else {
        if (NEST_DEPTH.get()[0] > 0 && a != null && b != null) {
          result = gaussPiece(sampler, a, b, precision, engine);
        }
        if (result == null) {
          result = ApfloatDoubleExponential.integrate(sampler, a, b, precision);
        }
      }
      if (sign < 0) {
        result = result.negate();
      }
      if (result.imag().signum() == 0) {
        Apfloat real = result.real();
        // the value carries the working precision, so exact numbers combined with it later become
        // numbers of that precision and don't cut its digits to machine precision
        return real.signum() == 0 ? zeroOfPrecision(precision)
                  : ApfloatNum.valueOf(real, precision);
      }
      return F.complexNum(result);
    } catch (ApfloatDoubleExponential.Failure | RuntimeException e) {
      Errors.rethrowsInterruptException(e);
      return F.NIL;
    } finally {
      engine.setQuietMode(quietMode);
      engine.setNumericMode(oldNumericMode, oldPrecision, oldSignificantFigures);
    }
  }

  /** The nodes of the Gauss-Legendre rules for one smooth piece in a nest of integrals. */
  private static final int[] PIECE_NODES = {8, 16, 32};

  /**
   * The integral of a smooth function by a few nodes. In a nest of integrals the number of samples
   * is the product of those of all levels, and a double exponential rule needs many of them for a
   * polynomial, too.
   *
   * @return <code>null</code> if two rules don't agree to the precision, e.g. next to a singular
   *         end
   */
  private static Apcomplex gaussPiece(ApfloatDoubleExponential.Sampler sampler, Apfloat a,
      Apfloat b, long precision, EvalEngine engine) {
    final long work = precision + 10L;
    final Apfloat half = b.precision(work).subtract(a.precision(work)).divide(new Apfloat(2, work));
    final Apfloat middle = a.precision(work).add(half);
    Apcomplex previous = null;
    for (int m : PIECE_NODES) {
      engine.checkTimeLimit();
      final Apfloat[][] rule = ApfloatGaussLegendre.rule(m, work);
      Apcomplex sum = Apcomplex.ZERO;
      for (int i = 0; i < rule[0].length; i++) {
        final Apcomplex value = sampler.value(middle.add(half.multiply(rule[0][i])));
        if (value == null) {
          return null;
        }
        sum = sum.add(value.multiply(rule[1][i]));
      }
      final Apcomplex estimate = sum.multiply(half);
      if (previous != null) {
        final Apfloat change = ApcomplexMath.abs(estimate.subtract(previous));
        final Apfloat size = ApcomplexMath.abs(estimate);
        if (change.signum() == 0
            || size.signum() != 0 && change.scale() < size.scale() - precision) {
          return estimate;
        }
        if (size.signum() == 0 || change.scale() > size.scale() - Math.min(6L, precision / 3L)) {
          return null;
        }
      }
      previous = estimate;
    }
    return null;
  }

  /**
   * The period of a periodic integrand with a decaying envelope over the infinite range from
   * <code>min</code> to <code>max</code>, for {@link ApfloatPeriodicQuadrature}.
   *
   * @return {@link F#NIL} if the integrand is not periodic or the integrals over its periods far
   *         out do not decay fast enough
   */
  private static @AllowNIL IExpr periodicTailPeriod(IExpr function, ISymbol x, IExpr min,
      IExpr max, EvalEngine engine) {
    IExpr period = commonPeriodExpr(function, x, engine);
    if (period.isNIL()) {
      return F.NIL;
    }
    double p = period.evalfNaN();
    double lo = min.evalfNaN();
    double hi = max.evalfNaN();
    if (lo > hi) {
      double swap = lo;
      lo = hi;
      hi = swap;
    }
    UnaryNumerical f = createSampler(function, x, engine);
    DoubleUnaryOperator right = f::value;
    DoubleUnaryOperator left = t -> f.value(-t);
    final double eps = 1.0e-10;
    final int evaluations = 2000;
    if (hi == Double.POSITIVE_INFINITY
        && !decaysFast(right, Double.isFinite(lo) ? lo : 0.0, p, eps, eps, evaluations)) {
      return F.NIL;
    }
    if (lo == Double.NEGATIVE_INFINITY
        && !decaysFast(left, Double.isFinite(hi) ? -hi : 0.0, p, eps, eps, evaluations)) {
      return F.NIL;
    }
    return period;
  }

  /** The nodes per dimension of the first product Gauss-Legendre rule of an iterated integral. */
  private static final int ITERATED_NODES = 12;

  /** The most nodes per dimension of the product rules of a 2- and of a 3-dimensional integral. */
  private static final int[] MAX_ITERATED_NODES = {48, 24};

  /**
   * An iterated integral of 2 or 3 dimensions with finite ends in arbitrary precision: product
   * Gauss-Legendre rules of {@link #ITERATED_NODES}, twice as many, ... nodes per dimension, until
   * two of them agree to the precision. The rules converge fast for an integrand which is smooth
   * in the whole region and ends which are smooth functions of the outer variables; otherwise
   * they don't agree, and the nested rules are left to integrate.
   *
   * @param ast <code>NIntegrate(f, {x, x0, x1}, {y, y0, y1}, ..., options)</code>
   * @param argSize the position of the last iterator in <code>ast</code>
   * @param integrand the evaluated integrand
   * @return {@link F#NIL} if an end is not finite or real, a sample is no number, or the rules
   *         don't agree
   */
  private static @AllowNIL IExpr apfloatIteratedGauss(IAST ast, int argSize, IExpr integrand,
      long precision, EvalEngine engine) {
    final int dimensions = argSize - 1;
    if (dimensions < 2 || dimensions > 3) {
      return F.NIL;
    }
    final ISymbol[] variables = new ISymbol[dimensions];
    final IExpr[] lower = new IExpr[dimensions];
    final IExpr[] upper = new IExpr[dimensions];
    for (int i = 0; i < dimensions; i++) {
      IAST iterator = (IAST) ast.get(i + 2);
      variables[i] = (ISymbol) iterator.arg1();
      lower[i] = iterator.arg2();
      upper[i] = iterator.arg3();
      if (!lower[i].isFree(S.DirectedInfinity, true) || !upper[i].isFree(S.DirectedInfinity, true)) {
        return F.NIL;
      }
    }
    final boolean oldNumericMode = engine.isNumericMode();
    final long oldPrecision = engine.getNumericPrecision();
    final int oldSignificantFigures = engine.getSignificantFigures();
    final boolean quietMode = engine.isQuietMode();
    try {
      final long work = precision + 10L;
      engine.setNumericMode(true, work, oldSignificantFigures);
      engine.setQuietMode(true);
      final Apfloat goal = ApfloatMath.pow(new Apfloat(10, work), -precision);
      Apcomplex previous = null;
      for (int m = ITERATED_NODES; m <= MAX_ITERATED_NODES[dimensions - 2]; m *= 2) {
        Apfloat[][] rule = ApfloatGaussLegendre.rule(m, work);
        Apcomplex estimate = iteratedGaussSum(0, variables, lower, upper, integrand,
            new Apfloat[dimensions], rule, work, engine);
        if (estimate == null) {
          return F.NIL;
        }
        if (previous != null) {
          Apfloat size = ApcomplexMath.abs(estimate);
          Apfloat change = ApcomplexMath.abs(estimate.subtract(previous));
          if (change.signum() == 0
              || (size.signum() != 0 && change.compareTo(goal.multiply(size)) <= 0)) {
            if (estimate.imag().signum() == 0) {
              Apfloat real = estimate.real();
              return real.signum() == 0 ? zeroOfPrecision(precision)
                  : ApfloatNum.valueOf(real, precision);
            }
            // both parts with the error of the requested precision at the size of the value
            return ApcomplexNum.valueOf(estimate,
                precision - ApfloatAccuracy.log10AbsOfLeadingDigits(estimate));
          }
        }
        previous = estimate;
      }
      return F.NIL;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    } finally {
      engine.setQuietMode(quietMode);
      engine.setNumericMode(oldNumericMode, oldPrecision, oldSignificantFigures);
    }
  }

  /**
   * The Gauss-Legendre sum over the variable of <code>level</code> and the ones inside it, with the
   * values of the outer variables in <code>point</code>.
   *
   * @return <code>null</code> if an end or a sample is no number
   */
  private static Apcomplex iteratedGaussSum(int level, ISymbol[] variables, IExpr[] lower,
      IExpr[] upper, IExpr integrand, Apfloat[] point, Apfloat[][] rule, long work,
      EvalEngine engine) {
    engine.checkTimeLimit();
    IASTAppendable outer = F.ListAlloc(level);
    for (int j = 0; j < level; j++) {
      outer.append(F.Rule(variables[j], F.num(point[j])));
    }
    Apfloat a = apfloatEnd(lower[level].replaceAll(outer).orElse(lower[level]), work, engine);
    Apfloat b = apfloatEnd(upper[level].replaceAll(outer).orElse(upper[level]), work, engine);
    if (a == null || b == null) {
      return null;
    }
    final Apfloat half = b.subtract(a).divide(new Apfloat(2, work));
    final Apfloat middle = a.add(half);
    final boolean innermost = level == variables.length - 1;
    Apcomplex sum = Apcomplex.ZERO;
    for (int i = 0; i < rule[0].length; i++) {
      point[level] = middle.add(half.multiply(rule[0][i]));
      Apcomplex value;
      if (innermost) {
        IASTAppendable all = F.ListAlloc(variables.length);
        for (int j = 0; j < variables.length; j++) {
          all.append(F.Rule(variables[j], F.num(point[j])));
        }
        IExpr sample =
            engine.evalNumericFunction(integrand.replaceAll(all).orElse(integrand), false);
        value = sample.isNumber() ? ((INumber) sample).apcomplexValue() : null;
      } else {
        value = iteratedGaussSum(level + 1, variables, lower, upper, integrand, point, rule, work,
            engine);
      }
      if (value == null) {
        return null;
      }
      sum = sum.add(value.multiply(rule[1][i]));
    }
    return sum.multiply(half);
  }

  /** Abscissas of more digits before the decimal point are sampled with extra digits. */
  private static final long LARGE_ABSCISSA_SCALE = 4L;

  /** The integrand at <code>z</code> evaluated with <code>digits</code> digits, else null. */
  private static Apcomplex apfloatSample(IExpr function, ISymbol x, Apfloat z, long digits,
      int significantFigures, EvalEngine engine) {
    engine.setNumericMode(true, digits, significantFigures);
    IExpr value = engine.evalNumericFunction(
        F.subst(function, x, F.num(z.precision() > digits ? z : z.precision(digits))), false);
    if (value.isAST(S.Underflow, 1)) {
      // Exp(-x) at an abscissa far out: below every number of the working precision
      return Apcomplex.ZERO;
    }
    return value.isNumber() ? ((INumber) value).apcomplexValue() : null;
  }

  /**
   * The value of a finite end, or <code>null</code>. An inexact end with fewer digits than
   * <code>digits</code> (the result of a <code>FindRoot</code> at the same working precision) is
   * taken as exact to those digits: the quadrature needs its ends with guard digits beyond the
   * precision of the integral.
   */
  private static Apfloat apfloatEnd(IExpr end, long digits, EvalEngine engine) {
    if (end.isDirectedInfinity()) {
      return null;
    }
    IExpr value = engine.evalNumericFunction(end, false);
    if (!value.isReal()) {
      return null;
    }
    Apfloat apfloat = ((IReal) value).apfloatValue();
    return apfloat.precision() < digits ? apfloat.precision(digits) : apfloat;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    newSymbol.setAttributes(Attribute.HOLDFIRST);
    setOptions(newSymbol, defaultOptionKeys(), defaultOptionValues());
    // the General reg message has another text
    newSymbol.putMessage(IPatternMatcher.SET, "reg", F.stringx(Errors.NINTEGRATE_REG));
  }
}
