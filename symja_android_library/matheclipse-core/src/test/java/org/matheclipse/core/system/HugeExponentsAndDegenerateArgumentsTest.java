package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Polynomials with huge exponents, special functions of a large order, and the degenerate arguments
 * of combinatorial, random and region functions.
 */
public class HugeExponentsAndDegenerateArgumentsTest extends ExprEvaluatorTestCase {

  /** The degree of a power which is too large to be expanded is computed from its parts. */
  @Test
  public void testExponentOfUnexpandedPowers() {
    check("Exponent((z-3)^2^70, z)", //
        "1180591620717411303424");
    check("Exponent((z^3+z)^(10^19)*(z+1), z)", //
        "30000000000000000001");
    check("Exponent((z-3)^2^70+z^5, z)", //
        "1180591620717411303424");
    check("Exponent((z-3)^2^70-z^2^70, z)", //
        "Exponent((3-z)^1180591620717411303424-z^1180591620717411303424,z)");
    check("Exponent(z^(10^19)+z, z)", //
        "10000000000000000000");
  }

  /** A power of the variable with an exponent beyond the int range is no constant. */
  @Test
  public void testPowersOfTheVariableAreNoCoefficients() {
    check("Reduce(z^(10^19)==3, z)", //
        "z^10000000000000000000==3");
    check("Reduce(z^(10^11)>2, z)", //
        "z^100000000000>2");
    check("Reduce(w==z^(10^19), w)", //
        "w==z^10000000000000000000");
    check("Roots(z^(10^19)==3, z)", //
        "Roots(z^10000000000000000000==3,z)");
    check("CoefficientRules(z^(10^11)+2*z, z)", //
        "{{100000000000}->1,{1}->2}");
    check("MonomialList(z^(10^11)+2*z, z)", //
        "{z^100000000000,2*z}");
    check("CoefficientRules(z^7+2*z, z)", //
        "{{7}->1,{1}->2}");
  }

  @Test
  public void testTermsWithHugeExponents() {
    check("CoefficientRules(y*z^(10^19)+4*z*y^3+b*z^(10^19)-5, {z, y})", //
        "{{10000000000000000000,1}->1,{10000000000000000000,0}->b,{1,3}->4,{0,0}->-5}");
    check("MonomialList(y*z^(10^19)+4*z*y^3+z^12-5, {z, y})", //
        "{y*z^10000000000000000000,z^12,4*y^3*z,-5}");
    check("Exponent((z-3)^2^70, z, Min)", //
        "0");
    check("Exponent((z^3-z)^2^70*z^2, z, Min)", //
        "1180591620717411303426");
  }

  /** A power of a high degree is reduced by repeated squaring modulo the divisor. */
  @Test
  public void testRemainderOfHighDegree() {
    // 10^19+2 == 0 modulo 3
    check("PolynomialRemainder(4*z^(10^19+2)-z^7+1, z^3-1, z)", //
        "5-z");
    check("PolynomialRemainder(z^200001, z^2+1, z)", //
        "z");
    check("PolynomialRemainder(b*z^5000+z^5001, z^2-1, z)", //
        "b+z");
    check("PolynomialMod(z^(10^19), z^2-1)", //
        "1");
    check("PolynomialMod(5*z^(10^19)+z, {z^2+1, 3})", //
        "2+z");
    // the coefficients of the remainder would have 5*10^18 bits
    check("PolynomialMod(z^(10^19), z^2-2)", //
        "z^10000000000000000000");
  }

  /** The criterion of Vahlen and Capelli for a*z^n+b. */
  @Test
  public void testIrreducibleBinomials() {
    check("IrreduciblePolynomialQ(z^(10^19)-1)", //
        "False");
    check("IrreduciblePolynomialQ(z^(2^80)+1)", //
        "True");
    check("IrreduciblePolynomialQ(z^(6^30)+1)", //
        "False");
    check("IrreduciblePolynomialQ(z^(2^80)+64)", //
        "False");
    check("IrreduciblePolynomialQ(z^(2^80)+3)", //
        "True");
    check("IrreduciblePolynomialQ(z^(3^50)-125)", //
        "False");
    check("IrreduciblePolynomialQ(z^(7^50)-125)", //
        "True");
    check("IrreduciblePolynomialQ(9*z^4-25)", //
        "False");
    check("IrreduciblePolynomialQ(3*z^4-25)", //
        "True");
    check("IrreduciblePolynomialQ(z^8+4)", //
        "False");
    check("IrreduciblePolynomialQ(5-2*z)", //
        "True");
    check("IrreduciblePolynomialQ(z^(10^19)+z+1)", //
        "IrreduciblePolynomialQ(1+z+z^10000000000000000000)");
  }

