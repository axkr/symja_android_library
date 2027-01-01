package org.matheclipse.core.builtin.graphics;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.DoubleUnaryOperator;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.builtin.QuantityFunctions;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.generic.UnaryNumerical;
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

/** Plots r(theta) functions */
public class PolarPlot extends Plot {
  /** Constructor for the singleton */
  public static final PolarPlot CONST = new PolarPlot();

  public PolarPlot() {}

  @Override
  public IExpr evaluate(IAST ast, final int argSize, final IExpr[] options, final EvalEngine engine,
      IAST originalAST) {
    if (!isCurveRange(ast, argSize)) {
      return pllimMessage(ast, argSize, S.PolarPlot, engine);
    }

    if (argSize < ast.argSize()) {
      ast = ast.copyUntil(argSize + 1);
    }

    GraphicsOptions graphicsOptions = setGraphicsOptions(options, engine, originalAST);
    // a polar curve's colour function is given its angle and radius as well as its coordinates
    readSampledCurveOptions(graphicsOptions, originalAST, PlotColorFunction.Family.POLAR_2D);
    IExpr function = ast.arg1();
    IAST rangeList = (IAST) ast.arg2();

    try {
      // Generate list of {{x1,y1}, {x2,y2}...} lists
      final List<double[]> drawnPoints = new ArrayList<double[]>();
      final IAST listOfLines = polarPlotToListPoints(function, rangeList, ast, graphicsOptions,
          drawnPoints, engine,
          GraphicsOptions.optionValue(originalAST, S.PlotPoints, S.Automatic).toIntDefault(-1),
          // CPD-OFF sibling plot pipelines with different option sets
          GraphicsOptions.optionValue(originalAST, S.MaxRecursion, S.Automatic).toIntDefault(-1),
          GraphicsOptions.optionValue(originalAST, S.RegionFunction, S.Automatic),
          GraphicsOptions.optionValue(originalAST, S.Exclusions, S.Automatic).isAutomatic());

      if (listOfLines.isNIL()) {
        return F.NIL;
      }

      // Use ListPlot logic to render the lines with proper styles/options
      GraphicsOptions listPlotOptions = graphicsOptions.copy();
      IASTMutable listPlot = ast.setAtCopy(1, listOfLines);
      IAST graphicsPrimitives = plot(listPlot, options, listPlotOptions, engine);

      if (graphicsPrimitives.isPresent()) {
      // CPD-ON
        final double[][] ranges = ParametricPlot.automaticRanges(originalAST, drawnPoints);
        // the polar scale is drawn first so that it sits behind the curve
        IAST polar = polarScale(GraphicsOptions.optionValue(originalAST, S.PolarAxes, S.False),
            GraphicsOptions.optionValue(originalAST, S.PolarGridLines, S.None),
            ranges == null ? listPlotOptions.boundingBox()
                : new double[] {ranges[0][0], ranges[0][1], ranges[1][0], ranges[1][1]},
            GraphicsOptions.optionValue(originalAST, S.PolarAxesOrigin, S.Automatic));
        if (polar.isPresent()) {
          IASTAppendable withScale = F.ListAlloc(graphicsPrimitives.size() + 1);
          withScale.append(polar);
          withScale.appendArgs(graphicsPrimitives);
          graphicsPrimitives = withScale;
        }
        return ParametricPlot.withAutomaticRange(
            createGraphicsFunction(graphicsPrimitives, listPlotOptions, ast), originalAST,
            drawnPoints);
      }

    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
    }

    return F.NIL;
  }

  /** How many radial spokes the polar grid gets when nothing asked for a particular number. */
  private static final int DEFAULT_SPOKES = 12;

  /**
   * The polar scale behind the curve: rings at round radii, spokes out from the centre, and the
   * radial axis with its distances written on it.
   *
   * @param polarAxes the {@code PolarAxes} value; {@code True} adds the radial axis and its labels
   * @param polarGridLines the {@code PolarGridLines} value; a number asks for that many spokes
   * @param boundingBox the plot extent, as {xMin, xMax, yMin, yMax}
   * @return the primitives, or {@link F#NIL} when neither option asked for anything
   */
  static IAST polarScale(IExpr polarAxes, IExpr polarGridLines, double[] boundingBox) {
    return polarScale(polarAxes, polarGridLines, boundingBox, S.Automatic);
  }

