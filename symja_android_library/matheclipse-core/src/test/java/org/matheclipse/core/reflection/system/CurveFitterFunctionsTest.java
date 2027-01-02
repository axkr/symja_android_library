package org.matheclipse.core.reflection.system;

import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.system.ExprEvaluatorTestCase;
import org.matheclipse.core.system.TestTags;

@Order(TestTags.LONG_RUNNING_FIRST)
public class CurveFitterFunctionsTest extends ExprEvaluatorTestCase {

  @Test
  public void testFit() {
    // Sin(2*x) is zero at every point of the data: no coefficient for it
    check("Fit({{-Pi,4}, {-Pi/2,0}, {0,1}, {Pi/2,-1}, {Pi,-4}}, {Sin(x/2), Sin(x), Sin(2*x)}, x)", //
        "-4.0*Sin(x/2)+2.32843*Sin(x)");
    // Sin(3*x) is -Sin(x) at every point of the data: the smallest coefficients for the two
    check(
        "Fit({{-Pi,4}, {-Pi/2,0}, {0,1}, {Pi/2,-1}, {Pi,-4}}, {Sin(x/2), Sin(x), Sin(2*x), Sin(3*x)}, x)//Chop", //
        "-4.0*Sin(x/2)+1.16421*Sin(x)-1.16421*Sin(3*x)");

    check("Fit({1.2214,1.49182,1.82212,2.22554,2.71828,3.32012,4.0552},{2},x)", //
        "2.40778");
    check("Fit({1.2214,1.49182,1.82212,2.22554,2.71828,3.32012,4.0552},{2,x},x)", //
        "0.542903+0.46622*x");
    check("Fit({1.2214,1.49182,1.82212,2.22554,2.71828,3.32012,4.0552},{1,x,x^2},x)", //
        "1.09428+0.0986352*x+0.0459481*x^2");

    check("Fit({2,3,5,7,11,13},3,x)", //
        "6.83333");
    check("Fit({{1,1},{2,4},{3,9},{4,16}},2,x)", //
        "7.5");
    check("Fit({1,4,9,16},2,x)", //
        "7.5");
    check("Fit({1,4,9,16},{x^2},x)", //
        "1.0*x^2");

    check("Fit({x,-3,-1/2},2147483647,ComplexInfinity)", //
        "Fit({x,-3,-1/2},2147483647,ComplexInfinity)");
    check("Fit({1->0},1,x)", //
        "Fit({1->0},1,x)");
    check("Fit({{0, 1}, {1, 0}, {3, 2}, {5, 4}}, {1,x}, x)", //
        "0.186441+0.694915*x");
    check("Fit({{0, 1}, {1, 0}, {3, 2}, {5, 4}}, 1, x)", //
        "1.75");
    check("Fit({{0, 1}, {1, 0}, {3, 2}, {5, 4}}, {1,x,x^2}, x)", //
        "0.678392-0.266332*x+0.190955*x^2");
    // five functions for four points: the fit through the points with the smallest coefficients
    // of the functions scaled to unit length at the points
    check("Fit({{0, 1}, {1, 0}, {3, 2}, {5, 4}}, {1,x,x^2,x^4,x^5}, x)", //
        "1.0-1.75183*x+0.753488*x^2+0.000755607*x^4-0.0024161*x^5");

    check("Fit({{1,1},{2,4},{3,9},{4,16}},{1,x,x^2},x) // Chop", //
        "1.0*x^2");

  }

  @Test
  public void testFitDesignMatrix() {
    // Fit({m, v}) signature: design matrix m and response vector v.
    // Returns the best fit (coefficient) vector a minimizing Norm(m.a - v) -> {-6, 6.5}
    check("Fit({{{1, 2}, {3, 4}, {5, 6}}, {7, 8, 9}})", //
        "{-6.0,6.5}");
  }

