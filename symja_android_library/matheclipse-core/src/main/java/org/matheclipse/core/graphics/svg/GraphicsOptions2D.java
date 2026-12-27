package org.matheclipse.core.graphics.svg;

import java.awt.Color;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.graphics.PlotRangePaddingSpec;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.manipulate.Dynamics;

/** The options of a 2D {@code Graphics} expression, parsed into plain fields. */
public final class GraphicsOptions2D {

  public boolean axesX = false;
  public boolean axesY = false;
  public double[] axesOrigin = null;
  public Style2D axesStyle = new Style2D();
  public IExpr axesLabel = null;

  /** Frame edges, in the order left, right, bottom, top. */
  public final boolean[] frame = {false, false, false, false};
  public Style2D frameStyle = new Style2D();
  public IExpr frameLabel = null;
  public IExpr frameTicks = S.Automatic;

  public Style2D globalStyle = new Style2D();

  public IExpr gridLines = null;
  /** The style of the vertical grid lines, at values of x. */
  public Style2D gridLinesStyle = new Style2D();
  /** The style of the horizontal grid lines, at values of y. */
  public Style2D gridLinesStyleY = new Style2D();

  public Color background = null;
  public double aspectRatio = Double.NaN;
  public boolean aspectRatioAutomatic = false;

  public double[] imageSize = {360, 360};
  public boolean imageSizeSet = false;
  public boolean imageSizeHeightSet = false;
  /**
   * Whether the {@code ImageSize} rule gives a width. <code>ImageSize -&gt; {Automatic, h}</code>
   * gives the height alone, the width then follows from the aspect ratio.
   */
  public boolean imageSizeWidthSet = false;
  /** {@code ImageSize -> All}: leave room for the largest item, shown or not. */
  public boolean imageSizeAll = false;
  /**
   * Whether an {@code ImageSize} rule was actually written. {@link #imageSizeSet} cannot say:
   * every top level converter sets it from its constructor before any option is read.
   */
  public boolean imageSizeExplicit = false;
  /** Whether that rule gives a size, which <code>ImageSize -&gt; Automatic</code> does not. */
  public boolean imageSizeGiven = false;

  /**
   * The label a {@code Tooltip} around the whole picture asks for, or {@code null}.
   *
   * <p>
   * It becomes a {@code <title>} first child of the root, which is what a viewer shows on hover.
   * A tooltip around a single primitive is a different thing and is carried by {@link Style2D}
   * instead - this one answers a hover anywhere on the picture.
   */
  public String pictureTooltip = null;

  /**
   * True when this graphic is one layer of an {@code Overlay} and so must not paint a canvas of
   * its own. A layer that asked for a {@code Background} still gets one, and hides what is under
   * it - which is why the Wolfram documentation reaches for a translucent one.
   */
  public boolean transparentBackground = false;

  /**
   * {@code Alignment}, as a fraction of the leftover space on each axis: {@code [0]} is horizontal
   * with 0 at the left edge and 1 at the right, {@code [1]} is vertical with 0 at the top. Only
   * {@code SvgLayout.overlay} reads it, since it is the only layout in which an item can be
   * smaller than the space it is given.
   */
  public final double[] alignment = {0.5, 0.5};

  /** {@code {{left, right}, {bottom, top}}} in pixels, or {@code null} for automatic. */
  public double[] imagePadding = null;

  /** {@code [0]} is x, {@code [1]} is y; {@code NaN} means automatic. */
  public double[][] plotRange = null;
  public boolean plotRangeAutomatic = true;
  public boolean plotRangeAll = false;
  public boolean plotRangeClipping = false;
  public PlotRangePaddingSpec plotRangePadding = PlotRangePaddingSpec.automatic(2);

