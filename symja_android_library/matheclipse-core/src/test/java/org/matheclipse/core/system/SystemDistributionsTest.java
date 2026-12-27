package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Tests for the lifetime distributions of systems: <code>ReliabilityDistribution</code>,
 * <code>FailureDistribution</code>, <code>StandbyDistribution</code> and the
 * <code>HypoexponentialDistribution</code> of a standby system of exponential components.
 */
public class SystemDistributionsTest extends ExprEvaluatorTestCase {

  @Test
  public void testReliabilityDistribution() {
    // a series system works while both components work
    check("SurvivalFunction(ReliabilityDistribution(r && s, {{r, ExponentialDistribution(k)}, {s, ExponentialDistribution(l)}}), t)", //
        "Piecewise({{1,t<0}},1/(E^(k*t)*E^(l*t)))");
    check("Mean(ReliabilityDistribution(r && s, {{r, ExponentialDistribution(k)}, {s, ExponentialDistribution(l)}}))", //
        "1/(k+l)");
    // a parallel system works while one of them works
    check("Mean(ReliabilityDistribution(r || s, {{r, ExponentialDistribution(k)}, {s, ExponentialDistribution(l)}}))", //
        "1/k+1/l-1/(k+l)");
    check("Variance(ReliabilityDistribution(r || s, {{r, ExponentialDistribution(1)}, {s, ExponentialDistribution(2)}}))", //
        "11/12");
    // two out of three components: 3*S^2 - 2*S^3
    check("Mean(ReliabilityDistribution((r && s) || (r && u) || (s && u), {{r, ExponentialDistribution(4)}, {s, ExponentialDistribution(4)}, {u, ExponentialDistribution(4)}}))", //
        "5/24");
    check("CDF(ReliabilityDistribution(r, {{r, ExponentialDistribution(k)}}), t)", //
        "Piecewise({{1-1/E^(k*t),t>=0}},0)");
    // the PDF integrates to 1, the hazard is PDF/SurvivalFunction
    check("NIntegrate(PDF(ReliabilityDistribution(r || (s && u), {{r, ExponentialDistribution(1)}, {s, ExponentialDistribution(2)}, {u, WeibullDistribution(2, 1)}}), t), {t, 0, Infinity})", //
        "1.0");
    check("Chop(N(HazardFunction(ReliabilityDistribution(r || s, {{r, ExponentialDistribution(1)}, {s, ExponentialDistribution(2)}}), 1) - (E^(-1) + 2*E^(-2) - 3*E^(-3))/(E^(-1) + E^(-2) - E^(-3))))", //
        "0");
    check("CDF(ReliabilityDistribution(r || s, {{r, ExponentialDistribution(1)}, {s, ExponentialDistribution(2)}}), InverseCDF(ReliabilityDistribution(r || s, {{r, ExponentialDistribution(1)}, {s, ExponentialDistribution(2)}}), 0.25))", //
        "0.25");
    check("DistributionParameterQ(ReliabilityDistribution(r, {{r, ExponentialDistribution(-2)}}))", //
        "False");
  }

  @Test
  public void testReliabilitySamples() {
    // 5/24 is the mean of the two out of three system
    check("Abs(Mean(RandomVariate(ReliabilityDistribution((r && s) || (r && u) || (s && u), {{r, ExponentialDistribution(4)}, {s, ExponentialDistribution(4)}, {u, ExponentialDistribution(4)}}), 4000)) - 5/24) < 0.02", //
        "True");
  }

  @Test
  public void testFailureDistribution() {
    // the object keeps its variables
    check("FailureDistribution(r || s, {{r, ExponentialDistribution(k)}, {s, ExponentialDistribution(l)}})", //
        "FailureDistribution(r||s,{{r,ExponentialDistribution(k)},{s,ExponentialDistribution(l)}})");
    // a parallel system fails when both components have failed
    check("CDF(FailureDistribution(r && s, {{r, ExponentialDistribution(k)}, {s, ExponentialDistribution(l)}}), t)", //
        "Piecewise({{(1-1/E^(k*t))*(1-1/E^(l*t)),t>=0}},0)");
    check("CDF(FailureDistribution(r || s, {{r, ExponentialDistribution(1)}, {s, ExponentialDistribution(4)}}), t)", //
        "Piecewise({{1-1/E^(5*t),t>=0}},0)");
    check("CDF(FailureDistribution(r && s, {{r, ExponentialDistribution(1)}, {s, WeibullDistribution(3, 2)}}), t)", //
        "Piecewise({{(1-1/E^t)*(1-1/E^(t^3/8)),t>0}},0)");
    check("SurvivalFunction(FailureDistribution(r && s, {{r, ExponentialDistribution(k)}, {s, ExponentialDistribution(l)}}), t)", //
        "Piecewise({{1,t<0}},1-(1-1/E^(k*t))*(1-1/E^(l*t)))");
    check("PDF(FailureDistribution(r && s, {{r, ExponentialDistribution(k)}, {s, ExponentialDistribution(l)}}), t)", //
        "Piecewise({{((1-1/E^(l*t))*k)/E^(k*t)+((1-1/E^(k*t))*l)/E^(l*t),t>0}},0)");
    check("Mean(FailureDistribution(r && s, {{r, ExponentialDistribution(k)}, {s, ExponentialDistribution(l)}}))", //
        "1/k+1/l-1/(k+l)");
    // a variable twice and a shared variable
    check("CDF(FailureDistribution(r && r, {{r, ExponentialDistribution(3)}}), t)", //
        "Piecewise({{1-1/E^(3*t),t>=0}},0)");
    check("Simplify(CDF(FailureDistribution((r || s) && (r || u), {{r, ExponentialDistribution(1)}, {s, ExponentialDistribution(2)}, {u, ExponentialDistribution(3)}}), 1) - (1 - E^(-1)*(1 - (1 - E^(-2))*(1 - E^(-3)))))", //
        "0");
    // a negation is not allowed
    check("CDF(FailureDistribution(!r, {{r, ExponentialDistribution(3)}}), t)", //
        "CDF(FailureDistribution(!r,{{r,ExponentialDistribution(3)}}),t)");
  }

