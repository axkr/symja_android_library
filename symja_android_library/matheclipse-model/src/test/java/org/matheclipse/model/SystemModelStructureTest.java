package org.matheclipse.model;

import org.junit.jupiter.api.Test;

/** The scopes of names, branches with unknown conditions, and the sizes of arrays and records. */
public class SystemModelStructureTest extends ModelicaTestCase {

  // ------------------------------------------------------------------------------ functions

  @Test
  public void testInheritedFunction() {
    // the constants are the ones around the function which has the algorithm
    load("package Near constant Real c = 3; constant Integer n = 2; "
        + "function scaled input Real x; input Real top = 10*c; output Real y; "
        + "protected Real v[n] = fill(c, n); algorithm y := c*x + top + v[n]; end scaled; end Near;");
    load("package Far constant Real c = 100; constant Integer n = 7; function short = Near.scaled; "
        + "function long extends Near.scaled(top = c); end long; "
        + "model M Real a = short(time); Real b = long(time); Real d = short(time, 1); end M; "
        + "end Far;");
    checkValues("Far.M", "a,b,d", "2", "39, 109, 10");
    load("function plain = Near.scaled; model Outside Real a = plain(time); end Outside;");
    checkValues("Outside", "a", "2", "39");
  }

  @Test
  public void testCopiedNames() {
    load("package Old constant Real k = 5; constant Integer i = 4; "
        + "function f input Real x; input Real k = 1; output Real y; algorithm y := k*x; end f; "
        + "model A Real y = f(time, k = 2) + k; Real z = sum(i*time for i in 1:3); "
        + "Real w = i*max({i, 2} for i in 1:i); end A; end Old;");
    checkValues("Old.A", "y,z,w", "1", "7, 6, 16");
    evaluator.eval("SetSystemModel(\"Old.A\", {\"ModelName\" -> \"Moved\"})");
    check("SystemModel(\"Moved\")[\"ModelicaString\"]", """
        model Moved
          Real y = Old.f(time, k = 2) + Old.k;
          Real z = sum(i*time for i in 1:3);
          Real w = Old.i*max({i, 2} for i in 1:Old.i);
        end Moved;
        """);
    checkValues("Moved", "y,z,w", "1", "7, 6, 16");
  }

  @Test
  public void testGrowingExpression() {
    load("function largest input Real v[:]; output Real m; algorithm m := v[1]; "
        + "for i in 2:size(v, 1) loop if v[i] > m then m := v[i]; end if; end for; end largest;");
    load("model Few Real v[4] = {sin(i*time) for i in 1:4}; Real m = largest(v); end Few;");
    checkValues("Few", "m", "1", "Sin(2)");
    load("model Many Real v[40] = {sin(i*time) for i in 1:40}; Real m = largest(v); end Many;");
    // the function is computed for the numbers
    checkValues("Many", "m", "1", "Max(Table(Sin(i), {i, 40}))");
  }

  @Test
  public void testAssertInBranch() {
    load("function positive input Real x; output Real y; algorithm "
        + "assert(x > 0, 'not positive'); y := sqrt(x); end positive;");
    load("function guarded input Real x; output Real y; algorithm if x > -1 then y := 2*x; "
        + "else assert(false, 'negative'); y := positive(-1); end if; end guarded;");
    load("model Guarded Real y = guarded(time); "
        + "Real z = if time > 5 then positive(-2) else 1; end Guarded;");
    checkValues("Guarded", "y,z", "2", "4, 1");
    // the value of a parameter doesn't belong to the branch in which it is read first
    load("model Always parameter Real p[1] = {positive(-1)}; "
        + "Real z = if time > 5 then p[1] else 1; end Always;");
    checkError("this assertion is violated", "Always");
    load("model Reached Real y = positive(-3); end Reached;");
    checkError("this assertion is violated", "Reached");
  }

  @Test
  public void testFailedCalls() {
    load("function outer1 input Real x; output Real y; external 'C' y = outer1(x); end outer1;");
    load("function twice input Real x; output Real y; algorithm y := 2*x; end twice;");
    load("model Limited Real x(max = outer1(1)) = time; end Limited;");
    load("model Wrapped Limited c(x(max = outer1(1))); end Wrapped;");
    load("model Sixty Wrapped m[60]; Real y = twice(time); end Sixty;");
    checkValues("Sixty", "y", "2", "4");
  }

  // ----------------------------------------------------------------------------- algorithms

