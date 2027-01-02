package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Boxes and color gradients. */
public class BoxesAndColorGradientsTest extends ExprEvaluatorTestCase {

  @Test
  public void testFactorialPowerBase() {
    // a factorial base is bracketed, a call is not
    check("{ToBoxes((k!)^3), ToBoxes(HoldForm((k!!)^m)), ToBoxes(g(k)^2)}", //
        "{SuperscriptBox(RowBox({(,RowBox({k,!}),)}),3),TagBox(SuperscriptBox(RowBox({(,RowBox({k,!!}),)}),m),HoldForm),SuperscriptBox(RowBox({g,[,k,]}),2)}");
  }

  @Test
  public void testDerivativeBoxes() {
    // prime marks over the function, from the fourth order on the order in parentheses
    check("{ToBoxes(g'), ToBoxes(Derivative(3)[g][t]), ToBoxes(Derivative(5)[g])} // InputForm", //
        "{SuperscriptBox(\"g\",\"′\",MultilineFunction->None),RowBox({SuperscriptBox(\"g\",\"′′′\",MultilineFunction->None),\"[\",\"t\",\"]\"}),SuperscriptBox(\"g\",TagBox(RowBox({\"(\",\"5\",\")\"}),Derivative),MultilineFunction->None)}");
    // a derivative as the base of a power is bracketed
    check("ToBoxes(Derivative(2)[g]^3) // InputForm", //
        "SuperscriptBox(RowBox({\"(\",SuperscriptBox(\"g\",\"′′\",MultilineFunction->None),\")\"}),\"3\")");
    // the orders of a partial derivative in parentheses
    check("ToBoxes(Derivative(1, 0)[g]) // InputForm", //
        "SuperscriptBox(\"g\",TagBox(RowBox({\"(\",RowBox({\"1\",\",\",\"0\"}),\")\"}),Derivative),MultilineFunction->None)");
  }

  @Test
  public void testTraditionalFormFunctionCall() {
    check("ToBoxes(TraditionalForm(g(u, v) + Cosh(u))) // InputForm", //
        "TagBox(FormBox(RowBox({RowBox({\"g\",\"(\",RowBox({\"u\",\",\",\"v\"}),\")\"}),\"+\",RowBox({\"cosh\",\"(\",\"u\",\")\"})}),TraditionalForm),TraditionalForm,Editable->True)");
    check("ToBoxes(TraditionalForm(Tan(y)^k)) // InputForm", //
        "TagBox(FormBox(RowBox({SuperscriptBox(\"tan\",\"k\"),\"(\",\"y\",\")\"}),TraditionalForm),TraditionalForm,Editable->True)");
    // a fractional power of a function stays a superscript of the call
    check("ToBoxes(TraditionalForm(Log(y)^(2/3))) // InputForm", //
        "TagBox(FormBox(SuperscriptBox(RowBox({\"log\",\"(\",\"y\",\")\"}),RowBox({\"2\",\"/\",\"3\"})),TraditionalForm),TraditionalForm,Editable->True)");
  }

  @Test
  public void testTraditionalFormExponentialAndReciprocal() {
    check("ToBoxes(TraditionalForm(E^(2*y))) // InputForm", //
        "TagBox(FormBox(SuperscriptBox(\"\\[ExponentialE]\",RowBox({\"2\",\" \",\"y\"})),TraditionalForm),TraditionalForm,Editable->True)");
    check("ToBoxes(TraditionalForm(1/Log(y))) // InputForm", //
        "TagBox(FormBox(FractionBox(\"1\",RowBox({\"log\",\"(\",\"y\",\")\"})),TraditionalForm),TraditionalForm,Editable->True)");
    // under the fraction line the power still goes on the function name
    check("ToBoxes(TraditionalForm(1/Log(y)^3)) // InputForm", //
        "TagBox(FormBox(FractionBox(\"1\",RowBox({SuperscriptBox(\"log\",\"3\"),\"(\",\"y\",\")\"})),TraditionalForm),TraditionalForm,Editable->True)");
  }

  @Test
  public void testTraditionalFormCurriedCall() {
    check("ToBoxes(TraditionalForm(Apply(h(u), {w}))) // InputForm", //
        "TagBox(FormBox(RowBox({RowBox({\"h\",\"(\",\"u\",\")\"}),\"(\",\"w\",\")\"}),TraditionalForm),TraditionalForm,Editable->True)");
  }

