package org.matheclipse.core.graphics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import java.util.Locale;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.ExprEvaluator;
import org.matheclipse.core.expression.F;

/** Tests of {@code RegionPlot3D} which calculate with all points of a surface in one matrix. */
@Isolated("changes Config.MAX_MATRIX_DIMENSION_SIZE")
public class RegionPlot3DIsolatedTest {

  private static final String CUBE = ",{x,-1,1},{y,-1,1},{z,-1,1},PlotPoints->7";

  private ExprEvaluator evaluator;

  private int maxMatrixDimensionSize;

  @BeforeEach
  public void setUp() throws InterruptedException {
    Locale.setDefault(Locale.US);
    maxMatrixDimensionSize = Config.MAX_MATRIX_DIMENSION_SIZE;
    // more points than the limit of 100 rows which ExprEvaluatorTestCase sets
    Config.MAX_MATRIX_DIMENSION_SIZE = Integer.MAX_VALUE;
    F.await();
    EvalEngine engine = new EvalEngine(true);
    EvalEngine.set(engine);
    engine.init();
    evaluator = new ExprEvaluator(engine, false, (short) 100);
  }

  @AfterEach
  public void tearDown() {
    Config.MAX_MATRIX_DIMENSION_SIZE = maxMatrixDimensionSize;
  }

  private String eval(String expression) {
    return evaluator.eval(expression).toString();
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
}
