package org.matheclipse.core.builtin.graphics;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.builtin.QuantityFunctions;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.graphics.GraphicsOptions;
import org.matheclipse.core.graphics.PlotColorFunction;
import org.matheclipse.core.graphics.PlotShapeProbe;
import org.matheclipse.core.graphics.PlotWrapper;
import org.matheclipse.core.graphics.RegionFunctionFilter;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.INum;
import org.matheclipse.core.interfaces.ISymbol;

/** Plots {x(t), y(t)} functions */
public class ParametricPlot extends Plot {
  /** Constructor for the singleton */
  public static final ParametricPlot CONST = new ParametricPlot();

  // Sampling resolution for curves
  private final static int STEPS = 1200;

  // Sampling resolution for regions (Grid size 40x40 = 1600 polygons)
  private final static int REGION_STEPS = 40;

  public ParametricPlot() {}

  @Override
  public IExpr evaluate(IAST ast, final int argSize, final IExpr[] options, final EvalEngine engine,
      IAST originalAST) {
    if (!isCurveRange(ast, argSize)) {
      return pllimMessage(ast, argSize, S.ParametricPlot, engine);
    }

    if (argSize < ast.size()) {
      ast = ast.copyUntil(argSize + 1);
    }

    GraphicsOptions graphicsOptions = setGraphicsOptions(options, engine, originalAST);
    // a parametric curve's colour function is given the parameter alongside the coordinates
    readSampledCurveOptions(graphicsOptions, originalAST, PlotColorFunction.Family.PARAMETRIC_2D);
    IExpr function = ast.arg1();
    IAST rangeList1 = (IAST) ast.arg2();

    try {
      // Check for Region specification: {fx, fy}, {u, umin, umax}, {v, vmin, vmax}
      boolean isRegion = argSize >= 3 && ast.arg3().isList3() && ast.arg3().first().isSymbol();

      if (isRegion) {
        IAST rangeList2 = (IAST) ast.arg3();
        final IExpr plotPoints =
            GraphicsOptions.optionValue(originalAST, S.PlotPoints, S.Automatic);
        if (!isRegionPlotPoints(plotPoints)) {
          // The value of the option PlotPoints -> `1` is not an integer >= 2.
          return Errors.printMessage(S.ParametricPlot, "ppts", F.list(plotPoints), engine);
        }

        // Generate GraphicsComplex for the region, and the mesh lines drawn over it. A region's mesh
        // is on unless it is switched off: lines of constant u and of constant v, mapped through
        // the parametrisation, are what shows how the region is parametrised
        IExpr meshOption = GraphicsOptions.optionValue(originalAST, S.Mesh, S.Automatic);
        // a list of parametrisations {{fx1, fy1}, {fx2, fy2}, ...} is one region each
        IAST functions = function.isList() && function.argSize() > 0 && function.first().isList()
            ? (IAST) function
            : F.list(function);
        IASTAppendable graphicsPrimitives = F.ListAlloc();
        for (int k = 1; k <= functions.argSize(); k++) {
          if (!appendRegion(functions.get(k), k - 1, rangeList1, rangeList2, graphicsOptions,
              options, originalAST, meshOption, graphicsPrimitives, engine)) {
            return F.NIL;
          }
        }

        // 3. Return Graphics object
        return createGraphicsFunction(graphicsPrimitives, graphicsOptions, ast);

      } else {
        // Standard Parametric Curve (1 parameter)
        final List<double[]> drawnPoints = new ArrayList<double[]>();
        IAST listOfLines = parametricPlotToListPoints(function, rangeList1, ast, graphicsOptions,
            drawnPoints, engine,
            GraphicsOptions.optionValue(originalAST, S.PlotPoints, S.Automatic).toIntDefault(-1),
            GraphicsOptions.optionValue(originalAST, S.MaxRecursion, S.Automatic).toIntDefault(-1),
            GraphicsOptions.optionValue(originalAST, S.RegionFunction, S.Automatic),
            GraphicsOptions.optionValue(originalAST, S.Exclusions, S.Automatic));

        if (listOfLines.isNIL()) {
          return F.NIL;
        }
        if (listOfLines.argSize() == 0) {
          // every curve was empty - ParametricPlot({{}}, ...), a condition that chose no curve at
          // all, or functions without a numeric value anywhere in the range, as {g(t), h(t)} of
          // undefined g and h. That is an empty picture, not a call that could not be read, which
          // is what Plot answers for the same data.
          return createGraphicsFunction(F.CEmptyList, graphicsOptions.copy(), ast);
        }

        graphicsOptions.setEvenMesh(true);
        GraphicsOptions listPlotOptions = graphicsOptions.copy();
        // opaque curves; the face opacity is the one a filled parametric region would get
        listPlotOptions.setCurveStyleLead(
            F.list(F.Opacity(F.num(1.0)), F.FaceForm(F.Opacity(F.num(0.3)))));
        IASTMutable listPlot = ast.setAtCopy(1, listOfLines);
        IAST graphicsPrimitives = plot(listPlot, options, listPlotOptions, engine);

        if (graphicsPrimitives.isPresent()) {
          return withAutomaticRange(
              createGraphicsFunction(graphicsPrimitives, listPlotOptions, ast), originalAST,
              drawnPoints);
        }
      }

    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      if (Config.SHOW_STACKTRACE) {
        rex.printStackTrace();
      }
      Errors.rethrowsInterruptException(rex);
    }

    return F.NIL;
  }

  /** Automatic, a number of points, or one number for each of the two parameters. */
  private static boolean isRegionPlotPoints(IExpr option) {
    if (option.isList()) {
      return option.argSize() <= 2 && ((IAST) option).forAll(n -> isPointCount(n));
    }
    return isPointCount(option);
  }

  private static boolean isPointCount(IExpr option) {
    return !option.isNumber() || option.toIntDefault(0) >= 2;
  }

