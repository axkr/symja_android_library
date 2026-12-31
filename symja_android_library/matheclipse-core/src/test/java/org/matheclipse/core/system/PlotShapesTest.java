package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Shapes of the arrows of vector and stream plots, and a color function in a list. */
public class PlotShapesTest extends ExprEvaluatorTestCase {

  private static final String LENGTHS =
      "Length(Union(Round(Cases(#,Arrow(Tube({a_,b_},___)):>Norm(a-b),Infinity),0.001)))&";

  @Test
  public void testVectorPlot3DLengths() {
    String plot = "VectorPlot3D({x,2*y,z},{x,-1,1},{y,-1,1},{z,-1,1},VectorPoints->3";
    check("(" + LENGTHS + ")[" + plot + ")]", //
        "1");
    check("(" + LENGTHS + ")[" + plot + ",VectorScaling->Automatic)]>1", //
        "True");
    check("(" + LENGTHS + ")[" + plot + ",VectorScale->0.3)]>1", //
        "True");
  }

  @Test
  public void testStreamStyleLine() {
    check("p=StreamPlot({1,x},{x,-1,1},{y,-1,1},StreamStyle->\"Line\");"
        + "{Count(p,_Arrow,Infinity),Count(p,_Line,Infinity)>0}", //
        "{0,True}");
  }

  @Test
  public void testColorFunctionInList() {
    check("DensityPlot(x-y,{x,0,1},{y,0,1},ColorFunction->{\"SolarColors\"})==="
        + "DensityPlot(x-y,{x,0,1},{y,0,1},ColorFunction->\"SolarColors\")", //
        "True");
  }

  @Test
  public void testElementValence() {
    check("ElementData(#,\"Valence\")&/@{\"Nitrogen\",20,74,110}", //
        "{3,2,6,Missing(Unknown)}");
  }
}
