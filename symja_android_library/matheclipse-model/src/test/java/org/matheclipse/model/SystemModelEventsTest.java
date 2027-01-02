package org.matheclipse.model;

import org.junit.jupiter.api.Test;

/** Events at the same time, and the values <code>pre(x)</code> before them. */
public class SystemModelEventsTest extends ModelicaTestCase {

  @Test
  public void testExchangedValues() {
    load("""
        model Swap
          discrete Real a(start = 1, fixed = true);
          discrete Real b(start = 2, fixed = true);
        equation
          when sample(1, 1) then
            a = pre(b);
          end when;
          when sample(1, 1) then
            b = pre(a);
          end when;
        end Swap;
        """);
    checkValues("Swap", "a,b", "1/2", "1, 2");
    checkValues("Swap", "a,b", "3/2", "2, 1");
    checkValues("Swap", "a,b", "5/2", "1, 2");
  }

  /** The mean over a period starts anew when the next pulse does. */
  @Test
  public void testPulseWithMean() {
    load("""
        model Pulses
          Real y;
          Real t0(start = 0, fixed = true);
          Integer n(start = 0, fixed = true);
          Real x(start = 0, fixed = true);
          Real m(start = 0, fixed = true);
        equation
          when integer(time/0.02) > pre(n) then
            n = pre(n) + 1;
            t0 = time;
          end when;
          y = if time < t0 + 0.01 then 1 else 0;
          der(x) = y;
          when sample(0.02, 0.02) then
            m = pre(x)*50;
            reinit(x, 0);
          end when;
        end Pulses;
        """);
    check("SystemModelSimulate(\"Pulses\", 0.2)[{\"y\",\"n\",\"m\"}, {0.025,0.095,0.185}]",
        "{{1.0,0.0,1.0},{1,4,9},{0.5,0.5,0.5}}");
  }

  /** <code>q</code> depends on its own last value through two other variables. */
  @Test
  public void testLastValueInALoop() {
    load("""
        model Loop
          Boolean s;
          Boolean r;
          Boolean q;
          Boolean p;
          Boolean o;
        initial equation
          pre(q) = false;
        equation
          s = time > 1 and time < 1.5;
          r = time > 2;
          p = pre(q);
          o = s or p;
          q = o and not r;
        end Loop;
        """);
    checkValues("Loop", "q,p", "1/2", "False, False");
    checkValues("Loop", "q,p", "6/5", "True, True");
    checkValues("Loop", "q,p", "9/5", "True, True");
    checkValues("Loop", "q,p", "5/2", "False, False");
  }

  /** The timer starts at the same event at which the step becomes active. */
  @Test
  public void testTwoSteps() {
    load("""
        model Steps
          Boolean a;
          Boolean b;
          Boolean goB;
          Boolean goA;
          Real ta(start = 0, fixed = true);
          Real tb(start = 0, fixed = true);
        initial equation
          pre(a) = true;
          pre(b) = false;
        equation
          when pre(a) then
            ta = time;
          end when;
          when pre(b) then
            tb = time;
          end when;
          goB = pre(a) and time >= ta + 1;
          goA = pre(b) and time >= tb + 0.5;
          a = goA or pre(a) and not goB;
          b = goB or pre(b) and not goA;
        end Steps;
        """);
    checkValues("Steps", "a,b", "1/2", "True, False");
    checkValues("Steps", "a,b", "5/4", "False, True");
    checkValues("Steps", "a,b", "2", "True, False");
    checkValues("Steps", "a,b", "11/4", "False, True");
  }

  /** The condition is the opposite one again and again, at the same value. */
  @Test
  public void testTimerOfACondition() {
    load("""
        model Timer
          Boolean u = sin(5*time) < 0;
          Real start(start = 0, fixed = true);
          Real y = if u then time - start else 0;
        equation
          when u then
            start = time;
          end when;
        end Timer;
        """);
    checkValues("Timer", "y", "1/2", "0");
    checkValues("Timer", "y", "1", "1 - Pi/5");
    checkValues("Timer", "y", "2", "2 - 3*Pi/5");
  }

