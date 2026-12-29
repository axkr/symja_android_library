package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Arguments at the edge of what a function accepts: symbolic coefficients, an infinite limit of an
 * integral, machine matrices, the default chart, and polygons in space.
 */
public class BoundaryArgumentsTest extends ExprEvaluatorTestCase {

  @Test
  public void testSymmetricReductionCoefficients() {
    check("SymmetricReduction(m*x^2+m*y^2,{x,y},{s1,s2})", //
        "{m*s1^2-2*m*s2,0}");
    check("SymmetricReduction((a+b)*x+b*y,{x,y},{s1,s2})", //
        "{(a+b)*s1,-a*y}");
    check("SymmetricReduction(x^2/2+y^2/2,{x,y},{s1,s2})", //
        "{s1^2/2-s2,0}");
    check("SymmetricReduction(1.5*x+1.5*y,{x,y},{s1,s2})", //
        "{1.5*s1,0}");
    check("SymmetricReduction(I*x+I*y,{x,y},{s1,s2})", //
        "{I*s1,0}");
    check("SymmetricReduction(m,{x,y})", //
        "{m,0}");
    check("SymmetricReduction(x*y+x,{x,y},{s1,s2})", //
        "{s1+s2,-y}");
  }

  @Test
  public void testGammaRegularizedAtInfinity() {
    check("{GammaRegularized(3,Infinity),GammaRegularized(7/2,Infinity),GammaRegularized(a,Infinity)}", //
        "{0,0,0}");
    check("GammaRegularized(2.5,Infinity)", //
        "0");
    check("{GammaRegularized(a,Infinity,z),GammaRegularized(3,Infinity,2)}", //
        "{-GammaRegularized(a,z),-5/E^2}");
    check("Limit(GammaRegularized(7/2,x),x->Infinity)", //
        "0");
  }

  @Test
  public void testTotalOfMachineMatrix() {
    // the rows of a generator of a Markov process sum to 0, so the rows of its exponential to 1
    check("Max(Abs(Total(MatrixExp({{-3.0,1,2},{4,-5,1},{0,2,-2}}),{2})-1))<10^-12", //
        "True");
    check("Total(MatrixExp(0.0*IdentityMatrix(4)),{2})", //
        "{1.0,1.0,1.0,1.0}");
  }

  @Test
  public void testPoissonProcessCovariance() {
    check("CovarianceFunction(PoissonProcess(m),s,t)", //
        "m*Min(s,t)");
    check("CorrelationFunction(PoissonProcess(m),2,8)", //
        "1/2");
    check("CovarianceFunction(PoissonProcess(m),-1,2)", //
        "CovarianceFunction(PoissonProcess(m),-1,2)");
  }

  @Test
  public void testSubstitutionSystemMatrix() {
    check("Flatten/@SubstitutionSystem({1->{{0,1},{1,1}},0->{{0,0},{0,1}}},{{1}},2)", //
        "{{1},{0,1,1,1},{0,0,0,1,0,1,1,1,0,1,0,1,1,1,1,1}}");
    check("SubstitutionSystem({1->{{1,2}},2->{{2,1}}},{{1},{2}},{1})==={{{1,2},{2,1}}}", //
        "True");
    check("SubstitutionSystem({1->{1,2},2->{1}},{1},3)", //
        "{{1},{1,2},{1,2,1},{1,2,1,1,2}}");
  }

  @Test
  public void testGradCartesian() {
    check("Grad(x^2*y,{x,y},\"Cartesian\")", //
        "{2*x*y,x^2}");
    check("Grad({x*y,y^2},{x,y},\"Cartesian\")", //
        "{{y,x},{0,2*y}}");
  }

  @Test
  public void testMeasureOfPolygonInSpace() {
    check("RegionMeasure(Polygon({{0,0,0},{3,0,0},{0,0,4}}))", //
        "6");
    check("RegionMeasure(RegionBoundary(Cuboid({0,0,0},{2,3,4})))", //
        "52");
  }

