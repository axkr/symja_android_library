package org.matheclipse.core.reflection.system;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.system.ExprEvaluatorTestCase;
import org.matheclipse.core.system.TestTags;

/** Tests for DSolve */
public class DSolveTest extends ExprEvaluatorTestCase {

  @Test
  public void testListValuedEquation() {
    // an equation between two lists holds componentwise
    check("DSolve({{p'(s), q'(s)} == {-q(s), p(s)}}, {p(s), q(s)}, s)", //
        "{{p(s)->C(1)*Cos(s)-C(2)*Sin(s),q(s)->C(2)*Cos(s)+C(1)*Sin(s)}}");
  }

  /**
   * A damped oscillation has the first constant at the sine, whatever the leading coefficient;
   * without damping, or for the characteristic roots (1 +- I*Sqrt(3))/2, at the cosine.
   */
  @Test
  public void testDSolveDampedOscillationConstants() {
    check("DSolve(w''(s) + 6*w'(s) + 25*w(s) == 0, w(s), s)", //
        "{{w(s)->(C(2)*Cos(4*s))/E^(3*s)+(C(1)*Sin(4*s))/E^(3*s)}}");
    check("DSolve(w''(s) - 2*w'(s) + 10*w(s) == 7, w(s), s)", //
        "{{w(s)->7/10+E^s*C(2)*Cos(3*s)+E^s*C(1)*Sin(3*s)}}");
    check("DSolve(4*w''(s) + 24*w'(s) + 100*w(s) == 0, w(s), s)", //
        "{{w(s)->(C(2)*Cos(4*s))/E^(3*s)+(C(1)*Sin(4*s))/E^(3*s)}}");
    check("DSolve(w''(s) + 16*w(s) == 0, w(s), s)", //
        "{{w(s)->C(1)*Cos(4*s)+C(2)*Sin(4*s)}}");
    check("DSolve(5*w''(s) - 5*w'(s) + 5*w(s) == 0, w(s), s)", //
        "{{w(s)->E^(s/2)*C(1)*Cos(1/2*Sqrt(3)*s)+E^(s/2)*C(2)*Sin(1/2*Sqrt(3)*s)}}");
    // a Cauchy-Euler equation, which becomes w''(t) + 4*w'(t) + 13*w(t) == 0 for s == E^t
    check("DSolve(s^2*w''(s) + 5*s*w'(s) + 13*w(s) == 0, w(s), s)", //
        "{{w(s)->(C(2)*Cos(3*Log(s)))/s^2+(C(1)*Sin(3*Log(s)))/s^2}}");
  }

  /** Every DSolve which isn't nested in another one numbers its constants from C(1) on. */
  @Test
  public void testDSolveConstantsStartAtOne() {
    check("{DSolve(y'(x)==y(x),y(x),x), DSolve(z'(x)==2*z(x),z(x),x)}", //
        "{{{y(x)->E^x*C(1)}},{{z(x)->E^(2*x)*C(1)}}}");
  }

  @Test
  public void testDSolveKeepsGivenConstants() {
    check("DSolve(y'(x)==3*C(1)*y(x),y(x),x)", //
        "{{y(x)->E^(3*x*C(1))*C(2)}}");
    check("DSolve(y''(x)==4*C(2)^2,y(x),x)", //
        "{{y(x)->2*x^2*C(2)^2+C(3)+x*C(4)}}");
    check("DSolveValue(y'(x)==5*x*C(1),y(x),x)", //
        "5/2*x^2*C(1)+C(2)");
    check("DSolve({y'(x)==2*y(x),y(0)==C(1)},y(x),x)", //
        "{{y(x)->E^(2*x)*C(1)}}");
    check("DSolve(y'(x)==3*k(1)*y(x),y(x),x,GeneratedParameters->k)", //
        "{{y(x)->E^(3*x*k(1))*k(2)}}");
  }

  @Test
  public void testDSolveUnknownFunctionC() {
    // C(1)==5 is an initial condition, not a given constant
    check("DSolve({C'(x)==C(x),C(1)==5},C(x),x)", //
        "{{C(x)->5/E^(1-x)}}");
    check("DSolve({y'(x)==y(x),y(1)==5},y(x),x,GeneratedParameters->y)", //
        "{{y(x)->5/E^(1-x)}}");
  }