  /**
   * Appends the region of one parametrisation <code>{fx, fy}</code> over the two parameter
   * ranges, in the plot style of the <code>index</code>-th function, and its mesh.
   *
   * @return <code>false</code> if the region can't be sampled
   */
  private static boolean appendRegion(IExpr function, int index, IAST rangeList1, IAST rangeList2,
      GraphicsOptions graphicsOptions, IExpr[] options, IAST originalAST, IExpr meshOption,
      IASTAppendable graphicsPrimitives, EvalEngine engine) {
    IASTAppendable meshLines = F.ListAlloc();
    // a texture is laid onto the parameter grid, which needs the region's texture coordinates
    boolean textured = options[GraphicsOptions.X_PLOTSTYLE].isAST(S.Texture, 2);
    IExpr graphicsComplex = parametricRegionToGraphicsComplex(function, rangeList1, rangeList2,
        graphicsOptions, engine,
        GraphicsOptions.optionValue(originalAST, S.RegionFunction, S.Automatic), meshOption,
        meshLines, textured,
        org.matheclipse.core.builtin.graphics3d.Plot3DTools.plotPoints(
            GraphicsOptions.optionValue(originalAST, S.PlotPoints, S.Automatic),
            REGION_STEPS + 1));

    if (graphicsComplex.isNIL()) {
      return false;
    }

    // Region Rendering Logic:
    // 1. Get Color (Default to first plot style or 0)
    IExpr plotStyle = options[GraphicsOptions.X_PLOTSTYLE];
    IExpr color;
    if (plotStyle.isNone()) {
      color = graphicsOptions.curveStyle(index);
    } else {
      color = GraphicsOptions.getPlotStyle(plotStyle, index);
    }
    // an Opacity in the style is the opacity of the region; a style which is nothing but an
    // Opacity leaves the colour to the default
    IExpr opacity = regionOpacity(plotStyle);
    if (color.isAST(S.Opacity) || color.isNumber()) {
      color = graphicsOptions.curveStyle(index);
    }

    // 2. The region, translucent so that what lies under it - the axes, and the mesh drawn on
    // top - stays visible; EdgeForm(None) keeps the sampling grid itself from being outlined.
    // Then the mesh, in a group of its own so the region's opacity does not reach it.
    if (textured) {
      // the texture is painted as it is, opaque, onto the grid its coordinates give
      graphicsPrimitives.append(F.List(plotStyle, F.EdgeForm(S.None), graphicsComplex));
    } else {
      graphicsPrimitives.append(F.List(color, F.unaryAST1(S.Opacity, opacity),
          F.EdgeForm(S.None), graphicsComplex));
    }
    if (meshLines.argSize() > 0) {
      IExpr meshStyle = GraphicsOptions.optionValue(originalAST, S.MeshStyle, S.Automatic);
      IASTAppendable mesh = F.ListAlloc(meshLines.argSize() + 1);
      mesh.append(meshStyle.isAutomatic()
          ? F.List(org.matheclipse.core.builtin.graphics3d.Plot3DTools.MESH_STYLE,
              F.unaryAST1(S.AbsoluteThickness, F.num(0.5)))
          : meshStyle);
      mesh.appendArgs(meshLines);
      graphicsPrimitives.append(mesh);
    }
    return true;
  }

