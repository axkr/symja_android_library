package org.matheclipse.core.reflection.system;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.hipparchus.fraction.BigFraction;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IExpr;

/**
 * The low pass filters of a discrete wavelet family. All filters are normalized to the sum
 * <code>1</code>; a level of a decimated transform multiplies by <code>Sqrt(2)</code>.
 *
 * <p>
 * The <code>analysis</code> filter takes the data apart and the <code>synthesis</code> filter puts
 * it together again. They are equal for the orthogonal families. The high pass filters are the
 * quadrature mirrors: the analysis high pass filter mirrors the synthesis low pass filter and vice
 * versa.
 */
final class WaveletFilterBank {

  /** A filter <code>h_start, ..., h_(start+value.length-1)</code>. */
  static final class Filter {
    final int start;
    final double[] value;
    /** the exact coefficients, or <code>null</code> if the family has no closed form */
    final IExpr[] exact;

    Filter(int start, double[] value, IExpr[] exact) {
      this.start = start;
      this.value = value;
      this.exact = exact;
    }

    int length() {
      return value.length;
    }

    /** The index of the last coefficient. */
    int end() {
      return start + value.length - 1;
    }

    /** The quadrature mirror filter <code>g_k == (-1)^k*h_(1-k)</code>. */
    Filter mirror() {
      int length = value.length;
      int first = 1 - end();
      double[] g = new double[length];
      IExpr[] gExact = exact == null ? null : new IExpr[length];
      for (int i = 0; i < length; i++) {
        int k = first + i;
        int source = 1 - k - start;
        boolean odd = (k & 1) != 0;
        g[i] = odd ? -value[source] : value[source];
        if (gExact != null) {
          gExact[i] = odd ? negate(exact[source]) : exact[source];
        }
      }
      return new Filter(first, g, gExact);
    }

    /** The filter with the opposite sign. */
    Filter negate() {
      double[] g = new double[value.length];
      IExpr[] gExact = exact == null ? null : new IExpr[value.length];
      for (int i = 0; i < value.length; i++) {
        g[i] = -value[i];
        if (gExact != null) {
          gExact[i] = negate(exact[i]);
        }
      }
      return new Filter(start, g, gExact);
    }

    private static IExpr negate(IExpr x) {
      return F.eval(F.Times(F.CN1, x));
    }
  }

  /** How the four filters of a family are named. */
  private enum Naming {
    /** primal and dual filters are equal */
    ORTHOGONAL,
    /** the primal filter is the analysis filter, the high pass filters change their sign */
    SPLINE,
    /** the primal filter is the synthesis filter */
    CDF
  }

  /** The largest order of a Meyer wavelet. */
  private static final int MAX_MEYER_ORDER = 20;

  /** The largest half length of a Meyer or Shannon filter. */
  private static final int MAX_LIMIT = 200;

  /** The orthonormal (sum <code>Sqrt(2)</code>) Coiflet filters of the orders 1 to 5. */
  static final double[][] COIFLETS = {
      // order 1
      {-0.07273261951252645, 0.3378976624574818, 0.8525720202116004, 0.3848648468648578,
          -0.07273261951252645, -0.015655728135791993},
      // order 2
      {0.01638733646320364, -0.04146493678687178, -0.0673725547237256, 0.3861100668227629,
          0.8127236354494135, 0.4170051844232391, -0.07648859907828076, -0.05943441864643109,
          0.02368017194684777, 0.005611434819368834, -0.0018232088709110323,
          -0.000720549445520347},
      // order 3
      {-0.003793512864380802, 0.007782596425672746, 0.023452696142077168, -0.06577191128146936,
          -0.06112339000297255, 0.40517690240911824, 0.7937772226260872, 0.42848347637737,
          -0.07179982161915484, -0.08230192710629983, 0.03455502757329774, 0.015880544863669452,
          -0.009007976136730624, -0.0025745176881367972, 0.0011175187708306303,
          0.0004662169598204029, -7.0983302506379e-05, -3.459977319727278e-05},
      // order 4
      {0.000892313902537003, -0.001629492425226786, -0.007346167936268051, 0.01606894713157503,
          0.02668230466960483, -0.08126671024919373, -0.05607731960356926, 0.41530842700068227,
          0.7822389344242826, 0.43438603311435653, -0.06662747236681717, -0.09622042453595264,
          0.03933442260558915, 0.02508225333794961, -0.015211728187697211,
          -0.0056582838001308835, 0.0037514346971460866, 0.0012665610789256603,
          -0.0005890202246332165, -0.0002599743371222568, 6.233885431278719e-05,
          3.1229861599195265e-05, -3.259647940030751e-06, -1.7849909144933469e-06},
      // order 5
      {-0.000212081862067494, 0.0003585777411617577, 0.0021782943778456947,
          -0.00415931262757864, -0.010131584846900276, 0.023408322118927783,
          0.028169744270532353, -0.09192158806008609, -0.052046670253554764, 0.42157126673075435,
          0.7742936228603274, 0.4379823066591634, -0.06203775157498196, -0.10556315130733723,
          0.041287530472117834, 0.032674799467057355, -0.019758391600965465,
          -0.009159507338676163, 0.006761520220620417, 0.0024315754425382886,
          -0.0016616273039298788, -0.0006375589261258812, 0.0003018579416682448,
          0.00014035632812373243, -4.12198619242655e-05, -2.1270221672515614e-05,
          3.7007277113394796e-06, 2.0612203985788783e-06, -1.6237995172048338e-07,
          -9.604010112767894e-08}};