  /** The derivative of <code>abs(x)</code> has a value. */
  @Test
  public void testDerivativeOfAbs() {
    load("""
        model Slope
          Real x(start = -1, fixed = true);
          Real y = abs(x);
          Real z = der(y);
        equation
          der(x) = 1;
        end Slope;
        """);
    checkValues("Slope", "y,z", "1/2", "1/2, -1");
    checkValues("Slope", "y,z", "2", "1, 1");
  }

  /** <code>b</code> is the new value of another event at the same time, <code>pre(b)</code> the old one. */
  @Test
  public void testNewValueOfAnotherEvent() {
    load("""
        model Pair
          Real x(start = 0, fixed = true);
          discrete Real a(start = 0, fixed = true);
          discrete Real b(start = 0, fixed = true);
        equation
          der(x) = 1;
          when sample(1, 1) then
            b = pre(b) + 1;
          end when;
          when sample(1, 1) then
            a = 10*b + 100*pre(b);
          end when;
        end Pair;
        """);
    checkValues("Pair", "a,b", "1/2", "0, 0");
    checkValues("Pair", "a,b", "3/2", "10, 1");
    checkValues("Pair", "a,b", "5/2", "120, 2");
  }

  /** The order of the equations doesn't matter, nor whether the events are found or known before. */
  @Test
  public void testNewValueOfALaterEquation() {
    load("""
        model Late
          Real x(start = 0, fixed = true);
          discrete Real a(start = 0, fixed = true);
          discrete Real b(start = 0, fixed = true);
        equation
          der(x) = 1;
          when time > 1 then
            a = 10*b + pre(b);
          end when;
          when x > 1 then
            b = 5;
          end when;
        end Late;
        """);
    checkValues("Late", "a,b", "2", "50, 5");
  }

  @Test
  public void testEventsAtTheStart() {
    load("""
        model First
          Real x(start = 0, fixed = true);
          discrete Real a(start = 0, fixed = true);
          discrete Real b(start = 0, fixed = true);
          discrete Real c(start = 0, fixed = true);
        equation
          der(x) = 1;
          when sample(0, 1) then
            a = 10*b + pre(c);
          end when;
          when sample(0, 1) then
            b = pre(b) + 1;
          end when;
          when sample(0, 1) then
            c = a + pre(b);
            reinit(x, 0);
          end when;
        end First;
        """);
    checkValues("First", "a,b,c,x", "1/2", "10, 1, 10, 1/2");
    // a == 10*2+10, c == 30+1
    checkValues("First", "a,b,c,x", "3/2", "30, 2, 31, 1/2");
  }

  @Test
  public void testSensitivityOfEventsAtTheSameTime() {
    load("""
        model Meter
          parameter Real k = 2;
          Real x(start = 0, fixed = true);
          discrete Real a(start = 0, fixed = true);
          discrete Real b(start = 0, fixed = true);
        equation
          der(x) = k;
          when sample(1, 1) then
            b = k + pre(b);
          end when;
          when sample(1, 1) then
            a = 10*b;
            reinit(x, 0);
          end when;
        end Meter;
        """);
    checkValues("Meter", "a,b,x", "5/2", "40, 4, 1");
    evaluator.eval("s = SystemModelSimulateSensitivity(\"Meter\", 3, {\"k\"})");
    checkValue("s[{{\"a\", \"k\"}}, 2.5]", "20");
    checkValue("s[{{\"b\", \"k\"}}, 2.5]", "2");
    checkValue("s[{{\"x\", \"k\"}}, 2.5]", "1/2");
  }

  /** The variable which may keep its last value is also alone on a side of other equations. */
  @Test
  public void testLastValueInOtherEquations() {
    load("""
        model Latch
          Integer k(start = 1);
          Real y;
          Real x(start = 0, fixed = true);
          Real z(start = 0, fixed = true);
        equation
          2*y = k;
          k = if x > 1 then -1 elseif x < 0 then 1 else pre(k);
          der(x) = k;
          der(z) = y;
        end Latch;
        """);
    checkValues("Latch", "x,z,y", "1/2", "1/2, 1/4, 1/2");
    checkValues("Latch", "x,z,y", "3/2", "1/2, 1/4, -1/2");
    checkValues("Latch", "x,z,y", "5/2", "1/2, 1/4, 1/2");
  }

