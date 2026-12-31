package org.matheclipse.model;

import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

/** Packages whose types, functions and models are replaced, as the ones for the media of a flow. */
public class SystemModelPackageTest extends ModelicaTestCase {

  @Test
  public void testStartValueOfType() {
    load("package Starts type Basic = Real(start = 1); "
        + "type Warm = Basic(start = 3, nominal = 100); "
        + "package First type D = Real(start = 5); end First; "
        + "package Second extends First(D(start = 6)); end Second; "
        + "model A Warm x; First.D y; replaceable package Q = First; Q.D z; "
        + "equation der(x) = 0; der(y) = 0; der(z) = 0; end A; "
        + "model B extends A(redeclare package Q = Second); end B; "
        + "model C extends A(redeclare package Q = Second(D(start = 8))); end C; end Starts;");
    checkValues("Starts.A", "x,y,z", "1", "3, 5, 5");
    checkValues("Starts.B", "x,y,z", "1", "3, 5, 6");
    checkValues("Starts.C", "x,y,z", "1", "3, 5, 8");
  }

  @Test
  public void testClassExtension() {
    load("package Extended "
        + "package Base replaceable model Volume Real p, t; Real d; end Volume; "
        + "replaceable function density input Real p; output Real d; algorithm d := p; "
        + "end density; end Base; "
        + "package Gas extends Base; constant Real r = 2; "
        + "redeclare model extends Volume(t(start = 4, fixed = true)) equation "
        + "d = density(p)/(r*t); end Volume; "
        + "redeclare function extends density algorithm d := 3*p; end density; end Gas; "
        + "model M replaceable package Medium = Gas; Medium.Volume v; equation v.p = 8*time; "
        + "der(v.t) = 1; end M; end Extended;");
    checkValues("Extended.M", "v.p,v.t,v.d", "2", "16, 6, 4");
  }

  @Test
  public void testTextOfClassExtension() {
    String source = "package Copied package Base replaceable model V Real d; end V; end Base; "
        + "package Gas extends Base; redeclare model extends V Real p = 2; equation d = 3*p; "
        + "end V; end Gas; model M Gas.V v; end M; end Copied;";
    load(source);
    checkValues("Copied.M", "v.d", "1", "6");
    // the text of the package has the same meaning
    String text = evaluator.eval("ExportString(SystemModel(\"Copied\"), \"MO\")").toString();
    assertTrue(text.contains("redeclare model extends V "), text);
    load(text.replace("Copied", "Again"));
    checkValues("Again.M", "v.d", "1", "6");
  }

  @Test
  public void testInputsDeterminedInside() {
    // the component has an equation for one of its inputs
    load("package Inside record State Real p, t; end State; "
        + "model Properties input Real p, h; Real t, d; State state; equation h = 4*t; "
        + "d = p/t; state.p = p; state.t = t; end Properties; "
        + "model M Properties medium(h(start = 8, fixed = true)); equation medium.p = 6; "
        + "der(medium.h) = 4; end M; end Inside;");
    checkValues("Inside.M", "medium.t,medium.d,medium.state.t", "1", "3, 2, 3");
  }

  @Test
  public void testConstantRecords() {
    load("package Data record Gas String name = ''; Real m = 1; "
        + "Real a[2] = {1, 1}; end Gas; "
        + "constant Gas o2(name = 'O2', m = 32, a = {2, 3}); "
        + "constant Gas n2(name = 'N2', m = 28, a = {4, 5}); "
        + "function heat input Gas gas; input Real t; output Real h; algorithm "
        + "h := gas.a[1]*t + gas.a[2]; end heat; "
        + "model M constant Gas all[:] = {o2, n2}; constant Real mm[2] = all[:].m; "
        + "Real h = heat(o2, time), g = heat(all[2], time), s = sum(mm); end M; end Data;");
    checkValues("Data.M", "h,g,s", "2", "7, 13, 60");
  }

