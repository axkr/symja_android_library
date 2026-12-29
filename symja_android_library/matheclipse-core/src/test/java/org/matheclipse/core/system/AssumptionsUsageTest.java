package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** The facts which <code>Assumptions</code> records, and the functions which use them. */
public class AssumptionsUsageTest extends ExprEvaluatorTestCase {

  /** Each branch of <code>Or</code> is an assumption of its own, a fact has to hold in all. */
  @Test
  public void testAlternatives() {
    check("Refine(x>0,x>1||x>3)", //
        "True");
    check("Refine(x>1,x>1||x<-3)", //
        "x>1");
    check("Refine(Abs(x),x>1||x>3)", //
        "x");
    check("Refine(Abs(x),x>1||x<-3)", //
        "Abs(x)");
    check("Refine(Sqrt(x^2),x>=0||x>5)", //
        "x");
  }

  /** A domain implies the wider ones and the bounds of its numbers. */
  @Test
  public void testDomains() {
    check("Refine(Element(p,Rationals),Element(p,PositiveIntegers))", //
        "True");
    check("Refine(p>0,Element(p,PositiveIntegers))", //
        "True");
    check("Refine(p>=1,Element(p,PositiveIntegers))", //
        "True");
    check("Refine(Element(p,Reals),Element(p,Primes))", //
        "True");
    check("Refine(Element(p,Algebraics),Element(p,Rationals))", //
        "True");
  }

  /** Chained and transitive inequalities. */
  @Test
  public void testChains() {
    check("Refine(a<d,a<b<c<d)", //
        "True");
    check("Refine(a>d,a>b&&b>c&&c>d)", //
        "True");
    check("Refine(b>2,b>a&&a>2)", //
        "True");
    check("Refine(Abs(b),b>a&&a>2)", //
        "b");
  }

  /** The variables of an inequality are real, an equation with a number gives a value. */
  @Test
  public void testRealVariablesAndValues() {
    check("Refine(x>=1,x>0&&Element(x,Integers))", //
        "True");
    check("Refine(Element(x,Reals),x>3)", //
        "True");
    check("Refine(Re(x),x^2<1)", //
        "x");
    // x isn't real here, so x^4 isn't x^2 times a square
    check("Refine(x^4>0,x^2==-1)", //
        "x^4>0");
    check("Refine(x^2,x==I)", //
        "-1");
    check("Refine(Abs(x),x==I)", //
        "1");
  }

  /** A part which can't be used, or a contradiction, doesn't spoil the other ones. */
  @Test
  public void testUnusableAndSignAssumptions() {
    check("Refine(Sin(n*Pi),Element(n,Integers)&&foo(n))", //
        "0");
    check("Refine(Abs(x),Positive(x))", //
        "x");
    check("Refine(Abs(x),NonPositive(x))", //
        "-x");
    check("Refine(Abs(x),x>1&&x<0)", //
        "Abs(x)");
  }

  /** The root of a real number isn't real, and roots aren't split and joined forever. */
  @Test
  public void testRoots() {
    check("Conjugate(Sqrt(n))", //
        "Conjugate(Sqrt(n))");
    check("Refine(Conjugate(Sqrt(n)),n<0)", //
        "-I*Sqrt(-n)");
    check("Refine(Conjugate(Sqrt(n)),Element(n,Reals))", //
        "Conjugate(Sqrt(n))");
    check("Refine(Conjugate(Sqrt(n)),n>=0)", //
        "Sqrt(n)");
    check("Refine(Sqrt(n*x),x>0)", //
        "Sqrt(n)*Sqrt(x)");
    check("Refine(Abs(Sqrt(n*x)),x>0)", //
        "Sqrt(x*Abs(n))");
    check("Refine(Sqrt(n*x),n==0)", //
        "0");
    check("Refine(Arg(Abs(Arg(x))),x<=Pi)", //
        "Arg(Arg(x))");
    check("Refine(Mod(Min(x^2,1),2),x>0)", //
        "Mod(Min(1,x^2),2)");
    check("Refine(1/a>=0,a>0)", //
        "True");
    check("Refine((b/a)^(v/2),a>0&&b>0)", //
        "(b/a)^(v/2)");
  }

