package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

public class ReduceTest extends ExprEvaluatorTestCase {

  @Test
  public void testReduce001() {
    check("Reduce({x > 1 && x < 5, x >= 5 && x < 8})", //
        "False");
  }

  @Test
  public void testReduceComplexValuedInequality() {
    // a nonreal constant with the domain Reals: Reduce::nddc, unevaluated
    check("Reduce(2*I > 0, y, Reals)", //
        "Reduce(I*2>0,y,Reals)");
    check("Reduce(y - 3*I > 0, y, Reals)", //
        "Reduce(-I*3+y>0,y,Reals)");
    check("Reduce(E^(2*I*y) > 0, y, Reals)", //
        "Reduce(E^(I*2*y)>0,y,Reals)");
    // complex variables: not decided from the value at one point
    check("Reduce(E^(2*I*y) > 0, y)", //
        "Reduce(E^(I*2*y)>0,y)");
    // real relations are unchanged
    check("Reduce(y^2 < 9, y, Reals)", //
        "y>-3&&y<3");
  }

  @Test
  public void testReduceInequalityByExtrema() {
    // globally decided via Minimize/Maximize: min(x^2+1) == 1 > 0
    check("Reduce(x^2 + 1 > 0, x)", //
        "x∈Reals");
    check("Reduce(x^2 + 1 >= 0, x)", //
        "x∈Reals");
    check("Reduce(x^2 + 1 < 0, x)", //
        "False");
    check("Reduce(x^2 + 1 <= 0, x)", //
        "False");
    // max(-x^2 - 1) == -1 < 0
    check("Reduce(-x^2 - 1 < 0, x)", //
        "x∈Reals");
  }

  @Test
  public void testReduce002() {
    check("Reduce(x > 1 && x < 5 || x >= 5 && x < 8)", //
        "x>1&&x<8");
    check("Reduce(x > 1 && x < 5 || x >= 9/2 && x < 8)", //
        "x>1&&x<8");
    check("Reduce(x > 1 && x < 4 || x >= 9/2 && x < 8)", //
        "(x>1&&x<4)||(x>=9/2&&x<8)");
  }

  @Test
  public void testReduceXReals() {
    check("Reduce(x > 1 && x < 5 || x >= 5 && x < 8,x,Reals)", //
        "x>1&&x<8");
    check("Reduce(x > 1 && x < 5 || x >= 9/2 && x < 8,x,Reals)", //
        "x>1&&x<8");
    check("Reduce(x > 1 && x < 4 || x >= 9/2 && x < 8,x,Reals)", //
        "(x>1&&x<4)||(x>=9/2&&x<8)");
  }

  @Test
  public void testReduce003() {
    check("Reduce({x > 1, x > 2, x >= 5})", //
        "x>=5");
    check("Reduce({x > 1, x > 2, x > 5})", //
        "x>5");
  }

  @Test
  public void testReduce004() {
    check("Reduce({x < 1, x < 2, x <= 5})", //
        "x<1");
    check("Reduce({x <= 1, x < 2, x <= 5})", //
        "x<=1");
  }

  @Test
  public void testReduceEquals() {
    check("Reduce(x == 1 || x == 42)", //
        "x==1||x==42");
    check("Reduce({x == 7, x <= 7})", //
        "x==7");
    check("Reduce({x == 7, x < 7})", //
        "False");
    check("Reduce({x == 13/2, x <= 7})", //
        "x==13/2");
    check("Reduce({x == 13/2, x <= 5})", //
        "False");
    check("Reduce({x == 13/2, x >= 7})", //
        "False");
    check("Reduce({x == 13/2, x >= 5})", //
        "x==13/2");
    check("Reduce({x > 1, x > 2, x == 5})", //
        "x==5");
  }

  @Test
  public void testReduce005() {
    check("Reduce(x<1 &&x < 2 || x < 7 && x>1/2)", //
        "x<7");

    check("Reduce(x>1 &&x < 2 || x < 7 && x>1/2)", //
        "x>1/2&&x<7");
    check("Reduce(x<1 &&x < 2 )", //
        "x<1");

    check("Reduce(x > 1 && x < 4 || x >= 4)", //
        "x>1");
    check("Reduce(x < 2 || x < 7 && x>3)", //
        "x<2||(x>3&&x<7)");
    check("Reduce(x < 2 || x < 7 && x>1/2)", //
        "x<7");
  }

  @Test
  public void testReduce006() {
    check(
        "Reduce((x==1||x==-1||x==(-1)^(1/3)||x==-(-1)^(1/3)||x==(-1)^(2/3)||x==-(-1)^(2/3))&&x<0,x)", //
        "x==-1");
    check(
        "Reduce((x==1||x==-1||x==(-1)^(1/3)||x==-(-1)^(1/3)||x==(-1)^(2/3)||x==-(-1)^(2/3))&&x>0,x)", //
        "x==1");
    check("Reduce(x^6-1==0&&x>0,x)", //
        "x==1");
    check("Reduce(x^6-1==0,x,Reals)", //
        "x==-1||x==1");
    check("Reduce(x^6-1==0,x,Complexes)", //
        "x==-1||x==1||x==-(-1)^(1/3)||x==(-1)^(1/3)||x==-(-1)^(2/3)||x==(-1)^(2/3)");
    check("Reduce(x==1&&x>0,x)", //
        "x==1");

    check("Reduce(x>0&&x==(-1),x)", //
        "False");
    check("Reduce(x==(-1)&&x>0,x)", //
        "False");

    // complex values should return False
    check("Reduce(x==(-1)^(2/3)&&x>0,x)", //
        "False");
    // ommit variable
    check("Reduce(x^6-1==0&&x>0 )", //
        "x==1");
  }

  @Test
  public void testReduceQuadratic() {
    check("Reduce(a*x^2 + b*x + c == 0, x)", //
        "(a!=0&&(x==(-b-Sqrt(b^2-4*a*c))/(2*a)||x==(-b+Sqrt(b^2-4*a*c))/(2*a)))||(a==0&&b!=\n"
            + "0&&x==-c/b)||(a==0&&b==0&&c==0)");
    // parametric quadratic equation with a positivity constraint: the reduction of the equation
    // needs a condition on the parameters which the interval engine can't express, so the equation
    // is kept beside the constraint instead of being dropped
    check("Reduce(a*x^2 + b*x + c == 0&&x>0, x)", //
        "x>0&&c+b*x+a*x^2==0");
  }

  /**
   * A linear equation whose leading coefficient can vanish needs the same case analysis as a
   * quadratic one: the generic case, and the degenerate case in which the coefficient is zero.
   */
  @Test
  public void testReduceParametricLinear() {
    check("Reduce(a*x == 1, x)", //
        "a!=0&&x==1/a");
    // if the coefficient vanishes the equation degenerates to `0 == b`
    check("Reduce(a*x == b, x)", //
        "(a!=0&&x==b/a)||(a==0&&b==0)");
    check("Reduce(a*x + b == 0, x)", //
        "(a!=0&&x==-b/a)||(a==0&&b==0)");
    check("Reduce(a*x == 0, x)", //
        "(a!=0&&x==0)||a==0");
    check("Reduce((a + 1)*x == 2, x)", //
        "a!=-1&&x==2/(1+a)");
    check("Reduce(a*x + b*x == 1, x)", //
        "a+b!=0&&x==1/(a+b)");
    // a numeric leading coefficient cannot vanish, so no case analysis is generated
    check("Reduce(2*x == 1, x)", //
        "x==1/2");
    check("Reduce(x + 1 == 0, x)", //
        "x==-1");
    check("Reduce(0*x == 1, x)", //
        "False");
  }

  @Test
  public void testReduceMultivariate() {
    check("Reduce(x^2 - y^3 == 1, {x, y})", //
        "y==-(1-x^2)^(1/3)||y==(-1)^(1/3)*(1-x^2)^(1/3)||y==-(-1)^(2/3)*(1-x^2)^(1/3)");
    check("Reduce(x + y == 1, {x, y})", //
        "y==1-x");
  }

  @Test
  public void testReduceComplexes() {
    check("Reduce(x^3==EulerGamma,x)", //
        "x==-(-EulerGamma)^(1/3)||x==EulerGamma^(1/3)||x==(-1)^(2/3)*EulerGamma^(1/3)");
    check("Reduce(x^6-1==0,x)", //
        "x==-1||x==1||x==-(-1)^(1/3)||x==(-1)^(1/3)||x==-(-1)^(2/3)||x==(-1)^(2/3)");
  }

  @Test
  public void testReduceConstant() {
    check("Reduce(x^3==EulerGamma,x,Reals)", //
        "x==EulerGamma^(1/3)");
  }

  @Test
  public void testReduceIntegersEquation() {
    check("Reduce(x^2 == 4, x, Integers)", //
        "x==-2||x==2");
    // no integer root
    check("Reduce(x^2 == 3, x, Integers)", //
        "False");
    // equation combined with an inequality constraint
    check("Reduce(x^2 == 4 && x > 0, x, Integers)", //
        "x==2");
  }

  @Test
  public void testReduceIntegersInterval() {
    check("Reduce(x > 0 && x < 4, x, Integers)", //
        "x==1||x==2||x==3");
  }

  @Test
  public void testReducePrimes() {
    check("Reduce(x > 1 && x < 10, x, Primes)", //
        "x==2||x==3||x==5||x==7");
  }

  /**
   * A linear system over the integers is a lattice coset, reported with one fresh parameter per
   * degree of freedom. The basis is in Hermite normal form and the offset is reduced against it,
   * so the same solution set is always reported the same way.
   */
  @Test
  public void testReduceLinearDiophantine() {
    check("Reduce(2*x + 3*y == 1, {x, y}, Integers)", //
        "C(1)∈Integers&&x==2+3*C(1)&&y==-1-2*C(1)");
    // 2 x == 4 y is x == 2 t, y == t; it is not y == x/2, which is not an integer for odd x
    check("Reduce(2*x == 4*y, {x, y}, Integers)", //
        "C(1)∈Integers&&x==2*C(1)&&y==C(1)");
    check("Reduce(3*x + 5*y == 7, {x, y}, Integers)", //
        "C(1)∈Integers&&x==4+5*C(1)&&y==-1-3*C(1)");
    // the greatest common divisor of the coefficients does not divide the right hand side
    check("Reduce(2*x + 4*y == 5, {x, y}, Integers)", //
        "False");
    // a variable the equation never mentions stays itself under its own membership
    check("Reduce(2*x == 4, {x, y}, Integers)", //
        "y∈Integers&&x==2");
  }

  /**
   * More unknowns than equations means more degrees of freedom, and the parameters share one
   * membership condition. Enumerating a prefix of such a set, as the constraint solver did, is an
   * arbitrary answer to a question with infinitely many solutions.
   */
  @Test
  public void testReduceLinearSystem() {
    check("Reduce(2*x + 3*y == 5*z, {x, y, z}, Integers)", //
        "(C(1)|C(2))∈Integers&&x==C(1)&&y==C(1)+5*C(2)&&z==C(1)+3*C(2)");
    check("Reduce(x + y + z == 1, {x, y, z}, Integers)", //
        "(C(1)|C(2))∈Integers&&x==C(1)&&y==C(2)&&z==1-C(1)-C(2)");
    check("Reduce(2*x + 3*y == 5*z, {x, y, z, w}, Integers)", //
        "w∈Integers&&(C(1)|C(2))∈Integers&&x==C(1)&&y==C(1)+5*C(2)&&z==C(1)+3*C(2)");
    check("Reduce(x == 2*y && y == 3*z, {x, y, z}, Integers)", //
        "C(1)∈Integers&&x==6*C(1)&&y==3*C(1)&&z==C(1)");
    // a redundant equation does not change the solution set
    check("Reduce(x + 2*y == 1 && 2*x + 4*y == 2, {x, y}, Integers)", //
        "C(1)∈Integers&&x==1+2*C(1)&&y==-C(1)");
    // an inconsistent system is decided from the coefficients, not by searching
    check("Reduce(x + 2*y == 1 && 2*x + 4*y == 3, {x, y}, Integers)", //
        "False");
    check("Reduce(2*x + 3*y - 5*z == 1 && 3*x - 4*y + 7*z == 3, {x, y, z}, Integers)", //
        "C(1)∈Integers&&x==C(1)&&y==22-29*C(1)&&z==13-17*C(1)");
  }

  /**
   * An inequality beside the equations becomes a condition on the generated parameter. Without
   * that substitution the answer could only restate the input, or express one unknown as a
   * fraction of the others, which is not an integer for most values.
   */
  @Test
  public void testReduceLinearSystemWithInequality() {
    check("Reduce(2*x == 4*y && x >= 0, {x, y}, Integers)", //
        "C(1)∈Integers&&C(1)>=0&&x==2*C(1)&&y==C(1)");
    check("Reduce(3*x + 5*y == 1 && x > 0, {x, y}, Integers)", //
        "C(1)∈Integers&&C(1)>=0&&x==2+5*C(1)&&y==-1-3*C(1)");
  }

  /**
   * A quantifier over the integers is eliminated by Cooper's method. Deciding it over a continuum
   * instead answers `Exists(y, x == 2*y + 1)` with True, losing the parity condition on `x`.
   */
  @Test
  public void testReduceIntegerQuantifier() {
    // a residue class is written with a generated parameter, like in Mathematica
    check("Reduce(Exists(y, x == 2*y + 1), x, Integers)", //
        "C(1)∈Integers&&x==1+2*C(1)");
    check("Reduce(Exists(y, x == 2*y), x, Integers)", //
        "C(1)∈Integers&&x==2*C(1)");
    check("Reduce(Exists(y, x == 3*y + 2), x, Integers)", //
        "C(1)∈Integers&&x==2+3*C(1)");
    check("Reduce(Exists(y, x == 2*y && y > 3), x, Integers)", //
        "x==8||(C(1)∈Integers&&C(1)>=4&&x==2*C(1))");
    check("Reduce(ForAll(y, y <= x || y > x), x, Integers)", //
        "True");
    // an equation with no integer solution is decided, not searched for
    check("Reduce(Exists(y, 2*y == 1), x, Integers)", //
        "False");
  }

  /**
   * A system whose constraints prove every variable bounded is enumerated completely. The bounds
   * come from the constraints, including those which only follow from a combination of them,
   * rather than from a fixed search interval.
   */
  @Test
  public void testReduceIntegerBoundedSystem() {
    check("Reduce(x + 2*y + 3*z == 0 && x > 0 && y > 0 && z > 0, {x, y, z}, Integers)", //
        "False");
    check("Reduce(2*x + 3*y + 5*z == 1 && x >= 0 && y >= 0 && z >= 0, {x, y, z}, Integers)", //
        "False");
    check("Reduce(0 <= x <= 10 && Mod(x, 3) == 1, x, Integers)", //
        "x==1||x==4||x==7||x==10");
    check("Reduce(1 <= x <= 4 && x != 2, x, Integers)", //
        "x==1||x==3||x==4");
    check("Reduce(Mod(x, 5) == 0 && 1 <= x <= 4, x, Integers)", //
        "False");
  }

  /**
   * Over the primes every variable is at least two, which is often what makes a system finite. It
   * also excludes the negative values a bare primality test accepts.
   */
  /**
   * A quadratic equation in two unknowns is reported completely only when its shape proves the
   * solution set finite. An ellipse encloses finitely many lattice points and a product of two
   * linear forms equal to a non zero constant has finitely many divisor pairs; a Pell equation, a
   * parabola and a pair of lines all carry infinite families, and used to be reported as the first
   * twenty of their solutions.
   */
  @Test
  public void testReduceQuadraticTwoVariables() {
    check("Reduce(x^2 + y^2 == 25, {x, y}, Integers)", //
        "(x==-5&&y==0)||(x==-4&&y==-3)||(x==-4&&y==3)||(x==-3&&y==-4)||(x==-3&&y==4)||(x==\n"
            + "0&&y==-5)||(x==0&&y==5)||(x==3&&y==-4)||(x==3&&y==4)||(x==4&&y==-3)||(x==4&&y==3)||(x==\n"
            + "5&&y==0)");
    check("Reduce(x^2 + y^2 == 3, {x, y}, Integers)", //
        "False");
    check("Reduce(x^2 - y^2 == 5, {x, y}, Integers)", //
        "(x==-3&&y==-2)||(x==-3&&y==2)||(x==3&&y==-2)||(x==3&&y==2)");
    check("Reduce(x*y == 6, {x, y}, Integers)", //
        "(x==-6&&y==-1)||(x==-3&&y==-2)||(x==-2&&y==-3)||(x==-1&&y==-6)||(x==1&&y==6)||(x==\n"
            + "2&&y==3)||(x==3&&y==2)||(x==6&&y==1)");
    // a Pell equation has infinitely many solutions: families of the powers k>=0 and k<=0 per sign
    check("Reduce(x^2 - 2*y^2 == 1, {x, y}, Integers)", //
        "(C(1)∈Integers&&C(1)>=0&&x==1/2*((3-2*Sqrt(2))^C(1)+(3+2*Sqrt(2))^C(1))&&y==(-(3-\n"
            + "2*Sqrt(2))^C(1)+(3+2*Sqrt(2))^C(1))/(2*Sqrt(2)))||(C(1)∈Integers&&C(1)>=0&&x==1/\n"
            + "2*((3-2*Sqrt(2))^C(1)+(3+2*Sqrt(2))^C(1))&&y==((3-2*Sqrt(2))^C(1)-(3+2*Sqrt(2))^C(\n"
            + "1))/(2*Sqrt(2)))||(C(1)∈Integers&&C(1)>=0&&x==1/2*(-(3-2*Sqrt(2))^C(1)-(3+2*Sqrt(\n"
            + "2))^C(1))&&y==((3-2*Sqrt(2))^C(1)-(3+2*Sqrt(2))^C(1))/(2*Sqrt(2)))||(C(1)∈Integers&&C(\n"
            + "1)>=0&&x==1/2*(-(3-2*Sqrt(2))^C(1)-(3+2*Sqrt(2))^C(1))&&y==(-(3-2*Sqrt(2))^C(1)+(\n"
            + "3+2*Sqrt(2))^C(1))/(2*Sqrt(2)))");
    // so does a parabola
    check("Reduce(x^2 == y, {x, y}, Integers)", //
        "y==x^2");
    // a degenerate pair of lines
    check("Reduce(x*y == 0, {x, y}, Integers)", //
        "x==0||y==0");
  }

