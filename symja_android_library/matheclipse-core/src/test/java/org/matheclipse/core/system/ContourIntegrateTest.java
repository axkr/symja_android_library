package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.integrate.ContourPath;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * <code>ContourIntegrate(f, Element(z, contour))</code>: the residue theorem, integration over the
 * parameters of the contour and numerical integration.
 */
public class ContourIntegrateTest extends ExprEvaluatorTestCase {

  /** Conjugate(z) gives 2*I times the enclosed area, negative for a clockwise contour. */
  @Test
  public void testOrientationOfShapes() {
    check("ContourIntegrate(Conjugate(z), Element(z, Circle()))", //
        "I*2*Pi");
    check("ContourIntegrate(Conjugate(z), Element(z, Circle({0,0},{2,1})))", //
        "I*4*Pi");
    check("ContourIntegrate(Conjugate(z), Element(z, Rectangle({0,0},{1,1})))", //
        "I*2");
    // the vertices of a Triangle or Polygon given clockwise are run counterclockwise
    check("ContourIntegrate(Conjugate(z), Element(z, Triangle({{0,0},{0,1},{1,0}})))", //
        "I");
    check("ContourIntegrate(Conjugate(z), Element(z, RegularPolygon(4)))", //
        "I*4");
    check("ContourIntegrate(Conjugate(z), Element(z, Annulus({0,0},{1,2})))", //
        "I*6*Pi");
    check("ContourIntegrate(Conjugate(z), Element(z, Annulus({0,0},{1,2},{0,Pi/2})))", //
        "I*3/2*Pi");
    check("ContourIntegrate(Conjugate(z), Element(z, Disk({0,0},2,{0,Pi/2})))", //
        "I*2*Pi");
    check(
        "ContourIntegrate(Conjugate(z), Element(z,"
            + " Polygon({{0,0},{3,0},{3,3},{0,3}} -> {{1,1},{2,1},{2,2},{1,2}})))", //
        "I*16");
    // a Line and a ParametricRegion are run as written
    check("ContourIntegrate(Conjugate(z), Element(z, Line({{0,0},{0,1},{1,1},{1,0},{0,0}})))", //
        "-I*2");
    check(
        "ContourIntegrate(Conjugate(z), Element(z,"
            + " ParametricRegion({Cos(t),-Sin(t)},{{t,0,2*Pi}})))", //
        "-I*2*Pi");
  }

  @Test
  public void testDirection() {
    check("ContourIntegrate(1/z, Element(z, Circle()), Direction->\"Clockwise\")", //
        "-I*2*Pi");
    check("ContourIntegrate(1/z, Element(z, Circle({0,0},1,{0,Pi})), Direction->\"Clockwise\")", //
        "-I*Pi");
    check(
        "ContourIntegrate(Conjugate(z), Element(z, Rectangle({0,0},{1,1})),"
            + " Direction->\"Clockwise\")", //
        "-I*2");
    check(
        "ContourIntegrate(Conjugate(z), Element(z, Annulus({0,0},{1,2})),"
            + " Direction->\"Clockwise\")", //
        "-I*6*Pi");
    check("ContourIntegrate(1/(z-a), Element(z, Circle()), Direction->\"Clockwise\")", //
        "ConditionalExpression(Piecewise({{-I*2*Pi,Abs(a)<1}},0),Abs(a)!=1)");
    check(
        "ContourIntegrate(1/(z-1), Element(z, Circle()), Direction->\"Clockwise\","
            + " PrincipalValue->True)", //
        "-I*Pi");
    check("ContourIntegrate(1.0/z, Element(z, Circle()), Direction->\"Clockwise\")", //
        "I*(-6.28319)");
    // what runs clockwise already stays as it is
    check("ContourIntegrate(1/z, Element(z, Circle({0,0},1,{0,Pi/2})), Direction->\"Clockwise\")", //
        "-I*1/2*Pi");
    check("ContourIntegrate(1/z, Element(z, Circle({0,0},1,{Pi/2,0})), Direction->\"Clockwise\")", //
        "-I*1/2*Pi");
    check(
        "ContourIntegrate(Conjugate(z), Element(z, Annulus({0,0},{1,2},{Pi/2,0})),"
            + " Direction->\"Clockwise\")", //
        "-I*3/2*Pi");
    // the points give the direction of a line and of a parametric curve
    check("ContourIntegrate(z, Element(z, Line({{0,0},{1,0}})), Direction->\"Clockwise\")", //
        "1/2");
    check(
        "ContourIntegrate(Conjugate(z), Element(z,"
            + " ParametricRegion({Cos(t),Sin(t)},{{t,0,2*Pi}})), Direction->\"Clockwise\")", //
        "I*2*Pi");
    // other values of the option
    check("ContourIntegrate(1/z, Element(z, Circle()), Direction->Automatic)", //
        "I*2*Pi");
    check("ContourIntegrate(1/z, Element(z, Circle()), Direction->\"CounterClockwise\")", //
        "ContourIntegrate(1/z,z∈Circle(),Direction->CounterClockwise)");
    check("ContourIntegrate(1/z, Element(z, Circle()), Direction->-1)", //
        "ContourIntegrate(1/z,z∈Circle(),Direction->-1)");
  }