  /** Deltas of arguments which are known to be equal or different. */
  @Test
  public void testDeltas() {
    check("Refine(KroneckerDelta(a,b),a!=b)", //
        "0");
    check("Refine(KroneckerDelta(a,b),a==b)", //
        "1");
    check("Refine(DiracDelta(x),x!=0&&Element(x,Reals))", //
        "0");
  }

  /** Results found under assumptions aren't reused without them. */
  @Test
  public void testGlobalAssumptions() {
    check("Assuming(x>0,Refine(Abs(x),True))", //
        "x");
    check("Assuming(x>0,Refine(Sqrt(x^2*y^2),y>0))", //
        "x*y");
    check("$Assumptions=x>0;r=Simplify(Sqrt(x^2));$Assumptions=True;{r,Simplify(Sqrt(x^2))}", //
        "{x,Sqrt(x^2)}");
    check("$Assumptions=x>0;r=FullSimplify(Sqrt(x^2));$Assumptions=True;"
        + "{r,FullSimplify(Sqrt(x^2))}", //
        "{x,Sqrt(x^2)}");
    check("$Assumptions=x>0&&y>0;r=FunctionExpand(Log(x*y));$Assumptions=True;"
        + "{r,FunctionExpand(Log(x*y))}", //
        "{Log(x)+Log(y),Log(x*y)}");
    check("{Assuming(x>0,Simplify(Sqrt(x^2))),Assuming(x<0,Simplify(Sqrt(x^2))),"
        + "Simplify(Sqrt(x^2))}", //
        "{x,-x,Sqrt(x^2)}");
  }

  /** Solutions which contradict the option are dropped; the domain keeps the assumptions. */
  @Test
  public void testSolve() {
    check("Solve(x^2==9,x,Assumptions->x>0)", //
        "{{x->3}}");
    check("Solve(x^2==9,x,Assumptions->x>5)", //
        "{}");
    check("Solve(x^2-7*x+10==0,x,Assumptions->x>3)", //
        "{{x->5}}");
    check("Solve({x^2+y^2==10,x+y==4},{x,y},Assumptions->x>y)", //
        "{{x->3,y->1}}");
    check("Assuming(a>0,Solve(x^2==a,x,Reals))", //
        "{{x->-Sqrt(a)},{x->Sqrt(a)}}");
    check("Assuming(a>0,Solve(x^2==-a,x,Reals))", //
        "{}");
  }

  /** An assumption about an outer variable isn't one about the integration variable. */
  @Test
  public void testIntegrateAndLimit() {
    check("Assuming(x>0,Integrate(Abs(x),{x,-1,1}))", //
        "1");
    check("Assuming(x>0&&a>0,Integrate(Exp(-a*x),{x,0,Infinity}))", //
        "1/a");
    check("Refine(Integrate(Abs(x),{x,-1,1}),x>0)", //
        "1");
    check("Assuming(a>0,Integrate(Exp(-a*b*x),{x,0,Infinity},Assumptions->b>0))", //
        "1/(a*b)");
    check("Assuming(a>0,Limit(a*b*x,x->Infinity,Assumptions->b>0))", //
        "Infinity*a");
  }

  /** <code>PiecewiseExpand</code> and <code>PowerExpand</code> under assumptions. */
  @Test
  public void testExpand() {
    check("PiecewiseExpand(Abs(x),Assumptions->x<0)", //
        "-x");
    check("Assuming(x>0,PiecewiseExpand(Abs(x)))", //
        "x");
    check("PiecewiseExpand(Abs(x)+Abs(y),x<0,Assumptions->y>0)", //
        "-x+y");
    check("PowerExpand(Sqrt(x*y))", //
        "Sqrt(x)*Sqrt(y)");
    check("PowerExpand(Sqrt(x*y),Assumptions->x<0&&y<0)", //
        "Sqrt(x*y)");
    check("PowerExpand(Sqrt(x^2),Assumptions->x<0)", //
        "-x");
    check("PowerExpand(Log(x^3),Assumptions->x>0)", //
        "3*Log(x)");
  }