  @Test
  public void testFactorSquareFreeListOfMonomial() {
    check("{FactorSquareFreeList(18*x),FactorSquareFreeList(9*x^2*y^2)}", //
        "{{{18,1},{x,1}},{{9,1},{x,2},{y,2}}}");
    check("FactorSquareFreeList(3/4*x^2)", //
        "{{3,1},{4,-1},{x,2}}");
  }

  @Test
  public void testSymmetricReductionWithoutFiniteCoefficients() {
    // c-c isn't zero for these coefficients
    check("SymmetricReduction(Interval({1,2})*x+Interval({1,2})*y,{x,y},{s1,s2})", //
        "SymmetricReduction(Interval({1,2})*x+Interval({1,2})*y,{x,y},{s1,s2})");
    check("SymmetricReduction(Infinity*x+y,{x,y},{s1,s2})", //
        "SymmetricReduction(Infinity*x+y,{x,y},{s1,s2})");
    check("SymmetricReduction(1.5*10^308*(x+y)^2,{x,y},{s1,s2})", //
        "SymmetricReduction(1.5*10^308*(x+y)^2,{x,y},{s1,s2})");
  }

  @Test
  public void testSubstitutionSystemMatrixFails() {
    // blocks of different sizes in one row
    check("Head(SubstitutionSystem({1->{{1,0},{0,1}},0->{{0}}},{{1,0}},1))", //
        "SubstitutionSystem");
    // 1024*1024 elements in the last step
    check("Head(SubstitutionSystem({1->Table(1,32,32)},{{1}},{4}))", //
        "SubstitutionSystem");
    check("Dimensions(SubstitutionSystem({1->Table(1,8,8)},{{1}},{3}))", //
        "{1,512,512}");
  }

  @Test
  public void testMeasureOfOverlappingFaces() {
    check("RegionMeasure(Polygon({{{0,0,0},{3,0,0},{0,2,0}},{{0,0,0},{3,0,0},{0,2,0}}}))", //
        "RegionMeasure(Polygon({{{0,0,0},{3,0,0},{0,2,0}},{{0,0,0},{3,0,0},{0,2,0}}}))");
    // one face inside of the other, in a slanted plane
    check("Head(RegionMeasure(Polygon({{{0,0,0},{5,0,5},{0,5,0}},{{1,1,1},{2,1,2},{1,2,1}}})))", //
        "RegionMeasure");
    // the faces only share an edge
    check("RegionMeasure(Polygon({{{0,0,0},{3,0,0},{0,2,0}},{{3,0,0},{3,2,0},{0,2,0}}}))", //
        "6");
    check("RegionMeasure(Polygon({{{0,0,0},{3,0,0},{0,2,0}},{{0,0,1},{3,0,1},{0,2,1}}}))", //
        "6");
  }

  @Test
  public void testMeasureOfCrossingFace() {
    check("RegionMeasure(Polygon({{0,0,1},{4,4,1},{4,0,1},{0,4,1}}))", //
        "8");
    check("RegionMeasure(Polygon({{0,0,0},{4,4,4},{4,0,4},{0,4,0}}))", //
        "8*Sqrt(2)");
    check("RegionMeasure(Polygon({{{0,0,1},{4,4,1},{4,0,1},{0,4,1}},{{0,0,2},{1,0,2},{0,2,2}}}))", //
        "9");
  }

  @Test
  public void testGammaRegularizedOfTwoInfinities() {
    check("{GammaRegularized(Infinity,Infinity),GammaRegularized(ComplexInfinity,Infinity)}", //
        "{Indeterminate,Indeterminate}");
    check("GammaRegularized(Infinity,Infinity,2)", //
        "Indeterminate");
  }

  @Test
  public void testPoissonProcessRate() {
    check("CovarianceFunction(PoissonProcess(-3),1,2)", //
        "CovarianceFunction(PoissonProcess(-3),1,2)");
    check("CorrelationFunction(PoissonProcess(-3),1,2)", //
        "CorrelationFunction(PoissonProcess(-3),1,2)");
    check("AbsoluteCorrelationFunction(PoissonProcess(-3),1,2)", //
        "AbsoluteCorrelationFunction(PoissonProcess(-3),1,2)");
  }

