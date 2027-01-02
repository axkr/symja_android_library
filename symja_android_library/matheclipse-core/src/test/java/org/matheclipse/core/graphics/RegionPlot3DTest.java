package org.matheclipse.core.graphics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.Locale;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.ExprEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IExpr;
import org.junit.jupiter.api.Tag;
import org.matheclipse.core.system.TestTags;

/**
 * {@code RegionPlot3D}: the surface of the solid where a condition holds, closed where it meets
 * the box - the example of the WLJS demo notebook "Pathtracing" among them.
 */
public class RegionPlot3DTest {

  private static ExprEvaluator evaluator;

  @BeforeAll
  public static void setUpEngine() {
    Locale.setDefault(Locale.US);
    Config.MAX_AST_SIZE = Integer.MAX_VALUE;
    Config.MAX_MATRIX_DIMENSION_SIZE = Integer.MAX_VALUE;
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
    evaluator.eval("ClearAll(p,x,y,z)");
  }

  private static String eval(String expression) {
    return evaluator.eval(expression).toString();
  }

  private static int count(String expression) {
    IExpr result = evaluator.eval(expression);
    int value = result.toIntDefault(-1);
    assertTrue(value >= 0, expression + " did not count anything: " + result);
    return value;
  }

  @Test
  public void testDemoNotebookRegion() {
    evaluator.eval("p=RegionPlot3D(x*y*z<1,{x,-5,5},{y,-5,5},{z,-5,5},"
        + "PlotStyle->{Directive(Cyan,\"Roughness\"->0.0)},Mesh->None,"
        + "Lighting->{SpotLight(Green,{-2.7718,-8.7007,8.1559}),"
        + "SpotLight(Red,{-2.7718,8.7007,8.1559})})");
    assertEquals("Graphics3D", eval("Head(p)"));
    assertTrue(count("Length(Cases(p,Polygon(l_):>Length(l),Infinity))") > 0);
    // Mathematica puts the lights into the style of the surface too, beside the colour and the
    // material property
    assertEquals("1", eval("Length(Cases(p,Directive(Lighting->{_SpotLight,_SpotLight},"
        + "RGBColor(0,1,1),\"Roughness\"->0.0),Infinity))"));
    // the options in a list, as Mathematica writes them, so the demo's Insert adds one more
    assertEquals("True", eval("MemberQ(p[[2]],Lighting->{_SpotLight,_SpotLight})"));
    assertEquals("{True,2,True}",
        eval("q=Insert(p,\"Renderer\"->\"PathTracing\",{2,-1});"
            + "{Head(q)===Graphics3D,Length(q),Last(q[[2]])===(\"Renderer\"->\"PathTracing\")}"));
  }

  @Test
  public void testSolidIsCappedAtTheBox() {
    // x+y+z<1 fills a corner of the box: its surface is the slanted plane and three flat caps on
    // the faces x=-1, y=-1 and z=-1
    evaluator.eval("p=RegionPlot3D(x+y+z<1,{x,-1,1},{y,-1,1},{z,-1,1})");
    for (int c = 1; c <= 3; c++) {
      assertTrue(count("Length(Select(First(Cases(p,GraphicsComplex(v_,__):>v,Infinity)),"
          + "Abs(#[[" + c + "]]+1.0)<1.0*^-9&))") > 3, "no cap on the face of axis " + c);
    }
  }

