package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * The precision of arbitrary-precision complex numbers: the real and the imaginary part have errors of
 * their own.
 */
public class ComplexPartsPrecisionTest extends ExprEvaluatorTestCase {

  /** Each part of a complex number has an error of its own. */
  @Test
  public void testErrorsOfParts() {
    check("InputForm(3.0`20+7.0`12*I)", //
        "3`20+I*7`12");
    check("InputForm((3.0`20+7.0`12*I)+(1.0`15+2.0`18*I))", //
        "4`15.602+I*9`12.1091");
    check("InputForm((3.0`20+4.0`20*I)*(2.0`20-1.0`20*I))", //
        "1`19.699*^1+I*5`19.3565");
    check("InputForm((3.0`20+4.0`20*I)^2)", //
        "-7`19.0969+I*2.4`19.699*^1");
    check("InputForm((3.0`20+4.0`20*I)^(-3))", //
        "-7.488`18.8584*^-3+I*(-2.816`18.69*^-3)");
    check("InputForm((3.0`20+4.0`20*I)^(3/2))", //
        "2`19.0223+I*1.1`19.7514*^1");
    check("InputForm(1/(3.0`20+4.0`25*I))", //
        "1.2`19.7645*^-1+I*(-1.6`20.1427*^-1)");
    check("InputForm((3.0`20+4.0`25*I)/(2.0`20+1.0`15*I))", //
        "2`15.0969+I*1`14.8297");
    check("InputForm((2.0`20+1.0`20*I)^(1.5`20+0.5`15*I))", //
        "1.20798892052047`14.9922+I*2.36072672858431`15.3588");
    check("InputForm(Sqrt(-5.0`20))", //
        "I*2.2360679774997896964`20.301");
    check("InputForm(Precision(3.0`20+7.0`12*I))", //
        "12.036615956767212`");
    check("InputForm((4.0`20+4.0`20*I)^2)", //
        "0``18.1938+I*3.2`19.699*^1");
    check("InputForm((4.0`20+4.0`20*I)^4)", //
        "-1.024`19.0969*^3");
  }

  /** Re, Im, Conjugate, Abs and Arg use the errors of the parts. */
  @Test
  public void testPartFunctions() {
    check("InputForm(Conjugate(6.0`20+8.0`25*I))", //
        "6`20+I*(-8`25)");
    check("InputForm(Re(6.0`20+8.0`25*I))", //
        "6`20");
    check("InputForm(Im(6.0`20+8.0`25*I))", //
        "8`25");
    check("InputForm(Abs(6.0`20+8.0`25*I))", //
        "1`20.4437*^1");
    check("InputForm(Arg(6.0`20+8.0`25*I))", //
        "9.2729521800161223243`20.286*^-1");
    check("InputForm(Re(6.0`20*I))", //
        "0");
    check("InputForm(Im(6.0`20))", //
        "0");
    check("InputForm(Arg(6.0`20))", //
        "0");
    check("InputForm(Arg(-6.0`20))", //
        "3.1415926535897932385`20");
  }

  /** The error of a function value follows from its derivative, part by part. */
  @Test
  public void testElementaryFunctions() {
    check("InputForm(Exp(1.5`20+0.5`15*I))", //
        "3.933052175943362`15.5636+I*2.1486361964034`15.0385");
    check("InputForm(Log(6.0`20+8.0`25*I))", //
        "2.30258509299404568402`20.7346+I*9.2729521800161223243`20.3396*^-1");
    check("InputForm(Log(2, 6.0`20+8.0`25*I))", //
        "3.32192809488736234787`20.7346+I*1.3378042124509761964`20.3396");
    check("InputForm(Sin(1.5`20+0.5`15*I))", //
        "1.1248012470579227`15.6363+I*3.68608237128045`14.9657*^-2");
    // the 17 printed digits read back as the same value
    check("With({v=Re(Sin(1.5`20+0.5`15*I))},v===ToExpression(ToString(InputForm(v))))", //
        "True");
    check("InputForm(Cosh(1.5`20+0.5`15*I))", //
        "2.064433656760715`15.5636+I*1.0208309495977`15.0385");
    check("InputForm(ArcTan(1.5`20+0.5`15*I))", //
        "1.0172219678978514`16.1835+I*1.4694666622553`15.0422*^-1");
    check("InputForm(Tan(1.5`20+0.5`15*I))", //
        "2.55149221813652`14.6726*^-1+I*2.124799127743`15.0906");
  }