  @Test
  public void testLastValueInAlgorithm() {
    load("model Keeps Integer i(start = 7); Boolean b(start = true); Integer k; Real y; algorithm "
        + "if time > 1 and time < 2 then i := 1; elseif time > 2.5 then i := 3; end if; "
        + "if time > 0.5 then b := false; end if; if time >= 0 then k := 4; end if; "
        + "equation y = i*time; end Keeps;");
    checkValues("Keeps", "i,k,b,y", "0.4", "7, 4, True, 2.8");
    checkValues("Keeps", "i,b,y", "1.5", "1, False, 1.5");
    checkValues("Keeps", "i", "2.2", "1");
    checkValues("Keeps", "i", "2.9", "3");
    // the statements may use the last value
    load("model Uses Integer i(start = 7), j; Real y; Boolean up(start = true); algorithm "
        + "y := i*time; if time > 1 and i > 5 then i := 1; end if; y := y + i; "
        + "if i < 5 then j := 2; end if; "
        + "up := if sin(3*time) > 0.5 then true elseif sin(3*time) < -0.5 then false else up; "
        + "end Uses;");
    checkValues("Uses", "i,j,y,up", "0.5", "7, 0, 10.5, True");
    checkValues("Uses", "i,j,y,up", "1.1", "1, 2, 2.1, True");
    checkValues("Uses", "up", "2", "False");
    checkValues("Uses", "up", "2.5", "True");
    checkValues("Uses", "up", "1.3", "False");
    load("model Counts Integer i; algorithm i := i + 1; end Counts;");
    checkError("may keep the last value of i", "Counts");
    load("model Chained Integer i, j; algorithm if time > 1 then i := 1; end if; "
        + "if i > 0 then j := 2; end if; end Chained;");
    checkValues("Chained", "i,j", "0.5", "0, 0");
    checkValues("Chained", "i,j", "1.5", "1, 2");
    load("model Follows Integer i; algorithm if time > 1 then i := integer(time); end if; "
        + "end Follows;");
    checkError("may keep the last value of i, so its other values have to be constant", "Follows");
  }

  @Test
  public void testAlgorithmWithEmptyArray() {
    load("model Empty parameter Integer n = 0; Real x[n]; Integer k[n]; Real s; algorithm "
        + "for i in 1:n loop x[i] := i*time; k[i] := i; end for; equation s = time + sum(x); "
        + "end Empty;");
    checkValues("Empty", "s", "1", "1");
    checkValue("SystemModelSimulate(\"Empty\", 1, <|\"ParameterValues\"->{\"n\"->2}|>)[\"s\", 1]",
        "4");
  }

  // ---------------------------------------------------------------------------- if equations

  @Test
  public void testSeveralResultsInBranch() {
    load("function pair input Real x; output Real a; output Real b; algorithm a := x; b := x^2; "
        + "end pair;");
    load("model Choice Real a, b, c; equation if time > 1 then (a, b) = pair(time); c = 1; "
        + "elseif time > 0.5 then c = 3; (a, b) = pair(5*time); "
        + "else (a, b) = pair(-time); c = 2; end if; end Choice;");
    checkValues("Choice", "a,b,c", "2", "2, 4, 1");
    checkValues("Choice", "a,b,c", "0.8", "4, 16, 3");
    checkValues("Choice", "a,b,c", "0.4", "-0.4, 0.16, 2");
    check("SystemModel(\"Choice\")[\"Balanced\"]", "Missing(NotAvailable)");
  }

  @Test
  public void testDifferentSidesInBranches() {
    load("model Sides Real v[2]; Real w; equation if time > 1 then v = {1, 2}; w = 3; "
        + "else {time, 0} = v; 2*w = time; end if; end Sides;");
    checkValues("Sides", "v[1],v[2],w", "2", "1, 2, 3");
    checkValues("Sides", "v[1],v[2],w", "0.5", "0.5, 0, 0.25");
    // the property gives the equations of numbers
    load("model Numbers Real x; equation if time > 1 then x = 2; else 0 = x - time; end if; "
        + "end Numbers;");
    check("SystemModel(\"Numbers\")[\"Balanced\"]", "True");
    check("SystemModel(\"Numbers\")[\"SystemEquations\"]",
        "{0==If(t>1,x(t)-2,0-(x(t)-t))}");
    checkValues("Numbers", "x", "0.5", "0.5");
    // a parameter in the condition can still be changed
    load("model Switched parameter Boolean on = true; Real x; equation "
        + "if on then x = 1; else time = x; end if; end Switched;");
    checkValue("SystemModelSimulate(\"Switched\", 1, <|\"ParameterValues\"->{\"on\"->False}|>)"
        + "[\"x\", 0.5]", "0.5");
  }

