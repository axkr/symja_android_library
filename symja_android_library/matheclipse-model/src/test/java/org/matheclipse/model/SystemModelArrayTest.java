package org.matheclipse.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

/** Arrays, loops, functions, algorithms, records and components with conditions. */
public class SystemModelArrayTest extends ModelicaTestCase {

  // --------------------------------------------------------------------------------- arrays

  @Test
  public void testArrayInLoop() {
    load("model Chain parameter Integer n = 3; parameter Real k[n] = {1, 2, 4}; "
        + "Real x[n](each start = 1, each fixed = true); equation der(x[1]) = -k[1]*x[1]; "
        + "for i in 2:n loop der(x[i]) = k[i-1]*x[i-1] - k[i]*x[i]; end for; end Chain;");
    checkValues("Chain", "x[1],x[2]", "1", "Exp(-1), Exp(-1)");
    check("SystemModel(\"Chain\")[\"ParameterNames\"]", "{n,k}");
    check("SystemModel(\"Chain\")[\"ParameterValues\"]", "{n->3,k->{1,2,4}}");
    check("SystemModel(\"Chain\")[\"SystemVariables\"]", "{x}");
    check("SystemModel(\"Chain\")[\"SystemEquations\"]", "Missing(NotAvailable)");
    check("SystemModel(\"Chain\")[\"Balanced\"]", "Missing(NotAvailable)");
    checkValue("SystemModelSimulate(\"Chain\", 1, <|\"ParameterValues\"->{\"k[1]\"->0}|>)"
        + "[\"x[1]\", 1]", "1");
  }

  @Test
  public void testStructuralParameter() {
    load("model Sized parameter Integer n = 2; Real x[n]; Real s = sum(x); equation "
        + "x = {i*time for i in 1:n}; end Sized;");
    checkValues("Sized", "s", "2", "6");
    // the equations are made again for another size
    checkValue("SystemModelSimulate(\"Sized\", 2, <|\"ParameterValues\"->{\"n\"->4}|>)[\"s\", 2]",
        "20");
    // a simulation for several values has only one set of equations
    checkMessage("SystemModelParametricSimulate(\"Sized\", 2, {\"n\"})",
        "depend on the parameter n, which can only be changed in the model");
    load("model NoSize parameter Integer n; Real x[n]; equation x = ones(n); end NoSize;");
    checkError("the parameter n has no value", "NoSize");
    load("model Cycle parameter Integer n = m; parameter Integer m = n; Real x[n]; equation "
        + "x = ones(n); end Cycle;");
    checkError("depends on itself", "Cycle");
  }

  @Test
  public void testMatrices() {
    load("model Turn parameter Real a[2,2] = [0, 1; -1, 0]; "
        + "Real x[2](start = {1, 0}, each fixed = true); Real y, z[2]; equation der(x) = a*x; "
        + "y = x*x; z = transpose(a)*x + 2*x .^ 2; end Turn;");
    checkValues("Turn", "x[1],x[2],y,z[1],z[2]", "2",
        "Cos(2), -Sin(2), 1, Sin(2)+2*Cos(2)^2, Cos(2)+2*Sin(2)^2");
    load("model Mixed Real x[2] = {time, 2}; Real y[2] = x + {1, 2}*time - (x .+ 1); "
        + "Real z[2] = {1, 2} .* x .^ {2, 3}; end Mixed;");
    checkValues("Mixed", "y[1],y[2],z[1],z[2]", "2", "1, 3, 4, 16");
    load("model Scalar Real x[2] = {time, 2} + 1; end Scalar;");
    checkMessage("SystemModelSimulate(\"Scalar\", 1)", "size");
    load("model Parts2 Real a[2,3], r[3], c, d[2]; equation "
        + "a = {{i*j*time for j in 1:3} for i in 1:2}; r = a[2,:]; c = sum(a[:,end]); "
        + "d = a[1,{3,1}]; end Parts2;");
    checkValues("Parts2", "r[3],c,d[1],d[2]", "0.5", "3, 9/2, 3/2, 1/2");
    load("model Sizes parameter Real t[:] = {5, 6, 7}; parameter Integer m = size(t, 1); "
        + "Real y[m-1]; equation y = t[2:end] + fill(time, m-1); end Sizes;");
    checkValues("Sizes", "y[1],y[2]", "1", "7, 8");
  }

