package org.matheclipse.core.graphics;

import java.awt.Color;
import java.util.List;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.GraphicsUtil;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.graphics.svg.TickGenerator;
import org.matheclipse.core.graphics.webgl.Bounds3D;
import org.matheclipse.core.graphics.webgl.GraphicsOptions3D;
import org.matheclipse.core.graphics.webgl.Lighting3D;
import org.matheclipse.core.graphics.webgl.PrimitiveCollector3D;
import org.matheclipse.core.graphics.webgl.Style3D;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * Converts a {@code Graphics3D} expression into the JSON scene description that
 * {@code symja_webgl.js} renders with Three.js.
 *
 * <p>
 * Option defaults, directive scoping, tick placement, the extent of the data — and the renderer
 * only turns the result into geometry. That keeps tick labels identical to the ones the 2D SVG path
 * produces, since both go through {@link TickGenerator}.
 */
public class WebGLGraphics3D {

  private static final ObjectMapper mapper = new ObjectMapper();

  /** Ticks past this many on one axis are dropped rather than drawn on top of each other. */
  private static final int MAX_TICKS = 20;

  /** The renderer source, read once from the classpath. */
  private static String rendererScript = null;

  /**
   * The contents of {@code symja_webgl.js}.
   *
   * <p>
   * A page that is served by the web front end links to the script, but a page written to a file
   * has no server to fetch it from and has to carry it inline. Both read it from here, so there is
   * only ever one copy of the renderer to keep in step with this converter.
   */
  public static synchronized String rendererScript() {
    if (rendererScript == null) {
      try (java.io.InputStream in = WebGLGraphics3D.class.getClassLoader()
          .getResourceAsStream("public/media/js/symja_webgl.js")) {
        rendererScript = in == null ? ""
            : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
      } catch (java.io.IOException e) {
        rendererScript = "";
      }
    }
    return rendererScript;
  }

  public static String generateHTMLSnippet(IAST graphics) {
    return generateOutput(graphics, true, -1, -1);
  }

  /**
   * A snippet drawn in a box of the caller's choosing rather than at the size the graphic asks
   * for, for somewhere with room of its own to fill - a table cell, say. Only the element the
   * renderer builds its canvas in is sized; the scene is the same one {@code ImageSize} describes.
   */
  public static String generateHTMLSnippet(IAST graphics, int width, int height) {
    return generateOutput(graphics, true, width, height);
  }

  public static String generateHTML(IAST graphics) {
    return generateOutput(graphics, false, -1, -1);
  }

  public static String generateHTML(IAST graphics, boolean isSnippet) {
    return generateOutput(graphics, isSnippet, -1, -1);
  }

  /**
   * A page that works as a plain file with no server behind it: three.js is loaded from its CDN
   * and the renderer is carried inline. {@link #generateHTML(IAST)} links both from the web front
   * end instead, which a page opened from disk cannot reach.
   */
  public static String generateStandaloneHTML(IAST graphics) {
    String json;
    try {
      json = mapper.writeValueAsString(buildScene(graphics));
    } catch (JsonProcessingException | RuntimeException e) {
      return "";
    }
    return createPageHTML(json, THREE_CDN + "build/three.module.js",
        THREE_CDN + "examples/jsm/", "<script type=\"text/javascript\">\n" + rendererScript()
            + "\n</script>\n");
  }

  /** The three.js release the renderer is written against, as the md2html template loads it. */
  private static final String THREE_CDN = "https://unpkg.com/three@0.182.0/";

  /** The scene JSON on its own, which the tests assert against. */
  public static String generateJSON(IAST graphics) {
    try {
      return mapper.writeValueAsString(buildScene(graphics));
    } catch (JsonProcessingException e) {
      return "{}";
    }
  }

  /**
   * @param boxWidth the width to draw the snippet in, or a value {@code <= 0} to take the size
   *        from the scene
   * @param boxHeight as {@code boxWidth}, for the height
   */
  private static String generateOutput(IAST graphics, boolean isSnippet, int boxWidth,
      int boxHeight) {
    ObjectNode scene;
    try {
      scene = buildScene(graphics);
    } catch (RuntimeException e) {
      return isSnippet ? "<div>Error generating WebGL graphics</div>" : "";
    }
    double width = 360;
    double height = 360;
    if (scene.has("imageSize")) {
      ArrayNode size = (ArrayNode) scene.get("imageSize");
      width = size.get(0).asDouble(360);
      height = size.get(1).asDouble(360);
    }
    if (boxWidth > 0) {
      width = boxWidth;
    }
    if (boxHeight > 0) {
      height = boxHeight;
    }
    String json;
    try {
      json = mapper.writeValueAsString(scene);
    } catch (JsonProcessingException e) {
      return isSnippet ? "<div>Error generating WebGL graphics</div>" : "";
    }
    return isSnippet ? createSnippetHTML(json, width, height) : createPageHTML(json);
  }

