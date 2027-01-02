package org.matheclipse.model;

import org.junit.jupiter.api.Test;

/** Functions which are calculated for numbers, and equations which contain them. */
public class SystemModelNumericFunctionTest extends ModelicaTestCase {

  /** A root by bisection has no formula. */
  private static final String ROOT = "function root input Real a; output Real x; protected "
      + "Real low = 0, high = a + 1; algorithm while high - low > 4e-16*(1 + a) loop "
      + "x := (low + high)/2; if x*x > a then high := x; else low := x; end if; end while; "
      + "end root; ";

  @Test
  public void testLoopWithCondition() {
    load("package Loops " + ROOT + "model M Real y = root(4*time); end M; end Loops;");
    checkValues("Loops.M", "y", "1", "2");
    checkValues("Loops.M", "y", "9/4", "3");
  }

  @Test
  public void testSlope() {
    load("package Slopes " + ROOT + "model M Real x(start = 1, fixed = true), y; equation y = root(x); "
        + "der(y) = 1; end M; model State Real y = root(1 + 4*time), d = der(y); end State; "
        + "end Slopes;");
    checkValues("Slopes.M", "x,y", "2", "9, 3");
    // the derivative of Sqrt(1+4*t)
    checkValues("Slopes.State", "d", "2", "2/3");
  }

  @Test
  public void testImplicitEquation() {
    load("package Implicit " + ROOT
        + "model M Real x(start = 1), z(start = 6, fixed = true); equation root(x) + x = z; "
        + "der(z) = 14; end M; end Implicit;");
    checkValues("Implicit.M", "x", "0", "4");
    checkValues("Implicit.M", "x", "1", "16");
  }

  @Test
  public void testRecordsAndArrays() {
    load("package Tables " + ROOT + "record Point Real x, y; end Point; "
        + "function locate input Real t[:]; input Real u; output Point p; output Integer n; "
        + "protected Integer k = 1; algorithm while k < size(t, 1) and t[k] < root(u) loop "
        + "k := k + 1; end while; p := Point(x = t[k], y = sum(t[1:k])); n := k; end locate; "
        + "model M Point p; Integer n; equation (p, n) = locate({1, 2, 4, 8}, 9.0 + 0*time); "
        + "end M; end Tables;");
    checkValues("Tables.M", "p.x,p.y,n", "1", "4, 7, 3");
  }

  @Test
  public void testFunctionAsArgument() {
    load("package Arguments partial function Shape input Real u; output Real y; end Shape; "
        + "function parabola extends Shape; input Real a = 1; input Real b = 0; algorithm "
        + "y := a*u*u + b; end parabola; "
        + "function middle input Shape f; input Real low, high; output Real y; algorithm "
        + "y := (f(low) + 4*f((low + high)/2) + f(high))*(high - low)/6; end middle; "
        + "model M Real y = middle(function parabola(a = 3), 0, time); "
        + "Real z = middle(function parabola(b = 2), 0, time); end M; end Arguments;");
    checkValues("Arguments.M", "y,z", "2", "8, 20/3");
  }

  @Test
  public void testAssertion() {
    load("package Asserts " + ROOT + "function checked input Real a; output Real x; algorithm "
        + "assert(a < 3, 'the number is too large', level = AssertionLevel.error); x := 0; "
        + "while x < a loop x := x + 0.5; end while; end checked; model M Real y = checked(time + 2); end M; "
        + "model N Real y = checked(time/2); end N; end Asserts;");
    checkMessage("SystemModelSimulate(\"Asserts.M\", 2)[\"y\", 2]", "the number is too large");
    checkValues("Asserts.N", "y", "2.2", "3/2");
  }

  @Test
  public void testValueInSomeBranches() {
    load("package Partly function f input Real u; output Real y; protected Real a; algorithm "
        + "if u > 1 then a := 2*u; end if; if u > 1 then y := a; else y := 0; end if; end f; "
        + "model M Real y = f(time); end M; end Partly;");
    checkValues("Partly.M", "y", "1/2", "0");
    checkValues("Partly.M", "y", "2", "4");
  }

  @Test
  public void testOpenSizes() {
    load("package Open function shifted input Real a[:, size(a, 1)]; output Real b[:]; "
        + "protected Integer n = size(a, 1); algorithm b := zeros(n); for i in 1:n loop "
        + "b[i] := a[i, n + 1 - i]; end for; end shifted; "
        + "model M Real b[2] = shifted({{1, time}, {3*time, 4}}); end M; end Open;");
    checkValues("Open.M", "b[1],b[2]", "2", "2, 6");
  }

