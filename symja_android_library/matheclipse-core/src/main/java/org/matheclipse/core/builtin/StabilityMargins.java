package org.matheclipse.core.builtin;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.hipparchus.analysis.polynomials.PolynomialFunction;
import org.hipparchus.complex.Complex;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.builtin.ControlSystems.NumericElement;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * The stability margins of a loop with the transfer function <code>g</code> and negative feedback:
 * {@link S#GainMargins}, {@link S#PhaseMargins} and {@link S#GainPhaseMargins}.
 *
 * <p>
 * A gain margin is <code>{w, 1/Abs(g)}</code> at a frequency <code>w &gt;= 0</code> where
 * <code>g</code> is negative, a phase margin <code>{w, Arg(-g)}</code> at one where
 * <code>Abs(g) == 1</code>.
 *
 * <p>
 * On the imaginary axis <code>s = I*w</code> the real part of <code>n(s)*n2(-s)</code> for
 * polynomials with real coefficients is a polynomial in <code>x = w^2</code>, and so is the imaginary
 * part divided by <code>w</code>. On the unit circle <code>z = E^(I*w*T)</code> both are polynomials
 * in <code>x = Cos(w*T)</code>, the imaginary part after the division by <code>Sin(w*T)</code>. The
 * frequencies follow from the roots of these polynomials.
 */
final class StabilityMargins {

  static void initialize() {
    S.GainMargins.setEvaluator(new Margins(true, false));
    S.PhaseMargins.setEvaluator(new Margins(false, true));
    S.GainPhaseMargins.setEvaluator(new Margins(true, true));
  }

  private static final class Margins extends AbstractFunctionEvaluator {
    private final boolean isGain;
    private final boolean isPhase;

    Margins(boolean isGain, boolean isPhase) {
      this.isGain = isGain;
      this.isPhase = isPhase;
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr sys = ast.arg1();
      IExpr period = S.None;
      boolean isNegative = true;
      ISymbol solver = null;
      for (int i = 2; i < ast.size(); i++) {
        IExpr option = ast.get(i);
        if (!option.isRuleAST()) {
          return F.NIL;
        }
        String name = option.first().toString();
        IExpr value = option.second();
        if (name.equals("SamplingPeriod")) {
          period = value;
        } else if (name.equalsIgnoreCase("FeedbackType")) {
          isNegative = !value.toString().equals("Positive");
        } else if (name.equals("Method")) {
          String method = (value.isList() && value.argSize() > 0 ? value.first() : value).toString();
          solver = method.equals("Solve") ? S.Solve : method.equals("NSolve") ? S.NSolve : null;
        } else {
          return Errors.printMessage(ast.topHead(), "optx", F.List(option.first(), ast), engine);
        }
      }
      sys = transferFunction(sys, period, engine);
      ControlSystems.Element element = ControlSystems.Element.of(sys, engine);
      if (element == null) {
        return Errors.printMessage(ast.topHead(), "error",
            F.List(F.stringx("not a model with one input and one output: " + ast.arg1())), engine);
      }
      IExpr[] margins = element.delay.isZero() ? margins(element, isNegative, solver, engine)
          : delayed(sys, isNegative, engine);
      if (margins == null) {
        return F.NIL;
      }
      return isGain && isPhase ? F.List(margins[0], margins[1]) : isGain ? margins[0] : margins[1];
    }

    /** The model as a <code>TransferFunctionModel</code>; an expression has one variable. */
    private static IExpr transferFunction(IExpr sys, IExpr period, EvalEngine engine) {
      if (sys.isAST(S.TransferFunctionModel)) {
        return sys;
      }
      if (sys.isAST(S.StateSpaceModel)) {
        return engine.evaluate(F.unaryAST1(S.TransferFunctionModel, sys));
      }
      IExpr variables = engine.evaluate(F.Variables(sys));
      IASTAppendable model = F.ast(S.TransferFunctionModel);
      model.append(sys);
      model.append(variables.isList1() ? variables.first() : F.Dummy("s"));
      if (!period.equals(S.None)) {
        model.append(F.Rule(S.SamplingPeriod, period));
      }
      return engine.evaluate(model);
    }

    /**
     * The polynomials <code>{re, im}</code> in <code>x</code> of <code>p*Conjugate(q)</code> on the
     * imaginary axis or the unit circle.
     */
    private static IExpr[] product(IAST p, IAST q, boolean isDiscrete, IExpr x, EvalEngine engine) {
      IASTAppendable re = F.PlusAlloc(16);
      IASTAppendable im = F.PlusAlloc(16);
      for (int i = 0; i < p.argSize(); i++) {
        for (int j = 0; j < q.argSize(); j++) {
          IExpr c = F.Times(p.get(i + 1), q.get(j + 1));
          if (isDiscrete) {
            // z^i * z^(-j) == Cos((i-j)*t) + I*Sin((i-j)*t)
            int k = i - j;
            re.append(F.Times(c, F.ChebyshevT(F.ZZ(Math.abs(k)), x)));
            if (k != 0) {
              im.append(F.Times(F.ZZ(Integer.signum(k)), c,
                  F.ChebyshevU(F.ZZ(Math.abs(k) - 1), x)));
            }
          } else {
            // (I*w)^i * (-I*w)^j == I^(i-j) * w^(i+j)
            int phase = Math.floorMod(i - j, 4);
            IExpr sign = phase < 2 ? F.C1 : F.CN1;
            if (phase % 2 == 0) {
              re.append(F.Times(sign, c, F.Power(x, F.ZZ((i + j) / 2))));
            } else {
              im.append(F.Times(sign, c, F.Power(x, F.ZZ((i + j - 1) / 2))));
            }
          }
        }
      }
      return new IExpr[] {engine.evaluate(F.Expand(re)), engine.evaluate(F.Expand(im))};
    }

    /** The gain margins and the phase margins of a model without a delay. */
    private IExpr[] margins(ControlSystems.Element element, boolean isNegative, ISymbol solver,
        EvalEngine engine) {
      IExpr numerator = isNegative ? element.num : engine.evaluate(F.Negate(element.num));
      IExpr num = engine.evaluate(F.CoefficientList(numerator, element.var));
      IExpr den = engine.evaluate(F.CoefficientList(element.den, element.var));
      if (!num.isList() || !den.isList()) {
        return null;
      }
      if (num.argSize() == 0) {
        return new IExpr[] {F.CEmptyList, F.CEmptyList};
      }
      for (IExpr list : new IExpr[] {num, den}) {
        if (!((IAST) list).forAll(c -> c.isNumericFunction(true))
            || !((IAST) list).forAll(c -> engine.evalN(c).isReal())) {
          return null;
        }
      }
      boolean isDiscrete = !element.period.equals(S.None);
      if (solver == null) {
        solver = numerator.has(e -> e.isInexactNumber(), true)
            || element.den.has(e -> e.isInexactNumber(), true) ? S.NSolve : S.Solve;
      }
      ISymbol x = F.Dummy("x");
      IExpr[] g = product((IAST) num, (IAST) den, isDiscrete, x, engine);
      IExpr numSquare = product((IAST) num, (IAST) num, isDiscrete, x, engine)[0];
      IExpr denSquare = product((IAST) den, (IAST) den, isDiscrete, x, engine)[0];
      IExpr[] result = {F.CEmptyList, F.CEmptyList};
      if (isGain) {
        List<IExpr> values = roots(g[1], x, isDiscrete, solver, engine);
        if (values == null) {
          return null;
        }
        // the frequencies at which the imaginary part vanishes besides these roots
        boolean isExact = solver == S.Solve;
        values.add(isDiscrete ? isExact ? F.C1 : F.CD1 : isExact ? F.C0 : F.CD0);
        if (isDiscrete) {
          values.add(isExact ? F.CN1 : F.CND1);
        }
        IASTAppendable gains = F.ListAlloc();
        for (IExpr value : sorted(values, isDiscrete, engine)) {
          IExpr re = at(g[0], x, value, engine);
          IExpr square = at(denSquare, x, value, engine);
          if (number(re, engine) < 0 && !isZero(re, g[0], x, value, engine)
              && !isZero(square, denSquare, x, value, engine)) {
            gains.append(F.List(frequency(value, element, isDiscrete, engine),
                engine.evaluate(F.Simplify(F.Divide(F.Negate(square), re)))));
          }
        }
        result[0] = gains;
      }
      if (isPhase) {
        List<IExpr> values =
            roots(engine.evaluate(F.Expand(F.Subtract(numSquare, denSquare))), x, isDiscrete,
                solver, engine);
        if (values == null) {
          return null;
        }
        IASTAppendable phases = F.ListAlloc();
        for (IExpr value : sorted(values, isDiscrete, engine)) {
          if (isZero(at(denSquare, x, value, engine), denSquare, x, value, engine)) {
            continue;
          }
          IExpr root = isDiscrete ? F.Sqrt(F.Subtract(F.C1, F.Sqr(value))) : F.Sqrt(value);
          IExpr re = engine.evaluate(F.Negate(at(g[0], x, value, engine)));
          IExpr im =
              engine.evaluate(F.Simplify(F.Times(F.CN1, root, at(g[1], x, value, engine))));
          phases.append(F.List(frequency(value, element, isDiscrete, engine),
              engine.evaluate(F.ArcTan(re, im))));
        }
        result[1] = phases;
      }
      return result;
    }

    private static IExpr at(IExpr polynomial, IExpr x, IExpr value, EvalEngine engine) {
      return engine.evaluate(F.Simplify(F.subst(polynomial, x, value)));
    }

    private static double number(IExpr value, EvalEngine engine) {
      return engine.evalN(value).evalfNaN();
    }

    /**
     * Whether the value of a polynomial at <code>x == at</code> is zero up to the rounding errors of
     * its terms.
     */
    private static boolean isZero(IExpr value, IExpr polynomial, IExpr x, IExpr at,
        EvalEngine engine) {
      if (value.isZero()) {
        return true;
      }
      IExpr coefficients = engine.evaluate(F.CoefficientList(polynomial, x));
      double size = Math.abs(number(at, engine));
      double scale = 0.0;
      double power = 1.0;
      for (IExpr c : (IAST) coefficients) {
        scale += Math.abs(number(c, engine)) * power;
        power *= size;
      }
      return Math.abs(number(value, engine)) <= 1.0e-13 * scale
          && (value.isInexactNumber() || engine.evaluateNIL(F.PossibleZeroQ(value)).isTrue());
    }

    private static IExpr frequency(IExpr value, ControlSystems.Element element, boolean isDiscrete,
        EvalEngine engine) {
      return engine.evaluate(
          isDiscrete ? F.Divide(F.ArcCos(value), element.period) : F.Sqrt(value));
    }

    /**
     * The different real roots which belong to a frequency: positive ones, or those between -1 and 1
     * for a discrete-time model.
     *
     * @return no roots if the polynomial vanishes, <code>null</code> if they can't be found
     */
    private static List<IExpr> roots(IExpr polynomial, IExpr x, boolean isDiscrete, ISymbol solver,
        EvalEngine engine) {
      List<IExpr> result = new ArrayList<>();
      if (polynomial.isFree(x)) {
        return result;
      }
      IExpr solutions = engine.evaluate(
          F.ternaryAST3(solver, F.Equal(polynomial, F.C0), x, S.Reals));
      if (!solutions.isListOfLists() && !solutions.isEmptyList()) {
        return null;
      }
      for (IExpr rules : (IAST) solutions) {
        if (!rules.isList1() || !rules.first().isRuleAST()) {
          return null;
        }
        IExpr root = rules.first().second();
        double value = number(root, engine);
        boolean isNew = result.stream()
            .noneMatch(r -> r.equals(root) || r.isInexactNumber() && r.evalf() == value);
        if (isNew && (isDiscrete ? Math.abs(value) < 1.0 : value > 0.0)) {
          result.add(root);
        }
      }
      return result;
    }

    private static List<IExpr> sorted(List<IExpr> values, boolean isDiscrete, EvalEngine engine) {
      List<IExpr> result = new ArrayList<>(values);
      // the frequency falls with its cosine
      result.sort(java.util.Comparator
          .comparingDouble(v -> isDiscrete ? -number(v, engine) : number(v, engine)));
      return result;
    }

    /**
     * The margins with a delay, in machine numbers. The delay leaves the frequencies with
     * <code>Abs(g) == 1</code> unchanged. The phase falls without bound, so <code>g</code> is
     * negative at infinitely many frequencies. The result has those up to the smallest margin after
     * the last frequency with <code>Abs(g) == 1</code>.
     *
     * @return <code>null</code> if they can't be found
     */
    private IExpr[] delayed(IExpr sys, boolean isNegative, EvalEngine engine) {
      List<NumericElement> elements = new ArrayList<>();
      if (!ControlSystems.addElements(sys, elements, engine) || elements.size() != 1) {
        return null;
      }
      NumericElement element = elements.get(0);
      if (element.period > 0 || !(element.tau > 0)) {
        return null;
      }
      ControlSystems.Element exact = ControlSystems.Element.of(sys, engine);
      IExpr[] undelayed = new Margins(false, true).margins(exact, isNegative, S.NSolve, engine);
      if (undelayed == null) {
        return null;
      }
      double last = 0.0;
      IASTAppendable phases = F.ListAlloc();
      for (IExpr margin : (IAST) undelayed[1]) {
        double omega = number(margin.first(), engine);
        last = Math.max(last, omega);
        Complex value = value(element, omega, isNegative).negate();
        phases.append(F.List(F.num(omega), F.num(value.getArgument())));
      }
      IASTAppendable gains = F.ListAlloc();
      if (isGain) {
        Complex start = value(element, 0.0, isNegative);
        if (start.getReal() < 0 && start.isFinite()) {
          gains.append(F.List(F.CD0, F.num(1 / start.norm())));
        }
        if (!appendCrossings(gains, element, last, isNegative, engine)) {
          Errors.printMessage(isPhase ? S.GainPhaseMargins : S.GainMargins, "error",
              F.List(F.stringx("the search for the gain margins needs too many steps")), engine);
          return null;
        }
      }
      return new IExpr[] {gains, phases};
    }

    /**
     * Append the margins at the positive frequencies where <code>g</code> is negative.
     *
     * @param last the last frequency with <code>Abs(g) == 1</code>
     * @return <code>false</code> if the search is too long
     */
    private static boolean appendCrossings(IASTAppendable gains, NumericElement element,
        double last, boolean isNegative, EvalEngine engine) {
      List<Complex> roots = new ArrayList<>();
      double lowest = 1.0 / element.tau;
      for (double[] p : new double[][] {element.num, element.den}) {
        for (Complex root : roots(p)) {
          if (root.norm() > 0) {
            lowest = Math.min(lowest, root.norm());
          }
          // at a root on the imaginary axis the phase jumps, but doesn't change beside it
          if (Math.abs(root.getReal()) > 1.0e-9 * root.norm()) {
            roots.add(root);
          }
        }
      }
      double[] extrema = extrema(element);
      double omega = lowest * 1.0e-5;
      Complex left = value(element, omega, isNegative);
      double largest = 0.0;
      int end = 0;
      final int limit = 1_000_000;
      for (int k = 0; k < limit; k++) {
        if (k % 1000 == 0) {
          engine.checkTimeLimit();
        }
        // between two neighbours the phase changes by much less than a half turn
        double rate = element.tau;
        for (Complex root : roots) {
          rate += 1 / Math.hypot(omega - root.getImaginary(), root.getReal());
        }
        double next = omega + 0.1 / rate;
        Complex right = value(element, next, isNegative);
        if (left.getImaginary() * right.getImaginary() <= 0.0 && left.getReal() < 0
            && right.getReal() < 0) {
          double root = crossing(element, omega, next, isNegative);
          Complex g = value(element, root, isNegative);
          // the imaginary part changes its sign at a pole or zero on the axis too
          if (g.getReal() < 0 && Math.abs(g.getImaginary()) <= 1.0e-6 * g.norm()) {
            gains.append(F.List(F.num(root), F.num(1 / g.norm())));
            if (root > last) {
              if (g.norm() > largest * (1 + 1.0e-9)) {
                largest = g.norm();
                end = gains.size();
              }
              if (!(largestBehind(element, extrema, root) > largest * (1 + 1.0e-9))) {
                // the later margins are larger
                while (gains.size() > end) {
                  gains.remove(gains.argSize());
                }
                return true;
              }
            }
          }
        }
        omega = next;
        left = right;
      }
      return false;
    }

    /**
     * The largest <code>Abs(g)</code> at the extrema behind a frequency. A magnitude which grows
     * without an end behind the last one has no smallest margin and isn't followed.
     */
    private static double largestBehind(NumericElement element, double[] extrema, double omega) {
      double result = 0.0;
      for (double w : extrema) {
        if (w > omega) {
          result = Math.max(result, element.at(w).norm());
        }
      }
      return result;
    }

    /** Frequencies among which are the ones where <code>Abs(g)</code> has an extremum. */
    private static double[] extrema(NumericElement element) {
      PolynomialFunction n = square(element.num);
      PolynomialFunction d = square(element.den);
      double[] p = n.polynomialDerivative().multiply(d)
          .subtract(n.multiply(d.polynomialDerivative())).getCoefficients();
      return Arrays.stream(roots(p)).filter(x -> x.getReal() > 0)
          .mapToDouble(x -> Math.sqrt(x.getReal())).toArray();
    }

    /** <code>Abs(p(I*w))^2</code> as a polynomial in <code>w^2</code>. */
    private static PolynomialFunction square(double[] p) {
      double[] even = new double[p.length / 2 + 1];
      double[] odd = new double[p.length / 2 + 2];
      for (int i = 0; i < p.length; i++) {
        double c = i % 4 < 2 ? p[i] : -p[i];
        if (i % 2 == 0) {
          even[i / 2] = c;
        } else {
          odd[i / 2] = c;
        }
      }
      PolynomialFunction e = new PolynomialFunction(even);
      PolynomialFunction o = new PolynomialFunction(odd);
      return e.multiply(e)
          .add(o.multiply(o).multiply(new PolynomialFunction(new double[] {0.0, 1.0})));
    }

    /** The complex roots of a polynomial, none if they can't be found. */
    private static Complex[] roots(double[] p) {
      int size = p.length;
      while (size > 0 && p[size - 1] == 0.0) {
        size--;
      }
      Complex[] result =
          size < 2 ? null : RootsFunctions.allComplexRootsLaguerre(Arrays.copyOf(p, size));
      return result == null ? new Complex[0] : result;
    }

    private static Complex value(NumericElement element, double omega, boolean isNegative) {
      Complex value = element.at(omega);
      return isNegative ? value : value.negate();
    }

    /** The frequency at which the imaginary part changes its sign. */
    private static double crossing(NumericElement element, double a, double b,
        boolean isNegative) {
      double sign = value(element, a, isNegative).getImaginary();
      for (int i = 0; i < 200 && a < b; i++) {
        double middle = (a + b) / 2;
        if (middle == a || middle == b) {
          break;
        }
        if (value(element, middle, isNegative).getImaginary() * sign > 0) {
          a = middle;
        } else {
          b = middle;
        }
      }
      return b;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(ISymbol.LISTABLE);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_4;
    }
  }

  private StabilityMargins() {}
}
