package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.numerics.linalg.SpectralDeconvolution;
import org.matheclipse.core.patternmatching.IPatternMatcher;

/**
 * The continuous wavelet families, the continuous wavelet transform, its inverse and the object
 * <code>ContinuousWaveletData({{oct, voc} -> coefficients, ...}, wave, {"Voices" -> v,
 * "WaveletScale" -> a, "DataMean" -> m, "SampleRate" -> r}, {n})</code>.
 *
 * <p>
 * The scales are <code>s == a*2^(oct-1+voc/v)</code>, where <code>1/a</code> is the Fourier period
 * of the wavelet. The coefficients are computed periodically in the Fourier domain: the transform
 * of the data is multiplied by <code>Sqrt(2*Pi*s)</code> times the conjugate of the Fourier
 * transform of the wavelet at <code>s*w</code>. The wavelets of Morlet, Gabor and Paul keep the
 * positive frequencies only.
 */
public final class ContinuousWavelets {

  /** The largest number of coefficients of a transform. */
  private static final long MAX_COEFFICIENTS = 2_000_000L;

  /** A family of continuous wavelets with its parameter. */
  static final class Family {
    private enum Type {
      MEXICAN_HAT, MORLET, PAUL, DGAUSSIAN, GABOR
    }

    private static final double MORLET_FREQUENCY = Math.PI * Math.sqrt(2.0 / Math.log(2.0));

    private final Type type;
    /** the width, the order or the frequency */
    private final IExpr parameter;

    private Family(Type type, IExpr parameter) {
      this.type = type;
      this.parameter = parameter;
    }

    /**
     * <code>MexicanHatWavelet(sigma)</code>, <code>MorletWavelet()</code>,
     * <code>PaulWavelet(n)</code>, <code>DGaussianWavelet(n)</code> or
     * <code>GaborWavelet(omega)</code>.
     *
     * @return <code>null</code> if <code>wave</code> is no continuous wavelet
     */
    static Family of(IExpr wave) {
      if (!wave.isAST() || wave.argSize() > 1) {
        return null;
      }
      IExpr argument = wave.argSize() == 1 ? wave.first() : null;
      if (wave.isAST(S.MorletWavelet)) {
        return argument == null ? new Family(Type.MORLET, F.C0) : null;
      }
      if (wave.isAST(S.MexicanHatWavelet)) {
        IExpr sigma = argument == null ? F.C1 : argument;
        return sigma.isNegativeResult() || sigma.isZero() ? null
            : new Family(Type.MEXICAN_HAT, sigma);
      }
      if (wave.isAST(S.GaborWavelet)) {
        return new Family(Type.GABOR, argument == null ? F.ZZ(6) : argument);
      }
      boolean paul = wave.isAST(S.PaulWavelet);
      if (!paul && !wave.isAST(S.DGaussianWavelet)) {
        return null;
      }
      int order = argument == null ? (paul ? 4 : 2) : argument.toIntDefault();
      return order >= 1 && order <= 30
          ? new Family(paul ? Type.PAUL : Type.DGAUSSIAN, F.ZZ(order))
          : null;
    }

    boolean isComplex() {
      return type == Type.PAUL || type == Type.GABOR;
    }

    /** Whether the coefficients of a transform are complex numbers. */
    boolean hasComplexCoefficients() {
      return type == Type.MORLET || isComplex();
    }

    /**
     * Whether the coefficients of a transform of data of length <code>n</code> are complex numbers:
     * also for a derivative of odd order at even lengths, whose weight at half the sample rate is
     * imaginary.
     */
    boolean hasComplexCoefficients(int n) {
      return hasComplexCoefficients()
          || (type == Type.DGAUSSIAN && n % 2 == 0 && parameter.toIntDefault() % 2 == 1);
    }

    /** The parameter as a machine number, or <code>NaN</code>. */
    private double value(EvalEngine engine) {
      return parameter.isNumericFunction() ? machine(engine.evalN(parameter)) : Double.NaN;
    }