  /**
   * The tick marks and tick labels of one set of axes or of the frame, styled by
   * {@code TicksStyle} or {@code FrameTicksStyle} on top of what they would have had without it.
   */
  public static final class TicksStyle {
    /** The tick marks: the axes or frame style with the ticks style applied. */
    public final Style2D marks;
    /** The tick labels: the label (or else axes or frame) style with the ticks style applied. */
    public final Style2D labels;
    /** Whether the ticks style gave a font size, as a bare number or inside a directive. */
    public final boolean fontSizeSet;

    TicksStyle(Style2D marks, Style2D labels, boolean fontSizeSet) {
      this.marks = marks;
      this.labels = labels;
      this.fontSizeSet = fontSizeSet;
    }
  }

  /** {@code TicksStyle} as written; it is read once all the other options are known. */
  private IExpr ticksStyleValue = null;
  /** {@code FrameTicksStyle} as written; it is read once all the other options are known. */
  private IExpr frameTicksStyleValue = null;
  /** The ticks of the axes, or {@code null} when no {@code TicksStyle} was given. */
  public TicksStyle ticksStyle = null;
  /** The ticks of the frame, or {@code null} when no {@code FrameTicksStyle} was given. */
  public TicksStyle frameTicksStyle = null;

  /** {@code LabelStyle}, applied to every piece of text the plot labels itself with. */
  public Style2D labelStyle = null;
  /** Whether {@code LabelStyle} asked for a font size, as opposed to only a colour or weight. */
  public boolean labelFontSizeSet = false;

  /** The font size {@code AxesStyle} gives the tick labels and axes labels, NaN if none. */
  public double axesFontSize = Double.NaN;

  /** The font size {@code FrameStyle} gives the frame tick labels and frame labels, NaN if none. */
  public double frameFontSize = Double.NaN;

  /**
   * {@code ClippingStyle}: how the parts of a curve that leave the plot range are drawn. Null
   * leaves them out altogether, which is the default.
   */
  public IExpr clippingStyle = null;

  public String scalingX = "None";
  public String scalingY = "None";

  /**
   * True when this graphic was produced by one of the plot builtins rather than written by hand.
   *
   * <p>
   * The plot family always emits Symja's internal {@code $Scaling} option, which is what this is
   * detected from. It matters because a function plot may legitimately contain a spike a thousand
   * times taller than the rest of the curve ({@code Plot[1/x, {x, -1, 1}]} does), and the visible y
   * range has to be narrowed to the body of the data for the picture to be worth anything. Doing
   * the same to a hand written {@code Graphics} would silently crop the user's own coordinates, so
   * the refinement is gated on this flag.
   */
  public boolean plotGenerated = false;

  public IExpr prolog = null;
  public IExpr epilog = null;
  public IExpr plotLegends = null;
  public IExpr plotStyleRaw = null;
  public IExpr ticks = S.Automatic;
  public IExpr plotLabel = null;
  public boolean joined = false;

  public GraphicsOptions2D() {
    gridLinesStyle.strokeColor = new Color(200, 200, 200);
    gridLinesStyle.strokeWidth = 0.5;
    gridLinesStyleY.strokeColor = new Color(200, 200, 200);
    gridLinesStyleY.strokeWidth = 0.5;
  }

  /** True when any frame edge is drawn. */
  public boolean hasFrame() {
    return frame[0] || frame[1] || frame[2] || frame[3];
  }

  /**
   * Read the option rules of {@code ast}, starting after the first argument.
   *
   * @param collector used to interpret style options with the same rules as inline directives
   */
  // CPD-OFF option-rule loop of the 2D and the 3D option parsers
  public void parse(IAST ast, PrimitiveCollector collector) {
    for (int i = 2; i <= ast.argSize(); i++) {
      parseOption(ast.get(i), collector);
    }
    // the ticks styles go on top of the axes, frame and label styles, whichever order the
    // options were written in
    ticksStyle = ticksStyle(ticksStyleValue, axesStyle, collector);
    frameTicksStyle = ticksStyle(frameTicksStyleValue, frameStyle, collector);
  }