  /**
   * The polar scale behind the curve, with the radial axis where <code>PolarAxesOrigin -&gt; {theta,
   * r}</code> puts it: the distances are written along the ray at angle <code>theta</code>
   * (default <code>0</code>), and a circle at radius <code>r</code> (default none) marks the
   * angular axis.
   *
   * @param polarAxesOrigin the {@code PolarAxesOrigin} value
   */
  static IAST polarScale(IExpr polarAxes, IExpr polarGridLines, double[] boundingBox,
      IExpr polarAxesOrigin) {
    double originAngle = 0.0;
    double originRadius = 0.0;
    if (polarAxesOrigin.isList2()) {
      double angle = polarAxesOrigin.first().evalfNaN();
      double r = polarAxesOrigin.second().evalfNaN();
      if (Double.isFinite(angle)) {
        originAngle = angle;
      }
      if (Double.isFinite(r) && r > 0) {
        originRadius = r;
      }
    } else if (polarAxesOrigin.isReal()) {
      double angle = polarAxesOrigin.evalfNaN();
      if (Double.isFinite(angle)) {
        originAngle = angle;
      }
    }
    boolean axes = polarAxes.isTrue() || polarAxes.isAutomatic();
    boolean grid = !polarGridLines.isNone() && !polarGridLines.isFalse();
    if (!axes && !grid) {
      return F.NIL;
    }
    double radius = 0;
    for (double edge : boundingBox) {
      if (Double.isFinite(edge)) {
        radius = Math.max(radius, Math.abs(edge));
      }
    }
    if (radius <= 0) {
      return F.NIL;
    }

    IASTAppendable out = F.ListAlloc(32);
    out.append(F.RGBColor(0.6, 0.6, 0.6));
    out.append(F.AbsoluteThickness(F.num(0.5)));

    java.util.List<org.matheclipse.core.graphics.svg.TickGenerator.Tick> ticks =
        org.matheclipse.core.graphics.svg.TickGenerator.linear(0, radius);
    if (grid) {
      for (org.matheclipse.core.graphics.svg.TickGenerator.Tick tick : ticks) {
        if (tick.major && tick.value > 0) {
          out.append(F.Circle(F.List(F.C0, F.C0), F.num(tick.value)));
        }
      }
      int spokes = polarGridLines.toIntDefault(-1);
      if (spokes < 2) {
        spokes = DEFAULT_SPOKES;
      }
      for (int i = 0; i < spokes; i++) {
        double angle = 2.0 * Math.PI * i / spokes;
        out.append(F.Line(F.List(F.List(F.C0, F.C0),
            F.List(F.num(radius * Math.cos(angle)), F.num(radius * Math.sin(angle))))));
      }
    }

    if (axes) {
      out.append(F.RGBColor(0.3, 0.3, 0.3));
      out.append(F.AbsoluteThickness(F.num(1.0)));
      out.append(F.Line(F.List(F.List(F.num(-radius), F.C0), F.List(F.num(radius), F.C0))));
      out.append(F.Line(F.List(F.List(F.C0, F.num(-radius)), F.List(F.C0, F.num(radius)))));
      double cos = Math.cos(originAngle);
      double sin = Math.sin(originAngle);
      if (originAngle != 0.0) {
        // the radial axis along the ray PolarAxesOrigin names
        out.append(F.Line(F.List(F.List(F.C0, F.C0),
            F.List(F.num(radius * cos), F.num(radius * sin)))));
      }
      if (originRadius > 0) {
        // the angular axis at the radius PolarAxesOrigin names
        out.append(F.Circle(F.List(F.C0, F.C0), F.num(originRadius)));
      }
      out.append(S.Black);
      for (org.matheclipse.core.graphics.svg.TickGenerator.Tick tick : ticks) {
        if (tick.major && tick.value > 0) {
          // the distances go along the radial axis, the positive x axis unless PolarAxesOrigin
          // turns it; the label sits on the clockwise side of the ray
          if (originAngle == 0.0) {
            out.append(F.Text(F.stringx(tick.label), F.List(F.num(tick.value), F.C0),
                F.List(F.C0, F.C1)));
          } else {
            out.append(F.Text(F.stringx(tick.label),
                F.List(F.num(tick.value * cos), F.num(tick.value * sin)),
                F.List(F.num(-sin), F.num(cos))));
          }
        }
      }
    }
    return out;
  }

  private static boolean isAngle(IExpr bound) {
    return bound instanceof INum || bound.isInfinity() || bound.isNegativeInfinity();
  }