  @Test
  public void testLoopInBranch() {
    load("model Loops Real x[3]; equation if time > 1 then for i in 1:3 loop x[i] = i; end for; "
        + "else x = zeros(3); end if; end Loops;");
    checkValues("Loops", "x[1],x[3]", "2", "1, 3");
    checkValues("Loops", "x[1],x[3]", "0.5", "0, 0");
    load("model Fewer Real x; equation if time > 1 then x = 1; end if; end Fewer;");
    checkError("have different numbers of equations, so its condition can't change: time > 1",
        "Fewer");
  }

  @Test
  public void testAssertInIfEquation() {
    load("model Checked Real x = time; parameter Boolean check = true; equation "
        + "if x > 2 then assert(x < 1, 'large'); elseif x > 1 then assert(false, 'never'); end if; "
        + "end Checked;");
    checkValues("Checked", "x", "2.5", "2.5");
    load("model Refused parameter Boolean check = true; Real x = time; equation "
        + "if check then assert(1 > 2, 'wrong'); end if; end Refused;");
    checkError("this assertion is violated", "Refused");
  }

  // ------------------------------------------------------------------------- arrays, records

  @Test
  public void testDivisionByArray() {
    load("model Quotient Real a[2] = {1, 2}*time; Real b[2] = {3, 4}; Real c = a/b; "
        + "end Quotient;");
    checkError("only ./ divides by an array", "Quotient");
    load("model Quotients Real a[2] = {1, 2}*time; Real b[2] = {3, 4}; Real c[2] = a ./ b; "
        + "Real d[2] = a/4; end Quotients;");
    checkValues("Quotients", "c[1],c[2],d[2]", "2", "2/3, 1, 1");
  }

  @Test
  public void testSizeOfComponentArray() {
    load("model Amp parameter Real k = 1; parameter Real o[2] = {0, 0}; Real y = k*time + o[2]; "
        + "end Amp;");
    load("model TooMany Amp g[3](k = {1, 2, 3, 4}); end TooMany;");
    checkError("not the values of g.k for an array of 3 components: {1,2,3,4}", "TooMany");
    load("model TooFew Amp g[3](k = {1, 2}); end TooFew;");
    checkError("not the values of g.k", "TooFew");
    load("model Right Amp g[2, 2](k = [1, 2; 3, 4], each o = {5, 6}); "
        + "Amp h[2](o = {{1, 2}, {3, 4}}); end Right;");
    checkValues("Right", "g[2,1].y,h[2].y", "2", "12, 6");
    // the size of the array may follow from the values
    load("model Open Amp g[:](k = {1, 2, 3}); Real s = sum(g.y); end Open;");
    checkValues("Open", "s", "2", "12");
    load("model Unknown Amp g[:]; end Unknown;");
    checkError("the size of the array g isn't known", "Unknown");
    load("record Item Real a; Real b = 2; end Item;");
    load("model Items parameter Item d[:] = {Item(1), Item(3, 4)}; "
        + "Real y = sum(d[i].a*d[i].b for i in 1:size(d, 1))*time; end Items;");
    checkValues("Items", "y", "2", "28");
  }

  @Test
  public void testRecordOfParameters() {
    load("record Setup parameter Real x0 = 2; parameter Integer n = 2; end Setup;");
    load("model Start parameter Setup r(x0 = 3); Real x(start = r.x0, fixed = true); Real v[r.n]; "
        + "parameter Real p[r.n] = ones(r.n); equation der(x) = -x; v = p*time; end Start;");
    checkValues("Start", "x,v[2]", "1", "3*Exp(-1), 1");
    checkValue("SystemModelSimulate(\"Start\", 1, <|\"ParameterValues\"->{\"r.x0\"->5}|>)[\"x\", 0]",
        "5");
  }

  @Test
  public void testEquationOfRecords() {
    load("record Mixed constant Real c = 2; parameter Real p = 1; Real x; Real v[2]; end Mixed;");
    load("model Equal Mixed a; Mixed b(p = 7); equation a.x = time; a.v = {1, time}; a = b; "
        + "end Equal;");
    checkValues("Equal", "b.x,b.v[2]", "2", "2, 2");
    load("model EqualArrays Mixed a[2]; Mixed b[2]; equation "
        + "for i in 1:2 loop a[i].x = i*time; a[i].v = {i, 0}; end for; b = a; end EqualArrays;");
    checkValues("EqualArrays", "b[2].x,b[2].v[1]", "2", "4, 2");
    load("model Differs Mixed a; equation a = Mixed(c = 3, x = time, v = {1, 2}); end Differs;");
    checkError("different constants in a and", "Differs");
  }

