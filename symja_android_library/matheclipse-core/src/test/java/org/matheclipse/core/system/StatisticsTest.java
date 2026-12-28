package org.matheclipse.core.system;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;

/** Tests for statistics functions */
public class StatisticsTest extends ExprEvaluatorTestCase {

  @Test
  public void testAbsoluteCorrelation() {
    check("AbsoluteCorrelation({5, 3/4, 1}, {2, 1/2, 1})", //
        "91/24");
    check("AbsoluteCorrelation({1.5, 3, 5, 10}, {2, 1.25, 15, 8})", //
        "40.4375");
    check("AbsoluteCorrelation(N({1, 2, 5, 6}, 20), N({2, 3, 6, 8}, 20))", //
        "21.5");
    check("AbsoluteCorrelation({2 + I, 3 - 2*I, 5 + 4* I}, {I, 1 + 2*I, 10 - 5*I})", //
        "10+I*55/3");
  }

  @Test
  public void testBinCounts() {

    check("BinCounts({{1,0}, {0,1}},-Infinity)", //
        "BinCounts({{1,0},{0,1}},-Infinity)");

    check("BinCounts({1,2,3,4,5},{1,7,2})", //
        "{2,2,1}");
    check("BinCounts({1,2,3,4,5},{1,7,3})", //
        "{3,2}");
    check("BinCounts({1,2,3,4,5,6,7,8,9,10,11,12,13},{1,13,4})", //
        "{4,4,4}");
    check("BinCounts({2,-1,a,b},{-1,3,1})", //
        "{1,0,0,1}");
    check("BinCounts({3/4,-2},{-1,3,1})", //
        "{0,1,0,0}");
    check("BinCounts({3/4},{1,3,1})", //
        "{0,0}");
    check("BinCounts({3/4} )", //
        "{1}");

    check("BinCounts({1,2,3,4,5})", //
        "{0,1,1,1,1,1}");
    check("BinCounts({1,2,3,4,5},3)", //
        "{2,3}");
    check("BinCounts({1,2,3,4,5},4)", //
        "{3,2}");
    check("BinCounts({1,2,3,4,5},5)", //
        "{4,1}");
    check("BinCounts({1,2,3,4,5},10)", //
        "{5}");
    check("BinCounts({0.04, 0.75, 0.3333, 0.03344, 0.9999},0)", //
        "BinCounts({0.04,0.75,0.3333,0.03344,0.9999},0)");
    check("BinCounts({1,2,3,4,5},{3,3,-1})", //
        "BinCounts({1,2,3,4,5},{3,3,-1})");
    check("BinCounts({1,2,3,4,5},{3,3,1})", //
        "{}");
    check("BinCounts({0.04, 0.75, 0.3333, 0.03344, 0.9999},0.1)", //
        "{2,0,0,1,0,0,0,1,0,1}");
    check("BinCounts({0.04, 0.75, 0.3333, 0.03344, 0.9999},-0.1)", //
        "BinCounts({0.04,0.75,0.3333,0.03344,0.9999},-0.1)");
    check("BinCounts({1, 2, 3, 4, 5})", //
        "{0,1,1,1,1,1}");
    check("BinCounts({1.5, 3, a, 2.5, 1, I}, 2)", //
        "{2,2}");
    check("BinCounts({1, 3, 2, 1, 4, 5, 6, 2}, {0, 10, 1})", //
        "{0,2,2,1,1,1,1,0,0,0}");
    check("BinCounts({1, 3, 2, 1, 4, 5, 6, 2}, 2)", //
        "{2,3,2,1}");
    check("BinCounts({1.5, 3, N(3, 20), 2.5, 1, E}, 2)", //
        "{2,4}");
  }

  @Test
  public void testBinLists() {

    check("BinLists({{}},-1+Sqrt(2))", //
        "BinLists({{}},-1+Sqrt(2))");

    // TODO use same unit for all quantities
    check("BinLists({Quantity(1000, \"g\"), Quantity(1, \"KG\")})", //
        "{{},{Quantity(1000,\"Grams\"),Quantity(1,\"Kilograms\")}}");
    check(
        "BinLists({Quantity(-1.541, \"Grams\"), Quantity(-0.849, \"Grams\"), Quantity(-0.477, \"Grams\"), Quantity(-0.133, \"Grams\"), Quantity(-0.11, \"Grams\"), Quantity(-0.054, \"Grams\"), Quantity(0.226, \"Grams\"), Quantity(0.259, \"Grams\"), Quantity(1.4, \"Grams\"), Quantity(1.661, \"Grams\")}) // InputForm", //
        "{{Quantity(-1.541`,\"Grams\")},{Quantity(-0.849`,\"Grams\"),Quantity(-0.477`,\"Grams\"),Quantity(-0.133`,\"Grams\"),Quantity(-0.11`,\"Grams\"),Quantity(-0.054`,\"Grams\")},{Quantity(0.226`,\"Grams\"),Quantity(0.259`,\"Grams\")},{Quantity(1.4`,\"Grams\"),Quantity(1.661`,\"Grams\")}}");
    check("BinLists({1, 3, 2, 1, 4, 5, 6, 2}, 2)", //
        "{{1,1},{3,2,2},{4,5},{6}}");
    check("BinLists({1, 3, 2, 1, 4, 5, 6, 2}, {0, 10, 1})", //
        "{{},{1,1},{2,2},{3},{4},{5},{6},{},{},{}}");
    check("BinLists({1, 3, 2, 1, 4, 5, 6, 2}, {{-Infinity, 2, 5, 7, Infinity}})", //
        "{{1,1},{3,2,4,2},{5,6},{}}");
    check("BinLists(Table(Mod(i^2, {3, 5}), {i, 20}),1,1)", //
        "{{{},{},{},{},{},{}},{{},{{0,0}},{{0,1},{0,1}},{},{},{{0,4},{0,4},{0,4}}},{{},{{\n"
            + "1,0},{1,0},{1,0}},{{1,1},{1,1},{1,1},{1,1},{1,1},{1,1}},{},{},{{1,4},{1,4},{1,4},{\n"
            + "1,4},{1,4}}}}");
    check("BinLists(SparseArray({{1, 1} -> 5, {3, 2} -> 4}, {30, 2}))", //
        "{{{},{},{},{},{},{}},{{},{{0,0},{0,0},{0,0},{0,0},{0,0},{0,0},{0,0},{0,0},{0,0},{\n"
            + "0,0},{0,0},{0,0},{0,0},{0,0},{0,0},{0,0},{0,0},{0,0},{0,0},{0,0},{0,0},{0,0},{0,\n"
            + "0},{0,0},{0,0},{0,0},{0,0},{0,0}},{},{},{},{{0,4}}},{{},{},{},{},{},{}},{{},{},{},{},{},{}},{{},{},{},{},{},{}},{{},{},{},{},{},{}},{{},{{\n"
            + "5,0}},{},{},{},{}}}");
    check("BinLists(SparseArray({{i_, i_} :> i, {i_, j_} /; j == i + 1 :> i - 1}, {10, 3}, 3))", //
        "{{{{},{},{},{}},{{},{},{},{}},{{},{},{},{}},{{},{},{},{}},{{},{},{},{}}},{{{},{},{},{}},{{},{},{},{{\n"
            + "1,0,3}}},{{},{},{},{}},{{},{},{},{}},{{},{},{},{}}},{{{},{},{},{}},{{},{},{},{}},{{},{},{},{}},{{},{},{},{}},{{},{},{},{}}},{{{},{},{},{}},{{},{},{},{}},{{},{},{},{}},{{},{{\n"
            + "3,2,1}},{},{}},{{},{},{},{{3,3,3},{3,3,3},{3,3,3},{3,3,3},{3,3,3},{3,3,3},{3,3,3},{\n"
            + "3,3,3}}}}}");

  }

  @Test
  public void testCorrelationExactMatrix() {
    check("Correlation({{8,1},{-2,9},{6,-5}})", //
        "{{1,-15/2*Sqrt(3/259)},{-15/2*Sqrt(3/259),1}}");
    check("Correlation({{8.,1},{-2,9},{6,-5}})", //
        "{{1.0,-0.807183},\n {-0.807183,1.0}}");
  }

  @Test
  public void testCorrelationOfOneColumn() {
    check("Correlation({{2},{7},{3}})", //
        "{{1}}");
    check("Correlation({{2.0},{7.0},{3.0}})", //
        "{{1.0}}");
  }

