package org.matheclipse.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The most used components of the Modelica Standard Library: signals, electrical circuits,
 * translational and rotational mechanics, and heat transfer.
 *
 * <p>
 * The names of the models, parameters, connectors and variables are the ones of the library, so that
 * the source code of a model which uses them is valid for other tools. The definitions are reduced to
 * the equations: there are no heat ports, supports or kinds of initialization. If a model with the
 * same name is loaded from a file, that one is used.
 */
final class LibraryModels {

  private static final List<String> SOURCES = List.of("""
      record Complex "A complex number"
        replaceable Real re;
        replaceable Real im;
      end Complex;
      """, """
      within Modelica;
      package ComplexMath "Functions of complex numbers"
        constant Complex j = Complex(0, 1);

        function real "The real part"
          input Complex c;
          output Real r;
        algorithm
          r := c.re;
        end real;

        function imag "The imaginary part"
          input Complex c;
          output Real r;
        algorithm
          r := c.im;
        end imag;

        function conj "The conjugated number"
          input Complex c1;
          output Complex c2;
        algorithm
          c2 := Complex(c1.re, -c1.im);
        end conj;

        function abs "The absolute value"
          input Complex c;
          output Real result;
        algorithm
          result := (c.re^2 + c.im^2)^0.5;
        end abs;

        function arg "The angle"
          input Complex c;
          input Modelica.Units.SI.Angle phi0 = 0;
          output Modelica.Units.SI.Angle phi;
        algorithm
          phi := phi0 + atan2(c.im*cos(phi0) - c.re*sin(phi0), c.re*cos(phi0) + c.im*sin(phi0));
        end arg;

        function exp "The exponential function"
          input Complex c1;
          output Complex c2;
        algorithm
          c2 := Complex(exp(c1.re)*cos(c1.im), exp(c1.re)*sin(c1.im));
        end exp;

        function fromPolar "The number with an absolute value and an angle"
          input Real len;
          input Modelica.Units.SI.Angle phi;
          output Complex c;
        algorithm
          c := Complex(len*cos(phi), len*sin(phi));
        end fromPolar;
      end ComplexMath;
      """, """
      within Modelica.Blocks;
      package Interfaces
        partial block SO
          Modelica.Blocks.Interfaces.RealOutput y;
        end SO;

        partial block SISO
          Modelica.Blocks.Interfaces.RealInput u;
          Modelica.Blocks.Interfaces.RealOutput y;
        end SISO;

        partial block SI2SO
          Modelica.Blocks.Interfaces.RealInput u1;
          Modelica.Blocks.Interfaces.RealInput u2;
          Modelica.Blocks.Interfaces.RealOutput y;
        end SI2SO;

        partial block SignalSource
          extends SO;
          parameter Real offset = 0;
          parameter Modelica.Units.SI.Time startTime = 0;
        end SignalSource;
      end Interfaces;
      """, """
      within Modelica.Blocks;
      package Sources
        block ContinuousClock "The time since a start time"
          extends Interfaces.SignalSource;
        equation
          y = offset + (if time < startTime then 0 else time - startTime);
        end ContinuousClock;

        block Constant "A constant signal"
          parameter Real k(start = 1);
          extends Interfaces.SO;
        equation
          y = k;
        end Constant;

        block Step "A signal with a step"
          parameter Real height = 1;
          extends Interfaces.SignalSource;
        equation
          y = offset + (if time < startTime then 0 else height);
        end Step;

        block Ramp "A signal which rises from one value to another"
          parameter Real height = 1;
          parameter Modelica.Units.SI.Time duration(start = 2);
          extends Interfaces.SignalSource;
        equation
          y = offset + (if time < startTime then 0
            elseif time < startTime + duration then (time - startTime) * height / duration
            else height);
        end Ramp;

        block Sine "A sine signal"
          parameter Real amplitude = 1;
          parameter Modelica.Units.SI.Frequency f(start = 1);
          parameter Modelica.Units.SI.Angle phase = 0;
          extends Interfaces.SignalSource;
        equation
          y = offset + (if time < startTime then 0
            else amplitude * sin(2 * Modelica.Constants.pi * f * (time - startTime) + phase));
        end Sine;

        block Cosine "A cosine signal"
          parameter Real amplitude = 1;
          parameter Modelica.Units.SI.Frequency f(start = 1);
          parameter Modelica.Units.SI.Angle phase = 0;
          extends Interfaces.SignalSource;
        equation
          y = offset + (if time < startTime then 0
            else amplitude * cos(2 * Modelica.Constants.pi * f * (time - startTime) + phase));
        end Cosine;

        block Pulse "A periodic signal with two values; width is a percentage of the period"
          parameter Real amplitude = 1;
          parameter Real width = 50;
          parameter Modelica.Units.SI.Time period(start = 1);
          extends Interfaces.SignalSource;
        equation
          y = offset + (if time < startTime
            or mod(time - startTime, period) >= period * width / 100 then 0 else amplitude);
        end Pulse;

        block SawTooth "A signal which rises in each period"
          parameter Real amplitude = 1;
          parameter Modelica.Units.SI.Time period(start = 1);
          extends Interfaces.SignalSource;
        equation
          y = offset + (if time < startTime then 0
            else amplitude * mod(time - startTime, period) / period);
        end SawTooth;
      end Sources;
      """, """
      within Modelica.Blocks;
      package Continuous
        block Integrator "The integral of the input"
          parameter Real k = 1;
          parameter Real y_start = 0;
          extends Interfaces.SISO(y(start = y_start, fixed = true));
        equation
          der(y) = k * u;
        end Integrator;

        block Derivative "The approximated derivative of the input"
          parameter Real k = 1;
          parameter Modelica.Units.SI.Time T = 0.01;
          parameter Real x_start = 0;
          extends Interfaces.SISO;
          output Real x(start = x_start);
        equation
          der(x) = (u - x) / T;
          y = k / T * (u - x);
        end Derivative;

        block FirstOrder "The transfer function k/(T*s + 1)"
          parameter Real k = 1;
          parameter Modelica.Units.SI.Time T(start = 1);
          parameter Real y_start = 0;
          extends Interfaces.SISO(y(start = y_start));
        equation
          der(y) = (k * u - y) / T;
        end FirstOrder;

        block SecondOrder "The transfer function k/((s/w)^2 + 2*D*s/w + 1)"
          parameter Real k = 1;
          parameter Real w(start = 1);
          parameter Real D(start = 1);
          parameter Real y_start = 0;
          parameter Real yd_start = 0;
          extends Interfaces.SISO(y(start = y_start));
          output Real yd(start = yd_start);
        equation
          der(y) = yd;
          der(yd) = w * (w * (k * u - y) - 2 * D * yd);
        end SecondOrder;

        block PI "The controller k*(1 + 1/(T*s))"
          parameter Real k = 1;
          parameter Modelica.Units.SI.Time T(start = 1);
          parameter Real x_start = 0;
          extends Interfaces.SISO;
          output Real x(start = x_start);
        equation
          der(x) = u / T;
          y = k * (x + u);
        end PI;
      end Continuous;
      """, """
      within Modelica.Blocks;
      package Math
        block Gain "The input times a constant"
          parameter Real k(start = 1);
          extends Interfaces.SISO;
        equation
          y = k * u;
        end Gain;

        block Feedback "The difference of two inputs"
          extends Interfaces.SI2SO;
        equation
          y = u1 - u2;
        end Feedback;

        block Add "The weighted sum of two inputs"
          extends Interfaces.SI2SO;
          parameter Real k1 = 1;
          parameter Real k2 = 1;
        equation
          y = k1 * u1 + k2 * u2;
        end Add;

        block Add3 "The weighted sum of three inputs"
          extends Interfaces.SI2SO;
          Modelica.Blocks.Interfaces.RealInput u3;
          parameter Real k1 = 1;
          parameter Real k2 = 1;
          parameter Real k3 = 1;
        equation
          y = k1 * u1 + k2 * u2 + k3 * u3;
        end Add3;

        block Product "The product of two inputs"
          extends Interfaces.SI2SO;
        equation
          y = u1 * u2;
        end Product;

        block Division "The first input divided by the second one"
          extends Interfaces.SI2SO;
        equation
          y = u1 / u2;
        end Division;

        block Abs "The absolute value"
          extends Interfaces.SISO;
        equation
          y = abs(u);
        end Abs;

        block Sqrt "The square root"
          extends Interfaces.SISO;
        equation
          y = sqrt(u);
        end Sqrt;

        block Sin "The sine"
          extends Interfaces.SISO;
        equation
          y = sin(u);
        end Sin;

        block Cos "The cosine"
          extends Interfaces.SISO;
        equation
          y = cos(u);
        end Cos;

        block Exp "The exponential function"
          extends Interfaces.SISO;
        equation
          y = exp(u);
        end Exp;

        block Max "The larger one of two inputs"
          extends Interfaces.SI2SO;
        equation
          y = max(u1, u2);
        end Max;

        block Min "The smaller one of two inputs"
          extends Interfaces.SI2SO;
        equation
          y = min(u1, u2);
        end Min;
      end Math;
      """, """
      within Modelica.Blocks;
      package Nonlinear
        block Limiter "The input between two limits"
          parameter Real uMax(start = 1);
          parameter Real uMin = -uMax;
          extends Interfaces.SISO;
        equation
          y = if u > uMax then uMax elseif u < uMin then uMin else u;
        end Limiter;

        block DeadZone "The distance of the input from a range"
          parameter Real uMax(start = 1);
          parameter Real uMin = -uMax;
          extends Interfaces.SISO;
        equation
          y = if u > uMax then u - uMax elseif u < uMin then u - uMin else 0;
        end DeadZone;
      end Nonlinear;
      """, """
      within Modelica.Blocks;
      package Logical
        block Switch "The first or the third input"
          Modelica.Blocks.Interfaces.RealInput u1;
          Modelica.Blocks.Interfaces.BooleanInput u2;
          Modelica.Blocks.Interfaces.RealInput u3;
          Modelica.Blocks.Interfaces.RealOutput y;
        equation
          y = if u2 then u1 else u3;
        end Switch;

        block GreaterThreshold "Whether the input is larger than a value"
          parameter Real threshold = 0;
          Modelica.Blocks.Interfaces.RealInput u;
          Modelica.Blocks.Interfaces.BooleanOutput y;
        equation
          y = u > threshold;
        end GreaterThreshold;

        block LessThreshold "Whether the input is smaller than a value"
          parameter Real threshold = 0;
          Modelica.Blocks.Interfaces.RealInput u;
          Modelica.Blocks.Interfaces.BooleanOutput y;
        equation
          y = u < threshold;
        end LessThreshold;
      end Logical;
      """, """
      within Modelica.Electrical.Analog;
      package Interfaces
        connector Pin
          Modelica.Units.SI.ElectricPotential v;
          flow Modelica.Units.SI.Current i;
        end Pin;

        connector PositivePin = Pin;
        connector NegativePin = Pin;

        partial model TwoPin
          Modelica.Units.SI.Voltage v;
          PositivePin p;
          NegativePin n;
        equation
          v = p.v - n.v;
        end TwoPin;

        partial model OnePort
          extends TwoPin;
          Modelica.Units.SI.Current i;
        equation
          0 = p.i + n.i;
          i = p.i;
        end OnePort;
      end Interfaces;
      """, """
      within Modelica.Electrical.Analog;
      package Basic
        model Ground "The point with the potential 0"
          Interfaces.Pin p;
        equation
          p.v = 0;
        end Ground;

        model Resistor "v = R*i"
          parameter Modelica.Units.SI.Resistance R(start = 1);
          extends Interfaces.OnePort;
        equation
          v = R * i;
        end Resistor;

        model Conductor "i = G*v"
          parameter Modelica.Units.SI.Conductance G(start = 1);
          extends Interfaces.OnePort;
        equation
          i = G * v;
        end Conductor;

        model Capacitor "C*der(v) = i"
          parameter Modelica.Units.SI.Capacitance C(start = 1);
          extends Interfaces.OnePort(v(start = 0));
        equation
          i = C * der(v);
        end Capacitor;

        model Inductor "L*der(i) = v"
          parameter Modelica.Units.SI.Inductance L(start = 1);
          extends Interfaces.OnePort(i(start = 0));
        equation
          L * der(i) = v;
        end Inductor;

        model RotationalEMF "An ideal motor or generator between a circuit and a shaft"
          parameter Modelica.Units.SI.ElectricalTorqueConstant k(start = 1);
          Modelica.Units.SI.Voltage v;
          Modelica.Units.SI.Current i;
          Modelica.Units.SI.Angle phi;
          Modelica.Units.SI.AngularVelocity w;
          Modelica.Units.SI.Torque tau;
          Interfaces.PositivePin p;
          Interfaces.NegativePin n;
          Modelica.Mechanics.Rotational.Interfaces.Flange_b flange;
        equation
          v = p.v - n.v;
          0 = p.i + n.i;
          i = p.i;
          phi = flange.phi;
          w = der(phi);
          k * w = v;
          tau = -k * i;
          tau = flange.tau;
        end RotationalEMF;
      end Basic;
      """, """
      within Modelica.Electrical.Analog;
      package Sources
        model ConstantVoltage "A constant voltage"
          parameter Modelica.Units.SI.Voltage V(start = 1);
          extends Interfaces.OnePort;
        equation
          v = V;
        end ConstantVoltage;

        model StepVoltage "A voltage with a step"
          parameter Modelica.Units.SI.Voltage V(start = 1);
          parameter Modelica.Units.SI.Voltage offset = 0;
          parameter Modelica.Units.SI.Time startTime = 0;
          extends Interfaces.OnePort;
        equation
          v = offset + (if time < startTime then 0 else V);
        end StepVoltage;

        model RampVoltage "A voltage which rises from one value to another"
          parameter Modelica.Units.SI.Voltage V(start = 1);
          parameter Modelica.Units.SI.Time duration(start = 2);
          parameter Modelica.Units.SI.Voltage offset = 0;
          parameter Modelica.Units.SI.Time startTime = 0;
          extends Interfaces.OnePort;
        equation
          v = offset + (if time < startTime then 0
            elseif time < startTime + duration then (time - startTime) * V / duration else V);
        end RampVoltage;

        model SineVoltage "A sine voltage"
          parameter Modelica.Units.SI.Voltage V(start = 1);
          parameter Modelica.Units.SI.Angle phase = 0;
          parameter Modelica.Units.SI.Frequency f(start = 1);
          parameter Modelica.Units.SI.Voltage offset = 0;
          parameter Modelica.Units.SI.Time startTime = 0;
          extends Interfaces.OnePort;
        equation
          v = offset + (if time < startTime then 0
            else V * sin(2 * Modelica.Constants.pi * f * (time - startTime) + phase));
        end SineVoltage;

        model SignalVoltage "A voltage which is given by a signal"
          Interfaces.PositivePin p;
          Interfaces.NegativePin n;
          Modelica.Blocks.Interfaces.RealInput v;
          Modelica.Units.SI.Current i;
        equation
          v = p.v - n.v;
          0 = p.i + n.i;
          i = p.i;
        end SignalVoltage;

        model ConstantCurrent "A constant current"
          parameter Modelica.Units.SI.Current I(start = 1);
          extends Interfaces.OnePort;
        equation
          i = I;
        end ConstantCurrent;

        model StepCurrent "A current with a step"
          parameter Modelica.Units.SI.Current I(start = 1);
          parameter Modelica.Units.SI.Current offset = 0;
          parameter Modelica.Units.SI.Time startTime = 0;
          extends Interfaces.OnePort;
        equation
          i = offset + (if time < startTime then 0 else I);
        end StepCurrent;

        model SineCurrent "A sine current"
          parameter Modelica.Units.SI.Current I(start = 1);
          parameter Modelica.Units.SI.Angle phase = 0;
          parameter Modelica.Units.SI.Frequency f(start = 1);
          parameter Modelica.Units.SI.Current offset = 0;
          parameter Modelica.Units.SI.Time startTime = 0;
          extends Interfaces.OnePort;
        equation
          i = offset + (if time < startTime then 0
            else I * sin(2 * Modelica.Constants.pi * f * (time - startTime) + phase));
        end SineCurrent;

        model SignalCurrent "A current which is given by a signal"
          Interfaces.PositivePin p;
          Interfaces.NegativePin n;
          Modelica.Blocks.Interfaces.RealInput i;
          Modelica.Units.SI.Voltage v;
        equation
          v = p.v - n.v;
          0 = p.i + n.i;
          i = p.i;
        end SignalCurrent;
      end Sources;
      """, """
      within Modelica.Electrical.Analog;
      package Sensors
        model PotentialSensor "The potential of a pin"
          Interfaces.PositivePin p;
          Modelica.Blocks.Interfaces.RealOutput phi;
        equation
          p.i = 0;
          phi = p.v;
        end PotentialSensor;

        model VoltageSensor "The voltage between two pins"
          Interfaces.PositivePin p;
          Interfaces.NegativePin n;
          Modelica.Blocks.Interfaces.RealOutput v;
        equation
          p.i = 0;
          n.i = 0;
          v = p.v - n.v;
        end VoltageSensor;

        model CurrentSensor "The current in a branch"
          Interfaces.PositivePin p;
          Interfaces.NegativePin n;
          Modelica.Blocks.Interfaces.RealOutput i;
        equation
          p.v = n.v;
          p.i = i;
          n.i = -i;
        end CurrentSensor;
      end Sensors;
      """, """
      within Modelica.Mechanics.Translational;
      package Interfaces
        connector Flange
          Modelica.Units.SI.Position s;
          flow Modelica.Units.SI.Force f;
        end Flange;

        connector Flange_a = Flange;
        connector Flange_b = Flange;

        partial model PartialCompliant
          Flange_a flange_a;
          Flange_b flange_b;
          Modelica.Units.SI.Position s_rel(start = 0);
          Modelica.Units.SI.Force f;
        equation
          s_rel = flange_b.s - flange_a.s;
          flange_b.f = f;
          flange_a.f = -f;
        end PartialCompliant;

        partial model PartialCompliantWithRelativeStates
          extends PartialCompliant;
          Modelica.Units.SI.Velocity v_rel(start = 0);
        equation
          v_rel = der(s_rel);
        end PartialCompliantWithRelativeStates;

        partial model PartialAbsoluteSensor
          Flange_a flange;
        equation
          0 = flange.f;
        end PartialAbsoluteSensor;
      end Interfaces;
      """, """
      within Modelica.Mechanics.Translational;
      package Components
        model Fixed "A fixed position"
          parameter Modelica.Units.SI.Position s0 = 0;
          Interfaces.Flange_b flange;
        equation
          flange.s = s0;
        end Fixed;

        model Mass "A sliding mass"
          parameter Modelica.Units.SI.Mass m(start = 1);
          parameter Modelica.Units.SI.Length L = 0;
          Interfaces.Flange_a flange_a;
          Interfaces.Flange_b flange_b;
          Modelica.Units.SI.Position s(start = 0);
          Modelica.Units.SI.Velocity v(start = 0);
          Modelica.Units.SI.Acceleration a;
        equation
          flange_a.s = s - L / 2;
          flange_b.s = s + L / 2;
          v = der(s);
          a = der(v);
          m * a = flange_a.f + flange_b.f;
        end Mass;

        model Spring "A linear spring"
          extends Interfaces.PartialCompliant;
          parameter Modelica.Units.SI.TranslationalSpringConstant c(start = 1);
          parameter Modelica.Units.SI.Distance s_rel0 = 0;
        equation
          f = c * (s_rel - s_rel0);
        end Spring;

        model Damper "A linear damper"
          extends Interfaces.PartialCompliantWithRelativeStates;
          parameter Modelica.Units.SI.TranslationalDampingConstant d(start = 0);
        equation
          f = d * v_rel;
        end Damper;

        model SpringDamper "A spring and a damper in parallel"
          extends Interfaces.PartialCompliantWithRelativeStates;
          parameter Modelica.Units.SI.TranslationalSpringConstant c(start = 1);
          parameter Modelica.Units.SI.TranslationalDampingConstant d(start = 1);
          parameter Modelica.Units.SI.Position s_rel0 = 0;
        equation
          f = c * (s_rel - s_rel0) + d * v_rel;
        end SpringDamper;
      end Components;
      """, """
      within Modelica.Mechanics.Translational;
      package Sources
        model Force "A force which is given by a signal"
          Interfaces.Flange_b flange;
          Modelica.Units.SI.Length s;
          Modelica.Blocks.Interfaces.RealInput f;
        equation
          s = flange.s;
          flange.f = -f;
        end Force;

        model ConstantForce "A constant force"
          parameter Modelica.Units.SI.Force f_constant;
          Interfaces.Flange_b flange;
          Modelica.Units.SI.Length s;
          Modelica.Units.SI.Force f;
        equation
          s = flange.s;
          f = flange.f;
          f = -f_constant;
        end ConstantForce;

        model ForceStep "A force with a step"
          parameter Modelica.Units.SI.Force stepForce(start = 1);
          parameter Modelica.Units.SI.Force offsetForce(start = 0);
          parameter Modelica.Units.SI.Time startTime = 0;
          Interfaces.Flange_b flange;
          Modelica.Units.SI.Length s;
          Modelica.Units.SI.Force f;
        equation
          s = flange.s;
          f = flange.f;
          f = -offsetForce - (if time < startTime then 0 else stepForce);
        end ForceStep;
      end Sources;
      """, """
      within Modelica.Mechanics.Translational;
      package Sensors
        model PositionSensor "The position of a flange"
          extends Interfaces.PartialAbsoluteSensor;
          Modelica.Blocks.Interfaces.RealOutput s;
        equation
          s = flange.s;
        end PositionSensor;

        model SpeedSensor "The velocity of a flange"
          extends Interfaces.PartialAbsoluteSensor;
          Modelica.Blocks.Interfaces.RealOutput v;
        equation
          v = der(flange.s);
        end SpeedSensor;
      end Sensors;
      """, """
      within Modelica.Mechanics.Rotational;
      package Interfaces
        connector Flange
          Modelica.Units.SI.Angle phi;
          flow Modelica.Units.SI.Torque tau;
        end Flange;

        connector Flange_a = Flange;
        connector Flange_b = Flange;

        partial model PartialCompliant
          Flange_a flange_a;
          Flange_b flange_b;
          Modelica.Units.SI.Angle phi_rel(start = 0);
          Modelica.Units.SI.Torque tau;
        equation
          phi_rel = flange_b.phi - flange_a.phi;
          flange_b.tau = tau;
          flange_a.tau = -tau;
        end PartialCompliant;

        partial model PartialCompliantWithRelativeStates
          extends PartialCompliant;
          Modelica.Units.SI.AngularVelocity w_rel(start = 0);
          Modelica.Units.SI.AngularAcceleration a_rel;
        equation
          w_rel = der(phi_rel);
          a_rel = der(w_rel);
        end PartialCompliantWithRelativeStates;

        partial model PartialAbsoluteSensor
          Flange_a flange;
        equation
          0 = flange.tau;
        end PartialAbsoluteSensor;
      end Interfaces;
      """, """
      within Modelica.Mechanics.Rotational;
      package Components
        model Fixed "A fixed angle"
          parameter Modelica.Units.SI.Angle phi0 = 0;
          Interfaces.Flange_b flange;
        equation
          flange.phi = phi0;
        end Fixed;

        model Inertia "A rotating mass"
          parameter Modelica.Units.SI.Inertia J(start = 1);
          Interfaces.Flange_a flange_a;
          Interfaces.Flange_b flange_b;
          Modelica.Units.SI.Angle phi;
          Modelica.Units.SI.AngularVelocity w;
          Modelica.Units.SI.AngularAcceleration a;
        equation
          phi = flange_a.phi;
          phi = flange_b.phi;
          w = der(phi);
          a = der(w);
          J * a = flange_a.tau + flange_b.tau;
        end Inertia;

        model Spring "A linear torsion spring"
          extends Interfaces.PartialCompliant;
          parameter Modelica.Units.SI.RotationalSpringConstant c(start = 100000);
          parameter Modelica.Units.SI.Angle phi_rel0 = 0;
        equation
          tau = c * (phi_rel - phi_rel0);
        end Spring;

        model Damper "A linear damper"
          extends Interfaces.PartialCompliantWithRelativeStates;
          parameter Modelica.Units.SI.RotationalDampingConstant d(start = 0);
        equation
          tau = d * w_rel;
        end Damper;

        model SpringDamper "A spring and a damper in parallel"
          extends Interfaces.PartialCompliantWithRelativeStates;
          parameter Modelica.Units.SI.RotationalSpringConstant c(start = 100000);
          parameter Modelica.Units.SI.RotationalDampingConstant d(start = 0);
          parameter Modelica.Units.SI.Angle phi_rel0 = 0;
        equation
          tau = c * (phi_rel - phi_rel0) + d * w_rel;
        end SpringDamper;

        model IdealGear "A gear without inertia"
          parameter Real ratio(start = 1) "the angle of flange_a divided by the one of flange_b";
          Interfaces.Flange_a flange_a;
          Interfaces.Flange_b flange_b;
          Modelica.Units.SI.Angle phi_a;
          Modelica.Units.SI.Angle phi_b;
        equation
          phi_a = flange_a.phi;
          phi_b = flange_b.phi;
          phi_a = ratio * phi_b;
          0 = ratio * flange_a.tau + flange_b.tau;
        end IdealGear;
      end Components;
      """, """
      within Modelica.Mechanics.Rotational;
      package Sources
        model Torque "A torque which is given by a signal"
          Interfaces.Flange_b flange;
          Modelica.Blocks.Interfaces.RealInput tau;
        equation
          flange.tau = -tau;
        end Torque;

        model ConstantTorque "A constant torque"
          parameter Modelica.Units.SI.Torque tau_constant;
          Interfaces.Flange_b flange;
          Modelica.Units.SI.Angle phi;
          Modelica.Units.SI.Torque tau;
        equation
          phi = flange.phi;
          tau = -flange.tau;
          tau = tau_constant;
        end ConstantTorque;

        model TorqueStep "A torque with a step"
          parameter Modelica.Units.SI.Torque stepTorque(start = 1);
          parameter Modelica.Units.SI.Torque offsetTorque(start = 0);
          parameter Modelica.Units.SI.Time startTime = 0;
          Interfaces.Flange_b flange;
          Modelica.Units.SI.Angle phi;
          Modelica.Units.SI.Torque tau;
        equation
          phi = flange.phi;
          tau = -flange.tau;
          tau = offsetTorque + (if time < startTime then 0 else stepTorque);
        end TorqueStep;
      end Sources;
      """, """
      within Modelica.Mechanics.Rotational;
      package Sensors
        model AngleSensor "The angle of a flange"
          extends Interfaces.PartialAbsoluteSensor;
          Modelica.Blocks.Interfaces.RealOutput phi;
        equation
          phi = flange.phi;
        end AngleSensor;

        model SpeedSensor "The angular velocity of a flange"
          extends Interfaces.PartialAbsoluteSensor;
          Modelica.Blocks.Interfaces.RealOutput w;
        equation
          w = der(flange.phi);
        end SpeedSensor;
      end Sensors;
      """, """
      within Modelica.Thermal.HeatTransfer;
      package Interfaces
        connector HeatPort
          Modelica.Units.SI.Temperature T;
          flow Modelica.Units.SI.HeatFlowRate Q_flow;
        end HeatPort;

        connector HeatPort_a = HeatPort;
        connector HeatPort_b = HeatPort;

        partial model Element1D
          Modelica.Units.SI.HeatFlowRate Q_flow;
          Modelica.Units.SI.TemperatureDifference dT;
          HeatPort_a port_a;
          HeatPort_b port_b;
        equation
          dT = port_a.T - port_b.T;
          port_a.Q_flow = Q_flow;
          port_b.Q_flow = -Q_flow;
        end Element1D;
      end Interfaces;
      """, """
      within Modelica.Thermal.HeatTransfer;
      package Components
        model HeatCapacitor "A body which stores heat"
          parameter Modelica.Units.SI.HeatCapacity C;
          Modelica.Units.SI.Temperature T(start = 293.15);
          Modelica.Units.SI.TemperatureSlope der_T;
          Interfaces.HeatPort_a port;
        equation
          T = port.T;
          der_T = der(T);
          C * der(T) = port.Q_flow;
        end HeatCapacitor;

        model ThermalConductor "Q_flow = G*dT"
          extends Interfaces.Element1D;
          parameter Modelica.Units.SI.ThermalConductance G;
        equation
          Q_flow = G * dT;
        end ThermalConductor;

        model ThermalResistor "dT = R*Q_flow"
          extends Interfaces.Element1D;
          parameter Modelica.Units.SI.ThermalResistance R;
        equation
          dT = R * Q_flow;
        end ThermalResistor;

        model Convection "The heat flow between a solid and a fluid"
          Modelica.Units.SI.HeatFlowRate Q_flow;
          Modelica.Units.SI.TemperatureDifference dT;
          Modelica.Blocks.Interfaces.RealInput Gc;
          Interfaces.HeatPort_a solid;
          Interfaces.HeatPort_b fluid;
        equation
          dT = solid.T - fluid.T;
          solid.Q_flow = Q_flow;
          fluid.Q_flow = -Q_flow;
          Q_flow = Gc * dT;
        end Convection;
      end Components;
      """, """
      within Modelica.Thermal.HeatTransfer;
      package Sources
        model FixedTemperature "A constant temperature"
          parameter Modelica.Units.SI.Temperature T;
          Interfaces.HeatPort_b port;
        equation
          port.T = T;
        end FixedTemperature;

        model PrescribedTemperature "A temperature which is given by a signal"
          Interfaces.HeatPort_b port;
          Modelica.Blocks.Interfaces.RealInput T;
        equation
          port.T = T;
        end PrescribedTemperature;

        model FixedHeatFlow "A constant heat flow"
          parameter Modelica.Units.SI.HeatFlowRate Q_flow;
          Interfaces.HeatPort_b port;
        equation
          port.Q_flow = -Q_flow;
        end FixedHeatFlow;

        model PrescribedHeatFlow "A heat flow which is given by a signal"
          Modelica.Blocks.Interfaces.RealInput Q_flow;
          Interfaces.HeatPort_b port;
        equation
          port.Q_flow = -Q_flow;
        end PrescribedHeatFlow;
      end Sources;
      """, """
      within Modelica.Thermal.HeatTransfer;
      package Sensors
        model TemperatureSensor "The temperature of a port"
          Modelica.Blocks.Interfaces.RealOutput T;
          Interfaces.HeatPort_a port;
        equation
          T = port.T;
          port.Q_flow = 0;
        end TemperatureSensor;

        model HeatFlowSensor "The heat flow between two ports"
          Modelica.Blocks.Interfaces.RealOutput Q_flow;
          Interfaces.HeatPort_a port_a;
          Interfaces.HeatPort_b port_b;
        equation
          port_a.T = port_b.T;
          port_a.Q_flow + port_b.Q_flow = 0;
          Q_flow = port_a.Q_flow;
        end HeatFlowSensor;
      end Sensors;
      """);