  @Test
  public void testSizeWithoutRows() {
    load("model Rows parameter Integer m = 0; parameter Real e[m, 3]; "
        + "parameter Integer q = size(e, 2); parameter Integer d = ndims(e); Real x[size(e, 2)]; "
        + "Real y = q + 10*d + 100*size(e, 1) + sum(size(e)); equation x = fill(time, q); "
        + "end Rows;");
    checkValues("Rows", "x[3],y", "2", "2, 26");
    load("function columns input Integer n; output Integer c; protected Real a[n, 4]; algorithm "
        + "c := size(a, 2); end columns;");
    load("model Local Real y = columns(0)*time; end Local;");
    checkValues("Local", "y", "2", "8");
    load("function last input Real a[:, :]; output Integer c; algorithm c := size(a, 2); end last;");
    load("model Lost parameter Real e[0, 3]; Real y = last(e)*time; end Lost;");
    checkError("the dimension 2 of an array without elements isn't known", "Lost");
  }

  @Test
  public void testValuesOfWholeArray() {
    load("model Whole parameter Real p[2] = {1, 2}; parameter Real q = sum(p); parameter Real r = 1; "
        + "Real x[2](start = p, each fixed = true); equation der(x) = -r*x; end Whole;");
    String simulate = "SystemModelSimulate(\"Whole\", 1, <|";
    checkValue(simulate + "\"ParameterValues\"->{\"p\"->{3, 4}}|>)[\"x[2]\", 0]", "4");
    checkValue(simulate + "\"ParameterValues\"->{p->{3, 4}}|>)[\"q\"]", "7");
    checkValue(simulate + "\"InitialValues\"->{\"x\"->{5, 6}}|>)[\"x[2]\", 1]", "6*Exp(-1)");
    // a list of arrays gives a list of simulations, as a list of numbers does for a number
    check(simulate + "\"ParameterValues\"->{\"p\"->{{3, 4}, {5, 6}, {7, 8}}}|>)//Length", "3");
    checkValue("(" + simulate + "\"ParameterValues\"->{\"p\"->{3, 4}, \"r\"->{0, 1}}|>)[[2]])"
        + "[\"x[1]\", 1]", "3*Exp(-1)");
    checkMessage(simulate + "\"ParameterValues\"->{\"p\"->{3, 4, 5}}|>)", "not the values of p");
    checkMessage(simulate + "\"ParameterValues\"->{\"s\"->{3, 4}}|>)", "has no parameter s");
    checkValue("SystemModelSimulateSensitivity(\"Whole\", 1, {\"r\"}, "
        + "<|\"ParameterValues\"->{\"p\"->{3, 4}}|>)[{{\"x[2]\", \"r\"}}, 1]", "-4*Exp(-1)");
    // the number of the values may be another one
    load("model Variable parameter Real c[:] = {1, 2}; Real y = sum(c)*time; Real n = size(c, 1); "
        + "end Variable;");
    checkValue("SystemModelSimulate(\"Variable\", 1, <|\"ParameterValues\"->{\"c\"->{1, 2, 3}}|>)"
        + "[\"y\", 1]", "6");
  }

  // ------------------------------------------------------------------------- inner and outer

  @Test
  public void testInnerInDerivedModel() {
    load("model Air parameter Real g = 2; end Air;");
    load("model Body1 outer Air air; Real x = air.g*time; end Body1;");
    load("partial model Scene parameter Real s = 3; Body1 p; end Scene;");
    load("model Moon extends Scene(s = 4); inner Air air(g = 5*s); end Moon;");
    checkValues("Moon", "p.x", "1", "20");
    load("model Outer1 Moon m[2]; inner Air air(g = 1); Body1 q; end Outer1;");
    checkValues("Outer1", "m[2].p.x,q.x", "1", "20, 1");
    load("model Wrong extends Scene(z = 4); inner Air air; end Wrong;");
    checkError("the model Scene has no parameter z", "Wrong");
  }

  // ----------------------------------------------------------------------------- properties

