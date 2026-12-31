package org.matheclipse.model;

import org.junit.jupiter.api.Test;

/**
 * Statements which end a function early, functions that are only computed for numbers, algorithms
 * with <code>edge</code> and <code>change</code>, and parameters which initial equations determine.
 */
public class SystemModelAlgorithmTest extends ModelicaTestCase {

  @Test
  public void testReturnAndBreak() {
    load("""
        function first
          input Boolean b[:]; output Integer k;
        algorithm
          k := 0;
          for i in 1:size(b, 1) loop
            if b[i] then k := i; return; end if;
          end for;
        end first;
        function steps
          input Real x; output Real y;
        algorithm
          y := 0;
          for i in 1:4 loop
            if x < 0.5*i then break; end if;
            y := y + i;
          end for;
          if x > 1.6 then y := -y; return; end if;
          y := y + 100;
        end steps;
        model Early
          Real x(start = 0, fixed = true); Integer n = first({x > 2, x > 1, x > 0.5});
          Real y = steps(x);
        equation
          der(x) = 1;
        end Early;
        """);
    checkValues("Early", "n,y", "1/4", "0, 100");
    checkValues("Early", "n,y", "3/4", "3, 101");
    checkValues("Early", "n,y", "5/4", "2, 103");
    checkValues("Early", "n,y", "31/20", "2, 106");
    checkValues("Early", "n,y", "7/4", "2, -6");
    checkValues("Early", "n,y", "5/2", "1, -10");
  }

  /** The number of the steps depends on the argument. */
  @Test
  public void testLoopForNumbers() {
    load("""
        function newton
          input Real a; output Real x;
        protected
          Real d;
        algorithm
          x := a; d := 1;
          while abs(d) > 1e-10 loop
            d := (x*x - a)/(2*x); x := x - d;
          end while;
        end newton;
        model Root
          Real x(start = 1, fixed = true); Real y = newton(2 + x);
        equation
          der(x) = newton(x)/2;
        end Root;
        """);
    checkValues("Root", "x,y", "2", "(1+2/4)^2, Sqrt(2+(3/2)^2)");
  }

  @Test
  public void testEdge() {
    load("""
        model Edges
          Boolean u = sin(4*time - 1) > 0; Boolean y = edge(u); Boolean z;
          Integer k(start = 0, fixed = true), j(start = 0);
        equation
          when y then k = pre(k) + 1; end when;
        algorithm
          z := edge(u);
          if edge(u) then j := j + 1; end if;
        end Edges;
        """);
    checkValues("Edges", "k,j,y,z", "1/8", "0, 0, False, False");
    checkValues("Edges", "k,j,y,z", "1", "1, 1, False, False");
    checkValues("Edges", "k,j,y,z", "5/2", "2, 2, False, False");
  }

  /** The variables keep their values while <code>b</code> is false. */
  @Test
  public void testChange() {
    load("""
        model Changes
          Integer n = integer(floor(time)); Boolean b = time > 1.5;
          Integer m(start = 0), k(start = 5), h(start = 0, fixed = true);
        equation
          when change(n) then h = 10*pre(n) + n; end when;
        algorithm
          if change(n) and b then m := n + 10; end if;
        algorithm
          if b then k := n; end if;
        end Changes;
        """);
    checkValues("Changes", "m,k,h", "1/2", "0, 5, 0");
    checkValues("Changes", "m,k,h", "7/4", "0, 1, 1");
    checkValues("Changes", "m,k,h", "9/4", "12, 2, 12");
  }

