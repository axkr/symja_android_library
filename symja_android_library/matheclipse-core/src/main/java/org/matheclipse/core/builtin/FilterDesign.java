package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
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

  private FilterDesign() {}

  /**
   * <code>ButterworthFilterModel(spec)</code> and <code>ButterworthFilterModel(spec, s)</code> - the
   * Butterworth filter as a <code>TransferFunctionModel</code>. <code>spec</code> is the order
   * <code>n</code> (a lowpass with unit cutoff, in machine numbers), <code>{n, wc}</code>,
   * <code>{"Lowpass" | "Highpass", n, wc}</code> or
   * <code>{"Bandpass" | "Bandstop", n, {w1, w2}}</code>. Instead of an order, the band edges and the
   * attenuations in decibels may be given in the order of the frequencies:
   * <code>{"Lowpass", {wp, ws}, {ap, as}}</code>, <code>{"Highpass", {ws, wp}, {as, ap}}</code>,
   * <code>{"Bandpass", {ws1, wp1, wp2, ws2}, {as, ap}}</code> and
   * <code>{"Bandstop", {wp1, ws1, ws2, wp2}, {ap, as}}</code>. The order is then the least one which
   * meets them.
   *
   * <p>
   * With the negated poles <code>u(k)</code> of the normalized filter on the unit circle, the lowpass
   * is <code>wc^n/Product(s + wc u(k))</code>, the highpass <code>s^n/Product(s + wc/u(k))</code>, the
   * bandpass <code>(b s)^n/Product(s^2 + b u(k) s + w0^2)</code> and the bandstop
   * <code>(s^2 + w0^2)^n/Product(s^2 + (b/u(k)) s + w0^2)</code>, where <code>b = w2 - w1</code> and
   * <code>w0^2 = w1 w2</code>.
   */
  public static final class ButterworthFilterModel extends AbstractFunctionEvaluator {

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

    private static @AllowNIL IExpr invalidSpecification(IExpr spec, EvalEngine engine) {
      // `1` is not a valid filter specification.
      return Errors.printMessage(S.ButterworthFilterModel, "spec", F.list(spec), engine);
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr s = ast.isAST2() ? ast.arg2() : S.s;
      if (!s.isVariable()) {
        return F.NIL;
      }
      IExpr spec = ast.arg1();
      if (spec.isList3() && spec.first().isString() && spec.second().isList()) {
        spec = orderOf(spec);
        if (spec == null) {
          // `1` is not a valid filter specification.
          return Errors.printMessage(S.ButterworthFilterModel, "spec", F.list(ast.arg1()), engine);
        }
      }
      String kind = "Lowpass";
      int n;
      IExpr cutoff;
      boolean numeric;
      if (spec.isNumericFunction(true) && !spec.isList()) {
        // an order between two integers is rounded up
        n = order(spec, engine);
        cutoff = F.C1;
        numeric = true;
      } else if (spec.isList2()) {
        n = order(spec.first(), engine);
        cutoff = spec.second();
        numeric = false;
      } else if (spec.isList3() && spec.first().isString()) {
        kind = spec.first().toString();
        n = order(spec.second(), engine);
        cutoff = spec.getAt(3);
        numeric = false;
      } else {
        return invalidSpecification(spec, engine);
      }
      boolean band = kind.equals("Bandpass") || kind.equals("Bandstop");
      if (n < 1 || (cutoff.isList() ? ((IAST) cutoff).exists(x -> x.isNonPositiveResult())
          : cutoff.isNonPositiveResult())) {
        return invalidSpecification(spec, engine);
      }
      if (n > MAX_ORDER || cutoff.isList() != band || (band && !cutoff.isList2())
          || !(band || kind.equals("Lowpass") || kind.equals("Highpass"))) {
        return F.NIL;
      }
      // also for band edges or attenuations which don't enter the cutoff
      if (ast.arg1().has(x -> x.isInexactNumber(), false)) {
        numeric = true;
        cutoff = engine.evalN(cutoff);
      }
      IExpr[] u = new IExpr[n];
      for (int k = 1; k <= n; k++) {
        // u(k) = -Exp(I Pi (2 k + n - 1)/(2 n))
        IExpr pole = engine.evaluate(F.ComplexExpand(
            F.Negate(F.Exp(F.Times(F.CI, S.Pi, F.QQ(2 * k + n - 1, 2 * n))))));
        u[k - 1] = numeric ? engine.evalN(pole) : pole;
      }
      IExpr num;
      IASTAppendable den = F.TimesAlloc(n + 1);
      final IExpr nn = F.ZZ(n);
      if (band) {
        // band edges, or the width and the product of the edges in a list of its own
        final boolean edges = !cutoff.second().isList();
        IExpr b = engine.evaluate(edges ? F.Subtract(cutoff.second(), cutoff.first())
            : cutoff.first());
        IExpr w0Squared = engine.evaluate(edges ? F.Times(cutoff.first(), cutoff.second())
            : cutoff.second().first());
        IExpr sSquared = F.Sqr(s);
        boolean pass = kind.equals("Bandpass");
        num = pass ? F.Power(F.Times(b, s), nn) : F.Power(F.Plus(w0Squared, sSquared), nn);
        for (IExpr uk : u) {
          den.append(F.Plus(w0Squared, F.Times(b, pass ? uk : F.Power(uk, F.CN1), s), sSquared));
        }
      } else if (kind.equals("Highpass")) {
        num = F.Power(s, nn);
        for (IExpr uk : u) {
          den.append(F.Plus(s, F.Times(cutoff, F.Power(uk, F.CN1))));
        }
      } else {
        IExpr gain = engine.evaluate(F.Power(cutoff, nn));
        if (numeric) {
          gain = engine.evalN(gain);
        }
        num = engine.evaluate(F.Numerator(gain));
        den.append(engine.evaluate(F.Denominator(gain)));
        for (IExpr uk : u) {
          den.append(F.Plus(s, F.Times(cutoff, uk)));
        }
      }
      return F.binaryAST2(S.TransferFunctionModel,
          F.list(F.list(F.list(engine.evaluate(num))),
              F.list(F.list(engine.evaluate(den.oneIdentity1())))),
          s);
    }

    /**
     * The specification <code>{kind, n, cutoff}</code> or
     * <code>{kind, n, {width, {product of the edges}}}</code> of the least order <code>n</code> for
     * band edges and attenuations. The passband edges are met exactly, for a bandstop filter the stopband
     * edges.
     *
     * @return <code>null</code> if the specification isn't valid
     */
    private static IExpr orderOf(IExpr spec) {
      final String kind = spec.first().toString();
      final boolean band = kind.equals("Bandpass") || kind.equals("Bandstop");
      final IExpr third = ((IAST) spec).arg3();
      if (!(band || kind.equals("Lowpass") || kind.equals("Highpass"))
          || spec.second().argSize() != (band ? 4 : 2) || !third.isList2()) {
        return null;
      }
      final double[] w = new double[band ? 4 : 2];
      for (int i = 0; i < w.length; i++) {
        w[i] = spec.second().getAt(i + 1).evalfNaN();
        if (!(w[i] > (i == 0 ? 0.0 : w[i - 1]) && Double.isFinite(w[i]))) {
          return null;
        }
      }
      // the passband is at the first edge of a lowpass and a bandstop filter
      final boolean passFirst = kind.equals("Lowpass") || kind.equals("Bandstop");
      final double ap = (passFirst ? third.first() : third.second()).evalfNaN();
      final double as = (passFirst ? third.second() : third.first()).evalfNaN();
      if (!(ap > 0.0 && as > ap && Double.isFinite(as))) {
        return null;
      }
      // the squared ripples 1/|H|^2 - 1
      final double pass = Math.expm1(0.1 * ap * Math.log(10.0));
      final double stop = Math.expm1(0.1 * as * Math.log(10.0));
      // the stopband edge of the lowpass prototype with the passband edge 1
      final double edge;
      final double center = band ? w[1] * w[2] : 0.0;
      if (!band) {
        edge = w[1] / w[0];
      } else if (passFirst) {
        // both stopband edges are images of one prototype frequency, the nearer passband edge counts
        edge = Math.min(Math.abs(center / w[0] - w[0]), Math.abs(center / w[3] - w[3]))
            / (w[2] - w[1]);
      } else {
        edge = Math.min(Math.abs(w[0] - center / w[0]), Math.abs(w[3] - center / w[3]))
            / (w[2] - w[1]);
      }
      if (!(edge > 1.0)) {
        return null;
      }
      final double order = Math.log(stop / pass) / (2.0 * Math.log(edge));
      // an order which is an integer up to rounding errors isn't raised
      final int n = (int) Math.max(1.0, Math.ceil(order - 1.0e-12 * Math.max(1.0, order)));
      if (n > MAX_ORDER) {
        return null;
      }
      final IAST edges = (IAST) spec.second();
      // 1/|H|^2 - 1 at the edge which is met, to the power of 1/(2*n)
      final IExpr db = kind.equals("Bandstop") ? third.second()
          : passFirst ? third.first() : third.second();
      final IExpr ratio = F.Power(
          F.Subtract(F.Power(F.C10, F.Times(F.QQ(1, 10), db)), F.C1), F.QQ(1, 2L * n));
      if (!band) {
        return F.List(spec.first(), F.ZZ(n), passFirst ? F.Divide(edges.arg1(), ratio)
            : F.Times(edges.arg2(), ratio));
      }
      IExpr width = F.Subtract(edges.arg3(), edges.arg2());
      return F.List(spec.first(), F.ZZ(n),
          F.list(passFirst ? F.Times(width, ratio) : F.Divide(width, ratio),
              F.list(F.Times(edges.arg2(), edges.arg3()))));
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
