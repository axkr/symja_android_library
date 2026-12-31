package org.matheclipse.model;

import org.junit.jupiter.api.Test;

/** Expandable connectors, whose elements follow from the connections. */
public class SystemModelBusTest extends ModelicaTestCase {

  private static final String PARTS = """
      package Bu
        connector RealInput = input Real; connector RealOutput = output Real;
        connector BooleanInput = input Boolean; connector BooleanOutput = output Boolean;
        connector Pin Real v; flow Real i; end Pin;
        expandable connector Bus end Bus;
        expandable connector SubBus Real level; Boolean isOn; end SubBus;
        expandable connector MainBus Real speed; Real unused; SubBus sub; end MainBus;
        block Source parameter Real k = 1; RealOutput y; equation y = k*time; end Source;
        block Double RealInput u; RealOutput y; equation y = 2*u; end Double;
        block Level RealInput u; BooleanOutput y; equation y = u > 2; end Level;
        block Gate
          RealInput u; BooleanInput isOpen; RealOutput y;
        equation
          y = if isOpen then u else 0;
        end Gate;
        block Sum parameter Integer n = 1; RealInput u[n]; Real y; equation y = sum(u); end Sum;
        model Resistor
          Pin p, n; parameter Real R = 2;
        equation
          p.i + n.i = 0; p.v - n.v = R*p.i;
        end Resistor;
        model Battery Pin p; equation p.v = 5; end Battery;
        model Ground Pin p; equation p.v = 0; end Ground;
      end Bu;
      """;

  @Test
  public void testComponentsShareABus() {
    load(PARTS);
    load("""
        model Shared
          model Plant
            Bu.Bus bus; Bu.Double d;
          equation
            connect(bus.command, d.u); connect(d.y, bus.state);
          end Plant;
          model Controller
            Bu.Bus bus; Bu.Source s; Bu.Sum m; Real sum;
          equation
            connect(s.y, bus.command); connect(bus.state, m.u[1]); sum = bus.command + bus.state;
          end Controller;
          Bu.Bus bus; Plant plant; Controller controller;
        equation
          connect(plant.bus, bus); connect(bus, controller.bus);
        end Shared;
        """);
    checkValues("Shared", "controller.sum,controller.m.y,plant.bus.command,bus.state", "3/2",
        "9/2, 3, 3/2, 3");
  }

  @Test
  public void testNestedBus() {
    load(PARTS);
    load("""
        model Nested
          Bu.MainBus bus; Bu.Source s; Bu.Double d; Bu.Level level; Bu.Gate gate;
          Real x(start = 0, fixed = true);
        equation
          connect(s.y, bus.speed); connect(bus.speed, d.u);
          connect(d.y, bus.sub.level); connect(bus.sub.level, level.u);
          connect(level.y, bus.sub.isOn); connect(bus.sub.isOn, gate.isOpen);
          connect(bus.speed, gate.u); connect(gate.y, bus.result);
          der(x) = bus.result;
        end Nested;
        """);
    checkValues("Nested", "bus.sub.level,bus.sub.isOn,bus.result,x", "1/2", "1, False, 0, 0");
    checkValues("Nested", "bus.sub.level,bus.sub.isOn,bus.result,x", "2", "4, True, 2, 3/2");
    // a declared element which isn't connected doesn't exist
    check("FreeQ(SystemModelSimulate(\"Nested\", 1)[\"VariableNames\"], \"bus.unused\")", "True");
    check("FreeQ(SystemModelSimulate(\"Nested\", 1)[\"VariableNames\"], \"bus.speed\")", "False");
  }

  @Test
  public void testArrays() {
    load(PARTS);
    load("""
        model Growing
          parameter Integer n = 3;
          Bu.Bus bus; Bu.Source s[n](k = {1, 2, 3}); Bu.Double d[n]; Bu.Sum m(n = n);
        equation
          for i in 1:n loop connect(s[i].y, bus.u[i]); end for;
          connect(bus.u, d.u); connect(d.y, bus.y); connect(bus.y, m.u);
        end Growing;
        """);
    checkValues("Growing", "bus.u[3],bus.y[2],m.y", "1", "3, 4, 12");
    load("""
        model Cells
          model Stack
            parameter Integer n = 2; Bu.Bus cell[n], bus[n]; Bu.Source s[n](k = {1, 4});
          equation
            connect(s.y, cell.power); connect(cell, bus);
          end Stack;
          Stack stack; Real total = sum(stack.bus.power);
        end Cells;
        """);
    checkValues("Cells", "total,stack.bus[2].power", "2", "10, 8");
  }

  @Test
  public void testPins() {
    load(PARTS);
    load("""
        model Pins
          Bu.Bus bus, other; Bu.Battery battery; Bu.Resistor r, s(R = 5); Bu.Ground g;
        equation
          connect(battery.p, bus.plus); connect(bus, other);
          connect(bus.plus, r.p); connect(other.plus, s.p);
          connect(r.n, g.p); connect(s.n, g.p);
        end Pins;
        """);
    // the currents of both resistors flow through the bus
    checkValues("Pins", "battery.p.i,r.p.i,s.p.i,other.plus.v", "1", "-7/2, 5/2, 1, 5");
  }