  @Test
  public void testSquareFreeOfHighDegree() {
    check("SquareFreeQ(z^(10^19)-7)", //
        "True");
    check("SquareFreeQ(z^(10^19)-7*z)", //
        "True");
    check("SquareFreeQ(z^(10^19)-7*z^3)", //
        "False");
    check("SquareFreeQ(z^(10^19)+z+1)", //
        "SquareFreeQ(1+z+z^10000000000000000000)");
  }

  /** The logarithms of both powers have no value at the root 0. */
  @Test
  public void testZeroRootOfTwoPowers() {
    check("Solve(z^(10^11)==z, z)", //
        "{{z->0},{z->1}}");
    check("Solve(z^(10^11)==z^3, z)", //
        "{{z->0},{z->1}}");
    check("NSolve(z^(10^19)==z, z)", //
        "{{z->0.0},{z->1.0}}");
    check("NSolve(z^(10^11)+z==2, z)", //
        "{{z->1.0}}");
  }

  @Test
  public void testRootsWithHeldExponents() {
    check("Root(#^(10^19)-3&, 1)", //
        "Root(#1^10^19-3&,1)");
    check("Root(#^(3^2)-5&, 1)", //
        "Root(-5+#1^9&,1,0)");
    check("N(Root(#^(10^19)-3&, 1))", //
        "Root(#1^10^19-3&,1)");
    // the coefficients keep the requested precision
    check("N(Root(#^(1+2)-2*#-7&, 1), 30)", //
        "2.25825888340260858182546565581");
    check("NumberFieldDiscriminant(Root(#^(2^41)-3&, 1))", //
        "NumberFieldDiscriminant(Root(#1^2^41-3&,1))");
  }

  @Test
  public void testInverseLaplaceOfHighDegree() {
    check("InverseLaplaceTransform(1/(s^(10^19)-1), s, t)", //
        "InverseLaplaceTransform(1/(-1+s^10000000000000000000),s,t)");
    check("InverseLaplaceTransform(1/(s^400+s+2), s, t)", //
        "InverseLaplaceTransform(1/(2+s+s^400),s,t)");
    check("InverseLaplaceTransform(1/(s^2+9), s, t)", //
        "Sin(3*t)/3");
  }

  /** A denominator a+b*z^n of a large degree n gives a hypergeometric function. */
  @Test
  public void testIntegrateBinomialOfHighDegree() {
    check("Integrate(1/(z^130+2), z)", //
        "1/2*z*Hypergeometric2F1(1/130,1,131/130,-z^130/2)");
    check("Integrate(z^4/(p+q*z^205), z)", //
        "(z^5*Hypergeometric2F1(1/41,1,42/41,(-q*z^205)/p))/(5*p)");
    check("Integrate(z^59/(p+q*z^60), z)", //
        "Log(p+q*z^60)/(60*q)");
    check("Simplify(D(Integrate(z^2/(5-3*z^200), z), z)-z^2/(5-3*z^200))", //
        "0");
    check("Integrate(1/(z^4-1), z)", //
        "-ArcTan(z)/2+Log(1-z)/4-Log(1+z)/4");
  }

  /** The uniform expansion for a large order, checked with 25 digits. */
  @Test
  public void testGammaRegularizedOfLargeOrder() {
    check("Abs(GammaRegularized(2.0*10^6, 2.0*10^6)-0.4999059684024809) < 10^-13", //
        "True");
    check("Abs(GammaRegularized(30000.0, 30200.0)/N(GammaRegularized(30000, 30200), 25)-1) " //
            + "< 10^-12", //
        "True");
    check("Abs(GammaRegularized(30000.0, 0, 29000.0)/(1-N(GammaRegularized(30000, 29000), " //
            + "30))-1) < 10^-10", //
        "True");
    check("GammaRegularized(1.0*10^200, 1.0*10^200)", //
        "0.5");
    check("GammaRegularized(1.0*10^9, 1.1*10^9)", //
        "0.0");
    check("GammaRegularized(1.0*10^9, 0.9*10^9)", //
        "1.0");
    check("GammaRegularized(800, 750)", //
        "GammaRegularized(800,750)");
    check("Gamma(2.0*10^6, 2.0*10^6)", //
        "9.440276941640533*10^11733467");
  }

