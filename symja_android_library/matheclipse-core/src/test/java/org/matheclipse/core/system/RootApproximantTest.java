package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** The choice of the algebraic number, whose size has to be small for the digits it explains. */
public class RootApproximantTest extends ExprEvaluatorTestCase {

  @Test
  public void testRational() {
    check("RootApproximant({-2.75, 6., 0.0625, N(41/97), N(-7109/3301)})", //
        "{-11/4,6,1/16,41/97,-7109/3301}");
    check("RootApproximant({0.318, 98765.5})", //
        "{159/500,197531/2}");
    check("With({r=Table((7*k+1)/(1000-3*k),{k,1,60})}, RootApproximant(N(r))===r)", //
        "True");
  }

  /** The error is relative to the number: a small one is not zero. */
  @Test
  public void testSmallAndLarge() {
    check("RootApproximant({3.*^-9, 0.00002, 4.*^18})", //
        "{3/1000000000,1/50000,4000000000000000000}");
    check("RootApproximant(2.*^-250)==2*10^(-250)", //
        "True");
    check("RootApproximant({N(700*Sqrt(3)), N(Sqrt(3)/900)})", //
        "{700*Sqrt(3),1/(300*Sqrt(3))}");
    check("RootApproximant(N(10^6+Sqrt(3),30))", //
        "1000000+Sqrt(3)");
  }

  @Test
  public void testQuadratic() {
    check("RootApproximant({N(Sqrt(11)), N(3-Sqrt(6)), N((1+Sqrt(17))/2)})", //
        "{Sqrt(11),3-Sqrt(6),1/2+Sqrt(17)/2}");
    check("RootApproximant(N((27+Sqrt(503))/41))", //
        "27/41+Sqrt(503)/41");
    // the coefficients of the polynomial have more digits than a machine number
    check("RootApproximant(N((2719+Sqrt(5003))/4001))", //
        "0.697259");
    check("RootApproximant(N((2719+Sqrt(5003))/4001,30))", //
        "2719/4001+Sqrt(5003)/4001");
  }

  @Test
  public void testHigherDegree() {
    check("RootApproximant(N(7^(1/5)))", //
        "Root(-7+#1^5&,1,0)");
    check("RootApproximant(N(Sqrt(3)+Sqrt(7)))", //
        "Root(16-20*#1^2+#1^4&,4,0)");
    check("RootApproximant(N(Root(37*#^3-91*#^2+44*#-73&,1)))", //
        "Root(-73+44*#1-91*#1^2+37*#1^3&,1,0)");
  }

  /** The root is the nearest one, however many digits the number has. */
  @Test
  public void testManyDigits() {
    check("RootApproximant(N(6^(1/3),60))", //
        "Root(-6+#1^3&,1,0)");
    check("RootApproximant(N(Sqrt(2)+Sqrt(3)+Sqrt(7),40))", //
        "Root(400-1728*#1^2+536*#1^4-48*#1^6+#1^8&,8,0)");
  }

  /** A number which is known to fewer digits than a machine number. */
  @Test
  public void testFewDigits() {
    check("RootApproximant({2.6457513, 2.6457513`8, 0.4285714`7})", //
        "{Sqrt(7),Sqrt(7),3/7}");
  }

  @Test
  public void testComplex() {
    check("RootApproximant({1.25-0.5*I, N(3+I*Sqrt(7)), N(-5*I)})", //
        "{5/4-I*1/2,3+I*Sqrt(7),-I*5}");
  }

  @Test
  public void testDegreeBound() {
    check("RootApproximant(N(Sqrt(19)),500)", //
        "Sqrt(19)");
    check("RootApproximant(1.5,0)", //
        "RootApproximant(1.5,0)");
  }

  /** With a given bound the answer is an approximation, though it explains nothing. */
  @Test
  public void testDegreeBoundApproximation() {
    check("r=RootApproximant(N({Pi,-E,Sqrt(3)+Sqrt(7),Log(7)/1000}),1);"
        + "{Union(Head/@r),Max(Abs(N(r)/N({Pi,-E,Sqrt(3)+Sqrt(7),Log(7)/1000})-1))<10^-15}", //
        "{{Rational},True}");
    check("z=N(Pi+I*E); r=RootApproximant(z,2); {Head(r),Abs(N(r)-z)<10^-14}", //
        "{Complex,True}");
    // no rational number is next to it
    check("ExactNumberQ(RootApproximant(N(Pi+I*E),1))", //
        "False");
  }

  /** A machine number without a fractional part. */
  @Test
  public void testLargeMachineInteger() {
    check("RootApproximant(1.2345678912345*^30)", //
        "1234567891234499943767822303232");
  }

  /** A polynomial as large as the number of digits explains nothing. */
  @Test
  public void testNoAlgebraicNumber() {
    check("RootApproximant({N(Pi), N(E), N(Log(3))})", //
        "{3.14159,2.71828,1.09861}");
    check("Precision(RootApproximant(N(Pi,40)))", //
        "40");
  }

  /** The last bit of a logarithm depends on the platform, the answer must not. */
  @Test
  public void testNoAlgebraicNumberInTheLastBits() {
    check("Union(Head/@RootApproximant(Flatten(Table({N(Pi)+2*k,N(E)+2*k,N(Log(3))+k}, "
        + "{k,-2.^-51,2.^-51,2.^-52}))))", //
        "{Real}");
  }

  @Tag(TestTags.SLOW)
  @Test
  public void testRandomAlgebraicNumbers() {
    check("SeedRandom(3); Count(Table(With({a=RandomInteger({1,50}),b=RandomInteger({-50,50}),"
        + "c=RandomInteger({-50,-1})}, With({r=(-b+Sqrt(b^2-4*a*c))/(2*a)},"
        + "PossibleZeroQ(RootApproximant(N(r))-r))),{60}),True)", //
        "60");
    check("SeedRandom(4); Count(RootApproximant(RandomReal({0,1},100)),_Real)>=95", //
        "True");
  }
}
