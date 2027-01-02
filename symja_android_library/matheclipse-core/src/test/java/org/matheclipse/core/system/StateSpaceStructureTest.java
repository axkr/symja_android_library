package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Tests for the Gramians, transformations, decompositions and parts of state-space models and for
 * <code>StateResponse</code>.
 */
public class StateSpaceStructureTest extends ExprEvaluatorTestCase {

  private static final String UNCONTROLLABLE =
      "StateSpaceModel({{{-1,1,0},{1,-1,0},{0,0,-3}},{{1},{1},{0}},{{1,2,1}},{{5}}})";
  /** A slow state, which the input doesn't reach, and a chain of two fast states. */
  private static final String DESCRIPTOR =
      "StateSpaceModel({{{-2,0,0,0},{0,-1,0,0},{0,0,1,0},{0,0,0,1}},{{1},{0},{2},{1}},"
          + "{{1,1,1,0}},{{0}},{{1,0,0,0},{0,1,0,0},{0,0,0,1},{0,0,0,0}}})";

  @Test
  public void testControllabilityGramian() {
    check("ControllabilityGramian(StateSpaceModel({{{-2,0},{0,-5}},{{1},{3}},{{1,1}}}))", //
        "{{1/4,3/7},{3/7,9/10}}");
    check("ObservabilityGramian(StateSpaceModel({{{-2,0},{0,-5}},{{1},{3}},{{1,2}}}))", //
        "{{1/4,2/7},{2/7,2/5}}");
    check("ControllabilityGramian(StateSpaceModel({{{p}},{{q}},{{r}}}))", //
        "{{-q^2/(2*p)}}");
    // the sum of a^k.b.b*.a*^k
    check("ControllabilityGramian(StateSpaceModel({{{1/2}},{{3}},{{1}}},SamplingPeriod->2))", //
        "{{12}}");
    check("ObservabilityGramian(StateSpaceModel({{{1/2,1},{0,1/3}},{{0},{1}},{{1,1}}},"
        + "SamplingPeriod->1))", //
        "{{4/3,2},{2,33/8}}");
  }

  @Test
  public void testGramianOfUnstableModel() {
    check("ControllabilityGramian(StateSpaceModel({{{2}},{{1}},{{1}}}))", //
        "ControllabilityGramian(StateSpaceModel({{{2}},{{1}},{{1}}}))");
    check("ControllabilityGramian(StateSpaceModel({{{-2}},{{1}},{{1}}},SamplingPeriod->1))", //
        "ControllabilityGramian(StateSpaceModel({{{-2}},{{1}},{{1}}},SamplingPeriod->1))");
  }

  @Test
  public void testGramiansOfDescriptorModel() {
    // the slow part x1' = -2*x1 + u, the fast part x3 = -2*u - u', x4 = -u
    check("ControllabilityGramian(" + DESCRIPTOR + ")", //
        "{{{1/4,0,0,0},{0,0,0,0},{0,0,0,0},{0,0,0,0}},"
            + "{{0,0,0,0},{0,0,0,0},{0,0,5,2},{0,0,\n2,1}}}");
  }

  @Test
  public void testStateSpaceTransform() {
    String sys = "StateSpaceModel({{{1,2},{3,4}},{{0},{1}},{{1,0}},{{0}}})";
    String result = "StateSpaceModel({{{-2,-4},{3,7}},{{-1},{1}},{{1,1}},{{0}}})";
    check("StateSpaceTransform(" + sys + ",{{1,1},{0,1}})", result);
    check("StateSpaceTransform(" + sys + ",{{{1,1},{0,1}},Automatic})", result);
    check("StateSpaceTransform(" + sys + ",{Automatic,{{1,-1},{0,1}}})", result);
    // the equations of a descriptor model are multiplied by another matrix
    check("StateSpaceTransform(StateSpaceModel({{{a}},{{b}},{{c}},{{d}},{{e}}}),{{{p}},{{q}}})", //
        "StateSpaceModel({{{a*p*q}},{{b*q}},{{c*p}},{{d}},{{e*p*q}}})");
    check("StateSpaceTransform(StateSpaceModel({{{a}},{{b}},{{c}},{{d}}}),{{p}},"
        + "DescriptorStateSpace->True)", //
        "StateSpaceModel({{{a*p}},{{b}},{{c*p}},{{d}},{{p}}})");
    check("Head(StateSpaceTransform(" + sys + ",{{1,1},{1,1}}))", "StateSpaceTransform");
  }