  @Test
  public void testOuterBusAndConditionalComponents() {
    load(PARTS);
    load("""
        model Outer
          model Sensor
            outer Bu.Bus bus; Bu.Source s(k = 3);
          equation
            connect(s.y, bus.measured);
          end Sensor;
          model Reader outer Bu.Bus bus; Bu.Double d; equation connect(bus.measured, d.u); end Reader;
          parameter Boolean hasSecond = false;
          inner Bu.Bus bus; Sensor sensor; Reader reader; Bu.Source second if hasSecond;
        equation
          connect(second.y, bus.second);
        end Outer;
        """);
    checkValues("Outer", "bus.measured,reader.d.y", "2", "6, 12");
  }

  @Test
  public void testChainOfNewElements() {
    load(PARTS);
    load("""
        model Chain
          Bu.Bus first, second, third; Bu.Source s; Bu.Double d;
        equation
          connect(first.a, second.b); connect(second.b, d.u); connect(second, third);
          connect(d.y, third.z); connect(s.y, first.a);
        end Chain;
        """);
    checkValues("Chain", "third.b,second.z,first.a", "2", "2, 4, 2");
  }

  @Test
  public void testErrors() {
    load(PARTS);
    load("""
        model NothingDeclares Bu.Bus a, b; equation connect(a.x, b.y); end NothingDeclares;
        """);
    checkError("has two elements of expandable connectors which nothing declares",
        "NothingDeclares");
    load("""
        model PlainConnector Bu.Bus a; Bu.Pin p; equation connect(a, p); end PlainConnector;
        """);
    checkError("only one of the connectors is an expandable one: a and p", "PlainConnector");
    load("model NoValue Bu.MainBus bus; Real x = 2*bus.speed; end NoValue;");
    checkError("1 more needed to determine bus.speed", "NoValue");
    load("model Misspelled Bu.MainBus bus; Real x = bus.spede; end Misspelled;");
    checkError("no variable bus.spede", "Misspelled");
    load("""
        model FlowElement
          expandable connector Bad flow Real i; end Bad;
          Bad bad;
        end FlowElement;
        """);
    checkError("a flow variable can't be an element of an expandable connector", "FlowElement");
  }

  @Test
  public void testCharger() {
    // at the start both a charger with constant current and one with constant voltage fit
    String charger = """
        model %s
          Boolean isFull; Real v, i, x(start = 0, fixed = true); %s
        equation
          isFull = v >= 4; if isFull then v = 4; else i = 1; end if;
          der(x) = i; v = 3 + x + i/2 %s;
        end %s;
        """;
    load(String.format(charger, "Charger", "", "", "Charger"));
    checkValues("Charger", "i,v,isFull", "1/4", "1, 15/4, False");
    checkValues("Charger", "i,v,isFull", "1", "E^(-1), 4, True");
    // the current follows from the derivative of a voltage, which decides about the current
    load(String.format(charger, "SlowCharger", "Real w(start = 0, fixed = true);",
        "+ w; der(w) = i - w", "SlowCharger"));
    checkValues("SlowCharger", "i,w,isFull", "1/5", "1, 1-E^(-1/5), False");
    checkValue("SystemModelSimulate(\"SlowCharger\", 3)[\"v\", 2]", "4");
  }

  @Test
  public void testUnusedInput() {
    load("""
        package Idle
          connector RealInput = input Real;
          expandable connector Bus RealInput c; Real d; end Bus;
          model Part Bus bus; end Part;
          model Parts
            Part p, q; Real y = time;
          equation
            connect(p.bus, q.bus);
          end Parts;
        end Idle;
        """);
    checkValues("Idle.Parts", "y", "2", "2");
  }

  @Test
  public void testElementSetInEvents() {
    load("""
        model Flag
          expandable connector Bus discrete Real a(start = 2, fixed = true); end Bus;
          Bus b; Real x(start = 1, fixed = true);
        equation
          der(x) = -x;
          when x < 0.5 then b.a = 3; end when;
        end Flag;
        """);
    checkValues("Flag", "b.a", "1/2", "2");
    checkValues("Flag", "b.a", "1", "3");
  }

  @Test
  public void testConnectedToItsElement() {
    load(PARTS);
    load("""
        model Inner
          Bu.Bus b; Real q = time;
        equation
          connect(b, b.sub);
        end Inner;
        """);
    checkError("an expandable connector is connected to an element of its own: b and b.sub", "Inner");
    load("""
        model Round
          Bu.Bus b, c; Real q = time;
        equation
          connect(b, c); connect(c, b.sub);
        end Round;
        """);
    checkError("nested too deeply", "Round");
  }

  @Test
  public void testArraysOfConnectors() {
    load(PARTS);
    load("""
        package Open
          expandable connector Bus Bu.SubBus s[:]; Bu.Pin p[:]; Real w; end Bus;
          model Levels
            Bus b, c; Bu.Source one, two(k = 2); Real q = c.s[1].level, r = b.s[2].level;
          equation
            connect(b, c); connect(one.y, b.s[1].level); connect(two.y, c.s[2].level);
          end Levels;
          model Other
            Bus b; Bu.Source s; Real q = b.w;
          equation
            connect(s.y, b.w);
          end Other;
          model Circuit
            Bus b; Bu.Resistor r; Bu.Ground g; Bu.Battery v;
          equation
            connect(v.p, b.p[2]); connect(b.p[2], r.p);
            connect(r.n, b.p[1]); connect(b.p[1], g.p);
          end Circuit;
        end Open;
        """);
    checkValues("Open.Levels", "q,r", "3/2", "3/2, 3");
    checkValues("Open.Other", "q", "3/2", "3/2");
    checkValues("Open.Circuit", "r.p.i,b.p[2].v,b.p[1].v", "1", "5/2, 5, 0");
  }
}