  /**
   * The region of a two-parameter <code>ParametricPlot</code>, as <code>Polygon[{quad1, quad2,
   * ...}]</code> with one quad per sampled grid cell, and its mesh lines appended to
   * <code>meshLines</code>.
   */
  private static IExpr parametricRegionToGraphicsComplex(IExpr functionOrListOfFunctions,
      final IAST rangeU, final IAST rangeV, GraphicsOptions graphicsOptions, EvalEngine engine,
      IExpr regionFunction, IExpr meshOption, IASTAppendable meshLines, boolean textured,
      int[] plotPoints) {

    // 1. Validate Ranges
    if (!rangeU.arg1().isSymbol() || !rangeV.arg1().isSymbol()) {
      return F.NIL;
    }
    final ISymbol uSym = (ISymbol) rangeU.arg1();
    final ISymbol vSym = (ISymbol) rangeV.arg1();

    final IExpr uMinExpr = engine.evalN(rangeU.arg2());
    final IExpr uMaxExpr = engine.evalN(rangeU.arg3());
    final IExpr vMinExpr = engine.evalN(rangeV.arg2());
    final IExpr vMaxExpr = engine.evalN(rangeV.arg3());

    if (!(uMinExpr instanceof INum) || !(uMaxExpr instanceof INum) || !(vMinExpr instanceof INum)
        || !(vMaxExpr instanceof INum)) {
      return F.NIL;
    }

    double uMin = ((INum) uMinExpr).getRealPart();
    double uMax = ((INum) uMaxExpr).getRealPart();
    double vMin = ((INum) vMinExpr).getRealPart();
    double vMax = ((INum) vMaxExpr).getRealPart();

    // 2. Normalize Functions
    // For simplicity, handling single {x, y} region.
    IExpr fx, fy;
    if (functionOrListOfFunctions.isList()) {
      IAST list = (IAST) functionOrListOfFunctions;
      if (list.size() > 1 && !list.arg1().isList()) {
        fx = list.arg1();
        fy = list.arg2();
      } else if (list.size() > 1 && list.arg1().isList()) {
        IAST first = (IAST) list.arg1();
        fx = first.arg1();
        fy = first.arg2();
      } else {
        return F.NIL;
      }
    } else {
      return F.NIL;
    }

    // 3. Generate Vertices and Index Map
    // PlotPoints -> n or {n1, n2}: the points along the first and the second parameter
    final int uSteps = plotPoints[0] - 1;
    final int vSteps = plotPoints[1] - 1;
    double uStep = (uMax - uMin) / uSteps;
    double vStep = (vMax - vMin) / vSteps;

    // Store all generated points (including failures as null/NIL to maintain grid)
    IExpr[] rawGrid = new IExpr[(uSteps + 1) * (vSteps + 1)];
    int gridWidth = vSteps + 1;

    final RegionFunctionFilter region = RegionFunctionFilter.of(regionFunction, engine);
    int counter = 0;
    for (int i = 0; i <= uSteps; i++) {
      double u = uMin + i * uStep;
      for (int j = 0; j <= vSteps; j++) {
        double v = vMin + j * vStep;
        rawGrid[counter++] = evalPoint(fx, fy, uSym, vSym, u, v, region, graphicsOptions, engine);
      }
    }

    // the mesh: every stride-th line of constant u and of constant v through the samples, spaced
    // the way the three dimensional plots space theirs, and broken where the region has no point
    if (org.matheclipse.core.builtin.graphics3d.Plot3DTools.showMesh(meshOption)) {
      final int uStride =
          org.matheclipse.core.builtin.graphics3d.Plot3DTools.meshStride(meshOption, uSteps + 1);
      final int vStride =
          org.matheclipse.core.builtin.graphics3d.Plot3DTools.meshStride(meshOption, vSteps + 1);
      for (int i = uStride; i < uSteps; i += uStride) {
        addIsoline(rawGrid, gridWidth, i, true, meshLines);
      }
      for (int j = vStride; j < vSteps; j += vStride) {
        addIsoline(rawGrid, gridWidth, j, false, meshLines);
      }
    }

    if (textured) {
      // a texture needs coordinates: a GraphicsComplex whose points carry their parameters,
      // scaled to 0..1, as VertexTextureCoordinates - the only form a front end can texture
      int[] index = new int[rawGrid.length];
      IASTAppendable points = F.ListAlloc(rawGrid.length);
      IASTAppendable textureCoordinates = F.ListAlloc(rawGrid.length);
      for (int i = 0; i <= uSteps; i++) {
        for (int j = 0; j <= vSteps; j++) {
          int k = i * gridWidth + j;
          if (rawGrid[k] != null && rawGrid[k].isPresent()) {
            points.append(rawGrid[k]);
            textureCoordinates
                .append(F.List(F.num((double) i / uSteps), F.num((double) j / vSteps)));
            index[k] = points.argSize();
          }
        }
      }
      IASTAppendable cells = F.ListAlloc(uSteps * vSteps);
      for (int i = 0; i < uSteps; i++) {
        for (int j = 0; j < vSteps; j++) {
          int k1 = i * gridWidth + j;
          int k2 = (i + 1) * gridWidth + j;
          int k3 = (i + 1) * gridWidth + (j + 1);
          int k4 = i * gridWidth + (j + 1);
          if (index[k1] > 0 && index[k2] > 0 && index[k3] > 0 && index[k4] > 0) {
            cells.append(
                F.List(F.ZZ(index[k1]), F.ZZ(index[k2]), F.ZZ(index[k3]), F.ZZ(index[k4])));
          }
        }
      }
      if (cells.isEmpty()) {
        return F.NIL;
      }
      IASTAppendable textured3 = F.ast(S.GraphicsComplex);
      textured3.append(points);
      textured3.append(F.Polygon(cells));
      textured3.append(F.Rule(S.VertexTextureCoordinates, textureCoordinates));
      return textured3;
    }

    // 4. The region: one quad per grid cell whose four corners all have a point, written with the
    // coordinates themselves. A GraphicsComplex of indexed vertices is drawn by some front ends
    // through a separate canvas layer (the WLJS notebook's is), placed and clipped independently of
    // the lines drawn over it, so the region did not line up with its own mesh.
    IASTAppendable quads = F.ListAlloc(uSteps * vSteps);
    for (int i = 0; i < uSteps; i++) {
      for (int j = 0; j < vSteps; j++) {
        // corners counter-clockwise: (i, j) -> (i+1, j) -> (i+1, j+1) -> (i, j+1)
        IExpr p1 = rawGrid[i * gridWidth + j];
        IExpr p2 = rawGrid[(i + 1) * gridWidth + j];
        IExpr p3 = rawGrid[(i + 1) * gridWidth + (j + 1)];
        IExpr p4 = rawGrid[i * gridWidth + (j + 1)];
        if (p1.isPresent() && p2.isPresent() && p3.isPresent() && p4.isPresent()) {
          quads.append(F.List(p1, p2, p3, p4));
        }
      }
    }
    if (quads.isEmpty()) {
      return F.NIL;
    }
    return F.Polygon(quads);
  }

  /**
   * One mesh line: the samples at a fixed <code>u</code> (or <code>v</code>) index, joined, and
   * broken into separate lines wherever a sample has no point.
   */
  private static void addIsoline(IExpr[] grid, int width, int fixed, boolean fixedU,
      IASTAppendable out) {
    final int samples = fixedU ? width : grid.length / width;
    IASTAppendable segment = F.ListAlloc(samples);
    for (int k = 0; k < samples; k++) {
      IExpr point = fixedU ? grid[fixed * width + k] : grid[k * width + fixed];
      if (point != null && point.isPresent()) {
        segment.append(point);
      } else {
        if (segment.argSize() >= 2) {
          out.append(F.Line(segment));
        }
        if (segment.argSize() > 0) {
          // the rest of the samples
          segment = F.ListAlloc(samples - k - 1);
        }
      }
    }
    if (segment.argSize() >= 2) {
      out.append(F.Line(segment));
    }
  }

  private static IExpr evalPoint(IExpr fx, IExpr fy, ISymbol uSym, ISymbol vSym, double u, double v,
      RegionFunctionFilter region, GraphicsOptions graphicsOptions, EvalEngine engine) {
    try {
      // Use F.subst for clean substitution
      IAST rules = F.List(F.Rule(uSym, F.num(u)), F.Rule(vSym, F.num(v)));
      IExpr xExpr = F.subst(fx, rules);
      IExpr yExpr = F.subst(fy, rules);

      double x = engine.evalDouble(xExpr);
      double y = engine.evalDouble(yExpr);

      if (Double.isFinite(x) && Double.isFinite(y)) {
        // a point the region rejects is left out the same way one the parametrisation has no
        // value at is: the quads that touch it are simply not built
        if (region != null && !region.accepts(x, y, u, v)) {
          return F.NIL;
        }
        return F.List(F.num(x), F.num(y));
      }
    } catch (RuntimeException e) {
      Errors.rethrowsInterruptException(e);
      // Ignore evaluation errors (singularities)
    }
    return F.NIL;
  }