  /** The filters computed by numerical integration so far. */
  private static final Map<String, double[]> CACHE = new ConcurrentHashMap<>();

  final Filter analysis;
  final Filter synthesis;
  private final Naming naming;
  /** whether the filters of the family are finite, not truncated */
  final boolean compact;

  private WaveletFilterBank(Filter analysis, Filter synthesis, Naming naming, boolean compact) {
    this.analysis = analysis;
    this.synthesis = synthesis;
    this.naming = naming;
    this.compact = compact;
  }

  private static WaveletFilterBank orthogonal(Filter h, boolean compact) {
    return new WaveletFilterBank(h, h, Naming.ORTHOGONAL, compact);
  }

  /** Whether the family has dual filters which differ from the primal ones. */
  boolean isBiorthogonal() {
    return naming != Naming.ORTHOGONAL;
  }

  /** The analysis high pass filter of a transform. */
  Filter analysisHighpass() {
    return synthesis.mirror();
  }

  /** The synthesis high pass filter of a transform. */
  Filter synthesisHighpass() {
    return analysis.mirror();
  }

  /**
   * The filter with the name <code>"PrimalLowpass"</code>, <code>"PrimalHighpass"</code>,
   * <code>"DualLowpass"</code> or <code>"DualHighpass"</code>.
   *
   * @return <code>null</code> if the family has no such filter
   */
  Filter named(String name) {
    Filter primal = naming == Naming.CDF ? synthesis : analysis;
    Filter dual = naming == Naming.CDF ? analysis : synthesis;
    boolean isDual = name.startsWith("Dual");
    if (isDual && naming == Naming.ORTHOGONAL) {
      return null;
    }
    switch (name) {
      case "PrimalLowpass":
        return primal;
      case "DualLowpass":
        return dual;
      case "PrimalHighpass":
      case "DualHighpass": {
        Filter highpass = (isDual ? primal : dual).mirror();
        return naming == Naming.SPLINE ? highpass.negate() : highpass;
      }
      default:
        return null;
    }
  }

  /**
   * The filters of a discrete wavelet family.
   *
   * @return <code>null</code> if <code>wave</code> is no valid discrete wavelet
   */
  static WaveletFilterBank of(IExpr wave) {
    if (!wave.isAST()) {
      return null;
    }
    if (wave.isAST(S.BiorthogonalSplineWavelet)
        || wave.isAST(S.ReverseBiorthogonalSplineWavelet)) {
      return spline(wave);
    }
    if (wave.isAST(S.CDFWavelet)) {
      return cdf(wave);
    }
    if (wave.isAST(S.ShannonWavelet)) {
      return shannon(wave);
    }
    if (wave.isAST(S.MeyerWavelet)) {
      int[] parameters = meyer(wave);
      return parameters == null ? null
          : orthogonal(centered(meyerFilter(parameters[0], parameters[1])), false);
    }
    int[] battleLemarie = WaveletFunctions.battleLemarie(wave);
    if (battleLemarie != null) {
      return orthogonal(
          centered(WaveletFunctions.battleLemarieFilter(battleLemarie[0], battleLemarie[1])),
          false);
    }
    double[] refinement = WaveletFunctions.refinementCoefficients(wave);
    if (refinement == null) {
      return null;
    }
    double[] h = new double[refinement.length];
    for (int i = 0; i < h.length; i++) {
      h[i] = refinement[i] / 2.0;
    }
    return orthogonal(new Filter(0, h, exactOrthogonal(h.length, wave)), true);
  }