  /** Read an option <code>name -&gt; value</code>, or every option of a list of options. */
  private void parseOption(IExpr arg, PrimitiveCollector collector) {
    if (arg.isList()) {
      for (IExpr option : (IAST) arg) {
        parseOption(option, collector);
      }
      return;
    }
    if (!arg.isRuleAST()) {
      return;
    }
    IAST rule = (IAST) arg;
    IExpr key = rule.arg1();
    // PlotRange -> Dynamic[r] is drawn with the current value of r, not as if it were absent
    IExpr value = Dynamics.currentValue(rule.arg2());
    if (!key.isBuiltInSymbol()) {
      return;
    }
    // CPD-ON
    try {
      apply(((IBuiltInSymbol) key).ordinal(), value, collector);
    } catch (RuntimeException rex) {
      // a malformed option falls back to its default rather than losing the picture
    }
  }

  /**
   * The ticks styled by <code>value</code>, a directive, a <code>Directive(...)</code> or a list
   * of directives, in which a bare number is the font size of the tick labels.
   *
   * @return {@code null} if no style was given
   */
  private TicksStyle ticksStyle(IExpr value, Style2D lineStyle, PrimitiveCollector collector) {
    if (value == null || collector == null || value.isNone() || value == S.Automatic) {
      return null;
    }
    Style2D marks = lineStyle.clone();
    Style2D labels = (labelStyle != null ? labelStyle : lineStyle).clone();
    double sizeBefore = labels.fontSize;
    labels.fontSize = Double.NaN;
    collector.applyTextStyle(value, labels);
    boolean fontSizeSet = !Double.isNaN(labels.fontSize);
    if (!fontSizeSet) {
      labels.fontSize = sizeBefore;
    }
    collector.applyTextStyle(value, marks);
    return new TicksStyle(marks, labels, fontSizeSet);
  }