  /** A part which doesn't depend on the argument, as Pi in Log(-x), has more digits. */
  @Test
  public void testComplexValuesOfRealArguments() {
    check("InputForm(Log(-6.0`20))", //
        "1.7917594692280550008`20.2533+I*3.141592653589793238462643383279502884`36.7528");
    check("InputForm(ArcSin(3.5`20))", //
        "1.57079632679489661923132169163975144`36.4332+I*(-1.92484730023841379`20.2659)");
    check("InputForm(ArcCos(-3.5`20))", //
        "3.141592653589793238462643383279502884`36.7343+I*(-1.92484730023841379`20.2659)");
    check("InputForm(ArcTanh(3.5`20))", //
        "2.9389333245105950409`19.9753*^-1+I*(-1.570796326794896619231321691639751442`36.9588)");
    check("InputForm(ArcCosh(0.4`20))", //
        "I*1.1592794807274085998`20.4243");
    check("InputForm((-6.0`20)^(1/3))", //
        "9.0856029641606982945`20.4771*^-1+I*1.5736725951324722783`20.4771");
    check("InputForm((-6.0`20)^3.0`20)", //
        "-2.16`19.077*^2");
  }

  /** The digits of a part are calculated as far as its accuracy goes. */
  @Test
  public void testDigitsOfTheSmallerPart() {
    check("InputForm(Cos(10^(-9)*1.0`20+10^(-8)*1.0`20*I))", //
        "1.00000000000000004950000000000000039`35.9957+I*(-1.0000000000000000165`19.699*^-17)");
    check("InputForm(Sqrt(5.0`20+3*10^(-13)*1.0`20*I))", //
        "2.2360679774997896964`20.301+I*6.7082039324993690892`19.8239*^-14");
    check("InputForm((5.0`20+3*10^(-13)*1.0`20*I)^(1/3))", //
        "1.7099759466766969894`20.4771+I*3.4199518933533939787`19.7782*^-14");
    check("InputForm(ArcCosh(10^(-9)*1.0`20+10^(-8)*1.0`20*I))", //
        "9.9999999999999998383`20*^-9+I*1.5707963257948966192313217415`29.1961");
    check("InputForm(ArcSin(-5.0`45))", //
        "-1.570796326794896619231321691639751442098584699687552910487472`61.4429+I*2.292431669" //
            + "56117768780078731134801543162186824`45.3514");
  }

  /**
   * The exponential function of a number without a digit of its phase is a zero with the size of the
   * value as the error, and it isn't known at all if the real part has an error beyond every range.
   */
  @Test
  public void testLostPhase() {
    check("InputForm(Exp(N(1/3+I*3^190,30)))", //
        "Indeterminate");
    check("InputForm(Exp(N(I*10^50,40)))", //
        "0``0");
    check("InputForm(N(Exp(1/3+I*3^190),20))", //
        "1.0819055571290933953`20.0399+I*8.8159764434114834133`19.951*^-1");
  }

  /** The arc functions have no derivative at the end of their domain, but a value. */
  @Test
  public void testEndOfDomain() {
    check("InputForm(ArcSin(1.0`25))", //
        "1.570796326794896619231322`25.1961");
    check("InputForm(ArcSin(-1.0`25))", //
        "-1.570796326794896619231322`25.1961");
    check("InputForm(ArcCos(1.0`25))", //
        "0``12.3495");
    check("InputForm(ArcCos(-1.0`25))", //
        "3.14159265359`12.8466");
    check("InputForm(ArcSec(-1.0`25))", //
        "3.14159265359`12.8466");
    check("InputForm(ArcCsc(1.0`25))", //
        "1.570796326794896619231322`25.1961");
    check("InputForm(ArcCosh(1.0`25))", //
        "0``12.3495");
    check("InputForm(ArcCosh(-1.0`25))", //
        "I*3.14159265359`12.8466");
  }

  /** The value of an exact number adds no error to a product with an inexact number. */
  @Test
  public void testExactFactors() {
    check("InputForm(Sqrt(11)*2.5`30)", //
        "8.29156197588849962278733184168`30");
    check("InputForm(Sqrt(11)*(2.5`30+1.5`30*I))", //
        "8.29156197588849962278733184168`30+I*4.97493718553309977367239910501`30");
    check("InputForm(Pi*(2.5`30+1.5`30*I))", //
        "7.8539816339744830961566084582`30+I*4.71238898038468985769396507492`30");
    check("InputForm(Sin(2)*2.5`30)", //
        "2.27324356706420423849004966478`30");
  }