  // ------------------------------------------------------------------- scene

  /**
   * The scene a {@code Graphics3D} describes: its elements in data coordinates, the range they are
   * drawn in, the ticks, the lights and the camera.
   *
   * <p>
   * A second renderer can take the result and only have to turn it into pictures.
   * {@link SVGGraphics3D} does exactly that, which is what keeps the interactive and the static
   * output showing the same graphic.
   */
  /**
   * Whether this is something {@link #buildScene} can draw.
   *
   * <p>
   * A plot given {@code PlotLegends} comes back as {@code Legended[Graphics3D[...], legend]}, and
   * the shape the scene builder reads. Anything that decides whether to render has to look through
   * that wrapper, or a plot renders until someone asks it for a legend and then silently prints as
   * text instead.
   */
  public static boolean isRenderable(IExpr expr) {
    if (expr.isAST(S.Legended, 3)) {
      expr = ((IAST) expr).arg1();
    }
    return expr.isASTSizeGE(S.Graphics3D, 2);
  }

  /**
   * {@code Prolog} and {@code Epilog} content, drawn as a flat picture to lay over the scene.
   *
   * <p>
   * These are two dimensional graphics given in scaled coordinates: the drawing area runs from 0
   * to 1 in each direction whatever the scene inside it contains. Nothing in the 3D pipeline can
   * draw them, and there is no reason for it to learn how, so they are handed to the ordinary 2D
   * renderer and the picture it returns is carried in the scene for the renderers to place. Both
   * of them then show the same overlay, drawn by the same code as a plain {@code Graphics} would
   * be.
   *
   * @return the SVG for the overlay, or {@code null} when there is nothing to draw
   */
  private static String overlay(IExpr content, double[] imageSize) {
    if (content == null) {
      return null;
    }
    try {
      IAST flat = F.Graphics(content, F.Rule(S.PlotRange, F.List(F.List(F.C0, F.C1), //
          F.List(F.C0, F.C1))), //
          F.Rule(S.PlotRangePadding, F.C0), //
          F.Rule(S.Axes, S.False), //
          F.Rule(S.Frame, S.False), //
          F.Rule(S.ImageSize, F.List(F.num(imageSize[0]), F.num(imageSize[1]))));
      StringBuilder buf = new StringBuilder();
      if (GraphicsUtil.renderGraphics2DSVG(buf, flat, true, EvalEngine.get())) {
        // A picture of its own starts by painting its background over the whole canvas. An
        // overlay must not do that: it is drawn on top of the scene, and a white sheet the size
        // of the image would hide everything underneath it. Only the leading background rectangle
        // is dropped; anything the content itself draws stays.
        return buf.toString().replaceFirst(
            "<rect width=\"100%\" height=\"100%\"[^>]*>(</rect>)?", "");
      }
    } catch (RuntimeException rex) {
      // an overlay that cannot be drawn must not cost the scene it belongs to
      Errors.rethrowsInterruptException(rex);
    }
    return null;
  }