  @Test
  public void testMatrixFunctions() {
    load("model Matrix constant Real a[2,2] = {{4, 1}, {2, 3}}; "
        + "Real x[2] = Modelica.Math.Matrices.solve(a, {time, 1}); Real y[2,2] = Modelica.Math.Matrices.solve2(a, {{1, 0}, {time, 1}}); "
        + "Real i[2,2] = Modelica.Math.Matrices.inv(a); Real d = Modelica.Math.Matrices.det(a); Real e[2,2] = Modelica.Math.Matrices.eigenValues({{0, 1}, {-4, 0}}); "
        + "Real s[2] = Modelica.Math.Matrices.singularValues({{0, 3}, {-5, 0}}); "
        + "Real l[2] = Modelica.Math.Matrices.leastSquares({{1, 0}, {1, 1}, {1, 2}}, {1, 2, 4}); "
        + "Integer r = Modelica.Math.Matrices.rank({{1, 2}, {2, 4}}); end Matrix;");
    checkValues("Matrix", "x[1],x[2],y[1,1],y[2,1],i[1,2],i[2,2],d", "2",
        "1/2, 0, 1/10, 3/5, -1/10, 2/5, 10");
    checkValues("Matrix", "e[1,1],e[1,2],e[2,2],s[1],s[2],l[1],l[2],r", "2",
        "0, 2, -2, 5, 3, 5/6, 3/2, 1");
    load("model Singular Real x[2] = Modelica.Math.Matrices.solve({{1, 2}, {2, 4}}, {time, 1}); "
        + "end Singular;");
    checkMessage("SystemModelSimulate(\"Singular\", 1)", "is singular");
  }

  @Test
  public void testCompareStrings() {
    load("package Modelica package Utilities package Types type Compare = enumeration(Less, "
        + "Equal, Greater); end Types; end Utilities; end Modelica; model Names parameter String s = 'pear'; Boolean b = Modelica.Utilities.Strings.compare("
        + "s, 'plum') == Modelica.Utilities.Types.Compare.Less; "
        + "Real y = if b then time else 0; end Names;");
    checkValues("Names", "y", "2", "2");
  }

  @Test
  public void testInitialValuesFarAway() {
    // a small mass from a pressure, a temperature and an energy of very different sizes
    load("package Far " + ROOT + "model M Real p(start = 1e5), t(start = 300), u, m, d; "
        + "initial equation p = 2e5; t = 400; equation d = p/(287*t); m = 0.001*d; "
        + "u = 1000*m*root(t); der(m) = 0; der(u) = 0; end M; end Far;");
    checkValues("Far.M", "p,t,d", "1", "200000, 400, 200000/114800");
  }

  /** One more than the argument, by a loop which has no formula. */
  private static final String NEXT = "function next input Real u; output Real y; algorithm y := u; "
      + "while y < u + 1 loop y := y + 1; end while; end next; ";

  @Test
  public void testSlopeNearZero() {
    load("package Small " + NEXT + "model M Real m(start = 1, fixed = true), y = next(m), "
        + "w = der(y)/m; equation der(m) = -40*m; end M; "
        + "model N Real y = next(1e-12*(1 + time)), w = 1e12*der(y); end N; end Small;");
    checkValues("Small.M", "w", "1/2", "-40");
    checkValues("Small.M", "w", "4/5", "-40");
    checkValues("Small.N", "w", "1", "1");
  }

  @Test
  public void testSlopeOfFunctionArgument() {
    load("package Changing partial function Shape input Real u; output Real y; end Shape; "
        + "function par extends Shape; input Real a = 1; algorithm y := a*u*u; end par; "
        + "function mid input Shape f; input Real h; output Real y; protected Integer k = 0; "
        + "algorithm y := 0; while k < 3 loop y := y + (if k == 1 then 4 else 1)*f(k*h/2)*h/6; "
        + "k := k + 1; end while; end mid; model M Real h = 1 + time; "
        + "Real y = mid(function par(a = time), h), v = der(y); end M; end Changing;");
    // t*(1+t)^3/3
    checkValues("Changing.M", "y,v", "1", "8/3, 20/3");
  }

