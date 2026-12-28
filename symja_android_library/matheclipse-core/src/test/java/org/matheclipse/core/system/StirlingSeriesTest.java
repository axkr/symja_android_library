package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Quotients of <code>Gamma</code> functions with scaled arguments at <code>Infinity</code>, and the
 * recurrences which they solve.
 */
public class StirlingSeriesTest extends ExprEvaluatorTestCase {

  @Test
  public void testSeriesOfBinomials() {
    check("Series(CatalanNumber(n), {n,Infinity,3})", //
        "((1/n)^(3/2)/Sqrt(Pi)-9/8*(1/n)^(5/2)/Sqrt(Pi)+O(1/n)^(7/2))*E^(2*Log(2)*n+O(1/n)^\n" //
            + "4)");
    check("Series(Binomial(2*n,n)/4^n, {n,Infinity,2})", //
        "Sqrt(1/n)/Sqrt(Pi)-(1/n)^(3/2)/(8*Sqrt(Pi))+O(1/n)^(5/2)");
    check("Series(Binomial(3*n,2*n)^2, {n,Infinity,2})", //
        "(3/(4*n*Pi)-7/(48*n^2*Pi)+O(1/n)^3)*E^((-4*Log(2)+6*Log(3))*n+O(1/n)^3)");
    check("Series(Pochhammer(1/3,n)/n!, {n,Infinity,1})", //
        "(1/n)^(2/3)/Gamma(1/3)+O(1/n)^(5/3)");
    check("Series(Gamma(3*n)/Gamma(n)^3, {n,Infinity,2})", //
        "(n/(2*Sqrt(3)*Pi)-1/(9*Sqrt(3)*Pi)+1/(81*Sqrt(3)*Pi*n)+7/(2187*Sqrt(3)*n^2*Pi)+O(1/n)^\n" //
            + "3)*E^(3*Log(3)*n+O(1/n)^3)");
    check("Series(LogGamma(3*n)-3*LogGamma(n), {n,Infinity,1})", //
        "3*Log(3)*n-Log(3)/2+Log(n)-Log(2*Pi)-2/(9*n)+O(1/n)^2");
    check("Series(Gamma(n+1/2)/Gamma(n), {n,Infinity,1})", //
        "1/Sqrt(1/n)-Sqrt(1/n)/8+O(1/n)^(3/2)");
  }

  @Tag(TestTags.SLOW)
  @Test
  public void testLimitWithSelfReferencingRewrite() {
    // the quotient tends to 1
    check(
        "Limit((2*(k-1))!*(2*k-1)!/(k^2*(k-1)!^3)/(2^(4*k-5/2)*k^(k-5/2)/(Exp(k)*Sqrt(Pi))), k->Infinity)", //
        "1");
    check(
        "Limit((2*(k-1))!*(2*k-1)!/(k*(k-1)!^3)/(2^(4*k)*k^(k-3/2)/Exp(k)), k->Infinity)", //
        "1/(4*Sqrt(2*Pi))");
  }

  @Test
  public void testHypergeometricTerm() {
    check("RSolve({(n+3)*a(n+1)==(n+1)*a(n),a(0)==1}, a(n), n)", //
        "{{a(n)->(2*Gamma(1+n))/Gamma(3+n)}}");
    check("RSolve({(n+2)^2*a(n+1)==(n+1/2)^2*a(n),a(0)==3}, a(n), n)", //
        "{{a(n)->(3*Gamma(1/2+n)^2)/(Pi*Gamma(2+n)^2)}}");
    check("RSolve({n^3*b(n+1)==(n+1/3)^3*b(n),b(1)==1}, b(n), n)", //
        "{{b(n)->Gamma(1/3+n)^3/(Gamma(4/3)^3*Gamma(n)^3)}}");
    // 0 at n==4
    check("RSolve({n*a(n+1)==(n-4)*a(n),a(1)==1}, a(n), n)", //
        "{{a(n)->Pochhammer(-3,-1+n)/Pochhammer(1,-1+n)}}");
  }

  @Test
  public void testSimplifyCatalanNumbers() {
    check("FullSimplify((n+1)*CatalanNumber(n)-Binomial(2*n,n))", //
        "0");
    check("FullSimplify(CatalanNumber(k)/CatalanNumber(k-1))", //
        "4-6/(1+k)");
    check("FullSimplify(CatalanNumber(n)+n)", //
        "n+CatalanNumber(n)");
  }

  @Test
  public void testSurfaceArea() {
    check("PolyhedronData(\"Icosahedron\", \"SurfaceArea\")", //
        "5*Sqrt(3)");
    check("PolyhedronData(\"RhombicDodecahedron\", \"SurfaceArea\")", //
        "8*Sqrt(2)");
    check("PolyhedronData({\"Prism\",5}, \"SurfaceArea\")", //
        "5+Sqrt(25+10*Sqrt(5))/2");
    check("PolyhedronData(\"Icosahedron\", \"Volume\")", //
        "5/12*(3+Sqrt(5))");
  }

  @Test
  public void testGammaOfGrowingArguments() {
    // there is no expansion for Gamma(n+1/n)
    check("Series(Gamma(3*n)*Gamma(n+2/n), {n,Infinity,1})", //
        "Series(Gamma(3*n)*Gamma(2/n+n),{n,Infinity,1})");
    check("Series(Gamma(n)/Gamma(n+2/n), {n,Infinity,1})", //
        "Series(Gamma(n)/Gamma(2/n+n),{n,Infinity,1})");
    check("Series(Gamma(n)*Gamma(2+1/n), {n,Infinity,1})", //
        "(Sqrt(1/n)+O(1/n)^(3/2))*E^((-1+Log(n))*n+Log(2*Pi)/2+O(1/n)^2)");
  }

  @Test
  public void testComplexityOfCatalanNumbers() {
    // the complexity function of the user decides
    check("FullSimplify(CatalanNumber(n+2)/CatalanNumber(n+1), ComplexityFunction->(Count(#,Power,{0,Infinity},Heads->True)&))", //
        "CatalanNumber(2+n)/CatalanNumber(1+n)");
    check("FullSimplify(CatalanNumber(n+2)/CatalanNumber(n+1), ComplexityFunction->LeafCount)", //
        "4-6/(3+n)");
  }
}