  /** The boundary of every part of the region runs counterclockwise. */
  @Test
  public void testCrossingPolygon() {
    check("ContourIntegrate(1/(z-1/4-I/2), Element(z, Polygon({{0,0},{1,1},{1,0},{0,1}})))", //
        "I*2*Pi");
    check("ContourIntegrate(1/(z-3/4-I/2), Element(z, Polygon({{0,0},{1,1},{1,0},{0,1}})))", //
        "I*2*Pi");
    check("ContourIntegrate(1/(z-1/2-I/4), Element(z, Polygon({{0,0},{1,1},{1,0},{0,1}})))", //
        "0");
    // two triangles with the area 1/4
    check("ContourIntegrate(Conjugate(z), Element(z, Polygon({{0,0},{1,1},{1,0},{0,1}})))", //
        "I");
    // a quarter of the angle on each side of the crossing
    check(
        "ContourIntegrate(1/(z-1/2-I/2), Element(z, Polygon({{0,0},{1,1},{1,0},{0,1}})),"
            + " PrincipalValue->True)", //
        "I*Pi");
    // two squares which touch in a corner
    check(
        "ContourIntegrate(Conjugate(z), Element(z,"
            + " Polygon({{0,0},{1,0},{1,1},{2,1},{2,2},{1,2},{1,1},{0,1}})))", //
        "I*4");
  }

  @Test
  public void testReversedSectors() {
    check("ContourIntegrate(Conjugate(z), Element(z, Annulus({0,0},{1,2},{Pi/2,0})))", //
        "-I*3/2*Pi");
    check("ContourIntegrate(Conjugate(z), Element(z, Disk({0,0},1,{Pi/2,0})))", //
        "ContourIntegrate(Conjugate(z),z∈Disk({0,0},1,{Pi/2,0}))");
    check("ContourIntegrate(1/(z-1), Element(z, Circle({0,0},1,{-Pi/2,Pi/2})))", //
        "ContourIntegrate(1/(z-1),z∈Circle({0,0},1,{(-1)*1/2*Pi,Pi/2}))");
  }

