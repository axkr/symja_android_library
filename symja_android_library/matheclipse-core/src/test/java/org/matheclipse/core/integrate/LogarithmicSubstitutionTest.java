package org.matheclipse.core.integrate;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.system.TestTags;
import org.matheclipse.core.system.ExprEvaluatorTestCase;

/** Definite integrals with powers of logarithms and with symbolic exponents. */
public class LogarithmicSubstitutionTest extends ExprEvaluatorTestCase {

  @Test
  public void testPowerOfLogarithm() {
    check("Integrate(Log(y)^p/y^4, {y,1,Infinity})", //
        "ConditionalExpression(Gamma(1+p)/3^(1+p),Re(p)>-1)");
    check("Integrate(y^c*Log(y)^p, {y,1,Infinity})", //
        "ConditionalExpression(Gamma(1+p)/(-1-c)^(1+p),Re(c)<-1&&Re(p)>-1)");
    check("Integrate(y^c*Log(y)^p, {y,0,1})", //
        "ConditionalExpression(((-1)^p*Gamma(1+p))/(1+c)^(1+p),Re(c)>-1&&Re(p)>-1)");
    check("Integrate(Log(3*y)^p/y^3, {y,1/3,Infinity}, Assumptions->p>0)", //
        "(9*Gamma(1+p))/2^(1+p)");
    // Log(y) is negative between 1/3 and 1
    check("N(Integrate(Log(y)^p/y^2, {y,1/3,Infinity}) /. p->1/2)", //
        "0.886227+I*1.54429");
  }

  @Test
  public void testConditionOfIncompleteGamma() {
    check("Integrate(y^p*Exp(-y), {y,0,1})", //
        "ConditionalExpression(Gamma(1+p)-Gamma(1+p,1),Re(p)>-1)");
    check("Integrate(y^p*Exp(-y), {y,0,1}, Assumptions->p>0)", //
        "Gamma(1+p)-Gamma(1+p,1)");
    check("Integrate(ExpIntegralE(p,y), {y,0,1})", //
        "ConditionalExpression(1/p-ExpIntegralE(1+p,1),Re(p)>0)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDivergent() {
    check("Integrate(Log(y)^p/y^4, {y,1,Infinity}, Assumptions->p<-2)", //
        "Integrate(Log(y)^p/y^4,{y,1,Infinity},Assumptions->p<-2)");
    check("Integrate(y^p*Exp(-y), {y,0,1}, Assumptions->p<-2)", //
        "Integrate(y^p/E^y,{y,0,1},Assumptions->p<-2)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testFunctionOfLogarithm() {
    check("Integrate(BesselJ(0,2*Log(y))/y^2, {y,1,Infinity})", //
        "1/Sqrt(5)");
    check("Integrate(Log(Log(y))^2/y^2, {y,1,Infinity})", //
        "EulerGamma^2+Pi^2/6");
    check("Integrate(Exp(-c*Log(y)^2), {y,0,Infinity})", //
        "ConditionalExpression((E^(1/(4*c))*Sqrt(Pi))/Sqrt(c),Re(c)>0)");
  }

  @Test
  public void testSymbolicPower() {
    check("Integrate(y^p, {y,2,Infinity})", //
        "ConditionalExpression(-2^(1+p)/(1+p),Re(p)<-1)");
    check("Integrate(5*y^p, {y,0,3}, Assumptions->Element(p,Reals))", //
        "ConditionalExpression((5*3^(1+p))/(1+p),p>-1)");
    check("Integrate((-3*y)^p, {y,0,1})", //
        "ConditionalExpression((-3)^p/(1+p),Re(p)>-1)");
    check("Integrate(Exp(-2*y^m), {y,0,Infinity})", //
        "ConditionalExpression(Gamma(1/m)/(2^(1/m)*m),m>0)");
    check("Integrate(y^p*Exp(-2*y^m), {y,0,Infinity}, Assumptions->m>0&&p>0)", //
        "Gamma((1+p)/m)/(2^((1+p)/m)*m)");
  }

  @Test
  public void testGaussian() {
    check("Integrate(y^2*Exp(-c*y^2+d*y), {y,-Infinity,Infinity})", //
        "ConditionalExpression(((2*c+d^2)*E^(d^2/(4*c))*Sqrt(Pi))/(4*c^(5/2)),Re(c)>0)");
    check("Integrate(y*Exp(-(y-u)^2/(2*w^2)), {y,-Infinity,Infinity}, Assumptions->w>0)", //
        "Sqrt(2*Pi)*u*w");
  }

  @Test
  public void testDuplicateCondition() {
    check("ConditionalExpression(1,a>0)+ConditionalExpression(u,a>0)", //
        "ConditionalExpression(1+u,a>0)");
  }

  @Test
  public void testDivergentPower() {
    check("Integrate(y^p, {y,0,Infinity})", //
        "Integrate(y^p,{y,0,Infinity})");
    check("Integrate(4*y^(2*p-1), {y,0,Infinity}, Assumptions->p>1)", //
        "Integrate(4/y^(1-2*p),{y,0,Infinity},Assumptions->p>1)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testZeroOfLogarithmInside() {
    check("Integrate(Log(5*y)^p*y, {y,0,1})[[2]]", //
        "Re(p)>-1");
    check("Integrate(Log(5*y)^(2*p), {y,0,1})[[2]]", //
        "Re(p)>-1/2");
    check("N(Integrate(Log(5*y)^p*y, {y,0,1}) /. p->1/2)", //
        "0.511198+I*0.0125331");
    check("Integrate((y-Log(3))^p*Exp(-y), {y,0,Infinity})[[2]]", //
        "Re(p)>-1");
    // a double zero
    check("Integrate((y^2-4*y+4)^p, {y,0,3})[[2]]", //
        "Re(p)>-1/2");
    check("Integrate(Log(5*y)^p*y, {y,0,1}, Assumptions->p<-2)", //
        "Integrate(y*Log(5*y)^p,{y,0,1},Assumptions->p<-2)");
  }

  @Test
  public void testSymbolicFrequency() {
    check("Integrate(Cos(w*Log(y))/y^4, {y,1,Infinity})", //
        "ConditionalExpression(3/(9+w^2),Abs(Im(w))<3)");
    check("Integrate(Cos(w*y)*Exp(-3*y), {y,0,Infinity})", //
        "ConditionalExpression(3/(9+w^2),Abs(Im(w))<3)");
    check("Integrate(Sin(2*w*y)*Exp(-3*y), {y,0,Infinity})[[2]]", //
        "Abs(Im(w))<3/2");
    check("Integrate(Cosh(w*y)*Exp(-3*y), {y,0,Infinity})[[2]]", //
        "Abs(Re(w))<3");
    check("Integrate(Cos(w*Log(y))/y^4, {y,1,Infinity}, Assumptions->w>0)", //
        "3/(9+w^2)");
  }
}