  @Test
  public void testCorrelation() {
    check("Correlation({a,b},{c,d})", //
        "((a-b)*(Conjugate(c)-Conjugate(d)))/(Sqrt((a-b)*(Conjugate(a)-Conjugate(b)))*Sqrt((c-d)*(Conjugate(c)-Conjugate(d))))");


    check("Correlation({1.5, 3, 5, 10}, {2, 1.25, 15, 8})", //
        "0.475976");
    check("N(Correlation({5.0, 3/4, 1}, {2, 1/2, 1}))", //
        "0.960769");
    check("Correlation({a,b},{c,d})", //
        "((a-b)*(Conjugate(c)-Conjugate(d)))/(Sqrt((a-b)*(Conjugate(a)-Conjugate(b)))*Sqrt((c-d)*(Conjugate(c)-Conjugate(d))))");
    check(
        "Correlation({10, 8, 13, 9, 11, 14, 6, 4, 12, 7, 5}, {8.04, 6.95, 7.58, 8.81, 8.33, 9.96, 7.24, 4.26,10.84, 4.82, 5.68})", //
        "0.816421");

    check("Correlation({5, 3/4, 1}, {2, 1/2, 1})", //
        "2*Sqrt(3/13)");

    check("Correlation({\n" + //
        "{60323,83.0,234289,2356,1590,107608,1947},\n" + //
        "{61122,88.5,259426,2325,1456,108632,1948},\n" + //
        "{60171,88.2,258054,3682,1616,109773,1949},\n" + //
        "{61187,89.5,284599,3351,1650,110929,1950},\n" + //
        "{63221,96.2,328975,2099,3099,112075,1951},\n" + //
        "{63639,98.1,346999,1932,3594,113270,1952},\n" + //
        "{64989,99.0,365385,1870,3547,115094,1953},\n" + //
        "{63761,100.0,363112,3578,3350,116219,1954},\n" + //
        "{66019,101.2,397469,2904,3048,117388,1955},\n" + //
        "{67857,104.6,419180,2822,2857,118734,1956},\n" + //
        "{68169,108.4,442769,2936,2798,120445,1957},\n" + //
        "{66513,110.8,444546,4681,2637,121950,1958},\n" + //
        "{68655,112.6,482704,3813,2552,123366,1959},\n" + //
        "{69564,114.2,502601,3931,2514,125368,1960},\n" + //
        "{69331,115.7,518173,4806,2572,127852,1961},\n" + //
        "{70551,116.9,554894,4007,2827,130081,1962}})", //
        "{{1.0,0.970899,0.983552,0.502498,0.457307,0.960391,0.971329},\n" + //
            " {0.970899,1.0,0.991589,0.620633,0.464744,0.979163,0.991149},\n" + //
            " {0.983552,0.991589,1.0,0.604261,0.446437,0.99109,0.995273},\n" + //
            " {0.502498,0.620633,0.604261,1.0,-0.177421,0.686552,0.668257},\n" + //
            " {0.457307,0.464744,0.446437,-0.177421,1.0,0.364416,0.417245},\n" + //
            " {0.960391,0.979163,0.99109,0.686552,0.364416,1.0,0.993953},\n" + //
            " {0.971329,0.991149,0.995273,0.668257,0.417245,0.993953,1.0}}");
    // check("Correlation(RandomReal(1, 10^4), RandomReal(1, 10^4))", //
    // "0.000430087");
  }

  @Test
  public void testMean() {
    // the weighted mean Total(w*x)/Total(w), also of vectors and with symbolic weights
    check("Mean(WeightedData({1,2,4},{1,1,2}))", //
        "11/4");
    check("Mean(WeightedData({{1,2},{3,5}},{1,3}))", //
        "{5/2,17/4}");
    check("Mean(WeightedData({x,y},{a,b}))", //
        "(a*x+b*y)/(a+b)");
    // equal weights give the mean of the data
    check("Mean(WeightedData({-3,7/2,5},{2/3,2/3,2/3}))", //
        "11/6");
    // data and weights of different lengths
    check("Mean(WeightedData({1,2},{1}))", //
        "Mean(WeightedData({1,2},{1}))");
    // the column means of a sparse array, as of its normal form
    check("{Mean(SparseArray({{1,2},{3,5}})), Mean(SparseArray({{1,0,2},{0,0,6}}))}", //
        "{{2,7/2},{1/2,0,4}}");

    // 2,2,2 tensor
    check("Mean({{{a,b},{c,d}},{{e,f},{g,h}}})", //
        "{{1/2*(a+e),1/2*(b+f)},{1/2*(c+g),1/2*(d+h)}}");

    check("Mean(Array(Subscript(a, ##) &, {2, 2}))", //
        "{1/2*(Subscript(a,1,1)+Subscript(a,2,1)),1/2*(Subscript(a,1,2)+Subscript(a,2,2))}");
    check("Mean(Array(Subscript(a, ##) &, {2, 2, 2}))", //
        "{{1/2*(Subscript(a,1,1,1)+Subscript(a,2,1,1)),1/2*(Subscript(a,1,1,2)+Subscript(a,\n"
            + "2,1,2))},{1/2*(Subscript(a,1,2,1)+Subscript(a,2,2,1)),1/2*(Subscript(a,1,2,2)+Subscript(a,\n"
            + "2,2,2))}}");
    check("Mean({26, 64, 36})", //
        "42");
    check("Mean({1, 1, 2, 3, 5, 8})", //
        "10/3");
    check("Mean({a, b})", //
        "1/2*(a+b)");

    check("Mean({{a, u}, {b, v}, {c, w}})", //
        "{1/3*(a+b+c),1/3*(u+v+w)}");
    check("Mean({1.21, 3.4, 2.15, 4, 1.55})", //
        "2.462");
    check("Mean({a,b,c,d})", //
        "1/4*(a+b+c+d)");

    check("Mean(BetaDistribution(a,b))", //
        "a/(a+b)");
    check("Mean(BernoulliDistribution(p))", //
        "p");
    check("Mean(BinomialDistribution(n, m))", //
        "m*n");
    check("Mean(ExponentialDistribution(n))", "1/n");
    check("Mean(PoissonDistribution(p))", //
        "p");
    check("Mean(BinomialDistribution(n, p))", //
        "n*p");
    check("Mean(DiscreteUniformDistribution({l, r}))", //
        "1/2*(l+r)");
    check("Mean(ErlangDistribution(n, m))", //
        "n/m");
    check("Mean(LogNormalDistribution(m,s))", //
        "E^(m+s^2/2)");
    check("Mean(NakagamiDistribution(n, m))", //
        "(Sqrt(m)*Pochhammer(n,1/2))/Sqrt(n)");
    check("Mean(NormalDistribution(n, p))", //
        "n");
    check("Mean(FrechetDistribution(n, m))", //
        "Piecewise({{m*Gamma(1-1/n),1<n}},Infinity)");
    check("Mean(GammaDistribution(n, m))", //
        "m*n");
    check("Mean(GeometricDistribution(n))", //
        "-1+1/n");
    check("Mean(GumbelDistribution(n, m))", //
        "-EulerGamma*m+n");
    check("Mean(HypergeometricDistribution(n, ns, nt))", //
        "(n*ns)/nt");
    check("Mean(InverseGammaDistribution(n, m))", //
        "Piecewise({{m/(-1+n),n>1}},Indeterminate)");
    check("Mean(InverseGammaDistribution(a,b,g,d))", //
        "Piecewise({{d+(b*Gamma(a-1/g))/Gamma(a),a*g>1}},Indeterminate)");
    check("Mean(StudentTDistribution(4))", //
        "0");
    check("Mean(StudentTDistribution(4.0))", //
        "0.0");
    check("Mean(StudentTDistribution(n))", //
        "Piecewise({{0,n>1}},Indeterminate)");
    check("Mean(WeibullDistribution(n, m))", //
        "m*Gamma(1+1/n)");
  }

  @Test
  public void testMeanFilter() {
    check("MeanFilter({-3, 3, 6, 0, 0, 3, -3, -9}, 2)", //
        "{2,3/2,6/5,12/5,6/5,-9/5,-9/4,-3}");
    check("MeanFilter({1, 2, 3, 2, 1}, 1)", //
        "{3/2,2,7/3,2,3/2}");
    check("MeanFilter({0, 3, 8, 2}, 1)", //
        "{3/2,11/3,13/3,5}");
    check("MeanFilter({a,b,c}, 1)", //
        "{1/2*(a+b),1/3*(a+b+c),1/2*(b+c)}");
  }

  @Test
  public void testMeanDeviation() {
    check("MeanDeviation({Pi, E, 2}) // Together", //
        "2/9*(-4+E+Pi)");
    // Config.MAX_AST_SIZE=Integer.MAX_VALUE;
    // check(
    // "MeanDeviation(RandomReal(1, 10^4))", //
    // "0.243758");
    check("MeanDeviation(SparseArray({{1, 2}, {4, 8}, {5, 3}, {2, 15}}))", //
        "{3/2,9/2}");
    check("MeanDeviation(1+(-1)*1)", //
        "MeanDeviation(0)");
    check("MeanDeviation({a, b, c})", //
        "1/3*(Abs(a+1/3*(-a-b-c))+Abs(b+1/3*(-a-b-c))+Abs(1/3*(-a-b-c)+c))");
    check("MeanDeviation({{1, 2}, {4, 8}, {5, 3}, {2, 15}})", //
        "{3/2,9/2}");
    check("MeanDeviation({1, 2, 3, 7})", //
        "15/8");
    check("MeanDeviation({Pi, E, 2}) // Together", //
        "2/9*(-4+E+Pi)");
  }