  @Test
  public void testFitWithoutAConstant() {
    // the functions of the basis and no constant: 8/5*x is the best line through the origin
    check("Fit({{0,1},{1,2},{2,3}},{x},x)", //
        "1.6*x");
    check("Fit({{1,2.1},{2,3.9},{3,6.2},{4,7.8}},{x},x)", //
        "1.99*x");
    check("Fit({{1,2.1},{2,3.9},{3,6.2},{4,7.8}},{1,x},x)", //
        "0.15+1.94*x");
    check("Fit({{1,2.1},{2,3.9},{3,6.2},{4,7.8}},{Log(x),1/x},x)", //
        "1.88752/x+5.07817*Log(x)");
    check("Fit({{1,2.1},{2,3.9},{3,6.2},{4,7.8}},{1,x,Exp(x)},x)", //
        "-0.0586909-0.00999178*E^x+2.1082*x");
  }

  @Test
  public void testFitWithDependentFunctions() {
    // x twice: 1.095 for each
    check("Fit({{1,2.1},{2,3.9},{3,6.2},{4,7.8}},{1,x,x,x^2},x)", //
        "-0.1+2.19*x-0.05*x^2");
    // three functions for two points
    check("Fit({{1,2.1},{2,3.9}},{1,x,x^2},x)", //
        "1.03714+0.694286*x+0.368571*x^2");
    // two points at the same place
    check("Fit({{1,2},{1,3}},{1,x},x)", //
        "1.25+1.25*x");
    // functions of very different size
    check("Fit({{1,3},{10,100002},{100,10000000002},{1000,1000000000000002}},{1,x^5},x)", //
        "2.03125+x^5");
    check("Fit({{0,0},{1,0},{2,0}},{1,x},x)", //
        "0");
  }

  @Test
  public void testFitWorkingPrecisionExact() {
    // WorkingPrecision->Infinity solves the linear least squares problem exactly
    check("Fit({{1,1},{2,4},{3,9},{4,16}}, {1,x,x^2}, x, WorkingPrecision->Infinity) // Chop", //
        "x^2");
  }

  @Test
  public void testFitWorkingPrecisionApfloat() {
    // WorkingPrecision->n uses n-digit Apfloat arithmetic
    // the coefficients which cancel are zeros of the accuracy the 30 digits leave; they stay in the
    // sum as its error bounds
    check("Fit({{1,1},{2,4},{3,9},{4,16}}, {1,x,x^2}, x, WorkingPrecision->30)", //
        "0.0*10^-22+0.0*10^-24*x+x^2");
  }