  @Test
  public void testResiduesRational() {
    check("ContourIntegrate(1/z, z ∈ Circle())", //
        "I*2*Pi");
    check("ContourIntegrate(1/(1+z^4), Element(z, Circle({0,1},1)))", //
        "Pi/Sqrt(2)");
    check("ContourIntegrate(1/(1+z^4), Element(z, Circle({0,0},2)))", //
        "0");
    check("ContourIntegrate(1/(1+z^2), Element(z, Circle({0,1},1)))", //
        "Pi");
    check("ContourIntegrate(1/(z-1)^3, Element(z, Circle({1,0},2)))", //
        "0");
    check("ContourIntegrate(1/(z^3-1), Element(z, Circle({1,0},1)))", //
        "I*2/3*Pi");
    check("ContourIntegrate(1/((z-I/2)^3*(z+2)), Element(z, Circle()))", //
        "(752/4913+I*832/4913)*Pi");
    check("ContourIntegrate(z^2/(z^6+1), Element(z, Polygon({{-2,0},{2,0},{0,2}})))", //
        "Pi/3");
    check("ContourIntegrate(1/z^2+1/(z-2), Element(z, RegularPolygon(3,6)))", //
        "I*2*Pi");
    check("ContourIntegrate(1/z, Element(z, Annulus({0,0},{1,2})))", //
        "0");
    check("ContourIntegrate(1/z, Element(z, Disk({3,0},1)))", //
        "0");
    check(
        "ContourIntegrate(1/z, Element(z,"
            + " Polygon({{{-1,-1},{1,-1},{0,1}},{{2,0},{3,0},{2,1}}})))", //
        "I*2*Pi");
    check("ContourIntegrate(1/z, Element(z, Region(Circle())))", //
        "I*2*Pi");
  }

  @Test
  public void testWindingNumber() {
    // twice around the square
    check(
        "ContourIntegrate(1/z, Element(z,"
            + " Line({{1,0},{0,1},{-1,0},{0,-1},{1,0},{0,1},{-1,0},{0,-1},{1,0}})))", //
        "I*4*Pi");
    // an arc runs from the first angle to the second one, as often as they say
    check("ContourIntegrate(1/z, Element(z, Circle({0,0},1,{0,4*Pi})))", //
        "I*4*Pi");
    check("ContourIntegrate(1/z, Element(z, Circle({0,0},1,{0,3*Pi})))", //
        "I*3*Pi");
    check("ContourIntegrate(1/z, Element(z, Circle({0,0},1,{Pi,0})))", //
        "-I*Pi");
    check("ContourIntegrate(1/z, Element(z, ParametricRegion({Cos(t),Sin(t)},{{t,0,2*Pi}})))", //
        "I*2*Pi");
  }

  @Test
  public void testOpenPaths() {
    check("ContourIntegrate(1/z, Element(z, Circle({0,0},1,{0,Pi})))", //
        "I*Pi");
    // above and below the pole
    check("ContourIntegrate(1/z, Element(z, Line({{1,0},{0,1},{-1,0}})))", //
        "I*Pi");
    check("ContourIntegrate(1/z, Element(z, Line({{1,0},{0,-1},{-1,0}})))", //
        "-I*Pi");
    check("ContourIntegrate(1/z, Element(z, Line({{1,0},{2,0}})))", //
        "Log(2)");
    check("ContourIntegrate(1/z^2, Element(z, Line({{1,0},{0,1}})))", //
        "1+I");
    check("ContourIntegrate(z^2, Element(z, Line({{0,0},{1,0},{1,1}})))", //
        "-2/3+I*2/3");
    check("ContourIntegrate(1/(z^4+5*z^2+4), Element(z, Line({{-10,0},{10,0}})))", //
        "1/6*(Pi-4*ArcTan(1/10)+2*ArcTan(1/5))");
    check("ContourIntegrate(E^z, Element(z, Line({{0,0},{0,Pi}})))", //
        "-2");
    check("ContourIntegrate(z, Element(z, Line({{a,0},{b,0}})))", //
        "1/2*(-a^2+b^2)");
    // symbolic corners: the lower and the upper one
    check("ContourIntegrate(z^2, Element(z, Rectangle({a,b},{c,d})))", //
        "0");
  }