  public static ObjectNode buildScene(IAST graphics) {
    ObjectNode root = mapper.createObjectNode();

    IAST target = graphics;
    String legendText = null;
    boolean showLegend = false;
    if (target.isAST(S.Legended) && target.argSize() >= 1) {
      showLegend = true;
      if (target.argSize() >= 2 && !target.arg2().isAutomatic()) {
        legendText = GraphicsOptions3D.text(GraphicsOptions.bareLegend(target.arg2()));
      }
      IExpr content = target.arg1();
      if (content.isAST()) {
        target = (IAST) content;
      }
    }

    // Graphics3D(primitives, {options}): the options gathered in a list, as Mathematica's plots
    // write them, count as options too
    boolean optionList = false;
    for (int i = 2; i <= target.argSize(); i++) {
      optionList |= target.get(i).isList();
    }
    if (optionList) {
      org.matheclipse.core.interfaces.IASTAppendable flat =
          F.ast(target.head(), target.argSize() + 8);
      flat.append(target.arg1());
      for (int i = 2; i <= target.argSize(); i++) {
        IExpr arg = target.get(i);
        if (arg.isList()) {
          flat.appendArgs((IAST) arg);
        } else {
          flat.append(arg);
        }
      }
      target = flat;
    }

    GraphicsOptions3D options = new GraphicsOptions3D();
    options.parse(target);

    ArrayNode elements = root.putArray("elements");
    PrimitiveCollector3D collector = new PrimitiveCollector3D(elements, options.scalings());
    collector.setClipBox(options.plotRanges());
    collector.setIntervalMarkers(options.intervalMarkers, options.intervalMarkersStyle);
    if (target.argSize() >= 1) {
      Style3D initial = new Style3D();
      if (options.baseStyle != null) {
        // BaseStyle is what the contents inherit before any directive of their own
        collector.applyBaseStyle(options.baseStyle, initial);
      }
      collector.collect(target.arg1(), initial);
      collector.finishIntervalMarkers();
    }

    double[][] ranges = resolveRanges(collector.bounds, options);
    writeRangePlanes(root, collector.bounds, options);
    writeScene(root, options, ranges, collector.bounds.diagonal());

    if (showLegend) {
      root.put("showLegend", true);
      if (legendText != null) {
        root.put("legendText", legendText);
      }
    }
    return root;
  }

  /**
   * The sides of an explicit {@code PlotRange} where something sticks out, as half spaces in the form
   * of {@code clipPlanes}, in the coordinates after the scaling. Lines, polygons and points are cut
   * already; this is for the solids, which only the renderer turns into faces. The size of what
   * sticks out doesn't count any more, as the default thickness of lines and points is a part of the
   * size of the scene.
   */
  private static void writeRangePlanes(ObjectNode root, Bounds3D bounds,
      GraphicsOptions3D options) {
    if (bounds.isEmpty()) {
      return;
    }
    ArrayNode planes = mapper.createArrayNode();
    for (int i = 0; i < 3; i++) {
      double[] range = PrimitiveCollector3D.scaledRange(options.plotRange(i), options.scaling(i));
      if (range == null) {
        continue;
      }
      double tolerance = PrimitiveCollector3D.tolerance(range);
      if (bounds.min[i] < range[0] - tolerance) {
        planes.addArray().add(i == 0 ? 1 : 0).add(i == 1 ? 1 : 0).add(i == 2 ? 1 : 0)
            .add(tolerance - range[0]);
        bounds.min[i] = Math.min(range[0], bounds.max[i]);
      }
      if (bounds.max[i] > range[1] + tolerance) {
        planes.addArray().add(i == 0 ? -1 : 0).add(i == 1 ? -1 : 0).add(i == 2 ? -1 : 0)
            .add(range[1] + tolerance);
        bounds.max[i] = Math.max(range[1], bounds.min[i]);
      }
    }
    if (planes.size() > 0) {
      root.set("rangePlanes", planes);
    }
  }

  /**
   * The visible range per axis: an explicit {@code PlotRange} where one was given, and the extent
   * of the data everywhere else.
   */
  private static double[][] resolveRanges(Bounds3D bounds, GraphicsOptions3D options) {
    double[][] ranges = bounds.ranges();
    for (int i = 0; i < 3; i++) {
      double[] range = PrimitiveCollector3D.scaledRange(options.plotRange(i), options.scaling(i));
      if (range != null) {
        // an end which the axis doesn't have is left to the data
        double low = Double.isInfinite(range[0]) ? ranges[i][0] : range[0];
        double high = Double.isInfinite(range[1]) ? ranges[i][1] : range[1];
        if (low < high) {
          ranges[i] = new double[] {low, high};
        }
      }
    }
    options.applyTickFunctions(ranges);
    // PlotRangePadding widens what the box covers, so it is applied to the range rather than to
    // the picture: the extra room is in the data's own coordinates and the axes count it too
    for (int i = 0; i < 3; i++) {
      boolean pinned = options.plotRangePinned(i);
      double[] pad = options.plotRangePadding.resolve(i, ranges[i][1] - ranges[i][0], pinned, //
          pinned);
      double low = ranges[i][0] - pad[0];
      double high = ranges[i][1] + pad[1];
      // negative padding could turn the range inside out; an unusable box is worse than an
      // unpadded one
      if (high > low) {
        ranges[i][0] = low;
        ranges[i][1] = high;
      }
    }
    return ranges;
  }

