package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Expansions of Bessel functions, and of products with them, at <code>Infinity</code>. */
public class BesselSeriesAtInfinityTest extends ExprEvaluatorTestCase {

  /** The relative error of the series at <code>x == 60</code> is of the size of the next term. */
  private void checkOrder(String function, int n) {
    check("With({f=" + function + "}, N(Abs(Normal(Series(f,{x,Infinity," + n
        + "}))-f)/Abs(f)/.x->60, 20)<10/1000^(" + n + "/2))", "True");
  }

  @Test
  public void testForms() {
    check("Series(BesselJ(3,x),{x,Infinity,2})", //
        "Cos(x+Pi/4+O(1/x)^3)*(Sqrt(2/Pi)*Sqrt(1/x)+O(1/x)^(5/2))+(-35/4*(1/x)^(3/2)/Sqrt(\n" //
        + "2*Pi)+O(1/x)^(5/2))*Sin(x+Pi/4+O(1/x)^3)");
    check("Series(BesselY(1,x),{x,Infinity,2})", //
        "Cos(x+Pi/4+O(1/x)^3)*(-3/4*(1/x)^(3/2)/Sqrt(2*Pi)+O(1/x)^(5/2))+(-Sqrt(2/Pi)*Sqrt(1/x)+O(1/x)^(\n" //
        + "5/2))*Sin(x+Pi/4+O(1/x)^3)");
    check("Series(BesselI(1/3,2*x),{x,Infinity,1})", //
        "(Sqrt(1/x)/(2*Sqrt(Pi))+O(1/x)^(3/2))*E^(2*x+O(1/x)^2)+((I*1/2*Sqrt(1/x))/Sqrt(Pi)+O(1/x)^(\n" //
        + "3/2))*E^(-2*x+I*1/3*Pi+O(1/x)^2)");
    check("Series(BesselK(1,x)/x,{x,Infinity,3})", //
        "(Sqrt(Pi/2)*(1/x)^(3/2)+3/8*Sqrt(Pi/2)*(1/x)^(5/2)-15/128*Sqrt(Pi/2)*(1/x)^(7/2)+O(1/x)^\n" //
        + "4)*E^(-x+O(1/x)^4)");
    check("Series(E^x*BesselK(2,x),{x,Infinity,2})", //
        "Sqrt(Pi/2)*Sqrt(1/x)+15/8*Sqrt(Pi/2)*(1/x)^(3/2)+O(1/x)^(5/2)");
    check("1/x+Series(BesselK(4,x),{x,Infinity,1})", //
        "(Sqrt(Pi/2)*Sqrt(1/x)+O(1/x)^(3/2))*E^(-x+O(1/x)^2)+1/x");
    check("Series(BesselJ(5,x)/Sqrt(x)+1/x,{x,Infinity,1})", //
        "1/x+O(1/x)^2+Cos(x+Pi/4+O(1/x)^2)*(-Sqrt(2/Pi)/x+O(1/x)^2)+(99/(4*Sqrt(2*Pi)*x^2)+O(1/x)^(\n" //
        + "5/2))*Sin(x+Pi/4+O(1/x)^2)");
  }

