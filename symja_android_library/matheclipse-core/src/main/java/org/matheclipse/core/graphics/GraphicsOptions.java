package org.matheclipse.core.graphics;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.DoubleUnaryOperator;
import java.util.function.Function;
import java.util.function.IntFunction;
import org.matheclipse.core.builtin.QuantityFunctions;
import org.matheclipse.core.convert.Convert;
import org.matheclipse.core.convert.RGBColor;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.util.OptionArgs;
import org.matheclipse.core.eval.util.OptionTable;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.generic.Functors;
import org.matheclipse.core.graphics.svg.ColorUtil;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTDataset;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.reflection.system.ColorData;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * Options for the 2D Graphics object.
 */
public class GraphicsOptions {

  /**
   * The data a chart should plot.
   *
   * <p>
   * A <code>Dataset</code> becomes its rows, which for the one-column dataset a chart is usually
   * handed - <code>planets[All, "radius"]</code> - is already the bare list of numbers the chart
   * wants. An <code>Association</code> becomes its values, and its keys are collected into
   * <code>labelsOut</code> so that <code>PieChart[&lt;|"a" -&gt; 1, "b" -&gt; 2|&gt;]</code> labels
   * its slices the way the reference does. Anything else is handed back untouched.
   *
   * <p>
   * The charts live in <code>matheclipse-core</code> and cannot see <code>ASTDataset</code>, which
   * is in <code>matheclipse-dataset</code>; they do not need to, because
   * {@link IASTDataset#normalizeDataset(IExpr)} is the contract core owns.
   *
   * @param labelsOut collects the keys of an association, in order; left alone otherwise
   * @return the data to plot
   */
  public static IExpr chartData(IExpr arg, IASTAppendable labelsOut) {
    IExpr data = IASTDataset.normalizeDataset(arg);
    if (data.isAssociation()) {
      IAssociation assoc = (IAssociation) data;
      IASTAppendable values = F.ListAlloc(assoc.argSize());
      for (int i = 1; i < assoc.size(); i++) {
        IAST rule = assoc.getRule(i);
        labelsOut.append(rule.first());
        values.append(rule.second());
      }
      return values;
    }
    return data;
  }

  /**
   * The values of a dataset of values in a <code>Style</code> or <code>Tooltip</code>, each dressed
   * in that wrapper: <code>PieChart(Tooltip({8, 10, 4, 2}, "tip"))</code> shows the tooltip on
   * every sector.
   *
   * @return <code>data</code> itself if it is no such wrapper
   */
  public static IExpr distributeDatasetWrapper(IExpr data) {
    if (PlotWrapper.isWrapper(data)) {
      PlotWrapper wrapper = PlotWrapper.of(data);
      if (wrapper.datum.isList() && !wrapper.legend.isPresent() && !wrapper.hasLabel()
          && !((IAST) wrapper.datum).exists(x -> x.isList())) {
        final IExpr dressed = data;
        return ((IAST) wrapper.datum).map(x -> rewrap(dressed, x), 1);
      }
    }
    return data;
  }

  /** The wrappers of <code>wrapped</code> around <code>value</code> instead of their payload. */
  private static IExpr rewrap(IExpr wrapped, IExpr value) {
    if (PlotWrapper.isWrapper(wrapped) && wrapped.argSize() >= 1) {
      return ((IAST) wrapped).setAtCopy(1, rewrap(wrapped.first(), value));
    }
    return value;
  }

  /**
   * The {@link #chartData(IExpr, IASTAppendable) chartData} of <code>arg</code> with its
   * quantities converted to plain magnitudes in the <code>TargetUnits</code> of
   * <code>originalAST</code>.
   *
   * @param labelsOut collects the keys of an association, in order; left alone otherwise
   * @return the data to plot, or <code>F.NIL</code> if it is not a list
   */
  public static IExpr chartDataMagnitudes(IExpr arg, IAST originalAST, IASTAppendable labelsOut,
      EvalEngine engine) {
    IExpr data = chartData(arg, labelsOut);
    if (!data.isList()) {
      return F.NIL;
    }
    return QuantityFunctions.quantityPlotMagnitudes(data,
        optionValue(originalAST, S.TargetUnits, S.Automatic), engine);
  }

  /**
   * The labels to draw: whatever <code>ChartLabels</code> was given, or the keys an association
   * brought with it. An explicit option wins - the keys are a default, not an override.
   */
  public static IExpr chartLabels(IExpr chartLabels, IASTAppendable keyLabels) {
    if (chartLabels == S.None && keyLabels.argSize() > 0) {
      return keyLabels;
    }
    return chartLabels;
  }


  /**
   * Holder for the lazily created JSON object mapper.
   *
   * <p>
   * This class is initialized during start-up, because the <code>setUp()</code> methods of the plot
   * functions read the default option values from here. Creating the {@link ObjectMapper} eagerly
   * would load about 380 Jackson classes at that point, although JSON is only needed when graphics
   * are really rendered.
   */
  private static final class MapperHolder {
    static final ObjectMapper JSON_OBJECT_MAPPER = new ObjectMapper();
  }

  /**
   * The JSON object mapper used to create the graphics output. The Jackson databind subsystem is
   * initialized on the first call.
   *
   * @return the JSON object mapper for graphics output
   */
  public static ObjectMapper jsonObjectMapper() {
    return MapperHolder.JSON_OBJECT_MAPPER;
  }

  /**
   * Reserved. <code>JSForm -&gt; True</code> once made a plot return its JavaScript; nothing reads
   * the option any more, but the plot option arrays are read by position, so the slot is kept
   * rather than shifting every index after it.
   */
  @Deprecated
  public final static int X_JSFORM = 0;
  public final static int X_FILLING = 1;
  public final static int X_AXES = 2;
  public final static int X_PLOTRANGE = 3;
  public final static int X_$SCALING = 4;
  public final static int X_JOINED = 5;
  public final static int X_PLOTLEGENDS = 6;
  public final static int X_PLOTLABEL = 7;
  public final static int X_AXESLABEL = 8;
  public final static int X_PLOTSTYLE = 9;
  public final static int X_GRIDLINES = 10;
  public final static int X_PLOTLABELS = 11;
  public final static int X_FILLINGSTYLE = 12;
  public final static int X_ASPECTRATIO = 13;
  public final static int X_FRAME = 14;
  public final static int X_DATARANGE = 15;
  public final static int X_CHARTLEGENDS = 16;
  public final static int X_FRAMETICKS = 17;
  public final static int X_BACKGROUND = 18;
  public final static int X_EPILOG = 19;
  /**
   * Index of {@code PlotRangeClipping} in the option arrays. It sits after the block appended for
   * the presentation options, so the earlier indices keep their values.
   */
  public final static int X_PLOTRANGECLIPPING = 30;

  /*
   * Sunset color map control points (RGB) for Density/Contour plots
   * 
   */
  public static final double[][] SUNSET_COLORS = {//
      {0.10, 0.05, 0.30}, // Dark Indigo
      {0.35, 0.10, 0.55}, // Purple
      {0.75, 0.15, 0.45}, // Red-Magenta
      {0.95, 0.55, 0.15}, // Orange
      {0.98, 0.90, 0.60} // Pale Yellow
  };

  /** The positions of the {@link #MATRIX_COLORS} on the MatrixPlot scale. */
  private static final double[] MATRIX_POSITIONS =
      {0.0, 0.166667, 0.333333, 0.499999, 0.5, 0.500001, 0.666667, 0.833333, 1.0};

  /**
   * The MatrixPlot colours, blended linearly in RGB between their {@link #MATRIX_POSITIONS}: blue
   * through light blue for the most negative entries, white for zero in the middle of the scale,
   * pale yellow through orange for the most positive ones.
   */
  private static final double[][] MATRIX_COLORS = {//
      {0.260487, 0.356, 0.891569}, {0.230198, 0.499962, 0.848188}, {0.392401, 0.658762, 0.797589},
      {0.964837, 0.982332, 0.98988}, {1.0, 1.0, 1.0}, {0.95735, 0.957281, 0.896269},
      {0.913252, 0.790646, 0.462837}, {0.860243, 0.558831, 0.00695811}, {1.0, 0.42, 0.0}};

  /**
   * Interpolates colors using the "Sunset" gradient.
   * 
   * @param t value between 0.0 and 1.0
   */

  public static IAST getSunsetColor(double t) {
    return interpolateColor(t, SUNSET_COLORS);
  }

  /** The default MatrixPlot colour of the position <code>t</code> on its scale. */
  public static IAST getMatrixColor(double t) {
    if (!(t > 0.0)) {
      // also NaN
      return rgb(MATRIX_COLORS[0]);
    }
    for (int i = 1; i < MATRIX_POSITIONS.length; i++) {
      if (t <= MATRIX_POSITIONS[i]) {
        double f = (t - MATRIX_POSITIONS[i - 1]) / (MATRIX_POSITIONS[i] - MATRIX_POSITIONS[i - 1]);
        double[] c1 = MATRIX_COLORS[i - 1];
        double[] c2 = MATRIX_COLORS[i];
        return F.RGBColor(c1[0] + (c2[0] - c1[0]) * f, c1[1] + (c2[1] - c1[1]) * f,
            c1[2] + (c2[2] - c1[2]) * f);
      }
    }
    return rgb(MATRIX_COLORS[MATRIX_COLORS.length - 1]);
  }

  private static IAST rgb(double[] c) {
    return F.RGBColor(c[0], c[1], c[2]);
  }

  /**
   * The default for the plots of a scalar field - ContourPlot, DensityPlot and their list forms:
   * dark purple for the lowest values through magenta, coral and orange to pale yellow for the
   * highest. These are evenly spaced colours of the gradient <code>"WL14DefaultDensityGradient"</code>
   * of <code>ColorData</code>.
   */
  private static final double[][] FIELD_COLORS =
      rgbSamples(ColorData.themeGradient("WL14DefaultDensityGradient"), 8);

  /**
   * The red, green and blue channels of the colours which a gradient blends and of
   * <code>steps - 1</code> colours between each two of them.
   *
   * @param colours are <code>LABColor</code>s
   */
  private static double[][] rgbSamples(IAST colours, int steps) {
    final double[][] samples = new double[(colours.argSize() - 1) * steps + 1][];
    for (int i = 0; i < samples.length; i++) {
      final IAST from = (IAST) colours.get(i / steps + 1);
      final IAST to = (IAST) colours.get(Math.min(i / steps + 2, colours.argSize()));
      final double t = (double) (i % steps) / steps;
      samples[i] = ColorUtil.rgbChannels(F.mapRange(0, 3, c -> F.num(
          (1.0 - t) * from.get(c + 1).evalf() + t * to.get(c + 1).evalf())).setAtCopy(0,
              S.LABColor));
    }
    return samples;
  }

  /** The default colour of a scalar field's value <code>t</code>, scaled to 0..1. */
  public static IAST getFieldColor(double t) {
    return interpolateColor(t, FIELD_COLORS);
  }

  /**
   * The colours of the default scalar field gradient, evenly spaced: <code>Blend(colors, t)</code>
   * is {@link #getFieldColor(double)} as an expression.
   */
  public static IAST fieldGradientColors() {
    IASTAppendable colors = F.ListAlloc(FIELD_COLORS.length);
    for (double[] c : FIELD_COLORS) {
      colors.append(F.RGBColor(c[0], c[1], c[2]));
    }
    return colors;
  }

  private static IAST interpolateColor(double t, double[][] map) {
    if (t < 0)
      t = 0;
    if (t > 1)
      t = 1;
    int n = map.length - 1;
    double pos = t * n;
    int idx = (int) pos;
    if (idx >= n) {
      double[] c = map[n];
      return F.RGBColor(c[0], c[1], c[2]);
    }
    double frac = pos - idx;
    double[] c1 = map[idx];
    double[] c2 = map[idx + 1];
    double r = c1[0] + (c2[0] - c1[0]) * frac;
    double g = c1[1] + (c2[1] - c1[1]) * frac;
    double b = c1[2] + (c2[2] - c1[2]) * frac;
    return F.RGBColor(r, g, b);
  }

  public static IAST BLACK = F.RGBColor(F.C0, F.C0, F.C0);

  public static double TINY_POINTSIZE = 0.005;
  public static double SMALL_POINTSIZE = 0.01;
  public static double MEDIUM_POINTSIZE = 0.015;
  public static double LARGE_POINTSIZE = 0.025;

  public static int TINY_FONTSIZE = 4;
  public static int SMALL_FONTSIZE = 8;
  public static int MEDIUM_FONTSIZE = 12;
  public static int LARGE_FONTSIZE = 24;

  /**
   * The point size of a {@code FontSize} value in a {@code Style} of a text primitive: the named
   * sizes {@code Tiny} to {@code Large}, or a number. Anything else keeps {@code current}.
   */
  public static double fontSizeOf(IExpr value, double current) {
    if (value.isBuiltInSymbol()) {
      switch (((IBuiltInSymbol) value).ordinal()) {
        case ID.Tiny:
          return 6.0;
        case ID.Small:
          return 9.0;
        case ID.Medium:
          return 12.0;
        case ID.Large:
          return 18.0;
        case ID.Larger:
          return current * 1.2;
        case ID.Smaller:
          return current / 1.2;
        case ID.Inherited:
          return current;
        default:
          return current;
      }
    }
    return ColorUtil.dbl(value, current);
  }

  /**
   * Whether a label setting asks for no label at all.
   *
   * <p>
   * {@code Automatic} counts: it asks for a label to be chosen, and the only thing that can choose
   * one is the plot that knows its own variables - it resolves the option before the picture is
   * built. Anything still holding {@code Automatic} by the time it reaches a renderer, such as a
   * hand written {@code Graphics} or {@code Graphics3D}, has nothing to derive a name from. Drawing
   * the symbol itself, which is what used to happen, put the word "Automatic" along the axis.
   */
  public static boolean isUnlabelled(IExpr value) {
    return value.isNone() || value.isAutomatic();
  }

  public static double TINY_THICKNESS = 0.005;
  public static double SMALL_THICKNESS = 0.01;
  public static double MEDIUM_THICKNESS = 0.02;
  public static double LARGE_THICKNESS = 0.03;

  /**
   * The colour cycle a plot walks through for successive curves or data sets, as the decimals the
   * colours are written with. They are kept as doubles: widened from a float a component such as
   * 0.24 would read 0.23999999463558197.
   */
  private static final double[][] PLOT_COLOR_VALUES = {{0.24, 0.6, 0.8}, {0.95, 0.627, 0.1425},
      {0.455, 0.7, 0.21}, {0.922526, 0.385626, 0.209179}, {0.578, 0.51, 0.85},
      {0.772079, 0.431554, 0.102387}, {0.0, 0.6, 0.6}, {0.9, 0.36, 0.684}, {0.56, 0.7, 0.0},
      {0.9, 0.54, 0.0}, {0.585, 0.5976, 0.9}, {0.9, 0.45, 0.45},
      {0.7632186717367254, 0.8174402144034898, 0.0},
      {0.8554632469481959, 0.24885384718327969, 0.8334053873948551},
      {0.032972823413648836, 0.7396719749139476, 0.534700104525218}};

  /** The colour cycle of <code>PlotTheme -&gt; "Marketing"</code>. */
  private static final double[][] MARKETING_COLOR_VALUES = {{1.0, 0.4, 0.0},
      {0.655728, 0.8, 0.0}, {0.0, 0.742291, 0.873126}, {1.0, 0.656408, 0.0},
      {0.893126, 0.4, 0.767184}, {0.295048, 0.8, 0.286932}, {0.238758, 0.610466, 1.0},
      {1.0, 0.325204, 0.406504}, {0.0, 0.786874, 0.739379}, {1.0, 0.520437, 0.0},
      {0.7529330319872088, 0.4176501130047967, 1.0}, {0.5572809000084149, 0.8, 0.0},
      {1.0, 0.06811595600706821, 0.0851449450088353},
      {0.0, 0.7226017980018511, 0.9321946059944466},
      {1.0, 0.7154761789941944, 0.0}};

  /** The colour cycle of <code>PlotTheme -&gt; "Business"</code>. */
  private static final double[][] BUSINESS_COLOR_VALUES = {{0.34398, 0.49112, 0.89936},
      {0.97, 0.606, 0.081}, {0.91, 0.318, 0.243}, {0.448, 0.69232, 0.1538},
      {0.62168, 0.2798, 0.6914}, {0.09096, 0.6296, 0.85532}, {0.46056, 0.40064, 0.81392},
      {0.94, 0.462, 0.162}, {0.0, 0.7, 0.7}, {0.827051, 0.418034, 0.0243459},
      {0.5511749434976025, 0.32014794962639853, 0.8720626412559938},
      {0.72694101250947, 0.7196601125010522, 0.0},
      {0.8680706456216862, 0.2563858708756628, 0.30321559063052295},
      {0.2418693812442152, 0.5065044950046278, 0.9902432574930582},
      {0.9573908706237908, 0.5369543531189542, 0.11504464931576472}};

  /** The colour cycle of <code>PlotTheme -&gt; "Web"</code>. */
  private static final double[][] WEB_COLOR_VALUES = {{0.790588, 0.201176, 0.0},
      {0.192157, 0.388235, 0.807843}, {1.0, 0.607843, 0.0}, {0.0, 0.596078, 0.109804},
      {0.567426, 0.32317, 0.729831}, {0.0, 0.588235, 0.705882}, {0.8505, 0.4275, 0.13185},
      {0.499929, 0.285875, 0.775177}, {0.12490296143062507, 0.63, 0.47103259454284074},
      {0.823948950768196, 0.29474475384097976, 0.19291741323314934},
      {0.42126358105951733, 0.33224185136428963, 0.9},
      {0.7239916650994997, 0.6554435183443889, 0.0},
      {0.6746366424582266, 0.252, 0.45055901160272827},
      {0.12582006271512805, 0.5293439498278976, 0.7809840752581536},
      {0.8604677779867332, 0.4773388899336664, 0.10673699943582014}};

  /** The colour cycle of <code>PlotTheme -&gt; "Scientific"</code> and of "Dark". */
  private static final double[][] SCIENTIFIC_COLOR_VALUES = {{0.9, 0.36, 0.054},
      {0.365248, 0.427802, 0.758297}, {0.945109, 0.593901, 0.0}, {0.645957, 0.253192, 0.685109},
      {0.285821, 0.56, 0.450773}, {0.7, 0.336, 0.0}, {0.491486, 0.345109, 0.8},
      {0.71788, 0.568653, 0.0}, {0.70743, 0.224, 0.542415}, {0.287228, 0.490217, 0.664674},
      {0.982289285128704, 0.5771321368979874, 0.011542503255145636},
      {0.5876740325800278, 0.2877284499870081, 0.7500695697462922},
      {0.4262088601796793, 0.5581552810007578, 0.2777996730417023},
      {0.9431487543762861, 0.414555896337833, 0.07140829055870854},
      {0.41497437140121635, 0.393632147507352, 0.7842993779115092}};

  /**
   * The colour cycle a plot walks through for successive curves or data sets.
   */
  public static final RGBColor[] PLOT_COLORS = awtColors(PLOT_COLOR_VALUES);

  private static RGBColor[] awtColors(double[][] values) {
    RGBColor[] colors = new RGBColor[values.length];
    for (int i = 0; i < values.length; i++) {
      colors[i] = new RGBColor((float) values[i][0], (float) values[i][1], (float) values[i][2]);
    }
    return colors;
  }

  /** The palette colour number <code>index</code>, counted round and round. */
  private static IAST paletteColor(double[][] palette, int index) {
    double[] rgb = palette[Math.floorMod(index, palette.length)];
    return F.RGBColor(rgb[0], rgb[1], rgb[2]);
  }

  /**
   * The colour number <code>index</code> of a curve under a <code>PlotTheme</code>.
   *
   * @param theme the name of a theme with a colour cycle of its own
   */
  public static IAST themeColor(String theme, int index) {
    return paletteColor(themePalette(theme), index);
  }

  /**
   * The colour cycle a <code>PlotTheme</code> name stands for.
   *
   * @return <code>null</code> for a theme that keeps the default colours
   */
  private static double[][] themePalette(String name) {
    switch (name) {
      case "Marketing":
        return MARKETING_COLOR_VALUES;
      case "Business":
        return BUSINESS_COLOR_VALUES;
      case "Web":
        return WEB_COLOR_VALUES;
      case "Scientific":
      case "Dark":
        return SCIENTIFIC_COLOR_VALUES;
      default:
        return null;
    }
  }

  /**
   * The colour cycle the chart functions use for successive bars, sectors or boxes. It is a
   * different sequence from {@link #PLOT_COLORS}, starting at amber rather than blue.
   */
  public static final RGBColor[] CHART_COLORS =
      new RGBColor[] {new RGBColor(1.0f, 0.835f, 0.25f), new RGBColor(0.0f, 0.665f, 0.95f),
          new RGBColor(0.375f, 0.75f, 0.0f), new RGBColor(1.0f, 0.37f, 0.1f),
          new RGBColor(0.725f, 0.45f, 1.0f), new RGBColor(0.85f, 0.51f, 0.0f),
          new RGBColor(0.0f, 0.7f, 0.7f), new RGBColor(1.0f, 0.4f, 0.76f),
          new RGBColor(0.64f, 0.8f, 0.0f), new RGBColor(1.0f, 0.61f, 0.0f),
          new RGBColor(0.65f, 0.664f, 1.0f), new RGBColor(1.0f, 0.5f, 0.5f),
          new RGBColor(0.7792381093092542f, 0.8593242721122579f, 0.14568974765050105f),
          new RGBColor(0.8795508847078471f, 0.35632892385929255f, 0.8609048228736547f),
          new RGBColor(0.15342460575502262f, 0.7830599790949564f, 0.6021943875429379f)};

