package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Tests for the distributions of processes and random graphs:
 * <code>GeometricBrownianMotionProcess</code>, <code>SliceDistribution</code>,
 * <code>StationaryDistribution</code>, <code>FirstPassageTimeDistribution</code> and
 * <code>GraphPropertyDistribution</code>.
 */
public class ProcessDistributionsTest extends ExprEvaluatorTestCase {

  @Test
  public void testGeometricBrownianMotionProcess() {
    check("GeometricBrownianMotionProcess(m, s, x0)[t]", //
        "LogNormalDistribution((m-s^2/2)*t+Log(x0),s*Sqrt(t))");
    check("Mean(GeometricBrownianMotionProcess(m, s, x0)[t])", //
        "E^(m*t)*x0");
    check("Mean(SliceDistribution(GeometricBrownianMotionProcess(1/4, 1/2, 3), 2))", //
        "3*Sqrt(E)");
    check("Dimensions(RandomFunction(GeometricBrownianMotionProcess(0.2, 0.3, 2.0), {0, 2, 0.25})[\"Path\"])", //
        "{9,2}");
  }

  @Test
  public void testSliceDistribution() {
    check("SliceDistribution(WienerProcess(2, 3), t)", //
        "NormalDistribution(2*t,3*Sqrt(t))");
    check("SliceDistribution(WienerProcess(), {2, 5})", //
        "BinormalDistribution({0,0},{Sqrt(2),Sqrt(5)},Sqrt(2/5))");
    check("SliceDistribution(WienerProcess(1, 2), {1, 2, 3})", //
        "MultinormalDistribution({1,2,3},{{4,4,4},{4,8,8},{4,8,12}})");
    check("DiscreteMarkovProcess(2, {{1/4, 3/4}, {2/5, 3/5}})[2]", //
        "SliceDistribution(DiscreteMarkovProcess(2,{{1/4,3/4},{2/5,3/5}}),2)");
    check("PDF(DiscreteMarkovProcess(2, {{1/4, 3/4}, {2/5, 3/5}})[2], k)", //
        "17/50*Boole(k==1)+33/50*Boole(k==2)");
    check("SliceDistribution(PoissonProcess(3), 4)", //
        "PoissonDistribution(12)");
    // a Markov chain after two steps from state 2
    check("PDF(SliceDistribution(DiscreteMarkovProcess(2, {{1/4, 3/4}, {2/5, 3/5}}), 2), x)", //
        "17/50*Boole(x==1)+33/50*Boole(x==2)");
    check("{PDF(SliceDistribution(DiscreteMarkovProcess(2, {{1/4, 3/4}, {2/5, 3/5}}), 2), 2), PDF(SliceDistribution(DiscreteMarkovProcess(2, {{1/4, 3/4}, {2/5, 3/5}}), 2), 3/2)}", //
        "{33/50,0}");
    check("CDF(SliceDistribution(DiscreteMarkovProcess({1/2, 1/2}, {{1/4, 3/4}, {2/5, 3/5}}), 1), 1)", //
        "13/40");
  }

  @Test
  public void testStationaryDistribution() {
    // pi.m == pi
    check("Table(PDF(StationaryDistribution(DiscreteMarkovProcess(1, {{1/4, 3/4}, {2/5, 3/5}})), k), {k, 2})", //
        "{8/23,15/23}");
    check("{Mean(StationaryDistribution(DiscreteMarkovProcess(1, {{1/4, 3/4}, {2/5, 3/5}}))), Variance(StationaryDistribution(DiscreteMarkovProcess(1, {{1/4, 3/4}, {2/5, 3/5}})))}", //
        "{38/23,120/529}");
    // two closed classes: {2} and {3, 4}; the start state decides the weights
    check("Table(PDF(StationaryDistribution(DiscreteMarkovProcess(1, {{1/3, 1/3, 1/3, 0}, {0, 1, 0, 0}, {0, 0, 1/4, 3/4}, {0, 0, 1, 0}})), k), {k, 4})", //
        "{0,1/2,2/7,3/14}");
    check("Table(PDF(StationaryDistribution(DiscreteMarkovProcess(3, {{1/3, 1/3, 1/3, 0}, {0, 1, 0, 0}, {0, 0, 1/4, 3/4}, {0, 0, 1, 0}})), k), {k, 4})", //
        "{0,0,4/7,3/7}");
    check("StationaryDistribution(OrnsteinUhlenbeckProcess(2, 3, 1/2, 7))", //
        "NormalDistribution(2,3)");
    check("CDF(StationaryDistribution(DiscreteMarkovProcess(1, {{1/4, 3/4}, {2/5, 3/5}})), k)", //
        "Piecewise({{8/23,1<=k<2},{1,k>=2}},0)");
    // the autocovariance at the lag 0 is 1/(1-1/9)
    check("StationaryDistribution(ARProcess({1/3}, 1))", //
        "NormalDistribution(0,3/(2*Sqrt(2)))");
    check("Abs(Mean(RandomVariate(StationaryDistribution(DiscreteMarkovProcess(1, {{1/4, 3/4}, {2/5, 3/5}})), 4000)) - 38/23) < 0.05", //
        "True");
  }

