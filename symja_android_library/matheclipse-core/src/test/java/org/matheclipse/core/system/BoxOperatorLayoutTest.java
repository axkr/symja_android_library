package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Operators whose boxes are more than a call: they read back as the expression. */
public class BoxOperatorLayoutTest extends ExprEvaluatorTestCase {

  private void checkReadBack(String expression, String form) {
    check("MakeExpression(MakeBoxes(" + expression + ", " + form + "), " + form
        + ")===HoldComplete(" + expression + ")", //
        "True");
  }

  @Test
  public void testAccents() {
    for (String accent : new String[] {"OverBar", "OverHat", "OverDot", "OverTilde", "OverVector",
        "UnderBar", "SuperStar", "SuperPlus", "SuperMinus", "SuperDagger", "SubStar", "SubPlus",
        "SubMinus"}) {
      checkReadBack(accent + "(m+n)", "StandardForm");
    }
  }

  @Test
  public void testDerivatives() {
    for (String derivative : new String[] {"D(g(u,v),u)", "D(g(u,v),{u,3})", "D(g(u,v),u,{v,2})",
        "D(g(u,v),{{u,v}})", "D(g(u)/u,u)", "Dt(p)", "Dt(p,q)", "Dt(p,{q,2})", "Dt(p/q,q)",
        "2*Dt(p+q)"}) {
      checkReadBack(derivative, "TraditionalForm");
    }
    check("MakeExpression(FractionBox(RowBox({\"\\[DifferentialD]\",\"p\"}),"
        + "RowBox({\"\\[DifferentialD]\",\"q\"})), TraditionalForm)", //
        "HoldComplete(Dt(p,q))");
    // a sign without the order of the derivative
    check("MakeExpression(FractionBox(RowBox({\"\\[PartialD]\",\"p\"}),"
        + "RowBox({RowBox({\"\\[PartialD]\",\"q\"}),RowBox({\"\\[PartialD]\",\"r\"})})),"
        + " TraditionalForm)", //
        "HoldComplete(D(p,q,r))");
    // the orders don't belong together: this is a quotient
    check("FreeQ(MakeExpression(FractionBox(RowBox({SuperscriptBox(\"\\[PartialD]\",\"3\"),\"p\"}),"
        + "RowBox({RowBox({\"\\[PartialD]\",\"q\"}),RowBox({\"\\[PartialD]\",\"r\"})})),"
        + " TraditionalForm), D(_,__))", //
        "True");
  }

  @Test
  public void testNabla() {
    checkReadBack("Div(g(u,v), {u,v})", "TraditionalForm");
    checkReadBack("Laplacian(g(u,v), {u,v})", "TraditionalForm");
    check("MakeExpression(TemplateBox({\"p\",RowBox({\"{\",RowBox({\"u\",\",\",\"v\"}),\"}\"})},"
        + "\"Grad\"), StandardForm)", //
        "HoldComplete(Grad(p,{u,v}))");
  }

  @Test
  public void testMultipleIntegral() {
    checkReadBack("Integrate(u*v^2, {u,0,2}, {v,1,u})", "TraditionalForm");
    checkReadBack("Integrate(u*v^2, u, v)", "TraditionalForm");
  }

  @Test
  public void testLimitAndQuantifier() {
    check("MakeExpression(RowBox({UnderscriptBox(\"\\[Limit]\","
        + "RowBox({\"u\",\"\\[Rule]\",SuperscriptBox(\"3\",\"-\")})),RowBox({\"p\",\"+\",\"u\"})}),"
        + " StandardForm)", //
        "HoldComplete(Limit(p+u,u->3,Direction->FromBelow))");
    check("MakeExpression(RowBox({SubscriptBox(\"\\[ForAll]\",RowBox({\"u\",\",\",\"p\"})),\"q\"}),"
        + " StandardForm)", //
        "HoldComplete(ForAll(u,p,q))");
  }

  @Test
  public void testTemplates() {
    check("MakeExpression(TemplateBox({\"n\",\"u\"},\"BesselK\"), TraditionalForm)", //
        "HoldComplete(BesselK(n,u))");
    check("MakeExpression(TemplateBox({\"n\",\"u\"},\"Gamma2\"), TraditionalForm)", //
        "HoldComplete(Gamma(n,u))");
    check("MakeExpression(TemplateBox({RowBox({\"m\",\",\",\"n\"})},\"KroneckerDeltaSeq\"),"
        + " TraditionalForm)", //
        "HoldComplete(KroneckerDelta(m,n))");
    check("MakeExpression(TemplateBox({\"p\",\"q\"},\"MyOwn\",InterpretationFunction->"
        + "(RowBox({\"h\",\"[\",RowBox({Slot(2),\",\",Slot(1)}),\"]\"})&)), StandardForm)", //
        "HoldComplete(h(q,p))");
    // a template without a known name is the function with its name
    check("MakeExpression(TemplateBox({\"p\",\"q\"},\"MyOwn\"), StandardForm)", //
        "HoldComplete(myown(p,q))");
  }

  @Test
  public void testTraditionalOperators() {
    for (String operator : new String[] {"ForAll(u,p,q)", "Exists({u,v},q)", "a&&ForAll(u,p||q)",
        "LaplaceTransform(g(t),t,s)", "InverseLaplaceTransform(g(s),s,t)",
        "FourierTransform(g(t),t,w)", "InverseFourierTransform(g(w),w,t)^2+1", "Log(p,q+1)",
        "Log(p,q)^2"}) {
      checkReadBack(operator, "TraditionalForm");
    }
    check("MakeBoxes(ForAll(u,p,q), TraditionalForm)", //
        "RowBox({SubscriptBox(∀,RowBox({u,,,p})),q})");
    check("MakeBoxes(Log(p,q)^2, TraditionalForm)", //
        "RowBox({SubsuperscriptBox(log,p,2),(,q,)})");
    check("MakeBoxes(LaplaceTransform(g(t),t,s), TraditionalForm)", //
        "RowBox({RowBox({SubscriptBox(ℒ,t),[,RowBox({g,(,t,)}),]}),RowBox({(,s,)})})");
  }
}