  /**
   * The curve plot with an automatic <code>PlotRange</code> narrowed to the body of its points,
   * axis by axis (see {@link org.matheclipse.core.graphics.AutomaticPlotRange}) on the scale of the
   * axis, where a coordinate runs off towards a pole; otherwise the plot as it is.
   *
   * @param graphics the plot
   * @param originalAST the plot call with its options
   * @param drawnPoints <code>{x, y, w}</code> for every drawn point, <code>w</code> the stretch of
   *        the parameter it stands for
   */
  static IExpr withAutomaticRange(IExpr graphics, IAST originalAST,
      List<double[]> drawnPoints) {
    final double[][] ranges = automaticRanges(originalAST, drawnPoints);
    return ranges == null ? graphics
        : withPlotRange(graphics, originalAST,
            F.list(F.num(ranges[0][0]), F.num(ranges[0][1])), true,
            F.list(F.num(ranges[1][0]), F.num(ranges[1][1])), true);
  }

  /**
   * The automatic range <code>{{xMin, xMax}, {yMin, yMax}}</code> of the drawn points <code>{x, y,
   * w}</code>, or <code>null</code> if it is the extent of the curve or if the call gives a
   * <code>PlotRange</code>.
   */
  static double[][] automaticRanges(IAST originalAST, List<double[]> drawnPoints) {
    if (!GraphicsOptions.optionValue(originalAST, S.PlotRange, S.Automatic).isAutomatic()) {
      return null;
    }
    if (drawnPoints.isEmpty()) {
      return null;
    }
    // the scaling functions of the axes: a list for both, a single one for the y axis
    IExpr scaling = GraphicsOptions.optionValue(originalAST, S.ScalingFunctions, S.None);
    String[] scales = {null, null};
    if (scaling.isList()) {
      for (int axis = 0; axis < 2 && axis < scaling.argSize(); axis++) {
        IExpr scale = ((IAST) scaling).get(axis + 1);
        scales[axis] = scale.isString() ? scale.toString() : null;
      }
    } else if (scaling.isString()) {
      scales[1] = scaling.toString();
    }
    double[][] ranges = new double[2][];
    boolean narrowed = false;
    for (int axis = 0; axis < 2; axis++) {
      java.util.function.DoubleUnaryOperator f = GraphicsOptions.getScalingFunction(scales[axis]);
      java.util.function.DoubleUnaryOperator g =
          GraphicsOptions.getInverseScalingFunction(scales[axis]);
      double[] values = new double[drawnPoints.size()];
      double[] weights = new double[values.length];
      int n = 0;
      double min = Double.POSITIVE_INFINITY;
      double max = Double.NEGATIVE_INFINITY;
      double rawMin = Double.POSITIVE_INFINITY;
      double rawMax = Double.NEGATIVE_INFINITY;
      for (double[] point : drawnPoints) {
        rawMin = Math.min(rawMin, point[axis]);
        rawMax = Math.max(rawMax, point[axis]);
        double value = f.applyAsDouble(point[axis]);
        if (Double.isFinite(value)) {
          values[n] = value;
          weights[n++] = point[2];
          min = Math.min(min, value);
          max = Math.max(max, value);
        }
      }
      ranges[axis] = new double[] {rawMin, rawMax};
      double[] range = org.matheclipse.core.graphics.AutomaticPlotRange
          .narrow(Arrays.copyOf(values, n), Arrays.copyOf(weights, n), min, max);
      if (range != null) {
        // an end is mapped back only where it moved: the round trip could shift it by an ulp
        if (range[0] > min) {
          ranges[axis][0] = Math.max(rawMin, g.applyAsDouble(range[0]));
          narrowed = true;
        }
        if (range[1] < max) {
          ranges[axis][1] = Math.min(rawMax, g.applyAsDouble(range[1]));
          narrowed = true;
        }
      }
    }
    return narrowed ? ranges : null;
  }