  @Test
  public void testFindFit() {
    check("FindFit({1.2214,1.49182,1.82212,2.22554,2.71828,3.32012,4.0552},a+b*x+c*x^2,{a,b,c},x)", //
        "{a->1.09428,b->0.0986352,c->0.0459481}");

    // https://stackoverflow.com/a/51696587/24819
    check(
        "FindFit({ {1.3,0.5}, {2.8,0.9}, {5.0,2.6}, {10.2,7.1}, {16.5,12.3}, {21.3,15.3},{ 31.8,20.4}, {52.2,24.4}}, " //
            + "d+((a-d)/ (1+(x/c)^ b)),  {{a, 1}, {b,2}, {c,20}, {d,20}}, x)", //
        "{a->0.174321,b->1.75938,c->19.69032,d->28.83068}");
    // initial guess [1.0, 1.0, 1.0] gives bad result:
    check("FindFit(Table({t, 3*Sin(3*t + 1)}, {t, -3, 3, 0.1}), a* Sin(w*t + f), {a,w,f}, t)", //
        "{a->0.599211,w->1.51494,f->3.80421}");
    // initial guess [2.0, 1.0, 1.0] gives better result:
    check(
        "FindFit(Table({t, 3*Sin(3*t + 1)}, {t, -3, 3, 0.1}), a* Sin(w*t + f), {{a, 2}, {w,1}, {f,1}}, t)", //
        "{a->3.0,w->3.0,f->1.0}");
    // initial guess [2.0, 1.0, 1.0] with 1.0 by default:
    check(
        "FindFit(Table({t, 3*Sin(3*t + 1)}, {t, -3, 3, 0.1}), a* Sin(w*t + f), {{a, 2}, w, f}, t)", //
        "{a->3.0,w->3.0,f->1.0}");

    check("FindFit({{1,1},{2,4},{3,9},{4,16}}, " //
        + "a+b*x+c*x^2, {a, b, c}, x)", //
        "{a->-6.10623*10^-16,b->7.21645*10^-16,c->1.0}");
    check("FindFit({{15.2,8.9},{31.1,9.9},{38.6,10.3},{52.2,10.7},{75.4,11.4}}, " //
        + "a*Log(b*x), {a, b}, x)", //
        "{a->1.54503,b->20.28258}");
    check("FindFit(Table(Prime(x), {x, 20}), a*x*Log(b + c*x), {a, b, c}, x)", //
        "{a->1.42076,b->1.65558,c->0.534644}");
    check("FindFit({{1.0, 12.}, {1.9, 10.}, {2.6, 8.2}, {3.4, 6.9}, {5.0, 5.9}}, " //
        + "a*Exp(-k*t), {a, k}, t)", //
        "{a->14.38886,k->0.198208}");

    // initial guess [0, 0, 0] doesn't work; the held arguments stay as they were written
    check("FindFit(Table(Prime(x), {x, 20}), a*x*Log(b + c*x), {{a,0},{b,0},{c,0}}, x)", //
        "FindFit(Table(Prime(x),{x,20}),a*x*Log(b+c*x),{{a,0},{b,0},{c,0}},x)");
  }

  @Test
  public void testFindFitSE89247() {
    // Gauss Fit to List of 2D Points
    // https://mathematica.stackexchange.com/a/89247/21734
    check("data = {{0.05, 15}, {0.15, 51}, {0.25, 64}, {0.35, 107}, {0.45, 113}, {0.55, 162}, " //
        + "{0.65, 163}, {0.75, 167}, {0.85, 182}, {0.95, 187}, {1.05, 165}, {1.15, 168}, " //
        + "{1.25, 151}, {1.35, 143}, {1.45, 121}, {1.55, 130}, {1.65, 109}, {1.75, 91}, " //
        + "{1.85, 91}, {1.95, 63}, {2.05, 48}, {2.15, 34}, {2.25, 29}, {2.35, 24}, {2.45, 14}, " //
        + "{2.55, 11}, {2.65, 6}, {2.75, 6}, {2.85, 9}, {2.95, 4}, {3.05, 4}, {3.15, 2}, {3.25, 0}, " //
        + "{3.35, 1}, {3.45, 5}, {3.55, 3}, {3.65, 2}, {3.75, 1}, {3.85, 2}, {3.95, 1}, {4.05, 0}, {4.15, 0}};", //
        "");
    check("model(x_) = ampl*Evaluate(PDF(NormalDistribution(x0, sigma), x));", //
        "");
    check("fit = FindFit(data, model(x), {ampl, x0, sigma}, x)", //
        "{ampl->274.7648,x0->1.02404,sigma->0.614853}");

  }