  @Test
  public void testMedian() {
    check(
        "ArrayReduce(f, SparseArray({{1, 1} -> 1, {2, 2} -> 2, {3, 3} -> 3, {1, 3} -> 4}),1)//Normal", //
        "{f({1,0,0}),f({0,2,0}),f({4,0,3})}"); //
    check("SparseArray({{1, 1} -> 1, {2, 2} -> 2, {3, 3} -> 3, {1, 3} -> 4}) // Normal", //
        "{{1,0,4},{0,2,0},{0,0,3}}"); //
    check("Median(SparseArray({{1, 1} -> 1, {2, 2} -> 2, {3, 3} -> 3, {1, 3} -> 4}))", //
        "{0,0,3}");

    // check("Median({a,b})", //
    // "");
    // 2,2,2 tensor
    check("Median({{{3, 7}, {2, 1}}, {{5, 19}, {12, 4}}})", //
        "{{4,13},{7,5/2}}");
    // message Median: Rectangular array of real numbers is expected at position 1 in
    // Median({{{a,b},{c,d}},{{e,f},{g,h}}}).
    check("Median({{{a,b},{c,d}},{{e,f},{g,h}}})", //
        "Median({{{a,b},{c,d}},{{e,f},{g,h}}})");

    check("Median(WeightedData({8, 3, 5,4}, " + //
        "{0.15, 0.09, 0.12,0.10}))", //
        "5");
    check("Median(WeightedData({3, 4,5,8}, " + //
        "{0.09, 0.10,0.12,0.15 }))", //
        "5");

    check("Median(WeightedData({8, 3, 5, 4, 9, 0, 4, 2, 2, 3}, " + //
        "{0.15, 0.09, 0.12, 0.10, 0.16, 0., 0.11, 0.08, 0.08, 0.09}))", //
        "4");
    check("Median(WeightedData({a,b,c,g}, {d,e,f,h}))", //
        "b*Boole(d/(d+e+f+h)<1/2<=d/(d+e+f+h)+e/(d+e+f+h))+c*Boole(d/(d+e+f+h)+e/(d+e+f+h)<1/\n"
            + "2<=d/(d+e+f+h)+e/(d+e+f+h)+f/(d+e+f+h))+g*Boole(d/(d+e+f+h)+e/(d+e+f+h)+f/(d+e+f+h)<\n"
            + "1/2<=d/(d+e+f+h)+e/(d+e+f+h)+f/(d+e+f+h)+h/(d+e+f+h))+a*Boole(1/2<=d/(d+e+f+h))");
    check("Median(WeightedData({a,b,c}, {d,e,f}))", //
        "b*Boole(d/(d+e+f)<1/2<=d/(d+e+f)+e/(d+e+f))+c*Boole(d/(d+e+f)+e/(d+e+f)<1/2<=d/(d+e+f)+e/(d+e+f)+f/(d+e+f))+a*Boole(\n"
            + //
            "1/2<=d/(d+e+f))");
    check("Median(WeightedData({a,b}, {d,e}))", //
        "b*Boole(d/(d+e)<1/2<=d/(d+e)+e/(d+e))+a*Boole(1/2<=d/(d+e))");

    check("Median({{100, 1, 10, 50}, {-1, 1, -2, 2}})", //
        "{99/2,1,4,26}");
    check("Median({26, 64, 36})", //
        "36");
    check("Median({-11, 38, 501, 1183})", //
        "539/2");
    check("Median({{100, 1, 10, 50}, {-1, 1, -2, 2}})", //
        "{99/2,1,4,26}");

    check("Median({1,2,3,4,5,6,7.0})", //
        "4.0");
    check("Median({1,2,3,4,5,6,7.0,8})", //
        "4.5");
    check("Median({1,2,3,4,5,6,7})", //
        "4");

    check("Median(BernoulliDistribution(p))", //
        "Piecewise({{1,p>1/2}},0)");
    check("Median(BetaDistribution(a,b))", //
        "InverseBetaRegularized(1/2,a,b)");
    check("Median(BinomialDistribution(n, m))", //
        "Median(BinomialDistribution(n,m))");
    check("Median(ExponentialDistribution(n))", //
        "Log(2)/n");
    check("Median(PoissonDistribution(p))", //
        "Median(PoissonDistribution(p))");
    check("Median(DiscreteUniformDistribution({l, r}))", //
        "-1+l+Max(1,Ceiling(1/2*(1-l+r)))");
    check("Median(UniformDistribution({l, r}))", //
        "1/2*(l+r)");
    check("Median(ErlangDistribution(n, m))", //
        "InverseGammaRegularized(n,0,1/2)/m");
    check("Median(LogNormalDistribution(m,s))", //
        "E^m");
    check("Median(NakagamiDistribution(n, m))", //
        "Sqrt((m*InverseGammaRegularized(n,0,1/2))/n)");
    check("Median(NormalDistribution())", //
        "0");
    check("Median(NormalDistribution(n, p))", //
        "n");
    check("Median(FrechetDistribution(n, m))", //
        "m/Log(2)^(1/n)");
    check("Median(GammaDistribution(n, m))", //
        "m*InverseGammaRegularized(n,0,1/2)");
    check("Median(GammaDistribution(a,b,g,d))", //
        "d+b*InverseGammaRegularized(a,1/2)^(1/g)");
    check("Median(InverseGammaDistribution(n, m))", //
        "m/InverseGammaRegularized(n,1/2)");
    check("Median(InverseGammaDistribution(a,b,g,d))", //
        "d+b*(1/InverseGammaRegularized(a,1/2))^(1/g)");
    check("Median(GeometricDistribution(n))", //
        "Median(GeometricDistribution(n))");
    check("Median(GumbelDistribution( ))", //
        "Log(Log(2))");
    check("Median(GumbelDistribution(n, m))", //
        "n+m*Log(Log(2))");
    check("Median(HypergeometricDistribution(n, ns, nt))", //
        "Median(HypergeometricDistribution(n,ns,nt))");
    check("Median(StudentTDistribution(4))", //
        "0");
    check("Median(StudentTDistribution(n))", //
        "0");
    check("Median(StudentTDistribution(m,s,v))", //
        "m");
    check("Median(WeibullDistribution(a, b))", //
        "b*Log(2)^(1/a)");
    check("Median(WeibullDistribution(a, b, m))", //
        "m+b*Log(2)^(1/a)");
  }

  @Test
  public void testMedianFilter() {
    // Wikipedia example with "shrinking the window near the boundaries"
    check("MedianFilter({2,3,80,6}, 1)", //
        "{5/2,3,6,43}");

    check("MedianFilter({1, 2, 3, 2, 1}, 1)", //
        "{3/2,2,2,2,3/2}");
    check("MedianFilter({0, 3, 8, 2}, 1)", //
        "{3/2,3,3,5}");
    check("MedianFilter({a,b,c}, 1)", //
        "MedianFilter({a,b,c},1)");
  }

  @Test
  public void testMovingAverage() {
    // SparseArray
    // Normal array is {1, 0, 3, 0}
    check("MovingAverage(SparseArray({1 -> 1, 3 -> 3}, 4), 2)", //
        "{1/2,3/2,3/2}");

    // Basic runs
    check("MovingAverage({1, 2, 3, 4, 5}, 3)", //
        "{2,3,4}");
    check("MovingAverage({1, 2, 3, 4}, 2)", //
        "{3/2,5/2,7/2}");

    // Primitive double arrays
    check("MovingAverage({1.0, 2.0, 3.0, 4.0, 5.0}, 3)", //
        "{2.0,3.0,4.0}");

    // Symbolic expressions
    check("MovingAverage({a, b, c, d}, 2)", //
        "{1/2*(a+b),1/2*(b+c),1/2*(c+d)}");

    // Weights
    check("MovingAverage({1, 2, 3, 4}, {1, 2})", //
        "{5/3,8/3,11/3}");
    check("MovingAverage({1.0, 2.0, 3.0, 4.0}, {0.5, 0.5})", //
        "{1.5,2.5,3.5}");
    check("MovingAverage({1, 2, 3, 4}, {w1, w2})", //
        "{(w1+2*w2)/(w1+w2),(2*w1+3*w2)/(w1+w2),(3*w1+4*w2)/(w1+w2)}");


    // Edge cases (should remain unevaluated)
    check("MovingAverage({1, 2, 3, 4, 5}, 10)", //
        "MovingAverage({1,2,3,4,5},10)");
    check("MovingAverage({1, 2, 3}, -1)", //
        "MovingAverage({1,2,3},-1)");
    check("MovingAverage({1, 2, 3, 4}, {1, 2, 3, 4, 5})", //
        "MovingAverage({1,2,3,4},{1,2,3,4,5})");
  }

  @Test
  public void testMovingMedian() {
    // Basic integer runs (odd and even spans)
    check("MovingMedian({1, 2, 3, 4, 5}, 3)", //
        "{2,3,4}");
    check("MovingMedian({1, 2, 3, 4, 5}, 2)", //
        "{3/2,5/2,7/2,9/2}");

    // Non-monotonic data
    check("MovingMedian({3, 1, 4, 1, 5, 9, 2}, 3)", //
        "{3,1,4,5,5}");

    // Primitive double arrays
    check("MovingMedian({1.5, 2.5, 3.5, 1.0, 5.0}, 3)", //
        "{2.5,2.5,3.5}");

    // message MovingMedian: The first argument {a,b,c} is expected to be a vector or matrix of real
    // values.
    check("MovingMedian({a, b, c}, 2)", //
        "MovingMedian({a,b,c},2)");

    // SparseArray
    // Normal array is {1, 0, 3, 0}
    // Windows: {1, 0, 3} -> median 1; {0, 3, 0} -> median 0
    check("MovingMedian(SparseArray({1 -> 1, 3 -> 3}, 4), 3)", //
        "{1,0}");

    // Matrix input: each window is a block of rows, and its median is columnwise
    check("MovingMedian({{1, 2}, {5, 3}, {1, 4}, {3, 2}, {5, 5}}, 2)", //
        "{{3,5/2},{3,7/2},{2,3},{4,7/2}}");
    check("MovingMedian({{1, 2}, {5, 3}, {1, 4}, {3, 2}, {5, 5}}, 3)", //
        "{{1,3},{3,3},{3,4}}");

    // Edge cases (should remain unevaluated)
    check("MovingMedian({1, 2, 3}, 5)", //
        "MovingMedian({1,2,3},5)");
    check("MovingMedian({1, 2, 3}, -2)", //
        "MovingMedian({1,2,3},-2)");
  }