  @Test
  public void testReducePrimesIsPositive() {
    check("Reduce(x + y == 10, {x, y}, Primes)", //
        "(x==3&&y==7)||(x==5&&y==5)||(x==7&&y==3)");
  }

  @Test
  public void testReduceElementInput() {
    check("Reduce(x > 0 && x < 4 && Element(x, Integers))", //
        "x==1||x==2||x==3");
  }

  @Test
  public void testReduceBooleans() {
    check("Reduce(p || ! p, {p}, Booleans)", //
        "True");
    check("Reduce(p && ! p, {p}, Booleans)", //
        "False");
    check("Reduce(p && q, {p, q}, Booleans)", //
        "p&&q");
  }

  @Test
  public void testReduceForAll() {
    check("Reduce(ForAll(x, x^2 + 1 > 0))", //
        "True");
  }

  @Test
  public void testReduceExists() {
    check("Reduce(Exists(x, x^2 == 4))", //
        "True");
  }

  @Test
  public void testReduceMultivariateSystem() {
    check("Reduce({x + y == 1, x - y == 3}, {x, y})", //
        "x==2&&y==-1");
    // all roots of the system are returned
    check("Reduce({x^2 == 4, y == 2}, {x, y})", //
        "(x==-2&&y==2)||(x==2&&y==2)");
    check("Reduce({x^3 == 1, y == 2}, {x, y}, Reals)", //
        "x==1&&y==2");
    check("Reduce({x^2 + y^2 == 1, x == y}, {x, y})", //
        "(x==-1/Sqrt(2)&&y==-1/Sqrt(2))||(x==1/Sqrt(2)&&y==1/Sqrt(2))");
    // inconsistent system
    check("Reduce({x == 1, x == 2}, {x, y})", //
        "False");
    check("Reduce({x + y == 1, x + y == 2}, {x, y})", //
        "False");
    // a variable which isn't determined by an equation stays free
    check("Reduce({x == y, y == z, z == x}, {x, y, z})", //
        "y==x&&z==x");
    // an inequation which isn't decided by the solution is kept
    check("Reduce(x == 1 && y > 0, {x, y})", //
        "x==1&&y>0");
    // a condition on a symbol which isn't reduced is kept, as a premise in front of the solution
    check("Reduce({x == 1, y == 2, z == 3}, {x, y})", //
        "z==3&&x==1&&y==2");
    // `Roots` doesn't solve periodic equations, the univariate reduction does
    check("Reduce({Sin(x) == 0, y == 2}, {x, y})", //
        "(C(1)∈Integers&&x==2*Pi*C(1)&&y==2)||(C(1)∈Integers&&x==Pi+2*Pi*C(1)&&y==2)");
  }

  @Test
  public void testReduceListRelation() {
    check("Reduce({x, y} == {1, 2}, {x, y})", //
        "x==1&&y==2");
    check("Reduce({x, y} == {1, 2})", //
        "x==1&&y==2");
    check("Reduce({x, y} == {1, 2}, {x, y}, Reals)", //
        "x==1&&y==2");
    // nested lists are expanded recursively
    check("Reduce({{x, y}, {z, w}} == {{1, 2}, {3, 4}}, {x, y, z, w})", //
        "x==1&&y==2&&z==3&&w==4");
    check("Reduce(a + {x, y} == {1, 2}, {x, y})", //
        "x==1-a&&y==2-a");
    // lists of different length are not equal
    check("Reduce({x, y} == {1, 2, 3}, {x, y})", //
        "False");
    // Unequal expands into a disjunction
    check("Reduce({x, y} != {1, 2}, {x, y})", //
        "x!=1||y!=2");
    // an additional constraint filters the solutions
    check("Reduce({x, y} == {1, 2} && x > 0, {x, y})", //
        "x==1&&y==2");
    check("Reduce({x, y} == {1, 2} && x > 5, {x, y})", //
        "False");
    check("Reduce({x^2, y} == {4, 2}, {x, y})", //
        "(x==-2&&y==2)||(x==2&&y==2)");
  }

  @Test
  public void testReduceSideConditions() {
    // relations of a symbol which isn't reduced are reduced on their own and come first, they are
    // neither dropped nor folded into the interval of the reduced variable
    check("Reduce({x, y} == {1, 2}, x)", //
        "y==2&&x==1");
    check("Reduce({x == 1, y == 2}, x)", //
        "y==2&&x==1");
    check("Reduce(x == 1 && y == 2, x)", //
        "y==2&&x==1");
    check("Reduce(x == 1 && y > 0, x)", //
        "y>0&&x==1");
    check("Reduce(x > 0 && y == 2, x)", //
        "y==2&&x>0");
    check("Reduce(x^2 == 4 && y == 2, x)", //
        "y==2&&(x==-2||x==2)");
    check("Reduce(x == 1 && y == 2 && x > 0, x)", //
        "y==2&&x==1");
    // nothing constrains the reduced variable
    check("Reduce(y == 2, x)", //
        "y==2");
    // the alternatives of a disjunction are reduced separately
    check("Reduce(x == 1 || y == 2, x)", //
        "x==1||y==2");
    check("Reduce((x == 1 && y == 2) || x == 5, x)", //
        "(y==2&&x==1)||x==5");
    // a disjunction whose alternatives all constrain the variable is still merged
    check("Reduce((x > 1 && x < 5) || (x >= 5 && x < 8), x)", //
        "x>1&&x<8");
      // the relations of the other symbols are reduced over their own variables
    check("Reduce(a^2 < 4, x)", //
        "a>-2&&a<2");
    check("Reduce(x > 1 && a^2 < 4 && b^2 < 9, x)", //
        "a>-2&&a<2&&b>-3&&b<3&&x>1");
    check("Reduce(a^2 < 4 || x > 1, x)", //
        "(a>-2&&a<2)||x>1");
    check("Reduce(x > 1 && a^2 < 0, x, Reals)", //
        "False");
  }

  @Test
  public void testReduceUnequal() {
    // `x != 1` splits into the real intervals `x < 1 || x > 1` only over the reals; over the
    // complexes the complement of a point cannot be ordered
    check("Reduce(x != 1, x)", //
        "x!=1");
    check("Reduce(x != 1, x, Complexes)", //
        "x!=1");
    check("Reduce(x != 1, x, Reals)", //
        "x<1||x>1");
    check("Reduce(x != I, x)", //
        "x!=I");
    check("Reduce(x != a, x)", //
        "x!=a");
    check("Reduce(x != 1 && x != 2, x)", //
        "x!=1&&x!=2");
    check("Reduce(x != 1 && x != 2, x, Reals)", //
        "x<1||(x>1&&x<2)||x>2");
    // an ordering in the input makes the variable real, so the intervals are valid
    check("Reduce(x != 1 && x > 0, x)", //
        "(x>0&&x<1)||x>1");
    // as does an explicit `Element` declaration
    check("Reduce(Element(x, Reals) && x != 1)", //
        "x<1||x>1");
    // the interval reasoning itself stays sound, only the ordered rendering is dropped
    check("Reduce(x != 1 || x == 1, x)", //
        "True");
    check("Reduce(x != 1 && x == 1, x)", //
        "False");
    check("Reduce(x != 2 && x^2 == 4, x)", //
        "x==-2");
    check("Reduce({x, y} != {1, 2}, x)", //
        "x!=1||y!=2");
  }

  @Test
  public void testReduceDisjunction() {
    // the roots of an equation in a disjunction were dropped instead of being solved
    check("Reduce(x^2 == 4 || x == 5, x)", //
        "x==-2||x==2||x==5");
    check("Reduce(x == 5 || x^2 == 4, x)", //
        "x==-2||x==2||x==5");
    check("Reduce(x^2 == 4 || x^2 == 9, x)", //
        "x==-3||x==-2||x==2||x==3");
    check("Reduce(x^2 == 4 || x == 2, x)", //
        "x==-2||x==2");
    check("Reduce(x^2 == 4 || x > 10, x)", //
        "x==-2||x==2||x>10");
    // a point which an inequation already contains adds nothing to the disjunction
    check("Reduce(x^2 == 4 || x != 1, x)", //
        "x!=1");
    check("Reduce(x == 2 || x != 1, x)", //
        "x!=1");
    check("Reduce(x == 1 || x != 2, x)", //
        "x!=2");
    // two different excluded values cover every value
    check("Reduce(x != 1 || x != 2, x)", //
        "True");
    check("Reduce(x == 1 || x == 2 || x != 1, x)", //
        "True");
  }

  /**
   * A relation between two lists holds componentwise. Every solver takes it apart through the same
   * splitter, so they agree on which systems they accept.
   */
  @Test
  public void testListRelationAcrossSolvers() {
    check("Reduce({x, y} == {1, 2}, {x, y})", //
        "x==1&&y==2");
    check("Solve({x, y} == {1, 2}, {x, y})", //
        "{{x->1,y->2}}");
    check("SolveValues({x, y} == {1, 2}, {x, y})", //
        "{{1,2}}");
    check("FindInstance({x, y} == {1, 2}, {x, y})", //
        "{{x->1,y->2}}");
    check("Eliminate({x, y} == {1, 2}, {y})", //
        "x==1");
    check("NSolve({x, y} == {1.5, 2.5}, {x, y})", //
        "{{x->1.5,y->2.5}}");
    // nested lists are split recursively
    check("Solve({{x, y}, {z, w}} == {{1, 2}, {3, 4}}, {x, y, z, w})", //
        "{{x->1,y->2,z->3,w->4}}");
    check("FindInstance({{x, y}, {z, w}} == {{1, 2}, {3, 4}}, {x, y, z, w})", //
        "{{w->4,x->1,y->2,z->3}}");
    // lists of different lengths aren't componentwise
    check("Solve({x, y} == {1, 2, 3}, {x, y})", //
        "{}");
  }

  @Test
  public void testReduceSolvedForm() {
    check("Reduce(x == 1 || y == 2, {x, y})", //
        "x==1||y==2");
    check("Reduce(x > 0 && y > 0, {x, y})", //
        "x>0&&y>0");
  }

  @Test
  public void testReduceAndOr() {
    check("{a = x > 1 && x < 5, b = x > 5 && x < 8}", //
        "{x>1&&x<5,x>5&&x<8}");
    check("Reduce(a&&b)", //
        "False");

    check("{a = x > 1 && x < 5, b = x >= 5 && x < 8}", //
        "{x>1&&x<5,x>=5&&x<8}");
    check("Reduce(a||b)", //
        "x>1&&x<8");
  }

  @Test
  public void testPeriodicFunctions() {
    check("Reduce(Sin(a*x)+b==0, x)", //
        "(a==0&&b==0)||(C(1)∈Integers&&a!=0&&(x==(-ArcSin(b)+2*Pi*C(1))/a||x==(Pi+ArcSin(b)+\n"
            + "2*Pi*C(1))/a))");
    check("Reduce(Tan(a*x)+b==0, x)", //
        "(a==0&&b==0)||(b^2!=-1&&C(1)∈Integers&&a!=0&&x==(-ArcTan(b)+Pi*C(1))/a)");
  }

  @Test
  public void testReducePolynomialInequalityRoots() {
    // the sign analysis isolates the real roots with `Roots`; the non-real roots of the polynomial
    // don't split the real line
    check("Reduce(x^4 - 1 > 0, x)", //
        "x<-1||x>1");
    check("Reduce((x-1)*(x-2)*(x-3) <= 0, x)", //
        "x<=1||(x>=2&&x<=3)");
    check("Reduce(x^3 - 2 > 0, x)", //
        "x>2^(1/3)");
    // a polynomial whose real root has no radical form is isolated as a `Root` object
    check("Reduce(x^5 - x - 1 > 0, x)", //
        "x>Root(-1-#1+#1^5&,1,0)");
  }

  @Test
  public void testReduceIssue1413() {
    // Implement Reduce for inequality
    check("Reduce(3*x^2 - 3 < 0, x)", //
        "x>-1&&x<1");
    check("Reduce(3*x^4 - 3 < 0, x)", //
        "x>-1&&x<1");
    check("f := 2*(x - 1) < x + 3;", //
        "");
    check("Reduce(f,x)", //
        "x<5");
    check("Reduce(0 < x < 2&& 1 < x < 4, x)", //
        "x>1&&x<2");
    check("Reduce({0 < x < 2, 1 < x < 4}, x)", //
        "x>1&&x<2");
    // cubic inequality reduces over the reals even in the default domain
    check("Reduce(x^3-2*x+1<0,x)", //
        "x<1/2*(-1-Sqrt(5))||(x>1/2*(-1+Sqrt(5))&&x<1)");
  }

  @Test
  public void testReduceIssue1427() {
    // Implement Reduce for cubic polynomial inequality.
    // `(x>-1&&x<0)||x>1` is Symja's compact form of `-1 < x < 0 || x > 1`
    check("Reduce(4*x^3-4*x>0,x,Reals)", //
        "(x>-1&&x<0)||x>1");
    // inequalities are real-valued, so the same reduction happens in the default domain
    check("Reduce(4*x^3-4*x>0,x)", //
        "(x>-1&&x<0)||x>1");
  }

  @Test
  public void testReducePolynomialInequalityReals() {
    // non-strict relation includes the roots
    check("Reduce(4*x^3-4*x>=0,x,Reals)", //
        "(x>=-1&&x<=0)||x>=1");
    // opposite direction
    check("Reduce(4*x^3-4*x<0,x,Reals)", //
        "x<-1||(x>0&&x<1)");
    // even multiplicity root: sign doesn't change, strict `>` excludes the touching point x==1
    check("Reduce((x-1)^2*(x+2)>0,x,Reals)", //
        "(x>-2&&x<1)||x>1");
    // ... and the non-strict `>=` collapses to a single half-line
    check("Reduce((x-1)^2*(x+2)>=0,x,Reals)", //
        "x>=-2");
    // irrational (exact) roots
    check("Reduce(x^2-2>0,x,Reals)", //
        "x<-Sqrt(2)||x>Sqrt(2)");
    // higher degree (quintic) with five real roots
    check("Reduce(x^5-5*x^3+4*x>0,x,Reals)", //
        "(x>-2&&x<-1)||(x>0&&x<1)||x>2");
  }

  @Test
  public void testReduceContradiction() {
    // strict relations exclude the meeting point -> unsatisfiable
    check("Reduce(x<a&&x>a,x)", //
        "False");
    // non-strict relations include the root -> single point solution
    check("Reduce(x<=a&&x>=a,x)", //
        "x==a");
  }

  /**
   * A condition of a conjunction which the interval reduction cannot absorb has to be kept in the
   * result - dropping it would answer a statement which wasn't reduced.
   */
  @Test
  public void testReduceConjunctionKeepsConditions() {
    // the second condition is unsatisfiable, so the conjunction is
    check("Reduce(x > 0 && x^2 + 1 < 0, x)", //
        "False");
    check("Reduce(x^2 + 1 < 0 && x > 0, x)", //
        "False");
    check("Reduce({x > 0, x^2 + 1 < 0}, x)", //
        "False");
    check("Reduce(x^2 == 4 && x^2 + 1 < 0, x)", //
        "False");
    // a condition which isn't reduced is neither dropped nor guessed
    check("Reduce(Sin(x) < 1/2 && x > 0, x)", //
        "x>0&&Sin(x)<1/2");
  }

  /**
   * Every root of an equation is a solution; the reduction must not keep only the principal branch
   * of an inverse function.
   */
  @Test
  public void testReduceAllRoots() {
    check("Reduce(Abs(x) == 1, x, Reals)", //
        "x==-1||x==1");
    // over the complexes `Abs(x)==1` is the unit circle, described by the real and imaginary part
    check("Reduce(Abs(x) == 1, x)", //
        "(Re(x)>=-1&&Re(x)<=1&&Im(x)==-Sqrt(1-Re(x)^2))||(Re(x)>=-1&&Re(x)<=1&&Im(x)==Sqrt(\n"
            + "1-Re(x)^2))");
    check("Reduce(Log(x)^2 == 1, x, Reals)", //
        "x==1/E||x==E");
    check("Reduce(Sin(x)^2 == 1/4 && 0 < x < Pi, x)", //
        "x==Pi/6||x==5/6*Pi");
  }