    /**
     * The real and the imaginary part of the weight of the angular frequency <code>w</code> at the
     * scale <code>s</code>: <code>Sqrt(2*Pi*s)</code> times the conjugate of the Fourier transform
     * of the wavelet at <code>s*w</code>.
     *
     * @param p the machine value of the parameter
     */
    private double[] weight(double p, double s, double w) {
      double norm = Math.sqrt(2.0 * Math.PI * s);
      double x = s * w;
      switch (type) {
        case MORLET:
        case GABOR: {
          double centre = type == Type.MORLET ? MORLET_FREQUENCY : p;
          double d = x - centre;
          return new double[] {
              w > 0.0 ? norm * Math.pow(Math.PI, -0.25) * Math.exp(-d * d / 2.0) : 0.0, 0.0};
        }
        case PAUL: {
          int m = (int) p;
          if (!(w > 0.0)) {
            return new double[2];
          }
          // 2^m/Sqrt(m*(2*m-1)!)*x^m*Exp(-x)
          double logarithm = m * Math.log(2.0 * x) - x;
          for (int k = 1; k < 2 * m; k++) {
            logarithm -= Math.log(k) / 2.0;
          }
          return new double[] {norm * Math.exp(logarithm) / Math.sqrt(m), 0.0};
        }
        default: {
          // the Gauss function and its derivatives
          int m = type == Type.MEXICAN_HAT ? 2 : (int) p;
          double width = type == Type.MEXICAN_HAT ? p : 1.0;
          double y = width * x;
          double gamma = Math.sqrt(Math.PI);
          for (int k = 1; k <= m; k++) {
            gamma *= k - 0.5;
          }
          double value = norm * Math.sqrt(width) * Math.pow(y, m) * Math.exp(-y * y / 2.0)
              / Math.sqrt(gamma);
          // -(-I)^m
          switch (m % 4) {
            case 0:
              return new double[] {-value, 0.0};
            case 1:
              return new double[] {0.0, value};
            case 2:
              return new double[] {value, 0.0};
            default:
              return new double[] {0.0, -value};
          }
        }
      }
    }

    /** The period of the sine wave which fits the wavelet of scale 1 best. */
    private double fourierPeriod(double p) {
      switch (type) {
        case MORLET:
        case GABOR: {
          double centre = type == Type.MORLET ? MORLET_FREQUENCY : p;
          return 4.0 * Math.PI / (centre + Math.sqrt(2.0 + centre * centre));
        }
        case PAUL:
          return 4.0 * Math.PI / (2.0 * p + 1.0);
        case MEXICAN_HAT:
          return 2.0 * Math.PI * p / Math.sqrt(2.5);
        default:
          return 2.0 * Math.PI / Math.sqrt(p + 0.5);
      }
    }

    /**
     * The weights of the frequencies of a transform of length <code>n</code> with the exponent
     * <code>Exp(-2*Pi*I*j*k/n)</code>.
     */
    private double[][] weights(double p, double s, int n) {
      double[][] result = new double[2][n];
      for (int j = 0; j < n; j++) {
        // the opposite frequency; the one of half the sample rate counts as positive
        int k = j == 0 ? 0 : n - j;
        double w = 2.0 * Math.PI * (2 * k <= n ? k : k - n) / n;
        double[] value = weight(p, s, w);
        result[0][j] = value[0];
        result[1][j] = value[1];
      }
      return result;
    }