  @Test
  public void testWrongSizes() {
    load("model Short Real x[3]; equation x = {1, 2}; end Short;");
    checkError("not arrays of the same size", "Short");
    load("model Outside Real x[3]; equation for i in 1:3 loop x[i+1] = 1; end for; end Outside;");
    checkError("no element 4", "Outside");
    load("model Values parameter Real k[3] = {1, 2}; Real x = k[1]; end Values;");
    checkError("not the values of k", "Values");
    load("model Huge Real x[1000000]; equation x = ones(1000000); end Huge;");
    checkError("too large", "Huge");
  }

  @Test
  public void testArraysOfComponents() {
    load("model Ladder import B = Modelica.Electrical.Analog.Basic; parameter Integer n = 3; "
        + "B.Resistor r[n](R = {1, 2, 3}); "
        + "B.Capacitor c[n](each C = 1, each v(start = 0, fixed = true)); "
        + "Modelica.Electrical.Analog.Sources.ConstantVoltage s(V = 1); B.Ground g; "
        + "equation connect(s.p, r[1].p); connect(s.n, g.p); "
        + "for i in 1:n-1 loop connect(r[i].n, r[i+1].p); end for; "
        + "for i in 1:n loop connect(r[i].n, c[i].p); connect(c[i].n, g.p); end for; end Ladder;");
    evaluator.eval("m = {{-3/2, 1/2, 0}, {1/2, -5/6, 1/3}, {0, 1/3, -1/3}}");
    evaluator.eval("v = {1, 1, 1}-MatrixExp(3.0*m).{1, 1, 1}");
    checkValues("Ladder", "c[1].v,c[2].v,c[3].v", "3", "v[[1]], v[[2]], v[[3]]");
    load("model Grid Modelica.Blocks.Math.Gain g[2,3](k = [1, 2, 3; 4, 5, 6]); equation "
        + "for i in 1:2, j in 1:3 loop g[i,j].u = i*time + j; end for; end Grid;");
    checkValues("Grid", "g[2,3].y,g[1,2].y", "1", "30, 6");
  }

  @Test
  public void testArraysInConnectors() {
    load("connector Bus Real v[2]; flow Real i[2]; end Bus;");
    load("model Load Bus b; parameter Real g = 1; equation "
        + "for k in 1:2 loop b.i[k] = g*k*b.v[k]; end for; end Load;");
    load("model Source Bus b; equation b.v = {1, time}; end Source;");
    load("model Net Source s; Load l[2](g = {1, 2}); equation "
        + "for i in 1:2 loop connect(s.b, l[i].b); end for; end Net;");
    checkValues("Net", "s.b.i[1],s.b.i[2],l[2].b.i[2]", "0.5", "-3, -3, 2");
    // two arrays are connected element by element
    load("model Pairs Source s[2]; Load l[2]; equation connect(s.b, l.b); end Pairs;");
    checkValues("Pairs", "s[2].b.i[2],l[1].b.i[1]", "0.5", "-1, 1");
    load("model Differ Source s[2]; Load l[3]; equation connect(s.b, l.b); end Differ;");
    checkError("different sizes", "Differ");
  }

  @Test
  public void testChangedArray() {
    load("model Decays parameter Real k[2] = {1, 2}; Real x[2](each start = 1, each fixed = true); "
        + "equation der(x) = -k .* x; end Decays;");
    check("SetSystemModel(\"Decays\", {\"k\"->{3, 4}, \"x\"->5})", "SystemModel(Decays)");
    check("SystemModel(\"Decays\")[\"ModelicaString\"]", """
        model Decays
          parameter Real k[2] = {3, 4};
          Real x[2](each start = 5, each fixed = true);
        equation
          der(x) = -k .* x;
        end Decays;
        """);
    checkValues("Decays", "x[1],x[2]", "1", "5*Exp(-3), 5*Exp(-4)");
    checkValue("SystemModelSimulateSensitivity(\"Decays\", 1, {\"k[2]\"})"
        + "[{{\"x[2]\", \"k[2]\"}}, 1]", "-5*Exp(-4)");
  }

  // ----------------------------------------------------------------- functions and algorithms

