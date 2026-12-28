package org.matheclipse.core.graphics.svg;

import org.matheclipse.core.expression.F;
import static j2html.TagCreator.rawHtml;
import static j2html.TagCreator.tag;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.function.DoubleUnaryOperator;
import java.util.stream.Collectors;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.graphics.GraphicsOptions;
import org.matheclipse.core.graphics.PlotWrapper;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import j2html.tags.ContainerTag;
import j2html.tags.DomContent;

/**
 * Converts a 2D {@code Graphics} expression to SVG.
 *
 * <p>
 * The conversion runs in four stages: read the options, collect the content into {@link Prim2D}
 * objects, derive the plot range and pixel mapping from those objects, and finally render them.
 * Keeping the stages apart is what lets the bounding box and the drawing agree, and what keeps a
 * malformed primitive from costing more than itself.
 */
public class SvgGraphics2D {

  private static final double MIN_PADDING = 5.0;
  private static final double TICK_LABEL_HEIGHT = 16.0;
  private static final double PLOT_LABEL_HEIGHT = 24.0;
  private static final double AXIS_LABEL_HEIGHT = 18.0;

  private final GraphicsOptions2D options = new GraphicsOptions2D();

  /**
   * Distinguishes the element ids of this document from those of any other embedded beside it.
   *
   * <p>
   * Derived from the expression being drawn rather than from the object identity, so that rendering
   * the same graphic twice produces byte identical output. Two different graphics that happened to
   * collide here would also have identical clip geometry, so sharing an id would not change what is
   * drawn.
   */
  private String idSuffix = "";

  private Viewport2D viewport;
  private Bounds2D bounds;
  private List<Prim2D> primitives = new ArrayList<>();

  /**
   * True when the caller insists on the height it passed in, as a layout cell does. A plain default
   * canvas does not: its height gives way to whatever the aspect ratio asks for, so that a short
   * wide plot comes out short and wide instead of floating in the middle of a tall box.
   */
  private boolean fixedHeight = false;

  public SvgGraphics2D() {}

  /**
   * @param width the width to draw at
   * @param height a starting height, which the aspect ratio may override
   */
  public SvgGraphics2D(double width, double height) {
    this(width, height, false);
  }

  /**
   * @param fixedHeight true to keep {@code height} whatever the aspect ratio works out to, which is
   *        what a row, column or grid cell needs
   */
  public SvgGraphics2D(double width, double height, boolean fixedHeight) {
    this();
    options.imageSize[0] = width;
    options.imageSize[1] = height;
    options.imageSizeSet = true;
    options.imageSizeHeightSet = fixedHeight;
    this.fixedHeight = fixedHeight;
  }

  public double[] getImageSize() {
    return options.imageSize;
  }

  public GraphicsOptions2D options() {
    return options;
  }

  /**
   * Whether an expression which is not itself a picture is drawn as a table of cells when a picture
   * of it is asked for: a <code>Grid</code>, <code>Column</code>, <code>Row</code>,
   * <code>Pane</code> or a legend on its own.
   */
  public static boolean isLayout(IExpr expr) {
    return SvgLayout.isLayout(expr);
  }

  /** Render {@code graphicsExpr} to a complete SVG document. */
  public String toSVG(IAST graphicsExpr) {
    return toSVG(graphicsExpr, true);
  }

  /**
   * @param withSVGTag when false, only the contents are returned, for embedding inside an
   *        {@code <svg>} element the caller supplies
   */
  public String toSVG(IAST graphicsExpr, boolean withSVGTag) {
    try {
      if (SvgLayout.isLayout(graphicsExpr)) {
        return new SvgLayout(options).layout(graphicsExpr, withSVGTag);
      }
      graphicsExpr = unwrapPicture(graphicsExpr);
      if (graphicsExpr.isList() || graphicsExpr.isAST(S.GraphicsRow)) {
        return new SvgLayout(options).row(graphicsExpr, withSVGTag);
      }
      if (graphicsExpr.isAST(S.GraphicsColumn)) {
        return new SvgLayout(options).column(graphicsExpr, withSVGTag);
      }
      if (graphicsExpr.isAST(S.GraphicsGrid)) {
        return new SvgLayout(options).grid(graphicsExpr, withSVGTag);
      }
      if (graphicsExpr.isAST(S.Overlay)) {
        return new SvgLayout(options).overlay(graphicsExpr, withSVGTag);
      }
      List<DomContent> elements = buildElements(graphicsExpr);
      if (elements == null) {
        return null;
      }
      if (withSVGTag) {
        return svgRoot(elements).render();
      }
      // the caller provides its own root, so hand back only the children - the title among them,
      // since the caller's root is what a layout cell hovers over
      return withPictureTitle(elements).stream().map(DomContent::render)
          .collect(Collectors.joining());
    } catch (RuntimeException rex) {
      Errors.printMessage(S.Graphics, rex);
      if (Config.SHOW_STACKTRACE) {
        rex.printStackTrace();
      }
      // an outright failure still returns a valid, empty picture rather than nothing at all
      return withSVGTag ? emptyDocument().render() : "";
    }
  }

  /**
   * The full canvas background.
   *
   * <p>
   * A translucent colour has to carry its alpha in {@code fill-opacity}, because
   * {@link ColorUtil#css} emits only the rgb triple. An {@code Overlay} layer with a half
   * transparent {@code Background} is the documented way to let the layer beneath show through.
   */
  private ContainerTag<?> backgroundRect() {
    ContainerTag<?> rect = tag("rect").attr("width", "100%").attr("height", "100%").attr("fill",
        options.background == null ? "white" : ColorUtil.css(options.background));
    if (options.background != null && options.background.getAlpha() < 255) {
      rect.attr("fill-opacity", SvgRenderer2D.fmt(options.background.getAlpha() / 255.0));
    }
    return rect;
  }

  private ContainerTag<?> emptyDocument() {
    return svgRoot(Collections.singletonList(
        tag("rect").attr("width", "100%").attr("height", "100%").attr("fill", "white")));
  }

  /** Build the SVG element tree for a single {@code Graphics} expression. */
  public ContainerTag<?> buildSVGTag(IAST graphicsExpr) {
    List<DomContent> elements = buildElements(unwrapPicture(graphicsExpr));
    return elements == null ? null : svgRoot(elements);
  }

  /**
   * Lay out a single {@code Graphics} expression without drawing it, for renderers of other
   * output formats.
   *
   * @return {@code null} for a layout of several pictures
   */
  public Scene2D buildScene(IAST graphicsExpr) {
    graphicsExpr = unwrapPicture(graphicsExpr);
    if (isMultiPicture(graphicsExpr)) {
      return null;
    }
    layout(graphicsExpr);
    return new Scene2D(options, primitives, collectExtra(options.prolog),
        collectExtra(options.epilog), bounds, viewport);
  }

  private static boolean isMultiPicture(IAST graphicsExpr) {
    return graphicsExpr.isList() || graphicsExpr.isAST(S.GraphicsRow)
        || graphicsExpr.isAST(S.GraphicsColumn) || graphicsExpr.isAST(S.GraphicsGrid)
        || graphicsExpr.isAST(S.Overlay);
  }