  /** N and SetPrecision give every part the accuracy of the number. */
  @Test
  public void testConversions() {
    check("InputForm(N(5+12*I,20))", //
        "5`19.7355+I*1.2`20.1158*^1");
    check("InputForm(N(10^25+I,20))", //
        "1`20.1505*^25");
    check("InputForm(N(1.5+3.5*I,40))", //
        "1.5` + 3.5`*I");
    check("InputForm(N(ArcSin(3.0),40))", //
        "1.5707963267948966` - 1.762747174039086`*I");
    check("InputForm(SetPrecision(5+12*I,20))", //
        "5`19.7355+I*1.2`20.1158*^1");
    check("InputForm(SetPrecision(E^(3*I),10))", //
        "-9.899924966`10.3689*^-1+I*1.41120008`8.67684*^-1");
    check("InputForm(SetPrecision(z^(2+3*I),10))", //
        "z^(2 + 3*I)");
    check("InputForm(SetPrecision(2.5+3.5*I,20))", //
        "2.5`19.9149+I*3.5`20.061");
  }

  /** A chain of products keeps the digits which are known of the whole number. */
  @Test
  public void testChainOfProducts() {
    check("z=N(5/13+12*I/13,30);InputForm(Nest(#*z&,z,199))", //
        "-9.13737100022239053758895876`26.6598*^-1+I*4.0630593404840730066763795`26.3078*^-1");
    check("z=N(5/13+12*I/13,30);InputForm(Product(z,{k,1,200}))", //
        "-9.13737100022239053758895876`26.6598*^-1+I*4.0630593404840730066763795`26.3078*^-1");
    check("InputForm(N((5/13+12*I/13)^200,30))", //
        "-9.13737100022239053758895875538`30.1113*^-1+I*4.06305934048407300667637953693`29.7594*^-1");
    check("InputForm((5.0`30/13+12*I/13)^(10^12))", //
        "9.9997233730446813`17.415*^-1+I*(-7.43805255688705`15.2864*^-3)");
    check("InputForm((1.0`20+2*I)^(10^13))", //
        "6.228579`7.04932*^3494850021679+I*(-1.074206`7.28613*^3494850021680)");
  }

  /** Values of exact numbers are rounded, and their difference has fewer digits. */
  @Test
  public void testCancellationOfExactNumbers() {
    check("InputForm((Exp(3*10^(-25))-1)*2.0`30)", //
        "6`5.47712*^-25");
    check("InputForm((Exp(10^(-40))-1)*2.0`30)", //
        "0``29.699");
    check("InputForm(2.0`30*(Sqrt(10^40+1)-10^20)+1)", //
        "1`9.69897");
    check("InputForm(2.0`40+10^20-Sqrt(10^40+10^12))", //
        "1.999999995`20.301");
    check("InputForm(2.0`30*Sin(10^20/7))", //
        "1.431091078`10.8555");
    check("InputForm(2.0`30*(Exp(I*3*10^(-25))-1))", //
        "0``29.699+I*6`6*^-25");
    check("InputForm(2.0`30*(Sqrt(5)+1/3))", //
        "5.13880262166624605948501400413`30");
  }

  /** No digit of the phase is known: only the size of the value is left. */
  @Test
  public void testLostPhaseOfTrigonometricFunctions() {
    check("InputForm(Sin(3.0`20*10^30+I))", //
        "0``-0.188389");
    check("InputForm(Cos(3.0`20*10^30+2*I))", //
        "0``-0.575441");
    check("InputForm(Tan(3.0`20*10^30+2*I))", //
        "0``1.42812+I*1`1.42812");
    check("InputForm(Cot(3.0`20*10^30-2*I))", //
        "0``1.42812+I*1`1.42812");
    check("InputForm(Sec(3.0`20*10^30+2*I))", //
        "0``0.559531");
    check("InputForm(Csc(3.0`20*10^30+2*I))", //
        "0``0.559531");
    check("InputForm(Csc(3.0`20*10^30+1.0`0.5*10^(-1)*I))", //
        "0``-1.16475");
    check("InputForm(Csc(3.0`20*10^30+0``1*I))", //
        "ComplexInfinity");
    check("InputForm(Sinh(1.0`20+3.0`20*10^30*I))", //
        "0``-0.188389");
    check("InputForm(Cosh(1.0`20+3.0`20*10^30*I))", //
        "0``-0.188389");
    check("InputForm(Tanh(2.0`20+3.0`20*10^30*I))", //
        "1`1.42812");
    check("InputForm(Coth(-2.0`20+3.0`20*10^30*I))", //
        "-1`1.42812");
    check("InputForm(Sech(2.0`20+3.0`20*10^30*I))", //
        "0``0.559531");
    check("InputForm(Csch(2.0`20+3.0`20*10^30*I))", //
        "0``0.559531");
  }