  @Test
  public void testGradOfSparseMatrix() {
    // the index of the derivative is the last one
    check("Normal(Grad(SparseArray({{u*v,v},{u^2,v^3}}),{u,v},\"Cartesian\"))", //
        "{{{v,u},{0,1}},{{2*u,0},{0,3*v^2}}}");
    check("Grad(SparseArray({{u*v,v},{u^2,v^3}}),{u,v})===Grad(SparseArray({{u*v,v},{u^2,v^3}}),{u,v},\"Cartesian\")", //
        "True");
    check("Grad(SparseArray({{u*v,v},{u^2,v^3}}),{u,v},\"Polar\")===Grad({{u*v,v},{u^2,v^3}},{u,v},\"Polar\")", //
        "True");
  }

  @Test
  public void testCommonPowersWithScaledExponents() {
    // a multiple of a sum as the exponent hides the integer distance of the exponents
    check("Together(u*(u+v)^((k-4)/2)+v*(u+v)^((k-4)/2)-(u+v)^((k-2)/2))", //
        "0");
    check("Together(u*(u+v)^(3*(k-2))+v*(u+v)^(3*(k-2))-(u+v)^(3*k-5))", //
        "0");
    check("Together(u*(u+v)^((k-4)/2)+(u+v)^((k-2)/2))", //
        "(2*u+v)/(u+v)^(2-k/2)");
    check("Simplify(Laplacian((u^2+v^2+w^2)^(k/2),{u,v,w}))", //
        "k*(1+k)*(u^2+v^2+w^2)^(1/2*(-2+k))");
    // no common power
    check("Together(u*(u+v)^((k-4)/2)+v)", //
        "v+u*(u+v)^(1/2*(-4+k))");
  }

  @Test
  public void testRootReduceOfTwoRootObjects() {
    check("RootReduce(Root(#^5+#+3&,1)+Root(#^4-#-3&,1))==Root(#^5+#+3&,1)+Root(#^4-#-3&,1)", //
        "True");
    check("Exponent(MinimalPolynomial(Root(#^5+#+3&,1)*Root(#^4-#-3&,1),t),t)", //
        "20");
    // two roots of one polynomial
    check("MinimalPolynomial(Root(#^5+#+3&,1)-Root(#^5+#+3&,1)^2,t)", //
        "15-13*t+11*t^2+2*t^3+t^5");
    // equal numbers written differently
    check("RootReduce(Root(#^5+#+3&,1)+2-Root((#-2)^5+(#-2)+3&,1))", //
        "0");
  }

  /** A sum with a constant beside two roots isn't eliminated with resultants for many seconds. */
  @Test
  public void testTwoRootObjectsAndAnotherConstant() {
    check("TimeConstrained(MinimalPolynomial(Pi+Root(#^6+#-3&,1)+Root(#^6-#-3&,1),t),8,late)", //
        "MinimalPolynomial(Pi+Root(-3-#1+#1^6&,1,0)+Root(-3+#1+#1^6&,1,0),t)");
    check("MinimalPolynomial(Root(#^3+#-3&,1)+2*Root(#^3-#-3&,1),t)", //
        "-19983-9577*t-2025*t^2+192*t^3+594*t^4+39*t^5-81*t^6-9*t^7+t^9");
    check("Exponent(MinimalPolynomial(Sqrt(2)+Root(#^3+#-3&,1)+Root(#^3-#-3&,1),t),t)", //
        "18");
  }

  @Test
  public void testRegionDistanceOperatorForm() {
    check("RegionDistance(Disk({1,0},2))[{4,4}]", //
        "3");
    check("Map(RegionDistance(Point({1,2})),{{1,2},{4,6}})", //
        "{0,5}");
    check("SignedRegionDistance(Disk({1,0},2))[{1,0}]", //
        "-2");
    check("Check(RegionDistance(Disk()),failed)", //
        "RegionDistance(Disk({0,0}))");
  }
}