  /** The children of the {@code <svg>} root, in drawing order. */
  private List<DomContent> buildElements(IAST graphicsExpr) {
    if (isMultiPicture(graphicsExpr)) {
      return null;
    }
    // measured afresh for every picture this renderer draws
    frameLabelPictures = null;

    PrimitiveCollector collector = layout(graphicsExpr);

    boolean hasLegend = LegendRenderer.isSupported(options.plotLegends);
    SvgRenderer2D renderer = new SvgRenderer2D(viewport, options);
    renderer.setIdSuffix(idSuffix);
    AxesFrameRenderer axes = new AxesFrameRenderer(viewport, options);

    List<DomContent> elements = new ArrayList<>();
    // Background covers the whole image, not only the drawing area. An Overlay layer leaves it
    // out unless it asked for one of its own, so the layers below still show through.
    if (!options.transparentBackground || options.background != null) {
      elements.add(backgroundRect());
    }

    String plotAreaId = "plotArea" + idSuffix;
    String gradientId = "legendGradient" + idSuffix;
    ContainerTag<?> defs = tag("defs");
    boolean hasDefs = false;
    if (LegendRenderer.isBarLegend(options.plotLegends)) {
      defs.with(LegendRenderer.barGradient(gradientId, options.plotLegends));
      hasDefs = true;
    }
    if (options.plotRangeClipping) {
      defs.with(tag("clipPath").attr("id", plotAreaId)
          .with(tag("rect").attr("x", SvgRenderer2D.fmt(viewport.plotX1))
              .attr("y", SvgRenderer2D.fmt(viewport.plotY1))
              .attr("width", SvgRenderer2D.fmt(Math.max(0, viewport.plotX2 - viewport.plotX1)))
              .attr("height", SvgRenderer2D.fmt(Math.max(0, viewport.plotY2 - viewport.plotY1)))));
      hasDefs = true;
    }
    // the filters and paint servers of the primitives are only known once they are drawn; the
    // definitions element is added now and filled at the end
    int defsIndex = elements.size();
    if (hasDefs) {
      elements.add(defs);
    }

    if (options.prolog != null) {
      ContainerTag<?> group = tag("g").attr("id", "prolog");
      renderExtra(options.prolog, renderer, group);
      elements.add(group);
    }

    if (options.gridLines != null) {
      ContainerTag<?> grid = tag("g").attr("class", "grid");
      axes.drawGridLines(grid);
      if (grid.getNumChildren() > 0) {
        elements.add(grid);
      }
    }

    ContainerTag<?> main = tag("g").attr("id", "main");
    if (options.plotRangeClipping) {
      main.attr("clip-path", "url(#" + plotAreaId + ")");
    }
    renderer.draw(primitives, main);
    elements.add(main);

    // the parts the clip path just removed, redrawn along the edge in the clipping style
    List<Prim2D> clipped = clippingHighlights(collector);
    if (!clipped.isEmpty()) {
      ContainerTag<?> group = tag("g").attr("class", "clipped");
      renderer.draw(clipped, group);
      elements.add(group);
    }

    ContainerTag<?> axesGroup = tag("g").attr("class", "axes");
    axes.drawAxes(axesGroup);
    axes.drawFrame(axesGroup);
    if (axesGroup.getNumChildren() > 0) {
      elements.add(axesGroup);
    }

    drawLabels(elements);

    if (hasLegend) {
      ContainerTag<?> legend = tag("g").attr("class", "legend");
      new LegendRenderer(viewport, options).draw(legend, gradientId);
      elements.add(legend);
    }

    if (options.epilog != null) {
      ContainerTag<?> group = tag("g").attr("id", "epilog");
      renderExtra(options.epilog, renderer, group);
      elements.add(group);
    }

    List<ContainerTag<?>> effectDefs = renderer.effectDefinitions();
    if (!effectDefs.isEmpty()) {
      for (ContainerTag<?> definition : effectDefs) {
        defs.with(definition);
      }
      if (!hasDefs) {
        elements.add(defsIndex, defs);
      }
    }
    return elements;
  }

  /**
   * The plot range of a two dimensional graphic, without its padding: the range of its primitives
   * on each axis where the <code>PlotRange</code> option doesn't give one.
   *
   * @return <code>null</code> if the graphic has no extent to measure
   */
  public static double[][] plotRange(IAST graphics) {
    return plotRange(graphics, false);
  }

  /**
   * The plot range a two dimensional graphic is drawn in, without its padding: as
   * {@link #plotRange(IAST)}, with a range of zero width opened around its value as the drawing
   * does.
   *
   * @return <code>null</code> if the graphic has no extent to measure
   */
  public static double[][] drawnPlotRange(IAST graphics) {
    return plotRange(graphics, true);
  }

  private static double[][] plotRange(IAST graphics, boolean openZeroWidth) {
    SvgGraphics2D renderer = new SvgGraphics2D();
    renderer.layout(graphics);
    Bounds2D b = renderer.bounds;
    double[][] range = b.isEmpty() ? new double[][] {{Double.NaN, Double.NaN}, {Double.NaN, Double.NaN}}
        : new double[][] {{b.xMin, b.xMax}, {b.yMin, b.yMax}};
    double[][] option = renderer.options.plotRange;
    if (option != null) {
      // end by end: an All or Automatic end of a given range is the end of the content
      for (int axis = 0; axis < 2; axis++) {
        for (int side = 0; side < 2; side++) {
          if (!Double.isNaN(option[axis][side])) {
            range[axis][side] = option[axis][side];
          }
        }
      }
    }
    for (int axis = 0; axis < 2; axis++) {
      boolean log = axis == 0 ? renderer.viewport.isLogX() : renderer.viewport.isLogY();
      if (Double.isNaN(range[axis][0]) || Double.isNaN(range[axis][1])) {
        if (!b.isEmpty()) {
          return null;
        }
        // nothing to span: the range drawn for an empty axis
        double[] empty = GraphicsOptions2D.emptyAxisRange(log);
        for (int side = 0; side < 2; side++) {
          if (Double.isNaN(range[axis][side])) {
            range[axis][side] = empty[side];
          }
        }
      }
      if (openZeroWidth) {
        GraphicsOptions2D.openZeroWidth(range[axis], log);
      }
    }
    return range;
  }

  /**
   * Read the options, collect the primitives, derive the plot range and fit the canvas to it:
   * everything short of drawing. Sets {@link #primitives}, {@link #bounds} and {@link #viewport}.
   */
  private PrimitiveCollector layout(IAST graphicsExpr) {
    // always 8 digits, so that the length of the SVG doesn't depend on the hash code
    idSuffix = "_" + HexFormat.of().toHexDigits(graphicsExpr.hashCode());

    PrimitiveCollector collector = new PrimitiveCollector(options.imageSize[0]);
    options.parse(graphicsExpr, collector);

    if (graphicsExpr.argSize() >= 1) {
      collector.collect(graphicsExpr.arg1(), options.globalStyle.clone());
    }
    primitives = collector.primitives();

    bounds = new Bounds2D();
    for (Prim2D p : primitives) {
      // a position given as a fraction of the plot range does not make the range
      if (!collector.scaledPrimitives().contains(p)) {
        p.accumulate(bounds);
      }
    }
    // fence caps are sized from the data range, and stay short enough not to change it
    primitives = IntervalMarkers2D.addFenceCaps(primitives, bounds, options);
    if (options.plotGenerated && options.plotRangeAutomatic && !options.plotRangeAll) {
      refineYRange(bounds);
    }

    boolean hasLegend = LegendRenderer.isSupported(options.plotLegends);
    viewport = new Viewport2D(options);
    // padding depends on the tick labels, which depend on the range, which depends on padding:
    // lay out once with an estimate, then again with the labels that estimate produced
    viewport.configure(bounds, estimatePadding(0, hasLegend));
    double labelWidth = AxesFrameRenderer.estimateYLabelWidth(viewport, options);
    double[] padding = estimatePadding(labelWidth, hasLegend);
    fitPaddingToWidth(padding);
    fitHeightToAspectRatio(padding);
    viewport.configure(bounds, padding);
    if (options.imagePadding == null
        && growPaddingForTexts(padding, collector.scaledPrimitives())) {
      fitPaddingToWidth(padding);
      fitHeightToAspectRatio(padding);
      viewport.configure(bounds, padding);
    }
    primitives = PrimitiveCollector.resolveScaled(primitives, collector.scaledPrimitives(),
        viewport.minX, viewport.maxX, viewport.minY, viewport.maxY);
    return collector;
  }