  @Test
  public void testPiecewiseBox() {
    check("ToBoxes(Piecewise({{p, q > 0}, {s, q < -1}}, r)) // InputForm", //
        "TagBox(GridBox({{\"\\[Piecewise]\",GridBox({{\"p\",RowBox({\"q\",\">\",\"0\"})},{\"s\",RowBox({\"q\",\"<\",RowBox({\"-\",\"1\"})})},{\"r\",TagBox(\"True\",\"PiecewiseDefault\",AutoDelete->True)}},"
            + "ColumnAlignments->{Left},ColumnSpacings->1.2`,ColumnWidths->Automatic,AllowedDimensions->{2,Automatic},Selectable->True,Editable->True)}},"
            + "ColumnAlignments->{Left},ColumnSpacings->0.5`,ColumnWidths->Automatic),\"Piecewise\",SyntaxForm->Equal,SelectWithContents->True,StripWrapperBoxes->True,Selectable->False,Editable->False,DeleteWithContents->True)");
    check("ToBoxes(TraditionalForm(Piecewise({{p, q > 0}}))) // InputForm", //
        "TagBox(FormBox(TagBox(GridBox({{\"\\[Piecewise]\",GridBox({{\"p\",RowBox({\"q\",\">\",\"0\"})},{\"0\",TagBox(\"True\",\"PiecewiseDefault\",AutoDelete->True)}},"
            + "ColumnAlignments->{Left},ColumnSpacings->1.2`,ColumnWidths->Automatic,AllowedDimensions->{2,Automatic},Selectable->True,Editable->True)}},"
            + "ColumnAlignments->{Left},ColumnSpacings->0.5`,ColumnWidths->Automatic),\"Piecewise\",SyntaxForm->Equal,SelectWithContents->True,StripWrapperBoxes->True,Selectable->False,Editable->False,DeleteWithContents->True),TraditionalForm),TraditionalForm,Editable->True)");
  }

  @Test
  public void testBlendLABColor() {
    check("Blend({LABColor(0.1, 0.2, 0.3), LABColor(0.5, 0.0, -0.1)}, 0.5)", //
        "LABColor(0.3,0.1,0.1)");
    // a LAB color among RGB colors is blended as an RGB color
    check("Head(Blend({LABColor(0.5, 0.0, 0.0), RGBColor(0, 0, 1)}, 0.5))", //
        "RGBColor");
  }

  @Test
  public void testBlendOpacity() {
    // the opacity is blended too, a color without one is opaque
    check("Blend({Opacity(1/4, Green), Red}, 1/3)", //
        "RGBColor(1/3,2/3,0,1/2)");
    check("Blend({Red, Opacity(0.6, Blue)}, 0.5)", //
        "RGBColor(0.5,0.0,0.5,0.8)");
    check("Blend({Opacity(1/3, Red), Opacity(1/3, Blue), Green})", //
        "RGBColor(1/3,1/3,1/3,5/9)");
    check("Blend({GrayLevel(0), Opacity(1/2, GrayLevel(1))}, 1/2)", //
        "GrayLevel(1/2,3/4)");
    check("Blend({Opacity(1/2, Red), Blue}, {1, 3})", //
        "RGBColor(1/4,0,3/4,7/8)");
    // an end of the blend with an opacity is that color directive with the opacity
    check("Blend({Opacity(1/3, Green), Blue}, -1)", //
        "RGBColor(0,1,0,1/3)");
  }

  @Test
  public void testBarLegendPlacement() {
    check("Plot(Sin(t), {t, 0, 2}, PlotLegends -> BarLegend(\"TemperatureMap\"))[[2]]", //
        "Placed(BarLegend(TemperatureMap),After)");
    check(
        "{Head(#), #[[2]], #[[1, 2]]}&(Plot({t, 2*t}, {t, 0, 1}, PlotLegends -> {\"p\", \"q\"})[[2]])", //
        "{Placed,After,{p,q}}");
    // a placement the caller gives is kept
    check("Plot(t^2, {t, -1, 1}, PlotLegends -> Placed(BarLegend(\"Rainbow\"), Before))[[2]]", //
        "Placed(BarLegend(Rainbow),Before)");
    // the legends of nested Show calls are drawn without their placements
    check("q1 = Plot(t, {t, 0, 1}, PlotLegends -> {\"first\"}); "
        + "q2 = Plot(t^2, {t, 0, 1}, PlotLegends -> {\"second\"}); "
        + "q3 = Plot(t^3, {t, 0, 1}, PlotLegends -> {\"third\"}); "
        + "s = Show(Show(q1, q2), q3); svg = ExportString(s, \"SVG\"); "
        + "{Length(s[[2]]), Head(s[[2, 1, 1]]), StringContainsQ(svg, \"first\"), StringContainsQ(svg, \"third\"), "
        + "StringContainsQ(svg, \"Placed\")}", //
        "{2,Placed,True,True,False}");
  }

  @Test
  public void testThemeGradient() {
    check("g = \"WL14DefaultDensityGradient\"; c = ColorData(g, 0.6); "
        + "{Head(c), c === ColorData(g)[0.6] === Blend(g, 0.6), ColorData(g, \"Name\"), ColorData(g, \"Range\")}", //
        "{LABColor,True,WL14 default density gradient,{0,1}}");
    check("Length(ColorData(\"WL14DefaultDensityGradient\", \"BlendArgument\"))", //
        "4");
    check(
        "ColorData(\"WL14DefaultDensityGradient\")[1.5] === "
            + "Last(ColorData(\"WL14DefaultDensityGradient\", \"BlendArgument\"))", //
        "True");
  }

