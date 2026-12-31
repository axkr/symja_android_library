package org.matheclipse.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

/** Enumerations, replaceable elements, imports and the values at the start. */
public class SystemModelRedeclareTest extends ModelicaTestCase {

  @Test
  public void testEnumeration() {
    load("""
        package Enu
          type Mode = enumeration(off 'no', slow, fast);
          model A
            parameter Mode m = Mode.slow;
            Real x(start = 0, fixed = true);
          equation
            der(x) = if m == Mode.off then 0 elseif m == Mode.slow then 1 else 5;
          end A;
          model B
            A a(m = Mode.fast);
            Integer n = Integer(Mode.fast);
          end B;
        end Enu;
        """);
    checkValues("Enu.A", "x", "2", "2");
    checkValues("Enu.B", "a.x,n", "2", "10, 3");
  }

  private void loadLaws() {
    load("""
        package Red
          partial model Law
            Real u;
            Real y;
          end Law;
          model Linear
            extends Law;
          equation
            y = 2*u;
          end Linear;
          model Square
            extends Law;
          equation
            y = u^2;
          end Square;
          model Plant
            replaceable Linear law constrainedby Law;
            Real x(start = 1, fixed = true);
          equation
            law.u = x;
            der(x) = -law.y;
          end Plant;
          model Other
            extends Plant(redeclare Square law);
          end Other;
          model Outer
            Plant p(redeclare Square law);
            Plant q;
          end Outer;
        end Red;
        """);
  }

  @Test
  public void testRedeclaredComponent() {
    loadLaws();
    checkValues("Red.Plant", "x", "1", "Exp(-2)");
    // x' == -x^2
    checkValues("Red.Other", "x", "1", "1/2");
    checkValues("Red.Outer", "p.x,q.x", "1", "1/2, Exp(-2)");
  }

  @Test
  public void testCopyWithReplaceableComponent() {
    loadLaws();
    check("m = SystemModel(SystemModel(\"Red.Outer\"), <|\"Description\"->\"copy\"|>); m[\"Description\"]",
        "copy");
    checkValue("SystemModelSimulate(m, 1)[\"p.x\", 1]", "1/2");
  }

  @Test
  public void testRedeclaredClass() {
    load("""
        package Cls
          model Slow
            Real k = 1;
          end Slow;
          model Fast
            Real k = 3;
          end Fast;
          model Use
            replaceable model Kind = Slow;
            Kind c;
            Real x(start = 0, fixed = true);
          equation
            der(x) = c.k;
          end Use;
          model Use2
            extends Use(redeclare model Kind = Fast);
          end Use2;
        end Cls;
        """);
    checkValues("Cls.Use", "x", "2", "2");
    checkValues("Cls.Use2", "x", "2", "6");
  }

  @Test
  public void testRedeclaredFunction() {
    load("""
        package Fun
          partial function shape
            input Real u;
            output Real y;
          end shape;
          function twice
            extends shape;
          algorithm
            y := 2*u;
          end twice;
          function cube
            extends shape;
          algorithm
            y := u^3;
          end cube;
          model M
            replaceable function f = twice constrainedby shape;
            Real y = f(3);
          end M;
          model N
            extends M(redeclare function f = cube);
          end N;
        end Fun;
        """);
    checkValues("Fun.M", "y", "1", "6");
    checkValues("Fun.N", "y", "1", "27");
  }

  @Test
  public void testImports() {
    load("""
        package Imp
          package Tools
            constant Real k = 4;
            function half
              input Real u;
              output Real y;
            algorithm
              y := u/2;
            end half;
          end Tools;
          model A
            import Imp.Tools;
            Real y = Tools.k + Tools.half(3);
          end A;
          model B
            import T = Imp.Tools;
            Real y = T.k;
          end B;
          model C
            import Imp.Tools.*;
            Real y = half(k);
          end C;
          model D
            import Imp.Tools.{k, half};
            Real y = half(2*k);
          end D;
        end Imp;
        """);
    checkValues("Imp.A", "y", "1", "11/2");
    checkValues("Imp.B", "y", "1", "4");
    checkValues("Imp.C", "y", "1", "2");
    checkValues("Imp.D", "y", "1", "4");
  }