  /**
   * Interpolating between two order statistics must not form a difference that overflows. The
   * textbook <code>lo + w*(hi-lo)</code> is an identity in exact arithmetic but not in machine
   * arithmetic: neighbours of opposite sign near the top of the double range make
   * <code>hi-lo</code> round to <code>Infinity</code>, and at <code>w == 0</code> the result is
   * <code>0*Infinity</code>. Every head below shared that defect through a different kernel, so
   * they are pinned together.
   */
  @Test
  public void testQuantileFamilyOverflow() {
    // Quantile, boxed path. Was Infinity.
    check("Quantile({-1.0*10^308, 1.0*10^308}, 1/2, {{1/2,0},{0,1}})", //
        "0.0");
    // weight exactly 1 selects the upper element. Was Infinity.
    check("Quantile({-1.0*10^308, 1.0*10^308}, 0.6, {{0,0},{1,0}})", //
        "1.*10^308");
    // weight exactly 0 selects the lower element. Was Indeterminate, via 0*Infinity.
    check("Quantile({-1.0*10^308, 1.0*10^308}, 0.6, {{1/2,0},{0,0}})", //
        "-1.*10^308");
    // an interior weight interpolates. Was Infinity.
    check("Quantile({-1.0*10^308, 1.0*10^308}, 0.6, {{0,0},{0,1}})", //
        "-6.*10^307");

    // Quartiles inherits the Quantile path. Middle slot was Infinity.
    check("Quartiles({-1.0*10^308, 1.0*10^308})", //
        "{-1.*10^308,0.0,1.*10^308}");

    // Median, machine-precision path (was Hipparchus StatUtils#percentile). Was Infinity, which
    // also left this path disagreeing with the exact path through Quantile on the same data.
    check("Median({-1.0*10^308, 1.0*10^308})", //
        "0.0");
    check(
        "Median({-1.0*10^308, 1.0*10^308}) == Quantile({-1.0*10^308, 1.0*10^308}, 1/2, {{1/2,0},{0,1}})", //
        "True");

    // MeanDeviation, machine-precision path: the deviations are both 1.0*10^308, so their sum
    // overflows even though the data mean does not. Was Indeterminate.
    check("MeanDeviation({-1.0*10^308, 1.0*10^308})", //
        "1.*10^308");
    // here it is the data mean itself that overflows
    check("MeanDeviation({1.0*10^308, 1.0*10^308, 1.0*10^308})", //
        "0.0");

    // MovingMedian, machine-precision path (was DescriptiveStatistics#getPercentile). Was
    // {Infinity} and {Infinity,5.0*10^307}.
    check("MovingMedian({-1.0*10^308, 1.0*10^308}, 2)", //
        "{0.0}");
    check("MovingMedian({-1.0*10^308, 1.0*10^308, 3.0}, 2)", //
        "{0.0,5.*10^307}");

    // Guard on the fix: outside the unit interval the convex combination is the unsafe form,
    // because (1-w) and w then have opposite signs and can overflow independently into
    // Infinity+(-Infinity). The difference form must still be used there.
    check("Quantile({1.0*10^308, 1.0*10^308}, 1/2, {{1/2,0},{0,100}})", //
        "1.*10^308");

    // Not a defect: the interquartile range of this data really is 2*10^308, which no double can
    // hold. Only the interpolation was fixed, not the subtraction that follows it.
    check("InterquartileRange({-1.0*10^308, 1.0*10^308})", //
        "Infinity");

    // Ordinary data is unchanged by the switch of interpolation form.
    check("Quartiles({1,2,3,4})", //
        "{3/2,5/2,7/2}");
    check("Quartiles({1.,2.,3.,4.})", //
        "{1.5,2.5,3.5}");
    check("Median({1.,2.,3.,4.})", //
        "2.5");
  }

  /**
   * A list of quantiles, and every head built on one, is computed against a single sorted copy of
   * the data. The cases below are the ones that must not take that path, or must fall back off it
   * per element; they are what stops the shared sort from being visible in the results.
   */
  @Test
  public void testQuantileSharedSort() {
    // a q the shared path cannot compute drops back to one Quantile per element
    check("Quantile({1,2,3,4}, {1/2, x})", //
        "{2,Quantile({1,2,3,4},x)}");
    // symbolic parameters make every point incomputable, so the whole list falls back to one
    // unevaluated Quantile per element
    check("Map(Head, Quartiles({1,2,3,4}, {{a,b},{c,d}}))", //
        "{Quantile,Quantile,Quantile}");
    check("Map(Head, Quantile({1,2,3,4}, {1/4,3/4}, {{a,b},{c,d}}))", //
        "{Quantile,Quantile}");

    // an out-of-range q anywhere in the list still rejects the whole call
    check("Quantile({1,2,3,4}, {1/2, 2})", //
        "Quantile({1,2,3,4},{1/2,2})");
    check("Quantile({1,2,3,4}, {})", //
        "{}");

    // only a flat list gets the shared sort; a matrix keeps the columnwise Quantile path and a
    // tensor the ArrayReduce path
    check("Quartiles({{1,2},{3,4},{5,6},{7,8}})", //
        "{{2,4,6},{3,5,7}}");
    check("Quartiles({{{1,2},{3,4}},{{5,6},{7,8}}})", //
        "{{{1,3,5},{2,4,6}},{{3,5,7},{4,6,8}}}");
    check("Quantile({{1,2},{3,4},{5,6},{7,8}}, {1/4,1/2,3/4}, {{1/2,0},{0,1}})", //
        "{{2,4,6},{3,5,7}}");

    // symbolic-real elements keep the difference form of the interpolation, so their printed
    // shape is unchanged by going through the shared sort
    check("Quartiles({Pi,E,2,Sqrt(2)})", //
        "{Sqrt(2)+1/2*(2-Sqrt(2)),2+1/2*(-2+E),E+1/2*(-E+Pi)}");

    // distributions never reach the data path at all
    check("Quartiles(ExponentialDistribution(x))", //
        "{Log(4/3)/x,Log(2)/x,Log(4)/x}");
    check("InterquartileRange(NormalDistribution(0,1))", //
        "2*Sqrt(2)*InverseErfc(1/2)");
  }

  /**
   * The two-element parameter form <code>{a,b}</code>, which means <code>{{a,b},{0,1}}</code>. It
   * is absent from the Quantile reference page and named only in the message text for a malformed
   * specification. Every value here was run in Mathematica.
   */
  @Test
  public void testQuantilePairParameters() {
    check("Quantile({1,2,3}, 1/2, {1,2})", //
        "3");
    check("Quartiles({1,2,3}, {1,2})", //
        "{9/4,3,3}");
    // these two are what rule out reading {a,b} as a constant weight, which fits the pair above
    // just as well
    check("Quantile(Range(10), 3/10, {1,2})", //
        "23/5");
    check("Quantile(Range(10), 7/20, {0,0})", //
        "7/2");
    // the pair form is equivalent to spelling out the matrix
    check("Quantile(Range(10), 3/10, {1,2}) == Quantile(Range(10), 3/10, {{1,2},{0,1}})", //
        "True");
    check("InterquartileRange({1,2,3,4}, {1,2})", //
        "3/2");
    // a specification that is neither form stays unevaluated
    check("Quantile({1,2,3}, 1/2, {{0,0},{1,0},{1,1}})", //
        "Quantile({1,2,3},1/2,\n{{0,0},\n {1,0},\n {1,1}})");
  }

  /**
   * <code>InterquartileRange(data, {{a,b},{c,d}})</code> and columnwise array input, both
   * documented by Wolfram and both previously missing.
   */
  @Test
  public void testInterquartileRangeSignatures() {
    check("InterquartileRange({1,2,3,4,5,6,7,8}, {{0,0},{1,0}})", //
        "4");
    check("InterquartileRange({1,2,3,4,5,6,7,8,9,10}, {{0,1},{0,1}})", //
        "11/2");
    // columnwise. This has to be decided before the vector branch: the quartiles of a 3-column
    // matrix are themselves a 3-list, which that branch would read as one vector's {q1,q2,q3}.
    check("InterquartileRange({{1,2,3},{4,5,6},{7,8,9},{10,11,12}})", //
        "{6,6,6}");
    check("InterquartileRange({{{1,2},{3,4}},{{5,6},{7,8}}})", //
        "{{4,4},{4,4}}");
    // a rank-3 array reduces across the first index: entry [i][j] is the range of the three
    // values at that position. Deliberately asymmetric, so the numbers distinguish this from
    // any other reduction order
    check("InterquartileRange({{{1,100},{3,4}},{{5,6},{7,800}},{{9,10},{11,12}}})", //
        "{{6,141/2},{6,597}}");
    // the parameterization reaches each column
    check("InterquartileRange({{1,2},{3,4},{5,6},{7,8}}, {{0,0},{1,0}})", //
        "{4,4}");
    // distributions take no parameterization
    check("InterquartileRange(NormalDistribution(0,1))", //
        "2*Sqrt(2)*InverseErfc(1/2)");
    check("InterquartileRange(ExponentialDistribution(2))", //
        "Log(3)/2");
  }

  /** <code>QuartileDeviation</code> is half the <code>InterquartileRange</code>. */
  @Test
  public void testQuartileDeviation() {
    check("QuartileDeviation({7,7,31,31,47,75,87,115,116,119,119,155,177})", //
        "44");
    check("QuartileDeviation({1,2,3,4,5,6,7,8,9,10})", //
        "5/2");
    check("QuartileDeviation({1.0,2.5,3,7,11.5})", //
        "3.0");
    // the parameterization of the quartiles
    check("QuartileDeviation({1,2,3,4,5,6,7,8}, {{0,0},{1,0}})", //
        "2");
    // columnwise
    check("QuartileDeviation({{1,2},{3,4},{5,10},{7,100}})", //
        "{2,26}");
    // a column without a result stays unevaluated
    check("QuartileDeviation({{1,2},{a,b}})", //
        "{QuartileDeviation({1,a}),QuartileDeviation({2,b})}");
    check("QuartileDeviation(WeightedData({1,2,3,10}, {1,1,1,1}))", //
        "1");
    check("QuartileDeviation({Quantity(1,\"m\"),Quantity(2,\"m\"),Quantity(3,\"m\"),"
        + "Quantity(10,\"m\")})", //
        "Quantity(5/2,\"Meters\")");
    check("QuartileDeviation(ExponentialDistribution(l))", //
        "Log(3)/(2*l)");
    check("QuartileDeviation(NormalDistribution(m,s))", //
        "Sqrt(2)*s*InverseErfc(1/2)");
    // a distribution without quantiles stays unevaluated
    check("QuartileDeviation(KDistribution(2,3))", //
        "QuartileDeviation(KDistribution(2,3))");
    check("QuartileDeviation(x)", //
        "QuartileDeviation(x)");
  }

