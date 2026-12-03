package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Tests for <code>ZTest</code>, <code>FisherRatioTest</code> and <code>VarianceEquivalenceTest</code>. */
public class HypothesisTestFunctionsTest extends ExprEvaluatorTestCase {

  @Test
  public void testZTest() {
    // mean 5, standard error 1, z = 2
    check("{ZTest({2.0, 4.0, 6.0, 8.0}, 4, 3), ZTest({2.0, 4.0, 6.0, 8.0}, 4, 3, AlternativeHypothesis -> \"Greater\")}", //
        "{0.0455003,0.0227501}");
    check("ZTest({2, 4, 6, 8}, 4, 3, \"TestData\")", //
        "{2.0,0.0455003}");
    // two samples with the sample variances
    check("ZTest({{2.0, 4.0, 6.0, 8.0}, {1.0, 2.0, 3.0, 4.0}}, Automatic, 0, {\"TestStatistic\", \"ShortTestConclusion\"})", //
        "{1.73205,Do not reject}");
    check("ZTest({1, x})", //
        "ZTest({1,x})");
  }

  @Test
  public void testFisherRatioTest() {
    // (n-1)*s^2/5 = 4
    check("FisherRatioTest({2.0, 4.0, 6.0, 8.0}, 5, \"TestStatistic\")", //
        "4.0");
    // the ratio of the variances of two samples
    check("FisherRatioTest({{2.0, 4.0, 6.0, 8.0}, {1.0, 2.0, 3.0, 4.0}}, 1, \"TestData\")", //
        "{4.0,0.284757}");
    check("FisherRatioTest({1, 2, 3}, -1)", //
        "FisherRatioTest({1,2,3},-1)");
  }

  @Test
  public void testVarianceEquivalenceTest() {
    check("VarianceEquivalenceTest({{1., 2., 3., 4., 5.}, {2., 4., 6., 8., 10.}}, All)", //
        "{0.207784,0.189404,0.127189,0.208,0.189404}");
    check("VarianceEquivalenceTest({{1., 2., 3., 4., 5.}, {2., 4., 6., 8., 10.}})", //
        "0.208");
    check("{VarianceEquivalenceTest({{1., 2., 3., 4., 5.}, {2., 4., 6., 8., 10.}}, \"AutomaticTest\"), VarianceEquivalenceTest({{1., 2., 3., 4., 5.}, {2., 4., 6., 8., 10.}}, \"ShortTestConclusion\")}", //
        "{FisherRatio,Do not reject}");
    // three samples: no Fisher ratio test, Levene is automatic
    check("VarianceEquivalenceTest({{1, 2, 3, 4, 5}, {2, 4, 6, 8, 10}, {0, 3, 4, 5, 8}}, \"HypothesisTestData\")[\"AllTests\"]", //
        "{Bartlett,BrownForsythe,Conover,Levene}");
    check("VarianceEquivalenceTest({{1, 2, 3, 4, 5}, {2, 4, 6, 8, 10}, {0, 3, 4, 5, 8}}, \"AutomaticTest\")", //
        "Levene");
    // a constant sample leaves the tests which have a value; Conover's test is automatic
    check("{VarianceEquivalenceTest({{1, 1}, {2, 3}}), VarianceEquivalenceTest({{1, 1}, {2, 3}}, \"HypothesisTestData\")[\"AllTests\"]}", //
        "{0.0832645,{Conover,FisherRatio}}");
    check("VarianceEquivalenceTest({{1, 1}, {2, 2}})", //
        "VarianceEquivalenceTest({{1,1},{2,2}})");
  }

  @Test
  public void testLargeSamples() {
    // ranking 40000 values takes a fraction of a second
    check("Head(VarianceEquivalenceTest({Mod(Range(20000)*7, 101), Mod(Range(20000)*11, 97)}))", //
        "Real");
  }

  @Test
  public void testSignificanceLevelMustBeANumber() {
    check("Head(ZTest({8, 9, 11, 12}, 2, 0, \"ShortTestConclusion\", SignificanceLevel -> level))", //
        "ZTest");
  }
}