  /**
   * The goodness of fit of a linear model: R-squared is taken about the mean of the data, and the
   * adjusted value scales by (n-1)/(n-p).
   */
  @Test
  public void testLinearModelFit() {
    check("lm=LinearModelFit({{1,2.1},{2,3.9},{3,6.2},{4,7.8}}, x, x)", //
        "FittedModel[0.15+1.94*x]");
    checkNumeric("lm(\"RSquared\")", //
        "0.9956613756613757");
    checkNumeric("lm(\"AdjustedRSquared\")", //
        "0.9934920634920635");
    check("lm(\"PredictedResponse\")", //
        "{2.09,4.03,5.97,7.91}");
    check("lm(\"FitResiduals\")", //
        "{0.01,-0.13,0.23,-0.11}");
    // a model is its best fit function when evaluated at a point
    check("lm(2.5)", //
        "5.0");
    // the design-matrix form has its intercept as a column, and is centered just the same
    check("lm3=LinearModelFit({{{1,1},{1,2},{1,3},{1,4}},{2.1,3.9,6.2,7.8}})", //
        "FittedModel[0.15*#1+1.94*#2]");
    checkNumeric("lm3(\"RSquared\")", //
        "0.9956613756613757");
    check("lm3(1, 2.5)", //
        "5.0");
  }

  /** A fit through the origin has no mean to measure against, and is taken about zero. */
  @Test
  public void testLinearModelFitIncludeConstantBasis() {
    check(
        "lm0=LinearModelFit({{1,2.1},{2,3.9},{3,6.2},{4,7.8}}, x, x, IncludeConstantBasis->False)", //
        "FittedModel[1.99*x]");
    check("lm0(\"RSquared\")", //
        "0.999184");
  }

  /** An unknown property is reported with the nearest one there is, and left unevaluated. */
  @Test
  public void testFittedModelUnknownProperty() {
    check("lm=LinearModelFit({{1,2.1},{2,3.9},{3,6.2},{4,7.8}}, x, x)", //
        "FittedModel[0.15+1.94*x]");
    check("lm(\"Function\")", //
        "0.15+1.94*#1&");
    // in a list of properties as well
    check("lm({\"Function\",\"BestFit\"})", //
        "{0.15+1.94*#1&,0.15+1.94*x}");
    check("lm(\"BadProperty\")", //
        "FittedModel[0.15+1.94*x][BadProperty]");
    check("lm(\"Properties\")", //
        "{AdjustedRSquared,ANOVATable,ANOVATableDegreesOfFreedom,ANOVATableEntries,"
            + "ANOVATableFStatistics,ANOVATableMeanSquares,ANOVATablePValues,ANOVATableSumsOfSquares,"
            + "BasisFunctions,BestFit,BestFitParameters,CookDistances,CovarianceMatrix,DesignMatrix,"
            + "EstimatedVariance,FitResiduals,Function,HatDiagonal,IndependentVariables,MeanPredictionBands,"
            + "ParameterConfidenceIntervals,ParameterConfidenceRegion,ParameterErrors,"
            + "ParameterPValues,ParameterTStatistics,ParameterTable,ParameterTableEntries,"
            + "PredictedResponse,Response,RSquared,SinglePredictionBands}");
  }

  /**
   * NonlinearModelFit. R-squared is taken about the mean as for a linear fit, but the adjusted
   * value scales by n/(n-p) - 0.99132 here, where the linear convention would give 0.99349.
   */
  @Test
  public void testNonlinearModelFit() {
    check("nlm=NonlinearModelFit({{1,2.1},{2,3.9},{3,6.2},{4,7.8}}, a*x+b, {a,b}, x)", //
        "FittedModel[0.15+1.94*x]");
    checkNumeric("nlm(\"RSquared\")", //
        "0.9956613756613757");
    checkNumeric("nlm(\"AdjustedRSquared\")", //
        "0.9913227513227514");
    check("nlm(\"FitResiduals\")", //
        "{0.01,-0.13,0.23,-0.11}");
    check("nlm(\"PredictedResponse\")", //
        "{2.09,4.03,5.97,7.91}");
    check("nlm(\"BestFit\")", //
        "0.15+1.94*x");
    // rules, where a linear fit lists bare coefficients
    check("nlm(\"BestFitParameters\")", //
        "{a->1.94,b->0.15}");
    check("nlm(2.5)", //
        "5.0");
    check("nlm(\"Properties\")", //
        "{AdjustedRSquared,ANOVATable,ANOVATableDegreesOfFreedom,ANOVATableEntries,ANOVATableMeanSquares,ANOVATableSumsOfSquares,BestFit,BestFitParameters,CovarianceMatrix,EstimatedVariance,FitResiduals,Function,MeanPredictionBands,ParameterConfidenceIntervals,ParameterConfidenceRegion,ParameterErrors,ParameterPValues,ParameterTStatistics,ParameterTable,ParameterTableEntries,PredictedResponse,RSquared,SinglePredictionBands}");
    // an exact fit
    check("nlm2=NonlinearModelFit({{1,2},{2,5},{3,10}}, a*x^2+b, {a,b}, x)", //
        "FittedModel[1.0+x^2]");
    check("{nlm2(\"RSquared\"), nlm2(\"AdjustedRSquared\")}", //
        "{1.0,1.0}");
    // a model that is not a list of numbers, or has no variable, is left alone
    check("NonlinearModelFit(foo, a*x+b, {a,b}, x)", //
        "NonlinearModelFit(foo,b+a*x,{a,b},x)");
  }

