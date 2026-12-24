package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Tick and grid line specifications which are functions of the displayed range. */
public class TickFunctionTest extends ExprEvaluatorTestCase {
  @Test
  public void testTicks() {
    check("ExportString(Plot(x,{x,-2,2},Ticks->{{Round(#1),1,Round(#2)}&,Automatic}),\"SVG\")===ExportString(Plot(x,{x,-2,2},Ticks->{{-2,1,2},Automatic}),\"SVG\")", //
        "True");
    check("ExportString(Plot(x,{x,-2,2},Ticks->({Round(#1),Round(#2)}&)),\"SVG\")===ExportString(Plot(x,{x,-2,2},Ticks->{{-2,2},{-2,2}}),\"SVG\")", //
        "True");
    check("Module({f},f(a_,b_):=Range(Ceiling(a),Floor(b));ExportString(ListPlot({2,3,7},Ticks->{Automatic,f}),\"SVG\")===ExportString(ListPlot({2,3,7},Ticks->{Automatic,Range(0,7)}),\"SVG\"))", //
        "True");
  }

  @Test
  public void testNoList() {
    check("ExportString(Plot(x,{x,-2,2},Ticks->{undefinedticks,Automatic}),\"SVG\")===ExportString(Plot(x,{x,-2,2}),\"SVG\")", //
        "True");
  }

  @Test
  public void testFrame() {
    check("ExportString(Plot(x,{x,-2,2},Frame->True,FrameTicks->{{Round(#1),Round(#2)}&,Automatic}),\"SVG\")===ExportString(Plot(x,{x,-2,2},Frame->True,FrameTicks->{{-2,2},Automatic}),\"SVG\")", //
        "True");
    check("ExportString(Plot(x,{x,-2,2},Frame->True,Ticks->({#1,#2}&)),\"SVG\")===ExportString(Plot(x,{x,-2,2},Frame->True),\"SVG\")", //
        "True");
  }

  @Test
  public void testGridLines() {
    check("StringLength(ExportString(Plot(x,{x,-2,2},GridLines->({Round(#1),Round(#2)}&)),\"SVG\"))==StringLength(ExportString(Plot(x,{x,-2,2},GridLines->{{-2,2},{-2,2}}),\"SVG\"))", //
        "True");
  }

  @Test
  public void testDisplayedRange() {
    check("Module({r},Plot(x,{x,-1,1});ExportString(Plot(x,{x,-1,1},Ticks->{(r={#1,#2};{0})&,Automatic}),\"SVG\");r)", //
        "{-1.04167,1.04167}");
    check("Module({r},ExportString(Plot3D(x*y,{x,0,1},{y,0,2},PlotPoints->5,Ticks->{Automatic,(r={#1,#2};{0})&,Automatic}),\"SVG\");r)", //
        "{0.0,2.0}");
  }
}