  /** A register with a clock, whose branches use the value before the event. */
  @Test
  public void testRegister() {
    load("""
        model Register
          Integer clock = integer(floor(2*time)); Integer data = integer(floor(time)) + 3;
          Integer reset = if time > 2.2 then 1 else 0;
          Integer flag(start = 0), state[2](each start = 7), out[2];
        algorithm
          if change(clock) or change(reset) then
            if change(clock) then flag := if mod(clock, 2) == 1 then 1 else 2; end if;
            for i in 1:2 loop
              if reset == 1 then state[i] := 0;
              elseif flag == 1 then state[i] := i*data;
              elseif state[i] == 3 then break;
              end if;
            end for;
          end if;
          out := state;
        end Register;
        """);
    checkValues("Register", "flag,out[1],out[2]", "1/4", "0, 7, 7");
    checkValues("Register", "flag,out[1],out[2]", "3/4", "1, 3, 6");
    checkValues("Register", "flag,out[1],out[2]", "5/4", "2, 3, 6");
    checkValues("Register", "flag,out[1],out[2]", "7/4", "1, 4, 8");
    checkValues("Register", "flag,out[1],out[2]", "9/4", "2, 0, 0");
  }

  @Test
  public void testInitialParameters() {
    load("""
        function square input Real u; output Real y = u^2; algorithm end square;
        model Given
          parameter Integer n = 2; final parameter Real r[n](each fixed = false);
          final parameter Real q(fixed = false); final parameter Real t0(fixed = false);
          parameter Real t1 = t0 + 1; Real x(start = 1, fixed = true);
        initial equation
          if n > 1 then r = {2, q}; else r = {5}; end if;
          q = square(3); t0 = time;
        equation
          der(x) = -r[1]*x + (if time > t1 then r[2] else 0);
        end Given;
        """);
    checkValue("SystemModelSimulate(\"Given\", {1, 4})[\"x\", 3/2]", "E^(-1)");
    checkValue("SystemModelSimulate(\"Given\", {1, 4})[\"x\", 3]", "E^(-4)+9/2*(1-E^(-2))");
  }

  /** The size of <code>r</code> follows from its value, which uses components declared later. */
  @Test
  public void testSizeOfValue() {
    load("""
        block Button
          input Boolean r[:]; output Boolean y; output Integer n = size(r, 1);
          Boolean none[size(r, 1)] = not r;
        equation
          y = time > n and none[1];
        end Button;
        model Buttons
          Button a(r = {c.y, b.y}); Button b(r = {false, false, false}); Button c(r = {b.y});
          Real v[3] = cat(1, {time}, {1, 2});
        end Buttons;
        """);
    checkValues("Buttons", "a.n,b.n,c.n,a.y,b.y,c.y,v[1],v[3]", "5/2",
        "2, 3, 1, False, False, True, 5/2, 2");
  }

  /** The equation determines the inner variable, and the names in it mean the outer one. */
  @Test
  public void testInnerOuter() {
    load("""
        model Inside outer Real level; Real x = level; end Inside;
        model Middle
          inner outer Real level = 2*time + level; Inside i;
        end Middle;
        model Outside
          inner Real level = 1; Inside i; Middle m;
        end Outside;
        """);
    checkValues("Outside", "i.x,m.i.x", "3/2", "1, 4");
  }

  /** The first values, which the start sets, aren't changes. */
  @Test
  public void testChangeOfComputedValue() {
    load("""
        block Source
          parameter Integer first = 1; output Integer y;
        algorithm
          y := first;
          if time >= 0 then y := 4; end if;
          if time >= 1 then y := 2; end if;
        end Source;
        model Follow
          Source source; Integer s(start = 1, fixed = true); Integer n(start = 0, fixed = true);
          Integer last(start = 1, fixed = true);
        algorithm
          if change(source.y) and source.y == 2 then s := 3; end if;
        algorithm
          when {initial(), change(s) and not initial()} then
            n := pre(n) + 1; last := s;
          end when;
        end Follow;
        """);
    checkValues("Follow", "s,n,last", "1/2", "1, 1, 1");
    checkValues("Follow", "s,n,last", "3/2", "3, 2, 3");
  }