  private static IAST parametricPlotToListPoints(IExpr functionOrListOfFunctions,
      final IAST rangeList, final IAST ast, GraphicsOptions graphicsOptions,
      List<double[]> drawnPoints, EvalEngine engine,
      int plotPoints, int maxRecursion, IExpr regionFunction, IExpr exclusions) {
    if (!rangeList.arg1().isSymbol()) {
      return Errors.printMessage(ast.topHead(), "ivar", F.list(rangeList.arg1()), engine);
    }
    final ISymbol tSym = (ISymbol) rangeList.arg1();
    // a quantity valued range is stripped to magnitudes; the variable stays a plain number
    IAST tRange = QuantityFunctions.quantityPlotRange(engine.evaluate(rangeList.arg2()),
        engine.evaluate(rangeList.arg3()), GraphicsOptions.optionValue(ast, S.TargetUnits, S.Automatic),
        engine);
    final IExpr tMin = engine.evalN(tRange.isPresent() ? tRange.arg1() : rangeList.arg2());
    final IExpr tMax = engine.evalN(tRange.isPresent() ? tRange.arg2() : rangeList.arg3());
    if ((!(tMin instanceof INum)) || (!(tMax instanceof INum)) || tMin.equals(tMax)) {
      return Errors.printMessage(ast.topHead(), "plld", F.List(tSym, rangeList), engine);
    }
    double tMinD = ((INum) tMin).getRealPart();
    double tMaxD = ((INum) tMax).getRealPart();
    // an explicit PlotPoints replaces the fixed sweep resolution
    int steps = plotPoints;
    if (steps < 2) {
      steps = STEPS;
    }
    // This curve is swept at a fixed resolution rather than refined adaptively, so MaxRecursion
    // is approximated by sampling more finely -- a level doubles the number of steps.
    if (maxRecursion >= 1) {
      steps = (int) Math.min((long) steps << Math.min(maxRecursion, 4), 20000L);
    } else if (maxRecursion == 0) {
      // MaxRecursion -> 0 asks for no refinement at all
      steps = Math.max(2, steps / 8);
    }
    double step = (tMaxD - tMinD) / steps;
    // the height of the frame over its width, NaN if the axes are scaled alike
    final double aspectRatio = graphicsOptions.aspectRatio() == null ? Double.NaN
        : graphicsOptions.aspectRatio().evalfNaN();
    // the parameter is scaled over the range its iterator declares, like every other argument
    graphicsOptions.setColorRange(3, tMinD, tMaxD);

    // a wrapper is taken off before the {fx, fy} shape is read, since Tooltip({Cos(t), Sin(t)})
    // is still one curve and not a collection of two
    final PlotWrapper outer = PlotWrapper.of(functionOrListOfFunctions);
    if (outer.datum.isAtom()) {
      return F.NIL;
    }
    // {c1 /. sol, c2 /. sol} nests each curve one list deeper, so groups are flattened at every
    // level rather than only the outermost one
    List<IExpr> curves = new ArrayList<>();
    PlotWrapper.collectCurves(outer.datum, curves);
    final List<IAST> probes = PlotShapeProbe.rangeProbes(new IExpr[] {tSym},
        new double[] {Math.min(tMinD, tMaxD)}, new double[] {Math.max(tMinD, tMaxD)});
    IAST curveList = F.List(curves.toArray(new IExpr[0]));

    final IASTAppendable listOfLines = F.ListAlloc(curveList.size());
    final RegionFunctionFilter region = RegionFunctionFilter.of(regionFunction, engine);
    // the parameter values at which Exclusions breaks every curve
    final double[] cuts = exclusionParameters(exclusions, tSym, Math.min(tMinD, tMaxD),
        Math.max(tMinD, tMaxD), engine);

    for (IExpr wrappedCurve : curveList) {
      PlotWrapper each = PlotWrapper.of(wrappedCurve);
      // the label is read off the curve as it was written, before it is rewritten below
      IExpr curveTooltip = outer.tooltipOf(each);
      // {g(t), h(t)} with g and h giving points is two curves, not one curve's two coordinates,
      // which only a sampled value can say; a curve that is not written as {fx, fy} is read
      // coordinate by coordinate
      for (IExpr curveSpec : PlotShapeProbe.split(each.datum, probes, 2, true, engine)) {
        if (!curveSpec.isList2()) {
          // a point of the plane has two coordinates
          continue;
        }
        // quantity valued components are plotted by their magnitudes, one unit per axis
        final IAST samplePoint = F.List(F.Rule(tSym, F.num((tMinD + tMaxD) / 2.0)));
        IExpr targetUnits = GraphicsOptions.optionValue(ast, S.TargetUnits, S.Automatic);
        IExpr fx = QuantityFunctions.quantityPlotFunction(((IAST) curveSpec).arg1(), samplePoint,
            targetUnits, 1, 2, engine);
        IExpr fy = QuantityFunctions.quantityPlotFunction(((IAST) curveSpec).arg2(), samplePoint,
            targetUnits, 2, 2, engine);

        // one curve is a list of the polylines it is made of, which is how a curve broken by a
        // region or a pole keeps a single colour instead of being read as several curves
        IASTAppendable segments = F.ListAlloc(4);
        IASTAppendable linePoints = F.ListAlloc(steps);
        // the drawn points of the current polyline as {x, y, t}, weighted when it ends
        final List<double[]> run = new ArrayList<double[]>();
        // the sample before this one: its parameter, whether the curve has a point there and
        // whether the region takes it
        double previousT = Double.NaN;
        boolean previousFinite = false;
        boolean previousDrawn = false;
        double previousX = Double.NaN;
        double previousY = Double.NaN;
        // with the automatic exclusions a curve is broken where a coordinate has a pole
        final boolean breakAtPoles = exclusions == null || exclusions.isAutomatic();

        // the parameters to sample at: the even sweep, refined where the curve turns sharply
        final List<double[]> samples = refinedSamples(fx, fy, tSym, tMinD, step, steps,
            maxRecursion < 0 ? DEFAULT_REFINEMENT_LEVELS : maxRecursion, aspectRatio, engine);
        // the typical sizes of the coordinates, against which a value counts as a zero
        final double xScale = breakAtPoles ? medianSize(samples, 1) : Double.NaN;
        final double yScale = breakAtPoles ? medianSize(samples, 2) : Double.NaN;
        for (int i = 0; i < samples.size(); i++) {
          final double[] sample = samples.get(i);
          double t = sample[0];
          // the sample before, as it was computed: t - step may round to the other side of a cut
          if (i > 0 && isCut(cuts, samples.get(i - 1)[0], t)) {
            // an exclusion lies between the last sample and this one: the curve ends there
            if (linePoints.argSize() > 1) {
              segments.append(linePoints);
            }
            addWeighted(run, drawnPoints);
            linePoints = F.ListAlloc();
            previousFinite = false;
          }
          double[] point = Double.isNaN(sample[1]) ? null : new double[] {sample[1], sample[2]};
          if (breakAtPoles && point != null && previousFinite
              && (hasPoleBetween(fx, tSym, previousT, previousX, t, point[0], xScale, engine)
                  || hasPoleBetween(fy, tSym, previousT, previousY, t, point[1], yScale,
                      engine))) {
            // the coordinate runs off to infinity and comes back from the other side
            if (linePoints.argSize() > 1) {
              segments.append(linePoints);
            }
            addWeighted(run, drawnPoints);
            linePoints = F.ListAlloc();
            previousFinite = false;
          }
          boolean drawn =
              point != null && (region == null || region.accepts(point[0], point[1], t));
          if (region != null && point != null && previousFinite && drawn != previousDrawn) {
            // the region ends or begins between the two samples: the curve runs up to its edge
            double[] edge = drawn ? regionEdge(fx, fy, tSym, t, previousT, region, engine)
                : regionEdge(fx, fy, tSym, previousT, t, region, engine);
            if (edge != null) {
              linePoints.append(graphicsOptions.parametricPoint(edge[0], edge[1], edge[2]));
              run.add(edge);
            }
          }
          if (drawn) {
            linePoints.append(graphicsOptions.parametricPoint(point[0], point[1], t));
            run.add(new double[] {point[0], point[1], t});
          } else {
            // the curve is broken where it has no value, or where the region ends, rather than
            // jumped across
            if (linePoints.argSize() > 1) {
              segments.append(linePoints);
            }
            addWeighted(run, drawnPoints);
            linePoints = F.ListAlloc();
          }
          previousT = t;
          previousFinite = point != null;
          previousDrawn = drawn;
          if (point != null) {
            previousX = point[0];
            previousY = point[1];
          }
        }
        if (linePoints.argSize() > 1) {
          segments.append(linePoints);
        }
        addWeighted(run, drawnPoints);
        if (segments.argSize() > 0) {
          listOfLines.append(curveTooltip.isPresent()
              ? F.binaryAST2(S.Tooltip, segments, curveTooltip)
              : segments);
        }
      }
    }

    return listOfLines;
  }