  @Test
  public void testNonlinearTransform() {
    String sys = "AffineStateSpaceModel({{x2,-x1+x1^2},{{0},{1}},{x1}},{{x1,1},x2},{u})";
    String result = "AffineStateSpaceModel({{-z1+z2,-2*z1+z1^2+z2},{{0},{1}},{z1},{{0}}},"
        + "{{z1,1},{z2,\n1}},{u})";
    check("StateSpaceTransform(" + sys + ",{{x1->z1,x2->z2-z1},{z1,z2}})", result);
    check("StateSpaceTransform(" + sys + ",{Automatic,{z1->x1,z2->x1+x2}})", result);
    check("StateSpaceTransform(" + sys + ",{{x1->z1,x2->z2-z1},{z1->x1,z2->x1+x2}})", result);
    // a cubic feedback disappears for z2 = x1^3 + x2
    check("StateSpaceTransform(NonlinearStateSpaceModel({{x1^3+x2,u},{x1}},{x1,x2},{u}),"
        + "{{x1->z1,x2->z2-z1^3},{z1,z2}})", //
        "NonlinearStateSpaceModel({{z2,u+3*z1^2*z2},{z1}},{z1,z2},{u})");
  }

  @Test
  public void testControllableDecomposition() {
    check("ControllableDecomposition(" + UNCONTROLLABLE + ")", //
        "{{{1},{1},{0}},StateSpaceModel({{{0}},{{1}},{{3}},{{5}}})}");
    check("ObservableDecomposition(StateSpaceModel({{{a1,0},{0,a2}},{{b1},{b2}},{{0,c2}},{{0}}}))", //
        "{{{0},{1}},StateSpaceModel({{{a2}},{{b2}},{{c2}},{{0}}})}");
    // the decomposition is a transformation of the states
    check("({p,sys}=ControllableDecomposition(" + UNCONTROLLABLE + ");"
        + "StateSpaceTransform(" + UNCONTROLLABLE + ",p)===sys)", "True");
    check("({p,sys}=ObservableDecomposition(" + DESCRIPTOR + ");"
        + "StateSpaceTransform(" + DESCRIPTOR + ",p)===sys)", "True");
  }

  @Test
  public void testMinimalStateSpaceModel() {
    check("MinimalStateSpaceModel(StateSpaceModel({{{-1,0,0},{0,-2,0},{0,0,-3}},{{1},{1},{0}},"
        + "{{1,0,1}},{{5}}}))", //
        "StateSpaceModel({{{-1}},{{1}},{{1}},{{5}}})");
    check("MinimalStateSpaceModel(StateSpaceModel({{{-1.0,0,0},{0,-2,0},{0,0,-3}},{{1},{1},{0}},"
        + "{{1,0,1}},{{5}}}))", //
        "StateSpaceModel({{{-1.0}},{{1}},{{1}},{{5}}})");
    check("MinimalStateSpaceModel(StateSpaceModel({{{-1,0},{0,-2}},{{0},{1}},{{1,0}},{{5}}}))", //
        "StateSpaceModel({{},{},{},{{5}}})");
    // the slow state without an input is left out
    check("MinimalStateSpaceModel(" + DESCRIPTOR + ")", //
        "StateSpaceModel({{{-2,0,0},{0,1,0},{0,0,1}},{{1},{2},{1}},{{1,1,0}},{{0}},"
            + "{{1,0,\n0},{0,0,1},{0,0,0}}})");
    String minimal = "StateSpaceModel({{{-2,0},{0,-5}},{{1},{3}},{{1,1}},{{0}}})";
    check("MinimalStateSpaceModel(" + minimal + ")", minimal);
  }

