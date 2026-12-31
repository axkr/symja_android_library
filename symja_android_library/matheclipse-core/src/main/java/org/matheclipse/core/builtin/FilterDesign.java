package org.matheclipse.core.builtin;

import org.hipparchus.util.FastMath;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.builtin.FilterPrototype.Family;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.patternmatching.IPatternMatcher;

/** Filter models and the recurrences which run them on data. */
public final class FilterDesign {

  /** The largest order of a filter model. */
  private static final int MAX_ORDER = 64;

  /** The largest order of a Bessel filter model. */
  private static final int MAX_BESSEL_ORDER = 25;

  private FilterDesign() {}

  /**
   * The filter models <code>ButterworthFilterModel</code>, <code>Chebyshev1FilterModel</code>,
   * <code>Chebyshev2FilterModel</code>, <code>EllipticFilterModel</code> and
   * <code>BesselFilterModel</code> as a <code>TransferFunctionModel</code>.
   *
   * <p>
   * The argument <code>spec</code> is the order <code>n</code> (a lowpass with unit cutoff, in
   * machine numbers), <code>{n, wc}</code>, <code>{"Lowpass" | "Highpass", n}</code>,
   * <code>{"Lowpass" | "Highpass", n, wc}</code> or
   * <code>{"Bandpass" | "Bandstop", n, {w1, w2}}</code>, where <code>{{w, q}}</code> instead of
   * <code>{w1, w2}</code> gives the center <code>w = Sqrt(w1*w2)</code> and the quality factor
   * <code>q = w/(w2-w1)</code>. The squared gain at the cutoff frequencies is <code>1/2</code>, and
   * the ripples in the stopband of the filters with a finite attenuation there have the gain
   * <code>1 - 1/Sqrt(2)</code>.
   *
   * <p>
   * Instead of an order, the band edges and the attenuations in decibels may be given in the order
   * of the frequencies: <code>{"Lowpass", {wp, ws}, {ap, as}}</code>,
   * <code>{"Highpass", {ws, wp}, {as, ap}}</code>,
   * <code>{"Bandpass", {ws1, wp1, wp2, ws2}, {as, ap}}</code> and
   * <code>{"Bandstop", {wp1, ws1, ws2, wp2}, {ap, as}}</code>. The order is then the least one which
   * meets them. There is no such form of the Bessel filter.
   *
   * <p>
   * The models are products of a factor for every pole, see {@link FilterPrototype}; the
   * denominator of a Bessel filter is written as a polynomial.
   */
  public static final class FilterModel extends AbstractFunctionEvaluator {

    private final Family family;

    FilterModel(Family family) {
      this.family = family;
    }

    /** What is left of a specification: the kind, the order, the edges and the ripples. */
    private static final class Specification {
      String kind = "Lowpass";
      int order = -1;
      /** the cutoff frequency or the width of the band */
      IExpr cutoff = F.C1;
      /** the product of the edges of a band */
      IExpr centerSquared = F.NIL;
      /** <code>1/H^2 - 1</code> at the end of the passband */
      IExpr passRatio = F.C1;
      /** <code>1/H^2 - 1</code> in the stopband, <code>1/(1-1/Sqrt(2))^2 - 1</code> */
      IExpr stopRatio = F.Plus(F.C5, F.Times(F.C4, F.CSqrt2));
      boolean unitPassband = true;

      boolean isBand() {
        return kind.equals("Bandpass") || kind.equals("Bandstop");
      }

      boolean isKind() {
        return isBand() || kind.equals("Lowpass") || kind.equals("Highpass");
      }
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.putMessage(IPatternMatcher.SET, "spec",
          F.stringx("`1` is not a valid filter specification."));
    }

    /** The smallest integer which isn't less than the order <code>n</code>, or <code>-1</code>. */
    private static int order(IExpr n, EvalEngine engine) {
      return n.isInteger() ? n.toIntDefault(-1)
          : n.isNumericFunction(true) ? engine.evaluate(F.Ceiling(n)).toIntDefault(-1) : -1;
    }