  /** A parameter in a part of a condition doesn't change the equations. */
  @Test
  public void testVariedParameterInAnEvent() {
    load("""
        package Var
          model A
            parameter Real k = 1;
            discrete Real n(start = 0, fixed = true);
            Real x(start = 0, fixed = true);
          equation
            der(x) = 1;
            when x > 1 and k > 0 then
              n = k;
            end when;
          end A;
          model B
            parameter Real k = 1;
            Integer n(start = 0, fixed = true);
          equation
            when sample(1, 1) and k > 0 then
              n = pre(n) + 1;
            end when;
          end B;
        end Var;
        """);
    checkParametric("Var.A", "n", "2", "2", "2");
    checkParametric("Var.A", "n", "-2", "2", "0");
    checkParametric("Var.B", "n", "1", "2.5", "2");
    checkParametric("Var.B", "n", "-1", "2.5", "0");
  }

  private void checkEvents(String variables, String equations, String expected) {
    evaluator.eval("CreateSystemModel(\"Events\", {x'(t)==1, x(0)==0, " + equations
        + "}, t, <|\"DiscreteVariables\"->{n,m}|>)");
    check("Chop(SystemModelSimulate(\"Events\", 2)[{" + variables + "}, 1.45]-" + expected
        + ", 10^-6)", "{0,0}");
  }

  /** The action of an event which another event sets off starts from the new values. */
  @Test
  public void testCascadeFromEquations() {
    checkEvents("\"n\",\"m\"", "n(0)==0, m(0)==1, WhenEvent(x(t)>1, n(t)->3), "
        + "WhenEvent(n(t)>1.5, m(t)->m(t)+n(t))", "{3,4}");
    // through an algebraic variable
    checkEvents("\"n\",\"m\"", "n(0)==0, m(0)==1, y(t)==2*n(t)+x(t), WhenEvent(x(t)>1, n(t)->3), "
        + "WhenEvent(n(t)>1.5, m(t)->y(t))", "{3,7}");
    // an event sees the old values of the variables which it sets itself
    checkEvents("\"n\",\"m\"",
        "n(0)==0, m(0)==1, WhenEvent(x(t)>1, {n(t)->m(t)+2, m(t)->n(t)+5})", "{3,5}");
    // with a state which the first event resets
    checkEvents("\"v\",\"m\"", "n(0)==0, m(0)==0, v'(t)==0, v(0)==2, "
        + "WhenEvent(x(t)>1, {v(t)->1/4, n(t)->3}), WhenEvent(n(t)>2, m(t)->v(t)+n(t))",
        "{1/4,13/4}");
    checkEvents("\"v\",\"m\"", "n(0)==0, m(0)==0, v'(t)==0, v(0)==2, "
        + "WhenEvent(x(t)>1, v(t)->1/4), WhenEvent(v(t)<1/2, {m(t)->v(t)+1, n(t)->1})",
        "{1/4,5/4}");
  }

  /** Of two events at the same time the second one in the list sees the values of the first one. */
  @Test
  public void testEventsAtTheSameTimeFromEquations() {
    checkEvents("\"n\",\"m\"", "n(0)==0, m(0)==1, WhenEvent(Mod(t,1)==0, n(t)->n(t)+1), "
        + "WhenEvent(Mod(t,1/2)==0, m(t)->m(t)+n(t))", "{1,2}");
    checkEvents("\"n\",\"m\"", "n(0)==0, m(0)==1, WhenEvent(Mod(t,1/2)==0, m(t)->m(t)+n(t)), "
        + "WhenEvent(Mod(t,1)==0, n(t)->n(t)+1)", "{1,1}");
  }