  /**
   * <code>QuartileSkewness</code> is the Bowley coefficient
   * <code>(q1 - 2*q2 + q3)/(q3 - q1)</code> of the <code>Quartiles</code>.
   */
  @Test
  public void testQuartileSkewness() {
    // quartiles {7/4,3,65/2}
    check("QuartileSkewness({1,2,3,10,100})", //
        "113/123");
    // quartiles {31,87,119}
    check("QuartileSkewness({7,7,31,31,47,75,87,115,116,119,119,155,177})", //
        "-3/11");
    check("QuartileSkewness({1,2,3,4,5,6,7,8,9,10})", //
        "0");
    check("QuartileSkewness({1.0,2.5,3,7,11.5})", //
        "0.708333");
    // the parameterization of the quartiles: {2,7,16} instead of the default {3,9,19}
    check("QuartileSkewness({1,2,4,7,11,16,22,29})", //
        "1/4");
    check("QuartileSkewness({1,2,4,7,11,16,22,29}, {{0,0},{1,0}})", //
        "2/7");
    // columnwise. The quartiles of a 3-column matrix are a 3-list themselves, which must not be
    // read as one vector's quartiles
    check("QuartileSkewness({{1,2},{3,4},{5,10},{7,100}})", //
        "{0,11/13}");
    check("QuartileSkewness({{1,2,3},{4,5,6},{7,8,90},{10,11,12}})", //
        "{0,0,25/31}");
    check("QuartileSkewness({{{1,100},{3,4}},{{5,6},{7,800}},{{9,10},{11,12}}})", //
        "{{0,43/47},{0,195/199}}");
    // the data containers of Quartiles
    check("QuartileSkewness(WeightedData({1,2,3,10}, {1,1,1,1}))", //
        "0");
    check("QuartileSkewness(<|a->1,b->2,c->3,d->10|>)", //
        "3/5");
    check("QuartileSkewness(SparseArray({1,2,3,10}))", //
        "3/5");
    // the units cancel
    check("QuartileSkewness({Quantity(1,\"m\"),Quantity(200,\"cm\"),Quantity(3,\"m\"),"
        + "Quantity(10,\"m\")})", //
        "3/5");
    check("QuartileSkewness({Quantity(1,\"m\"),Quantity(1,\"m\"),Quantity(100,\"cm\")})", //
        "Indeterminate");
    // distributions
    check("QuartileSkewness(NormalDistribution(m,s))", //
        "0");
    check("QuartileSkewness(ExponentialDistribution(l))", //
        "(Log(4/3)/l+(-2*Log(2))/l+Log(4)/l)/(-Log(4/3)/l+Log(4)/l)");
    check("Simplify(QuartileSkewness(ExponentialDistribution(l)))", //
        "Log(4/3)/Log(3)");
    // a distribution without quantiles and a distribution with a parameterization stay
    // unevaluated
    check("QuartileSkewness(KDistribution(2,3))", //
        "QuartileSkewness(KDistribution(2,3))");
    check("QuartileSkewness(NormalDistribution(0,1), {{0,0},{1,0}})", //
        "QuartileSkewness(NormalDistribution(0,1),{{0,0},{1,0}})");
    // q1 == q2 == q3
    check("QuartileSkewness({1,1,1,1})", //
        "Indeterminate");
    check("QuartileSkewness({5})", //
        "Indeterminate");
    check("QuartileSkewness({})", //
        "QuartileSkewness({})");
    check("QuartileSkewness(x)", //
        "QuartileSkewness(x)");
  }

  /**
   * <code>Association</code>, <code>SparseArray</code> and <code>WeightedData</code> across the
   * quantile family. Every value here was run in Mathematica.
   */
  @Test
  public void testStatisticsDataContainers() {
    // an Association contributes its values and drops its keys
    check("Median(<|a -> 1, b -> 2, c -> 3|>)", //
        "2");
    check("Quantile(<|a -> 1, b -> 2, c -> 3, d -> 4|>, 1/2)", //
        "2");
    check("Quartiles(<|a -> 1, b -> 2, c -> 3, d -> 4|>)", //
        "{3/2,5/2,7/2}");
    check("InterquartileRange(<|a -> 1, b -> 2, c -> 3, d -> 4|>)", //
        "2");
    check("MeanDeviation(<|a -> 1, b -> 2, c -> 3, d -> 4|>)", //
        "1");
    check("MedianDeviation(<|a -> 1, b -> 2, c -> 3, d -> 4|>)", //
        "1");
    check("MovingMedian(<|a -> 1, b -> 2, c -> 3, d -> 4|>, 2)", //
        "{3/2,5/2,7/2}");

    // a SparseArray contributes its dense form
    check("Quartiles(SparseArray({1,2,3,4}))", //
        "{3/2,5/2,7/2}");
    check("InterquartileRange(SparseArray({1,2,3,4}))", //
        "2");

    // WeightedData goes through the underlying empirical distribution, NOT through the data
    // list: the same numbers as a plain list give Quartiles {3/2,5/2,7/2}, not {1,2,3}
    check("Quantile(WeightedData({1,2,3,4}, {1,1,1,1}), 1/2)", //
        "2");
    check("Quartiles(WeightedData({1,2,3,4}, {1,1,1,1}))", //
        "{1,2,3}");
    check("Quartiles({1,2,3,4})", //
        "{3/2,5/2,7/2}");
    check("InterquartileRange(WeightedData({1,2,3,4}, {1,1,1,1}))", //
        "2");
    check("Quantile(WeightedData({1,2,3,4}, {1,1,1,1}), {1/4,3/4})", //
        "{1,3}");
    check("Median(WeightedData({1,2,3,4}, {1,1,1,10}))", //
        "4");
    // no cumulative weight fraction is below 0, so this has to select the minimum outright
    check("Quantile(WeightedData({1,2,3,4}, {1,1,1,1}), 0)", //
        "1");
  }

  /**
   * Inputs this family used to fail on in silence, or by leaking a message from the arithmetic
   * rather than reporting the argument. The results are all unevaluated either way; what changed is
   * which message reaches the user.
   */
  @Test
  public void testQuantileFamilyMessages() {
    // MeanDeviation::vecmat1. This used to divide by zero and answer Indeterminate, leaking
    // Power::infy and Infinity::indet on the way
    check("MeanDeviation({})", //
        "MeanDeviation({})");

    // MovingMedian::arg2, for a window that is not a positive integer no larger than the data.
    // The tag is Wolfram's, registered on MovingMedian itself because the shared table already
    // uses "arg2" for an unrelated message
    check("MovingMedian({1,2,3}, 0)", //
        "MovingMedian({1,2,3},0)");
    check("MovingMedian({1,2,3}, 5)", //
        "MovingMedian({1,2,3},5)");
    check("MovingMedian({1,2,3}, 3/2)", //
        "MovingMedian({1,2,3},3/2)");
    check("MovingMedian({}, 2)", //
        "MovingMedian({},2)");

    // Quantile::parm, for a parameter specification that is neither a 2x2 matrix nor a pair
    check("Quantile({1,2,3}, 1/2, {{0,0},{1,0},{1,1}})", //
        "Quantile({1,2,3},1/2,\n{{0,0},\n {1,0},\n {1,1}})");
    check("Quantile({1,2,3}, 1/2, x)", //
        "Quantile({1,2,3},1/2,x)");
    check("Quartiles({1,2,3}, {{0,0},{1,0},{1,1}})", //
        "Quartiles({1,2,3},\n{{0,0},\n {1,0},\n {1,1}})");

    // an empty list is silent across the whole family. Quantile
    // used to be the one head that printed a message here
    check("Median({})", //
        "Median({})");
    check("Quartiles({})", //
        "Quartiles({})");
    check("Quantile({}, 1/2)", //
        "Quantile({},1/2)");
    check("InterquartileRange({})", //
        "InterquartileRange({})");
    check("MedianDeviation({})", //
        "MedianDeviation({})");
  }

  @Test
  public void testRootMeanSquare() {
    // check("RootMeanSquare(RandomReal(1, 10^4))", //
    // "");
    check("RootMeanSquare({x,y,z})", //
        "Sqrt(x^2+y^2+z^2)/Sqrt(3)");
    check("RootMeanSquare({42})", //
        "42");
    check("RootMeanSquare({42,43})", //
        "Sqrt(3613/2)");
    check("{RootMeanSquare({42.0,43}),N(Sqrt(3613/2))}", //
        "{42.50294,42.50294}");
    check("RootMeanSquare({{1, 2}, {5, 10}, {5, 2}, {4, 8}})", //
        "{Sqrt(67)/2,Sqrt(43)}");
  }