  @Test
  public void testPropertiesWithLoops() {
    load("model States parameter Integer n = 2; Real x[n](start = {1, 2}, each fixed = true); "
        + "Real y; Real z; equation for i in 1:n loop der(x[i]) = -x[i]; end for; y = time; "
        + "z + der(z) = 0; end States;");
    check("SystemModel(\"States\")[\"StateVariables\"]", "{x,z}");
    check("SystemModel(\"States\")[\"AlgebraicVariables\"]", "{y}");
    check("SystemModel(\"States\")[\"InitialEquations\"]", "{x(0)=={1,2}}");
    check("SystemModel(\"States\")[\"Connections\"]", "{}");
    load("model Pin1 Modelica.Electrical.Analog.Basic.Resistor e[2](each R = 1), f[2](each R = 1); "
        + "equation for i in 1:2 loop connect(e[i].p, f[i].p); end for; end Pin1;");
    check("SystemModel(\"Pin1\")[\"Connections\"]", "Missing(NotAvailable)");
    load("model Begins Real x[2]; initial equation for i in 1:2 loop x[i] = i; end for; equation "
        + "der(x) = -x; end Begins;");
    check("SystemModel(\"Begins\")[\"InitialEquations\"]", "Missing(NotAvailable)");
    check("SystemModel(\"Begins\")[\"StateVariables\"]", "{x}");
    load("model Partly Real x[2](each start = 1, fixed = {true, false}); equation der(x) = -x; "
        + "end Partly;");
    check("SystemModel(\"Partly\")[\"InitialEquations\"]", "Missing(NotAvailable)");
  }

  @Test
  public void testListInNewModel() {
    checkMessage("CreateSystemModel(\"List1\", {x(t) == {1, 2}, y'(t) == 1}, t)",
        "no Modelica form of: {1,2}");
    checkMessage("CreateSystemModel(\"List2\", {y'(t) == a}, t, "
        + "<|\"ParameterValues\" -> {a -> {1, 2}}|>)", "no Modelica form of: {1,2}");
    load("model Lists parameter Real a = 1; parameter Real b[2] = {1, 2}; Real x(start = 0); "
        + "equation der(x) = a*b[1]; end Lists;");
    checkMessage("SetSystemModel(\"Lists\", {\"a\" -> {1, 2}})", "not an array: a");
    checkMessage("SetSystemModel(\"Lists\", {\"x\" -> {1, 2}})", "not an array: x");
    check("SetSystemModel(\"Lists\", {\"b\" -> {3, 4}})", "SystemModel(Lists)");
    checkValues("Lists", "x", "2", "6");
  }

  // -------------------------------------------------------------- records and truth values

  /** A record in the model doesn't change the equation of a parameter. */
  @Test
  public void testParameterBesideRecord() {
    load("record Speed Real v; parameter Real p = 1; end Speed;");
    load("model Beside Speed r(v = time); parameter Real p = 3; Real x = p; Real y; equation "
        + "der(y) = 0; initial equation y = p + 1; end Beside;");
    checkValues("Beside", "x,y", "1", "3, 4");
    load("model Start1 Speed r(v = time); parameter Real h = 4; Real y; equation der(y) = 0; "
        + "initial equation y = h; end Start1;");
    checkValues("Start1", "y", "1", "4");
    // a variable of one record gets the value of a parameter of the other one
    load("model Copied parameter Speed q[2](v = {5, 6}); Speed s[2]; equation s = q; "
        + "end Copied;");
    checkValues("Copied", "s[1].v,s[2].v", "1", "5, 6");
  }

  @Test
  public void testComparisonWithOneHalf() {
    load("function above input Real u; output Boolean y; algorithm y := u > 1/2; end above;");
    load("model Half Real x(start = 0, fixed = true); Boolean a, b, c; Integer k; equation "
        + "der(x) = 1; c = above(x); k = if c == (x > 1/2) then 1 else 2; algorithm "
        + "a := x > 1/2; b := 2*x > 1; end Half;");
    checkValues("Half", "a,b,c,k", "0.2", "False, False, False, 1");
    checkValues("Half", "a,b,c,k", "1.5", "True, True, True, 1");
  }

  // ------------------------------------------------------------- variables of an algorithm

  /** A branch which is active at the start wins over a fixed start value. */
  @Test
  public void testFixedStartInAlgorithm() {
    load("model Fixed1 Real x = time; Integer n(start = 7, fixed = true); "
        + "Boolean b(start = false, fixed = true); algorithm if x < 0.5 then n := 1; "
        + "b := true; elseif x > 2 then n := 2; end if; end Fixed1;");
    checkValues("Fixed1", "n,b", "0.2", "1, True");
    checkValues("Fixed1", "n,b", "1", "1, True");
    checkValues("Fixed1", "n,b", "2.5", "2, True");
    load("model Fixed2 Integer n(start = 7, fixed = true); algorithm if time > 1 then n := 1; "
        + "end if; end Fixed2;");
    checkValues("Fixed2", "n", "0.5", "7");
    checkValue("SystemModelSimulate(\"Fixed2\", 2, <|\"InitialValues\"->{\"n\"->5}|>)"
        + "[\"n\", 0.5]", "5");
  }