  /**
   * A best fit which holds a pure function of its own is a function of the variables as named
   * parameters: slots in their place would be captured by the inner function.
   */
  @Test
  public void testFittedModelFunctionWithInnerPureFunction() {
    check("qq(f_,u_?NumericQ):=f(u);" //
        + "lmq=LinearModelFit({{1,1.25},{2,4.0},{3,8.75}}, {qq(#^2&,x)}, x);" //
        + "lmq(\"Function\")", //
        "Function({x},0.285714+0.938776*qq(#1^2&,x))");
    check("Apply(lmq(\"Function\"),{2})-lmq(2)", //
        "0.0");
  }

  /** The rows {u, v, z} of a model with two independent variables. */
  @Test
  public void testNonlinearModelFitTwoVariables() {
    check("nm2=NonlinearModelFit({{0,1,1.2},{1,0,2.9},{1,1,4.1},{2,1,7.2},{0,2,1.9}}, c*u+d*v, {c,d}, {u,v});" //
        + "Round(10^6*({c,d}/.nm2(\"BestFitParameters\")))", //
        "{3057576,1018182}");
    // the model at the point u=3, v=2
    check("Round(10^6*nm2(3,2))", //
        "11209091");
    check("Round(10^6*nm2(\"ParameterErrors\"))", //
        "{75919,70287}");
    check("Round(10^6*nm2(\"RSquared\"))", //
        "996337");
    check("Round(10^6*nm2(\"FitResiduals\"))", //
        "{181818,-157576,24242,66667,-136364}");
    // one argument where the model takes two
    // the best fit as a pure function of the variables in their order
    check("nm2(\"Function\")", //
        "3.05758*#1+1.01818*#2&");
    check("Apply(nm2(\"Function\"),{3,2})-nm2(3,2)", //
        "0.0");
    check("nm2(1)", //
        "FittedModel[3.05758*u+1.01818*v][1]");
  }

