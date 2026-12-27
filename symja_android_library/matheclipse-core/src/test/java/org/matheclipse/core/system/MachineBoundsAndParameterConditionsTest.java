package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Reduce with machine numbers, conditions of distributions, cancelled fractions, plot meshes. */
public class MachineBoundsAndParameterConditionsTest extends ExprEvaluatorTestCase {

  @Test
  public void testReduceWithMachineBounds() {
    check("Reduce(0.75 > u > 0 && v > 2*u, {u, v})", //
        "0<u<0.75&&v>2.0*u");
    check("Reduce(p >= 0.5 && q >= 0.25 && p + q <= 3, {p, q}, Reals)", //
        "0.5<=p<=2.75&&0.25<=q<=3.0-p");
    check("Reduce(b*x > 1.5, x, Reals)", //
        "(b<0&&x<1.5/b)||(b>0&&x>1.5/b)");
    check("Reduce(0.5 < u < 0.25 && v > u, {u, v})", //
        "False");
    // no polynomials: nothing to rationalize
    check("Reduce(Sin(u) > 0.5*v, {u, v}, Reals)", //
        "v<2.0*Sin(u)");
    check("Reduce(u^2 < 0.25`20, u, Reals) // Precision", //
        "20.30103");
  }

  @Test
  public void testReduceLinearInTheLastVariable() {
    check("Reduce(Cos(p) >= -3*q, {p, q}, Reals)", //
        "q>=-Cos(p)/3");
    check("Reduce(Cos(p) + r > 2, {p, q, r}, Reals)", //
        "r>2-Cos(p)");
    // Log(p) is not real for all p, and the sign of p decides about the direction
    check("Reduce(Log(p) > q, {p, q}, Reals)", //
        "Reduce(Log(p)>q,{p,q},Reals)");
    check("Reduce(Cos(p) > p*q, {p, q}, Reals)", //
        "Reduce(Cos(p)>p*q,{p,q},Reals)");
  }

  @Test
  public void testReduceWithoutEmptyCells() {
    // x is less than 1/4, so there is no cell above 1/2
    check("Reduce(x^2 + y^2 == 1/2 && x > y && x < 1/4, {x, y}, Reals)", //
        "x>-1/2&&x<1/4&&y==-Sqrt(1-2*x^2)/Sqrt(2)");
    check("Reduce(x >= Sqrt(3) && x <= 3/Sqrt(3), x, Reals)", //
        "x==Sqrt(3)");
  }

  @Test
  public void testReduceWithMachineBoundsOverIntegers() {
    check("Reduce(1.5 < u < 4.5 && v == u + 1, {u, v}, Integers)", //
        "(u==2&&v==3)||(u==3&&v==4)||(u==4&&v==5)");
    check("Solve(1.5 < u < 3.5 && v == 2*u, {u, v}, Integers)", //
        "{{u->2,v->4},{u->3,v->6}}");
  }

  @Test
  public void testReduceWithoutVariables() {
    check("Reduce(0.25*u < v)", //
        "v>0.25*u");
    check("Reduce(0.25*u < v && u > 1.5)", //
        "u>1.5&&v>0.25*u");
    check("Reduce(u < v && Element(u, Integers))", //
        "Reduce(u<v&&u∈Integers)");
  }

  /** The exact statement is given up after a while. */
  @Test
  @Tag(TestTags.SLOW)
  public void testReduceGivesUpTheExactStatement() {
    check("Head(TimeConstrained(Reduce(x^5 + y^5 + z^5 + x*y*z < 0.75 && x*y > z^3 + 0.25 "
        + "&& x + y^2 > z, {x, y, z}, Reals), 60))", //
        "Reduce");
  }

  @Test
  public void testNumericChainInsideAnd() {
    check("N(u > 1/4 && Inequality(w, Less, v, LessEqual, 3/4))", //
        "u>0.25&&w<v<=0.75");
    check("N(Inequality(1/4, Less, v, Less, 3/4) || v > 5/4)", //
        "0.25<v<0.75||v>1.25");
  }