  @Test
  public void testWhenAtStart() {
    load("""
        model Ini
          Real a(start = 0, fixed = true);
          Real b(start = 0, fixed = true);
        equation
          when {initial(), time > 1} then
            a = time + 5;
          end when;
          when time > 1 then
            b = 7;
          end when;
        end Ini;
        """);
    checkValues("Ini", "a,b", "1/2", "5, 0");
    checkValues("Ini", "a,b", "3/2", "6, 7");
  }

  @Test
  public void testParameterFromInitialEquation() {
    load("""
        model Fix
          parameter Real k(fixed = false, start = 1);
          Real x(start = 2, fixed = true);
        initial equation
          der(x) = -6;
        equation
          der(x) = -k*x;
        end Fix;
        """);
    checkValues("Fix", "k,x", "1", "3, 2*Exp(-3)");
  }

  /** The search ends somewhere, but the equation doesn't hold there. */
  @Test
  public void testInitialEquationWithoutSolution() {
    load("""
        model Bad
          parameter Real k(fixed = false, start = 1);
          Real x(start = 2, fixed = true);
        initial equation
          k^2 = -1;
        equation
          der(x) = -k*x;
        end Bad;
        """);
    checkError("the initial equations of Bad have no solution", "Bad");
  }

  @Test
  public void testVariableSubscript() {
    load("""
        model Pick
          parameter Real v[3] = {5, 6, 7};
          Integer i(start = 1, fixed = true);
          Real y = v[i];
        equation
          when sample(1, 1) then
            i = pre(i) + 1;
          end when;
        end Pick;
        """);
    check("SystemModelSimulate(\"Pick\", 2.5)[\"y\", {0.5, 1.5, 2.4}]", "{5.0,6.0,7.0}");
  }

  @Test
  public void testTableExtrapolation() {
    load("""
        model Tab
          Modelica.Blocks.Sources.CombiTimeTable t(table = {{0, 0}, {1, 2}, {2, 0}},
            extrapolation = Modelica.Blocks.Types.Extrapolation.Periodic, offset = {1});
          Modelica.Blocks.Sources.CombiTimeTable h(table = {{0, 0}, {1, 2}, {2, 3}},
            extrapolation = Modelica.Blocks.Types.Extrapolation.HoldLastPoint);
          Modelica.Blocks.Sources.CombiTimeTable l(table = {{0, 0}, {1, 2}, {2, 3}},
            extrapolation = Modelica.Blocks.Types.Extrapolation.LastTwoPoints);
        end Tab;
        """);
    checkValues("Tab", "t.y[1],h.y[1],l.y[1]", "1/2", "2, 1, 1");
    checkValues("Tab", "t.y[1],h.y[1],l.y[1]", "5/2", "2, 3, 7/2");
  }

  /** The smallest one of truth values is true if all of them are. */
  @Test
  public void testMinOfTruthValues() {
    load("""
        model All
          Boolean b[2] = {time > 1, time > 2};
          Real y = if min(b) then 1 else 0;
          Real z = if max(b) then 1 else 0;
        end All;
        """);
    checkValues("All", "y,z", "3/2", "0, 1");
    checkValues("All", "y,z", "5/2", "1, 1");
  }

  @Test
  public void testStandardLibraryName() {
    assertEquals(1, ModelicaParser.parseModels("package Modelica end Modelica;").size());
    assertEquals(0, ModelicaParser.parseModels("model Modelica end Modelica;").size());
  }

