package org.matheclipse.model;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Small models to try the functions with. They are loaded when they are used first. */
final class ExampleModels {

  static final String PACKAGE = "ExampleModels";

  private static final List<String> SOURCES = List.of("""
      model BouncingBall "A ball which loses energy at each impact"
        parameter Real g = 9.81;
        parameter Real e = 0.8 "part of the speed after an impact";
        Real h(start = 1.0);
        Real v(start = 0.0);
      equation
        der(h) = v;
        der(v) = -g;
        when h < 0 then
          reinit(v, -e * pre(v));
          reinit(h, 0);
        end when;
        annotation(experiment(StartTime = 0, StopTime = 2.5));
      end BouncingBall;
      """, """
      model CoolingCup "The temperature of a cup in a room"
        parameter Real k = 0.05;
        parameter Real room = 20;
        Real T(start = 90.0);
      equation
        der(T) = -k * (T - room);
        annotation(experiment(StartTime = 0, StopTime = 60));
      end CoolingCup;
      """, """
      model DCMotor "A motor with the voltage as input and the speed as output"
        parameter Real R = 1.0;
        parameter Real L = 0.1;
        parameter Real k = 0.5;
        parameter Real J = 0.05;
        parameter Real d = 0.02;
        input Real u;
        output Real w;
        Real i(start = 0.0);
        Real speed(start = 0.0);
      equation
        L * der(i) = u - R * i - k * speed;
        J * der(speed) = k * i - d * speed;
        w = speed;
        annotation(experiment(StartTime = 0, StopTime = 3));
      end DCMotor;
      """, """
      model Epidemic "The parts of a population which are healthy, infected and immune"
        parameter Real beta = 0.5;
        parameter Real gamma = 0.1;
        Real s(start = 0.99);
        Real i(start = 0.01);
        Real r(start = 0.0);
      equation
        der(s) = -beta * s * i;
        der(i) = beta * s * i - gamma * i;
        der(r) = gamma * i;
        annotation(experiment(StartTime = 0, StopTime = 100));
      end Epidemic;
      """, """
      model Oscillator "A damped spring with a force as input"
        parameter Real m = 1.0;
        parameter Real c = 4.0;
        parameter Real d = 0.4;
        input Real f;
        output Real y;
        Real x(start = 1.0);
        Real v(start = 0.0);
      equation
        der(x) = v;
        m * der(v) = f - c * x - d * v;
        y = x;
        annotation(experiment(StartTime = 0, StopTime = 10));
      end Oscillator;
      """, """
      model Pendulum "A pendulum with friction"
        parameter Real g = 9.81;
        parameter Real l = 1.0;
        parameter Real d = 0.2;
        Real phi(start = 1.0);
        Real w(start = 0.0);
      equation
        der(phi) = w;
        der(w) = -g / l * sin(phi) - d * w;
        annotation(experiment(StartTime = 0, StopTime = 10));
      end Pendulum;
      """, """
      model PredatorPrey "The numbers of hunters and hunted animals"
        parameter Real a = 1.0;
        parameter Real b = 0.1;
        parameter Real c = 1.5;
        parameter Real d = 0.075;
        Real prey(start = 10.0);
        Real predator(start = 5.0);
      equation
        der(prey) = a * prey - b * prey * predator;
        der(predator) = d * prey * predator - c * predator;
        annotation(experiment(StartTime = 0, StopTime = 15));
      end PredatorPrey;
      """, """
      model Thermostat "A room whose heating is switched at two temperatures"
        parameter Real low = 19;
        parameter Real high = 21;
        Real T(start = 15.0);
        discrete Real heat(start = 1.0);
      equation
        der(T) = 3 * heat - 0.1 * (T - 5);
        when T > high then
          heat = 0;
        elsewhen T < low then
          heat = 1;
        end when;
        annotation(experiment(StartTime = 0, StopTime = 20));
      end Thermostat;
      """);

  private static final Map<String, String> BY_NAME = new LinkedHashMap<>();

  static {
    for (String source : SOURCES) {
      BY_NAME.put(PACKAGE + "." + source.split("\\s+", 3)[1],
          "within " + PACKAGE + ";\n" + source);
    }
  }

  static List<String> names() {
    return List.copyOf(BY_NAME.keySet());
  }

  /** @return <code>null</code> if there is no example with this full name */
  @SuppressWarnings("ReturnNull")
  static SystemModel load(String name) {
    String source = BY_NAME.get(name);
    return source == null ? null : ModelicaParser.parseModels(source).get(0);
  }

  private ExampleModels() {}
}