    /**
     * <code>-1</code> for an exact specification, <code>0</code> if it contains machine numbers,
     * otherwise the least number of digits.
     */
    private static long precision(IExpr spec, EvalEngine engine) {
      if (!spec.has(x -> x.isInexactNumber(), false)) {
        return -1L;
      }
      if (spec.has(x -> x.isMachineNumber(), false)) {
        return 0L;
      }
      final double precision = engine.evaluate(F.unaryAST1(S.Precision, spec)).evalfNaN();
      return precision > 0.0 && Double.isFinite(precision) ? (long) Math.ceil(precision) : 0L;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      final IExpr s = ast.isAST2() ? ast.arg2() : S.s;
      if (!s.isVariable()) {
        return F.NIL;
      }
      final IExpr spec = ast.arg1();
      long precision = precision(spec, engine);
      Specification model = new Specification();
      if (spec.isNumericFunction(true) && !spec.isList()) {
        // an order between two integers is rounded up
        model.order = order(spec, engine);
        precision = Math.max(precision, 0L);
      } else if (spec.isList2() && !spec.first().isString()) {
        model.order = order(spec.first(), engine);
        model.cutoff = spec.second();
      } else if ((spec.isList2() || spec.isList3()) && spec.first().isString()) {
        model.kind = spec.first().toString();
        if (spec.second().isList()) {
          if (!spec.isList3() || family == Family.BESSEL || !orderOf(model, (IAST) spec, engine)) {
            return invalidSpecification(ast, engine);
          }
        } else {
          model.order = order(spec.second(), engine);
          if (spec.isList3()) {
            model.cutoff = spec.getAt(3);
          }
          if (!model.isKind() || (model.isBand() && spec.isList2())) {
            return model.order < 1 ? invalidSpecification(ast, engine) : F.NIL;
          }
        }
      }
      if (model.order < 1) {
        return invalidSpecification(ast, engine);
      }
      final IExpr cutoff = model.cutoff;
      if (model.centerSquared.isNIL()) {
        if (cutoff.isList() ? ((IAST) cutoff).exists(x -> isNonPositive(x))
            : cutoff.isNonPositiveResult()) {
          return invalidSpecification(ast, engine);
        }
        if (cutoff.isList() != model.isBand()) {
          return F.NIL;
        }
        if (cutoff.isList2()) {
          if (cutoff.first().evalfNaN() >= cutoff.second().evalfNaN()) {
            return invalidSpecification(ast, engine);
          }
          model.cutoff = F.Subtract(cutoff.second(), cutoff.first());
          model.centerSquared = F.Times(cutoff.first(), cutoff.second());
        } else if (cutoff.isList1() && cutoff.first().isList2()) {
          // the center and the quality factor
          model.cutoff = F.Divide(cutoff.first().first(), cutoff.first().second());
          model.centerSquared = F.Sqr(cutoff.first().first());
        } else if (model.isBand()) {
          return F.NIL;
        }
        model.unitPassband = true;
      }
      if (model.order > (family == Family.BESSEL ? MAX_BESSEL_ORDER : MAX_ORDER)) {
        return F.NIL;
      }
      final FilterPrototype prototype = FilterPrototype.of(family, model.order, model.passRatio,
          model.stopRatio, model.unitPassband, precision, engine);
      if (prototype == null) {
        return F.NIL;
      }
      final IExpr width = numericValue(model.cutoff, precision, engine);
      final IExpr center = model.centerSquared.isNIL() ? F.NIL
          : numericValue(model.centerSquared, precision, engine);
      return prototype.model(model.kind, width, center, s);
    }

    private static IExpr numericValue(IExpr expr, long precision, EvalEngine engine) {
      return precision < 0L ? engine.evaluate(expr)
          : precision == 0L ? engine.evalN(expr) : engine.evaluate(F.N(expr, precision));
    }

    private static boolean isNonPositive(IExpr x) {
      return x.isList() ? ((IAST) x).exists(y -> isNonPositive(y)) : x.isNonPositiveResult();
    }

    private @AllowNIL IExpr invalidSpecification(IAST ast, EvalEngine engine) {
      // `1` is not a valid filter specification.
      return Errors.printMessage(ast.topHead(), "spec", F.list(ast.arg1()), engine);
    }