  /**
   * <code>true</code> if the coordinate <code>f</code>, which changes its sign from
   * <code>f1</code> at <code>t1</code> to <code>f2</code> at <code>t2</code>, has a pole between
   * them rather than a zero: halving the interval towards the change of sign, the size of the
   * value stays above the smaller end instead of shrinking to 0. An end which is negligible against
   * the typical size <code>scale</code> of the coordinate is a zero.
   */
  private static boolean hasPoleBetween(IExpr f, ISymbol tSym, double t1, double f1, double t2,
      double f2, double scale, EvalEngine engine) {
    return signChange(f, tSym, t1, f1, t2, f2, scale, engine) != SignChange.CONTINUOUS;
  }

  /** What is between two samples of a function. */
  enum SignChange {
    /** a zero, or no change of sign */
    CONTINUOUS,
    /** a jump between finite values */
    JUMP,
    /** the values grow without bound, or there is no value */
    POLE
  }

  /** The kind of the change of sign, see {@link #hasPoleBetween}. */
  static SignChange signChange(IExpr f, ISymbol tSym, double t1, double f1, double t2, double f2,
      double scale, EvalEngine engine) {
    if (!(f1 * f2 < 0.0)) {
      return SignChange.CONTINUOUS;
    }
    // at a zero the size shrinks below the smaller end, at a pole it stays above it
    final double ends = Math.min(Math.abs(f1), Math.abs(f2));
    if (!(ends > 1.0e-9 * scale)) {
      return SignChange.CONTINUOUS;
    }
    double a = t1;
    double fa = f1;
    double b = t2;
    double fm = 0.0;
    for (int n = 0; n < 40; n++) {
      double mid = 0.5 * (a + b);
      // no machine number is left between the ends
      if (!(Math.min(a, b) < mid && mid < Math.max(a, b))) {
        break;
      }
      try {
        fm = engine.evalDouble(F.subst(f, F.Rule(tSym, F.num(mid))));
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        return SignChange.POLE;
      }
      if (!Double.isFinite(fm)) {
        return SignChange.POLE;
      }
      if (fm == 0.0 || Math.abs(fm) < 1.0e-3 * ends) {
        // shrinking towards a zero
        return SignChange.CONTINUOUS;
      }
      if (Math.abs(fm) > 1.0e3 * Math.max(Math.abs(f1), Math.abs(f2))) {
        // growing towards a pole
        return SignChange.POLE;
      }
      if (fa * fm < 0.0) {
        b = mid;
      } else {
        a = mid;
        fa = fm;
      }
    }
    return Math.abs(fm) > ends ? SignChange.JUMP : SignChange.CONTINUOUS;
  }

  /**
   * Whether <code>f</code> grows without bound from <code>t</code> towards <code>end</code>: a
   * thousand times nearer to a pole the value is much larger, next to any other point it isn't.
   */
  static boolean isPoleAt(IExpr f, ISymbol tSym, double end, double t, double scale,
      EvalEngine engine) {
    try {
      final double far =
          engine.evalDouble(F.subst(f, F.Rule(tSym, F.num(end + (t - end) * 0x1p-10))));
      final double near =
          engine.evalDouble(F.subst(f, F.Rule(tSym, F.num(end + (t - end) * 0x1p-20))));
      return Double.isFinite(far)
          && Math.abs(near) > 5.0 * Math.max(Math.abs(far), Double.isFinite(scale) ? scale : 0.0);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return false;
    }
  }

  /**
   * Move the points <code>{x, y, t}</code> of one polyline to <code>drawnPoints</code> as
   * <code>{x, y, w}</code>, <code>w</code> half the parameter distance between the neighbours of
   * the point on the polyline: a point next to a break stands for the stretch on its own side only.
   */
  static void addWeighted(List<double[]> run, List<double[]> drawnPoints) {
    int size = run.size();
    for (int i = 0; i < size; i++) {
      double[] point = run.get(i);
      double before = i > 0 ? run.get(i - 1)[2] : point[2];
      double after = i < size - 1 ? run.get(i + 1)[2] : point[2];
      drawnPoints.add(new double[] {point[0], point[1], 0.5 * Math.abs(after - before)});
    }
    run.clear();
  }

  /** The median size of the finite values of coordinate <code>index</code> of the samples. */
  static double medianSize(List<double[]> samples, int index) {
    double[] sizes = samples.stream().mapToDouble(sample -> Math.abs(sample[index]))
        .filter(Double::isFinite).sorted().toArray();
    return sizes.length == 0 ? Double.NaN : sizes[sizes.length / 2];
  }

  /** How many times an interval of the even sweep is halved at most where the curve turns. */
  private static final int DEFAULT_REFINEMENT_LEVELS = 6;

  /** The largest turn, in radians, between two consecutive segments that is left unrefined. */
  private static final double MAX_TURN = 0.2;

  /** The most samples refinement adds to one curve. */
  private static final int MAX_REFINEMENT_SAMPLES = 20000;