  /**
   * `Roots` returns `False` for every equation it cannot solve, so only a polynomial equation may
   * be handed to it - a non polynomial one is solved with `Solve` instead.
   */
  @Test
  public void testReduceNonPolynomialEquation() {
    check("Reduce(Sqrt(x) == 2, x)", //
        "x==4");
    check("Reduce(Sqrt(x) == x - 2, x, Reals)", //
        "x==4");
    check("Reduce(Sqrt(x - 1) == 2, x, Reals)", //
        "x==5");
    check("Reduce(x^x == 4, x, Reals)", //
        "x==Log(4)/ProductLog(Log(4))");
    check("Reduce(E^(2*x) - 3*E^x + 2 == 0, x, Reals)", //
        "x==0||x==Log(2)");
    check("Reduce(Sin(x) == Cos(x), x)", //
        "C(1)∈Integers&&(x==-3/4*Pi+2*Pi*C(1)||x==Pi/4+2*Pi*C(1))");
  }

  /**
   * Over the reals only the real members of a periodic solution family are solutions: a family with
   * a real period needs a real offset, a family with an imaginary period contributes at most one
   * member.
   */
  @Test
  public void testReducePeriodicRealDomain() {
    check("Reduce(Sin(x) == 2, x, Reals)", //
        "False");
    check("Reduce(Cos(x) == 3, x, Reals)", //
        "False");
    check("Reduce(Cosh(x) == 1/2, x, Reals)", //
        "False");
    // the complex solutions are kept over the complexes; the principal branch is listed first
    check("Reduce(Sin(x) == 2, x, Complexes)", //
        "C(1)∈Integers&&(x==ArcSin(2)+2*Pi*C(1)||x==Pi-ArcSin(2)+2*Pi*C(1))");
    // an imaginary period leaves the members with `C(1)==0`
    check("Reduce(Sinh(x) == 1, x, Reals)", //
        "x==ArcSinh(1)");
    check("Reduce(Cosh(x) == 2, x, Reals)", //
        "x==-ArcCosh(2)||x==ArcCosh(2)");
    check("Reduce(Sinh(y) == 0, y, Reals)", //
        "y==0");
  }

  /**
   * An equation has no solution at all, if the inverse function of its kernel has no finite value.
   */
  @Test
  public void testReduceUnattainableValue() {
    // ArcCoth(-+1) == -+Infinity
    check("Reduce(Coth(x) == -1, x)", //
        "False");
    check("Reduce(Coth(x) == 1, x)", //
        "False");
    check("Reduce(3*Coth(x) + 3 == 0, x)", //
        "False");
    // the argument and the domain don't matter
    check("Reduce(Coth(2*x) == -1, x)", //
        "False");
    check("Reduce(Coth(a*x) == -1, x)", //
        "False");
    check("Reduce(Coth(x) == -1, x, Reals)", //
        "False");
    // ArcTanh(-+1) == -+Infinity
    check("Reduce(Tanh(x) == 1, x)", //
        "False");
    check("Reduce(Tanh(x) == -1, x)", //
        "False");
    // ArcSech(0) == Infinity and ArcCsch(0) == ComplexInfinity
    check("Reduce(Sech(x) == 0, x)", //
        "False");
    check("Reduce(Csch(x) == 0, x)", //
        "False");
    // an attainable value is still solved
    check("Reduce(Coth(x) == 2, x)", //
        "C(1)∈Integers&&x==ArcCoth(2)+I*Pi*C(1)");
    // the two branches +-ArcCosh(1) are both 0 and are merged
    check("Reduce(Sech(x) == 1, x)", //
        "C(1)∈Integers&&x==I*2*Pi*C(1)");
  }

  /**
   * An inequality with a root is reduced by raising it to the power of the root, under the
   * conditions which make that an equivalence: the radicand is nonnegative, and so is the value
   * the root is compared with.
   */
  @Test
  public void testReduceRadicalInequality() {
    // the other side is a number
    check("Reduce(Sqrt(x) >= 3, x, Reals)", //
        "x>=9");
    check("Reduce(Sqrt(x) > 3, x, Reals)", //
        "x>9");
    check("Reduce(Sqrt(x) < 2, x, Reals)", //
        "x>=0&&x<4");
    check("Reduce(Sqrt(x) <= 2, x, Reals)", //
        "x>=0&&x<=4");
    check("Reduce(Sqrt(x) > -1, x, Reals)", //
        "x>=0");
    check("Reduce(Sqrt(x) < -1, x, Reals)", //
        "False");
    check("Reduce(Sqrt(x) <= 0, x, Reals)", //
        "x==0");
    check("Reduce(Sqrt(x) > 0, x, Reals)", //
        "x>0");
    check("Reduce(Sqrt(x - 1) <= 2, x, Reals)", //
        "x>=1&&x<=5");
    check("Reduce(Sqrt(x^2 - 4) > 1, x, Reals)", //
        "x<-Sqrt(5)||x>Sqrt(5)");
    check("Reduce(4 - 2*Sqrt(x) > 0, x, Reals)", //
        "x>=0&&x<4");
    check("Reduce(Sqrt(1/x) > 2, x, Reals)", //
        "x>0&&x<1/4");
    // nested roots, removed one at a time
    check("Reduce(Sqrt(Sqrt(x) - 3) >= 0, x, Reals)", //
        "x>=9");
    check("Reduce(Sqrt((Sqrt(x) - 3)/4) >= 0, x, Reals)", //
        "x>=9");
    check("Reduce(Sqrt(Sqrt(x) - 1) < 1, x, Reals)", //
        "x>=1&&x<4");
    // other roots: the principal x^(1/3) is real only for x>=0, Surd(x,3) for every x
    check("Reduce(x^(1/3) > 2, x, Reals)", //
        "x>8");
    check("Reduce(x^(1/3) > -1, x, Reals)", //
        "x>=0");
    check("Reduce(Surd(x, 3) > -2, x, Reals)", //
        "x>-8");
    check("Reduce(CubeRoot(x) <= -2, x, Reals)", //
        "x<=-8");
    check("Reduce(Surd(x, 3) == -2, x, Reals)", //
        "x==-8");
    check("Reduce(1/Sqrt(x) < 2, x, Reals)", //
        "x>1/4");
    check("Reduce(x^(3/2) > 8, x, Reals)", //
        "x>4");
    // the other side depends on x: its sign is part of the conditions
    check("Reduce(Sqrt(x + 3) > x + 1, x, Reals)", //
        "x>=-3&&x<1");
    check("Reduce(Sqrt(x + 3) < x + 1, x, Reals)", //
        "x>1");
    check("Reduce(x - 3*Sqrt(x) + 2 > 0, x, Reals)", //
        "(x>=0&&x<1)||x>4");
    // two roots
    check("Reduce(Sqrt(x) + Sqrt(x - 1) > 2, x, Reals)", //
        "x>25/16");
    check("Reduce(Sqrt(x + 1) - Sqrt(x) < 1/2, x, Reals)", //
        "x>9/16");
    // a conjunction of two radical inequalities
    check("Reduce(Sqrt(x) > 1 && Sqrt(x) < 2, x, Reals)", //
        "x>1&&x<4");
    // a parameter: the case split, never an assumed sign
    check("Reduce(Sqrt(x) > a, x, Reals)", //
        "(a<0&&x>=0)||(a>=0&&x>a^2)");
    // not reduced: no rewritten form is returned instead
    check("Reduce(Sqrt(x) > Sin(x), x, Reals)", //
        "Sqrt(x)>Sin(x)");
    // t^3-t-1==0 for t==Sqrt(x)
    check("Reduce(Sqrt(x) > x^(3/2) - 1, x, Reals)", //
        "x>=0&&x<2/3+(25/2+3/2*Sqrt(69))^(1/3)/3+(2/(25+3*Sqrt(69)))^(1/3)/3");
  }

  /**
   * A radical equation is inverted by raising it to the power of the root; a solution which the
   * principal root doesn't take is dropped again.
   */
  @Test
  public void testReduceRadicalEquation() {
    check("Reduce(Sqrt(x) == 2, x)", //
        "x==4");
    check("Reduce(Sqrt(x) == 2, x, Reals)", //
        "x==4");
    check("Reduce(Sqrt(x - 1) == 2, x, Reals)", //
        "x==5");
    check("Reduce(2*Sqrt(x) == 6, x)", //
        "x==9");
    check("Reduce(x^(1/3) == 2, x)", //
        "x==8");
    // the principal root is never negative
    check("Reduce(Sqrt(x) == -1, x)", //
        "False");
    check("Reduce(Sqrt(x) == -1, x, Reals)", //
        "False");
  }

  /**
   * An equation which is a polynomial in one kernel <code>g(x)</code> is reduced by the roots of
   * that polynomial: every equation <code>g(x) == root</code> is reduced on its own.
   */
  @Test
  public void testReduceEquationByKernel() {
    // a polynomial in Log(x)
    check("Reduce(Log(x)^2 == 1, x, Reals)", //
        "x==1/E||x==E");
    check("Reduce(Log(x)^2 == 1, x)", //
        "x==1/E||x==E");
    // a polynomial in E^x
    check("Reduce(E^(2*x) - 3*E^x + 2 == 0, x, Reals)", //
        "x==0||x==Log(2)");
    // a polynomial in Sqrt(x): the root Sqrt(x)==-1 is dropped
    check("Reduce(Sqrt(x) == x - 2, x, Reals)", //
        "x==4");
  }

  /**
   * <code>a*Sin(u)+b*Cos(u)</code> is one <code>Sin()</code>, so that an equation which mixes both
   * functions has a single periodic term.
   */
  @Test
  public void testReduceLinearSinCos() {
    check("Reduce(Sin(x) == Cos(x), x)", //
        "C(1)∈Integers&&(x==-3/4*Pi+2*Pi*C(1)||x==Pi/4+2*Pi*C(1))");
    check("Reduce(Sin(x) == Cos(x) && 0 < x < 2*Pi, x)", //
        "x==Pi/4||x==5/4*Pi");
    // the two Sin() branches coincide at the maximum and are merged
    check("Reduce(3*Sin(x) + 4*Cos(x) == 5, x, Reals)", //
        "C(1)∈Integers&&x==Pi/2-ArcTan(4/3)+2*Pi*C(1)");
    // a*Sin(u)+b*Cos(u) never leaves [-Sqrt(a^2+b^2), Sqrt(a^2+b^2)]
    check("Reduce(3*Sin(x) + 4*Cos(x) == 6, x, Reals)", //
        "False");
  }

  /**
   * An inverse function only takes the values in the range of its principal branch, so an equation
   * which asks for another value has no solution.
   */
  @Test
  public void testReduceInverseFunctionRange() {
    // ArcTan has the range -Pi/2 < Re(z) < Pi/2
    check("Reduce(ArcTan(x) == Pi/2, x)", //
        "False");
    check("Reduce(ArcTan(x) == -Pi/2, x)", //
        "False");
    check("Reduce(ArcTan(x) == 2, x)", //
        "False");
    check("Reduce(ArcTan(x) == Pi/2, x, Reals)", //
        "False");
    // the amplitude, the offset and a linear argument are reduced first
    check("Reduce(2*ArcTan(x) == Pi, x)", //
        "False");
    check("Reduce(ArcTan(x) + 1 == Pi/2 + 1, x)", //
        "False");
    check("Reduce(ArcTan(2*x+1) == Pi/2, x)", //
        "False");
    // the range doesn't depend on the coefficient of the variable
    check("Reduce(ArcTan(a*x) == Pi/2, x)", //
        "False");
    // ArcSin and ArcCos have the ranges -Pi/2 <= Re(z) <= Pi/2 and 0 <= Re(z) <= Pi, ArcCot
    // excludes 0
    check("Reduce(ArcSin(x) == Pi, x)", //
        "False");
    check("Reduce(ArcCos(x) == 2*Pi, x)", //
        "False");
    check("Reduce(ArcCot(x) == Pi, x)", //
        "False");
    check("Reduce(ArcCot(x) == 0, x)", //
        "False");
    // Log has the range -Pi < Im(z) <= Pi
    check("Reduce(Log(x) == 2 + 5*I, x)", //
        "False");
    check("Reduce(Log(x) == Infinity, x)", //
        "False");

    // a value in the range is inverted
    check("Reduce(ArcTan(x) == 1, x)", //
        "x==Tan(1)");
    check("Reduce(ArcSin(x) == 1, x)", //
        "x==Sin(1)");
    check("Reduce(ArcCos(x) == 1, x)", //
        "x==Cos(1)");
    check("Reduce(ArcTan(x) == Pi/4, x, Reals)", //
        "x==1");
    check("Reduce(Log(x) == 2, x)", //
        "x==E^2");
    check("Reduce(Log(x) == 2 + 3*I, x)", //
        "x==E^(2+I*3)");
    // a nonreal constant with the domain Reals: Reduce::nddc, unevaluated
    check("Reduce(Log(x) == 2 + 3*I, x, Reals)", //
        "Reduce(Log(x)==2+I*3,x,Reals)");
    // the range is a condition on a parameter
    check("Reduce(ArcTan(x) == a, x)", //
        "((Re(a)==-Pi/2&&Im(a)<0)||-Pi/2<Re(a)<Pi/2||(Re(a)==Pi/2&&Im(a)>0))&&x==Tan(a)");
  }

  /**
   * An exponential equation has the same kind of periodic solution family as a trigonometric
   * one.
   */
  @Test
  public void testReduceExponentialEquation() {
    check("Reduce(E^x == 2, x)", //
        "C(1)∈Integers&&x==I*2*Pi*C(1)+Log(2)");
    check("Reduce(E^x == 2, x, Reals)", //
        "x==Log(2)");
    check("Reduce(E^x == 2 && x > 0, x)", //
        "x==Log(2)");
    check("Reduce(Exp(x) == -1, x, Reals)", //
        "False");
    // a power of a non zero base is never zero
    check("Reduce(E^x == 0, x)", //
        "False");
    check("Reduce(2^x == 8, x, Reals)", //
        "x==3");
  }

  /**
   * A periodic equation which is restricted to a bounded window has finitely many solutions, which
   * are enumerated and verified.
   */
  @Test
  public void testReducePeriodicRegion() {
    check("Reduce(Sin(x) == 1/2 && 0 < x < 2*Pi, x)", //
        "x==Pi/6||x==5/6*Pi");
    check("Reduce(Cos(x) == 1/2 && 0 < x < 2*Pi, x)", //
        "x==Pi/3||x==5/3*Pi");
    check("Reduce(Tan(x) == 1 && 0 < x < 2*Pi, x)", //
        "x==Pi/4||x==5/4*Pi");
    check("Reduce(Sin(x) == 0 && 0 <= x <= 2*Pi, x)", //
        "x==0||x==Pi||x==2*Pi");
    check("Reduce(Sin(x) == 0 && 0 < x < 10, x)", //
        "x==Pi||x==2*Pi||x==3*Pi");
    check("Reduce({Sin(x) == 0, 0 < x, x < 10}, x)", //
        "x==Pi||x==2*Pi||x==3*Pi");
    check("Reduce(Cos(2*x) == 0 && 0 < x < Pi, x)", //
        "x==Pi/4||x==3/4*Pi");
    check("Reduce(Sin(x) == 1/2 && -2*Pi < x < 2*Pi, x)", //
        "x==-11/6*Pi||x==-7/6*Pi||x==Pi/6||x==5/6*Pi");
    check("Reduce(Sin(x) == Cos(x) && 0 < x < 2*Pi, x)", //
        "x==Pi/4||x==5/4*Pi");
    check("Reduce(Sinh(x) == 2 && 0 < x < 10, x)", //
        "x==ArcSinh(2)");
    check("Reduce(Sinh(x) == 2 && x < 0, x)", //
        "False");
    // no member of the window solves the equation
    check("Reduce(Sin(x) == 2 && 0 < x < 2*Pi, x)", //
        "False");
    // an unbounded window can't be enumerated, so the family is kept beside the bound
    check("Reduce(Sin(x) == 1/2 && x > 0, x)", //
        "C(1)∈Integers&&C(1)>=0&&(x==Pi/6+2*Pi*C(1)||x==5/6*Pi+2*Pi*C(1))");
  }