  /** Prolog and epilog content is collected and drawn, but never affects the plot range. */
  private void renderExtra(IExpr expr, SvgRenderer2D renderer, ContainerTag<?> parent) {
    renderer.draw(collectExtra(expr), parent);
  }

  private List<Prim2D> collectExtra(IExpr expr) {
    if (expr == null) {
      return new ArrayList<>();
    }
    PrimitiveCollector collector = new PrimitiveCollector(options.imageSize[0]);
    collector.collect(expr, options.globalStyle.clone());
    List<Prim2D> extra = collector.primitives();
    if (viewport != null) {
      extra = PrimitiveCollector.resolveScaled(extra, collector.scaledPrimitives(), viewport.minX,
          viewport.maxX, viewport.minY, viewport.maxY);
    }
    return IntervalMarkers2D.addFenceCaps(extra, bounds != null ? bounds : new Bounds2D(),
        options);
  }

  /**
   * The elements with a whole picture {@code Tooltip} in front of them.
   *
   * <p>
   * A {@code <title>} answers a hover over anything its parent draws, so as the first child of the
   * root it covers the picture; a primitive that carries a tooltip of its own sits deeper and wins
   * over it, which is the nesting a viewer already applies.
   */
  static List<DomContent> withPictureTitle(List<DomContent> elements, GraphicsOptions2D options) {
    if (options.pictureTooltip == null) {
      return elements;
    }
    List<DomContent> titled = new ArrayList<>(elements.size() + 1);
    titled.add(tag("title").withText(options.pictureTooltip));
    titled.addAll(elements);
    return titled;
  }

  private List<DomContent> withPictureTitle(List<DomContent> elements) {
    return withPictureTitle(elements, options);
  }

  private ContainerTag<?> svgRoot(List<DomContent> elements) {
    elements = withPictureTitle(elements);
    ContainerTag<?> root = tag("svg").attr("xmlns", "http://www.w3.org/2000/svg")
        .attr("width", SvgRenderer2D.fmt(options.imageSize[0]))
        .attr("height", SvgRenderer2D.fmt(options.imageSize[1]))
        .attr("style", "max-width: 100%; height: auto;")
        .attr("viewBox", String.format(Locale.US, "0 0 %s %s",
            SvgRenderer2D.fmt(options.imageSize[0]), SvgRenderer2D.fmt(options.imageSize[1])));
    String frame = dataFrame();
    if (frame != null) {
      root.attr("data-frame", frame);
    }
    return root.with(elements);
  }

  /**
   * Where the coordinates of the picture are drawn, for a page which puts something on it - the
   * locators of a <code>Manipulate</code>: <code>x0 y0 sx sy xmin ymin</code>, a point
   * <code>{x, y}</code> being drawn at <code>x0 + (x - xmin) sx</code>,
   * <code>y0 - (y - ymin) sy</code>.
   *
   * @return <code>null</code> without a viewport, or with a scaled axis
   */
  private String dataFrame() {
    if (viewport == null || viewport.isLogX() || viewport.isLogY()
        || !Double.isFinite(viewport.scaleX) || !Double.isFinite(viewport.scaleY)) {
      return null;
    }
    return String.format(Locale.US, "%s %s %s %s %s %s", SvgRenderer2D.fmt(viewport.plotX1),
        SvgRenderer2D.fmt(viewport.plotY2), Double.toString(viewport.scaleX),
        Double.toString(viewport.scaleY), Double.toString(viewport.minX),
        Double.toString(viewport.minY));
  }

  /**
   * Shrink or grow the canvas so the drawing area actually has the requested shape.
   *
   * <p>
   * The viewport otherwise fits the drawing inside whatever canvas it was handed and centres it,
   * which turns a deliberately short plot (a number line asks for a tenth of the golden ratio) into
   * a thin band adrift in white space. Sizes the image from the width and the aspect ratio, so that
   * is what happens here whenever the height was not explicitly demanded.
   *
   * @param padding room reserved around the drawing, as left, right, bottom, top
   */
  /**
   * Keep the decoration from consuming the whole canvas.
   *
   * <p>
   * The room a frame and its numbers ask for does not shrink with the picture, so a small enough
   * {@code ImageSize} leaves nothing to draw in: at {@code ImageSize -> 70} a framed plot wants
   * more than 70 pixels for its left and right margins alone. That used to make the drawing width
   * zero or negative, which {@link #fitHeightToAspectRatio} read as "cannot tell" and gave up on -
   * leaving the height at whatever the caller had passed in, so a cell asked for at 70 pixels came
   * back 70 by 400 and drew as a sliver. Scaling the margins down instead keeps the picture the
   * shape it asked for; the numbers are cramped, which is what asking for a tiny framed plot means.
   */
  /**
   * Widen an automatic padding by what the texts written next to the plot range need: a label
   * placed with <code>Offset</code> beside an edge of the range, as the tick labels which
   * <code>FullGraphics</code> or <code>AxisObject</code> write, lies outside the drawing area and
   * would be cut off at the edge of the picture.
   *
   * @param scaled the primitives placed with <code>Scaled</code>, which are left out
   * @return whether the padding was widened
   */
  private boolean growPaddingForTexts(double[] padding, java.util.Set<Prim2D> scaled) {
    double width = options.imageSize[0];
    double height = options.imageSize[1];
    double[] overflow = new double[4];
    for (Prim2D p : primitives) {
      // a text placed with Scaled sits inside the picture by construction
      if (!(p instanceof Prim2D.TextPrim) || scaled.contains(p)) {
        continue;
      }
      Prim2D.TextPrim text = (Prim2D.TextPrim) p;
      double x = viewport.mapX(text.x) + text.shiftX;
      double y = viewport.mapY(text.y) - text.shiftY;
      if (!Double.isFinite(x) || !Double.isFinite(y)) {
        continue;
      }
      double fontSize = text.style.fontSize;
      double w = SvgRenderer2D.estimateTextWidth(text.text, fontSize);
      double h = 1.2 * fontSize * SvgRenderer2D.lineCount(text.text);
      // the point of the box the offset names sits at the position
      double left = x - (text.offsetX + 1.0) / 2.0 * w;
      double top = y - (1.0 - text.offsetY) / 2.0 * h;
      overflow[0] = Math.max(overflow[0], 2.0 - left);
      overflow[1] = Math.max(overflow[1], left + w + 2.0 - width);
      overflow[2] = Math.max(overflow[2], top + h + 2.0 - height);
      overflow[3] = Math.max(overflow[3], 2.0 - top);
    }
    boolean grown = false;
    for (int side = 0; side < 4; side++) {
      if (overflow[side] > 0.5) {
        padding[side] += Math.min(overflow[side], width / 4.0);
        grown = true;
      }
    }
    return grown;
  }

