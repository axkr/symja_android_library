package org.matheclipse.core.graphics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.ExprEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.system.TestTags;
import org.matheclipse.core.interfaces.IExpr;

/**
 * Where <code>Plot3D</code> cuts a surface which leaves the plot range, how
 * <code>ClippingStyle</code> covers the openings, and where <code>Exclusions</code> open it.
 */
@Execution(ExecutionMode.CONCURRENT)
@Order(TestTags.LONG_RUNNING_FIRST)
public class Plot3DClippingTest {

  /** Odd in <code>x</code> and in <code>y</code>, with a pole on both axes. */
  private static final String POLES = "Plot3D(1/(x*y),{x,-2,2},{y,-2,2},PlotPoints->20";

  private ExprEvaluator evaluator;

  @BeforeEach
  public void setUpEngine() {
    Locale.setDefault(Locale.US);
    try {
      F.await();
    } catch (InterruptedException ie) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(ie);
    }
    EvalEngine engine = new EvalEngine(true);
    EvalEngine.set(engine);
    engine.init();
    evaluator = new ExprEvaluator(engine, false, (short) 100);
    // the complexes of a plot, the surface first; the faces of a complex as lists of points
    evaluator.eval("parts(p_):=Cases(p,_GraphicsComplex,Infinity)");
    evaluator.eval("facelist(c_):=Map(c[[1,#]]&,Join@@Cases(c,Polygon(u_,___):>u,Infinity))");
    evaluator.eval("footprint(c_):=Total(Map(Abs(#[[All,1]].RotateLeft(#[[All,2]])"
        + "-#[[All,2]].RotateLeft(#[[All,1]]))/2&,facelist(c)))");
    evaluator.eval("zvalues(c_):=Flatten(Map(#[[All,3]]&,facelist(c)))");
  }

  private double number(String input) {
    final IExpr value = evaluator.eval(input);
    assertTrue(value.isReal(), input + " is no number");
    return value.evalf();
  }

  private void holds(String input) {
    assertEquals("True", evaluator.eval(input).toString(), input);
  }

  @Test
  public void aPoleIsCutOnBothSides() {
    evaluator.eval("s=First(parts(" + POLES + ")))");
    final double low = number("Min(s[[1,All,3]])");
    final double high = number("Max(s[[1,All,3]])");
    assertEquals(high, -low, 1e-6);
    assertTrue(high > 1.0 && high < 10.0, "the range ends at " + high);
  }

  /** Whether the value of the function at a sample is large doesn't make it a pole. */
  @Test
  public void aSurfaceWithoutAPoleIsShownCompletely() {
    for (String f : new String[] {"x^2+y^2", "-x^4-y^4", "x^3*y", "UnitStep(x-y)",
        "FractionalPart(x/3)", "Abs(x)"}) {
      evaluator.eval("c=parts(Plot3D(" + f + ",{x,-2,2},{y,-2,2},PlotPoints->20))");
      holds("Length(c)==1");
    }
    evaluator.eval("c=parts(Plot3D(x^4,{x,-2,2},{y,-2,2},PlotPoints->20))");
    assertEquals(16.0, number("Max(c[[1,1,All,3]])"), 1e-9);
  }

  @Test
  @Tag(TestTags.SLOW)
  public void theOpeningsAreCoveredByFlatGreyCaps() {
    evaluator.eval("c=parts(" + POLES + "));s=First(c);caps=Rest(c)");
    holds("Length(caps)==2");
    evaluator.eval("ends={Min(zvalues(s)),Max(zvalues(s))}");
    holds("Sort(Map(Union(zvalues(#))&,caps))==Map({#}&,ends)");
    holds("FreeQ(caps,Line)&&MatchQ(Cases(caps,_GrayLevel,Infinity),{GrayLevel(_)..})");
    // together they lie under the whole square
    assertEquals(16.0, number("Total(Map(footprint,c))"), 1e-3);
  }

  /** A pole which runs through the samples leaves no holes around them. */
  @Test
  @Tag(TestTags.SLOW)
  public void aPoleThroughTheSamplesLeavesNoGap() {
    for (String f : new String[] {"1/(x+y)", "1/(x*y)", "1/(x^2+y^2)", "Sin(x)/x"}) {
      final String plot = "Plot3D(" + f + ",{x,-2,2},{y,-2,2},PlotPoints->21)";
      assertEquals(16.0, number("Total(Map(footprint,parts(" + plot + ")))"), 1e-3, plot);
    }
  }

  /** A pole between two samples which both lie in the range gets its wall, too. */
  @Test
  public void aPoleBetweenVisibleSamplesIsFound() {
    // the samples next to the pole have the values -10 and 10
    for (String range : new String[] {"{-12,12}", "{-11,40}"}) {
      evaluator.eval("c=parts(Plot3D(1/x,{x,-1.9,1.9},{y,0,2},PlotPoints->20,PlotRange->" + range
          + "));slanted=Select(facelist(First(c)),"
          + "Min(#[[All,3]])<-1&&Max(#[[All,3]])>1&&Max(#[[All,1]])-Min(#[[All,1]])>0.001&)");
      holds("Length(c)==3");
      holds("Length(slanted)==0");
      assertEquals(7.6, number("Total(Map(footprint,c))"), 1e-3);
    }
  }

  /** The surface ends at the region in the height of the function, however steep it is there. */
  @Test
  public void theEdgeOfARegionLiesOnTheSurface() {
    evaluator.eval("s=First(parts(Plot3D(1/(x*y),{x,-2,2},{y,-2,2},PlotPoints->20,"
        + "RegionFunction->(#1^2+#2^2<3&))));upper=Max(zvalues(s));"
        + "rim=Select(s[[1]],Abs(#[[1]]^2+#[[2]]^2-3)<0.001&&Abs(#[[3]])<0.99*upper"
        + "&&Abs(#[[1]])>0.001&&Abs(#[[2]])>0.001&)");
    holds("Length(rim)>10");
    assertTrue(number("Max(Map(Abs(1/(#[[1]]*#[[2]])-#[[3]])&,rim))") < 1e-2);
  }

  /** The edge of a cap follows the surface, not the grid. */
  @Test
  @Tag(TestTags.SLOW)
  public void theSurfaceEndsWhereItLeavesTheRange() {
    evaluator.eval("s=First(parts(" + POLES + ")));upper=Max(zvalues(s));"
        + "rim=Select(Union(Join@@facelist(s)),Last(#)==upper&&Abs(#[[1]])>0.001&&Abs(#[[2]])>0.001&)");
    holds("Length(rim)>20");
    assertTrue(number("Max(Map(Abs(1/(#[[1]]*#[[2]])-upper)&,rim))") < 1e-2);
  }

  /** The wall at the pole stands upright, and an exclusion takes it away. */
  @Test
  @Tag(TestTags.SLOW)
  public void anExclusionOpensTheWallAtAPole() {
    final String walls = "Count(facelist(First(parts(#))),"
        + "f_/;Max(f[[All,3]])-Min(f[[All,3]])>1&&(Max(f[[All,1]])-Min(f[[All,1]])<0.001"
        + "||Max(f[[All,2]])-Min(f[[All,2]])<0.001))&";
    holds("(" + walls + ")[" + POLES + ")]>10");
    final String opened = POLES + ",Exclusions->{x==0,y==0})";
    holds("(" + walls + ")[" + opened + "]==0");
    holds("Max(Map(Max(Sign(Times@@@#[[All,{1,2}]]*(1-Boole(Map(Min(Abs(#))<0.001&,#[[All,{1,2}]])))))"
        + "-Min(Sign(Times@@@#[[All,{1,2}]]*(1-Boole(Map(Min(Abs(#))<0.001&,#[[All,{1,2}]])))))&,"
        + "facelist(First(parts(" + opened + ")))))<2");
    assertEquals(16.0, number("Total(Map(footprint,parts(" + opened + ")))"), 1e-3);
  }

  /** An excluded curve is cut along itself: no cell is missing beside it. */
  @Test
  @Tag(TestTags.SLOW)
  public void anExclusionLeavesNoGap() {
    for (int points : new int[] {20, 21}) {
      for (String curve : new String[] {"x==0", "{x==0,y==0}", "x-y", "x^2+y^2==2", "{x==-2,y==2}"}) {
        final String plot = "Plot3D(x+y^2,{x,-2,2},{y,-2,2},PlotPoints->" + points + ",Exclusions->"
            + curve + ",ExclusionsStyle->{None,Red})";
        assertEquals(16.0, number("footprint(First(parts(" + plot + ")))"), 0.01, plot);
      }
    }
    // the lips are where the curve is
    evaluator.eval("lips=Cases(Plot3D(x+y,{x,-2,2},{y,-2,2},PlotPoints->20,Exclusions->{x+y==1/2},"
        + "ExclusionsStyle->{None,Red}),Line({{_,_,_},{_,_,_}}),Infinity)");
    holds("Length(lips)>=40");
    assertTrue(number("Max(Map(Abs(#[[1]]+#[[2]]-1/2)&,Join@@lips[[All,1]]))") < 1e-4);
  }

  /** Both sides of a step end at the excluded curve, also inside a region. */
  @Test
  public void aStepIsOpenAlongAnExclusion() {
    for (String region : new String[] {"", ",RegionFunction->(#1^2+#2^2<3&)"}) {
      final String plot = "Plot3D(If(x+y>0.3,3,0),{x,-2,2},{y,-2,2},PlotPoints->20" + region;
      for (String exclusions : new String[] {",Exclusions->{x+y==0.3})", ")"}) {
        evaluator.eval("s=First(parts(" + plot + exclusions + "))");
        holds("Union(Map(Max(#[[All,3]])-Min(#[[All,3]])&,facelist(s)))=={0.0}");
        assertEquals(region.isEmpty() ? 16.0 : 3 * Math.PI, number("footprint(s)"), 0.06,
            region + exclusions);
      }
    }
  }

  @Test
  public void clippingStyleGivesTheStyleOfTheCaps() {
    holds("Length(parts(" + POLES + ",ClippingStyle->None)))==1");
    holds(POLES + ",ClippingStyle->Automatic)==" + POLES + ")");
    holds("Count(parts(" + POLES + ",ClippingStyle->Red)),RGBColor(1,0,0),Infinity)==2");
    evaluator.eval("c=Rest(parts(" + POLES + ",ClippingStyle->{Blue,None})))");
    holds("Length(c)==1&&Max(zvalues(First(c)))<0&&!FreeQ(c,RGBColor(0,0,1))");
  }

  /** The caps end at the range of the call, and <code>All</code> cuts nothing. */
  @Test
  @Tag(TestTags.SLOW)
  public void plotRangeDecidesWhereTheSurfaceIsCut() {
    evaluator.eval("c=parts(" + POLES + ",PlotRange->{-3,5}))");
    holds("Union(Map(Union(zvalues(#))&,Rest(c)))=={{-3.0},{5.0}}");
    evaluator.eval("c=parts(" + POLES + ",PlotRange->{All,All,{-20,1/2}}))");
    holds("Max(zvalues(First(c)))==0.5&&Min(zvalues(First(c)))==-20.0");
    evaluator.eval("c=parts(" + POLES + ",PlotRange->2))");
    holds("{Min(zvalues(First(c))),Max(zvalues(First(c)))}=={-2.0,2.0}");
    evaluator.eval("c=parts(" + POLES + ",PlotRange->All))");
    holds("Length(c)==1");
    assertEquals(1.0 / Math.pow(2.0 / 19.0, 2), number("Max(zvalues(First(c)))"), 1e-6);
    assertEquals(-1.0 / Math.pow(2.0 / 19.0, 2), number("Min(zvalues(First(c)))"), 1e-6);
  }

  /** All surfaces with a pole are cut at the box they share. */
  @Test
  @Tag(TestTags.SLOW)
  public void surfacesOfOnePlotAreCutAtTheSameRange() {
    evaluator.eval("c=parts(Plot3D({1/(x*y),9*x},{x,-2,2},{y,-2,2},PlotPoints->20))");
    holds("Max(zvalues(c[[1]]))==18.0||Max(zvalues(c[[2]]))==18.0");
    holds("Max(Flatten(Map(zvalues,c)))==18.0&&Min(Flatten(Map(zvalues,c)))==-18.0");
    holds("Count(Map(Length(Union(zvalues(#)))&,c),1)==2");
    holds("Sort(Union(Flatten(Map(zvalues,Select(c,Length(Union(zvalues(#)))==1&)))))"
        + "=={-18.0,18.0}");
  }

  /** The mesh and the shades end with the surface. */
  @Test
  @Tag(TestTags.SLOW)
  public void theMeshIsNotDrawnOnTheCaps() {
    for (String mesh : new String[] {"", ",MeshFunctions->{#3&},Mesh->5",
        ",MeshFunctions->{#1&},Mesh->5", ",Mesh->5,MeshFunctions->{#3&},MeshShading->{Red,Blue}"}) {
      evaluator.eval("c=parts(" + POLES + mesh + "));s=First(c);upper=Max(zvalues(s))");
      holds("Length(c)==3");
      // no line runs along the top or the bottom away from the surface
      holds("Max(Abs(s[[1,All,3]]))<=upper");
      holds("Count(s,_Line,Infinity)>2");
    }
    holds("FreeQ(" + POLES + ",ColorFunction->Hue),Automatic&&VertexColors)");
  }
}