  /** Stroke width of a plotted curve, in printer's points. */
  public static final double PLOT_THICKNESS = 2.0;

  /** Stroke width of a chart element's edge, in printer's points. */
  public static final double CHART_THICKNESS = 1.5;

  // ---------------------------------------------------------------------------------------------
  // Per family option sets
  //
  // Every 2D plot accepts the same base block, whose first entries are read positionally through
  // the X_* constants above, and then whatever its own family adds. Keeping the names and their
  // default values in one structure means the two can never fall out of step: a plot that
  // registers a shorter list than its evaluator reads used to index past the end of the value
  // array and take the whole plot down with it.
  // ---------------------------------------------------------------------------------------------

  /**
   * An ordered set of option names with their default values. Adding a name that is already present
   * keeps the first default, so a family may safely repeat one from the base block.
   */
  public static final class OptionSet {
    private final java.util.LinkedHashMap<IBuiltInSymbol, IExpr> entries =
        new java.util.LinkedHashMap<>();

    public OptionSet add(IBuiltInSymbol[] keys, IExpr[] values) {
      int count = Math.min(keys.length, values.length);
      for (int i = 0; i < count; i++) {
        entries.putIfAbsent(keys[i], values[i]);
      }
      return this;
    }

    /** Add names that all share one default value. */
    public OptionSet add(IExpr defaultValue, IBuiltInSymbol... keys) {
      for (IBuiltInSymbol key : keys) {
        entries.putIfAbsent(key, defaultValue);
      }
      return this;
    }

    /** Replace the default of an option that is already present. */
    public OptionSet override(IBuiltInSymbol key, IExpr value) {
      if (entries.containsKey(key)) {
        entries.put(key, value);
      }
      return this;
    }

    public IBuiltInSymbol[] keys() {
      return entries.keySet().toArray(new IBuiltInSymbol[0]);
    }

    public IExpr[] values() {
      return entries.values().toArray(new IExpr[0]);
    }
  }

  /** The option block every 2D plot starts with, in the order the X_* constants index it. */
  public static OptionSet base2D(boolean jsForm, boolean joined) {
    return new OptionSet().add(listPlotDefaultOptionKeys(),
        listPlotDefaultOptionValues(jsForm, joined));
  }

  /** Options of the plots that sample a function over a range. */
  public static OptionSet functionPlotExtras(OptionSet set) {
    return set
        .add(S.Automatic, S.PlotPoints, S.MaxRecursion, S.WorkingPrecision, S.PlotTheme,
            S.LabelStyle, S.ColorFunction, S.ColorFunctionScaling, S.ScalingFunctions,
            S.PerformanceGoal, S.ClippingStyle, S.RegionFunction, S.ExclusionsStyle,
            S.EvaluationMonitor, S.MeshFunctions, S.MeshShading, S.MeshStyle, S.Evaluated,
            S.PlotLayout)
        .add(S.None, S.Mesh, S.Exclusions, S.PlotMarkers).add(S.Automatic, PASS_THROUGH_OPTIONS);
  }

  /** Options of the plots that take explicit data. */
  public static OptionSet listPlotExtras(OptionSet set) {
    return set
        .add(S.Automatic, S.InterpolationOrder, S.PlotTheme, S.LabelStyle, S.ColorFunction,
            S.ColorFunctionScaling, S.ScalingFunctions, S.ClippingStyle, S.LabelingFunction,
            S.LabelingSize, S.MeshStyle, S.PerformanceGoal, S.TargetUnits)
        .add(F.stringx("Overlaid"), S.PlotLayout)
        // None, not Automatic: Automatic is the standard sequence of markers, a setting of its own
        .add(S.None, S.Mesh, S.PlotMarkers).add(S.Automatic, PASS_THROUGH_OPTIONS);
  }

  /** Options of the bar, pie, histogram and box whisker charts. */
  public static OptionSet chartExtras(OptionSet set) {
    return set
        .add(S.Automatic, S.ChartStyle, S.ChartBaseStyle, S.ChartElementFunction, S.ChartElements,
            S.ChartLayout, S.BarOrigin, S.BarSpacing, S.SectorOrigin, S.SectorSpacing,
            S.LabelingFunction, S.LabelingSize, S.PlotTheme, S.LabelStyle, S.PerformanceGoal,
            S.TargetUnits, S.ColorFunction)
        .add(S.True, S.ColorFunctionScaling).add(S.None, S.ChartLabels)
        .add(S.Automatic, PASS_THROUGH_OPTIONS);
  }

  /** Options of the contour plots. */
  public static OptionSet contourExtras(OptionSet set) {
    return set.add(S.Automatic, PASS_THROUGH_OPTIONS)
        .add(S.Automatic, S.Contours, S.ContourStyle, S.ContourLabels, S.ColorFunction,
            S.PlotPoints, S.MaxRecursion, S.RegionFunction, S.BoundaryStyle, S.MeshStyle,
            S.PlotTheme, S.LabelStyle, S.MaxPlotPoints, S.PerformanceGoal)
        .add(S.True, S.ContourShading, S.ContourLines, S.ColorFunctionScaling).add(S.None, S.Mesh);
  }

  /** Options of the density plots. */
  public static OptionSet densityExtras(OptionSet set) {
    return set
        .add(S.Automatic, S.ColorFunction, S.PlotPoints, S.MaxRecursion, S.RegionFunction,
            S.BoundaryStyle, S.MeshStyle, S.PlotTheme, S.LabelStyle, S.PerformanceGoal)
        .add(S.True, S.ColorFunctionScaling).add(S.None, S.Mesh);
  }

  /**
   * The list plot options with a frame, no axes and aspect ratio 1, plus the
   * {@link #densityExtras(OptionSet)} of <code>DensityPlot</code> and <code>ListDensityPlot</code>.
   */
  public static OptionSet densityPlotOptions() {
    IExpr[] defaults = listPlotDefaultOptionValues(false, true);
    defaults[X_FRAME] = S.True;
    defaults[X_AXES] = S.False;
    defaults[X_ASPECTRATIO] = F.C1;
    return densityExtras(new OptionSet().add(listPlotDefaultOptionKeys(), defaults));
  }

  /** Options of the plots that paint a grid of cells. */
  public static OptionSet rasterExtras(OptionSet set) {
    return set.add(S.Automatic, S.ColorFunction, S.ColorRules, S.MaxPlotPoints, S.MeshStyle,
        S.PlotTheme, S.LabelStyle).add(S.True, S.ColorFunctionScaling).add(S.None, S.Mesh)
        .add(S.False, S.DataReversed);
  }

  /**
   * The rectangle <code>{x0, y0, x1, y1}</code> an array of <code>rows x cols</code> cells is
   * drawn in. <code>DataRange -> {{xmin, xmax}, {ymin, ymax}}</code> gives the positions of the
   * centres of the outer cells, so the rectangle is half a cell wider on every side; without it
   * every cell is a unit square.
   */
  public static double[] rasterExtent(IExpr dataRange, int rows, int cols) {
    if (dataRange.isList2() && dataRange.first().isList2() && dataRange.second().isList2()) {
      double xMin = dataRange.first().first().evalfNaN();
      double xMax = dataRange.first().second().evalfNaN();
      double yMin = dataRange.second().first().evalfNaN();
      double yMax = dataRange.second().second().evalfNaN();
      if (Double.isFinite(xMin) && Double.isFinite(xMax) && Double.isFinite(yMin)
          && Double.isFinite(yMax)) {
        double halfX = cols > 1 ? (xMax - xMin) / (cols - 1) / 2.0 : 0.0;
        double halfY = rows > 1 ? (yMax - yMin) / (rows - 1) / 2.0 : 0.0;
        return new double[] {xMin - halfX, yMin - halfY, xMax + halfX, yMax + halfY};
      }
    }
    return new double[] {0, 0, cols, rows};
  }

  /** <code>DataReversed -> True</code>: the first row of the array is drawn at the bottom. */
  public static void reverseRows(IExpr[][] cells) {
    for (int i = 0, j = cells.length - 1; i < j; i++, j--) {
      IExpr[] row = cells[i];
      cells[i] = cells[j];
      cells[j] = row;
    }
  }

  /** Options of the polar plots. */
  public static OptionSet polarExtras(OptionSet set) {
    return set
        .add(S.Automatic, S.PolarAxes, S.PolarGridLines, S.PolarTicks, S.PlotPoints, S.MaxRecursion,
            S.MeshStyle, S.PlotTheme, S.LabelStyle, S.RegionFunction, S.ColorFunction,
            S.PolarAxesOrigin)
        .add(S.True, S.ColorFunctionScaling).add(S.None, S.Mesh, S.PlotMarkers);
  }

  /** Options of {@code WordCloud}. */
  public static OptionSet wordCloudExtras(OptionSet set) {
    return set
        .add(S.Automatic, S.WordOrientation, S.WordSpacings, S.WordSelectionFunction,
            S.ColorFunction, S.ScalingFunctions, S.PlotTheme, S.LabelStyle)
        .add(S.True, S.ColorFunctionScaling);
  }

  /**
   * The value an option was given in the call itself.
   *
   * <p>
   * The {@code options} array handed to an evaluator holds resolved option <em>values</em>,
   * positionally, not the rules the user wrote. Scanning that array for {@code Rule} expressions
   * therefore never matches anything, which is how several chart options came to be accepted and
   * then silently ignored. Reading them back off the original expression avoids depending on the
   * position an option happens to occupy.
   *
   * @param originalAST the unevaluated call
   * @param name the option name to look for
   * @param defaultValue returned when the call does not mention the option
   */
  public static IExpr optionValue(IAST originalAST, ISymbol name, IExpr defaultValue) {
    if (originalAST == null) {
      return defaultValue;
    }
    for (int i = 1; i < originalAST.size(); i++) {
      IExpr arg = originalAST.get(i);
      if (arg.isRuleAST() && OptionTable.isName(name, arg.first())) {
        return ((IAST) arg).second();
      }
      if (arg.isList()) {
        // options may arrive wrapped in a list
        IExpr nested = optionValue((IAST) arg, name, null);
        if (nested != null) {
          return nested;
        }
      }
    }
    return defaultValue;
  }

  /**
   * The pair <code>{min, max}</code> with both ends as machine numbers if both are numeric, else
   * the pair as it is: an <code>All</code> or <code>Automatic</code> end stays open.
   */
  public static IExpr numericRangePair(IExpr pair) {
    if (Double.isFinite(pair.first().evalfNaN()) && Double.isFinite(pair.second().evalfNaN())) {
      return F.list(F.num(pair.first().evalf()), F.num(pair.second().evalf()));
    }
    return pair;
  }

  /**
   * Whether a two dimensional <code>PlotRange -&gt; {a, b}</code> is the range of the vertical
   * axis alone: neither entry is a list and at least one is a number. The other entry may be
   * <code>All</code>, <code>Automatic</code> or <code>Full</code>, which leaves that end of the
   * range to the content. A pair of two such names is <code>{xspec, yspec}</code>.
   */
  public static boolean isVerticalRangePair(IExpr plotRange) {
    if (!plotRange.isList2() || plotRange.first().isList() || plotRange.second().isList()) {
      return false;
    }
    return Double.isFinite(plotRange.first().evalfNaN())
        || Double.isFinite(plotRange.second().evalfNaN());
  }

  /**
   * A {@code Raster} covering the rectangle from {@code (x0, y0)} to {@code (x1, y1)}, painted from
   * a grid of colours given with the top row first.
   *
   * <p>
   * A grid of cells is one raster rather than one rectangle each. That is what the reference
   * rendering produces, and it keeps the output small: a 100x100 matrix is a single primitive
   * instead of ten thousand, which also stays well clear of the element limit the SVG rasterizer
   * imposes. {@code Raster} counts its first row from the bottom, so the rows are reversed here.
   *
   * @param rowsTopFirst colours per row, starting with the row drawn at the top; a {@code null}
   *        cell is left transparent
   */
  public static IAST rasterTopFirst(IExpr[][] rowsTopFirst, double x0, double y0, double x1,
      double y1) {
    IASTAppendable data = F.ListAlloc(rowsTopFirst.length);
    for (int r = rowsTopFirst.length - 1; r >= 0; r--) {
      IExpr[] row = rowsTopFirst[r];
      IASTAppendable rowList = F.ListAlloc(row.length);
      for (IExpr cell : row) {
        rowList.append(rasterPixel(cell));
      }
      data.append(rowList);
    }
    return F.binaryAST2(S.Raster, data,
        F.List(F.List(F.num(x0), F.num(y0)), F.List(F.num(x1), F.num(y1))));
  }

  /**
   * The same raster, marked as samples of a continuous field rather than as values of its own.
   *
   * <p>
   * The cells of a domain colouring are the grid the function happened to be evaluated on, not
   * data; drawn crisply, the grid is what the reader sees. {@code InterpolationOrder -> 1} tells
   * the renderer to smooth between the samples instead; it travels as
   * {@code Method -> {"InterpolationOrder" -> 1}}.
   */
  public static IAST smoothRasterTopFirst(IExpr[][] rowsTopFirst, double x0, double y0, double x1,
      double y1) {
    IAST raster = rasterTopFirst(rowsTopFirst, x0, y0, x1, y1);
    // under Method, where a front end ignores what it does not know: InterpolationOrder is no
    // option of Raster, and the WLJS notebook reported the symbol as undefined
    return F.ternaryAST3(S.Raster, raster.arg1(), raster.arg2(),
        F.Rule(S.Method, F.list(F.Rule(F.stringx("InterpolationOrder"), F.C1))));
  }

  /**
   * The {@code FrameTicks} of a matrix drawn as cells over {@code [0, cols] x [0, rows]} with row 1
   * at the top: each tick sits at the centre of its cell and is labelled with the integer index.
   * All four edges are labelled, rows on the left and right, columns on the bottom and top.
   *
   * <p>
   * The reference rendering labels every index up to 10, e.g. {@code MatrixPlot(PauliMatrix(3))}
   * has the row ticks {@code {{1.5, 1}, {0.5, 2}}} and the column ticks
   * {@code {{0.5, 1}, {1.5, 2}}}.
   */
  public static IAST matrixIndexFrameTicks(int rows, int cols) {
    IASTAppendable rowTicks = F.ListAlloc();
    for (int i : matrixIndexTicks(rows)) {
      rowTicks.append(F.List(F.num(rows - i + 0.5), F.ZZ(i)));
    }
    IASTAppendable colTicks = F.ListAlloc();
    for (int j : matrixIndexTicks(cols)) {
      colTicks.append(F.List(F.num(j - 0.5), F.ZZ(j)));
    }
    // FrameTicks -> {{left, right}, {bottom, top}}
    return F.List(F.List(rowTicks, rowTicks), F.List(colTicks, colTicks));
  }

  /**
   * Explicit <code>FrameTicks -> {{left, right}, {bottom, top}}</code> of a matrix, whose positions
   * are row and column indices, moved to the centres of their cells: row <code>i</code> to
   * <code>rows - i + 1/2</code> (<code>i - 1/2</code> with the rows reversed), column
   * <code>j</code> to <code>j - 1/2</code>. The labels stay as they were given, and a bare
   * position is labelled with itself. An edge which is not a list of ticks is kept.
   *
   * @return {@link F#NIL} if the value does not name the four edges this way
   */
  private static IExpr matrixExplicitFrameTicks(IExpr spec, int rows, boolean reversed) {
    if (!spec.isList2() || !spec.first().isList2() || !spec.second().isList2()) {
      return F.NIL;
    }
    IAST vertical = (IAST) spec.first();
    IAST horizontal = (IAST) spec.second();
    return F.list(
        F.list(matrixTickEdge(vertical.arg1(), rows, reversed),
            matrixTickEdge(vertical.arg2(), rows, reversed)),
        F.list(matrixTickEdge(horizontal.arg1(), 0, false),
            matrixTickEdge(horizontal.arg2(), 0, false)));
  }

  /**
   * One edge of {@link #matrixExplicitFrameTicks}.
   *
   * @param rows the number of rows for a vertical edge, 0 for a horizontal one
   */
  private static IExpr matrixTickEdge(IExpr edge, int rows, boolean reversed) {
    if (!edge.isList()) {
      return edge;
    }
    return ((IAST) edge).map(tick -> {
      IExpr index = tick.isList() && tick.argSize() >= 1 ? tick.first() : tick;
      double i = index.evalfNaN();
      if (!Double.isFinite(i)) {
        return tick;
      }
      IExpr position = F.num(rows == 0 || reversed ? i - 0.5 : rows - i + 0.5);
      if (!tick.isList()) {
        return F.list(position, tick);
      }
      return ((IAST) tick).setAtCopy(1, position);
    });
  }

  /**
   * The indices of <code>1..n</code> that get a tick: all of them up to 10, beyond that 1 and the
   * multiples of a round step (1, 2 or 5 times a power of ten) that leaves at most six more.
   */
  private static int[] matrixIndexTicks(int n) {
    if (n <= 0) {
      return new int[0];
    }
    int step = 1;
    if (n > 10) {
      for (int magnitude = 1;; magnitude *= 10) {
        if (n / magnitude <= 6) {
          step = magnitude;
          break;
        }
        if (n / (2 * magnitude) <= 6) {
          step = 2 * magnitude;
          break;
        }
        if (n / (5 * magnitude) <= 6) {
          step = 5 * magnitude;
          break;
        }
      }
    }
    java.util.List<Integer> ticks = new java.util.ArrayList<>();
    ticks.add(1);
    for (int i = step; i <= n; i += step) {
      if (i > 1) {
        ticks.add(i);
      }
    }
    return ticks.stream().mapToInt(Integer::intValue).toArray();
  }

  /** Fully transparent, used for cells a raster has no value for. */
  private static final IAST TRANSPARENT_CELL = F.List(F.CD0, F.CD0, F.CD0, F.CD0);

  /**
   * One cell of a raster: <code>{r, g, b}</code>, or <code>{r, g, b, a}</code> when it is not
   * opaque.
   *
   * <p>
   * A colour object such as <code>RGBColor[...]</code> is not raster data: a front end reads the
   * cells of a <code>Raster</code> as numbers, and the WLJS notebook could not draw a
   * <code>ComplexPlot</code>, <code>DensityPlot</code>, <code>MatrixPlot</code> or
   * <code>ArrayPlot</code> whose cells were ten thousand of them. A cell which is not a colour - a
   * grey level - is left as it is.
   */
  public static IExpr rasterPixel(IExpr cell) {
    if (cell == null) {
      return TRANSPARENT_CELL;
    }
    if (cell.isList()) {
      return cell;
    }
    if ((cell.isAST(S.GrayLevel, 2) || cell.isAST(S.GrayLevel, 3)) && cell.first().isReal()) {
      // a grey level is a colour too: ArrayPlot's cells were GrayLevel objects, which a front end
      // cannot draw as raster data
      IExpr g = F.num(cell.first().evalf());
      if (cell.argSize() == 2 && cell.second().isReal()) {
        return F.List(g, g, g, F.num(cell.second().evalf()));
      }
      return F.List(g, g, g);
    }
    RGBColor color = Convert.toAWTColor(cell);
    if (color == null) {
      return cell;
    }
    float[] rgb = color.getRGBColorComponents(null);
    int alpha = color.getAlpha();
    return alpha < 255 ? F.List(F.num(rgb[0]), F.num(rgb[1]), F.num(rgb[2]), F.num(alpha / 255.0))
        : F.List(F.num(rgb[0]), F.num(rgb[1]), F.num(rgb[2]));
  }

  /**
   * The outline of a sampled rectangle: its rim, and the rim of every hole in it.
   *
   * <p>
   * This is what {@code BoundaryStyle} draws for the plots that sample a grid. The side of a cell
   * is on the outline when the cell is drawn and the one on the other side of it is not - because
   * it lies beyond the border of the sampled rectangle, or because one of its corners has no value.
   * A cell the edge of a region runs through is drawn up to the line that cuts it, so the outline
   * runs along that line. It is the two dimensional twin of the outline {@code Plot3DTools} draws.
   *
   * @param defined which grid nodes carry a value, indexed {@code [x][y]}
   * @param cellClip the line the edge of a region follows through each cell, as
   *        {@link RegionClip#cellBoundary} returns it, {@code null} for a cell which isn't cut;
   *        {@code null} when there is no region
   * @param x0 the x coordinate of node {@code 0}
   * @param y0 the y coordinate of node {@code 0}
   * @param stepX the x distance between neighbouring nodes
   * @param stepY the y distance between neighbouring nodes
   */
  public static IASTAppendable gridBoundary(boolean[][] defined, double[][][][] cellClip, double x0,
      double y0, double stepX, double stepY) {
    int nx = defined.length;
    int ny = nx > 0 ? defined[0].length : 0;
    IASTAppendable lines = F.ListAlloc(Math.max(4, nx + ny));
    for (int i = 0; i + 1 < nx; i++) {
      for (int j = 0; j + 1 < ny; j++) {
        if (!cellDrawn(defined, cellClip, i, j)) {
          continue;
        }
        final double[][] corners = {{x0 + i * stepX, y0 + j * stepY},
            {x0 + (i + 1) * stepX, y0 + j * stepY}, {x0 + (i + 1) * stepX, y0 + (j + 1) * stepY},
            {x0 + i * stepX, y0 + (j + 1) * stepY}};
        final boolean[] inside =
            {defined[i][j], defined[i + 1][j], defined[i + 1][j + 1], defined[i][j + 1]};
        // the cells beside the four sides, in the order the corners are walked
        final boolean[] open = {!cellDrawn(defined, cellClip, i, j - 1),
            !cellDrawn(defined, cellClip, i + 1, j), !cellDrawn(defined, cellClip, i, j + 1),
            !cellDrawn(defined, cellClip, i - 1, j)};
        int crossings = 0;
        for (int k = 0; k < 4; k++) {
          final int next = (k + 1) % 4;
          if (inside[k] && inside[next]) {
            if (open[k]) {
              lines.append(lineSegment(corners[k], corners[next]));
            }
          } else if (inside[k] != inside[next]) {
            // the crossings are found in this same order
            final double[] crossing = cellClip[i][j][crossings++];
            if (open[k]) {
              lines.append(lineSegment(corners[inside[k] ? k : next], crossing));
            }
          }
        }
        if (crossings > 0) {
          lines.append(lineSegment(cellClip[i][j][0], cellClip[i][j][1]));
        }
      }
    }
    return lines;
  }