  /**
   * A trigonometric inequality over a bounded window is decided cell by cell between the zeros of
   * its two sides.
   */
  @Test
  public void testReduceTrigInequalityRegion() {
    check("Reduce(Sin(x) > 1/2 && 0 < x < 2*Pi, x)", //
        "x>Pi/6&&x<5/6*Pi");
    check("Reduce(Sin(x) >= 1/2 && 0 < x < 2*Pi, x)", //
        "x>=Pi/6&&x<=5/6*Pi");
    check("Reduce(Sin(x) < 1/2 && 0 < x < 2*Pi, x)", //
        "(x>0&&x<Pi/6)||(x>5/6*Pi&&x<2*Pi)");
    check("Reduce(Cos(x) > 0 && 0 < x < 2*Pi, x)", //
        "(x>0&&x<Pi/2)||(x>3/2*Pi&&x<2*Pi)");
    check("Reduce(Sin(x) != 1/2 && 0 < x < 2*Pi, x)", //
        "(x>0&&x<Pi/6)||(x>Pi/6&&x<5/6*Pi)||(x>5/6*Pi&&x<2*Pi)");
    check("Reduce(Sin(x) > 2 && 0 < x < 2*Pi, x)", //
        "False");
    check("Reduce(Sin(x) > -2 && 0 < x < 2*Pi, x)", //
        "x>0&&x<2*Pi");
    check("Reduce(x^2 < 1 && Sin(x) > 0, x)", //
        "x>0&&x<1");
    // a pole is a sign change which isn't a zero, and no solution
    check("Reduce(Tan(x) > 1 && 0 < x < 2*Pi, x)", //
        "(x>Pi/4&&x<Pi/2)||(x>5/4*Pi&&x<3/2*Pi)");
  }

  /** An inequality whose two sides never meet is decided by the range of the function. */
  @Test
  public void testReduceInequalityByRange() {
    // over the reals the whole real line is `True`
    check("Reduce(Sin(x) <= 1, x, Reals)", //
        "True");
    check("Reduce(Sin(x) > 1, x, Reals)", //
        "False");
    check("Reduce(Tanh(x) < 1, x, Reals)", //
        "True");
    check("Reduce(E^x > 0, x, Reals)", //
        "True");
    // without a domain x occurs only inside E^x: x stays complex and E^x is the real quantity
    check("Reduce(E^x > 0, x)", //
        "E^x>0");
    check("Reduce(E^x < 0, x, Reals)", //
        "False");
    // the function isn't defined at `x==0`, so the range alone doesn't prove the universal claim
    check("Reduce(1/x^2 > 0, x, Reals)", //
        "x<0||x>0");
  }

  /**
   * `Inequality` is a comparator function too, so a chained relation has to be recognized before
   * the chained comparators - its arguments alternate between values and relation heads.
   */
  @Test
  public void testReduceChainedInequality() {
    check("Reduce(-5 < 3*x + 7 <= 22, x)", //
        "x>-4&&x<=5");
    check("Reduce(-5 < 3*x + 7/x <= 22, x)", //
        "x>=1/3&&x<=7");
    check("Reduce(0 < x + 1 < 2, x)", //
        "x>-1&&x<1");
  }

  /** The poles of a rational function are breakpoints of its sign and never solutions. */
  @Test
  public void testReduceRationalInequality() {
    check("Reduce(1/x < 1, x, Reals)", //
        "x<0||x>1");
    check("Reduce(7/x < 22, x, Reals)", //
        "x<0||x>7/22");
    check("Reduce(1/x >= 0, x, Reals)", //
        "x>0");
    check("Reduce(1/x == 0, x, Reals)", //
        "False");
    check("Reduce(1/(x^2 - 1) < 0, x, Reals)", //
        "x>-1&&x<1");
    check("Reduce(1/(x^2 + 1) < 0, x, Reals)", //
        "False");
    check("Reduce((x - 1)/(x - 2) > 0, x, Reals)", //
        "x<1||x>2");
    check("Reduce(x + 1/x > 2, x, Reals)", //
        "(x>0&&x<1)||x>1");
  }

  /** A polynomial relation of any degree is reduced inside a boolean combination too. */
  @Test
  public void testReducePolynomialAtomsInBooleanCombination() {
    check("Reduce(x^2 > 1 || x < -5, x, Reals)", //
        "x<-1||x>1");
    check("Reduce(x^2 <= 1 || x >= 3, x, Reals)", //
        "(x>=-1&&x<=1)||x>=3");
    check("Reduce(x^3 - x > 0 && x < 2, x)", //
        "(x>-1&&x<0)||(x>1&&x<2)");
    check("Reduce(x^2 != 1, x, Reals)", //
        "x<-1||(x>-1&&x<1)||x>1");
    check("Reduce(x^2 < 5 && x > -3, x, Reals)", //
        "x>-Sqrt(5)&&x<Sqrt(5)");
    check("Reduce(x^2 - 2 > 0 && x^2 - 3 < 0, x)", //
        "(x>-Sqrt(3)&&x<-Sqrt(2))||(x>Sqrt(2)&&x<Sqrt(3))");
  }

  /**
   * A piecewise defined function of a real variable is reduced by the case analysis of its
   * branches.
   */
  @Test
  public void testReducePiecewiseFunctions() {
    check("Reduce(Abs(x) < 1, x, Reals)", //
        "x>-1&&x<1");
    check("Reduce(Abs(x - 1) > 2, x, Reals)", //
        "x<-1||x>3");
    check("Reduce(Abs(x - 2) + Abs(x - 3) == 1, x, Reals)", //
        "x>=2&&x<=3");
    check("Reduce(Abs(Abs(x) - 2) + Abs(Abs(x) - 5) == 3, x, Reals)", //
        "(x>=-5&&x<=-2)||(x>=2&&x<=5)");
    check("Reduce(Abs(x - 3) - Abs(x + 1) == -4, x, Reals)", //
        "x>=3");
    check("Reduce(Max(x, 1) > 2, x, Reals)", //
        "x>2");
    check("Reduce(Max(x, -x) < 3, x, Reals)", //
        "x>-3&&x<3");
    check("Reduce(Min(x, 1 - x) > 1/4, x, Reals)", //
        "x>1/4&&x<3/4");
    check("Reduce(Max(x^2 - 1, 1 - x^2) > 1/2, x, Reals)", //
        "x<-Sqrt(3/2)||(x>-1/Sqrt(2)&&x<1/Sqrt(2))||x>Sqrt(3/2)");
    check("Reduce(Sign(x - 1) < 0, x, Reals)", //
        "x<1");
    check("Reduce(UnitStep(x - 3) == 1, x, Reals)", //
        "x>=3");
    check("Reduce(Ramp(x) > 2, x, Reals)", //
        "x>2");
    check("Reduce(Clip(x, {-2, 2}) < 1, x, Reals)", //
        "x<1");
    check("Reduce(Boole(x > 0) + Boole(x > 1) == 2, x, Reals)", //
        "x>1");
    check("Reduce(UnitBox(x) == 1, x, Reals)", //
        "x>=-1/2&&x<=1/2");
    check("Reduce(Piecewise({{x^2, x > 0}}, -x) > 2, x, Reals)", //
        "x<-2||x>Sqrt(2)");
    // an ordering in the input makes the variable real
    check("Reduce(x^2 > 3 || Abs(x) < 1, x, Reals)", //
        "x<-Sqrt(3)||(x>-1&&x<1)||x>Sqrt(3)");
  }

  /**
   * A system is reduced by eliminating the variables which an equation determines uniquely first,
   * so that the back substitution doesn't collapse different solution branches into one.
   */
  @Test
  public void testReduceSystemEliminationOrder() {
    check("Reduce(x^2 + y^2 == 1 && x == 0, {x, y})", //
        "(x==0&&y==-1)||(x==0&&y==1)");
    // more than one equation in the reduced variable determines the parameters too
    check("Reduce(a*x == 1 && x == 2, x)", //
        "x==2&&a==1/2");
    check("Reduce(x^2 == 4 && x^3 == 8, x)", //
        "x==2");
  }

  /** A system whose relations each constrain a single variable is reduced variable by variable. */
  @Test
  public void testReduceMultivariateInequalities() {
    check("Reduce(x > 1 && x < 0 && y > 0, {x, y}, Reals)", //
        "False");
    check("Reduce(x^2 > 1 && y < 3, {x, y}, Reals)", //
        "(x<-1||x>1)&&y<3");
    check("Reduce(x > 0 && y > 0, {x, y})", //
        "x>0&&y>0");
    // linear relations which couple the variables are reduced by Fourier-Motzkin elimination, each
    // variable bounded by the ones before it
    check("Reduce(x + y < 1 && x > 0 && y > 0, {x, y}, Reals)", //
        "0<x<1&&0<y<1-x");
    check("Reduce(x + y < 1 && x > 0 && y > 0, {x, y})", //
        "0<x<1&&0<y<1-x");
    check("Reduce(2*x + 3*y <= 6 && x >= 0 && y >= 0, {x, y}, Reals)", //
        "0<=x<=3&&0<=y<=2-2/3*x");
    check("Reduce(x + y == 1 && x > 0, {x, y}, Reals)", //
        "x>0&&y==1-x");
    check("Reduce(x != y && x > 0, {x, y}, Reals)", //
        "x>0&&(y>x||y<x)");
    // a parameter is the outermost variable
    check("Reduce(x + y < a && x > 0 && y > 0, {x, y}, Reals)", //
        "a>0&&0<x<a&&0<y<a-x");
    // a nonlinear coupling, of degree 1 in the second variable
    check("Reduce(x*y > 0, {x, y}, Reals)", //
        "(x<0&&y<0)||(x>0&&y>0)");
    // `x ∈ Integers` doesn't make `y` an integer
    check("Reduce(Element(x, Integers) && x + y < 1 && y > 0, {x, y}, Reals)", //
        "Reduce(x∈Integers&&x+y<1&&y>0,{x,y},Reals)");
  }

  /**
   * An unbounded integer solution set is described by a ray instead of an enumeration, and carries
   * the domain membership: the ray alone would describe the real numbers beyond the bound too. A
   * finite set names its members and needs no membership.
   */
  @Test
  public void testReduceIntegerRays() {
    check("Reduce(x > 0, x, Integers)", //
        "x∈Integers&&x>=1");
    check("Reduce(x < 5, x, Integers)", //
        "x∈Integers&&x<=4");
    check("Reduce(x^2 > 1, x, Integers)", //
        "x∈Integers&&(x<=-2||x>=2)");
    check("Reduce(x^2 >= 9, x, Integers)", //
        "x∈Integers&&(x<=-3||x>=3)");
    check("Reduce(x^2 >= 0, x, Integers)", //
        "x∈Integers");
    // a residue class is unbounded too
    check("Reduce(Mod(x, 3) == 1, x, Integers)", //
        "C(1)∈Integers&&x==1+3*C(1)");
    check("Reduce(Mod(2*x, 6) == 4, x, Integers)", //
        "C(1)∈Integers&&x==2+3*C(1)");
    check("Reduce(Divisible(x, 3), x, Integers)", //
        "C(1)∈Integers&&x==3*C(1)");
    // a bound of the variable becomes a bound of the parameter
    check("Reduce(Mod(x, 6) == 4 && x > 10, x, Integers)", //
        "C(1)∈Integers&&C(1)>=2&&x==4+6*C(1)");
    // a denied congruence leaves the other classes
    check("Reduce(Mod(x, 3) != 1, x, Integers)", //
        "C(1)∈Integers&&(x==3*C(1)||x==2+3*C(1))");
    check("Reduce(Mod(x, 3) != 1 && x > 0, x, Integers)", //
        "(C(1)∈Integers&&C(1)>=1&&x==3*C(1))||(C(1)∈Integers&&C(1)>=0&&x==2+3*C(1))");
    check("Reduce(Mod(x, 2) == 1 && Mod(x, 3) == 2, x, Integers)", //
        "C(1)∈Integers&&x==5+6*C(1)");
    check("Reduce(Mod(x, 4) == 1 && Mod(x, 6) == 2, x, Integers)", //
        "False");
    check("Reduce(Mod(x, 2) == 0 || x > 5, x, Integers)", //
        "(x∈Integers&&x>=6)||(C(1)∈Integers&&x==2*C(1))");
    check("Reduce(Mod(x, 2) == 1 && y > 0 && Mod(y, 3) == 2, {x, y}, Integers)", //
        "(C(1)|C(2))∈Integers&&C(2)>=0&&x==1+2*C(1)&&y==2+3*C(2)");
    // an equation pins the class to one value
    check("Reduce(Mod(x, 2) == 1 && x == 5, x, Integers)", //
        "x==5");
    // an irrational bound is rounded to the enclosed integers
    check("Reduce(x^2 < 5 && x > -3, x, Integers)", //
        "x==-2||x==-1||x==0||x==1||x==2");
    // an unbounded set of primes can't be described by a ray
    check("Reduce(x > 0, x, Primes)", //
        "Reduce(x>0,x,Primes)");
  }

  /** A system over a discrete domain is enumerated with `Solve`. */
  @Test
  public void testReduceIntegerSystem() {
    check("Reduce(x + y == 5 && x > 0 && y > 0, {x, y}, Integers)", //
        "(x==1&&y==4)||(x==2&&y==3)||(x==3&&y==2)||(x==4&&y==1)");
  }

  /** Equations are reduced over the rational numbers too. */
  @Test
  public void testReduceRationals() {
    check("Reduce(x^2 == 4, x, Rationals)", //
        "x==-2||x==2");
    check("Reduce(x^2 == 2, x, Rationals)", //
        "False");
    check("Reduce(2*x == 1, x, Rationals)", //
        "x==1/2");
    // the rational solutions of an inequality are an interval together with the membership
    check("Reduce(x > 0, x, Rationals)", //
        "x∈Rationals&&x>0");
    check("Reduce(x != 2, x, Rationals)", //
        "x∈Rationals&&(x<2||x>2)");
    check("Reduce(x >= 2 && x <= 2, x, Rationals)", //
        "x==2");
    check("Reduce(True, x, Rationals)", //
        "x∈Rationals");
    check("Reduce(True, {x, y}, Integers)", //
        "(x|y)∈Integers");
    check("Reduce(Exists(y, 0 < y && y < x && x < 2), x, Rationals)", //
        "x∈Rationals&&x>0&&x<2");
  }

  /** The condition which the quantifier elimination leaves is reduced in turn. */
  @Test
  public void testReduceQuantifierResult() {
    check("Reduce(ForAll(y, x^2 + y^2 >= 1), {x}, Reals)", //
        "x<=-1||x>=1");
    check("Reduce(Exists(y, x^2 + y^2 < 1), {x}, Reals)", //
        "x>-1&&x<1");
    check("Reduce(ForAll(y, y^2 + x^2 > 0), {x}, Reals)", //
        "x<0||x>0");
  }

  /**
   * The roots of a parametric equation aren't real for every value of the parameters, so over the
   * reals every case of the leading-coefficient analysis carries the condition under which its
   * roots are real.
   */
  @Test
  public void testReduceParametricEquationReals() {
    check("Reduce(x^2 == a, x, Reals)", //
        "a>=0&&(x==-Sqrt(a)||x==Sqrt(a))");
    check("Reduce(a*x^2 == 1, x, Reals)", //
        "a>0&&(x==-1/Sqrt(a)||x==1/Sqrt(a))");
    check("Reduce(x^2 + b*x + c == 0, x, Reals)", //
        "b^2-4*c>=0&&(x==1/2*(-b-Sqrt(b^2-4*c))||x==1/2*(-b+Sqrt(b^2-4*c)))");
    check("Reduce(a*x^2 + b*x + c == 0, x, Reals)", //
        "(a!=0&&b^2-4*a*c>=0&&(x==(-b-Sqrt(b^2-4*a*c))/(2*a)||x==(-b+Sqrt(b^2-4*a*c))/(2*a)))||(a==\n"
            + "0&&b!=0&&x==-c/b)||(a==0&&b==0&&c==0)");
    // a linear equation always has a real root, so only the leading coefficient is analyzed
    check("Reduce(a*x == b, x, Reals)", //
        "(a!=0&&x==b/a)||(a==0&&b==0)");
    // the parameters are real over the reals, which makes this discriminant trivially non negative
    check("Reduce(x^2 == a^2, x, Reals)", //
        "x==-a||x==a");
    // over the complexes every root is a solution, so no condition is generated
    check("Reduce(x^2 == a, x)", //
        "x==-Sqrt(a)||x==Sqrt(a)");
    // the parameter becomes the first variable of a cylindrical decomposition: the real root of
    // a cubic binomial is a Surd
    check("Reduce(x^3 == a, x, Reals)", //
        "x==Surd(a,3)");
    // an equation without parameters is reduced exactly
    check("Reduce(x^2 == 4, x, Reals)", //
        "x==-2||x==2");
    check("Reduce(x^2 == EulerGamma, x, Reals)", //
        "x==-Sqrt(EulerGamma)||x==Sqrt(EulerGamma)");
  }

  /** The variables of the reduction have to be symbols. */
  @Test
  public void testReduceInvalidVariable() {
    check("Reduce(x == 1, 5)", //
        "Reduce(x==1,5)");
    check("Reduce(x == 1, {})", //
        "Reduce(x==1,{})");
  }