  /**
   * The length, as a fraction of the width of the frame, below which two segments are too short to
   * show a corner: a curve which winds into a point is not refined there.
   */
  private static final double MIN_VISIBLE_SEGMENT = 1.0e-3;

  /**
   * The samples {@code {t, x, y}} of a curve, {@code x} and {@code y} being {@code NaN} where the
   * curve has no point: {@code steps + 1} evenly spaced values, with the
   * intervals on either side of a sample where the curve turns by more than {@link #MAX_TURN}
   * halved, up to {@code levels} times. A curve that winds many times is swept by too few samples
   * at its tight turns; refining there keeps the polyline from showing corners the curve does not
   * have. Samples without a point of the curve are left alone, so a pole or a gap in the curve is
   * not refined into.
   *
   * <p>
   * The turns are measured as the curve is drawn: with the coordinates scaled to the frame, whose
   * height is <code>aspectRatio</code> times its width, so that a curve stretched by the frame is
   * refined where it bends on the screen. Segments shorter than {@link #MIN_VISIBLE_SEGMENT} of the
   * frame show no corner and are not refined.
   *
   * @param aspectRatio the height of the frame over its width, <code>NaN</code> if x and y are
   *        drawn at the same scale
   */
  private static List<double[]> refinedSamples(IExpr fx, IExpr fy, ISymbol tSym, double tMin,
      double step, int steps, int levels, double aspectRatio, EvalEngine engine) {
    List<double[]> samples = new ArrayList<>(steps + 1);
    for (int i = 0; i <= steps; i++) {
      double t = tMin + i * step;
      samples.add(new double[] {t, Double.NaN, Double.NaN});
      double[] point = curvePoint(fx, fy, tSym, t, engine);
      if (point != null) {
        samples.get(i)[1] = point[0];
        samples.get(i)[2] = point[1];
      }
    }
    final double[] scale = displayScale(samples, aspectRatio);
    int added = 0;
    for (int level = 0; level < levels && added < MAX_REFINEMENT_SAMPLES; level++) {
      engine.checkTimeLimit();
      int n = samples.size();
      boolean[] split = new boolean[n];
      boolean any = false;
      for (int k = 1; k < n - 1; k++) {
        if (turn(samples.get(k - 1), samples.get(k), samples.get(k + 1), scale) > MAX_TURN) {
          split[k - 1] = true;
          split[k] = true;
          any = true;
        }
      }
      if (!any) {
        break;
      }
      List<double[]> refined = new ArrayList<>(n * 2);
      for (int k = 0; k < n; k++) {
        double[] sample = samples.get(k);
        refined.add(sample);
        if (k < n - 1 && split[k] && added < MAX_REFINEMENT_SAMPLES) {
          double t = 0.5 * (sample[0] + samples.get(k + 1)[0]);
          double[] point = curvePoint(fx, fy, tSym, t, engine);
          refined.add(point == null ? new double[] {t, Double.NaN, Double.NaN}
              : new double[] {t, point[0], point[1]});
          added++;
        }
      }
      samples = refined;
    }
    return samples;
  }

  /**
   * The factors which take x and y to the coordinates of a frame of width 1: from the extent of the
   * finite samples, the height of the frame being <code>aspectRatio</code>, or both axes at the
   * scale of the wider extent if it is <code>NaN</code>. <code>null</code> if the samples have no
   * extent.
   */
  private static double[] displayScale(List<double[]> samples, double aspectRatio) {
    double xMin = Double.POSITIVE_INFINITY;
    double xMax = Double.NEGATIVE_INFINITY;
    double yMin = Double.POSITIVE_INFINITY;
    double yMax = Double.NEGATIVE_INFINITY;
    for (double[] sample : samples) {
      if (Double.isFinite(sample[1]) && Double.isFinite(sample[2])) {
        xMin = Math.min(xMin, sample[1]);
        xMax = Math.max(xMax, sample[1]);
        yMin = Math.min(yMin, sample[2]);
        yMax = Math.max(yMax, sample[2]);
      }
    }
    double width = xMax - xMin;
    double height = yMax - yMin;
    if (!Double.isFinite(width) || !Double.isFinite(height)) {
      return null;
    }
    if (aspectRatio > 0.0 && Double.isFinite(aspectRatio) && width > 0.0 && height > 0.0) {
      return new double[] {1.0 / width, aspectRatio / height};
    }
    double extent = Math.max(width, height);
    return extent > 0.0 ? new double[] {1.0 / extent, 1.0 / extent} : null;
  }

  /**
   * The angle between the segments {@code a -> b} and {@code b -> c} as they are drawn, the
   * coordinates multiplied by {@code scale}; {@code 0} where a point is missing or both segments
   * are too short to show a corner.
   *
   * @param scale the factors of x and y, see {@link #displayScale(List, double)}; {@code null} to
   *        measure in the coordinates of the curve
   */
  private static double turn(double[] a, double[] b, double[] c, double[] scale) {
    double sx = scale == null ? 1.0 : scale[0];
    double sy = scale == null ? 1.0 : scale[1];
    double ux = (b[1] - a[1]) * sx;
    double uy = (b[2] - a[2]) * sy;
    double vx = (c[1] - b[1]) * sx;
    double vy = (c[2] - b[2]) * sy;
    double lu = Math.hypot(ux, uy);
    double lv = Math.hypot(vx, vy);
    if (!(lu > 0.0) || !(lv > 0.0) || !Double.isFinite(lu) || !Double.isFinite(lv)) {
      return 0.0;
    }
    if (scale != null && Math.max(lu, lv) < MIN_VISIBLE_SEGMENT) {
      return 0.0;
    }
    double cos = (ux * vx + uy * vy) / (lu * lv);
    return Math.acos(Math.max(-1.0, Math.min(1.0, cos)));
  }