  /** Whether the cell whose lower corner is {@code (i, j)} exists and is drawn, whole or cut. */
  private static boolean cellDrawn(boolean[][] defined, double[][][][] cellClip, int i, int j) {
    if (i < 0 || j < 0 || i + 1 >= defined.length || j + 1 >= defined[0].length) {
      return false;
    }
    return defined[i][j] && defined[i + 1][j] && defined[i][j + 1] && defined[i + 1][j + 1]
        || cellClip != null && cellClip[i][j] != null;
  }

  private static IExpr lineSegment(double[] from, double[] to) {
    return F.Line(F.List(F.List(F.num(from[0]), F.num(from[1])), //
        F.List(F.num(to[0]), F.num(to[1]))));
  }

  /**
   * A <code>RGBColor</code>, <code>Hue</code>, <code>GrayLevel</code> or <code>CMYKColor</code>
   * expression or one of the basic named colours; unlike {@link #isColorExpr(IExpr)} no
   * <code>Opacity</code> or <code>Directive</code>.
   */
  public static boolean isBasicColor(IExpr e) {
    if (e.isAST()) {
      IExpr head = e.head();
      return head == S.RGBColor || head == S.Hue || head == S.GrayLevel || head == S.CMYKColor;
    }
    return e.isSymbol() && (e == S.Red || e == S.Green || e == S.Blue || e == S.Black
        || e == S.White || e == S.Gray || e == S.Yellow || e == S.Cyan || e == S.Magenta
        || e == S.Orange || e == S.Pink || e == S.Purple || e == S.Brown);
  }

  /** Anything a 2D primitive list may carry as a colour directive. */
  public static boolean isColorExpr(IExpr expr) {
    if (expr == null || !expr.isPresent()) {
      return false;
    }
    if (expr.isBuiltInSymbol()) {
      // a named colour stays a symbol in Symja, and it is the commonest thing for a
      // ColorFunction to answer with: If(#2 > 0, Red, Blue)
      return ColorUtil.named((IBuiltInSymbol) expr) != null;
    }
    if (ColorUtil.parseDirective(expr) != null) {
      return true;
    }
    if (expr.isAST(S.Opacity, 2)) {
      // Opacity(o) on its own fades whatever colour is already in force rather than naming one
      return true;
    }
    return expr.isAST(S.Directive) && isDirectiveList((IAST) expr);
  }

  /**
   * Whether a style only sets properties other than the colour - an opacity, a thickness, a
   * dashing, ... - so that the default colour stays in force beside it.
   */
  public static boolean isColorlessStyle(IExpr style) {
    if (style.isList() || style.isAST(S.Directive)) {
      return style.argSize() > 0 && ((IAST) style).forAll(GraphicsOptions::isColorlessStyle);
    }
    if (style.isBuiltInSymbol()) {
      return style == S.Dashed || style == S.Dotted || style == S.DotDashed || style == S.Thick
          || style == S.Thin;
    }
    return style.isAST(S.Opacity, 2) || style.isAST(S.Thickness) || style.isAST(S.AbsoluteThickness)
        || style.isAST(S.Dashing) || style.isAST(S.AbsoluteDashing) || style.isAST(S.PointSize)
        || style.isAST(S.AbsolutePointSize) || style.isAST(S.EdgeForm)
        || style.isAST(S.Specularity);
  }

  /** Whether <code>primitive</code> is no graphic but a style for the ones after it. */
  static boolean isDirective(IExpr primitive) {
    return !primitive.isList() && (primitive.isAST(S.Directive) || isColorExpr(primitive)
        || isColorlessStyle(primitive));
  }

  /** Whether every part of a {@code Directive} is something a renderer can act on. */
  private static boolean isDirectiveList(IAST directive) {
    if (directive.argSize() == 1 && directive.arg1().isList()) {
      directive = (IAST) directive.arg1();
    }
    for (int i = 1; i <= directive.argSize(); i++) {
      IExpr part = directive.get(i);
      if (isColorExpr(part) || part.isAST(S.Thickness) || part.isAST(S.PointSize)
          || part.isAST(S.Dashing) || part.isAST(S.AbsoluteThickness)) {
        continue;
      }
      return false;
    }
    return directive.argSize() > 0;
  }

  /**
   * The same colour reduced to a single {@code RGBColor}, for somewhere that can hold nothing else.
   *
   * <p>
   * A raster cell and a {@code VertexColors} entry are one colour each, so a directive that a curve
   * could carry whole - a thickness beside a colour, an opacity in front of one - has to be folded
   * down. A bare {@code Opacity} names no colour of its own, so it fades {@code under}, which is
   * whatever the plot would have drawn there anyway.
   *
   * @param under the colour a bare {@code Opacity} applies to, or {@link F#NIL}
   * @return an {@code RGBColor}, or {@link F#NIL} when nothing renderable is in there
   */
  public static IExpr toColorExpr(IExpr expr, IExpr under) {
    if (expr == null || !expr.isPresent()) {
      return F.NIL;
    }
    if (expr.isAST(S.Opacity, 2)) {
      java.awt.Color base = under.isPresent() ? ColorUtil.parseDirective(under) : null;
      if (base == null) {
        base = java.awt.Color.BLACK;
      }
      return rgbExpr(ColorUtil.withAlpha(base, ColorUtil.dbl(((IAST) expr).arg1(), 1.0)));
    }
    java.awt.Color color = ColorUtil.parseDirective(expr);
    return color == null ? F.NIL : rgbExpr(color);
  }

  private static IExpr rgbExpr(java.awt.Color c) {
    return F.RGBColor(F.num(c.getRed() / 255.0), F.num(c.getGreen() / 255.0),
        F.num(c.getBlue() / 255.0), F.num(c.getAlpha() / 255.0));
  }

  /**
   * A {@code ColorRules} option compiled once, ready to be asked for the colour of each cell.
   *
   * <p>
   * The rules are applied with the semantics of {@code Replace}: each cell value is matched against
   * the whole left hand side, patterns and all, and the first rule in the order written wins. So
   * <code>ColorRules -&gt; {_?Positive -&gt; Red}</code> paints every positive cell, and
   * <code>{x_ :&gt; GrayLevel[x]}</code> computes a colour from the value. Matching is structural,
   * not numeric: <code>1 -&gt; Red</code> names the integer 1 and not a cell holding
   * <code>1.0</code>, exactly as <code>1.0 /. 1 -&gt; Red</code> leaves the real alone.
   *
   * <p>
   * The matchers are built once for the whole array because a plot asks for one colour per cell.
   * One functor per rule rather than one for the rule list:
   * {@link Functors#rules(IExpr, EvalEngine)} given a list consults its equality map ahead of its
   * matchers, which would let a literal rule shadow a pattern rule written before it, and
   * {@code Replace} itself compiles them one by one.
   */
  public static final class ColorRuleTable {

    private final Function<IExpr, IExpr>[] matchers;
    /**
     * The colour of a rule that needs no substitution, so it is resolved once rather than per cell.
     */
    private final IExpr[] constantColors;
    private final EvalEngine engine;
    private final java.util.Map<IExpr, IExpr> resolved = new java.util.HashMap<>();

    @SuppressWarnings("unchecked")
    private ColorRuleTable(IAST rules, EvalEngine engine) {
      this.engine = engine;
      this.matchers = new Function[rules.argSize()];
      this.constantColors = new IExpr[rules.argSize()];
      for (int i = 1; i < rules.size(); i++) {
        IExpr rule = rules.get(i);
        if (!rule.isRuleAST()) {
          continue;
        }
        matchers[i - 1] = Functors.rules((IAST) rule, engine);
        if (rule.isRule() && rule.first().isFreeOfPatterns()) {
          IExpr color = ((IAST) rule).second();
          constantColors[i - 1] = isColorExpr(color) ? color : F.NIL;
        }
      }
    }

    /**
     * The colour this value is named by, or {@code null} for no rule - in which case the caller
     * paints the cell with whichever colour scale is in force. A rule whose right hand side is not
     * something a renderer can draw counts as no rule.
     */
    public IExpr color(IExpr value) {
      if (value == null || !value.isPresent()) {
        // a cell a ragged row never set is not a value, and a bare pattern must not paint it
        return null;
      }
      IExpr cached = resolved.get(value);
      if (cached != null) {
        return cached.isPresent() ? cached : null;
      }
      IExpr color = match(value);
      resolved.put(value, color == null ? F.NIL : color);
      return color;
    }

    private IExpr match(IExpr value) {
      for (int i = 0; i < matchers.length; i++) {
        if (matchers[i] == null) {
          continue;
        }
        IExpr replaced = matchers[i].apply(value);
        if (!replaced.isPresent()) {
          continue;
        }
        IExpr constant = constantColors[i];
        if (constant != null) {
          return constant.isPresent() ? constant : null;
        }
        if (isColorExpr(replaced)) {
          // a colour the rule named outright stays as written, so that a pattern rule and a
          // literal one both leave Red as Red rather than one of them as RGBColor[1, 0, 0]
          return replaced;
        }
        // the functor substitutes but does not evaluate, so GrayLevel[x] with x bound to 0.25 is
        // still an unevaluated head until this runs
        IExpr color = engine.evaluate(replaced);
        return isColorExpr(color) ? color : null;
      }
      return null;
    }
  }

  /**
   * Compile a {@code ColorRules} option, which maps particular data values to particular colours.
   *
   * @param spec a list of {@code value -> colour} rules, or anything else for no mapping
   * @return a table to ask for each cell's colour, or {@code null} when there is no mapping
   */
  public static ColorRuleTable colorRules(IExpr spec, EvalEngine engine) {
    if (spec == null || !spec.isList() || ((IAST) spec).argSize() == 0) {
      return null;
    }
    return new ColorRuleTable((IAST) spec, engine);
  }

  /**
   * The colour a {@code ColorRules} option gives one value, for a caller with a single value to
   * resolve. A plot compiles the rules once with {@link #colorRules(IExpr, EvalEngine)} instead.
   */
  public static IExpr colorRule(IExpr spec, IExpr value, EvalEngine engine) {
    ColorRuleTable table = colorRules(spec, engine);
    return table == null ? null : table.color(value);
  }

  protected static void addPadding(double[] boundingbox) {
    double xPadding = (boundingbox[1] - boundingbox[0]) / 20.0;
    double yPadding = (boundingbox[3] - boundingbox[2]) / 20.0;
    if (F.isZero(xPadding))
      xPadding = 0.05;
    if (F.isZero(yPadding))
      yPadding = 0.05;
    boundingbox[0] -= xPadding;
    boundingbox[1] += xPadding;
    boundingbox[2] -= yPadding;
    boundingbox[3] += yPadding;
  }

  public static DoubleUnaryOperator getScalingFunction(String scale) {
    if (scale == null)
      return x -> x;
    if (scale.equalsIgnoreCase("Log10"))
      return Math::log10;
    if (scale.equalsIgnoreCase("Log"))
      return Math::log;
    return x -> x;
  }

  /**
   * The inverse of {@link #getScalingFunction(String)}, for reading a data coordinate back out of a
   * scaled one.
   */
  public static DoubleUnaryOperator getInverseScalingFunction(String scale) {
    if (scale == null)
      return x -> x;
    if (scale.equalsIgnoreCase("Log10"))
      return x -> Math.pow(10.0, x);
    if (scale.equalsIgnoreCase("Log"))
      return Math::exp;
    return x -> x;
  }

  public static Function<IExpr, IExpr> getScaling(ArrayNode array, IExpr scale) {
    if (scale.isString()) {
      String scaleStr = scale.toString();
      String lower = scaleStr.toLowerCase(Locale.US);
      if (scaleStr.equals("Log")) {
        array.add(lower);
        return x -> F.Log(x);
      }
      if (scaleStr.equals("Log2")) {
        array.add(lower);
        return x -> F.Log(x, F.C2);
      }
      if (scaleStr.equals("Log10")) {
        array.add(lower);
        return x -> F.Log(x, F.C10);
      }
    }
    array.add("none");
    return x -> x;
  }

  public static Function<IExpr, IExpr> getScaling(IExpr scale) {
    if (scale.isString()) {
      String scaleStr = scale.toString();
      if (scaleStr.equals("Log"))
        return x -> F.Log(x);
      if (scaleStr.equals("Log2"))
        return x -> F.Log(x, F.C2);
      if (scaleStr.equals("Log10"))
        return x -> F.Log(x, F.C10);
    }
    return x -> x;
  }

  public static void optionBoolean(ArrayNode arrayNode, String optionName, boolean value) {
    ObjectNode jsonDefaults = GraphicsOptions.jsonObjectMapper().createObjectNode();
    jsonDefaults.put("option", optionName);
    jsonDefaults.put("value", value);
    arrayNode.add(jsonDefaults);
  }

  public static void optionDouble(ArrayNode arrayNode, String optionName, double value) {
    ObjectNode jsonDefaults = arrayNode.objectNode();
    optionDouble(jsonDefaults, optionName, value);
    arrayNode.add(jsonDefaults);
  }

  private static void optionDouble(ObjectNode objectNode, String optionName, double value) {
    objectNode.put("option", optionName);
    objectNode.put("value", value);
  }

  public static void optionInt(ArrayNode arrayNode, String optionName, int value) {
    ObjectNode jsonDefaults = GraphicsOptions.jsonObjectMapper().createObjectNode();
    jsonDefaults.put("option", optionName);
    jsonDefaults.put("value", value);
    arrayNode.add(jsonDefaults);
  }

  public static IExpr getPlotStyle(IExpr plotStyleOption, int index) {
    if (plotStyleOption.isList()) {
      return plotStyleOption.get((index % plotStyleOption.argSize()) + 1);
    }
    return plotStyleOption;
  }

  /**
   * The colour {@code PlotStyle} gives curve number {@code functionColorNumber}, falling back to
   * the default palette when the style at that position is not a colour.
   *
   * <p>
   * This used to index the list with the raw, zero-based {@code functionColorNumber} - but
   * {@link IAST#get} is one-based, so {@code get(0)} read the list's head instead of its first
   * element. The first curve therefore never saw its requested style, every later curve was shifted
   * onto its neighbour's style, and a style list exactly as long as the number of curves left the
   * last style unused entirely. {@link #getPlotStyle}, used throughout the rest of this package,
   * already does the one-based lookup - with wrap around, when there are more curves than styles -
   * so it is reused here instead of repeating the same mistake.
   */
  public static RGBColor plotStyleColor(int functionColorNumber, IExpr plotStyle) {
    RGBColor color = userStyleColor(functionColorNumber, plotStyle);
    return color != null ? color
        : PLOT_COLORS[Math.floorMod(functionColorNumber, PLOT_COLORS.length)];
  }

  /** The colour {@code PlotStyle} gives curve number {@code functionColorNumber}, or null. */
  private static RGBColor userStyleColor(int functionColorNumber, IExpr plotStyle) {
    if (plotStyle != null && plotStyle.isPresent()
        && (!plotStyle.isList() || plotStyle.argSize() > 0)) {
      return styleColor(getPlotStyle(plotStyle, functionColorNumber));
    }
    return null;
  }

  /** The last colour among the parts of a style, as the curve is drawn, or null. */
  private static RGBColor styleColor(IExpr style) {
    List<IExpr> parts = new ArrayList<IExpr>();
    flattenStyle(style, parts);
    RGBColor result = null;
    for (IExpr part : parts) {
      RGBColor color = Convert.toAWTColor(part);
      if (color != null) {
        result = color;
      }
    }
    return result;
  }

  public static IAST plotStyleColorExpr(int functionColorNumber, IAST plotStyle) {
    RGBColor color = userStyleColor(functionColorNumber, plotStyle);
    if (color == null) {
      return paletteColor(PLOT_COLOR_VALUES, functionColorNumber);
    }
    float[] rgbComponents = color.getRGBColorComponents(null);
    return F.RGBColor(rgbComponents[0], rgbComponents[1], rgbComponents[2]);
  }

  /**
   * The full default style of a plotted curve: its colour from the cycle together with the stroke
   * width. Without the width a curve is drawn one pixel wide, which is markedly thinner than the
   * reference rendering.
   *
   * @param functionColorNumber index into the colour cycle
   * @param plotStyle a user supplied {@code PlotStyle} value, or {@link F#NIL}
   * @param absoluteThickness stroke width in printer's points
   */
  public static IAST plotStyleDirective(int functionColorNumber, IAST plotStyle,
      double absoluteThickness) {
    return F.Directive(plotStyleColorExpr(functionColorNumber, plotStyle),
        F.AbsoluteThickness(F.num(absoluteThickness)));
  }

  /** See {@link #curveGroups}. */
  public int[] curveGroups() {
    return curveGroups;
  }

  /** See {@link #curveGroups}. */
  public void setCurveGroups(int[] curveGroups) {
    this.curveGroups = curveGroups;
  }

  /**
   * The legend of curves drawn in style groups names the groups, not the curves: a list of labels,
   * also inside <code>Placed</code>, keeps one label per group, and label <code>i</code> takes the
   * colour of group <code>i</code>.
   *
   * @param spec the <code>PlotLegends</code> value
   * @param groups the group of each curve, indexed from 1, or <code>null</code>
   * @return <code>spec</code> itself when it isn't a list longer than the number of groups
   */
  public static IExpr groupedLegend(IExpr spec, int[] groups) {
    IAST placed = F.NIL;
    IExpr labels = spec;
    if (spec.isAST(S.Placed) && spec.argSize() >= 1) {
      placed = (IAST) spec;
      labels = spec.first();
    }
    if (groups == null || !labels.isList()) {
      return spec;
    }
    int groupCount = 0;
    for (int i = 1; i < groups.length; i++) {
      groupCount = Math.max(groupCount, groups[i]);
    }
    if (labels.argSize() <= groupCount) {
      return spec;
    }
    IAST perGroup = ((IAST) labels).copyUntil(groupCount + 1);
    return placed.isPresent() ? placed.setAtCopy(1, perGroup) : perGroup;
  }

  /**
   * The default style of the next curve: the next colour of this plot's colour cycle, which a
   * {@code PlotTheme} may have changed, with the stroke width.
   */
  public IAST nextCurveStyle() {
    return curveStyle(incColorIndex());
  }

  /**
   * The default style of curve number <code>index</code>: its colour of this plot's colour cycle,
   * which a {@code PlotTheme} may have changed, with the stroke width.
   */
  public IAST curveStyle(int index) {
    IASTAppendable style = F.ast(S.Directive, curveStyleLead.argSize() + 2);
    style.appendArgs(curveStyleLead);
    style.append(paletteColor(plotPalette, index));
    // a whole number of points is kept exact, as the default width is written
    style.append(F.AbsoluteThickness(curveThickness == Math.rint(curveThickness)
        && Math.abs(curveThickness) < Integer.MAX_VALUE ? F.ZZ((int) curveThickness)
            : F.num(curveThickness)));
    return style;
  }

  /**
   * The parts a kind of plot puts in front of the colour of each curve's default style, such as
   * the <code>Opacity(1.0)</code> of a function plot.
   */
  public void setCurveStyleLead(IAST lead) {
    this.curveStyleLead = lead;
  }

  /**
   * A legend given as a bare list of labels coloured with the colour cycle of a {@code PlotTheme}:
   * <code>LineLegend(colors, labels)</code> or <code>PointLegend(colors, labels)</code>. The
   * renderer colours a bare list with the default cycle.
   *
   * @return {@link F#NIL} for the default cycle or any other legend
   */
  private IExpr themeLegend(IExpr legend, boolean joined) {
    if (plotPalette == PLOT_COLOR_VALUES) {
      return F.NIL;
    }
    if (legend.isAST(S.Placed) && legend.argSize() >= 1) {
      IExpr inner = themeLegend(legend.first(), joined);
      return inner.isPresent() ? ((IAST) legend).setAtCopy(1, inner) : F.NIL;
    }
    if (!legend.isList() || legend.argSize() == 0) {
      return F.NIL;
    }
    IASTAppendable colors = F.ListAlloc(legend.argSize());
    for (int i = 0; i < legend.argSize(); i++) {
      colors.append(paletteColor(plotPalette, i));
    }
    return F.binaryAST2(joined ? S.LineLegend : S.PointLegend, colors, legend);
  }