  private void fitPaddingToWidth(double[] padding) {
    double share = MAX_PADDING_SHARE * options.imageSize[0];
    double wanted = padding[0] + padding[1];
    if (wanted > share && wanted > 0) {
      double scale = share / wanted;
      padding[0] *= scale;
      padding[1] *= scale;
    }
  }

  /** The height of a tall picture of automatic size, relative to the width it was given. */
  private static final double TALL_HEIGHT_FACTOR = 1.2;

  /** The most of the width the left and right margins together may take. */
  private static final double MAX_PADDING_SHARE = 0.6;

  /**
   * The height of the drawing relative to its width: the explicit {@code AspectRatio}, else the
   * ratio of the plot ranges.
   *
   * @return {@link Double#NaN} if the ratio cannot be told
   */
  private double drawingAspectRatio() {
    return drawingAspectRatio(false);
  }

  /**
   * @param wholePicture for a picture which is no plot, take an automatic ratio from the ranges
   *        padded on every side by 2 percent of the larger one, the room the whole picture leaves
   *        around its contents
   */
  private double drawingAspectRatio(boolean wholePicture) {
    double ratio;
    if (!options.aspectRatioAutomatic && !Double.isNaN(options.aspectRatio)
        && options.aspectRatio > 0) {
      ratio = options.aspectRatio;
    } else {
      // Automatic keeps one data unit the same length on both axes
      double rangeX = viewport.maxX - viewport.minX;
      double rangeY = viewport.maxY - viewport.minY;
      if (!(rangeX > 0) || !(rangeY > 0)) {
        return Double.NaN;
      }
      double pad = wholePicture && !options.plotGenerated
          ? RANGE_PADDING_SHARE * Math.max(rangeX, rangeY)
          : 0.0;
      ratio = (rangeY + 2.0 * pad) / (rangeX + 2.0 * pad);
    }
    return Double.isFinite(ratio) && ratio > 0 ? ratio : Double.NaN;
  }

  /** The share of the larger range a picture leaves on every side of its contents. */
  private static final double RANGE_PADDING_SHARE = 0.02;

  /**
   * The padding the aspect ratio of a whole picture leaves out: half a pixel on a side which holds
   * nothing but the bare edge, all of it on a side with tick labels, a frame or a label.
   */
  private static double ratioPadding(double padding) {
    return padding <= MIN_PADDING ? 0.5 : padding;
  }

  private void fitHeightToAspectRatio(double[] padding) {
    if (fixedHeight) {
      return;
    }
    if (options.imageSizeHeightSet) {
      if (!options.imageSizeWidthSet) {
        // ImageSize -> {Automatic, h}: the height is kept, the width follows from the ratio of
        // the whole picture
        double ratio = drawingAspectRatio(true);
        double drawHeight =
            options.imageSize[1] - ratioPadding(padding[2]) - ratioPadding(padding[3]);
        if (!Double.isNaN(ratio) && drawHeight > 0) {
          options.imageSize[0] =
              drawHeight / ratio + ratioPadding(padding[0]) + ratioPadding(padding[1]);
        }
      }
      return;
    }
    if (options.imageSizeGiven && !options.plotGenerated) {
      // a picture of a given width: the ratio is the one of the whole picture
      double ratio = drawingAspectRatio(true);
      double drawWidth =
          options.imageSize[0] - ratioPadding(padding[0]) - ratioPadding(padding[1]);
      if (!Double.isNaN(ratio) && drawWidth > 0) {
        options.imageSize[1] =
            drawingHeight(drawWidth, ratio) + ratioPadding(padding[2]) + ratioPadding(padding[3]);
      }
      return;
    }
    double ratio = drawingAspectRatio();
    if (Double.isNaN(ratio)) {
      return;
    }
    double drawWidth = options.imageSize[0] - padding[0] - padding[1];
    if (drawWidth <= 0) {
      return;
    }
    if (!options.imageSizeGiven) {
      // an automatic size keeps a tall picture at most 1.2 times the width it was given high,
      // 432 for the default 360, and makes it narrower instead
      double room =
          TALL_HEIGHT_FACTOR * options.imageSize[0] - padding[2] - padding[3];
      if (room > 0 && drawWidth * ratio > room) {
        drawWidth = room / ratio;
        options.imageSize[0] = drawWidth + padding[0] + padding[1];
        options.imageSize[1] = Math.max(MIN_DRAWING_HEIGHT, room) + padding[2] + padding[3];
        return;
      }
    }
    options.imageSize[1] = drawingHeight(drawWidth, ratio) + padding[2] + padding[3];
  }

  /**
   * The height of a drawing <code>drawWidth</code> wide at the given aspect ratio, kept between a
   * floor and four times the width: a ratio far from square would otherwise produce an unusable
   * canvas. The floor is never higher than the drawing is wide, so a small picture keeps the shape
   * it asked for.
   */
  private static double drawingHeight(double drawWidth, double ratio) {
    return Math.max(Math.min(MIN_DRAWING_HEIGHT, drawWidth),
        Math.min(drawWidth * ratio, drawWidth * 4.0));
  }

  /**
   * Whether one half of a label pair says anything.
   *
   * @param axis 0 for the horizontal label, which is drawn below the picture, 1 for the vertical
   *        one, which is drawn at its left
   */
  private boolean hasLabel(IExpr spec, int axis) {
    return spec != null && labelPair(spec)[axis] != null;
  }

  /**
   * The room an unlabelled edge needs.
   *
   * <p>
   * A frame is the outermost thing drawn on that side, so it needs only enough not to have its own
   * stroke clipped; insetting it as far as a free edge wastes the room on a small picture and
   * shows up as a margin around every cell of a grid. An edge with no frame keeps the larger inset,
   * because there a curve or a disk may itself run to the boundary.
   */
  private static double edgePadding(boolean framed) {
    return framed ? FRAME_EDGE_PADDING : MIN_PADDING;
  }

  /** Enough that a frame line drawn at the boundary is not cut in half. */
  private static final double FRAME_EDGE_PADDING = 2.0;

  /** Smallest drawing area an automatically sized image is allowed to shrink to. */
  private static final double MIN_DRAWING_HEIGHT = 40.0;

  // --------------------------------------------------------------- padding