  /** The value is huge, not an underflow. */
  @Test
  public void testGammaOfHugeHalfInteger() {
    // the regularized function underflows here
    check("Abs(Gamma(1.5*10^5, 4.0*10^5)/N(Gamma(150000, 400000), 20)-1) < 10^-10", //
        "True");
    check("Gamma(10^19+1/2)", //
        "Gamma(20000000000000000001/2)");
    check("Pochhammer(1/2, 10^19)", //
        "Gamma(20000000000000000001/2)/Sqrt(Pi)");
    check("Gamma(7/2)", //
        "15/8*Sqrt(Pi)");
  }

  @Test
  public void testMedianOfDiscreteDistributions() {
    check("Median(PoissonDistribution(9/2))", //
        "4");
    check("Median(BinomialDistribution(12, 1/4))", //
        "3");
    check("Median(NegativeBinomialDistribution(2, 1/5))", //
        "7");
    check("Median(HypergeometricDistribution(6, 12, 30))", //
        "2");
    check("Median(ZipfDistribution(3))", //
        "1");
    check("Median(PoissonDistribution(m))", //
        "Median(PoissonDistribution(m))");
  }

  /** The CDF of the second distribution is 1/6, 5/6, 1 at 0, 1, 2. */
  @Test
  public void testQuantileOfHypergeometricDistribution() {
    check("Quantile(HypergeometricDistribution(6, 12, 30), {0, 1/10, 1/2, 9/10, 1})", //
        "{0,1,2,4,6}");
    check("Quantile(HypergeometricDistribution(2, 2, 4), {1/6, 1/5, 5/6, 6/7})", //
        "{0,1,1,2}");
    check("Quantile(HypergeometricDistribution(2, 2, 4), 0.5)", //
        "1");
  }

  /** x^(-k) with a step h is 1/((x+h)*(x+2*h)*...*(x+k*h)). */
  @Test
  public void testFactorialPowerOfNegativeOrder() {
    check("FactorialPower(4, -2, 3)", //
        "1/70");
    check("FactorialPower(1/2, -2, 1/2)", //
        "2/3");
    check("FactorialPower(-2, -4)", //
        "ComplexInfinity");
    check("FactorialPower(-6, -3, 2)", //
        "ComplexInfinity");
    check("FactorialPower(-5, -2)", //
        "1/12");
    check("FactorialPower(9, 2^70, 3)", //
        "0");
    check("FactorialPower(9, 2, 3)", //
        "54");
    check("FactorialPower(7,-3,0)", //
        "1/343");
    check("FactorialPower(z,-2,0)", //
        "1/z^2");
  }

  @Test
  public void testPermutationListOfHugePoint() {
    check("PermutationList(Cycles({{2, 10^11}}))", //
        "PermutationList(Cycles({{2,100000000000}}))");
    check("PermutationList(Cycles({{2, 4}}))", //
        "{1,4,3,2}");
  }

  @Test
  public void testGroupOrders() {
    check("GroupOrder(AlternatingGroup(50))", //
        "15207046600856689021806304083032384422188820784480256000000000000");
    check("GroupOrder(AlternatingGroup(5))", //
        "60");
    check("GroupOrder(AlternatingGroup(1))", //
        "1");
    check("GroupOrder(CyclicGroup(3^50))", //
        "717897987691852588770249");
    check("GroupOrder(DihedralGroup(10^7))", //
        "20000000");
    check("GroupOrder(AbelianGroup({10^6, 7, 10^5}))", //
        "700000000000");
    check("GroupOrder(SymmetricGroup(0))", //
        "1");
  }

  /** There are no more true values than variables. */
  @Test
  public void testBooleanCountingFunctionRanges() {
    check("BooleanConvert(BooleanCountingFunction({2, 10^15}, 3)[a, b, c])", //
        "(a&&b)||(a&&c)||(b&&c)");
    check("BooleanCountingFunction({4}, 3)[a, b, c]", //
        "False");
    check("BooleanCountingFunction(4, 3)[a, b, c]", //
        "True");
    check("BooleanConvert(BooleanCountingFunction({4, 9}, 3)[a, b, c])", //
        "False");
    check("BooleanConvert(BooleanCountingFunction({0, 10^15, 2}, 2)[a, b])", //
        "(a&&b)||(!a&&!b)");
  }

