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
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.junit.jupiter.api.Tag;
import org.matheclipse.core.system.TestTags;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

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

  @Test
  public void testThemeMonochrome() {
    evaluator.eval("p=RegionPlot3D({x+y<-1/3,x-y>1/2}" + CUBE + ",PlotTheme->\"Monochrome\")");
    // grey surfaces, one white light, and the mesh lines of a plot without a theme
    assertEquals("{}", eval("Cases(p,_RGBColor,Infinity)"));
    assertEquals("{{Directional,GrayLevel(1),ImageScaled({1,1,6})}}",
        eval("Lighting/.Cases(p,_Rule,Infinity)"));
    assertEquals("True", eval("g=Cases(p,d_Directive:>Cases(d,_GrayLevel),Infinity);"
        + "Length(g)==2&&g[[1]]=!=g[[2]]"));
    assertEquals("8", eval("Length(Cases(p,_Line,Infinity))"));
  }

  @Test
  public void testThemeBusiness() {
    evaluator.eval("p=RegionPlot3D(x+y/3+z/5<1/7" + CUBE
        + ",PlotTheme->\"Business\",BoundaryStyle->None)");
    assertEquals("{Neutral}", eval("Cases(p,(Lighting->l_):>l,Infinity)"));
    assertEquals("{{0.41,0.542,0.909}}", eval("Cases(p,RGBColor(c__):>Round({c},0.001),Infinity)"));
    // the lines are the ones across the z axis, as many as without the theme
    assertEquals("{1,15}", eval("h=Map(Round(#[[All,3]],1.0*^-6)&,"
        + "Join@@Cases(p,Line(a_,___):>a,Infinity));{Max(Map(Length(Union(#))&,h)),"
        + "Length(Union(Flatten(h)))}"));
    // without mesh lines there are none
    assertEquals("0", eval("Length(Cases(RegionPlot3D(x<1/7" + CUBE
        + ",PlotTheme->\"Business\",BoundaryStyle->None,Mesh->None),_Line,Infinity))"));
  }

  /** What a call sets is stronger than the theme. */
  @Test
  public void testOptionsBesideATheme() {
    final String plot = "RegionPlot3D(x<1/7" + CUBE + ",PlotTheme->\"Monochrome\",";
    evaluator.eval("p=" + plot + "PlotStyle->Red,Lighting->\"Accent\")");
    assertEquals("{{RGBColor(1,0,0)},{Accent}}", eval("{Union(Cases(p,_RGBColor,Infinity)),"
        + "Cases(p,(Lighting->l_):>l,Infinity)}"));
    // an opacity is no colour
    evaluator.eval("p=" + plot + "PlotStyle->Opacity(0.5))");
    assertEquals("{{},True,True}", eval("{Cases(p,_RGBColor,Infinity),!FreeQ(p,Opacity(0.5)),"
        + "!FreeQ(p,GrayLevel(0.675))}"));
    // the lights of a theme would falsify the colours of a function
    assertEquals("True", eval("FreeQ(" + plot + "ColorFunction->Hue),\"Directional\")"));
    // a name which is no theme, and no theme
    for (String theme : new String[] {"Automatic", "\"notatheme\"", "None"}) {
      assertEquals("True", eval("RegionPlot3D(x<1/7" + CUBE + ",PlotTheme->" + theme
          + ")===RegionPlot3D(x<1/7" + CUBE + ")"), theme);
    }
  }

  @Test
  public void testThemeOfOtherSurfaces() {
    for (String plot : new String[] {"Plot3D(x*y,{x,0,1},{y,0,1},PlotPoints->5",
        "ParametricPlot3D({x,y,x*y},{x,0,1},{y,0,1},PlotPoints->5",
        "SphericalPlot3D(1+x/9,{x,0,3},{y,0,6},PlotPoints->5",
        "RevolutionPlot3D(x^2,{x,0,1},PlotPoints->5",
        "ContourPlot3D(x+y*z,{x,-1,1},{y,-1,1},{z,-1,1},PlotPoints->5",
        "ListPlot3D({{1,2,3},{2,1,4},{3,5,2}}"}) {
      evaluator.eval("p=" + plot + ",PlotTheme->\"Monochrome\")");
      assertEquals("{True,True}", eval("{!FreeQ(p,GrayLevel(0.675)),"
          + "!FreeQ(p,Lighting->{{\"Directional\",__}})}"), plot);
      assertEquals("True", eval("!FreeQ(" + plot + ",PlotTheme->\"Business\"),"
          + "RGBColor(r_/;Abs(r-0.41)<0.001,_,_))"), plot);
    }
  }

  /** The samples and the mesh are evenly spaced on the scaled axis, the result is not scaled. */
  @Test
  public void testScaledAxis() {
    evaluator.eval("p=RegionPlot3D(x^2+y^2<z^2/4,{x,-8,8},{y,-8,8},{z,-8,8},PlotPoints->21,"
        + "BoundaryStyle->None,ScalingFunctions->{None,None,\"SignedLog\"})");
    evaluator.eval("v=p[[1,1,1]]");
    // the vertices lie on the double cone or on a side of the box, also near its tip
    assertEquals("True", eval("Max(Map(Min(Abs(Norm(Most(#))-Abs(#[[3]])/2),"
        + "8-Abs(#[[3]]))&,v))<0.15"));
    assertEquals("{-8.0,8.0}", eval("MinMax(v[[All,3]])"));
    assertEquals("True", eval("Min(Map(Norm,v))<1.0*^-6"));
    // 15 levels between the ends, the one at the tip is a point
    evaluator.eval("h=Map(#[[All,3]]&,Join@@Cases(p,Line(a_,___):>a,Infinity));"
        + "h=Map(First,Select(h,Max(#)-Min(#)<1.0*^-6&&Abs(First(#))<7.99&))");
    assertEquals("{-7,-6,-5,-4,-3,-2,-1,1,2,3,4,5,6,7}", eval("h=8*Sign(h)*Log(1+Abs(h))/Log(9);"
        + "If(Max(Abs(h-Round(h)))<1.0*^-5,Complement(Round(h),{0}))"));
  }

  /** A function and its inverse; the function has no value at one end of the range. */
  @Test
  public void testScalingByAPairOfFunctions() {
    evaluator.eval("p=RegionPlot3D(x^2+y^2<z^2,{x,-10,10},{y,-10,10},{z,0,10},PlotPoints->21,"
        + "ScalingFunctions->{None,None,{-Log(#)&,Exp(-#)&}})");
    assertEquals("{{-10.0,10.0},{-10.0,10.0},{0.01,10.0}}",
        eval("PlotRange/.Cases(p,_Rule,Infinity)"));
    evaluator.eval("g=p[[1,1]];v=g[[1]];n=VertexNormals/.Cases(g,_Rule);"
        + "t=Flatten(Cases(g,Polygon(l_,___):>l,Infinity),1)");
    assertEquals("{0.01,10.0}", eval("Round(MinMax(v[[All,3]]),1.0*^-6)"));
    // the faces and the normals still point out of the solid, though the axis runs backwards
    assertEquals("True", eval("Total(Map(Det(v[[Take(#,3)]])&,Select(t,Length(#)==3&)))>0"));
    assertEquals("True", eval("i=Select(Range(Length(v)),0.5<v[[#,3]]<9.9&);"
        + "Length(i)>50&&Max(Map(n[[#,3]]&,i))<0&&"
        + "Min(Map(n[[#]].{v[[#,1]],v[[#,2]],0}&,i))>0"));
  }

  @Test
  public void testScalingsWithoutEffect() {
    final String plot = "RegionPlot3D(x+y*z<1/3" + CUBE;
    for (String scaling : new String[] {"None", "{None,None,None}", "Automatic",
        "{Identity,Identity,\"notascaling\"}"}) {
      assertEquals("True", eval("First(" + plot + ",ScalingFunctions->" + scaling + "))===First("
          + plot + "))"), scaling);
    }
  }

  @Test
  public void testNormalsFunction() {
    final String ball = "RegionPlot3D(x^2+y^2+z^2<3/2" + CUBE + ",Mesh->None";
    evaluator.eval("g=First(Cases(" + ball + ",NormalsFunction->({#1,#2,7}&)),"
        + "_GraphicsComplex,Infinity));v=g[[1]];n=VertexNormals/.Cases(g,_Rule)");
    // the sides on the box keep their own normals
    assertEquals("{True,{{-1.0,0.0,0.0},{0.0,-1.0,0.0},{0.0,0.0,-1.0},{0.0,0.0,1.0},"
        + "{0.0,1.0,0.0},{1.0,0.0,0.0}}}",
        eval("curved=Select(Range(Length(v)),n[[#,3]]==7&);{Length(curved)>50&&"
            + "Max(Abs(Map(n[[#]]-{v[[#,1]],v[[#,2]],7}&,curved)))<1.0*^-9,"
            + "Sort(N(Union(n[[Complement(Range(Length(v)),curved)]])))}"));
    // no normals: flat faces
    assertEquals("0", eval("Count(" + ball + ",NormalsFunction->None),VertexNormals->_,Infinity)"));
    // a function without a usable value, and the default written out
    for (String function : new String[] {"Automatic", "(undefinedF(#1)&)"}) {
      assertEquals("True", eval(ball + ",NormalsFunction->" + function + ")===" + ball + ")"),
          function);
    }
    // the other surfaces of a function
    for (String plot : new String[] {"Plot3D(x*y,{x,0,1},{y,0,1},PlotPoints->5",
        "ContourPlot3D(x+y*z==0,{x,-1,1},{y,-1,1},{z,-1,1},PlotPoints->5"}) {
      assertEquals("{{0.0,0.0,1.0}}", eval("N(Union(Join@@Cases(" + plot
          + ",NormalsFunction->({0,0,1}&)),(VertexNormals->n_):>n,Infinity)))"), plot);
    }
  }

  /** A range is cut where the scaling begins to have a value. */
  @Test
  public void testScalingWithoutAValueOnAPartOfTheRange() {
    for (String scaling : new String[] {"\"Log\"", "{-Log(#)&,Exp(-#)&}"}) {
      final String plot = "RegionPlot3D(x^2+y^2<z^2,{x,-10,10},{y,-10,10},{z,%,10},PlotPoints->9,"
          + "ScalingFunctions->{None,None," + scaling + "})";
      assertEquals("{{-10.0,10.0},{-10.0,10.0},{0.01,10.0}}",
          eval("PlotRange/.Cases(" + plot.replace("%", "-10") + ",_Rule,Infinity)"), scaling);
      // the surface of the part where the scaling is defined
      assertEquals("True", eval("v=First(Cases(" + plot.replace("%", "-10")
          + ",GraphicsComplex(p_,__):>p,Infinity));"
          + "w=First(Cases(" + plot.replace("%", "0") + ",GraphicsComplex(p_,__):>p,Infinity));"
          + "Length(v)>50&&Length(v)==Length(w)&&Max(Abs(v-w))<1.0*^-6"), scaling);
    }
  }

  /** An axis on which the scaling has no value at all isn't scaled. */
  @Test
  public void testScalingWithoutAValueOnTheRange() {
    final String plot = "RegionPlot3D(x^2+y^2<z^2,{x,-9,9},{y,1,9},{z,-9,-1},PlotPoints->7";
    for (String option : new String[] {"ScalingFunctions->{None,\"Log\",\"Log\"}",
        "{ScalingFunctions->{None,\"Log\",\"Log\"}}"}) {
      assertEquals("True", eval(plot + "," + option + ")===" + plot
          + ",ScalingFunctions->{None,\"Log\",None})"), option);
    }
  }

  @Test
  public void testNormalsFunctionOfARegion() {
    for (String region : new String[] {"ImplicitRegion(x^2+y^2+z^2<=1,{x,y,z})",
        "ImplicitRegion(x^2+y^2+z^2==1,{x,y,z})", "Ball()", "Sphere()", "{Ball(),Cuboid()}"}) {
      final String plot = "RegionPlot3D(" + region + ",PlotPoints->9,NormalsFunction->";
      assertEquals("True", eval("p=" + plot + "None);!FreeQ(p,GraphicsComplex)&&"
          + "FreeQ(p,VertexNormals)&&FreeQ(p,Ball|Sphere|Cuboid)"), region);
      assertEquals("True", eval("MemberQ(N(Join@@Cases(" + plot
          + "({0,0,7}&)),(VertexNormals->n_):>n,Infinity)),{0.0,0.0,7.0})"), region);
      assertEquals("True", eval(plot + "Automatic)===RegionPlot3D(" + region + ",PlotPoints->9)"),
          region);
    }
    // a primitive without a volume is drawn as it is
    assertEquals("True", eval("!FreeQ(RegionPlot3D(Line({{0,0,0},{1,2,3}}),NormalsFunction->None),"
        + "_Line)"));
  }

  /** The highlight of a theme would change the colours of a function or of MeshShading. */
  @Test
  public void testColorsBesideATheme() {
    for (String plot : new String[] {"Plot3D(x*y,{x,0,1},{y,0,1},PlotPoints->5",
        "ParametricPlot3D({x,y,x*y},{x,0,1},{y,0,1},PlotPoints->5",
        "SphericalPlot3D(1+x/9,{x,0,3},{y,0,6},PlotPoints->5",
        "ContourPlot3D(x+y*z,{x,-1,1},{y,-1,1},{z,-1,1},PlotPoints->5",
        "ListPlot3D({{1,2,3},{2,1,4},{3,5,2}}", "RegionPlot3D(x+y*z<1/7" + CUBE}) {
      for (String theme : new String[] {"Monochrome", "Business"}) {
        final String themed = plot + ",PlotTheme->\"" + theme + "\"";
        assertEquals("{False,True}", eval("{FreeQ(" + themed + "),Specularity),FreeQ(" + themed
            + ",ColorFunction->Hue),Specularity)}"), themed);
      }
    }
    assertEquals("True", eval("FreeQ(RegionPlot3D(x+y*z<1/7" + CUBE
        + ",PlotTheme->\"Business\",MeshShading->{Red,Blue}),Specularity)"));
  }

  /** The lines which leave the style of a translucent surface keep their own one. */
  @Test
  public void testMeshStyleOnATranslucentSurface() {
    for (String plot : new String[] {
        "Plot3D(x*y,{x,0,1},{y,0,1},PlotPoints->5,MaxRecursion->0,BoundaryStyle->None",
        "Plot3D(1/(x*y),{x,-1,1},{y,-1,1},PlotPoints->9,MaxRecursion->0,BoundaryStyle->None",
        "SphericalPlot3D(1,{x,0,3},{y,0,6},PlotPoints->5,BoundaryStyle->None",
        "ListPlot3D({{0,0,0},{1,0,1},{0,1,1},{1,1,0},{0.5,0.4,0.3}},Mesh->All,BoundaryStyle->None"}) {
      for (String[] style : new String[][] {{"Red", "{16711680}"}, {"Automatic", "{3355443}"}}) {
        final String input = plot + ",PlotStyle->Opacity(0.5),MeshStyle->" + style[0] + ")";
        final java.util.TreeSet<String> lines = new java.util.TreeSet<>();
        final java.util.regex.Matcher line = java.util.regex.Pattern
            .compile("\"type\":\"Line\",\"color\":(\\d+),\"opacity\":1\\.0")
            .matcher(WebGLGraphics3D.generateJSON((org.matheclipse.core.interfaces.IAST) evaluator
                .eval(input)));
        while (line.find()) {
          lines.add(line.group(1));
        }
        assertEquals(style[1], lines.toString().replace('[', '{').replace(']', '}'), input);
      }
    }
  }

  /** The function is 1 on the curved faces only up to rounding, so its hue is often just below 0. */
  @Test
  public void testColorFunctionWithAHueNearZero() throws Exception {
    final IExpr plot = evaluator.eval("RegionPlot3D(x*y*z>=1,{x,-4,4},{y,-4,4},{z,-4,4},"
        + "PlotPoints->9,ColorFunction->Function({x,y,z},Hue((x*y*z-1)/80)),"
        + "ColorFunctionScaling->False)");
    final JsonNode scene =
        new ObjectMapper().readTree(WebGLGraphics3D.generateJSON((IAST) plot));
    int vertices = 0;
    for (JsonNode element : scene.get("elements")) {
      final JsonNode colors = element.get("vertexColors");
      if (colors == null || !"Polygon".equals(element.get("type").asText())) {
        continue;
      }
      for (int i = 0; i + 2 < colors.size(); i += 3) {
        // a full hue has one channel at its maximum
        assertEquals(1.0, Math.max(colors.get(i).asDouble(),
            Math.max(colors.get(i + 1).asDouble(), colors.get(i + 2).asDouble())), 1e-6);
        vertices++;
      }
    }
    assertTrue(vertices > 100);
  }

  /**
   * A patch whose shade is <code>Automatic</code> shows the colours of the
   * <code>ColorFunction</code>, and a patch with a colour shows that colour only.
   */
  @Test
  public void testMeshShadingBesideAColorFunction() throws Exception {
    final String colors = ",ColorFunction->(RGBColor((#1+2)/4,0,0)&),ColorFunctionScaling->False";
    for (String plot : new String[] {
        "RegionPlot3D(x+y*z<1/7" + CUBE + ",Mesh->3,MeshShading->{{{Automatic,Blue}}}",
        "RegionPlot3D(x+y*z<1/7" + CUBE
            + ",Mesh->3,MeshFunctions->{#2&},MeshShading->{Blue,Automatic}",
        "Plot3D(x+y,{x,-1,1},{y,-1,1},PlotPoints->6,Mesh->3,MeshShading->{{Automatic,Blue}}",
        "Plot3D(1/(x*y),{x,-1,1},{y,-1,1},PlotPoints->9,Mesh->3,MeshShading->{{Automatic,Blue}}",
        "ParametricPlot3D({x,y,x*y},{x,-1,1},{y,-1,1},PlotPoints->6,Mesh->3,"
            + "MeshShading->{{Automatic,Blue}}",
        "SphericalPlot3D(1,{x,0,3},{y,0,6},PlotPoints->9,Mesh->3,MeshShading->{{Automatic,Blue}}",
        "RevolutionPlot3D(x^2,{x,0,1},PlotPoints->9,Mesh->3,MeshShading->{{Automatic,Blue}}"}) {
      final JsonNode scene = new ObjectMapper()
          .readTree(WebGLGraphics3D.generateJSON((IAST) evaluator.eval(plot + colors + ")")));
      int colored = 0;
      int blue = 0;
      for (JsonNode element : scene.get("elements")) {
        if (!"Polygon".equals(element.get("type").asText())) {
          continue;
        }
        final JsonNode vertexColors = element.get("vertexColors");
        if (vertexColors == null) {
          blue += element.get("color").asInt() == 255 ? 1 : 0;
          continue;
        }
        final JsonNode points = element.get("points");
        for (int i = 0; i < points.size(); i += 3) {
          // also where a mesh line cuts a face
          assertEquals((points.get(i).asDouble() + 2) / 4, vertexColors.get(i).asDouble(), 0.01,
              plot);
          assertEquals(0.0, vertexColors.get(i + 2).asDouble(), 0.0, plot);
          colored++;
        }
      }
      assertTrue(colored > 10, plot + " shows the function at " + colored + " vertices");
      assertEquals(1, blue, plot);
    }
    // without an Automatic shade no colour of the function is left
    assertEquals("True", eval("FreeQ(Plot3D(x+y,{x,-1,1},{y,-1,1},PlotPoints->6,Mesh->3,"
        + "MeshShading->{{Red,Blue}}" + colors + "),VertexColors->_List)"));
  }

  /** Where a solid only touches the box there is no edge, which was drawn as a dot. */
  @Test
  public void testNoEdgeWhereASolidTouchesTheBox() {
    assertEquals("True", eval("FreeQ(RegionPlot3D(x^2+y^2+z^2<1,{x,-1,1},{y,-1,1},{z,-1,1},"
        + "Mesh->None),_Line)"));
    // the box cuts this ball in six circles, which both sides of an edge draw
    assertEquals("False", eval("FreeQ(RegionPlot3D(x^2+y^2+z^2<1.1,{x,-1,1},{y,-1,1},{z,-1,1},"
        + "Mesh->None),_Line)"));
  }
}