  @Test
  public void testParameterConditions() {
    check("DistributionParameterQ /@ {CauchyDistribution(2, -3), CauchyDistribution(2, 3), "
        + "BetaDistribution(0, 2), ErlangDistribution(5/2, 1), ErlangDistribution(2, 1), "
        + "WeibullDistribution(2, 3, -4), ParetoDistribution(1, -2, 3), "
        + "HypergeometricDistribution(7, 2, 6), HypergeometricDistribution(4, 2, 6), "
        + "DiscreteUniformDistribution({4, 2}), GompertzMakehamDistribution(1, 2, -1, 0)}", //
        "{False,True,False,False,True,True,False,False,True,False,False}");
    check("DistributionParameterQ /@ {BinormalDistribution(-3/2), "
        + "BinormalDistribution({1, 3}, 1/4), MultinormalDistribution({1, 0}, {{1, 3}, {3, 1}}), "
        + "MultinormalDistribution({1, 0}, {{3, 1}, {1, 3}}), "
        + "MultivariatePoissonDistribution(2, {1, -1}), "
        + "MultivariateHypergeometricDistribution(8, {2, 5}), "
        + "MultivariateHypergeometricDistribution(4, {2, 5}), "
        + "UniformDistribution({{0, 2}, {1, 5}})}", //
        "{False,True,False,True,False,False,True,True}");
    // a symbol is no covariance matrix, but a matrix of symbols is one
    check("DistributionParameterQ /@ {WishartMatrixDistribution(n, s), "
        + "MultinormalDistribution(m, s), MultinormalDistribution({p, q}, {{a, b}, {b, c}}), "
        + "WishartMatrixDistribution(n, {{a, b}, {b, c}})}", //
        "{False,False,True,True}");
    check("DistributionParameterQ(WishartMatrixDistribution(1/2, {{3, 0}, {0, 3}}))", //
        "False");
    check("DistributionParameterQ(WishartMatrixDistribution(-2, s))", //
        "False");
  }

  @Test
  public void testVarianceNeedsTheMatrix() {
    check("{Mean(WishartMatrixDistribution(n, s)), Variance(WishartMatrixDistribution(n, s))}", //
        "{Mean(WishartMatrixDistribution(n,s)),Variance(WishartMatrixDistribution(n,s))}");
    check("Variance(WishartMatrixDistribution(n, s)) /. {n -> 4, s -> {{3, 1}, {1, 2}}}", //
        "{{72,28},{28,32}}");
  }

  @Test
  public void testParameterAssumptions() {
    check("DistributionParameterAssumptions(GumbelDistribution(p, q))", //
        "p∈Reals&&q>0");
    check("DistributionParameterAssumptions(ChiSquareDistribution(k))", //
        "k>0");
    check("DistributionParameterAssumptions(GammaDistribution(p, q, r, s))", //
        "p>0&&q>0&&r>0&&s∈Reals");
    check("DistributionParameterAssumptions(BinormalDistribution({p, q}, r))", //
        "p>0&&q>0&&-1<r<1");
    check("DistributionParameterAssumptions(UniformDistribution({{p, q}, {r, s}}))", //
        "(p|q|r|s)∈Reals&&q>p&&s>r");
    check("DistributionParameterAssumptions(MultinormalDistribution({p, q}, {{a, b}, {b, c}}))", //
        "(p|q)∈Reals&&a>0&&c>0&&b∈Reals&&-b^2+a*c>0");
    check("DistributionParameterAssumptions(VonMisesDistribution(p, q))", //
        "p∈Reals&&q>=0");
  }

  @Test
  public void testInvalidParameters() {
    // the formulas have values for a negative scale, too
    check("{Mean(GumbelDistribution(1, -2)), CDF(WeibullDistribution(3, -1), 5/2), "
        + "Variance(GammaDistribution(-3, 2)), StandardDeviation(NormalDistribution(1, -2)), "
        + "Mean(BinomialDistribution(7/2, 1/3))} // InputForm", //
        "{Mean(GumbelDistribution(1,-2)),CDF(WeibullDistribution(3,-1),5/2),"
            + "Variance(GammaDistribution(-3,2)),StandardDeviation(NormalDistribution(1,-2)),"
            + "Mean(BinomialDistribution(7/2,1/3))}");
    check("Expectation(x^2, Distributed(x, NormalDistribution(0, -3))) // InputForm", //
        "Expectation(x^2,Distributed(x,NormalDistribution(0,-3)))");
    // symbols are assumed to be valid
    check("{Mean(GumbelDistribution(p, -2*q)), StandardDeviation(NormalDistribution(p, q))}", //
        "{p+2*EulerGamma*q,q}");
  }

  /** The mode at an end leaves one of the two pieces empty. */
  @Test
  public void testTriangularDistributionWithModeAtAnEnd() {
    check("PDF(TriangularDistribution({1, 4}, 1), {0, 1, 2, 5})", //
        "{0,2/3,4/9,0}");
    check("PDF(TriangularDistribution({1, 4}, 4), {0, 1, 2, 4})", //
        "{0,0,2/9,2/3}");
    check("CDF(TriangularDistribution({1, 4}, 1), {0, 1, 2, 5})", //
        "{0,0,5/9,1}");
    check("CDF(TriangularDistribution({1, 4}, 4), {0, 1, 2, 5})", //
        "{0,0,1/9,1}");
    // the derivative of the generating function at 0 is the mean 2
    check("Limit(D(MomentGeneratingFunction(TriangularDistribution({1, 4}, 1), t), t), t -> 0)", //
        "2");
  }