  @Test
  public void testRandomArraysOfLengthZero() {
    check("RandomReal(5, 0)", //
        "{}");
    check("RandomReal({1, 5}, {3, 0})", //
        "{{},{},{}}");
    check("RandomComplex(2+I, 0)", //
        "{}");
    check("RandomChoice({p, q, r}, 0)", //
        "{}");
    check("RandomChoice({1, 2} -> {p, q}, {2, 0})", //
        "{{},{}}");
    check("RandomPrime(70,0)", //
        "RandomPrime(70,0)");
    check("RandomPrime(70,{3,0})", //
        "RandomPrime(70,{3,0})");
    check("RandomInteger({3, 8}, {2, 0})", //
        "{{},{}}");
  }

  @Test
  public void testArrayOverIntervals() {
    check("Array(f, {2, 3}, {{0, 1}, {4, 8}})", //
        "{{f(0,4),f(0,6),f(0,8)},{f(1,4),f(1,6),f(1,8)}}");
    check("Array(f, {2, 2}, {7, {p, q}})", //
        "{{f(7,p),f(7,q)},{f(8,p),f(8,q)}}");
    check("Array(f, {2, 0}, {{0, 1}, {4, 8}})", //
        "{{},{}}");
    check("Array(h,{2,3},{0.25,{5,9}})", //
        "{{h(0.25,5),h(0.25,7),h(0.25,9)},{h(1.25,5),h(1.25,7),h(1.25,9)}}");
    check("Array(h,{2,2},{p,q})", //
        "{{h(p,q),h(p,1+q)},{h(1+p,q),h(1+p,1+q)}}");
    check("Array(h,{2,2},1/3)", //
        "{{h(1/3,1/3),h(1/3,4/3)},{h(4/3,1/3),h(4/3,4/3)}}");
  }

  @Test
  public void testStandardSimplexRegions() {
    check("RegionMeasure(Simplex(4))", //
        "1/24");
    check("Volume(Simplex(3))", //
        "1/6");
    check("RegionCentroid(Simplex(3))", //
        "{1/4,1/4,1/4}");
    check("RegionBounds(Simplex(3))", //
        "{{0,1},{0,1},{0,1}}");
    check("RegionMoment(Simplex(2), {2, 0})", //
        "1/12");
    check("RegionMoment(Simplex({{5, 2}}), {2, 1})", //
        "50");
    check("RegionMeasure(Simplex({{1, 1, 1}, {3, 1, 1}, {1, 4, 1}}))", //
        "3");
    check("RegionMeasure(Simplex({{0, 0, 0}, {2, 3, 6}}))", //
        "7");
    check("RegionMeasure(Simplex({{3,8,1}}))", //
        "1");
    check("RegionDimension(Simplex(0))", //
        "RegionDimension(Simplex(0))");
  }

  /** An iterated indefinite integral. */
  @Test
  public void testDerivativeOfNegativeOrder() {
    check("Derivative(-1)[Cos]", //
        "Sin(#1)&");
    check("Derivative(-2)[Cos]", //
        "-Cos(#1)&");
    check("Derivative(-1)[Cos][x]", //
        "Sin(x)");
    check("Derivative(-1)[#^3&]", //
        "#1^4/4&");
    check("Derivative(-1)[g]", //
        "Derivative(-1)[g]");
    check("Derivative(-1)[g][x]", //
        "Derivative(-1)[g][x]");
    check("Derivative(-1)[Gamma]", //
        "Derivative(-1)[Gamma]");
    check("Derivative(-1)[Derivative(1)[h]]", //
        "h");
    check("Derivative(1)[Derivative(-1)[h]]", //
        "h");
    check("Derivative(2)[Derivative(1)[h]]", //
        "Derivative(3)[h]");
    check("Derivative(1,0)[Derivative(0,2)[h]]", //
        "Derivative(1,2)[h]");
    check("Derivative(-1,0)[#1^2*#2&]", //
        "1/3*#1^3*#2&");
    check("Derivative(-1,1)[#1*#2^3&]", //
        "3/2*#1^2*#2^2&");
  }