  @Test
  public void testPiecesMediansAndDomains() {
    // a parallel system: 1 - Product(1 - S_i)
    check("SurvivalFunction(ReliabilityDistribution(r || s, {{r, ExponentialDistribution(1)}, {s, ExponentialDistribution(4)}}), t)", //
        "Piecewise({{1,t<0}},1-(1-1/E^t)*(1-1/E^(4*t)))");
    check("CDF(ReliabilityDistribution(r || s, {{r, ExponentialDistribution(1)}, {s, ExponentialDistribution(4)}}), t)", //
        "Piecewise({{(1-1/E^(4*t))*(1-1/E^t),t>=0}},0)");
    // components with different supports
    check("CDF(FailureDistribution(r && s, {{r, ExponentialDistribution(1)}, {s, UniformDistribution({2, 4})}}), t)", //
        "Piecewise({{1-1/E^t,t>4},{1/2*(1-1/E^t)*(-2+t),2<=t<=4}},0)");
    check("Median(ReliabilityDistribution(r && s, {{r, ExponentialDistribution(2)}, {s, ExponentialDistribution(3)}}))", //
        "Log(2)/5");
    // a lifetime can't be negative
    check("Mean(ReliabilityDistribution(r, {{r, NormalDistribution(5, 1)}}))", //
        "Mean(ReliabilityDistribution(r,{{r,NormalDistribution(5,1)}}))");
  }

  @Test
  public void testStandbyConvolution() {
    check("PDF(StandbyDistribution(ExponentialDistribution(1), {GammaDistribution(2, 1/3)}), x)", //
        "Piecewise({{-9/(4*E^(3*x))+9/(4*E^x)-9/2*x/E^(3*x),x>0}},0)");
    check("Integrate(PDF(StandbyDistribution(ExponentialDistribution(1), {GammaDistribution(2, 1/3)}), x), {x, 0, Infinity})", //
        "1");
    check("StandbyDistribution(ExponentialDistribution(1), {ExponentialDistribution(4)}, 1/2)", //
        "StandbyDistribution(ExponentialDistribution(1),{ExponentialDistribution(4)},1/2)");
  }

  @Test
  public void testStandbyDistribution() {
    check("StandbyDistribution(ExponentialDistribution(1), {ExponentialDistribution(4)})", //
        "HypoexponentialDistribution({1,4})");
    check("StandbyDistribution(ExponentialDistribution(k), {ExponentialDistribution(l), ExponentialDistribution(m)})", //
        "HypoexponentialDistribution({k,l,m})");
    check("StandbyDistribution(GammaDistribution(3, 2), {ExponentialDistribution(4)})", //
        "StandbyDistribution(GammaDistribution(3,2),{ExponentialDistribution(4)})");
    check("{Mean(StandbyDistribution(GammaDistribution(3, 2), {ExponentialDistribution(4)})), Variance(StandbyDistribution(GammaDistribution(3, 2), {ExponentialDistribution(4)}))}", //
        "{25/4,193/16}");
    check("Abs(Mean(RandomVariate(StandbyDistribution(GammaDistribution(3, 2), {ExponentialDistribution(4)}), 4000)) - 25/4) < 0.3", //
        "True");
  }