  /** Steps and impulses at a position whose sign is assumed. */
  @Test
  public void testTransforms() {
    check("LaplaceTransform(HeavisideTheta(t-a),t,s)", //
        "1/(E^(s*Max(0,a))*s)");
    check("LaplaceTransform(HeavisideTheta(t-a),t,s,Assumptions->a>0)", //
        "1/(E^(a*s)*s)");
    check("LaplaceTransform(HeavisideTheta(t-a),t,s,Assumptions->a<0)", //
        "1/s");
    check("Assuming(a>0,LaplaceTransform(DiracDelta(t-a),t,s))", //
        "E^(-a*s)");
    check("LaplaceTransform(UnitStep(c*t),t,s,Assumptions->c<0)", //
        "0");
  }

  /** The option in functions which refine their result. */
  @Test
  public void testOtherOptions() {
    check("Asymptotic(Sqrt(x^2+a^2),x->0,Assumptions->a>0)", //
        "a");
    check("GeneratingFunction(Abs(a)^n,n,x,Assumptions->a>0)", //
        "1/(1-a*x)");
    check("Expectation(Abs(a)*x,Distributed(x,NormalDistribution(m,s)),Assumptions->a>0)", //
        "a*m");
    check("Assuming(x>0,Expectation(Abs(x),Distributed(x,NormalDistribution(0,1))))", //
        "Sqrt(2/Pi)");
    check("PossibleZeroQ(Sqrt(x^2)-x,Assumptions->x>0)", //
        "True");
  }

  /** The option replaces the assumptions of an enclosing <code>Assuming</code>. */
  @Test
  public void testOptionReplacesAssuming() {
    check("Assuming(t>0,Solve(t^2==16,t))", //
        "{{t->4}}");
    check("Assuming(t>0,Solve(t^2==16,t,Assumptions->t<2))", //
        "{{t->-4}}");
    check("Assuming(a>0,Limit(a*b*x^2,x->Infinity,Assumptions->b>0))", //
        "Infinity*a");
    check("Assuming(a>0&&b>0,Limit(a*b*x^2,x->Infinity))", //
        "Infinity");
    check("Refine(Infinity*a*b*c,b<0&&c>0)", //
        "(-Infinity)*a");
    // in an integral the option adds to them
    check("Assuming(a>0,Integrate(E^(-2*a*b*x),{x,0,Infinity},Assumptions->b>0))", //
        "1/(2*a*b)");
  }

  /** Assumptions which are wrong near the limit point are about another variable. */
  @Test
  public void testLimitVariableIsAssumedElsewhere() {
    check("Assuming(x>0,Limit(Abs(x)/x,x->-Infinity))", //
        "-1");
    check("Assuming(x>3,Limit(Abs(x)/x,x->-2))", //
        "-1");
    check("Limit(Sqrt(x^2)/x,x->0,Assumptions->x>0)", //
        "1");
    check("Limit(Sin(n*Pi),n->Infinity,Assumptions->Element(n,Integers))", //
        "0");
  }

  /** Integers and numbers which an inequality excludes. */
  @Test
  public void testExcludedBounds() {
    check("Refine(n>1,Element(n,PositiveIntegers)&&n!=1)", //
        "True");
    check("Refine(n>=4,Element(n,Integers)&&n>1&&n!=2&&n!=3)", //
        "True");
    check("Refine(n>=5,Element(n,Integers)&&n>1&&n!=2&&n!=3)", //
        "n>=5");
    check("Refine(x>1,x>=1&&x!=1)", //
        "True");
    check("Refine(x>=2,x>=1&&x!=1)", //
        "x>=2");
    check("{PrimeQ(-5),Element(-5,Primes),Element(5,Primes)}", //
        "{True,False,True}");
  }