  @Test
  public void testInexactDescriptorModel() {
    // a transformed copy of a model with the transfer function 1/(s+2), whose other three states
    // are fast, not controllable or not observable
    check("(t={{1.0,2,0,1},{0,1,1,0},{1,0,2,1},{0,1,0,3}};q={{2.0,1,0,0},{1,1,1,0},{0,1,3,1},{1,0,0,2}};"
        + "sys=StateSpaceTransform(StateSpaceModel({DiagonalMatrix({-2,-3,-100,1}),{{1},{0},{1},{0}},"
        + "{{1,1,0,0}},{{0}},DiagonalMatrix({1,1,1,0})}),{t,q});"
        + "m=MinimalStateSpaceModel(sys);"
        + "{Length(m[[1,1]]),Chop(m[[1,3]].Inverse(m[[1,5]]-m[[1,1]]).m[[1,2]]-1/3,10^-9)})", //
        "{1,{{0}}}");
  }

  @Test
  public void testUncontrollableInexactModelTerminates() {
    // with rounding errors the rank of the reached space may become smaller
    check("Length(First(First(MinimalStateSpaceModel(StateSpaceModel("
        + "{{{0.1,0.2,0.3},{0.2,0.4,0.6},{0.3,0.6,0.9}},{{0.1},{0.2},{0.3}},{{1,1,1}}})))))", "1");
  }

  @Test
  public void testJordanModelDecomposition() {
    check("JordanModelDecomposition(StateSpaceModel({{{0,1},{-2,-3}},{{0},{1}},{{1,0}},{{0}}}))", //
        "{{{-1,-1},{2,1}},StateSpaceModel({{{-2,0},{0,-1}},{{1},{-1}},{{-1,-1}},{{0}}})}");
    check("JordanModelDecomposition(StateSpaceModel({{{1,1},{-1,3}},{{0},{1}},{{1,0}},{{0}}}))[[2,1,1]]", //
        "{{2,1},{0,2}}");
  }

  @Test
  public void testInternallyBalancedDecomposition() {
    // both Gramians are the diagonal matrix with the Hankel singular values
    check("({p,sys}=InternallyBalancedDecomposition(StateSpaceModel({{{-2,1},{0,-3}},{{0},{1}},"
        + "{{1,0}},{{0}}}));{wc,wo}={ControllabilityGramian(sys),ObservabilityGramian(sys)};"
        + "{Chop(wc-wo),Chop(wc[[1,2]]),wc[[1,1]]>wc[[2,2]]>0})", //
        "{{{0,0},{0,0}},0,True}");
    check("InternallyBalancedDecomposition(StateSpaceModel({{{-1,0},{0,-2}},{{1},{0}},{{1,1}},"
        + "{{0}}}))", //
        "InternallyBalancedDecomposition(StateSpaceModel({{{-1,0},{0,-2}},{{1},{0}},{{1,1}},{{\n"
            + "0}}}))");
    // {{p, q}, sys} for a descriptor model
    check("(d=StateSpaceModel({{{-2,0,0},{0,1,0},{0,0,1}},{{1},{2},{1}},{{1,1,0}},{{0}},"
        + "{{1,0,0},{0,0,1},{0,0,0}}});{t,sys}=InternallyBalancedDecomposition(d);"
        + "Chop(First(StateSpaceTransform(d,t))-First(sys),10^-9)//Flatten//Union)", //
        "{0}");
  }