  /** A solid which fills its box up to a side has a smooth rim there. */
  @Test
  public void testRimOnASideOfTheBox() {
    for (String condition : new String[] {"x^2+y^2<=1&&-1<=z<=1", "x^2+y^2<1&&Abs(z)<1"}) {
      evaluator.eval("p=RegionPlot3D(" + condition
          + ",{x,-1,1},{y,-1,1},{z,-1,1},PlotPoints->20)");
      evaluator.eval("v=First(Cases(p,GraphicsComplex(w_,__):>w,Infinity))");
      evaluator.eval("rim=Select(v,Abs(#[[3]]-1)<1.0*^-6&&Norm(Most(#))>0.999&)");
      assertTrue(count("Length(rim)") > 40, condition);
      assertEquals("True",
          eval("Max(Differences(Sort(Map(ArcTan(#[[1]],#[[2]])&,rim))))<0.25"), condition);
    }
    // a condition which holds on a side of the box only has no volume
    assertEquals("0", eval("Length(Cases(RegionPlot3D((x-1)^2<0||x>=1,{x,-1,1},{y,-1,1},{z,-1,1},"
        + "PlotPoints->8),_Polygon,Infinity))"));
  }

  /** A flat side on the box meets the rest of the surface in a sharp edge. */
  @Test
  public void testFlatSidesHaveTheirOwnNormals() {
    evaluator.eval("g=First(Cases(RegionPlot3D(x^2+y^2<(1-z)^2/4,{x,-1,1},{y,-1,1},{z,-1,1},"
        + "PlotPoints->12),_GraphicsComplex,Infinity))");
    evaluator.eval("n=VertexNormals/.Cases(g,_Rule)");
    evaluator.eval("t=Flatten(Cases(g,Polygon(l_,___):>l,Infinity),1)");
    evaluator.eval("base=Select(t,Max(Abs(g[[1,#,3]]+1))<1.0*^-9&)");
    assertTrue(count("Length(base)") > 20);
    assertEquals("{{0,0,-1}}", eval("Union(Round(n[[Union(Flatten(base))]]))"));
    assertEquals("0.0", eval("N(Max(Abs(n[[Union(Flatten(base)),1]])))"));
    // the normals of the slanted side point away from the axis, at its lower end too
    assertEquals("True", eval("side=Union(Flatten(Complement(t,base)));"
        + "low=Select(side,g[[1,#,3]]<-0.999&);"
        + "Length(low)>10&&Min(Map(n[[#,1]]*g[[1,#,1]]+n[[#,2]]*g[[1,#,2]]&,low))>0.5"));
  }