  /** A non-polynomial equation over a discrete domain is reduced over the complexes first. */
  @Test
  public void testReduceDiscreteNonPolynomialEquation() {
    // `Roots` answers `False` for an equation it cannot solve - that must not become the result
    check("Reduce(Sqrt(x) == 2, x, Integers)", //
        "x==4");
    check("Reduce(Sqrt(x) == 2, x, Rationals)", //
        "x==4");
    check("Reduce(Log(x) == 0, x, Integers)", //
        "x==1");
    check("Reduce(x^2 == 4, x, Primes)", //
        "x==2");
    check("Reduce(x^2 == 2, x, Integers)", //
        "False");
    // a periodic family isn't decided over the integers
    check("Reduce(Sin(x) == 0, x, Integers)", //
        "Reduce(Sin(x)==0,x,Integers)");
  }

  /** A radical equal to a parameter: the value of the root has to be nonnegative. */
  @Test
  public void testReduceParametricRadicalEquation() {
    check("Reduce(Sqrt(x) == a, x, Reals)", //
        "a>=0&&x==a^2");
    check("Reduce(Sqrt(x - 1) == a, x, Reals)", //
        "a>=0&&x==1+a^2");
  }

  /** <code>Unequal(a, b, c)</code> means pairwise distinct. */
  @Test
  public void testReduceUnequalChain() {
    check("Reduce(Unequal(x, 1, 2), x, Reals)", //
        "x<1||(x>1&&x<2)||x>2");
    check("Reduce(Unequal(x, 1, 2, 3), x, Reals)", //
        "x<1||(x>1&&x<2)||(x>2&&x<3)||x>3");
  }

  /** The leading coefficient of an equation may vanish, and over the reals a root must be real. */
  @Test
  public void testReduceSystemDegenerateLeadingCoefficient() {
    check("Reduce(x^2 - y^2*z == 0, {x, y, z}, Reals)", //
        "(y!=0&&z==x^2/y^2)||(x==0&&y==0)");
    check("Reduce(x^2*z + y^2*z + x*y == 0, {x, y, z}, Reals)", //
        "(z==(-x*y)/(x^2+y^2)&&x^2+y^2!=0)||(x==0&&y==0)");
    check("Reduce(a*x + y == 1 && x + y == 0, {x, y})", //
        "a!=1&&x==1/(-1+a)&&y==-1/(-1+a)");
    check("Reduce(a*x == b && y == 1, {x, y})", //
        "(a!=0&&x==b/a&&y==1)||(b==0&&a==0&&y==1)");
    // the root `Sqrt(1-y^2)` is real only for `-1<=y<=1`
    check("Reduce(x^2 + y^2 == 1, {x, y}, Reals)", //
        "(x>=-1&&x<=1&&y==-Sqrt(1-x^2))||(x>=-1&&x<=1&&y==Sqrt(1-x^2))");
    // `-I*y` and `(-1)^(1/3)*(1-y^3)^(1/3)` are real only for some values of the other
    // variables, which the elimination can't describe
    check("Reduce(w*x + y*z == 0 && w*z - x*y == 0, {w, x, y, z}, Reals)", //
        "Reduce(w*x+y*z==0&&-x*y+w*z==0,{w,x,y,z},Reals)");
    check("Reduce(x^3 + y^3 == 1 && x > 0 && y > 0, {x, y}, Reals)", //
        "0<x<1&&y==Surd(1-x^3,3)");
  }

  /** Domain and variables are checked before any method runs. */
  @Test
  public void testReduceDomainValidation() {
    check("Reduce(ForAll(y, x > y), x, Foo)", //
        "Reduce(ForAll(y,x>y),x,foo)");
    // the continuum reasoning of `Resolve` doesn't apply to a discrete domain
    check("Reduce(Exists(y, x == 2*y + 1), x, Primes)", //
        "Reduce(Exists(y,x==1+2*y),x,Primes)");
    // no single domain for `x` and `y`
    check("Reduce(Element(x, Integers) && Element(y, Primes) && x + y == 5, {x, y})", //
        "Reduce(x∈Integers&&y∈Primes&&x+y==5,{x,y})");
    check("Reduce(x^2 == 4, x, Booleans)", //
        "Reduce(x^2==4,x,Booleans)");
    check("Reduce(p && !p, p, Booleans)", //
        "False");
    check("Reduce((p || q) && (p || !q), {p, q}, Booleans)", //
        "p");
  }

  /** Relations which aren't comparisons, and the options with their default values. */
  @Test
  public void testReduceMiscellaneous() {
    check("Reduce(Abs(x^2 - 1) < 3, x, Reals)", //
        "x>-2&&x<2");
    check("Reduce(g(x, 2) && x > 0, x)", //
        "x>0&&g(x,2)");
    check("Reduce(x^2 > 1, x, WorkingPrecision -> Infinity)", //
        "x<-1||x>1");
    check("Reduce(x^2 + 1 > 0, x, Reals)", //
        "True");
    check("Reduce(x^2 + 1 > 0, x)", //
        "x∈Reals");
    check("IntegerPart(x)", //
        "IntegerPart(x)");
  }

  /** Floor, Ceiling, IntegerPart and Round of a real variable take integer values. */
  @Test
  public void testReduceIntegerValuedFunctions() {
    check("Reduce(Floor(2*x - 1) == 3, x, Reals)", //
        "x>=2&&x<5/2");
    check("Reduce(Floor(x)^2 > 5, x, Reals)", //
        "x<-2||x>=3");
    check("Reduce(Floor(x)^2 - 3*Floor(x) + 2 <= 0, x, Reals)", //
        "x>=1&&x<3");
    check("Reduce(Ceiling(x)^2 > 5, x, Reals)", //
        "x<=-3||x>2");
    check("Reduce(IntegerPart(x) == 2, x, Reals)", //
        "x>=2&&x<3");
    // IntegerPart truncates towards zero
    check("Reduce(IntegerPart(x) == 0, x, Reals)", //
        "x>-1&&x<1");
    check("Reduce(IntegerPart(x) == -2, x, Reals)", //
        "x>-3&&x<=-2");
    // Round rounds half to even
    check("Reduce(Round(x) == 2, x, Reals)", //
        "x>=3/2&&x<=5/2");
    check("Reduce(Round(x) == 1, x, Reals)", //
        "x>1/2&&x<3/2");
    check("Reduce(Floor(x^2) == 2, x, Reals)", //
        "(x>-Sqrt(3)&&x<=-Sqrt(2))||(x>=Sqrt(2)&&x<Sqrt(3))");
    check("Reduce(Floor(x) == 1/2, x, Reals)", //
        "False");
    check("Reduce(Floor(x) < 2 && x > 0, x, Reals)", //
        "x>0&&x<2");
    // the variable occurs outside of the kernel: 2*Floor(x)<=3 and 2*Floor(x)>2
    check("Reduce(Floor(x) + x == 3, x, Reals)", //
        "False");
    check("Reduce(Floor(x) + x == 7, x, Reals)", //
        "False");
    check("Reduce(2*Floor(x) == x + 2, x, Reals)", //
        "x==2");
    check("Reduce(Floor(x) + 1 > x^2, x, Reals)", //
        "x>=0&&x<Sqrt(2)");
  }

  /** As in Mathematica the assumptions of the caller are not a condition of the reduction. */
  @Test
  public void testReduceIgnoresAssumptions() {
    check("Assuming(a > 0, Reduce(a*x == b, x))", //
        "(a!=0&&x==b/a)||(a==0&&b==0)");
    check("Assuming(x > 0, Reduce(x^2 == 4, x))", //
        "x==-2||x==2");
    check("Assuming(Element(x, Reals) && Element(y, Reals), " //
        + "Reduce(ForAll(y, y^2 + x^2 > 0), {x}, Reals))", //
        "x<0||x>0");
    // `Assumptions` is no option of `Reduce`
    check("Reduce(x^2 == 4, x, Assumptions -> x > 0)", //
        "Reduce(x^2==4,x,Assumptions->x>0)");
  }

  /** A solution of the numerator must not lie on a pole of the equation (sympy #30522). */
  @Test
  public void testReduceRationalDenominator() {
    check("Reduce((x-y)/(x-2)==0,{x,y})", //
        "x!=2&&y==x");
    check("Reduce((x-y)/((x-2)*(y-3))==0,{x,y})", //
        "y==x&&(-3+x)*(-2+x)!=0");
    check("Reduce((x-y)/(y-3)==0,{x,y})", //
        "x!=3&&y==x");
    check("Reduce((x-y)*(x-2*y)/(x-1)==0,{x,y})", //
        "(x!=1&&y==x/2)||(x!=1&&y==x)");
    check("Reduce(x/(x-2)==0,x)", //
        "x==0");
    check("Reduce(1/x==0,x)", //
        "False");
    check("Reduce(1/x!=0,x)", //
        "x!=0");
    // WMA cancels common factors first
    check("Reduce((x^2-1)/(x-1)-x-1==0,x)", //
        "True");
    check("Reduce({(x^2-1)/(x-1)-x-1==0, y-1==0},{x,y})", //
        "y==1");
    check("Reduce((x^2-4)/(x-2)==0, x)", //
        "x==-2");
    check("Reduce(x/(x-2)>0, x)", //
        "x<0||x>2");
  }

  @Test
  @Tag("#1523")
  public void testReduceIssue1523() {
    check("Reduce((x^2+x+1)/(x^2-1)<0,x,Reals)", //
        "x>-1&&x<1");
    check("Reduce((x^2+x+1)/(x^2-1)>0,x,Reals)", //
        "x<-1||x>1");
    check("Reduce((x^2+x+1)/(x^2-1)<=0,x,Reals)", //
        "x>-1&&x<1");
    check("Reduce((x^2+x+1)/(x^2-1)>=0,x,Reals)", //
        "x<-1||x>1");
    check("Reduce((x^2+x+1)/(x^2-1)>1,x,Reals)", //
        "(x>-2&&x<-1)||x>1");
    check("Reduce((x^2+x+1)/(x^2-1)<0,x)", //
        "x>-1&&x<1");
    check("Reduce((x^2+1)/(x^4+1)<1/2,x,Reals)", //
        "x<Root(-1-2*#1^2+#1^4&,1,0)||x>Root(-1-2*#1^2+#1^4&,2,0)");
    check("Reduce((x^2+1)/(x^4+1)<=1/2,x,Reals)", //
        "x<=Root(-1-2*#1^2+#1^4&,1,0)||x>=Root(-1-2*#1^2+#1^4&,2,0)");
    check("Reduce((x^4+1)/(x^2-1)<0,x,Reals)", //
        "x>-1&&x<1");
    check("Reduce(x+1/x<0,x,Reals)", //
        "x<0");
    // the signs between the poles
    check("Reduce(E^x/(x^2-1)<0,x,Reals)", //
        "x>-1&&x<1");
    check("Reduce((x^2-1)/(x-3)<0,x,Reals)", //
        "x<-1||(x>1&&x<3)");
    check("Reduce(1/(x^2-1)>0,x,Reals)", //
        "x<-1||x>1");
    check("Reduce(x/(x^2+1)>1/2,x,Reals)", //
        "False");
    check("Reduce(Sin(x)>2,x,Reals)", //
        "False");
    check("Reduce(Sqrt(x)+1<0,x,Reals)", //
        "False");
  }

  @Test
  @Tag("#1524")
  public void testReduceIssue1524() {
    check("Reduce((x^2-1)/(x-1)<3,x,Reals)", //
        "x<2");
    check("Reduce(2*x/(x^2-9)<1/(x+3),x,Reals)", //
        "x<3");
    check("Reduce((x^2-6*x+5)/(x^2-2*x-15)>0,x,Reals)", //
        "x<-3||x>1");
    check("Reduce((x^2-3*x+2)/(x^2+x-6)<0,x,Reals)", //
        "x>-3&&x<1");
    check("Reduce((x^2-1)/(x-1)==2,x,Reals)", //
        "x==1");
  }

  @Test
  @Tag("#1525")
  public void testReduceIssue1525() {
    check("Reduce(Abs(x)>=x+1,x,Reals)", //
        "x<=-1/2");
    check("Reduce(Abs(x-2)<x,x,Reals)", //
        "x>1");
    check("Reduce(Abs(x)<x,x,Reals)", //
        "False");
    check("Reduce(Abs(x)>x,x,Reals)", //
        "x<0");
    check("Reduce(x>=0&&x>=x+1,x,Reals)", //
        "False");
    check("Reduce(x>=0&&x>x+Sin(x),x,Reals)", //
        "x>=0&&x>x+Sin(x)");
    check("Reduce(x+1>x,x,Reals)", //
        "True");
    check("Reduce(x<x,x,Reals)", //
        "False");
    check("Reduce(Abs(x)-x-1>=0,x,Reals)", //
        "x<=-1/2");
    check("Reduce(Abs(x-2)-x<0,x,Reals)", //
        "x>1");
    check("Reduce(Abs(x)-x>0,x,Reals)", //
        "x<0");
  }

  @Test
  @Tag("#1525")
  public void testReduceIncomparableParameterBounds() {
    // a bound which can't be compared with the current one must not be dropped
    check("Reduce(x>a&&x>b,x,Reals)", //
        "x>a&&x>b");
    check("Reduce(x>b&&x>a,x,Reals)", //
        "x>a&&x>b");
    check("Reduce(x<a&&x<b,x,Reals)", //
        "x<a&&x<b");
    check("Reduce(x>a&&x>b&&x>c,x,Reals)", //
        "x>a&&x>b&&x>c");
    check("Reduce(x>a&&x>a+1,x,Reals)", //
        "x>a&&x>1+a");
    check("Reduce(x>a&&x>2&&x<5,x,Reals)", //
        "x>2&&x<5&&x>a");
    check("Reduce((x>a||x<-1)&&x>b,x,Reals)", //
        "(x>a&&x>b)||(x>b&&x<-1)");
    check("Reduce(x>a&&x<b,x,Reals)", //
        "x>a&&x<b");
    check("Reduce(x>2&&x>3,x,Reals)", //
        "x>3");
  }

  @Test
  public void testPointAtTheEndOfAnInterval() {
    // the point closes the interval; it was kept beside the closed interval: x==0||x<=0
    check("Reduce(x==0||x<0, x, Reals)", //
        "x<=0");
    check("Reduce(x==1||x<1, x, Reals)", //
        "x<=1");
    check("Reduce(x==0||x>0, x, Reals)", //
        "x>=0");
    check("Reduce(x==0||x<0||x==3, x, Reals)", //
        "x==3||x<=0");
    check("Reduce(x==1||x==2, x, Reals)", //
        "x==1||x==2");
    check("Reduce(x==1||x==2||x>5, x, Reals)", //
        "x==1||x==2||x>5");
    check("Reduce(x==5||x>5||x==7, x, Reals)", //
        "x>=5");
    check("Reduce(x==a||x<0, x, Reals)", //
        "x==a||x<0");
  }
  /** One argument, or a domain in the place of the variables: the symbols of the statement. */
  @Test
  public void testReduceInfersVariables() {
    check("Reduce(t^2 < 4, Reals)", //
        "t>-2&&t<2");
    check("Reduce(t^2 < 4, Integers)", //
        "t==-1||t==0||t==1");
    check("Reduce(t^2 == 9, Complexes)", //
        "t==-3||t==3");
    check("Reduce(t + u == 5 && t - u == 1)", //
        "t==3&&u==2");
    check("Reduce(3 > 2, Reals)", //
        "True");
  }

  /**
   * A periodic or monotone function equal to an expression of a parameter: the solutions over the
   * reals hold under the condition that the function takes the value.
   */
  @Test
  public void testReduceParametricInverseFunctions() {
    check("Reduce(Cos(x)==b, x, Reals)", //
        "b>=-1&&b<=1&&C(1)∈Integers&&(x==-ArcCos(b)+2*Pi*C(1)||x==ArcCos(b)+2*Pi*C(1))");
    check("Reduce(Sinh(2*x)==b, x, Reals)", //
        "x==ArcSinh(b)/2");
    check("Reduce(Cosh(x)==b, x, Reals)", //
        "b>=1&&(x==-ArcCosh(b)||x==ArcCosh(b))");
    check("Reduce(3^x==b, x, Reals)", //
        "b>0&&x==Log(b)/Log(3)");
    check("Reduce(Log(x)==b, x, Reals)", //
        "x==E^b");
    check("Reduce(ArcTan(x)==b, x, Reals)", //
        "b>-Pi/2&&b<Pi/2&&x==Tan(b)");
    // a window picks the members of the families and conditions the parameter
    check("Reduce(Sin(x)==b && 0<x<Pi/2, x, Reals)", //
        "b>0&&b<1&&x==ArcSin(b)");
    check("Reduce(Cos(x)==b && 0<x<Pi, x, Reals)", //
        "b>-1&&b<1&&x==ArcCos(b)");
  }

  /** An inequality of one monotone function of the variable. */
  @Test
  public void testReduceMonotoneInequality() {
    check("Reduce(E^x > 5, x, Reals)", //
        "x>Log(5)");
    // over the complex numbers x stays complex, E^x is the real quantity
    check("Reduce(E^x > a, x)", //
        "E^x>a");
    check("Reduce(E^x < b, x, Reals)", //
        "b>0&&x<Log(b)");
    check("Reduce(Log(x) < 2, x, Reals)", //
        "x>0&&x<E^2");
    check("Reduce(ArcTan(x) > 3, x, Reals)", //
        "False");
    check("Reduce(ArcCos(x) <= 1/2, x, Reals)", //
        "x>=Cos(1/2)&&x<=1");
    // x == I*Pi/2-1 holds as well: E^(2*x) is the real quantity
    check("Reduce(E^(2*x) > -1, x)", //
        "E^(2*x)>-1");
    check("Reduce(Tanh(x) > b, x, Reals)", //
        "b<=-1||(b>-1&&b<1&&x>ArcTanh(b))");
  }