  /**
   * The point <code>{x, y}</code> of the curve <code>{fx, fy}</code> at the parameter
   * <code>t</code>.
   *
   * @return <code>null</code> where the curve has no finite point
   */
  private static double[] curvePoint(IExpr fx, IExpr fy, ISymbol tSym, double t,
      EvalEngine engine) {
    try {
      IAST rule = F.Rule(tSym, F.num(t));
      double x = engine.evalDouble(F.subst(fx, rule));
      double y = engine.evalDouble(F.subst(fy, rule));
      if (Double.isFinite(x) && Double.isFinite(y)) {
        return new double[] {x, y};
      }
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      // no point at this parameter
    }
    return null;
  }

  /**
   * The last point of the curve <code>{fx, fy}</code> the region takes on the way from the
   * parameter <code>inside</code>, where the region takes the curve, to the parameter
   * <code>outside</code>, where it does not; found by bisection of the parameter.
   *
   * @return <code>{x, y, t}</code>, or <code>null</code> if no point nearer to the edge than the
   *         one at <code>inside</code> is found
   */
  private static double[] regionEdge(IExpr fx, IExpr fy, ISymbol tSym, double inside,
      double outside, RegionFunctionFilter region, EvalEngine engine) {
    double[] edge = null;
    for (int n = 0; n < 48; n++) {
      double mid = 0.5 * (inside + outside);
      // no machine number is left between the ends
      if (!(Math.min(inside, outside) < mid && mid < Math.max(inside, outside))) {
        break;
      }
      double[] point = curvePoint(fx, fy, tSym, mid, engine);
      if (point != null && region.accepts(point[0], point[1], mid)) {
        inside = mid;
        edge = new double[] {point[0], point[1], mid};
      } else {
        outside = mid;
      }
    }
    return edge;
  }

  /** Whether a cut lies behind <code>from</code> and not behind <code>to</code>. */
  private static boolean isCut(double[] cuts, double from, double to) {
    double lo = Math.min(from, to);
    double hi = Math.max(from, to);
    for (double cut : cuts) {
      if (cut > lo && cut <= hi) {
        return true;
      }
    }
    return false;
  }

  /**
   * The values of the parameter inside the range at which <code>Exclusions</code> breaks a curve:
   * a number, the roots of an equation in the parameter, or a list of them. The roots are found
   * where the difference of the two sides changes its sign over a fine sweep of the range.
   */
  private static double[] exclusionParameters(IExpr exclusions, ISymbol tSym, double tMin,
      double tMax, EvalEngine engine) {
    if (exclusions == null || exclusions.isAutomatic() || exclusions.isNone()
        || exclusions.isFalse()) {
      return new double[0];
    }
    List<Double> cuts = new ArrayList<>();
    IAST specs = exclusions.isList() ? (IAST) exclusions : F.list(exclusions);
    double margin = (tMax - tMin) * 1.0e-9;
    for (int k = 1; k <= specs.argSize(); k++) {
      IExpr spec = specs.get(k);
      double value = spec.evalfNaN();
      if (Double.isFinite(value)) {
        cuts.add(value);
        continue;
      }
      if (!spec.isAST(S.Equal, 3)) {
        continue;
      }
      final IExpr difference = F.Subtract(spec.first(), spec.second());
      java.util.function.DoubleUnaryOperator g = t -> {
        try {
          return engine.evalDouble(F.subst(difference, F.Rule(tSym, F.num(t))));
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          return Double.NaN;
        }
      };
      final int sweep = 720;
      double previousT = tMin;
      double previous = g.applyAsDouble(tMin);
      for (int i = 1; i <= sweep; i++) {
        double t = tMin + (tMax - tMin) * i / sweep;
        double current = g.applyAsDouble(t);
        if (current == 0.0) {
          cuts.add(t);
        } else if (previous * current < 0.0) {
          double a = previousT;
          double b = t;
          double fa = previous;
          for (int n = 0; n < 60; n++) {
            double mid = 0.5 * (a + b);
            double fm = g.applyAsDouble(mid);
            if (fa * fm <= 0.0) {
              b = mid;
            } else {
              a = mid;
              fa = fm;
            }
          }
          cuts.add(0.5 * (a + b));
        }
        previousT = t;
        previous = current;
      }
    }
    // a cut at an end of the range breaks nothing
    return cuts.stream().mapToDouble(Double::doubleValue)
        .filter(c -> c > tMin + margin && c < tMax - margin).sorted().toArray();
  }

  @Override
  protected boolean clipsCurvesToPlotRange() {
    // a PlotRange of a curve in the plane is not the vertical range of a function
    return false;
  }

  @Override
  public int status() {
    return ImplementationStatus.EXPERIMENTAL;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_2_INFINITY;
  }

  /** The opacity a region is filled with: the one its style names, else 0.3. */
  private static IExpr regionOpacity(IExpr plotStyle) {
    if (plotStyle.isAST(S.Opacity) && plotStyle.argSize() >= 1 && plotStyle.first().isReal()) {
      return plotStyle.first();
    }
    if (plotStyle.isList() || plotStyle.isAST(S.Directive)) {
      for (IExpr part : (IAST) plotStyle) {
        IExpr opacity = regionOpacity(part);
        if (opacity != DEFAULT_REGION_OPACITY) {
          return opacity;
        }
      }
    }
    return DEFAULT_REGION_OPACITY;
  }

  private static final IExpr DEFAULT_REGION_OPACITY = F.num(0.3);

  @Override
  protected int regionVariables() {
    return 2;
  }

  @Override
  protected int dependentRangeOffset() {
    return 2;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    IExpr[] defaults = GraphicsOptions.listPlotDefaultOptionValues(false, true);
    defaults[GraphicsOptions.X_ASPECTRATIO] = S.Automatic;
    GraphicsOptions.OptionSet optionSet = GraphicsOptions.functionPlotExtras(
        new GraphicsOptions.OptionSet().add(GraphicsOptions.listPlotDefaultOptionKeys(), defaults));
    setOptions(newSymbol, optionSet.keys(), optionSet.values());
  }

  @Override
  protected int infiniteRangeOffset() {
    // RegionFunction(x, y, u, v)
    return 2;
  }
}