  /** Four insets, written as left, right, bottom, top. */
  private static void putInsets(ObjectNode root, String name, double[] insets) {
    root.putArray(name).add(insets[0]).add(insets[1]).add(insets[2]).add(insets[3]);
  }

  private static void writeScene(ObjectNode root, GraphicsOptions3D options, double[][] ranges,
      double diagonal) {
    ArrayNode rangeNode = root.putArray("plotRange");
    for (double[] range : ranges) {
      rangeNode.addArray().add(range[0]).add(range[1]);
    }
    root.put("diagonal", diagonal);

    ArrayNode scaling = root.putArray("scaling");
    for (int i = 0; i < 3; i++) {
      scaling.add(options.scaling(i).name());
    }

    ArrayNode axes = root.putArray("axes");
    for (boolean on : options.axes) {
      axes.add(on);
    }
    ArrayNode axesLabel = root.putArray("axesLabel");
    for (int i = 0; i < 3; i++) {
      String label = options.axesLabel(i);
      if (label == null) {
        axesLabel.addNull();
      } else {
        axesLabel.add(label);
      }
    }
    ArrayNode axesEdge = root.putArray("axesEdge");
    for (int i = 0; i < 3; i++) {
      if (options.axesEdgeNone[i]) {
        axesEdge.add("None");
      } else if (options.axesEdge(i) != null) {
        double[] edge = options.axesEdge(i);
        axesEdge.addArray().add(edge[0]).add(edge[1]);
      } else {
        axesEdge.add("Automatic");
      }
    }
    if (options.axesColor != null) {
      root.put("axesColor", rgb(options.axesColor));
    }
    root.put("axesThickness", options.axesThickness);

    root.put("boxed", options.boxed);
    if (options.boxColor != null) {
      root.put("boxColor", rgb(options.boxColor));
    }
    root.put("boxThickness", options.boxThickness);

    if (options.boxRatios != null) {
      root.putArray("boxRatios").add(options.boxRatios[0]).add(options.boxRatios[1])
          .add(options.boxRatios[2]);
    }
    if (options.background != null) {
      root.put("background", rgb(options.background));
      root.put("backgroundOpacity", options.background.getAlpha() / 255.0);
    }
    if (options.plotLabel != null) {
      root.put("plotLabel", options.plotLabel);
    }
    if (options.faceGrids) {
      root.put("faceGrids", true);
      if (options.faceGridsColor != null) {
        root.put("faceGridsColor", rgb(options.faceGridsColor));
      }
    }

    String prologSvg = overlay(options.prolog, options.imageSize);
    if (prologSvg != null) {
      root.put("prolog", prologSvg);
    }
    String epilogSvg = overlay(options.epilog, options.imageSize);
    if (epilogSvg != null) {
      root.put("epilog", epilogSvg);
    }

    double height = options.imageSize[1];
    if (!options.imageHeightGiven && Double.isFinite(options.aspectRatio)) {
      // AspectRatio is the height as a fraction of the width, which only has anything to say when
      // the height was not given outright
      height = options.imageSize[0] * options.aspectRatio;
    }
    root.putArray("imageSize").add(options.imageSize[0]).add(height);
    if (options.imagePadding != null) {
      putInsets(root, "imagePadding", options.imagePadding);
    }
    if (options.imageMargins != null) {
      putInsets(root, "imageMargins", options.imageMargins);
    }
    if (options.viewRange != null) {
      root.putArray("viewRange").add(options.viewRange[0]).add(options.viewRange[1]);
    }
    if (options.viewTransform != null) {
      ArrayNode t = root.putArray("viewTransform");
      for (double v : options.viewTransform) {
        t.add(v);
      }
      if (options.viewProjectionMatrix != null) {
        ArrayNode pm = root.putArray("viewProjectionMatrix");
        for (double v : options.viewProjectionMatrix) {
          pm.add(v);
        }
      }
    }
    if (options.clipPlanes != null) {
      ArrayNode planes = root.putArray("clipPlanes");
      for (double[] plane : options.clipPlanes) {
        planes.addArray().add(plane[0]).add(plane[1]).add(plane[2]).add(plane[3]);
      }
      if (options.clipPlanesStyle != null) {
        // one entry per plane, so a renderer can take them in step with the planes themselves
        ArrayNode styles = root.putArray("clipPlanesStyle");
        for (int i = 0; i < options.clipPlanes.length; i++) {
          IExpr style = options.clipPlanesStyle[Math.min(i, options.clipPlanesStyle.length - 1)];
          Style3D resolved = new Style3D();
          new PrimitiveCollector3D(mapper.createArrayNode(), options.scalings())
              .applyBaseStyle(style, resolved);
          ObjectNode node = styles.addObject();
          node.put("color", rgb(resolved.effectiveFace()));
          node.put("opacity", resolved.alphaOf(resolved.effectiveFace()));
        }
      }
    }
    if (options.plotRegion != null) {
      ArrayNode region = root.putArray("plotRegion");
      region.addArray().add(options.plotRegion[0][0]).add(options.plotRegion[0][1]);
      region.addArray().add(options.plotRegion[1][0]).add(options.plotRegion[1][1]);
    }
    if (options.axesOrigin != null) {
      root.putArray("axesOrigin").add(options.axesOrigin[0]).add(options.axesOrigin[1])
          .add(options.axesOrigin[2]);
    }
    if (options.viewVector != null) {
      root.putArray("viewVector").add(options.viewVector[0]).add(options.viewVector[1])
          .add(options.viewVector[2]);
    }
    root.putArray("viewPoint").add(options.viewPoint[0]).add(options.viewPoint[1])
        .add(options.viewPoint[2]);
    root.putArray("viewVertical").add(options.viewVertical[0]).add(options.viewVertical[1])
        .add(options.viewVertical[2]);
    if (options.viewCenter != null) {
      root.putArray("viewCenter").add(options.viewCenter[0]).add(options.viewCenter[1])
          .add(options.viewCenter[2]);
    }
    if (!Double.isNaN(options.viewAngle)) {
      root.put("viewAngle", options.viewAngle);
    }
    root.put("viewProjection", options.orthographic ? "Orthographic" : "Perspective");
    root.put("sphericalRegion", options.sphericalRegion);

    root.put("labelFontSize", options.labelFontSize);
    root.put("labelFontFamily", options.labelFontFamily);
    if (options.labelColor != null) {
      root.put("labelColor", rgb(options.labelColor));
    }
    if (options.ticksColor != null) {
      root.put("ticksColor", rgb(options.ticksColor));
    }

    writeTicks(root, options, ranges);

    List<Lighting3D.Light> lights = Lighting3D.parse(options.lighting);
    Lighting3D.write(root.putArray("lights"), lights);
    if (Lighting3D.isPlain(lights)) {
      root.put("plainLights", true);
    }
  }