    /**
     * The least order for band edges and attenuations. The passband edges are met exactly, for a
     * bandstop filter with a flat passband the stopband edges.
     *
     * @return <code>false</code> if the specification isn't valid
     */
    private boolean orderOf(Specification model, IAST spec, EvalEngine engine) {
      final String kind = model.kind;
      final boolean band = model.isBand();
      final IExpr third = spec.arg3();
      if (!model.isKind() || spec.second().argSize() != (band ? 4 : 2) || !third.isList2()) {
        return false;
      }
      final double[] w = new double[band ? 4 : 2];
      for (int i = 0; i < w.length; i++) {
        w[i] = spec.second().getAt(i + 1).evalfNaN();
        if (!(w[i] > (i == 0 ? 0.0 : w[i - 1]) && Double.isFinite(w[i]))) {
          return false;
        }
      }
      // the passband is at the first edge of a lowpass and a bandstop filter
      final boolean passFirst = kind.equals("Lowpass") || kind.equals("Bandstop");
      final IExpr passDecibel = passFirst ? third.first() : third.second();
      final IExpr stopDecibel = passFirst ? third.second() : third.first();
      final double ap = passDecibel.evalfNaN();
      final double as = stopDecibel.evalfNaN();
      if (!(ap > 0.0 && as > ap && Double.isFinite(as))) {
        return false;
      }
      // the squared ripples 1/|H|^2 - 1
      final double pass = Math.expm1(0.1 * ap * Math.log(10.0));
      final double stop = Math.expm1(0.1 * as * Math.log(10.0));
      final IAST edges = (IAST) spec.second();
      // the stopband edge of the lowpass prototype with the passband edge 1
      final IExpr edge;
      if (!band) {
        edge = F.Divide(edges.arg2(), edges.arg1());
      } else {
        // both outer edges are images of one prototype frequency, the nearer one counts
        final double center = w[1] * w[2];
        final int nearer =
            Math.abs(center / w[0] - w[0]) <= Math.abs(center / w[3] - w[3]) ? 1 : 4;
        final IExpr outer = edges.get(nearer);
        final IExpr image =
            F.Subtract(F.Divide(F.Times(edges.arg2(), edges.arg3()), outer), outer);
        edge = F.Divide(nearer == 1 ? image : F.Negate(image),
            F.Subtract(edges.arg3(), edges.arg2()));
      }
      final double selectivity = edge.evalfNaN();
      if (!(selectivity > 1.0)) {
        return false;
      }
      final double order;
      if (family == Family.BUTTERWORTH) {
        order = Math.log(stop / pass) / (2.0 * Math.log(selectivity));
      } else if (family == Family.ELLIPTIC) {
        final double m = 1.0 / (selectivity * selectivity);
        final double m1 = pass / stop;
        order = periodRatio(m, 1.0 - m) / periodRatio(m1, 1.0 - m1);
      } else {
        order = FastMath.acosh(Math.sqrt(stop / pass)) / FastMath.acosh(selectivity);
      }
      // an order which is an integer up to rounding errors isn't raised
      if (!(order <= MAX_ORDER)) {
        return false;
      }
      final int n = (int) Math.max(1.0, Math.ceil(order - 1.0e-12 * Math.max(1.0, order)));
      model.order = n;
      model.passRatio = ratio(passDecibel);
      model.stopRatio = ratio(stopDecibel);
      if (band) {
        model.cutoff = F.Subtract(edges.arg3(), edges.arg2());
        model.centerSquared = F.Times(edges.arg2(), edges.arg3());
      } else {
        model.cutoff = passFirst ? edges.arg1() : edges.arg2();
      }
      if (family == Family.BUTTERWORTH) {
        // 1/|H|^2 - 1 at the edge which is met, to the power of 1/(2*n)
        final IExpr scale = F.Power(ratio(kind.equals("Bandstop") ? stopDecibel : passDecibel),
            F.QQ(1, 2L * n));
        model.cutoff = kind.equals("Lowpass") || kind.equals("Bandpass")
            ? F.Divide(model.cutoff, scale) : F.Times(model.cutoff, scale);
      } else if (kind.equals("Bandstop")) {
        if (family == Family.CHEBYSHEV2) {
          model.unitPassband = false;
        } else {
          model.cutoff = F.Times(edge, model.cutoff);
        }
      }
      return true;
    }

    /** <code>1/|H|^2 - 1</code> for an attenuation in decibels. */
    private static IExpr ratio(IExpr decibel) {
      return F.Subtract(F.Power(F.C10, F.Times(F.QQ(1, 10), decibel)), F.C1);
    }