  /** <code>reinit</code> acts after all events; what it sets off comes later. */
  @Test
  public void testValuesBeforeAnEventAfterReset() {
    String start = "Real x(start = 0, fixed = true); Real v(start = 2, fixed = true); "
        + "discrete Real n(start = 0, fixed = true); discrete Real m(start = 0, fixed = true); "
        + "equation der(x) = 1; der(v) = 0; when x > 1 then n = 3; reinit(v, 0.25); end when; ";
    evaluator.eval("ImportString(\"model Later " + start
        + "when v < 0.5 then m = pre(v)+10*pre(n); end when; end Later;\", \"MO\")");
    check("SystemModelSimulate(\"Later\", 2)[{\"n\",\"m\"}, 1.45]", "{3.0,30.25}");
    evaluator.eval("ImportString(\"model Together " + start
        + "when n > 2 then m = v+10*pre(n); end when; end Together;\", \"MO\")");
    check("SystemModelSimulate(\"Together\", 2)[{\"n\",\"m\"}, 1.45]", "{3.0,2.0}");
  }

  /** A <code>when</code> of a derivative counts a zero once, also next to a clock of samples. */
  @Test
  public void testDerivativeNextToSamples() {
    evaluator.eval("ImportString(\"model Turns Real x(start = 0, fixed = true); "
        + "Integer n(start = 0, fixed = true); Integer k(start = 0, fixed = true); "
        + "equation der(x) = cos(3*time); when sample(0, 0.1) then k = pre(k)+1; end when; "
        + "when der(x) < 0 then n = pre(n)+1; end when; end Turns;\", \"MO\")");
    check("SystemModelSimulate(\"Turns\", 1)[{\"n\",\"k\"}, {0.45, 0.55, 0.95}]",
        "{{0,1,1},{5,6,10}}");
  }

  /** Two variables change together after the event which makes the condition of both true. */
  @Test
  public void testChangesOfTruthValues() {
    load("model Handover Boolean a, na, b, nb, stop, fire, run; initial equation pre(na) = true; "
        + "pre(nb) = false; pre(run) = true; pre(stop) = false; algorithm when pre(stop) then "
        + "run := false; end when; equation when time > 1 then stop = true; end when; "
        + "fire = stop and a; a = pre(na); na = a and not fire; b = pre(nb); "
        + "nb = fire or b and not run; end Handover;");
    checkValues("Handover", "a,b", "0.5", "True, False");
    checkValues("Handover", "a,b", "2", "False, True");
  }

  /** At a time a Boolean variable is True or False, and a number is a machine number. */
  @Test
  public void testFormOfValues() {
    load("model Forms Real x(start = 0, fixed = true); Real s = time^2; Boolean b = x > 1; "
        + "Boolean c[2] = {time > 1/2, time > 3/2}; discrete Boolean d(start = true, fixed = true); "
        + "parameter Boolean p = true; equation der(x) = 2; when time > 1 then d = false; "
        + "end when; end Forms;");
    evaluator.eval("sim = SystemModelSimulate(\"Forms\", 2)");
    check("sim(\"b\", 1/4)", "False");
    check("sim(\"b\", {1/4, 1})", "{False,True}");
    check("sim({\"b\", \"d\", \"p\", \"s\"}, 3/2)", "{True,False,True,2.25}");
    check("sim(\"c\", 1)", "{True,False}");
    check("sim(\"c[2]\", 2)", "True");
    check("Select(sim(\"VariableValues\", 3/4), !NumberQ(#[[2]])&)", //
        "{b->True,c[1]->True,c[2]->False,d->True}");
    check("{sim(\"d\")[3/2], sim(\"d\")[{1/2, 3/2}], sim(\"c\")[1]}",
        "{False,{True,False},{True,False}}");
    check("(\"b\" /. sim(\"VariableValues\"))[3/2]", "True");
    check("Union(sim(\"RawData\", \"b\")[[1, All, 2]])", "{False,True}");
    // the plot shows 0 and 1
    check("FreeQ(SystemModelPlot(sim, {\"b\"}), _Line)", "False");
  }