  /**
   * Tick positions and labels per axis.
   *
   * <p>
   * A logarithmic axis carries coordinates that have already been mapped through {@code log10}, so
   * the ticks are generated over the original values and their positions are mapped the same way.
   * That is what makes a log axis read 1, 10, 100 rather than 0, 1, 2.
   */
  private static void writeTicks(ObjectNode root, GraphicsOptions3D options, double[][] ranges) {
    ArrayNode ticksNode = root.putArray("ticks");
    for (int axis = 0; axis < 3; axis++) {
      ArrayNode axisTicks = ticksNode.addArray();
      if (!options.showTicks) {
        continue;
      }
      final AxisScaling scaling = options.scaling(axis);
      final boolean log = scaling == AxisScaling.LOG;
      double lo = ranges[axis][0];
      double hi = ranges[axis][1];
      // the ends of the axis in the coordinates before the scaling
      final double from = scaling.invert(lo);
      final double to = scaling.invert(hi);

      List<TickGenerator.Tick> ticks;
      final IExpr spec = options.ticksSpec(axis);
      if (spec != null && (spec.isNone() || spec.isFalse())) {
        continue;
      }
      if (spec != null && spec.isList()) {
        ticks = TickGenerator.explicit(spec);
      } else if (log) {
        ticks = TickGenerator.logarithmic(from, to);
      } else if (scaling.isIdentity() || scaling == AxisScaling.REVERSE) {
        ticks = TickGenerator.linear(Math.min(from, to), Math.max(from, to));
      } else {
        ticks = TickGenerator.scaled(Math.min(from, to), Math.max(from, to), scaling);
      }
      if (ticks == null || ticks.size() > MAX_TICKS) {
        continue;
      }
      for (TickGenerator.Tick tick : ticks) {
        final double position = log && tick.value <= 0 ? lo : scaling.apply(tick.value);
        if (!(position >= lo - 1e-9 && position <= hi + 1e-9)) {
          continue;
        }
        ObjectNode node = axisTicks.addObject();
        node.put("position", position);
        node.put("label", tick.label);
      }
    }
  }