  /**
   * A model <code>{form, cons}</code>: the parameters keep their bounds and the other
   * inequalities, an equation or a condition on something else is not supported.
   */
  @Test
  public void testFindFitWithConstraints() {
    check("FindFit({{0.5, 1.3}, {1.5, 2.2}, {2.5, 3.6}, {3.5, 4.4}}, c*u + d, {c, d}, u)", //
        "{c->1.07,d->0.735}");
    // the bound d >= 1 is reached: c is fitted with d == 1
    check("FindFit({{0.5, 1.3}, {1.5, 2.2}, {2.5, 3.6}, {3.5, 4.4}}, {c*u + d, d >= 1.0}, "
        + "{c, d}, u)", //
        "{c->0.969048,d->1.0}");
    check("FindFit({{0.5, 1.3}, {1.5, 2.2}, {2.5, 3.6}, {3.5, 4.4}}, "
        + "{c*u + d, 1.2 <= d <= 2 && c > 0}, {c, d}, u)", //
        "{c->0.892857,d->1.2}");
    // the minimum on the line c + d == 1.5
    check("FindFit({{0.5, 1.3}, {1.5, 2.2}, {2.5, 3.6}, {3.5, 4.4}}, {c*u + d, c + d <= 1.5}, "
        + "{c, d}, u)", //
        "{c->1.20556,d->0.294444}");
    check("FindFit({{0.5, 1.3}, {1.5, 2.2}, {2.5, 3.6}, {3.5, 4.4}}, {c*u + d, c + d == 1.5}, "
        + "{c, d}, u)", //
        "{c->1.20556,d->0.294444}");
    // an equation eliminates a parameter
    check("FindFit({{1, 2.2}, {2, 4.1}, {3, 5.9}, {4, 8.3}}, {a*t + b, a == 20*b}, {a, b}, t)", //
        "{a->2.00984,b->0.100492}");
    check("FindFit({{0.5, 1.3}, {1.5, 2.2}, {2.5, 3.6}, {3.5, 4.4}}, {c*u + d, e < 1}, {c, d}, u)", //
        "FindFit({{0.5,1.3},{1.5,2.2},{2.5,3.6},{3.5,4.4}},{c*u+d,e<1},{c,d},u)");
  }

  /**
   * A power u^n of points 0 < u < 1, which the fit drives to a large exponent where its column of
   * the Jacobian vanishes, stays finite and without messages; with constraints too.
   */
  @Test
  public void testNonlinearModelFitWithConstraints() {
    check("nm = NonlinearModelFit({{0.1, 1.9}, {0.25, 3.1}, {0.4, 4.0}, {0.6, 4.9}}, "
        + "k*(u^m + u^n), {{k, 5.0}, {m, 0.3}, {n, 3.0}}, u);"
        + "{Round(10^3*({k, m} /. nm(\"BestFitParameters\"))), n > 20 /. nm(\"BestFitParameters\"),"
        + " $MessageList}", //
        "{{6437,527},True,{}}");
    check("nm = NonlinearModelFit({{0.1, 1.9}, {0.25, 3.1}, {0.4, 4.0}, {0.6, 4.9}}, "
        + "{k*(u^m + u^n), m <= 0.5}, {{k, 5.0}, {m, 0.3}, {n, 3.0}}, u);"
        + "{Round(10^3*({k, m, n} /. nm(\"BestFitParameters\"))), $MessageList}", //
        "{{6236,500,8727},{}}");
    check("nm = NonlinearModelFit({{0.1, 1.9}, {0.25, 3.1}, {0.4, 4.0}}, {k*(u^m + u^n), m < 1}, "
        + "{{k, 5.0}, {m, 0.5}, {n, 3.0}}, u);"
        + "{Round(10^3*({k, m, n} /. nm(\"BestFitParameters\"))), Round(10^5*nm(\"RSquared\"))}", //
        "{{6498,534,6514},100000}");
  }

  /**
   * <code>Method</code> picks the iteration: Levenberg-Marquardt by default, the methods of
   * <code>FindMinimum</code> on the sum of the squared residuals otherwise.
   */
  @Test
  public void testFindFitMethod() {
    check("data = Table({t, 4*Exp(-3/10*t)}, {t, 0, 9});"
        + "Table(Round(10^4*({p, q} /. FindFit(data, p*Exp(-q*t), {{p, 3}, {q, 1/5}}, t,"
        + " Method -> m))), {m, {Automatic, \"LevenbergMarquardt\", \"Newton\", \"QuasiNewton\","
        + " \"ConjugateGradient\", \"Gradient\"}})", //
        "{{40000,3000},{40000,3000},{40000,3000},{40000,3000},{40000,3000},{40000,3000}}");
    check("FindFit({1, 2, 4}, p*Exp(q*t), {p, q}, t, Method -> \"NoSuchMethod\")", //
        "FindFit({1,2,4},p*E^(q*t),{p,q},t,Method->NoSuchMethod)");
    // a method with suboptions
    check("data = Table({t, 4*Exp(-3/10*t)}, {t, 0, 9});"
        + "Round(10^4*({p, q} /. FindFit(data, p*Exp(-q*t), {{p, 3}, {q, 1/5}}, t,"
        + " Method -> {\"LevenbergMarquardt\"})))", //
        "{40000,3000}");
  }