  @Test
  public void testVonMisesDistributionWithoutConcentration() {
    check("PDF(VonMisesDistribution(1, 0), 2)", //
        "1/(2*Pi)");
    check("v = RandomVariate(VonMisesDistribution(1, 0), 50); "
        + "{Length(v), Max(Abs(v - 1)) <= Pi, Length(Union(v)) > 40}", //
        "{50,True,True}");
  }

  @Test
  public void testNumericArgumentsInsideAndOr() {
    check("N(h(1/4, u) && v > u/4)", //
        "h(0.25,u)&&v>0.25*u");
    check("N(h(1/4) || (h(1/8) && !h(1/2)))", //
        "h(0.25)||(h(0.125)&&!h(0.5))");
    check("N(u == 2*Pi*C(1) && Element(C(1), Integers))", //
        "u==6.28319*C(1)&&C(1)∈Integers");
  }

  @Test
  public void testItemStyleOfGridBox() {
    check("Cases(ToBoxes(Column({p, q}, ItemStyle -> Bold)), "
        + "HoldPattern(k_ -> l_) /; SymbolName(k) == \"GridBoxItemStyle\" :> l, Infinity)", //
        "{{Columns->{{Bold}},Rows->{{Bold}}}}");
    check("ToExpression(ToBoxes(Column({p, q}, ItemStyle -> {Bold, Italic}))) // InputForm", //
        "Column({p,q},ItemStyle->{Bold,Italic})");
    check("ToExpression(ToBoxes(Grid({{p, q}}, ItemStyle -> Bold))) // InputForm", //
        "Grid({{p,q}},ItemStyle->Bold)");
  }

  /** <code>Mesh -> n</code> divides the range of the curve, not the one of the plot. */
  @Test
  public void testMeshOfPlaneCurve() {
    check("Cases(Normal(Plot(Sqrt(x - 2), {x, 0, 6}, Mesh -> 3)), "
        + "Point(p_) :> Round(p, 0.01), Infinity)", //
        "{{{3.0,1.0},{4.0,1.41},{5.0,1.73}}}");
    check("Cases(Normal(ListLinePlot({3, 7, 1}, Mesh -> 3)), Point(p_) :> p, Infinity)", //
        "{{{1.5,5.0},{2.0,7.0},{2.5,4.0}}}");
    check("Cases(Normal(ParametricPlot({t^2, 2*t}, {t, 0, 2}, Mesh -> 1)), "
        + "Point(p_) :> Round(p, 0.01), Infinity)", //
        "{{{1.0,2.0}}}");
  }

  @Test
  public void testListPlotRangeWithAxesOrigin() {
    check("PlotRange /. AbsoluteOptions(ListPlot({31, 38, 35}, AxesOrigin -> {2, 36}), PlotRange)", //
        "{{1.0,3.0},{31.0,38.0}}");
    check("PlotRange /. AbsoluteOptions(ListPlot({31, 38, 35}, AxesOrigin -> {6, 50}), PlotRange)", //
        "{{1.0,6.0},{31.0,50.0}}");
  }

  /** The steep end of the function gets contours only with <code>PlotRange -> All</code>. */
  @Test
  public void testContoursOfAutomaticRange() {
    check("f(r_) := Max(Flatten(Cases(Normal(ContourPlot(Exp(2*x), {x, 0, 5}, {y, 0, 1}, "
        + "Contours -> 20, PlotRange -> r)), Line(p_) :> p[[1, 1]], Infinity))); "
        + "{f(Automatic) < 4.7, f(All) > 4.9}", //
        "{True,True}");
  }

  @Test
  public void testCancelProductWithFractions() {
    check("Cancel(y*(3 + 2/y))", //
        "2+3*y");
    check("Cancel((y - 3)*(1/(y - 3) + 1/(y + 3)))", //
        "(2*y)/(3+y)");
    // the other factors stay as they are
    check("Cancel((p + q)^8*y*(5 + 2/y))", //
        "(p+q)^8*(2+5*y)");
    check("Cancel((y - 2)^9*(3 + 1/(y - 2)))", //
        "(2-y)^8*(-5+3*y)");
    check("Cancel((1 + 1/y)^4*y^3)", //
        "(1+y)^4/y");
    // one denominator, even if nothing cancels
    check("Cancel((2 + y)*(1 + 1/y))", //
        "((1+y)*(2+y))/y");
    check("Cancel(3*(1/3 + y/5))", //
        "1/5*(5+3*y)");
    check("Cancel(Sqrt(y)*(4 + 1/Sqrt(y)))", //
        "1+4*Sqrt(y)");
    // no product
    check("Cancel(1/(3 + 1/y))", //
        "1/(3+1/y)");
  }