  private void loadKinds() {
    load("""
        package Kin
          partial model Law
            Real y;
          end Law;
          model Slow
            extends Law;
            parameter Real k = 1;
          equation
            y = k;
          end Slow;
          model Fast
            extends Law;
            parameter Real k = 3;
          equation
            y = k;
          end Fast;
          model Huge
            extends Fast(k = 10);
          end Huge;
          model A
            replaceable model Kind = Slow constrainedby Law;
            Kind c;
            replaceable Slow e constrainedby Law;
            parameter Real g = 2;
          end A;
          model B
            extends A;
            redeclare replaceable model Kind = Fast;
          end B;
          model Final
            extends A;
            redeclare model Kind = Fast;
          end Final;
          model FromOutside
            B b(redeclare model Kind = Huge);
          end FromOutside;
          model Extended
            extends B(redeclare model Kind = Huge);
          end Extended;
          model NotAllowed
            Final f(redeclare model Kind = Huge);
          end NotAllowed;
          model W
            extends A(redeclare replaceable model Kind = Fast(k = 4) constrainedby Slow,
              redeclare replaceable Fast e(k = 8) constrainedby Law, g = 5);
          end W;
          model V
            A m(redeclare model Kind = Slow, redeclare Slow e(k = 6), g = 9);
          end V;
          model U
            V v(m(redeclare model Kind = Fast, redeclare Fast e, g = 7));
          end U;
        end Kin;
        """);
  }

  /** The modifier from outside is stronger than the class which the model redeclares itself. */
  @Test
  public void testClassRedeclaredTwice() {
    loadKinds();
    checkValues("Kin.B", "c.y", "1", "3");
    checkValues("Kin.FromOutside", "b.c.y", "1", "10");
    checkValues("Kin.Extended", "c.y", "1", "10");
    checkValues("Kin.Final", "c.y", "1", "3");
    checkError("Kin.Final.Kind isn't replaceable", "Kin.NotAllowed");
  }

  /** The classes inside of a model use its replaced classes and functions, too. */
  @Test
  public void testReplacedClassInANestedClass() {
    load("""
        package Nes
          model Slow
            Real k = 1;
          end Slow;
          model Fast
            Real k = 3;
          end Fast;
          function one
            input Real u;
            output Real y;
          algorithm
            y := u;
          end one;
          function two
            input Real u;
            output Real y;
          algorithm
            y := 2*u;
          end two;
          model A
            replaceable model Kind = Slow;
            replaceable function f = one;
            function g
              input Real u;
              output Real y;
            algorithm
              y := f(u) + 1;
            end g;
            model In
              model Deep
                Kind e;
              end Deep;
              Kind c;
              Deep p;
              Real z = g(5);
            end In;
            In i;
            Kind d;
          end A;
          model B
            extends A(redeclare model Kind = Fast, redeclare function f = two);
          end B;
          model C
            B b;
            A a;
          end C;
        end Nes;
        """);
    checkValues("Nes.A", "i.c.k,i.p.e.k,d.k,i.z", "1", "1, 1, 1, 6");
    checkValues("Nes.B", "i.c.k,i.p.e.k,d.k,i.z", "1", "3, 3, 3, 11");
    checkValues("Nes.C", "b.i.c.k,b.i.p.e.k,b.i.z,a.i.c.k,a.i.z", "1", "3, 3, 11, 1, 6");
  }