    /** The formula of the wavelet at <code>x</code>. */
    IExpr psiExpr(IExpr x) {
      IExpr gauss = F.Exp(F.Times(F.CN1D2, F.Sqr(x)));
      IExpr pi4 = F.Power(S.Pi, F.QQ(-1, 4));
      switch (type) {
        case MEXICAN_HAT: {
          IExpr r = F.Sqr(F.Divide(x, parameter));
          return F.Times(F.C2, F.Power(F.Times(F.C3, parameter), F.CN1D2), pi4,
              F.Subtract(F.C1, r), F.Exp(F.Times(F.CN1D2, r)));
        }
        case MORLET: {
          IExpr frequency = F.Times(S.Pi, F.Sqrt(F.Divide(F.C2, F.Log(F.C2))));
          return F.Times(pi4, gauss, F.Cos(F.Times(frequency, x)));
        }
        case GABOR:
          return F.Times(pi4, F.Exp(F.Times(F.CI, parameter, x)), gauss);
        case PAUL: {
          int m = parameter.toIntDefault();
          return F.Times(F.Power(F.C2, F.ZZ(m)), F.Power(F.CI, F.ZZ(m)), F.Factorial(F.ZZ(m)),
              F.Power(F.Times(S.Pi, F.Factorial(F.ZZ(2L * m))), F.CN1D2),
              F.Power(F.Subtract(F.C1, F.Times(F.CI, x)), F.ZZ(-m - 1)));
        }
        default: {
          // minus the Hermite polynomial He_n times the Gauss function, with the norm 1
          int n = parameter.toIntDefault();
          long[] he = hermite(n);
          IASTAppendable polynomial = F.PlusAlloc(n + 1);
          for (int k = 0; k <= n; k++) {
            if (he[k] != 0L) {
              polynomial.append(F.Times(F.ZZ(he[k]), F.Power(x, F.ZZ(k))));
            }
          }
          return F.Times(F.CN1, F.Power(F.Gamma(F.QQ(2L * n + 1L, 2L)), F.CN1D2),
              polynomial.oneIdentity0(), gauss);
        }
      }
    }

    /**
     * The real and the imaginary part of the wavelet as a function of a machine number.
     *
     * @return <code>null</code> if the parameter is no machine number
     */
    java.util.function.DoubleFunction<double[]> numeric(EvalEngine engine) {
      double p = value(engine);
      if (Double.isNaN(p) || (type == Type.MEXICAN_HAT && !(p > 0.0))) {
        return null;
      }
      double pi4 = Math.pow(Math.PI, -0.25);
      switch (type) {
        case MEXICAN_HAT: {
          double c = 2.0 * pi4 / Math.sqrt(3.0 * p);
          return t -> {
            double r = (t / p) * (t / p);
            return new double[] {c * (1.0 - r) * Math.exp(-r / 2.0), 0.0};
          };
        }
        case MORLET: {
          return t -> new double[] {
              pi4 * Math.exp(-t * t / 2.0) * Math.cos(MORLET_FREQUENCY * t), 0.0};
        }
        case GABOR:
          return t -> {
            double a = pi4 * Math.exp(-t * t / 2.0);
            return new double[] {a * Math.cos(p * t), a * Math.sin(p * t)};
          };
        case PAUL: {
          int m = (int) p;
          // 2^m*m!/Sqrt(Pi*(2*m)!)
          double amplitude = 1.0 / Math.sqrt(Math.PI);
          for (int k = 1; k <= m; k++) {
            amplitude *= 2.0 * k / Math.sqrt((2.0 * k - 1.0) * 2.0 * k);
          }
          double norm = amplitude;
          return t -> {
            // i^m*(1-i*t)^(-m-1) in polar form
            double r = Math.pow(1.0 + t * t, -(m + 1) / 2.0);
            double phase = m * Math.PI / 2.0 + (m + 1) * Math.atan(t);
            return new double[] {norm * r * Math.cos(phase), norm * r * Math.sin(phase)};
          };
        }
        default: {
          int n = (int) p;
          double gamma = Math.sqrt(Math.PI);
          for (int k = 1; k <= n; k++) {
            gamma *= k - 0.5;
          }
          double c = -1.0 / Math.sqrt(gamma);
          return t -> {
            double previous = 1.0;
            double current = t;
            for (int k = 1; k < n; k++) {
              double next = t * current - k * previous;
              previous = current;
              current = next;
            }
            return new double[] {c * current * Math.exp(-t * t / 2.0), 0.0};
          };
        }
      }
    }

    /** The coefficients of the Hermite polynomial <code>He_n</code>. */
    private static long[] hermite(int n) {
      long[] previous = new long[n + 1];
      long[] current = new long[n + 1];
      previous[0] = 1L;
      current[n == 0 ? 0 : 1] = 1L;
      for (int k = 1; k < n; k++) {
        long[] next = new long[n + 1];
        for (int i = 0; i <= n; i++) {
          long shifted = i > 0 ? current[i - 1] : 0L;
          next[i] = Math.subtractExact(shifted, Math.multiplyExact((long) k, previous[i]));
        }
        previous = current;
        current = next;
      }
      return current;
    }
  }