  /** The statements behind a <code>break</code> don't count, also if one of them is a return. */
  @Test
  public void testReturnAfterBreak() {
    load("""
        function bounded
          input Real u; output Real y;
        algorithm
          y := 1;
          for i in 1:3 loop
            y := y + i;
            if u > 2 then break; end if;
            if u > 1 then y := -y; return; end if;
          end for;
          y := 10*y;
        end bounded;
        model Bounded
          Real y = bounded(time); Integer n = integer(floor(time)); Integer k;
        algorithm
          k := 1;
          for i in 1:2 loop
            if n > 1 then break; end if;
            if n > 0 then k := 5; return; end if;
          end for;
          k := k + 1;
        end Bounded;
        """);
    checkValues("Bounded", "y,k", "1/2", "70, 2");
    checkValues("Bounded", "y,k", "3/2", "-2, 5");
    checkValues("Bounded", "y,k", "5/2", "20, 2");
  }

  /** The number of the steps isn't known, but it is never larger than the array. */
  @Test
  public void testLoopUpToVariable() {
    load("""
        function first
          input Integer n; input Real v[3]; output Real s;
        protected
          Integer i;
        algorithm
          i := 1; s := 0;
          while i <= n loop s := s + v[i]; i := i + 1; end while;
        end first;
        function limited
          input Integer n; input Real v[3]; output Real s;
        algorithm
          s := 0;
          for i in 1:9 loop
            if i > n then break; end if;
            s := s + v[i];
          end for;
        end limited;
        model Sums
          Integer n = integer(floor(time)) + 1; Real a = first(n, {2, 3, 7});
          Real b = limited(n, {1, 10, 100});
        end Sums;
        """);
    checkValues("Sums", "a,b", "1/2", "2, 1");
    checkValues("Sums", "a,b", "3/2", "5, 11");
    checkValues("Sums", "a,b", "5/2", "12, 111");
  }

  /** A function which is only computed for numbers is applied to each element. */
  @Test
  public void testArrayOfNumericCalls() {
    load("""
        function rest
          input Integer n; output Integer r;
        algorithm
          r := n;
          while r > 3 loop r := r - 3; end while;
        end rest;
        model Rests
          Integer n[2] = {integer(floor(4*time)), 8}; Integer r[2] = rest(n);
        end Rests;
        """);
    checkValues("Rests", "r[1],r[2]", "1/2", "2, 2");
    checkValues("Rests", "r[1],r[2]", "9/8", "1, 2");
  }

  /** A condition of the event, which an equation determines, was false before it. */
  @Test
  public void testEdgeOfEquationInEvent() {
    load("""
        model Starts
          Boolean b = time > 1; Boolean c = edge(b); Boolean d = time < 1;
          Integer k(start = 0, fixed = true), m(start = 0, fixed = true), n(start = 0, fixed = true);
        equation
          when {b, time > 2} then k = if c then 10 else 20; end when;
          when {time > 1, edge(b), time > 2} then m = if edge(b) then 3 else 4; end when;
          when {not d, time > 2} then n = if pre(d) then 5 else if pre(c) then 6 else 7; end when;
        end Starts;
        """);
    checkValues("Starts", "k,m,n", "3/2", "10, 3, 5");
    checkValues("Starts", "k,m,n", "5/2", "20, 4, 7");
  }

  /** A parameter which stays an unknown is one for the initial equations of others, too. */
  @Test
  public void testInitialValueOfUnknownParameter() {
    load("""
        model Root
          parameter Real q(fixed = false, start = 2);
        initial equation
          q*q = 9;
        end Root;
        model Twice
          extends Root; parameter Real p(fixed = false); Real x(start = 0, fixed = true);
        initial equation
          p = 2*q;
        equation
          der(x) = p;
        end Twice;
        model Both
          parameter Real q(fixed = false); parameter Real p(fixed = false);
          Real x(start = 0, fixed = true);
        initial equation
          q*q = 9; p = 2*q;
        equation
          der(x) = p;
        end Both;
        model Around Both a(q(start = 2)); Twice b; end Around;
        model Derived extends Both(q(start = -2)); end Derived;
        """);
    checkValues("Around", "a.x,b.x", "1", "6, 6");
    checkValues("Derived", "x", "1", "-6");
  }