  /** The errors are applied once, also if neither part is known. */
  @Test
  public void testExponentialOfLowPrecision() {
    check("InputForm(Exp(10.0`1+I))", //
        "0``-4.26798");
    check("InputForm(Exp(2.0`20+10.0`1.5*I))", //
        "-6`0.673947+I*(-4`0.309672)");
    check("InputForm(Exp(N(2000+I*10^50,40)))", //
        "0``-3070930000");
    check("InputForm(Exp(1.0`20*10^20+I*10^30*1.0`20))", //
        "Overflow()");
  }

  /** Both parts are calculated with enough digits, whatever was calculated before. */
  @Test
  public void testDigitsOfInverseFunctions() {
    check("N(ArcTan(10^8/7+I*5*10^(-9)),60);z=SetPrecision(10^8/7,20)+I*SetPrecision(5*10^(-9),20);InputForm(ArcTan(z))", //
        "1.57079625679489661923143602`27.351+I*2.449999999999987995`19.5229*^-23");
    check("InputForm(ArcTan(1.6`2+44444444.0`2*I))", //
        "1.5707963267948958`16.8105+I*2.3`2*^-8");
    check("InputForm(ArcCosh(2.0`2*10^(-3)+5.0`2*10^(-9)*I))", //
        "5`2*^-9+I*1.5688`4.89454");
    check("InputForm(ArcTan(2.0`1+3.0`1*I))", //
        "1.4`1.70986+I*2`1.00779*^-1");
    check("InputForm(ArcSin(10^18*1.0`20+7.0`20*I)-Pi/2)", //
        "-7`19.1007*^-18+I*4.213967885445276762174`21.6247*^1");
    check("InputForm(Re(ArcSin(10^15*1.0`20+7.0`20*I)-Pi/2))", //
        "-7`19.699*^-15");
  }

  /** A part which is zero has an error, which counts in every function of the number. */
  @Test
  public void testZeroParts() {
    check("InputForm((N(E,20)-N(E,20))*I)", //
        "0``19.2647");
    check("InputForm(3+(N(E,20)-N(E,20))*I)", //
        "3`19.7418");
    check("InputForm(Arg(-2.0`20+0``5*I))", //
        "3.1416`5.30103");
    check("x=N(E,20)-N(E,20);InputForm(Abs(x+N(10^(-30),20)*I))", //
        "0``19.2647");
    check("z=0``1+2.0`20*I;InputForm({z*z,z^2})", //
        "{-4`1,-4`1}");
    check("InputForm(1/(0``5+2.0`20*10^(-10)*I))", //
        "ComplexInfinity");
    check("x=N(E,20)-N(E,20);Arg(x+N(10^(-30),20)*I)", //
        "Indeterminate");
  }

  /** Arg next to an axis has more digits than the number; Sign divides by a number with an error. */
  @Test
  public void testArgAndSign() {
    check("InputForm(Arg(2*10^(-25)*1.0`20+3.0`20*I))", //
        "1.57079632679489661923132162497308477543191803`45.0712");
    check("InputForm(Arg(3.0`20+2*10^(-25)*1.0`20*I))", //
        "6.6666666666666666667`19.699*^-26");
    check("InputForm(Sign(5.0`20+12.0`3*I))", //
        "3.85`3.06952*^-1+I*9.23`2.73234*^-1");
    check("InputForm(Sign(1.0`30+2.0`30*I))", //
        "4.47213595499957939281834733746`29.699*^-1+I*8.94427190999915878563669467493`29.699*^-1");
    check("InputForm(Sign(10^(-30)*(1.0`30+2.0`30*I)))", //
        "4.47213595499957939281834733746`29.699*^-1+I*8.94427190999915878563669467492`29.699*^-1");
  }

