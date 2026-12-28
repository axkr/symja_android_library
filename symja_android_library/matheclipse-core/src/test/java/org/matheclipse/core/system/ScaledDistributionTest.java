package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Quantiles and distribution functions of <code>a+b*x</code> for a random variable <code>x</code>,
 * and the moments of empirical distributions.
 */
public class ScaledDistributionTest extends ExprEvaluatorTestCase {

  @Test
  public void testQuantile() {
    check("Quantile(TransformedDistribution(3*x-2,Distributed(x,ExponentialDistribution(2))),1/3)", //
        "-2+3/2*Log(3/2)");
    // a negative factor reverses the distribution function
    check("InverseCDF(TransformedDistribution(2-3*x,"
        + "Distributed(x,ExponentialDistribution(2))),1/3)", //
        "2-3/2*Log(3)");
    check("Median(TransformedDistribution(5-2*x,Distributed(x,LaplaceDistribution(a,b))))", //
        "5-2*a");
  }

  @Test
  public void testDistributionFunction() {
    check("CDF(TransformedDistribution(3*x,Distributed(x,LaplaceDistribution(1,1/2))),2)", //
        "1/(2*E^(2/3))");
    check("CDF(TransformedDistribution(1-3*x,Distributed(x,LaplaceDistribution(1,1/2))),-1)", //
        "1-1/(2*E^(2/3))");
    check("CDF(TransformedDistribution(2*x+1,Distributed(x,PoissonDistribution(2))),4)", //
        "3/E^2");
    // P(1-2*x <= -3) is P(x >= 2), which isn't 1-CDF(x,2)
    check("CDF(TransformedDistribution(1-2*x,Distributed(x,PoissonDistribution(2))),-3)", //
        "CDF(TransformedDistribution(1-2*x,Distributed(x,PoissonDistribution(2))),-3)");
  }

  @Test
  public void testMomentsOfEmpiricalDistribution() {
    check("With({v1=EmpiricalDistribution({2,3,3,8})},{Moment(v1,2),Skewness(v1),Kurtosis(v1)})", //
        "{43/2,27/11*Sqrt(2/11),274/121}");
  }
}