  private void apply(int optionId, IExpr value, PrimitiveCollector collector) {
    switch (optionId) {
      case ID.Axes:
        if (value.isTrue()) {
          axesX = axesY = true;
        } else if (value.isFalse() || value.isNone()) {
          axesX = axesY = false;
        } else if (value.isList() && ((IAST) value).argSize() >= 2) {
          axesX = ((IAST) value).arg1().isTrue();
          axesY = ((IAST) value).arg2().isTrue();
        }
        break;
      case ID.AxesOrigin:
        if (value.isList() && ((IAST) value).argSize() >= 2) {
          axesOrigin = new double[] {ColorUtil.dbl(((IAST) value).arg1(), Double.NaN),
              ColorUtil.dbl(((IAST) value).arg2(), Double.NaN)};
        }
        break;
      case ID.AxesStyle:
        applyStyle(value, axesStyle, collector);
        axesFontSize = fontSizeOf(value, collector);
        break;
      case ID.AxesLabel:
        axesLabel = value;
        break;
      case ID.Frame:
        applyFrame(value);
        break;
      case ID.FrameStyle:
        applyStyle(value, frameStyle, collector);
        frameFontSize = fontSizeOf(value, collector);
        break;
      case ID.LabelStyle:
        applyLabelStyle(value, collector);
        break;
      case ID.TicksStyle:
        ticksStyleValue = value;
        break;
      case ID.FrameTicksStyle:
        frameTicksStyleValue = value;
        break;
      case ID.ScalingFunctions:
        // the same shape as $Scaling: a bare value scales y, a pair scales both axes. It is a
        // separate case only because $Scaling also marks the picture as plot generated.
        if (value.isList()) {
          IAST pair = (IAST) value;
          if (pair.argSize() >= 1) {
            scalingX = PrimitiveCollector.unquote(pair.arg1().toString());
          }
          if (pair.argSize() >= 2) {
            scalingY = PrimitiveCollector.unquote(pair.arg2().toString());
          }
        } else if (value.isString()) {
          scalingY = PrimitiveCollector.unquote(value.toString());
        }
        break;
      case ID.ClippingStyle:
        clippingStyle = value.isNone() || value.isFalse() ? null : value;
        break;
      case ID.FrameLabel:
        frameLabel = value;
        break;
      case ID.FrameTicks:
        frameTicks = value;
        break;
      case ID.GridLines:
        gridLines = value;
        break;
      case ID.GridLinesStyle:
        // {xstyle, ystyle} styles the lines of each direction
        applyStyle(value.isList2() ? value.first() : value, gridLinesStyle, collector);
        applyStyle(value.isList2() ? value.second() : value, gridLinesStyleY, collector);
        break;
      case ID.ImageSize:
        applyImageSize(value);
        break;
      case ID.ImagePadding:
        applyImagePadding(value);
        break;
      case ID.PlotRange:
        applyPlotRange(value);
        break;
      case ID.PlotRangePadding:
        applyPlotRangePadding(value);
        break;
      case ID.PlotRangeClipping:
        plotRangeClipping = value.isTrue();
        break;
      case ID.AspectRatio:
        if (value == S.Automatic) {
          aspectRatioAutomatic = true;
          aspectRatio = Double.NaN;
        } else {
          double r = ColorUtil.dbl(value, Double.NaN);
          if (!Double.isNaN(r) && r > 0) {
            aspectRatio = r;
            aspectRatioAutomatic = false;
          } else {
            aspectRatioAutomatic = true;
          }
        }
        break;
      case ID.Background:
        // None is a colour here, not a missing option: it asks for a transparent canvas, which
        // ColorUtil.css renders as fill="none". Leaving background null would paint it white.
        background = value.isNone() ? ColorUtil.TRANSPARENT : ColorUtil.parseDirective(value);
        break;
      case ID.Alignment:
        applyAlignment(value);
        break;
      case ID.PlotLabel:
        // Automatic is not a title: nothing here can invent one, and the symbol used to be drawn
        plotLabel = value.isNone() || value.isAutomatic() ? null : value;
        break;
      case ID.Ticks:
        ticks = value;
        break;
      case ID.Prolog:
        prolog = value;
        break;
      case ID.Epilog:
        epilog = value;
        break;
      case ID.PlotLegends:
        plotLegends = value.isNone() ? null : value;
        break;
      case ID.Joined:
        joined = value.isTrue();
        break;
      case ID.IntervalMarkers:
        if (collector != null) {
          collector.setIntervalMarkers(value, null);
        }
        break;
      case ID.IntervalMarkersStyle:
        if (collector != null) {
          collector.setIntervalMarkers(null, value);
        }
        break;
      // LabelStyle used to be applied here too, but it styles the labels rather than the
      // primitives, and the colour a plot puts on its own curves overrode it anyway
      case ID.PlotStyle:
      case ID.BaseStyle:
        applyStyle(value, globalStyle, collector);
        if (optionId == ID.PlotStyle) {
          plotStyleRaw = value;
        }
        break;
      case ID.Method: {
        // a plot's Graphics carries its axis scaling as Method -> {"Scaling" -> ...}; it is read
        // exactly as the $Scaling option it replaced, which also marks the picture plot generated
        IExpr scaling = org.matheclipse.core.graphics.GraphicsOptions.scalingFromMethod(value);
        if (scaling.isPresent()) {
          apply(ID.$Scaling, scaling, collector);
        }
        // and its legend and plot style, which travel under Method for the same reason
        for (org.matheclipse.core.interfaces.IBuiltInSymbol option : new org.matheclipse.core.interfaces.IBuiltInSymbol[] {
            S.PlotStyle, S.PlotLegends, S.Joined}) {
          IExpr carried =
              org.matheclipse.core.graphics.GraphicsOptions.plotOptionFromMethod(value, option);
          if (carried.isPresent()) {
            apply(option.ordinal(), carried, collector);
          }
        }
        break;
      }
      case ID.$Scaling:
        plotGenerated = true;
        if (value.isList()) {
          IAST list = (IAST) value;
          if (list.argSize() >= 1) {
            scalingX = PrimitiveCollector.unquote(list.arg1().toString());
          }
          if (list.argSize() >= 2) {
            scalingY = PrimitiveCollector.unquote(list.arg2().toString());
          }
        } else if (value.isString()) {
          scalingY = PrimitiveCollector.unquote(value.toString());
        }
        break;
      default:
        // options that do not affect the drawing are accepted and ignored
        break;
    }
  }