  @Test
  public void testSpearmanRho() {
    // Perfect positive correlation
    check("SpearmanRho({1, 2, 3, 4, 5}, {1, 2, 3, 4, 5})", //
        "1");

    // Perfect negative correlation
    check("SpearmanRho({1, 2, 3, 4, 5}, {5, 4, 3, 2, 1})", "-1");

    // Known partial correlation
    check("SpearmanRho({10, 20, 30, 40, 50}, {10, 30, 20, 40, 50})", //
        "9/10");

    // Test with ties in the dataset
    checkNumeric("SpearmanRho({1, 2, 2, 4}, {1, 2, 3, 4})", //
        "0.9486832980505138");

    // 2x2 matrix correlation (columns against columns)
    // Column 1: {1, 3, 5}, Column 2: {2, 4, 6}
    check("SpearmanRho({{1, 2}, {3, 4}, {5, 6}})", //
        "{{1,1},{1,1}}");

    // Matrix with inverse correlation
    check("SpearmanRho({{1, 6}, {3, 4}, {5, 2}})", //
        "{{1,-1},{-1,1}}");

    // Unequal length vectors should remain unevaluated
    check("SpearmanRho({1, 2, 3}, {1, 2})", //
        "SpearmanRho({1,2,3},{1,2})");

    // Scalar inputs should remain unevaluated
    check("SpearmanRho(1, 2)", //
        "SpearmanRho(1,2)");

    // 1D list input should remain unevaluated (requires matrix or two vectors)
    check("SpearmanRho({1, 2, 3})", //
        "1");
  }

  @Test
  public void testSpearmanRhoDistribution() {

    // 1-argument BinormalDistribution
    check("SpearmanRho(BinormalDistribution(0))", //
        "{{1,0},{0,1}}");
    check("SpearmanRho(BinormalDistribution(1))", //
        "{{1,1},{1,1}}");

    // Partial correlation: 6/Pi * ArcSin( (1/2) / 2 ) = 6/Pi * ArcSin(1/4)
    check("SpearmanRho(BinormalDistribution(1/2))", //
        "{{1,(6*ArcSin(1/4))/Pi},{(6*ArcSin(1/4))/Pi,1}}");

    // 2-argument BinormalDistribution (sigma, rho)
    check("SpearmanRho(BinormalDistribution({s1, s2}, rho))", //
        "{{1,(6*ArcSin(rho/2))/Pi},{(6*ArcSin(rho/2))/Pi,1}}");

    // 3-argument BinormalDistribution (mu, sigma, rho)
    check("SpearmanRho(BinormalDistribution({m1, m2}, {s1, s2}, 1/2))", //
        "{{1,(6*ArcSin(1/4))/Pi},{(6*ArcSin(1/4))/Pi,1}}");

    // Uncorrelated 2x2 identity covariance
    check("SpearmanRho(MultinormalDistribution({{1, 0}, {0, 1}}))", //
        "{{1,0},{0,1}}");

    // Partial correlation: cov=1, var1=4, var2=9
    // r_ij = 1 / Sqrt(4 * 9) = 1/6
    // val = 6/Pi * ArcSin((1/6) / 2) = 6/Pi * ArcSin(1/12)
    check("SpearmanRho(MultinormalDistribution({{4, 1}, {1, 9}}))", //
        "{{1,(6*ArcSin(1/12))/Pi},{(6*ArcSin(1/12))/Pi,1}}");

    // Test with Mean vector included: MultinormalDistribution(Mu, Sigma)
    check("SpearmanRho(MultinormalDistribution({10, 20}, {{4, 1}, {1, 9}}))", //
        "{{1,(6*ArcSin(1/12))/Pi},{(6*ArcSin(1/12))/Pi,1}}");

    // 3x3 completely independent matrix
    check("SpearmanRho(MultinormalDistribution({{1, 0, 0}, {0, 1, 0}, {0, 0, 1}}))", //
        "{{1,0,0},{0,1,0},{0,0,1}}");


    // Binormal
    check("SpearmanRho(BinormalDistribution(1/2), 1, 1)", //
        "1");
    check("SpearmanRho(BinormalDistribution(1/2), 1, 2)", //
        "(6*ArcSin(1/4))/Pi");
    check("SpearmanRho(BinormalDistribution(1/2), 2, 1)", //
        "(6*ArcSin(1/4))/Pi");

    // Multinormal
    check("SpearmanRho(MultinormalDistribution({{4, 1}, {1, 9}}), 1, 2)", //
        "(6*ArcSin(1/12))/Pi");
    check("SpearmanRho(MultinormalDistribution({mu1, mu2}, {{4, 1}, {1, 9}}), 2, 1)",
        "(6*ArcSin(1/12))/Pi");

    // Distributions without implemented SpearmanRho matrices should fall back to F.NIL
    check("SpearmanRho(NormalDistribution(0, 1))", //
        "SpearmanRho(NormalDistribution(0,1))");
    check("SpearmanRho(PoissonDistribution(5))", //
        "SpearmanRho(PoissonDistribution(5))");
    check("SpearmanRho(CauchyDistribution(0, 1), 1, 2)", //
        "SpearmanRho(CauchyDistribution(0,1),1,2)");
  }

  @Test
  public void testStandardDeviation() {
    check("StandardDeviation(NormalDistribution())", //
        "1");
    check("StandardDeviation(NormalDistribution(0, 1))", //
        "1");
    check("StandardDeviation(NormalDistribution(5, 3))", //
        "3");
    // the square root of the weighted variance
    check("StandardDeviation(WeightedData({-2,5,3},{3,1,4}))", //
        "Sqrt(463)/8");
    check("StandardDeviation(WeightedData({0,1/2},{1,1}))", //
        "1/4");
    // 2,2,2 tensor
    check("StandardDeviation({{{a,b},{c,d}},{{e,f},{g,h}}})", //
        "{{Sqrt((a-e)*(Conjugate(a)-Conjugate(e)))/Sqrt(2),Sqrt((b-f)*(Conjugate(b)-Conjugate(f)))/Sqrt(\n" //
            + "2)},{Sqrt((c-g)*(Conjugate(c)-Conjugate(g)))/Sqrt(2),Sqrt((d-h)*(Conjugate(d)-Conjugate(h)))/Sqrt(\n" //
            + "2)}}");
    checkNumeric(
        "StandardDeviation(<|1->0.41983028266218847,2->0.40423614350552506,3->0.8670734533759055|>)", //
        "0.26283328249866773");
    checkNumeric(
        "StandardDeviation(<|1 -> {0.41983028266218847, 0.49761928174436054},2 -> {0.40423614350552506, 0.09023790529445708}, 3 -> {0.8670734533759055, 0.684810805973151}|>)", //
        "{0.2628332824986678,0.30400580774134117}");
    checkNumeric(
        "StandardDeviation(<|1 -> {0.41983028266218847},2 -> {0.40423614350552506}, 3 -> {0.8670734533759055}|>)", //
        "{0.2628332824986678}");
    check("StandardDeviation(SparseArray({{1} -> 1, {100} -> 1}))", //
        "7/(15*Sqrt(11))");
    check("StandardDeviation(SparseArray({{1, 1} -> 1, {2, 2} -> 2, {3, 3} -> 3, {1, 3} -> 4}))", //
        "{1/Sqrt(3),2/Sqrt(3),Sqrt(13/3)}");
    check("StandardDeviation({0,0})", //
        "0");
    check("StandardDeviation({a,a})", //
        "0");
    check("StandardDeviation({42})", //
        "StandardDeviation({42})");
    check("StandardDeviation({1, 2, 3})", //
        "1");
    check("StandardDeviation({7, -5, 101, 100})", //
        "Sqrt(13297)/2");
    check("StandardDeviation({a, a})", //
        "0");
    check("StandardDeviation({{1, 10}, {-1, 20}})", //
        "{Sqrt(2),5*Sqrt(2)}");

    check("StandardDeviation({1.21, 3.4, 2, 4.66, 1.5, 5.61, 7.22})", //
        "2.27183");
    check("StandardDeviation(LogNormalDistribution(0, 1))", //
        "Sqrt((-1+E)*E)");

    check("StandardDeviation({{5.2, 7}, {5.3, 8}, {5.4, 9}})", //
        "{0.1,1}");

    check(
        "data={Quantity(0.7158053755285898`,\"Meters\"),Quantity(0.6165538695742894`,\"Meters\"),Quantity(0.28515333590035374`,\"Meters\")," //
            + "Quantity(0.7076548991038116`,\"Meters\"),Quantity(0.266982550128781`,\"Meters\"),Quantity(0.8175584666730205`,\"Meters\")}", //
        "{Quantity(0.715805,\"Meters\"),Quantity(0.616554,\"Meters\"),Quantity(0.285153,\"Meters\"),Quantity(0.707655,\"Meters\"),Quantity(0.266983,\"Meters\"),Quantity(0.817558,\"Meters\")}");
    check("StandardDeviation(data)", //
        "Quantity(0.235202,\"Meters\")");
  }