  @Test
  public void testSystemsModelExtract() {
    String sys = "StateSpaceModel({{{1,2},{3,4}},{{5,6},{7,8}},{{9,10},{11,12}},{{13,14},{15,16}}})";
    check("SystemsModelExtract(" + sys + ",2)", //
        "StateSpaceModel({{{1,2},{3,4}},{{6},{8}},{{9,10},{11,12}},{{14},{16}}})");
    check("SystemsModelExtract(" + sys + ",All,{-1})", //
        "StateSpaceModel({{{1,2},{3,4}},{{5,6},{7,8}},{{11,12}},{{15,16}}})");
    check("SystemsModelExtract(" + sys + ",{2,1},1,{2})", //
        "StateSpaceModel({{{4}},{{8,7}},{{10}},{{14,13}}})");
    check("SystemsModelExtract(TransferFunctionModel({{1/s,1/(s+1)},{2,E^(-s)/s}},s),2)", //
        "TransferFunctionModel({{{1},{E^(-s)}},{{1+s},{s}}},s)");
    // the other state keeps its operating value 3, the other input 2
    check("SystemsModelExtract(NonlinearStateSpaceModel({{x1*x2+u,v-x2},{x1,x1+v^2}},"
        + "{{x1,3},x2},{u,{v,2}}),1,2,2)", //
        "NonlinearStateSpaceModel({{2-x2},{7}},{x2},{u})");
  }

  @Test
  public void testSystemsModelDelete() {
    String sys = "StateSpaceModel({{{1,2},{3,4}},{{5,6},{7,8}},{{9,10},{11,12}},{{13,14},{15,16}}})";
    check("SystemsModelDelete(" + sys + ",1)", //
        "StateSpaceModel({{{1,2},{3,4}},{{6},{8}},{{9,10},{11,12}},{{14},{16}}})");
    check("SystemsModelDelete(" + sys + ",None,None,1)", //
        "StateSpaceModel({{{4}},{{7,8}},{{10},{12}},{{13,14},{15,16}}})");
    check("SystemsModelDelete(TransferFunctionModel({{1/s,1/(s+1)},{2,1/s^2}},s),1,2)", //
        "TransferFunctionModel({{{1}},1+s},s)");
    check("Head(SystemsModelDelete(" + sys + ",All))", "SystemsModelDelete");
    check("Head(SystemsModelDelete(" + sys + ",3))", "SystemsModelDelete");
  }

  @Test
  public void testStateResponse() {
    check("StateResponse(StateSpaceModel({{{-2}},{{1}}}),1,t)", //
        "{1/2-1/(2*E^(2*t))}");
    check("StateResponse({StateSpaceModel({{{-2}},{{1}}}),{3}},0,t)", //
        "{3/E^(2*t)}");
    // without the second input, and each input alone
    check("StateResponse(StateSpaceModel({{{-1,0},{0,-3}},{{1,0},{0,1}},{{1,0}}}),{1},t)", //
        "{1-1/E^t,0}");
    check("StateResponse(StateSpaceModel({{{-1,0},{0,-3}},{{1,0},{0,1}},{{1,0}}}),1,t)", //
        "{{1-1/E^t,0},{0,1/3-1/(3*E^(3*t))}}");
    check("Round(1000*(StateResponse({NonlinearStateSpaceModel({{-x^2+u},{x}},{x},{u}),{2}},0,"
        + "{t,0,3})/.t->2.0))", //
        "{400}");
  }

  @Test
  public void testStateResponseOfDescriptorModel() {
    // x1' = -x1 + u, 0 = x2 + u
    check("StateResponse(StateSpaceModel({{{-1,0},{0,1}},{{1},{1}},{{1,1}},{{0}},{{1,0},{0,0}}}),"
        + "Sin(t),t)", //
        "{1/(2*E^t)-Cos(t)/2+Sin(t)/2,-Sin(t)}");
    // x2' = x1, 0 = x2 + u
    check("StateResponse(StateSpaceModel({{{1,0},{0,1}},{{0},{1}},{{1,1}},{{0}},{{0,1},{0,0}}}),"
        + "Sin(t),t)", //
        "{-Cos(t),-Sin(t)}");
  }

