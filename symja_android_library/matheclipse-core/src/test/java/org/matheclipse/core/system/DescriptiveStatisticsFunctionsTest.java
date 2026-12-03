package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Tests for the trimmed, winsorized and contraharmonic statistics, the rank based dependence
 * measures, the Erlang formulas and <code>AbsoluteCorrelationFunction</code>.
 */
public class DescriptiveStatisticsFunctionsTest extends ExprEvaluatorTestCase {

  @Test
  public void testTrimmedAndWinsorized() {
    // sorted: -30, 2, 3, 4, 5, 7, 9, 40
    check("{TrimmedMean({9, 2, 7, 40, 3, 5, -30, 4}, 1/4), WinsorizedMean({9, 2, 7, 40, 3, 5, -30, 4}, 1/4)}", //
        "{19/4,39/8}");
    check("{TrimmedVariance({9, 2, 7, 40, 3, 5, -30, 4}, 1/4), WinsorizedVariance({9, 2, 7, 40, 3, 5, -30, 4}, 1/4)}", //
        "{35/12,199/56}");
    check("TrimmedMean({9, 2, 7, 40, 3, 5, -30, 4}, {1/8, 0})", //
        "10");
    check("TrimmedMean({Pi, E, 10, 1}, 1/4)", //
        "1/2*(E+Pi)");
    check("TrimmedMean({{1, 10}, {2, 20}, {3, 30}, {100, 0}}, 1/4)", //
        "{5/2,15}");
    check("TrimmedMean(<|u -> 7, v -> -50, w -> 8, z -> 9|>, 1/4)", //
        "15/2");
    // the default fraction 1/20 drops one value at each end of 20
    check("TrimmedMean(Append(Range(19), 1000))", //
        "21/2");
    check("TrimmedMean({a, b, c}, 1/4)", //
        "TrimmedMean({a,b,c},1/4)");
    check("TrimmedMean({1, 2, 3}, 3/4)", //
        "TrimmedMean({1,2,3},3/4)");
    check("TrimmedVariance({1, 2, 3}, 1/3)", //
        "TrimmedVariance({1,2,3},1/3)");
  }

  @Test
  public void testContraharmonicMean() {
    check("{ContraharmonicMean({3, 6, 9}), ContraharmonicMean({3, 6, 9}, 3), ContraharmonicMean({3, 6, 9}, 1)}", //
        "{7,54/7,6}");
    // the harmonic mean
    check("ContraharmonicMean({3, 6, 9}, 0)", //
        "54/11");
    check("ContraharmonicMean({{1, 2}, {3, 4}})", //
        "{5/2,10/3}");
    check("ContraharmonicMean({u, v})", //
        "(u^2+v^2)/(u+v)");
    check("ContraharmonicMean({})", //
        "ContraharmonicMean({})");
  }

  @Test
  public void testDependenceMeasures() {
    // 2 of the 10 pairs are discordant
    check("GoodmanKruskalGamma({1, 2, 3, 4, 5}, {1, 3, 2, 5, 4})", //
        "3/5");
    check("BlomqvistBeta({1, 2, 3, 4, 5, 6}, {2, 1, 6, 5, 4, 3})", //
        "1/3");
    // one tie at the median
    check("BlomqvistBeta({1, 4, 4, 9}, {2, 3, 5, 7})", //
        "1/Sqrt(2)");
    check("{HoeffdingD({1, 2, 3, 4, 5, 6}, {1, 2, 3, 4, 5, 6}), HoeffdingD({1, 2, 3, 4, 5}, {2, 3, 1, 5, 4})}", //
        "{1,0}");
    check("HoeffdingD({1., 2., 3., 4., 5.}, {1, 2, 3, 5, 4})", //
        "1.0");
    // the diagonal of a matrix is 1, also for a column with ties
    check("HoeffdingD({{1, 1}, {1, 2}, {2, 3}, {3, 4}, {4, 5}})[[{1, 2}, 1]] // First", //
        "1");
    check("GoodmanKruskalGamma({{1, 3}, {2, 1}, {3, 2}})", //
        "{{1,-1/3},{-1/3,1}}");
    check("{GoodmanKruskalGamma({7, 7}, {1, 2}), BlomqvistBeta({7, 7}, {1, 2})}", //
        "{Indeterminate,Indeterminate}");
    check("HoeffdingD({1, 2, 3, 4}, {1, 2, 3, 4})", //
        "HoeffdingD({1,2,3,4},{1,2,3,4})");
    check("GoodmanKruskalGamma({1, 2, x}, {1, 2, 3})", //
        "GoodmanKruskalGamma({1,2,x},{1,2,3})");
  }