  /** The machine value of a real number, or <code>NaN</code>. */
  private static double machine(IExpr value) {
    return value.isReal() ? value.evalf() : Double.NaN;
  }

  /** <code>{re, im}</code> of a numeric value, or <code>null</code>. */
  private static double[] complex(IExpr value, EvalEngine engine) {
    IExpr x = value.isNumber() || !value.isNumericFunction() ? value : engine.evalN(value);
    if (!x.isNumber()) {
      return null;
    }
    double re = ((INumber) x).reDoubleValue();
    double im = ((INumber) x).imDoubleValue();
    return Double.isFinite(re) && Double.isFinite(im) ? new double[] {re, im} : null;
  }

  private static IAST pair(int[] ov) {
    return F.List(F.ZZ(ov[0]), F.ZZ(ov[1]));
  }

  /** The coefficients as real numbers, or as complex numbers. */
  private static IAST coefficients(double[] re, double[] im) {
    return F.mapRange(0, re.length,
        i -> im == null ? F.num(re[i]) : F.complexNum(re[i], im[i]));
  }

  /** The content of a <code>ContinuousWaveletData</code> object. */
  static final class Data {
    final Map<List<Integer>, IExpr> rules = new LinkedHashMap<>();
    IExpr wave;
    int voices;
    double scale;
    double mean;
    double sampleRate;
    int length;

    Data copy() {
      Data result = new Data();
      result.rules.putAll(rules);
      result.wave = wave;
      result.voices = voices;
      result.scale = scale;
      result.mean = mean;
      result.sampleRate = sampleRate;
      result.length = length;
      return result;
    }

    double scale(List<Integer> ov) {
      return scale * Math.pow(2.0, ov.get(0) - 1 + ov.get(1) / (double) voices);
    }

    int octaves() {
      return rules.keySet().stream().mapToInt(ov -> ov.get(0)).max().orElse(0);
    }

    IExpr toExpr() {
      IASTAppendable list = F.ListAlloc(rules.size());
      rules.forEach((ov, value) -> list.append(F.Rule(F.List(F.ZZ(ov.get(0).intValue()),
          F.ZZ(ov.get(1).intValue())), value)));
      IAST options = F.List(F.Rule(F.stringx("Voices"), F.ZZ(voices)),
          F.Rule(F.stringx("WaveletScale"), F.num(scale)),
          F.Rule(F.stringx("DataMean"), F.num(mean)),
          F.Rule(F.stringx("SampleRate"), F.num(sampleRate)));
      return F.function(S.ContinuousWaveletData, list, wave, options, F.list((IExpr) F.ZZ(length)));
    }

    /** @return <code>null</code> if <code>expr</code> is no valid object */
    static Data of(IExpr expr) {
      if (!expr.isAST(S.ContinuousWaveletData, 5)) {
        return null;
      }
      IAST ast = (IAST) expr;
      if (!ast.arg1().isList() || !ast.arg3().isList() || !ast.arg4().isList1()) {
        return null;
      }
      Data data = new Data();
      data.wave = ast.arg2();
      data.length = ast.arg4().first().toIntDefault();
      if (data.length < 1 || data.length > MAX_COEFFICIENTS) {
        return null;
      }
      for (IExpr rule : (IAST) ast.arg1()) {
        List<Integer> ov = rule.isRuleAST() ? octaveVoice(rule.first()) : null;
        if (ov == null || !rule.second().isList() || rule.second().argSize() != data.length) {
          return null;
        }
        data.rules.put(ov, rule.second());
      }
      for (IExpr option : (IAST) ast.arg3()) {
        if (!option.isRuleAST() || !option.first().isString() || !option.second().isReal()) {
          return null;
        }
        double value = option.second().evalf();
        switch (option.first().toString()) {
          case "Voices":
            data.voices = (int) value;
            break;
          case "WaveletScale":
            data.scale = value;
            break;
          case "DataMean":
            data.mean = value;
            break;
          case "SampleRate":
            data.sampleRate = value;
            break;
          default:
            return null;
        }
      }
      return data.voices >= 1 && data.scale > 0.0 && !data.rules.isEmpty() ? data : null;
    }