  /** An Integer variable or parameter has integers as values, a Real parameter machine numbers. */
  @Test
  public void testFormOfIntegers() {
    load("model Counts Real x(start = 0, fixed = true); Integer n(start = 4, fixed = true); "
        + "Integer m[2] = {n, 2*n}; parameter Integer k = 3; parameter Real a = 7; "
        + "parameter Real c[2] = {1, 1/2}; type Level = enumeration(low, high); "
        + "parameter Level l = Level.high; equation der(x) = 1; "
        + "when x > 1 then n = pre(n) + k; end when; end Counts;");
    evaluator.eval("sim = SystemModelSimulate(\"Counts\", 2)");
    check("sim({\"n\", \"k\", \"a\", \"l\", \"c[2]\"}, 3/2)", "{7,3,7.0,2,0.5}");
    check("sim(\"n\", {1/2, 3/2})", "{4,7}");
    check("sim(\"m\", 3/2)", "{7,14}");
    check("{sim(\"n\")[3/2], sim(\"k\"), sim(\"a\")}", "{7,3,7.0}");
    check("sim(\"ParameterValues\")", "{k->3,a->7.0,c[1]->1.0,c[2]->0.5,l->2}");
    check("Union(sim(\"RawData\", \"n\")[[1, All, 2]])", "{4,7}");
  }

  /**
   * <code>change(x)</code> and <code>edge(b)</code> together with other conditions. The numbers
   * were calculated with OpenModelica.
   */
  @Test
  public void testChangeWithOtherConditions() {
    load("model Counts Integer n(start = 0, fixed = true); Real x(start = 0, fixed = true); "
        + "Boolean b = sin(6*time) > 0; Boolean late = time > 2.3; "
        + "Integer up(start = 0, fixed = true); Integer sum(start = 0, fixed = true); "
        + "Integer both(start = 0, fixed = true); Integer list(start = 0, fixed = true); "
        + "Integer rise(start = 0, fixed = true); Integer low(start = 0, fixed = true); "
        + "equation der(x) = 1; when sample(0.25, 0.25) then n = pre(n)+1; end when; "
        + "when change(n) and b then up = pre(up)+1; end when; "
        + "when change(n) and x > 1 then sum = pre(sum)+n; end when; "
        + "when late or (change(b) and pre(n) > 2) then both = pre(both)+1; end when; "
        + "when {change(n) and b, late, n > 3} then list = pre(list)+1; end when; "
        + "when edge(b) and n > 2 then rise = pre(rise)+n; end when; "
        + "when not b and change(n) and not late then low = n; end when; end Counts;");
    evaluator.eval("sim = SystemModelSimulate(\"Counts\", 3)");
    String times = ", {0.1,0.3,0.6,0.8,1.1,1.3,1.6,1.8,2.1,2.4,2.6,2.9})";
    check("sim(\"up\"" + times, "{0,1,2,2,2,3,4,4,4,5,6,6}");
    check("sim(\"sum\"" + times, "{0,0,0,0,0,5,11,18,26,35,45,56}");
    check("sim(\"both\"" + times, "{0,0,0,0,1,1,2,2,3,4,4,4}");
    check("sim(\"list\"" + times, "{0,1,2,2,3,4,5,5,5,7,8,8}");
    check("sim(\"rise\"" + times, "{0,0,0,0,4,4,4,4,12,12,12,12}");
    check("sim(\"low\"" + times, "{0,0,0,3,4,4,4,7,8,8,8,8}");
  }

  /** An equation keeps its last value until such a condition holds. */
  @Test
  public void testLastValueUntilAChange() {
    load("model Keeps Integer n(start = 0, fixed = true); Boolean b = sin(6*time) > 0; "
        + "Boolean q(start = false, fixed = true); Integer m(start = 0, fixed = true); equation "
        + "when sample(0.25, 0.25) then n = pre(n)+1; end when; "
        + "q = if edge(b) and n > 2 then true elseif change(n) and n > 5 then false else pre(q); "
        + "m = if edge(b) and n > 2 then 7 else pre(m); end Keeps;");
    evaluator.eval("sim = SystemModelSimulate(\"Keeps\", 3)");
    String times = ", {0.1,0.3,0.6,0.8,1.1,1.3,1.6,1.8,2.1,2.4,2.6,2.9})";
    check("Boole(sim(\"q\"" + times + ")", "{0,0,0,0,1,1,0,0,1,0,0,0}");
    check("sim(\"m\"" + times, "{0,0,0,0,7,7,7,7,7,7,7,7}");
  }

