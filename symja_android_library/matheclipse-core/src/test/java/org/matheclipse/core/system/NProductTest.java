package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Tests for NProduct function */
public class NProductTest extends ExprEvaluatorTestCase {

  @Test
  public void testNProductFinite() {
    check("NProduct(k, {k, 1, 5})", //
        "120.0");
    check("NProduct(1+1/k, {k, 1, 10})", //
        "11.0");
    check("NProduct(k, {k, 3, 2})", //
        "1.0");
    check("NProduct(f(k), {k, 1, 3})", //
        "NProduct(f(k),{k,1,3})");
    check("NProduct(k, {2, 1, 3})", //
        "NProduct(k,{2,1,3})");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testNProductOverPrimes() {
    // Euler products of rational functions of Prime(k): products of powers of zeta functions
    // without the factors of the small primes. 6/Pi^2:
    check("NProduct(1-1/Prime(k)^2, {k, 1, Infinity}, WorkingPrecision->30)", //
        "0.607927101854026628663276779258");
    check("NProduct(1-1/Prime(k)^2, {k, Infinity})", //
        "0.607927");
    // Zeta(4)/Zeta(2)^2 == 2/5
    check("NProduct((1-1/Prime(k)^2)/(1+1/Prime(k)^2), {k, Infinity}, WorkingPrecision->30)", //
        "0.4");
    // Artin's constant
    check("NProduct(1-1/(Prime(k)*(Prime(k)-1)), {k, Infinity}, WorkingPrecision->50)", //
        "0.37395581361920228805472805434641641511162924860615");
    // twin prime constant, from the second prime on
    check("NProduct(Prime(k)*(Prime(k)-2)/(Prime(k)-1)^2, {k, 2, Infinity}, WorkingPrecision->30)", //
        "0.660161815846869573927812110015");
    // 6/Pi^2/Product(1-1/Prime(k)^2, {k, 1, 9})
    check("NProduct(1-1/Prime(k)^2, {k, 10, Infinity}, WorkingPrecision->30)", //
        "0.991607325499100030015201867784");
    // the factor of 2 is 0
    check("NProduct(1-4/Prime(k)^2, {k, Infinity})", //
        "0.0");
    // the sum over the primes with the prime zeta functions
    check("NSum(1/Prime(k)^2, {k, Infinity}, WorkingPrecision->30)", //
        "0.452247420041065498506543364832");
    // 2*PrimeZetaP(3)+PrimeZetaP(4)
    check("NSum((2*Prime(k)+1)/Prime(k)^4, {k, Infinity}, WorkingPrecision->25)", //
        "0.4265184183631339177888459");
    check("NSum(1/(Prime(k)*(Prime(k)-1)), {k, Infinity}, WorkingPrecision->30)", //
        "0.773156669049795127864367459856");
    // the prime zeta function of a real argument: the zeta functions of its multiples from one
    // alternating series
    check("N(PrimeZetaP(7/2), 40)", //
        "0.1149312183361208934730777675544173337622");
    check("N(PrimeZetaP(1+1/100), 30)", //
        "4.30265148593217653676426583897");
    check("N(PrimeZetaP(2), 60)", //
        "0.452247420041065498506543364832247934173231343239892421736419");
    // a factor 1+c/p with c != 0, or a limit other than 1, makes the product diverge
    check("NProduct(1-1/Prime(k), {k, Infinity})", //
        "0.0");
    check("NProduct(1+1/Prime(k), {k, Infinity})", //
        "ComplexInfinity");
    check("NProduct(1/2+1/Prime(k), {k, Infinity})", //
        "0.0");
    check("NProduct(Prime(k)/(Prime(k)-2), {k, 2, Infinity})", //
        "ComplexInfinity");
    // a pole at the first prime
    check("NProduct(Prime(k)/(Prime(k)-2), {k, 1, Infinity})", //
        "NProduct(Prime(k)/(Prime(k)-2),{k,1,Infinity})");
    // an iterator {k, max} starts at 1
    check("NSum(1/k^2, {k, Infinity})", //
        "1.64493");
    check("NProduct(1+1/k^2, {k, Infinity})", //
        "3.67608");
  }

  @Test
  public void testProductOverPrimesExact() {
    // finitely many factors 1-1/p^n: a product of powers of Zeta(n)
    check("Product(1-1/Prime(k)^2, {k, Infinity})", //
        "6/Pi^2");
    check("Product((1-1/Prime(k)^2)/(1+1/Prime(k)^2), {k, Infinity})", //
        "2/5");
    check("Product(1+1/Prime(k)^2+1/Prime(k)^4, {k, Infinity})", //
        "315/(2*Pi^4)");
    check("Product((Prime(k)^4+Prime(k)^2+1)/(Prime(k)^4-1), {k, 1, Infinity})", //
        "7/4");
    check("Product((1+1/Prime(k)^3)/(1-1/Prime(k)^3), {k, Infinity})", //
        "(945*Zeta(3)^2)/Pi^6");
    // without the factors of 2 and 3
    check("Product(1-1/Prime(k)^2, {k, 3, Infinity})", //
        "9/Pi^2");
    // infinitely many zeta factors
    check("Product(1-1/(Prime(k)*(Prime(k)-1)), {k, Infinity})", //
        "Product(1-1/((-1+Prime(k))*Prime(k)),{k,Infinity})");
    check("Product(1-2/Prime(k)^2, {k, Infinity})", //
        "Product(1-2/Prime(k)^2,{k,Infinity})");
  }

  @Test
  public void testNProductInfinite() {
    // Sinh(Pi)/Pi
    check("NProduct(1+1/k^2, {k, 1, Infinity})", //
        "3.67608");
    check("NProduct(1-1/k^2, {k, 2, Infinity})", //
        "0.5");
    // QPochhammer(-1/2,1/2)
    check("NProduct(1+1/2^k, {k, 1, Infinity})", //
        "2.38423");
    check("NProduct(Exp(1/k!), {k, 0, Infinity})", //
        "15.15426");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testOuterValueOfIndex() {
    // the convergence tests evaluate the factor at a symbolic index, not at the outer value:
    // no message
    check("Check(Block({j = 3}, NProduct(1 - 1/(j + 2)^2, {j, 1, Infinity})), $Failed)", //
        "0.666667");
    check("Check(Block({j = 6}, NProduct(1 - (-1)^j/(j + 1), {j, 1, Infinity})), $Failed)", //
        "1.0");
    // the bounds don't see the outer value either: the bound j is no number
    check("Block({j = 4}, NProduct(1 + 1/j, {j, 1, j}))", //
        "NProduct(1+1/j,{j,1,j})");
    // with a working precision: a global value, which no evaluation after the call removes
    check("j = 3; r = NProduct(1 - 1/(j + 2)^2, {j, 1, Infinity}, WorkingPrecision -> 20); "
        + "Clear(j); r", //
        "0.66666666666666666667");
    check("j = 4; r = NProduct(1 + 1/j, {j, 1, j}, WorkingPrecision -> 20); Clear(j); r", //
        "NProduct(1+1/j,{j,1,j},WorkingPrecision->20)");
    // a bound which is no number
    check("NProduct(1 + 1/k^2, {k, 1, n})", //
        "NProduct(1+1/k^2,{k,1,n})");
  }

  /** The factors and terms contain roots of the primes. */
  @Test
  public void testRootsOfPrimes() {
    check("Product(1-1/Prime(k)^(5/2), {k, 1, Infinity})", //
        "1/Zeta(5/2)");
    check("Product(1+Prime(k)^(-5/3), {k, 2, Infinity})", //
        "Zeta(5/3)/((1+1/(2*2^(2/3)))*Zeta(10/3))");
    check("NProduct(1-1/Prime(k)^(5/2), {k, 1, Infinity})*Zeta(2.5)", //
        "1.0");
    check("NProduct(1-1/Prime(k)^(3/2)-1/Prime(k)^(5/2)+1/Prime(k)^4, {k, 1, Infinity}, "
        + "WorkingPrecision->30)*N(Zeta(3/2)*Zeta(5/2), 40)-1 // Abs // #<10^-28&", //
        "True");
    // no closed form, the same as Exp(Sum(Log(...))) over the first primes
    check("p=NProduct(1-2/Prime(k)^(5/2), {k, 1, Infinity}); "
        + "q=Product(1-2/Prime(k)^2.5, {k, 1, 3000}); {p<q, q-p<10^-6}", //
        "{True,True}");
    check("NSum(1/Prime(k)^(5/2), {k, 1, Infinity})-PrimeZetaP(2.5) // Chop", //
        "0");
    check("NSum(1/(Prime(k)^(3/2)*(Sqrt(Prime(k))+1)), {k, 1, Infinity})", //
        "0.284347");
    // 1 + c/p^s diverges for s <= 1
    check("NProduct(1-1/Prime(k)^(2/3), {k, 1, Infinity})", //
        "0.0");
    check("NProduct(1+1/Sqrt(Prime(k)), {k, 1, Infinity})", //
        "ComplexInfinity");
  }

  /** The sign of a root of a square is unknown: Sqrt((1-2*p)^2) is 2*p-1. */
  @Test
  public void testRootsOfOtherBases() {
    check("Product(1-3/Sqrt(9*Prime(k)^7), {k, 1, Infinity})", //
        "1/Zeta(7/2)");
    check("Product(1-Sqrt((3-2*Prime(k))^2)/((3-2*Prime(k))*Prime(k)^3), {k, 1, Infinity})", //
        "Product(1-Sqrt((3-2*Prime(k))^2)/((3-2*Prime(k))*Prime(k)^3),{k,1,Infinity})");
    check("NProduct(1-1/(Prime(k)*Sqrt((1-2*Prime(k))^2)), {k, 1, Infinity})", //
        "NProduct(1-1/(Prime(k)*Sqrt((1-2*Prime(k))^2)),{k,1,Infinity})");
    check("NSum(1/(Prime(k)*Sqrt((2-3*Prime(k))^2)), {k, 1, Infinity})", //
        "NSum(1/(Prime(k)*Sqrt((2-3*Prime(k))^2)),{k,1,Infinity})");
  }

  /** Factors with roots don't combine, so only the first 100 are divided out. */
  @Test
  public void testRootsOfPrimesWithLateStart() {
    check("Product(1-1/Prime(k)^(7/3), {k, 3, Infinity})", //
        "1/((1-1/(4*2^(1/3)))*(1-1/(9*3^(1/3)))*Zeta(7/3))");
    check("Product(1-1/Prime(k)^(7/3), {k, 3000, Infinity})", //
        "Product(1-1/Prime(k)^(7/3),{k,3000,Infinity})");
  }

  @Test
  public void testPrimeZetaSum() {
    check("Sum(5/Prime(k)^(7/2), {k, 1, Infinity})", //
        "5*PrimeZetaP(7/2)");
    check("Sum(1/Prime(k)^4, {k, 2, Infinity})", //
        "-1/16+PrimeZetaP(4)");
    check("Sum(Prime(k)^(-t), {k, 1, Infinity})", //
        "PrimeZetaP(t)");
    // Sum: Sum does not converge.
    check("Sum(1/Prime(k), {k, 1, Infinity})", //
        "Sum(1/Prime(k),{k,1,Infinity})");
    check("Check(Sum(2/Sqrt(Prime(k)), {k, 3, Infinity}), infinite, Sum::div)", //
        "infinite");
  }
}