  /**
   * The font size in a style like <code>Directive(Thick, 14)</code>, <code>22</code>,
   * <code>FontSize -> 16</code>, <code>Large</code> or a list of styles per direction: the first
   * entry which sets one. A bare number counts, as in {@code LabelStyle}.
   *
   * @return NaN if the style names no font size
   */
  private double fontSizeOf(IExpr value, PrimitiveCollector collector) {
    if (value.isReal()) {
      double size = value.evalfNaN();
      return size > 0.0 ? size : Double.NaN;
    }
    if (value.isList() || value.isAST(S.Directive)) {
      for (IExpr entry : (IAST) value) {
        double size = fontSizeOf(entry, collector);
        if (!Double.isNaN(size)) {
          return size;
        }
      }
      return Double.NaN;
    }
    Style2D probe = new Style2D();
    double before = probe.fontSize;
    applyStyle(value, probe, collector);
    return probe.fontSize != before ? probe.fontSize : Double.NaN;
  }

  private void applyStyle(IExpr value, Style2D target, PrimitiveCollector collector) {
    if (collector != null) {
      collector.applyStyleTo(value, target);
    }
  }

  /**
   * Read {@code LabelStyle}, which may be a directive, a list of them, or a bare font size.
   *
   * <p>
   * A number on its own is a font size, which the general style parser does not treat as one
   * because a bare number means nothing to a drawn primitive.
   */
  private void applyLabelStyle(IExpr value, PrimitiveCollector collector) {
    if (value.isNone() || value == S.Automatic) {
      return;
    }
    labelStyle = new Style2D();
    double before = labelStyle.fontSize;
    if (value.isList()) {
      IAST list = (IAST) value;
      for (int i = 1; i < list.size(); i++) {
        applyLabelStylePart(list.get(i), collector);
      }
    } else {
      applyLabelStylePart(value, collector);
    }
    labelFontSizeSet = labelStyle.fontSize != before;
  }

  private void applyLabelStylePart(IExpr part, PrimitiveCollector collector) {
    if (part.isNumber()) {
      double size = ColorUtil.dbl(part, 0);
      if (size > 0) {
        labelStyle.fontSize = size;
      }
      return;
    }
    if (part.isAST(S.Directive)) {
      // a size written inside a directive counts too, and the style parser would skip it
      IAST directive = (IAST) part;
      for (int i = 1; i < directive.size(); i++) {
        applyLabelStylePart(directive.get(i), collector);
      }
      return;
    }
    applyStyle(part, labelStyle, collector);
  }

  /** One edge of a frame: drawn for <code>True</code>, <code>All</code> and <code>Automatic</code>. */
  private static boolean isEdgeDrawn(IExpr edge) {
    return edge.isTrue() || edge == S.All || edge == S.Automatic;
  }