  /** The modifiers of a package change its constants, also for the functions and models in it. */
  @Test
  public void testConstantOfAChangedPackage() {
    load("""
        package Med
          package Water
            constant Real k = 4;
            constant Real twice = 2*k;
            function f
              input Real u;
              output Real y;
            algorithm
              y := k*u;
            end f;
            model Props
              Real w = twice + 1;
            end Props;
          end Water;
          package Hot = Water(k = 5);
          package Cold
            extends Water(k = 6);
            constant Real extra = twice;
          end Cold;
          model M
            replaceable package Medium = Water;
            Real a = Medium.k;
            Real b = Medium.twice;
            Real c = Medium.f(2);
            Medium.Props p;
          end M;
          model N
            M m(redeclare package Medium = Water(k = 7));
            M h(redeclare package Medium = Hot);
            M c(redeclare package Medium = Cold);
            M w;
            Real e = Cold.extra;
            Real f = Hot.f(2);
          end N;
        end Med;
        """);
    checkValues("Med.N", "m.a,m.b,m.c,m.p.w", "1", "7, 14, 14, 15");
    checkValues("Med.N", "h.a,h.b,h.c,h.p.w", "1", "5, 10, 10, 11");
    checkValues("Med.N", "c.a,c.b,c.c,c.p.w", "1", "6, 12, 12, 13");
    checkValues("Med.N", "w.a,w.b,w.c,w.p.w", "1", "4, 8, 8, 9");
    checkValues("Med.N", "e,f", "1", "12, 10");
  }

  private String source(String model) {
    return evaluator.eval("SystemModel(\"" + model + "\")[\"ModelicaString\"]").toString();
  }

  /** The words of the modifiers aren't lost if the source code is written again. */
  @Test
  public void testWrittenRedeclarations() {
    loadKinds();
    evaluator.eval("SetSystemModel(\"Kin.W\", {\"Description\"->\"new\"})");
    evaluator.eval("SetSystemModel(\"Kin.U\", {\"Description\"->\"new\"})");
    assertEquals("""
        within Kin;
        model W "new"
          extends A(redeclare replaceable model Kind = Fast(k = 4) constrainedby Slow, \
        redeclare replaceable Fast e(k = 8) constrainedby Law, g = 5);
        end W;
        """, source("Kin.W"));
    assertEquals("""
        within Kin;
        model U "new"
          V v(m(redeclare model Kind = Fast, redeclare Fast e, g = 7));
        end U;
        """, source("Kin.U"));
    checkValues("Kin.W", "c.y,e.y,g", "1", "4, 8, 5");
    checkValues("Kin.U", "v.m.c.y,v.m.e.y,v.m.g", "1", "3, 3, 7");
    // the type after constrainedby gets the new name, too
    evaluator.eval("SetSystemModel(\"Kin.Slow\", {\"ModelName\"->\"Kin.Calm\"})");
    assertTrue(source("Kin.W").contains("Fast(k = 4) constrainedby Calm,"), source("Kin.W"));
  }

  /** An enumeration is also a size and the range of a loop. */
  @Test
  public void testRenamedEnumeration() {
    load("""
        package Enn
          type Mode = enumeration(a, b, c);
          model A
            Real w[Mode] = {1, 2, 3};
            Real u = sum(w[e] for e in Mode);
            Real s;
          algorithm
            s := 0;
            for e in Mode loop
              s := s + w[e]*Integer(e);
            end for;
          end A;
          model B
            A a;
            Real z = a.w[Mode.b];
          end B;
        end Enn;
        """);
    checkValues("Enn.B", "a.s,a.u,z", "1", "14, 6, 2");
    evaluator.eval("SetSystemModel(\"Enn.Mode\", {\"ModelName\"->\"Enn.Speed\"})");
    String source = source("Enn.A");
    assertTrue(source.contains("Real w[Speed]") && source.contains("for e in Speed loop")
        && source.contains("for e in Speed)") && !source.contains("Mode"), source);
    evaluator.eval("SetSystemModel(\"Enn\", {\"ModelName\"->\"Eno\"})");
    checkValues("Eno.B", "a.s,a.u,z", "1", "14, 6, 2");
  }