  @Test
  public void testDSolveAssumptionsAboutGivenConstants() {
    check("Assuming(C(2)>0,DSolve({y'(x)==3*Abs(C(2))*y(x),y(0)==1},y(x),x))", //
        "{{y(x)->E^(3*x*C(2))}}");
    check("Assuming(C(1)>0,DSolve(y'(x)==4*Sign(C(1))*y(x),y(x),x))", //
        "{{y(x)->E^(4*x)*C(2)}}");
    check("$Assumptions", //
        "True");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveUnevaluated() {
    // DSolve: For some branches of the general solution, unable to solve for the conditions
    check("DSolve({a *(f'(x))^2+f'''(x)==0,f'(0)==0},f(x),x)", //
        "DSolve({a*f'(x)^2+Derivative(3)[f][x]==0,f'(0)==0},f(x),x)");
  }

  @Test
  public void testDSolve001() {
    check("DSolve(y''(x) == 0, y(x), x)", //
        "{{y(x)->C(1)+x*C(2)}}");
    check("DSolve(y''(x) == y(x), y(x), x)", //
        "{{y(x)->C(1)/E^x+E^x*C(2)}}");
    check("DSolve(y''(x) == y(x), y, x)", //
        "{{y->Function({x},C(1)/E^x+E^x*C(2))}}");
    check("DSolve(D(f(x, y), x)/f(x, y) + 3*D(f(x, y), y) / f(x, y) == 2, f, {x, y})", //
        "{{f->Function({x,y},E^(2*x)*C(1)[-3*x+y])}}");
    check("DSolve(D(f(x, y), x)*x + D(f(x, y), y)*y == 2, f(x, y), {x, y})", //
        "{{f(x,y)->2*Log(x)+C(1)[y/x]}}");
    check("DSolve(D(y(x, t), t) + 2*D(y(x, t), x) == 0, y(x, t), {x, t})", //
        "{{y(x,t)->C(1)[1/2*(2*t-x)]}}");
  }

  @Test
  public void testDSolve002() {
    check("DSolve({y'(x)==2*x*y(x)^2},y(x), x)", //
        "{{y(x)->1/(-x^2-C(1))}}");
    check("DSolve(y'(t)==t+y(t), y, t)", //
        "{{y->Function({t},-1-t+E^t*C(1))}}");

    check("DSolve(y'(x)==2*x*y(x)^2,Null,x)", //
        "DSolve(y'(x)==2*x*y(x)^2,Null,x)");
    check("DSolve({},y,t)", //
        "DSolve({},y,t)");

    check("DSolve(y'(t)==y(t), y, t)", //
        "{{y->Function({t},E^t*C(1))}}");

    check("DSolve(y'(x)==2*x*y(x)^2, y, x)", //
        "{{y->Function({x},1/(-x^2-C(1)))}}");
    check("DSolve(y'(x)==2*x*y(x)^2, y(x), x)", //
        "{{y(x)->1/(-x^2-C(1))}}");
    check("DSolve({y'(x)==2*x*y(x)^2},y(x), x)", //
        "{{y(x)->1/(-x^2-C(1))}}");

    check("DSolve(D(f(x, y), x) == D(f(x, y), y), f, {x, y})", //
        "{{f->Function({x,y},C(1)[x+y])}}");

    check("DSolve({y'(x)==y(x)+2,y(0)==1},y(x), x)", //
        "{{y(x)->-2+3*E^x}}");

    check("DSolve(y'(x) + y(x) == a*Sin(x), y(x), x)", //
        "{{y(x)->C(1)/E^x-1/2*a*Cos(x)+1/2*a*Sin(x)}}");

    check("DSolve(y'(x)-x ==0, y(x), x)", //
        "{{y(x)->x^2/2+C(1)}}");
    check("DSolve(y'(x)+k*y(x) ==0, y(x), x)", //
        "{{y(x)->C(1)/E^(k*x)}}");

    check("DSolve(y'(x)-3/x*y(x)-7==0, y(x), x)", //
        "{{y(x)->-7/2*x+x^3*C(1)}}");
    check("DSolve(y'(x)== 0, y(x), x)", //
        "{{y(x)->C(1)}}");
    check("DSolve(y'(x) + y(x)*Tan(x) == 0, y(x), x)", //
        "{{y(x)->C(1)*Cos(x)}}");
    check("DSolve(y'(x) + y(x)*Cos(x) == 0, y(x), x)", //
        "{{y(x)->C(1)/E^Sin(x)}}");
    check("DSolve(y'(x) == 3*y(x), y(x), x)", //
        "{{y(x)->E^(3*x)*C(1)}}");
    check("DSolve(y'(x) + 2*y(x)/(1-x^2) == 0, y(x), x)", //
        "{{y(x)->C(1)/(1+x)+(-x*C(1))/(1+x)}}");
    check("DSolve(y'(x) == -y(x), y(x), x)", //
        "{{y(x)->C(1)/E^x}}");
    check("DSolve(y'(x) == y(x)+a*Cos(x), y(x), x)", //
        "{{y(x)->E^x*C(1)-1/2*a*Cos(x)+1/2*a*Sin(x)}}");
    // not implemented yet
    check("DSolve(y'(x) == -3*y(x)^2, y(x), x)", //
        "{{y(x)->1/(3*x-C(1))}}");
    check("DSolve({y'(x) == -3*y(x)^2, y(0)==2}, y(x), x)", //
        "{{y(x)->2/(1+6*x)}}");
  }

  @Test
  public void testDSolveSystem001() {
    check("tst(0)=1;DSolve({a *(f'(x))^2+f'''(x)==0,f'(0)==0,tst(0)==0},f(x),x)", //
        "DSolve({a*f'(x)^2+Derivative(3)[f][x]==0,f'(0)==0,False},f(x),x)");

    // Simple harmonic oscillator
    check("DSolve({x'(t)==y(t), y'(t)==-x(t)}, {x(t), y(t)}, t)", //
        "{{x(t)->C(1)*Cos(t)+C(2)*Sin(t),y(t)->C(2)*Cos(t)-C(1)*Sin(t)}}");

    // Uncoupled diagonal system
    check("DSolve({x'(t)==2*x(t), y'(t)==3*y(t)}, {x(t), y(t)}, t)", //
        "{{x(t)->E^(2*t)*C(1),y(t)->E^(3*t)*C(2)}}");

    // Nilpotent matrix system (yields polynomial solutions)
    check("DSolve({x'(t)==y(t), y'(t)==0}, {x(t), y(t)}, t)", //
        "{{x(t)->C(1)+t*C(2),y(t)->C(2)}}");
  }

  @Test
  public void testDSolveSystemPureFunction() {
    // Pure function return type for systems
    check("DSolve({x'(t)==y(t), y'(t)==-x(t)}, {x, y}, t)", //
        "{{x->Function({t},C(1)*Cos(t)+C(2)*Sin(t)),y->Function({t},C(2)*Cos(t)-C(1)*Sin(t))}}");
  }

  @Test
  public void testDSolveSystemOrder2() {
    check("Solve[{y''(x)+4  == 0}, y''(x)]", // )
        "{{y''(x)->-4}}");
    check("DSolve({y''(x)+4*y(x) == 7}, y(x), x)", //
        "{{y(x)->7/4+C(1)*Cos(2*x)+C(2)*Sin(2*x)}}");
  }

  @Test
  public void testDSolveSystemEqns() {
    check("DSolve({y'(x)-3*z(x) == Sin(x), y(x) + z(x) == 1/5, y(Pi/2) == 1/2}, {y, z}, x)", //
        "{{y->Function({x},1/10*(2-Cos(x)+3*Sin(x))),z->Function({x},1/10*(Cos(x)-3*Sin(x)))}}");
  }

  @Test
  public void testDSolveRiccati() {
    // Full Riccati Equation with constant coefficients: y'(x) = y(x)^2 + 1
    // Matches the separation of variables logic, leading to ArcTan integration
    check("DSolve(y'(x) == y(x)^2 + 1, y(x), x)", //
        "{{y(x)->Tan(x+C(1))}}");

    // Full Riccati Equation with different constants: y'(x) = y(x)^2 - 1
    check("DSolve(y'(x) == y(x)^2 - 1, y(x), x)", //
        "{{y(x)->(-E^(2*x)+C(1))/(E^(2*x)+C(1))}}");
  }

  @Test
  public void testDSolveBernoulli() {
    // Pure Bernoulli Equation (Riccati with c=0): y'(x) = y(x)^2
    // y = -u'/a*u -> triggers the Bernoulli bypass
    check("DSolve(y'(x) == y(x)^2, y(x), x)", //
        "{{y(x)->1/(-x-C(1))}}");

    // Bernoulli Equation with linear term: y'(x) = y(x)^2 + y(x)
    // Converts to linear ODE u' + u = -1
    check("DSolve(y'(x) == y(x)^2 + y(x), y(x), x)", //
        "{{y(x)->1/(-1+C(1)/E^x)}}");

    // Alternate format detection: y'(x) - y(x)^2 == 0
    check("DSolve(y'(x) - y(x)^2 == 0, y(x), x)", //
        "{{y(x)->1/(-x-C(1))}}");
  }

  @Test
  public void testDSolveBernoulliGeneral() {
    // Bernoulli equation with n=3: y'(x) - y(x) = y(x)^3
    // Standard substitution u = y^-2 leads to linear ODE u' + 2u = -2
    check("DSolve(y'(x) - y(x) == y(x)^3, y(x), x)", //
        "{{y(x)->-1/Sqrt(-1+C(1)/E^(2*x))},{y(x)->1/Sqrt(-1+C(1)/E^(2*x))}}");

    // Bernoulli equation with variable coefficients and n=3: x*y'(x) + y(x) == x^3*y(x)^3
    // Transforms to y' + (1/x)y = x^2 y^3
    check("DSolve(x*y'(x) + y(x) == x^3*y(x)^3, y(x), x)", //
        "{{y(x)->-1/Sqrt(-2*x^3+x^2*C(1))},{y(x)->1/Sqrt(-2*x^3+x^2*C(1))}}");

    // Bernoulli equation with n=4: y'(x) + y(x) == x*y(x)^4
    // u = y^-3 leads to u' - 3u = -3x
    check("DSolve(y'(x) + y(x) == x*y(x)^4, y(x), x)", //
        "{{y(x)->1/(1/3+x+E^(3*x)*C(1))^(1/3)}}");
  }

  @Test
  public void testDSolveExact() {
    // Exact ODE (Non-separable, non-linear): (2x + y^2) + (2xy)y' = 0
    // M = 2x + y^2, N = 2xy. dM/dy = 2y = dN/dx.
    // Implicit solution is x^2 + x*y^2 = C. Solving for y extracts the first root.
    check("DSolve(2*x + y(x)^2 + 2*x*y(x)*y'(x) == 0, y(x), x)", //
        "{{y(x)->-Sqrt(-x^2+C(1))/Sqrt(x)},{y(x)->Sqrt(-x^2+C(1))/Sqrt(x)}}");

    // Exact ODE (Non-separable, non-linear): (y^2 + 2xy) + (2xy + x^2)y' = 0
    // M = y^2 + 2xy, N = 2xy + x^2. dM/dy = 2y + 2x = dN/dx.
    // Implicit solution is x*y^2 + x^2*y = C.
    check("DSolve(y(x)^2 + 2*x*y(x) + (2*x*y(x) + x^2)*y'(x) == 0, y(x), x)", //
        "{{y(x)->-x/2-Sqrt(x^4+4*x*C(1))/(2*x)},{y(x)->-x/2+Sqrt(x^4+4*x*C(1))/(2*x)}}");
  }

  @Test
  public void testDSolveHomogeneous() {
    // Classic Homogeneous: y' = (y + x) / x => x*y' - y - x = 0
    // Substitute y = v*x leads to v' = 1/x => v = Log(x) + C => y = x*(Log(x) + C)
    check("DSolve(x*y'(x) - y(x) - x == 0, y(x), x)", //
        "{{y(x)->x*C(1)+x*Log(x)}}");

    // Quadratic Homogeneous: y' = (y^2 + x^2) / (x*y) => x*y*y' - y^2 - x^2 = 0
    // Substitute y = v*x
    check("DSolve(x*y(x)*y'(x) - y(x)^2 - x^2 == 0, y(x), x)", //
        "{{y(x)->-Sqrt(2*x^2*C(1)+2*x^2*Log(x))},{y(x)->Sqrt(2*x^2*C(1)+2*x^2*Log(x))}}");
  }

  @Test
  public void testDSolveClairaut() {
    // Basic Clairaut: y = x*y' + (y')^2
    // Expected general solution: y = C_1*x + C_1^2
    check("DSolve(y(x) - x*y'(x) - y'(x)^2 == 0, y(x), x)", //
        "{{y(x)->x*C(1)+C(1)^2}}");

    // Clairaut with trigonometric function: y = x*y' + Sin(y')
    // Expected general solution: y = C_1*x + Sin(C_1)
    check("DSolve(y(x) == x*y'(x) + Sin(y'(x)), y(x), x)", //
        "{{y(x)->x*C(1)+Sin(C(1))}}");

    // Alternate arrangement checking: -y + x*y' + Exp(y') = 0
    check("DSolve(-y(x) + x*y'(x) + E^y'(x) == 0, y(x), x)", //
        "{{y(x)->E^C(1)+x*C(1)}}");
  }

  @Test
  public void testDSolveIntegratingFactor() {
    // Integrating factor depending only on x: mu(x) = x
    // ODE: (x^2 + y^2 + x) + (x*y)*y' = 0
    // Exact equation becomes: (x^3 + x*y^2 + x^2) + (x^2*y)*y' = 0
    // Result implicit: 1/2*x^2*y^2 + 1/4*x^4 + 1/3*x^3 = C_1
    check("DSolve(x^2 + y(x)^2 + x + x * y(x) * y'(x) == 0, y(x), x)", //
        "{{y(x)->-Sqrt(-4*x^3-3*x^4+12*C(1))/(Sqrt(6)*x)},{y(x)->Sqrt(-4*x^3-3*x^4+12*C(1))/(Sqrt(\n" //
            + "6)*x)}}");

    // Integrating factor depending only on y: mu(y) = 1/y^2
    // ODE: y + (y^2 - x)*y' = 0
    // Exact equation becomes: 1/y + (1 - x/y^2)*y' = 0
    // Result implicit: x/y + y = C_1 => y^2 - C_1*y + x = 0
    check("DSolve(y(x) + (y(x)^2 - x) * y'(x) == 0, y(x), x)", //
        "{{y(x)->C(1)/2-Sqrt(-4*x+C(1)^2)/2},{y(x)->C(1)/2+Sqrt(-4*x+C(1)^2)/2}}");
  }

  @Test
  public void testDSolveMultipleConstants() {
    check("DSolve(25*y(x)+10*y'(x)+y''(x)==0,y(x),x)", //
        "{{y(x)->C(1)/E^(5*x)+(x*C(2))/E^(5*x)}}");
  }

  @Test
  public void testDSolveNoArgMessage() {
    // message: The function Derivative(1)[y] appears with no arguments.
    check("DSolve(25*y+10*y'(x)+y''(x)==0, y(x), x)", //
        "DSolve(25*y+10*y'(x)+y''(x)==0,y(x),x)");
    // message: The function Derivative(1)[y] appears with no arguments.
    check("DSolve(25*y(x)+10*y'+y''(x)==0, y(x), x)", //
        "DSolve(25*y(x)+10*Derivative(1)[y]+y''(x)==0,y(x),x)");
  }

  @Test
  public void testDSolvePDE() {
    // Basic Homogeneous PDE: u_x + u_y = 0
    // Expected general solution: u(x,y) = C_1(y - x)
    check("DSolve(D(u(x, y), x) + D(u(x, y), y) == 0, u(x,y), {x, y})", //
        "{{u(x,y)->C(1)[-x+y]}}");

    // Non-Homogeneous PDE: u_x + u_y = x
    // Equation contains a loose term 'x'. General solution: u(x,y) = x^2/2 + C_1(y - x)
    check("DSolve(D(u(x, y), x) + D(u(x, y), y) == x, u(x,y), {x, y})", //
        "{{u(x,y)->x^2/2+C(1)[-x+y]}}");

    // Quasilinear PDE with variable coefficients: x*u_x + y*u_y = 2*u
    // General solution: u(x,y) = x^2 * C_1(y/x)
    check("DSolve(x*D(u(x, y), x) + y*D(u(x, y), y) == 2*u(x,y), u(x,y), {x, y})", //
        "{{u(x,y)->x^2*C(1)[y/x]}}");

    check("DSolve(D(y(x, t), t) + 2 D(y(x, t), x) == 0, y(x, t), {x, t})", //
        "{{y(x,t)->C(1)[1/2*(2*t-x)]}}");
  }

  @Test
  public void testDSolveBoundaryWithCoefficient() {
    // =====================================================================
    // Tests for improved solveSingleBoundary that handles non-trivial
    // boundary conditions (coefficients, fractions, combined terms).
    // =====================================================================

    // Boundary condition with integer coefficient: 2*y(0)==6 means y(0)=3
    // General solution of y'(x)==y(x) is E^x*C(1); with C(1)=3 -> 3*E^x
    check("DSolve({y'(x)==y(x), 2*y(0)==6}, y(x), x)", //
        "{{y(x)->3*E^x}}");

    // Boundary condition with fractional coefficient: y(0)/3==2 means y(0)=6
    check("DSolve({y'(x)==y(x), y(0)/3==2}, y(x), x)", //
        "{{y(x)->6*E^x}}");

    // Combined same-point terms: 3*y(0)+2*y(0)==10 evaluates to 5*y(0)==10, y(0)=2
    check("DSolve({y'(x)==y(x), 3*y(0)+2*y(0)==10}, y(x), x)", //
        "{{y(x)->2*E^x}}");

    // Coefficient form equivalent to known result: 2*y(0)==2 means y(0)=1
    // Must match: DSolve({y'(x)==y(x)+2, y(0)==1}, y(x), x) == {{y(x)->-2+3*E^x}}
    check("DSolve({y'(x)==y(x)+2, 2*y(0)==2}, y(x), x)", //
        "{{y(x)->-2+3*E^x}}");

    // Non-linear ODE with coefficient boundary condition: 3*y(0)==6 means y(0)=2
    // Must match: DSolve({y'(x)==-3*y(x)^2, y(0)==2}, y(x), x) == {{y(x)->2/(1+6*x)}}
    check("DSolve({y'(x)==-3*y(x)^2, 3*y(0)==6}, y(x), x)", //
        "{{y(x)->2/(1+6*x)}}");
  }

  @Test
  public void testDSolveMultipleBoundaryConditions() {
    // ==========================================================================
    // Tests for multiple boundary/initial conditions on higher-order ODEs.
    // The general solution of y'' + y == 0 is C(1)*Cos(x) + C(2)*Sin(x).
    // Two BCs are needed to fully determine both constants.
    // ==========================================================================

    // IVP: y(0)==1, y'(0)==0 → C(1)=1, C(2)=0 → Cos(x)
    check("DSolve({y''(x) + y(x) == 0, y(0)==1, y'(0)==0}, y(x), x)", //
        "{{y(x)->Cos(x)}}");

    // IVP: y(0)==0, y'(0)==1 → C(1)=0, C(2)=1 → Sin(x)
    check("DSolve({y''(x) + y(x) == 0, y(0)==0, y'(0)==1}, y(x), x)", //
        "{{y(x)->Sin(x)}}");

    // IVP with non-unit values: y(0)==2, y'(0)==3 → C(1)=2, C(2)=3
    check("DSolve({y''(x) + y(x) == 0, y(0)==2, y'(0)==3}, y(x), x)", //
        "{{y(x)->2*Cos(x)+3*Sin(x)}}");

    // BCs can appear in any position among the equations
    check("DSolve({y(0)==0, y''(x) + y(x) == 0, y'(0)==1}, y(x), x)", //
        "{{y(x)->Sin(x)}}");

    // Non-homogeneous 2nd-order: y'' + 4*y == 7 with two BCs
    // General solution: 7/4 + C(1)*Cos(2x) + C(2)*Cos(x)*Sin(x)
    // y(0)==7/4 → C(1)=0; y'(0)==2 → 2*C(2)=2 → C(2)=1
    check("DSolve({y''(x) + 4*y(x) == 7, y(0)==7/4, y'(0)==2}, y(x), x)", //
        "{{y(x)->7/4+Sin(2*x)}}");

    // ==========================================================================
    // Regression: single BC for first-order ODE still works via applyUnaryBCs
    // ==========================================================================

    check("DSolve({y'(x)==y(x)+2, y(0)==1}, y(x), x)", //
        "{{y(x)->-2+3*E^x}}");

    check("DSolve({y'(x)==y(x), 2*y(0)==6}, y(x), x)", //
        "{{y(x)->3*E^x}}");

    check("DSolve({y(0)==0, y'(x) + y(x) == a*Sin(x)}, y(x), x)", //
        "{{y(x)->a/(2*E^x)-1/2*a*Cos(x)+1/2*a*Sin(x)}}");

    check("DSolve({y'(x) == -3*y(x)^2, y(0)==2}, y(x), x)", //
        "{{y(x)->2/(1+6*x)}}");
  }

  @Test
  void testDegenerateNonODE() {
    // No derivative present
    check("DSolve(x + y(x) == 0, y(x), x)", //
        "{{y(x)->-x}}");
    check("DSolve(y(x)^2 - x == 0, y(x), x)", //
        "{{y(x)->-Sqrt(x)},{y(x)->Sqrt(x)}}");
  }

  @Test
  public void testDSolveSystemPDE() {
    // Decoupled system of homogeneous PDEs
    // u_x + u_y = 0 => u = C(1)[y - x]
    // v_x - v_y = 0 => v = C(2)[x + y]
    check(
        "DSolve({D(u(x, y), x) + D(u(x, y), y) == 0, "
            + "D(v(x, y), x) - D(v(x, y), y) == 0}, {u(x,y), v(x,y)}, {x, y})", //
        "{{u(x,y)->C(1)[-x+y],v(x,y)->C(2)[x+y]}}");

    // Same system with pure function output
    check(
        "DSolve({D(u(x, y), x) + D(u(x, y), y) == 0, "
            + "D(v(x, y), x) - D(v(x, y), y) == 0}, {u, v}, {x, y})", //
        "{{u->Function({x,y},C(1)[-x+y]),v->Function({x,y},C(2)[x+y])}}");

    // Decoupled system with a non-homogeneous term in the first equation
    check(
        "DSolve({D(u(x, y), x) + D(u(x, y), y) == x, "
            + "D(v(x, y), x) + D(v(x, y), y) == 0}, {u(x,y), v(x,y)}, {x, y})", //
        "{{u(x,y)->x^2/2+C(1)[-x+y],v(x,y)->C(2)[-x+y]}}");

    // Equations in reversed order relative to functions — matching should still work
    check(
        "DSolve({D(v(x, y), x) - D(v(x, y), y) == 0, "
            + "D(u(x, y), x) + D(u(x, y), y) == 0}, {u(x,y), v(x,y)}, {x, y})", //
        "{{u(x,y)->C(1)[-x+y],v(x,y)->C(2)[x+y]}}");
  }

  @Test
  public void testDSolveEulerCauchy() {
    // Second Order Homogeneous with repeated roots
    // Characteristic equation: r^2 - 2r + 1 = 0 -> r = 1
    // The second linearly independent solution is x*Log(x)
    check("DSolve(x^2*y''(x) - x*y'(x) + y(x) == 0, y(x), x)", //
        "{{y(x)->x*C(1)+x*C(2)*Log(x)}}");

    // Second Order Homogeneous with distinct roots
    // Characteristic equation: r^2 - 4r + 3 = 0 -> r = 1, 3
    check("DSolve(x^2*y''(x) - 3*x*y'(x) + 3*y(x) == 0, y(x), x)", //
        "{{y(x)->x*C(1)+x^3*C(2)}}");

    // Non-Homogeneous Euler-Cauchy
    // x^2*y'' - 2*y = x transforms to u'' - u' - 2u = e^t
    // Particular solution is -(1/2)x
    check("DSolve(x^2*y''(x) - 2*y(x) == x, y(x), x)", //
        "{{y(x)->-x/2+C(1)/x+x^2*C(2)}}");
  }

  @Test
  public void testDSolveReductionOfOrder() {
    // Missing dependent variable y(x): x*y'' - y' = 0
    // Substitute y' = v -> x*v' - v = 0 -> v = C_1*x -> y = C_2 + x^2/2 * C_1
    // (Note: the constant absorption absorbs the 1/2 multiplier)
    check("DSolve(x*y''(x) - y'(x) == 0, y(x), x)", //
        "{{y(x)->1/2*x^2*C(1)+C(2)}}");

    // Missing independent variable x: y*y'' + (y')^2 == 0
    // Substitute y' = v(y) -> y*v*v' + v^2 = 0 -> v = C_1/y
    // Backsubstitute: y' = C_1/y -> y^2/2 = C_1*x + C_2
    check("DSolve(y(x)*y''(x) + y'(x)^2 == 0, y(x), x)", //
        "{{y(x)->-Sqrt(2*x*C(1)-C(2))},{y(x)->Sqrt(2*x*C(1)-C(2))}}");
  }

  @Test
  public void testDSolveSpecialFunctions() {
    // 1. Standard Airy's Equation: y'' - x*y = 0
    // Maps directly to AiryAi and AiryBi functions
    check("DSolve(y''(x) - x*y(x) == 0, y(x), x)", //
        "{{y(x)->AiryAi(x)*C(1)+AiryBi(x)*C(2)}}");

    // 2. Generalized Airy's Equation: y'' + x*y = 0
    // Tests the correct fractional power mapping for q = -1 -> (-1)^(1/3)
    check("DSolve(y''(x) + x*y(x) == 0, y(x), x)", //
        "{{y(x)->AiryAi((-1)^(1/3)*x)*C(1)+AiryBi((-1)^(1/3)*x)*C(2)}}");

    // 3. Standard Bessel's Equation: x^2 y'' + x y' + (x^2 - a^2) y = 0
    // General symbolic parameter 'a'
    check("DSolve(x^2*y''(x) + x*y'(x) + (x^2 - a^2)*y(x) == 0, y(x), x)", //
        "{{y(x)->BesselJ(a,x)*C(1)+BesselY(a,x)*C(2)}}");

    // 4. Generalized Bessel's Equation: x^2 y'' + x y' + (4x^2 - 9) y = 0
    // Tests constant extraction: a^2 = 4 (a=2) and nu^2 = 9 (nu=3)
    check("DSolve(x^2*y''(x) + x*y'(x) + (4*x^2 - 9)*y(x) == 0, y(x), x)", //
        "{{y(x)->BesselJ(3,2*x)*C(1)+BesselY(3,2*x)*C(2)}}");
  }

  /**
   * Puts the solution back into the equation and evaluates the residual at one point. This is for
   * the answers whose printed form is long or carries logarithms and radicals, where pinning the
   * exact string says less than seeing the equation solved.
   */
  private void checkResidual(String equation, String residual, String point) {
    check(
        "With({s=DSolve(" + equation + ", y, x)}, Head(s)===List && Abs(N((" + residual
            + ") /. s[[1]] /. " + point + ")) < 10^-6)", //
        "True");
  }

  @Test
  public void testDSolveSeparableBranchMeetsTheCondition() {
    // A relation of second degree in y is two functions, and which of the two the condition picks
    // is not decided when the relation is inverted. Only the first was kept, so an initial value
    // problem whose answer was the other one came back as one with no answer at all.
    check("DSolve({y'(x) == (2 - E^x)/(3 + 2*y(x)), y(0) == 0}, y(x), x)", //
        "{{y(x)->1/2*(-3+Sqrt(13-4*E^x+8*x))}}");
    check("DSolve({y'(x) == 2*x/(y(x) + x^2*y(x)), y(0) == -2}, y(x), x)", //
        "{{y(x)->-Sqrt(2)*Sqrt(2+Log(1+x^2))}}");
    check("DSolve({y'(x) == (x^2 + 1)*x/(4*y(x)^3), y(0) == -Sqrt(2)/2}, y(x), x)", //
        "{{y(x)->-(1+2*x^2+x^4)^(1/4)/Sqrt(2)}}");
    // and the general solution says both of them
    check("DSolve(y'(x) == (2 - E^x)/(3 + 2*y(x)), y(x), x)", //
        "{{y(x)->-3/2-Sqrt(9-4*E^x+8*x-4*C(1))/2},{y(x)->-3/2+Sqrt(9-4*E^x+8*x-4*C(1))/2}}");

    // A branch which the condition rules out is still ruled out, and solving for the constant is
    // not what decides it: the minus branch here can be fitted to y(a) == b for every b, because
    // Solve answers formally, and it meets the condition only where b is negative. Both branches
    // come back for the general solution and one of them for this problem.
    check("DSolve({y'(x) == y(x)*Sqrt(y(x)^2 - 1), y(a) == b}, y(x), x)", //
        "{{y(x)->Sqrt(1+Tan(a-x-ArcTan(Sqrt(-1+b^2)))^2)}}");
    check("DSolve(y'(x) == y(x)*Sqrt(y(x)^2 - 1), y(x), x)", //
        "{{y(x)->Sqrt(1+Tan(x+C(1))^2)},{y(x)->-Sqrt(1+Tan(x+C(1))^2)}}");
  }

  @Test
  public void testDSolveRiccatiParticularSolution() {
    // Once one solution y_p of a Riccati equation is known, y == y_p + 1/v leaves a linear
    // equation for v. These are set so that one can be guessed: y == 1, y == x^2 and
    // y == 2*Log(x) respectively.
    check("DSolve(y'(x) == 1 + x - (2*x + 1)*y(x) + x*y(x)^2, y(x), x)", //
        "{{y(x)->1+1/(1+x+E^x*C(1))}}");
    check("DSolve(x^3*y'(x) == -2*x^4 + 2*x^2*y(x) + 2*y(x)^2, y(x), x)", //
        "{{y(x)->-x^2+1/(1/(2*x^2)+x^2*C(1))}}");
    checkResidual("x*Log(x)^2*y'(x) == -4*Log(x)^2 + y(x)*Log(x) + y(x)^2", //
        "x*Log(x)^2*y'(x) - (-4*Log(x)^2 + y(x)*Log(x) + y(x)^2)", "{C(1)->3/7, x->13/10}");

    // The linearization y == -u'/(a*u) gives u'' - (b + a'/a)*u' + a*c*u == 0; the sign of a'/a
    // was the other one, which agrees only when a is constant, and this was declined.
    check("DSolve(y'(x) == y(x)^2/E^x + 4*y(x) + 2*E^x, y(x), x)", //
        "{{y(x)->(-2*E^(2*x)-E^x*C(1))/(E^x+C(1))}}");
    // and with a constant the linearization is unchanged
    check("DSolve(y'(x) == 1 + y(x)^2, y(x), x)", //
        "{{y(x)->Tan(x+C(1))}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveVariationOfParametersOnAFoundBasis() {
    // The methods for variable coefficients answer the homogeneous equation, and the inhomogeneous
    // one used to be declined though its homogeneous part was solved. Its basis {t, t*E^t} is all
    // variation of parameters needs.
    check("DSolve(t^2*y''(t) - t*(t + 2)*y'(t) + (t + 2)*y(t) == 2*t^3, y(t), t)", //
        "{{y(t)->-2*t^2+t*C(1)+E^t*t*C(2)}}");
    checkResidualIn("t*y''(t) - (1 + t)*y'(t) + y(t) == t^2*E^(2*t)", //
        "t*y''(t) - (1 + t)*y'(t) + y(t) - t^2*E^(2*t)", "{C(1)->3/7, C(2)->5/11, t->7/10}");
    // the equation Kovacic finds the homogeneous basis of, and did not carry a forcing term for
    checkResidualIn("(t^2 - 1)*y''(t) - 2*t*y'(t) + 2*y(t) == t^2 - 1", //
        "(t^2 - 1)*y''(t) - 2*t*y'(t) + 2*y(t) - (t^2 - 1)", "{C(1)->3/7, C(2)->5/11, t->3/10}");
  }

  @Test
  public void testDSolveVariationOfParametersRewritesTheHomogeneousEquation() {
    // The homogeneous equation here is solved by the one method which first rewrites the equation
    // to remove its first derivative, and that rewriting was allowed only for the equation the
    // user asked about. Variation of parameters writes the homogeneous equation down itself
    // without rewriting anything, so it may be rewritten there too -- without which the forced
    // equation was declined although its homogeneous part was solved a moment before.
    check("DSolve(y''(x) + 4*x*y'(x) + (4*x^2 + 2)*y(x) == 8*E^(-x*(x + 2)), y(x), x)", //
        "{{y(x)->2/E^(2*x+x^2)+C(1)/E^x^2+(x*C(2))/E^x^2}}");
    check(
        "Simplify(D(2*E^(-x*(x + 2)), {x, 2}) + 4*x*D(2*E^(-x*(x + 2)), x)"
            + " + (4*x^2 + 2)*2*E^(-x*(x + 2)) - 8*E^(-x*(x + 2)))", //
        "0");
    // a second equation of the same shape, whose homogeneous basis is (C(1) + C(2)*x)*E^(-x^2/2)
    check("DSolve(y''(x) + 2*x*y'(x) + (x^2 + 1)*y(x) == E^(-x^2/2 - x), y(x), x)", //
        "{{y(x)->E^(-x-x^2/2)+C(1)/E^(x^2/2)+(x*C(2))/E^(x^2/2)}}");
    // the homogeneous equation itself is unchanged
    check("DSolve(y''(x) + 4*x*y'(x) + (4*x^2 + 2)*y(x) == 0, y(x), x)", //
        "{{y(x)->C(1)/E^x^2+(x*C(2))/E^x^2}}");
  }

  @Test
  public void testDSolveHyperbolicForcing() {
    // A hyperbolic forcing term is two exponential terms, not a new kind of term. Undetermined
    // coefficients used to decline Sinh and Cosh outright and hand the equation to variation of
    // parameters, whose integrals do not close at the fourth order. The forcing here is resonant:
    // E^(+-x)*Cos(x) and E^(+-x)*Sin(x) solve the homogeneous equation, so the particular solution
    // carries a factor x.
    checkResidual("y''''(x) + 4*y(x) == Sinh(x)*Cos(x) - Cosh(x)*Sin(x)", //
        "y''''(x) + 4*y(x) - (Sinh(x)*Cos(x) - Cosh(x)*Sin(x))",
        "{C(1)->3/7, C(2)->5/11, C(3)->2/9, C(4)->7/13, x->13/10}");
    // an equation of the same kind not taken from anywhere, resonant at the root 1
    checkResidual("y'''(x) - y(x) == x*Cosh(x)", //
        "y'''(x) - y(x) - x*Cosh(x)", "{C(1)->3/7, C(2)->5/11, C(3)->2/9, x->-7/10}");
    check("DSolve(y''(x) - 4*y(x) == Sinh(2*x), y(x), x)", //
        "{{y(x)->x/(8*E^(2*x))+1/8*E^(2*x)*x+C(1)/E^(2*x)+E^(2*x)*C(2)}}");
    check("DSolve(y''(x) + y(x) == Sinh(x), y(x), x)", //
        "{{y(x)->-1/(4*E^x)+E^x/4+C(1)*Cos(x)+C(2)*Sin(x)}}");
  }

  @Test
  public void testDSolveConjugateRootsInPolarForm() {
    // The roots of r^4 + 4 come back from Roots as (-1)^(1/4)*Sqrt(2) and its relatives, which are
    // 1+I, -1-I, -1+I and 1-I. In that spelling the conjugate of one was not recognizably another,
    // so the basis was four complex exponentials instead of a real one.
    check("DSolve(y''''(x) + 4*y(x) == 0, y(x), x)", //
        "{{y(x)->E^x*C(1)*Cos(x)+(C(3)*Cos(x))/E^x+E^x*C(2)*Sin(x)+(C(4)*Sin(x))/E^x}}");
    checkResidual("y''''(x) + 4*y(x) == 0", "y''''(x) + 4*y(x)",
        "{C(1)->3/7, C(2)->5/11, C(3)->2/9, C(4)->7/13, x->13/10}");
    check("DSolve(y''''(x) + y(x) == 0, y(x), x)", //
        "{{y(x)->(C(1)*Cos(x/Sqrt(2)))/E^(x/Sqrt(2))+E^(x/Sqrt(2))*C(3)*Cos(x/Sqrt(2))+(C(\n"
            + "2)*Sin(x/Sqrt(2)))/E^(x/Sqrt(2))+E^(x/Sqrt(2))*C(4)*Sin(x/Sqrt(2))}}");
    checkResidual("y''''(x) + y(x) == 0", "y''''(x) + y(x)",
        "{C(1)->3/7, C(2)->5/11, C(3)->2/9, C(4)->7/13, x->-7/10}");
    // the cube roots of unity, the same spelling one order lower
    check("DSolve(y'''(x) - y(x) == 0, y(x), x)", //
        "{{y(x)->E^x*C(1)+(C(2)*Cos(1/2*Sqrt(3)*x))/E^(x/2)+(C(3)*Sin(1/2*Sqrt(3)*x))/E^(x/\n"
            + "2)}}");
    // roots already written with their real and imaginary parts apart are unchanged; the first
    // constant of a damped oscillation goes with the sine
    check("DSolve(y''(x) + 2*y'(x) + 5*y(x) == 0, y(x), x)", //
        "{{y(x)->(C(2)*Cos(2*x))/E^x+(C(1)*Sin(2*x))/E^x}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveImplicitSolution() {
    check("DSolve(Cos(x) + Log(y(x)) + (x/y(x) + E^y(x))*y'(x) == 0, y(x), x)", //
        "Solve(E^y(x)+x*Log(y(x))+Sin(x)==C(1),y(x))");
    // with a condition the constant is named in the relation:
    // Solve[E^y[x] + x*Log[y[x]] + Sin[x] == E + Sin[1], y[x]]
    check("DSolve({Cos(x) + Log(y(x)) + (x/y(x) + E^y(x))*y'(x) == 0, y(1) == 1}, y(x), x)", //
        "Solve(E^y(x)+x*Log(y(x))+Sin(x)==E+Sin(1),y(x))");
    // homogeneous: the relation with Log(x) on the other side
    check("DSolve((x - y(x))*y'(x) == x + y(x), y(x), x)", //
        "Solve(-ArcTan(y(x)/x)+Log(x)+Log(1+y(x)^2/x^2)/2==C(1),y(x))");
    // The relation is a first integral: along it y' == -G_x/G_y, which solves the equation.
    check(
        "With({g=E^Y + x*Log(Y) + Sin(x)}, Simplify((Cos(x) + Log(Y) + (x/Y + E^Y)*"
            + "(-D(g, x)/D(g, Y)))))", //
        "0");
    // an equation which is answered explicitly still is
    check("DSolve(y'(x) == 2*x*y(x), y(x), x)", //
        "{{y(x)->E^x^2*C(1)}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveLinearFractionalRightSide() {
    // (t+y+1)/(t-y+3) is homogeneous about the point (-2, 1) where both lines meet: moving the
    // origin there leaves (T+Y)/(T-Y), and its relation is written back in t and y.
    check("DSolve(y'(t)==(t+y(t)+1)/(t-y(t)+3), y(t), t)", //
        "Solve(-ArcTan((-1+y(t))/(2+t))+Log(2+t)+Log(1+(1-y(t))^2/(2+t)^2)/2==C(1),y(t))");
    check("DSolve(1+t-2*y(t)+(-6+4*t-3*y(t))*y'(t)==0, y(t), t)", //
        "Solve(Log(-3+t)-Log(1+(2-y(t))/(-3+t))/4+5/4*Log(1+(3*(-2+y(t)))/(-3+t))==C(1),y(t))");
    check("DSolve(y'(x)==(2*x+y(x)-4)/(x-3*y(x)+5), y(x), x)", //
        "Solve(-ArcTan((Sqrt(3/2)*(-2+y(x)))/(-1+x))/Sqrt(6)+Log(-1+x)+Log(2+(3*(2-y(x))^\n"
            + "2)/(1-x)^2)/2==C(1),y(x))");
    // parallel lines have no common point, and were already answered by a substitution
    check("DSolve(y'(x)==(x+y(x)+1)/(2*x+2*y(x)+3), y(x), x)", //
        "{{y(x)->-4/3-x+ProductLog(2*E^(8+9*x-9*C(1)))/6}}");
  }

  @Test
  public void testDSolveParallelLinearCoefficients() {
    // (a*x + b*y + c1) + (k*(a*x + b*y) + c2)*y' == 0 has no point where its two lines meet, but
    // u == a*x + b*y separates it. These declined, while the crossing lines were already answered.
    // the implicit solution 3/4*x+3/8*Log(1-2*(x-3*y(x)))+3/4*y(x)==C(1) is solved with ProductLog
    check("DSolve(x-3*y(x)==(-x+3*y(x)+2)*y'(x), y(x), x)", //
        "{{y(x)->-1/6+x/3+ProductLog(E^(1/3-8/3*x+8/3*C(1))/3)/2}}");
    // the implicit solution x+1/2*(-x+Log(x-y(x))+y(x))==C(1) is solved with ProductLog
    check("DSolve(x-y(x)+1+(-1+x-y(x))*y'(x)==0, y(x), x)", //
        "{{y(x)->x+ProductLog(E^(-2*x-C(1)))}}");
    // no branch of the explicit solution passes through the point, and the relation does
    check("DSolve({2*x+y(x)+(4*x+2*y(x)+1)*y'(x)==0, y(-1/6)==0}, y(x), x)", //
        "Solve(-x/3+Log(2+3*(2*x+y(x)))/9-2/3*y(x)==1/18,y(x))");
    // not in the corpus: the same shape with a condition it can meet explicitly
    check("DSolve(x+2*y(x)+1+(2*x+4*y(x)+3)*y'(x)==0, y(x), x)", //
        "{{y(x)->-3/4-x/2-Sqrt(9+4*x+4*C(1))/4},{y(x)->-3/4-x/2+Sqrt(9+4*x+4*C(1))/4}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveIntegratingFactorAPowerOfXAndY() {
    // x^p*y^q makes these exact; the exponents come from the exactness condition, which is linear
    // in them. The relation is the answer where its inversion is not one.
    check("DSolve(y(x)*3+x*y(x)^3+(x+x^2*y(x)^2)*y'(x)==0, y(x), x)", //
        "Solve((2*(x^(3/2)*y(x)+1/5*x^(5/2)*y(x)^3))/Sqrt(y(x))==C(1),y(x))");
    check("DSolve(y(x)*(3*x^2+y(x))-x*(x^2-y(x))*y'(x)==0, y(x), x)", //
        "Solve((4/3*x^(9/4)*y(x)+4*x^(1/4)*y(x)^2)/y(x)^(7/4)==C(1),y(x))");
    // 1/(x^2*y^2) resp. 1/(x^2*y), whose relations do invert
    check("DSolve(y(x)+x*y(x)^2+(x-x^2*y(x))*y'(x)==0, y(x), x)", //
        "{{y(x)->-1/(x*ProductLog(-E^C(1)/x^2))}}");
    check("DSolve(-y(x)^2+(y(x)*x-x^2)*y'(x)==0, y(x), x)", //
        "{{y(x)->-x*ProductLog(-1/(E^C(1)*x))}}");
    // the relation is a first integral: along it y' == -G_x/G_y solves the equation
    check(
        "With({g=(2*(x^(3/2)*Y+x^(5/2)*Y^3/5))/Sqrt(Y)}, Simplify(Y*3+x*Y^3+(x+x^2*Y^2)*"
            + "(-D(g,x)/D(g,Y))))", //
        "0");
  }

  @Test
  public void testDSolveSecantForcingWithASymbolicFrequency() {
    // y'' + a^2*y == Sec(a*x) answered ComplexInfinity: the variation of parameters integral
    // E^(-I*a*x)*Sec(a*x) was read as the degenerate case of two different frequencies.
    check(
        "With({s=DSolve(y''(x)+a^2*y(x)==Sec(a*x), y(x), x)}, Head(s)===List && "
            + "Chop(N(D(y(x) /. s[[1]],{x,2})+a^2*(y(x) /. s[[1]])-Sec(a*x) /. "
            + "{a->3/7, C(1)->2/5, C(2)->3/11, x->7/10}))===0)", //
        "True");
    // the same equation with a number for the frequency was always answered
    check("DSolve(y''(x)+y(x)==Sec(x), y(x), x)", //
        "{{y(x)->C(1)*Cos(x)+Cos(x)*Log(Cos(x))+x*Sin(x)+C(2)*Sin(x)}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveHomogeneousInXOverY() {
    // The Solve which inverts Log(1+E^(1/v)*v) == c kept taking logarithms of an equation it was
    // already solving and overflowed the stack; the relation is now the answer.
    check("DSolve(E^(t/y(t))*(-t+y(t))*y'(t)+y(t)*(1+E^(t/y(t)))==0, y(t), t)", //
        "Solve(t+E^(t/y(t))*y(t)==C(1),y(t))");
    check("DSolve(1+2*E^(x/y(x))+2*E^(x/y(x))*(1-x/y(x))*y'(x)==0, y(x), x)", //
        "{{y(x)->-x/ProductLog(-2/(-1+E^(2*C(1))/x))}}");
    checkResidual("1+2*E^(x/y(x))+2*E^(x/y(x))*(1-x/y(x))*y'(x)==0", //
        "1+2*E^(x/y(x))+2*E^(x/y(x))*(1-x/y(x))*y'(x)", "{x->7/2, C(1)->-1/3}");
  }

  @Test
  public void testDSolveHomogeneousWithARadical() {
    // y == v*x turns Sqrt(x*y) into Sqrt(v*x^2); expanded to Sqrt(v)*x the reduced equation is
    // (-v^(3/2)*x)/(x - Sqrt(v)*x), in which x only drops out once it is cancelled.
    check("DSolve((t-Sqrt(t*y(t)))*y'(t)==y(t), y(t), t)", //
        "{{y(t)->t/ProductLog(-1/Sqrt(1/(E^C(1)*t)))^2}}");
    check("DSolve((x+Sqrt(x*y(x)))*y'(x)==y(x), y(x), x)", //
        "{{y(x)->x/ProductLog(1/Sqrt(E^C(1)/x))^2}}");
    checkResidual("(x+Sqrt(x*y(x)))*y'(x)==y(x)", //
        "(x+Sqrt(x*y(x)))*y'(x)-y(x)", "{x->13/10, C(1)->3/7}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDSolvePowerPotentialWithSymbolicExponent() {
    // y'' + A*x^m*y == 0 is Bessel's equation in x^((m+2)/2); the exponent and the coefficient
    // may be symbols, where the sign is unknown and J/Y is the answer for either one
    check("DSolve(y''(x) + x^n*y(x) == 0, y(x), x)", //
        "{{y(x)->Sqrt(x)*BesselJ(1/(2+n),(2*x^(1+n/2))/(2+n))*C(1)+Sqrt(x)*BesselY(1/(2+n),(\n"
            + "2*x^(1+n/2))/(2+n))*C(2)}}");
    check(
        "With({s=DSolve(y''(x) + a*x^k*y(x) == 0, y, x)}, Head(s)===List && "
            + "Chop(N((y''(x) + a*x^k*y(x)) /. s[[1]] /. "
            + "{a->-1, k->3, C(1)->9/10, C(2)->11/10, x->4/5}))===0)", //
        "True");
    // a number for the exponent keeps the modified Bessel form where the potential grows
    check("DSolve(y''(x) - x^4*y(x) == 0, y(x), x)", //
        "{{y(x)->Sqrt(x)*BesselI(1/6,x^3/3)*C(1)+Sqrt(x)*BesselK(1/6,x^3/3)*C(2)}}");
  }

  @Test
  public void testDSolveTwoTermPowerPotential() {
    // y'' + (A*x^(2*m) + B*x^(m-1))*y == 0 is Whittaker's equation in x^(m+1)
    check(
        "With({s=DSolve(y''(x) + (x^4 + x)*y(x) == 0, y, x)}, Head(s)===List && "
            + "Chop(N((y''(x) + (x^4 + x)*y(x)) /. s[[1]] /. "
            + "{C(1)->6/5, C(2)->7/10, x->7/10}))===0)", //
        "True");
    // with symbols for both coefficients and the exponent
    check(
        "With({s=DSolve(y''(x) + (a*x^(2*k) + b*x^(k-1))*y(x) == 0, y, x)}, "
            + "Head(s)===List && Chop(N((y''(x) + (a*x^(2*k) + b*x^(k-1))*y(x)) /. s[[1]] /. "
            + "{a->-1, b->2, k->3, C(1)->6/5, C(2)->7/10, x->7/10}))===0)", //
        "True");
  }

  @Test
  public void testDSolveHermiteRegularAtTheOrigin() {
    // The odd solution of y'' + t*y' + y == 0 is a confluent series in -t^2/2, which evaluates to
    // incomplete gamma functions of it over Sqrt(-t^2): no value at t == 0, so the conditions
    // there could not be fitted. Written with a positive argument it is Erfi, and real.
    check("DSolve({y''(t) + t*y'(t) + y(t) == 0, y(0) == 0, y'(0) == 1}, y(t), t)", //
        "{{y(t)->(Sqrt(Pi/2)*Erfi(t/Sqrt(2)))/E^(t^2/2)}}");
    checkResidualIn("y''(t) + t*y'(t) + y(t) == 0", "y''(t) + t*y'(t) + y(t)",
        "{C(1)->3/7, C(2)->5/11, t->-7/10}");
    // a series which terminates is still the polynomial
    check("DSolve(y''(x) - 2*x*y'(x) + 4*y(x) == 0, y(x), x)", //
        "{{y(x)->C(1)-2*x^2*C(1)+x*C(2)*Hypergeometric1F1(-1/2,3/2,x^2)}}");
  }

  @Test
  public void testDSolveFirstOrderPiecewiseForcing() {
    // A step or a piecewise forcing term used to be given to the first order linear method, whose
    // integral of E^t times it does not close; the failure was returned and the Laplace transform
    // was never asked. Its closed interval 0 <= t <= 1 is also one the transform did not read.
    check(
        "DSolve({y'(t) + y(t) == Piecewise({{2, 0 <= t <= 1}, {0, 1 < t}}, 0), y(0) == 0},"
            + " y(t), t)", //
        "{{y(t)->2-2/E^t-2*HeavisideTheta(-1+t)+2*E^(1-t)*HeavisideTheta(-1+t)}}");
    // 2*(1 - E^(-t)) up to t == 1 and 2*(E - 1)*E^(-t) after
    check("With({s=DSolve({y'(t) + y(t) == Piecewise({{2, 0 <= t <= 1}, {0, 1 < t}}, 0),"
        + " y(0) == 0}, y(t), t)}, Chop(N({y(t) /. s[[1]] /. t -> 1/2, y(t) /. s[[1]] /. t -> 3})"
        + " - N({2*(1 - E^(-1/2)), 2*(E - 1)*E^(-3)})))", //
        "{0,0}");
    // a UnitStep forcing gives a solution with UnitStep
    check("DSolve({y'(t) + y(t) == 2*UnitStep(t) - 2*UnitStep(t - 1), y(0) == 0}, y(t), t)", //
        "{{y(t)->2-2/E^t-2*UnitStep(-1+t)+2*E^(1-t)*UnitStep(-1+t)}}");
    check("LaplaceTransform(Piecewise({{3, 1 > t > 0}}, 0), t, s)", //
        "3/s-3/(E^s*s)");
    // a continuous forcing term is still the linear method's
    check("DSolve(y'(t) + y(t) == Sin(t), y(t), t)", //
        "{{y(t)->C(1)/E^t-Cos(t)/2+Sin(t)/2}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDSolvePiecewiseTrigonometricForcing() {
    // Sin(t) on 0 <= t < Pi resonates with y'' + y, and its transform leaves 1/(1 + s^2)^2, which
    // was not inverted; Sin(2*t) on 0 <= t < Pi/2 needed the transform of Sin(2*(t + Pi/2)).
    checkPiecewiseIVP("y''(t)+y(t)==Piecewise({{Sin(t),0<=t<Pi},{Cos(t),Pi<=t}},0)", //
        "y''(t)+y(t)-Piecewise({{Sin(t),0<=t<Pi},{Cos(t),Pi<=t}},0)", "y(0)==1,y'(0)==0");
    checkPiecewiseIVP("y''(t)+y(t)==Piecewise({{Cos(t),0<=t<Pi/2},{0,Pi/2<=t}},0)", //
        "y''(t)+y(t)-Piecewise({{Cos(t),0<=t<Pi/2}},0)", "y(0)==3,y'(0)==-1");
    checkPiecewiseIVP("y''(t)+2*y'(t)+y(t)==Piecewise({{Sin(2*t),0<=t<Pi/2},{0,Pi/2<=t}},0)", //
        "y''(t)+2*y'(t)+y(t)-Piecewise({{Sin(2*t),0<=t<Pi/2}},0)", "y(0)==1,y'(0)==0");
    // not in any corpus: a phase in the forcing and a repeated quadratic at once
    checkPiecewiseIVP("y''(t)+4*y(t)==Piecewise({{Cos(2*t+1),0<=t<1}},0)", //
        "y''(t)+4*y(t)-Piecewise({{Cos(2*t+1),0<=t<1}},0)", "y(0)==0,y'(0)==1");
  }

  /** The solution of the problem, checked in both pieces and at the initial point. */
  private void checkPiecewiseIVP(String equation, String residual, String conditions) {
    String solve = "s=DSolve({" + equation + "," + conditions + "}, y, t)";
    check("With({" + solve + "}, Head(s)===List && Chop(N({" //
        + residual + " /. s[[1]] /. t->7/10, " //
        + residual + " /. s[[1]] /. t->4, " //
        + "Apply(Subtract, {" + conditions + "}, {1}) /. s[[1]]})) === {0,0,{0,0}})", //
        "True");
  }

  /** {@link #checkResidual} for an equation in <code>t</code>. */
  private void checkResidualIn(String equation, String residual, String point) {
    check(
        "With({s=DSolve(" + equation + ", y, t)}, Head(s)===List && Abs(N((" + residual
            + ") /. s[[1]] /. " + point + ")) < 10^-6)", //
        "True");
  }

  @Test
  public void testDSolveFittedConstantSolvesTheEquation() {
    // A condition can have two solutions for the constant, and only one of them solves the
    // equation. The general solution here is (C(1)*E^x - 1)^2, and y(0) == 1 asks for
    // (C(1) - 1)^2 == 1: C(1) == 0 gives y == 1, whose residual is -4 everywhere, because the
    // squaring introduced it; C(1) == 2 gives the solution. The first root used to be taken.
    check("DSolve({y'(x) - 2*y(x) == 2*Sqrt(y(x)), y(0) == 1}, y(x), x)", //
        "{{y(x)->1-4*E^x+4*E^(2*x)}}");
    checkResidual("{y'(x) - 2*y(x) == 2*Sqrt(y(x)), y(0) == 1}", //
        "y'(x) - 2*y(x) - 2*Sqrt(y(x))", "{x->13/10}");
    // the same with a forcing term: (2 + x)^2 was returned, with a residual of -3.78 at x == 7/10
    checkResidual("{y'(x) - y(x) == x*Sqrt(y(x)), y(0) == 4}", //
        "y'(x) - y(x) - x*Sqrt(y(x))", "{x->7/10}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveConditionAtASingularPoint() {
    // The general solution of these is written with ExpIntegralEi(t), which does not reach t == 0:
    // putting the point in gives Indeterminate from 0*(-Infinity). That is not the condition
    // failing, it is the wrong way to ask, and the limit there says C(2) == 0. One condition and
    // two constants, so one constant stays free, which is right.
    check("DSolve({t*x''(t) + (t - 2)*x'(t) + x(t) == 0, x(0) == 0}, x(t), t)", //
        "{{x(t)->(t^3*C(1))/E^t}}");
    check("DSolve({t*x''(t) + (3*t - 1)*x'(t) + 3*x(t) == 0, x(0) == 0}, x(t), t)", //
        "{{x(t)->(t^2*C(1))/E^(3*t)}}");

    // A condition which no solution meets is still refused: every solution of x'(t) == x(t)/t is
    // zero at the origin, so it cannot be 5 there.
    check("DSolve({x'(t) == x(t)/t, x(0) == 5}, x(t), t)", //
        "DSolve({x'(t)==x(t)/t,x(0)==5},x(t),t)");
    // and the ordinary initial value problems are untouched
    check("DSolve({y''(x) + 4*y(x) == 0, y(0) == 1, y'(0) == 0}, y(x), x)", //
        "{{y(x)->Cos(2*x)}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveExactAfterClearingTheDenominator() {
    // Exact as written, and not exact by the time the solvers see it: the coefficient of y' is
    // cleared of its denominator first, which multiplies the pair by x. The integrating factor
    // which puts that back is 1/x, and the ratio saying so is a function of x alone only after a
    // common factor is cancelled out of it. Both of these were declined for that reason.
    checkResidual("x^3 + y(x)/x + (y(x)^2 + Log(x))*y'(x) == 0", //
        "x^3 + y(x)/x + (y(x)^2 + Log(x))*y'(x)", "{C(1)->7/5, x->7/10}");
    check("DSolve(E^y(x) + Cos(x)*y(x) + (x*E^y(x) + Sin(x))*y'(x) == 0, y(x), x)", //
        "{{y(x)->Log((ProductLog(E^(C(1)*Csc(x))*x*Csc(x))*Sin(x))/x)}}");

    // An exact equation whose first integral is a polynomial in y still answers as it did: the
    // three branches of the cubic, each of which solves the equation.
    check("Length(DSolve(2*x*y(x) + (x^2 + 3*y(x)^2)*y'(x) == 0, y(x), x))", //
        "3");
    checkResidual("2*x*y(x) + (x^2 + 3*y(x)^2)*y'(x) == 0", //
        "2*x*y(x) + (x^2 + 3*y(x)^2)*y'(x)", "{C(1)->7/5, x->13/10}");

    // The first integral of this one mixes y with E^y, so there is nothing explicit to find and it
    // is declined rather than answered implicitly.
    check("FreeQ(DSolve(Cos(x) + Log(y(x)) + (x/y(x) + E^y(x))*y'(x) == 0, y(x), x), Rule)", //
        "True");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveProductLogRelation() {
    // A relation which mixes a linear form with its own logarithm is what a first order equation
    // separates into whenever the denominator shares a factor with the numerator. Nothing
    // algebraic inverts it and ProductLog does, by its definition.
    check("DSolve(y'(x) == (2*y(x) + 3)/(5*y(x) + 7), y(x), x)", //
        "{{y(x)->-3/2-ProductLog(-5/E^(15+4*x-4*C(1)))/10}}");
    // The reciprocal form is the same relation in 1/u, and it is what a homogeneous equation
    // reduces to along y == v*x.
    check("DSolve(y'(x) == (x + 3*y(x))/(x - y(x)), y(x), x)", //
        "{{y(x)->-x+(-2*x)/ProductLog((-2*x)/E^C(1))}}");
    // the shape which already inverted is unchanged
    check("DSolve(y'(t) == Cot(t)*y(t)/(1 + y(t)), y(t), t)", //
        "{{y(t)->ProductLog(E^C(1)*Sin(t))}}");

    // A relation whose exponential is a quintic in y has no explicit solution and is declined
    // rather than answered with one branch of it.
    check("FreeQ(DSolve(y'(x) == (4*y(x) - 3*x)/(2*x - y(x)), y(x), x), Rule)", //
        "True");
  }

  @Test
  public void testDSolveAutonomousSumOfLogarithms() {
    // An autonomous equation separates into the antiderivative of a rational function, which is a
    // sum of logarithms, and nothing inverts that as it stands. Raised to the power which clears
    // the denominators of its coefficients and then exponentiated, the same relation is algebraic
    // in y and is solved outright.
    check("DSolve(y'(x) == E^y(x) - 1, y(x), x)", //
        "{{y(x)->-Log(1+E^(x-C(1)))}}");
    checkResidual("y'(x) == y(x)*(y(x) - 2)*(y(x) - 1)", //
        "y'(x) - y(x)*(y(x) - 2)*(y(x) - 1)", "{C(1)->3/4, x->13/10}");

    // A term which is not a logarithm and not y itself is refused rather than searched for: the
    // repeated root here leaves a 1/y, whose exponential is no more invertible than the sum was,
    // and these are the equations whose answer has to stay implicit.
    check("FreeQ(DSolve(y'(x) == y(x)^2*(y(x)^2 - 1), y(x), x), Rule)", //
        "True");
    check("FreeQ(DSolve(y'(x) == (1 - y(x))^2*y(x)^2, y(x), x), Rule)", //
        "True");

    // and the equations which already inverted are unchanged
    check("DSolve(y'(x) == y(x)*(1 - y(x)), y(x), x)", //
        "{{y(x)->1/(1+C(1)/E^x)}}");
    check("DSolve(y'(x) == y(x), y(x), x)", //
        "{{y(x)->E^x*C(1)}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveSeparableConstantFromTheRelation() {
    // The relation these separate into is a cubic in y, and inverting it puts the constant under a
    // square root and inside a cube root, where solving for it afterwards fails. The condition
    // names it on the relation instead, where it stands on its own, and the cubic is then solved
    // in numbers. Both answers are nested radicals, so what is checked is that they answer the
    // equation and meet the condition.
    checkResidual("{y'(x) == (3*x^2 + 1)/(-6*y(x) + 3*y(x)^2), y(0) == 1}", //
        "y'(x) - (3*x^2 + 1)/(-6*y(x) + 3*y(x)^2)", "{x->7/10}");
    check(
        "With({s = DSolve({y'(x) == (3*x^2 + 1)/(-6*y(x) + 3*y(x)^2), y(0) == 1}, y, x)},"
            + " Abs(N((y(0) /. s[[1]]) - 1)) < 10^-6)", //
        "True");
    checkResidual("{y'(x) == 3*x^2/(-4 + 3*y(x)^2), y(1) == 0}", //
        "y'(x) - 3*x^2/(-4 + 3*y(x)^2)", "{x->13/10}");
    check(
        "With({s = DSolve({y'(x) == 3*x^2/(-4 + 3*y(x)^2), y(1) == 0}, y, x)},"
            + " Abs(N(y(1) /. s[[1]])) < 10^-6)", //
        "True");
    // the general solution is unchanged: it keeps its constant, and both branches of it
    check("Length(DSolve(y'(x) == 3*x^2/(-4 + 3*y(x)^2), y(x), x))", //
        "3");
  }

  @Test
  public void testDSolveFourthOrderInitialValues() {
    // Four conditions determine the four constants of a fourth order equation, but Solve can
    // answer such a system without mentioning a constant which one condition fixes on its own
    // (y(0) == 0 makes C(1) == 0 outright). What it left out is asked about again, rather than the
    // whole problem being refused as unfitted.
    check(
        "DSolve({Derivative(4)[y][x]+8*y''(x)+16*y(x)==0, y(0)==0, y'(0)==0, y''(0)==0, "
            + "Derivative(3)[y][0]==1}, y(x), x)", //
        "{{y(x)->1/16*(-2*x*Cos(2*x)+Sin(2*x))}}");
    check(
        "DSolve({Derivative(4)[y][x]+2*y''(x)+y(x)==E^(2*x), y(0)==0, y'(0)==0, y''(0)==0, "
            + "Derivative(3)[y][0]==0}, y(x), x)", //
        "{{y(x)->1/50*(2*E^(2*x)-2*Cos(x)+10*x*Cos(x)-14*Sin(x)-5*x*Sin(x))}}");
    // the shapes which already worked are unchanged
    check("DSolve({y''(x)+4*y(x)==0, y(0)==1, y'(0)==0}, y(x), x)", //
        "{{y(x)->Cos(2*x)}}");
    check("DSolve({y''(x)+y(x)==Sin(x), y(0)==0, y'(0)==0}, y(x), x)", //
        "{{y(x)->1/2*(-x*Cos(x)+Sin(x))}}");
    check("DSolve({y'(x)+y(x)==0, y(0)==3}, y(x), x)", //
        "{{y(x)->3/E^x}}");
  }

  @Test
  public void testDSolveUndeterminedCoefficients() {
    // A right hand side which is a power of x times an exponential times a sine is answered from a
    // linear system for the coefficients of an ansatz of the same shape, rather than by integrating
    // the basis against it.
    check("DSolve(y''(x)-y(x)==x^2, y(x), x)", //
        "{{y(x)->-2-x^2+C(1)/E^x+E^x*C(2)}}");
    check("DSolve(y''(x)+y'(x)-2*y(x)==E^(3*x), y(x), x)", //
        "{{y(x)->E^(3*x)/10+C(1)/E^(2*x)+E^x*C(2)}}");
    // the forcing function solves the homogeneous equation, so the ansatz carries a power of x:
    // once for a simple root of the characteristic polynomial
    check("DSolve(y''(x)+y(x)==Sin(x), y(x), x)", //
        "{{y(x)->-1/2*x*Cos(x)+C(1)*Cos(x)+C(2)*Sin(x)}}");
    check("DSolve({y''(x)+y(x)==Sin(x), y(0)==0, y'(0)==0}, y(x), x)", //
        "{{y(x)->1/2*(-x*Cos(x)+Sin(x))}}");
    // twice for a double one
    check("DSolve(y''(x)-2*y'(x)+y(x)==E^x, y(x), x)", //
        "{{y(x)->1/2*E^x*x^2+E^x*C(1)+E^x*x*C(2)}}");
    // and the polynomial factor is raised along with it
    check("DSolve(y''(x)+4*y(x)==x*Cos(2*x), y(x), x)", //
        "{{y(x)->1/16*x*Cos(2*x)+C(1)*Cos(2*x)+1/8*x^2*Sin(2*x)+C(2)*Sin(2*x)}}");
    checkResidual("y''(x)+4*y(x)==x*Cos(2*x)", //
        "y''(x)+4*y(x)-x*Cos(2*x)", "{x->13/10, C(1)->7/5, C(2)->2/5}");
    // a right hand side of another shape is left to variation of parameters, as before
    check("DSolve(y''(x)+y(x)==Sec(x), y(x), x)", //
        "{{y(x)->C(1)*Cos(x)+Cos(x)*Log(Cos(x))+x*Sin(x)+C(2)*Sin(x)}}");
  }

  /**
   * Variation of parameters answers this one too, but it spends a minute and a half on the
   * integrals of its basis against the forcing function -- the integrands send a zero test inside
   * the integration into a factorization over the Gaussian rationals -- and the answer it produces
   * carries eleven terms where four will do.
   */
  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveUndeterminedCoefficientsHighFrequency() {
    checkResidual("y''(x)+3*y'(x)+3*y(x)==8*Cos(10*x)+6*Sin(10*x)", //
        "y''(x)+3*y'(x)+3*y(x)-8*Cos(10*x)-6*Sin(10*x)", "{x->13/10, C(1)->7/5, C(2)->2/5}");
  }

  @Test
  public void testDSolveSeparableWithCoefficient() {
    // Separating the variables starts by dividing out the coefficient of y'(x). Without that the
    // method only ever saw equations which were already written as y'(x) == f(x)*g(y), and every
    // one of these was declined.
    check("DSolve((x+1)^2*y'(x) == (1+y(x))^2, y(x), x)", //
        "{{y(x)->-1+1/(1/(1+x)+C(1))}}");
    check("DSolve(2*Sqrt(x)*y'(x) == Cos(y(x))^2, y(x), x)", //
        "{{y(x)->ArcTan(Sqrt(x)+C(1))}}");
    check("DSolve(2*Sqrt(x)*y'(x) == Sqrt(1-y(x)^2), y(x), x)", //
        "{{y(x)->Sin(Sqrt(x)+C(1))}}");
    // a right hand side which arrives as a sum has to be factored before it sorts into an x part
    // and a y part
    check("DSolve(x^2*y'(x) == 1-x^2+y(x)^2-x^2*y(x)^2, y(x), x)", //
        "{{y(x)->-Tan(1/x+x-C(1))}}");
    checkResidual("(x+1)^2*y'(x) == (1+y(x))^2", //
        "(x+1)^2*y'(x) - (1+y(x))^2", "{x->13/10, C(1)->7/5}");
    checkResidual("x^2*y'(x) == 1-x^2+y(x)^2-x^2*y(x)^2", //
        "x^2*y'(x) - (1-x^2+y(x)^2-x^2*y(x)^2)", "{x->13/10, C(1)->7/5}");
    // a root of a product of the two variables is a single factor as it stands, and separates
    // only once it is written as a product of two roots
    check("DSolve(y'(x) == 3*Sqrt(y(x)*x), y(x), x)", //
        "{{y(x)->x^3+x^(3/2)*C(1)+C(1)^2/4}}");
    checkResidual("y'(x) == 3*Sqrt(y(x)*x)", //
        "y'(x) - 3*Sqrt(y(x)*x)", "{x->13/10, C(1)->7/5}");
    // the equations the homogeneous reduction answers keep their answers
    check("DSolve(y'(x) == (x+y(x))/x, y(x), x)", //
        "{{y(x)->x*C(1)+x*Log(x)}}");
    check("DSolve(x*y'(x) == y(x) + Sqrt(x^2+y(x)^2), y(x), x)", //
        "{{y(x)->x*Sinh(C(1)+Log(x))}}");
  }

  @Test
  public void testDSolveEulerShiftedCentre() {
    // A Cauchy-Euler equation need not be centred at 0; the centre is read off the leading
    // coefficient as x - n*c(n)/c(n)'.
    check("DSolve((x+1)^2*y''(x) - 3*(x+1)*y'(x) + 3*y(x) == 0, y(x), x)", //
        "{{y(x)->C(1)+x*C(1)+C(2)+3*x*C(2)+3*x^2*C(2)+x^3*C(2)}}");

    checkResidual("(x+1)^2*y''(x) - 3*(x+1)*y'(x) + 3*y(x) == x^2",
        "(x+1)^2*y''(x) - 3*(x+1)*y'(x) + 3*y(x) - x^2", "{C(1)->7/5, C(2)->3/4, x->13/10}");
  }

  @Test
  public void testDSolveCoefficientNormalization() {
    // Solved for the highest derivative the equation has a rational right hand side; multiplying
    // by the denominators makes it the Cauchy-Euler equation x^3*y'''(x) - 24*y(x) == 24*x.
    checkResidual("y'''(x) == (24*x + 24*y(x))/x^3", "y'''(x) - (24*x + 24*y(x))/x^3",
        "{C(1)->7/5, C(2)->3/4, C(3)->2/3, x->13/10}");

    // Every coefficient carries a factor of x; dividing it out leaves constant coefficients.
    checkResidual("x*y'''(x) + 2*x*y''(x) - x*y'(x) - 2*x*y(x) == 1",
        "x*y'''(x) + 2*x*y''(x) - x*y'(x) - 2*x*y(x) - 1",
        "{C(1)->7/5, C(2)->3/4, C(3)->2/3, x->13/10}");

    check("DSolve(x*y''(x) + 3*x*y'(x) + 2*x*y(x) == 1, y(x), x)", //
        "{{y(x)->C(1)/E^(2*x)+C(2)/E^x+ExpIntegralEi(x)/E^x-ExpIntegralEi(2*x)/E^(2*x)}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveSecondOrderSymmetry() {
    // A projective symmetry: the coordinates in which it is a translation reduce the equation to
    // one of the first order.
    check("DSolve(x^3*y''(x) == (y(x) - x*y'(x))^2, y(x), x)", //
        "{{y(x)->x*C(1)+x*Log(x)-x*Log(1+x*C(2))}}");

    check("DSolve(y''(x) == (x*y'(x) - y(x))^2/x^3, y(x), x)", //
        "{{y(x)->x*C(1)+x*Log(x)-x*Log(1+x*C(2))}}");

    // A scaling symmetry. The coefficient of the second derivative depends on y here.
    check("DSolve(2*x^2*y''(x)*y(x) + y(x)^2 == x^2*y'(x)^2, y(x), x)", //
        "{{y(x)->E^C(1)*x*C(2)^2+2*E^C(1)*x*C(2)*Log(x)+E^C(1)*x*Log(x)^2}}");

    checkResidual("x^2*(x + y(x))*y''(x) == (x*y'(x) - y(x))^2",
        "x^2*(x + y(x))*y''(x) - (x*y'(x) - y(x))^2", "{C(1)->7/5, C(2)->3/4, x->13/10}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveSecondOrderSymmetryFamilies() {
    // The same symmetry with other coefficients, so that the method is not fitted to one equation.
    for (int k : new int[] {1, 2, 3, -1, -2}) {
      checkResidual("x^3*y''(x) == " + k + "*(y(x) - x*y'(x))^2",
          "x^3*y''(x) - " + k + "*(y(x) - x*y'(x))^2", "{C(1)->7/5, C(2)->3/4, x->13/10}");
    }
    for (int m : new int[] {2, 3, -1}) {
      checkResidual(m + "*x^2*y''(x)*y(x) + y(x)^2 == x^2*y'(x)^2",
          m + "*x^2*y''(x)*y(x) + y(x)^2 - x^2*y'(x)^2", "{C(1)->7/5, C(2)->3/4, x->13/10}");
    }
  }

  @Test
  public void testDSolveSymmetryLeavesLinearAlone() {
    // A linear equation of the second order has an eight dimensional symmetry algebra, so the
    // search would always succeed and answer nothing the methods before it do not own. It is not
    // asked.
    check("DSolve(y''(x) + y(x) == 0, y(x), x)", //
        "{{y(x)->C(1)*Cos(x)+C(2)*Sin(x)}}");
    check("DSolve(y''(x) - x*y(x) == 0, y(x), x)", //
        "{{y(x)->AiryAi(x)*C(1)+AiryBi(x)*C(2)}}");
  }

  @Test
  public void testDSolveSystemAutonomous() {
    // The variable does not appear, so the curve the solutions trace out satisfies one equation
    // for one unknown, and knowing it turns the first equation into another. This is the one
    // system solver here which answers a nonlinear system.
    check("DSolve({x'(t) == y(t), y'(t) == y(t)^2/x(t)}, {x(t), y(t)}, t)", //
        "{{x(t)->E^(t*C(2))*C(1),y(t)->E^(t*C(2))*C(1)*C(2)}}");

    check("DSolve({x'(t) == -1/y(t), y'(t) == 1/x(t)}, {x(t), y(t)}, t)", //
        "{{x(t)->C(1)/E^(t/C(2)),y(t)->(E^(t/C(2))*C(2))/C(1)}}");

    check("DSolve({x'(t) == 1/y(t), y'(t) == 1/x(t)}, {x(t), y(t)}, t)", //
        "{{x(t)->-Sqrt(-C(1)+(2*t)/C(2)),y(t)->-Sqrt(-C(1)+(2*t)/C(2))*C(2)}}");

    // The curve here carries a root, which makes the equation for the variable one the cascade
    // rarely answers, so this declines rather than spending the time.
    check("DSolve({x'(t) == y(t)/(x(t)-y(t)), y'(t) == x(t)/(x(t)-y(t))}, {x(t), y(t)}, t)", //
        "DSolve({x'(t)==y(t)/(x(t)-y(t)),y'(t)==x(t)/(x(t)-y(t))},{x(t),y(t)},t)");
  }

  @Test
  public void testDSolveSystemVariableCoefficients() {
    // A rotation whose radius grows: the matrix is (1/t)*I plus a constant one, so it commutes
    // with its own integral and has an exponential.
    check("DSolve({x'(t) == x(t)/t + y(t), y'(t) == -x(t) + y(t)/t}, {x(t), y(t)}, t)", //
        "{{x(t)->t*C(1)*Cos(t)+t*C(2)*Sin(t),y(t)->t*C(2)*Cos(t)-t*C(1)*Sin(t)}}");

    // A constant matrix with a scalar function in front of it.
    check(
        "With({s=DSolve({t*x'(t) + y(t) == 0, t*y'(t) + x(t) == 0}, {x, y}, t)}, "
            + "Head(s)===List && Max(Abs(N({t*x'(t) + y(t), t*y'(t) + x(t)} /. s[[1]] /. "
            + "{C(1)->7/5, C(2)->3/4, t->13/10}))) < 10^-6)", //
        "True");

    // The same shape with a forcing term.
    check("With({s=DSolve({t*x'(t) + 2*x(t) - 2*y(t) == t, t*y'(t) + x(t) + 5*y(t) == t^2}, "
        + "{x, y}, t)}, Head(s)===List && "
        + "Max(Abs(N({t*x'(t) + 2*x(t) - 2*y(t) - t, t*y'(t) + x(t) + 5*y(t) - t^2} /. s[[1]] /. "
        + "{C(1)->7/5, C(2)->3/4, t->13/10}))) < 10^-6)", //
        "True");

    // A multiple of the identity plus a multiple of one constant matrix, both depending on t.
    check("With({s=DSolve({x'(t) == -x(t) + t*y(t), y'(t) == t*x(t) - y(t)}, {x, y}, t)}, "
        + "Head(s)===List && Max(Abs(N({x'(t) + x(t) - t*y(t), y'(t) - t*x(t) + y(t)} /. s[[1]] "
        + "/. {C(1)->7/5, C(2)->3/4, t->13/10}))) < 10^-6)", //
        "True");

    check(
        "With({s=DSolve({x'(t) == x(t)*Cos(t) - Sin(t)*y(t), y'(t) == x(t)*Sin(t) "
            + "+ y(t)*Cos(t)}, {x, y}, t)}, Head(s)===List && "
            + "Max(Abs(N({x'(t) - x(t)*Cos(t) + Sin(t)*y(t), y'(t) - x(t)*Sin(t) - y(t)*Cos(t)} "
            + "/. s[[1]] /. {C(1)->7/5, C(2)->3/4, t->13/10}))) < 10^-6)", //
        "True");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveSystemHigherOrder() {
    // Carrying the first derivatives as unknowns of their own turns these into first order
    // systems, which is the shape the matrix engine solves.
    check(
        "With({s=DSolve({x''(t) == 4*y(t), y''(t) == 4*x(t)}, {x, y}, t)}, Head(s)===List && "
            + "Max(Abs(N({x''(t) - 4*y(t), y''(t) - 4*x(t)} /. s[[1]] /. "
            + "{C(1)->7/5, C(2)->3/4, C(3)->2/3, C(4)->5/6, t->13/10}))) < 10^-6)", //
        "True");

    // The two unknowns need not be differentiated equally often.
    check(
        "With({s=DSolve({x''(t) + x'(t) + y'(t) - 2*y(t) == 0, x'(t) + x(t) - y'(t) == 0}, "
            + "{x, y}, t)}, Head(s)===List && "
            + "Max(Abs(N({x''(t) + x'(t) + y'(t) - 2*y(t), x'(t) + x(t) - y'(t)} /. s[[1]] /. "
            + "{C(1)->7/5, C(2)->3/4, C(3)->2/3, t->13/10}))) < 10^-6)", //
        "True");

    // With a forcing term the particular solution comes from variation of parameters.
    check("With({s=DSolve({x''(t) == 4*y(t) + E^t, y''(t) == 4*x(t) - E^t}, {x, y}, t)}, "
        + "Head(s)===List && Max(Abs(N({x''(t) - 4*y(t) - E^t, y''(t) - 4*x(t) + E^t} /. s[[1]] "
        + "/. {C(1)->7/5, C(2)->3/4, C(3)->2/3, C(4)->5/6, t->13/10}))) < 10^-6)", //
        "True");

    // Two equations of the second order carry four arbitrary constants.
    check(
        "Length(Union(Cases(DSolve({x''(t) == 2*x(t) - 3*y(t), y''(t) == x(t) - 2*y(t)}, "
            + "{x, y}, t), C(_), Infinity)))", //
        "4");
  }

  /**
   * A coefficient which is a sum, as in <code>y'(x) == (1+x)*y(x)</code>. Reading the coefficient
   * of the unknown off the equation and subtracting it back leaves nothing, but only once the
   * difference is expanded; unexpanded it still mentions the unknown, which used to be read as a
   * forcing term that is not free of it, and the equation went past the linear and Bernoulli
   * methods to the ones which cannot answer it.
   */
  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveFirstOrderSummedCoefficient() {
    check("DSolve(y'(x) == (1+x)*y(x), y(x), x)", //
        "{{y(x)->E^(x+x^2/2)*C(1)}}");
    check("DSolve(y'(x) == (k-x^2)*y(x), y(x), x)", //
        "{{y(x)->E^(k*x-x^3/3)*C(1)}}");
    check("DSolve(y'(x) == (Sin(x)+1)*y(x), y(x), x)", //
        "{{y(x)->E^(x-Cos(x))*C(1)}}");
    check("DSolve(y'(x) == (2/x+1/x^2)*y(x), y(x), x)", //
        "{{y(x)->(x^2*C(1))/E^(1/x)}}");

    // with a forcing term, and the same coefficient
    check("DSolve(y'(x) + (1+x)*y(x) == 1+x, y(x), x)", //
        "{{y(x)->1+C(1)/E^(x+x^2/2)}}");
    check("DSolve(y'(x) == (1+1/x)*y(x) + x, y(x), x)", //
        "{{y(x)->-x+E^x*x*C(1)}}");

    // Bernoulli reads its coefficient the same way
    checkResidual("y'(x) == (1+x)*y(x) + x*y(x)^3", //
        "y'(x) - (1+x)*y(x) - x*y(x)^3", "{C(1)->7/5, x->13/10}");

    // a coefficient which is one term is unchanged
    check("DSolve(y'(x) == 2*x*y(x)^2, y(x), x)", //
        "{{y(x)->1/(-x^2-C(1))}}");
    check("DSolve(y'(x) == -x^2*y(x), y(x), x)", //
        "{{y(x)->C(1)/E^(x^3/3)}}");

    // no elementary antiderivative for the forcing term: it stays as an inert integral
    check("DSolve(y'(x) == (2-x^2)*y(x) + x, y(x), x)", //
        "{{y(x)->E^(2*x-x^3/3)*C(1)+E^(2*x-x^3/3)*Inactive(Integrate)[K(1)/E^(2*K(1)-K(1)^\n" //
            + "3/3),{K(1),1,x}]}}");
  }

  /**
   * A change of variable writes the coefficients in the new variable through the inverse of the
   * substitution, so the solution can come back with the round trip still in it.
   */
  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveChangeOfVariableUndoesTheRoundTrip() {
    // The coefficients here become rational in t == Tan(x), and the solution in t carries
    // ArcTan(t); putting Tan(x) back left ArcTan(Tan(x)) standing, which is a sawtooth rather than
    // the x it stands for, and no method after this one could work with it.
    check(
        "FreeQ(DSolve(Sin(x)*y''(x) + (2*Sin(x) - Cos(x))*y'(x) + (Sin(x) - Cos(x))*y(x) == 0,"
            + " y(x), x), ArcTan)", //
        "True");
    checkResidual("Sin(x)*y''(x) + (2*Sin(x) - Cos(x))*y'(x) + (Sin(x) - Cos(x))*y(x) == 0", //
        "Sin(x)*y''(x) + (2*Sin(x) - Cos(x))*y'(x) + (Sin(x) - Cos(x))*y(x)",
        "{C(1)->3/7, C(2)->5/11, x->13/10}");
    // and with that out of the way variation of parameters can use the basis, which it could not
    // while the answer was a sawtooth
    checkResidual("Sin(x)*y''(x) + (2*Sin(x) - Cos(x))*y'(x) + (Sin(x) - Cos(x))*y(x) == E^(-x)", //
        "Sin(x)*y''(x) + (2*Sin(x) - Cos(x))*y'(x) + (Sin(x) - Cos(x))*y(x) - E^(-x)",
        "{C(1)->3/7, C(2)->5/11, x->13/10}");
  }

  /**
   * Weber's equation, reached by removing the first derivative from an equation whose coefficients
   * are a linear and a quadratic polynomial.
   */
  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveWeber() {
    check("DSolve(y''(x) + 3*x*y'(x) + (2*x^2 + 4)*y(x) == 0, y(x), x)", //
        "{{y(x)->-C(1)/E^x^2+(x^2*C(1))/E^x^2+(-x*C(2))/(2*E^(x^2/2))+(-Sqrt(Pi/2)*C(2)*Erfi(x/Sqrt(\n2)))/(2*E^x^2)+(Sqrt(Pi/2)*x^2*C(2)*Erfi(x/Sqrt(2)))/(2*E^x^2)}}");
    checkResidual("y''(x) + 3*x*y'(x) + (2*x^2 + 4)*y(x) == 0", //
        "y''(x) + 3*x*y'(x) + (2*x^2 + 4)*y(x)", "{C(1)->7/5, C(2)->3/4, x->13/10}");
    // one whose Gaussian is complex, so that both solutions are written with the same one
    checkResidual("y''(x) + 2*x*y'(x) + (2*x^2 + 3)*y(x) == 0", //
        "y''(x) + 2*x*y'(x) + (2*x^2 + 3)*y(x)", "{C(1)->7/5, C(2)->3/4, x->13/10}");
    // the potential without its quadratic part is Airy's equation and still goes there
    check("DSolve(y''(x) == x*y(x), y(x), x)", //
        "{{y(x)->AiryAi(x)*C(1)+AiryBi(x)*C(2)}}");
  }

  /**
   * Whittaker's equation, whose potential has one double pole and a constant term. The Bessel row
   * takes the same potential without the <code>1/x</code> term, so what reaches this is what that
   * one did not want.
   */
  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveWhittaker() {
    checkResidual("y''(x) + (-1/4 + k/x + (1/4-m^2)/x^2)*y(x) == 0", //
        "y''(x) + (-1/4 + k/x + (1/4-m^2)/x^2)*y(x)",
        "{C(1)->7/5, C(2)->3/4, k->3/10, m->7/10, x->13/10}");
    // the same equation multiplied through, which is how the corpus writes it
    checkResidual("x^2*y''(x) + (c*x^2 + b*x + a)*y(x) == 0", //
        "x^2*y''(x) + (c*x^2 + b*x + a)*y(x)",
        "{C(1)->7/5, C(2)->3/4, a->-3/10, b->1/5, c->-1/10, x->13/10}");
    check(
        "FreeQ(DSolve(y''(x) + (-1/4 + k/x + (1/4-m^2)/x^2)*y(x) == 0, y(x), x),"
            + " Hypergeometric1F1)", //
        "False");

    // Twice the order is a whole number here, so the two series are one: the second has a lower
    // parameter of 1-2*m and does not exist. The other confluent function takes its place, and is
    // a second solution for every order.
    check("DSolve(y''(x) + (-1/4 + 2/x - 3/(4*x^2))*y(x) == 0, y(x), x)", //
        "{{y(x)->(x^(3/2)*C(1)*Hypergeometric1F1(-1/2,3,x))/E^(x/2)+(x^(3/2)*C(2)*HypergeometricU(-\n"
            + "1/2,3,x))/E^(x/2)}}");
    checkResidual("y''(x) + (-1/4 + 2/x - 3/(4*x^2))*y(x) == 0", //
        "y''(x) + (-1/4 + 2/x - 3/(4*x^2))*y(x)", "{C(1)->7/5, C(2)->3/4, x->13/10}");
    // and the two of them are a basis rather than one solution twice
    check(
        "N(Wronskian({x^(3/2)*Hypergeometric1F1(-1/2,3,x)/E^(x/2),"
            + " x^(3/2)*HypergeometricU(-1/2,3,x)/E^(x/2)}, x) /. x -> 13/10) != 0", //
        "True");

    // A potential which is a simple pole and a constant is this equation with the double pole
    // missing, so the order is 1/2 and the second solution is again the other function.
    checkResidual("(10 - 2*x)*y''(x) + (x + 1)*y(x) == 0", //
        "(10 - 2*x)*y''(x) + (x + 1)*y(x)", "{C(1)->7/5, C(2)->3/4, x->13/10}");
    // and one which is a simple pole and a double pole, with no constant part, is Bessel's
    check("DSolve(4*x^2*y''(x) + (4*x + 1)*y(x) == 0, y(x), x)", //
        "{{y(x)->Sqrt(x)*BesselJ(0,2*Sqrt(x))*C(1)+Sqrt(x)*BesselY(0,2*Sqrt(x))*C(2)}}");
    // a potential with no 1/x term belongs to the Bessel row above and still goes there
    check("DSolve(y''(x) + (1 + (1/4-m^2)/x^2)*y(x) == 0, y(x), x)", //
        "{{y(x)->Sqrt(x)*BesselJ(Sqrt(m^2),x)*C(1)+Sqrt(x)*BesselY(Sqrt(m^2),x)*C(2)}}");
  }

  /**
   * The hypergeometric equation about two finite singular points which are not <code>0</code> and
   * <code>1</code>, which is what Gegenbauer's and Jacobi's equations are once the degree is left
   * symbolic.
   */
  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveFuchsian() {
    checkResidual("(1-x^2)*y''(x) - (2*a+1)*x*y'(x) + n*(n+2*a)*y(x) == 0", //
        "(1-x^2)*y''(x) - (2*a+1)*x*y'(x) + n*(n+2*a)*y(x)",
        "{C(1)->7/5, C(2)->3/4, a->3/10, n->7/10, x->3/10}");
    checkResidual("(1-x^2)*y''(x) + (b-a-(a+b+2)*x)*y'(x) + n*(n+a+b+1)*y(x) == 0", //
        "(1-x^2)*y''(x) + (b-a-(a+b+2)*x)*y'(x) + n*(n+a+b+1)*y(x)",
        "{C(1)->7/5, C(2)->3/4, a->3/10, b->1/5, n->7/10, x->3/10}");
    checkResidual("(x^2-1)*y''(x) + (a*x+b)*y'(x) + c*y(x) == 0", //
        "(x^2-1)*y''(x) + (a*x+b)*y'(x) + c*y(x)",
        "{C(1)->7/5, C(2)->3/4, a->3/10, b->1/5, c->7/10, x->3/10}");
    // a singular point which is a parameter of the equation
    checkResidual("x*(a0+x)*y''(x) + (b1*x+a1)*y'(x) + a2*y(x) == 0", //
        "x*(a0+x)*y''(x) + (b1*x+a1)*y'(x) + a2*y(x)",
        "{C(1)->7/5, C(2)->3/4, a0->-2, a1->1/5, a2->7/10, b1->3/10, x->13/10}");
    check(
        "FreeQ(DSolve((1-x^2)*y''(x) - (2*a+1)*x*y'(x) + n*(n+2*a)*y(x) == 0, y(x), x),"
            + " Integrate)", //
        "True");

    // one finite singular point is a confluent equation, which the rows above answer and this one
    // is not asked about; its normal form is y'' == (-x + 3/(4*x^2))*y, whose solutions WMA writes
    // with the derivatives of Airy's functions
    check("DSolve(x^2*y''(x) + x*y'(x) + (x^3-1)*y(x) == 0, y(x), x)", //
        "{{y(x)->(AiryAiPrime((-1)^(1/3)*x)*C(1))/x+(AiryBiPrime((-1)^(1/3)*x)*C(2))/x}}");
  }

  /**
   * The same equation with singular points which are irrational, which used to be refused before
   * the change of variable was even tried.
   */
  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveFuchsianWithIrrationalPoles() {
    // singular at +-I*Sqrt(2)
    checkResidual("(x^2 + 2)*y''(x) - x*y'(x) + 4*y(x) == 0", //
        "(x^2 + 2)*y''(x) - x*y'(x) + 4*y(x)", "{C(1)->3/7, C(2)->5/11, x->13/10}");
    checkResidual("(x^2 + 2)*y''(x) - x*y'(x) + 4*y(x) == 0", //
        "(x^2 + 2)*y''(x) - x*y'(x) + 4*y(x)", "{C(1)->3/7, C(2)->5/11, x->-23/10}");
    // singular at +-I/Sqrt(3)
    checkResidual("(3*x^2 + 1)*y''(x) - 2*x*y'(x) + 4*y(x) == 0", //
        "(3*x^2 + 1)*y''(x) - 2*x*y'(x) + 4*y(x)", "{C(1)->3/7, C(2)->5/11, x->13/10}");
    // an initial value problem, with the conditions met
    check(
        "With({s=DSolve({(x^2 + 2)*y''(x) - x*y'(x) + 4*y(x) == 0, y(0) == -1, y'(0) == 3},"
            + " y(x), x)}, Abs(N(y(x) /. s[[1]] /. x -> 0) + 1) < 10^-6"
            + " && Abs(N(D(y(x) /. s[[1]], x) /. x -> 0) - 3) < 10^-6)", //
        "True");
  }

  /**
   * The same equation with its two singular points a conjugate pair, which used to be declined: the
   * answer was checked between the poles, and between a conjugate pair there is nothing but
   * imaginary numbers.
   */
  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveFuchsianWithConjugatePoles() {
    check("Head(DSolve((x^2 + 1)*y''(x) + x*y'(x) + y(x) == 0, y(x), x))", //
        "List");
    // checked on the real axis, where the equation is regular everywhere, and on both sides of
    // the origin
    checkResidual("(x^2 + 1)*y''(x) + x*y'(x) + y(x) == 0", //
        "(x^2 + 1)*y''(x) + x*y'(x) + y(x)", "{C(1)->3/7, C(2)->5/11, x->13/10}");
    checkResidual("(x^2 + 1)*y''(x) + x*y'(x) + y(x) == 0", //
        "(x^2 + 1)*y''(x) + x*y'(x) + y(x)", "{C(1)->3/7, C(2)->5/11, x->-23/10}");
    // and the two of them are a basis rather than one solution twice
    check(
        "With({b=DSolve((x^2 + 1)*y''(x) + x*y'(x) + y(x) == 0, y(x), x)[[1]]},"
            + " N(Wronskian({y(x) /. b /. {C(1)->1, C(2)->0}, y(x) /. b /. {C(1)->0, C(2)->1}}, x)"
            + " /. x -> 13/10) != 0)", //
        "True");
    // an equation whose poles are real is still checked between them
    check("DSolve(x*(x - 1)*y''(x) + (3*x - 1)*y'(x) + y(x) == 0, y(x), x)", //
        "{{y(x)->C(1)/(1-x)+(C(2)*Log(x))/(1-x)}}");
  }

  /**
   * An equation which is Airy's or Bessel's only once its first derivative has been taken out of it
   * by <code>y == Exp(-Integrate(p/2))*z</code>.
   */
  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveNormalFormPrePass() {
    check("DSolve(y''(x) + 2*y'(x) + (1-x)*y(x) == 0, y(x), x)", //
        "{{y(x)->(AiryAi(x)*C(1))/E^x+(AiryBi(x)*C(2))/E^x}}");
    check("DSolve(y''(x) - 2*x*y'(x) + (x^2-1)*y(x) == 0, y(x), x)", //
        "{{y(x)->E^(x^2/2)*C(1)+E^(x^2/2)*x*C(2)}}");
    checkResidual("y''(x) + (2/x)*y'(x) + y(x) == 0", //
        "y''(x) + (2/x)*y'(x) + y(x)", "{C(1)->7/5, C(2)->3/4, x->13/10}");
  }

  /**
   * Nonlinear equations of the second order which can be integrated once, leaving a first order
   * equation the cascade then solves. The method above is the first order one, which multiplies an
   * equation into an exact one rather than integrating it.
   */
  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveSecondOrderIntegratingFactor() {
    checkResidual("y(x)*y'(x) + y''(x) == 1", //
        "y(x)*y'(x) + y''(x) - 1", "{C(1)->7/5, C(2)->3/4, x->13/10}");
    checkResidual("y''(x) - y(x)*y'(x) == 6", //
        "y''(x) - y(x)*y'(x) - 6", "{C(1)->7/5, C(2)->3/4, x->13/10}");
    checkResidual("y''(x) == a*(1 + 2*y(x)*y'(x))", //
        "y''(x) - a*(1 + 2*y(x)*y'(x))", "{C(1)->7/5, C(2)->3/4, a->3/10, x->13/10}");
    check("DSolve(y''(x) + 2*y(x)*y'(x) == 0, y(x), x)", //
        "{{y(x)->Sqrt(C(1))*Tanh(x*Sqrt(C(1))+Sqrt(C(1))*C(2))}}");

    // the factor of the second kind, which is a solution of a linear equation in x times a
    // function of y
    check("DSolve(y(x)*y''(x) - y'(x)^2 + 2*x*y(x)^2 == 0, y(x), x)", //
        "{{y(x)->E^(-x^3/3+x*C(1)+C(2))}}");
    check("DSolve(y(x)*y''(x) == y'(x)^2, y(x), x)", //
        "{{y(x)->E^(x*C(1))*C(2)}}");

    // a linear equation has one too, and the methods for those answer it better
    check("DSolve(y''(x) + y(x) == 0, y(x), x)", //
        "{{y(x)->C(1)*Cos(x)+C(2)*Sin(x)}}");
    check("DSolve(y''(x) + (2/x)*y'(x) + y(x) == 0, y(x), x)", //
        "{{y(x)->(C(1)*Cos(x))/x+(-C(2)*Sin(x))/x}}");
    // and an equation with no y in it is reduced in order rather than integrated
    check("DSolve(y''(x) == y'(x)^3, y(x), x)", //
        "{{y(x)->Sqrt(-2*x-C(1))+C(2)},{y(x)->-Sqrt(-2*x-C(1))+C(2)}}");
  }

  /**
   * First order equations which a shift of the unknown turns into a quadrature:
   * <code>y' == -phi'/c + g(x)*(phi(x) + c*y)^p</code> under <code>u == phi + c*y</code>.
   */
  @Test
  @Tag(TestTags.SLOW)
  public void testDSolvePolynomialShift() {
    check("DSolve(y'(x) == -1 + x*Sqrt(x + y(x)), y(x), x)", //
        "{{y(x)->-x+x^4/16+1/4*x^2*C(1)+C(1)^2/4}}");
    checkResidual("y'(x) == -1 + x*Sqrt(x + y(x))", //
        "y'(x) + 1 - x*Sqrt(x + y(x))", "{C(1)->7/5, x->13/10}");
    checkResidual("y'(x) == -2*x + (x^2 + y(x))^(1/3)", //
        "y'(x) + 2*x - (x^2 + y(x))^(1/3)", "{C(1)->7/5, x->13/10}");

    // the coefficient of the unknown under the root has to be a constant, or the substitution
    // puts the unknown back into the equation instead of taking it out
    check("Head(DSolve(y'(x) == (x + 1 + 2*Sqrt(4*x^2*y(x) + 1)*x^3)/(2*x^3*(x + 1)), y(x), x))", //
        "DSolve");
    // and what is under it has to be of the first degree in the unknown
    check("Head(DSolve(y'(x) == Sqrt(x + y(x)^2), y(x), x))", //
        "DSolve");
    // an equation with no such power is left to the methods below, which answer this one
    check("DSolve(y'(x) == 2*x*y(x)^2, y(x), x)", //
        "{{y(x)->1/(-x^2-C(1))}}");
  }

  /**
   * Inverting a periodic function writes a whole number into the answer to choose a branch, and
   * every value of it names the same solution. Left standing it is indistinguishable from a
   * constant the conditions were supposed to determine.
   */
  @Test
  public void testDSolvePrincipalBranch() {
    check("DSolve({y'(x) == 1 + y(x)^2, y(0) == 0}, y(x), x)", //
        "{{y(x)->Tan(x)}}");
    check("DSolve({y'(x) == 1 + y(x)^2, y(0) == 1}, y(x), x)", //
        "{{y(x)->Tan(Pi/4+x)}}");
    check("DSolve({y'(x) == 6*E^(2*x - y(x)), y(0) == 0}, y(x), x)", //
        "{{y(x)->Log(-2+3*E^(2*x))}}");
    // and the general solution of it keeps its arbitrary constant rather than a branch index
    check("DSolve(y'(x) == 6*E^(2*x - y(x)), y(x), x)", //
        "{{y(x)->Log(3*E^(2*x)+C(1))}}");
    // the general solution of the same equations keeps its arbitrary constant
    check("DSolve(y'(x) == 1 + y(x)^2, y(x), x)", //
        "{{y(x)->Tan(x+C(1))}}");
    check("DSolve(v'(x) == E^v(x), v(x), x)", //
        "{{v(x)->-Log(-x-C(1))}}");

    // The condition can be met, and used to be answered with y(x) -> Undefined and then refused:
    // solving the general solution for its constant is what failed, not the problem. Naming the
    // constant on the separated relation instead gives (1 + 2*x/3)^(3/2), which is the answer.
    check("DSolve({y'(x) == y(x)^(1/3), y(0) == 1}, y(x), x)", //
        "{{y(x)->Sqrt(1+2/3*x)+2/3*Sqrt(1+2/3*x)*x}}");
    checkResidual("{y'(x) == y(x)^(1/3), y(0) == 1}", //
        "y'(x) - y(x)^(1/3)", "{x->13/10}");
    checkResidual("{y'(x) == y(x)^(1/3), y(0) == 0}", //
        "y'(x) - y(x)^(1/3)", "{x->13/10}");
  }

  /**
   * A homogeneous equation whose reduction leaves a radical. Substituting <code>y == v*x</code>
   * makes the right side a function of <code>v</code> alone, but only where <code>x</code> is
   * positive does the radical say so.
   */
  @Test
  public void testDSolveHomogeneousRadical() {
    checkResidual("y'(x)*x == y(x) + Sqrt(x^2+y(x)^2)", //
        "y'(x)*x - y(x) - Sqrt(x^2+y(x)^2)", "{C(1)->7/5, x->13/10}");
    checkResidual("y'(x)*x == y(x) + 2*Sqrt(y(x)*x)", //
        "y'(x)*x - y(x) - 2*Sqrt(y(x)*x)", "{C(1)->7/5, x->13/10}");
    checkResidual("y(x)*y'(x)*x == y(x)^2 + x*Sqrt(4*x^2+y(x)^2)", //
        "y(x)*y'(x)*x - y(x)^2 - x*Sqrt(4*x^2+y(x)^2)", "{C(1)->7/5, x->13/10}");
    // this one has no radical in it, and answers now because the inversion of its reduced
    // equation no longer carries the branch of a logarithm
    checkResidual("x^2*y'(x) == y(x)*x + x^2*E^(y(x)/x)", //
        "x^2*y'(x) - y(x)*x - x^2*E^(y(x)/x)", "{C(1)->7/5, x->13/10}");

    // the ones which never needed it keep their answers
    check("DSolve(y'(x) == (x+y(x))/x, y(x), x)", //
        "{{y(x)->x*C(1)+x*Log(x)}}");
    check("DSolve(y'(x) == (x^2+y(x)^2)/(x*y(x)), y(x), x)", //
        "{{y(x)->-Sqrt(x^2*C(1)+2*x^2*Log(x))},{y(x)->Sqrt(x^2*C(1)+2*x^2*Log(x))}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveChangeOfVariable() {
    // Under t == Cos(x) this is Legendre's equation, which the rows above then recognize.
    for (int k : new int[] {1, 2, 3, 4}) {
      int degree = k * (k + 1);
      checkResidual("y''(x) + Cot(x)*y'(x) + " + degree + "*y(x) == 0",
          "y''(x) + Cot(x)*y'(x) + " + degree + "*y(x)", "{C(1)->7/5, C(2)->3/4, x->13/10}");
    }

    // The same equation multiplied through by Sin(x).
    for (int m : new int[] {1, 2, 3}) {
      int degree = m * (m + 1);
      checkResidual("y''(x)*Sin(x) + y'(x)*Cos(x) + " + degree + "*y(x)*Sin(x) == 0",
          "y''(x)*Sin(x) + y'(x)*Cos(x) + " + degree + "*y(x)*Sin(x)",
          "{C(1)->7/5, C(2)->3/4, x->13/10}");
    }

    // Nothing of this kind makes these coefficients rational, but z == Pi/4-x/2 turns the equation
    // into a Mathieu equation with a == 0 and q == -2.
    check("DSolve(y''(x) + Sin(x)*y(x) == 0, y(x), x)", //
        "{{y(x)->C(1)*MathieuC(0,-2,Pi/4-x/2)-C(2)*MathieuS(0,-2,Pi/4-x/2)}}");

    // Under t == E^x the coefficients are rational in t and the equation is then Liouvillian, so
    // Kovacic's method finds it; one solution is E^(-E^x) and the other carries ExpIntegralEi.
    checkResidual("y''(x) + (E^x - E^(2*x))*y(x) == 0", //
        "y''(x) + (E^x - E^(2*x))*y(x)", "{C(1)->7/5, C(2)->3/4, x->13/10}");

    // With the rate and the coefficient left symbolic the substitution still does its work -- the
    // coefficients come out as 1/t and a*(b-a*t)/(b^2*t) -- but the equation it hands on is one
    // Kovacic's method does not solve with symbolic parameters, so this one still declines.

    // Two rates whose ratio is not an integer: no substitution of this kind makes both of them
    // polynomial, so it declines instead of simplifying its way through the whole budget.
    check("Head(DSolve(y''(x) + (E^x + E^(Sqrt(2)*x))*y(x) == 0, y(x), x))", //
        "DSolve");

    // An exponential of something other than a multiple of x is not reached by this either.
    check("Head(DSolve(y''(x) + (1+E^(x^2/2))^(-2)*y(x) == 0, y(x), x))", //
        "DSolve");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveSymmetricSquare() {
    // The solutions are the products of the solutions of u''(x) == (x+2)*u(x), which is Airy's
    // equation about the centre -2.
    check("DSolve(y'''(x) - 4*(x + 2)*y'(x) - 2*y(x) == 0, y(x), x)", //
        "{{y(x)->AiryAi(2+x)^2*C(1)+AiryAi(2+x)*AiryBi(2+x)*C(2)+AiryBi(2+x)^2*C(3)}}");

    // The same for a second order equation whose solutions are Bessel functions of order Sqrt(3).
    checkResidual("x^3*y'''(x) + 3*x^2*y''(x) + (4*x^3 - 11*x)*y'(x) + 4*x^2*y(x) == 0",
        "x^3*y'''(x) + 3*x^2*y''(x) + (4*x^3 - 11*x)*y'(x) + 4*x^2*y(x)",
        "{C(1)->7/5, C(2)->3/4, C(3)->2/3, x->13/10}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveKovacicAlgebraicPair() {
    // The logarithmic derivative is -1/(4*x) +- Sqrt(x)/2, which is not rational; what is rational
    // is the sum of the two, and that is what the search looks for.
    check("DSolve(y''(x) == (x/4 + 5/(16*x^2))*y(x), y(x), x)", //
        "{{y(x)->(E^(x^(3/2)/3)*C(1))/x^(1/4)+C(2)/(E^(x^(3/2)/3)*x^(1/4))}}");

    checkResidual("y''(x) == ((x-1)/4 + 5/(16*(x-1)^2))*y(x)",
        "D(y(x),{x,2}) - ((x-1)/4 + 5/(16*(x-1)^2))*y(x)", "{x->17/13, C(1)->3/7, C(2)->5/11}");

    check(
        "With({b=(y(x) /. DSolve(y''(x) == (x/4 + 5/(16*x^2))*y(x), y(x), x)[[1,1]])},"
            + " Abs(N(Wronskian({D(b,C(1)), D(b,C(2))}, x) /. x->17/13)) > 10^-6)", //
        "True");

    // A solution of this kind is algebraic, and where the equation has none the method declines
    // rather than returning one of the roots on its own.
    check("DSolve(y''(x) == (3/(16*x^2) + 2/(9*(x-1)^2) - 3/(16*x*(x-1)))*y(x), y(x), x)", //
        "DSolve(y''(x)==(2/(9*(1-x)^2)+3/(16*x^2)-3/(16*(-1+x)*x))*y(x),y(x),x)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveKovacicApparentSingularities() {
    // Chebyshev's equation. Its solutions have zeros where r has no pole, which the guess of the
    // plain case cannot put anywhere; those zeros go into a polynomial factor of their own.
    check("DSolve((1-x^2)*y''(x) - x*y'(x) + 4*y(x) == 0, y(x), x)", //
        "{{y(x)->-C(1)/2+x^2*C(1)+x*Sqrt(1-x^2)*C(2)}}");

    check("DSolve((1-x^2)*y''(x) - x*y'(x) + 9*y(x) == 0, y(x), x)", //
        "{{y(x)->-3/4*x*C(1)+x^3*C(1)-1/4*Sqrt(1-x^2)*C(2)+x^2*Sqrt(1-x^2)*C(2)}}");

    // Gegenbauer's equation, whose two solutions come from two different choices at the poles and
    // so need no integral between them.
    check("DSolve((1-x^2)*y''(x) - 3*x*y'(x) + 3*y(x) == 0, y(x), x)", //
        "{{y(x)->x*C(1)-C(2)/(2*Sqrt(1-x^2))+(x^2*C(2))/Sqrt(1-x^2)}}");

    check(
        "With({b=(y(x) /. DSolve((1-x^2)*y''(x) - 3*x*y'(x) + 3*y(x) == 0, y(x), x)[[1,1]])},"
            + " Abs(N(Wronskian({D(b,C(1)), D(b,C(2))}, x) /. x->1/3)) > 10^-6)", //
        "True");
    // Laguerre's equation. Kovacic finds its polynomial x^2-6*x+6, and the integral which carries
    // that first solution to a second is E^x/(x^2*(x^2-6*x+6)^2) - which used to come back partly
    // evaluated, so the whole equation was declined.
    checkResidual("x*y''(x) + (2-x)*y'(x) + 2*y(x) == 0",
        "x*D(y(x),{x,2}) + (2-x)*D(y(x),x) + 2*y(x)", "{x->11/3, C(1)->3/7, C(2)->5/11}");

  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveKovacicRadicalPolesDecline() {
    // Poles at the roots of x^3+7: each choice of behaviours used to bring radicals over a common
    // denominator before finding it has no polynomial; the numeric check rejects them first.
    check("First(Timing(DSolve((x^3+7)*y''(x)+4*x*y'(x)+y(x)==0, y(x), x)))<5", //
        "True");
    // a choice of behaviours with a constant polynomial: its remainder is tested numerically
    // before an exact common denominator full of radicals
    check("First(Timing(DSolve((x^3+5)*y''(x)+4*x*y'(x)+y(x)==0, y(x), x)))<5", //
        "True");
    check("First(Timing(DSolve((x^3+11)*y''(x)+5*x*y'(x)-y(x)==0, y(x), x)))<5", //
        "True");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveExactLinearInertQuadrature() {
    // (y' + Sin(x)*y)' == 0: the reduced equation needs the integral of E^(-Cos(x)), which stays
    // unevaluated
    check("DSolve(y''(x)+Sin(x)*y'(x)+Cos(x)*y(x)==0, y(x), x)", //
        "{{y(x)->E^Cos(x)*C(1)+E^Cos(x)*C(2)*Inactive(Integrate)[E^(-Cos(K(1))),{K(1),1,x}]}}");
    // x*y' + x*Cos(x)*y == C(1) after one integration
    check("DSolve(x*y''(x)+(1+x*Cos(x))*y'(x)+(Cos(x)-x*Sin(x))*y(x)==0, y(x), x)", //
        "{{y(x)->C(1)/E^Sin(x)+(C(2)*Inactive(Integrate)[E^Sin(K(1))/K(1),{K(1),1,x}])/E^Sin(x)}}");
    check("DSolve({y''(x)+Sin(x)*y'(x)+Cos(x)*y(x)==0, y(0)==1, y'(0)==0}, y(x), x)", //
        "{{y(x)->E^(-1+Cos(x))}}");
    // the inhomogeneity has no closed form integral either, and its quadrature stays inside
    check("DSolve(y''(x)+Sin(x)*y'(x)+Cos(x)*y(x)==E^Cos(x)/x, y(x), x)", //
        "{{y(x)->E^Cos(x)*C(1)+E^Cos(x)*Inactive(Integrate)[C(2)/E^Cos(K(1))+Inactive(Integrate)[E^Cos(K(\n"
            + "3))/K(3),{K(3),1,K(1)}]/E^Cos(K(1)),{K(1),1,x}]}}");
  }

  @Test
  public void testDSolveKovacicPolynomialFactor() {
    // A solution with zeros in it has no polynomial logarithmic derivative, so the guess which
    // looks only for one misses it. Splitting the zeros off into a factor of their own leaves an
    // exponential: here x*Exp(x^2/2) solves the reduced equation.
    checkResidual("y''(x) == (x^2 + 3)*y(x)", "D(y(x),{x,2}) - (x^2 + 3)*y(x)",
        "{x->17/13, C(1)->3/7, C(2)->5/11}");

    // The factor may be the constant one, in which case the solution is the exponential itself.
    check("DSolve(y''(x) == (x^2 - 1)*y(x), y(x), x)", //
        "{{y(x)->C(1)/E^(x^2/2)+(C(2)*Erfi(x))/E^(x^2/2)}}");

    // Hermite's equation of the first degree, whose first solution is x.
    checkResidual("y''(x) - 2*x*y'(x) + 2*y(x) == 0", "D(y(x),{x,2}) - 2*x*D(y(x),x) + 2*y(x)",
        "{x->17/13, C(1)->3/7, C(2)->5/11}");

    check(
        "With({b=(y(x) /. DSolve(y''(x) == (x^2 + 3)*y(x), y(x), x)[[1,1]])},"
            + " Abs(N(Wronskian({D(b,C(1)), D(b,C(2))}, x) /. x->17/13)) > 10^-6)", //
        "True");

    // The degree the factor would have to have is not always a whole number, and where it is not
    // there is no solution of this kind.
    check("DSolve(y''(x) == (x^2 + 2)*y(x), y(x), x)", //
        "DSolve(y''(x)==(2+x^2)*y(x),y(x),x)");
  }

  @Test
  public void testDSolveNormalizedCoefficients() {
    // Both coefficients are a sum of two fractions. Reading the denominator without putting them
    // over a common one first reports 1, so nothing was cleared, the equation was not recognized
    // as one with constant coefficients, and the cascade below spent minutes on it.
    check("DSolve(y''(x)/x + y''(x)/(x-1) - y(x)/x - y(x)/(x-1) == 0, y(x), x)", //
        "{{y(x)->C(1)/E^x+E^x*C(2)}}");

    // A coefficient which is not a rational function of x is left alone rather than handed to the
    // polynomial routines, and the equation declines quickly instead of grinding.
    check("DSolve(y''(x) + (1+E^(x^2/2))^(-2)*y(x) == 0, y(x), x)", //
        "DSolve(y(x)/(1+E^(x^2/2))^2+y''(x)==0,y(x),x)");

    // The clearing and the division by a common factor still work.
    check("DSolve(x^2*y''(x) + x*y'(x) - y(x) == 0, y(x), x)", //
        "{{y(x)->C(1)/x+x*C(2)}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDSolvePoschlTeller() {
    // A potential built from Csc(x)^2 and Sec(x)^2. Multiplying the coefficient by
    // Sin(x)^2*Cos(x)^2 clears both and leaves an even quadratic in Cos(x), which is where the two
    // exponents and the rate are read off; the solutions are hypergeometric in Sin(x)^2.
    checkResidual("y''(x) == (a + p*(p-1)*Csc(x)^2 + q*(q-1)*Sec(x)^2)*y(x)",
        "D(y(x),{x,2}) - (a + p*(p-1)*Csc(x)^2 + q*(q-1)*Sec(x)^2)*y(x)",
        "{x->13/10, C(1)->7/5, C(2)->3/4, a->-3/10, p->13/10, q->7/10}");

    checkResidual("y''(x) + a*Csc(x)^2*y(x) == 0", "D(y(x),{x,2}) + a*Csc(x)^2*y(x)",
        "{x->13/10, C(1)->7/5, C(2)->3/4, a->-3/10}");

    // The same potential written two other ways.
    checkResidual("y''(x) == ((a*Cos(x)^2 + b*Sin(x)^2 + c)*y(x))/Sin(x)^2",
        "D(y(x),{x,2}) - ((a*Cos(x)^2 + b*Sin(x)^2 + c)*y(x))/Sin(x)^2",
        "{x->13/10, C(1)->7/5, C(2)->3/4, a->-3/10, b->1/5, c->1/10}");
    checkResidual("y''(x) == (a + b*Cot(x)^2)*y(x)", "D(y(x),{x,2}) - (a + b*Cot(x)^2)*y(x)",
        "{x->13/10, C(1)->7/5, C(2)->3/4, a->-3/10, b->1/5}");

    // An odd power of the cosecant is not this shape, and the row must not claim it.
    check("DSolve(y''(x) == (a + b*Csc(x)^3)*y(x), y(x), x)", //
        "DSolve(y''(x)==(a+b*Csc(x)^3)*y(x),y(x),x)");

    // The row runs last, so an equation one of the others owns keeps the answer it had: this one
    // stays elementary rather than becoming a hypergeometric pair.
    check("FreeQ(DSolve(y''(x) == (2*Csc(x)^2 - 1)*y(x), y(x), x), Hypergeometric2F1)", //
        "True");

    // A symbolic degree already worked, through the change of variable t == Cos(x);
    checkResidual("y''(x) + Cot(x)*y'(x) + k*(k+1)*y(x) == 0",
        "D(y(x),{x,2}) + Cot(x)*D(y(x),x) + k*(k+1)*y(x)",
        "{x->13/10, C(1)->7/5, C(2)->3/4, k->7/10}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveKovacicCase1() {
    // z1 == x*(x-1) solves the reduced form, so the logarithmic derivative 1/x + 1/(x-1) is
    // rational and the pole part of the guess reaches it.
    checkResidual("y''(x) == 2*y(x)/(x*(x-1))", "D(y(x),{x,2}) - 2*y(x)/(x*(x-1))",
        "{x->17/13, C(1)->3/7, C(2)->5/11}");

    // A polynomial part in the guess as well as a pole part.
    checkResidual("y''(x) == (1 + 2/x)*y(x)", "D(y(x),{x,2}) - (1 + 2/x)*y(x)",
        "{x->17/13, C(1)->3/7, C(2)->5/11}");

    checkResidual("y''(x) == (2/x^2 + 2/x + 1)*y(x)", "D(y(x),{x,2}) - (2/x^2 + 2/x + 1)*y(x)",
        "{x->17/13, C(1)->3/7, C(2)->5/11}");

    // A first derivative in the equation, which the reduction to the normal form takes out. The
    // two solutions are conjugates of one another, and are given back as the real pair they span.
    check("DSolve(y''(x) - (2/x)*y'(x) + (2/x^2 + 1)*y(x) == 0, y(x), x)", //
        "{{y(x)->x*C(1)*Cos(x)-x*C(2)*Sin(x)}}");

    // Two solutions, and they are different ones.
    check(
        "With({b=(y(x) /. DSolve(y''(x) == 2*y(x)/(x*(x-1)), y(x), x)[[1,1]])},"
            + " Abs(N(Wronskian({D(b,C(1)), D(b,C(2))}, x) /. x->17/13)) > 10^-6)", //
        "True");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveOperatorFactor() {
    // The operator of this equation is (D^2 - 1)(D + 2/x), so 1/x^2 solves it and dividing that
    // factor out leaves an equation of the second order which the cascade already answers.
    checkResidual("y'''(x) + 2*y''(x)/x - 4*y'(x)/x^2 + 4*y(x)/x^3 - y'(x) - 2*y(x)/x == 0",
        "D(y(x),{x,3}) + 2*D(y(x),{x,2})/x - 4*D(y(x),x)/x^2 + 4*y(x)/x^3 - D(y(x),x)"
            + " - 2*y(x)/x",
        "{x->17/13, C(1)->3/7, C(2)->5/11, C(3)->2/9}");

    // The same equation cleared of its denominators.
    checkResidual("x^3*y'''(x) + 2*x^2*y''(x) - 4*x*y'(x) + 4*y(x) - x^3*y'(x) - 2*x^2*y(x) == 0",
        "x^3*D(y(x),{x,3}) + 2*x^2*D(y(x),{x,2}) - 4*x*D(y(x),x) + 4*y(x)"
            + " - x^3*D(y(x),x) - 2*x^2*y(x)",
        "{x->17/13, C(1)->3/7, C(2)->5/11, C(3)->2/9}");

    // An equation of the third order has a solution space of three dimensions, and the answer
    // spans it: the three solutions it is built from are independent.
    check(
        "With({b=(y(x) /. DSolve(y'''(x) + 2*y''(x)/x - 4*y'(x)/x^2 + 4*y(x)/x^3 - y'(x)"
            + " - 2*y(x)/x == 0, y(x), x)[[1,1]])},"
            + " Abs(N(Wronskian({D(b,C(1)), D(b,C(2)), D(b,C(3))}, x) /. x->17/13)) > 10^-6)", //
        "True");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDSolvePDEInitialValue() {
    // d'Alembert: what starts at a point of the string reaches it again from both sides at the
    // speed the equation names, so the shape contributes its value at the two ends of the interval
    // the signal has crossed and the speed contributes its mean over that interval.
    check(
        "DSolve({D(u(x,t),{t,2}) == D(u(x,t),{x,2}), u(x,0) == f(x),"
            + " Derivative(0,1)[u][x,0] == g(x)}, u(x,t), {x,t})", //
        "{{u(x,t)->1/2*(f(-t+x)+f(t+x))+Integrate(g(K),{K,-t+x,t+x})/2}}");

    // The speed of the signal is read off the equation, and shows up in both places.
    check(
        "DSolve({D(u(x,t),{t,2}) == 4*D(u(x,t),{x,2}), u(x,0) == f(x),"
            + " Derivative(0,1)[u][x,0] == g(x)}, u(x,t), {x,t})", //
        "{{u(x,t)->1/2*(f(-2*t+x)+f(2*t+x))+Integrate(g(K),{K,-2*t+x,2*t+x})/4}}");

    // The conditions need not be given at t == 0, nor in any particular order.
    check(
        "DSolve({f(x) == u(x,1), D(u(x,t),{t,2}) == D(u(x,t),{x,2}),"
            + " Derivative(0,1)[u][x,1] == g(x)}, u(x,t), {x,t})", //
        "{{u(x,t)->1/2*(f(1-t+x)+f(-1+t+x))+Integrate(g(K),{K,1-t+x,-1+t+x})/2}}");

    // The heat kernel: every point of the starting temperature contributes everywhere, weighted by
    // the temperature a single hot point would have spread to. The integral is left as it stands,
    // having no closed form for a temperature which is not given.
    check("DSolve({D(u(x,t),t) == D(u(x,t),{x,2}), u(x,0) == f(x)}, u(x,t), {x,t})", //
        "{{u(x,t)->Integrate(f(K)/(2*E^((-K+x)^2/(4*t))*Sqrt(Pi)*Sqrt(t)),{K,-Infinity,Infinity})}}");

    check("DSolve({D(u(x,t),t) == 3*D(u(x,t),{x,2}), u(x,0) == f(x)}, u(x,t), {x,t})", //
        "{{u(x,t)->Integrate(f(K)/(2*E^((-K+x)^2/(12*t))*Sqrt(3*Pi)*Sqrt(t)),{K,-Infinity,Infinity})}}");

    // Only these two shapes: a term of lower order, a drift along the rod, a diffusivity of the
    // wrong sign, or two displacements instead of a displacement and a speed are all declined.
    check(
        "DSolve({D(u(x,t),{t,2}) == D(u(x,t),{x,2}) - u(x,t), u(x,0) == f(x),"
            + " Derivative(0,1)[u][x,0] == g(x)}, u(x,t), {x,t})", //
        "DSolve({Derivative(0,2)[u][x,t]==-u(x,t)+Derivative(2,0)[u][x,t],u(x,0)==f(x),Derivative(\n"
            + "0,1)[u][x,0]==g(x)},u(x,t),{x,t})");

    check("DSolve({D(u(x,t),t) == -D(u(x,t),{x,2}), u(x,0) == f(x)}, u(x,t), {x,t})", //
        "DSolve({Derivative(0,1)[u][x,t]==-Derivative(2,0)[u][x,t],u(x,0)==f(x)},u(x,t),{x,t})");

    check("DSolve({D(u(x,t),t) == D(u(x,t),{x,2}) + D(u(x,t),x), u(x,0) == f(x)}, u(x,t), {x,t})", //
        "DSolve({Derivative(0,1)[u][x,t]==Derivative(1,0)[u][x,t]+Derivative(2,0)[u][x,t],u(x,\n"
            + "0)==f(x)},u(x,t),{x,t})");

    check(
        "DSolve({D(u(x,t),{t,2}) == D(u(x,t),{x,2}), u(x,0) == f(x), u(x,1) == g(x)},"
            + " u(x,t), {x,t})", //
        "DSolve({Derivative(0,2)[u][x,t]==Derivative(2,0)[u][x,t],u(x,0)==f(x),u(x,1)==g(x)},u(x,t),{x,t})");
  }

  @Test
  public void testDSolveTriangularSystem() {
    // Coupled, so the system does not split into blocks, but one equation mentions only x and
    // solving it makes the other one a scalar equation in y. The coefficients depend on the
    // variable, which is what puts the system out of reach of the matrix construction; a system
    // whose matrix is constant is left to that construction, which names the constants after the
    // unknowns rather than after the order the unknowns are found in.
    check("With({s=DSolve({x'(t) == x(t), y'(t) == x(t) + t*y(t)}, {x(t), y(t)}, t)[[1]]},"
        + " Block({X=x(t)/.s, Y=y(t)/.s},"
        + " Max(Abs(N({D(X,t)-X, D(Y,t)-X-t*Y} /. {t->17/13, C(1)->3/7, C(2)->5/11})))) < 10^-6)", //
        "True");

    check("With({s=DSolve({y'(t) == t^2*y(t), x'(t) == y(t)}, {x(t), y(t)}, t)[[1]]},"
        + " Block({X=x(t)/.s, Y=y(t)/.s},"
        + " Max(Abs(N({D(Y,t)-t^2*Y, D(X,t)-Y} /. {t->17/13, C(1)->3/7, C(2)->5/11})))) < 10^-6)", //
        "True");

    // The conditions are fitted the same way as for any other system.
    check(
        "With({s=DSolve({x'(t) == x(t), y'(t) == x(t) + t*y(t), x(0) == 1, y(0) == 0},"
            + " {x(t), y(t)}, t)[[1]]}, Block({X=x(t)/.s, Y=y(t)/.s},"
            + " Max(Abs(N({D(X,t)-X, D(Y,t)-X-t*Y, X-1, Y} /. t->0)))) < 10^-6)", //
        "True");

    // Unknowns which depend on one another in a circle put no equation in that position.
    check("DSolve({x'(t) == x(t)^2*y(t), y'(t) == x(t)}, {x(t), y(t)}, t)", //
        "DSolve({x'(t)==x(t)^2*y(t),y'(t)==x(t)},{x(t),y(t)},t)");
  }

  @Test
  public void testDSolveFactorable() {
    // Anything solving one factor solves the product, so each factor is an equation of its own
    // and the branches are collected. The branches are alternatives rather than parts of one
    // solution, so each names its constants from the same place.
    check("DSolve((y'(x) - y(x))*(y'(x) + y(x)) == 0, y(x), x)", //
        "{{y(x)->E^x*C(1)},{y(x)->C(1)/E^x}}");

    // The same equation multiplied out, which is the shape it is usually written in.
    check("DSolve(y'(x)^2 - y(x)^2 == 0, y(x), x)", //
        "{{y(x)->E^x*C(1)},{y(x)->C(1)/E^x}}");

    check("DSolve(x*y'(x)^2 - (x + y(x))*y'(x) + y(x) == 0, y(x), x)", //
        "{{y(x)->x+C(1)},{y(x)->x*C(1)}}");

    // The factors need not be of the first order.
    check("DSolve(y''(x)^2 - y'(x)^2 == 0, y(x), x)", //
        "{{y(x)->C(1)+E^x*C(2)},{y(x)->C(1)/E^x+C(2)}}");
  }

  @Test
  public void testDSolveFirstOrderReduction() {
    // The right hand side depends on x and y only through x + y, so in that combination the
    // equation has no x left and is separable.
    check("DSolve(y'(x) == (x + y(x))^2, y(x), x)", //
        "{{y(x)->-x+Tan(x+C(1))}}");

    check("DSolve(y'(x) == (x + y(x) + 1)^2, y(x), x)", //
        "{{y(x)->-1-x+Tan(x+C(1))}}");

    // The two lines in the ratio meet at (1, 2); moving the origin there cancels both constant
    // terms and leaves an equation which is homogeneous of degree zero.
    checkResidual("y'(x) == (y(x) - 2)/(x + y(x) - 3)", "D(y(x),x)*(x + y(x) - 3) - (y(x) - 2)",
        "{x->17/13, C(1)->3/7}");

    // Not every such reduction ends in something which can be solved for y: this one leaves
    // 2*Sqrt(v) - 2*Log(1+Sqrt(v)) == x + C, which is not invertible, so the answer is that
    // relation, left for Solve
    check("DSolve(y'(x) == Sqrt(x + y(x)), y(x), x)", //
        "Solve(x+2*Log(1+Sqrt(x+y(x)))-2*Sqrt(x+y(x))==C(1),y(x))");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveLinearizable() {
    // u == Log(y) makes this linear in u.
    check("DSolve(y'(x) == y(x)*(E^x + Log(y(x))), y(x), x)", //
        "{{y(x)->E^(E^x*x+E^x*C(1))}}");

    // u == Exp(y).
    check("DSolve(y'(x) == E^(x - y(x))*(E^x - E^y(x)), y(x), x)", //
        "{{y(x)->Log(-1+E^x+C(1)/E^E^x)}}");

    // u == Sin(y), which the Tan and Sec of the equation are made of.
    check("DSolve(y'(x) - Tan(y(x))/(x+1) == (x+1)*E^x*Sec(y(x)), y(x), x)", //
        "{{y(x)->ArcSin(E^x+E^x*x+C(1)+x*C(1))}}");

    // u == Sin(y) again, leaving a Bernoulli equation rather than a linear one. The coefficient of
    // the derivative depends on y here, which is no obstacle to solving for the derivative.
    check("DSolve(y'(x)*Cos(y(x)) - Cos(x)*Sin(y(x))^2 - Sin(y(x)) == 0, y(x), x)", //
        "{{y(x)->ArcSin(1/(C(1)/E^x-Cos(x)/2-Sin(x)/2))}}");

    // u == Cos(y); the Cos(2*y) has to be written in Cos(y) before the substitution is made.
    check(
        "DSolve(y'(x) == (-2*Cos(y(x)) + x^3*Cos(2*y(x))*Log(x) + x^3*Log(x))"
            + "/(2*Sin(y(x))*Log(x)*x), y(x), x)", //
        "{{y(x)->ArcCos(1/(x^3/3-x^3/(9*Log(x))+C(1)/Log(x)))}}");

    // A separable equation is left to the solver for those, which answers it in a simpler form.
    check("DSolve(y'(x) == Sin(x)*y(x), y(x), x)", //
        "{{y(x)->C(1)/E^Cos(x)}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveRiccatiWithAiryReduction() {
    // y' == x + y^2 reduces to u''(x) + x*u(x) == 0, whose solutions are Airy functions of
    // (-1)^(1/3)*x. Putting the answer over a common denominator used to change its value, so it
    // was rejected by the back substitution and the equation was declined.
    checkResidual("y'(x) == x + y(x)^2", "y'(x) - x - y(x)^2", "{C(1)->7/5, x->13/10}");

    // The same equation with the other sign, whose Airy functions are real.
    checkResidual("y'(x) == -x + y(x)^2", "y'(x) + x - y(x)^2", "{C(1)->7/5, x->13/10}");
  }

  @Test
  public void testDSolveHomogeneousLogarithmicIntegral() {
    // Separating the variables here leaves Integrate(1/(1-v^2), v), which Symja answers with a sum
    // of logarithms that nothing could solve for v; collecting it into ArcTanh(v) first makes the
    // inversion succeed.
    check("DSolve(y'(x) == (y(x)^2 + x*y(x) - x^2)/x^2, y(x), x)", //
        "{{y(x)->x*Tanh(C(1)-Log(x))}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveLegendre() {
    // (1-x^2)*y'' - 2*x*y' + nu*(nu+1)*y == 0 with nu*(nu+1) == 15/4, so nu == 3/2.
    check("DSolve((1-x^2)*y''(x) - 2*x*y'(x) + 15/4*y(x) == 0, y(x), x)", //
        "{{y(x)->C(1)*LegendreP(3/2,x)+C(2)*LegendreQ(3/2,x)}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveBesselFamilies() {
    // y'' == A*x^m*y is Bessel's equation of order 1/(m+2) in x^((m+2)/2).
    check("DSolve(y''(x) - x^4*y(x) == 0, y(x), x)", //
        "{{y(x)->Sqrt(x)*BesselI(1/6,x^3/3)*C(1)+Sqrt(x)*BesselK(1/6,x^3/3)*C(2)}}");

    // y'' == A*E^(lambda*x)*y is Bessel's equation of order 0 in E^(lambda*x/2).
    check("DSolve(y''(x) - E^(5*x)*y(x) == 0, y(x), x)", //
        "{{y(x)->BesselI(0,2/5*E^(5/2*x))*C(1)+BesselK(0,2/5*E^(5/2*x))*C(2)}}");

    // The form without a first derivative, which neither of the two rows above covers.
    check("DSolve(y''(x) + (a + b/x^2)*y(x) == 0, y(x), x)", //
        "{{y(x)->Sqrt(x)*BesselJ(Sqrt(1/4-b),Sqrt(a)*x)*C(1)+Sqrt(x)*BesselY(Sqrt(1/4-b),Sqrt(a)*x)*C(\n" //
            + "2)}}");

    // Airy's equation is of the pure power form as well, so it has to be recognized first.
    check("DSolve(y''(x) - (x + 2)*y(x) == 0, y(x), x)", //
        "{{y(x)->AiryAi(2+x)*C(1)+AiryBi(2+x)*C(2)}}");
  }

  @Test
  public void testDSolveHermite() {
    // Hermite's equation with a symbolic degree. Both solutions are series in x^2, one even and
    // one odd, which is a basis whatever the degree is.
    check("DSolve(y''(x) - 2*x*y'(x) + 2*n*y(x) == 0, y(x), x)", //
        "{{y(x)->x*C(2)*Hypergeometric1F1(1/2-n/2,3/2,x^2)+C(1)*Hypergeometric1F1(-n/2,1/\n" //
            + "2,x^2)}}");

    // A whole degree makes one of the pair a polynomial. Naming HermiteH here instead would give
    // the same function twice: HermiteH(3,x) is the odd solution, and it is proportional to the
    // even series only for an even degree, so the pair would be a basis for one parity and not
    // the other.
    check("DSolve(y''(x) - 2*x*y'(x) + 6*y(x) == 0, y(x), x)", //
        "{{y(x)->x*C(2)-2/3*x^3*C(2)+C(1)*Hypergeometric1F1(-3/2,1/2,x^2)}}");

    // A coefficient in front of y'' and a positive b, where the substitution's constant factor is
    // imaginary. It is a constant, so the arbitrary constant beside it absorbs it, and the
    // argument x^2*(-b/2) stays real.
    check("DSolve(3*y''(x) + x*y'(x) - 4*y(x) == 0, y(x), x)", //
        "{{y(x)->C(1)+2/3*x^2*C(1)+1/27*x^4*C(1)+x*C(2)*Hypergeometric1F1(-3/2,3/2,-x^2/6)}}");

    check("DSolve(5*y''(x) - 2*x*y'(x) + 10*y(x) == 0, y(x), x)", //
        "{{y(x)->x*C(2)-4/15*x^3*C(2)+4/375*x^5*C(2)+C(1)*Hypergeometric1F1(-5/2,1/2,x^2/\n" //
            + "5)}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveHypergeometric() {
    check("DSolve(x*y''(x) + (b - x)*y'(x) - a*y(x) == 0, y(x), x)", //
        "{{y(x)->C(1)*Hypergeometric1F1(a,b,x)+x^(1-b)*C(2)*Hypergeometric1F1(1+a-b,2-b,x)}}");

    check("DSolve((x^2 - x)*y''(x) + ((a + b + 1)*x - c)*y'(x) + a*b*y(x) == 0, y(x), x)", //
        "{{y(x)->C(1)*Hypergeometric2F1(a,b,c,x)+x^(1-c)*C(2)*Hypergeometric2F1(1+a-c,1+b-c,\n" //
            + "2-c,x)}}");

    // An integer c makes the second solution a copy of the first, so this row has no basis for
    // it. The row which maps the singular points about instead answers it: the exponents there
    // are not the ones this row divides out, and the pair it builds from them is independent.
    check(
        "FreeQ(DSolve((x^2 - x)*y''(x) + ((a + b + 1)*x - 2)*y'(x) + a*b*y(x) == 0, y(x), x),"
            + " Hypergeometric2F1)", //
        "False");
    checkResidual("(x^2 - x)*y''(x) + ((a + b + 1)*x - 2)*y'(x) + a*b*y(x) == 0", //
        "(x^2 - x)*y''(x) + ((a + b + 1)*x - 2)*y'(x) + a*b*y(x)",
        "{C(1)->7/5, C(2)->3/4, a->3/10, b->1/5, x->3/10}");
  }

  @Test
  public void testDSolveInvalidInput() {
    // DSolve: The function Derivative(2)[y] appears with no arguments.
    check("DSolve(y'' - x*y(x) == 0, y(x), x)", //
        "DSolve(-x*y(x)+Derivative(2)[y]==0,y(x),x)");

    // DSolve: DSolve: The function Derivative(2)[y] appears with no arguments.
    check("DSolve(y''() - x*y(x) == 0, y(x), x)", //
        "DSolve(-x*y(x)+Derivative(2)[y][]==0,y(x),x)");
  }

  @Test
  public void testDSolveThreeUnknowns() {
    check("DSolve(y'(x)+5*y(x)==1,y,x)", //
        "{{y->Function({x},1/5+C(1)/E^(5*x))}}");
    check("DSolve({x'(t)==y(t)+z(t),y'(t)+z(t)-x(t)==0,z'(t)+y(t)==x(t)},{x,y,z},t)", //
        "{{x->Function({t},C(1)/(3*E^(2*t))+2/3*E^t*C(1)-C(2)/(3*E^(2*t))+1/3*E^t*C(2)-C(\n" //
            + "3)/(3*E^(2*t))+1/3*E^t*C(3)),y->Function({t},-C(1)/(3*E^(2*t))+1/3*E^t*C(1)+C(2)/(\n" //
            + "3*E^(2*t))+2/3*E^t*C(2)+C(3)/(3*E^(2*t))-1/3*E^t*C(3)),z->Function({t},-C(1)/(3*E^(\n" //
            + "2*t))+1/3*E^t*C(1)+C(2)/(3*E^(2*t))-1/3*E^t*C(2)+C(3)/(3*E^(2*t))+2/3*E^t*C(3))}}");
  }

  @Test
  public void testDSolveLaplace() {
    // Second-order ODE with Dirac Delta impulse
    // The Laplace transform beautifully manages point-mass excitations mapping them to delayed sine
    // waves.
    check("DSolve({y''(t) + y(t) == DiracDelta(t - Pi), y(0)==0, y'(0)==0}, y(t), t)", //
        "{{y(t)->-HeavisideTheta(-Pi+t)*Sin(t)}}");

    // First-order ODE with Heaviside step function
    // Tests that Laplace effectively catches 1st order linear equations where standard solvers
    // might struggle.
    check("DSolve({y'(t) + y(t) == HeavisideTheta(t - 1), y(0)==0}, y(t), t)", //
        // TODO Integrate must handle HeavisideTheta
        // "{{y(t)->Integrate(E^t*HeavisideTheta(-1+t),t)/E^t}}");
        "{{y(t)->HeavisideTheta(-1+t)-E^(1-t)*HeavisideTheta(-1+t)}}");
  }

  @Test
  public void testDSolveHigherOrderConstantCoefficients() {
    // Solved through the roots of the characteristic polynomial. Building the equivalent first
    // order system and taking a matrix exponential of its companion matrix instead did not return
    // for any of these.
    check("DSolve(y'''(x) - 6*y''(x) + 11*y'(x) - 6*y(x) == 0, y(x), x)", //
        "{{y(x)->E^x*C(1)+E^(2*x)*C(2)+E^(3*x)*C(3)}}");

    // A pair of conjugate complex roots stays real, as Cos and Sin of the imaginary part.
    check("DSolve(y'''(x) + 4*y'(x) == 5*y(x), y(x), x)", //
        "{{y(x)->E^x*C(1)+(C(2)*Cos(1/2*Sqrt(19)*x))/E^(x/2)+(C(3)*Sin(1/2*Sqrt(19)*x))/E^(x/\n" //
            + "2)}}");

    // A repeated root contributes the extra solution x*E^(r*x); here the root 0 twice.
    check("DSolve(y'''(x) + y''(x) == 0, y(x), x)", //
        "{{y(x)->C(1)/E^x+C(2)+x*C(3)}}");

    check("DSolve(y''''(x) - y(x) == 0, y(x), x)", //
        "{{y(x)->C(1)/E^x+E^x*C(4)+C(2)*Cos(x)+C(3)*Sin(x)}}");
  }

  @Test
  public void testDSolveVariationOfParameters() {
    check("DSolve(y''(x) + y(x) == Sec(x), y(x), x)", //
        "{{y(x)->C(1)*Cos(x)+Cos(x)*Log(Cos(x))+x*Sin(x)+C(2)*Sin(x)}}");

    check("DSolve(y''(x) - 3*y'(x) + 2*y(x) == E^(3*x), y(x), x)", //
        "{{y(x)->E^(3*x)/2+E^x*C(1)+E^(2*x)*C(2)}}");
  }

  @Test
  public void testDSolveNonlinearInDerivative() {
    // Reading a coefficient of y'(x) accounts for the linear term only and used to answer
    // x+C(1). Solving the quadratic for y'(x) first gives two quadratures.
    check("DSolve(y'(x) + x*y'(x)^2 == 1, y(x), x)", //
        "{{y(x)->-Sqrt(1+4*x)+C(1)-Log(1-Sqrt(1+4*x))},{y(x)->Sqrt(1+4*x)+C(1)-Log(1+Sqrt(\n" //
            + "1+4*x))}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveDeclinesInsteadOfAnswering() {
    // The first order solvers used to be offered this, and answered from the part of it they could
    // read, which produced an expression containing y''(x) itself. It has an answer of its own now:
    // (x*y)'' is x*y'' + 2*y', so this is w'' - w == Sin(x) in w == x*y, and variation of
    // parameters
    // on the homogeneous basis E^(+-x)/x gives the particular solution -Sin(x)/(2*x).
    check("DSolve(x*y''(x) + 2*y'(x) - x*y(x) == Sin(x), y(x), x)", //
        "{{y(x)->C(1)/(E^x*x)+(E^x*C(2))/x-Sin(x)/(2*x)}}");

    // The second integration is elliptic, so this has no solution in elementary terms; the answer
    // is the relation with that integral inert.
    check("DSolve(y''(x) == y(x)^2 + 1, y(x), x)", //
        "Solve(Inactive(Integrate)[1/Sqrt(-C(1)+2*K(1)+2/3*K(1)^3),{K(1),1,y(x)}]^2==(x+C(\n" //
            + "2))^2,y(x))");

    // A system which is not linear in its unknowns has no coefficient matrix. Treating E^z(x) as
    // if it were a forcing function produced an answer to a different system.
    check("DSolve({y'(x) == Exp(z(x)) + 1, z'(x) == y(x) - x}, {y, z}, x)", //
        "DSolve({y'(x)==1+E^z(x),z'(x)==-x+y(x)},{y,z},x)");
  }

  @Test
  public void testDSolveSystemDecoupled() {
    // The two equations share no unknown, so they are separate problems. As one system neither
    // fits the matrix construction, because the first coefficient depends on x.
    check("DSolve({y'(x) == x^2*y(x), z'(x) == 5*z(x)}, {y, z}, x)", //
        "{{y->Function({x},E^(x^3/3)*C(1)),z->Function({x},E^(5*x)*C(2))}}");

    check("DSolve({y'(x) == x^2*y(x), z'(x) == 5*z(x), y(0) == 1, z(0) == 2}, {y, z}, x)", //
        "{{y->Function({x},E^(x^3/3)),z->Function({x},2*E^(5*x))}}");
  }

  @Test
  public void testDSolveSystemComplexEigenvalues() {
    check("DSolve({y'(x) == y(x) - 2*z(x), z'(x) == y(x) - z(x), y(0) == 1, z(0) == 4}, {y, z}, x)", //
        "{{y->Function({x},Cos(x)-7*Sin(x)),z->Function({x},4*Cos(x)-3*Sin(x))}}");
  }

  @Test
  public void testDSolveReductionOfOrderWithConditions() {
    // The general second integration of y'^2 == y^4/2 + C(1) is elliptic. Determining C(1) from
    // y'(0) before integrating again makes it elementary, which is the only way this is solvable.
    check("DSolve({y''(x) == y(x)^3, y(0) == 5, y'(0) == 25/Sqrt(2)}, y(x), x)", //
        "{{y(x)->1/(1/5-x/Sqrt(2))}}");
  }

  @Test
  public void testDSolveHomogeneousWithRoot() {
    // y'(x) == y(x)/x + Sqrt(y(x)/x) is homogeneous but neither exact nor does it have an
    // integrating factor in one variable, so the substitution y == v*x has to solve it.
    check("DSolve(y'(x) - Sqrt(y(x)/x) == y(x)/x, y(x), x)", //
        "{{y(x)->1/4*x*C(1)^2+1/2*x*C(1)*Log(x)+1/4*x*Log(x)^2}}");
  }

  @Test
  public void testDSolvePDESingleDerivative() {
    // Only one of the two derivatives occurs, so the other variable is a parameter and the
    // constant of the integration is an arbitrary function of it.
    check("DSolve(D(u(x, y), x) == 1, u(x,y), {x, y})", //
        "{{u(x,y)->x+C(1)[y]}}");
  }

  @Test
  public void testDSolvePDESecondOrder() {
    // Elliptic: the characteristic directions are imaginary.
    check("DSolve(D(u(x,y), {x,2}) + D(u(x,y), {y,2}) == 0, u(x,y), {x, y})", //
        "{{u(x,y)->C(1)[-I*x+y]+C(2)[I*x+y]}}");

    // Hyperbolic: d'Alembert's two families of real characteristics.
    check("DSolve(D(u(x,t), {x,2}) - D(u(x,t), {t,2}) == 0, u(x,t), {t, x})", //
        "{{u(x,t)->C(1)[-t+x]+C(2)[t+x]}}");

    check("DSolve(2*D(u(x,y),{x,2}) + 7*D(u(x,y),x,y) - D(u(x,y),{y,2}) == 0, u, {x, y})", //
        "{{u->Function({x,y},C(1)[1/4*(-7-Sqrt(57))*x+y]+C(2)[1/4*(-7+Sqrt(57))*x+y])}}");

    // Parabolic: the repeated direction contributes a factor x, as a repeated root of a
    // characteristic polynomial does for an ordinary equation.
    check("DSolve(3*D(u(x,y),{x,2}) + 30*D(u(x,y),x,y) + 75*D(u(x,y),{y,2}) == 0, u, {x, y})", //
        "{{u->Function({x,y},C(1)[-5*x+y]+x*C(2)[-5*x+y])}}");

    // The principal part is the mixed derivative alone, so the operator factors directly.
    check("DSolve(D(u(x,y),x,y) == 0, u(x,y), {x,y})", //
        "{{u(x,y)->C(1)[y]+C(2)[x]}}");
  }

  @Test
  public void testDSolvePDECompleteIntegral() {
    // A nonlinear first-order equation has no general solution in terms of an arbitrary function.
    // What is returned is a complete integral, a family with two parameters.
    check("DSolve(D(u(x,y),x)*D(u(x,y),y) == 1, u, {x, y})", //
        "{{u->Function({x,y},y/C(1)+x*C(1)+C(2))}}");

    // The eikonal equation: one branch per root of the equation for the second derivative.
    check("DSolve(D(u(x,y),x)^2 + D(u(x,y),y)^2 == 1, u, {x, y})", //
        "{{u->Function({x,y},x*C(1)-y*Sqrt(1-C(1)^2)+C(2))},{u->Function({x,y},x*C(1)+y*Sqrt(\n" //
            + "1-C(1)^2)+C(2))}}");

    // Clairaut's equation u == x*u_x + y*u_y + f(u_x,u_y): replacing the derivatives by the two
    // parameters is already the complete integral.
    check(
        "DSolve(u(x,y) == x*D(u(x,y),x) + y*D(u(x,y),y) + Sin(D(u(x,y),x) + D(u(x,y),y)), u, {x, y})", //
        "{{u->Function({x,y},x*C(1)+y*C(2)+Sin(C(1)+C(2)))}}");

    // Separable in the two groups of variables, so each side is a constant and one quadrature per
    // variable remains.
    check("DSolve(D(u(x,y),x)^2 + a*D(u(x,y),y) == x + 3*y, u, {x, y})", //
        "{{u->Function({x,y},(3*y-C(1))^2/(6*a)-2/3*(x+C(1))^(3/2)+C(2))},{u->Function({x,y},(\n" //
            + "3*y-C(1))^2/(6*a)+2/3*(x+C(1))^(3/2)+C(2))}}");
  }

  @Test
  public void testDSolvePDEInitialConditions() {
    // The initial profile is carried along the characteristics, so it simply travels.
    check("DSolve({D(u(t,x),t) + c*D(u(t,x),x) == 0, u(0,x) == E^(-x^2)}, u, {t, x})", //
        "{{u->Function({t,x},E^(-(-c*t+x)^2))}}");

    check("DSolve({x*D(u(x,y),y) + y*D(u(x,y),x) == -4*x*y*u(x,y), u(x,0) == E^(-x^2)}, u, {x, y})", //
        "{{u->Function({x,y},E^(-x^2-y^2))}}");
  }

  @Test
  public void testDSolveInferredArguments() {
    // The unknown and the variable it depends on can be read off the equation.
    check("DSolve(y'(x) == y(x))", //
        "{{y(x)->E^x*C(1)}}");

    // An equation written without arguments cannot say what the variable is, so x is used, and
    // the answer is a pure function which can be applied.
    check("DSolve(y' == y)", //
        "{{y->Function({x},E^x*C(1))}}");

    check("DSolve({y'(x) == x*y(x), y(0) == 3})", //
        "{{y(x)->3*E^(x^2/2)}}");

    check("DSolve({y'(x) == z(x), z'(x) == -y(x)})", //
        "{{y(x)->C(1)*Cos(x)+C(2)*Sin(x),z(x)->C(2)*Cos(x)-C(1)*Sin(x)}}");
  }

  @Test
  public void testDSolveGeneratedParameters() {
    check("DSolve(y''(x) - 4*y(x) == 0, y(x), x, GeneratedParameters -> f)", //
        "{{y(x)->f(1)/E^(2*x)+E^(2*x)*f(2)}}");

    // The arbitrary function of a partial differential equation is renamed as well.
    check("DSolve(D(u(x,y),x) + 3*D(u(x,y),y) + u(x,y) == 1, u, {x, y}, GeneratedParameters -> f)", //
        "{{u->Function({x,y},1+f(1)[-3*x+y]/E^x)}}");
  }

  @Test
  public void testDSolveValue001() {
    // Basic First-Order ODE
    // DSolve returns {{y(x) -> E^x * C(1)}}, DSolveValue strips the rules and returns the value
    check("DSolveValue(y'(x) == y(x), y(x), x)", //
        "E^x*C(1)");

    // Initial Value Problem (IVP)
    check("DSolveValue({y'(x) == y(x), y(0) == 3}, y(x), x)", //
        "3*E^x");
  }

  @Test
  public void testDSolveValue002() {
    // Evaluating a derivative expression
    check("DSolveValue({y'(x) == 2*y(x), y(0) == 5}, D(y(x), x), x)", //
        "10*E^(2*x)");

    // Second-Order ODE
    check("DSolveValue(y''(x) + y(x) == 0, y(x), x)", //
        "C(1)*Cos(x)+C(2)*Sin(x)");

    // Evaluating an arbitrary expression (not just the bare function)
    // Here, we ask for y(x)^2. It should solve for y(x) = 3*E^x, then substitute it into y(x)^2
    check("DSolveValue({y'(x) == y(x), y(0) == 3}, y(x)^2, x)", //
        "9*E^(2*x)");


  }

  @Test
  public void testDSolveValue003() {
    // System of ODEs
    // Should return a list of values corresponding to {x(t), y(t)}
    check("DSolveValue({x'(t) == y(t), y'(t) == -x(t)}, {x(t), y(t)}, t)", //
        "{C(1)*Cos(t)+C(2)*Sin(t),C(2)*Cos(t)-C(1)*Sin(t)}");

    // System of ODEs with target expression arithmetic
    check("DSolveValue({x'(t) == y(t), y'(t) == -x(t)}, x(t) + y(t), t)", //
        "C(1)*Cos(t)+C(2)*Cos(t)-C(1)*Sin(t)+C(2)*Sin(t)");
  }

  @Test
  public void testDSolveValue004() {
    // System of ODEs
    // Should return a list of values corresponding to {x(t), y(t)}
    check("DSolveValue({y'(x)==y(x)+2},y(x), x)", //
        "-2+E^x*C(1)");

    // System of ODEs with target expression arithmetic
    check("DSolveValue({y'(x)==y(x)+2,y(0)==1},y(x), x)", //
        "-2+3*E^x");
  }

  @Test
  public void testDSolveWithExpIntegral() {
    check("DSolve({y'(x) + y(x) == 1/x^2}, y(x), x)", //
        "{{y(x)->-1/x+C(1)/E^x+ExpIntegralEi(x)/E^x}}");

    // Standard Bernoulli integration factor fallback
    check("DSolve({x*y'(x) - y(x) == E^x}, y(x), x)", //
        "{{y(x)->-E^x+x*C(1)+x*ExpIntegralEi(x)}}");
  }

  @Test
  public void testAndOperatorInsteadOfList() {
    // the equations and the boundary conditions may be combined with `&&` instead of a list
    check("DSolve(y'(x)==y(x)+2 && y(0)==1, y(x), x)", //
        "{{y(x)->-2+3*E^x}}");
    check("DSolve(y''(x) + y(x) == 0 && y(0)==1 && y'(0)==0, y(x), x)", //
        "{{y(x)->Cos(x)}}");
    check("DSolve(y'(x) == -3*y(x)^2 && y(0)==2, y(x), x)", //
        "{{y(x)->2/(1+6*x)}}");
    check("DSolveValue(y'(x)==y(x)+2 && y(0)==1, y(x), x)", //
        "-2+3*E^x");
  }

  @Test
  public void testDSolveSimplified() {
    // Substituting the integration constant leaves the fractions it came with nested inside each
    // other, so the particular solution is put over a common denominator.
    check("DSolve({y'(x) == x * y(x)^2, y(0) == 2}, y(x), x)", //
        "{{y(x)->-2/(-1+x^2)}}");

    check("DSolve({y'(x) == y(x)^2, y(0) == 1}, y(x), x)", //
        "{{y(x)->-1/(-1+x)}}");

    check("DSolve({y'(x) == y(x)^3, y(0) == 1}, y(x), x)", //
        "{{y(x)->1/Sqrt(1-2*x)}}");

    // The x-factor may be any closed-form function of x, not just a monomial.
    check("DSolve({y'(x) == Cos(x) * y(x)^2, y(0) == 1}, y(x), x)", //
        "{{y(x)->1/(1-Sin(x))}}");

    // A quotient separates too: y' == x/y.
    check("DSolve({y'(x) == x / y(x), y(0) == 1}, y(x), x)", //
        "{{y(x)->Sqrt(1+x^2)}}");

    // DSolve(..., y, x) asks for the Function form.
    check("DSolve({y'(t) == -t * y(t)^2, y(0) == 1}, y, t)", //
        "{{y->Function({t},2/(2+t^2))}}");

    check("DSolve({y'(t) == (t - t^3) * y(t)^2, y(0) == 1}, y, t)", //
        "{{y->Function({t},4/(4-2*t^2+t^4))}}");

    // Undoing the Bernoulli substitution u == y^(1-n) for an even exponent gives both signs of the
    // root, and only the initial condition tells them apart: with y(0) == -1 the answer is the
    // negative branch, not the positive one.
    check("DSolve({y'(x) == x / y(x), y(0) == -1}, y(x), x)", //
        "{{y(x)->-Sqrt(1+x^2)}}");

    // Without conditions both branches are returned.
    check("DSolve(y'(x) == x / y(x), y(x), x)", //
        "{{y(x)->-Sqrt(x^2-C(1))},{y(x)->Sqrt(x^2-C(1))}}");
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

  /**
   * An autonomous equation of the third order, reduced by p == y'(y) to one of the second order in
   * p(y) and then to the separable y' == p(y). Where that quadrature is not elementary the answer
   * is the relation it gives, with the integral inert; the constants of p come first and the one of
   * the quadrature last.
   */
  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveAutonomousThirdOrder() {
    check("DSolve(y(x)*y'''(x) == y'(x)*y''(x), y(x), x)", //
        "{{y(x)->Sqrt(C(2))*Sinh(E^C(1)*x+C(3))}}");
    check("DSolve(y(x)^2*y'''(x) == y'(x)^3, y(x), x)", //
        "{{y(x)->(Sqrt(C(2))*Sinh(3/2*E^C(1)*x+3/2*C(3)))^(2/3)}}");
    check("DSolve(2*y(x)*y'''(x) == y'(x), y(x), x)", //
        "Solve(Inactive(Integrate)[1/Sqrt(-C(2)-K(1)+2*C(1)*K(1)+K(1)*Log(K(1))),{K(1),1,y(x)}]^\n" //
            + "2==(x+C(3))^2,y(x))");
    // the second order case is what it was
    check("DSolve(y(x)*y''(x) == y'(x)^2, y(x), x)", //
        "{{y(x)->E^(x*C(1))*C(2)}}");
  }

  /**
   * An autonomous equation of the second order whose quadrature is not elementary: the relation,
   * inert. With conditions the first integral is fitted as before and the quadrature may become
   * elementary.
   */
  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveAutonomousRelation() {
    check("DSolve(y''(x) == 2*y(x)^3, y(x), x)", //
        "Solve(Inactive(Integrate)[1/Sqrt(-C(1)+K(1)^4),{K(1),1,y(x)}]^2==(x+C(2))^2,y(x))");
    check("DSolve(y''(x) == Sin(y(x)), y(x), x)", //
        "Solve(Inactive(Integrate)[1/Sqrt(-C(1)-2*Cos(K(1))),{K(1),1,y(x)}]^2==(x+C(2))^2,y(x))");
    check("DSolve({y''(x) == y(x)^3, y(0) == 5, y'(0) == 25/Sqrt(2)}, y(x), x)", //
        "{{y(x)->1/(1/5-x/Sqrt(2))}}");
    // the relation differentiates back to the equation
    check("D(Inactive(Integrate)[1/Sqrt(-c+K(1)^4),{K(1),1,y(x)}], x)", //
        "y'(x)/Sqrt(-c+y(x)^4)");
  }

  /**
   * The quadrature of both branches +-p has a closed form G: G(y)^2 == (x+C)^2 is solved for y,
   * and the roots which solve the equation are the answer.
   */
  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveAutonomousSquaredClosedForm() {
    check("DSolve(y(x)^3*y''(x) == -2, y(x), x)", //
        "{{y(x)->(-I*Sqrt(-2+x^2*C(1)^2+2*x*C(1)^2*C(2)+C(1)^2*C(2)^2))/Sqrt(C(1))},{y(x)->(I*Sqrt(-\n"
            + "2+x^2*C(1)^2+2*x*C(1)^2*C(2)+C(1)^2*C(2)^2))/Sqrt(C(1))}}");
    check("s = DSolve(y''(x) == 4/y(x)^3, y, x); Simplify(y''(x) - 4/y(x)^3 /. s)", //
        "{0,0}");
    // a parameter gets a value in the check of the roots
    check("s = DSolve(y(x)^3*y''(x) == a, y, x); Simplify(y(x)^3*y''(x) - a /. s)", //
        "{0,0}");
  }

  /**
   * The antiderivative of 1/Sqrt(y^2 + a) with a parameter in it comes as ArcTanh(y/Sqrt(a + y^2)),
   * or as the two logarithms it stands for, which nothing inverted; the ArcSinh(y/Sqrt(a)) it
   * equals is inverted at once.
   */
  @Test
  public void testDSolveSeparableRadicalWithParameter() {
    check("DSolve(y'(x) == Sqrt(y(x)^2 + a), y(x), x)", //
        "{{y(x)->Sqrt(a)*Sinh(x+C(1))}}");
    check("DSolve(y'(x) == b*Sqrt(y(x)^2 + a), y(x), x)", //
        "{{y(x)->Sqrt(a)*Sinh(b*x+C(1))}}");
    check("DSolve(y'(x) == Sqrt(a - y(x)^2), y(x), x)", //
        "{{y(x)->Sqrt(a)*Sin(x+C(1))}}");
    check("DSolve(y'(x) == Sqrt(y(x)^2 - a), y(x), x)", //
        "{{y(x)->Sqrt(a)*Cosh(x+C(1))}}");
    // with a generated constant as the parameter FullSimplify leaves the logarithms alone
    check("DSolve(y'(x) == Sqrt(y(x)^2 + C(3)), y(x), x)", //
        "{{y(x)->Sqrt(C(3))*Sinh(x+C(4))}}");
  }

  /**
   * The unknown and the variable named like the dummies the integrating-factor method makes for
   * them. Two symbols of one name used to sort as equal without being equal, so products of them
   * came out in either order and the exactness test's zero did not cancel.
   */
  @Test
  public void testDSolveUnknownNamedLikeADummy() {
    // the names of the unknown and its variable change nothing
    check("DSolve(p''(Y) + p'(Y)^2/p(Y) - p'(Y)/Y == 0, p(Y), Y)", //
        "{{p(Y)->E^C(1)*Sqrt(Y^2+C(2))}}");
    check("DSolve(q''(t) + q'(t)^2/q(t) - q'(t)/t == 0, q(t), t)", //
        "{{q(t)->E^C(1)*Sqrt(t^2+C(2))}}");
  }

  @Test
  public void testDSolveEquilibriumThroughThePoint() {
    // WMA: {{y(x)->0}} - no member of the family 1/(-x^3/3-C(1)) takes the value 0
    check("DSolve({y'(x) == x^2*y(x)^2, y(1) == 0}, y(x), x)", //
        "{{y(x)->0}}");
    check("DSolve({y'(x) == x^2*y(x)^2, y(1) == 2}, y(x), x)", //
        "{{y(x)->-6/(-5+2*x^3)}}");
  }

  @Test
  public void testDSolveFewerConditionsThanConstants() {
    // The condition names one constant by the other, and the answer keeps the first: this used to
    // refuse every fit which left a constant, and then answered with the equilibrium y == 2 alone.
    check("DSolve({y''(x)==3*y'(x), y(0)==2}, y(x), x)", //
        "{{y(x)->E^(3*x)*(2-C(1))+C(1)}}");
    check("DSolve({y''(x)==3*y'(x), y(0)==2}, y, x)", //
        "{{y->Function({x},E^(3*x)*(2-C(1))+C(1))}}");
    check("DSolve({y''(x)==4*y(x), y(0)==3}, y(x), x)", //
        "{{y(x)->E^(2*x)*(3-C(1))+C(1)/E^(2*x)}}");
    // one condition on an equation of the third order leaves two constants, two leave one
    check("DSolve({y'''(x)==4*y'(x), y(0)==1}, y(x), x)", //
        "{{y(x)->C(1)/E^(2*x)+E^(2*x)*(1-C(1)-C(2))+C(2)}}");
    check("DSolve({y'''(x)==4*y'(x), y(0)==1, y'(0)==2}, y(x), x)", //
        "{{y(x)->-2*C(1)+C(1)/E^(2*x)+E^(2*x)*(1+C(1))}}");
    // a constant inside a logarithm: Solve answers for the one outside it, not for the pair
    check("DSolve({y''(x)+y'(x)^2+2*y'(x)==0, y(0)==0}, y(x), x)", //
        "{{y(x)->-2*x-Log(1-2*C(1))+Log(1-2*E^(2*x)*C(1))}}");
    check("DSolve({y''(x)+2*y'(x)^2==0, y(1)==0}, y(x), x)", //
        "{{y(x)->1/2*(-Log(2-C(1))+Log(2*x-C(1)))}}");
    // the family meets the condition and solves the equation, whatever the constant is
    check("With({s=DSolve({y''(x)+y'(x)^2+2*y'(x)==0, y(0)==0}, y, x)}, "
        + "{Simplify((y''(x)+y'(x)^2+2*y'(x)) /. s[[1]]), y(0) /. s[[1]]})", //
        "{0,0}");
    // a condition given twice is one condition
    check("DSolve({y''(x)==3*y'(x), y(0)==2, 2*y(0)==4}, y(x), x)", //
        "{{y(x)->E^(3*x)*(2-C(1))+C(1)}}");
    // conditions which do determine the solution are fitted as before
    check("DSolve({y''(x)==3*y'(x), y(0)==2, y'(0)==0, y(1)==2}, y(x), x)", //
        "{{y(x)->2}}");
    check("DSolve({y''(x)+y(x)==0, y(0)==0, y(Pi)==0}, y(x), x)", //
        "{{y(x)->C(2)*Sin(x)}}");
  }

  @Test
  public void testDSolveContradictoryConditions() {
    // DSolve: For some branches of the general solution, the given boundary conditions lead to an
    // empty solution.
    check("DSolve({y''(x)+4*y(x)==0, y(0)==0, y(Pi/2)==3}, y(x), x)", //
        "{}");
    check("DSolve({y'(x)==2*y(x), y(0)==1, y(1)==5}, y(x), x)", //
        "{}");
    check("DSolve({y''(x)==3*y'(x), y(0)==2, y(0)==3}, y(x), x)", //
        "{}");
    check("DSolve({y'(x)==2*y(x), y(0)==1, y(1)==E^2}, y(x), x)", //
        "{{y(x)->E^(2*x)}}");
    // not of the first degree in the constant, so a contradiction is not a proof: stays as it is
    // DSolve: For some branches of the general solution, unable to solve for the conditions
    check("DSolve({y'(x)==y(x)^2, y(0)==1, y(1)==5}, y(x), x)", //
        "DSolve({y'(x)==y(x)^2,y(0)==1,y(1)==5},y(x),x)");
  }

  @Test
  public void testDSolveFittedAnswerAsHyperbolicFunction() {
    // was (2-2*E^(4*x))/(-1-E^(4*x))
    check("DSolve({y''(x)+2*y(x)*y'(x)==0, y(0)==0, y'(0)==4}, y(x), x)", //
        "{{y(x)->2*Tanh(2*x)}}");
    check("DSolve({y''(x)-2*y(x)*y'(x)==0, y(0)==0, y'(0)==-4}, y(x), x)", //
        "{{y(x)->-2*Tanh(2*x)}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveHigherDegreeInTheDerivative() {
    // Solved for y'(x), every root is an equation of its own and every one of them is answered.
    check("DSolve(y'(x)^2+4*y(x)^2==9, y(x), x)", //
        "{{y(x)->-3/2*Sin(2*x-2*C(1))},{y(x)->3/2*Sin(2*x+2*C(1))}}");
    check("DSolve(y'(x)^2==9*y(x), y(x), x)", //
        "{{y(x)->9/4*x^2+3*x*C(1)+C(1)^2},{y(x)->9/4*x^2-3*x*C(1)+C(1)^2}}");
    check("DSolve(9*y(x)^2==x^2*y'(x)^2, y(x), x)", //
        "{{y(x)->C(1)/x^3},{y(x)->x^3*C(1)}}");
    check("DSolve(x*y'(x)^2-2*y(x)*y'(x)-x==0, y(x), x)", //
        "{{y(x)->x*Sinh(C(1)-Log(x))},{y(x)->x*Sinh(C(1)+Log(x))}}");
    check("DSolve({y'(x)^2+4*y(x)^2==9, y(0)==0}, y(x), x)", //
        "{{y(x)->-3/2*Sin(2*x)},{y(x)->3/2*Sin(2*x)}}");
    // roots with a first integral only: one relation for each
    check("DSolve((4-y(x)^2)*y'(x)^2==1, y(x), x)", //
        "{Solve(x+2*ArcSin(y(x)/2)+1/2*y(x)*Sqrt(4-y(x)^2)==C(1),y(x)),Solve(-x+2*ArcSin(y(x)/\n"
            + "2)+1/2*y(x)*Sqrt(4-y(x)^2)==C(1),y(x))}");
    // a Lagrange equation which is isobaric (y of weight 2): with y == x^2*u the roots separate,
    // and their first integrals are the answer
    check("DSolve(y(x)==3*x*y'(x)+y'(x)^2, y(x), x)", //
        "{Solve(Log(x)+2/5*Log(2-Sqrt(9+(4*y(x))/x^2))+3/5*Log(3+Sqrt(9+(4*y(x))/x^2))==C(\n"
            + "1),y(x)),Solve(Log(x)+3/5*Log(3-Sqrt(9+(4*y(x))/x^2))+2/5*Log(2+Sqrt(9+(4*y(x))/x^\n"
            + "2))==C(1),y(x))}");
    // roots free of y, and an equation which factors, as before
    check("DSolve(y'(x)^2 - 5*y'(x) + 6 == 0, y(x), x)", //
        "{{y(x)->3*x+C(1)},{y(x)->2*x+C(1)}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveTotalDerivative() {
    // (y^2)''' + (y^2)'' == Cos(x): the left side is integrated and the cascade asked again
    // two branches +-Sqrt(...) with three constants; put back into the equation at a point
    check(
        "With({s=DSolve(2*y(x)*y'''(x)+2*(y(x)+3*y'(x))*y''(x)+2*y'(x)^2==Cos(x), y, x)}, "
            + "{Length(s), Length(Union(Cases(s, C(_), Infinity))), "
            + "Chop(N((2*y(x)*y'''(x)+2*(y(x)+3*y'(x))*y''(x)+2*y'(x)^2-Cos(x)) /. s "
            + "/. {C(1)->2, C(2)->3, C(3)->5, x->7/10}))})", //
        "{2,3,{0,0}}");
    // (y^3)''' == x
    check("DSolve(3*y(x)^2*y'''(x)+18*y(x)*y'(x)*y''(x)+6*y'(x)^3==x, y(x), x)", //
        "{{y(x)->3^(1/3)*(x^4/72+1/6*x^2*C(1)+1/3*x*C(2)+C(3))^(1/3)}}");
    // (y^2)'''/2 == -x
    check("DSolve(y(x)*y'''(x)+3*y'(x)*y''(x)+x==0, y(x), x)", //
        "{{y(x)->Sqrt(2)*Sqrt(-x^4/24+1/2*x^2*C(1)+x*C(2)+C(3))},{y(x)->-Sqrt(2)*Sqrt(-x^\n"
            + "4/24+1/2*x^2*C(1)+x*C(2)+C(3))}}");
    check(
        "With({s=DSolve(y(x)*y'''(x)+3*y'(x)*y''(x)+x==0, y, x)}, "
            + "Chop(N((y(x)*y'''(x)+3*y'(x)*y''(x)+x) /. s "
            + "/. {C(1)->2, C(2)->3, C(3)->5, x->7/10})))", //
        "{0,0}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveBesselOfImaginaryOrder() {
    // printed "General: Invalid comparison with I*2*Sqrt(5) attempted." from the rule for the
    // half-integer orders, which asked whether the order is positive
    check("DSolve(x^2*y''(x)+x*y'(x)+(x+5)*y(x)==0, y(x), x)", //
        "{{y(x)->BesselJ(I*2*Sqrt(5),2*Sqrt(x))*C(1)+BesselY(I*2*Sqrt(5),2*Sqrt(x))*C(2)}}");
    check("BesselK(I*Sqrt(3), z)", //
        "BesselK(I*Sqrt(3),z)");
    check("BesselI(3/2, z)", //
        "Sqrt(2/Pi)*Sqrt(z)*(Cosh(z)/z-Sinh(z)/z^2)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveSymbolicConjugateRoots() {
    // The roots +-I*w are a conjugate pair when w is read as real, which is how a coefficient is
    // meant: these came back as C(1)/E^(I*w*x)+E^(I*w*x)*C(2), and with a number for w as Cos/Sin.
    check("DSolve(y''(x) + q^2*y(x) == 0, y(x), x)", //
        "{{y(x)->C(1)*Cos(q*x)+C(2)*Sin(q*x)}}");
    check("DSolve(y''(x) + q*y(x) == 0, y(x), x)", //
        "{{y(x)->C(1)*Cos(Sqrt(q)*x)+C(2)*Sin(Sqrt(q)*x)}}");
    check("DSolve(y''(x) + 2*p*y'(x) + (p^2 + 9)*y(x) == 0, y(x), x)", //
        "{{y(x)->(C(2)*Cos(3*x))/E^(p*x)+(C(1)*Sin(3*x))/E^(p*x)}}");
    // WMA: a symbolic frequency beside a damping term stays E^((-p-I*q)*x), E^((-p+I*q)*x)
    check("DSolve(y''(x) + 2*p*y'(x) + (p^2 + q^2)*y(x) == 0, y(x), x)", //
        "{{y(x)->C(1)/E^(p*x+I*q*x)+C(2)/E^(p*x-I*q*x)}}");
    check("DSolve(y'''(x) + q^2*y'(x) == 0, y(x), x)", //
        "{{y(x)->C(1)+C(2)*Cos(q*x)+C(3)*Sin(q*x)}}");
    // the characteristic polynomial is (r^2+q^2)*(r^2+9*q^2); a double pair
    check("DSolve(y''''(x) + 10*q^2*y''(x) + 9*q^4*y(x) == 0, y(x), x)", //
        "{{y(x)->C(1)*Cos(q*x)+C(3)*Cos(3*q*x)+C(2)*Sin(q*x)+C(4)*Sin(3*q*x)}}");
    check("DSolve(y''''(x) + 2*q^2*y''(x) + q^4*y(x) == 0, y(x), x)", //
        "{{y(x)->C(1)*Cos(q*x)+x*C(3)*Cos(q*x)+C(2)*Sin(q*x)+x*C(4)*Sin(q*x)}}");
    // fitted and forced
    check("DSolve({y''(x) + q^2*y(x) == 0, y(0) == 3, y'(0) == 0}, y(x), x)", //
        "{{y(x)->3*Cos(q*x)}}");
    check("DSolve(y''(x) + q^2*y(x) == Cos(2*x), y(x), x)", //
        "{{y(x)->Cos(2*x)/(-4+q^2)+C(1)*Cos(q*x)+C(2)*Sin(q*x)}}");
    // real roots, and a discriminant of unknown sign, stay exponentials
    check("DSolve(y''(x) - q^2*y(x) == 0, y(x), x)", //
        "{{y(x)->E^(q*x)*C(1)+C(2)/E^(q*x)}}");
    check("DSolve(y''(x) + p*y'(x) + q*y(x) == 0, y(x), x)", //
        "{{y(x)->C(1)/E^(1/2*p*x+1/2*Sqrt(p^2-4*q)*x)+C(2)/E^(1/2*p*x-1/2*Sqrt(p^2-4*q)*x)}}");
    // numbers, as before
    check("DSolve(y''(x) + 9*y(x) == 0, y(x), x)", //
        "{{y(x)->C(1)*Cos(3*x)+C(2)*Sin(3*x)}}");
    check("ComplexExpand(Im(I*q))", //
        "q");
    check("ComplexExpand(Re(-I*q))", //
        "0");
    check("ComplexExpand(Re(q), q)", //
        "Re(q)");
  }

  @Test
  public void testDSolveThroughRadicalAndProductLog() {
    // p/Sqrt(1+p^2) == x/3 + c is solved for p now, and the equation of a circle of radius 3
    // follows; put back into the equation at a point
    check(
        "With({s=DSolve(3*y''(x) == (1 + y'(x)^2)^(3/2), y, x)}, {Length(s), "
            + "Length(Union(Cases(s, C(_), Infinity))), Chop(N((3*y''(x) - (1 + y'(x)^2)^(3/2)) "
            + "/. s[[1]] /. {C(1) -> 1/7, C(2) -> 2, x -> 3/10}))})", //
        "{1,2,0}");
    // the relation c*y/a + ... Log(b+a*y) == x + C(1) is inverted with ProductLog
    check(
        "With({s=DSolve(y'(x) == (2 + p*y(x))/(5 + q*y(x)), y, x)}, {Length(s), "
            + "!FreeQ(s, ProductLog), Chop(N((y'(x) - (2 + p*y(x))/(5 + q*y(x))) "
            + "/. s[[1]] /. {C(1) -> 1/3, p -> 3/2, q -> 7/10, x -> 1/5}))})", //
        "{1,True,0}");
    // one fraction instead of three with the same denominator
    check("DSolve(y'(x) == -p*(y(x) - 2)^2, y(x), x)", //
        "{{y(x)->(1+2*p*x+2*p*C(1))/(p*x+p*C(1))}}");
  }

  @Test
  public void testDSolveClairautRelation() {
    // WMA: {{y[x] -> x C[1] - Sqrt[1 + C[1]^2]}, {y[x] -> x C[1] + Sqrt[1 + C[1]^2]}}
    check("DSolve((y(x) - x*y'(x))^2 == 1 + y'(x)^2, y(x), x)", //
        "{{y(x)->x*C(1)-Sqrt(1+C(1)^2)},{y(x)->x*C(1)+Sqrt(1+C(1)^2)}}");
  }

  @Test
  public void testDSolveGeneralizedAiry() {
    // WMA: C[1] HypergeometricPFQ[{}, {1/2, 3/4}, x^4/64] + ..., constant factors absorbed
    check("DSolve(y'''(x) == x*y(x), y(x), x)", //
        "{{y(x)->C(1)*HypergeometricPFQ({},{1/2,3/4},x^4/64)+x*C(2)*HypergeometricPFQ({},{\n"
            + "3/4,5/4},x^4/64)+x^2*C(3)*HypergeometricPFQ({},{5/4,3/2},x^4/64)}}");
    check("DSolve(y''''(x) == x*y(x), y(x), x)", //
        "{{y(x)->C(1)*HypergeometricPFQ({},{2/5,3/5,4/5},x^5/625)+x*C(2)*HypergeometricPFQ({},{\n"
            + "3/5,4/5,6/5},x^5/625)+x^2*C(3)*HypergeometricPFQ({},{4/5,6/5,7/5},x^5/625)+x^3*C(\n"
            + "4)*HypergeometricPFQ({},{6/5,7/5,8/5},x^5/625)}}");
    // WMA returns {}
    check("DSolve(y'''(x) == k*x^2*y(x), y(x), x)", //
        "{{y(x)->C(1)*HypergeometricPFQ({},{3/5,4/5},1/125*k*x^5)+x*C(2)*HypergeometricPFQ({},{\n"
            + "4/5,6/5},1/125*k*x^5)+x^2*C(3)*HypergeometricPFQ({},{6/5,7/5},1/125*k*x^5)}}");
    // the truncated series of a basis function leaves only the truncation term
    check(
        "s = Normal(Series(x^2*HypergeometricPFQ({},{5/4,3/2},x^4/64), {x, 0, 20})); "
            + "Expand(D(s,{x,3}) - x*s)", //
        "-x^19/923863449600");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveBesselTwoPowers() {
    // WMA: Sqrt(x)*BesselI(-Sqrt(5)/3, 2*x^(3/2)/3) and Sqrt(x)*BesselI(Sqrt(5)/3, 2*x^(3/2)/3)
    check("DSolve(y''(x) == (x + 1/x^2)*y(x), y(x), x)", //
        "{{y(x)->Sqrt(x)*BesselI(Sqrt(5)/3,2/3*x^(3/2))*C(1)+Sqrt(x)*BesselK(Sqrt(5)/3,2/\n"
            + "3*x^(3/2))*C(2)}}");
    check("DSolve(y''(x) == (-x^3 + 2/x^2)*y(x), y(x), x)", //
        "{{y(x)->Sqrt(x)*BesselJ(3/5,2/5*x^(5/2))*C(1)+Sqrt(x)*BesselY(3/5,2/5*x^(5/2))*C(\n"
            + "2)}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveRationalParticularSolution() {
    // WMA: 1/2*(Pi*BesselJ(1,x)*BesselY(0,x)-Pi*BesselJ(0,x)*BesselY(1,x)), which is 1/x
    check("DSolve(x^2*y''(x) + x*y'(x) + (x^2 - 1)*y(x) == x, y(x), x)", //
        "{{y(x)->1/x+BesselJ(1,x)*C(1)+BesselY(1,x)*C(2)}}");
    // a pole of order 3, beyond a fixed bound of 2: the forcing's pole order bounds the solution's
    check("DSolve(x^2*y''(x) + x*y'(x) + (x^2 - 1)*y(x) == 8/x^3 + 1/x, y(x), x)", //
        "{{y(x)->1/x^3+BesselJ(1,x)*C(1)+BesselY(1,x)*C(2)}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveBesselOfOrderOneAndTwoThirdsIsAiry() {
    // WMA: Bessel's functions of order 1/3 and 2/3 in 2/3*x^(3/2) are written as Airy functions
    check("DSolve(x^2*y''(x) + x*y'(x) + (x^3 - 1/4)*y(x) == 0, y(x), x)", //
        "{{y(x)->(AiryAi((-1)^(1/3)*x)*C(1))/Sqrt(x)+(AiryBi((-1)^(1/3)*x)*C(2))/Sqrt(x)}}");
    check("DSolve(x^2*y''(x) + x*y'(x) + (-x^3 - 1)*y(x) == 0, y(x), x)", //
        "{{y(x)->(AiryAiPrime(x)*C(1))/x+(AiryBiPrime(x)*C(2))/x}}");
    check("DSolve(x^2*y''(x) + x*y'(x) + (4*x^3 - 1)*y(x) == 0, y(x), x)", //
        "{{y(x)->(AiryAiPrime((-1)^(1/3)*2^(2/3)*x)*C(1))/x+(AiryBiPrime((-1)^(1/3)*2^(2/\n"
            + "3)*x)*C(2))/x}}");
    check("DSolve(y''(x) == (x + 3/(4*x^2))*y(x), y(x), x)", //
        "{{y(x)->(AiryAiPrime(x)*C(1))/Sqrt(x)+(AiryBiPrime(x)*C(2))/Sqrt(x)}}");
    // WMA: order 4/3 and 1/5, and order 1/3 in x^3/3, stay Bessel functions
    check("DSolve(x^2*y''(x) + x*y'(x) + (x^3 - 4)*y(x) == 0, y(x), x)", //
        "{{y(x)->BesselJ(4/3,2/3*x^(3/2))*C(1)+BesselY(4/3,2/3*x^(3/2))*C(2)}}");
    check("DSolve(x^2*y''(x) + x*y'(x) + (x^3 - 9/100)*y(x) == 0, y(x), x)", //
        "{{y(x)->BesselJ(1/5,2/3*x^(3/2))*C(1)+BesselY(1/5,2/3*x^(3/2))*C(2)}}");
    check("DSolve(y''(x) == (x^4 + 3/(4*x^2))*y(x), y(x), x)", //
        "{{y(x)->Sqrt(x)*BesselI(1/3,x^3/3)*C(1)+Sqrt(x)*BesselK(1/3,x^3/3)*C(2)}}");
  }

  /**
   * A forcing term which is switched on at a symbolic point, and an equation without a closed
   * form which has to come back unevaluated in bounded time.
   */
  @Test
  @Tag(TestTags.SLOW)
  public void testSymbolicBreakPoint() {
    check("DSolve({y'(t)-2*y(t)==UnitStep(t-b), y(0)==3}, y(t), t)", //
        "{{y(t)->(6*E^(2*b)-UnitStep(-b)+E^(2*b)*UnitStep(-b))/(2*E^(2*b-2*t))-UnitStep(-b+t)/\n2+UnitStep(-b+t)/(2*E^(2*b-2*t))}}");
    check("DSolve(y'(t)+y(t)==E^(-t)*UnitStep(t-b), y(t), t)", //
        "{{y(t)->C(1)/E^t+(-b*UnitStep(-b+t))/E^t+(t*UnitStep(-b+t))/E^t}}");
    check("DSolve((x^3+2)*y''(x)+x*y'(x)+y(x)==0, y(x), x)", //
        "DSolve(y(x)+x*y'(x)+(2+x^3)*y''(x)==0,y(x),x)");
  }

  @Test
  public void testBernoulliWithASumAsCoefficient() {
    // q*(x^2+2)*y^3 is a sum of two terms once expanded
    check("DSolve(x*y'(x)+y(x)==q*(x^2+2)*y(x)^3, y(x), x)", //
        "{{y(x)->-1/Sqrt(2*q+x^2*C(1)-2*q*x^2*Log(x))},{y(x)->1/Sqrt(2*q+x^2*C(1)-2*q*x^2*Log(x))}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testRiccatiParticularSolutions() {
    // a polynomial particular solution: x^2-2 (and x^2+2)
    check("DSolve(y'(x)==4+2*x-x^4+2*x^2*y(x)-y(x)^2, y(x), x)", //
        "{{y(x)->-2+x^2+1/(1/4+C(1)/E^(4*x))}}");
    // a function of the coefficients: Sin(x)
    check("DSolve(y'(x)==y(x)^2-2*Sin(x)*y(x)+Cos(x)+Sin(x)^2, y(x), x)", //
        "{{y(x)->1/(-x+C(1))+Sin(x)}}");
  }

  @Test
  public void testRiccatiThroughABesselEquation() {
    // y == -u'/(a*u) leaves u'' + u'/x + 4*u == 0
    check("DSolve(x*y'(x)+4*x^2+y(x)^2==0, y(x), x)", //
        "{{y(x)->(-2*x*BesselY(1,2*x)-2*x*BesselJ(1,2*x)*C(1))/(BesselY(0,2*x)+BesselJ(0,\n"
            + "2*x)*C(1))}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testVariationOfParametersWithASquaredDenominator() {
    // the integrand x*E^x/(2+E^x)^2 integrates factored, not expanded
    check("DSolve(y''(x)-2*y'(x)+y(x)==E^(2*x)/(2+E^x)^2, y(x), x)", //
        "{{y(x)->-1/2*E^x*x+E^x*C(1)+E^x*x*C(2)+1/2*E^x*Log(2+E^x)}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveInertIntegrals() {
    // the integrating factor and the forcing are free functions: both integrals stay inert
    check("DSolve(y'(x)==u(x)*y(x)+v(x), y(x), x)", //
        "{{y(x)->E^Inactive(Integrate)[u(K(1)),{K(1),1,x}]*C(1)+E^Inactive(Integrate)[u(K(\n" //
            + "1)),{K(1),1,x}]*Inactive(Integrate)[v(K(2))/E^Inactive(Integrate)[u(K(1)),{K(1),\n" //
            + "1,K(2)}],{K(2),1,x}]}}");
    // the integrating factor is elementary, the integral of E^(2*x+x^3) is not
    check("DSolve(y'(x)==E^(x^3)-2*y(x), y(x), x)", //
        "{{y(x)->C(1)/E^(2*x)+Inactive(Integrate)[E^(2*K(1)+K(1)^3),{K(1),1,x}]/E^(2*x)}}");
    // separable: the inverse of the inert integral in y, applied to the one in x
    check("DSolve(y'(x)==r(x)*s(y(x)), y(x), x)", //
        "{{y(x)->InverseFunction(Inactive(Integrate)[1/s(K(1)),{K(1),1,#1}]&)[C(1)+Inactive(Integrate)[r(K(\n" //
            + "2)),{K(2),1,x}]]}}");
    // no particular solution is looked for among free functions such as h(x)
    check("DSolve(y'(x)==y(x)^2-h(x)^2+h'(x), y(x), x)", //
        "DSolve(y'(x)==-h(x)^2+y(x)^2+h'(x),y(x),x)");
    // variation of parameters with integrals which have no closed form
    check("DSolve(y''(x)+4*y(x)==E^(x^3), y(x), x)", //
        "{{y(x)->C(1)*Cos(2*x)+C(2)*Sin(2*x)+1/2*Sin(2*x)*Inactive(Integrate)[E^K(2)^3*Cos(\n" //
            + "2*K(2)),{K(2),1,x}]-1/2*Cos(2*x)*Inactive(Integrate)[E^K(1)^3*Sin(2*K(1)),{K(1),\n" //
            + "1,x}]}}");
    // with a condition the integrals start at its point, where they are zero
    check("DSolve({y'(x)==u(x)*y(x)+v(x),y(0)==1}, y(x), x)", //
        "{{y(x)->E^Inactive(Integrate)[u(K(1)),{K(1),0,x}]*(1+Inactive(Integrate)[v(K(2))/E^Inactive(Integrate)[u(K(\n" //
            + "1)),{K(1),0,K(2)}],{K(2),0,x}])}}");
    check("DSolve({y'(x)==E^(x^3)-2*y(x),y(0)==1}, y(x), x)", //
        "{{y(x)->(1+Inactive(Integrate)[E^(2*K(1)+K(1)^3),{K(1),0,x}])/E^(2*x)}}");
  }

  /**
   * Kummer's equation with a polynomial solution, where the second solution needs
   * ExpIntegralEi, also with the argument scaled.
   */
  @Test
  @Tag(TestTags.SLOW)
  public void testDSolveDegenerateKummer() {
    check("DSolve(x*y''(x) + (2 - x)*y'(x) + 3*y(x) == 0, y(x), x)", //
        "{{y(x)->C(1)-3/2*x*C(1)+1/2*x^2*C(1)-1/24*x^3*C(1)+13/12*E^x*C(2)+(-E^x*C(2))/(4*x)-\n"
            + "11/24*E^x*x*C(2)+1/24*E^x*x^2*C(2)+C(2)*ExpIntegralEi(x)-3/2*x*C(2)*ExpIntegralEi(x)+\n"
            + "1/2*x^2*C(2)*ExpIntegralEi(x)-1/24*x^3*C(2)*ExpIntegralEi(x)}}");
    check("DSolve(x*y''(x) + (1 - 3*x)*y'(x) + 6*y(x) == 0, y(x), x)", //
        "{{y(x)->C(1)-6*x*C(1)+9/2*x^2*C(1)+3/2*E^(3*x)*C(2)-3/2*E^(3*x)*x*C(2)+C(2)*ExpIntegralEi(\n"
            + "3*x)-6*x*C(2)*ExpIntegralEi(3*x)+9/2*x^2*C(2)*ExpIntegralEi(3*x)}}");
  }

  @Test
  public void testDSolveMachineNumberCoefficients() {
    // the characteristic roots 0.25 and -1.75 are inexact; the forcing resonates with 0.25
    check("DSolve(y''(x)+1.5*y'(x)-0.4375*y(x)==Exp(0.25*x), y(x), x)", //
        "{{y(x)->0.5*E^(0.25*x)*x+C(1)/E^(1.75*x)+E^(0.25*x)*C(2)}}");
    check("DSolve(y''(x)+0.75*y(x)==0, y(x), x)", //
        "{{y(x)->C(1)*Cos(0.866025*x)+C(2)*Sin(0.866025*x)}}");
    check("DSolve(y''(x)+1.5*y'(x)-0.4375*y(x)==Cos(2.0*x), y(x), x)", //
        "{{y(x)->C(1)/E^(1.75*x)+E^(0.25*x)*C(2)-0.154663*Cos(2.0*x)+0.104561*Sin(2.0*x)}}");
    check("DSolve({y''(x)+1.5*y'(x)-0.4375*y(x)==0, y(0)==2.0, y'(0)==0.5}, y(x), x)", //
        "{{y(x)->2.0*E^(0.25*x)}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDecimalSolutionKeepsIntegrationVariable() {
    // the index of the integration variable stays an integer
    check("DSolve({y'(t)==Exp(Sin(t))-0.25, y(0)==3}, y(t), t)", //
        "{{y(t)->3.0+0.25*Inactive(Integrate)[-1.0+4.0*E^Sin(K(1)),{K(1),0.0,t}]}}");
  }

  @Test
  public void testQuotientsOfAnIntegratingFactor() {
    check("DSolve((2+x)*y'(x)+2*y(x)==x,y(x),x)", //
        "{{y(x)->(x^2+x^3/3)/(2+x)^2+C(1)/(2+x)^2}}");
    check("DSolve({(2+x)*y'(x)+2*y(x)==x,y(0)==1},y(x),x)", //
        "{{y(x)->(12+3*x^2+x^3)/(3*(2+x)^2)}}");
  }
}