  @Test
  public void testVariance() {
    // the weighted variance Total(w*(x-m)^2)/Total(w); weights scaled by one factor give the same
    check("Variance(WeightedData({-2,5,3},{3,1,4}))", //
        "463/64");
    check("Variance(WeightedData({-2,5,3},{3/7,1/7,4/7}))", //
        "463/64");
    check("Variance(WeightedData({u,v},{p,q}))", //
        "(p*q*u^2-2*p*q*u*v+p*q*v^2)/(p+q)^2");
    // columnwise for vectors, with the absolute value of a complex deviation
    check("Variance(WeightedData({{3,-1},{1,4}},{1,2}))", //
        "{8/9,50/9}");
    check("Variance(WeightedData({2*I,1},{1,1}))", //
        "5/4");
    // weights of another length
    check("Variance(WeightedData({6,7,8},{1,2}))", //
        "Variance(WeightedData({6,7,8},{1,2}))");
    check("Variance({a,b})", //
        "1/2*(a-b)*(Conjugate(a)-Conjugate(b))");
    // 2,2,2 tensor
    check("Variance({{{a,b},{c,d}},{{e,f},{g,h}}})", //
        "{{1/2*(a-e)*(Conjugate(a)-Conjugate(e)),1/2*(b-f)*(Conjugate(b)-Conjugate(f))},{\n" //
            + "1/2*(c-g)*(Conjugate(c)-Conjugate(g)),1/2*(d-h)*(Conjugate(d)-Conjugate(h))}}");
    checkNumeric(
        "Variance(<|1->0.41983028266218847 ,2->0.40423614350552506 , 3->0.8670734533759055 |>)", //
        "0.069081334389024475");
    checkNumeric(
        "Variance(<|1 -> {0.41983028266218847, 0.49761928174436054},2 ->{0.40423614350552506, 0.09023790529445708}, 3 -> {0.8670734533759055, 0.684810805973151}|>)", //
        "{0.06908133438902449,0.0924195311404653}");
    check("Variance(BinomialDistribution(n, m))", //
        "(1-m)*m*n");
    check("Variance(BernoulliDistribution(n))", //
        "(1-n)*n");
    check("Variance(BetaDistribution(a,b))", //
        "(a*b)/((a+b)^2*(1+a+b))");
    check("Variance(DiscreteUniformDistribution({l, r}))", //
        "1/12*(-1+(1-l+r)^2)");
    check("Variance(ErlangDistribution(n, m))", //
        "n/m^2");
    check("Variance(ExponentialDistribution(n))", //
        "1/n^2");
    check("Variance(LogNormalDistribution(m,s))", //
        "E^(2*m+s^2)*(-1+E^s^2)");
    check("Variance(NakagamiDistribution(n, m))", //
        "m+(-m*Pochhammer(n,1/2)^2)/n");
    check("Variance(NormalDistribution(n, m))", //
        "m^2");
    check("Variance(FrechetDistribution(n, m))", //
        "Piecewise({{m^2*(Gamma(1-2/n)-Gamma(1-1/n)^2),n>2}},Infinity)");
    check("Variance(GammaDistribution(n, m))", //
        "m^2*n");
    check("Variance(GeometricDistribution(n))", //
        "(1-n)/n^2");
    check("Variance(GumbelDistribution(n, m))", //
        "1/6*m^2*Pi^2");
    check("Variance(GompertzMakehamDistribution(m,n))", //
        "(E^n*(6*EulerGamma^2+Pi^2-6*E^n*ExpIntegralEi(-n)^2-12*n*HypergeometricPFQ({1,1,\n" + //
            "1},{2,2,2},-n)+12*EulerGamma*Log(n)+6*Log(n)^2))/(6*m^2)");
    check("Variance(HypergeometricDistribution(n, ns, nt))", //
        "(n*ns*(1-ns/nt)*(-n+nt))/((-1+nt)*nt)");
    check("Variance(InverseGammaDistribution(n, m))", //
        "Piecewise({{m^2/((1-n)^2*(-2+n)),n>2}},Indeterminate)");
    check("Variance(InverseGammaDistribution(a,b,g,d))", //
        "Piecewise({{(b^2*(Gamma(a)*Gamma(a-2/g)-Gamma(a-1/g)^2))/Gamma(a)^2,a*g>2}},Indeterminate)");
    check("Variance(PoissonDistribution(n))", //
        "n");
    check("Variance(StudentTDistribution(4))", //
        "2");
    check("Variance(StudentTDistribution(3.5))", //
        "2.33333");
    check("Variance(StudentTDistribution(n))", //
        "Piecewise({{n/(-2+n),n>2}},Indeterminate)");

    check("Variance(WeibullDistribution(n, m))", //
        "m^2*(-Gamma(1+1/n)^2+Gamma(1+2/n))");

    check("Variance({1, 2, 3})", //
        "1");
    check("Variance({7, -5, 101, 3})", //
        "7475/3");
    check("Variance({1 + 2*I, 3 - 10*I})", //
        "74");
    check("Variance({a, a})", //
        "0");
    check("Variance({{1, 3, 5}, {4, 10, 100}})", //
        "{9/2,49/2,9025/2}");

    check("Variance({Pi,E,3})//Together", //
        "1/3*(9-3*E+E^2-3*Pi-E*Pi+Pi^2)");
    check("Variance({a,b,c,d})", //
        "1/12*(-(-3*a+b+c+d)*Conjugate(a)-(a-3*b+c+d)*Conjugate(b)-(a+b-3*c+d)*Conjugate(c)-(a+b+c-\n"
            + "3*d)*Conjugate(d))");
    checkNumeric("Variance({1., 2., 3., 4.})", //
        "1.6666666666666667");
    checkNumeric("Variance({{5.2, 7}, {5.3, 8}, {5.4, 9}})", //
        "{0.010000000000000018,1.0}");
    checkNumeric("Variance({1.21, 3.4, 2, 4.66, 1.5, 5.61, 7.22})", //
        "5.16122380952381");
    check("Variance({1.21, 3.4, 2+3*I, 4.66-0.1*I, 1.5, 5.61, 7.22})", //
        "6.46265+I*(-3.17207*10^-17)");
    // check("Variance(BernoulliDistribution(p))", "p*(1-p)");
    // check("Variance(BinomialDistribution(n, p))", "n*p*(1-p)");
  }

  @Test
  public void testFindDistributionParametersMaximumLikelihood() {
    // the shape parameters of the gamma and Weibull distributions solve one equation each
    checkNumeric("d = {0.5, 1.4, 2.2, 0.9, 3.3, 1.7}; {FindDistributionParameters(d, GammaDistribution(a, b)),"
        + " FindDistributionParameters(d, WeibullDistribution(a, b))}", //
        "{{a->3.1153589360167517,b->0.5349838336116866},{a->1.941012669045716,b->1.886443597634606}}");
    checkNumeric("d = {0.5, 1.4, 2.2, 0.9, 3.3, 1.7}; {FindDistributionParameters(d, LogNormalDistribution(a, b)),"
        + " FindDistributionParameters(d, NormalDistribution(a, 2)),"
        + " FindDistributionParameters(d, InverseGaussianDistribution(a, b))}", //
        "{{a->0.3418287700503861,b->0.6099683298678997},{a->1.6666666666666667},"
            + "{a->1.6666666666666667,b->3.81871812602645}}");
    checkNumeric("EstimatedDistribution({0.5, 1.4, 2.2, 0.9, 3.3, 1.7}, LogNormalDistribution(a, b))", //
        "LogNormalDistribution(0.3418287700503861,0.6099683298678997)");
    check("FindDistributionParameters({3, 0, 2, 4, 1, 2}, PoissonDistribution(m))", //
        "{m->2.0}");
    // start values and the maximum likelihood method are accepted, other methods are not
    checkNumeric("FindDistributionParameters({0.5, 1.4, 2.2, 0.9, 3.3, 1.7}, LogNormalDistribution(a, b),"
        + " {{a, 2}, {b, 3}}, ParameterEstimator -> \"MaximumLikelihood\")", //
        "{a->0.3418287700503861,b->0.6099683298678997}");
    check("FindDistributionParameters({0.5, 1.4}, LogNormalDistribution(a, b),"
        + " ParameterEstimator -> \"MethodOfMoments\")", //
        "FindDistributionParameters({0.5,1.4},LogNormalDistribution(a,b),parameterestimator->MethodOfMoments)");
    // without a closed form the log-likelihood is maximized numerically
    checkNumeric("FindDistributionParameters({0.5, 1.4, 2.2, 0.9, 3.3, 1.7}, LogisticDistribution(a, b))", //
        "{a->1.5963901438126853,b->0.5300749054916946}", 1.0e-6);
  }

  @Test
  public void testGoodnessOfFitTests() {
    // the exact p-value of Marsaglia, Tsang and Wang
    checkNumeric("k = {0.4, 0.7, 1.1, 1.9, 2.5, 0.2, 1.3}; {KolmogorovSmirnovTest(k, ExponentialDistribution(1.)),"
        + " KolmogorovSmirnovTest(k, ExponentialDistribution(1.), \"TestStatistic\")}", //
        "{0.7413438676472718,0.23855748773049196}");
    // the named tests are the tests of DistributionFitTest
    check("k = {0.4, 0.7, 1.1, 1.9, 2.5, 0.2, 1.3}; e = ExponentialDistribution(1.);"
        + " {CramerVonMisesTest(k, e) == DistributionFitTest(k, e, \"CramerVonMises\"),"
        + " AndersonDarlingTest(k, e) == DistributionFitTest(k, e, \"AndersonDarling\"),"
        + " KuiperTest(k, e, \"TestStatistic\") =="
        + " DistributionFitTest(k, e, \"HypothesisTestData\")[\"TestStatistic\", \"Kuiper\"],"
        + " WatsonUSquareTest(k, e) == DistributionFitTest(k, e, \"WatsonUSquare\"),"
        + " PearsonChiSquareTest(k, e) == DistributionFitTest(k, e, \"PearsonChiSquare\")}", //
        "{True,True,True,True,True}");
    checkNumeric("KuiperTest({0.4, 0.7, 1.1, 1.9, 2.5, 0.2, 1.3}, ExponentialDistribution(1.), \"TestData\")", //
        "{0.17778534349724795,0.9003077893218836}");
    // CramerVonMisesTest::htdrng below 7 points, the p-value anyway
    checkNumeric("CramerVonMisesTest({0.3, 0.9, 1.4}, ExponentialDistribution(1.))", //
        "0.8673941510127696");
    // the two-sample test
    checkNumeric("{KolmogorovSmirnovTest({2, 5, 1, 7}, {3, 8, 9, 6, 4}),"
        + " KolmogorovSmirnovTest({2, 5, 1, 7}, {3, 8, 9, 6, 4}, \"TestStatistic\")}", //
        "{0.5634920634920635,0.5}");
    // a normal distribution with estimated mean and deviation costs two degrees of freedom
    checkNumeric("p = {0.9, 1.6, 0.4, 2.8, 1.2, 2.0, 1.1, 0.7, 1.5}; {PearsonChiSquareTest(p),"
        + " PearsonChiSquareTest(p, Automatic, \"TestStatistic\"), Exp(-0.4444444444444445/2)}", //
        "{0.8007374029168082,0.4444444444444445,0.8007374029168082}");
    // a tiny p-value of a large sample is 0.
    check("DistributionFitTest(Range(0.2, 5, 0.0005), WeibullDistribution(2., 2.5), \"KolmogorovSmirnov\")", //
        "0.0");
  }