  /**
   * A curve's default style together with the {@code PlotStyle} entry given for it, as one flat
   * <code>Directive</code>.
   *
   * <p>
   * The default parts the entry sets again are dropped - the colour when the entry names any
   * colour, otherwise a part with the same head, so <code>AbsoluteThickness(5)</code> drops the
   * default <code>AbsoluteThickness</code> while <code>Thickness(0.02)</code> does not - and the
   * parts of the entry follow the remaining default parts in the order they were given, as they
   * were given. Nested <code>Directive</code>s and lists in the entry are flattened, a colour with
   * an alpha value is split into the plain colour and an <code>Opacity</code>, and of several parts
   * of one kind in the entry only the last is kept.
   *
   * @param defaultStyle the default <code>Directive</code> of the curve
   * @param userStyle the entry of {@code PlotStyle} for this curve
   */
  public static IAST withUserStyle(IAST defaultStyle, IExpr userStyle) {
    List<IExpr> flat = new ArrayList<IExpr>();
    flattenStyle(userStyle, flat);
    if (flat.isEmpty()) {
      return defaultStyle;
    }
    IASTAppendable split = F.ListAlloc(flat.size() + 1);
    flat.forEach(part -> appendColorParts(split, part));
    // a later part supersedes an earlier one of its kind: of several colours the last one is the
    // colour of the curve, and so on for every head
    IASTAppendable given = F.ListAlloc(split.argSize());
    for (int i = 1; i < split.size(); i++) {
      if (!supersededLater(split, i)) {
        given.append(split.get(i));
      }
    }
    boolean givenColor = given.exists(GraphicsOptions::isBasicColor);
    IASTAppendable result = F.ast(S.Directive, defaultStyle.argSize() + given.argSize());
    for (int i = 1; i < defaultStyle.size(); i++) {
      IExpr defaultPart = defaultStyle.get(i);
      boolean replaced = isBasicColor(defaultPart) ? givenColor
          : given.exists(part -> sameStyleHead(part, defaultPart));
      if (!replaced) {
        result.append(defaultPart);
      }
    }
    result.appendArgs(given);
    return result;
  }

  /**
   * The parts of a style: the arguments of a <code>Directive</code> or a list, flattened; nothing
   * for <code>Automatic</code>.
   */
  private static void flattenStyle(IExpr style, List<IExpr> parts) {
    if (style.isAST(S.Directive) || style.isList()) {
      ((IAST) style).forEach(part -> flattenStyle(part, parts));
    } else if (!style.isAutomatic()) {
      parts.add(style);
    }
  }

  /** Whether a part of the same kind follows the part at <code>index</code>. */
  private static boolean supersededLater(IAST parts, int index) {
    IExpr part = parts.get(index);
    boolean color = isBasicColor(part);
    for (int i = index + 1; i < parts.size(); i++) {
      IExpr later = parts.get(i);
      if (color ? isBasicColor(later) : sameStyleHead(part, later)) {
        return true;
      }
    }
    return false;
  }

  /**
   * The <code>PlotStyle</code> entry of curve number <code>index</code>, counted from zero, of
   * <code>curveCount</code> curves. A list gives one entry per curve, read round and round - but
   * for a single curve the whole list is its style, unless an entry is a list itself:
   * <code>{{Red,Thick},Blue}</code> is a list of styles for several curves.
   */
  public static IExpr curvePlotStyle(IExpr plotStyleOption, int index, int curveCount) {
    if (curveCount == 1 && plotStyleOption.isList() && plotStyleOption.argSize() > 1
        && !((IAST) plotStyleOption).exists(style -> style.isList())) {
      return plotStyleOption;
    }
    return getPlotStyle(plotStyleOption, index);
  }

  /** Whether two style parts are of the same kind: the same head, or the same symbol. */
  private static boolean sameStyleHead(IExpr part, IExpr other) {
    if (part.isAST() && other.isAST()) {
      return part.head().equals(other.head());
    }
    return part.equals(other);
  }

  /** The colour, with an alpha component split off as an <code>Opacity</code> after it. */
  private static void appendColorParts(IASTAppendable result, IExpr color) {
    if (color.isAST(S.RGBColor, 5) || color.isAST(S.GrayLevel, 3) || color.isAST(S.Hue, 5)
        || color.isAST(S.CMYKColor, 6)) {
      // the alpha value is the last argument
      IAST withAlpha = (IAST) color;
      result.append(withAlpha.removeAtCopy(withAlpha.argSize()));
      result.append(F.Opacity(withAlpha.last()));
    } else {
      result.append(color);
    }
  }

  /**
   * The colour <code>ChartStyle</code> gives element number <code>index</code>.
   *
   * <p>
   * A list is read round and round, a colour scheme is sampled - <code>ChartStyle -&gt;
   * "Pastel"</code> named a scheme that used to reach the picture as the string itself, where it
   * drew nothing at all - and anything else is the colour of every element.
   */
  public static IExpr chartStyleColor(IExpr chartStyle, int index) {
    if (chartStyle == null || !chartStyle.isPresent() || chartStyle.isAutomatic()) {
      return chartStyleColorExpr(index);
    }
    if (chartStyle.isList()) {
      return getPlotStyle(chartStyle, index);
    }
    if (chartStyle.isString()) {
      IExpr color = namedChartStyleColor(chartStyle.toString(), index);
      return color.isPresent() ? color : chartStyleColorExpr(index);
    }
    return chartStyle;
  }

  /**
   * Whether a <code>ChartLegends</code> setting is a list of labels, one for each element colour of
   * the chart.
   */
  private static boolean chartLegendLabels(IExpr chartLegends) {
    if (chartLegends.isAST(S.Placed) && chartLegends.argSize() >= 1) {
      return chartLegendLabels(chartLegends.first());
    }
    return chartLegends.isList() && chartLegends.argSize() > 0;
  }

  /**
   * The legend a chart hands on for its <code>ChartLegends</code> setting: a list of labels is a
   * <code>SwatchLegend</code> whose entry <code>i</code> (counted from 0) has the colour
   * <code>colorOf</code> gives it, the colour the chart filled its elements of that entry with;
   * <code>Placed(labels, pos)</code> keeps its placement; any other legend is handed on as it is.
   */
  public static IExpr chartLegend(IExpr chartLegends, IntFunction<IExpr> colorOf) {
    if (chartLegends.isAST(S.Placed) && chartLegends.argSize() >= 1) {
      return ((IAST) chartLegends).setAtCopy(1, chartLegend(chartLegends.first(), colorOf));
    }
    if (!chartLegendLabels(chartLegends)) {
      return chartLegends;
    }
    IAST labels = (IAST) chartLegends;
    IASTAppendable colors = F.ListAlloc(labels.argSize());
    for (int i = 0; i < labels.argSize(); i++) {
      colors.append(colorOf.apply(i));
    }
    return F.binaryAST2(S.SwatchLegend, colors, labels);
  }

  /**
   * Hands a chart's <code>ChartLegends</code> setting on as the legend of the picture, unless it is
   * <code>None</code> or <code>Automatic</code>.
   *
   * @see #chartLegend(IExpr, IntFunction)
   */
  public void setChartLegend(IExpr chartLegends, IntFunction<IExpr> colorOf) {
    if (!chartLegends.isNone() && !chartLegends.isAutomatic()) {
      setPlotLegends(chartLegend(chartLegends, colorOf));
    }
  }

  /**
   * The fills a chart drew, by legend entry: the chart records the fill of each element under the
   * entry that names it while it draws, and the legend's swatches read them back, so they show what
   * was drawn whatever decided the colour (<code>ChartStyle</code>, a <code>Style</code> wrapper, a
   * <code>ColorFunction</code>). By default an entry nothing was recorded under takes the fill of
   * the first entry that has one: one dataset drawn in a single colour names each of its elements
   * in that colour.
   */
  public static final class LegendColors implements IntFunction<IExpr> {
    private final java.util.TreeMap<Integer, IExpr> drawn = new java.util.TreeMap<>();
    private final IExpr fallback;
    private final IntFunction<IExpr> unrecorded;

    /** @param fallback the fill of every entry when the chart recorded none */
    public LegendColors(IExpr fallback) {
      this.fallback = fallback;
      this.unrecorded = null;
    }

    /**
     * @param unrecorded the fill of an entry nothing was recorded under, such as a dataset the chart
     *        skipped
     */
    public LegendColors(IntFunction<IExpr> unrecorded) {
      this.fallback = F.NIL;
      this.unrecorded = unrecorded;
    }

    /** Records the fill of an element named by legend entry <code>entry</code>; the first wins. */
    public void record(int entry, IExpr fill) {
      if (fill != null && fill.isPresent()) {
        drawn.putIfAbsent(entry, fill);
      }
    }

    @Override
    public IExpr apply(int entry) {
      IExpr fill = drawn.get(entry);
      if (fill != null) {
        return fill;
      }
      if (unrecorded != null) {
        return unrecorded.apply(entry);
      }
      return drawn.isEmpty() ? fallback : drawn.firstEntry().getValue();
    }
  }

  /** How many elements a named colour scheme is spread over before it repeats. */
  private static final int SCHEME_CYCLE = 6;

  /**
   * Element number <code>index</code> of a colour scheme named by <code>ChartStyle</code>, or
   * {@link F#NIL} when no scheme goes by that name.
   */
  public static IExpr namedChartStyleColor(String name, int index) {
    ColorDataGradients gradient =
        org.matheclipse.core.reflection.system.ColorData.gradientNamed(name);
    if (gradient == null) {
      return F.NIL;
    }
    double position = (double) Math.floorMod(index, SCHEME_CYCLE) / (SCHEME_CYCLE - 1);
    IExpr color = org.matheclipse.core.reflection.system.ColorDataFunction.applyGradient(gradient,
        F.num(position));
    return color == null ? F.NIL : color;
  }

  /**
   * A sector of an annulus as a polygon: along the arc at <code>rOuter</code> and back along
   * <code>rInner</code>.
   */
  public static IAST annulusSector(double cx, double cy, double rInner, double rOuter, double a1,
      double a2) {
    int steps = Math.max(8, (int) Math.ceil(Math.abs(a2 - a1) / (2.0 * Math.PI) * 120.0));
    IASTAppendable points = F.ListAlloc(2 * steps + 2);
    for (int i = 0; i <= steps; i++) {
      double angle = a1 + (a2 - a1) * i / steps;
      points.append(
          F.List(F.num(cx + rOuter * Math.cos(angle)), F.num(cy + rOuter * Math.sin(angle))));
    }
    for (int i = steps; i >= 0; i--) {
      double angle = a1 + (a2 - a1) * i / steps;
      points.append(
          F.List(F.num(cx + rInner * Math.cos(angle)), F.num(cy + rInner * Math.sin(angle))));
    }
    return F.unaryAST1(S.Polygon, points);
  }

  /** The colour a chart element takes from the chart cycle. */
  public static IAST chartStyleColorExpr(int elementNumber) {
    RGBColor color = CHART_COLORS[Math.floorMod(elementNumber, CHART_COLORS.length)];
    float[] rgbComponents = color.getRGBColorComponents(null);
    // the shortest decimal of each float component: 0.835 and not 0.8349999785423279
    return F.RGBColor(Double.parseDouble(Float.toString(rgbComponents[0])),
        Double.parseDouble(Float.toString(rgbComponents[1])),
        Double.parseDouble(Float.toString(rgbComponents[2])));
  }

  private static void setColor(ObjectNode json, double red, double green, double blue) {
    ArrayNode arrayNode = json.arrayNode();
    arrayNode.add(red);
    arrayNode.add(green);
    arrayNode.add(blue);
    json.set("color", arrayNode);
  }

  /**
   * The arguments <code>r, g, b[, a]</code> of a color <code>RGBColor(r, g, b[, a])</code> or
   * <code>RGBColor({r, g, b[, a]})</code>.
   *
   * @return <code>color</code> itself, the list argument of <code>color</code>, or
   *         <code>null</code> if <code>color</code> is not of one of these forms
   */
  private static IAST rgbArgs(IAST color) {
    if (color.isAST(S.RGBColor, 4, 5)) {
      return color;
    }
    if (color.isAST(S.RGBColor, 1) && color.arg1().isAST(S.List, 4, 5)) {
      return (IAST) color.arg1();
    }
    return null;
  }

  /** The JSON array <code>[r, g, b]</code> of the color arguments <code>rgb</code>. */
  private static ArrayNode rgbArray(ObjectNode json, IAST rgb) {
    ArrayNode arrayNode = json.arrayNode();
    arrayNode.add(rgb.arg1().toDoubleDefault(0.0));
    arrayNode.add(rgb.arg2().toDoubleDefault(0.0));
    arrayNode.add(rgb.arg3().toDoubleDefault(0.0));
    return arrayNode;
  }

  public static void setColor(ObjectNode json, IAST color, IAST defaultColor, boolean color3D) {
    IAST rgb = rgbArgs(color);
    if (rgb != null) {
      json.set("color", rgbArray(json, rgb));
      return;
    }
    if (defaultColor.isAST(S.RGBColor, 4, 5)) {
      json.set("color", rgbArray(json, defaultColor));
    } else {
      // black
      ArrayNode arrayNode = json.arrayNode();
      if (color3D) {
        arrayNode.add(1.0);
        arrayNode.add(0.5);
        arrayNode.add(0.0);
      } else {
        arrayNode.add(0.0);
        arrayNode.add(0.0);
        arrayNode.add(0.0);
      }
      json.set("color", arrayNode);
    }

  }

  public static void setColorOption(ObjectNode json, double red, double green, double blue) {
    ArrayNode arrayNode = json.arrayNode();
    arrayNode.add(red);
    arrayNode.add(green);
    arrayNode.add(blue);
    json.put("option", "color");
    json.set("value", arrayNode);
  }

  public static void setColorOption(ArrayNode arrayNode, IAST color) {
    IAST rgb = rgbArgs(color);
    if (rgb != null) {
      ObjectNode g = arrayNode.objectNode();
      g.put("option", "color");
      g.set("value", rgbArray(g, rgb));
      arrayNode.add(g);
      double opacity = 1.0;
      if (rgb.argSize() == 4) {
        opacity = rgb.arg4().toDoubleDefault(1.0);
      }
      optionDouble(arrayNode, "opacity", opacity);
      return;
    }
    // black
    ObjectNode g = arrayNode.objectNode();
    setColorOption(g, 0.0, 0.0, 0.0);
    arrayNode.add(g);
  }

  public static boolean setGrayLevel(ObjectNode g, IAST grayLevel) {
    RGBColor rgb = null;
    if (grayLevel.isAST1() || grayLevel.isAST2()) {
      double level = grayLevel.arg1().evalfNaN();
      if (Double.isNaN(level)) {
        return false;
      }
      rgb = RGBColor.getGrayLevel((float) level);
    }
    if (rgb != null) {
      setColorOption(g, rgb.getRed() / 255.0, rgb.getGreen() / 255.0, rgb.getBlue() / 255.0);
      return true;
    }
    return false;
  }

  public boolean setHueColor(ArrayNode arrayNode, IAST hueColor) {
    RGBColor rgb = RGBColor.hueToRGB(hueColor);
    if (hueColor.argSize() == 4) {
      opacity = hueColor.arg4().toDoubleDefault(1.0);
    }
    if (rgb != null) {
      ObjectNode g = arrayNode.objectNode();
      setColorOption(g, rgb.getRed() / 255.0, rgb.getGreen() / 255.0, rgb.getBlue() / 255.0);
      arrayNode.add(g);
      optionDouble(arrayNode, "opacity", opacity);
      return true;
    }
    return false;
  }

  double opacity = 1.0;
  double pointSize = GraphicsOptions.MEDIUM_POINTSIZE;
  double thickness = GraphicsOptions.MEDIUM_THICKNESS;
  int fontSize = GraphicsOptions.MEDIUM_FONTSIZE;
  IAST rgbColor;
  int colorIndex = 0;

  /**
   * The function of the call each curve comes from, indexed by curve from 1, where a function drew
   * several curves; <code>null</code> otherwise. Curves of one function share its style.
   */
  int[] curveGroups = null;
  boolean joined = false;
  IExpr axes = S.False;
  IExpr axesLabel = S.None;
  IExpr background = S.None;
  IExpr chartLegends = S.None;
  IExpr epilog = F.CEmptyList;
  IExpr frame = S.False;
  IExpr frameTicks = S.None;
  IExpr plotLabel = S.None;
  IExpr plotLegends = S.None;
  IExpr plotRange = S.Automatic;
  IExpr filling = S.None;
  IExpr fillingStyle = S.Automatic;
  /**
   * The call a plot was made with, whose options a plot drawn through another one (like Plot
   * through ListPlot) no longer carries; {@code null} for the call itself.
   */
  IAST callAST = null;
  IExpr aspectRatio = S.Automatic;
  IExpr dataRange = S.Automatic;

  double[] boundingbox =
      new double[] {Double.MAX_VALUE, Double.MIN_VALUE, Double.MAX_VALUE, Double.MIN_VALUE};
  String xScale = "";
  String yScale = "";
  Function<IExpr, IExpr> xFunction;
  Function<IExpr, IExpr> yFunction;

  @Deprecated
  OptionArgs options;

  IASTAppendable optionRules = F.NIL;

  public GraphicsOptions(EvalEngine engine) {
    xFunction = x -> x;
    yFunction = y -> y;
    rgbColor = GraphicsOptions.BLACK;
    options = new OptionArgs(engine);
    thickness = TINY_THICKNESS;
  }

  public void addOption(IExpr rule) {
    if (optionRules == F.NIL) {
      optionRules = F.ListAlloc();
    }
    for (int i = 1; i < optionRules.size(); i++) {
      IAST optionRule = (IAST) optionRules.get(i);
      if (optionRule.first().equals(rule.first())) {
        optionRules.set(i, rule);
        return;
      }
    }
    optionRules.append(rule);
  }

  public void addPadding() {
    addPadding(this.boundingbox);
  }

  /**
   * The {@code PlotMarkers} option, read once, or {@code null} when no marker is to be drawn.
   *
   * <p>
   * It is {@code null} rather than {@link S#Automatic} because {@code Automatic} is a setting of
   * its own - the standard sequence of shapes - and has to be distinguishable from the option not
   * being given at all. It used to be both, which is why {@code PlotMarkers -> Automatic} drew
   * nothing.
   */
  private PlotMarkersSpec plotMarkers = null;

  /**
   * Whether the points being plotted are samples of a function rather than data that was given.
   *
   * <p>
   * It decides how many markers a joined curve gets. Every point of a dataset is a fact worth
   * marking, but a continuous curve is sampled adaptively and can carry a thousand points, where a
   * marker on each one is an unreadable smear.
   */
  private boolean sampledCurve = false;

  /** {@code Mesh} value, or {@link S#None}. */
  private IExpr mesh = S.None;

  public void setSampledCurve(boolean sampledCurve) {
    this.sampledCurve = sampledCurve;
  }

  public void setPlotMarkers(IExpr plotMarkers) {
    this.plotMarkers = PlotMarkersSpec.of(plotMarkers);
  }

  public void setMesh(IExpr mesh) {
    this.mesh = mesh == null ? S.None : mesh;
  }

  /** Whether <code>Mesh -> n</code> divides the range of a curve evenly. */
  private boolean evenMesh = false;

  /** The range <code>{min, max}</code> of x of the curve, or <code>null</code>. */
  private double[] meshRange = null;

  public void setEvenMesh(boolean evenMesh) {
    this.evenMesh = evenMesh;
  }

  /** Whether <code>Mesh</code> is a number of points which divide the range of a curve evenly. */
  public boolean hasEvenMesh() {
    return evenMesh && hasMesh() && meshCount() > 0;
  }

  public void setMeshRange(double min, double max) {
    this.meshRange =
        Double.isFinite(min) && Double.isFinite(max) && min < max ? new double[] {min, max} : null;
  }

  /**
   * The points of a sampled curve at the <code>n</code> interior values which divide the range of
   * its parameter - of x for a curve without one - evenly, or <code>null</code> if
   * <code>Mesh</code> is no number.
   */
  private IAST evenMesh(IAST points) {
    if (!hasEvenMesh() || points.argSize() < 2) {
      return null;
    }
    final boolean parametric =
        pointParameters != null && pointParameters.containsKey(points.arg1());
    final double[] range = parametric ? colorRange[2] : meshRange;
    if (range == null) {
      return null;
    }
    final int n = meshCount();
    final double[] at = new double[points.size()];
    for (int i = 1; i < points.size(); i++) {
      final double[] parameters = parametric ? pointParameters.get(points.get(i)) : null;
      at[i] = parametric ? (parameters == null ? Double.NaN : parameters[0])
          : points.get(i).first().evalfNaN();
    }
    final IASTAppendable result = F.ListAlloc(n);
    for (int k = 1; k <= n; k++) {
      final double level = range[0] + (range[1] - range[0]) * k / (n + 1.0);
      for (int i = 1; i < at.length; i++) {
        if (at[i] == level) {
          final IExpr p = points.get(i);
          result.append(F.list(F.num(p.first().evalfNaN()), F.num(p.second().evalfNaN())));
        } else if (i > 1 && (at[i - 1] < level && level < at[i]
            || at[i - 1] > level && level > at[i])) {
          final double t = (level - at[i - 1]) / (at[i] - at[i - 1]);
          final IExpr p = points.get(i - 1);
          final IExpr q = points.get(i);
          final double x = p.first().evalfNaN();
          final double y = p.second().evalfNaN();
          result.append(F.list(F.num(x + t * (q.first().evalfNaN() - x)),
              F.num(y + t * (q.second().evalfNaN() - y))));
        }
      }
    }
    return result;
  }

  public IExpr mesh() {
    return mesh;
  }

  /** True when {@code Mesh} asks for the sample positions to be marked. */
  public boolean hasMesh() {
    return mesh != null && !mesh.isNone() && !mesh.isFalse() && mesh != S.Automatic;
  }

  /**
   * The marker to draw at each data point of the given curve, or {@link F#NIL} when there is none.
   *
   * <p>
   * The marker cycles over the curves the way the colours do, and carries no colour of its own so
   * that it comes out in the colour of the curve it belongs to.
   */
  public IExpr markerFor(int curveIndex) {
    return plotMarkers == null ? F.NIL : plotMarkers.markerAt(curveIndex);
  }