  /**
   * Room to leave around the drawing area, in the order left, right, bottom, top.
   *
   * @param yLabelWidth measured width of the widest y tick label, or 0 on the first pass
   */
  private double[] estimatePadding(double yLabelWidth, boolean hasLegend) {
    if (options.imagePadding != null) {
      double[] p = options.imagePadding;
      return new double[] {p[0], p[1] + (hasLegend ? LegendRenderer.LEGEND_WIDTH : 0), p[2], p[3]};
    }
    // Room is needed for the numbers along an edge, not for the edge itself. Asking only whether
    // there is an axis or a frame there reserved it even when the ticks had been switched off, and
    // a small picture then spent most of its width on margins holding nothing - which is what made
    // the cells of a grid of framed plots draw a fraction of the size they were given.
    boolean axesTicks = !GraphicsOptions2D.ticksOff(options.ticks);
    boolean frameTicks = !(options.frameTicks.isNone() || options.frameTicks.isFalse());
    boolean labelsLeft = (options.axesY && axesTicks) || (options.frame[0] && frameTicks);
    boolean labelsBottom = (options.axesX && axesTicks) || (options.frame[2] && frameTicks);

    double left = labelsLeft ? Math.max(24.0, yLabelWidth + 12.0) : edgePadding(options.frame[0]);
    double right = options.frame[1] && frameTicks ? 24.0 : edgePadding(options.frame[1]);
    double bottom = labelsBottom ? TICK_LABEL_HEIGHT + 8.0 : edgePadding(options.frame[2]);
    double top = options.frame[3] && frameTicks ? TICK_LABEL_HEIGHT + 8.0 : edgePadding(options.frame[3]);

    if (options.plotLabel != null) {
      // one more line height for each further line of a multi-line label
      double size = labelFontSize(options.plotLabel, 14);
      top += PLOT_LABEL_HEIGHT + Math.max(0.0, size - 14)
          + (SvgRenderer2D.lineCount(labelText(options.plotLabel)) - 1) * 1.2 * size;
    }
    // Only for a label that is actually written. Testing the option for null counted
    // `AxesLabel -> None`, which every plot emits by default, so each picture reserved a strip on
    // two sides for text it never drew - 18 pixels of a 70 pixel cell on each of them.
    // a frame label that is a table or a picture needs its own size, not one line of text
    double[] bottomPicture = frameLabelBox(0);
    double[] leftPicture = frameLabelBox(1);
    if (bottomPicture != null) {
      bottom += bottomPicture[1] + LABEL_PICTURE_GAP;
    } else if (hasLabel(options.axesLabel, 0) || hasLabel(options.frameLabel, 0)) {
      bottom += AXIS_LABEL_HEIGHT;
    }
    if (leftPicture != null) {
      left += leftPicture[0] + LABEL_PICTURE_GAP;
    } else if (hasLabel(options.axesLabel, 1) || hasLabel(options.frameLabel, 1)) {
      left += AXIS_LABEL_HEIGHT;
    }
    if (hasLegend) {
      right += LegendRenderer.LEGEND_WIDTH;
    }
    return new double[] {left, right, bottom, top};
  }

  // ---------------------------------------------------------------- labels

  private void drawLabels(List<DomContent> elements) {
    if (options.plotLabel != null) {
      double cx = (viewport.plotX1 + viewport.plotX2) / 2.0;
      double cy = Math.max(14, viewport.plotY1 - 12);
      elements.add(SvgRenderer2D.withLines(
          labelled(tag("text").attr("x", SvgRenderer2D.fmt(cx)).attr("y", SvgRenderer2D.fmt(cy))
              .attr("text-anchor", "middle"), options.plotLabel, 14, true),
          labelText(options.plotLabel), cx, labelFontSize(options.plotLabel, 14), 1.0));
    }
    if (options.axesLabel != null) {
      String[] labels = labelPair(options.axesLabel);
      IExpr[] styled = labelParts(options.axesLabel);
      // a font size of AxesStyle sizes the axes labels too
      final double axesLabelSize =
          Double.isNaN(options.axesFontSize) ? 12 : options.axesFontSize;
      if (labels[0] != null) {
        elements.add(labelled(tag("text").attr("x", SvgRenderer2D.fmt(viewport.plotX2))
            .attr("y", SvgRenderer2D.fmt(viewport.plotY2 + TICK_LABEL_HEIGHT + 14))
            .attr("text-anchor", "end"), styled[0], axesLabelSize, false).withText(labels[0]));
      }
      if (labels[1] != null) {
        elements.add(labelled(tag("text").attr("x", SvgRenderer2D.fmt(viewport.plotX1))
            .attr("y", SvgRenderer2D.fmt(Math.max(12, viewport.plotY1 - 6)))
            .attr("text-anchor", "middle"), styled[1], axesLabelSize, false).withText(labels[1]));
      }
    }
    if (options.frameLabel != null) {
      String[] labels = labelPair(options.frameLabel);
      IExpr[] styled = labelParts(options.frameLabel);
      // a font size of FrameStyle sizes the frame labels too
      final double frameLabelSize =
          Double.isNaN(options.frameFontSize) ? 12 : options.frameFontSize;
      double cx = (viewport.plotX1 + viewport.plotX2) / 2.0;
      double cy = (viewport.plotY1 + viewport.plotY2) / 2.0;
      double[] bottomBox = frameLabelBox(0);
      if (bottomBox != null) {
        elements.add(embeddedLabel(frameLabelPictures[0], cx - bottomBox[0] / 2.0,
            viewport.plotY2 + TICK_LABEL_HEIGHT + LABEL_PICTURE_GAP, bottomBox));
        labels[0] = null;
      }
      double[] leftBox = frameLabelBox(1);
      if (leftBox != null) {
        elements.add(embeddedLabel(frameLabelPictures[1], FRAME_EDGE_PADDING,
            cy - leftBox[1] / 2.0, leftBox));
        labels[1] = null;
      }
      if (labels[0] != null) {
        elements.add(labelled(tag("text").attr("x", SvgRenderer2D.fmt(cx))
            .attr("y", SvgRenderer2D.fmt(viewport.plotY2 + TICK_LABEL_HEIGHT + 14))
            .attr("text-anchor", "middle"), styled[0], frameLabelSize, false).withText(labels[0]));
      }
      if (labels[1] != null) {
        double x = Math.max(12, viewport.plotX1 - AXIS_LABEL_HEIGHT - 14);
        elements.add(
            labelled(tag("text").attr("x", SvgRenderer2D.fmt(x)).attr("y", SvgRenderer2D.fmt(cy))
                .attr("text-anchor", "middle").attr("transform", String.format(Locale.US,
                    "rotate(-90 %s %s)", SvgRenderer2D.fmt(x), SvgRenderer2D.fmt(cy))),
                styled[1], frameLabelSize, false).withText(labels[1]));
      }
    }
  }

  /**
   * The parts of the curves that leave the plot range, flattened onto its edge.
   *
   * <p>
   * The clip path removes whatever falls outside the range, so a curve that runs off the top just
   * disappears and nothing says it was ever there. {@code ClippingStyle} asks for those stretches
   * to be shown at the boundary instead, which is what these extra lines are: the excursion with
   * every point pulled back to the nearest edge, drawn in the style the caller asked for.
   *
   * @param collector used to read the style expression; may be null
   * @return the extra lines to draw, empty when nothing was clipped or no style was asked for
   */
  private List<Prim2D> clippingHighlights(PrimitiveCollector collector) {
    List<Prim2D> out = new ArrayList<>();
    if (options.clippingStyle == null || !options.plotRangeClipping) {
      return out;
    }
    for (Prim2D prim : primitives) {
      if (!(prim instanceof Prim2D.LinePrim)) {
        continue;
      }
      Prim2D.LinePrim line = (Prim2D.LinePrim) prim;
      List<List<double[]>> runs = new ArrayList<>();
      for (List<double[]> segment : line.segments) {
        collectOutsideRuns(segment, runs);
      }
      if (!runs.isEmpty()) {
        out.add(new Prim2D.LinePrim(runs, false, clippingStyleFrom(line.style, collector)));
      }
    }
    return out;
  }