  @Test
  public void testTranscendentalPoles() {
    check("ContourIntegrate(Tan(z), Element(z, Circle({0,0},2)))", //
        "-I*4*Pi");
    check("ContourIntegrate(Tanh(z), Element(z, Circle({0,0},2)))", //
        "I*4*Pi");
    check("ContourIntegrate(Coth(z), Element(z, Circle({0,0},4)))", //
        "I*6*Pi");
    check("ContourIntegrate(Sec(z), Element(z, Circle({0,0},2)))", //
        "0");
    check("ContourIntegrate(1/Sin(z), Element(z, Circle({0,0},4)))", //
        "-I*2*Pi");
    check("ContourIntegrate(1/(E^z-1), Element(z, Circle({0,0},7)))", //
        "I*6*Pi");
    check("ContourIntegrate(1/(z^2*(E^z-1)), Element(z, Circle()))", //
        "I*1/6*Pi");
    check("ContourIntegrate(E^z/Sin(z)^2, Element(z, Circle()))", //
        "I*2*Pi");
    check("ContourIntegrate(Sin(z)/(z^2+Pi^2), Element(z, Circle({0,0},4)))", //
        "I*2*Sinh(Pi)");
    check("ContourIntegrate(Gamma(z), Element(z, Circle({0,0},5/2)))", //
        "I*Pi");
    check("ContourIntegrate(Zeta(z), Element(z, Circle({1,0},1/2)))", //
        "I*2*Pi");
    check("ContourIntegrate(BesselJ(0,z)/z, Element(z, Circle()))", //
        "I*2*Pi");
  }

  @Test
  public void testEssentialAndRemovableSingularities() {
    check("ContourIntegrate(E^(1/z), Element(z, Circle()))", //
        "I*2*Pi");
    check("ContourIntegrate(Sin(1/z), Element(z, Circle()))", //
        "I*2*Pi");
    check("ContourIntegrate(z*E^(1/z), Element(z, Circle()))", //
        "I*Pi");
    check("ContourIntegrate(E^(1/z)/(z-2), Element(z, Circle()))", //
        "-I*2*(-1+Sqrt(E))*Pi");
    check("ContourIntegrate(E^z/z^3, Element(z, Circle()))", //
        "I*Pi");
    check("ContourIntegrate(Sin(z)/z^4, Element(z, Circle()))", //
        "-I*1/3*Pi");
    check("ContourIntegrate(Sin(z)/z, Element(z, Circle()))", //
        "0");
    // removable singularities on the contour
    check("ContourIntegrate((z^2-1)/(z-1), Element(z, Circle()))", //
        "0");
    check("ContourIntegrate(Sin(z-1)/(z-1), Element(z, Circle()))", //
        "0");
    check("ContourIntegrate(Cos(z^2), Element(z, Rectangle({-1,-1},{1,1})))", //
        "0");
  }