  /** The state only gets another value if the other condition holds. */
  @Test
  public void testReinitWithOtherCondition() {
    load("model Back Integer n(start = 0, fixed = true); Boolean b = sin(6*time) > 0; "
        + "Real x(start = 0, fixed = true); equation der(x) = 1; "
        + "when sample(0.25, 0.25) then n = pre(n)+1; end when; "
        + "when change(n) and b then reinit(x, 0); end when; end Back;");
    check("Round(100*SystemModelSimulate(\"Back\", 3)[\"x\", "
        + "{0.1,0.3,0.6,0.8,1.1,1.3,1.6,1.8,2.1,2.4,2.6,2.9}])", //
        "{10,5,10,30,60,5,10,30,60,15,10,40}");
  }

  @Test
  public void testChangeInABranch() {
    load("model Branches Integer n(start = 0, fixed = true); Integer c(start = 0, fixed = true); "
        + "equation when sample(0.25, 0.25) then n = pre(n)+1; end when; "
        + "when change(n) and n > 2 then c = 1; elsewhen time > 2 then c = 2; end when; "
        + "end Branches;");
    checkError("an event of Branches contains edge or change as a part of another condition, and "
        + "another branch or terminate", "Branches");
  }

  /** Two conditions with further ones at the same time, of which only the second one holds. */
  @Test
  public void testConditionsAtTheSameTime() {
    load("model Pairs Integer n(start = 0, fixed = true); "
        + "Integer m(start = 0, fixed = true); Boolean late = time > 0.9; "
        + "Boolean b = sin(5*time + 0.3) > 0; "
        + "Integer either(start = 0, fixed = true); Integer list(start = 0, fixed = true); "
        + "Integer last(start = 0, fixed = true); "
        + "equation when sample(0.25, 0.25) then n = pre(n)+1; end when; "
        + "when sample(0.5, 0.5) then m = pre(m)+1; end when; "
        + "when change(n) and not late or change(m) and late then either = pre(either)+1; end "
        + "when; "
        + "when {change(n) and not late, change(m) and late} then list = pre(list)+m; end "
        + "when; "
        + "last = if change(n) and b and n < 9 or change(m) and late then n else pre(last); "
        + "end Pairs;");
    evaluator.eval("sim = SystemModelSimulate(\"Pairs\", 3)");
    String times = ", {0.1,0.3,0.6,0.8,1.1,1.3,1.6,1.8,2.1,2.4,2.6,2.9})";
    check("sim(\"either\"" + times, "{0,1,2,3,4,4,5,5,6,6,7,7}");
    check("sim(\"list\"" + times, "{0,0,1,2,4,4,7,7,11,11,16,16}");
    check("sim(\"last\"" + times, "{0,1,2,2,4,5,6,7,8,8,10,10}");
  }