  @Test
  public void testFunctions() {
    load("function horner input Real x; input Real a[:]; output Real y; algorithm y := 0; "
        + "for i in size(a, 1):-1:1 loop y := y*x + a[i]; end for; end horner;");
    load("function limited input Real x; input Real top = 1; output Real y; algorithm "
        + "if x > top then y := top; elseif x < -top then y := -top; else y := x; end if; "
        + "end limited;");
    load("function polar input Real x; input Real y; output Real r; output Real phi; algorithm "
        + "r := sqrt(x^2 + y^2); phi := atan2(y, x); end polar;");
    load("function root input Real a; output Real r; protected Real old; algorithm r := a; "
        + "old := 0; while abs(r - old) > 1e-12 loop old := r; r := (r + a/r)/2; end while; "
        + "end root;");
    load("model Calls Real p, a, b, r, phi, q; Real w = root(2); equation "
        + "p = horner(time, {1, 2, 3}); a = limited(3*time); b = limited(x = 3*time, top = 2); "
        + "(r, phi) = polar(time, 1); (, q) = polar(1, time); end Calls;");
    checkValues("Calls", "p,a,b,w,r,phi,q", "0.5",
        "11/4, 1, 3/2, Sqrt(2), Sqrt(5)/2, ArcTan(1/2, 1), ArcTan(1, 1/2)");
  }

  @Test
  public void testFunctionOfArray() {
    load("function square input Real x; output Real y; algorithm y := x^2; end square;");
    load("function rows input Real a[:,:]; input Real b[size(a,1)]; "
        + "output Real y[size(a,1),size(a,2)]; protected Integer n = size(a, 2); algorithm "
        + "for i in 1:size(a, 1), j in 1:n loop y[i,j] := a[i,j]*b[i]; end for; end rows;");
    // a function of a single value is applied to each element
    load("model Fields Real v[3], m[2,2]; Real s = sum(square(v)); equation "
        + "v = square({1, 2, 3}*time); m = rows([1, 2; 3, 4], {time, 2}); end Fields;");
    checkValues("Fields", "v[3],s,m[1,2],m[2,1]", "0.5", "9/4, 49/8, 1, 6");
  }

  @Test
  public void testRecursiveFunction() {
    load("function fact input Integer n; output Integer y; algorithm "
        + "if n <= 1 then y := 1; else y := n*fact(n - 1); end if; end fact;");
    load("model Known Real x = fact(5)*time; end Known;");
    checkValues("Known", "x", "2", "240");
    load("model Unknown Real x = fact(integer(time)); end Unknown;");
    checkError("nested too deeply", "Unknown");
  }

  @Test
  public void testWrongFunctions() {
    load("function part input Real x; output Real y; algorithm if x > 1 then y := 1; end if; "
        + "end part;");
    load("model NoValue Real x = part(time); end NoValue;");
    checkError("before it has a value", "NoValue");
    load("model TooMany Real x = part(time, 2); end TooMany;");
    checkError("has only 1 arguments", "TooMany");
    load("model Named Real x = part(z = time); end Named;");
    checkError("part", "Named");
    load("function halve input Real x; output Real y; algorithm y := x; "
        + "while y > 1 loop y := y/2; end while; end halve;");
    // the number of the steps is only known for a number
    load("model Steps Real x = halve(time); end Steps;");
    checkValues("Steps", "x", "5/2", "5/8");
    load("function endless input Real x; output Real y; algorithm y := x; "
        + "while true loop y := y; end while; end endless;");
    load("model Endless Real x = endless(time); end Endless;");
    checkError("more than", "Endless");
  }

  /** The order of the arguments doesn't depend on their types. */
  @Test
  public void testOrderOfArguments() {
    load("type Length = Real(unit = 'm');");
    load("record Point Length x; parameter Real f = 2; Real y; end Point;");
    load("function area input Length a; input Real b; input Point p; input Real c; "
        + "output Real y; algorithm y := a + 10*b + 100*p.x + 1000*p.y + 10000*c; end area;");
    load("model Order Real y = area(1, 2, Point(3, 5, 4), time); end Order;");
    checkValues("Order", "y", "1", "14321");
  }