  @Test
  public void testBranchCuts() {
    // the cut misses the disk
    check("ContourIntegrate(Log(z), Element(z, Circle({3,0},1)))", //
        "0");
    // the contour crosses the cut
    check("ContourIntegrate(Log(z), Element(z, Circle()))", //
        "-I*2*Pi");
    check("ContourIntegrate(Log(z), Element(z, Rectangle({-1,-1},{1,1})))", //
        "-I*2*Pi");
    check("ContourIntegrate(Sqrt(z), Element(z, Circle()))", //
        "-I*4/3");
    check("ContourIntegrate(1/Sqrt(z), Element(z, Circle()))", //
        "I*4");
    check("ContourIntegrate(Log(z)/z, Element(z, Circle()))", //
        "0");
    check("ContourIntegrate(Log(z)/(z-3), Element(z, Circle()))", //
        "I*2*Pi*Log(4/3)");
    // the path is split where it crosses the cut
    check("ContourIntegrate(Sqrt(z-5), Element(z, Circle()))", //
        "I*32/3-I*8*Sqrt(6)");
    check("ContourIntegrate(Log(z), Element(z, Circle({0,0},1,{0,2*Pi})))", //
        "-I*2*Pi");
    check("ContourIntegrate(Log(z), Element(z, Line({{-1,-1},{-1,1}})))", //
        "I*1/2*(-4+Pi+2*Log(2))");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testNotAnalytic() {
    check("ContourIntegrate(Abs(z-1), Element(z, Circle()))", //
        "-I*8/3");
    check("ContourIntegrate(Re(z), Element(z, Circle()))", //
        "I*Pi");
    // no pole on the path: the option changes nothing
    check("ContourIntegrate(Abs(z), Element(z, Line({{0,0},{1,0}})), PrincipalValue->True)", //
        "1/2");
    // divergent
    check("ContourIntegrate(Abs(z)/(z-1), Element(z, Circle()))", //
        "ContourIntegrate(Abs(z)/(z-1),z∈Circle())");
    check("ContourIntegrate(Conjugate(z)/(z-3), Element(z, Circle()))", //
        "-I*2/3*Pi");
  }

  @Test
  public void testPolesOnContour() {
    // on a closed contour
    check("ContourIntegrate(1/(z-1), Element(z, Circle()))", //
        "Undefined");
    check("ContourIntegrate(1/(z-1)^2, Element(z, Circle()))", //
        "Undefined");
    // Integral of 1/z does not converge on z∈Line({{-1,0},{1,0}})
    check("ContourIntegrate(1/z, Element(z, Line({{-1,0},{1,0}})))", //
        "ContourIntegrate(1/z,z∈Line({{-1,0},{1,0}}))");

    check("ContourIntegrate(1/(z-1), Element(z, Circle()), PrincipalValue->True)", //
        "I*Pi");
    check("ContourIntegrate(E^z/(z-1), Element(z, Circle()), PrincipalValue->True)", //
        "I*E*Pi");
    check("ContourIntegrate(1/Sin(z), Element(z, Circle({1,0},1)), PrincipalValue->True)", //
        "I*Pi");
    // a corner of a square counts with a quarter
    check("ContourIntegrate(1/z, Element(z, Rectangle({0,0},{1,1})), PrincipalValue->True)", //
        "I*1/2*Pi");
    check("ContourIntegrate(1/z, Element(z, Line({{-1,0},{1,0}})), PrincipalValue->True)", //
        "0");
    check("ContourIntegrate(1/z, Element(z, Line({{-2,0},{1,0}})), PrincipalValue->True)", //
        "-Log(2)");
    // no principal value for a double pole or at the end of a path
    check("ContourIntegrate(1/(z-1)^2, Element(z, Circle()), PrincipalValue->True)", //
        "ContourIntegrate(1/(z-1)^2,z∈Circle(),PrincipalValue->True)");
    check("ContourIntegrate(1/z, Element(z, Line({{0,0},{1,0}})), PrincipalValue->True)", //
        "ContourIntegrate(1/z,z∈Line({{0,0},{1,0}}),PrincipalValue->True)");
  }

  @Test
  public void testPoleCloseToContour() {
    check("ContourIntegrate(1/(z-1-1/10^12), Element(z, Circle()))", //
        "0");
    check("ContourIntegrate(1/(z-1+1/10^12), Element(z, Circle()))", //
        "I*2*Pi");
  }

  @Test
  public void testEllipseTriangleSectorAndParametric() {
    check("ContourIntegrate(1/(z-2), Element(z, Circle({0,0},{2,1})), PrincipalValue->True)", //
        "I*Pi");
    check("ContourIntegrate(1/(z-1/4-I/4), Element(z, Triangle()))", //
        "I*2*Pi");
    // the corner of a sector with the angle Pi/2
    check("ContourIntegrate(1/z, Element(z, Disk({0,0},1,{-Pi/4,Pi/4})), PrincipalValue->True)", //
        "I*1/2*Pi");
    check("ContourIntegrate(1/(z-1/2), Element(z, Rectangle()))", //
        "Undefined");
    check(
        "ContourIntegrate(1/(z-I), Element(z, ParametricRegion({Cos(t),Sin(t)},{{t,0,2*Pi}})),"
            + " PrincipalValue->True)", //
        "I*Pi");
    // a list of integrands
    check("ContourIntegrate({1/z, z}, Element(z, Circle()))", //
        "{I*2*Pi,0}");
  }

  @Test
  public void testParameters() {
    check("ContourIntegrate(k/z, Element(z, Circle()))", //
        "I*2*k*Pi");
    check("ContourIntegrate(E^(k*z)/z^2, Element(z, Circle()))", //
        "I*2*k*Pi");
    check("ContourIntegrate(1/z, Element(z, Circle({0,0},r)))", //
        "I*2*Pi");
    check("ContourIntegrate(1/(z-c), Element(z, Circle({c,0},1)))", //
        "I*2*Pi");
    // the condition says that no pole is on the circle
    check("ContourIntegrate(1/(z-a), Element(z, Circle()))", //
        "ConditionalExpression(Piecewise({{I*2*Pi,Abs(a)<1}},0),Abs(a)!=1)");
    check("ContourIntegrate(1/(z-a), Element(z, Circle()), GenerateConditions->False)", //
        "Piecewise({{I*2*Pi,Abs(a)<1}},0)");
    check("ContourIntegrate(1/(z-a), Element(z, Circle()), Assumptions->a>1)", //
        "0");
    check("ContourIntegrate(1/(z-a), Element(z, Circle()), Assumptions->Abs(a)<1)", //
        "I*2*Pi");
    check("ContourIntegrate(1/(z-2), Element(z, Circle({0,0},r)))", //
        "ConditionalExpression(Piecewise({{I*2*Pi,2<r}},0),2!=r)");
    check("ContourIntegrate(1/(z-a), Element(z, Annulus({0,0},{1,2})))", //
        "ConditionalExpression(Piecewise({{I*2*Pi,Abs(a)<2&&Abs(a)>=1}},0),Abs(a)!=2&&Abs(a)!=\n"
            + "1)");
    check("ContourIntegrate(1/((z-a)*(z-3)), Element(z, Circle()), Assumptions->Abs(a)<1)", //
        "(I*2*Pi)/(-3+a)");
    check("ContourIntegrate(1/((z-a)*(z-b)), Element(z, Circle()))", //
        "ConditionalExpression(Piecewise({{(-I*2*Pi)/(a-b),Abs(a)>=1&&Abs(b)<1},{(I*2*Pi)/(a-b),Abs(a)<\n"
            + "1&&Abs(b)>=1}},0),Abs(a)!=1&&Abs(b)!=1)");
    // -I*a and I*a are inside together, and their residues cancel
    check("ContourIntegrate(1/(z^2+a^2), Element(z, Circle()))", //
        "ConditionalExpression(0,Abs(a)!=1)");
    check("ContourIntegrate(z/(z^2+a^2), Element(z, Circle()))", //
        "ConditionalExpression(Piecewise({{I*2*Pi,Abs(a)<1}},0),Abs(a)!=1)");
  }

  @Test
  public void testRootsOfPolynomials() {
    // no roots in radicals: the residues at Root objects, all of them inside
    check("N(ContourIntegrate(z^4/(z^5-z-1), Element(z, Circle({0,0},2))))", //
        "I*6.28319");
    check("ContourIntegrate(1/(z^5-z-1), Element(z, Circle({0,0},2)))", //
        "(I*2*Pi)/(-1+5*Root(-1-#1+#1^5&,1,0)^4)+(I*2*Pi)/(-1+5*Root(-1-#1+#1^5&,2,0)^4)+(\n"
            + "I*2*Pi)/(-1+5*Root(-1-#1+#1^5&,3,0)^4)+(I*2*Pi)/(-1+5*Root(-1-#1+#1^5&,4,0)^4)+(\n"
            + "I*2*Pi)/(-1+5*Root(-1-#1+#1^5&,5,0)^4)");
    check("Chop(N(ContourIntegrate(1/(z^5-z-1), Element(z, Circle({0,0},2)))))", //
        "0");
  }

  @Test
  public void testNumeric() {
    check("ContourIntegrate(1.0/z, Element(z, Circle()))", //
        "I*6.28319");
    check("N(ContourIntegrate(1/(1+z^4), Element(z, Circle({0,1},1))))", //
        "2.22144");
    check("ContourIntegrate(E^Sin(z)/(z-0.5), Element(z, Circle()))", //
        "I*10.14826");
    check("ContourIntegrate(1/z, Element(z, Circle()), WorkingPrecision->30)", //
        "I*6.28318530717958647692528676656");
    check("ContourIntegrate(1.0/(z-1), Element(z, Circle()), PrincipalValue->True)", //
        "I*3.14159");
    // divergent
    check("ContourIntegrate(1.0/(z-1), Element(z, Circle()))", //
        "ContourIntegrate(1.0/(z-1),z∈Circle())");
    check("ContourIntegrate(1/(z-1), Element(z, Circle()), WorkingPrecision->30)", //
        "Undefined");
  }

  @Test
  public void testLocalVariable() {
    check("z=5; ContourIntegrate(1/z, Element(z, Circle()))", //
        "I*2*Pi");
    check("z", //
        "5");
    check("ClearAll(z)", //
        "");
  }

  @Test
  public void testListOfIntegrands() {
    check("ContourIntegrate({1/z, z}, Element(z, Circle()))", //
        "{I*2*Pi,0}");
    // a list which is the value of a symbol is threaded too
    check("g={1/z, z}; ContourIntegrate(g, Element(z, Circle()))", //
        "{I*2*Pi,0}");
    check("ClearAll(g)", //
        "");
  }

  @Test
  public void testReversedCurve() {
    EvalEngine engine = EvalEngine.get();
    ISymbol t = F.Dummy("t");
    IExpr z = F.Plus(t, F.Times(F.CI, F.Sqr(t)));
    List<ContourPath.Piece> pieces = new ArrayList<ContourPath.Piece>();
    pieces.add(ContourPath.Piece.curve(z, t, F.C0, F.C1, engine));
    ContourPath reversed = new ContourPath().add(pieces).reverse(engine);
    // the reversed curve starts at z(1) == 1+I, the parameter 1, and ends at z(0) == 0
    ContourPath.Location start = reversed.locate(engine.evaluate(F.Plus(F.C1, F.CI)), engine);
    assertTrue(start.atEnd);
    assertEquals(1.0, start.passages.get(0)[1], 0.0);
    ContourPath.Location end = reversed.locate(F.C0, engine);
    assertTrue(end.atEnd);
    assertEquals(0.0, end.passages.get(0)[1], 0.0);
  }

  @Test
  public void testUnevaluated() {
    // an unknown function
    check("ContourIntegrate(f(z), Element(z, Circle()))", //
        "ContourIntegrate(f(z),z∈Circle())");
    // unsupported contours
    check("ContourIntegrate(1/z, Element(z, HalfLine({{0,0},{1,0}})))", //
        "ContourIntegrate(1/z,z∈HalfLine({{0,0},{1,0}}))");
    // the center of the pentagram is wound around twice
    check(
        "ContourIntegrate(1/(z-8*I), Element(z,"
            + " Polygon({{0,10},{6,-8},{-10,3},{10,3},{-6,-8}})))", //
        "ContourIntegrate(1/(z+(-8)*I),z∈Polygon({{0,10},{6,-8},{-10,3},{10,3},{-6,-8}}))");
    check(
        "ContourIntegrate(1/z, Element(z, Polygon({{0,10},{6,-8},{-10,3},{10,3},{-6,-8}})))", //
        "ContourIntegrate(1/z,z∈Polygon({{0,10},{6,-8},{-10,3},{10,3},{-6,-8}}))");
    check("ContourIntegrate(1/z, Element(z, ParametricRegion({s,t},{{s,0,1},{t,0,1}})))", //
        "ContourIntegrate(1/z,z∈ParametricRegion({s,t},{{s,0,1},{t,0,1}}))");
    // not a contour specification
    check("ContourIntegrate(1/z, z)", //
        "ContourIntegrate(1/z,z)");
    // needs a PolyLog at the branch point
    check("ContourIntegrate(Log(z)/(z-1/2), Element(z, Circle()))", //
        "ContourIntegrate(Log(z)/(z-1/2),z∈Circle())");
  }

  @Test
  public void testPolygonRings() {
    // a hole outside of the outer ring
    check(
        "ContourIntegrate(1/(z-5/2-I*5/2), Element(z,"
            + " Polygon({{0,0},{1,0},{1,1},{0,1}} -> {{2,2},{3,2},{3,3},{2,3}})))", //
        "ContourIntegrate(1/(z-5/2-I*5/2),z∈Polygon({{0,0},{1,0},{1,1},{0,1}}->{{2,2},{3,\n"
            + "2},{3,3},{2,3}}))");
    // a hole which crosses the outer ring
    check(
        "ContourIntegrate(1/(z-3/2-I/2), Element(z,"
            + " Polygon({{0,0},{3,0},{3,3},{0,3}} -> {{1,1},{4,1},{4,2},{1,2}})))", //
        "ContourIntegrate(1/(z-3/2-I*1/2),z∈Polygon({{0,0},{3,0},{3,3},{0,3}}->{{1,1},{4,\n"
            + "1},{4,2},{1,2}}))");
    // two equal holes
    check(
        "ContourIntegrate(1/(z-3/2-I/2), Element(z, Polygon({{0,0},{3,0},{3,3},{0,3}}"
            + " -> {{{1,1},{2,1},{2,2},{1,2}},{{1,1},{2,1},{2,2},{1,2}}})))", //
        "ContourIntegrate(1/(z-3/2-I*1/2),z∈Polygon({{0,0},{3,0},{3,3},{0,3}}->{{{1,1},{2,\n"
            + "1},{2,2},{1,2}},{{1,1},{2,1},{2,2},{1,2}}}))");
    // overlapping and nested rings
    check(
        "ContourIntegrate(1/(z-3/2-I*3/2), Element(z,"
            + " Polygon({{{0,0},{2,0},{2,2},{0,2}},{{1,1},{3,1},{3,3},{1,3}}})))", //
        "ContourIntegrate(1/(z-3/2-I*3/2),z∈Polygon({{{0,0},{2,0},{2,2},{0,2}},{{1,1},{3,\n"
            + "1},{3,3},{1,3}}}))");
    check(
        "ContourIntegrate(1/(z-1/2-I/2), Element(z,"
            + " Polygon({{{0,0},{3,0},{3,3},{0,3}},{{1,1},{2,1},{2,2},{1,2}}})))", //
        "ContourIntegrate(1/(z-1/2-I*1/2),z∈Polygon({{{0,0},{3,0},{3,3},{0,3}},{{1,1},{2,\n"
            + "1},{2,2},{1,2}}}))");
  }

  @Test
  public void testNumericRemovableOnPath() {
    check("ContourIntegrate(Sin(z-1)/(z-1), Element(z, Circle()),"
        + " WorkingPrecision->MachinePrecision)", //
        "0.0");
    check("ContourIntegrate(1.0*(z^2-1)/(z-1), Element(z, Circle()))", //
        "0.0");
    check("ContourIntegrate(1.0*(z^2-1)/((z-1)*z), Element(z, Circle()))", //
        "I*6.28319");
    // a pole on the path
    check("ContourIntegrate(Sin(z-1)/(z-1)^2, Element(z, Circle()),"
        + " WorkingPrecision->MachinePrecision)", //
        "ContourIntegrate(Sin(z-1)/(z-1)^2,z∈Circle(),WorkingPrecision->MachinePrecision)");
  }
}