  /** The closed forms of the Haar and the second Daubechies filter. */
  private static IExpr[] exactOrthogonal(int length, IExpr wave) {
    if (length == 2) {
      return new IExpr[] {F.C1D2, F.C1D2};
    }
    if (length == 4 && wave.isAST(S.DaubechiesWavelet)) {
      IExpr sqrt3 = F.Sqrt(F.C3);
      IExpr minusSqrt3 = F.Times(F.CN1, sqrt3);
      return new IExpr[] {daubechies2(F.C1, sqrt3), daubechies2(F.C3, sqrt3),
          daubechies2(F.C3, minusSqrt3), daubechies2(F.C1, minusSqrt3)};
    }
    return null;
  }

  /** <code>(a+root)/8</code> */
  private static IExpr daubechies2(IExpr a, IExpr root) {
    return F.eval(F.Times(F.QQ(1, 8), F.Plus(a, root)));
  }

  /** A filter with the indices <code>-m, ..., m</code> without closed form. */
  private static Filter centered(double[] h) {
    return new Filter(-(h.length - 1) / 2, h, null);
  }

  private static WaveletFilterBank spline(IExpr wave) {
    int[] nm = WaveletFunctions.biorthogonalOrders(wave);
    if (nm == null) {
      return null;
    }
    java.util.TreeMap<Integer, BigFraction>[] filters =
        WaveletFunctions.biorthogonalSpline(nm[0], nm[1]);
    Filter spline = rational(filters[0]);
    Filter complement = rational(filters[1]);
    return wave.isAST(S.BiorthogonalSplineWavelet)
        ? new WaveletFilterBank(complement, spline, Naming.SPLINE, true)
        : new WaveletFilterBank(spline, complement, Naming.SPLINE, true);
  }

  private static Filter rational(java.util.TreeMap<Integer, BigFraction> terms) {
    int start = terms.firstKey();
    int length = terms.lastKey() - start + 1;
    double[] value = new double[length];
    IExpr[] exact = new IExpr[length];
    java.util.Arrays.fill(exact, F.C0);
    for (Map.Entry<Integer, BigFraction> term : terms.entrySet()) {
      int i = term.getKey() - start;
      value[i] = term.getValue().doubleValue();
      exact[i] = F.QQ(term.getValue().getNumerator(), term.getValue().getDenominator());
    }
    return new Filter(start, value, exact);
  }

  /** <code>CDFWavelet("9/7")</code> (default) or <code>CDFWavelet("5/3")</code>. */
  private static WaveletFilterBank cdf(IExpr wave) {
    if (wave.argSize() > 1) {
      return null;
    }
    String type = wave.argSize() == 0 ? "9/7" : wave.first().toString();
    if (wave.argSize() == 1 && !wave.first().isString()) {
      return null;
    }
    if (type.equals("5/3") || type.equals("CDF5/3")) {
      java.util.TreeMap<Integer, BigFraction>[] filters = WaveletFunctions.biorthogonalSpline(2, 2);
      return new WaveletFilterBank(rational(filters[1]), rational(filters[0]), Naming.CDF, true);
    }
    if (type.equals("9/7") || type.equals("CDF9/7")) {
      return cdf97();
    }
    return null;
  }

  /**
   * The 9/7 filters: the half band polynomial <code>1+4*y+10*y^2+20*y^3</code> with
   * <code>y == Sin(w/2)^2</code> is split into its real linear factor (7 coefficients) and the
   * remaining quadratic factor (9 coefficients), each times <code>Cos(w/2)^4</code>.
   */
  private static WaveletFilterBank cdf97() {
    double root = -0.342;
    for (int i = 0; i < 60; i++) {
      double value = 1.0 + root * (4.0 + root * (10.0 + root * 20.0));
      double derivative = 4.0 + root * (20.0 + root * 60.0);
      root -= value / derivative;
    }
    double a1 = 4.0 + 1.0 / root;
    double a2 = 10.0 + a1 / root;
    // polynomials in u = Exp(-I*w), the middle element belongs to u^0
    double[] sin2 = {-0.25, 0.5, -0.25};
    double[] cos2 = {0.25, 0.5, 0.25};
    double[] cos4 = convolve(cos2, cos2);
    double[] linear = {-sin2[0] / root, 1.0 - sin2[1] / root, -sin2[2] / root};
    double[] quadratic = convolve(sin2, sin2);
    for (int i = 0; i < quadratic.length; i++) {
      quadratic[i] *= a2;
    }
    for (int i = 0; i < sin2.length; i++) {
      quadratic[i + 1] += a1 * sin2[i];
    }
    quadratic[2] += 1.0;
    Filter synthesis = centered(convolve(cos4, linear));
    Filter analysis = centered(convolve(cos4, quadratic));
    return new WaveletFilterBank(analysis, synthesis, Naming.CDF, true);
  }

  private static double[] convolve(double[] a, double[] b) {
    double[] result = new double[a.length + b.length - 1];
    for (int i = 0; i < a.length; i++) {
      for (int j = 0; j < b.length; j++) {
        result[i + j] += a[i] * b[j];
      }
    }
    return result;
  }

