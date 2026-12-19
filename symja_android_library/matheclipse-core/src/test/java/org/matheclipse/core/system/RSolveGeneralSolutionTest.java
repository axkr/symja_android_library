package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** General solutions of linear recurrences have as many free constants as their order. */
public class RSolveGeneralSolutionTest extends ExprEvaluatorTestCase {

  @Test
  public void testFirstOrderProductLowerLimit() {
    // the values: the particular solution 2 and the homogeneous part 2*C(1)/(n*(n-1))
    check("Table(Evaluate(b(n)/.First(RSolve(n*b(n)==(n-2)*b(n-1)+4,b(n),n))),{n,3,5})", //
        "{2+C(1)/3,2+C(1)/6,2+C(1)/10}");
  }

  @Test
  public void testSecondOrderInitialConditionsExact() {
    // the solution has no free constant left after the initial conditions
    check("RSolve({a(n+2)==9*a(n)+n^2,a(0)==0,a(1)==-5},a(n),n)", //
        "{{a(n)->1/64*(-5+53*(-3)^n-16*3^(1+n)-4*n-8*n^2)}}");
  }

  @Test
  public void testSecondOrderTiedConstants() {
    check("RSolve((n+2)*a(n+2)-(2*n+5)*a(n+1)+(n+3)*a(n)==0,a(n),n)", //
        "{{a(n)->C(1)-2/3*C(2)+1/2*n*C(2)+1/6*n^2*C(2)}}");
  }

  @Test
  public void testSecondOrderInitialConditions() {
    // the constants of the general solution solved from the initial values: a closed form with
    // the values of the recurrence
    check("With({s=a(n)/.First(RSolve({a(n+2)==9*a(n)+n^2,a(0)==0,a(1)==-5},a(n),n))},"
        + "{FreeQ(s,Sum),Table(s,{n,0,5})})", //
        "{True,{0,-5,0,-44,4,-387}}");
    check("With({s=a(n)/.First(RSolve({a(n+2)==4*a(n)+3^n,a(0)==-3,a(1)==-4},a(n),n))},"
        + "{FreeQ(s,Sum),Table(s,{n,0,5})})", //
        "{True,{-3,-4,-11,-13,-35,-25}}");
    // 3^n solves the homogeneous recurrence: the particular solution is n*3^n/15
    check("With({s=a(n)/.First(RSolve({a(n+2)==a(n+1)+6*a(n)+3^n,a(0)==0,a(1)==-5},a(n),n))},"
        + "{FreeQ(s,Sum),Table(s,{n,0,5})})", //
        "{True,{0,-5,-4,-31,-46,-205}}");
  }
}