  /**
   * Turn a curve's points into primitives: a line when the curve is joined, markers when
   * {@code PlotMarkers} asks for them, and points otherwise. {@code Mesh} adds the sample positions
   * on top of a joined curve, which would not otherwise show where the samples fall.
   */
  public IAST addPoints(IAST pointPrimitives) {
    // colorIndex has already been moved on to the next curve by the time the style was built, so
    // the curve being drawn is the one before it - and the markers have to cycle in step with the
    // colours, or the first dataset would get the second shape
    IExpr marker = markerFor(Math.max(0, colorIndex - 1));
    boolean showSamples = hasMesh();
    // a ColorFunction paints the curve along its length, so it replaces the single line or the
    // single point set with one piece per step
    IAST body = colorFunctionCurve(pointPrimitives);
    if (body.isNIL() && joined) {
      body = interpolatedCurve(pointPrimitives);
    }
    if (body.isNIL()) {
      body = joined ? F.Line(pointPrimitives) : F.Point(pointPrimitives);
    }
    if (marker.isNIL() && !showSamples) {
      return body;
    }
    IASTAppendable out = F.ListAlloc(pointPrimitives.size() + 2);
    if (joined) {
      out.append(body);
    }
    if (marker.isPresent()) {
      // Every point of a dataset carries a marker, which is what makes the data visible on top of
      // the line. A sampled curve is another matter: it can carry a thousand adaptive samples, and
      // a marker on each one is an unreadable smear, so those are spaced out instead - following
      // Mesh when it says how many.
      IAST markerPoints = joined && sampledCurve
          ? meshSubset(pointPrimitives, showSamples ? meshCount() : DEFAULT_MARKER_COUNT)
          : pointPrimitives;
      for (int i = 1; i < markerPoints.size(); i++) {
        IExpr point = markerPoints.get(i);
        if (point.isList()) {
          out.append(F.Text(marker, (IAST) point));
        }
      }
    } else if (joined) {
      // Mesh on a joined curve: mark where the samples actually are
      final IAST even = evenMesh(pointPrimitives);
      if (even == null) {
        out.append(F.Point(meshSubset(pointPrimitives, meshCount())));
      } else if (even.argSize() > 0) {
        out.append(F.Point(even));
      }
    } else {
      out.append(body);
    }
    return out;
  }

  /** How many markers a joined curve gets when nothing asked for a particular number. */
  private static final int DEFAULT_MARKER_COUNT = 16;

  /** {@code ColorFunction}, or {@link S#Automatic} when the curve keeps its own colour. */
  private IExpr colorFunction = S.Automatic;
  /** {@code ColorFunctionScaling}: whether the function sees positions scaled into 0..1. */
  private boolean colorFunctionScaling = true;

  /**
   * Which tuple this plot's colour function is given. The curve plots share one painter, but they
   * do not all draw the same kind of thing: a parametric curve knows its parameter and a polar one
   * its angle and radius.
   */
  private PlotColorFunction.Family colorFamily = PlotColorFunction.Family.CURVE_2D;

  /**
   * The range each argument spans, indexed from zero for the first. A null entry means the painter
   * should measure it from the curve itself.
   */
  private double[][] colorRange = new double[6][];

  /**
   * The arguments past {@code x, y} at one point of the curve, indexed the same way the point list
   * is. Only a family with more than two arguments needs it.
   */
  private java.util.function.IntFunction<double[]> colorExtras = null;

  /**
   * Read {@code ColorFunction} and {@code ColorFunctionScaling} off the call.
   *
   * <p>
   * Both sit outside the positional option block, so they have to be read from the original
   * expression rather than by index.
   *
   * @param originalAST the unevaluated call
   */
  public void readColorFunction(IAST originalAST) {
    colorFunction = optionValue(originalAST, S.ColorFunction, S.Automatic);
    colorFunctionScaling = !optionValue(originalAST, S.ColorFunctionScaling, S.True).isFalse();
    interpolationOrder =
        optionValue(originalAST, S.InterpolationOrder, S.Automatic).toIntDefault(-1);
  }

  /** Which tuple this plot hands its colour function. Defaults to a plain curve's {@code x, y}. */
  public void setColorFamily(PlotColorFunction.Family family) {
    this.colorFamily = family;
  }

  /**
   * The range one argument of the colour function spans, counting from one. Left unsaid, the
   * painter measures the two coordinates from the curve it is painting and leaves the rest alone.
   */
  public void setColorRange(int slot, double lo, double hi) {
    if (slot >= 1 && slot <= colorRange.length) {
      colorRange[slot - 1] = new double[] {lo, hi};
    }
  }

  /**
   * The arguments past {@code x, y} at each point, for the families that have them: the parameter
   * of a parametric curve, the angle and radius of a polar one. Indexed the same way the point list
   * handed to the painter is.
   */
  public void setColorExtras(java.util.function.IntFunction<double[]> extras) {
    this.colorExtras = extras;
  }

  /**
   * A curve painted along its length by {@code ColorFunction}.
   *
   * <p>
   * A joined curve is one <code>Line(points, VertexColors -&gt; colors)</code>, every point in the
   * colour of its place; unjoined points are each drawn in their own colour. The colour function is
   * given the two coordinates of that place, and a named gradient is given the second of them -
   * the height - which is why {@code ColorFunction -> "Rainbow"} follows the shape of the curve
   * rather than sweeping across the picture. The positions are scaled into 0..1 over the curve
   * unless {@code ColorFunctionScaling -> False} asks for the raw values.
   *
   * <p>
   * A point the function has nothing to say about keeps the colour the curve would have had, rather
   * than costing the whole curve its colouring: a function with a hole in it should leave a mostly
   * right picture.
   *
   * @param points the curve, as a list of {@code {x, y}} pairs
   * @return the coloured line or points, or {@link F#NIL} when no colour function applies
   */
  private IAST colorFunctionCurve(IAST points) {
    if (points.argSize() < 1) {
      return F.NIL;
    }
    double minX = Double.MAX_VALUE;
    double maxX = -Double.MAX_VALUE;
    double minY = Double.MAX_VALUE;
    double maxY = -Double.MAX_VALUE;
    for (int i = 1; i < points.size(); i++) {
      IExpr point = points.get(i);
      if (!point.isList() || ((IAST) point).argSize() < 2) {
        return F.NIL;
      }
      double x = ((IAST) point).arg1().evalfNaN();
      double y = ((IAST) point).arg2().evalfNaN();
      if (!Double.isFinite(x) || !Double.isFinite(y)) {
        return F.NIL;
      }
      minX = Math.min(minX, x);
      maxX = Math.max(maxX, x);
      minY = Math.min(minY, y);
      maxY = Math.max(maxY, y);
    }
    // a range the caller declared - the drawn extent of an axis - beats the curve's own box
    double[] xRange = colorRange[0] == null ? new double[] {minX, maxX} : colorRange[0];
    double[] yRange = colorRange[1] == null ? new double[] {minY, maxY} : colorRange[1];

    PlotColorFunction.Builder builder = PlotColorFunction.of(colorFamily, colorFunction,
        F.booleSymbol(colorFunctionScaling), S.ColorFunction, EvalEngine.get())
        .range(1, xRange[0], xRange[1]).range(2, yRange[0], yRange[1]);
    for (int slot = 3; slot <= colorFamily.arity; slot++) {
      double[] extra = colorRange[slot - 1];
      if (extra != null) {
        builder.range(slot, extra[0], extra[1]);
      }
    }
    PlotColorFunction colors = builder.build();
    if (colors == null) {
      return F.NIL;
    }

    if (joined) {
      // one line through all the points, each point in the colour of its own place
      IASTAppendable vertexColors = F.ListAlloc(points.argSize());
      EvalEngine engine = EvalEngine.get();
      for (int i = 1; i < points.size(); i++) {
        engine.checkTimeLimit();
        IAST at = (IAST) points.get(i);
        vertexColors.append(flatColor(colors.color(
            colorTuple(i, at.arg1().evalfNaN(), at.arg2().evalfNaN(), pointParameters(at)))));
      }
      return F.binaryAST2(S.Line, points, F.Rule(S.VertexColors, vertexColors));
    }
    IASTAppendable out = F.ListAlloc(Math.max(1, points.argSize()));
    for (int i = 1; i < points.size(); i++) {
      IAST at = (IAST) points.get(i);
      IExpr color = colors.color(colorTuple(i, at.arg1().evalfNaN(), at.arg2().evalfNaN(),
          pointParameters(at)));
      out.append(F.List(color, F.Point(at)));
    }
    return out;
  }

  /**
   * The arguments of the colour function at point <code>i</code> of a curve, at
   * <code>{x, y}</code>.
   *
   * @param parameters the parameters the point was drawn at, or <code>null</code>
   */
  private double[] colorTuple(int i, double x, double y, double[] parameters) {
    double[] tuple = new double[colorFamily.arity];
    tuple[0] = x;
    tuple[1] = y;
    if (colorFamily == PlotColorFunction.Family.POLAR_2D) {
      // the angle and the radius are the point itself in another form, so they need no plumbing
      tuple[2] = Math.atan2(y, x);
      tuple[3] = Math.hypot(x, y);
    } else if (colorFamily.arity > 2 && parameters != null) {
      // a parametric curve carries the parameter it was drawn at on the point itself
      for (int slot = 2; slot < colorFamily.arity && slot - 2 < parameters.length; slot++) {
        tuple[slot] = parameters[slot - 2];
      }
    } else if (colorFamily.arity > 2 && colorExtras != null) {
      double[] extras = colorExtras.apply(i);
      for (int slot = 2; slot < colorFamily.arity && slot - 2 < extras.length; slot++) {
        tuple[slot] = extras[slot - 2];
      }
    }
    return tuple;
  }

  /**
   * A colour as a vertex can hold it: a colour of its own as it is, a directive folded into one
   * colour.
   */
  private static IExpr flatColor(IExpr color) {
    if (org.matheclipse.core.graphics.svg.ColorUtil.parse(color) != null) {
      return color;
    }
    IExpr flat = toColorExpr(color, F.NIL);
    return flat.isPresent() ? flat : color;
  }

  /**
   * A curve painted by {@code ColorFunction}, for a plot that builds its own line rather than going
   * through {@link #addPoints}.
   *
   * @param points the curve, as a list of {@code {x, y}} pairs
   * @return the coloured pieces, or {@link F#NIL} when no colour function applies
   */
  public IAST colorCurve(IAST points) {
    return colorFunctionCurve(points);
  }

  /**
   * {@code InterpolationOrder}: how the points of a joined curve are connected; -1 for the usual
   * straight segments.
   */
  private int interpolationOrder = -1;

  /**
   * Join the points of a curve the way {@code InterpolationOrder} asks.
   *
   * <p>
   * Order zero holds each value until the next one, which draws the curve as steps. Order one is
   * the straight segments a plot normally uses. Anything higher is drawn as a spline through the
   * points, which is as close as this renderer gets to a higher order interpolation.
   *
   * @param points the curve
   * @return the primitive to draw, or {@link F#NIL} to use the usual line
   */
  private IAST interpolatedCurve(IAST points) {
    if (interpolationOrder < 0 || interpolationOrder == 1 || points.argSize() < 2) {
      return F.NIL;
    }
    if (interpolationOrder >= 2) {
      return F.BSplineCurve(points);
    }
    // order zero: hold each value until the next point's position
    IASTAppendable steps = F.ListAlloc(points.argSize() * 2);
    for (int i = 1; i < points.size(); i++) {
      IExpr point = points.get(i);
      if (!point.isList() || ((IAST) point).argSize() < 2) {
        return F.NIL;
      }
      steps.append(point);
      if (i + 1 < points.size() && points.get(i + 1).isList()) {
        steps.append(F.List(((IAST) points.get(i + 1)).arg1(), ((IAST) point).arg2()));
      }
    }
    return F.Line(steps);
  }

  /**
   * Apply a named {@code PlotTheme}.
   *
   * <p>
   * A theme replaces the plot's own defaults for framing, grid lines and line weight, but loses to
   * anything the caller wrote in the same call -- which is why it is read from the original
   * expression: a setting that is absent there came from the defaults and the theme may have it.
   *
   * <p>
   * These are approximations. Themes also carry colour palettes, tick placement and font choices
   * that this renderer has no equivalent for; what is reproduced here is the framing and weight,
   * which is what distinguishes them at a glance.
   *
   * @param originalAST the unevaluated call
   */
  public void applyPlotTheme(IAST originalAST) {
    IExpr theme = optionValue(originalAST, S.PlotTheme, F.NIL);
    if (!theme.isPresent()) {
      return;
    }
    if (theme.isList() && theme.size() > 1) {
      // a list of themes: the first one that is known wins
      IAST list = (IAST) theme;
      for (int i = 1; i < list.size(); i++) {
        if (applyNamedTheme(originalAST, list.get(i))) {
          return;
        }
      }
      return;
    }
    applyNamedTheme(originalAST, theme);
  }

  /**
   * Graphics options a plot does not use itself but must declare, and hand on to the
   * <code>Graphics</code> it returns.
   *
   * <p>
   * Declaring them matters on its own: options are stripped from the end of a call and the strip
   * stops at the first name that is not declared, so an undeclared <code>FrameTicksStyle</code>
   * written last silently threw away the <code>Frame</code> and <code>FrameLabel</code> in front of
   * it. Handing them on is what makes them do something - the WLJS notebook reads
   * <code>FrameTicksStyle</code> and <code>TicksStyle</code> off the <code>Graphics</code>.
   */
  public static final IBuiltInSymbol[] PASS_THROUGH_OPTIONS = {S.FrameTicksStyle, S.TicksStyle,
      S.BaseStyle, S.RotateLabel, S.ImageMargins, S.PlotRegion, S.BaselinePosition, S.FormatType,
      S.FrameMargins, S.ColorOutput, S.IntervalMarkers, S.IntervalMarkersStyle};

  /** The {@link #PASS_THROUGH_OPTIONS} the call gave, as rules; {@link F#NIL} if none. */
  private IASTAppendable passThroughRules = F.NIL;

  /**
   * Remember the {@link #PASS_THROUGH_OPTIONS} the call gave, for {@link #getGraphicsRules()}. Only
   * a value that was written is kept, so a plot that was given none returns the same
   * <code>Graphics</code> as before.
   *
   * @param originalAST the unevaluated call
   */
  public void readPassThroughOptions(IAST originalAST) {
    for (IBuiltInSymbol key : PASS_THROUGH_OPTIONS) {
      IExpr value = optionValue(originalAST, key, F.NIL);
      if (value.isPresent()) {
        if (passThroughRules.isNIL()) {
          passThroughRules = F.ListAlloc(PASS_THROUGH_OPTIONS.length);
        }
        passThroughRules.append(F.Rule(key, value));
      }
    }
  }

  /** @return whether the name was one of the themes this renderer knows */
  private boolean applyNamedTheme(IAST originalAST, IExpr theme) {
    if (!theme.isString()) {
      return false;
    }
    String name = theme.toString();
    double[][] palette = themePalette(name);
    if (palette != null) {
      plotPalette = palette;
    }
    boolean frame;
    boolean grid;
    double thickness;
    if ("Detailed".equalsIgnoreCase(name) || "Scientific".equalsIgnoreCase(name)) {
      frame = true;
      grid = "Detailed".equalsIgnoreCase(name);
      thickness = PLOT_THICKNESS;
    } else if ("Business".equalsIgnoreCase(name) || "Web".equalsIgnoreCase(name)) {
      frame = false;
      grid = true;
      thickness = 3.0;
    } else if ("Minimal".equalsIgnoreCase(name)) {
      frame = false;
      grid = false;
      thickness = 1.0;
    } else if ("Classic".equalsIgnoreCase(name) || "Default".equalsIgnoreCase(name)) {
      frame = false;
      grid = false;
      thickness = PLOT_THICKNESS;
    } else {
      return palette != null;
    }

    IExpr callerFrame = optionValue(originalAST, S.Frame, F.NIL);
    if (!callerFrame.isPresent()) {
      // as a rule rather than through setFrame: the field it sets is never emitted, so the
      // positional Frame value would survive and the theme would draw no frame
      addOption(F.Rule(S.Frame, frame ? S.True : S.False));
    }
    // A framed plot draws its scale on the frame, so the axes would only repeat it. This follows
    // the frame the plot actually ends up with: a caller who turned the frame off still wants the
    // axes, whatever the theme would have done on its own.
    boolean framed = callerFrame.isPresent() ? callerFrame.isTrue() : frame;
    if (!optionValue(originalAST, S.Axes, F.NIL).isPresent()) {
      setAxes(framed ? S.False : S.True);
    }
    if (!optionValue(originalAST, S.GridLines, F.NIL).isPresent()) {
      addOption(F.Rule(S.GridLines, grid ? S.Automatic : S.None));
    }
    if (!optionValue(originalAST, S.PlotStyle, F.NIL).isPresent()) {
      setCurveThickness(thickness);
    }
    return true;
  }


  /** The count {@code Mesh} asks for, or -1 for every sample. */
  private int meshCount() {
    return mesh == null ? -1 : mesh.toIntDefault(-1);
  }

  /**
   * The grid {@code Mesh} draws over a surface or a raster: a line per cell boundary.
   *
   * <p>
   * On a grid of cells {@code Mesh} means something different from what it means on a curve. There
   * it marks the sample positions; here it outlines the cells, so the resolution of the underlying
   * grid becomes visible. A pair <code>{rowSpec, columnSpec}</code> gives the horizontal lines
   * between the rows and the vertical lines between the columns separately; each spec is
   * <code>True</code>/<code>All</code> (every boundary, the edges included), <code>False</code>/
   * <code>None</code> (no line), a count <code>n</code> of evenly spaced lines which divide the
   * extent into <code>n+1</code> equal parts, or the list of the boundaries to draw, where boundary
   * <code>i</code> lies below row <code>i</code> (right of column <code>i</code>), <code>0</code>
   * being the top (left) edge.
   *
   * @param mesh the option value; {@code All} outlines every cell, an integer draws that many lines
   * @param x0 left edge, {@code x1} right edge, {@code y0} bottom, {@code y1} top
   * @param columns number of cells across, {@code rows} number down
   * @return the mesh primitives, or {@link F#NIL} when no mesh was asked for
   */
  public static IExpr meshGrid(IExpr mesh, double x0, double y0, double x1, double y1, int columns,
      int rows) {
    if (mesh == null || mesh.isNone() || mesh.isFalse() || mesh == S.Automatic) {
      return F.NIL;
    }
    IExpr rowSpec = meshSpec(mesh, true);
    IExpr columnSpec = meshSpec(mesh, false);
    IAST horizontals = meshFractions(rowSpec, rows);
    IAST verticals = meshFractions(columnSpec, columns);
    if ((horizontals == null || horizontals.isEmpty())
        && (verticals == null || verticals.isEmpty())) {
      return F.NIL;
    }
    IASTAppendable lines = F.ListAlloc(8);
    lines.append(F.RGBColor(0.5, 0.5, 0.5));
    lines.append(F.AbsoluteThickness(F.num(0.5)));
    if (verticals != null) {
      for (IExpr fraction : verticals) {
        double x = x0 + (x1 - x0) * fraction.evalf();
        lines.append(F.Line(F.List(F.List(F.num(x), F.num(y0)), F.List(F.num(x), F.num(y1)))));
      }
    }
    if (horizontals != null) {
      // from the bottom edge upwards, unless the boundaries are listed
      final boolean bottomUp = !rowSpec.isList();
      for (int i = 1; i < horizontals.size(); i++) {
        IExpr fraction = horizontals.get(bottomUp ? horizontals.size() - i : i);
        double y = y1 - (y1 - y0) * fraction.evalf();
        lines.append(F.Line(F.List(F.List(F.num(x0), F.num(y)), F.List(F.num(x1), F.num(y)))));
      }
    }
    return lines;
  }

  /**
   * The {@code Mesh} lines of a matrix of <code>rows</code> by <code>columns</code> unit cells,
   * whose corners are integers: <code>{Directive(GrayLevel(0.5, 0.4)), Line(horizontals),
   * Line(verticals)}</code> with exact coordinates, the horizontal segments from the top, the
   * vertical ones from the left. A direction with <code>None</code> or <code>False</code> has no
   * <code>Line</code>, a count of <code>0</code> an empty one.
   *
   * @return the mesh primitives, or {@link F#NIL} when no mesh was asked for
   * @see #meshGrid(IExpr, double, double, double, double, int, int)
   */
  public static IExpr meshGridCells(IExpr mesh, int columns, int rows) {
    if (mesh == null || mesh.isNone() || mesh.isFalse() || mesh == S.Automatic) {
      return F.NIL;
    }
    IAST horizontals = meshFractions(meshSpec(mesh, true), rows);
    IAST verticals = meshFractions(meshSpec(mesh, false), columns);
    if (horizontals == null && verticals == null) {
      return F.NIL;
    }
    IASTAppendable lines = F.ListAlloc(3);
    lines.append(F.Directive(F.binaryAST2(S.GrayLevel, F.num(0.5), F.num(0.4))));
    if (horizontals != null) {
      IASTAppendable segments = F.ListAlloc(horizontals.argSize());
      for (IExpr fraction : horizontals) {
        IExpr y = F.Times(F.ZZ(rows), F.Subtract(F.C1, fraction)).eval();
        segments.append(F.List(F.List(F.C0, y), F.List(F.ZZ(columns), y)));
      }
      lines.append(F.Line(segments));
    }
    if (verticals != null) {
      IASTAppendable segments = F.ListAlloc(verticals.argSize());
      for (IExpr fraction : verticals) {
        IExpr x = F.Times(F.ZZ(columns), fraction).eval();
        segments.append(F.List(F.List(x, F.C0), F.List(x, F.ZZ(rows))));
      }
      lines.append(F.Line(segments));
    }
    return lines;
  }