  @Test
  public void testKeptTruthValueAsCondition() {
    load("model Kept Boolean b(start = true, fixed = true), c; Integer y; "
        + "Integer n(start = 3, fixed = true); algorithm if time > 1 then b := false; end if; "
        + "y := if b then 1 else 2; c := b; if not b then n := 4; end if; end Kept;");
    checkValues("Kept", "b,c,y,n", "0.5", "True, True, 1, 3");
    checkValues("Kept", "b,c,y,n", "1.5", "False, False, 2, 4");
  }

  // ------------------------------------------------------------------------ edge and change

  @Test
  public void testEdgeAndChange() {
    load("model Edges Boolean b; Integer c(start = 0, fixed = true), d(start = 0, fixed = true), "
        + "e(start = 0, fixed = true), f(start = 0, fixed = true); equation "
        + "b = time > 1 and time < 2; when edge(b) then c = pre(c) + 1; end when; "
        + "when change(b) then d = pre(d) + 1; end when; "
        + "when b and not pre(b) then e = pre(e) + 1; end when; algorithm "
        + "when edge(b) or change(b) then f := pre(f) + 1; end when; end Edges;");
    checkValues("Edges", "c,d,e,f", "0.5", "0, 0, 0, 0");
    checkValues("Edges", "c,d,e,f", "1.5", "1, 1, 1, 1");
    checkValues("Edges", "c,d,e,f", "2.5", "1, 2, 1, 2");
  }

  @Test
  public void testChangeOfInteger() {
    // the value of an equation, and the one of an event
    load("model Jumps Integer n, m(start = 0, fixed = true); Integer c(start = 0, fixed = true), "
        + "d(start = 0, fixed = true); equation n = 2*integer(time + 0.25); "
        + "when sample(0.5, 0.5) then m = pre(m) + 2; end when; "
        + "when change(n) then c = pre(c) + 1; end when; "
        + "when change(m) then d = pre(d) + 1; end when; end Jumps;");
    checkValues("Jumps", "n,c,m,d", "0.6", "0, 0, 2, 1");
    checkValues("Jumps", "n,c,m,d", "1.2", "2, 1, 4, 2");
    checkValues("Jumps", "n,c,m,d", "2.8", "6, 3, 10, 5");
    load("model Else Boolean b; Integer n; Integer c(start = 0, fixed = true); equation "
        + "b = time > 0.6; n = integer(time + 0.25); when b then c = 100; "
        + "elsewhen change(n) then c = pre(c) + 1; end when; end Else;");
    checkValues("Else", "c", "0.7", "100");
    checkValues("Else", "c", "2.8", "103");
  }

  /** What can't be simulated isn't ignored. */
  @Test
  public void testEdgeInOtherPlaces() {
    load("model Edge1 Boolean b = time > 1; Real y = if edge(b) then 1 else 0; end Edge1;");
    checkError("only possible in the events of Edge1", "Edge1");
    load("model Edge2 Boolean b = time > 1; Integer c(start = 0, fixed = true); equation "
        + "when edge(b) and time > 0.5 then c = 1; end when; end Edge2;");
    checkValues("Edge2", "c", "0.9", "0");
    checkValues("Edge2", "c", "1.1", "1");
    load("model Edge4 Boolean b = time > 1; Real x = time; Integer c(start = 0, fixed = true); "
        + "equation when x > 2 or (edge(b) and x > 0.5) then c = 1; end when; end Edge4;");
    checkError("contains edge or change as a part of another condition", "Edge4");
    load("model Edge3 Real x = time; Integer c(start = 0, fixed = true); equation "
        + "when change(x) then c = 1; end when; end Edge3;");
    checkError("with change of a real variable: x", "Edge3");
  }

  // ------------------------------------------------------------- branches and parameters

  /** A branch which the parameters switch off may contain what doesn't exist. */
  @Test
  public void testBranchWhichIsOff() {
    load("model Off parameter Integer m = 1; Real y[1], a, b, c, d, e; equation y[1] = time; "
        + "if m > 1 then a = y[2]; else a = y[1]; end if; "
        + "if m <= 1 then b = 2*y[1]; else 0 = b - y[2]; end if; "
        + "c = 1 + (if m > 1 then sum(y[i] for i in 1:2) else y[1]); "
        + "if m > 1 then d = y[2]; elseif time > 0.5 then d = 2; else d = 3; end if; "
        + "algorithm if m > 1 then e := y[2]; else e := y[1]; end if; end Off;");
    checkValues("Off", "a,b,c,d,e", "0.25", "0.25, 0.5, 1.25, 3, 0.25");
    checkValues("Off", "d", "1", "2");
    load("model On parameter Integer m = 2; Real y[1], a; equation y[1] = time; "
        + "if m > 1 then a = y[2]; else a = y[1]; end if; end On;");
    checkError("an array with 1 elements has no element 2", "On");
    load("model Open Real y[1], a; equation y[1] = time; "
        + "a = if time > 1 then y[2] else y[1]; end Open;");
    checkError("an array with 1 elements has no element 2", "Open");
  }