  @Test
  public void testFirstPassageTimeDistribution() {
    // from state 1 to state 2: a geometric number of steps
    check("Table(PDF(FirstPassageTimeDistribution(DiscreteMarkovProcess(1, {{1/4, 3/4}, {2/5, 3/5}}), 2), k), {k, 0, 3})", //
        "{0,3/4,3/16,3/64}");
    check("{CDF(FirstPassageTimeDistribution(DiscreteMarkovProcess(1, {{1/4, 3/4}, {2/5, 3/5}}), 2), 5/2), Mean(FirstPassageTimeDistribution(DiscreteMarkovProcess(1, {{1/4, 3/4}, {2/5, 3/5}}), 2))}", //
        "{15/16,4/3}");
    // the return time to the start state has the mean 1/pi_1
    check("Mean(FirstPassageTimeDistribution(DiscreteMarkovProcess(1, {{1/4, 3/4}, {2/5, 3/5}}), 1))", //
        "23/8");
    check("Variance(FirstPassageTimeDistribution(DiscreteMarkovProcess(1, {{1/4, 3/4}, {2/5, 3/5}}), 1))", //
        "255/64");
    check("Sum(PDF(FirstPassageTimeDistribution(DiscreteMarkovProcess(1, {{1/4, 3/4}, {2/5, 3/5}}), 1), k), {k, 1, 60}) // N", //
        "1.0");
    check("Abs(Mean(RandomVariate(FirstPassageTimeDistribution(DiscreteMarkovProcess(1, {{1/4, 3/4}, {2/5, 3/5}}), 1), 4000)) - 23/8) < 0.2", //
        "True");
  }

  @Test
  public void testSymbolicFirstPassage() {
    check("PDF(FirstPassageTimeDistribution(DiscreteMarkovProcess(1, {{1/4, 3/4}, {2/5, 3/5}}), 2), k)", //
        "Piecewise({{3/4^k,k>0}},0)");
    check("CDF(FirstPassageTimeDistribution(DiscreteMarkovProcess(1, {{1/4, 3/4}, {2/5, 3/5}}), 2), k)", //
        "Piecewise({{1-1/4^Floor(k),Floor(k)>=0}},0)");
    // the target 2 is never reached from 1
    check("Mean(FirstPassageTimeDistribution(DiscreteMarkovProcess(1, {{1, 0}, {1/2, 1/2}}), 2))", //
        "Mean(FirstPassageTimeDistribution(DiscreteMarkovProcess(1,\n{{1,0},\n {1/2,1/2}}),2))");
    // a state which can't be reached doesn't matter
    check("PDF(FirstPassageTimeDistribution(DiscreteMarkovProcess(1, {{1/2, 1/2, 0}, {0, 0, 1}, {0, 0, 1}}), 2), 2)", //
        "1/4");
  }

  @Test
  public void testGraphPropertyDistribution() {
    check("GraphPropertyDistribution(EdgeCount(h), h \\[Distributed] BernoulliGraphDistribution(k, q))", //
        "BinomialDistribution(1/2*(-1+k)*k,q)");
    check("GraphPropertyDistribution(VertexDegree(h, 2), h \\[Distributed] BernoulliGraphDistribution(k, q))", //
        "BinomialDistribution(-1+k,q)");
    check("GraphPropertyDistribution(VertexCount(h), h \\[Distributed] UniformGraphDistribution(7, 9))", //
        "DiscreteUniformDistribution({7,7})");
    check("GraphPropertyDistribution(EdgeCount(h), h \\[Distributed] UniformGraphDistribution(7, 9))", //
        "DiscreteUniformDistribution({9,9})");
    check("GraphPropertyDistribution(VertexDegree(h, 1), h \\[Distributed] UniformGraphDistribution(7, 9))", //
        "HypergeometricDistribution(9,6,21)");
  }

  @Test
  public void testInvalidChains() {
    // the rows of a transition matrix add up to 1
    check("Head(PDF(SliceDistribution(DiscreteMarkovProcess(1, {{1, 1}, {0, 1}}), 3), 2))", //
        "PDF");
    check("Head(PDF(StationaryDistribution(DiscreteMarkovProcess(1, {{3/2, -1/2}, {0, 1}})), 1))", //
        "PDF");
    // a target which is not reached with certainty is not sampled
    check("Head(RandomVariate(FirstPassageTimeDistribution(DiscreteMarkovProcess(1, {{1, 0}, {0, 1}}), 2)))", //
        "RandomVariate");
  }

  @Test
  public void testWhiteNoiseWithSymbolicMean() {
    check("Head(AbsoluteCorrelationFunction(WhiteNoiseProcess(NormalDistribution(m, 1)), s, t))", //
        "AbsoluteCorrelationFunction");
    check("AbsoluteCorrelationFunction(WhiteNoiseProcess(NormalDistribution(0, c)), s, t)", //
        "c^2*DiscreteDelta(s-t)");
  }

  @Test
  public void testMachineIntegersAsStatesAndTimes() {
    check("PDF(SliceDistribution(DiscreteMarkovProcess(1, {{1/4, 3/4}, {0, 1}}), 1), 2.0)", //
        "0.75");
    check("PDF(FirstPassageTimeDistribution(DiscreteMarkovProcess(1, {{1/4, 3/4}, {0, 1}}), 2), 2.0)", //
        "0.1875");
  }

  @Test
  public void testVerticesOutsideOfTheGraph() {
    check("Head(GraphPropertyDistribution(VertexDegree(g, 7), "
        + "Distributed(g, BernoulliGraphDistribution(5, 1/3))))", //
        "GraphPropertyDistribution");
    check("GraphPropertyDistribution(VertexDegree(g, 5), "
        + "Distributed(g, BernoulliGraphDistribution(5, 1/3)))", //
        "BinomialDistribution(4,1/3)");
  }
}