  @Test
  public void testAlgorithm() {
    load("model Steps3 Real x(start = 1, fixed = true), y, z; Real v[3]; equation der(x) = -x; "
        + "algorithm y := 2*x; z := y + 1; y := y*z; "
        + "for i in 1:3 loop v[i] := i*y; end for; end Steps3;");
    checkValues("Steps3", "y,z,v[3]", "1",
        "2*Exp(-1)*(2*Exp(-1)+1), 2*Exp(-1)+1, 6*Exp(-1)*(2*Exp(-1)+1)");
    load("model Begin Real x, y; initial algorithm x := 3; y := x + 1; "
        + "equation der(x) = -x; der(y) = 0; end Begin;");
    checkValues("Begin", "x,y", "1", "3*Exp(-1), 4");
  }

  @Test
  public void testWhenStatement() {
    load("model Switched Real x(start = 1, fixed = true); Integer k(start = 0, fixed = true); "
        + "Boolean up(start = false, fixed = true); equation der(x) = if up then 1 else -1; "
        + "algorithm when x < 0.5 then up := true; k := k + 1; k := 2*k; "
        + "elsewhen x > 0.9 and up then up := false; k := pre(k) + 10; end when; end Switched;");
    checkValues("Switched", "x,k", "0.75", "0.75, 2");
    checkValues("Switched", "x,k", "1.2", "0.6, 12");
  }

  @Test
  public void testInitialEquationsInLoop() {
    load("model Starts Real x[3]; parameter Real a = 2; initial equation "
        + "for i in 1:3 loop x[i] = i*a; end for; equation der(x) = -x; end Starts;");
    checkValues("Starts", "x[1],x[3]", "1", "2*Exp(-1), 6*Exp(-1)");
  }

  // ---------------------------------------------------------- records, conditions and bindings

  @Test
  public void testRecords() {
    load("record Pair Real x; Real y; end Pair;");
    load("model Records parameter Pair p(x = 3, y = 4); parameter Pair q = Pair(5, y = 6); "
        + "Pair u, v; Real s; equation u.x = time; u.y = p.x*time; v = u; "
        + "s = v.x + v.y + p.y + q.x*q.y; end Records;");
    checkValues("Records", "s,v.y", "0.5", "36, 3/2");
    load("model Few parameter Pair p = Pair(1); Real x = p.x; end Few;");
    checkError("the argument y of Pair has no value", "Few");
  }

  @Test
  public void testRecordsInFunctions() {
    load("record Cx Real re; Real im; end Cx;");
    load("function mul input Cx a; input Cx b; output Cx c; algorithm "
        + "c.re := a.re*b.re - a.im*b.im; c.im := a.re*b.im + a.im*b.re; end mul;");
    load("function norm input Cx a[:]; output Real s; algorithm s := 0; "
        + "for i in 1:size(a, 1) loop s := s + a[i].re^2 + a[i].im^2; end for; end norm;");
    load("model Products Cx z = mul(Cx(time, 1), Cx(2, time)); "
        + "Real n = norm({z, Cx(1, 1)}); end Products;");
    checkValues("Products", "z.re,z.im,n", "0.5", "1/2, 9/4, 1/4+81/16+2");
  }

  @Test
  public void testConditionalComponent() {
    load("model Choice parameter Boolean b = false; "
        + "Modelica.Blocks.Sources.Constant two(k = 2) if b; "
        + "Modelica.Blocks.Sources.Constant three(k = 3) if not b; "
        + "Modelica.Blocks.Math.Gain g(k = 10); "
        + "equation connect(two.y, g.u); connect(three.y, g.u); end Choice;");
    checkValues("Choice", "g.y", "1", "30");
    checkValue("SystemModelSimulate(\"Choice\", 1, <|\"ParameterValues\"->{\"b\"->True}|>)"
        + "[\"g.y\", 1]", "20");
  }

  @Test
  public void testIfEquationWithParameter() {
    load("model Kinds parameter Integer kind = 1; Real x, y; equation "
        + "if kind == 1 then x = 1; y = 2; elseif kind == 2 then x + y = 5; x = 1; "
        + "else x = 0; y = 0; assert(kind == 3, 'no such kind'); end if; end Kinds;");
    checkValues("Kinds", "x,y", "1", "1, 2");
    evaluator.eval("SetSystemModel(\"Kinds\", {\"kind\"->2})");
    checkValues("Kinds", "x,y", "1", "1, 4");
    evaluator.eval("SetSystemModel(\"Kinds\", {\"kind\"->4})");
    checkError("this assertion is violated", "Kinds");
  }