  @Test
  public void testBaseOfAPowerInParentheses() {
    check("MakeBoxes((u/v)^3) // InputForm", //
        "SuperscriptBox(RowBox({\"(\",FractionBox(\"u\",\"v\"),\")\"}),\"3\")");
    check("ToBoxes((3/5)^w) // InputForm", //
        "SuperscriptBox(RowBox({\"(\",FractionBox(\"3\",\"5\"),\")\"}),\"w\")");
    check("MakeBoxes((w--)^2) // InputForm", //
        "SuperscriptBox(RowBox({\"(\",RowBox({\"w\",\"--\"}),\")\"}),\"2\")");
  }

  @Test
  public void testHeldSums() {
    check("MakeBoxes((u + v) + w) // InputForm", //
        "RowBox({RowBox({\"(\",RowBox({\"u\",\"+\",\"v\"}),\")\"}),\"+\",\"w\"})");
    check("MakeBoxes(u + v - 2*w + z - 4) // InputForm", //
        "RowBox({\"u\",\"+\",\"v\",\"-\",RowBox({\"2\",\" \",\"w\"}),\"+\",\"z\",\"-\",\"4\"})");
  }

  @Test
  public void testImaginaryNumbers() {
    check("ToBoxes({I/7, -I/7, 3*I/7}) // InputForm", //
        "RowBox({\"{\",RowBox({FractionBox(\"I\",\"7\"),\",\",RowBox({\"-\",FractionBox(\"I\",\"7\")}),\",\",FractionBox(RowBox({\"3\",\" \",\"I\"}),\"7\")}),\"}\"})");
    check("ToBoxes({-5*I, 2 - I/7}) // InputForm", //
        "RowBox({\"{\",RowBox({RowBox({RowBox({\"-\",\"5\"}),\" \",\"I\"}),\",\",RowBox({\"2\",\"-\",FractionBox(\"I\",\"7\")})}),\"}\"})");
    check("ToBoxes({-5*I*w, I*w/7}) // InputForm", //
        "RowBox({\"{\",RowBox({RowBox({RowBox({\"-\",\"5\"}),\" \",\"I\",\" \",\"w\"}),\",\",FractionBox(RowBox({\"I\",\" \",\"w\"}),\"7\")}),\"}\"})");
  }

  @Test
  public void testTagUnsetBoxes() {
    check("MakeBoxes(k/:g(k)=.) // InputForm", //
        "RowBox({\"k\",\"/:\",RowBox({\"g\",\"[\",\"k\",\"]\"}),\"=.\"})");
  }

  @Test
  public void testMatrixFormBoxes() {
    check("ToBoxes(MatrixForm({{u, 1}}))[[1,1,3]] // InputForm", //
        "GridBox({{\"u\",\"1\"}},RowSpacings->1,ColumnSpacings->1,RowAlignments->Baseline,ColumnAlignments->Center)");
    check("ToExpression(ToBoxes(MatrixForm({{u, 1}, {2, v}}))) === MatrixForm({{u, 1}, {2, v}})", //
        "True");
  }

  @Test
  public void testFormWithoutBoxes() {
    check("Head(MakeBoxes(u, OutputForm))", //
        "MakeBoxes");
    // a definition for the form and a form of a package
    check("shown /: MakeBoxes(shown(u_), OutputForm) := \"text\"; MakeBoxes(shown(3), OutputForm)", //
        "text");
    check("MakeBoxes(u, packageform)", //
        "u");
  }

  @Test
  public void testTemplatesInLabels() {
    check("StringCount(ExportString(Graphics({Text(RawBoxes(RowBox({TemplateBox({\"u\"}, \"Abs\"),"
        + " TemplateBox({\"p\", \"q\", \"r\", \"s\"}, \"Hypergeometric2F1\"),"
        + " RadicalBox(\"w\", \"3\", MultilineFunction -> None)})), {0, 0})}), \"SVG\"),"
        + " {\"|u|\", \"₂F₁(p,q;r;s)\", \"³√w\"})", //
        "3");
  }

  /** The default colours of a field are the ones of the default density gradient. */
  @Test
  public void testDefaultFieldColors() {
    String gradient = "{{0.54,0.06,0.39},{0.81,0.11,0.37},{0.93,0.39,0.36},"
        + "{1.0,0.62,0.39},{1.0,0.86,0.61}}";
    check("Round(List @@@ DeleteDuplicates(Cases(ContourPlot(x, {x, 0, 1}, {y, 0, 1}, "
        + "Contours -> {0.2, 0.4, 0.6, 0.8}), _RGBColor, Infinity)), 0.01)", //
        gradient);
    check("b = Cases(DensityPlot(x, {x, 0, 1}, {y, 0, 1}, PlotLegends -> Automatic), "
        + "Blend(c_, _) :> c, Infinity, Heads -> True); "
        + "Round(Map(List @@ Blend(First(b), #) &, {0.1, 0.3, 0.5, 0.7, 0.9}), 0.01)", //
        gradient);
  }
}