  @Test
  public void testParametersNamedLikeAttributes() {
    load("record Limits parameter Real min = 0; parameter Real max = 1; end Limits;");
    load("model Span parameter Limits lim; Real v(unit = 'm') = lim.min + lim.max; end Span;");
    load("model Spans Span a[2](each lim.min = 3); Span b[2](lim.max = {5, 6}, each v.max = 9); "
        + "end Spans;");
    checkValues("Spans", "a[1].v,a[2].v,b[1].v,b[2].v", "1", "4, 4, 5, 6");
  }

  /** The size of an array may depend on a value which is given for the simulation. */
  @Test
  public void testStructuralParametersInOtherFunctions() {
    load("model Sums parameter Integer n = 2; parameter Real a = 1; "
        + "Real y = a*sum(fill(1, n))*time; end Sums;");
    checkValue("SystemModelParametricSimulate(\"Sums\", \"y\", {\"a\"}, {0, 1}, "
        + "<|\"ParameterValues\"->{\"n\"->3}|>)[2][1]", "6");
    load("model Rates parameter Real k[:,2] = {{1, 2}}; parameter Real a = 1; "
        + "Real y(start = 1, fixed = true); equation der(y) = -a*sum(k)*y; end Rates;");
    String given = "<|\"ParameterValues\"->{\"k\"->{{1, 0}, {0.5, 1}}}|>)";
    checkValue("SystemModelSimulateSensitivity(\"Rates\", {0, 1}, {\"a\"}, " + given
        + "[\"y\", 1]", "Exp(-5/2)");
    check("SystemModelLinearize(\"Rates\", {SystemModelSimulate(\"Rates\", 1, " + given
        + ", 0.5})[[1,1]]", "{{-2.5}}");
  }

  // --------------------------------------------------------------------- names and properties

  @Test
  public void testConstantNamedLikeLoopVariable() {
    load("package Names constant Integer i = 4; constant Integer k = 2; model M Real y[4], z, w; "
        + "Real v[2]; equation for i in 1:i loop y[i] = i*k*time; end for; z = i*time; "
        + "w = sum(i for i in 1:i)*time; algorithm for i in 1:2, j in i:2 loop v[j] := i*k*time; "
        + "end for; end M; end Names;");
    String values = "4, 8, 10, 4";
    checkValues("Names.M", "z,y[4],w,v[2]", "1", values);
    check("SetSystemModel(\"Names.M\", {\"ModelName\"->\"Moved\"})", "SystemModel(Moved)");
    checkValues("Moved", "z,y[4],w,v[2]", "1", values);
  }

  @Test
  public void testEquationsOfArrayElements() {
    load("model Elements Real x[2](start = {3, 4}, each fixed = true); Real s; equation "
        + "der(x) = -x; s = x[1] + x[2]; end Elements;");
    check("SystemModel(\"Elements\")[\"SystemEquations\"]", "Missing(NotAvailable)");
    load("model Whole Real x[2](start = {3, 4}, each fixed = true); equation der(x) = -x; "
        + "end Whole;");
    check("SystemModel(\"Whole\")[\"SystemEquations\"]", "{x'(t)==-x(t)}");
  }

  /** <code>stop</code> is true at one instant only, and all the equations have to see it. */
  @Test
  public void testValuesBeforeCommonEvent() {
    load("""
        model Suspend
          Boolean on(start = true, fixed = true); Boolean busy(start = false, fixed = true);
          Boolean part(start = true, fixed = true); Boolean old(start = false, fixed = true);
          Boolean stop; Boolean resume; discrete Real since(start = 0, fixed = true);
        equation
          stop = pre(on) and not pre(busy) and time >= pre(since) + 1;
          resume = pre(busy) and not pre(on) and time >= pre(since) + 1/2;
          on = resume or pre(on) and not stop;
          busy = stop or pre(busy) and not resume;
          part = if resume then old else pre(part) and not stop;
          when stop then old = pre(part); end when;
          when {stop, resume} then since = time; end when;
        end Suspend;
        """);
    checkValues("Suspend", "on,busy,part,old", "3/4", "True, False, True, False");
    checkValues("Suspend", "on,busy,part,old", "5/4", "False, True, False, True");
    checkValues("Suspend", "on,busy,part,old,since", "7/4", "True, False, True, True, 3/2");
    checkValues("Suspend", "on,busy,part,old", "11/4", "False, True, False, True");
  }