  /** <code>pre(b)</code> is the value before the event, also with a further condition. */
  @Test
  public void testValueBeforeWithOtherCondition() {
    load("model Before Integer n(start = 0, fixed = true); Real x(start = 0, fixed = true); "
        + "Boolean g = x > 0.4 and x < 1.7; Boolean b = sin(5*time + 0.3) > 0; "
        + "Integer rise(start = 0, fixed = true); Integer fall(start = 0, fixed = true); "
        + "Integer both(start = 0, fixed = true); Integer guard(start = 0, fixed = true); "
        + "equation der(x) = 1; when sample(0.25, 0.25) then n = pre(n)+1; end when; "
        + "when edge(g) and n > 0 then rise = pre(rise) + (if pre(g) then 1 else 10) + (if g "
        + "then 100 else 1000); end when; "
        + "when not g and pre(g) and n > 1 then fall = pre(fall) + (if pre(g) then 1 else 10) "
        + "+ (if g then 100 else 1000); end when; "
        + "when change(b) and n > 2 then both = pre(both) + (if pre(b) then 1 else 10) + (if b "
        + "then 100 else 1000); end when; "
        + "when edge(g) and not pre(g) and n > 0 then guard = pre(guard)+1; end when; "
        + "end Before;");
    evaluator.eval("sim = SystemModelSimulate(\"Before\", 3)");
    String times = ", {0.1,0.3,0.6,0.8,1.1,1.3,1.6,1.8,2.1,2.4,2.6,2.9})";
    check("sim(\"rise\"" + times, "{0,0,110,110,110,110,110,110,110,110,110,110}");
    check("sim(\"fall\"" + times, "{0,0,0,0,0,0,0,1001,1001,1001,1001,1001}");
    check("sim(\"both\"" + times, "{0,0,0,0,0,110,110,110,1111,1111,1221,1221}");
    check("sim(\"guard\"" + times, "{0,0,1,1,1,1,1,1,1,1,1,1}");
  }

  /** A sample and a change at the same time, and <code>sample</code> in a value. */
  @Test
  public void testSampleWithChange() {
    load("model Samples Integer n(start = 0, fixed = true); Boolean late = time > 0.9; "
        + "Integer both(start = 0, fixed = true); Integer more(start = 0, fixed = true); "
        + "Integer last(start = 0, fixed = true); Integer value(start = 0, fixed = true); "
        + "equation when sample(0.25, 0.25) then n = pre(n)+1; end when; "
        + "when sample(0.5, 0.5) and change(n) then both = pre(both)+1; end when; "
        + "when change(n) and (sample(0.5, 0.5) or sample(0.75, 1)) and late then more = n; "
        + "end when; "
        + "last = if sample(0.5, 0.5) and change(n) and n > 3 then n else pre(last); "
        + "when change(n) then value = pre(value) + (if sample(0.5, 0.5) then 1 else 100); end "
        + "when; "
        + "end Samples;");
    evaluator.eval("sim = SystemModelSimulate(\"Samples\", 3)");
    String times = ", {0.1,0.3,0.6,0.8,1.1,1.3,1.6,1.8,2.1,2.4,2.6,2.9})";
    check("sim(\"both\"" + times, "{0,0,1,1,2,2,3,3,4,4,5,5}");
    check("sim(\"more\"" + times, "{0,0,0,0,4,4,6,7,8,8,10,11}");
    check("sim(\"last\"" + times, "{0,0,0,0,4,4,6,6,8,8,10,10}");
    check("sim(\"value\"" + times, "{0,100,101,201,202,302,303,403,404,504,505,605}");
  }

  /** <code>edge(b)</code> with another condition as a part of <code>or</code>. */
  @Test
  public void testEdgesInAlternatives() {
    load("model Edges Integer n(start = 0, fixed = true); "
        + "Boolean p = time > 1.05; Boolean q = time > 1.05; Boolean r = time > 2.15; "
        + "Integer one(start = 0, fixed = true); Integer two(start = 0, fixed = true); Integer "
        + "same(start = 0, fixed = true); "
        + "equation when sample(0.25, 0.25) then n = pre(n)+1; end when; "
        + "when edge(p) and n > 2 or edge(r) then one = pre(one)+n; end when; "
        + "when edge(p) and n > 9 or edge(r) and n > 3 then two = pre(two)+n; end when; "
        + "when edge(p) and edge(q) or edge(r) and n > 2 then same = pre(same)+n; end when; "
        + "end Edges;");
    evaluator.eval("sim = SystemModelSimulate(\"Edges\", 3)");
    String times = ", {0.1,0.3,0.6,0.8,1.1,1.3,1.6,1.8,2.1,2.4,2.6,2.9})";
    check("sim(\"one\"" + times, "{0,0,0,0,4,4,4,4,4,12,12,12}");
    check("sim(\"two\"" + times, "{0,0,0,0,0,0,0,0,0,8,8,8}");
    check("sim(\"same\"" + times, "{0,0,0,0,4,4,4,4,4,12,12,12}");
  }
}