  @Test
  public void testErlang() {
    check("{ErlangB(2, 3), ErlangC(2, 1), ErlangC(4, 3)}", //
        "{9/17,1/3,27/53}");
    check("{ErlangB(2, 3.0), ErlangC(4, 4), ErlangC(4, 0)}", //
        "{0.529412,1,0}");
    check("ErlangB(c, 5)", //
        "Piecewise({{5^c/(E^5*Gamma(1+c,5)),c∈Integers&&c>0}},Indeterminate)");
    check("{ErlangB(0, 3), ErlangB(2, -1), ErlangB(3/2, 2)}", //
        "{ErlangB(0,3),ErlangB(2,-1),ErlangB(3/2,2)}");
    // symbolic waiting probabilities
    check("{ErlangC(4, a) /. a -> 3, ErlangC(c, 3) /. c -> 4, ErlangC(c, 5) /. c -> 4, ErlangC(4, a) /. a -> 0}", //
        "{27/53,27/53,1,0}");
    check("ErlangC(c, 5)", //
        "Piecewise({{1/(1+((-5+c)*E^5*Gamma(c,5))/5^c),c∈Integers&&5<c},{1,c∈Integers&&0<c<=\n"
            + "5}},Indeterminate)");
  }

  @Test
  public void testAbsoluteCorrelationFunction() {
    check("{AbsoluteCorrelationFunction({2, 0, 1, 3}, 1), AbsoluteCorrelationFunction({2, 0, 1, 3}, {0, 3})}", //
        "{3/4,{7/2,3/4,1/2,3/2}}");
    check("AbsoluteCorrelationFunction({2, 0, 1, 3}, -1)", //
        "3/4");
    check("AbsoluteCorrelationFunction({2, 0, 1, 3}, 4)", //
        "AbsoluteCorrelationFunction({2,0,1,3},4)");
    check("AbsoluteCorrelationFunction(PoissonProcess(2), 1, 3)", //
        "14");
    check("AbsoluteCorrelationFunction(OrnsteinUhlenbeckProcess(1, 2, 3), u, v)", //
        "1+2/(3*E^(3*Abs(u-v)))");
    check("AbsoluteCorrelationFunction(GeometricBrownianMotionProcess(1, 1, 2), 1, 2)", //
        "4*E^4");
    // the bridge from {0, 1} to {2, 1}: mean 1, covariance 1/2 at the time 1
    check("AbsoluteCorrelationFunction(BrownianBridgeProcess(1, {0, 1}, {2, 1}), 1, 1)", //
        "3/2");
    check("AbsoluteCorrelationFunction(ARProcess({1/2}, 3), 2)", //
        "1");
    check("AbsoluteCorrelationFunction(ARProcess({1/2}, 3), 1, 3)", //
        "1");
    check("AbsoluteCorrelationFunction(WhiteNoiseProcess(NormalDistribution(0, 3)), u, v)", //
        "9*DiscreteDelta(u-v)");
    check("AbsoluteCorrelationFunction(WhiteNoiseProcess(NormalDistribution(1, 3)), u, v)", //
        "AbsoluteCorrelationFunction(WhiteNoiseProcess(NormalDistribution(1,3)),u,v)");
  }

  @Test
  public void testDependenceOfManyValues() {
    // all pairs of 3000 values without an n x n array
    check("GoodmanKruskalGamma(Range(3000), Reverse(Range(3000)))", //
        "-1");
  }
}