  /** The connection goes to the element around the model, not to its own one. */
  @Test
  public void testConnectionToOuterComponent() {
    load("""
        package Levels
          connector Port
            Real v; flow Real i;
          end Port;
          model Sum
            Port port; Real total = -port.i;
          equation
            port.v = 0;
          end Sum;
          model Source
            parameter Real i = 1; Port port;
          equation
            port.i = i;
          end Source;
          model Leaf
            parameter Real i = 1; outer Sum root; Source source(i = i);
          equation
            connect(source.port, root.port);
          end Leaf;
          model Branch
            inner outer Sum root; Leaf a(i = 2); Leaf b(i = 3); Source source(i = 10);
          equation
            connect(source.port, root.port);
          end Branch;
          model Tree
            inner Sum root; Leaf c(i = 100); Branch branch;
          end Tree;
        end Levels;
        """);
    checkValues("Levels.Tree", "root.total,branch.root.total", "1/2", "110, 5");
  }

  /** The name begins with the model, without its package. */
  @Test
  public void testInstanceName() {
    load("""
        package Names
          block Part
            output Boolean y = getInstanceName() == "Whole.part";
          end Part;
          model Whole
            Part part; Part other;
          end Whole;
        end Names;
        """);
    checkValues("Names.Whole", "part.y,other.y", "1/2", "True, False");
  }

  @Test
  public void testConditionWithParameterOfComponent() {
    load("""
        model Motor
          parameter Boolean cage = true; parameter Real r = 2; Real i = r*time;
        end Motor;
        """);
    load("""
        model Caged
          output Real j = m.i if m.cage; Motor m(r = 3);
        end Caged;
        """);
    load("""
        model Uncaged
          output Real j = m.i if m.cage; Real k = 2*m.i; Motor other(r = 5) if m.cage;
          Motor m(cage = false, r = 3);
        end Uncaged;
        """);
    checkValues("Caged", "j", "1/2", "1.5");
    checkValues("Uncaged", "k", "1/2", "3.0");
  }

  /** An inner component is known to the other ones although its condition needs a component. */
  @Test
  public void testConditionOfInnerComponent() {
    load("""
        model World
          parameter Boolean flag = true; parameter Real g = 5;
        end World;
        """);
    load("""
        model Shared
          parameter Real k = 3;
        end Shared;
        """);
    load("""
        model User
          outer Shared s; Real y = s.k*time;
        end User;
        """);
    load("""
        model Around
          outer World world; inner Shared s if world.flag; User u;
        end Around;
        """);
    load("""
        model Whole
          inner World world; Around m;
        end Whole;
        """);
    load("""
        model Checker
          outer World world; parameter Boolean heavy = world.g > 3;
        end Checker;
        """);
    load("""
        model Later
          User u; inner Shared s(k = 4) if c.heavy; Checker c; inner World world;
        end Later;
        """);
    checkValues("Whole", "m.u.y", "1/2", "1.5");
    checkValues("Later", "u.y", "1/2", "2.0");
  }

  /** The message of <code>terminate</code> gets the new names, too. */
  @Test
  public void testRenameInTerminate() {
    load("""
        package Ends
          constant String message = "done";
          model End
            Real x(start = 0, fixed = true);
          equation
            der(x) = 1;
            when x > 0.5 then terminate(Ends.message); end when;
          end End;
        end Ends;
        """);
    check("SetSystemModel(\"Ends\", {\"ModelName\"->\"Stops\"})", "SystemModel(Stops)");
    check("StringContainsQ(ExportString(SystemModel(\"Stops\"), \"MO\"), \"Ends\")", "False");
    check("SystemModelSimulate(\"Stops.End\", 1)[\"SimulationInterval\"]", "{0.0,0.5}");
  }

  /** A small factor of a variable isn't divided by, where another equation gives the variable. */
  @Test
  public void testSmallFactors() {
    load("""
        model Leak
          Real ur, ui, vr, vi, pr, pi, qr, qi, sr, si;
        equation
          100 - ur = 1e-5*pr; -ui = 1e-5*pi; ur - vr = -2e9*pi; ui - vi = 2e9*pr;
          vr = 2e-5*qr; vi = 2e-5*qi; pr + sr = 0; pi + si = 0; sr + qr = 0; si + qi = 0;
        end Leak;
        """);
    checkValues("Leak", "ur,vi,qi,si", "1", "100, 0, 0, 0");
  }
}