  private void loadInherited() {
    load("""
        package Inh
          package Base
            constant Real k = 2;
            constant Integer n = 2;
            type Size = Real[n];
            type Start = Real(start = k, fixed = true);
            type Again = Start;
            model M
              Real y = k;
            end M;
            package Sub
              model N
                Real y = 3 + k;
              end N;
            end Sub;
            function f
              input Real x;
              output Real y;
            algorithm
              y := k*x;
            end f;
          end Base;
          package D
            extends Base(k = 5, n = 3);
            model In
              M m;
              Sub.N s;
              Real z = f(1);
            end In;
          end D;
          package S = Base(k = 7);
          model A
            D.M m;
            D.Sub.N s;
            Base.M b;
            Real z = D.f(1);
            Real w = S.f(1);
            Real c = D.k;
          end A;
          model N3
            Real y = 3;
          end N3;
          model R
            replaceable model M = Base.M;
            M m;
          end R;
          model R3
            extends R(redeclare model M = N3);
          end R3;
          model Q
            replaceable package P = Base;
            P.M m;
            P.Again x;
            P.Size a = fill(1, P.n);
            Real s = sum(a);
          equation
            der(x) = 0;
          end Q;
          model Q2
            Q q(redeclare package P = D);
            Q r(redeclare package P = Base(k = 11));
          end Q2;
        end Inh;
        """);
  }

  private void checkInherited(String name) {
    checkValues(name + ".A", "m.y,s.y,b.y,z,w,c", "1", "5, 8, 2, 5, 7, 5");
    checkValues(name + ".D.In", "m.y,s.y,z", "1", "5, 8, 5");
    checkValues(name + ".R3", "m.y", "1", "3");
    checkValues(name + ".Q2", "q.m.y,q.x,q.s,r.m.y,r.x,r.s", "1", "5, 5, 3, 11, 11, 2");
  }

  /** A class which a package inherits keeps its name in this package. */
  @Test
  public void testRenamedPackageWithInheritedClasses() {
    loadInherited();
    checkInherited("Inh");
    evaluator.eval("SetSystemModel(\"Inh\", {\"ModelName\"->\"Ini\"})");
    checkInherited("Ini");
    String source = source("Ini.A");
    assertTrue(source.contains("D.M m") && source.contains("S.f(1)"), source);
    evaluator.eval("SystemModel(SystemModel(\"Ini.D\"), <|\"ModelName\"->\"Alone.D\"|>)");
    checkValues("Alone.D.In", "m.y,s.y,z", "1", "5, 8, 5");
    evaluator.eval("SetSystemModel(\"Ini.Base\", {\"ModelName\"->\"Ini.Basic\"})");
    checkInherited("Ini");
    // the class itself is moved out of the package
    evaluator.eval("SetSystemModel(\"Ini.Basic.M\", {\"ModelName\"->\"Other.M\"})");
    source = source("Ini.A");
    assertTrue(source.contains("Other.M m") && source.contains("D.f(1)"), source);
  }

  /** The size and the attributes of a type use the constants of the package which declares it. */
  @Test
  public void testTypeOfAnotherPackage() {
    loadInherited();
    load("""
        package Typ
          constant Integer n = 3;
          constant Real k = 9;
          model A
            Inh.Base.Size a = {1, 2};
            Inh.D.Size b = {1, 2, 3};
            Inh.Base.Again x;
            Inh.D.Start y;
            Real s = sum(a);
            Real t = sum(b);
          equation
            der(x) = 0;
            der(y) = 0;
          end A;
          model B
            Inh.Base.Size a = {1, 2, 3};
          end B;
        end Typ;
        model TypeUser
          parameter Real k = 1;
          Inh.Base.Size a = {1, 2};
          Inh.Base.Start x;
          Real s = sum(a);
        equation
          der(x) = 0;
        end TypeUser;
        """);
    checkValues("Typ.A", "s,t,x,y", "1", "3, 6, 2, 5");
    checkValues("TypeUser", "s,x", "1", "3, 2");
    checkError("same size", "Typ.B");
  }