  /**
   * The spec of the rows (<code>rows == true</code>) or the columns: the first or the second entry
   * of a list of specs, else the option value itself.
   */
  private static IExpr meshSpec(IExpr mesh, boolean rows) {
    if (mesh.isList() && mesh.argSize() >= 2) {
      return rows ? mesh.first() : mesh.second();
    }
    return mesh;
  }

  /**
   * The positions of the lines one direction of a cell mesh draws, as exact fractions of the
   * extent counted from the top or the left edge, in the order they are drawn.
   *
   * @param spec the mesh spec of the direction
   * @param cells the number of cells in the direction
   * @return <code>null</code> if the direction has no lines
   */
  private static IAST meshFractions(IExpr spec, int cells) {
    if (cells <= 0 || spec.isNone() || spec.isFalse()) {
      return null;
    }
    if (spec.isList()) {
      IAST list = (IAST) spec;
      IASTAppendable result = F.ListAlloc(list.argSize());
      for (int i = 1; i < list.size(); i++) {
        int boundary = list.get(i).toIntDefault(-1);
        if (boundary >= 0 && boundary <= cells) {
          result.append(F.QQ(boundary, cells));
        }
      }
      return result;
    }
    int requested = spec.toIntDefault(-1);
    if (requested >= 0) {
      // n lines divide the extent into n+1 equal parts; a mesh of hundreds of lines would be a
      // solid block of ink rather than a grid
      int count = Math.min(requested, 200);
      IASTAppendable result = F.ListAlloc(count);
      for (int i = 1; i <= count; i++) {
        result.append(F.QQ(i, count + 1));
      }
      return result;
    }
    // every boundary, the edges included
    int parts = Math.min(cells, 200);
    IASTAppendable result = F.ListAlloc(parts + 1);
    for (int i = 0; i <= parts; i++) {
      result.append(F.QQ(i, parts));
    }
    return result;
  }

  /** {@code BarOrigin -> Bottom}: bars grow upwards from the x axis. This is the default. */
  public static final int BAR_ORIGIN_BOTTOM = 0;
  /** {@code BarOrigin -> Top}: bars hang downwards from the top. */
  public static final int BAR_ORIGIN_TOP = 1;
  /** {@code BarOrigin -> Left}: bars grow rightwards, categories run up the y axis. */
  public static final int BAR_ORIGIN_LEFT = 2;
  /** {@code BarOrigin -> Right}: bars grow leftwards, categories run up the y axis. */
  public static final int BAR_ORIGIN_RIGHT = 3;

  /**
   * Which edge the bars of a chart grow from.
   *
   * @param value the {@code BarOrigin} option value
   * @return one of the {@code BAR_ORIGIN_} constants, {@link #BAR_ORIGIN_BOTTOM} when the value
   *         names no edge
   */
  public static int barOrigin(IExpr value) {
    if (value == null) {
      return BAR_ORIGIN_BOTTOM;
    }
    if (value == S.Top) {
      return BAR_ORIGIN_TOP;
    }
    if (value == S.Left) {
      return BAR_ORIGIN_LEFT;
    }
    if (value == S.Right) {
      return BAR_ORIGIN_RIGHT;
    }
    return BAR_ORIGIN_BOTTOM;
  }

  /** Whether the bars of this origin run along the x axis, putting the categories on the y axis. */
  public static boolean barsAreHorizontal(int barOrigin) {
    return barOrigin == BAR_ORIGIN_LEFT || barOrigin == BAR_ORIGIN_RIGHT;
  }

  /**
   * Whether the value axis of this origin counts away from zero in the negative direction.
   *
   * <p>
   * Bars hanging from the top, or growing leftwards, are drawn at negated coordinates so that the
   * picture comes out the right way round. The axis then needs labels that read positive, which is
   * what {@link #reversedValueTicks} produces.
   */
  public static boolean barsAreReversed(int barOrigin) {
    return barOrigin == BAR_ORIGIN_TOP || barOrigin == BAR_ORIGIN_RIGHT;
  }

  /**
   * One bar, oriented as {@code BarOrigin} asks.
   *
   * @param barOrigin one of the {@code BAR_ORIGIN_} constants
   * @param from where the bar starts along the category axis
   * @param to where it ends along the category axis
   * @param base the value the bar grows from, usually zero
   * @param value the value the bar reaches
   */
  public static IAST barRectangle(int barOrigin, double from, double to, double base,
      double value) {
    double sign = barsAreReversed(barOrigin) ? -1.0 : 1.0;
    double v0 = sign * base;
    double v1 = sign * value;
    if (barsAreHorizontal(barOrigin)) {
      return F.Rectangle(F.List(F.num(v0), F.num(from)), F.List(F.num(v1), F.num(to)));
    }
    return F.Rectangle(F.List(F.num(from), F.num(v0)), F.List(F.num(to), F.num(v1)));
  }

  /**
   * Tick marks for a value axis whose coordinates run negative, labelled with the values the bars
   * actually stand for.
   *
   * @param maxValue the largest bar value, in positive terms
   * @return an explicit tick specification of {@code {position, label}} pairs
   */
  public static IExpr reversedValueTicks(double maxValue) {
    if (!Double.isFinite(maxValue) || maxValue <= 0) {
      return S.Automatic;
    }
    java.util.List<org.matheclipse.core.graphics.svg.TickGenerator.Tick> ticks =
        org.matheclipse.core.graphics.svg.TickGenerator.linear(0, maxValue);
    IASTAppendable spec = F.ListAlloc(ticks.size());
    for (org.matheclipse.core.graphics.svg.TickGenerator.Tick tick : ticks) {
      if (!tick.major) {
        continue;
      }
      spec.append(F.List(F.num(-tick.value), F.stringx(tick.label)));
    }
    return spec.argSize() > 0 ? spec : S.Automatic;
  }

  /**
   * The style of a chart element, combining {@code ChartBaseStyle} with the per-element colour.
   *
   * <p>
   * Whichever is written last wins where the two set the same property. An explicit
   * {@code ChartStyle} is meant to override {@code ChartBaseStyle}, so its colour goes last. A
   * colour that merely came from the default palette does not override anything the caller asked
   * for, so there the base style goes last instead -- otherwise {@code ChartBaseStyle -> Red} would
   * be swallowed by the palette and appear to do nothing.
   *
   * @param baseStyle the {@code ChartBaseStyle} value, or {@link F#NIL} when unset
   * @param color the colour worked out for this element, or {@link F#NIL} for none
   * @param colorIsExplicit whether the colour came from a {@code ChartStyle} the caller wrote
   * @return the style to prepend to the element, or {@link F#NIL} when there is none
   */
  public static IExpr chartElementStyle(IExpr baseStyle, IExpr color, boolean colorIsExplicit) {
    boolean hasBase = baseStyle != null && baseStyle.isPresent() && baseStyle != S.Automatic
        && !baseStyle.isNone();
    boolean hasColor = color != null && color.isPresent() && color != S.Automatic;
    if (!hasBase) {
      return hasColor ? color : F.NIL;
    }
    if (!hasColor) {
      return baseStyle.isAST(S.Directive) ? baseStyle : F.Directive(baseStyle);
    }
    IASTAppendable directive = F.ast(S.Directive, 3);
    if (colorIsExplicit) {
      appendStyle(directive, baseStyle);
      directive.append(color);
    } else {
      directive.append(color);
      appendStyle(directive, baseStyle);
    }
    return directive;
  }

  /** Add a style to a directive, flattening a {@code Directive} rather than nesting it. */
  private static void appendStyle(IASTAppendable directive, IExpr style) {
    if (style.isAST(S.Directive)) {
      directive.appendArgs((IAST) style);
    } else {
      directive.append(style);
    }
  }

  /** {@code LabelingFunction} placed the label above the element. */
  public static final int LABELING_ABOVE = 0;
  /** {@code LabelingFunction} placed the label below the element. */
  public static final int LABELING_BELOW = 1;
  /** {@code LabelingFunction} placed the label inside the element. */
  public static final int LABELING_CENTER = 2;
  /** {@code LabelingFunction} asked for no label. */
  public static final int LABELING_NONE = 3;

  /**
   * Where {@code LabelingFunction} wants element labels drawn.
   *
   * @param value the option value
   * @return one of the {@code LABELING_} constants; {@link #LABELING_NONE} for {@code None} and for
   *         {@code Automatic}, which labels nothing unless labels were asked for separately
   */
  public static int labelingPlacement(IExpr value) {
    if (value == null || value == S.Automatic || value.isNone() || !value.isSymbol()) {
      return LABELING_NONE;
    }
    if (value == S.Above || value == S.Top) {
      return LABELING_ABOVE;
    }
    if (value == S.Below || value == S.Bottom) {
      return LABELING_BELOW;
    }
    if (value == S.Center) {
      return LABELING_CENTER;
    }
    return LABELING_NONE;
  }

  /**
   * The text of an element label, after any labelling function has had a look at it.
   *
   * @param labelingFunction the {@code LabelingFunction} value; a function is applied to the value
   * @param value the value the element stands for
   * @return the expression to draw, or {@link F#NIL} when nothing should be drawn
   */
  public static IExpr labelingText(IExpr labelingFunction, IExpr value, EvalEngine engine) {
    if (labelingFunction == null || labelingFunction.isNone() || labelingFunction == S.Automatic) {
      return F.NIL;
    }
    if (labelingPlacement(labelingFunction) != LABELING_NONE) {
      return value;
    }
    // anything else is taken to be a function of the value
    IExpr applied = engine.evaluate(F.unaryAST1(labelingFunction, value));
    return applied.isPresent() ? applied : value;
  }

  /**
   * Options the converter reads that the positional option block does not carry.
   *
   * <p>
   * The per-family option sets accept more names than {@code listPlotDefaultOptionKeys} lists, and
   * only the listed ones are paired back into rules. Anything here is copied out of the call itself
   * so that it reaches the {@code Graphics} that gets rendered.
   */
  private static final ISymbol[] FORWARDED_OPTIONS =
      {S.LabelStyle, S.ClippingStyle, S.ScalingFunctions};

  /**
   * Carry the options the converter understands, but the positional block drops, into the emitted
   * rules.
   *
   * @param originalAST the unevaluated call
   */
  public void forwardOptions(IAST originalAST) {
    for (ISymbol name : FORWARDED_OPTIONS) {
      IExpr value = optionValue(originalAST, name, F.NIL);
      if (value.isPresent()) {
        addOption(F.Rule(name, value));
      }
    }
  }

  /**
   * The data of a plot of a matrix: <code>arg</code> evaluated, a {@code SparseArray} or packed
   * array expanded into a list, and a matrix thinned to the {@code MaxPlotPoints} option of
   * <code>originalAST</code> (see {@link #downsampleMatrix(IAST, int)}).
   *
   * @return the data list, or {@link F#NIL} if <code>arg</code> is no list
   */
  public static IExpr matrixPlotData(IExpr arg, IAST originalAST, EvalEngine engine) {
    IExpr dataArg = engine.evaluate(arg);
    if (!dataArg.isList()) {
      // a SparseArray or a packed numeric matrix is not a list until it is expanded into one
      dataArg = dataArg.normal(false);
      if (!dataArg.isList()) {
        return F.NIL;
      }
    }
    IAST thinned = downsampleMatrix((IAST) dataArg,
        optionValue(originalAST, S.MaxPlotPoints, S.Automatic).toIntDefault(-1));
    return thinned.isPresent() ? thinned : dataArg;
  }

  /**
   * The options of <code>ArrayPlot</code>, <code>MatrixPlot</code> and the density and contour
   * plots which are read back off the call, because the options array holds resolved values
   * rather than the rules the caller wrote.
   */
  public static final class MatrixPlotOptions {
    public boolean colorFunctionScaling = true;
    public IExpr colorFunction = S.Automatic;
    public IExpr colorRules = S.None;
    public IExpr mesh = S.None;
  }

  /**
   * Read <code>ColorFunctionScaling</code>, <code>ColorFunction</code>, <code>ColorRules</code> and
   * <code>Mesh</code> off the rules of <code>originalAST</code>.
   *
   * @param originalAST the call with its options, or <code>null</code> for the defaults
   */
  public static MatrixPlotOptions readMatrixPlotOptions(IAST originalAST) {
    MatrixPlotOptions result = new MatrixPlotOptions();
    if (originalAST == null) {
      return result;
    }
    for (IExpr opt : originalAST) {
      if (opt.isRuleAST()) {
        IExpr key = ((IAST) opt).arg1();
        IExpr val = ((IAST) opt).arg2();
        if (key.isBuiltInSymbol()) {
          switch (((IBuiltInSymbol) key).ordinal()) {
            case ID.ColorFunctionScaling:
              if (val.isFalse()) {
                result.colorFunctionScaling = false;
              }
              break;
            case ID.ColorFunction:
              result.colorFunction = val;
              break;
            case ID.ColorRules:
              result.colorRules = val;
              break;
            case ID.Mesh:
              result.mesh = val;
              break;
            default:
              break;
          }
        }
      }
    }
    return result;
  }

  /**
   * Finish the picture of a matrix of cell colours, row 0 at the top: <code>DataReversed</code>,
   * one raster over the <code>DataRange</code>, the <code>Mesh</code> lines, the bounding box,
   * square cells unless an <code>AspectRatio</code> was given, and asked-for
   * <code>FrameTicks</code>: one tick per cell index, or the coordinates of a given
   * <code>DataRange</code>.
   *
   * @param frameTicksDefault the <code>FrameTicks</code> of a call without the option
   * @return the <code>FrameTicks</code> option of the call, or <code>frameTicksDefault</code>
   */
  public static IExpr finishMatrixRaster(IASTAppendable primitives, IExpr[][] cells, int rows,
      int cols, IExpr mesh, GraphicsOptions graphicsOptions, IAST originalAST,
      IExpr frameTicksDefault) {
    if (optionValue(originalAST, S.DataReversed, S.False).isTrue()) {
      reverseRows(cells);
    }
    IExpr dataRange = optionValue(originalAST, S.DataRange, S.Automatic);
    final double[] extent = rasterExtent(dataRange, rows, cols);
    IAST raster = rasterTopFirst(cells, extent[0], extent[1], extent[2], extent[3]);
    if (!dataRange.isList()) {
      // the cells are the unit squares of the array, whose corners are integers
      raster = raster.setAtCopy(2,
          F.List(F.List(F.C0, F.C0), F.List(F.ZZ(cols), F.ZZ(rows))));
    }
    primitives.append(raster);
    IExpr meshLines = dataRange.isList()
        ? meshGrid(mesh, extent[0], extent[1], extent[2], extent[3], cols, rows)
        : meshGridCells(mesh, cols, rows);
    if (meshLines.isPresent()) {
      primitives.append(meshLines);
    }

    graphicsOptions.setBoundingBox(new double[] {extent[0], extent[2], extent[1], extent[3]});

    if (graphicsOptions.aspectRatio().isAutomatic()) {
      // Square cells
      graphicsOptions.setAspectRatio(F.num((double) rows / (double) cols));
    }

    IExpr frameTicksOpt = optionValue(originalAST, S.FrameTicks, frameTicksDefault);
    if ((frameTicksOpt.isAutomatic() || frameTicksOpt.isTrue()) && !dataRange.isList()) {
      // one tick per cell index at the centre of its cell, row 1 at the top; through addOption,
      // not setFrameTicks: the field is not one of the values getListOfRules emits, so setting it
      // alone leaves the registered default of None in the output
      graphicsOptions.addOption(F.Rule(S.FrameTicks, matrixIndexFrameTicks(rows, cols)));
    } else if (frameTicksOpt.isAutomatic() || frameTicksOpt.isTrue()) {
      // with a DataRange the ticks are the coordinates it gives
      graphicsOptions.addOption(F.Rule(S.FrameTicks, S.Automatic));
    } else if (!dataRange.isList()) {
      IExpr explicit = matrixExplicitFrameTicks(frameTicksOpt, rows,
          optionValue(originalAST, S.DataReversed, S.False).isTrue());
      if (explicit.isPresent()) {
        graphicsOptions.addOption(F.Rule(S.FrameTicks, explicit));
      }
    }
    return frameTicksOpt;
  }

  /**
   * Thin a matrix down to at most {@code maxPoints} rows and columns.
   *
   * <p>
   * This is what {@code MaxPlotPoints} asks for: a picture of a large matrix that is drawn from a
   * sample of it rather than from every entry. Rows and columns are taken at even spacing, keeping
   * the first and last of each so the picture still covers the whole matrix.
   *
   * @param matrix a list of rows
   * @param maxPoints the most rows and columns to keep, or a value below 1 to keep everything
   * @return the thinned matrix, or {@link F#NIL} when nothing needed removing
   */
  public static IAST downsampleMatrix(IAST matrix, int maxPoints) {
    if (maxPoints < 1 || matrix.argSize() < 1) {
      return F.NIL;
    }
    int widest = 0;
    for (int i = 1; i < matrix.size(); i++) {
      if (matrix.get(i).isList()) {
        widest = Math.max(widest, ((IAST) matrix.get(i)).argSize());
      }
    }
    if (matrix.argSize() <= maxPoints && widest <= maxPoints) {
      return F.NIL;
    }
    int[] rows = evenIndices(matrix.argSize(), maxPoints);
    IASTAppendable out = F.ListAlloc(rows.length);
    for (int row : rows) {
      IExpr rowExpr = matrix.get(row);
      if (!rowExpr.isList()) {
        out.append(rowExpr);
        continue;
      }
      IAST rowAst = (IAST) rowExpr;
      int[] columns = evenIndices(rowAst.argSize(), maxPoints);
      IASTAppendable thinned = F.ListAlloc(columns.length);
      for (int column : columns) {
        thinned.append(rowAst.get(column));
      }
      out.append(thinned);
    }
    return out;
  }

  /** {@code count} one-based indices spread evenly over {@code total}, ends included. */
  private static int[] evenIndices(int total, int count) {
    if (total <= count) {
      int[] all = new int[total];
      for (int i = 0; i < total; i++) {
        all[i] = i + 1;
      }
      return all;
    }
    int[] picked = new int[count];
    for (int i = 0; i < count; i++) {
      picked[i] = count == 1 ? 1 : 1 + (int) Math.round((double) i * (total - 1) / (count - 1));
    }
    return picked;
  }

  /**
   * The datasets of a chart, whether the caller passed one or several.
   *
   * @param data the first argument of the chart
   * @return a list of lists, each a dataset
   */
  public static IAST chartDatasets(IAST data) {
    for (int i = 1; i < data.size(); i++) {
      if (data.get(i).isList()) {
        // a list among the entries means these are datasets rather than values
        return data;
      }
    }
    return F.List(data);
  }

  /**
   * An evenly spaced subset of the points.
   *
   * @param requested how many to keep, or a value below 1 to keep them all
   */
  private IAST meshSubset(IAST points, int requested) {
    int total = points.argSize();
    if (requested <= 0 || requested >= total) {
      return points;
    }
    IASTAppendable subset = F.ListAlloc(requested);
    for (int i = 0; i < requested; i++) {
      int index = 1 + (int) Math.round((double) i * (total - 1) / Math.max(1, requested - 1));
      subset.append(points.get(Math.min(total, index)));
    }
    return subset;
  }

  public double[] boundingBox() {
    return boundingbox;
  }

  /**
   * The x range and the automatic y range of the curves before they were cut at the
   * <code>PlotRange</code>, or <code>null</code>.
   */
  private double[][] uncutRange = null;

  public double[][] uncutRange() {
    return uncutRange;
  }

  public void setUncutRange(double[][] range) {
    this.uncutRange = range;
  }

  public IExpr chartLegends() {
    return chartLegends;
  }

  public GraphicsOptions copy() {
    GraphicsOptions graphicsOptions = new GraphicsOptions(EvalEngine.get());
    graphicsOptions.boundingbox = new double[] {this.boundingbox[0], this.boundingbox[1],
        this.boundingbox[2], this.boundingbox[3]};
    graphicsOptions.axes = this.axes;
    graphicsOptions.axesLabel = this.axesLabel;
    graphicsOptions.boundingbox = new double[boundingbox.length];
    System.arraycopy(this.boundingbox, 0, graphicsOptions.boundingbox, 0, boundingbox.length);
    graphicsOptions.colorIndex = this.colorIndex;
    graphicsOptions.curveGroups = this.curveGroups;
    graphicsOptions.filling = this.filling;
    graphicsOptions.callAST = this.callAST;
    graphicsOptions.fontSize = this.fontSize;
    graphicsOptions.frame = this.frame;
    graphicsOptions.joined = this.joined;
    graphicsOptions.opacity = this.opacity;
    graphicsOptions.options = this.options;
    graphicsOptions.rgbColor = this.rgbColor;
    graphicsOptions.pointSize = this.pointSize;
    graphicsOptions.plotLabel = this.plotLabel;
    graphicsOptions.plotLegends = this.plotLegends;
    graphicsOptions.thickness = this.thickness;
    graphicsOptions.xFunction = this.xFunction;
    graphicsOptions.yFunction = this.yFunction;
    graphicsOptions.optionRules = optionRules.copyAppendable();
    graphicsOptions.aspectRatio = this.aspectRatio;
    graphicsOptions.dataRange = this.dataRange;
    graphicsOptions.chartLegends = this.chartLegends;
    graphicsOptions.plotMarkers = this.plotMarkers;
    graphicsOptions.sampledCurve = this.sampledCurve;
    graphicsOptions.mesh = this.mesh;
    graphicsOptions.evenMesh = this.evenMesh;
    graphicsOptions.meshRange = this.meshRange;
    graphicsOptions.colorFunction = this.colorFunction;
    graphicsOptions.colorFunctionScaling = this.colorFunctionScaling;
    graphicsOptions.colorFamily = this.colorFamily;
    graphicsOptions.colorRange = this.colorRange.clone();
    graphicsOptions.colorExtras = this.colorExtras;
    // shared rather than copied: the records belong to the points, and a copy of the options
    // still paints the very same points
    graphicsOptions.pointParameters = this.pointParameters;
    graphicsOptions.curveThickness = this.curveThickness;
    graphicsOptions.curveStyleLead = this.curveStyleLead;
    graphicsOptions.plotPalette = this.plotPalette;
    graphicsOptions.interpolationOrder = this.interpolationOrder;
    // read once from the call and never changed afterwards, so the copy may share them; Plot
    // hands its Graphics a copy, which without this lost them
    graphicsOptions.passThroughRules = this.passThroughRules;
    return graphicsOptions;
  }