  @Test
  public void testSphereStaysNearTheUnitSphere() {
    evaluator.eval("p=RegionPlot3D(x^2+y^2+z^2<1,{x,-1.5,1.5},{y,-1.5,1.5},{z,-1.5,1.5})");
    // no cap: the ball does not reach the box, and every vertex lies close to its surface
    assertEquals("True", eval("Max(Abs(Norm/@First(Cases(p,GraphicsComplex(v_,__):>v,"
        + "Infinity))-1.0))<0.05"));
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testConditions() {
    // And, Or, Not and a chain of comparisons
    assertEquals("Graphics3D",
        eval("Head(RegionPlot3D(x^2+y^2<1&&Abs(z)<0.5||!(x<0),{x,-1,1},{y,-1,1},{z,-1,1}))"));
    assertEquals("Graphics3D",
        eval("Head(RegionPlot3D(-0.5<x<0.5,{x,-1,1},{y,-1,1},{z,-1,1}))"));
    // an empty region is an empty picture
    assertEquals("0", eval("Length(Cases(RegionPlot3D(x^2<-1,{x,-1,1},{y,-1,1},{z,-1,1}),"
        + "_Polygon,Infinity))"));
  }

  /**
   * The volume the surface of the condition encloses in the box from -1 to 2 along every axis. It
   * is positive, for the faces are wound to point out of the solid.
   */
  private static void checkVolume(double expected, double tolerance, String condition) {
    IExpr volume = evaluator.eval("Module({m=First(Cases(RegionPlot3D(" + condition
        + ",{x,-1,2},{y,-1,2},{z,-1,2},PlotPoints->12),GraphicsComplex(v_,__):>v,Infinity)),"
        + "f=Join@@Cases(RegionPlot3D(" + condition
        + ",{x,-1,2},{y,-1,2},{z,-1,2},PlotPoints->12),Polygon(l_):>l,Infinity)},"
        + "Total(Map(Det(m[[#]])&,f))/6)");
    assertEquals(expected, volume.evalf(), tolerance, condition + " gave " + volume);
  }

  @Test
  public void testPartOfAnOrWithoutAValue() {
    // Sqrt(x) is no real number for x<0, where the other part of the Or holds
    checkVolume(9.0 * (1.0 + 0.49), 0.03, "x<0||Sqrt(x)<0.7");
  }

  @Test
  public void testConditionWithoutAValueIsOutside() {
    checkVolume(9.0, 0.03, "Log(y)<0&&y<1.5");
    checkVolume(9.0, 0.03, "!(Log(y)>=0)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testInfiniteSides() {
    checkVolume(27.0, 1.0e-9, "z<Infinity");
    checkVolume(9.0, 0.01, "-Infinity<z<0");
    // an overflow of the machine numbers
    checkVolume(9.0, 0.01, "Exp(2000*x)<1");
  }

  @Test
  public void testEquationsHaveNoVolume() {
    checkVolume(27.0, 1.0e-9, "y!=0.3");
    checkVolume(9.0, 0.01, "y!=0.3&&x<0");
    assertEquals("0", eval("Length(Cases(RegionPlot3D(y==0.3,{x,-1,1},{y,-1,1},{z,-1,1},"
        + "PlotPoints->6),_Polygon,Infinity))"));
  }

  @Test
  public void testOtherPredicates() {
    checkVolume(13.5, 0.1, "Xor(x<0.5,y<0.5)");
    checkVolume(4.5, 0.02, "-0.25<z<=0.25");
    evaluator.eval("inShell(a_?NumericQ):=1/4<a<5/4");
    checkVolume(9.0, 0.01, "inShell(x)");
    evaluator.eval("ClearAll(inShell)");
    // no condition at all
    assertEquals("RegionPlot3D",
        eval("Head(RegionPlot3D(undefinedF(x),{x,-1,1},{y,-1,1},{z,-1,1},PlotPoints->4))"));
  }

  @Test
  public void testNormalsPointOutOfTheSolid() {
    evaluator.eval("p=RegionPlot3D(x^2+2*y^2+z^2<1,{x,-1.2,1.2},{y,-1.2,1.2},{z,-1.2,1.2},"
        + "PlotPoints->10)");
    assertEquals("True", eval("g=First(Cases(p,_GraphicsComplex,Infinity));"
        + "Min(Total/@(g[[1]]*(VertexNormals/.Cases(g,_Rule))))>0"));
  }

  @Test
  public void testSeveralConditions() {
    evaluator.eval("p=RegionPlot3D({x<-1/2,y>1/4,x>7},{x,-1,1},{y,-1,1},{z,-1,1},PlotPoints->6,"
        + "PlotStyle->{Automatic,Red})");
    assertEquals("{{-1.0,-0.5},{0.25,1.0}}",
        eval("c=Cases(p,_GraphicsComplex,Infinity);Round({MinMax(c[[1,1,All,1]]),"
            + "MinMax(c[[2,1,All,2]])},0.001)"));
    assertEquals("{Directive(RGBColor(1,0,0))}",
        eval("Cases(c[[2]],_Directive,Infinity)"));
  }

  @Test
  public void testNoCondition() {
    assertEquals("{RegionPlot3D,{RegionPlot3D::boolf: cond(x) must be a Boolean function.}}",
        eval("q=EvaluationData(RegionPlot3D(cond(x),{x,-1,1},{y,-1,1},{z,-1,1},PlotPoints->4));"
            + "{Head(q[\"Result\"]),q[\"MessagesText\"]}"));
    assertEquals("{RegionPlot3D::boolf: x+y must be a Boolean function.}",
        eval("EvaluationData(RegionPlot3D({x<0,x+y},{x,-1,1},{y,-1,1},{z,-1,1},PlotPoints->4))"
            + "[\"MessagesText\"]"));
  }

  private static final String CUBE = ",{x,-1,1},{y,-1,1},{z,-1,1},PlotPoints->7";

  @Test
  public void testMeshLinesByDefault() {
    final String flat = "x+y/3+z/5<1/7" + CUBE;
    final String lines = "Length(Cases(RegionPlot3D(" + flat + "%),_Line,Infinity))";
    // one group of lines for each axis and the edges where the box cuts the solid
    assertEquals("4", eval(lines.replace("%", "")));
    assertEquals("1", eval(lines.replace("%", ",Mesh->None")));
    assertEquals("3", eval(lines.replace("%", ",BoundaryStyle->None")));
    assertEquals("0", eval(lines.replace("%", ",Mesh->None,BoundaryStyle->None")));
    assertEquals("True", eval("RegionPlot3D(" + flat + ",Mesh->Automatic)===RegionPlot3D("
        + flat + ")"));
  }

  /** A side of the solid in the plane of a mesh line is not scribbled over. */
  @Test
  public void testSideInAMeshPlane() {
    // the planes of the default mesh lie at multiples of 1/8, the side is off by rounding
    for (String condition : new String[] {"x<1/4", "x+y/7<1/4+y/7", "y/3+x<y/3-5/8",
        "Sqrt(2)*x<Sqrt(2)*3/8"}) {
      evaluator.eval("p=RegionPlot3D(" + condition + CUBE + ",Mesh->{15,0,0},"
          + "BoundaryStyle->None,MeshStyle->Red)");
      evaluator.eval("l=Join@@Cases(p,Line(a_):>If(NumberQ(a[[1,1]]),{a},a),Infinity)");
      // each curve is one way around the square of side 2
      assertEquals("True", eval("Length(l)>0&&Max(Map(Total(Map(Norm,Differences(#)))&,l))<8.01"),
          condition);
    }
  }

  @Test
  public void testMeshFunctionsAndShading() {
    final String radius = CUBE + ",Mesh->3,MeshFunctions->{Function({x,y,z},Norm({x,y,z}))}";
    evaluator.eval("p=RegionPlot3D(x*y*z>=-1/8" + radius
        + ",MeshShading->{Directive(Yellow,Opacity(0.4)),FaceForm(Cyan,Red)})");
    assertEquals("{Directive(RGBColor(1,1,0),Opacity(0.4)),"
        + "FaceForm(RGBColor(0,1,1),RGBColor(1,0,0))}",
        eval("Sort(Cases(p,{s_,Polygon(_)}:>s,Infinity))"));
    // the patches of the two shades share points on the levels only
    evaluator.eval("v=First(Cases(p,GraphicsComplex(w_,__):>w,Infinity));"
        + "f=Cases(p,{_,Polygon(l_)}:>Union(Flatten(l)),Infinity)");
    assertEquals("3", eval(
        "Length(Split(Sort(Map(Norm(v[[#]])&,Intersection(f[[1]],f[[2]]))),#2-#1<0.1&))"));
    // the levels are drawn without shades too, each curve on a sphere
    evaluator.eval("p=RegionPlot3D(x*y*z>=-1/8" + radius + ",BoundaryStyle->None);"
        + "l=Cases(p,Line(a_,___):>Flatten(a),Infinity);v=p[[1,1,1]]");
    assertEquals("True", eval("Length(l)>2&&"
        + "Max(Map(Function(c,Max(Map(Norm,v[[c]]))-Min(Map(Norm,v[[c]]))),l))<0.1"));
    assertEquals("1", eval("Length(Cases(RegionPlot3D(x*y*z>=-1/8" + CUBE
        + ",MeshFunctions->None),_Line,Infinity))"));
    // the default mesh takes a matrix of shades
    assertEquals("{RGBColor(0,0,1),RGBColor(1,0,0)}", eval("Union(Cases(RegionPlot3D(x<1/5" + CUBE
        + ",MeshShading->{{{Red}},{{Blue}}}),{s_,Polygon(_)}:>s,Infinity))"));
  }

  @Test
  public void testRegionInsteadOfTheCondition() {
    evaluator.eval("p=RegionPlot3D(Sphere({1,2,3},2))");
    assertEquals("{Sphere({1,2,3},2)}", eval("Cases(p,_Sphere,Infinity)"));
    assertEquals("{False}", eval("Cases(p,(Axes->a_):>a,Infinity)"));
    assertEquals("0", eval("Length(Cases(p,_Line,Infinity))"));
    // the user's options beat these defaults, also in a list
    for (String options : new String[] {"Axes->True,PlotStyle->Red", "{Axes->True,PlotStyle->Red}"}) {
      evaluator.eval("p=RegionPlot3D(Ball()," + options + ")");
      assertEquals("{{True},1}", eval("{Cases(p,(Axes->a_):>a,Infinity),"
          + "Count(p,RGBColor(1,0,0),Infinity)}"));
    }
    assertEquals("{Cone({{0,0,0},{0,0,2}},1),Cuboid({2,0,0})}",
        eval("Cases(RegionPlot3D({Cone({{0,0,0},{0,0,2}},1),Cuboid({2,0,0})}),"
            + "_Cone|_Cuboid,Infinity)"));
  }

  @Test
  public void testRegionGivenByACondition() {
    // every point is on the surface of the ball or on the one of the cube cut out of it
    evaluator.eval("p=RegionPlot3D(RegionDifference(Ball(),Cuboid({0,0,0},{2,2,2})),"
        + "PlotPoints->20)");
    evaluator.eval("v=First(Cases(p,GraphicsComplex(w_,__):>w,Infinity))");
    assertEquals("True", eval("Max(Map(Min(Abs(Norm(#)-1),Abs(#))&,v))<0.06"));
    assertEquals("True", eval("Max(Map(Min,v))<0.06"));
    // the surface where an equation holds has no volume
    evaluator.eval("p=RegionPlot3D(ImplicitRegion(x^2+y^2+z^2==4,{x,y,z}),PlotPoints->20)");
    assertEquals("True", eval("v=First(Cases(p,GraphicsComplex(w_,__):>w,Infinity));"
        + "Length(v)>500&&Max(Abs(Map(Norm,v)-2))<0.02"));
  }

  @Test
  public void testNoRegionOfSpace() {
    for (String region : new String[] {"Disk({0,0})", "x<1", "notaregion"}) {
      assertEquals("{RegionPlot3D::reg: " + region
          + " is not a correctly specified region.}",
          eval("EvaluationData(RegionPlot3D(" + region + "))[\"MessagesText\"]"));
    }
    assertEquals("RegionPlot3D(x<1,{x,0,1})", eval("RegionPlot3D(x<1,{x,0,1})"));
  }

  /** The lines on a translucent solid are not in the scope of its opacity. */
  @Test
  public void testLinesOnATranslucentSolid() {
    evaluator.eval("p=RegionPlot3D(x+y<1/3" + CUBE + ",PlotStyle->Opacity(0.5))");
    assertEquals("{1,{}}", eval("c=First(Cases(p,GraphicsComplex(_,c_,___):>c,Infinity));"
        + "{Count(c,_Opacity,Infinity),Cases(c,l_List/;MemberQ(l,_Opacity|_Directive)"
        + "&&!FreeQ(l,_Line):>l,{0,Infinity})}"));
    assertEquals("4", eval("Length(Cases(c,_Line,Infinity))"));
  }

  /** The bounding box of a region takes the place of the three ranges. */
  @Test
  public void testRangesFromARegion() {
    assertEquals("True", eval("RegionPlot3D(x*y<z,Element({x,y,z},Ball({0,0,0},2)),PlotPoints->6)"
        + "===RegionPlot3D(x*y<z,{x,-2,2},{y,-2,2},{z,-2,2},PlotPoints->6)"));
  }
}