  /** The JUnit setup method */
  @Override
  public void setUp() {
    super.setUp();
    Config.SHORTEN_STRING_LENGTH = 1024;
    Config.MAX_AST_SIZE = 1000000;
    EvalEngine.get().setIterationLimit(50000);
  }

  @AfterEach
  public void tearDown() throws Exception {
    // super.tearDown();
    Config.SHORTEN_STRING_LENGTH = 80;
  }

  @Test
  public void testMannWhitneyTest() {
    // exact p-values counting the values beyond the observed U: 2/126, 1/126 and 124/126
    check("x = {3.1, 4.7, 2.2, 6.0}; y = {5.5, 7.1, 6.6, 8.2, 9.0}; "
        + "{MannWhitneyTest({x, y}), MannWhitneyTest({x, y}, 0, \"PValue\", AlternativeHypothesis -> \"Less\"), "
        + "MannWhitneyTest({x, y}, 0, \"PValue\", AlternativeHypothesis -> \"Greater\"), "
        + "MannWhitneyTest({x, y}, 0, \"TestStatistic\")}", //
        "{0.015873,0.00793651,0.984127,1.0}");
    // a tie counts one half
    check("MannWhitneyTest({{1, 2, 2, 4}, {2, 3, 5}}, 0, {\"TestStatistic\", \"PValue\"})", //
        "{3.0,0.228571}");
    // more than 40 values: the normal approximation
    check("MannWhitneyTest({Range(25), Range(30) + 4.5}, 0, \"TestData\")", //
        "{210.0,0.00542656}");
    check("MannWhitneyTest({Range(25), Range(30) + 4.5}, 2, \"TestConclusion\", "
        + "AlternativeHypothesis -> \"Less\", SignificanceLevel -> 0.1)", //
        "The null hypothesis that the median difference is greater than or equal to 2 is rejected at the 10. percent level based on the Mann\u2010Whitney test.");
    check("MannWhitneyTest({Range(25), Range(30) + 4.5}, 2, \"ShortTestConclusion\", "
        + "AlternativeHypothesis -> \"Less\", SignificanceLevel -> 0.1)", //
        "Reject");
    check("MannWhitneyTest({{1, 2}, {3, 4}}, 0, \"Foo\")", //
        "MannWhitneyTest({{1,2},{3,4}},0,Foo)");
    // the two-sided test reports the smaller U, a one-sided one the U of the first sample
    check("{MannWhitneyTest({{5, 6}, {1, 2}}, 0, \"TestStatistic\"), "
        + "MannWhitneyTest({{5, 6}, {1, 2}}, 0, \"TestStatistic\", AlternativeHypothesis -> \"Greater\")}", //
        "{0.0,4.0}");
    // one sample is no data for this test
    check("MannWhitneyTest({2, 4, 6})", //
        "MannWhitneyTest({2,4,6})");
    // the test data object answers the properties of the test it was made by
    check("h = MannWhitneyTest({{2, 3, 5}, {4.5, 6, 9}}, 0, \"HypothesisTestData\", "
        + "AlternativeHypothesis -> \"Less\"); {Head(h), h(\"TestStatistic\"), h(\"PValue\")}", //
        "{HypothesisTestData,1.0,0.05}");
  }

  @Test
  public void testDistributionDomain() {
    // continuous: the interval from the conditions of the density
    check("{DistributionDomain(NormalDistribution(m, s)), DistributionDomain(ExponentialDistribution(3)), "
        + "DistributionDomain(UniformDistribution({-2, 5}))}", //
        "{Interval({-Infinity,Infinity}),Interval({0,Infinity}),Interval({-2,5})}");
    check("{DistributionDomain(WeibullDistribution(u, v, w)), DistributionDomain(VonMisesDistribution(w, 2)), "
        + "DistributionDomain(BetaDistribution(1/2, 4))}", //
        "{Interval({w,Infinity}),Interval({-Pi+w,Pi+w}),Interval({0,1})}");
    // the parameter assumptions u < w < v order the bounds
    check("DistributionDomain(TriangularDistribution({u, v}, w))", //
        "Interval({u,v})");
    // adjacent pieces of the density join to one interval
    check("DistributionDomain(BatesDistribution(4, {u, v}))", //
        "Interval({u,v})");
    // discrete: the span of the integer values
    check("{DistributionDomain(BinomialDistribution(4, 1/5)), DistributionDomain(PoissonDistribution(7)), "
        + "DistributionDomain(BinomialDistribution(k, q))}", //
        "{0;;4,0;;Infinity,0;;k}");
    check("{DistributionDomain(HypergeometricDistribution(3, 5, 9)), DistributionDomain(SkellamDistribution(2, 5)), "
        + "DistributionDomain(BernoulliDistribution(1/4)), Head(DistributionDomain(BernoulliDistribution(1/4)))}", //
        "{0;;3,-Infinity;;Infinity,0;;1,Span}");
    check("DistributionDomain(HypergeometricDistribution(u, v, w))", //
        "Max(0,u+v-w);;Min(u,v)");
    // a truncation cuts the domain to the truncation range
    check("{DistributionDomain(TruncatedDistribution({2, Infinity}, PoissonDistribution(1))), "
        + "DistributionDomain(TruncatedDistribution({-1/2, 7/2}, BinomialDistribution(6, 1/3))), "
        + "DistributionDomain(TruncatedDistribution({-1, 3}, ExponentialDistribution(2)))}", //
        "{2;;Infinity,0;;3,Interval({0,3})}");
    // the range of the function on the domain of a continuous distribution
    check("{DistributionDomain(TransformedDistribution(Exp(y), Distributed(y, NormalDistribution(1, 2)))), "
        + "DistributionDomain(TransformedDistribution(3*y - 1, Distributed(y, UniformDistribution({0, 2}))))}", //
        "{Interval({0,Infinity}),Interval({-1,5})}");
    check("DistributionDomain(TransformedDistribution(y + 2, Distributed(y, PoissonDistribution(3))))", //
        "DistributionDomain(TransformedDistribution(2+y,Distributed(y,PoissonDistribution(\n"
            + "3))))");
    check("{DistributionDomain(MixtureDistribution({1, 3}, {PoissonDistribution(2), BinomialDistribution(6, 1/2)})), "
        + "DistributionDomain(MixtureDistribution({1, 1}, {UniformDistribution({0, 1}), UniformDistribution({3, 4})}))}", //
        "{0;;Infinity,Interval({0,4})}");
    // categories, empirical values and multivariate distributions
    check("{DistributionDomain(CategoricalDistribution({r, g, b}, {2, 1, 1})), "
        + "DistributionDomain(CategoricalDistribution({r, g, b}, {1, 2, 1})), "
        + "DistributionDomain(EmpiricalDistribution({4, 2, 4, 9}))}", //
        "{{r,g,b},{r,g,b},{2,4,9}}");
    check("DistributionDomain(ProductDistribution(GammaDistribution(2, 3), GeometricDistribution(1/3)))", //
        "{Interval({0,Infinity}),0;;Infinity}");
    check("DistributionDomain(MultinormalDistribution({1, 2, 3}, IdentityMatrix(3)))", //
        "{Interval({-Infinity,Infinity}),Interval({-Infinity,Infinity}),Interval({-Infinity,Infinity})}");
    check("{DistributionDomain(MultinomialDistribution(5, {1/4, 3/4})), "
        + "DistributionDomain(DirichletDistribution({2, 1, 1, 4}))}", //
        "{{0;;5,0;;5},{Interval({0,1}),Interval({0,1}),Interval({0,1})}}");
    // no distribution, invalid parameters, wrong argument counts
    check("{DistributionDomain(z), DistributionDomain(SkellamDistribution(2, -3))}", //
        "{DistributionDomain(z),DistributionDomain(SkellamDistribution(2,-3))}");
    check("Check(DistributionDomain(NormalDistribution(1, -2)), failed)", //
        "failed");
    check("{Check(DistributionDomain(), failed), Check(DistributionDomain(PoissonDistribution(2), 3), failed)}", //
        "{failed,failed}");
  }

  @Test
  public void testMannWhitneyTestOrderOfSamples() {
    // the two-sided test of large samples doesn't depend on the order of the samples
    check("MannWhitneyTest({Range(30),Range(25)+3})", //
        "0.825996");
    check("MannWhitneyTest({Range(25)+3,Range(30)})", //
        "0.825996");
    check("MannWhitneyTest({Range(25),Range(30)+4.5})", //
        "0.00542656");
    check("MannWhitneyTest({Range(30)+4.5,Range(25)})", //
        "0.00542656");
  }
}
