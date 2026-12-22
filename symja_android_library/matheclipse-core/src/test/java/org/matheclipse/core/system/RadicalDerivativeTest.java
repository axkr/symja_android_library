package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Integrals of algebraic functions which are algebraic, and of <code>Root</code> objects. */
public class RadicalDerivativeTest extends ExprEvaluatorTestCase {

  /** Integrated term by term these are elliptic integrals. */
  @Test
  public void testDerivativeOfRadicalSum() {
    check("Integrate(D((x^2+11)^(1/3)*x,x),x)", //
        "x*(11+x^2)^(1/3)");
    check("Integrate(D((x^3+5)^(2/7)/x,x),x)", //
        "(5+x^3)^(2/7)/x");
    check("Integrate(D((x^2-x+3)^(1/4)/(x+2),x),x)", //
        "(3-x+x^2)^(1/4)/(2+x)");
    check("Integrate(D((x^2+11)^(1/3)*(x-2)+(x^2+11)^(2/3)*x,x),x)", //
        "(-2+x)*(11+x^2)^(1/3)+x*(11+x^2)^(2/3)");
    check("Integrate(D((x^2+11)^(1/3)*x,x),{x,0,4})", //
        "12");
  }

  @Test
  public void testDerivativeOfRealRoot() {
    check("Integrate(D(x^2*CubeRoot(x^2+11),x),x)", //
        "x^2*Surd(11+x^2,3)");
    check("Integrate(D(Surd(x^3-4,5)^2*x,x),x)", //
        "x*Surd(-4+x^3,5)^2");
    // the radicand changes its sign at Sqrt(3)
    check("Integrate(D(Surd(x^2-3,3)*x,x),{x,0,2})", //
        "2");
  }

  /** The antiderivative is not algebraic. */
  @Test
  public void testNoAlgebraicAntiderivative() {
    check("FreeQ(Integrate((x^2+11)^(1/3)+x^2/(x^2+11)^(2/3),x),EllipticF)", //
        "False");
    check("Integrate((x^2+11)^(1/3)+x^2/(x^2+11)^(2/3),x,Method->\"RadicalDerivative\")", //
        "Integrate(x^2/(11+x^2)^(2/3)+(11+x^2)^(1/3),x,Method->RadicalDerivative)");
  }

  @Test
  public void testDerivativeOfRoot() {
    check("D(Root(#^3+4*#-x&,1),x)", //
        "1/(4+3*Root(4*#1+#1^3-x&,1,0)^2)");
    check("D(Root(#^5+x*#-2&,1),x)", //
        "-Root(-2+#1^5+#1*x&,1,0)/(x+5*Root(-2+#1^5+#1*x&,1,0)^4)");
    check("D(Root(#^5+#-3&,1),x)", //
        "0");
    // the numeric derivative
    check("f=Root(#^3+4*#-x^2&,1); Chop((f/.x->2.0001)-(f/.x->1.9999)-0.0002*(D(f,x)/.x->2.0),10^-9)", //
        "0");
  }

  @Test
  public void testIntegralOfRoot() {
    check("Integrate(Root(#^3+4*#-x&,1),x)", //
        "3/4*x*Root(4*#1+#1^3-x&,1,0)-Root(4*#1+#1^3-x&,1,0)^2");
    check("f=x/Root(#^5+#-x&,1); r=D(Integrate(f,x),x)-f; Chop({r/.x->1.5,r/.x->3.25})", //
        "{0,0}");
    // without a constant of the integration
    check("Integrate(Root(#^3+4*#+1-x&,1),x)/.x->1", //
        "0");
    check("Integrate(Root(#^3+4*#-x&,1),{x,0,5})", //
        "11/4");
  }

  /** The first root jumps at x == -2, where two more become real. */
  @Test
  public void testDefiniteAcrossJump() {
    check("Integrate(Root(#^3-3*#-x&,1),{x,-3,3})", //
        "Integrate(Root(-3*#1+#1^3-x&,1,0),{x,-3,3})");
    check("Chop(N(Integrate(Root(#^3-3*#-x&,2),{x,-1,1})))", //
        "0");
  }

  /** The points along the first and the second parameter of a region. */
  @Test
  public void testRegionPlotPoints() {
    check("Union(Cases(ParametricPlot({u*Cos(v),u*Sin(v)},{u,0,1},{v,0,3},PlotPoints->{6,11}),"
        + "Line(p_):>Length(p),Infinity))", //
        "{6,11}");
    check("Union(Cases(ParametricPlot({u*Cos(v),u*Sin(v)},{u,0,1},{v,0,3},PlotPoints->9),"
        + "Line(p_):>Length(p),Infinity))", //
        "{9}");
    // message: The value of the option PlotPoints -> {4,1} is not an integer >= 2.
    check("Head(ParametricPlot({u*Cos(v),u*Sin(v)},{u,0,1},{v,0,3},PlotPoints->{4,1}))", //
        "ParametricPlot");
  }

  /** The first root is <code>x</code> up to the real root of the other factor, and that one then. */
  @Test
  public void testRootOfReduciblePolynomial() {
    check("FreeQ(Integrate(Root((#^3+#-3)*(#-x)&,1),x),Integrate)", //
        "False");
  }

  /** The integrand has a pole where the root has a certain value. */
  @Test
  public void testDefiniteAcrossPole() {
    check("FreeQ(Integrate(1/Root(#^3+2*#-x&,1)^2,{x,-1,2}),Integrate)", //
        "False");
    check("FreeQ(Integrate(1/Root(#^3+2*#-x&,1),{x,-1,2}),Integrate)", //
        "False");
    check("FreeQ(Integrate(Root(#^3+2*#-x&,1)/(x-1),{x,0,2}),Integrate)", //
        "False");
    check("FreeQ(Integrate(1/(Root(#^3+2*#-x&,1)-1),{x,2,5}),Integrate)", //
        "False");
  }

  /** A decreasing root, swapped bounds, two different roots. */
  @Test
  public void testDefiniteOfRoots() {
    check("Integrate(Root(#^3+2*#+x&,1),{x,0,3})", //
        "-7/4");
    check("Integrate(Root(#^3+4*#-x&,1),{x,5,0})", //
        "-11/4");
    check("Integrate(Root(#^3+4*#-x&,1)+Root(#^3+4*#+x&,1),{x,0,5})", //
        "0");
    check("f=1/Root(#^3+4*#-x&,1)^2; Chop(N(Integrate(f,{x,1,3}))-NIntegrate(f,{x,1,3}),10^-8)", //
        "0");
  }

  @Test
  public void testHigherDerivativeWithInexactFactor() {
    check("{D(2.4*z,{x,2}),D(3.5*x^2,{x,3})}", //
        "{0,0}");
    check("{D(3.5*a,{x,0}),D(3.5*a*x^3,{x,2})}", //
        "{3.5*a,21.0*a*x}");
  }

  @Test
  public void testDerivativeOfInequality() {
    check("{D(x^2>3,x),D(x!=5,x),D(1<x<3,{x,2})}", //
        "{D(x^2>3,x),D(x!=5,x),D(1<x<3,{x,2})}");
    check("D(x^2==3*x,x)", //
        "2*x==3");
  }

  @Test
  public void testDerivativeOfOrderZeroOfInequality() {
    check("{D(x>2,{x,0}),D(x^2<=y,{x,0}),D(x>2,{x,1})}", //
        "{x>2,x^2<=y,D(x>2,{x,1})}");
  }
}
