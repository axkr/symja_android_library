package org.matheclipse.core.expression;

import org.matheclipse.external.apfloat.HypergeometricUWorkaround;
import java.util.function.Function;
import org.apfloat.Apcomplex;
import org.apfloat.ApcomplexMath;
import org.apfloat.ApfloatMath;
import org.apfloat.Apfloat;
import org.apfloat.FixedPrecisionApfloatHelper;
import org.apfloat.ApfloatArithmeticException;
import org.apfloat.ApfloatRuntimeException;
import org.apfloat.InfiniteExpansionException;
import org.apfloat.LossOfPrecisionException;
import org.apfloat.NumericComputationException;
import org.apfloat.OverflowException;
import org.hipparchus.complex.Complex;
import org.hipparchus.util.FastMath;
import org.hipparchus.util.MathUtils;
import org.matheclipse.external.apfloat.ApcomplexEllipticMath;
import org.matheclipse.external.apfloat.ApcomplexExpIntegralMath;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.PrecisionLoss;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.SymjaMathException;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.eval.util.SourceCodeProperties;
import org.matheclipse.core.form.DoubleToMMA;
import org.matheclipse.core.interfaces.IComplexNum;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInexactNumber;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.INum;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.numerics.functions.BarnesG;
import org.matheclipse.core.numerics.functions.BesselJS;
import org.matheclipse.core.numerics.functions.ExponentialIntegrals;
import org.matheclipse.core.numerics.functions.FresnelIntegrals;
import org.matheclipse.core.numerics.functions.HurwitzZetaKernel;
import org.matheclipse.core.numerics.functions.GammaJS;
import org.matheclipse.core.numerics.functions.KummerM;
import org.matheclipse.core.numerics.functions.PolyLog;
import org.matheclipse.core.numerics.functions.TricomiU;
import org.matheclipse.core.numerics.functions.ZetaJS;
import org.matheclipse.core.numerics.functions.HypergeometricJS;
import org.matheclipse.core.visit.IVisitor;
import org.matheclipse.core.visit.IVisitorBoolean;
import org.matheclipse.core.visit.IVisitorInt;
import org.matheclipse.core.visit.IVisitorLong;
import org.matheclipse.parser.client.ParserConfig;
import com.google.common.math.DoubleMath;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;

/**
 * <code>INum</code> implementation which wraps a <code>double</code> value to represent a numeric
 * floating-point number.
 */
public class Num implements INum {
  /** */
  private static final long serialVersionUID = 188084692735007429L;


  private static final double[] DOUBLE_FACTORIALS_170 = {1, 1, 2, 6, 24, 120, 720, 5040, 40320,
      362880, 3628800, 3.99168E7, 4.790016E8, 6.2270208E9, 8.71782912E10, 1.307674368E12,
      2.0922789888E13, 3.55687428096E14, 6.402373705728E15, 1.21645100408832E17,
      2.43290200817664E18, 5.109094217170944E19, 1.1240007277776077E21, 2.585201673888498E22,
      6.204484017332394E23, 1.5511210043330986E25, 4.0329146112660565E26, 1.0888869450418352E28,
      3.0488834461171387E29, 8.841761993739702E30, 2.6525285981219107E32, 8.222838654177922E33,
      2.631308369336935E35, 8.683317618811886E36, 2.9523279903960416E38, 1.0333147966386145E40,
      3.7199332678990125E41, 1.3763753091226346E43, 5.230226174666011E44, 2.0397882081197444E46,
      8.159152832478977E47, 3.345252661316381E49, 1.40500611775288E51, 6.041526306337383E52,
      2.658271574788449E54, 1.1962222086548019E56, 5.502622159812089E57, 2.5862324151116818E59,
      1.2413915592536073E61, 6.082818640342675E62, 3.0414093201713376E64, 1.5511187532873822E66,
      8.065817517094388E67, 4.2748832840600255E69, 2.308436973392414E71, 1.2696403353658276E73,
      7.109985878048635E74, 4.0526919504877214E76, 2.3505613312828785E78, 1.3868311854568984E80,
      8.32098711274139E81, 5.075802138772248E83, 3.146997326038794E85, 1.98260831540444E87,
      1.2688693218588417E89, 8.247650592082472E90, 5.443449390774431E92, 3.647111091818868E94,
      2.4800355424368305E96, 1.711224524281413E98, 1.1978571669969892E100, 8.504785885678623E101,
      6.1234458376886085E103, 4.4701154615126844E105, 3.307885441519386E107, 2.48091408113954E109,
      1.8854947016660504E111, 1.4518309202828587E113, 1.1324281178206297E115, 8.946182130782976E116,
      7.156945704626381E118, 5.797126020747368E120, 4.753643337012842E122, 3.945523969720659E124,
      3.314240134565353E126, 2.81710411438055E128, 2.4227095383672734E130, 2.107757298379528E132,
      1.8548264225739844E134, 1.650795516090846E136, 1.4857159644817615E138, 1.352001527678403E140,
      1.2438414054641308E142, 1.1567725070816416E144, 1.087366156656743E146, 1.032997848823906E148,
      9.916779348709496E149, 9.619275968248212E151, 9.426890448883248E153, 9.332621544394415E155,
      9.332621544394415E157, 9.42594775983836E159, 9.614466715035127E161, 9.90290071648618E163,
      1.0299016745145628E166, 1.081396758240291E168, 1.1462805637347084E170, 1.226520203196138E172,
      1.324641819451829E174, 1.4438595832024937E176, 1.588245541522743E178, 1.7629525510902446E180,
      1.974506857221074E182, 2.2311927486598138E184, 2.5435597334721877E186, 2.925093693493016E188,
      3.393108684451898E190, 3.969937160808721E192, 4.684525849754291E194, 5.574585761207606E196,
      6.689502913449127E198, 8.094298525273444E200, 9.875044200833601E202, 1.214630436702533E205,
      1.506141741511141E207, 1.882677176888926E209, 2.372173242880047E211, 3.0126600184576594E213,
      3.856204823625804E215, 4.974504222477287E217, 6.466855489220474E219, 8.47158069087882E221,
      1.1182486511960043E224, 1.4872707060906857E226, 1.9929427461615188E228,
      2.6904727073180504E230, 3.659042881952549E232, 5.012888748274992E234, 6.917786472619489E236,
      9.615723196941089E238, 1.3462012475717526E241, 1.898143759076171E243, 2.695364137888163E245,
      3.854370717180073E247, 5.5502938327393044E249, 8.047926057471992E251, 1.1749972043909107E254,
      1.727245890454639E256, 2.5563239178728654E258, 3.80892263763057E260, 5.713383956445855E262,
      8.62720977423324E264, 1.3113358856834524E267, 2.0063439050956823E269, 3.0897696138473508E271,
      4.789142901463394E273, 7.471062926282894E275, 1.1729568794264145E278, 1.853271869493735E280,
      2.9467022724950384E282, 4.7147236359920616E284, 7.590705053947219E286, 1.2296942187394494E289,
      2.0044015765453026E291, 3.287218585534296E293, 5.423910666131589E295, 9.003691705778438E297,
      1.503616514864999E300, 2.5260757449731984E302, 4.269068009004705E304, 7.257415615307999E306};


  private static final double[] HARMONIC_NUMBERS =
      new double[] {1., 1.5, 1.83333333333333333333333333333333333333,
          2.08333333333333333333333333333333333333, 2.28333333333333333333333333333333333333, 2.45,
          2.59285714285714285714285714285714285714, 2.71785714285714285714285714285714285714,
          2.82896825396825396825396825396825396825, 2.92896825396825396825396825396825396825,
          3.01987734487734487734487734487734487734, 3.10321067821067821067821067821067821068,
          3.18013375513375513375513375513375513375, 3.25156232656232656232656232656232656233,
          3.31822899322899322899322899322899322899, 3.38072899322899322899322899322899322899,
          3.43955252264075793487558193440546381723, 3.49510807819631349043113748996101937278,
          3.54773965714368191148376906890838779384, 3.59773965714368191148376906890838779384,
          3.64535870476272953053138811652743541288, 3.69081325021727498507684266198198086743,
          3.73429151108684020246814700980806782395, 3.77595817775350686913481367647473449062};

  /**
   * Whether <code>ex</code> reports a division by zero; <code>false</code> for an exception without
   * a message.
   */
  public static boolean isDivisionByZero(RuntimeException ex) {
    return "Division by zero".equals(ex.getMessage());
  }

  /**
   * Test if the exception reports a division by zero: by the localization key
   * <code>divide.byZero</code> of an {@link ApfloatArithmeticException}, otherwise by the message
   * of {@link #isDivisionByZero(RuntimeException)}.
   */
  static boolean isDivisionByZeroAny(RuntimeException ex) {
    if (ex instanceof ApfloatArithmeticException) {
      return "divide.byZero".equals(((ApfloatArithmeticException) ex).getLocalizationKey());
    }
    return isDivisionByZero(ex);
  }

  /** Test if the exception is an {@link ApfloatArithmeticException} with the localization key. */
  static boolean hasApfloatKey(RuntimeException ex, String key) {
    return ex instanceof ApfloatArithmeticException
        && key.equals(((ApfloatArithmeticException) ex).getLocalizationKey());
  }

  public static double factorial(final double arg) {
    int n = (int) arg;
    if (n == arg && n > 0) {
      if (n <= 170) {
        return uncheckedFactorial(n);
      }
    }
    return org.hipparchus.special.Gamma.gamma(arg + 1.0);
  }

  public static String fullFormString(double d) {
    String result = Double.toString(d);
    if (!ParserConfig.EXPLICIT_TIMES_OPERATOR) {
      int indx = result.indexOf("E");
      if (indx > 0) {
        result = result.replace("E", "`*^");
      } else {
        result = result + "`";
      }
    }
    return result;
  }

  /**
   * Return the factorial of {@code n}.
   *
   * <p>
   * Note: This is an internal method that exposes the tabulated factorials that can be represented
   * as a double. No checks are performed on the argument.
   *
   * @param n Argument (must be in [0, 170])
   * @return n!
   */
  static double uncheckedFactorial(int n) {
    return DOUBLE_FACTORIALS_170[n];
  }

  /**
   * Returns a {@code Num} instance representing the specified {@code double} value. If a new {@code
   * Num} instance is not required, this method should generally be used in preference to the
   * constructor {@link #Num(double)}, as this method is likely to yield significantly better space
   * and time performance by caching frequently requested values.
   *
   * @param d a double value.
   * @return a {@code Double} instance representing {@code d}.
   */
  public static Num valueOf(final double d) {
    if (d >= (-1.1) && d <= 1.1) {
      int i = (int) d;
      switch (i) {
        case -1:
          if (d == (-1.0d)) {
            return F.CND1;
          }
          break;
        case 0:
          if (d == 0.0d || d == -0.0d) {
            return F.CD0;
          }
          break;
        case 1:
          if (d == 1.0d) {
            return F.CD1;
          }
          break;
      }
    }
    return new Num(d);
  }

  protected double value;

  protected Num() {
    this.value = 0.0;
  }

  /* package private */ Num(final double value) {
    this.value = value;
  }

  /** {@inheritDoc} */
  @Override
  public INum abs() {
    if (isNegative()) {
      return valueOf(Math.abs(value));
    }
    return this;
  // CPD-OFF numeric special-function dispatch per number type
  }

  /** {@inheritDoc} */
  @Override
  public IExpr accept(IVisitor visitor) {
    return visitor.visit(this);
  }

  /** {@inheritDoc} */
  @Override
  public boolean accept(IVisitorBoolean visitor) {
    return visitor.visit(this);
  }

  /** {@inheritDoc} */
  @Override
  public int accept(IVisitorInt visitor) {
    return visitor.visit(this);
  }

  /** {@inheritDoc} */
  @Override
  public long accept(IVisitorLong visitor) {
    return visitor.visit(this);
  }

  @Override
  public IInexactNumber acos() {
  // CPD-ON
    // https://github.com/Hipparchus-Math/hipparchus/issues/128 - and Complex.acos() puts a real
    // argument greater than 1 on the other side of the cut: ArcCos(2.0) is I*ArcCosh(2.0)
    if (value > 1.0) {
      return F.complexNum(0.0, FastMath.acosh(value));
    }
    if (value < -1.0) {
      return F.complexNum(Math.PI, -FastMath.acosh(-value));
    }
    return valueOf(Math.acos(value));
  }

  @Override
  public INum add(final INum val) {
    if (val instanceof Num) {
      return valueOf(value + ((Num) val).value);
    }
    if (val instanceof ApfloatNum) {
      Apfloat arg2 = ((ApfloatNum) val).apfloatValue();
      return F.num(EvalEngine.getApfloat().add(apfloatValue(), arg2));
    }
    return valueOf(value + val.getRealPart());
  }

  @Override
  public IReal add(final IReal val) {
    if (val instanceof INum) {
      return add((INum) val);
    }
    return val.add(this);
  }

  /**
   * The arithmetic-geometric mean of two machine numbers of the same sign by the iteration
   * <code>a' = (a+b)/2, b' = Sqrt(a*b)</code> in machine arithmetic, until the two meet or come
   * no closer. The last digit is the one of this iteration, which is not always the correctly
   * rounded one. A product which underflows to zero takes the mean to zero; a product beyond the
   * range is avoided by scaling both numbers with a power of two, which is exact.
   *
   * @return <code>NaN</code> if the numbers aren't finite, one is zero or the signs differ
   */
  private static double machineAGM(double a, double b) {
    if (!Double.isFinite(a) || !Double.isFinite(b) || a == 0.0 || b == 0.0
        || (a < 0.0) != (b < 0.0)) {
      return Double.NaN;
    }
    if (a < 0.0) {
      return -machineAGM(-a, -b);
    }
    int exponent = 0;
    if (Double.isInfinite(a * b)) {
      exponent = Math.getExponent(Math.max(a, b));
      a = Math.scalb(a, -exponent);
      b = Math.scalb(b, -exponent);
    }
    double gap = Math.abs(a - b);
    for (int i = 0; i < 128 && gap > 0.0; i++) {
      final double product = a * b;
      if (product == 0.0) {
        return 0.0;
      }
      a = (a + b) / 2.0;
      b = Math.sqrt(product);
      final double nextGap = Math.abs(a - b);
      if (nextGap >= gap) {
        break;
      }
      gap = nextGap;
    }
    return Math.scalb(a, exponent);
  }