  /**
   * The curves as lists of polylines.
   *
   * @param drawnPoints gets the points <code>{x, y, w}</code> of the curves with their weights, if
   *        a radius has a pole
   * @param breakAtPoles whether a curve is broken where its radius has a pole
   */
  private static IAST polarPlotToListPoints(IExpr functionOrListOfFunctions, final IAST rangeList,
      final IAST ast, GraphicsOptions graphicsOptions, List<double[]> drawnPoints,
      EvalEngine engine, int plotPoints, int maxRecursion, IExpr regionFunction,
      boolean breakAtPoles) {
    if (!rangeList.arg1().isSymbol()) {
      return Errors.printMessage(ast.topHead(), "ivar", F.list(rangeList.arg1()), engine);
    }
    final ISymbol theta = (ISymbol) rangeList.arg1();
    // a quantity valued range is stripped to magnitudes; the variable stays a plain number
    IAST thetaRange = QuantityFunctions.quantityPlotRange(engine.evaluate(rangeList.arg2()),
        engine.evaluate(rangeList.arg3()), GraphicsOptions.optionValue(ast, S.TargetUnits, S.Automatic),
        engine);
    final IExpr tMin = engine.evalN(thetaRange.isPresent() ? thetaRange.arg1() : rangeList.arg2());
    final IExpr tMax = engine.evalN(thetaRange.isPresent() ? thetaRange.arg2() : rangeList.arg3());
    final boolean infinite = tMin.isInfinity() || tMin.isNegativeInfinity() || tMax.isInfinity()
        || tMax.isNegativeInfinity();
    if (!isAngle(tMin) || !isAngle(tMax) || tMin.equals(tMax)) {
      return Errors.printMessage(ast.topHead(), "plld", F.List(theta, rangeList), engine);
    }
    double tMinD = infinite ? InfiniteRange.parameterPosition(tMin.evalfNaN())
        : ((INum) tMin).getRealPart();
    double tMaxD = infinite ? InfiniteRange.parameterPosition(tMax.evalfNaN())
        : ((INum) tMax).getRealPart();
    if (tMaxD < tMinD) {
      double temp = tMinD;
      tMinD = tMaxD;
      tMaxD = temp;
    }

    // a wrapped radius is unwrapped before it is sampled, and its label put back on the finished
    // curve; the same reading of the four wrapper levels as every other plot family
    // r(t) with r(u_?NumericQ) := {1, 2} is two curves, which only its value can say
    final List<IAST> probes = PlotShapeProbe.rangeProbes(new IExpr[] {theta},
        new double[] {tMinD}, new double[] {tMaxD});
    final PlotWrapper.Curves curves = PlotWrapper.curves(functionOrListOfFunctions).splitEach(
        f -> PlotShapeProbe.split(f, probes, PlotShapeProbe.SCALAR, false, engine));
    final IAST list = curves.functions;
    int size = list.size();
    final IASTAppendable listOfLines = F.ListAlloc(size - 1);

    final IExpr targetUnits = GraphicsOptions.optionValue(ast, S.TargetUnits, S.Automatic);
    final RegionFunctionFilter region = RegionFunctionFilter.of(regionFunction, engine);
    final IAST samplePoint = F.List(F.Rule(theta, F.num((tMinD + tMaxD) / 2.0)));
    if (infinite) {
      final List<UnaryNumerical> radii = new ArrayList<>();
      for (IExpr radius : list) {
        radii.add(new UnaryNumerical(QuantityFunctions.quantityPlotFunction(radius, samplePoint,
            targetUnits, engine), theta, Double.NaN, engine));
      }
      plotPoints = plotPoints < 0 ? InfiniteRange.CURVE_POINTS : plotPoints;
      final double[] ends = InfiniteRange.followedEnds(tMinD, tMaxD, plotPoints, angle -> {
        List<double[]> points = new ArrayList<>();
        for (UnaryNumerical radius : radii) {
          double r = radius.applyAsDouble(angle);
          points.add(new double[] {r * Math.cos(angle), r * Math.sin(angle)});
        }
        return points;
      });
      tMinD = ends[0];
      tMaxD = ends[1];
    }
    boolean hasPole = false;
    for (int i = 1; i < size; i++) {
      // a quantity valued radius is plotted by its magnitude
      IExpr function =
          QuantityFunctions.quantityPlotFunction(list.get(i), samplePoint, targetUnits, engine);
      double[][] data = null;
      // Use standard Plot sampler to get theta vs radius
      final UnaryNumerical hun = new UnaryNumerical(function, theta, Double.NaN, engine);
      // The region is tested inside the sampler, so the adaptive sampler - which refines wherever
      // it meets a value that is not a number - resolves the edge of the region. RegionFunction is
      // given the point both ways round: as the cartesian point that is drawn, and as the polar
      // coordinates it was computed from.
      DoubleUnaryOperator sampled = hun;
      if (region != null) {
        sampled = th -> {
          double r = hun.applyAsDouble(th);
          if (!Double.isFinite(r)) {
            return r;
          }
          return region.accepts(r * Math.cos(th), r * Math.sin(th), th, r) ? r : Double.NaN;
        };
      }
      if (infinite) {
        // an infinite range is sampled at the positions of its squeezed angles
        final DoubleUnaryOperator ofAngle = sampled;
        sampled = position -> ofAngle.applyAsDouble(InfiniteRange.parameterAt(position));
      }
      data = org.matheclipse.core.sympy.plotting.Plot.computePlot(sampled, data, tMinD, tMaxD,
          "Linear", plotPoints, maxRecursion, false);

      if (data != null) {
        // one curve is a list of the polylines it is made of, which is how a curve broken by a
        // region or a pole keeps a single colour instead of being read as several curves
        IASTAppendable segments = F.ListAlloc(4);
        IASTAppendable linePoints = F.ListAlloc(data[0].length);
        double[] xData = infinite // Theta
            ? Arrays.stream(data[0]).map(InfiniteRange::parameterAt).toArray()
            : data[0];
        double[] yData = data[1]; // Radius (r)
        // the drawn points of the current polyline as {x, y, theta}, weighted when it ends
        final List<double[]> run = new ArrayList<double[]>();
        final double[] sizes =
            Arrays.stream(yData).map(Math::abs).filter(Double::isFinite).sorted().toArray();
        // the typical size of the radius, against which a value counts as a zero
        final double scale = sizes.length == 0 ? Double.NaN : sizes[sizes.length / 2];

        for (int k = 0; k < xData.length; k++) {
          double th = xData[k];
          double r = yData[k];
          if (!hasPole && (k == 0 || k == xData.length - 1 || !Double.isFinite(r))) {
            // r==1/theta has no change of sign at the end 0 of the range
            hasPole = k > 0
                && ParametricPlot.isPoleAt(function, theta, th, xData[k - 1], scale, engine)
                || k < xData.length - 1
                    && ParametricPlot.isPoleAt(function, theta, th, xData[k + 1], scale, engine);
          }
          final ParametricPlot.SignChange change =
              k > 0 && Double.isFinite(r) && Double.isFinite(yData[k - 1])
                  ? ParametricPlot.signChange(function, theta, xData[k - 1], yData[k - 1], th, r,
                      scale, engine)
                  : ParametricPlot.SignChange.CONTINUOUS;
          if (change != ParametricPlot.SignChange.CONTINUOUS) {
            // a jump leaves the curve bounded, which is shown as a whole
            hasPole |= change == ParametricPlot.SignChange.POLE;
            if (breakAtPoles) {
              // the radius runs off to infinity and comes back from the other side, or it jumps
              if (linePoints.argSize() > 1) {
                segments.append(linePoints);
              }
              ParametricPlot.addWeighted(run, drawnPoints);
              linePoints = F.ListAlloc();
            }
          }
          if (Double.isFinite(r)) {
            double x = r * Math.cos(th);
            double y = r * Math.sin(th);
            linePoints.append(graphicsOptions.point(x, y));
            run.add(new double[] {x, y, data[0][k]});
          } else {
            // the curve is broken where it has no value rather than jumped across, which is what
            // leaves a gap where a RegionFunction ends instead of a chord across it
            if (linePoints.argSize() > 1) {
              segments.append(linePoints);
            }
            ParametricPlot.addWeighted(run, drawnPoints);
            linePoints = F.ListAlloc();
          }
        }
        if (linePoints.argSize() > 1) {
          segments.append(linePoints);
        }
        ParametricPlot.addWeighted(run, drawnPoints);
        if (segments.argSize() > 0) {
          listOfLines.append(curves.decorate(i, segments));
        }
      }
    }
    if (!hasPole) {
      // a bounded curve, like the spiral r==E^(theta/5), is shown as a whole
      drawnPoints.clear();
    }
    return listOfLines;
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
  public void setUp(final ISymbol newSymbol) {
    // // Set default AspectRatio to Automatic to preserve geometric shapes (circles)
    IExpr[] defaults = GraphicsOptions.listPlotDefaultOptionValues(false, true);
    defaults[GraphicsOptions.X_ASPECTRATIO] = S.Automatic;
    GraphicsOptions.OptionSet optionSet = GraphicsOptions.polarExtras(
        new GraphicsOptions.OptionSet().add(GraphicsOptions.listPlotDefaultOptionKeys(), defaults));
    setOptions(newSymbol, optionSet.keys(), optionSet.values());
  }

  @Override
  protected int infiniteRangeOffset() {
    // the variable is also the drawn angle, so the range is squeezed where it is sampled
    return InfiniteRange.UNSUPPORTED;
  }
}