  @Test
  public void testReduceRealParts() {
    // over the reals every variable is real: Re, Im and Conjugate are worked out
    check("Reduce(Im(3*I*y)<6, y, Reals)", //
        "y<2");
    check("Reduce(Re(y)-2*Im(y)>3, y, Reals)", //
        "y>3");
    check("Reduce(Conjugate(y)^2==4, y, Reals)", //
        "y==-2||y==2");
  }

  @Test
  public void testPolynomialInAPowerOverTheReals() {
    // a polynomial in x^g is reduced for y = x^g: the real g-th roots of each y, both signs for an
    // even g, the sign kept for an odd g; the rational roots first, then the others by size
    check("Reduce(x^720 - 11*x^360 + 24 == 0, x, Reals)", //
        "x==-3^(1/360)||x==3^(1/360)||x==-2^(1/120)||x==2^(1/120)");
    check("Reduce(x^555 + 9*x^370 + 8*x^185 == 0, x, Reals)", //
        "x==-1||x==0||x==-2^(3/185)");
    check("Reduce(x^420 + 5*x^210 + 4 == 0, x, Reals)", //
        "False");
    check("Reduce(x^240 - 6*x^120 + 5 < 0, x, Reals)", //
        "(x>-5^(1/120)&&x<-1)||(x>1&&x<5^(1/120))");
    check("Reduce(x^9 - 9*x^6 + 8*x^3 >= 0 && x < 3, x, Reals)", //
        "(x>=0&&x<=1)||(x>=2&&x<3)");
    // a polynomial whose roots weren't all found isn't reduced to False
    check("Reduce(x^170 - 5*x^85 + 4 == 0, x)", //
        "-5*x^85+x^170==-4");
    // the options of Reduce apply to the polynomial in x^g too
    check("Reduce(x^12 == 5, x, Reals, WorkingPrecision -> 20)", //
        "x==-1.1435298360829203092||x==1.1435298360829203092");
  }

  /**
   * Quantified polynomial statements over the reals: a cylindrical algebraic decomposition with the
   * free variables first, whose cells take the truth of their fibres.
   */
  @Test
  public void testReduceQuantifierEliminationByDecomposition() {
    check("Reduce(Exists(y, y^2 == x && y > 1), x, Reals)", //
        "x>1");
    check("Reduce(ForAll(x, a*x^2 + x + 1 > 0), a, Reals)", //
        "a>1/4");
    check("Reduce(Exists(y, x^2 + y^2 <= 1 && y > x^2 + 1/2), x, Reals)", //
        "x>-Sqrt(-1+Sqrt(7)/2)&&x<Sqrt(-1+Sqrt(7)/2)");
    check("Reduce(Exists(y, x*y > 1 && y < 2), x, Reals)", //
        "x<0||x>1/2");
    check("Reduce(ForAll({x, y}, x^2 + y^2 >= 2*a*x*y), a, Reals)", //
        "a>=-1&&a<=1");
    check("Reduce(Exists(x, x^3 + a*x + 1 == 0 && x > 0), a, Reals)", //
        "a<=-3/2^(2/3)");
    check("Reduce(Exists({x, y}, x^2 + y^2 < a && x + y > 1), a, Reals)", //
        "a>1/2");
    check("Resolve(ForAll(x, Exists(y, x^2 + y^3 == a)), Reals)", //
        "True");
    check("Resolve(ForAll(x, Exists(y, y^2 == x)), Reals)", //
        "False");
    check("Resolve(Exists(x, ForAll(y, x*y^2 <= 1)), Reals)", //
        "True");
    check("Reduce(x > 0 && Exists(y, y^2 < x && y > 1), x, Reals)", //
        "x>1");
  }

  /**
   * The parameters of a reduction over the reals are the first variables of a cylindrical
   * decomposition, so the result is a case analysis on their values.
   */
  @Test
  public void testReduceParametersOverReals() {
    check("Reduce(a*x > 1, x, Reals)", //
        "(a<0&&x<1/a)||(a>0&&x>1/a)");
    check("Reduce(x^2 == a && x > 0, x, Reals)", //
        "a>0&&x==Sqrt(a)");
    check("Reduce(x^4 == a, x, Reals)", //
        "(a==0&&x==0)||(a>0&&(x==-a^(1/4)||x==a^(1/4)))");
    check("Reduce(x^2 < a, x, Reals)", //
        "a>0&&-Sqrt(a)<x<Sqrt(a)");
    // the double root at the algebraic point a==-3/2^(2/3) is the root of the remainder sequence
    check("Reduce(x^3 + a*x + 1 == 0 && x > 0, x, Reals)", //
        "(a<-3/2^(2/3)&&(x==Root(1+a*#1+#1^3&,2,0)||x==Root(1+a*#1+#1^3&,3,0)))||(a==-3/2^(\n"
            + "2/3)&&x==1/2^(1/3))");
    check("Reduce(y^3 - x*y + 1 == 0 && x > 0, {x, y}, Reals)", //
        "(0<x<3/2^(2/3)&&y==Root(1+#1^3-#1*x&,1,0))||(x==3/2^(2/3)&&(y==-2^(2/3)||y==1/2^(\n"
            + "1/3)))||(x>3/2^(2/3)&&(y==Root(1+#1^3-#1*x&,1,0)||y==Root(1+#1^3-#1*x&,2,0)||y==Root(\n"
            + "1+#1^3-#1*x&,3,0)))");
  }

  /**
   * A complex variable inside Re, Im, Abs or Conjugate is not ordered by the relation around it: the
   * condition is reduced over the reals in the real and imaginary part of the variable.
   */
  @Test
  public void testReduceComplexVariableParts() {
    check("Reduce(Re(z) > 0 && Abs(z) < 1, z)", //
        "0<Re(z)<1&&-Sqrt(1-Re(z)^2)<Im(z)<Sqrt(1-Re(z)^2)");
    check("Reduce(Abs(z - 1) == Abs(z + 1), z)", //
        "Re(z)==0");
    check("Reduce(z^2 == Conjugate(z), z)", //
        "z==-1/2-I*1/2*Sqrt(3)||z==-1/2+I*1/2*Sqrt(3)||z==0||z==1");
    check("Reduce(Im(z) > 1 && Re(z)^2 < 2, z)", //
        "Im(z)>1&&Re(z)>-Sqrt(2)&&Re(z)<Sqrt(2)");
    check("Reduce(Re(z) == 1 && Im(z) == 2, z)", //
        "z==1+I*2");
    check("Reduce(z*Conjugate(z) == 4 && Re(z) == Im(z), z)", //
        "z==(-1-I)*Sqrt(2)||z==(1+I)*Sqrt(2)");
    check("Reduce(Abs(z) == -1, z)", //
        "False");
    check("Reduce(Abs(E^(I*y)) < 2, y)", //
        "Im(y)>-Log(2)");
    // a variable which is ordered itself is real
    check("Reduce(Abs(x - 1) < 2 && x > 0, x)", //
        "x>0&&x<3");
  }

  /** Equations of exponentials and logarithms which aren't a polynomial in one kernel. */
  @Test
  public void testReduceTranscendentalEquations() {
    // negative powers of the exponential are cleared
    check("Reduce(E^x - 2*E^(-x) == 1, x, Reals)", //
        "x==Log(2)");
    check("Reduce(E^(2*x) - 5*E^x + 6 == 0 && x > 1, x, Reals)", //
        "x==Log(3)");
    // an exponential factor is never zero
    check("Reduce((x - 1)*E^x == 0, x, Reals)", //
        "x==1");
    check("Reduce((x - 1)*E^x == 0, x)", //
        "x==1");
    // powers with constant bases are compared by their logarithms
    check("Reduce(2^x == 3^(x - 1), x, Reals)", //
        "x==-Log(3)/(Log(2)-Log(3))");
    // the real branches of ProductLog
    check("Reduce(x*E^x == 2, x, Reals)", //
        "x==ProductLog(2)");
    check("Reduce(x*E^x == -1/5, x, Reals)", //
        "x==ProductLog(-1/5)||x==ProductLog(-1,-1/5)");
    check("Reduce(x*E^x == -1/E, x, Reals)", //
        "x==-1");
    check("Reduce(x*E^x == -1, x, Reals)", //
        "False");
    check("Reduce(x + E^x == 1, x, Reals)", //
        "x==0");
    check("Reduce(2*x - 3 + E^(-x) == 0, x, Reals)", //
        "x==3/2+ProductLog(-1/(2*E^(3/2)))||x==3/2+ProductLog(-1,-1/(2*E^(3/2)))");
    // a sum of logarithms is exponentiated where their arguments are positive
    check("Reduce(Log(x) + Log(x - 1) == Log(6), x, Reals)", //
        "x==3");
    check("Reduce(2*Log(x) - Log(x + 2) == 0, x, Reals)", //
        "x==2");
    // a linear equation of a system is substituted
    check("Reduce(E^x + E^y == 3 && x + y == 0, {x, y}, Reals)", //
        "(x==Log(1/2*(3-Sqrt(5)))&&y==-Log(1/2*(3-Sqrt(5))))||(x==Log(1/2*(3+Sqrt(5)))&&y==-Log(\n"
            + "1/2*(3+Sqrt(5))))");
  }

  /** Inequalities of monotone and periodic functions. */
  @Test
  public void testReduceTranscendentalInequalities() {
    // a monotone function of a non linear argument
    check("Reduce(Log(x^2 - 1) > 0, x, Reals)", //
        "x<-Sqrt(2)||x>Sqrt(2)");
    check("Reduce(E^(x^2 - 4) < 1, x, Reals)", //
        "x>-2&&x<2");
    check("Reduce(ArcTan(x^2) > Pi/4, x, Reals)", //
        "x<-1||x>1");
    check("Reduce(E^(x^2) < 0, x, Reals)", //
        "False");
    // a strictly monotone function with a root found exactly
    check("Reduce(Log(x) < 1 - x, x, Reals)", //
        "x>0&&x<1");
    check("Reduce(2^x + 3^x == 5, x, Reals)", //
        "x==1");
    check("Reduce(2^x + 3^x < 5, x, Reals)", //
        "x<1");
    check("Reduce(x + Log(x) >= 1, x)", //
        "x>=1");
    check("Reduce(Sqrt(x) + x > 2, x, Reals)", //
        "x>1");
    check("Reduce(E^(-x) > x, x, Reals)", //
        "x<ProductLog(1)");
    // not monotone: the signs between the roots of the equation
    check("Reduce(E^x > x + 2, x, Reals)", //
        "x<-2-ProductLog(-1/E^2)||x>-2-ProductLog(-1,-1/E^2)");
    check("Reduce(x*E^x > -1/5, x, Reals)", //
        "x<ProductLog(-1,-1/5)||x>ProductLog(-1/5)");
    check("Reduce(Sqrt(x) > x - 2, x, Reals)", //
        "x>=0&&x<4");
    // the solutions of one period of a periodic inequality, repeated
    check("Reduce(Sin(x) > 1/2, x, Reals)", //
        "C(1)∈Integers&&x>Pi/6+2*Pi*C(1)&&x<5/6*Pi+2*Pi*C(1)");
    check("Reduce(Sin(x) >= 0, x, Reals)", //
        "C(1)∈Integers&&x>=2*Pi*C(1)&&x<=Pi+2*Pi*C(1)");
    check("Reduce(Cos(2*x) < 0, x, Reals)", //
        "C(1)∈Integers&&x>Pi/4+Pi*C(1)&&x<3/4*Pi+Pi*C(1)");
    // an interval across the start of the period
    check("Reduce(Cos(x) > 0, x, Reals)", //
        "C(1)∈Integers&&x>-Pi/2+2*Pi*C(1)&&x<Pi/2+2*Pi*C(1)");
    check("Reduce(Cos(x) >= 1, x, Reals)", //
        "C(1)∈Integers&&x==2*Pi*C(1)");
  }

  /**
   * A coupled polynomial system over the complexes, which no equation solves for a variable: the
   * triangular sets of a lexicographic Groebner basis, split by the factors of its univariate
   * polynomial.
   */
  @Test
  @Tag(TestTags.SLOW)
  public void testReduceGroebnerTriangularSets() {
    check("Reduce(x^2 + y*z == 1 && y^2 + x*z == 1 && z^2 + x*y == 1, {x, y, z})", //
        "(x==-1&&y==-1&&z==0)||(x==1&&y==1&&z==0)||(x==-1/Sqrt(2)&&y==-1/Sqrt(2)&&z==-1/Sqrt(\n"
            + "2))||(x==1/Sqrt(2)&&y==1/Sqrt(2)&&z==1/Sqrt(2))||(x==0&&y==-1&&z==-1)||(x==0&&y==\n"
            + "1&&z==1)||(x==-1&&y==0&&z==-1)||(x==1&&y==0&&z==1)");
    check("Reduce(x^3 + y^3 + x*y == 1 && x^2*y + x*y^2 == 2 && x == y, {x, y})", //
        "False");
    // a multiple solution is one branch
    check("Reduce(x^2 + y^2 + z^2 == 3 && x + y + z == 3 && x*y*z == 1, {x, y, z})", //
        "x==1&&y==1&&z==1");
  }

  /**
   * The integer solutions of x^2-D*y^2==N: two families per class and sign, with the powers of the
   * fundamental unit; sign conditions bound the parameter.
   */
  @Test
  public void testReducePellFamilies() {
    check("Reduce(x^2 - 7*y^2 == 1 && x > 0 && y > 0, {x, y}, Integers)", //
        "C(1)∈Integers&&C(1)>=1&&x==1/2*((8-3*Sqrt(7))^C(1)+(8+3*Sqrt(7))^C(1))&&y==(-(8-\n"
            + "3*Sqrt(7))^C(1)+(8+3*Sqrt(7))^C(1))/(2*Sqrt(7))");
    check("Reduce(x^2 - 7*y^2 == 1, {x, y}, Integers)", //
        "(C(1)∈Integers&&C(1)>=0&&x==1/2*((8-3*Sqrt(7))^C(1)+(8+3*Sqrt(7))^C(1))&&y==(-(8-\n"
            + "3*Sqrt(7))^C(1)+(8+3*Sqrt(7))^C(1))/(2*Sqrt(7)))||(C(1)∈Integers&&C(1)>=0&&x==1/\n"
            + "2*((8-3*Sqrt(7))^C(1)+(8+3*Sqrt(7))^C(1))&&y==((8-3*Sqrt(7))^C(1)-(8+3*Sqrt(7))^C(\n"
            + "1))/(2*Sqrt(7)))||(C(1)∈Integers&&C(1)>=0&&x==1/2*(-(8-3*Sqrt(7))^C(1)-(8+3*Sqrt(\n"
            + "7))^C(1))&&y==((8-3*Sqrt(7))^C(1)-(8+3*Sqrt(7))^C(1))/(2*Sqrt(7)))||(C(1)∈Integers&&C(\n"
            + "1)>=0&&x==1/2*(-(8-3*Sqrt(7))^C(1)-(8+3*Sqrt(7))^C(1))&&y==(-(8-3*Sqrt(7))^C(1)+(\n"
            + "8+3*Sqrt(7))^C(1))/(2*Sqrt(7)))");
    // no class below the bound of Nagell
    check("Reduce(x^2 - 3*y^2 == 2, {x, y}, Integers)", //
        "False");
    // the leading coefficient doesn't divide the right hand side
    check("Reduce(2*x^2 - 6*y^2 == 3, {x, y}, Integers)", //
        "False");
    // a cross term: u==2*x+y solves u^2-5*y^2==4, and u-y must be even
    check("sol = Reduce(x^2 + x*y - y^2 == 1, {x, y}, Integers); Length(sol)", //
        "12");
    check("Table(RootReduce({f[[3, 2]], f[[4, 2]]} /. C(1) -> 2), {f, List @@ sol})", //
        "{{89,144},{233,-144},{-89,-144},{-233,144},{233,377},{89,-55},{-233,-377},{-89,\n"
            + "55},{-34,-55},{-610,377},{34,55},{610,-377}}");
    check("Reduce(2*x^2 + 3*x*y - y^2 == 5, {x, y}, Integers)", //
        "False");
    // a bounded variable: finitely many members
    check("Reduce(x^2 - 3*y^2 == -2 && 0 < x < 30, {x, y}, Integers)", //
        "(x==1&&y==-1)||(x==1&&y==1)||(x==5&&y==-3)||(x==5&&y==3)||(x==19&&y==-11)||(x==\n"
            + "19&&y==11)");
  }