  @Test
  public void testSampledStateResponse() {
    check("StateResponse(StateSpaceModel({{{a}},{{b}}},SamplingPeriod->1),{u0,u1,u2})", //
        "{{0,b*u0,a*b*u0+b*u1}}");
    check("StateResponse(StateSpaceModel({{{1/2}},{{1}}},SamplingPeriod->1),n,n)", //
        "{-4+2^(2-n)+2*n}");
    check("StateResponse(StateSpaceModel({{{1/2}},{{1}}},SamplingPeriod->1),n,{n,0,4})", //
        "{{0,0,1,5/2,17/4}}");
    // a delay by one and two steps
    check("StateResponse(StateSpaceModel({{{0,1},{0,0}},{{0},{1}}},SamplingPeriod->1),UnitStep(n),n)", //
        "{UnitStep(-2+n),UnitStep(-1+n)}");
    // the formula gives the same states as the steps
    String sys = "{StateSpaceModel({{{1,1,0},{0,0,1},{0,0,0}},{{0},{1},{2}}},SamplingPeriod->1),"
        + "{3,4,5}}";
    check("(r=StateResponse(" + sys + ",n^2,n);Transpose(Table(r/.n->j,{j,0,5}))==="
        + "StateResponse(" + sys + ",n^2,{n,0,5}))", "True");
  }

  @Test
  public void testStatesWithDifferentUnits() {
    // a resonant circuit in SI units; no state is superfluous
    String circuit = "StateSpaceModel({{{0.0,-1.0*10^6},{1.0*10^12,-1.0*10^9}},{{1.0*10^6},{0}},{{0,1}}})";
    check("MinimalStateSpaceModel(" + circuit + ")===" + circuit, "True");
    check("Part(ControllableDecomposition(" + circuit + "),1)", "{{1,0},{0,1}}");
    check("Part(ObservableDecomposition(" + circuit + "),1)", "{{1,0},{0,1}}");
    // both states are reached; the output shows only the second one
    check("(sys=MinimalStateSpaceModel(StateSpaceModel({{{-1.0,0},{0,-2.0}},{{1.0*10^12},{1.0}},"
        + "{{0,1}}}));{Length(sys[[1,1]]),sys[[1,1]],sys[[1,3]].sys[[1,2]]})", //
        "{1,{{-2.0}},{{1.0}}}");
    // the third state isn't reached
    check("MinimalStateSpaceModel(StateSpaceModel({{{-1.0,0,0},{0,-2.0,0},{0,0,-3.0}},"
        + "{{1.0*10^12},{1.0},{0}},{{1,1,1}}}))", //
        "StateSpaceModel({{{-1.0,0},{0,-2.0}},{{1.*10^12},{1.0}},{{1,1}},{{0}}})");
  }

  @Test
  public void testTransformPairWithoutDescriptor() {
    // q.p isn't the identity matrix and becomes the descriptor matrix
    check("StateSpaceTransform(StateSpaceModel({{{a}},{{b}},{{c}},{{d}}}),{{{2}},{{3}}})", //
        "StateSpaceModel({{{6*a}},{{3*b}},{{2*c}},{{d}},{{6}}})");
    check("StateSpaceTransform(StateSpaceModel({{{a}},{{b}},{{c}},{{d}}}),{{{p}},{{1/p}}})", //
        "StateSpaceModel({{{a}},{{b/p}},{{c*p}},{{d}}})");
  }