  /**
   * The half length of <code>ShannonWavelet(lim)</code>, default <code>10</code>.
   *
   * @return <code>-1</code> if <code>wave</code> is not valid
   */
  static int shannonLimit(IExpr wave) {
    if (wave.argSize() > 1) {
      return -1;
    }
    return wave.argSize() == 0 ? 10 : limit(wave.first());
  }

  private static int limit(IExpr value) {
    double lim = value.isReal() ? value.evalfNaN() : Double.NaN;
    return lim >= 1.0 && lim <= MAX_LIMIT ? (int) Math.floor(lim) : -1;
  }

  /** <code>h_k == Sin(Pi*k/2)/(Pi*k)</code> for <code>Abs(k) <= lim</code>. */
  private static WaveletFilterBank shannon(IExpr wave) {
    int lim = shannonLimit(wave);
    if (lim < 0) {
      return null;
    }
    double[] h = new double[2 * lim + 1];
    IExpr[] exact = new IExpr[h.length];
    for (int k = -lim; k <= lim; k++) {
      int m = Math.abs(k);
      if (k == 0) {
        h[k + lim] = 0.5;
        exact[k + lim] = F.C1D2;
      } else if (m % 2 == 0) {
        h[k + lim] = 0.0;
        exact[k + lim] = F.C0;
      } else {
        int sign = (m - 1) / 2 % 2 == 0 ? 1 : -1;
        h[k + lim] = sign / (Math.PI * m);
        exact[k + lim] = F.eval(F.Divide(F.ZZ(sign), F.Times(F.ZZ(m), S.Pi)));
      }
    }
    return orthogonal(new Filter(-lim, h, exact), false);
  }

  /**
   * The order <code>n</code> and the half length <code>lim</code> of
   * <code>MeyerWavelet(n, lim)</code> (defaults <code>3</code> and <code>8</code>).
   *
   * @return <code>null</code> if <code>wave</code> is not valid
   */
  static int[] meyer(IExpr wave) {
    if (!wave.isAST(S.MeyerWavelet) || wave.argSize() > 2) {
      return null;
    }
    int n = wave.argSize() >= 1 ? wave.first().toIntDefault() : 3;
    int lim = wave.argSize() == 2 ? limit(wave.second()) : 8;
    if (n < 1 || n > MAX_MEYER_ORDER || lim < 0) {
      return null;
    }
    return new int[] {n, lim};
  }

  /**
   * The auxiliary polynomial <code>x^(n+1)*Sum(Binomial(n+k,k)*(1-x)^k, {k,0,n})</code> of the
   * Meyer wavelet, which goes from <code>0</code> to <code>1</code> on <code>[0, 1]</code>.
   */
  static double meyerNu(int n, double x) {
    if (x <= 0.0) {
      return 0.0;
    }
    if (x >= 1.0) {
      return 1.0;
    }
    double sum = 0.0;
    double term = 1.0;
    for (int k = 0; k <= n; k++) {
      sum += term;
      term *= (1.0 - x) * (n + k + 1) / (k + 1);
    }
    return Math.pow(x, n + 1) * sum;
  }

  /** Simpson's rule with an even number of <code>steps</code>. */
  static double simpson(java.util.function.DoubleUnaryOperator f, double a, double b, int steps) {
    double h = (b - a) / steps;
    double sum = f.applyAsDouble(a) + f.applyAsDouble(b);
    for (int i = 1; i < steps; i++) {
      sum += ((i & 1) == 0 ? 2.0 : 4.0) * f.applyAsDouble(a + i * h);
    }
    return sum * h / 3.0;
  }

  /**
   * The Fourier coefficients <code>h_(-lim), ..., h_lim</code> of the Meyer low pass filter, which
   * is <code>1</code> for <code>Abs(w) <= Pi/3</code> and <code>0</code> beyond
   * <code>2*Pi/3</code>.
   */
  private static double[] meyerFilter(int n, int lim) {
    return CACHE.computeIfAbsent(n + "_" + lim, key -> {
      double[] h = new double[2 * lim + 1];
      double third = Math.PI / 3.0;
      for (int k = 0; k <= lim; k++) {
        int index = k;
        double flat = k == 0 ? third : Math.sin(k * third) / k;
        double band = simpson(
            w -> Math.cos(Math.PI / 2.0 * meyerNu(n, w / third - 1.0)) * Math.cos(index * w), third,
            2.0 * third, 2000);
        h[lim + k] = (flat + band) / Math.PI;
        h[lim - k] = h[lim + k];
      }
      return h;
    });
  }
}
