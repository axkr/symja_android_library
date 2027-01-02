package org.matheclipse.model;

import org.junit.jupiter.api.Test;

/** The type <code>Complex</code>, connectors with complex elements and <code>Connections</code>. */
public class SystemModelComplexTest extends ModelicaTestCase {

  @Test
  public void testDifferentialEquation() {
    load("""
        model Spiral
          Complex z(re(start = 1, fixed = true), im(start = 0, fixed = true));
          parameter Complex a = Complex(-0.1, 2);
          Real r = Modelica.ComplexMath.abs(z);
          Complex w = z*z/(1 + z) + Modelica.ComplexMath.conj(z)^2;
        equation
          der(z) = a*z;
        end Spiral;
        """);
    String z = "Exp((-1/10+2*I)*2)";
    checkValues("Spiral", "z.re,z.im,r", "2", "Re(" + z + "), Im(" + z + "), Abs(" + z + ")");
    String w = z + "^2/(1+" + z + ")+Conjugate(" + z + ")^2";
    checkValues("Spiral", "w.re,w.im", "2", "Re(" + w + "), Im(" + w + ")");
  }

  @Test
  public void testArray() {
    load("""
        model Row
          Complex u[3] = {Complex(time, i) for i in 1:3};
          Complex s = sum(u);
          Complex p = u[1]*u[2]*Complex(0, 1);
          Real a = Modelica.ComplexMath.arg(u[2]);
          Boolean b = u[1] == Complex(time, 1);
        end Row;
        """);
    checkValues("Row", "s.re,s.im,p.re,p.im,a,b", "2", "6, 6, -6, 2, Pi/4, True");
  }

  /** The current of a coil with <code>L = 1</code> at the voltage <code>1 + j*t</code>. */
  @Test
  public void testConnector() {
    load("""
        connector Pin Complex v; flow Complex i; end Pin;
        model Coil
          Pin p; Complex F;
        equation
          p.i = F; p.v = Complex(der(F.re), der(F.im)) + F;
        end Coil;
        model Source
          Pin p; Complex i;
        equation
          p.v = Complex(1, time); i = p.i;
        end Source;
        model Circuit
          Coil c(F(re(start = 0, fixed = true), im(start = 0, fixed = true))); Source g;
        equation
          connect(c.p, g.p);
        end Circuit;
        """);
    checkValues("Circuit", "c.F.re,g.i.im", "2", "1-E^(-2), -(1+E^(-2))");
  }

  /** The equations of an angle, which a loop of connections would give twice. */
  @Test
  public void testConnectionGraph() {
    load("""
        record Reference
          Real gamma;
          function equalityConstraint
            input Reference a; input Reference b; output Real r[0];
          algorithm
            assert(abs(a.gamma - b.gamma) < 1e-6, 'different angles');
          end equalityConstraint;
        end Reference;
        connector Port Real v; flow Real i; Reference ref; end Port;
        model Supply
          Port p; Boolean first = Connections.isRoot(p.ref);
        equation
          Connections.potentialRoot(p.ref);
          if Connections.isRoot(p.ref) then p.ref.gamma = 2*time; end if;
          p.v = 1;
        end Supply;
        model Load
          Port p; Real angle = p.ref.gamma;
        equation
          p.i = p.v;
        end Load;
        model Net
          Supply s; Load a, b;
        equation
          connect(s.p, a.p); connect(a.p, b.p);
        end Net;
        """);
    checkValues("Net", "a.angle,b.angle,s.first,s.p.i", "3/2", "3, 3, True, -2");
  }

  /** An element of an array in a function stays a complex number. */
  @Test
  public void testRealValueInFunction() {
    load("""
        function parts
          input Real u; output Complex z;
        protected
          Complex w[2]; Complex v[2, 2];
        algorithm
          w[1] := u; w[2] := Complex(0, u);
          v[1, :] := {u, 2}; v[2, :] := w;
          z := Complex(w[1].re + v[1, 2].re + v[2, 1].im, w[2].im + v[1, 1].re);
        end parts;
        model Parts Complex z = parts(time); end Parts;
        """);
    checkValues("Parts", "z.re,z.im", "3/2", "7/2, 3");
  }

  /** The simulation doesn't know the operators of other records. */
  @Test
  public void testOtherOperatorRecord() {
    load("""
        operator record Pair
          Real a; Real b;
          encapsulated operator function '*'
            import Pair; input Pair u; input Pair v; output Real r;
          algorithm
            r := u.a*v.a - u.b*v.b;
          end '*';
        end Pair;
        operator record Point Real a; Real b; end Point;
        model Product Pair u(a = 2, b = time); Pair v(a = 3, b = 1); Real r = u*v; end Product;
        model Length Point u(a = 3, b = time); Real r = u.a*u.b; end Length;
        """);
    checkError("the source code of Pair has elements which can't be simulated", "Product");
    checkValues("Length", "r", "2", "6");
  }

  /** Only one of the records has a function for its overdetermined equations. */
  @Test
  public void testConnectionToOtherRecord() {
    load("""
        record Angle
          Real gamma;
          function equalityConstraint
            input Angle a; input Angle b; output Real r[0];
          algorithm
          end equalityConstraint;
        end Angle;
        record Plain Real gamma; end Plain;
        connector One Real v; flow Real i; Angle ref; end One;
        connector Other Real v; flow Real i; Plain ref; end Other;
        model Supply One p; equation p.v = time; p.ref.gamma = 3; end Supply;
        model Load Other p; equation p.i = 2*p.v; end Load;
        model First Supply a; Load b; equation connect(a.p, b.p); end First;
        model Second Supply a; Load b; equation connect(b.p, a.p); end Second;
        """);
    checkValues("First", "a.p.i,b.p.ref.gamma", "1", "-2, 3");
    checkValues("Second", "a.p.i,b.p.ref.gamma", "1", "-2, 3");
  }

  /** The results of a function which are too long for expressions are calculated in numbers. */
  @Test
  public void testComplexNumbersInFunction() {
    load("""
        package P
          function g input Real x; output Real y;
          algorithm
            y := x;
            for i in 1:2 loop y := y + 1/y; end for;
          end g;
          function f input Real x; output Real y;
          protected
            Complex z;
          algorithm
            z := Complex(x, 1);
            for i in 1:3 loop z := z*z/(z + Complex(1, 0)) - 0.5*z; end for;
            y := z.re + 2*z.im + .P.g(x);
          end f;
          model Values Real y = f(1 + time), x(start = 1, fixed = true);
          equation der(x) = y;
          end Values;
          model Unknown Real y(start = 2), x(start = 0, fixed = true);
          equation f(y) = 3 + 0.1*time; der(x) = y;
          end Unknown;
        end P;
        """);
    checkValues("P.Values", "x,y", "1", "3.8509090, 3.0270418");
    checkValues("P.Unknown", "y", "1", "2.1718995");
  }

  @Test
  public void testAngleOfZero() {
    load("""
        model Angle
          Real x = if time < 1 then 0 else 1, a = atan2(x*time, x);
          Real b = Modelica.ComplexMath.arg(Complex(x, x*time));
        end Angle;
        """);
    checkValues("Angle", "a,b", "1/2", "0, 0");
    checkValues("Angle", "a,b", "2", "ArcTan(2), ArcTan(2)");
  }
}