  /** A type can be replaced by a predefined one, also by an array, and its attributes are used. */
  @Test
  public void testRedeclaredAsPredefinedType() {
    load("""
        package Pre
          type Cur = Real(unit = 'A', start = 5);
          model G
            replaceable type T = Real(unit = 'V', start = 1);
            T x(fixed = true);
          equation
            der(x) = 0;
          end G;
          model A
            parameter Real p = 4;
            extends G(redeclare type T = Real(unit = 'A', start = p));
          end A;
          model B
            G g(redeclare type T = Real(start = 6));
            G h(redeclare type T = Cur);
            G i;
          end B;
          model C
            extends G;
            redeclare type T = Real(start = 7);
          end C;
          model V
            replaceable type T = Real[2];
            T a;
            Real s = sum(a);
          end V;
          model V3
            parameter Integer n = 3;
            extends V(redeclare type T = Real[n], a = {1, 2, 3});
          end V3;
          model D
            replaceable connector CI = input Real(unit = 'V');
            CI u;
            Real y = 2*u;
          end D;
          model E
            D d(redeclare connector CI = input Real(unit = 'A'));
          equation
            d.u = 3;
          end E;
          record R
            Real a = 1;
          end R;
          model F
            extends G(redeclare type T = R[2]);
          end F;
        end Pre;
        """);
    checkValues("Pre.A", "x", "1", "4");
    checkValues("Pre.B", "g.x,h.x,i.x", "1", "6, 5, 1");
    checkValues("Pre.C", "x", "1", "7");
    checkValues("Pre.V3", "s", "1", "6");
    checkValues("Pre.E", "d.y", "1", "6");
    checkError("can't be replaced by an array of R", "Pre.F");
  }

  /** A table which mustn't be used outside of its range isn't continued. */
  @Test
  public void testTableWithoutExtrapolation() {
    load("""
        model NoEx
          Modelica.Blocks.Sources.CombiTimeTable t(table = {{0, 0}, {1, 1}},
            extrapolation = Modelica.Blocks.Types.Extrapolation.NoExtrapolation);
          Real y = t.y[1];
        end NoEx;
        """);
    checkError("this extrapolation", "NoEx");
  }

  /** The models which a simulation makes for itself aren't remembered for ever. */
  @Test
  public void testRememberedModels() {
    loadKinds();
    SystemModelRegistry registry = SystemModelRegistry.of(evaluator.getEvalEngine());
    checkValues("Kin.Extended", "c.y", "1", "10");
    int before = registry.countRemembered();
    for (int i = 0; i < 2000; i++) {
      SystemModel.Parts parts = new SystemModel.Parts(registry.get("Kin.Extended"));
      registry.withBases(registry.withVariables(parts.build()));
    }
    int count = registry.countRemembered() - before;
    assertTrue(count > 0 && count <= 256, String.valueOf(count));
    checkValues("Kin.Extended", "c.y", "1", "10");
  }

  /** The value of a whole record wins over the values of its elements in an inner model. */
  @Test
  public void testValueOfRecordInOuterModel() {
    load("""
        record Data
          parameter Real a = 1; parameter Real b = 2; final parameter Real c = a + b;
        end Data;
        partial model Base parameter Real q = 5; parameter Data r(b = 10*q); end Base;
        model Part extends Base(r(a = 20)); Real x = r.c; end Part;
        model Whole
          parameter Data d(a = 3, b = 4); Part m(r = d); Part n(r(a = 7)); Part p;
        end Whole;
        """);
    checkValues("Whole", "m.x,n.x,p.x", "1", "7, 57, 70");
  }

  /** The modifiers of a function belong to the function which replaces another one. */
  @Test
  public void testModifiedFunction() {
    load("""
        model Laws
          function law input Real x; input Real a = 1; output Real y; algorithm y := a*x; end law;
          model Part replaceable function f = law; Real y = f(time); end Part;
          parameter Real p = 3; Part m; Part n(redeclare function f = law(a = p));
        end Laws;
        """);
    checkValues("Laws", "m.y,n.y", "1/2", "1/2, 3/2");
  }
}