    /** <code>EllipticK(m)/EllipticK(1-m)</code> by the means of <code>1</code> and the moduli. */
    private static double periodRatio(double m, double complement) {
      return mean(Math.sqrt(m)) / mean(Math.sqrt(complement));
    }

    /** The arithmetic-geometric mean of <code>1</code> and <code>b</code>. */
    private static double mean(double b) {
      double a = 1.0;
      for (int i = 0; i < 64 && Math.abs(a - b) > 1.0e-15 * a; i++) {
        final double next = 0.5 * (a + b);
        b = Math.sqrt(a * b);
        a = next;
      }
      return a;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   * <code>RecurrenceFilter({alpha, beta}, x)</code> - the output <code>y</code> of the recurrence
   * <code>alpha(0) y(n) + alpha(1) y(n-1) + ... == beta(0) x(n) + beta(1) x(n-1) + ...</code>,
   * starting from zero history. <code>RecurrenceFilter({alpha, beta}, x, {y(-1), y(-2), ...})</code>
   * starts from the given outputs, and the option <code>Padding</code> gives the values
   * <code>x(-1), x(-2), ...</code> before the data; with <code>Padding -&gt; None</code> the outputs
   * which need them are left out. An array is filtered along each of its levels.
   *
   * <p>
   * <code>RecurrenceFilter(model, x)</code> - the same for a sampled
   * <code>TransferFunctionModel</code> or <code>StateSpaceModel</code> with one input and one
   * output: the coefficients are those of the denominator and numerator, by descending powers of the
   * variable.
   */
  public static final class RecurrenceFilter extends AbstractFunctionOptionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, final int argSize, final IExpr[] options,
        final EvalEngine engine, IAST originalAST) {
      IExpr data = ast.arg2();
      IExpr filter = ast.arg1();
      if (!data.isList()) {
        return F.NIL;
      }
      final SamplePadding padding = SamplePadding.of(options[0]);
      if (filter.isAST(S.StateSpaceModel)) {
        if (argSize == 2 && padding != null && isArray(data, engine)
            && (padding.isNone() || isExactZero(padding.constant()))) {
          IExpr outputs = ofStates(filter, (IAST) data, padding, engine);
          if (outputs.isPresent()) {
            return outputs;
          }
        }
        filter = engine.evaluate(F.unaryAST1(S.TransferFunctionModel, filter));
      }
      if (filter.isAST(S.TransferFunctionModel)) {
        if (ControlSystems.isDiscrete((IAST) filter)) {
          filter = ofModel(filter, engine);
          if (filter.isNIL()) {
            return F.NIL;
          }
        }
      }
      if (!filter.isList2() || !filter.first().isList() || !filter.second().isList()
          || filter.first().argSize() == 0 || filter.second().argSize() == 0
          || filter.first().first().isZero() || hasList(filter.first())
          || hasList(filter.second())) {
        // Expecting a pair of non-empty vectors, the first of them with a nonzero first element, or a
        // sampled model with one input and one output instead of `1`.
        return Errors.printMessage(S.RecurrenceFilter, "coeff", F.list(ast.arg1()), engine);
      }
      IExpr initial = argSize >= 3 ? ast.arg3() : F.CEmptyList;
      if (!initial.isList() || hasList(initial) || padding == null) {
        return F.NIL;
      }
      if (data.argSize() == 0) {
        return data;
      }
      if (!isArray(data, engine)) {
        // the elements of a level must have the same shape
        return F.NIL;
      }
      boolean machine = hasMachineNumber(filter) || hasMachineNumber(data)
          || hasMachineNumber(initial) || padding.constant().isMachineNumber();
      if (machine) {
        // one machine number makes all outputs machine numbers, also the first ones
        filter = engine.evalN(filter);
        data = engine.evalN(data);
        initial = engine.evalN(initial);
      }
      return filter((IAST) filter.first(), (IAST) filter.second(), (IAST) data, (IAST) initial,
          padding, engine);
    }

    private static boolean hasList(IExpr list) {
      return ((IAST) list).exists(x -> x.isList());
    }

    /** Whether the elements of every level of a nonempty list have the same shape. */
    private static boolean isArray(IExpr data, EvalEngine engine) {
      return data.argSize() > 0 && (!hasList(data) || engine.evalTrue(F.ArrayQ(data)));
    }