  @Test
  public void testVectorizedRecords() {
    load("package Vectors record State Real p, t; end State; "
        + "function density input State s; output Real d; algorithm d := s.p/s.t; end density; "
        + "function state input Real p, t; output State s; algorithm s := State(p, t); end state; "
        + "model M parameter Integer n = 3; State s[n]; Real d[n]; equation "
        + "s = state({i*time for i in 1:n}, {1, 2, 4}); d = density(s); end M; end Vectors;");
    checkValues("Vectors.M", "d[1],d[2],d[3],s[3].t", "2", "2, 2, 3/2, 4");
  }

  @Test
  public void testHiddenImport() {
    load("package Imports package A function f input Real x; output Real y; algorithm y := 2*x; "
        + "end f; end A; model M protected import g = Imports.A.f; public Real y = g(time); "
        + "end M; end Imports;");
    checkValues("Imports.M", "y", "3", "6");
  }

  @Test
  public void testParameterOfUnusedBranch() {
    load("model Unused parameter Boolean useB = false; parameter Real a = 2; parameter Real b; "
        + "parameter Real c = if useB then b else a; Real x = c*time; end Unused;");
    checkValues("Unused", "x", "2", "4");
  }

  @Test
  public void testInitialAlgorithmForParameter() {
    load("model Computed parameter Real k(fixed = false); parameter Integer n(fixed = false); "
        + "Real x; initial algorithm k := 1; n := 3; for i in 1:n loop k := 2*k; end for; "
        + "equation x = k*time; end Computed;");
    checkValues("Computed", "x", "2", "16");
  }

  @Test
  public void testStartValuesInInitialAlgorithm() {
    load("package Starts model A parameter Real a(fixed = false, start = 5); Real x = a*time; "
        + "initial algorithm a := a + 1; end A; "
        + "model B parameter Real b = 2; parameter Real a(fixed = false, start = b + 3); "
        + "Real x = a*time; initial algorithm if b > 3 then a := 1; end if; end B; "
        + "model C parameter Boolean b(fixed = false, start = true); "
        + "parameter Boolean c(fixed = false); parameter Integer n(fixed = false, start = 4); "
        + "Real x = n*time; initial algorithm if b and not c then n := n*2; end if; "
        + "b := false; c := true; end C; end Starts;");
    checkValues("Starts.A", "x", "1", "6");
    checkValues("Starts.B", "x", "1", "5");
    checkValues("Starts.C", "x", "1", "8");
  }

  @Test
  public void testAttributesOfRecordElements() {
    load("package Attributes record R Real a, b; end R; "
        + "function f input Real u; output Real y; protected R r(a(min = 0)); algorithm "
        + "r.a := u; r.b := 1; y := r.a + r.b; end f; "
        + "function g input Real u; output R r(a(min = 0), b(unit = 'm') = 7); algorithm "
        + "r.a := u; end g; "
        + "function h input Real u; output Real y; protected R r[2](each a(min = 0), each b = 4); "
        + "algorithm r[1].a := u; r[2].a := 2*u; y := r[1].a + r[2].a + r[2].b; end h; "
        + "function loop_ input Real u; output Real y; protected R r(a(min = 0), b = 2); "
        + "Integer k = 0; algorithm while k < u loop k := k + 1; end while; r.a := k; "
        + "y := r.a + r.b; end loop_; "
        + "model M Real y = f(time), z = h(time), w = loop_(time); R r = g(time); end M; "
        + "end Attributes;");
    checkValues("Attributes.M", "y,z,w,r.a,r.b", "2", "3, 10, 4, 2, 7");
  }

  @Test
  public void testHiddenImportInNextClass() {
    load("package Next package A constant Real c = 7; end A; package Q import Next.A.c; "
        + "model I parameter Real c = 3; Real g = c + 1; end I; model J Real g = c + 1; end J; "
        + "end Q; model M Q.I i; Q.J j; Real y = time; end M; end Next;");
    checkValues("Next.M", "i.g,j.g", "1", "4, 8");
  }
}