  /** What is left of the denominator is cancelled with the other factors of the power. */
  @Test
  public void testCancelPowerOfNumerator() {
    check("Cancel((p*x+p*y)^2/(p^4*(x+y)))", //
        "(x+y)/p^2");
    check("Cancel((3*x+3*y)^2/(9*(x+y)))", //
        "x+y");
    check("Cancel((x*y-2*x)^2/(x^4*(y-2)))", //
        "(-2+y)/x^2");
    check("Cancel((p*x+p*y)^4/(p^3*(x+y)^2))", //
        "p*(x+y)^2");
    check("Cancel((y^2-25)^2/(y-5))", //
        "(-5+y)*(5+y)^2");
    check("Cancel((y^2-16)^5/(y^2+4*y)^2)", //
        "((-4+y)^5*(4+y)^3)/y^2");
    check("Cancel(y^4/(q*y+q*z)^3)", //
        "y^4/(q^3*(y+z)^3)");
  }

  @Test
  public void testStringsAsGenerators() {
    check("Together(x/\"u\"^2+y/\"u\")", //
        "(x+u*y)/u^2");
    check("Cancel((\"u\"^3*x+\"u\"^4*y)/\"u\"^3)", //
        "x+u*y");
    check("Cancel((\"u\"^2-9)/(\"u\"-3))", //
        "3+u");
    check("Factor(\"u\"*x+\"u\"*y)", //
        "u*(x+y)");
    check("Factor(\"u\"^2-4)", //
        "(-2+u)*(2+u)");
    check("PolynomialGCD(\"w\"*y,\"w\"*z)", //
        "w");
    check("PolynomialLCM(\"w\"*y,\"w\"*z)", //
        "w*y*z");
    check("PolynomialQ(\"w\"*y,y)", //
        "True");
    check("Apart(1/(\"w\"^2-9))", //
        "1/(6*(-3+w))-1/(6*(3+w))");
  }

  @Test
  public void testSymbolicPowersOfTheUnknown() {
    check("Solve(y^k==y,y)", //
        "{{y->1}}");
    check("Solve(y^k==5*y,y)", //
        "{{y->5^(1/(-1+k))}}");
    check("Solve(y^k+y==7,y)", //
        "Solve(y+y^k==7,y)");
  }

  @Test
  public void testRealRootsOfSparsePolynomials() {
    check("NSolve(y^40001-7*y^2+y==0,y,Reals)", //
        "{{y->0.0},{y->0.142857},{y->1.00004}}");
  }

  @Test
  public void testPermutationsOfHugePoints() {
    check("PermutationMax(Cycles({{3,10^12}}))", //
        "1000000000000");
    check("PermutationMin(Cycles({{3,10^12}}))", //
        "3");
    check("PermutationLength(Cycles({{3,10^12},{5}}))", //
        "2");
    check("PermutationSupport(Cycles({{3,10^12},{5}}))", //
        "{3,1000000000000}");
    check("PermutationOrder(Cycles({{3,10^12},{4,6,8}}))", //
        "6");
  }

  /** A definition of <code>f'</code> is differentiated, the orders are merged otherwise. */
  @Test
  public void testDerivativeOfDefinedDerivative() {
    check("d1'[x_]:=x^3;Derivative(1)[Derivative(1)[d1]][x]", //
        "3*x^2");
    check("Derivative(1)[Derivative(2)[h]]", //
        "Derivative(3)[h]");
  }

  @Test
  public void testDerivativeOfNegativeOrderOfNonNumericFunctions() {
    check("Derivative(-1)[Print]", //
        "Derivative(-1)[Print]");
    check("Derivative(-1)[Clear]", //
        "Derivative(-1)[Clear]");
    check("Derivative(-1)[Sinh]", //
        "Cosh(#1)&");
  }

  /** All integrations share one time limit. */
  @Tag(TestTags.SLOW)
  @Test
  public void testDerivativeOfLargeNegativeOrder() {
    check("TimeConstrained(Derivative(-20)[Tan],60)", //
        "Derivative(-20)[Tan]");
  }