  public IExpr filling() {
    return filling;
  }

  public IExpr fillingStyle() {
    return fillingStyle;
  }

  /** The call a plot was made with, or {@code null}. */
  public IAST callAST() {
    return callAST;
  }

  public int fontSize() {
    return fontSize;
  }

  public int getColorIndex() {
    return colorIndex;
  }


  public boolean graphics2DAxes(ObjectNode axes) {
    // OptionArgs options = options();

    ArrayNode scalingArray = null;
    IExpr scalingFunctions = options.getOption(S.$Scaling);
    if (!scalingFunctions.isPresent()) {
      // a Graphics built by a plot carries its scaling under Method
      scalingFunctions = scalingFromMethod(options.getOption(S.Method));
    }
    if (scalingFunctions.isPresent()) {
      if (scalingFunctions.isList1()) {
        scalingArray = GraphicsOptions.jsonObjectMapper().createArrayNode();
        setXFunction(GraphicsOptions.getScaling(scalingArray, scalingFunctions.first()));
        scalingArray.add("none");
        setYFunction(y -> y);
      } else if (scalingFunctions.isList2()) {
        scalingArray = GraphicsOptions.jsonObjectMapper().createArrayNode();
        setXFunction(GraphicsOptions.getScaling(scalingArray, scalingFunctions.first()));
        setYFunction(GraphicsOptions.getScaling(scalingArray, scalingFunctions.second()));
      } else if (!scalingFunctions.isList()) {
        scalingArray = GraphicsOptions.jsonObjectMapper().createArrayNode();
        scalingArray.add("none");
        setXFunction(x -> x);
        setYFunction(GraphicsOptions.getScaling(scalingArray, scalingFunctions));
      } else {
        return false;
      }
    }

    ObjectNode g = GraphicsOptions.jsonObjectMapper().createObjectNode();
    IExpr axesOptions = this.axes; // options.getOption(S.Axes);
    if (!axesOptions.isPresent()) {
      axesOptions = S.False;
    }
    if (axesOptions.isList2()) {
      IExpr a1 = axesOptions.first();
      IExpr a2 = axesOptions.second();
      hasAxesJSON(g, a1, a2);
    } else if (axesOptions.isTrue()) {
      hasAxesJSON(g, S.True, S.True);
    } else if (axesOptions.isFalse()) {
      hasAxesJSON(g, S.False, S.False);
    } else {
      return false;
    }

    if (scalingArray != null) {
      g.set("scaling", scalingArray);
    }
    axes.set("axes", g);
    return true;
  }

  public IAST getListOfRules() {
    IASTAppendable rules = F.ListAlloc(32);
    // Explicit fields take precedence
    rules.append(F.Rule(S.Axes, axes));
    rules.append(F.Rule(S.AxesLabel, axesLabel));
    rules.append(F.Rule(S.PlotLabel, plotLabel));
    rules.append(F.Rule(S.PlotLegends, plotLegends));
    rules.append(F.Rule(S.Filling, filling));
    rules.append(F.Rule(S.AspectRatio, aspectRatio));

    if (optionRules.isPresent()) {
      for (int i = 1; i < optionRules.size(); i++) {
        IExpr rule = optionRules.get(i);
        if (rule.isRuleAST()) {
          IExpr key = ((IAST) rule).arg1();
          // Filter out keys we already added explicitly to avoid overriding with defaults
          if (key == S.Axes || key == S.AxesLabel || key == S.PlotLabel || key == S.PlotLegends
              || key == S.Filling || key == S.AspectRatio) {
            continue;
          }
        }
        rules.append(rule);
      }
    }
    return rules;
  }

  /**
   * <code>Graphics(content, rules...)</code> with the rules of {@link #getGraphicsRules()}.
   */
  public IASTAppendable graphics(IExpr content) {
    final IAST rules = getGraphicsRules();
    final IASTAppendable result = F.ast(S.Graphics, rules.argSize() + 1);
    result.append(content);
    result.appendArgs(rules);
    return result;
  }

  /**
   * The options a plot hands on to the <code>Graphics</code> it builds: {@link #getListOfRules()}
   * without the plot's own options left at a value that says nothing.
   *
   * <p>
   * <code>PlotLegends</code>, <code>Filling</code>, <code>JSForm</code> and the others are options
   * of the plot function, not of <code>Graphics</code>; at their neutral value the picture is the
   * same with or without them, and a front end which reads the options of the <code>Graphics</code>
   * (the WLJS notebook does) is handed names it does not know. A value which does say something is
   * kept, because the SVG renderer reads it. <code>$Scaling</code> is always kept: it is how the
   * renderer tells a plot's data from coordinates written by hand.
   */
  public IAST getGraphicsRules() {
    IAST rules = getListOfRules();
    boolean hasLegend = false;
    boolean hasPlotStyle = false;
    boolean joined = false;
    for (IExpr rule : rules) {
      if (rule.isRuleAST()) {
        IExpr key = ((IAST) rule).arg1();
        IExpr value = ((IAST) rule).arg2();
        if (key == S.PlotLegends && !value.isNone()) {
          hasLegend = true;
        } else if (key == S.PlotStyle && value.isPresent() && !value.isNone()
            && !value.isAutomatic()) {
          hasPlotStyle = true;
        } else if (key == S.Joined) {
          joined = value.isTrue();
        }
      }
    }
    IASTAppendable result = F.ListAlloc(rules.size());
    IASTAppendable method = F.ListAlloc();
    for (IExpr rule : rules) {
      if (!rule.isRuleAST()) {
        result.append(rule);
        continue;
      }
      IExpr key = ((IAST) rule).arg1();
      IExpr value = ((IAST) rule).arg2();
      if (key == S.$Scaling) {
        method.append(F.Rule(F.stringx(METHOD_SCALING), encodeScaling(value)));
        continue;
      }
      if (key == S.Ticks && value.isFalse()) {
        // no ticks on either axis, as empty tick lists
        result.append(F.Rule(S.Ticks, F.list(F.CEmptyList, F.CEmptyList)));
        continue;
      }
      if (key == S.Ticks && value.isAutomatic()) {
        // one setting for each axis: a front end that reads a
        // pair and nothing else (the WLJS notebook does) left the vertical axis unlabelled
        result.append(F.Rule(S.Ticks, F.list(S.Automatic, S.Automatic)));
        continue;
      }
      if (key == S.JSForm || key == S.Filling || key == S.FillingStyle || key == S.PlotLabels
          || key == S.ChartLegends || key == S.DataRange) {
        // options of the plot function, already applied to the primitives it drew; nothing reads
        // them off the Graphics, and a front end which packs its options knows none of them
        continue;
      }
      if (key == S.PlotLegends) {
        // kept as it stands for legended(), which turns it into Legended[..., legend]
        if (!value.isNone()) {
          IExpr themed = hasPlotStyle ? F.NIL : themeLegend(value, joined);
          result.append(themed.isPresent() ? F.Rule(S.PlotLegends, themed) : rule);
        }
        continue;
      }
      if (key == S.PlotStyle || key == S.Joined) {
        if (value.isNone() || (key == S.Joined && !hasLegend)) {
          continue;
        }
        // read by Symja's own renderer (the legend and its swatches), unknown to a front end:
        // handed on under Method, as a string, which every front end can carry
        method.append(F.Rule(F.stringx(key.toString()),
            F.stringx(org.matheclipse.core.expression.WMACompress.compress(value))));
        continue;
      }
      result.append(rule);
    }
    if (passThroughRules.isPresent()) {
      result.appendArgs(passThroughRules);
    }
    if (method.argSize() > 0) {
      addToMethod(result, method);
    }
    return result;
  }

  /**
   * The picture a plot hands back: <code>graphics</code> itself, or
   * <code>Legended[graphics, legend]</code> when it has a legend.
   *
   * <p>
   * <code>PlotLegends</code>, <code>PlotStyle</code> and <code>Joined</code> are options of the
   * plot functions, not of <code>Graphics</code>: a front end which packs the options of a
   * <code>Graphics</code> (the WLJS notebook does) knows none of them, and a legend it can show
   * only as a <code>Legended</code> wrapper. A list of labels becomes a <code>LineLegend</code>
   * (curves) or a <code>PointLegend</code> (points) coloured the way the plot coloured its data; a
   * <code>BarLegend</code> is written in the following form
   * <code>BarLegend[{colorFunction, {min, max}}]</code>. On a two dimensional picture
   * <code>PlotStyle</code> and <code>Joined</code> still matter to Symja's own renderer, so they
   * travel under <code>Method</code>, like the ones a plot hands on itself; nothing reads them off
   * a <code>Graphics3D</code>.
   */
  public static IAST legended(IAST graphics) {
    return legended(graphics, false);
  }

  /**
   * @param singleCurve whether the plot has only one curve, so that a list of styles is the style of
   *        this curve
   */
  public static IAST legended(IAST graphics, boolean singleCurve) {
    if (graphics.argSize() < 1) {
      return graphics;
    }
    boolean hasPlotOption = false;
    for (int i = 2; i < graphics.size(); i++) {
      IExpr arg = graphics.get(i);
      if (arg.isRuleAST() && (arg.first() == S.PlotLegends || arg.first() == S.PlotStyle
          || arg.first() == S.Joined)) {
        hasPlotOption = true;
      }
    }
    if (!hasPlotOption) {
      return graphics;
    }
    boolean is3D = graphics.isAST(S.Graphics3D);
    IExpr legendSpec = F.NIL;
    IExpr plainStyle = F.NIL;
    IExpr plainJoined = F.NIL;
    IExpr method = F.NIL;
    IASTAppendable cleaned = F.ast(graphics.head(), graphics.size());
    cleaned.append(graphics.arg1());
    for (int i = 2; i < graphics.size(); i++) {
      IExpr arg = graphics.get(i);
      if (arg.isRuleAST()) {
        IExpr key = arg.first();
        if (key == S.PlotLegends) {
          legendSpec = arg.second();
          continue;
        }
        if (key == S.PlotStyle) {
          plainStyle = arg.second();
          continue;
        }
        if (key == S.Joined) {
          plainJoined = arg.second();
          continue;
        }
        if (key == S.Method) {
          method = arg.second();
        }
      }
      cleaned.append(arg);
    }
    IExpr plotStyle =
        plainStyle.isPresent() ? plainStyle : plotOptionFromMethod(method, S.PlotStyle);
    IExpr joined = plainJoined.isPresent() ? plainJoined : plotOptionFromMethod(method, S.Joined);
    if (!is3D) {
      IASTAppendable entries = F.ListAlloc();
      if (plainStyle.isPresent() && !plainStyle.isNone()) {
        entries.append(F.Rule(F.stringx(S.PlotStyle.toString()),
            F.stringx(org.matheclipse.core.expression.WMACompress.compress(plainStyle))));
      }
      if (plainJoined.isPresent()) {
        entries.append(F.Rule(F.stringx(S.Joined.toString()),
            F.stringx(org.matheclipse.core.expression.WMACompress.compress(plainJoined))));
      }
      if (entries.argSize() > 0) {
        addToMethod(cleaned, entries);
      }
    }
    IExpr legend = toLegend(legendSpec, plotStyle, joined.isTrue(), singleCurve);
    return legend.isPresent() ? F.binaryAST2(S.Legended, cleaned, legend) : cleaned;
  }

  /**
   * The legend for a <code>PlotLegends</code> setting, or {@link F#NIL} when it asks for no legend
   * Symja draws.
   */
  private static IExpr toLegend(IExpr spec, IExpr plotStyle, boolean joined,
      boolean singleCurve) {
    if (spec.isNIL() || spec.isNone() || spec.isFalse() || spec.isTrue() || spec == S.Automatic) {
      return F.NIL;
    }
    if (spec.isAST(S.Placed) && spec.argSize() >= 1) {
      // a placement the caller asked for is kept, around the legend it places
      IExpr inner = toLegend(spec.first(), plotStyle, joined, singleCurve);
      return inner.isPresent() ? ((IAST) spec).setAtCopy(1, bareLegend(inner)) : F.NIL;
    }
    IExpr legend;
    if (spec.isList() && spec.argSize() > 0) {
      IAST labels = (IAST) spec;
      IAST style = F.CEmptyList;
      if (plotStyle.isPresent() && !plotStyle.isNone()) {
        // the whole list may be the style of a single curve; several labels take one entry each
        final boolean wholeList = singleCurve && labels.argSize() == 1
            && curvePlotStyle(plotStyle, 0, 1).equals(plotStyle);
        style = plotStyle.isList() && !wholeList ? (IAST) plotStyle : F.list(plotStyle);
      }
      IASTAppendable colors = F.ListAlloc(labels.argSize());
      for (int i = 0; i < labels.argSize(); i++) {
        colors.append(plotStyleColorExpr(i, style));
      }
      legend = F.binaryAST2(joined ? S.LineLegend : S.PointLegend, colors, labels);
    } else if (spec.isAST(S.LineLegend) || spec.isAST(S.PointLegend)
        || spec.isAST(S.SwatchLegend)) {
      legend = spec;
    } else if (spec.isAST(S.BarLegend)) {
      legend = spec.argSize() == 2 && spec.second().isList()
          ? F.unaryAST1(S.BarLegend, F.list(spec.first(), spec.second()))
          : spec;
    } else {
      return F.NIL;
    }
    // a legend is placed after the plot unless the caller placed it
    return F.binaryAST2(S.Placed, legend, S.After);
  }

  /**
   * The legend of a <code>Legended</code> without its placement: <code>Placed(legend, pos)</code>
   * is <code>legend</code>, and the list of legends <code>Show</code> combines, nested as deep as
   * the <code>Show</code> calls were, is the list of the bare legends.
   */
  public static IExpr bareLegend(IExpr legend) {
    if (legend.isAST(S.Placed) && legend.argSize() >= 1) {
      return bareLegend(legend.first());
    }
    if (legend.isList()) {
      return ((IAST) legend).map(GraphicsOptions::bareLegend, 1);
    }
    return legend;
  }

  /**
   * One legend for the list of legends <code>Show</code> keeps of the graphics it combines: the
   * entries of every <code>LineLegend</code>, <code>PointLegend</code> and
   * <code>SwatchLegend</code> one after the other, each with its own colour, when they are all of
   * one kind. Legends of different kinds - lines and points, a <code>BarLegend</code> beside
   * them - stay a list, which is drawn as legends one below the other; anything which is no list
   * of legends is returned as it is.
   */
  public static IExpr mergeLegends(IExpr legends) {
    if (!legends.isList() || legends.argSize() == 0 || !isLegend(legends.first())) {
      return legends;
    }
    IAST list = (IAST) legends;
    if (list.argSize() == 1) {
      return list.arg1();
    }
    IASTAppendable colors = F.ListAlloc();
    IASTAppendable labels = F.ListAlloc();
    for (IExpr legend : list) {
      if (!isLegend(legend)) {
        return list.arg1();
      }
    }
    for (IExpr legend : list) {
      if (legend.head() != list.arg1().head() || !isEntryLegend(legend) || legend.argSize() < 2
          || !legend.first().isList() || !legend.second().isList()) {
        // legends which cannot be one are drawn one below the other
        return list;
      }
      IAST legendColors = (IAST) legend.first();
      IAST legendLabels = (IAST) legend.second();
      for (int i = 1; i < legendLabels.size(); i++) {
        if (i >= legendColors.size()) {
          // an entry without a colour of its own: the legends are drawn one below the other
          return list;
        }
        colors.append(legendColors.get(i));
        labels.append(legendLabels.get(i));
      }
    }
    return F.binaryAST2(list.arg1().head(), colors, labels);
  }

  private static boolean isLegend(IExpr expr) {
    return isEntryLegend(expr) || expr.isAST(S.BarLegend);
  }

  /** A legend with one entry per curve, point set or area. */
  private static boolean isEntryLegend(IExpr expr) {
    return expr.isAST(S.LineLegend) || expr.isAST(S.PointLegend) || expr.isAST(S.SwatchLegend);
  }

  /** The key under <code>Method</code> which carries a plot's axis scaling. */
  private static final String METHOD_SCALING = "Scaling";

  /**
   * How close to <code>0</code>, as a fraction of its span, the automatic range of a function plot
   * may stop and still be extended to <code>0</code>.
   */
  private static final double PLOT_ZERO_REACH = 0.1228;

  /**
   * Extend the automatic range <code>{min, max}</code> of a function plot to <code>0</code> when its
   * nearer end lies within {@link #PLOT_ZERO_REACH} of its span from it: <code>Plot(a + x, {x, 0,
   * 1})</code> ranges from <code>0</code> for <code>a = 0.12</code> and from <code>a</code> for
   * <code>a = 0.13</code>, on either side of the axis.
   *
   * @param range the range, changed in place
   */
  public static void reachToZero(double[] range) {
    double span = range[1] - range[0];
    if (!Double.isFinite(span) || span <= 0.0) {
      return;
    }
    if (range[0] > 0.0 && range[0] < PLOT_ZERO_REACH * span) {
      range[0] = 0.0;
    } else if (range[1] < 0.0 && -range[1] < PLOT_ZERO_REACH * span) {
      range[1] = 0.0;
    }
  }

  /**
   * Hand on under <code>Method -> {...}</code> what a plot's <code>Graphics</code> has to carry for
   * Symja's own renderer but a front end does not know as an option: the axis scaling, the legend
   * and the plot style.
   *
   * <p>
   * The scaling is also what tells the SVG renderer that the picture came from a plot (see
   * {@link org.matheclipse.core.graphics.svg.GraphicsOptions2D#plotGenerated}). As options of their
   * own - <code>$Scaling</code>, <code>PlotLegends</code>, <code>PlotStyle</code> - they could not
   * travel: a front end which packs the options of a <code>Graphics</code> knows no such symbols,
   * and the WLJS notebook reported an error under every such plot. <code>Method</code> is a
   * <code>Graphics</code> option everywhere, an unknown key inside it is ignored, and the values
   * are written with strings only so that nothing in them needs a definition.
   */
  private static void addToMethod(IASTAppendable rules, IAST entries) {
    for (int i = 1; i < rules.size(); i++) {
      IExpr rule = rules.get(i);
      if (rule.isRuleAST() && rule.first() == S.Method && rule.second().isList()) {
        IASTAppendable merged = ((IAST) rule.second()).copyAppendable();
        merged.appendArgs(entries);
        rules.set(i, F.Rule(S.Method, merged));
        return;
      }
    }
    rules.append(F.Rule(S.Method, entries));
  }

  /**
   * The value a plot handed on under <code>Method</code> for <code>option</code> - one of
   * <code>PlotLegends</code>, <code>PlotStyle</code> or <code>Joined</code> - or {@link F#NIL}.
   *
   * @param method the value of a <code>Method</code> option
   */
  public static IExpr plotOptionFromMethod(IExpr method, ISymbol option) {
    if (method != null && method.isList()) {
      String name = option.toString();
      for (IExpr rule : (IAST) method) {
        if (rule.isRuleAST() && rule.first().isString(name) && rule.second().isString()) {
          IExpr value = org.matheclipse.core.expression.WMACompress
              .uncompress(rule.second().toString(), org.matheclipse.core.eval.EvalEngine.get());
          return value == null ? F.NIL : value;
        }
      }
    }
    return F.NIL;
  }

  private static IExpr encodeScaling(IExpr scaling) {
    if (scaling.isList()) {
      return ((IAST) scaling).map(GraphicsOptions::encodeScaling);
    }
    return scaling.isSymbol() ? F.stringx(scaling.toString()) : scaling;
  }

  private static IExpr decodeScaling(IExpr scaling) {
    if (scaling.isList()) {
      return ((IAST) scaling).map(GraphicsOptions::decodeScaling);
    }
    if (scaling.isString()) {
      String name = scaling.toString();
      if (name.equals("None")) {
        return S.None;
      }
      if (name.equals("Automatic")) {
        return S.Automatic;
      }
    }
    return scaling;
  }

  /**
   * The axis scaling a plot left under <code>Method</code>, in the shape the <code>$Scaling</code>
   * option has - or {@link F#NIL} when there is none.
   *
   * @param method the value of a <code>Method</code> option
   */
  public static IExpr scalingFromMethod(IExpr method) {
    if (method != null && method.isList()) {
      for (IExpr rule : (IAST) method) {
        if (rule.isRuleAST() && rule.first().isString(METHOD_SCALING)) {
          return decodeScaling(rule.second());
        }
      }
    }
    return F.NIL;
  }

  private static void hasAxesJSON(ObjectNode g, IExpr a1, IExpr a2) {
    ArrayNode an = GraphicsOptions.jsonObjectMapper().createArrayNode();
    if (a1.isTrue()) {
      an.add(true);
    } else {
      an.add(false);
    }
    if (a2.isTrue()) {
      an.add(true);
    } else {
      an.add(false);
    }
    g.set("hasaxes", an);
  }