  private static int rgb(Color c) {
    return c.getRGB() & 0x00FFFFFF;
  }

  // -------------------------------------------------------------------- HTML

  /**
   * Distinguishes the containers of snippets built in the same millisecond. The random suffix this
   * replaces collided about once in ten thousand, which a page showing a single graphic never
   * noticed - but a table drawing one per cell builds them back to back, and two cells sharing an
   * id means the second scene is rendered into the first cell and one of them stays empty.
   */
  private static final java.util.concurrent.atomic.AtomicLong SNIPPET_COUNT =
      new java.util.concurrent.atomic.AtomicLong();

  private static String createSnippetHTML(String jsonData, double width, double height) {
    String containerId =
        "webgl_" + System.currentTimeMillis() + "_" + SNIPPET_COUNT.incrementAndGet();
    StringBuilder html = new StringBuilder();
    html.append("<div data-type=\"webgl\" id=\"").append(containerId).append("\" style=\"width: ")
        .append((int) Math.round(width)).append("px; height: ").append((int) Math.round(height))
        // the canvas is built from the width this ends up with, and a resize observer keeps it
        // in step, so letting the box narrow with the output column costs nothing
        .append("px; max-width: 100%; border: 1px solid #eee; background: #fff;\"></div>");
    html.append("<script type=\"text/javascript\">\n");
    html.append("  if (typeof renderSymjaWebGL === 'function') {\n");
    html.append("    renderSymjaWebGL('").append(containerId).append("', ").append(jsonData)
        .append(");\n");
    html.append("  } else {\n");
    // the page may still be loading three.js as a module, so queue for the loader to drain
    html.append("    window.SymjaWebGLQueue = window.SymjaWebGLQueue || [];\n");
    html.append("    window.SymjaWebGLQueue.push(['").append(containerId).append("', ")
        .append(jsonData).append("]);\n");
    html.append("  }\n");
    html.append("</script>");
    return html.toString();
  }

  private static String createPageHTML(String jsonData) {
    return createPageHTML(jsonData, "/media/js/three/three.module.js", "/media/js/three/jsm/",
        "<script type=\"text/javascript\" src=\"/media/js/symja_webgl.js\"></script>\n");
  }

  /**
   * @param threeModule where the three.js module is loaded from
   * @param threeAddons the directory its add-ons, OrbitControls among them, are loaded from
   * @param rendererTag the element that loads <code>symja_webgl.js</code>
   */
  private static String createPageHTML(String jsonData, String threeModule, String threeAddons,
      String rendererTag) {
    StringBuilder html = new StringBuilder();
    html.append("<!DOCTYPE html><html><head><meta charset=\"utf-8\"><title>Symja 3D</title>\n");
    html.append("<style>body { margin: 0; background-color: #ffffff; }</style>\n");
    html.append("<script type=\"importmap\">{ \"imports\": { \"three\": \"").append(threeModule)
        .append("\", \"three/addons/\": \"").append(threeAddons).append("\" } }</script>\n");
    html.append("</head><body>\n");
    html.append("<div id=\"webgl-container\" style=\"width: 100vw; height: 100vh;\"></div>\n");
    html.append("<script type=\"module\">\n");
    html.append("  import * as THREE_MODULE from 'three';\n");
    html.append("  import { OrbitControls } from 'three/addons/controls/OrbitControls.js';\n");
    html.append("  const THREE = { ...THREE_MODULE };\n");
    html.append("  THREE.OrbitControls = OrbitControls;\n");
    html.append("  window.THREE = THREE;\n");
    html.append("  window.SymjaWebGLQueue = window.SymjaWebGLQueue || [];\n");
    html.append("  window.SymjaWebGLQueue.push(['webgl-container', ").append(jsonData)
        .append("]);\n");
    // a module runs after every ordinary script, so the renderer has looked at the queue already
    html.append("  if (window.drainSymjaWebGLQueue) { window.drainSymjaWebGLQueue(); }\n");
    html.append("</script>\n");
    html.append(rendererTag);
    html.append("</body></html>");
    return html.toString();
  }
}