    /**
     * The filter of a sampled state-space model with one input and one output, by the steps of its
     * states along the first level of <code>data</code> and then along the levels inside. Without a
     * padding the first outputs, one for each state, are left out.
     */
    private static @AllowNIL IExpr ofStates(IExpr model, IAST data, SamplePadding padding,
        EvalEngine engine) {
      IAST outputs = ControlSystems.stateOutputs(model, F.list(data), engine);
      if (outputs.isNIL() || outputs.argSize() != 1) {
        return F.NIL;
      }
      final IAST y = (IAST) outputs.arg1();
      final int n = y.argSize();
      final int first = padding.isNone() ? Math.min(n, ControlSystems.stateCount(model)) : 0;
      IASTAppendable result = F.ListAlloc(n - first);
      for (int i = first + 1; i <= n; i++) {
        result.append(
            y.get(i).isList() ? ofStates(model, (IAST) y.get(i), padding, engine) : y.get(i));
      }
      return result;
    }

    private static boolean hasMachineNumber(IExpr expr) {
      return expr.has(x -> x.isMachineNumber(), false);
    }

    /** The filter along the first level of <code>data</code> and then along the levels inside. */
    private static IAST filter(IAST alpha, IAST beta, IAST data, IAST initial,
        SamplePadding padding, EvalEngine engine) {
      final int n = data.argSize();
      final int first = padding.isNone() ? beta.argSize() - 1 : 0;
      IExpr[] y = new IExpr[n];
      for (int i = 0; i < n; i++) {
        engine.checkTimeLimit();
        IASTAppendable sum = F.PlusAlloc(alpha.argSize() + beta.argSize());
        for (int j = 0; j < beta.argSize(); j++) {
          IExpr x = i >= j || !padding.isNone() ? padding.value(data, i - j) : F.C0;
          if (!isExactZero(x)) {
            sum.append(F.Times(beta.get(j + 1), x));
          }
        }
        for (int k = 1; k < alpha.argSize(); k++) {
          IExpr previous = k <= i ? y[i - k] //
              : k - i <= initial.argSize() ? initial.get(k - i) : F.C0;
          if (!isExactZero(previous)) {
            sum.append(F.Times(F.CN1, alpha.get(k + 1), previous));
          }
        }
        // the zero of a list element is the zero array of its shape
        IExpr total = sum.isEmpty() ? F.Times(F.C0, data.get(i + 1)) : sum.oneIdentity0();
        y[i] = engine.evaluate(F.Divide(total, alpha.first()));
        if (data.get(i + 1).isList() && !y[i].isList()) {
          y[i] = engine.evaluate(F.Plus(y[i], F.Times(F.C0, data.get(i + 1))));
        }
      }
      return F.mapRange(Math.min(first, n), n, i -> y[i].isList()
          ? filter(alpha, beta, (IAST) y[i], initial, padding, engine) : y[i]);
    }

    private static boolean isExactZero(IExpr expr) {
      return expr.isInteger() && expr.isZero();
    }

    /** The coefficients <code>{alpha, beta}</code> of a sampled model. */
    static @AllowNIL IExpr ofModel(IExpr model, EvalEngine engine) {
      IExpr[] element = ControlSystems.singleElement(model, engine);
      if (element == null) {
        return F.NIL;
      }
      return coefficients(element[0], element[1], element[2], engine);
    }

    /**
     * The coefficients <code>{alpha, beta}</code> of <code>numerator/denominator</code>, a rational
     * function of <code>z</code>.
     */
    static @AllowNIL IExpr coefficients(IExpr num, IExpr den, IExpr z, EvalEngine engine) {
      IExpr numerator = engine.evaluate(F.CoefficientList(F.Expand(num), z));
      IExpr denominator = engine.evaluate(F.CoefficientList(F.Expand(den), z));
      if (!numerator.isList() || !denominator.isList()
          || numerator.argSize() > denominator.argSize()) {
        return F.NIL;
      }
      int order = denominator.argSize();
      IAST alpha = F.mapRange(0, order, i -> denominator.getAt(order - i));
      int shift = order - numerator.argSize();
      IAST beta = F.mapRange(0, order, i -> i < shift ? F.C0 : numerator.getAt(order - i));
      return F.list(alpha, beta);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, S.Padding, F.C0);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }
}