  /** The complex numbers with a unit. */
  private static final Pattern COMPLEX_UNIT =
      Pattern.compile("Modelica\\.(Units\\.SI|SIunits)\\.Complex[^.]+");

  /** The models are read when one of them is used first. */
  private static final class Holder {
    static final Map<String, SystemModel> MODELS = load();

    private static Map<String, SystemModel> load() {
      Map<String, SystemModel> models = new LinkedHashMap<>();
      SOURCES.forEach(
          source -> ModelicaParser.parseModels(source).forEach(model -> add(model, models)));
      return models;
    }

    private static void add(SystemModel model, Map<String, SystemModel> models) {
      models.put(model.name(), model);
      model.classes().forEach(c -> add(c, models));
    }
  }

  /** @return <code>null</code> if there is no component with this full name */
  @SuppressWarnings("ReturnNull")
  static SystemModel get(String name) {
    if (COMPLEX_UNIT.matcher(name).matches()) {
      return Holder.MODELS.get(ModelicaComplex.NAME);
    }
    return name.startsWith("Modelica.") || name.equals(ModelicaComplex.NAME) ? Holder.MODELS.get(name) : null;
  }

  /** The components without the connectors and the models which are only extended. */
  static List<SystemModel> models() {
    List<SystemModel> models = new ArrayList<>(Holder.MODELS.values());
    models.removeIf(model -> !model.isModel() || model.isPartial());
    return models;
  }

  private LibraryModels() {}
}