  /** Collect the stretches of a polyline that leave the range, clamped back onto it. */
  private void collectOutsideRuns(List<double[]> points, List<List<double[]>> runs) {
    List<double[]> run = null;
    for (int i = 0; i < points.size(); i++) {
      double[] point = points.get(i);
      if (isOutsideRange(point)) {
        if (run == null) {
          run = new ArrayList<>();
          if (i > 0) {
            // start where the curve crossed out, so the drawn line meets the visible one
            run.add(clampToRange(points.get(i - 1)));
          }
        }
        run.add(clampToRange(point));
      } else if (run != null) {
        run.add(clampToRange(point));
        runs.add(run);
        run = null;
      }
    }
    if (run != null && run.size() > 1) {
      runs.add(run);
    }
  }

  private boolean isOutsideRange(double[] point) {
    return point[0] < viewport.minX || point[0] > viewport.maxX || point[1] < viewport.minY
        || point[1] > viewport.maxY;
  }

  private double[] clampToRange(double[] point) {
    return new double[] {Math.min(Math.max(point[0], viewport.minX), viewport.maxX),
        Math.min(Math.max(point[1], viewport.minY), viewport.maxY)};
  }

  /**
   * The style for the clipped stretches of a curve.
   *
   * <p>
   * {@code Automatic} keeps the curve's own colour and dashes the line, so it reads as "the curve
   * continues past here"; anything else is taken as a style to apply over the curve's.
   */
  private Style2D clippingStyleFrom(Style2D curveStyle, PrimitiveCollector collector) {
    Style2D style = curveStyle.clone();
    if (options.clippingStyle == S.Automatic) {
      style.dashArray = "4,4";
      return style;
    }
    if (collector != null) {
      collector.applyStyleTo(options.clippingStyle, style);
    }
    return style;
  }

  /**
   * Add the font attributes of a label, with {@code LabelStyle} folded in.
   *
   * @param defaultSize the size this label uses when {@code LabelStyle} names none
   * @param bold whether this label is bold regardless of the style
   */
  private ContainerTag<?> labelled(ContainerTag<?> tag, double defaultSize, boolean bold) {
    Style2D style = options.labelStyle;
    double size = options.labelFontSizeSet ? style.fontSize : defaultSize;
    tag.attr("font-family", style != null ? style.fontFamily : "sans-serif").attr("font-size",
        SvgRenderer2D.fmt(size));
    if (bold || (style != null && "bold".equals(style.fontWeight))) {
      tag.attr("font-weight", "bold");
    }
    if (style != null) {
      tag.attr("fill", ColorUtil.css(style.strokeColor));
      if ("italic".equals(style.fontStyle)) {
        tag.attr("font-style", "italic");
      }
    }
    return tag;
  }

  /**
   * The text attributes of a label which may carry its own <code>Style(label, ...)</code>: the
   * directives of the wrapper - a size, a colour, <code>Bold</code>, <code>Italic</code>, a font -
   * are applied on top of the <code>LabelStyle</code> of the picture.
   *
   * @param label the label expression, or <code>null</code>
   */
  private ContainerTag<?> labelled(ContainerTag<?> tag, IExpr label, double defaultSize,
      boolean bold) {
    Style2D style = ownLabelStyle(label, defaultSize);
    if (style == null) {
      return labelled(tag, defaultSize, bold);
    }
    tag.attr("font-family", style.fontFamily).attr("font-size", SvgRenderer2D.fmt(style.fontSize));
    if (bold || "bold".equals(style.fontWeight)) {
      tag.attr("font-weight", "bold");
    }
    tag.attr("fill", ColorUtil.css(style.strokeColor));
    if ("italic".equals(style.fontStyle)) {
      tag.attr("font-style", "italic");
    }
    return tag;
  }

  /** The font size a label is written with, see {@link #labelled(ContainerTag, IExpr, double, boolean)}. */
  private double labelFontSize(IExpr label, double defaultSize) {
    Style2D style = ownLabelStyle(label, defaultSize);
    if (style != null) {
      return style.fontSize;
    }
    return options.labelFontSizeSet ? options.labelStyle.fontSize : defaultSize;
  }

  /**
   * The style of a label wrapped in <code>Style(label, ...)</code>, or <code>null</code> for a
   * label without a style of its own.
   */
  private Style2D ownLabelStyle(IExpr label, double defaultSize) {
    if (label == null || !label.isAST(S.Style) || label.argSize() < 2) {
      return null;
    }
    Style2D style = options.labelStyle != null ? options.labelStyle.clone() : new Style2D();
    if (!options.labelFontSizeSet) {
      style.fontSize = defaultSize;
    }
    PrimitiveCollector collector = new PrimitiveCollector(options.imageSize[0]);
    // the directives of an outer wrapper first, so that an inner one overrides them
    applyOwnStyles(label, style, collector);
    return style;
  }

  private static void applyOwnStyles(IExpr label, Style2D style, PrimitiveCollector collector) {
    if (!label.isAST(S.Style) || label.argSize() < 1) {
      return;
    }
    IAST wrapper = (IAST) label;
    for (int i = 2; i <= wrapper.argSize(); i++) {
      collector.applyTextStyle(wrapper.get(i), style);
    }
    applyOwnStyles(wrapper.arg1(), style, collector);
  }

  private String labelText(IExpr expr) {
    return LabelText.of(expr);
  }

  /** Split a {@code {xlabel, ylabel}} option value; either entry may be absent. */
  private String[] labelPair(IExpr expr) {
    IExpr[] parts = labelParts(expr);
    String[] out = new String[2];
    for (int i = 0; i < 2; i++) {
      if (parts[i] != null) {
        out[i] = labelText(parts[i]);
      }
    }
    return out;
  }

  /**
   * The {@code {xlabel, ylabel}} of an option value as expressions; either may be absent. A label
   * per edge, {@code {{left, right}, {bottom, top}}}, gives its bottom and left label; the right
   * and top edges are not labelled.
   */
  private IExpr[] labelParts(IExpr expr) {
    IExpr[] out = new IExpr[2];
    if (expr.isList2() && expr.first().isList2() && expr.second().isList2()) {
      if (!GraphicsOptions.isUnlabelled(expr.second().first())) {
        out[0] = expr.second().first();
      }
      if (!GraphicsOptions.isUnlabelled(expr.first().first())) {
        out[1] = expr.first().first();
      }
    } else if (expr.isList() && ((IAST) expr).argSize() >= 2) {
      IAST list = (IAST) expr;
      if (!GraphicsOptions.isUnlabelled(list.arg1())) {
        out[0] = list.arg1();
      }
      if (!GraphicsOptions.isUnlabelled(list.arg2())) {
        out[1] = list.arg2();
      }
    } else if (!GraphicsOptions.isUnlabelled(expr)) {
      out[0] = expr;
    }
    return out;
  }

  /** The gap between a frame label that is a picture and the tick labels beside it. */
  private static final double LABEL_PICTURE_GAP = 4.0;