    /**
     * The pairs <code>{oct, voc}</code> of a specification: <code>All</code>,
     * <code>Automatic</code>, one pair, a list of pairs or a pattern.
     *
     * @return <code>null</code> if the specification matches nothing
     */
    List<List<Integer>> select(IExpr spec, EvalEngine engine) {
      if (spec == S.All || spec == S.Automatic) {
        return new ArrayList<>(rules.keySet());
      }
      List<Integer> single = octaveVoice(spec);
      if (single != null) {
        return List.of(single);
      }
      if (spec.isList() && spec.argSize() > 0) {
        List<List<Integer>> several = new ArrayList<>(spec.argSize());
        for (IExpr each : (IAST) spec) {
          List<Integer> ov = octaveVoice(each);
          if (ov == null) {
            several = null;
            break;
          }
          several.add(ov);
        }
        if (several != null) {
          return several;
        }
      }
      IPatternMatcher matcher = engine.evalPatternMatcher(spec);
      List<List<Integer>> matched = new ArrayList<>();
      for (List<Integer> ov : rules.keySet()) {
        if (matcher.test(F.List(F.ZZ(ov.get(0).intValue()), F.ZZ(ov.get(1).intValue())), engine)) {
          matched.add(ov);
        }
      }
      return matched.isEmpty() ? null : matched;
    }

    private static List<Integer> octaveVoice(IExpr expr) {
      if (!expr.isList2() || !expr.first().isInteger() || !expr.second().isInteger()) {
        return null;
      }
      int octave = expr.first().toIntDefault();
      int voice = expr.second().toIntDefault();
      return octave >= 1 && voice >= 1 ? List.of(octave, voice) : null;
    }
  }

  /**
   * <code>ContinuousWaveletTransform(data, wave, {octaves, voices})</code>, by default with the
   * Mexican hat wavelet, <code>Floor(Log2(n/2))</code> octaves and 4 voices.
   */
  public static final class ContinuousWaveletTransform extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      List<IExpr> arguments = new ArrayList<>(3);
      double sampleRate = 1.0;
      for (int i = 1; i < ast.size(); i++) {
        IExpr argument = ast.get(i);
        if (i == 1 || !argument.isRuleAST()) {
          arguments.add(argument);
        } else if (argument.first() == S.SampleRate) {
          sampleRate = argument.second() == S.Automatic ? 1.0
              : machine(engine.evalN(argument.second()));
          if (!(sampleRate > 0.0)) {
            return F.NIL;
          }
        } else if (!isSupported(argument)) {
          return F.NIL;
        }
      }
      if (arguments.size() > 3) {
        return F.NIL;
      }
      IExpr list = arguments.get(0);
      if (!list.isList() || list.argSize() < 2 || list.argSize() > MAX_COEFFICIENTS) {
        return message("wlist", list, engine);
      }
      int n = list.argSize();
      double[] x = new double[n];
      double mean = 0.0;
      for (int i = 0; i < n; i++) {
        IExpr value = ((IAST) list).get(i + 1);
        x[i] = value.isNumericFunction() ? machine(engine.evalN(value)) : Double.NaN;
        if (!Double.isFinite(x[i])) {
          return message("wlist", list, engine);
        }
        mean += x[i] / n;
      }
      IExpr wave = arguments.size() > 1 && arguments.get(1) != S.Automatic ? arguments.get(1)
          : F.unaryAST1(S.MexicanHatWavelet, F.C1);
      Family family = Family.of(wave);
      if (family == null || family.numeric(engine) == null) {
        return message("invw", wave, engine);
      }
      double p = family.value(engine);

      int octaves = Math.max(1, 31 - Integer.numberOfLeadingZeros(Math.max(1, n / 2)));
      int voices = 4;
      IExpr spec = arguments.size() > 2 ? arguments.get(2) : S.Automatic;
      if (spec != S.Automatic) {
        if (!spec.isList2()) {
          return message("invov", spec, engine);
        }
        octaves = spec.first() == S.Automatic ? octaves : spec.first().toIntDefault();
        voices = spec.second() == S.Automatic ? voices : spec.second().toIntDefault();
        if (octaves < 1 || voices < 1 || octaves > 60) {
          return message("invov", spec, engine);
        }
      }
      long count = (long) octaves * voices;
      if (count * n > MAX_COEFFICIENTS) {
        return Errors.printMessage(S.ContinuousWaveletTransform, "cwtsize",
            F.list(F.ZZ(n), F.ZZ(count), F.ZZ(MAX_COEFFICIENTS)), engine);
      }
      if (!(family.fourierPeriod(p) > 0.0)) {
        return message("invw", wave, engine);
      }