  private void applyFrame(IExpr value) {
    // a bare Automatic draws the frame, as an Automatic edge does
    if (isEdgeDrawn(value)) {
      java.util.Arrays.fill(frame, true);
      return;
    }
    if (value.isFalse() || value.isNone()) {
      java.util.Arrays.fill(frame, false);
      return;
    // CPD-OFF option-rule loop of the 2D and the 3D option parsers
    }
    if (value.isList() && ((IAST) value).argSize() >= 2) {
      IAST list = (IAST) value;
      if (list.arg1().isList() && list.arg2().isList()) {
        // {{left, right}, {bottom, top}}
        IAST lr = (IAST) list.arg1();
        // CPD-ON
        IAST bt = (IAST) list.arg2();
        frame[0] = lr.argSize() >= 1 && isEdgeDrawn(lr.arg1());
        frame[1] = lr.argSize() >= 2 && isEdgeDrawn(lr.arg2());
        frame[2] = bt.argSize() >= 1 && isEdgeDrawn(bt.arg1());
        frame[3] = bt.argSize() >= 2 && isEdgeDrawn(bt.arg2());
      } else if (list.argSize() == 4) {
        // {bottom, left, top, right}
        frame[2] = isEdgeDrawn(list.arg1());
        frame[0] = isEdgeDrawn(list.arg2());
        frame[3] = isEdgeDrawn(list.arg3());
        frame[1] = isEdgeDrawn(list.arg4());
      } else {
        // {horizontal, vertical}
        boolean h = isEdgeDrawn(list.arg1());
        boolean v = isEdgeDrawn(list.arg2());
        frame[0] = frame[1] = h;
        frame[2] = frame[3] = v;
      }
    }
  }

  /**
   * Whether the value of <code>Ticks</code> draws no ticks at all: <code>None</code>,
   * <code>False</code>, <code>{}</code>, or a pair of those, as <code>{{}, {}}</code>, to which
   * the plot functions normalize <code>Ticks -&gt; False</code>.
   */
  public static boolean ticksOff(IExpr ticks) {
    if (ticks.isNone() || ticks.isFalse() || ticks.isEmptyList()) {
      return true;
    }
    if (ticks.isList() && ((IAST) ticks).argSize() == 2) {
      IExpr x = ticks.first();
      IExpr y = ticks.second();
      return (x.isNone() || x.isFalse() || x.isEmptyList())
          && (y.isNone() || y.isFalse() || y.isEmptyList());
    }
    return false;
  }

  private void applyImageSize(IExpr value) {
    imageSizeSet = true;
    imageSizeExplicit = true;
    // ImageSize -> Automatic, as the plot functions hand it on, is no size of its own
    imageSizeGiven = !value.isAutomatic();
    if (value == S.All) {
      // All asks for room, not for a size; namedImageSize would leave imageSize alone anyway,
      // but returning here keeps that independent of how named sizes are spelled
      imageSizeAll = true;
      return;
    }
    if (value.isList() && ((IAST) value).argSize() >= 2) {
      IAST list = (IAST) value;
      // {{wmin, wmax}, {hmin, hmax}} allows a range of sizes: the largest of each is taken
      double w = namedImageSize(list.arg1().isList2() ? list.arg1().second() : list.arg1(),
          Double.NaN);
      double h = namedImageSize(list.arg2().isList2() ? list.arg2().second() : list.arg2(),
          Double.NaN);
      if (!Double.isNaN(w) && w > 0) {
        imageSize[0] = w;
        imageSizeWidthSet = true;
      }
      if (!Double.isNaN(h) && h > 0) {
        imageSize[1] = h;
        imageSizeHeightSet = true;
      }
      return;
    }
    if (value.isList() && ((IAST) value).argSize() == 1) {
      // {w} is the width alone
      value = value.first();
    }
    // A single value, named or numeric, gives the width; the height then follows from the aspect
    // ratio rather than making the image square.
    double s = namedImageSize(value, Double.NaN);
    if (!Double.isNaN(s) && s > 0) {
      imageSize[0] = s;
      imageSizeWidthSet = true;
    }
  }

  private double namedImageSize(IExpr value, double def) {
    if (value.isBuiltInSymbol()) {
      switch (((IBuiltInSymbol) value).ordinal()) {
        case ID.Tiny:
          return 100;
        case ID.Small:
          return 180;
        case ID.Medium:
          return 360;
        case ID.Large:
          return 600;
        case ID.Full:
          return 600;
        case ID.Automatic:
        default:
          return def;
      }
    }
    return ColorUtil.dbl(value, def);
  }