  /** The largest share of the picture's height a frame label drawn as a picture may take. */
  private static final double LABEL_PICTURE_SHARE = 0.4;

  /** The frame labels which are tables or pictures, drawn once; {@code null} until measured. */
  private Layer[] frameLabelPictures;

  /**
   * The size a frame label is drawn at when it is a table, a layout or a picture rather than text,
   * or {@code null} for a text label. <code>FrameLabel -> Grid(...)</code> is a table under the
   * frame; written out as text it used to put the source of the grid there.
   */
  private double[] frameLabelBox(int axis) {
    if (frameLabelPictures == null) {
      frameLabelPictures = new Layer[2];
      if (options.frameLabel != null) {
        IExpr[] parts = labelParts(options.frameLabel);
        for (int i = 0; i < 2; i++) {
          IExpr label = parts[i];
          if (label != null && (SvgLayout.isLayout(label) || label.isGraphicsObject()
              || label.isAST(S.Graphics3D))) {
            frameLabelPictures[i] = SvgLayout.embed(label, options.imageSize[0] / 2.0);
          }
        }
      }
    }
    Layer layer = frameLabelPictures[axis];
    if (layer == null) {
      return null;
    }
    double scale = 1.0;
    double room = options.imageSize[1] * LABEL_PICTURE_SHARE;
    if (layer.height > room && room > 0) {
      scale = room / layer.height;
    }
    return new double[] {layer.width * scale, layer.height * scale};
  }

  /** A frame label drawn as a picture of its own, in a viewport at {@code (x, y)}. */
  private static DomContent embeddedLabel(Layer layer, double x, double y, double[] box) {
    return tag("svg").attr("x", SvgRenderer2D.fmt(x)).attr("y", SvgRenderer2D.fmt(y))
        .attr("width", SvgRenderer2D.fmt(box[0])).attr("height", SvgRenderer2D.fmt(box[1]))
        .attr("viewBox",
            String.format(Locale.US, "0 0 %s %s", SvgRenderer2D.fmt(layer.width),
                SvgRenderer2D.fmt(layer.height)))
        .with(rawHtml(layer.contents));
  }


  // ------------------------------------------------------------ range work

  /**
   * The automatic y range of a function plot drawn with an automatic {@code PlotRange}: the body of
   * the drawn values. A constant <code>c</code> gets the range from <code>0</code> to
   * <code>2 c</code> (<code>-1 ... 1</code> for <code>0</code>), and a range that comes close to
   * <code>0</code> is extended to it; neither applies to a scaled y axis.
   *
   * @param graphics the plot, with <code>PlotRange -&gt; Automatic</code>
   * @return <code>{ymin, ymax}</code>, or <code>null</code> if nothing was drawn
   */
  public static double[] functionPlotYRange(IAST graphics) {
    SvgGraphics2D renderer = new SvgGraphics2D();
    renderer.layout(graphics);
    Bounds2D bounds = renderer.bounds;
    if (bounds.isEmpty()) {
      return null;
    }
    double[] y = {bounds.yMin, bounds.yMax};
    if (isLinearScale(renderer.options.scalingY)) {
      // zero width relative to the values, so that a range of tiny values stays
      if (y[1] - y[0] <= Math.ulp(1.0) * Math.max(Math.abs(y[0]), Math.abs(y[1]))) {
        double c = y[0];
        y[0] = c == 0.0 ? -1.0 : Math.min(2.0 * c, 0.0);
        y[1] = c == 0.0 ? 1.0 : Math.max(2.0 * c, 0.0);
      } else {
        org.matheclipse.core.graphics.GraphicsOptions.reachToZero(y);
      }
    } else if (y[0] > 0.0 && y[0] < y[1]) {
      // on the scale of the axis: a logarithmic one reaches to 1, where the logarithm is 0
      DoubleUnaryOperator fy = GraphicsOptions.getScalingFunction(renderer.options.scalingY);
      DoubleUnaryOperator gy = GraphicsOptions.getInverseScalingFunction(renderer.options.scalingY);
      double[] scaled = {fy.applyAsDouble(y[0]), fy.applyAsDouble(y[1])};
      double[] reached = scaled.clone();
      org.matheclipse.core.graphics.GraphicsOptions.reachToZero(reached);
      if (reached[0] != scaled[0]) {
        y[0] = gy.applyAsDouble(reached[0]);
      }
      if (reached[1] != scaled[1]) {
        y[1] = gy.applyAsDouble(reached[1]);
      }
    }
    return y;
  }

  /** Whether an axis scaling leaves the coordinates as they are. */
  private static boolean isLinearScale(String scaling) {
    return scaling == null || scaling.isEmpty() || scaling.equals("None")
        || scaling.equals("Automatic") || scaling.equals("Linear") || scaling.equals("Identity");
  }

  /**
   * Narrow an automatic y range to the body of the data, see
   * {@link org.matheclipse.core.graphics.AutomaticPlotRange}. The body is measured on the scale of
   * the y axis: on a logarithmic one an exponential is a straight line and keeps its whole range,
   * while a pole is still cut. The points of curves count with the width in x they stand for; a
   * point of another primitive, like a mesh point on a curve, with the width of the curve point
   * nearest to it in x, and the extent of other primitives with the mean width of the curve points.
   * A vertical line, like the filling between a point and the axis, stands for no stretch of x: it
   * counts for the extent, but not for the body, which would otherwise shrink toward the foot of
   * the lines.
   *
   * <p>
   * Only ever shrinks the range, and only for plot generated graphics: see
   * {@link GraphicsOptions2D#plotGenerated}.
   */
  private void refineYRange(Bounds2D bounds) {
    DoubleUnaryOperator fx = GraphicsOptions.getScalingFunction(options.scalingX);
    DoubleUnaryOperator fy = GraphicsOptions.getScalingFunction(options.scalingY);
    DoubleUnaryOperator gy = GraphicsOptions.getInverseScalingFunction(options.scalingY);
    List<double[]> weighted = new ArrayList<>();
    for (Prim2D p : primitives) {
      collectYValues(p, fx, weighted);
    }
    double min = Double.POSITIVE_INFINITY;
    double max = Double.NEGATIVE_INFINITY;
    // the curve points {x, width}, sorted by x
    List<double[]> curve = new ArrayList<>();
    List<double[]> scaled = new ArrayList<>(weighted.size());
    for (double[] entry : weighted) {
      double y = fy.applyAsDouble(entry[0]);
      if (Double.isFinite(y)) {
        min = Math.min(min, y);
        max = Math.max(max, y);
        if (entry[1] == 0.0 && Double.isNaN(entry[2])) {
          // an end of a vertical line
          continue;
        }
        scaled.add(new double[] {y, entry[1], entry[2]});
        if (!Double.isNaN(entry[1]) && Double.isFinite(entry[2])) {
          curve.add(new double[] {entry[2], entry[1]});
        }
      }
    }
    int n = scaled.size();
    double[] values = new double[n];
    double[] weights = curve.isEmpty() ? null : new double[n];
    double[] curveX = null;
    double meanWidth = 0.0;
    if (weights != null) {
      curve.sort((a, b) -> Double.compare(a[0], b[0]));
      curveX = new double[curve.size()];
      for (int i = 0; i < curveX.length; i++) {
        curveX[i] = curve.get(i)[0];
        meanWidth += curve.get(i)[1] / curveX.length;
      }
    }
    for (int i = 0; i < n; i++) {
      double[] entry = scaled.get(i);
      values[i] = entry[0];
      if (weights != null) {
        weights[i] = !Double.isNaN(entry[1]) ? entry[1]
            : Double.isFinite(entry[2]) ? curve.get(nearest(curveX, entry[2]))[1] : meanWidth;
      }
    }
    double[] range =
        org.matheclipse.core.graphics.AutomaticPlotRange.narrow(values, weights, min, max);
    if (range == null) {
      return;
    }
    // the ends are mapped back only where they moved: the round trip through the scale could
    // shift an end that stays by an ulp
    if (range[0] > min) {
      bounds.yMin = Math.max(bounds.yMin, gy.applyAsDouble(range[0]));
    }
    if (range[1] < max) {
      bounds.yMax = Math.min(bounds.yMax, gy.applyAsDouble(range[1]));
    }
  }