  /** The steps of a fit with constraints are monitored too. */
  @Test
  public void testFindFitStepMonitorWithConstraints() {
    check("data = Table({t, 4*Exp(-3/10*t)}, {t, 0, 9});"
        + "r = Reap(FindFit(data, {p*Exp(-q*t), p > 1}, {{p, 3}, {q, 1/5}}, t,"
        + " StepMonitor :> Sow(p)));"
        + "{Length(r[[2, 1]]) > 1, Round(10^3*({p, q} /. r[[1]]))}", //
        "{True,{4000,300}}");
  }

  /**
   * <code>StepMonitor</code> is evaluated with the parameters set to every step, also when it only
   * names them through another symbol; <code>MaxIterations</code> ends the iteration with the
   * message <code>cvmit</code> and the point it reached.
   */
  @Test
  public void testFindFitStepMonitorMaxIterations() {
    check("data = Table({t, 4*Exp(-3/10*t)}, {t, 0, 9}); vars = {p, q};"
        + "Table(Module({r = Reap(FindFit(data, p*Exp(-q*t), {{p, 3}, {q, 1/5}}, t, Method -> m,"
        + " StepMonitor :> Sow(vars)))}, {Length(r[[2, 1]]) > 1, MatrixQ(r[[2, 1]], NumberQ),"
        + " Round(10^3*Last(r[[2, 1]]))}), {m, {Automatic, \"Newton\"}})", //
        "{{True,True,{4000,300}},{True,True,{4000,300}}}");
    check("data = Table({t, 4*Exp(-3/10*t)}, {t, 0, 9});"
        + "{Length(Reap(FindFit(data, p*Exp(-q*t), {{p, 3}, {q, 1/5}}, t, MaxIterations -> 2,"
        + " StepMonitor :> Sow(p)))[[2, 1]]), Check(FindFit(data, p*Exp(-q*t), {{p, 3}, {q, 1/5}},"
        + " t, MaxIterations -> 2), cvmit, FindFit::cvmit)}", //
        "{2,cvmit}");
    check("Length(Last(Last(Reap(FindFit({1, 5, 10, 17}, a*x^b+1, {a, b}, x,"
        + " StepMonitor :> Sow(a)))))) > 1", //
        "True");
    // no positive number of iterations
    check("FindFit({1, 2, 4}, p*Exp(q*t), {p, q}, t, MaxIterations -> 0)", //
        "FindFit({1,2,4},p*E^(q*t),{p,q},t,MaxIterations->0)");
    // Fit has no such options
    check("Options(Fit)", //
        "{WorkingPrecision->Automatic}");
  }

  /**
   * A model given as a one element list, which is only defined for a numeric parameter: its
   * derivative by the parameter is a central difference.
   */
  @Test
  public void testNonlinearModelFitNumericModel() {
    check("hh(c_?NumericQ,u_,v_):=c*u*v+v;" //
        + "nm3=NonlinearModelFit({{0,1,1.2},{1,0,0.1},{1,1,4.1},{2,1,7.2},{1,2,9.5}}, {hh(c,u,v)}, {{c,2}}, {u,v});" //
        + "Round(10^6*({c/.nm3(\"BestFitParameters\"), nm3(1,3)}))", //
        "{3388889,13166667}");
    check("Round(10^6*nm3(\"ParameterErrors\"))", //
        "{165738}");
  }
}