  private void applyImagePadding(IExpr value) {
    if (value.isNone()) {
      imagePadding = new double[] {0, 0, 0, 0};
      return;
    }
    if (value == S.Automatic) {
      imagePadding = null;
      return;
    }
    double[] sides = ColorUtil.sideValues(value);
    if (sides != null) {
      imagePadding = sides;
    }
  }

  private void applyPlotRange(IExpr value) {
    if (value == S.All) {
      plotRange = null;
      plotRangeAutomatic = false;
      plotRangeAll = true;
      return;
    }
    if (value == S.Automatic || value.isNone()) {
      plotRange = null;
      plotRangeAutomatic = true;
      return;
    }
    double symmetric = ColorUtil.dbl(value, Double.NaN);
    if (!Double.isNaN(symmetric)) {
      // PlotRange -> r means {{-r, r}, {-r, r}}
      plotRange = new double[][] {{-symmetric, symmetric}, {-symmetric, symmetric}};
      plotRangeAutomatic = false;
      return;
    }
    if (value.isList() && ((IAST) value).argSize() >= 2) {
      IAST list = (IAST) value;
      plotRange = new double[][] {{Double.NaN, Double.NaN}, {Double.NaN, Double.NaN}};
      if (org.matheclipse.core.graphics.GraphicsOptions.isVerticalRangePair(list)) {
        // a bare {min, max} constrains the y axis only; an All or Automatic end stays open
        setRange(plotRange[1], list);
      } else {
        // {xspec, yspec}: an axis given as All, Full or Automatic keeps its own range
        if (list.arg1().isList()) {
          setRange(plotRange[0], (IAST) list.arg1());
        }
        if (list.arg2().isList()) {
          setRange(plotRange[1], (IAST) list.arg2());
        }
      }
      plotRangeAutomatic = false;
    }
  }

  /**
   * The range of an open axis that has no content to span: {@code 0..1}, or one to ten decades on a
   * logarithmic axis.
   *
   * @param log whether the axis is logarithmic
   */
  public static double[] emptyAxisRange(boolean log) {
    return log ? new double[] {0.1, 10.0} : new double[] {0.0, 1.0};
  }

  /**
   * Opens a range of zero width {@code v..v} in place: to {@code v-|v|..v+|v|} (kept inside the
   * doubles), to {@code -1..1} around 0. A range is of zero width when its ends agree to the
   * precision of the doubles, so a range of tiny but distinct values stays. A logarithmic axis opens the same way in the logarithm {@code l = log(v)}: to
   * {@code exp(l-|l|)..exp(l+|l|)}, so {@code 1..v^2} for {@code v > 1}, {@code 1/e..e} for
   * {@code v = 1}, {@code v/10..10v} (kept inside the positive doubles) where the square leaves them, and
   * {@link #emptyAxisRange(boolean)} for a {@code v} that has no logarithm.
   *
   * @param range the lower and the upper end
   * @param log whether the axis is logarithmic
   */
  public static void openZeroWidth(double[] range, boolean log) {
    if (!Double.isFinite(range[0]) || !Double.isFinite(range[1])) {
      // an open or unknown end has no width to measure
      return;
    }
    double magnitude = Math.max(Math.abs(range[0]), Math.abs(range[1]));
    double width = Math.abs(range[1] - range[0]);
    // a subnormal width can't be divided by
    if (width > 1e-15 * magnitude && width >= Double.MIN_NORMAL) {
      return;
    }
    double value = range[0];
    if (log && !(value > 0.0)) {
      double[] empty = emptyAxisRange(true);
      range[0] = empty[0];
      range[1] = empty[1];
    } else if (log) {
      double l = Math.log(value);
      double decades = l == 0.0 ? 1.0 : Math.abs(l);
      double low = Math.exp(l - decades);
      double high = Math.exp(l + decades);
      if (low > 0.0 && Double.isFinite(high)) {
        range[0] = low;
        range[1] = high;
      } else {
        // the square of a value near the ends of the doubles is not one: a decade either way
        range[0] = Math.max(value / 10.0, Double.MIN_VALUE);
        range[1] = Math.min(value * 10.0, Double.MAX_VALUE);
      }
    } else if (value == 0.0) {
      range[0] = -1.0;
      range[1] = 1.0;
    } else {
      range[0] = Math.max(value - Math.abs(value), -Double.MAX_VALUE);
      range[1] = Math.min(value + Math.abs(value), Double.MAX_VALUE);
    }
  }