  /**
   * F(x,y)==N with a homogeneous F of degree 3 or more which has a linear factor l: l divides N, and
   * on each line l==d the equation is univariate.
   */
  @Test
  @Tag(TestTags.SLOW)
  public void testReduceIntegerBinaryForms() {
    check("Reduce(x^3 + y^3 == 9 && x > 0, {x, y}, Integers)", //
        "(x==1&&y==2)||(x==2&&y==1)");
    check("Reduce(x^3 - y^3 == 7, {x, y}, Integers)", //
        "(x==-1&&y==-2)||(x==2&&y==1)");
    check("Reduce(x^4 - y^4 == 15, {x, y}, Integers)", //
        "(x==-2&&y==-1)||(x==-2&&y==1)||(x==2&&y==-1)||(x==2&&y==1)");
    // (x-y)*(x+y)^2 == 16
    check("Reduce(x^3 + x^2*y - x*y^2 - y^3 == 16, {x, y}, Integers)", //
        "(x==1&&y==-3)||(x==3&&y==-1)");
    // one variable in a short range
    check("Reduce(x^2 - x*y - y^2 == 1 && 0 < x < 30, {x, y}, Integers)", //
        "(x==1&&y==-1)||(x==1&&y==0)||(x==2&&y==-3)||(x==2&&y==1)||(x==5&&y==-8)||(x==5&&y==\n"
            + "3)||(x==13&&y==-21)||(x==13&&y==8)");
    // an irreducible cubic form with one real root: a Thue equation, by Skolem's method
    check("Reduce(x^3 - 2*y^3 == 1, {x, y}, Integers)", //
        "(x==-1&&y==-1)||(x==1&&y==0)");
    check("Reduce(x^3 - 2*y^3 == 3, {x, y}, Integers)", //
        "(x==-5&&y==-4)||(x==1&&y==-1)");
    check("Reduce(x^3 - 2*y^3 == 3 && x > 0, {x, y}, Integers)", //
        "x==1&&y==-1");
    check("Reduce(x^3 - x*y^2 + y^3 == 1, {x, y}, Integers)", //
        "(x==-1&&y==1)||(x==0&&y==1)||(x==1&&y==0)||(x==1&&y==1)||(x==4&&y==-3)");
    // a leading coefficient 3: the substituted form x -> x+y has the leading coefficient 1
    check("Reduce(3*x^3 + 3*x^2*y + 3*x*y^2 - y^3 == 12, {x, y}, Integers)", //
        "x==1&&y==3");
    // three real roots: a unit group of rank 2
    check("Reduce(x^3 - 3*x*y^2 - y^3 == 1, {x, y}, Integers)", //
        "Reduce(x^3-3*x*y^2-y^3==1,{x,y},Integers)");
  }

  /** Piecewise functions of several real variables, and sums of floors of one variable. */
  @Test
  public void testReducePiecewiseSeveralVariables() {
    check("Reduce(Min(x, y) > 1 && x + y < 4, {x, y}, Reals)", //
        "1<x<3&&1<y<4-x");
    check("Reduce(Max(x, y) == 2 && x + y == 3, {x, y}, Reals)", //
        "(x==1&&y==2)||(x==2&&y==1)");
    check("Reduce(Abs(x) + Abs(y) <= 1, {x, y}, Reals)", //
        "(x==-1&&y==0)||(-1<x<=0&&-1-x<=y<=1+x)||(0<x<1&&-1+x<=y<=1-x)||(x==1&&y==0)");
    check("Reduce(Floor(x) + Floor(2*x) == 4, x, Reals)", //
        "x>=3/2&&x<2");
    check("Reduce(Floor(2*x) - Floor(x) == 1, x, Reals)", //
        "x>=1/2&&x<3/2");
    check("Reduce(Floor(x) + Floor(2*x) == 5, x, Reals)", //
        "False");
  }

  /** A conjunct which the solved equations of its branch decide is dropped. */
  @Test
  public void testReduceDecidedConjuncts() {
    check("Reduce(Sqrt(x) + Sqrt(y) == 2 && x - y == 1, {x, y}, Reals)", //
        "x==25/16&&y==9/16");
    check("Reduce(x^2*y - z == 0 && y^2 - x == 0 && z != 0, {x, y, z})", //
        "(y==-Sqrt(x)&&z==-x^(5/2)&&x!=0)||(y==Sqrt(x)&&z==x^(5/2)&&x!=0)");
    // a denominator of a parameter condition which a guard of the branch keeps from zero
    check("Reduce(a*x + b*y == 2 && x - d*y == 1, {x, y})", //
        "(b!=0&&b+a*d!=0&&x==(b+2*d)/(b+a*d)&&y==(2-a)/(b+a*d))||(b!=0&&b+2*d==0&&b+a*d==\n"
            + "0&&y==(2-a*x)/b)||(b==0&&d!=0&&a!=0&&x==2/a&&y==(2-a)/(a*d))||(a==2&&b==0&&d==0&&x==\n"
            + "1)");
  }

  /**
   * Inputs at the edge of the new reductions, which must stay unevaluated or keep every solution:
   * an inner function with a domain of its own, a form with fractional coefficients, a complex
   * constant inside Abs of a real variable, and a bound variable which is complex.
   */
  @Test
  public void testReduceDomainsOfNewReductions() {
    // x+y divides 2, not 1
    check("Reduce(x^3/2 + y^3/2 == 1, {x, y}, Integers)", //
        "x==1&&y==1");
    // x==0 is no point of the domain of E^(1/x)
    check("Reduce(E^(1/x) > -1, x, Reals)", //
        "x<0||x>0");
    check("Reduce(ArcTan(Sqrt(x)) < 2, x, Reals)", //
        "x>=0");
    check("Reduce(x*E^(1/x) == 0, x, Reals)", //
        "False");
    // x is real, the argument of Abs is not
    check("Reduce(Abs(x - 2*I) <= 3 && x > 0, x)", //
        "Reduce(Abs(-I*2+x)<=3&&x>0,x)");
    // y is complex, x is real
    check("Reduce(Exists(y, y^2 == -1 && x > 0), x)", //
        "Exists(y,y^2==-1&&x>0)");
    // a is real by the linear equation with the real x
    check("Resolve(Exists(x, x > 0 && x + a == 1))", //
        "a<1");
    check("Reduce(Exists(y, y^2 == x && y > 1), x)", //
        "x>1");
    // a chain with two relations orders its variables
    check("Resolve(Exists(y, 0 < y <= x))", //
        "x>0");
    // the inner quantifier is decomposed on its own
    check("Reduce(Exists(y, y > 0 && Exists(z, z^3 + z == y && z < x)), x, Reals)", //
        "x>0");
    // y is real by the linear equation with the real x
    check("Resolve(Exists(y, y == x + 1 && x > 0))", //
        "x>0");
    check("Reduce(Exists(y, 2*y == x - 3 && x < 1), x)", //
        "x<1");
    // y is bound again by ForAll over the complex numbers, where y^2==-1 has a solution
    check("Resolve(Exists(y, y == x + 1 && x > 0) && ForAll(y, y^2 != -1))", //
        "False");
  }

  /** A substituted or split system is reduced only if its rest is solved too. */
  @Test
  @Tag(TestTags.SLOW)
  public void testReduceUnsolvedRest() {
    check("Reduce(x^2 + y^2 == 1 && E^x + y == 3, {x, y}, Reals)", //
        "Reduce(x^2+y^2==1&&E^x+y==3,{x,y},Reals)");
    check("Resolve(Exists({x, y}, x^2 + y^2 == 1 && E^x + y == 4), Reals)", //
        "Resolve(Exists({x,y},x^2+y^2==1&&E^x+y==4),Reals)");
    check("Resolve(Exists(x, E^x + x + Cos(x) == 2 && x > 4), Reals)", //
        "Resolve(Exists(x,E^x+x+Cos(x)==2&&x>4),Reals)");
  }

  /** Polynomial systems modulo a number whose residue tuples are too many to enumerate. */
  @Test
  public void testReduceModulusSystems() {
    // a linear equation over GF(1009): the first variable is given by the parameters of the others
    check("Reduce(x+2*y+3*z==4, {x,y,z}, Modulus->1009)", //
        "x==4+1006*C(1)+1007*C(2)&&y==C(2)&&z==C(1)");
    check("Reduce(x+y==1, {x,y}, Modulus->3)", //
        "x==1+2*C(1)&&y==C(1)");
    check("Reduce({2*x+3*y==1, x-y==4}, {x,y}, Modulus->1000003)", //
        "x==800005&&y==800001");
    // x^3==1 has the only root 1, because 3 doesn't divide 10006
    check("Reduce({x^2-y==0, x*y==1}, {x,y}, Modulus->10007)", //
        "x==1&&y==1");
    check("Reduce({x^2+1==0, y==x+1}, {x,y}, Modulus->65537)", //
        "(x==256&&y==257)||(x==65281&&y==65282)");
    // 3 is no square modulo the prime 4294967311, so there is nothing to lift to its square
    check("Reduce({x^2==3, y==x+1}, {x,y}, Modulus->4294967311^2)", //
        "False");
    // a variable without an equation is a parameter in a single branch, not in several
    check("Reduce(x+z==1, {x,y,z}, Modulus->7)", //
        "x==1+6*C(1)&&y==C(2)&&z==C(1)");
    check("Reduce(x==1, {x,y}, Modulus->7)", //
        "x==1&&y==C(1)");
    check("Reduce(x^2==1, {x,y}, Modulus->1009)", //
        "x==1||x==1008");
    // linear in the last variable only: y is given by x
    check("Reduce(x^2+y==0, {x,y}, Modulus->1000003)", //
        "x==C(1)&&y==1000002*C(1)^2");
    // the factors of x*y over GF(100003)
    check("Reduce({x*y==0}, {x,y}, Modulus->100003)", //
        "(x==0&&y==C(1))||(x==C(1)&&y==0)");
    // x^2+x*y+y^2 is irreducible modulo 101
    check("Reduce({x^2+y^2+z^2==0, x+y+z==0}, {x,y,z}, Modulus->101)", //
        "x==0&&y==0&&z==0");
    // 1001 == 7*11*13: the solutions modulo the primes are combined
    check("Reduce({x^3+y^3==1, x+y==1}, {x,y}, Modulus->1001)", //
        "(x==0&&y==1)||(x==1&&y==0)||(x==78&&y==924)||(x==287&&y==715)||(x==364&&y==638)||(x==\n"
            + "638&&y==364)||(x==715&&y==287)||(x==924&&y==78)");
    // lifted from the solutions modulo 2
    check("Reduce({x^2==y, y^2==x}, {x,y}, Modulus->2^10)", //
        "(x==0&&y==0)||(x==1&&y==1)");
    // inequations
    check("Reduce({x*y==1, x!=2}, {x,y}, Modulus->5)", //
        "(x==1&&y==1)||(x==3&&y==2)||(x==4&&y==4)");
    // the inequations of a parametric branch are kept
    check("Reduce({x != 0, y != 0, x+y==0}, {x,y}, Modulus->5)", //
        "x!=0&&y!=0&&x==4*C(1)&&y==C(1)");
    // x^5-x vanishes on GF(5)
    check("Reduce({x^5-x != 0, x+y==0}, {x,y}, Modulus->5)", //
        "False");
    check("Reduce({x != 0, x+y==0, x-y==0}, {x,y}, Modulus->7)", //
        "False");
    check("Solve(x+2*y+3*z==4, {x,y,z}, Modulus->1009)", //
        "{{z->674+336*x+672*y}}");
    // the congruence t^2 == -1 modulo 5^20 is solved modulo 5 and lifted: 4*(20+1) solutions
    check("Length(Reduce(x^2+y^2==5^20, {x,y}, Integers))", //
        "84");
    check("Length(Reduce(x^2+y^2==10^12, {x,y}, Integers))", //
        "52");
    // 3 doesn't divide the exponent of the prime 3 == 3 mod 4
    check("Reduce(x^2+y^2==3*10^14, {x,y}, Integers)", //
        "False");
  }

  /** Polynomials in Sin(u) and Cos(u), reduced on the unit circle s^2+c^2==1. */
  @Test
  @Tag(TestTags.SLOW)
  public void testReduceSinCosPolynomial() {
    // the four points of the circle repeat after Pi
    check("Reduce(Sin(x)*Cos(x)==1/4, x, Reals)", //
        "C(1)∈Integers&&(x==Pi/12+Pi*C(1)||x==5/12*Pi+Pi*C(1))");
    // the points -Pi/4 and Pi/4 are the edges of one period Pi/2: only one of them is kept
    // an equation isn't cancelled before the residue classes are known: 7 is 0 modulo 7
    check("Reduce(7*x==0, x, Modulus->7)", //
        "x==0||x==1||x==2||x==3||x==4||x==5||x==6");
    check("Reduce(6*x==3, x, Modulus->9)", //
        "x==2||x==5||x==8");
    check("Reduce(3*x!=0, x, Modulus->3)", //
        "False");
    check("Reduce(3*x==6, x)", //
        "x==2");
    // the families of the four factors repeat after Pi/2
    check("Reduce(Sin(x)^4+Cos(x)^4==5/8, x, Reals)", //
        "C(1)∈Integers&&(x==-Pi/6+1/2*Pi*C(1)||x==Pi/6+1/2*Pi*C(1))");
    check("Reduce((2*Sin(x)-1)*(2*Sin(x)+1)==0, x, Reals)", //
        "C(1)∈Integers&&(x==-Pi/6+Pi*C(1)||x==Pi/6+Pi*C(1))");
    check("Reduce(Sin(x)*(Cos(x)-1)==0, x, Reals)", //
        "C(1)∈Integers&&x==Pi*C(1)");
    // a half-angle polynomial of degree 16: its four real roots without a nested reduction
    check("Length(Reduce(Sin(x)^8-Cos(x)^5+Sin(x)*Cos(x)==1/7, x, Reals)[[2]])", //
        "4");
    check("Reduce(Sin(x)^8+Cos(x)^5==3, x, Reals)", //
        "False");
    check("Reduce(16*Sin(x)^4*Cos(x)^4==1, x, Reals)", //
        "C(1)∈Integers&&x==Pi/4+1/2*Pi*C(1)");
    // the real parts repeat after Pi, the imaginary parts don't: the period stays 2*Pi
    check("Reduce((Sin(x)-2)*(Sin(x)+3)*Cos(x)==0, x)", //
        "C(1)∈Integers&&(x==-Pi/2+2*Pi*C(1)||x==-2*ArcTan(1/3-I*2/3*Sqrt(2))+2*Pi*C(1)||x==-\n"
            + "2*ArcTan(1/3+I*2/3*Sqrt(2))+2*Pi*C(1)||x==Pi/2+2*Pi*C(1)||x==2*ArcTan(1/2-I*1/2*Sqrt(\n"
            + "3))+2*Pi*C(1)||x==2*ArcTan(1/2+I*1/2*Sqrt(3))+2*Pi*C(1))");
    check("Reduce(Sin(x)^3+Cos(x)^3==1, x, Reals)", //
        "C(1)∈Integers&&(x==2*Pi*C(1)||x==Pi/2+2*Pi*C(1))");
    check("Reduce(Sin(x)^2-Sin(x)*Cos(x)==0, x, Reals)", //
        "C(1)∈Integers&&(x==Pi*C(1)||x==Pi/4+Pi*C(1))");
    check("Reduce(Sin(2*x+1)*Cos(2*x+1)==0, x, Reals)", //
        "C(1)∈Integers&&x==-1/2+1/4*Pi*C(1)");
    check("Reduce(Sin(x)*Cos(x)==1, x, Reals)", //
        "False");
    // angles of degree 4: the half-angle tangent is a Root object
    check("Reduce(Sin(x)+2*Cos(x)^3==1, x, Reals)", //
        "C(1)∈Integers&&(x==2*ArcTan(Root(-1-4*#1+2*#1^2+4*#1^3+3*#1^4&,1,0))+2*Pi*C(1)||x==\n"
            + "2*ArcTan(Root(-1-4*#1+2*#1^2+4*#1^3+3*#1^4&,2,0))+2*Pi*C(1)||x==Pi/2+2*Pi*C(1))");
    check("Reduce(Sin(x)*Cos(x)==1, x)", //
        "C(1)∈Integers&&(x==2*ArcTan(Root(1-2*#1+2*#1^2+2*#1^3+#1^4&,3,0))+Pi*C(1)||x==2*ArcTan(Root(\n"
            + "1-2*#1+2*#1^2+2*#1^3+#1^4&,4,0))+Pi*C(1))");
    // the conditions on C(1) are decided
    check("Reduce(Sin(x)+Cos(x)==1 && Sin(x)*Cos(x)==0, x, Reals)", //
        "C(1)∈Integers&&(x==2*Pi*C(1)||x==Pi/2+2*Pi*C(1))");
    check("Reduce(Sin(x)==0 && Cos(x)==1, x, Reals)", //
        "C(1)∈Integers&&x==2*Pi*C(1)");
    // a bounded window
    check("Reduce(Sin(x)^3+Cos(x)^3==1 && 0<x<10, x)", //
        "x==Pi/2||x==2*Pi||x==5/2*Pi");
    // inequalities: the signs between the zeros of one period
    check("Reduce(Sin(x)>Cos(x)^2, x, Reals)", //
        "C(1)∈Integers&&x>ArcSin(1/2*(-1+Sqrt(5)))+2*Pi*C(1)&&x<Pi-ArcSin(1/2*(-1+Sqrt(5)))+\n"
            + "2*Pi*C(1)");
    check("Reduce(Sin(x)*Cos(x)<1/4, x, Reals)", //
        "C(1)∈Integers&&((x>-7/12*Pi+2*Pi*C(1)&&x<Pi/12+2*Pi*C(1))||(x>5/12*Pi+2*Pi*C(1)&&x<\n"
            + "13/12*Pi+2*Pi*C(1)))");
    check("Reduce(Sin(x)^2*Cos(x)>0, x, Reals)", //
        "C(1)∈Integers&&((x>2*Pi*C(1)&&x<Pi/2+2*Pi*C(1))||(x>3/2*Pi+2*Pi*C(1)&&x<2*Pi+2*Pi*C(\n"
            + "1)))");
    // the resultant has irreducible roots of degree 6: Root objects, not approximations
    check("Reduce(Sin(x)^3+Cos(x)==1/2, x, Reals)", //
        "C(1)∈Integers&&(x==2*ArcTan(Root(-1+#1^2-16*#1^3+5*#1^4+3*#1^6&,1,0))+2*Pi*C(1)||x==\n"
            + "2*ArcTan(Root(-1+#1^2-16*#1^3+5*#1^4+3*#1^6&,2,0))+2*Pi*C(1))");
    check("Reduce(Sin(x)^3+Cos(x)>1/2, x, Reals)", //
        "C(1)∈Integers&&x>2*ArcTan(Root(-1+#1^2-16*#1^3+5*#1^4+3*#1^6&,1,0))+2*Pi*C(1)&&x<\n"
            + "2*ArcTan(Root(-1+#1^2-16*#1^3+5*#1^4+3*#1^6&,2,0))+2*Pi*C(1)");
    check("Reduce(Sin(x)^5+Cos(x)==0, x, Reals)", //
        "C(1)∈Integers&&x==2*ArcTan(Root(-1-2*#1-5*#1^2-4*#1^3+5*#1^4-2*#1^5+#1^6&,1,0))+Pi*C(\n"
            + "1)");
    // not a polynomial in Sin(x) and Cos(x)
    check("Reduce(Sin(x)-Cos(x)^2+x==0, x, Reals)", //
        "x-Cos(x)^2+Sin(x)==0");
  }