  @Test
  public void testInnerAndOuter() {
    load("model World parameter Real g = 10; Real w = 2*time; end World;");
    load("model Fall outer World world; Real v(start = 0, fixed = true); equation "
        + "der(v) = -world.g*world.w; end Fall;");
    load("model Scene Fall b[2](v(start = {1, 2})); inner World world(g = 3); end Scene;");
    checkValues("Scene", "b[1].v,b[2].v", "1", "-2, -1");
    checkError("no model around it has an inner element", "Fall");
    // the currents of all models flow into the common node
    load("connector Node Real u; flow Real j; end Node;");
    load("model Leak Node p; equation p.j = 2*p.u; end Leak;");
    load("model Feed Node p; equation p.j = -6; end Feed;");
    load("model Box outer Node node; Leak c; equation connect(c.p, node); end Box;");
    load("model Common inner Node node; Box b[2]; Feed f; equation connect(f.p, node); "
        + "end Common;");
    checkValues("Common", "node.u,b[1].c.p.j", "1", "3/2, 3");
  }

  @Test
  public void testBoundInputs() {
    load("model Bound Modelica.Blocks.Math.Gain g(k = 2, u = time^2); "
        + "Modelica.Blocks.Math.Gain h[2](k = {3, 4}, u = {g.y, 1}); end Bound;");
    checkValues("Bound", "g.y,h[1].y,h[2].y", "0.5", "1/2, 3/2, 4");
  }

  // ------------------------------------------------------------------------------- packages

  @Test
  public void testMovedPackage() {
    load("package Lib constant Real c[3] = {1, 2, 3}; constant Real f0 = c[2]*2; "
        + "function base input Real x; output Real y; algorithm y := x + f0; end base; "
        + "function twice input Real x; output Real y; algorithm y := 2*base(x); end twice; "
        + "model M Real x = twice(time) + c[3]; end M; end Lib;");
    checkValues("Lib.M", "x", "1", "13");
    check("SetSystemModel(\"Lib\", {\"ModelName\"->\"Lab\"})", "SystemModel(Lab)");
    checkValues("Lab.M", "x", "1", "13");
  }

  /** The written source code has the same loops and statements. */
  @Test
  public void testWrittenSourceCode() {
    String source = """
        function f
          input Real x[:];
          output Real y;
          output Integer k = 0;
        protected
          Real z;
        algorithm
          y := 0;
          for i in 1:size(x, 1), j in 1:2 loop
            z := x[i]*j;
            if z > 1 then
              y := y+z;
            elseif z < 0 then
              break;
            else
              k := k+1;
            end if;
          end for;
          while y > 10 loop
            y := y/2;
          end while;
          (y, ) := g(y);
          return;
        end f;
        """;
    SystemModel function = ModelicaParser.parseModels(source).get(0);
    assertTrue(function.isParsed());
    String written = new SystemModel.Parts(function).build().toModelica();
    assertEquals(source.replaceAll("\\s", ""), written.replaceAll("\\s", ""));
  }

  /** The branches of an <code>if</code> statement are joined if its condition may change. */
  @Test
  public void testVariedParameterInAnIfStatement() {
    load("""
        package Vai
          function sg
            input Real x;
            input Real k;
            output Real y;
          algorithm
            if k > 0 then
              y := x;
            else
              y := -x;
            end if;
          end sg;
          model F
            parameter Real k = 1;
            Real x(start = 0, fixed = true);
          equation
            der(x) = sg(k^2, k);
          end F;
          model A
            parameter Real k = 1;
            Real y;
            Real x(start = 0, fixed = true);
          equation
            der(x) = y;
          algorithm
            if k > 0 then
              y := k;
            else
              y := -3*k;
            end if;
          end A;
        end Vai;
        """);
    checkParametric("Vai.F", "x", "2", "1", "4");
    checkParametric("Vai.F", "x", "-2", "1", "-4");
    checkParametric("Vai.A", "x", "2", "1", "2");
    checkParametric("Vai.A", "x", "-2", "1", "6");
    checkValue("SystemModelSimulateSensitivity(\"Vai.F\", 1, {\"k\"})[{{\"x\", \"k\"}}, 1]", "2");
  }
}