  @Test
  public void testTransformDiscreteNonlinearModel() {
    // the next state z is x^2+u-1 with x = z+1
    String sys = "NonlinearStateSpaceModel({{x^2+u},{x}},{{x,1/2}},{u},SamplingPeriod->1)";
    String result =
        "NonlinearStateSpaceModel({{u+2*z+z^2},{1+z}},{{z,-1/2}},{u},SamplingPeriod->1)";
    check("StateSpaceTransform(" + sys + ",{{x->z+1},{z->x-1}})", result);
    check("StateSpaceTransform(" + sys + ",{{x->z+1},{z}})", result);
    check("StateSpaceTransform(" + sys + ",{Automatic,{z->x-1}})", result);
    check("OutputResponse(" + sys + ",{1,0,2})===OutputResponse(" + result + ",{1,0,2})", "True");
  }

  @Test
  public void testTransformToPolarCoordinates() {
    String model = "AffineStateSpaceModel({{x2,-x1},{{0},{1}},{x1}},";
    String rules = "{x1->r*Cos(w),x2->r*Sin(w)}";
    // the origin has no angle
    check("StateSpaceTransform(" + model + "{x1,x2},{u}),{" + rules
        + ",{r->Sqrt(x1^2+x2^2),w->ArcTan(x1,x2)}})[[2]]", "{r,w}");
    check("StateSpaceTransform(" + model + "{{x1,1},{x2,0}},{u}),{" + rules + ",{r,w}})", //
        "AffineStateSpaceModel({{0,-1},{{Sin(w)},{Cos(w)/r}},{r*Cos(w)},{{0}}},{{r,1},{w,\n0}},{u})");
  }

  @Test
  public void testUncontrollableModelIsNotBalanced() {
    check("(t={{1.3,2.1,1.7},{3.9,7.3,2.2},{1.1,1.6,5.4}};"
        + "Head(InternallyBalancedDecomposition(StateSpaceModel("
        + "{Inverse(t).DiagonalMatrix({-1.0,-2,-3}).t,Inverse(t).{{1},{0},{2}},{{1,1,1}}.t}))))", //
        "InternallyBalancedDecomposition");
  }

  @Test
  public void testGramianOfComplexModel() {
    check("Head(ControllabilityGramian(StateSpaceModel({{{1+I}},{{1}},{{1}}})))", //
        "ControllabilityGramian");
    check("Head(ObservabilityGramian(StateSpaceModel({{{2*I}},{{1}},{{1}}},SamplingPeriod->1)))", //
        "ObservabilityGramian");
    check("ControllabilityGramian(StateSpaceModel({{{-1+I}},{{1}},{{1}}}))", "{{1/2}}");
  }

  @Test
  public void testLabelsOfNonlinearModel() {
    String sys = "AffineStateSpaceModel({{x2,-x1},{{0,1},{1,0}},{x1}},{x1,x2},{u,v},"
        + "SystemsModelLabels->{{\"a\",\"b\"},{\"c\"},{\"p\",\"q\"}})";
    check("Last(SystemsModelDelete(" + sys + ",1))", "SystemsModelLabels->{{b},{c},{p,q}}");
    check("Last(SystemsModelExtract(" + sys + ",2,1,2))", "SystemsModelLabels->{{b},{c},{q}}");
    // the new states have no names
    check("Last(StateSpaceTransform(" + sys + ",{{0,1},{1,0}}))", //
        "SystemsModelLabels->{{a,b},{c},None}");
    check("FreeQ(StateOutputEstimator(" + sys + ",{{1},{2}}),SystemsModelLabels)", "True");
  }

  @Test
  public void testStartOfStateResponse() {
    // the states are 0 at tmin, with and without a formula
    String sys = "StateSpaceModel({{{-1}},{{1}}})";
    check("StateResponse(" + sys + ",t,{t,2,5})", "{-1-E^(2-t)+t}");
    check("Round(1000*(StateResponse({" + sys + ",{0}},t,{t,2,5})/.t->4.0))", "{2865}");
    check("Round(1000*(StateResponse(" + sys + ",t,{t,2,5})/.t->4.0))", "{2865}");
    check("OutputResponse(StateSpaceModel({{{-1}},{{1}},{{2}}}),1,{t,1,5})", "{2*(1-E^(1-t))}");
  }
}