  @Test
  public void testFormsOfConstants() {
    check("InputForm(Series(HankelH1(1,x),{x,Infinity,2}))", //
        "SeriesData(x,Infinity,{Sqrt(2/Pi),0,(I*3/4)/Sqrt(2*Pi)},1,5,2)*E^SeriesData(x,Infinity,{I,-I*3/4*Pi},-1,3,1)");
    check("InputForm(Series(HankelH2(v,x),{x,Infinity,1}))", //
        "SeriesData(x,Infinity,{Sqrt(2/Pi)},1,3,2)*E^SeriesData(x,Infinity,{-I,I*1/4*Pi*(1+2*v)},-1,2,1)");
    check("InputForm(Series(BesselJ(1,3*Pi*x),{x,Infinity,2}))", //
        "Cos(SeriesData(x,Infinity,{3*Pi,Pi/4},-1,3,1))*SeriesData(x,Infinity,{-Sqrt(2/3)/Pi},1,5,2) + SeriesData(x,Infinity,{1/(4*Sqrt(6)*Pi^2)},3,5,2)*Sin(SeriesData(x,Infinity,{3*Pi,Pi/4},-1,3,1))");
    check("InputForm(Series(BesselK(1,Pi*x),{x,Infinity,2}))", //
        "SeriesData(x,Infinity,{1/Sqrt(2),0,3/(8*Sqrt(2)*Pi)},1,5,2)*E^SeriesData(x,Infinity,{-Pi},-1,3,1)");
    check("InputForm(Series(BesselJ(1,b*x),{x,Infinity,1},Assumptions->b>0))", //
        "Cos(SeriesData(x,Infinity,{b,Pi/4},-1,2,1))*SeriesData(x,Infinity,{-Sqrt(2/Pi)/Sqrt(b)},1,3,2) + SeriesData(x,Infinity,{3/(4*b^(3/2)*Sqrt(2*Pi))},3,4,2)*Sin(SeriesData(x,Infinity,{b,Pi/4},-1,2,1))");
    check("InputForm(Series(x^2*BesselJ(1,x),{x,Infinity,0}))", //
        "Cos(SeriesData(x,Infinity,{1,Pi/4},-1,3,1))*SeriesData(x,Infinity,{-Sqrt(2/Pi)},-3,1,2) + SeriesData(x,Infinity,{3/(4*Sqrt(2*Pi))},-1,1,2)*Sin(SeriesData(x,Infinity,{1,Pi/4},-1,3,1))");
    check("InputForm(Series(5*BesselK(0,x),{x,Infinity,0}))", //
        "SeriesData(x,Infinity,{5*Sqrt(Pi/2)},1,2,2)*E^SeriesData(x,Infinity,{-1},-1,2,1)");
    check("Normal(Series(BesselJ(4,x),{x,Infinity,1}))", //
        "(Sqrt(2/Pi)*Cos(Pi/4-x))/Sqrt(x)+63/4*Sin(Pi/4-x)/(Sqrt(2*Pi)*x^(3/2))");
    check("Normal(Series(Sqrt(4+x),{x,Infinity,2}))", //
        "-2/x^(3/2)+2/Sqrt(x)+Sqrt(x)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testValues() {
    checkOrder("BesselJ(3,x)", 3);
    checkOrder("BesselJ(4,x)", 4);
    checkOrder("BesselJ(1,x)", 4);
    checkOrder("BesselJ(-7/5,2*x)", 4);
    checkOrder("BesselJ(1/2+I/3,x)", 4);
    checkOrder("BesselJ(5/2,x)", 4);
    checkOrder("(x^2*Cos(x)-3*x*Sin(x)+1)/x^(7/2)", 5);
    checkOrder("BesselY(2,x)", 4);
    checkOrder("BesselY(5/7,x)", 4);
    checkOrder("BesselI(1,x)", 4);
    checkOrder("BesselK(2,3*x)*x^2", 3);
    checkOrder("BesselI(2,x)/(E^x*Sqrt(x))", 4);
    checkOrder("BesselJ(2/7,x)*x^(1/3)", 3);
    checkOrder("HankelH1(1/3+I/2,x)", 3);
    checkOrder("HankelH2(2,3*x)/x", 3);
    checkOrder("BesselK(1,Pi*x)/x", 2);
    checkOrder("BesselI(1,Pi*x)", 3);
  }

  /** The first term which is left out is of the order <code>x^(-n-1/2)</code>. */
  @Test
  public void testPowerInFrontOfBessel() {
    for (int n = 0; n < 2; n++) {
      check("With({f=x^2*BesselJ(1,x)}, N(Abs(Normal(Series(f,{x,Infinity," + n
          + "}))-f)*x^(" + n + "+1/2)/.x->{60,240}, 20)<1)//Thread", "{True,True}");
    }
  }

  @Test
  public void testProductOfOrderZero() {
    check("Series(Sin(x)/x^2,{x,Infinity,0})", //
        "(1/x^2+O(1/x)^3)*Sin(x+O(1/x)^2)");
    check("Series(y*E^(3/y),{y,0,0})", //
        "(y+O(y)^2)*E^(3/y+O(y)^2)");
  }

  @Test
  public void testUnknownScale() {
    check("Series(BesselJ(2,b*x),{x,Infinity,1})", //
        "BesselJ(2,b*x+O(1/x)^2)");
  }

  @Test
  public void testLeadingTermNextToEssentialFactor() {
    check("Series(Sin(x)/x^3,{x,Infinity,1})", //
        "(1/x^3+O(1/x)^4)*Sin(x+O(1/x)^2)");
    check("Series(E^(2*x)/x^4,{x,Infinity,2})", //
        "(1/x^4+O(1/x)^5)*E^(2*x+O(1/x)^3)");
    check("Series(y^3*Cos(1/y),{y,0,1})", //
        "(y^3+O(y)^4)*Cos(1/y+O(y)^2)");
  }
}