  /** An exact integer part stays one, and has no precision mark. */
  @Test
  public void testExactIntegerParts() {
    check("InputForm(6.0`18+5*I)", //
        "6`18+I*5");
    check("FullForm(6.0`18+5*I)", //
        "Complex(6`18,5)");
    check("InputForm(-4+6.0`18*I)", //
        "-4+I*6`18");
    check("InputForm((6.0`18+5*I)-7*I)", //
        "6`18+I*(-2)");
    check("{Im(6.0`18+5*I),Precision(Im(6.0`18+5*I))}", //
        "{5,Infinity}");
    check("InputForm(6.0`18+I/4)", //
        "6`18+I*2.5`18*^-1");
  }

  /** N keeps an exact exponent of a symbolic base, also a complex one. */
  @Test
  public void testExactComplexExponent() {
    check("N(y^(2/3-I),20)", //
        "y^(2/3-I)");
    check("N(y^(2+3*I))", //
        "y^(2+I*3)");
    check("N((y+1/4)^(1/2+I))", //
        "(0.25+y)^(1/2+I)");
    check("InputForm(N(2^(1/4-I),20))", //
        "9.1478437463891200796`20.0366*^-1+I*(-7.598572960033941333`19.956*^-1)");
  }

  /** A part much smaller than its number gets the digits which were asked for. */
  @Test
  public void testDigitsOfATinyPart() {
    check("InputForm(N(Im((7+2*10^-13*I)^(1/3)),20))", //
        "1.8218392216879896202`20*^-14");
    check("InputForm(N(ReIm((7+2*10^-13*I)^(1/3)),20))", //
        "{1.9129311827723891012`20,1.8218392216879896202`20*^-14}");
    check("InputForm(N(Im(ArcTan(4*10^7+5*I)),20))", //
        "3.1249999999999492188`20*^-15");
    // below the digits of the first evaluation
    check("InputForm(N(Im((7+2*10^-35*I)^(1/3)),20))", //
        "1.8218392216879896202`20*^-36");
    // with digits of the engine which are too few for the part it isn't real either
    check("N(Pi,20);Im(Log(7+2*10^-35*I))", //
        "Im(Log(7+I*1/50000000000000000000000000000000000))");
    // the parts of imaginary and real numbers stay exact
    check("InputForm({N(Re(Sqrt(-7)),20),N(Im((-7)^(1/3)*(-1)^(2/3)),20)})", //
        "{0,0}");
  }

  /** The real parts of complex numbers are real numbers with every precision of the engine. */
  @Test
  public void testRealPartsAreReal() {
    check("N(Pi,30);{Element(Im(Sqrt(Pi+I)),Reals),NotElement(Im(Sqrt(Pi+I)),Reals)}", //
        "{True,False}");
    check("N(Pi,30);RealDigits(Im(Sqrt(Pi+I)))", //
        "{{2,7,8,6,7,1,5,4,1,3,2,2,2,3,6,4,9,1,0,3,2,8,9,0,4,7,7,9,8},0}");
    check("N(Pi,30);Log(-Im(Sqrt(Pi+I)))", //
        "I*Pi+Log(Im(Sqrt(I+Pi)))");
    // a number times its conjugate
    check("N(Element(Zeta(1/2+I)*Zeta(1/2-I),Reals),30)", //
        "True");
    // an imaginary part below the digits
    check("N(Pi,20);{Element((7+2*10^-35*I)^(1/3),Reals),Element((7+2*10^-100*I)^(1/3),Reals)}", //
        "{False,False}");
  }

  /** A part which is zero has no digits to look for, whatever the limit of the digits is. */
  @Test
  public void testZeroPartWithLargeExtraPrecision() {
    check("TimeConstrained(Block({$MaxExtraPrecision=2000},InputForm(N(1+Im(Zeta(1/2+I)*Zeta(1/2-I)),20))),8)", //
        "1`20");
    // the limit is needed for a part which is that small
    check("Block({$MaxExtraPrecision=500},InputForm(N(Im((7+2*10^-300*I)^(1/3)),20)))", //
        "1.8218392216879896202`20*^-301");
  }

  /** The digits which operations lose one after the other add up. */
  @Test
  public void testLossesInAChain() {
    check("InputForm(N(Im((7+2*10^-13*(1+10^-18)*I)^(1/3))-Im((7+2*10^-13*I)^(1/3)),12))", //
        "1.82183922169`12*^-32");
    check("InputForm(N(Cos(Sqrt(10^26+3)-10^13+1)-Cos(Sqrt(10^26+3+10^-18)-10^13+1),15))", //
        "4.20735492403989`15*^-32");
    // the value of a variable
    check("d=Sqrt(10^30+7)-10^15;InputForm(N(d,20))", //
        "3.5`20*^-15");
  }
}