  @Test
  public void testReduceIdentityOverParameters() {
    // the sides agree as rational functions with a denominator of the parameters
    check("Reduce(r == (r*a^2 + r)/(a^2 + 1), r)", //
        "True");
    check("Reduce({r, w} == {(r*b^4 + r)/(b^4 + 1), w}, {r, w})", //
        "True");
    check("Reduce(r == (r*b^4 + r)/(b^4 + 1) && w == (2*w + c*w)/(c + 2), {r, w})", //
        "True");
  }

  @Test
  public void testReduceIntegersFiniteQuadraticWithConditions() {
    check("Reduce(x^2-y^2==14 && y>=0, {x,y}, Integers)", //
        "False");
    check("Reduce(x^2+3*y^2==28 && x>0 && y>0, {x,y}, Integers)", //
        "(x==1&&y==3)||(x==4&&y==2)||(x==5&&y==1)");
    check("Reduce(x>y && y>x+3, {x,y}, Integers)", //
        "False");
  }

  @Test
  public void testReduceIntegersFactorableLargeConstant() {
    check("Reduce(3*x*y+5*x-7*y==2000000000011 && x>0 && y>0, {x,y}, Integers)", //
        "(x==3&&y==999999999998)||(x==122&&y==5571030639)||(x==5571030643&&y==118)");
  }

  @Test
  public void testReduceIntegersLinearFactors() {
    check("Reduce(x^2-9*y^2==0, {x,y}, Integers)", //
        "(C(1)∈Integers&&x==3*C(1)&&y==-C(1))||(C(1)∈Integers&&x==3*C(1)&&y==C(1))");
    check("Reduce(x^2==9*y^2&&x>4, {x,y}, Integers)", //
        "(C(1)∈Integers&&C(1)>=2&&x==3*C(1)&&y==-C(1))||(C(1)∈Integers&&C(1)>=2&&x==3*C(1)&&y==C(\n1))");
    check("Reduce(x*y==0&&x<y, {x,y}, Integers)", //
        "(x∈Integers&&y==0&&x<=-1)||(y∈Integers&&x==0&&y>=1)");
    check("Reduce((x-5)*(3*y+7)==0, {x,y}, Integers)", //
        "x==5");
    check("Reduce((x+2*y)^2==1, {x,y}, Integers)", //
        "(C(1)∈Integers&&x==1+2*C(1)&&y==-1-C(1))||(C(1)∈Integers&&x==1+2*C(1)&&y==-C(1))");
    check("Reduce(u*v*w==0, {u,v,w}, Integers)", //
        "u==0||v==0||w==0");
    // a line and the points of a circle
    check("Reduce((x-y)*(x^2+y^2-13)==0, {x,y}, Integers)", //
        "(x==-3&&y==-2)||(x==-3&&y==2)||(x==-2&&y==-3)||(x==-2&&y==3)||(x==2&&y==-3)||(x==\n"
            + "2&&y==3)||(x==3&&y==-2)||(x==3&&y==2)||(C(1)∈Integers&&x==C(1)&&y==C(1))");
  }

  @Test
  public void testReduceQuadraticInequalityWithParameter() {
    // the sign of the parameter decides
    check("Reduce(x^2>=a+1,x,Reals)", //
        "a<=-1||(a>-1&&(x<=-Sqrt(1+a)||x>=Sqrt(1+a)))");
  }

  @Test
  public void testReduceLambertEquation() {
    // the real branches of ProductLog
    check("Reduce(3^x+x==10,x,Reals)", //
        "x==10-ProductLog(59049*Log(3))/Log(3)");
    check("Reduce(3^x==x^3,x,Reals)", //
        "x==(-3*ProductLog(-Log(3)/3))/Log(3)||x==3");
    check("Reduce(x^2+2*Log(x)==5,x,Reals)", //
        "x==E^(5/2-ProductLog(E^5)/2)");
    check("Reduce(E^x^2==-2,x,Reals)", //
        "False");
  }

  @Test
  public void testReduceFloorRelation() {
    // finitely many values of the floor are reduced one by one
    check("Reduce(Ceiling(x)==x^2,x,Reals)", //
        "x==0||x==1||x==Sqrt(2)");
    check("Reduce(Floor(x)+2*x>3,x,Reals)", //
        "x>1");
    check("Reduce(Floor(x)-2*x>=3,x,Reals)", //
        "x==-3||x<=-7/2");
    check("Reduce(Floor(2*x+1)+x<=1/2,x,Reals)", //
        "x<0");
  }

  @Test
  public void testReduceUnequalRelation() {
    // every value but the roots
    check("Reduce(x*y!=3,{x,y})", //
        "x==0||(x!=0&&y!=3/x)");
    check("Reduce(x^2!=5,x)", //
        "x!=-Sqrt(5)&&x!=Sqrt(5)");
  }

  @Test
  public void testReduceSystemWithVanishingCoefficient() {
    // x==-2 makes the first equation hold for every y and z
    check("Reduce((y+z)*(x+2)==0&&y*z-x==0,{x,y,z})", //
        "(x!=-2&&y==Sqrt(-2*x-x^2)/Sqrt(2+x)&&z==(x*Sqrt(2+x))/Sqrt(-2*x-x^2)&&(-2*x-x^2)"
            + "/Sqrt(\n"
            + "2+x)!=0)||(x!=-2&&y==-Sqrt(-2*x-x^2)/Sqrt(2+x)&&z==(-x*Sqrt(2+x))/Sqrt(-2*x-x^2)"
            + "&&(-\n"
            + "2*x-x^2)/Sqrt(2+x)!=0)||(x==-2&&y!=0&&z==-2/y)||(x==0&&y==0&&z==0)");
  }

  @Test
  public void testReduceSeveralRadicalTerms() {
    // the roots of the resultant are tested with the principal values
    check("Reduce(Sqrt(x+6)+x==6,x)", //
        "x==3");
    check("Reduce(Sqrt(3*x+1)-Sqrt(x)==1,x)", //
        "x==0||x==1");
    check("Reduce(Sqrt(2*x+7)+Abs(x)==4,x,Reals)", //
        "x==-3||x==1");
    check("Reduce(Sqrt(x^2)==-x,x,Reals)", //
        "x<=0");
    check("Reduce(Sqrt(x+2)==x&&x>3,x)", //
        "False");
    check("Reduce(Sqrt(x+1)+x==a,x,Reals)", //
        "a>=-1&&x==1/2*(1+2*a-Sqrt(5+4*a))");
  }

  @Test
  public void testReduceTranscendentalAlternatives() {
    // each case is reduced on its own
    check("Reduce((x>-2&&Log(x)==2)||(x<-2&&Log(x)==1),x,Reals)", //
        "x==E^2");
  }

  @Test
  public void testReduceIntegersWithIrrationalCoefficients() {
    // the rational and the irrational part vanish separately
    check("Reduce(x^2+Pi*y==4,{x,y},Integers)", //
        "(x==-2&&y==0)||(x==2&&y==0)");
    check("Reduce(x+Sqrt(2)*y==3-2*Sqrt(2),{x,y},Integers)", //
        "x==3&&y==-2");
  }

  @Test
  public void testReduceIntegersByDivisibility() {
    // 1-y^2 divides 20*y-7, y+1 divides y^2+3 and therefore 4
    check("Reduce((1-y^2)*x+20*y-7==0,{x,y},Integers)", //
        "(x==7&&y==0)||(x==11&&y==2)");
    check("Reduce(x*y+x==y^2+3,{x,y},Integers)", //
        "(x==-7&&y==-5)||(x==-7&&y==-2)||(x==-6&&y==-3)||(x==2&&y==1)||(x==3&&y==0)||(x==\n"
            + "3&&y==3)");
    // y==2 makes the coefficient of x and the other terms zero
    check("Reduce((y^2-4)*x==y-2,{x,y},Integers)", //
        "(x==-1&&y==-3)||(x==1&&y==-1)||y==2");
    check("Reduce(x*y+z==12&&x+y*z==9,{x,y,z},Integers)", //
        "(x==-11&&y==-2&&z==-10)||(x==5&&y==2&&z==2)||(x==9&&y==0&&z==12)");
  }

  @Test
  public void testInequalitiesWithParameterAreReal() {
    check("Reduce(c*x<=2,x)", //
        "(c<0&&x>=2/c)||c==0||(c>0&&x<=2/c)");
    check("Reduce(x^2<=c&&x>0,x)", //
        "c>0&&0<x<=Sqrt(c)");
    // a bound which follows from another one is dropped
    check("Reduce(x^2+y^2==4&&x+y>0,{x,y},Reals)", //
        "(x>Sqrt(2)&&x<=2&&y==-Sqrt(4-x^2))||(x>-Sqrt(2)&&x<=2&&y==Sqrt(4-x^2))");
  }

  @Test
  public void testReduceMixedChainWithProduct() {
    // a chain with different relations beside a nonlinear condition
    check("Reduce(0<x<=2&&x*y<=6,{x,y},Reals)", //
        "x>0&&x<=2&&y<=6/x");
    check("Reduce(0<x<=2&&y>x^2,{x,y},Reals)", //
        "x>0&&x<=2&&y>x^2");
    check("Reduce(0<x<=2&&x*y==6,{x,y},Reals)", //
        "x>0&&x<=2&&y==6/x");
    check("CylindricalDecomposition(x*y<=6&&0<x<=2&&y>=3,{x,y})", //
        "(0<x<2&&3<=y<=6/x)||(x==2&&y==3)");
    check("Resolve(Exists(y,0<y<=2&&x*y>1),Reals)", //
        "x>1/2");
  }

  /** The sign of a polynomial without real zeros of odd order decides an inequality. */
  @Test
  public void testInequalityByDefiniteSign() {
    check("Reduce(x^6+x^2+1>0,x,Reals)", //
        "True");
    check("Reduce(x^4-3*x+5<=0,x,Reals)", //
        "False");
    check("Reduce(x^2>0||x>=0,x,Reals)", //
        "True");
  }

  /** A quartic with two real zeros, whose minimum has no short closed form. */
  @Test
  public void testQuarticInequality() {
    check("Reduce(-2*x+2*x^4-5*x^3+3<0,x,Reals)", //
        "x>Root(3-2*#1-5*#1^3+2*#1^4&,1,0)&&x<Root(3-2*#1-5*#1^3+2*#1^4&,2,0)");
  }

  @Test
  public void testValuesWhichAreNeverTaken() {
    check("Reduce(E^x==b,x)", //
        "b!=0&&C(1)∈Integers&&x==I*2*Pi*C(1)+Log(b)");
    check("Reduce(3^x==b-1,x)", //
        "b!=1&&C(1)∈Integers&&x==(I*2*Pi*C(1)+Log(-1+b))/Log(3)");
    check("Reduce(Tan(x)==b,x)", //
        "b^2!=-1&&C(1)∈Integers&&x==ArcTan(b)+Pi*C(1)");
    check("Reduce(Coth(x)==b,x)", //
        "b^2!=1&&C(1)∈Integers&&x==ArcCoth(b)+I*Pi*C(1)");
    check("Reduce(Sec(x)==b,x)", //
        "b!=0&&C(1)∈Integers&&(x==-ArcCos(1/b)+2*Pi*C(1)||x==ArcCos(1/b)+2*Pi*C(1))");
    check("Reduce(Sin(x)==b,x)", //
        "C(1)∈Integers&&(x==ArcSin(b)+2*Pi*C(1)||x==Pi-ArcSin(b)+2*Pi*C(1))");
    check("Reduce(E^x==b&&b!=0,x)", //
        "b!=0&&C(1)∈Integers&&x==I*2*Pi*C(1)+Log(b)");
    // the condition is left out if the values of the other variable never violate it
    check("Reduce(E^x==5&&E^y==x,{x,y})", //
        "C(1)∈Integers&&C(2)∈Integers&&x==I*2*Pi*C(1)+Log(5)&&y==I*2*Pi*C(2)+Log(I*2*Pi*C(\n" //
            + "1)+Log(5))");
    check("Reduce(Tan(x)==0&&E^y==x,{x,y})", //
        "C(1)∈Integers&&C(2)∈Integers&&x==Pi*C(1)&&x!=0&&y==I*2*Pi*C(2)+Log(Pi*C(1))");
  }

  @Test
  public void testConstantsAsVariables() {
    check("Reduce(C(1)^2==9,C(1))", //
        "C(1)==-3||C(1)==3");
    check("Reduce(E^C(1)==5,C(1))", //
        "C(2)∈Integers&&C(1)==I*2*Pi*C(2)+Log(5)");
    check("Reduce(C(1)+C(2)==3&&C(1)-C(2)==1,{C(1),C(2)})", //
        "C(1)==2&&C(2)==1");
  }

  @Test
  public void testGivenConstantIsNoInteger() {
    check("Reduce(x==C(1)+1/3&&x!=0,x)", //
        "x==1/3*(1+3*C(1))&&x!=0");
    check("Reduce(E^x==C(1)+1/3,x)", //
        "C(1)!=-1/3&&C(2)∈Integers&&x==I*2*Pi*C(2)+Log(1/3+C(1))");
  }

  @Test
  public void testConstantsNextToUnknownFunction() {
    // C is also an unknown function here
    check("Reduce(C(1)==C(b)&&C(b)==5,{C(1),C(b)})", //
        "Reduce(C(1)==C(b)&&C(b)==5,{C(1),C(b)})");
    check("Reduce(C'(3)==C(1),{C(1)})", //
        "Reduce(C'(3)==C(1),{C(1)})");
    check("Reduce(C(1)^2==4&&k(1)==3,{C(1),k(1)},GeneratedParameters->k)", //
        "(C(1)==-2&&k(1)==3)||(C(1)==2&&k(1)==3)");
  }

  @Test
  public void testQuotientOfRadicalsCancels() {
    // the quotient is a polynomial, whichever root of x is taken
    check("Reduce((x^(3/2)+x+Sqrt(x)+1)/(1+Sqrt(x))>3,x,Reals)", //
        "x>2");
    check("Reduce((x^(5/3)+x^(2/3))/x^(2/3)<4,x,Reals)", //
        "x>0&&x<3");
    // here the root stays
    check("Reduce((x-1)/(Sqrt(x)-1)>2,x,Reals)", //
        "x>1");
    check("Reduce((x-1)/(x^(1/3)-1)>3,x,Reals)", //
        "x>1");
  }

  @Test
  public void testInequalityDecidedByTheRange() {
    check("Reduce(Sin(x)+2>0,x,Reals)", //
        "True");
    check("Reduce(x^2+Cos(x)^2+1>0,x,Reals)", //
        "True");
    check("Reduce(1/(1+E^x)<1,x,Reals)", //
        "True");
    // both signs occur
    check("Reduce(E^x+Sin(x)<-1/2,x,Reals)", //
        "E^x+Sin(x)<-1/2");
  }
}