      Data data = new Data();
      data.wave = wave;
      data.voices = voices;
      data.scale = 1.0 / family.fourierPeriod(p);
      data.mean = mean;
      data.sampleRate = sampleRate;
      data.length = n;
      double[][] spectrum = fourier(x, null, false);
      for (int octave = 1; octave <= octaves; octave++) {
        for (int voice = 1; voice <= voices; voice++) {
          engine.checkTimeLimit();
          List<Integer> ov = List.of(octave, voice);
          double[][] weights = family.weights(p, data.scale(ov), n);
          double[] re = new double[n];
          double[] im = new double[n];
          for (int j = 0; j < n; j++) {
            re[j] = spectrum[0][j] * weights[0][j] - spectrum[1][j] * weights[1][j];
            im[j] = spectrum[0][j] * weights[1][j] + spectrum[1][j] * weights[0][j];
          }
          double[][] transform = fourier(re, im, true);
          data.rules.put(ov, coefficients(transform[0],
              family.hasComplexCoefficients(n) ? transform[1] : null));
        }
      }
      return data.toExpr();
    }

    /** The data is extended periodically and transformed in machine numbers. */
    private static boolean isSupported(IExpr option) {
      IExpr value = option.second();
      if (option.first() == S.Padding) {
        return value == S.Automatic || value.isString("Periodic");
      }
      return option.first() == S.WorkingPrecision
          && (value == S.Automatic || value == S.MachinePrecision);
    }

    @AllowNIL
    private static IExpr message(String name, IExpr argument, EvalEngine engine) {
      return Errors.printMessage(S.ContinuousWaveletTransform, name, F.list(argument), engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   * The real and imaginary parts of the transform with the exponent <code>-2*Pi*I*j*k/n</code>, or
   * of its inverse.
   */
  private static double[][] fourier(double[] re, double[] im, boolean inverse) {
    double[][] result = {re.clone(), im == null ? new double[re.length] : im.clone()};
    SpectralDeconvolution.fft(result[0], result[1], inverse);
    return result;
  }

  /**
   * <code>InverseContinuousWaveletTransform(cwd, wave, {oct, voc})</code> - the real data with the
   * mean of the original data whose transform is closest to the coefficients in the sense of least
   * squares.
   */
  public static final class InverseContinuousWaveletTransform extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      org.matheclipse.core.interfaces.ISymbol head = S.InverseContinuousWaveletTransform;
      Data data = Data.of(ast.arg1());
      if (data == null) {
        return Errors.printMessage(head, "invcwd", F.list(ast.arg1()), engine);
      }
      IExpr wave = ast.argSize() > 1 && ast.arg2() != S.Automatic ? ast.arg2() : data.wave;
      Family family = Family.of(wave);
      if (family == null || family.numeric(engine) == null) {
        return Errors.printMessage(head, "invw", F.list(wave), engine);
      }
      double p = family.value(engine);
      IExpr spec = ast.argSize() > 2 ? ast.arg3() : S.Automatic;
      List<List<Integer>> selected = data.select(spec, engine);
      if (selected == null) {
        return Errors.printMessage(head, "invov", F.list(spec), engine);
      }
      int n = data.length;
      // per frequency j: the coefficients are w(j)*X(j) and w(n-j)*Conjugate(X(j))
      double[] re = new double[n];
      double[] im = new double[n];
      double[] norm = new double[n];
      for (List<Integer> ov : selected) {
        IExpr values = data.rules.get(ov);
        if (values == null) {
          continue;
        }
        engine.checkTimeLimit();
        double[] realPart = new double[n];
        double[] imaginaryPart = new double[n];
        for (int i = 0; i < n; i++) {
          double[] value = complex(((IAST) values).get(i + 1), engine);
          if (value == null) {
            return Errors.printMessage(head, "invcwd", F.list(ast.arg1()), engine);
          }
          realPart[i] = value[0];
          imaginaryPart[i] = value[1];
        }
        double[][] c = fourier(realPart, imaginaryPart, false);
        double[][] w = family.weights(p, data.scale(ov), n);
        for (int j = 0; j < n; j++) {
          int k = (n - j) % n;
          // Conjugate(w(j))*c(j) + w(k)*Conjugate(c(k))
          re[j] += w[0][j] * c[0][j] + w[1][j] * c[1][j] + w[0][k] * c[0][k] + w[1][k] * c[1][k];
          im[j] += w[0][j] * c[1][j] - w[1][j] * c[0][j] + w[1][k] * c[0][k] - w[0][k] * c[1][k];
          norm[j] += w[0][j] * w[0][j] + w[1][j] * w[1][j] + w[0][k] * w[0][k]
              + w[1][k] * w[1][k];
        }
      }
      double largest = 0.0;
      for (double value : norm) {
        largest = Math.max(largest, value);
      }
      for (int j = 0; j < n; j++) {
        // a frequency which no wavelet of the selection sees stays zero
        boolean seen = norm[j] > 1.0e-20 * largest;
        re[j] = seen ? re[j] / norm[j] : 0.0;
        im[j] = seen ? im[j] / norm[j] : 0.0;
      }
      double[][] solution = fourier(re, im, true);
      return F.mapRange(0, n, i -> F.num(solution[0][i] + data.mean));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   * <code>ContinuousWaveletData(...)(spec)</code>, <code>(spec, form)</code> with the forms
   * <code>"Rules"</code> and <code>"Values"</code>, and the properties
   * <code>ContinuousWaveletData(...)("property")</code>.
   */
  public static final class ContinuousWaveletData extends AbstractEvaluator {

    private static final String[] PROPERTIES = {"DataDimensions", "DataMean", "Octaves",
        "Properties", "SampleRate", "Scales", "Voices", "Wavelet", "WaveletIndex", "WaveletScale"};

    // CPD-OFF the same access as of the discrete wavelet data, for other content
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!ast.head().isAST(S.ContinuousWaveletData, 5) || ast.argSize() < 1 || ast.argSize() > 2) {
        return F.NIL;
      }
      Data data = Data.of(ast.head());
      if (data == null) {
        return F.NIL;
      }
      IExpr spec = ast.arg1();
      if (spec.isString()) {
        return property(data, spec);
      }
      List<List<Integer>> selected = data.select(spec, engine);
      if (selected == null) {
        return Errors.printMessage(S.ContinuousWaveletData, "invov", F.list(spec), engine);
      }
      // CPD-ON
      boolean values = ast.isAST2() && ast.arg2().isString("Values");
      IASTAppendable result = F.ListAlloc(selected.size());
      for (List<Integer> ov : selected) {
        IExpr value = data.rules.get(ov);
        if (value != null) {
          result.append(values ? value
              : F.Rule(F.List(F.ZZ(ov.get(0).intValue()), F.ZZ(ov.get(1).intValue())), value));
        }
      }
      return result;
    }

    private static IExpr property(Data data, IExpr property) {
      List<List<Integer>> winds = new ArrayList<>(data.rules.keySet());
      switch (property.toString()) {
        case "Properties":
          return F.mapRange(0, PROPERTIES.length, i -> F.stringx(PROPERTIES[i]));
        case "Octaves":
          return F.ZZ(data.octaves());
        case "Voices":
          return F.ZZ(data.voices);
        case "Wavelet":
          return data.wave;
        case "WaveletScale":
          return F.num(data.scale);
        case "DataMean":
          return F.num(data.mean);
        case "SampleRate":
          return F.num(data.sampleRate);
        case "DataDimensions":
          return F.list((IExpr) F.ZZ(data.length));
        case "WaveletIndex":
          return F.mapRange(0, winds.size(),
              i -> pair(new int[] {winds.get(i).get(0), winds.get(i).get(1)}));
        case "Scales":
          return F.mapRange(0, winds.size(),
              i -> F.Rule(pair(new int[] {winds.get(i).get(0), winds.get(i).get(1)}),
                  F.num(data.scale(winds.get(i)))));
        default:
          return F.Missing(S.NotAvailable, property);
      }
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  private ContinuousWavelets() {}
}