  @Override
  public IExpr agm(IExpr arg2) {
    if (arg2 instanceof IReal) {
      final double machine = machineAGM(value, ((IReal) arg2).doubleValue());
      if (!Double.isNaN(machine)) {
        return F.num(machine);
      }
      try {
        Apfloat agm =
            EvalEngine.getApfloatDouble().agm(apfloatValue(), ((IReal) arg2).apfloatValue());
        return F.num(agm.doubleValue());
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    if (arg2 instanceof INumber) {
      Apcomplex agm =
          EvalEngine.getApfloatDouble().agm(apfloatValue(), ((INumber) arg2).apcomplexValue());
      return ComplexNum.machine(agm);
    }
    return INum.super.agm(arg2);
  }

  @Override
  public IExpr airyAi() {
    return F.num(DMath.airyAi(value));
  }

  @Override
  public IExpr airyAiPrime() {
    return F.num(DMath.airyAiPrime(value));
  }

  @Override
  public IExpr airyBi() {
    return overflowed(S.AiryBi, DMath.airyBi(value));
  }

  @Override
  public IExpr airyBiPrime() {
    return overflowed(S.AiryBiPrime, DMath.airyBiPrime(value));
  }

  /**
   * Report a machine result that has run out of range. AiryBi and its derivative grow like
   * <code>exp(2/3*x^(3/2))</code>, so a perfectly finite argument can have a value no double can
   * hold. Mathematica answers <code>Overflow()</code> with an <code>ovfl</code> message for those
   * rather than an infinity, which would claim the function has a pole there.
   *
   * @param symbol the function to report the message against
   * @param result what the machine computation answered
   * @return <code>result</code> as a number, or <code>Overflow()</code> if it left the range of a
   *         double while the argument was still inside it
   */
  private IExpr overflowed(ISymbol symbol, double result) {
    if (Double.isFinite(result) || !Double.isFinite(value)) {
      return F.num(result);
    }
    Errors.printMessage(symbol, "ovfl", F.List());
    return F.Overflow();
  }

  @Override
  public IExpr angerJ(IExpr arg2) {
    if (arg2 instanceof IReal) {
      try {

        Apfloat angerJ =
            EvalEngine.getApfloatDouble().angerJ(apfloatValue(), ((IReal) arg2).apfloatValue());
        return F.num(angerJ.doubleValue());
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    if (arg2 instanceof INumber) {
      try {
        Apcomplex angerJ =
            EvalEngine.getApfloatDouble().angerJ(apfloatValue(), ((INumber) arg2).apcomplexValue());
        return ComplexNum.machine(angerJ);
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    return INum.super.angerJ(arg2);
  }

  @Override
  public ApcomplexNum apcomplexNumValue() {
    // because of NumStr#apfloatValue()
    return ApcomplexNum.valueOf(apfloatValue());
  }

  @Override
  public Apcomplex apcomplexValue() {
    // because of NumStr#apfloatValue()
    return new Apcomplex(apfloatValue());
  }

  @Override
  public ApfloatNum apfloatNumValue() {
    // through apfloatValue(), like apcomplexNumValue() and apcomplexValue(): ApfloatNum#valueOf
    // would otherwise hand an infinity or a NaN straight to Apfloat, whose NumberFormatException
    // escapes the built-in that asked for the conversion
    return ApfloatNum.valueOf(apfloatValue());
  }

  @Override
  public Apfloat apfloatValue() {
    if (!Double.isFinite(value)) {
      // Apfloat has no representation for an infinity or a NaN, and its constructor answers a
      // NumberFormatException that nothing in the arbitrary precision paths expects. Well over a
      // hundred methods on this class reach here - digamma, the Bessel and Fresnel family, the
      // elliptic integrals - and each of them wants the same thing when the value cannot be
      // represented: leave the expression alone. Raising it as a Symja exception gets that for all
      // of them at once, because EvalEngine.evalASTBuiltinFunction already turns one into a
      // message and an unevaluated result. Where a function has a known limit at infinity it is
      // handled before reaching here, as FresnelS and AiryAi are.
      throw new SymjaMathException(
          "cannot convert " + value + " into an arbitrary precision number");
    }
    return new Apfloat(value);
  }

  @Override
  public IInexactNumber asin() {
    // https://github.com/Hipparchus-Math/hipparchus/issues/128
    if (value > 1.0) {
      return F.complexNum(Complex.valueOf(value, -0.0).asin());
    } else if (value < -1.0) {
      return F.complexNum(Complex.valueOf(value, 0.0).asin());
    }
    return valueOf(Math.asin(value));
  }

  @Override
  public IInexactNumber atan() {
    return valueOf(Math.atan(value));
  }

  @Override
  public IExpr besselI(IExpr arg2) {
    IExpr reflected = besselReflected(arg2, true);
    if (reflected.isPresent()) {
      return reflected;
    }
    if (arg2 instanceof INumber) {
      if (arg2 instanceof IReal) {
        try {
          if (arg2 instanceof Num) {
            return F.num(DMath.besselI(value, ((Num) arg2).value));
          } else {
            Apfloat besselI = EvalEngine.getApfloatDouble().besselI(apfloatValue(),
                ((IReal) arg2).apfloatValue());
            return F.num(besselI.doubleValue());
          }
        } catch (LossOfPrecisionException lopex) {
          // no digit of the value is left
          return F.NIL;
        } catch (ArithmeticException | ApfloatRuntimeException are) {
          // result would be complex exception
        }
      }
      return ComplexNum.besselComplexNum(S.BesselI, this, (INumber) arg2);
    }
    return INum.super.besselI(arg2);
  }

  /**
   * <code>BesselJ</code> or <code>BesselI</code> of this order, which is no integer, and a negative
   * machine number: <code>E^(I*Pi*v)</code> times the function of the positive number. The series
   * for a complex argument cancels for a large order - <code>BesselI(100.5, -30.0)</code> was
   * <code>10^37</code> instead of <code>10^-40</code>.
   *
   * @return {@link F#NIL} if the argument is no negative machine number, or the order an integer
   */
  @SuppressFBWarnings(value = "FE_FLOATING_POINT_EQUALITY",
      justification = "exact zeros of Cos(Pi*v) and Sin(Pi*v) at half-integer v")
  private IExpr besselReflected(IExpr arg2, boolean modified) {
    if (!(arg2 instanceof Num) || !(((Num) arg2).value < 0.0) || value == Math.rint(value)
        || !Double.isFinite(value)) {
      return F.NIL;
    }
    IExpr positive = modified ? besselI(F.num(-((Num) arg2).value))
        : besselJ(F.num(-((Num) arg2).value));
    if (!(positive instanceof Num) || !Double.isFinite(((Num) positive).value)) {
      return F.NIL;
    }
    final double magnitude = ((Num) positive).value;
    // Cos(Pi*v) and Sin(Pi*v) from v modulo 2, exact where one of them is zero
    final double r = value - 2.0 * Math.floor(value / 2.0);
    final double cos = r == 0.5 || r == 1.5 ? 0.0 : Math.cos(Math.PI * r);
    final double sin = r == 0.5 ? 1.0 : r == 1.5 ? -1.0 : Math.sin(Math.PI * r);
    return F.complexNum(magnitude * cos, magnitude * sin);
  }

  @Override
  public IExpr besselJ(IExpr arg2) {
    IExpr reflected = besselReflected(arg2, false);
    if (reflected.isPresent()) {
      return reflected;
    }
    if (arg2 instanceof INumber) {
      if (arg2 instanceof IReal) {
        try {
          if (arg2 instanceof Num) {
            return F.num(DMath.besselJ(value, ((Num) arg2).value));
          } else {
            Apfloat besselJ = EvalEngine.getApfloatDouble().besselJ(apfloatValue(),
                ((IReal) arg2).apfloatValue());
            return F.num(besselJ.doubleValue());
          }
        } catch (LossOfPrecisionException lopex) {
          if ("lossOfPrecision".equals(lopex.getLocalizationKey())) {
            return F.NIL;
          }
        } catch (ArithmeticException | ApfloatRuntimeException are) {
          // result would be complex exception
        }
      }
      Complex series = ComplexNum.besselMachineSeries(S.BesselJ, new Complex(value), (INumber) arg2);
      if (series != null) {
        return F.complexNum(series);
      }
      try {
        Apcomplex besselJ = DMath.besselComplex(S.BesselJ, this, (INumber) arg2);
        return ComplexNum.machine(besselJ);
      } catch (LossOfPrecisionException lopex) {
        if ("lossOfPrecision".equals(lopex.getLocalizationKey())) {
          return F.NIL;
        }
      } catch (ArithmeticException | ApfloatRuntimeException are) {
        return Errors.printMessage(S.BesselJ, are);
      }
    }
    return INum.super.besselJ(arg2);
  }

  @Override
  public IExpr besselK(IExpr arg2) {
    if (arg2 instanceof INumber) {
      if (arg2 instanceof IReal) {
        try {
          if (arg2 instanceof Num) {
            return F.num(DMath.besselK(value, ((Num) arg2).value));
          } else {
            Apfloat besselK = EvalEngine.getApfloatDouble().besselK(apfloatValue(),
                ((IReal) arg2).apfloatValue());
            return F.num(besselK.doubleValue());
          }
        } catch (LossOfPrecisionException lopex) {
          // no digit of the value is left
          return F.NIL;
        } catch (ArithmeticException | ApfloatRuntimeException are) {
          // result would be complex exception
        }
      }
      return ComplexNum.besselComplexNum(S.BesselK, this, (INumber) arg2);
    }
    return INum.super.besselK(arg2);
  }

  @Override
  public IExpr besselY(IExpr arg2) {
    if (arg2 instanceof INumber) {
      if (arg2 instanceof IReal) {
        try {
          if (arg2 instanceof Num) {
            return F.num(DMath.besselY(value, ((Num) arg2).value));
          } else {
            Apfloat besselY = EvalEngine.getApfloatDouble().besselY(apfloatValue(),
                ((IReal) arg2).apfloatValue());
            return F.num(besselY.doubleValue());
          }
        } catch (LossOfPrecisionException lopex) {
          // no digit of the value is left
          return F.NIL;
        } catch (ArithmeticException | ApfloatRuntimeException are) {
          // result would be complex exception
        }
      }
      return ComplexNum.besselComplexNum(S.BesselY, this, (INumber) arg2);
    }
    return INum.super.besselY(arg2);
  }

  @Override
  public IExpr beta(IExpr b) {
    if (b instanceof IReal) {
      try {
        if (b instanceof Num) {
          final double beta = DMath.beta(value, ((Num) b).value);
          if (Double.isInfinite(beta)) {
            // beyond the double range: the precision of Exp of its logarithm, as for Gamma(x)
            return ApfloatNum.machineOrPromotedByLog(
                EvalEngine.getApfloatDouble().beta(apfloatValue(), ((Num) b).apfloatValue()));
          }
          return F.num(beta);
        } else {
          Apfloat beta =
              EvalEngine.getApfloatDouble().beta(apfloatValue(), ((IReal) b).apfloatValue());
          return F.num(beta.doubleValue());
        }
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    if (b instanceof INumber) {
      try {
        Apcomplex beta =
            EvalEngine.getApfloatDouble().beta(apfloatValue(), ((INumber) b).apcomplexValue());
        return ComplexNum.machine(beta);
      } catch (ArithmeticException | NumericComputationException e) {
        // java.lang.ArithmeticException: Beta is infinite
      }
    }
    return INum.super.beta(b);
  }

  @Override
  public IExpr beta(IExpr a, IExpr b) {
    if (a instanceof IReal && b instanceof IReal) {
      try {
        if (a instanceof Num && b instanceof Num) {
          return F.num(DMath.beta(value, ((Num) a).value, ((Num) b).value));
        } else {
          Apfloat xf = apfloatValue();
          Apfloat af = ((IReal) a).apfloatValue();
          Apfloat bf = ((IReal) b).apfloatValue();
          if (!(xf.signum() == 0 && af.signum() < 0 && !af.isInteger()
              || xf.signum() < 0 && !af.isInteger())) {
            Apfloat beta = EvalEngine.getApfloatDouble().beta(xf, af, bf);
            return F.num(beta.doubleValue());
          }
        }
      } catch (ArithmeticException | NumericComputationException ex) {
        if (isDivisionByZeroAny(ex)) {
          return F.ComplexInfinity;
        }
        // try as computation with complex numbers
      }
    }
    if (a instanceof INumber && b instanceof INumber) {
      try {
        Apcomplex beta = EvalEngine.getApfloatDouble().beta(apcomplexValue(),
            ((INumber) a).apcomplexValue(), ((INumber) b).apcomplexValue());
        return ComplexNum.machine(beta);
      } catch (ArithmeticException | NumericComputationException aex) {
        if (isDivisionByZeroAny(aex)) {
          return F.ComplexInfinity;
        }
      }
    }
    return INum.super.beta(a, b);
  }

  @Override
  public IExpr beta(IExpr x2, IExpr a, IExpr b) {
    if (x2 instanceof IReal && a instanceof IReal && b instanceof IReal) {
      try {
        if (x2 instanceof Num && a instanceof Num && b instanceof Num) {
          return F.num(DMath.beta(value, ((Num) x2).value, ((Num) a).value, ((Num) b).value));
        } else {
          Apfloat x1f = apfloatValue();
          Apfloat x2f = ((IReal) x2).apfloatValue();
          Apfloat af = ((IReal) a).apfloatValue();
          Apfloat bf = ((IReal) b).apfloatValue();
          if (!((x1f.signum() == 0 || x2f.signum() == 0) && af.signum() < 0 && !af.isInteger()
              || (x1f.signum() < 0 || x2f.signum() < 0) && !af.isInteger())) {
            Apfloat beta = EvalEngine.getApfloatDouble().beta(x1f, x2f, af, bf);
            return F.num(beta.doubleValue());
          }
        }
      } catch (ArithmeticException | NumericComputationException ex) {
        if (isDivisionByZeroAny(ex)) {
          return F.ComplexInfinity;
        }
      }
    }
    if (x2 instanceof INumber && a instanceof INumber && b instanceof INumber) {
      try {
        Apcomplex beta =
            EvalEngine.getApfloatDouble().beta(apcomplexValue(), ((INumber) x2).apcomplexValue(),
                ((INumber) a).apcomplexValue(), ((INumber) b).apcomplexValue());
        return ComplexNum.machine(beta);
      } catch (NumericComputationException aex) {
      } catch (ArithmeticException aex) {
        if (isDivisionByZeroAny(aex)) {
          return F.ComplexInfinity;
        }
      }
    }
    return INum.super.beta(x2, a, b);
  }

  /** {@inheritDoc} */
  @Override
  public IInteger ceilFraction() {
    try {
      // the integer which the double is, also beyond the range of a long
      return F.ZZ(DoubleMath.roundToBigInteger(value, java.math.RoundingMode.CEILING));
    } catch (ArithmeticException ae) {
      ArgumentTypeException.throwArg(this, F.Ceiling(this));
    }
    return null;
  }

  @Override
  public IExpr chebyshevT(IExpr arg2) {
    if (arg2 instanceof INumber) {
      if (arg2 instanceof IReal) {
        try {
          Apfloat chebyshevT = EvalEngine.getApfloatDouble().chebyshevT(apfloatValue(),
              ((IReal) arg2).apfloatValue());
          return F.num(chebyshevT.doubleValue());
        } catch (ArithmeticException | ApfloatRuntimeException are) {

        }
      }
      try {
        Apcomplex chebyshevT = EvalEngine.getApfloatDouble().chebyshevT(apfloatValue(),
            ((INumber) arg2).apcomplexValue());
        return ComplexNum.machine(chebyshevT);
      } catch (ArithmeticException | ApfloatRuntimeException are) {
        return Errors.printMessage(S.ChebyshevT, are);
      }
    }
    return INum.super.chebyshevT(arg2);
  }

  @Override
  public IExpr chebyshevU(IExpr arg2) {
    if (arg2 instanceof INumber) {
      if (arg2 instanceof IReal) {
        try {
          Apfloat chebyshevU = EvalEngine.getApfloatDouble().chebyshevU(apfloatValue(),
              ((IReal) arg2).apfloatValue());
          return F.num(chebyshevU.doubleValue());
        } catch (ArithmeticException | ApfloatRuntimeException are) {

        }
      }
      try {
        Apcomplex chebyshevU = EvalEngine.getApfloatDouble().chebyshevU(apfloatValue(),
            ((INumber) arg2).apcomplexValue());
        return ComplexNum.machine(chebyshevU);
      } catch (ArithmeticException | ApfloatRuntimeException are) {
        return Errors.printMessage(S.ChebyshevU, are);
      }
    }
    return INum.super.chebyshevU(arg2);
  }

  /** {@inheritDoc} */
  @Override
  public int compareAbsValueToOne() {
    double temp = Math.abs(value);
    return Double.compare(temp, 1.0);
  }

  public int compareTo(final double that) {
    // Signed zeros are numerically equal; keep Double.compare's ordering for NaN.
    return value == that ? 0 : Double.compare(value, that);
  }

  /**
   * Compares this expression with the specified expression for order. Returns a negative integer,
   * zero, or a positive integer as this expression is canonical less than, equal to, or greater
   * than the specified expression.
   */
  @Override
  public int compareTo(final IExpr expr) {
    if (expr instanceof Num) {
      return compareTo(((Num) expr).value);
    }
    if (expr.isNumber()) {
      if (expr.isReal()) {
        return RealNumberComparison.order(this, (IReal) expr);
      }
      if (expr.isInexactNumber()) {
        // the same order from both sides: by the real part, then by the size of the imaginary part
        return -expr.compareTo(this);
      }
      int c = this.compareTo(((INumber) expr).re());
      if (c != 0) {
        return c;
      }
      IExpr im = expr.im();
      return im.isPositive() ? -1 : im.isNegative() ? 1 : IExpr.compareHierarchy(this, expr);
    }
    return IExpr.compareHierarchy(this, expr);
  }

  @Override
  public ComplexNum complexNumValue() {
    // double precision complex number
    return ComplexNum.valueOf(value, 0.0);
  }

  @Override
  public int complexSign() {
    return (int) Math.signum(value);
  }

  @Override
  public Complex complexValue() {
    // double precision complex number
    return new Complex(value);
  }

  @Override
  public IExpr copy() {
    return this;
  }

  @Override
  public INum cos() {
    PrecisionLoss.periodicMachine(value);
    return valueOf(Math.cos(value));
  }

  @Override
  public INum cosh() {
    return valueOf(Math.cosh(value));
  }

  @Override
  public IExpr coshIntegral() {
    // Chi is real only for a positive argument; Chi(-x) is Chi(x)+I*Pi
    if (value != 0.0 && ExponentialIntegrals.isSupported(value)) {
      double chi = ExponentialIntegrals.coshIntegral(Math.abs(value));
      if (!Double.isNaN(chi)) {
        return value > 0.0 ? valueOf(chi) : F.complexNum(chi, Math.PI);
      }
    }
    return F.complexReduced(GammaJS.coshIntegral(new Complex(value)));
    // try {
    // if (isNonNegativeResult()) {
    // Apfloat coshIntegral = EvalEngine.getApfloatDouble().coshIntegral(apfloatValue());
    // return F.num(coshIntegral.doubleValue());
    // }
    // } catch (ArithmeticException aex) {
    // // java.lang.ArithmeticException: Result would be complex
    // }
    // Apcomplex coshIntegral = EvalEngine.getApfloatDouble().coshIntegral(apcomplexValue());
    // return ComplexNum.machine(coshIntegral);
  }

  @Override
  public IExpr cosIntegral() {
    // Ci is real only for a positive argument - Ci(-x) carries an imaginary Pi - so the Complex
    // route still serves the rest. Where the real one applies it is accurate to 4e-14 against
    // Apfloat at 40 digits, where the Complex route reaches only 2e-7.
    if (value != 0.0 && ExponentialIntegrals.isSupported(value)) {
      // Ci(-x) is Ci(x)+I*Pi
      double ci = ExponentialIntegrals.cosIntegral(Math.abs(value));
      if (!Double.isNaN(ci)) {
        return value > 0.0 ? valueOf(ci) : F.complexNum(ci, Math.PI);
      }
    }
    if (Double.isFinite(value) && !ExponentialIntegrals.isSupported(value)) {
      // a large argument: the expansion which keeps the phase; Ci(-x) is Ci(x)+I*Pi
      final double ci = ExponentialIntegrals.sinCosIntegralOfLarge(Math.abs(value))[1];
      return value > 0.0 ? valueOf(ci) : F.complexNum(ci, Math.PI);
    }
    return F.complexReduced(GammaJS.cosIntegral(new Complex(value)));
    // try {
    // if (isNonNegativeResult()) {
    // Apfloat cosIntegral = EvalEngine.getApfloatDouble().cosIntegral(apfloatValue());
    // return F.num(cosIntegral.doubleValue());
    // }
    // } catch (ArithmeticException aex) {
    // // java.lang.ArithmeticException: Result would be complex
    // }
    // Apcomplex cosIntegral = EvalEngine.getApfloatDouble().cosIntegral(apcomplexValue());
    // return ComplexNum.machine(cosIntegral);
  }

  @Override
  public IInexactNumber dawsonF() {
    try {
      // with the asymptotic series for a large argument, where the product of the two
      // exponentials loses every digit
      return valueOf(org.matheclipse.external.apfloat.ApfloatDawsonMath
          .dawsonF(new Apfloat(new java.math.BigDecimal(value), ParserConfig.MACHINE_PRECISION + 4))
          .doubleValue());
    } catch (ArithmeticException | ApfloatRuntimeException aae) {
      //
    }
    Apcomplex dawsonF = EvalEngine.getApfloatDouble().dawsonF(apcomplexValue());
    return ComplexNum.machine(dawsonF);
  }

  /** {@inheritDoc} */
  @Override
  public IExpr dec() {
    return valueOf(value - 1.0);
  }

  /** {@inheritDoc} */
  @Override
  public long determinePrecision(boolean postParserProcessing) {
    return ParserConfig.MACHINE_PRECISION;
  }

  @Override
  public IExpr digamma() {
    try {
      double doubleDigamma = GammaJS.digamma(value);
      if (Double.isFinite(doubleDigamma)) {
        return F.num(doubleDigamma);
      }
      Apfloat digamma = EvalEngine.getApfloatDouble().digamma(apfloatValue());
      return F.num(digamma.doubleValue());
    } catch (ArithmeticException | NumericComputationException aex) {
    }
    return INum.super.digamma();
  }

  @Override
  public INum divide(final INum val) {
    if (val instanceof Num) {
      return valueOf(value / ((Num) val).value);
    }
    if (val instanceof ApfloatNum) {
      Apfloat arg2 = ((ApfloatNum) val).apfloatValue();
      return F.num(EvalEngine.getApfloat().divide(apfloatValue(), arg2));
    }
    return valueOf(value / val.getRealPart());
  }

  @Override
  public IReal divideBy(IReal that) {
    if (that instanceof Num) {
      return valueOf(value / ((Num) that).value);
    }
    if (that instanceof ApfloatNum) {
      return apfloatNumValue().divide(that.apfloatNumValue());
    }
    return valueOf(value / that.doubleValue());
  }

  @Override
  public double doubleValue() {
    return value;
  }

  @Override
  public IExpr ellipticE() {
    if (value <= 1.0) {
      try {
        return F.num(DMath.ellipticE(value));
      } catch (ArithmeticException aex) {
        //
      }
    }
    Apcomplex ellipticE = EvalEngine.getApfloatDouble().ellipticE(apcomplexValue());
    return ComplexNum.machine(ellipticE);
  }

  @Override
  public IExpr ellipticK() {
    if (value <= 1.0) {
      try {
        return F.num(DMath.ellipticK(value));
      } catch (ArithmeticException aex) {
        //
      }
    }
    Apcomplex ellipticK = ApcomplexEllipticMath.ellipticK(
        ApfloatNum.apfloatOf(value, EvalEngine.getApfloatDouble().precision()));
    return ComplexNum.machine(ellipticK);
  }

  @Override
  public boolean equals(final Object other) {
    if (this == other) {
      return true;
    }
    if (other instanceof Num) {
      final Num c = (Num) other;
      return Double.compare(value, c.value) == 0;
    }
    return false;
  }

  @Override
  public boolean equalsInt(final int i) {
    return F.isNumIntValue(value, i);
  }

  @Override
  public IExpr erf() {
    try {
      double doubleErf = DMath.erf(value);
      if (Double.isFinite(doubleErf)) {
        return F.num(doubleErf);
      }
      Apfloat erf = EvalEngine.getApfloatDouble().erf(apfloatValue());
      return F.num(erf.doubleValue());
    } catch (OverflowException of) {
      // return Underflow? https://github.com/mtommila/apfloat/issues/38
      return F.Overflow();
    } catch (ArithmeticException | NumericComputationException e) {
      e.printStackTrace();
    }
    // Apfloat erf = EvalEngine.getApfloatDouble().erf(apfloatValue());
    // return F.num(erf.doubleValue());
    return INum.super.erf();
  }

  @Override
  public IExpr erfc() {
    try {
      double doubleErfc = DMath.erfc(value);
      if (Double.isFinite(doubleErfc)) {
        return F.num(doubleErfc);
      }
      Apfloat erfc = EvalEngine.getApfloatDouble().erfc(apfloatValue());
      return F.num(erfc.doubleValue());
    } catch (OverflowException of) {
      // return Underflow? https://github.com/mtommila/apfloat/issues/38
      return F.Overflow();
    } catch (ArithmeticException | NumericComputationException e) {
      e.printStackTrace();
    }
    return INum.super.erfc();
  }

  @Override
  public IExpr erfi() {
    try {
      // double doubleErfi = org.hipparchus.special.Erf.erfInv(value);
      // if (Double.isFinite(doubleErfi)) {
      // return F.num(doubleErfi);
      // }
      return F.num(DMath.erfi(value));
    } catch (OverflowException of) {
      // return Underflow? https://github.com/mtommila/apfloat/issues/38
      return F.Overflow();
    } catch (ArithmeticException | NumericComputationException e) {
      e.printStackTrace();
    }
    return INum.super.erfi();
    // Apfloat erfi = EvalEngine.getApfloatDouble().erfi(apfloatValue());
    // return F.num(erfi.doubleValue());
  }

  @Override
  public INumber evalNumber() {
    return this;
  }

  @Override
  public IReal evalReal() {
    return this;
  }

  @Override
  public IExpr evaluate(EvalEngine engine) {
    if (Double.isNaN(value)) {
      return S.Indeterminate;
    }
    if (engine.isNumericMode() && engine.isArbitraryMode()) {
      return ApfloatNum.valueOf(value);
    }
    return F.NIL;
  }

  @Override
  public INumber evaluatePrecision(EvalEngine engine) {
    return this;
  }

  @Override
  public INum exp() {
    double exp = Math.exp(value);
    // if (Double.isInfinite(exp)) {
    // throw OverflowException();
    // }
    return valueOf(exp);
  }

  @Override
  public IExpr expIntegralE(IExpr z) {
    if (value >= 1.0 && value <= 1000.0 && value == Math.rint(value) && z instanceof Num) {
      double x = ((Num) z).value;
      if (x > 0.0 && x <= 700.0) {
        // E_n of a real argument for an integer n: the real kernel is within a few ulp, the
        // apfloat route below costs some ten thousand times as much
        double en = ExponentialIntegrals.expIntegralE((int) value, x);
        if (!Double.isNaN(en)) {
          return F.num(en);
        }
      }
    }
    if (z instanceof INumber) {
      // the double routine has from no to ten correct digits for an argument beyond a few units
      INumber zn = (INumber) z;
      try {
        return expIntegralEValue(zn, ApcomplexExpIntegralMath
            .expIntegralE(EvalEngine.getApfloatDouble(), apfloatValue(), zn.apcomplexValue()));
      } catch (ArithmeticException | ApfloatRuntimeException e) {
        Errors.rethrowsInterruptException(e);
      }
      Complex c = GammaJS.expIntegralE(complexValue(), zn.complexValue());
      return zn.imDoubleValue() == 0.0 && (zn.reDoubleValue() > 0.0 || c.getImaginary() == 0.0)
          ? F.num(c.getReal())
          : F.complexNum(c);
    }
    return INum.super.expIntegralE(z);
  }

  /**
   * The machine number for the value of <code>ExpIntegralE(n, z)</code> with a real <code>n</code>.
   *
   * <p>
   * It is a real number only on the real axis: for <code>z&gt;0</code>, and for <code>z&lt;0</code>
   * if the imaginary part is zero, which is the case for a non-positive integer <code>n</code>. An
   * imaginary part is never dropped for its size: it can be as small as the whole value, as in
   * <code>ExpIntegralE(1, 33.5-7.5*I) = 1.1*10^-17+I*7.9*10^-17</code>, or small against the real
   * part on the cut, as in <code>ExpIntegralE(30, -0.5)</code>.
   *
   * <p>
   * A value below the smallest machine number is <code>0.0</code>, with the message
   * <code>General::munfl</code> for <code>Exp</code> of its logarithm.
   */
  private static IInexactNumber expIntegralEValue(INumber z, Apcomplex value) {
    final boolean real = z.imDoubleValue() == 0.0
        && (z.reDoubleValue() > 0.0 || value.imag().signum() == 0);
    final double re = value.real().doubleValue();
    final double im = real ? 0.0 : value.imag().doubleValue();
    if (re == 0.0 && im == 0.0 && !(real ? value.real() : value).isZero()) {
      Apcomplex log = ApcomplexMath.log(real ? value.real() : value);
      EvalEngine.get().machineUnderflow()
          .report(F.function(S.Exp, real ? F.num(log.real().doubleValue())
              : F.complexNum(log.real().doubleValue(), log.imag().doubleValue())), true);
    }
    return real ? F.num(re) : F.complexNum(re, im);
  }

  @Override
  public IExpr expIntegralEi() {
    // Ei is real for every non-zero real argument. The Complex route below loses four digits on
    // the negative side (measured 4.9e-4 at x = -14.7 against Apfloat at 40 digits); the real
    // implementation stays at 3e-14.
    if (value != 0.0 && ExponentialIntegrals.isSupported(value)) {
      double ei = ExponentialIntegrals.expIntegralEi(value);
      if (!Double.isNaN(ei)) {
        return valueOf(ei);
      }
    }
    return F.complexReduced(GammaJS.expIntegralEi(new Complex(value)));
    // return valueOf(EvalEngine.getApfloatDouble().expIntegralEi(apfloatValue()).doubleValue());
  }

  @Override
  public IExpr factorial() {
    if (isMathematicalIntegerNegative()) {
      return F.CComplexInfinity;
    }
    final double factorial = factorial(value);
    if (!Double.isFinite(factorial) && value > 0.0 && Double.isFinite(value)) {
      // Infinity, or NaN for a very large x
      // beyond the double range: Gamma(1+x) with its promoted value and precision; 1+x is exact,
      // x+1.0 is x itself from 2^53 on
      return gammaOutOfRange(new Apfloat(new java.math.BigDecimal(value)).add(Apfloat.ONE));
    }
    return valueOf(factorial);
  }

  @Override
  public IExpr fibonacci(IExpr arg2) {
    if (arg2 instanceof IReal) {
      try {
        return valueOf(EvalEngine.getApfloatDouble()
            .fibonacci(apfloatValue(), ((IReal) arg2).apfloatValue()).doubleValue());
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    if (arg2 instanceof INumber) {
      try {
        Apcomplex fibonacci = EvalEngine.getApfloatDouble().fibonacci(apfloatValue(),
            ((INumber) arg2).apcomplexValue());
        return ComplexNum.machine(fibonacci);
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    return INum.super.fibonacci(arg2);
  }

  /** {@inheritDoc} */
  @Override
  public IInteger floorFraction() {
    try {
      return F.ZZ(DoubleMath.roundToBigInteger(value, java.math.RoundingMode.FLOOR));
    } catch (ArithmeticException ae) {
      ArgumentTypeException.throwArg(this, F.Floor(this));
    }
    return null;
  }

  /** {@inheritDoc} */
  @Override
  public IReal fractionalPart() {
    return F.num(getRealPart() % 1);
  }

  @Override
  public IExpr fresnelC() {
    // NOT GammaJS.fresnelC: despite living in the numerics package that is a thin wrapper over
    // EvalEngine.getApfloat() - the FULL precision helper - and measures ~258ms against ~27ms for
    // the Apfloat call it would replace. FresnelIntegrals is a real double implementation and
    // costs 0.1us.
    if (FresnelIntegrals.isSupported(value)) {
      double fresnelC = FresnelIntegrals.fresnelC(value);
      if (!Double.isNaN(fresnelC)) {
        return valueOf(fresnelC);
      }
    }
    if (Double.isFinite(value) && !FresnelIntegrals.isSupported(value)) {
      // a large argument: the expansion with the exact phase Pi*x^2/2
      return valueOf(FresnelIntegrals.fresnelCSOfLarge(value)[0]);
    }
    try {
      Apfloat fresnelC = EvalEngine.getApfloatDouble().fresnelC(apfloatValue());
      return F.num(fresnelC.doubleValue());
    } catch (LossOfPrecisionException lpe) {
      return valueOf(fresnelLimit(value));
    }
  }

  /**
   * The value a Fresnel integral has once its oscillating part can no longer be placed.
   *
   * <p>
   * Both integrals are <code>&plusmn;1/2 - trig(Pi*x^2/2)/(Pi*x) + O(x^-3)</code>, so they
   * approach <code>1/2</code> from above and below as <code>x</code> grows. Apfloat answers a
   * {@link LossOfPrecisionException} once it cannot produce an accurate digit, which for these is
   * the same condition as the phase <code>Pi*x^2/2</code> being undetermined: <code>x^2</code> has
   * outrun the resolution of a double, so the sign of the correction is unknowable and the centre
   * of the oscillation is the best available answer. This is not a discontinuity bolted on at the
   * failure point. Symja already answers exactly <code>0.5</code> below it, from
   * <code>|x| = 10^6</code> upwards, and Mathematica answers <code>0.5</code> above it.
   *
   * @param x the argument, whose sign the limit follows
   * @return <code>0.5</code> or <code>-0.5</code>
   */
  private static double fresnelLimit(double x) {
    return x < 0.0 ? -0.5 : 0.5;
  }

  @Override
  public IExpr fresnelS() {
    // see fresnelC
    if (FresnelIntegrals.isSupported(value)) {
      double fresnelS = FresnelIntegrals.fresnelS(value);
      if (!Double.isNaN(fresnelS)) {
        return valueOf(fresnelS);
      }
    }
    if (Double.isFinite(value) && !FresnelIntegrals.isSupported(value)) {
      return valueOf(FresnelIntegrals.fresnelCSOfLarge(value)[1]);
    }
    try {
      Apfloat fresnelS = EvalEngine.getApfloatDouble().fresnelS(apfloatValue());
      return F.num(fresnelS.doubleValue());
    } catch (LossOfPrecisionException lpe) {
      return valueOf(fresnelLimit(value));
    }
  }

  /** {@inheritDoc} */
  @Override
  public String fullFormString() {
    return fullFormString(value);
  }

  @Override
  public IExpr gamma() {
    // the pole at zero itself: Gamma(1.0*^-20) is 1.0*^20
    if (value == 0.0 || isMathematicalIntegerNegative()) {
      return F.CComplexInfinity;
    }
    double doubleGamma = org.hipparchus.special.Gamma.gamma(value);
    // zero: a negative argument whose value may still be a (subnormal) machine number
    if (Double.isFinite(doubleGamma) && doubleGamma != 0.0) {
      return F.num(doubleGamma);
    }
    if (!Double.isFinite(value)) {
      return value > 0.0 ? F.CInfinity : S.Indeterminate;
    }
    // all digits of the double: rounded to 16 digits, -1.0*^15-0.5 became a negative integer
    return gammaOutOfRange(new Apfloat(new java.math.BigDecimal(value)));
    // return INum.super.gamma();
  }

  /**
   * <code>Gamma(x)</code> of the exact value <code>x</code> of a machine number (or of one plus
   * it), whose value is out of the double range. Above the range it is an arbitrary precision
   * number whose precision is the one of <code>Exp(LogGamma(x))</code>: the absolute error of the
   * logarithm becomes the relative error of the value, so <code>Log10(Abs(LogGamma(x)))</code>
   * digits are lost, as for <code>Exp</code> of a large machine number. <code>Gamma(200.0)</code>
   * has the precision <code>13.02</code>. Below the range it is the machine underflow
   * <code>0.0</code>.
   */
  private static IExpr gammaOutOfRange(Apfloat x) {
    final org.apfloat.FixedPrecisionApfloatHelper helper = EvalEngine.getApfloatDouble();
    if (x.scale() <= 1 && x.precision() > helper.precision() + 20) {
      // a subnormal or a number next to a pole has hundreds of exact digits; the gamma function
      // needs the helper's digits and the ones which tell the distance to the next pole
      x = x.precision(helper.precision() + 20);
    }
    try {
      Apfloat gamma = ApfloatNum.gammaOfLarge(x, helper);
      if (x.signum() < 0 && ApfloatMath.abs(gamma).compareTo(new Apfloat(1)) < 0) {
        // 0.0 below the machine range, as a machine underflow; a value above the range near a
        // pole is promoted
        return F.num(gamma.doubleValue());
      }
      // CPD-OFF numeric special-function dispatch per number type
      return ApfloatNum.machineOrPromotedByLog(gamma);
    } catch (OverflowException of) {
      // Gamma(x) = Pi/(Sin(Pi*x)*Gamma(1-x)): a negative x whose Gamma(1-x) overflows underflows
      return x.signum() > 0 ? F.Overflow() : F.CD0;
    } catch (ArithmeticException | NumericComputationException are) {
      return Errors.printMessage(S.Gamma, are, EvalEngine.get());
    }
  }

  /**
   * The upper incomplete gamma function with the precision of the <code>helper</code>.
   * <code>E^(-z)</code> of a large <code>z</code> loses as many digits as <code>z</code> has before
   * the decimal point, so these are carried in addition. The arguments are taken as they are
   * written; pass the numbers of a machine value with all their digits.
   */
  static Apcomplex incompleteGamma(Apcomplex a, Apcomplex z,
      org.apfloat.FixedPrecisionApfloatHelper helper) {
    final double magnitude =
        Math.max(Math.abs(z.real().doubleValue()), Math.abs(z.imag().doubleValue()));
    if (magnitude > 100.0 && Double.isFinite(magnitude)) {
      final long digits = helper.precision() + 4L + (long) Math.ceil(Math.log10(magnitude));
      return new org.apfloat.FixedPrecisionApfloatHelper(digits)
          .gamma(a.precision(digits), z.precision(digits)).precision(helper.precision());
    }
    return helper.gamma(a, z);
  }

  /** The number with all binary digits of the machine parts of <code>c</code>. */
  static Apcomplex exactBinary(Complex c) {
    return new Apcomplex(new Apfloat(new java.math.BigDecimal(c.getReal()), 60L),
        new Apfloat(new java.math.BigDecimal(c.getImaginary()), 60L));
  }

  @Override
  public IExpr gamma(IExpr x) {
    if (isZero() && x.isZero()) {
      return F.CInfinity;
    }
    if (x instanceof IReal) {
      if (isPositive() && x.isPositive()) {
        if (!(x.isNegative() && !(isMathematicalIntegerNonNegative() && !isZero()))) {
          try {
            Apfloat gamma =
                EvalEngine.getApfloatDouble().gamma(apfloatValue(), ((IReal) x).apfloatValue());
            return F.num(gamma.doubleValue());
          } catch (ArithmeticException | NumericComputationException e) {
          // CPD-ON
            // try as computation with complex numbers
            if (Config.SHOW_STACKTRACE) {
              e.printStackTrace();
            }
          }
        }
      }
    }
    try {
      if (x instanceof INumber) {
        final Apcomplex z = ((INumber) x).apcomplexValue();
        Apcomplex gamma = x.isMachineNumber()
            ? incompleteGamma(exactBinary(evalfc()),
                exactBinary(((INumber) x).evalfc()), EvalEngine.getApfloatDouble())
            : EvalEngine.getApfloatDouble().gamma(apcomplexValue(), z);
        if (x.isReal() && x.isPositive() && gamma.imag().signum() == 0) {
          // a real order and a positive argument: Gamma(0.0, 1.0) is a real number
          return F.num(gamma.real().doubleValue());
        }
        return ComplexNum.machine(gamma);
      }
    } catch (OverflowException oe) {
      // an intermediate value beyond the exponent range: no value, no message
      return F.NIL;
    } catch (ArithmeticException | NumericComputationException are) {
      if (Config.SHOW_STACKTRACE) {
        are.printStackTrace();
      }
      return Errors.printMessage(S.Gamma, are, EvalEngine.get());
    // CPD-OFF numeric special-function dispatch per number type
    }
    return INum.super.gamma(x);
  }

  @Override
  public IExpr gamma(IExpr x0, IExpr x1) {
    if (isZero()) {
      if (x0.isZero()) {
        return F.CComplexInfinity;
      }
      if (x1.isZero()) {
        return F.CNInfinity;
      }
    }
    if (x0 instanceof IReal && x1 instanceof IReal) {
      try {
      // CPD-ON
        Apfloat gamma = EvalEngine.getApfloatDouble().gamma(apfloatValue(),
            ((IReal) x0).apfloatValue(), ((IReal) x1).apfloatValue());
        return F.num(gamma.doubleValue());
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      // CPD-OFF numeric special-function dispatch per number type
      }
    }
    if (x0 instanceof INumber && x1 instanceof INumber) {
      try {
        Apcomplex gamma = EvalEngine.getApfloatDouble().gamma(apcomplexValue(),
            ((INumber) x0).apcomplexValue(), ((INumber) x1).apcomplexValue());
        return ComplexNum.machine(gamma);
      } catch (ArithmeticException | NumericComputationException are) {
        return Errors.printMessage(S.Gamma, are, EvalEngine.get());
      }
    }
    return INum.super.gamma(x0, x1);
    // CPD-ON
  }

  @Override
  public IExpr gegenbauerC(IExpr arg2) {
    if (arg2 instanceof IReal) {
      try {
        return valueOf(EvalEngine.getApfloatDouble()
            .gegenbauerC(apfloatValue(), ((IReal) arg2).apfloatValue()).doubleValue());
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    if (arg2 instanceof INumber) {
      try {
        Apcomplex gegenbauerC = EvalEngine.getApfloatDouble().gegenbauerC(apfloatValue(),
            ((INumber) arg2).apcomplexValue());
        return ComplexNum.machine(gegenbauerC);
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    return INum.super.gegenbauerC(arg2);
  }

  @Override
  public IExpr gegenbauerC(IExpr arg2, IExpr arg3) {
    if (arg2 instanceof IReal && arg3 instanceof IReal) {
      try {
        return valueOf(EvalEngine.getApfloatDouble().gegenbauerC(apfloatValue(),
            ((IReal) arg2).apfloatValue(), ((IReal) arg3).apfloatValue()).doubleValue());
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    if (arg2 instanceof INumber && arg3 instanceof INumber) {
      try {
        Apcomplex gegenbauerC = EvalEngine.getApfloatDouble().gegenbauerC(apfloatValue(),
            ((INumber) arg2).apcomplexValue(), ((INumber) arg3).apcomplexValue());
        return ComplexNum.machine(gegenbauerC);
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    return INum.super.gegenbauerC(arg2, arg3);
  }

  @Override
  public IExpr getAddendum() {
    return zero();
  }

  @Override
  public Num getPi() {
    return F.num(Math.PI);
  }

  @Override
  public double getRealPart() {
    double temp = value;
    if (temp == (-0.0)) {
      temp = 0.0;
    }
    return temp;
  }

  @Override
  public IExpr harmonicNumber() {
    if (value >= 1.0 && value <= 24.0) {
      int intValue = toIntDefault();
      if (intValue > 0 && intValue <= 24) {
        return F.num(HARMONIC_NUMBERS[intValue - 1]);
      }
    }
    return F.num(DMath.harmonicNumber(value));
  }

  @Override
  public IExpr harmonicNumber(IExpr r) {
    if (r instanceof INumber) {
      // Zeta(r) - Zeta(r, n+1) cancels the digits of the pole for r near 1 and those of n near 0:
      // more of them are needed there
      org.apfloat.FixedPrecisionApfloatHelper h = EvalEngine.getApfloatDouble();
      Apfloat n = apfloatValue();
      final boolean cancels = r instanceof IReal
          && (Math.abs(doubleValue()) < 0.01 || Math.abs(((IReal) r).doubleValue() - 1.0) < 0.01);
      if (cancels) {
        final long digits = 40L;
        h = new org.apfloat.FixedPrecisionApfloatHelper(digits);
        n = new Apfloat(new java.math.BigDecimal(doubleValue()), digits);
        r = F.num(new Apfloat(new java.math.BigDecimal(((IReal) r).doubleValue()), digits));
      }
      if (r instanceof IReal) {
        if (this.isGE(F.C1) || r.isInteger()) {
          try {
            Apfloat harmonicNumber = h.harmonicNumber(n, ((IReal) r).apfloatValue());
            return F.num(harmonicNumber.doubleValue());
          } catch (ArithmeticException | NumericComputationException aex) {

          }
        }
      }
      try {
        Apcomplex harmonicNumber = h.harmonicNumber(n, ((INumber) r).apcomplexValue());
        if (r instanceof IReal && doubleValue() > -1.0 && harmonicNumber.imag().signum() == 0) {
          return F.num(harmonicNumber.real().doubleValue());
        }
        return ComplexNum.machine(harmonicNumber);
      } catch (ArithmeticException | NumericComputationException aex) {

      }
    }
    return INum.super.harmonicNumber(r);
  }

  @Override
  public final int hashCode() {
    if (Double.isNaN(value)) {
      return 11;
    }
    return 37 * 17 * MathUtils.hash(value);
    // return Double.hashCode(fDouble);
  }

  @Override
  public ISymbol head() {
    return S.Real;
  }

  @Override
  public IExpr hermiteH(IExpr arg2) {
    if (arg2 instanceof INumber) {
      if (arg2 instanceof IReal) {
        try {
          Apfloat hermiteH =
              EvalEngine.getApfloatDouble().hermiteH(apfloatValue(), ((IReal) arg2).apfloatValue());
          return F.num(hermiteH.doubleValue());
        } catch (ArithmeticException | NumericComputationException are) {

        }
      }
      try {
        Apcomplex hermiteH = EvalEngine.getApfloatDouble().hermiteH(apfloatValue(),
            ((INumber) arg2).apcomplexValue());
        return ComplexNum.machine(hermiteH);
      } catch (ArithmeticException | NumericComputationException are) {

      }
    }
    return INum.super.hermiteH(arg2);
  }

  @Override
  public boolean isDoubleNumber() {
    return true;
  }

  @Override
  public boolean isNonFiniteDoubleNumber() {
    return !Double.isFinite(value);
  }

  @Override
  public int hierarchy() {
    return DOUBLEID;
  }

  /** Largest argument of <code>Hypergeometric0F1</code> given to the arbitrary precision routine. */
  static final double MAX_ARBITRARY_PRECISION_0F1 = 64.0;

  /** Largest argument of <code>Hypergeometric1F1</code> given to the arbitrary precision routine. */
  static final double MAX_ARBITRARY_PRECISION_1F1 = 40.0;

  /** The double as an arbitrary precision number with all its binary digits. */
  static Apfloat exactApfloat(double d, long digits) {
    return new Apfloat(new java.math.BigDecimal(d), digits);
  }

  /**
   * An arbitrary precision evaluation for a machine result whose series cancels: the working
   * precision is raised by 20 digits until two evaluations agree to the digits of a double (the
   * cancellation of a value next to a zero isn't known in advance).
   *
   * @param evaluation the value at the given number of digits
   * @param digits the first working precision
   * @return <code>null</code> if no two evaluations up to 300 digits agree
   */
  static Apcomplex agreeingEvaluation(java.util.function.LongFunction<Apcomplex> evaluation,
      long digits) {
    Apcomplex previous = evaluation.apply(digits);
    for (long d = digits + 20; d <= 300; d += 20) {
      Apcomplex next = evaluation.apply(d);
      Apfloat size = ApcomplexMath.abs(next);
      if (size.signum() == 0 ? ApcomplexMath.abs(previous).signum() == 0
          : ApcomplexMath.abs(next.subtract(previous)).doubleValue() <= 1.0e-17
              * size.doubleValue()) {
        return next;
      }
      previous = next;
    }
    return null;
  }

  @Override
  public IExpr hypergeometric0F1(IExpr arg2) {
    if (arg2 instanceof Num) {
      // a large negative argument: the Bessel function with the phase of 2*Sqrt(-x)
      double oscillating = DMath.hypergeometric0F1OfLargeNegative(value, ((Num) arg2).value);
      if (!Double.isNaN(oscillating)) {
        return F.num(oscillating);
      }
      double z = ((Num) arg2).value;
      double series = KummerM.hypergeometric0F1(value, z);
      if (!Double.isNaN(series)) {
        return F.num(series);
      }
      if (Math.abs(z) <= MAX_ARBITRARY_PRECISION_0F1 && (!F.isNumIntValue(value) || value > 0)) {
        // the series cancels about E^(2*Sqrt(-z)) for a negative z: as many more digits; beyond
        // the limit the arbitrary precision routine costs tens of milliseconds and the routines
        // below, accurate relative to the amplitude of the oscillation, are taken
        long digits = 20 + (z < 0.0 ? (long) (2.0 * Math.sqrt(-z) / Math.log(10.0)) : 0);
        try {
          final double a = value;
          Apcomplex exact = agreeingEvaluation(d -> new FixedPrecisionApfloatHelper(d)
              .hypergeometric0F1(exactApfloat(a, d), exactApfloat(z, d)), digits);
          if (exact != null) {
            return F.num(exact.real().doubleValue());
          }
        } catch (ArithmeticException | ApfloatRuntimeException e) {
          Errors.rethrowsInterruptException(e);
          // the routines below
        }
      }
    }
    if (arg2 instanceof INumber) {
      Complex guarded = HypergeometricJS.guardedSeries(new Complex[0],
          new Complex[] {new Complex(value)}, arg2.evalfc());
      if (guarded != null) {
        return guarded.getImaginary() == 0.0 ? F.num(guarded.getReal()) : F.complexNum(guarded);
      }
    }
    if (!F.isNumIntValue(value) || value > 0) {
      double arg2Double = arg2.evalfNaN();
      if (!Double.isNaN(arg2Double)) {
        try {
          return F.num(HypergeometricJS.hypergeometric0F1(value, arg2Double));
        } catch (RuntimeException e) {
          Errors.rethrowsInterruptException(e);
          // try as computation with complex numbers
        }
      }
    }
    try {
      return F.complexNum(
          HypergeometricJS.hypergeometric0F1(new Complex(value), ((ComplexNum) arg2).evalfc()));
    } catch (RuntimeException e) {
      Errors.rethrowsInterruptException(e);
      // try as computation with complex numbers
    }
    return INum.super.hypergeometric0F1(arg2);
  }

  @Override
  public IExpr hypergeometric0F1Regularized(IExpr arg2) {
    if (arg2 instanceof IReal) {
      try {
        Apfloat hypergeometric0f1Regularized = EvalEngine.getApfloatDouble()
            .hypergeometric0F1Regularized(apfloatValue(), ((IReal) arg2).apfloatValue());
        return F.num(hypergeometric0f1Regularized.doubleValue());
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    if (arg2 instanceof INumber) {
      Apcomplex hypergeometric0f1Regularized = EvalEngine.getApfloatDouble()
          .hypergeometric0F1Regularized(apfloatValue(), ((INumber) arg2).apcomplexValue());
      return ComplexNum.machine(hypergeometric0f1Regularized);

    }
    return INum.super.hypergeometric0F1Regularized(arg2);
  }

  @Override
  public IExpr hypergeometric1F1(IExpr arg2, IExpr arg3) {
    double arg2Double = arg2.evalfNaN();
    double arg3Double = arg3.evalfNaN();
    if (arg2 instanceof Num && arg3 instanceof Num) {
      // the double kernel returns NaN where it can't reach its accuracy
      double m = KummerM.hypergeometric1F1(value, arg2Double, arg3Double);
      if (!Double.isNaN(m)) {
        return F.num(m);
      }
    }
    if (arg2 instanceof INumber && arg3 instanceof INumber) {
      Complex guarded = HypergeometricJS.guardedSeries(new Complex[] {new Complex(value)},
          new Complex[] {arg2.evalfc()}, arg3.evalfc());
      if (guarded != null) {
        return guarded.getImaginary() == 0.0 ? F.num(guarded.getReal()) : F.complexNum(guarded);
      }
      if (arg2 instanceof Num && arg3 instanceof Num
          && Math.abs(arg3Double) <= MAX_ARBITRARY_PRECISION_1F1) {
        // the series cancels about E^|z|: as many more digits
        long digits = 20 + (long) (Math.abs(arg3Double) / Math.log(10.0));
        try {
          final double a = value;
          Apcomplex m = agreeingEvaluation(d -> new FixedPrecisionApfloatHelper(d)
              .hypergeometric1F1(exactApfloat(a, d), exactApfloat(arg2Double, d),
                  exactApfloat(arg3Double, d)), digits);
          if (m != null) {
            return m.imag().signum() == 0 ? F.num(m.real().doubleValue())
                : ComplexNum.machine(m);
          }
        } catch (ArithmeticException | ApfloatRuntimeException e) {
          Errors.rethrowsInterruptException(e);
          // a pole, or no convergence: the double routines below
        }
      }
    }
    if (!Double.isNaN(arg2Double) && !Double.isNaN(arg3Double)) {
      try {
        return F.num(HypergeometricJS.hypergeometric1F1(value, //
            arg2Double, //
            arg3Double));
      } catch (RuntimeException e) {
        Errors.rethrowsInterruptException(e);
        // try as computation with complex numbers
      }
    }

    try {
      return F.complexNum(HypergeometricJS.hypergeometric1F1(new Complex(value), //
          arg2.evalfc(), //
          arg3.evalfc()));
    } catch (RuntimeException e) {
      Errors.rethrowsInterruptException(e);
      // try as computation with complex numbers
    }
    return INum.super.hypergeometric1F1(arg2, arg3);
  }

  @Override
  public IExpr hypergeometric1F1Regularized(IExpr arg2, IExpr arg3) {
    if (arg2 instanceof IReal && arg3 instanceof IReal) {
      try {
        Apfloat hypergeometric1F1Regularized =
            EvalEngine.getApfloatDouble().hypergeometric1F1Regularized(apfloatValue(),
                ((IReal) arg2).apfloatValue(), ((IReal) arg3).apfloatValue());
        return F.num(hypergeometric1F1Regularized.doubleValue());
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    if (arg2 instanceof INumber && arg3 instanceof INumber) {
      Apcomplex hypergeometric1F1Regularized =
          EvalEngine.getApfloatDouble().hypergeometric1F1Regularized(apcomplexValue(),
              ((INumber) arg2).apcomplexValue(), ((INumber) arg3).apcomplexValue());
      return ComplexNum.machine(hypergeometric1F1Regularized);
    }
    return INum.super.hypergeometric1F1Regularized(arg2, arg3);
  }

  @Override
  public IExpr hypergeometric2F1(IExpr arg2, IExpr arg3, IExpr arg4) {
    if (arg2 instanceof IReal && arg3 instanceof IReal && arg4 instanceof IReal) {
      try {
        Apfloat hypergeometric2f1 = EvalEngine.getApfloatDouble().hypergeometric2F1(apfloatValue(),
            ((IReal) arg2).apfloatValue(), ((IReal) arg3).apfloatValue(),
            ((IReal) arg4).apfloatValue());
        return F.num(hypergeometric2f1.doubleValue());
      } catch (ArithmeticException | NumericComputationException ex) {
        if (isDivisionByZeroAny(ex)) {
          return F.ComplexInfinity;
        }
        // try as computation with complex numbers
      }
    }
    if (arg2 instanceof INumber && arg3 instanceof INumber && arg4 instanceof INumber) {
      try {
        Apcomplex hypergeometric2f1 = EvalEngine.getApfloatDouble().hypergeometric2F1(
            apcomplexValue(), ((INumber) arg2).apcomplexValue(), ((INumber) arg3).apcomplexValue(),
            ((INumber) arg4).apcomplexValue());
        return ComplexNum.machine(hypergeometric2f1);
      } catch (ArithmeticException | NumericComputationException aex) {
        if (isDivisionByZeroAny(aex)) {
          return F.ComplexInfinity;
        }
      }
    }
    return INum.super.hypergeometric2F1(arg2, arg3, arg4);
    // try {
    // return F.num(HypergeometricJS.hypergeometric2F1(value, //
    // arg2.evalf(), //
    // arg3.evalf(), //
    // arg4.evalf()));
    // } catch (RuntimeException e) {
    // // try as computation with complex numbers
    // }
    //
    // try {
    // return F.complexNum(HypergeometricJS.hypergeometric2F1(new Complex(value), //
    // arg2.evalfc(), //
    // arg3.evalfc(), //
    // arg4.evalfc()));
    // } catch (RuntimeException e) {
    // // try as computation with complex numbers
    // }
    // return INum.super.hypergeometric2F1(arg2, arg3, arg4);
  }

  @Override
  public IExpr hypergeometric2F1Regularized(IExpr arg2, IExpr arg3, IExpr arg4) {
    if (arg2 instanceof IReal && arg3 instanceof IReal && arg4 instanceof IReal) {
      try {
        Apfloat hypergeometric2F1Regularized = EvalEngine.getApfloatDouble()
            .hypergeometric2F1Regularized(apfloatValue(), ((IReal) arg2).apfloatValue(),
                ((IReal) arg3).apfloatValue(), ((IReal) arg4).apfloatValue());
        return F.num(hypergeometric2F1Regularized.doubleValue());
      } catch (ArithmeticException | NumericComputationException ex) {
        if (isDivisionByZeroAny(ex)) {
          return F.ComplexInfinity;
        }
        // try as computation with complex numbers
      }
    }
    // CPD-OFF numeric special-function dispatch per number type
    if (arg2 instanceof INumber && arg3 instanceof INumber && arg4 instanceof INumber) {
      try {
        Apcomplex hypergeometric2F1Regularized = EvalEngine.getApfloatDouble()
            .hypergeometric2F1Regularized(apcomplexValue(), ((INumber) arg2).apcomplexValue(),
                ((INumber) arg3).apcomplexValue(), ((INumber) arg4).apcomplexValue());
        return ComplexNum.machine(hypergeometric2F1Regularized);
      } catch (NumericComputationException ex) {
        // org.apfloat.OverflowException: Apfloat disk file storage is disabled
      }
    }
    return INum.super.hypergeometric2F1Regularized(arg2, arg3, arg4);
    // CPD-ON
  }

  @Override
  public IExpr hypergeometricU(IExpr arg2, IExpr arg3) {
    if (arg2 instanceof Num && arg3 instanceof Num) {
      // the double kernel returns NaN where it can't reach its accuracy; then apfloat takes over
      double u = TricomiU.hypergeometricU(value, ((Num) arg2).value, ((Num) arg3).value);
      if (!Double.isNaN(u)) {
        return F.num(u);
      }
    }
    try {
      Apcomplex hypergeometricU = HypergeometricUWorkaround.hypergeometricU(
          EvalEngine.getApfloatDouble(), apcomplexValue(), ((INumber) arg2).apcomplexValue(),
          ((INumber) arg3).apcomplexValue());
      if (arg2.isReal() && arg3.isReal() && hypergeometricU.imag().signum() == 0) {
        // real parameters and a real argument: a real value (z > 0) stays real
        return F.num(hypergeometricU.real().doubleValue());
      }
      return ComplexNum.machine(hypergeometricU);
    } catch (ArithmeticException aex) {
      if (isDivisionByZeroAny(aex)) {
        return F.ComplexInfinity;
      }
    }
    return INum.super.hypergeometricU(arg2, arg3);

    // try {
    // return F.complexNum(HypergeometricJS.hypergeometricU(new Complex(value), //
    // arg2.evalfc(), //
    // arg3.evalfc()));
    // } catch (RuntimeException e) {
    // // try as computation with complex numbers
    // }
    // return INum.super.hypergeometricU(arg2, arg3);
  }

  /** {@inheritDoc} */
  @Override
  public IReal im() {
    return F.CD0;
  }

  @Override
  public double imDoubleValue() {
    return 0.0;
  }

  /** {@inheritDoc} */
  @Override
  public IExpr inc() {
    return valueOf(value + 1.0);
  }

  /** {@inheritDoc} */
  @Override
  public IInteger integerPart() {
    // CPD-OFF numeric special-function dispatch per number type
    return isNegative() ? ceilFraction() : floorFraction();
  }

  @Override
  public CharSequence internalFormString(boolean symbolsAsFactoryMethod, int depth) {
    SourceCodeProperties p = SourceCodeProperties.stringFormProperties(symbolsAsFactoryMethod);
    return internalJavaString(p, depth, x -> null);
  }

  @Override
  public CharSequence internalJavaString(SourceCodeProperties properties, int depth,
      Function<ISymbol, ? extends CharSequence> variables) {
    String prefix = SourceCodeProperties.getPrefixF(properties);
    StringBuilder javaForm = new StringBuilder(prefix);
    if (isZero()) {
    // CPD-ON
      return javaForm.append("CD0");
    } else if (isOne()) {
      return javaForm.append("CD1");
    } else if (isMinusOne()) {
      return javaForm.append("CND1");
    }
    return javaForm.append("num(").append(value).append(")");
  }

  @Override
  public CharSequence internalScalaString(boolean symbolsAsFactoryMethod, int depth) {
    SourceCodeProperties p = SourceCodeProperties.scalaFormProperties(symbolsAsFactoryMethod);
    return internalJavaString(p, depth, x -> null);
  }

  @Override
  public int intValue() {
    return (int) value;
  }

  @Override
  public Num inverse() {
    if (isOne()) {
      return this;
    }
    return valueOf(1 / value);
  }

  @Override
  public IExpr inverseErf() {
    if (-1.0 < value && value < 1.0) {
      double erfInv = org.hipparchus.special.Erf.erfInv(value);
      if (Double.isFinite(erfInv)) {
        return Num.valueOf(erfInv);
      }
      Apfloat inverseErf = EvalEngine.getApfloatDouble().inverseErf(apfloatValue());
      return F.num(inverseErf.doubleValue());
    }
    return INum.super.inverseErf();
  }

  @Override
  public IExpr inverseErfc() {
    if (0.0 < value && value < 2.0) {
      double erfcInv = DMath.inverseErfc(value);
      if (Double.isFinite(erfcInv)) {
        return Num.valueOf(erfcInv);
      }
      Apfloat inverseErfc = EvalEngine.getApfloatDouble().inverseErfc(apfloatValue());
      return F.num(inverseErfc.doubleValue());
    }
    return INum.super.inverseErfc();
  }

  /** {@inheritDoc} */
  @Override
  public boolean isE() {
    return F.isZero(value - Math.E);
  }

  @Override
  public boolean isFinite() {
    return Double.isFinite(value);
  }

  /** {@inheritDoc} */
  @Override
  public final boolean isIndeterminate() {
    return Double.isNaN(value);
  }

  @Override
  public boolean isInexactNumber() {
    return Double.isFinite(value);
  }

  @Override
  public boolean isInfinite() {
    return Double.isInfinite(value);
  }

  @Override
  public boolean isMathematicalIntegerNegative() {
    return DoubleMath.isMathematicalInteger(value) && value < 0.0;
  }

  @Override
  public boolean isMathematicalIntegerNonNegative() {
    return DoubleMath.isMathematicalInteger(value) && value >= 0.0;
  }

  /** {@inheritDoc} */
  @Override
  public boolean isMinusOne() {
    return F.isZero(value + 1.0);
  }

  @Override
  public boolean isNaN() {
    return Double.isNaN(value);
  }

  /** {@inheritDoc} */
  @Override
  public boolean isNegative() {
    return value < 0.0;
  }

  /** {@inheritDoc} */
  @Override
  public boolean isNonNegative() {
    return value >= 0.0;
  }

  /** {@inheritDoc} */
  @Override
  public boolean isNumEqualInteger(IInteger value) throws ArithmeticException {
    return F.isNumEqualInteger(this.value, value);
  }

  /** {@inheritDoc} */
  @Override
  public boolean isNumEqualRational(IRational value) throws ArithmeticException {
    return F.isNumEqualRational(this.value, value);
  }

  /** {@inheritDoc} */
  @Override
  public boolean isNumIntValue() {
    return F.isNumIntValue(value);
  }

  /** {@inheritDoc} */
  @Override
  public boolean isOne() {
    return F.isZero(value - 1.0);
  }

  /** {@inheritDoc} */
  @Override
  public boolean isPi() {
    return F.isZero(value - Math.PI);
  }

  /** {@inheritDoc} */
  @Override
  public boolean isPositive() {
    return value > 0.0;
  }

  /** {@inheritDoc} */
  @Override
  public boolean isRationalValue(IRational value) {
    return F.isZero(this.value - value.doubleValue());
  }

  @Override
  public boolean isSame(IExpr expression) {
    if (expression instanceof Num) {
      final Num c = (Num) expression;
      return F.isAlmostSame(value, c.value);
    }
    return false;
  }

  @Override
  public boolean isSame(IExpr expression, double epsilon) {
    if (expression instanceof Num) {
      return F.isZero(value - ((Num) expression).value, epsilon);
    }
    return false;
  }

  /** {@inheritDoc} */
  @Override
  public boolean isZero() {
    return value == 0.0;
  }

  @Override
  public boolean isFuzzyZero() {
    return F.isZero(value, Config.DOUBLE_TOLERANCE);
  }

  @Override
  public boolean isZero(double tolerance) {
    return F.isZero(value, tolerance);
  }

  @Override
  public IExpr jacobiP(IExpr arg2, IExpr arg3, IExpr arg4) {
    if (arg2 instanceof IReal && arg3 instanceof IReal && arg4 instanceof IReal) {
      try {
        Apfloat jacobiP =
            EvalEngine.getApfloatDouble().jacobiP(apfloatValue(), ((IReal) arg2).apfloatValue(),
                ((IReal) arg3).apfloatValue(), ((IReal) arg4).apfloatValue());
        return F.num(jacobiP.doubleValue());
      } catch (ArithmeticException | NumericComputationException ex) {
        // try as computation with complex numbers
      }
    }
    if (arg2 instanceof INumber && arg3 instanceof INumber && arg4 instanceof INumber) {
      try {
        Apcomplex jacobiP = EvalEngine.getApfloatDouble().jacobiP(apcomplexValue(),
            ((INumber) arg2).apcomplexValue(), ((INumber) arg3).apcomplexValue(),
            ((INumber) arg4).apcomplexValue());
        return ComplexNum.machine(jacobiP);
      } catch (ArithmeticException | NumericComputationException aex) {
        //
      }
    }
    return INum.super.jacobiP(arg2, arg3, arg4);
  }

  @Override
  public IExpr laguerreL(IExpr arg2) {
    if (arg2 instanceof IReal) {
      try {
        return valueOf(EvalEngine.getApfloatDouble()
            .laguerreL(apfloatValue(), ((IReal) arg2).apfloatValue()).doubleValue());
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    if (arg2 instanceof INumber) {
      try {
        Apcomplex laguerreL = EvalEngine.getApfloatDouble().laguerreL(apfloatValue(),
            ((INumber) arg2).apcomplexValue());
        return ComplexNum.machine(laguerreL);
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    return INum.super.laguerreL(arg2);
  }

  @Override
  public IExpr laguerreL(IExpr arg2, IExpr arg3) {
    if (arg2 instanceof IReal && arg3 instanceof IReal) {
      try {
        return valueOf(EvalEngine.getApfloatDouble()
            .laguerreL(apfloatValue(), ((IReal) arg2).apfloatValue(), ((IReal) arg3).apfloatValue())
            .doubleValue());
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    if (arg2 instanceof INumber && arg3 instanceof INumber) {
      try {
        Apcomplex laguerreL = EvalEngine.getApfloatDouble().laguerreL(apfloatValue(),
            ((INumber) arg2).apcomplexValue(), ((INumber) arg3).apcomplexValue());
        return ComplexNum.machine(laguerreL);
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    return INum.super.laguerreL(arg2, arg3);
  }

  @Override
  public long leafCountSimplify() {
    return 2;
  }

  @Override
  public IExpr legendreP(IExpr arg2) {
    if (arg2 instanceof IReal) {
      try {
        return valueOf(EvalEngine.getApfloatDouble()
            .legendreP(apfloatValue(), ((IReal) arg2).apfloatValue()).doubleValue());
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    if (arg2 instanceof INumber) {
      try {
        Apcomplex legendreP = EvalEngine.getApfloatDouble().legendreP(apfloatValue(),
            ((INumber) arg2).apcomplexValue());
        return ComplexNum.machine(legendreP);
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    return INum.super.legendreP(arg2);
  }

  @Override
  public IExpr legendreP(IExpr arg2, IExpr arg3) {
    if (arg2 instanceof IReal && arg3 instanceof IReal) {
      try {
        return valueOf(EvalEngine.getApfloatDouble()
            .legendreP(apfloatValue(), ((IReal) arg2).apfloatValue(), ((IReal) arg3).apfloatValue())
            .doubleValue());
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    if (arg2 instanceof INumber && arg3 instanceof INumber) {
      try {
        Apcomplex legendreP = EvalEngine.getApfloatDouble().legendreP(apfloatValue(),
            ((INumber) arg2).apcomplexValue(), ((INumber) arg3).apcomplexValue());
        return ComplexNum.machine(legendreP);
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    return INum.super.legendreP(arg2, arg3);
  }

  @Override
  public IExpr legendreQ(IExpr arg2) {
    if (arg2 instanceof IReal) {
      try {
        return valueOf(EvalEngine.getApfloatDouble()
            .legendreQ(apfloatValue(), ((IReal) arg2).apfloatValue()).doubleValue());
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    if (arg2 instanceof INumber) {
      try {
        Apcomplex legendreQ = EvalEngine.getApfloatDouble().legendreQ(apfloatValue(),
            ((INumber) arg2).apcomplexValue());
        return ComplexNum.machine(legendreQ);
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    return INum.super.legendreQ(arg2);
  }


  @Override
  public IExpr legendreQ(IExpr arg2, IExpr arg3) {
    if (arg2 instanceof IReal && arg3 instanceof IReal) {
      try {
        return valueOf(EvalEngine.getApfloatDouble()
            .legendreQ(apfloatValue(), ((IReal) arg2).apfloatValue(), ((IReal) arg3).apfloatValue())
            .doubleValue());
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    if (arg2 instanceof INumber && arg3 instanceof INumber) {
      try {
        Apcomplex legendreQ = EvalEngine.getApfloatDouble().legendreQ(apfloatValue(),
            ((INumber) arg2).apcomplexValue(), ((INumber) arg3).apcomplexValue());
        return ComplexNum.machine(legendreQ);
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    return INum.super.legendreQ(arg2, arg3);
  }

  @Override
  public IInexactNumber barnesG() {
    // ~50ms through Apfloat against 0.3us here. BarnesG reports NaN outside its measured range -
    // beyond the double overflow at about x=26, and far down the negative axis - which routes
    // those to the fall-back below.
    if (BarnesG.isSupportedG(value)) {
      double barnesG = BarnesG.barnesG(value);
      if (!Double.isNaN(barnesG)) {
        return valueOf(barnesG);
      }
    }
    try {
      return valueOf(EvalEngine.getApfloatDouble().barnesG(apfloatValue()).doubleValue());
    } catch (ApfloatArithmeticException aae) {
      //
    }
    Apcomplex barnesG = EvalEngine.getApfloatDouble().barnesG(apcomplexValue());
    return ComplexNum.machine(barnesG);
  }

  @Override
  public IInexactNumber logBarnesG() {
    // see barnesG. Only a positive argument is taken here: log G is not real on the negative axis,
    // where G alternates sign between its zeros, so those keep the Apcomplex path below.
    if (BarnesG.isSupportedLogG(value)) {
      double logBarnesG = BarnesG.logBarnesG(value);
      if (!Double.isNaN(logBarnesG)) {
        return valueOf(logBarnesG);
      }
    }
    try {
      return valueOf(EvalEngine.getApfloatDouble().logBarnesG(apfloatValue()).doubleValue());
    } catch (ApfloatArithmeticException aae) {

    }
    Apcomplex logBarnesG = EvalEngine.getApfloatDouble().logBarnesG(apcomplexValue());
    return ComplexNum.machine(logBarnesG);
  }

  @Override
  public IInexactNumber log() {
    if (isNegative()) {
      return ComplexNum.valueOf(new Complex(value).log());
    }
    return valueOf(PrecisionLoss.machineLogarithm(Math.log(value)));
  }

  @Override
  public IExpr log(final IExpr base) {
    if (base instanceof INumber) {
      if (base instanceof IReal) {
        if (isNegative()) {
          return ComplexNum.valueOf(value).log(ComplexNum.valueOf(base.evalfc()));
        }
        return valueOf(Math.log(value) / Math.log(base.evalfNaN()));
      }
      return ComplexNum.valueOf(value).log(ComplexNum.valueOf(base.evalfc()));
    }
    return INum.super.log(base);
  }

  @Override
  public IExpr logGamma() {
    if (isPositive()) {
      double doubleLoggamma = org.hipparchus.special.Gamma.logGamma(value);
      if (Double.isFinite(doubleLoggamma)) {
        return F.num(doubleLoggamma);
      }
      Apfloat logGamma = EvalEngine.getApfloatDouble().logGamma(apfloatValue());
      return F.num(logGamma.doubleValue());
    }
    try {
      Apcomplex logGamma = EvalEngine.getApfloatDouble().logGamma(apcomplexValue());
      return ComplexNum.machine(logGamma);
    } catch (ApfloatArithmeticException aaex) {
      String localizationKey = aaex.getLocalizationKey();
      if ("logGamma.ofZero".equals(localizationKey)) {
        return F.CInfinity;
      }
      if ("logGamma.ofNegativeInteger".equals(localizationKey)) {
        return F.CInfinity;
      }
      aaex.printStackTrace();
    }
    return INum.super.logGamma();
  }

  @Override
  public IExpr logIntegral() {
    if (value > 0.0 && value != 1.0) {
      // ExpIntegralEi(Log(x)), where that function has the precision of a double: the complex
      // routine below has 10 digits
      final double log = Math.log(value);
      if (ExponentialIntegrals.isSupported(log)) {
        final double li = ExponentialIntegrals.expIntegralEi(log);
        if (Double.isFinite(li)) {
          return valueOf(li);
        }
      }
    }
    return F.complexReduced(GammaJS.logIntegral(new Complex(value)));
    // try {
    // if (isNonNegativeResult()) {
    // Apfloat logIntegral = EvalEngine.getApfloatDouble().logIntegral(apfloatValue());
    // return F.num(logIntegral.doubleValue());
    // }
    // } catch (ArithmeticException | NumericComputationException ex) {
    // // java.lang.ArithmeticException: Result would be complex
    // }
    // Apcomplex logIntegral = EvalEngine.getApfloatDouble().logIntegral(apcomplexValue());
    // return ComplexNum.machine(logIntegral);
  }

  @Override
  public IExpr logisticSigmoid() {
    if (Math.abs(value) > 746.0) {
      // E^(-x) is beyond the range of a double, and the limit is reached in all digits
      return F.num(value > 0.0 ? 1.0 : 0.0);
    }
    try {
      Apfloat logisticSigmoid = EvalEngine.getApfloatDouble().logisticSigmoid(apfloatValue());
      return F.num(logisticSigmoid.doubleValue());
    } catch (NumericComputationException ex) {
    }
    Apcomplex logisticSigmoid = EvalEngine.getApfloatDouble().logisticSigmoid(apcomplexValue());
    return ComplexNum.machine(logisticSigmoid);
  }

  public long longValue() {
    return (long) value;
  }

  public double minus(final double that) {
    return value - that;
  }

  @Override
  public INum multiply(final INum val) {
    if (val instanceof Num) {
      return valueOf(value * ((Num) val).value);
    }
    if (val instanceof ApfloatNum) {
      return F
          .num(EvalEngine.getApfloat().multiply(apfloatValue(), ((ApfloatNum) val).apfloatValue()));
    }
    return valueOf(value * val.getRealPart());
  }

  @Override
  public IReal multiply(final IReal val) {
    if (val instanceof INum) {
      return multiply((INum) val);
    }
    return val.multiply(this);
  }

  @Override
  public Num negate() {
    return valueOf(-value);
  }

  @Override
  public Num numValue() {
    return this;
  }

  @Override
  public INum numericValue() {
    return this;
  }

  @Override
  public INum one() {
    return F.CD1;
  }

  @Override
  public IReal opposite() {
    return valueOf(-value);
  }

  public double plus(final double that) {
    return value + that;
  }

  /** A rational number beyond the double range as an arbitrary precision number. */
  private static ApfloatNum promoted(IRational that) {
    return ApfloatNum.promoted(that.toBigNumerator(), that.toBigDenominator());
  }

  @Override
  public IExpr plus(final IExpr that) {
    if (that instanceof INumber) {
      return plus((INumber) that);
    }
    return INum.super.plus(that);
  }

  @Override
  public IInexactNumber plus(final IInexactNumber that) {
    if (that instanceof Num) {
      return valueOf(value + ((Num) that).value);
    }
    if (that instanceof ComplexNum) {
      return ComplexNum.valueOf(value).add((ComplexNum) that);
    }
    if (that instanceof ApfloatNum) {
      // the sum is commutative: this machine number is the binary number it is, also if it was
      // written with other decimal digits, and the result is a machine number if it can be one
      return ((ApfloatNum) that).plus(this);
    }
    if (that instanceof ApcomplexNum) {
      if (((ApcomplexNum) that).isSignificanceTracked()) {
        // the error of the number carries on
        return ((ApcomplexNum) that).plus(this);
      }
      return ApcomplexNum
          .machineResult(apcomplexNumValue().add(((ApcomplexNum) that).apcomplexNumValue()));
    }
    throw new java.lang.ArithmeticException();
  }

  @Override
  public INumber plus(final INumber that) {
    if (that instanceof IInexactNumber) {
      return plus((IInexactNumber) that);
    }
    if (that instanceof IRational && Double.isInfinite(that.evalfNaN())) {
      // an exact number beyond the double range is no Infinity
      return ApfloatNum.machineOrPromoted(
          apfloatNumValue().add(promoted((IRational) that)).apfloatValue());
    }
    if (that instanceof IReal) {
      return Num.valueOf(value + that.evalfNaN());
    }
    if (that instanceof ComplexSym) {
      return F.complexNum(new Complex(value).add(that.evalfc()));
    }
    throw new java.lang.ArithmeticException();
  }

  @Override
  public IExpr pochhammer(IExpr arg2) {
    if (arg2 instanceof INumber) {
      if (arg2 instanceof INum) {
        if (arg2 instanceof Num) {
          if (DMath.isPochhammerPole(value, ((Num) arg2).value)) {
            return F.CComplexInfinity;
          }
          // large arguments, where a gamma function leaves the range of a double or the two cancel
          double machine = DMath.pochhammerOfLarge(value, ((Num) arg2).value);
          if (!Double.isNaN(machine)) {
            return F.num(machine);
          }
        }
        if (arg2.isDoubleNumber()) {
          try {
            // one apfloat value of machine precision, beyond the double range too: a quotient of
            // two gamma functions beyond the range would carry the precision of each
            return ApfloatNum.machineOrPromoted(EvalEngine.getApfloatDouble()
                .pochhammer(apfloatValue(), ((Num) arg2).apfloatValue()));
          } catch (ArithmeticException | NumericComputationException e) {
            return plus(arg2).gamma().divide(gamma());
          }
        }
        if (arg2 instanceof ApfloatNum) {
          Apfloat pochhammer = EvalEngine.getApfloatDouble().pochhammer(apfloatValue(),
              ((IReal) arg2).apfloatValue());
          return F.num(pochhammer.doubleValue());
        }
      }

      Apcomplex pochhammer = EvalEngine.getApfloatDouble().pochhammer(apfloatValue(),
          ((INumber) arg2).apcomplexValue());
      return ComplexNum.machine(pochhammer);
    }
    return INum.super.pochhammer(arg2);
  }

  @Override
  public IExpr polyGamma(long n) {
    if (n >= 1 && n <= 170 && value > 0.0) {
      Complex machine = HurwitzZetaKernel.polyGamma((int) n, new Complex(value));
      if (machine != null) {
        return F.num(machine.getReal());
      }
    }
    try {
      Apfloat polygamma = EvalEngine.getApfloatDouble().polygamma(n, apfloatValue());
      return F.num(polygamma.doubleValue());
    } catch (ArithmeticException | NumericComputationException aex) {
      if (hasApfloatKey(aex, "polygamma.ofNonpositiveInteger")) {
        return F.ComplexInfinity;
      }
    }
    try {
      Apcomplex polygamma = EvalEngine.getApfloatDouble().polygamma(n, apcomplexValue());
      return ComplexNum.machine(polygamma);
    } catch (ArithmeticException | NumericComputationException aex) {
      if (hasApfloatKey(aex, "polygamma.ofNonpositiveInteger")) {
        return F.ComplexInfinity;
      }
    }
    return INum.super.polyGamma(n);
  }

  @Override
  public IExpr polyLog(IExpr arg2) {
    if (arg2 instanceof INumber) {
      if (arg2 instanceof IReal && ((IReal) arg2).isLE(F.C1)) {
        // NOT ZetaJS.polyLog: that agrees with Apfloat exactly because it IS Apfloat - its double
        // implementation is commented out and it just forwards to getApfloatDouble().polylog.
        // PolyLog is a real double implementation and turns ~74ms into well under a microsecond;
        // it reports NaN wherever its series cancelled, which routes those points to Apfloat.
        double z = ((IReal) arg2).doubleValue();
        if (PolyLog.isSupported(value, z)) {
          double polylog = PolyLog.polyLog(value, z);
          if (!Double.isNaN(polylog) && !Double.isInfinite(polylog)) {
            return F.num(polylog);
          }
        }
        try {
          Apfloat polylog =
              EvalEngine.getApfloatDouble().polylog(apfloatValue(), ((IReal) arg2).apfloatValue());
          return F.num(polylog.doubleValue());
        } catch (ArithmeticException | NumericComputationException e) {
          // java.lang.ArithmeticException: Result would be complex
        }
      }
      if (value == 2.0 && arg2 instanceof IComplexNum) {
        Complex dilog = PolyLog.dilog(new Complex(((IComplexNum) arg2).reDoubleValue(),
            ((IComplexNum) arg2).imDoubleValue()));
        if (dilog != null) {
          return F.complexNum(dilog);
        }
      }
      try {
        Apcomplex polylog = EvalEngine.getApfloatDouble().polylog(apfloatValue(),
            ((INumber) arg2).apcomplexValue());
        if (arg2 instanceof IReal && !((IReal) arg2).isLE(F.C1)) {
          // below the cut x > 1 the imaginary part is -Pi*Log(x)^(s-1)/Gamma(s), which may lie far
          // below the precision of the real part near x == 1
          double imaginary = polyLogImaginaryPartOnCut(((IReal) arg2).doubleValue());
          return imaginary == 0.0 ? F.num(polylog.real().doubleValue())
              : F.complexNum(polylog.real().doubleValue(), imaginary);
        }
        return ComplexNum.machine(polylog);
      } catch (LossOfPrecisionException lope) {
        // Complete loss of precision
      } catch (InfiniteExpansionException iee) {
        // Cannot calculate power to infinite precision
      } catch (ArithmeticException | NumericComputationException ex) {
      }
    }
    return INum.super.polyLog(arg2);
  }

  /**
   * The imaginary part <code>-Pi*Log(x)^(s-1)/Gamma(s)</code> of <code>PolyLog(s, x)</code> of
   * this order <code>s</code> below the branch cut <code>x &gt; 1</code>; <code>0</code> for an
   * order <code>0, -1, -2, ...</code>.
   */
  private double polyLogImaginaryPartOnCut(double x) {
    if (value <= 0.0 && value == Math.rint(value)) {
      return 0.0;
    }
    return -Math.PI * Math.pow(Math.log(x), value - 1.0)
        / org.hipparchus.special.Gamma.gamma(value);
  }

  @Override
  public Num pow(int n) {
    if (n == (-1)) {
      return inverse();
    }
    return valueOf(Math.pow(value, n));
  }


  @Override
  public INum pow(final INum val) {
    if (val instanceof Num) {
      return valueOf(Math.pow(value, ((Num) val).value));
    }
    if (val instanceof ApfloatNum) {
      return F.num(EvalEngine.getApfloat().pow(apfloatValue(), ((ApfloatNum) val).apfloatValue()));
    }
    return valueOf(Math.pow(value, val.getRealPart()));
  }

  @Override
  public IExpr power(final IExpr that) {
    if (that instanceof Num) {
      if (value < 0.0) {
        return ComplexNum.valueOf(value).power(that);
      }
      return valueOf(Math.pow(value, ((Num) that).getRealPart()));
    }
    if (that instanceof ComplexNum) {
      return ComplexNum.valueOf(value).power(that);
    }
    if (that instanceof ApcomplexNum) {
      return F.complexNum(
          EvalEngine.getApfloat().pow(apcomplexValue(), ((ApcomplexNum) that).apcomplexValue()));
    }
    if (that instanceof ApfloatNum) {
      if (value < 0.0) {
        return F.complexNum(
            EvalEngine.getApfloat().pow(apfloatValue(), ((ApfloatNum) that).apcomplexValue()));
      }
      ApfloatNum result = ApfloatNum
          .valueOf(EvalEngine.getApfloat().pow(apfloatValue(), ((ApfloatNum) that).apfloatValue()));
      // a machine base makes a machine number, as in Plus and Times
      return ((ApfloatNum) that).precision() > ParserConfig.MACHINE_PRECISION
          ? ApfloatNum.machineResult(result)
          : result;
    }

    return INum.super.power(that);
  }

  @Override
  public Num power(long n) {
    if (n == (-1L)) {
      return inverse();
    }
    return valueOf(Math.pow(value, n));
  }

  @Override
  public long precision() throws NumericComputationException {
    return 15L;
  }

  /** {@inheritDoc} */
  @Override
  public IReal re() {
    return this;
  }

  @Override
  public Num reciprocal() {
    return inverse();
  }

  @Override
  public double reDoubleValue() {
    return doubleValue();
  }

  @Override
  public Num rootN(int n) {
    return valueOf(Math.pow(value, 1.0 / n));
  }

  @Override
  public IReal roundClosest(IReal multiple) {
    if (multiple.isRational()) {
      return F
          .ZZ(DoubleMath.roundToBigInteger(value / multiple.doubleValue(), Config.ROUNDING_MODE))
          .multiply((IRational) multiple);
    }
    double factor = multiple.doubleValue();
    return F.num(
        DoubleMath.roundToBigInteger(value / factor, Config.ROUNDING_MODE).doubleValue() * factor);
  }

  @Override
  public IInteger roundExpr() {
    return F.ZZ(DoubleMath.roundToBigInteger(value, Config.ROUNDING_MODE));
  }

  @Override
  public Num sign() {
    return F.num((int) Math.signum(value));
  }

  @Override
  public INum sin() {
    PrecisionLoss.periodicMachine(value);
    return valueOf(Math.sin(value));
  }

  @Override
  public INum sinc() {
    if (isZero()) {
      return F.CD1;
    }
    return valueOf(Math.sin(value) / value);
  }

  @Override
  public INum sinh() {
    return valueOf(Math.sinh(value));
  }

  @Override
  public IExpr sinhIntegral() {
    // Shi is odd and real for every real argument
    if (ExponentialIntegrals.isSupported(value)) {
      double shi = ExponentialIntegrals.sinhIntegral(value);
      if (!Double.isNaN(shi)) {
        return valueOf(shi);
      }
    }
    return F.complexReduced(GammaJS.sinhIntegral(new Complex(value)));
    // Apfloat sinhIntegral = EvalEngine.getApfloatDouble().sinhIntegral(apfloatValue());
    // return F.num(sinhIntegral.doubleValue());
  }

  @Override
  public IExpr sinIntegral() {
    // Si is odd and real for every real argument, so the real implementation always applies.
    // Measured against Apfloat at 40 digits it is accurate to 6e-16 where the Complex route
    // below reaches only 3e-10.
    if (ExponentialIntegrals.isSupported(value)) {
      double si = ExponentialIntegrals.sinIntegral(value);
      if (!Double.isNaN(si)) {
        return valueOf(si);
      }
    }
    if (Double.isFinite(value)) {
      // a large argument: the expansion which keeps the phase
      final double si = ExponentialIntegrals.sinCosIntegralOfLarge(Math.abs(value))[0];
      return valueOf(value > 0.0 ? si : -si);
    }
    return F.complexReduced(GammaJS.sinIntegral(new Complex(value)));
    // Apfloat sinIntegral = EvalEngine.getApfloatDouble().sinIntegral(apfloatValue());
    // return F.num(sinIntegral.doubleValue());
  }

  @Override
  public IExpr sqr() {
    return valueOf(value * value);
  }

  @Override
  public IExpr sqrt() {
    if (value < 0.0) {
      org.hipparchus.complex.Complex c = new org.hipparchus.complex.Complex(value);
      return F.complexNum(c.sqrt());
    }
    return valueOf(Math.sqrt(value));
  }

  @Override
  public IExpr struveH(IExpr arg2) {
    double arg2Double = arg2.evalfNaN();
    if (!Double.isNaN(arg2Double)) {
      try {
        return F.num(BesselJS.struveH(value, //
            arg2Double));
      } catch (RuntimeException e) {
        Errors.rethrowsInterruptException(e);
        // try as computation with complex numbers
      }
    }

    try {
      return F.complexNum(BesselJS.struveH(new Complex(value), //
          arg2.evalfc()));
    } catch (RuntimeException e) {
      Errors.rethrowsInterruptException(e);
      // try as computation with complex numbers
    }
    return INum.super.struveH(arg2);
  }

  @Override
  public IExpr struveL(IExpr arg2) {
    double arg2Double = arg2.evalfNaN();
    if (!Double.isNaN(arg2Double)) {
      try {
        return F.num(BesselJS.struveL(value, //
            arg2Double));
      } catch (RuntimeException e) {
        Errors.rethrowsInterruptException(e);
        // try as computation with complex numbers
      }
    }

    try {
      return F.complexNum(BesselJS.struveL(new Complex(value), //
          arg2.evalfc()));
    } catch (RuntimeException e) {
      Errors.rethrowsInterruptException(e);
      // try as computation with complex numbers
    }
    return INum.super.struveL(arg2);
  }

  @Override
  public INum subtract(final INum val) {
    if (val instanceof Num) {
      return valueOf(value - ((Num) val).value);
    }
    if (val instanceof ApfloatNum) {
      Apfloat arg2 = ((ApfloatNum) val).apfloatValue();
      return F.num(EvalEngine.getApfloat().subtract(apfloatValue(), arg2));
    }
    return valueOf(value - val.getRealPart());
  }

  @Override
  public IReal subtractFrom(IReal that) {
    if (that instanceof Num) {
      return valueOf(value - ((Num) that).value);
    }
    if (that instanceof ApfloatNum) {
      return apfloatNumValue().subtract(that.apfloatNumValue());
    }
    return valueOf(doubleValue() - that.doubleValue());
  }

  @Override
  public INum tan() {
    PrecisionLoss.periodicMachine(value);
    return valueOf(Math.tan(value));
  }

  @Override
  public INum tanh() {
    return valueOf(Math.tanh(value));
  }

  @Override
  public IExpr times(final IExpr that) {
    if (that instanceof INumber) {
      return times((INumber) that);
    }
    return INum.super.times(that);
  }

  @Override
  public IInexactNumber times(final IInexactNumber that) {
    if (that instanceof Num) {
      return valueOf(value * ((Num) that).value);
    }
    if (that instanceof ComplexNum) {
      return ComplexNum.valueOf(value).multiply((ComplexNum) that);
    }
    if (that instanceof ApfloatNum) {
      // the product is commutative: this machine number is the binary number it is, also if it was
      // written with other decimal digits (4.9*^-320 is a subnormal number), and the result is a
      // machine number if it can be one
      return ((ApfloatNum) that).times(this);
    }
    if (that instanceof ApcomplexNum) {
      if (((ApcomplexNum) that).isSignificanceTracked()) {
        // the error of the number carries on
        return ((ApcomplexNum) that).times(this);
      }
      return ApcomplexNum.machineResult(
          apcomplexNumValue().multiply(((ApcomplexNum) that).apcomplexNumValue()),
          () -> ApcomplexNum.wide(this)
              .multiply(ApcomplexNum.wide(((ApcomplexNum) that).apcomplexValue())));
    }
    throw new java.lang.ArithmeticException();
  }

  @Override
  public IInexactNumber times(final INumber that) {
    if (that instanceof IInexactNumber) {
      return times((IInexactNumber) that);
    }
    if (that instanceof IRational && Double.isInfinite(that.evalfNaN())) {
      // an exact number beyond the double range is no Infinity
      return ApfloatNum.machineOrPromoted(
          apfloatNumValue().multiply(promoted((IRational) that)).apfloatValue());
    }
    if (that instanceof IReal) {
      return Num.valueOf(value * that.evalfNaN());
    }
    if (that instanceof ComplexSym) {
      return F.complexNum(new Complex(value).multiply(that.evalfc()));
    }
    throw new java.lang.ArithmeticException();
  }

  @Override
  public Num toDegrees() {
    // radians * (180 / Pi)
    return valueOf(value * 180.0 / Math.PI);
  }

  /** {@inheritDoc} */
  @Override
  public int toInt() throws ArithmeticException {
    return NumberUtil.toInt(value);
  }

  /** {@inheritDoc} */
  @Override
  public int toIntDefault(int defaultValue) {
    return F.toIntDefault(value, defaultValue);
  }

  /** {@inheritDoc} */
  @Override
  public long toLong() throws ArithmeticException {
    return NumberUtil.toLong(value);
  }

  /** {@inheritDoc} */
  @Override
  public long toLongDefault(long defaultValue) {
    try {
      return NumberUtil.toLong(value);
    } catch (ArithmeticException ae) {
      return defaultValue;
    }
  }

  @Override
  public Num toRadians() {
    // degrees * (Pi / 180)
    return valueOf(value * Math.PI / 180.0);
  }

  /** {@inheritDoc} */
  @Override
  public String toString() {
    if (ParserConfig.EXPLICIT_TIMES_OPERATOR) {
      return Double.toString(value);
    }
    StringBuilder buf = new StringBuilder();
    DoubleToMMA.doubleToMMA(buf, value, 5, 7);
    return buf.toString();
  }

  @Override
  public Num ulp() {
    return valueOf(Math.ulp(value));
  }

  @Override
  public int uniformFlags() {
    return UniformFlags.DOUBLE | UniformFlags.REAL | UniformFlags.NUMBER | UniformFlags.ATOM;
  }

  @Override
  public INum zero() {
    return F.CD0;
  }

}