  @Test
  public void testHypoexponentialDistribution() {
    check("PDF(HypoexponentialDistribution({1, 4}), x)", //
        "Piecewise({{-4/(3*E^(4*x))+4/(3*E^x),x>0}},0)");
    check("CDF(HypoexponentialDistribution({1, 4}), x)", //
        "Piecewise({{1+1/(3*E^(4*x))-4/(3*E^x),x>0}},0)");
    // equal rates: an Erlang distribution
    check("PDF(HypoexponentialDistribution({3, 3, 3}), x)", //
        "Piecewise({{27/2*x^2/E^(3*x),x>0}},0)");
    check("Integrate(PDF(HypoexponentialDistribution({1, 2, 5}), x), {x, 0, Infinity})", //
        "1");
    // some rates equal
    check("PDF(HypoexponentialDistribution({1, 1, 2}), x)", //
        "Piecewise({{2/E^(2*x)-2/E^x+(2*x)/E^x,x>0}},0)");
    check("Integrate(PDF(HypoexponentialDistribution({1, 3, 3}), x), {x, 0, Infinity})", //
        "1");
    check("CDF(HypoexponentialDistribution({1, 4}), InverseCDF(HypoexponentialDistribution({1, 4}), 0.6))", //
        "0.6");
    check("Abs(Mean(RandomVariate(HypoexponentialDistribution({1, 4}), 4000)) - 5/4) < 0.1", //
        "True");
  }

  /** The hazard of a reliability system is the one of its survival piece, also at 0. */
  @Test
  public void testReliabilityHazardFunction() {
    check("r = ReliabilityDistribution(u && v, {{u, ExponentialDistribution(2)}, {v, ExponentialDistribution(5)}});"
        + "{HazardFunction(r, 0), HazardFunction(r, 1/3), HazardFunction(r, t), HazardFunction(r, -1)}", //
        "{7,7,Piecewise({{7,t>=0}},0),0}");
    check("r = ReliabilityDistribution(u || v, {{u, ExponentialDistribution(2)}, {v, ExponentialDistribution(5)}});"
        + "HazardFunction(r, 0)", //
        "0");
    check("r = ReliabilityDistribution(u && v, {{u, WeibullDistribution(3, 2)}, {v, ExponentialDistribution(1/2)}});"
        + "{HazardFunction(r, 0), HazardFunction(r, t)}", //
        "{1/2,Piecewise({{1/8*(4+3*t^2),t>=0}},0)}");
    check("ClearAll(r)", //
        "");
  }

  @Test
  public void testBirnbaumImportance() {
    check("BirnbaumImportance(ReliabilityDistribution(u && v, {{u, ExponentialDistribution(1)}, {v, ExponentialDistribution(2)}}), t)", //
        "{Piecewise({{E^(-2*t),t>=0}},1),Piecewise({{E^(-t),t>=0}},1)}");
    check("BirnbaumImportance(ReliabilityDistribution(u || v, {{u, ExponentialDistribution(1)}, {v, ExponentialDistribution(2)}}), 1)", //
        "{1-1/E^2,1-1/E}");
    // the system fails with its first component, as the one before the last
    check("BirnbaumImportance(FailureDistribution(u || v, {{u, ExponentialDistribution(1)}, {v, ExponentialDistribution(2)}}), t)", //
        "{Piecewise({{E^(-2*t),t>=0}},1),Piecewise({{E^(-t),t>=0}},1)}");
    // the derivative of the reliability with respect to the one of the component
    check("r = ReliabilityDistribution(u && (v || w), {{u, ExponentialDistribution(1)}, {v, WeibullDistribution(2, 1)}, {w, ExponentialDistribution(3)}});"
        + "p = Map(SurvivalFunction(#, 0.5)&, {ExponentialDistribution(1), WeibullDistribution(2, 1), ExponentialDistribution(3)});"
        + "Max(Abs(BirnbaumImportance(r, 0.5) - {p[[2]]+p[[3]]-p[[2]]*p[[3]], p[[1]]*(1-p[[3]]), p[[1]]*(1-p[[2]])})) < 10^-12", //
        "True");
  }

  @Test
  public void testStructuralImportance() {
    check("StructuralImportance(ReliabilityDistribution(u && (v || w), {{u, ExponentialDistribution(1)}, {v, ExponentialDistribution(2)}, {w, ExponentialDistribution(3)}}))", //
        "{3/4,1/4,1/4}");
    // two of three
    check("StructuralImportance(FailureDistribution(BooleanCountingFunction({2, 3}, {u, v, w}), {{u, ExponentialDistribution(1)}, {v, ExponentialDistribution(2)}, {w, ExponentialDistribution(3)}}))", //
        "{1/2,1/2,1/2}");
    // a component without influence
    check("StructuralImportance(ReliabilityDistribution(u, {{u, ExponentialDistribution(1)}, {v, ExponentialDistribution(2)}}))", //
        "{1,0}");
    check("Quiet(StructuralImportance(ReliabilityDistribution(u && !v, {{u, ExponentialDistribution(1)}, {v, ExponentialDistribution(2)}})))", //
        "StructuralImportance(ReliabilityDistribution(u&&!v,{{u,ExponentialDistribution(1)},{v,ExponentialDistribution(\n2)}}))");
  }
}