  /** The start value counts if the branch with an equation isn't used. */
  @Test
  public void testInitialValueInOtherBranch() {
    load("""
        model Choice
          parameter Boolean c = false; parameter Real q = 2;
          parameter Real p(fixed = false, start = 4); parameter Real r[2](each fixed = false);
          Real x(start = 0, fixed = true);
        initial equation
          if c then p = q; r = {q, 1}; end if;
        equation
          der(x) = p + r[1];
        end Choice;
        """);
    checkValues("Choice", "x", "1", "4");
    checkValue("SystemModelSimulate(\"Choice\", 2, <|\"ParameterValues\" -> {\"c\" -> True}|>)[\"x\", 1]",
        "4");
    checkValue("SystemModelSimulate(\"Choice\", 2, <|\"ParameterValues\" -> {\"p\" -> 7}|>)[\"x\", 1]",
        "7");
  }

  @Test
  public void testInitialParameterAsResult() {
    load("""
        model Later
          parameter Real a = 1; parameter Real p(fixed = false); Real x(start = 0, fixed = true);
        initial equation
          p = time + 2*a;
        equation
          der(x) = p;
        end Later;
        """);
    checkValue("SystemModelParametricSimulate(\"Later\", \"p\", {1, 3}, {\"a\"})[4][2]", "9");
    checkValue("SystemModelSimulate(\"Later\", {\"p\"}, {1, 3})[\"p\", 2]", "3");
  }

  /** The names of a model may end like the ones which are made for elements inside. */
  @Test
  public void testNamesLikeInnerElements() {
    load("""
        model Room
          outer Real T; outer Real g_inner; Real T_inner(start = 2, fixed = true);
        equation
          der(T_inner) = T + g_inner;
        end Room;
        model House
          inner Real T = 1; inner Real g_inner = 3; Room c;
        end House;
        """);
    checkValues("House", "c.T_inner,T,g_inner", "1", "6, 1, 3");
  }

  /** The element which gets a value depends on a variable. */
  @Test
  public void testAssignmentToVariableElement() {
    load("""
        model Buffer
          Real b[3]; Integer k(start = 0); Real y;
        algorithm
          when sample(0.5, 0.5) then
            k := pre(k) + 1; y := 10*time; if k <= 3 then b[k] := y; end if;
          end when;
        end Buffer;
        """);
    checkValues("Buffer", "k,b[1],b[2],b[3]", "1/4", "0, 0, 0, 0");
    checkValues("Buffer", "k,b[1],b[2],b[3]", "5/4", "2, 5, 10, 0");
    checkValues("Buffer", "k,b[1],b[2],b[3]", "9/4", "4, 5, 10, 15");
  }

  @Test
  public void testVariableElementInFunction() {
    load("""
        model Unit
          function digits
            input Integer n; output Real r; protected Real a[3];
          algorithm
            a := {0, 0, 0}; a[n] := 5; r := a[1] + 10*a[2] + 100*a[3];
          end digits;
          Integer k(start = 1); Real y = digits(k);
        equation
          when sample(0.5, 0.5) then k = if pre(k) >= 3 then 1 else pre(k) + 1; end when;
        end Unit;
        """);
    checkValues("Unit", "k,y", "3/4", "2, 50");
    checkValues("Unit", "k,y", "7/4", "1, 5");
  }

  /** A function whose loop ends at a computed number gives an array. */
  @Test
  public void testArrayOfNumericFunction() {
    load("""
        model Halves
          function halve
            input Real x; output Real r[2];
          protected
            Real a; Integer n;
          algorithm
            a := x; n := 0;
            while a > 1 loop a := a/2; n := n + 1; end while;
            r := {a, n};
          end halve;
          Real y[2];
        equation
          y = halve(10 + time);
        end Halves;
        """);
    checkValues("Halves", "y[1],y[2]", "1", "11/16, 4");
  }
}