  @Test
  public void testReplacePartWithManyRules() {
    check("a = ReplacePart(ConstantArray(0, {150, 150}), Thread(Tuples(Range(120), 2) -> 1)); "
        + "{Total(a, 2), a[[120, 120]], a[[121, 1]]}", //
        "{14400,1,0}");
    // the first rule of a position wins
    check("ReplacePart({p, {q, r}, s}, {2 -> u, {2, 1} -> v, 2 -> w, -1 -> t})", //
        "{p,u,t}");
  }

  @Test
  public void testGaussianMatrixDerivativeOfLargeSigma() {
    check("m = GaussianMatrix({2, 50}, {1, 0}); {Dimensions(m), FreeQ(m, Indeterminate), "
        + "Max(Abs(m + Reverse(m))) < 10^-12}", //
        "{{5,5},True,True}");
    // the limit for a flat kernel
    check("GaussianMatrix({1, 4.0*10^9}, {1, 0})*6", //
        "{{1.0,1.0,1.0},{0.0,0.0,0.0},{-1.0,-1.0,-1.0}}");
    // Total(m[i,j]*j^2) is 2!, and a constant gives 0
    check("m = GaussianMatrix({2, 3.0*10^10}, {0, 2}); {Abs(Total(m, 2)) < 10^-12, "
        + "Abs(Total(m.Range(-2, 2)^2) - 2) < 10^-12}", //
        "{True,True}");
  }

  @Test
  public void testMeshOfSpaceCurve() {
    check("Cases(Normal(ParametricPlot3D({t, -t, 1}, {t, 0, 4}, Mesh -> 3)), "
        + "Point(p_) :> Round(p, 0.01), Infinity)", //
        "{{1.0,-1.0,1.0},{2.0,-2.0,1.0},{3.0,-3.0,1.0}}");
    check("Cases(Normal(ParametricPlot3D({t, 3*t, 0}, {t, 0, 4}, Mesh -> {{6}}, "
        + "MeshFunctions -> {#2 &})), Point(p_) :> Round(p, 0.01), Infinity)", //
        "{{2.0,6.0,0.0}}");
    check("Cases(Normal(ParametricPlot3D({t, 0, 0}, {t, 0, 4}, Mesh -> 1, "
        + "MeshShading -> {Red, Green})), {c_RGBColor, Line(p_)} :> {c, Last(p)}, Infinity)", //
        "{{RGBColor(1,0,0),{2.0,0.0,0.0}},{RGBColor(0,1,0),{4.0,0.0,0.0}}}");
    check("Cases(ParametricPlot3D({t, 0, 0}, {t, 0, 4}), _Point, Infinity)", //
        "{}");
  }

  @Test
  public void testMeshOfPlotDividesTheRange() {
    check("Cases(Plot(2*x, {x, 0, 5}, Mesh -> 4), Point(p_) :> Round(p, 0.01), Infinity)", //
        "{{{1.0,2.0},{2.0,4.0},{3.0,6.0},{4.0,8.0}}}");
  }

  @Test
  public void testRangeStartsAtTheAxesOrigin() {
    check("PlotRange(ListPlot({21, 25, 24}, AxesOrigin -> {0.5, 0}))", //
        "{{0.5,3.0},{0.0,25.0}}");
    check("PlotRange(ListPlot({21, 25, 24}, AxesOrigin -> {Automatic, 0}))", //
        "{{0.0,3.0},{0.0,25.0}}");
  }

  @Test
  public void testStylesOfGridLinesAndStreams() {
    check("s = ExportString(Plot(x, {x, 0, 3}, GridLines -> Automatic, "
        + "GridLinesStyle -> {Red, Green}), \"SVG\"); "
        + "{StringContainsQ(s, \"stroke:rgb(255,0,0)\"), StringContainsQ(s, \"stroke:rgb(0,255,0)\")}", //
        "{True,True}");
    check("Union(Cases(StreamPlot({1, 1}, {x, -2, 2}, {y, -2, 2}, "
        + "StreamPoints -> {{{0, 1}, Green}}, StreamColorFunction -> None), "
        + "{_, {c_RGBColor, _Arrow}} :> c, Infinity))", //
        "{RGBColor(0,1,0)}");
    // a pair of points is a list of two seeds, here with the distance of the lines
    check("Length(Cases(StreamPlot({1, 1}, {x, -2, 2}, {y, -2, 2}, StreamPoints -> {{{0, 1}, {1, 0}}, "
        + "{0.1, 2}}), _Arrow, Infinity)) == Length(Cases(StreamPlot({1, 1}, {x, -2, 2}, {y, -2, 2}, "
        + "StreamPoints -> {{0, 1}, {1, 0}}), _Arrow, Infinity))", //
        "True");
  }

  @Test
  public void testDomainBox() {
    check("ToExpression(RowBox({\"y\", \"∈\", TemplateBox({}, \"Integers\")}))", //
        "y∈Integers");
  }
}