  /** The condition for the convergence of a sum contradicts the assumptions. */
  @Test
  public void testDivergentSum() {
    check("Sum(q^n,{n,1,Infinity},Assumptions->q>2)", //
        "Sum(q^n,{n,1,Infinity},Assumptions->q>2)");
    check("Sum(q^n,{n,1,Infinity},Assumptions->0<q<1)", //
        "-q/(-1+q)");
    check("Sum(3/n^p,{n,1,Infinity},Assumptions->p<1/2)", //
        "Sum(3/n^p,{n,1,Infinity},Assumptions->p<1/2)");
    check("Sum(1/n^p,{n,1,Infinity},Assumptions->p>2)", //
        "Zeta(p)");
  }

  /** The integrand is an even function of a parameter which may have both signs. */
  @Test
  public void testIntegralForBothSigns() {
    check("Integrate(1/(x^2+4*a^2),{x,-Infinity,Infinity},Assumptions->a!=0&&Element(a,Reals))", //
        "Pi/(2*Abs(a))");
    check("Integrate(1/(x^2+a^2)^2,{x,-Infinity,Infinity},Assumptions->a>0||a<0)", //
        "Pi/(2*Abs(a)^3)");
    check("Integrate(a/(x^2+a^2),{x,-Infinity,Infinity},Assumptions->a!=0&&Element(a,Reals))", //
        "Pi*Sign(a)");
    // not symmetric: there is a value for a>0 only
    check("Integrate(E^(-a*x),{x,0,Infinity},Assumptions->a!=0&&Element(a,Reals))", //
        "ConditionalExpression(1/a,a>0)");
  }

  /** What the assumptions decide comes before the expansion. */
  @Test
  public void testPowerExpandOfRealVariable() {
    check("PowerExpand(Sqrt(4*x^2),Assumptions->Element(x,Reals))", //
        "2*Abs(x)");
    check("PowerExpand(Sqrt(x*y),Assumptions->x<0&&y<0)", //
        "Sqrt(x*y)");
  }

  /** Messages for assumptions which can't be used. */
  @Test
  public void testUnusableAssumptions() {
    check("Check(Refine(Abs(x),x>1&&x<0),failed,Refine::cas)", //
        "failed");
    check("Check(Refine(Abs(x),False),failed,Refine::fas)", //
        "failed");
    check("Check(Assuming(False,Refine(Abs(x))),failed,$Assumptions::fas)", //
        "failed");
    check("Refine(Abs(x),False)", //
        "Abs(x)");
    check("Check(AsymptoticSolve(y^2==x,y,{x,0,2},Assumptions->y>0),failed,AsymptoticSolve::avars)", //
        "failed");
    check("AsymptoticSolve(y^2==x,y,{x,0,2},Assumptions->y>0)", //
        "{{y->-Sqrt(x)},{y->Sqrt(x)}}");
  }

  @Test
  public void testRefineBoundsByAbs() {
    check("Refine(Re(b) < c, c > Abs(b))", //
        "True");
    check("Refine(Abs(Im(b)) < c, c > Abs(b))", //
        "True");
    check("Refine(Re(b) >= c, c > Abs(b))", //
        "False");
    check("Refine(c > 0, c > Abs(b))", //
        "True");
    check("Refine(Re(b) + Im(b) < c, c > 2*Abs(b))", //
        "True");
    check("Refine(Re(b) + Im(b) < c, c > Abs(b))", //
        "Im(b)+Re(b)<c");
    check("Refine(Re(b) > 0, Abs(b) > 2)", //
        "Re(b)>0");
    check("Refine(c + Re(d) > 0, c > Abs(b))", //
        "c+Re(d)>0");
  }
}