  /** The index of the value of the sorted <code>xs</code> nearest to <code>x</code>. */
  private static int nearest(double[] xs, double x) {
    int i = java.util.Arrays.binarySearch(xs, x);
    if (i >= 0) {
      return i;
    }
    i = -i - 1;
    if (i == 0) {
      return 0;
    }
    if (i == xs.length) {
      return xs.length - 1;
    }
    return x - xs[i - 1] <= xs[i] - x ? i - 1 : i;
  }

  /**
   * Add <code>{y, width, x}</code> for the finite y values of a primitive, <code>x</code> on the x
   * scale: for a curve the width is half the distance on the x scale to its neighbours on the same
   * segment; NaN for the values of other primitives, whose x is NaN unless they are points. The
   * values of a vertical line have the width 0 and the x NaN.
   */
  private static void collectYValues(Prim2D prim, DoubleUnaryOperator fx, List<double[]> out) {
    if (prim instanceof Prim2D.LinePrim) {
      for (List<double[]> segment : ((Prim2D.LinePrim) prim).segments) {
        int size = segment.size();
        boolean vertical = isVertical(segment);
        for (int i = 0; i < size; i++) {
          double[] p = segment.get(i);
          if (Double.isFinite(p[1])) {
            if (vertical) {
              out.add(new double[] {p[1], 0.0, Double.NaN});
              continue;
            }
            double left = fx.applyAsDouble(i > 0 ? segment.get(i - 1)[0] : p[0]);
            double right = fx.applyAsDouble(i < size - 1 ? segment.get(i + 1)[0] : p[0]);
            double width = 0.5 * Math.abs(right - left);
            out.add(new double[] {p[1], Double.isFinite(width) ? width : 0.0,
                fx.applyAsDouble(p[0])});
          }
        }
      }
      return;
    }
    if (prim instanceof Prim2D.PointsPrim) {
      for (double[] p : ((Prim2D.PointsPrim) prim).points) {
        if (Double.isFinite(p[1])) {
          out.add(new double[] {p[1], Double.NaN, fx.applyAsDouble(p[0])});
        }
      }
      return;
    }
    Bounds2D single = new Bounds2D();
    prim.accumulate(single);
    if (!single.isEmpty()) {
      out.add(new double[] {single.yMin, Double.NaN, Double.NaN});
      out.add(new double[] {single.yMax, Double.NaN, Double.NaN});
    }
  }

  /** Whether a segment has at least two points, all of them with the same x. */
  private static boolean isVertical(List<double[]> segment) {
    double x = segment.isEmpty() ? Double.NaN : segment.get(0)[0];
    for (double[] p : segment) {
      if (p[0] != x) {
        return false;
      }
    }
    return segment.size() > 1;
  }

  /** One layer of an {@code Overlay}: its element children, and the size it settled on. */
  static final class Layer {
    final String contents;
    final double width;
    final double height;

    Layer(String contents, double width, double height) {
      this.contents = contents;
      this.width = width;
      this.height = height;
    }
  }

  /**
   * Take a display wrapper off a whole picture, keeping what it said.
   *
   * <p>
   * {@code Tooltip(Plot(...), "s")} draws the plot and answers a hover with {@code s}, so the
   * wrapper comes off here and the label is handed to the root emitter. {@code Labeled} and
   * {@code Legended} are peeled too, but their label is meant to be drawn rather than hovered and
   * nothing here draws it yet - the picture is the part worth keeping.
   *
   * <p>
   * The guard is {@link IExpr#isGraphicsObject()} rather than the head alone, so
   * {@code Tooltip(1, "s")} is left as it is and keeps printing as itself.
   */
  private IAST unwrapPicture(IAST graphicsExpr) {
    if (graphicsExpr.isAST(S.Legended, 3) && graphicsExpr.arg1().isAST(S.Graphics)) {
      // a plot given PlotLegends comes back as Legended[Graphics[...], legend]; the
      // legend goes back to the renderer the way it reads one, as the PlotLegends of the picture
      // the legends Show keeps of the plots it combines are drawn as one
      IExpr legend =
          GraphicsOptions.mergeLegends(GraphicsOptions.bareLegend(graphicsExpr.arg2()));
      IASTAppendable picture = ((IAST) graphicsExpr.arg1()).copyAppendable();
      picture.append(F.Rule(S.PlotLegends, legend));
      return picture;
    }
    if (!IExpr.isPictureWrapperHead(graphicsExpr.head()) || !graphicsExpr.isGraphicsObject()) {
      return graphicsExpr;
    }
    PlotWrapper wrapper = PlotWrapper.of(graphicsExpr);
    if (options.pictureTooltip == null) {
      options.pictureTooltip = PlotWrapper.tooltipLabel(wrapper.tooltip);
    }
    return wrapper.datum.isAST() ? (IAST) wrapper.datum : graphicsExpr;
  }

  /**
   * Render one layer of an {@code Overlay} at its natural size.
   *
   * <p>
   * The layer is measured rather than told: the aspect ratio decides the height exactly as it
   * does for a top level graphic, and the size it settled on is handed back so the caller can
   * size its canvas and place the layer. Only the element children come
   * back, never a root - the root this class emits carries a responsive style whose
   * {@code height: auto} would stretch the layer to the full canvas height, which is precisely
   * what an overlay must not do.
   *
   * @param width the width budget, which the layer's own {@code ImageSize} may override
   * @return the layer, or {@code null} when the expression is not a graphic
   */
  static Layer renderLayer(IExpr expr, double width) {
    if (!(expr instanceof IAST)) {
      return null;
    }
    IAST ast = (IAST) expr;
    if (!ast.isGraphicsObject() && !ast.isAST(S.Graphics) && !ast.isAST(S.GraphicsRow)
        && !ast.isAST(S.GraphicsColumn) && !ast.isAST(S.GraphicsGrid) && !ast.isList()) {
      return null;
    }
    // a square seed, so a layer whose range is degenerate still comes out at a usable size
    SvgGraphics2D sub = new SvgGraphics2D(width, width);
    sub.options.transparentBackground = true;
    String contents = sub.toSVG(ast, false);
    if (contents == null || contents.isEmpty()) {
      return null;
    }
    return new Layer(contents, sub.options.imageSize[0], sub.options.imageSize[1]);
  }

}