  public void graphics2DFilling(ArrayNode arrayNode, OptionArgs options) {
    IExpr filling = options.getOption(S.Filling);
    if (filling.isPresent()) {
      ObjectNode g = GraphicsOptions.jsonObjectMapper().createObjectNode();
      g.put("option", "filling");
      // if (filling.isNone()) {
      // g.put("value", "none");
      // } else
      if (filling == S.Axis) {
        g.put("value", "axis");
      } else if (filling == S.Top) {
        g.put("value", "top");
      } else if (filling == S.Bottom) {
        g.put("value", "bottom");
      } else {
        return;
      }
      arrayNode.add(g);
    }
  }

  public int incColorIndex() {
    if (PLOT_COLORS.length - 1 == colorIndex) {
      colorIndex = 1;
      return PLOT_COLORS.length - 1;
    }
    return colorIndex++;
  }

  public static int incColorIndex(int colorIndex) {
    if (PLOT_COLORS.length - 1 == colorIndex) {
      colorIndex = 1;
      return PLOT_COLORS.length - 1;
    }
    return ++colorIndex;
  }

  public boolean isJoined() {
    return joined;
  }


  public double opacity() {
    return opacity;
  }

  @Deprecated
  public OptionArgs options() {
    return options;
  }

  public IExpr aspectRatio() {
    return aspectRatio;
  }

  public IExpr axes() {
    return axes;
  }

  public IExpr frame() {
    return frame;
  }

  public IExpr axesLabel() {
    return axesLabel;
  }

  public IExpr plotLabel() {
    return plotLabel;
  }

  public IExpr plotLegends() {
    return plotLegends;
  }

  public IExpr plotRange() {
    return plotRange;
  }

  /**
   * Create <code>PlotRange->{{x1,x2},{y1,y2}}</code> rule from bounding box.
   * 
   */
  public IAST createPlotRangeFromBoundingBox() {
    return F.Rule(S.PlotRange, F.List(F.List(F.num(boundingbox[0]), F.num(boundingbox[1])),
        F.List(F.num(boundingbox[2]), F.num(boundingbox[3]))));
  }

  public IAST point(double x, double y) {
    return F.List(F.num(x), F.num(y));
  }

  /**
   * The parameter each sampled point was drawn at, for the plots that have one.
   *
   * <p>
   * A parametric curve is handed to the painter as a bare list of coordinates, and its parameter
   * cannot be recovered from those: the same point may be reached at two parameters, and the list
   * is broken into polylines wherever the curve has no value, so counting from the start of one
   * does not give it either. The sampler therefore records the parameter of each point it makes,
   * and every step that rebuilds a point carries the record across, which is what lets
   * {@code ColorFunction -> (Hue(#3)&)} colour a parametric curve by where it is along itself.
   *
   * <p>
   * Keyed by identity: two points at the same coordinates are still two samples, at two parameters.
   * The map lives as long as the options object, which is one plot.
   */
  private java.util.Map<IExpr, double[]> pointParameters = null;

  /**
   * A sampled point of a parametric curve, remembered along with the parameters it was drawn at.
   *
   * @param parameters the parameter values, in the order the family declares them after
   *        {@code x, y}
   */
  public IAST parametricPoint(double x, double y, double... parameters) {
    IAST point = point(x, y);
    if (pointParameters == null) {
      pointParameters = new java.util.IdentityHashMap<>();
    }
    pointParameters.put(point, parameters.clone());
    return point;
  }

  /**
   * Carry the record of a point across to the point that replaced it.
   *
   * <p>
   * A scaling function or a unit conversion rebuilds a point rather than editing it, so without
   * this the parameter would be lost between the sampler and the painter.
   */
  public void carryPointParameters(IExpr from, IExpr to) {
    if (pointParameters != null && from != to) {
      double[] parameters = pointParameters.get(from);
      if (parameters != null) {
        pointParameters.put(to, parameters);
      }
    }
  }

  /** The parameters a point was drawn at, or {@code null} when nothing recorded any. */
  public double[] pointParameters(IExpr point) {
    return pointParameters == null ? null : pointParameters.get(point);
  }

  public double pointSize() {
    return pointSize;
  }

  public double pointSize(IAST pointSizeAST) {
    if (pointSizeAST.isAST(S.PointSize, 2)) {
      IExpr arg1 = pointSizeAST.arg1();
      if (arg1 == S.Large) {
        pointSize = LARGE_POINTSIZE;
      } else if (arg1 == S.Medium) {
        pointSize = MEDIUM_POINTSIZE;
      } else if (arg1 == S.Small) {
        pointSize = SMALL_POINTSIZE;
      } else if (arg1 == S.Tiny) {
        pointSize = TINY_POINTSIZE;
      } else {
        double size = arg1.evalfNaN();
        pointSize = Double.isNaN(size) ? MEDIUM_POINTSIZE : size;
      }
    }
    return pointSize;
  }

  public void setAxes(IExpr axes) {
    this.axes = axes;
  }

  public void setFrame(IExpr frame) {
    this.frame = frame;
  }

  public void setAxesLabel(IExpr axesLabel) {
    this.axesLabel = axesLabel;
  }

  /**
   * {@code AxesLabel -> Automatic} as the names of what was plotted.
   *
   * <p>
   * Only the plot knows them, so it resolves the option here rather than leaving {@code Automatic}
   * for the renderer, which has nothing to derive a name from and used to draw the symbol itself. A
   * setting the caller wrote out is left alone, and so is the {@code None} default - this fires
   * only for a plot that was actually asked for automatic labels.
   *
   * @param xLabel the name of the horizontal axis, {@link F#NIL} to leave it unlabelled
   * @param yLabel the name of the vertical axis, {@link F#NIL} to leave it unlabelled
   */
  public void resolveAutomaticAxesLabel(IExpr xLabel, IExpr yLabel) {
    if (!axesLabel.isAutomatic()) {
      return;
    }
    setAxesLabel(F.List(xLabel != null && xLabel.isPresent() ? xLabel : S.None,
        yLabel != null && yLabel.isPresent() ? yLabel : S.None));
  }

  public void setBoundingBox(double[] boundingbox) {
    this.boundingbox = boundingbox;
  }

  public void setBoundingBoxScaled(double[] boundingbox) {
    // first do all evaluations, so if one of them isn't numeric no value is changed
    double x0 = xFunction.apply(F.num(boundingbox[0])).evalfNaN();
    double x1 = xFunction.apply(F.num(boundingbox[1])).evalfNaN();
    double y0 = yFunction.apply(F.num(boundingbox[2])).evalfNaN();
    double y1 = yFunction.apply(F.num(boundingbox[3])).evalfNaN();
    if (Double.isNaN(x0) || Double.isNaN(x1) || Double.isNaN(y0) || Double.isNaN(y1)) {
      return;
    }
    if (x0 < this.boundingbox[0]) {
      this.boundingbox[0] = x0;
    }
    if (x1 > this.boundingbox[1]) {
      this.boundingbox[1] = x1;
    }
    if (y0 < this.boundingbox[2]) {
      this.boundingbox[2] = y0;
    }
    if (y1 > this.boundingbox[3]) {
      this.boundingbox[3] = y1;
    }
  }

  public void setBoundingBoxScaled(double x, double y) {
    // first do all evaluations, so if one of them isn't numeric no value is changed
    double xValue = xFunction.apply(F.num(x)).evalfNaN();
    double yValue = yFunction.apply(F.num(y)).evalfNaN();
    if (Double.isNaN(xValue) || Double.isNaN(yValue)) {
      return;
    }
    if (xValue < this.boundingbox[0]) {
      this.boundingbox[0] = xValue;
    }
    if (xValue > this.boundingbox[1]) {
      this.boundingbox[1] = xValue;
    }

    if (yValue < this.boundingbox[2]) {
      this.boundingbox[2] = yValue;
    }
    if (yValue > this.boundingbox[3]) {
      this.boundingbox[3] = yValue;
    }
  }

  public void setColor(ObjectNode json) {
    if (rgbColor.isPresent()) {
      if (rgbColor.isAST(S.RGBColor, 4, 5)) {
        double red = rgbColor.arg1().toDoubleDefault(0.0);
        double green = rgbColor.arg2().toDoubleDefault(0.0);
        double blue = rgbColor.arg3().toDoubleDefault(0.0);
        setColor(json, red, green, blue);
        //
        return;
      } else if (rgbColor.isAST(S.RGBColor, 1) && rgbColor.arg1().isList3()) {
        IAST list = (IAST) rgbColor.arg1();
        double red = list.arg1().toDoubleDefault(0.0);
        double green = list.arg2().toDoubleDefault(0.0);
        double blue = list.arg3().toDoubleDefault(0.0);
        setColor(json, red, green, blue);
        return;
      }
    }
    // black
    setColor(json, 0.0, 0.0, 0.0);
  }

  public void setFontSize(int fontSize) {
    this.fontSize = fontSize;
  }

  public void setJoined(boolean joined) {
    this.joined = joined;
  }

  public void setOpacity(double opacity) {
    this.opacity = opacity;
  }

  @Deprecated
  public void setOptions(OptionArgs options) {
    this.options = options;
  }

  public void setPlotLabel(IExpr plotLabel) {
    this.plotLabel = plotLabel;
  }

  public void setChartLegends(IExpr chartLegends) {
    this.chartLegends = chartLegends;
  }

  public void setPlotLegends(IExpr plotLegends) {
    this.plotLegends = plotLegends;
  }

  public void setPointSize(double pointSize) {
    this.pointSize = pointSize;
  }


  public void setRGBColor(IAST color) {
    if (color.isPresent()) {
      if (color.isAST(S.RGBColor, 4, 5)) {
        double red = color.arg1().toDoubleDefault(0.0);
        double green = color.arg2().toDoubleDefault(0.0);
        double blue = color.arg3().toDoubleDefault(0.0);
        rgbColor = F.RGBColor(red, green, blue);
        if (color.argSize() == 4) {
          opacity = color.arg4().toDoubleDefault(1.0);
        }
        return;
      } else if (color.isAST(S.RGBColor, 1) && color.arg1().isList3()) {
        IAST list = (IAST) color.arg1();
        double red = list.arg1().toDoubleDefault(0.0);
        double green = list.arg2().toDoubleDefault(0.0);
        double blue = list.arg3().toDoubleDefault(0.0);
        rgbColor = F.RGBColor(red, green, blue);
        return;
      }
    }
    // black
    rgbColor = F.RGBColor(0.0, 0.0, 0.0);
  }

  public void setScalingFunctions(IExpr[] options) {
    IExpr scalingFunctions = options[GraphicsOptions.X_$SCALING];
    if (scalingFunctions.isPresent())
      setScalingFunctions(scalingFunctions);
  }

  // public void setScalingFunctions(IExpr scalingFunctions) {
  // if (scalingFunctions.isList1()) {
  // setXFunction(getScaling(scalingFunctions.first()));
  // setYFunction(y -> y);
  // } else if (scalingFunctions.isList2()) {
  // setXFunction(getScaling(scalingFunctions.first()));
  // setYFunction(getScaling(scalingFunctions.second()));
  // } else if (!scalingFunctions.isList()) {
  // setXFunction(x -> x);
  // setYFunction(getScaling(scalingFunctions));
  // }
  // }

  public void setScalingFunctions(IExpr scalingFunctions) {
    if (scalingFunctions.isList1()) {
      setXScale(scalingStr(scalingFunctions.first()));
      setXFunction(getScaling(scalingFunctions.first()));
      setYScale("Linear");
      setYFunction(y -> y);
    } else if (scalingFunctions.isList2()) {
      setXScale(scalingStr(scalingFunctions.first()));
      setYScale(scalingStr(scalingFunctions.second()));
      setXFunction(getScaling(scalingFunctions.first()));
      setYFunction(getScaling(scalingFunctions.second()));
    } else if (!scalingFunctions.isList()) {
      setXScale("Linear");
      setXFunction(x -> x);
      setYScale(scalingStr(scalingFunctions));
      setYFunction(getScaling(scalingFunctions));
    }
  }

  private String scalingStr(IExpr scale) {
    if (scale.isString()) {
      String s = scale.toString();
      if (s.equals("Log") || s.equals("Log10") || s.equals("Log2"))
        return s;
    }
    return "Linear";
  }

  public void setFilling(IExpr filling) {
    this.filling = filling;
  }

  public void setFillingStyle(IExpr fillingStyle) {
    this.fillingStyle = fillingStyle;
  }

  public void setCallAST(IAST callAST) {
    this.callAST = callAST;
  }

  public void setAspectRatio(IExpr aspectRatio) {
    this.aspectRatio = aspectRatio;
  }

  /** Stroke width of a plotted curve, which {@code PlotTheme} may change. */
  private double curveThickness = PLOT_THICKNESS;

  /**
   * The parts in front of the colour of a curve's default style, see
   * {@link #setCurveStyleLead}.
   */
  private IAST curveStyleLead = F.CEmptyList;

  /** The colour cycle of the curves, which {@code PlotTheme} may change. */
  private double[][] plotPalette = PLOT_COLOR_VALUES;

  /** Stroke width of a plotted curve, in printer's points. */
  public double curveThickness() {
    return curveThickness;
  }

  public void setCurveThickness(double curveThickness) {
    this.curveThickness = curveThickness;
  }

  public void setThickness(double thickness) {
    this.thickness = thickness;
  }

  public void setXFunction(Function<IExpr, IExpr> xFunction) {
    this.xFunction = xFunction;
  }

  public void setXScale(String xScale) {
    this.xScale = xScale;
  }

  public void setYFunction(Function<IExpr, IExpr> yFunction) {
    this.yFunction = yFunction;
  }

  public void setYScale(String yScale) {
    this.yScale = yScale;
  }

  public double thickness() {
    return thickness;
  }

  public Function<IExpr, IExpr> xFunction() {
    return xFunction;
  }

  public String xScale() {
    return xScale;
  }

  public Function<IExpr, IExpr> yFunction() {
    return yFunction;
  }

  public String yScale() {
    return yScale;
  }

  /**
   * The y axis scaling that will actually be emitted.
   *
   * <p>
   * The log plots leave their data linear and declare the scaling as a {@code $Scaling} option rule
   * for the converter to apply. They add that rule late, after {@link #setGraphicOptions} has
   * already reset the {@link #yScale} field from the (still {@code Automatic}) option value, so the
   * field cannot be trusted once the rule is present. Anything that needs to know whether the axis
   * is logarithmic, such as choosing a fill baseline, has to ask here.
   */
  public String effectiveYScale() {
    if (optionRules.isPresent()) {
      for (int i = 1; i < optionRules.size(); i++) {
        IExpr rule = optionRules.get(i);
        if (rule.isRuleAST() && rule.first() == S.$Scaling) {
          IExpr value = ((IAST) rule).second();
          if (value.isList() && ((IAST) value).argSize() >= 2) {
            return ((IAST) value).arg2().toString().replace("\"", "");
          }
          if (value.isString()) {
            return value.toString().replace("\"", "");
          }
        }
      }
    }
    return yScale;
  }

  public void setDataRange(IExpr d) {
    // DataRange -> xmax is DataRange -> {0, xmax}
    this.dataRange = d.isReal() ? F.list(F.C0, d) : d;
  }

  public IExpr dataRange() {
    return dataRange;
  }

  public void setFrameTicks(IExpr t) {
    this.frameTicks = t;
  }

  public IExpr frameTicks() {
    return frameTicks;
  }

  public void setBackground(IExpr b) {
    this.background = b;
  }

  public IExpr background() {
    return background;
  }

  public void setEpilog(IExpr b) {
    this.epilog = b;
  }

  public IExpr epilog() {
    return epilog;
  }

  /**
   * @param optionSymbols the option names the calling plot declares, in the order its evaluator
   *        reads them
   * @param options the values registered for the symbol, positionally matching
   *        {@code optionSymbols}
   */
  public void setGraphicOptions(final IBuiltInSymbol[] optionSymbols, IExpr[] options,
      EvalEngine engine) {
    // A plot whose setUp registers a shorter list than its evaluator reads would otherwise index
    // past the end here. The two are meant to agree; where they do not, fall back to the defaults
    // for the missing tail rather than failing the whole plot.
    if (options.length <= X_EPILOG) {
      readOptionRules(optionSymbols, options);
      return;
    }
    if (!options[X_AXES].isFalse())
      setAxes(options[X_AXES]);
    if (options[X_AXESLABEL] != S.None)
      setAxesLabel(options[X_AXESLABEL]);
    if (options[X_PLOTRANGE] != S.Automatic)
      setPlotRange(options[X_PLOTRANGE]);
    if (options[X_JOINED].isTrue())
      setJoined(true);
    if (options[X_PLOTLEGENDS] != S.None)
      setPlotLegends(options[X_PLOTLEGENDS]);
    if (options[X_PLOTLABEL] != S.None)
      setPlotLabel(options[X_PLOTLABEL]);
    if (options[X_PLOTLABELS] != S.None)
      setPlotLegends(options[X_PLOTLABELS]);
    if (options[X_FILLING] != S.None)
      setFilling(options[X_FILLING]);
    if (options[X_FILLINGSTYLE] != S.Automatic)
      setFillingStyle(options[X_FILLINGSTYLE]);
    if (options[X_ASPECTRATIO] != S.Automatic)
      setAspectRatio(options[X_ASPECTRATIO]);
    if (options[X_FRAME].isTrue())
      setFrame(options[X_FRAME]);
    if (options[X_DATARANGE] != S.Automatic)
      setDataRange(options[X_DATARANGE]);
    if (options[X_CHARTLEGENDS] != S.None)
      setChartLegends(options[X_CHARTLEGENDS]);
    if (options[X_FRAMETICKS] != S.None)
      setFrameTicks(options[X_FRAMETICKS]);
    if (options.length > X_BACKGROUND && options[X_BACKGROUND] != S.None)
      setBackground(options[X_BACKGROUND]);
    if (!options[X_EPILOG].equals(F.CEmptyList))
      setEpilog(options[X_EPILOG]);
    setScalingFunctions(options);
    readOptionRules(optionSymbols, options);
  }

  /**
   * Pair each declared option name with its registered value, stopping at the shorter of the two.
   */
  private void readOptionRules(final IBuiltInSymbol[] optionSymbols, IExpr[] options) {
    int count = Math.min(optionSymbols.length, options.length);
    if (count > 0) {
      optionRules = F.ListAlloc(count);
      for (int i = 0; i < count; i++) {
        optionRules.append(F.Rule(optionSymbols[i], options[i]));
      }
    }
  }

  private void setPlotRange(IExpr expr) {
    plotRange = expr;
  }

  // CPD-OFF per-plot default option tables
  public static IBuiltInSymbol[] contourPlotDefaultOptionKeys() {
    return new IBuiltInSymbol[] {S.JSForm, S.Filling, S.Axes, S.PlotRange, S.$Scaling, S.Joined,
        S.PlotLegends, S.PlotLabel, S.AxesLabel, S.PlotStyle, S.GridLines, S.PlotLabels,
        S.FillingStyle, S.AspectRatio, S.Frame, S.ContourShading, S.ColorFunctionScaling,
        // CPD-ON
        S.ContourStyle, S.Background, S.Epilog, //
        S.ImageSize, S.Ticks, S.AxesOrigin, S.AxesStyle, S.FrameStyle, S.FrameLabel,
        S.GridLinesStyle, S.ImagePadding, S.PlotRangePadding, S.Prolog, S.PlotRangeClipping};
  }

  public static IExpr[] contourPlotDefaultOptionValues(boolean jsForm, boolean joined) {
    return new IExpr[] {jsForm ? S.True : S.False, S.None, S.True, S.Automatic, S.Automatic,
        joined ? S.True : S.False, S.None, S.None, S.None, S.None, S.None, S.None, S.Automatic,
        F.Power(S.GoldenRatio, F.CN1), S.False, S.Automatic, S.True, S.Automatic, S.None,
        F.CEmptyList, //
        S.Automatic, S.Automatic, S.Automatic, S.Automatic, S.Automatic, S.None, S.Automatic,
        S.Automatic, S.Automatic, F.CEmptyList, S.True};
  }

  // CPD-OFF per-plot default option tables
  public static IBuiltInSymbol[] listPlotDefaultOptionKeys() {
    return new IBuiltInSymbol[] {S.JSForm, S.Filling, S.Axes, S.PlotRange, S.$Scaling, S.Joined,
        S.PlotLegends, S.PlotLabel, S.AxesLabel, S.PlotStyle, S.GridLines, S.PlotLabels,
        S.FillingStyle, S.AspectRatio, S.Frame, S.DataRange, S.ChartLegends, S.FrameTicks,
        // CPD-ON
        S.Background, S.Epilog, //
        S.ImageSize, S.Ticks, S.AxesOrigin, S.AxesStyle, S.FrameStyle, S.FrameLabel,
        S.GridLinesStyle, S.ImagePadding, S.PlotRangePadding, S.Prolog, S.PlotRangeClipping};
  }

  public static IExpr[] listPlotDefaultOptionValues(boolean jsForm, boolean joined) {
    return new IExpr[] {jsForm ? S.True : S.False, S.None, S.True, S.All, S.Automatic,
        joined ? S.True : S.False, S.None, S.None, S.None, S.None, S.None, S.None, S.Automatic,
        // FrameTicks is Automatic so that a framed plot is numbered: with the axes off, which is
        // what a frame is usually paired with, the frame is the only thing left to carry the scale
        F.Power(S.GoldenRatio, F.CN1), S.False, S.Automatic, S.None, S.Automatic, S.None,
        F.CEmptyList, //
        // presentation options the converter understands; the defaults are all neutral, so adding
        // them here only makes a user supplied value reach the Graphics that gets rendered
        S.Automatic, S.Automatic, S.Automatic, S.Automatic, S.Automatic, S.None, S.Automatic,
        S.Automatic, S.Automatic, F.CEmptyList, S.True};
  }
}