  @Test
  public void testInfiniteOutput() {
    load("package Poles record Pair Real a, b; end Pair; function f input Real u; output Real y; "
        + "output Real v; protected Integer k = 0; algorithm while k < u loop k := k + 1; "
        + "end while; y := u; v := 1/(u - 1); end f; "
        + "function g input Real u; output Pair p; protected Integer k = 0; algorithm "
        + "while k < u loop k := k + 1; end while; p.a := u; p.b := 1/(u - 1); end g; "
        + "model M Real y; Pair p = g(time); equation (y, ) = f(time); end M; end Poles;");
    checkValues("Poles.M", "y,p.a", "1", "1, 1");
    checkValues("Poles.M", "y,p.b", "2", "2, 1");
  }

  @Test
  public void testVariableWithoutValue() {
    load("package Missing function f input Real u; output Real y; protected Real a; algorithm "
        + "if u > 1 then a := 2*u; end if; y := a; end f; "
        + "model M Real y = f(time); end M; model N Real y = f(time + 2); end N; end Missing;");
    checkMessage("SystemModelSimulate(\"Missing.M\", 3)[\"y\", 1/2]",
        "a variable is used before it has a value");
    checkValues("Missing.N", "y", "1/2", "5");
  }

  /** The conditions where a variable is used need not be the ones where it gets its value. */
  @Test
  public void testVariableUnderOtherConditions() {
    load("package Implied function f input Real u; output Real y; protected Integer r; Real a, b; "
        + "algorithm r := if u < 1 then 1 elseif u < 2 then 2 else 3; "
        + "if r == 1 then a := u; elseif r == 2 then a := 10*u; b := 1; end if; "
        + "y := if r == 3 then 0 elseif r == 2 then a + b else a; "
        + "if r == 2 and b > 0 then y := y + b; end if; "
        + "if u >= 2 then y := 5; return; end if; y := y + a; end f; "
        + "model M Real y = f(time); end M; end Implied;");
    checkValues("Implied.M", "y", "1/2", "1");
    checkValues("Implied.M", "y", "3/2", "32");
    checkValues("Implied.M", "y", "5/2", "5");
  }

  @Test
  public void testRecordElementInOneBranch() {
    String statements = "if u > 1 then r.a := 1; r.b := 2; else r.b := 3; end if; ";
    load("package Branches record R Real a, b; end R; function f input Real u; output R r; "
        + "algorithm " + statements + "end f; function g input Real u; output R r; protected "
        + "Integer k = 0; algorithm while k < u loop k := k + 1; end while; " + statements
        + "end g; model M R r = f(time), s = g(time); end M; end Branches;");
    checkValues("Branches.M", "r.a,r.b,s.a,s.b", "1/2", "0, 3, 0, 3");
    checkValues("Branches.M", "r.a,r.b,s.a,s.b", "2", "1, 2, 1, 2");
  }

  /** A branch which ends the simulation with a message doesn't need values. */
  @Test
  public void testErrorInBranch() {
    load("package Errors function f input Real u; output Real y; algorithm if u < 1 then y := u; "
        + "elseif u < 5 then y := 10*u; else assert(false, 'too large'); end if; end f; "
        + "function g input Real u; output Real y; algorithm if u < 5 then y := 3*u; return; "
        + "end if; Modelica.Utilities.Streams.error('too large'); end g; "
        + "model M Real y = f(time), z = g(time); end M; end Errors;");
    checkValues("Errors.M", "y,z", "1/2", "1/2, 3/2");
    checkValues("Errors.M", "y,z", "2", "20, 6");
  }

  /** Two calculations of the same value differ by a rounding error. */
  @Test
  public void testComparisonWithRounding() {
    load("""
        function region
          input Real p, x;
          output Integer r;
        protected
          Real low = 0, high = p + 1, limit;
        algorithm
          while high - low > 1e-15*(1 + p) loop
            limit := (low + high)/2;
            if limit*limit > p then high := limit; else low := limit; end if;
          end while;
          r := if x < limit then 1 elseif x > limit then 3 else 2;
        end region;
        model Region
          Real p(start = 1, fixed = true), x = sqrt(p); Integer below, at, above;
        equation
          der(p) = 1; at = region(p, x*(1 + 5e-15));
          below = region(p, x*(1 - 1e-9)); above = region(p, x*(1 + 1e-9));
        end Region;
        """);
    checkValues("Region", "below,at,above", "1/2", "1, 2, 3");
    checkValues("Region", "below,at,above", "2", "1, 2, 3");
  }
}
