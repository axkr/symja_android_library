package org.matheclipse.core.expression;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.hipparchus.ode.ExpandableODE;
import org.hipparchus.ode.ODEState;
import org.hipparchus.ode.OrdinaryDifferentialEquation;
import org.hipparchus.ode.nonstiff.DormandPrince853Integrator;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.expression.data.StepTimesOutputModel;

/** The steps of an integration which goes on after an event changed the state. */
public class StepTimesOutputModelTest {

  private static StepTimesOutputModel decay(double from, double to, double start, double maxStep) {
    OrdinaryDifferentialEquation equation = new OrdinaryDifferentialEquation() {
      @Override
      public int getDimension() {
        return 1;
      }

      @Override
      public double[] computeDerivatives(double t, double[] y) {
        return new double[] {-y[0]};
      }
    };
    DormandPrince853Integrator integrator =
        new DormandPrince853Integrator(1.0e-12, maxStep, 1.0e-10, 1.0e-10);
    StepTimesOutputModel model = new StepTimesOutputModel();
    integrator.addStepHandler(model);
    integrator.integrate(new ExpandableODE(equation), new ODEState(from, new double[] {start}), to);
    return model;
  }

  private static double value(StepTimesOutputModel model, double t) {
    return model.getInterpolatedState(t).getPrimaryState()[0];
  }

  /** The values at earlier times may be looked up before the next steps are appended. */
  @Test
  public void testAppendAfterLookup() {
    StepTimesOutputModel model = decay(0.0, 1.0, 1.0, 1.0e-3);
    assertEquals(Math.exp(-0.25), value(model, 0.25), 1.0e-9);
    model.append(decay(1.0, 2.0, 5.0, 1.0));
    assertEquals(2.0, model.getFinalTime());
    assertEquals(Math.exp(-0.25), value(model, 0.25), 1.0e-9);
    assertEquals(5.0 * Math.exp(-0.5), value(model, 1.5), 1.0e-9);
  }
}