  private void setRange(double[] target, IAST pair) {
    if (pair.argSize() < 2) {
      return;
    }
    double lo = ColorUtil.dbl(pair.arg1(), Double.NaN);
    double hi = ColorUtil.dbl(pair.arg2(), Double.NaN);
    // a reversed range is still a range
    if (!Double.isNaN(lo) && !Double.isNaN(hi) && lo > hi) {
      double t = lo;
      lo = hi;
      hi = t;
    }
    target[0] = lo;
    target[1] = hi;
  }

  /**
   * {@code Alignment}: where the spare room around a smaller item goes.
   *
   * <p>
   * Stored as a fraction of that room on each axis, so the names and the numeric {@code 0..1}
   * form are the same thing. The vertical fraction runs downwards, matching SVG: 0 is the top.
   * A single name only moves the axis it belongs to, so {@code Alignment -> Left} leaves the
   * vertical placement alone, and a name given for the wrong axis of a pair is ignored rather
   * than guessed at.
   */
  private void applyAlignment(IExpr value) {
    if (value.isList() && ((IAST) value).argSize() >= 2) {
      IAST pair = (IAST) value;
      applyAlignmentPart(pair.arg1(), 0);
      applyAlignmentPart(pair.arg2(), 1);
      return;
    }
    applyAlignmentPart(value, -1);
  }

  /** @param axis 0 for horizontal, 1 for vertical, -1 to let the value name its own axis */
  private void applyAlignmentPart(IExpr value, int axis) {
    if (value.isBuiltInSymbol()) {
      switch (((IBuiltInSymbol) value).ordinal()) {
        case ID.Left:
          place(axis, 0, 0.0);
          return;
        case ID.Right:
          place(axis, 0, 1.0);
          return;
        case ID.Top:
          place(axis, 1, 0.0);
          return;
        case ID.Bottom:
          place(axis, 1, 1.0);
          return;
        case ID.Center:
          place(axis, 0, 0.5);
          place(axis, 1, 0.5);
          return;
        default:
          // Automatic, and anything else that names no position, keeps the default
          return;
      }
    }
    double fraction = ColorUtil.dbl(value, Double.NaN);
    if (!Double.isNaN(fraction)) {
      fraction = Math.max(0.0, Math.min(1.0, fraction));
      place(axis, 0, fraction);
      place(axis, 1, fraction);
    }
  }

  /**
   * Put {@code fraction} on the axis a value belongs to.
   *
   * @param requested the axis the caller asked for, or -1 when the value names its own
   * @param own the axis this value belongs to; a pair entry meant for the other one is dropped
   */
  private void place(int requested, int own, double fraction) {
    if (requested < 0 || requested == own) {
      alignment[own] = fraction;
    }
  }

  private void applyPlotRangePadding(IExpr value) {
    plotRangePadding = PlotRangePaddingSpec.parseOrAutomatic(value, 2);
  }

  /**
   * Whether an explicit {@code PlotRange} fixed this end of this axis.
   *
   * <p>
   * {@code Automatic} padding is left off a side the user pinned themselves: a range that was
   * asked for by name is drawn as it was asked for. {@code All}, {@code Full} and
   * {@code Automatic} leave {@link #plotRange} null, so they correctly count as unpinned.
   *
   * @param axis 0 for x, 1 for y
   * @param side 0 for the low end, 1 for the high end
   */
  public boolean plotRangePinned(int axis, int side) {
    return plotRange != null && !Double.isNaN(plotRange[axis][side]);
  }
}