  /** A high power of a linear factor needs no factorization. */
  @Tag(TestTags.SLOW)
  @Test
  public void testInverseLaplaceOfHighPowers() {
    check("InverseLaplaceTransform(1/(s-2)^101,s,t)==E^(2*t)*t^100/100!", //
        "True");
    check("InverseLaplaceTransform((s+3)/s^102,s,t)==t^100/100!+3*t^101/101!", //
        "True");
    check("InverseLaplaceTransform(1/(s^105+s^104),s,t)//Length", //
        "105");
    check("InverseLaplaceTransform(1/(s^300+s+5),s,t)", //
        "InverseLaplaceTransform(1/(5+s+s^300),s,t)");
  }

  /** The quadratic factors of the denominator have no parameter: no pole condition is built. */
  @Tag(TestTags.SLOW)
  @Test
  public void testIntegrateBinomialWithIrrationalCoefficient() {
    check("TimeConstrained(N(Integrate(1/(Pi+z^22),{z,0,8})),120)", //
        "0.336453");
  }

  /** Symbolic weights have no median, exact ones no machine number. */
  @Test
  public void testMedianOfHyperexponentialDistribution() {
    check("Median(HyperexponentialDistribution({q,1-q},{2,3}))", //
        "Median(HyperexponentialDistribution({q,1-q},{2,3}))");
    check("Quantile(HyperexponentialDistribution({q,1-q},{2,3}),1/2)", //
        "Quantile(HyperexponentialDistribution({q,1-q},{2,3}),1/2)");
    check("Median(HyperexponentialDistribution({1/4,3/4},{2,3}))", //
        "Median(HyperexponentialDistribution({1/4,3/4},{2,3}))");
    check("Median(HyperexponentialDistribution({0.25,0.75},{2,3}))", //
        "0.254351");
  }

  @Test
  public void testQuantileOfLargePopulation() {
    check("Median(HypergeometricDistribution(4*10^8,9*10^8,2*10^9))", //
        "180000000");
    check("Median(HypergeometricDistribution(4*10^8+1,10^9,2*10^9))", //
        "200000000");
    check("Quantile(HypergeometricDistribution(40,30,100),{1/100,1/2,99/100})", //
        "{7,12,17}");
  }

  @Test
  public void testEmptySolutionSetsWithHugeExponents() {
    check("NSolve(z^(10^11)==-4,z,Reals)", //
        "{}");
    check("NSolve({z^(10^11)==5,z==1},z)", //
        "{}");
  }

  @Test
  public void testMaxRootsOfSparsePolynomial() {
    check("NSolve(z^250+z==3,z,Reals)", //
        "{{z->-1.00557},{z->1.00277}}");
    check("NSolve(z^250+z==3,z,Reals,MaxRoots->1)", //
        "{{z->-1.00557}}");
  }

  @Test
  public void testExponentAboveTheConfiguredDegree() {
    check("Exponent((z-2)^180/z,z)", //
        "179");
    check("Exponent((z+2)^180-z^180,z)", //
        "179");
    check("Exponent((z+1)^170-1,z,Min)", //
        "1");
  }

  @Test
  public void testStringsInFunctionArguments() {
    check("sg[x_Symbol]:=5;Together(sg[\"u\"]/x+\"u\"/y)", //
        "(u*x+y*sg(u))/(x*y)");
    check("Together(1/\"u\"+1/\"v\")", //
        "(u+v)/(u*v)");
  }

  @Test
  public void testRepeatedPointsOfCycles() {
    check("PermutationOrder(Cycles({{7},{10^12,7}}))", //
        "PermutationOrder(Cycles({{7},{1000000000000,7}}))");
    check("PermutationOrder(Cycles({{7},{10^12,8,9}}))", //
        "3");
  }

  @Test
  public void testArrayWithInvalidOrigin() {
    check("Array(f,{2,2},{{4,5,6},1})", //
        "Array(f,{2,2},{{4,5,6},1})");
    check("Array(f,{2,2},{{},1})", //
        "Array(f,{2,2},{{},1})");
  }

  @Test
  public void testBooleanCountingFunctionFromNegativeCount() {
    check("BooleanConvert(BooleanCountingFunction({-2,1},3)[a,b,c])", //
        "(!a&&!b)||(!a&&!c)||(!b&&!c)");
    check("BooleanConvert(BooleanCountingFunction({-3,3,2},3)[a,b,c])", //
        "(a&&b&&c)||(a&&!b&&!c)||(!a&&b&&!c)||(!a&&!b&&c)");
    check("BooleanConvert(BooleanCountingFunction({-4,-2},3)[a,b,c])", //
        "False");
  }
}
