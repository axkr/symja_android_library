package org.matheclipse.core.builtin.graphics3d;

import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.graphics.GraphicsOptions;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;

/**
 * The themes of the surfaces of a 3D plot: the colours and the lights which the option
 * <code>PlotTheme</code> gives to a plot in place of its default ones.
 */
enum PlotTheme3D {

  /** Grey surfaces, lit by a single white light beside the viewer. */
  MONOCHROME("Monochrome", F.List(F.List(F.stringx("Directional"), F.GrayLevel(F.C1),
      F.unaryAST1(S.ImageScaled, F.List(F.C1, F.C1, F.C6)))), 0.08, 5) {

    @Override
    IExpr color(int index) {
      return F.GrayLevel(F.num(GREYS[index % GREYS.length]));
    }
  },

  /** Surfaces in light shades of the colours of a curve under this theme, lit by white lights. */
  BUSINESS("Business", Plot3DTools.PLOT_LIGHTING, 0.45, 25) {

    @Override
    IExpr color(int index) {
      return Plot3DTools.lightened(GraphicsOptions.themeColor("Business", index), LIGHTENED);
    }

    @Override
    boolean isMeshOfHeights() {
      return true;
    }
  };

  /** The greys of successive surfaces, far enough apart to tell neighbours. */
  private static final double[] GREYS = {0.675, 0.4, 0.85, 0.25, 0.55};

  /** How much lighter than the colour of a curve the colour of a surface is. */
  private static final double LIGHTENED = 0.1;

  private final String name;
  /** The <code>Lighting</code> of the plot. */
  final IExpr lighting;
  private final IExpr specularity;

  PlotTheme3D(String name, IExpr lighting, double highlight, int exponent) {
    this.name = name;
    this.lighting = lighting;
    this.specularity =
        F.binaryAST2(S.Specularity, F.GrayLevel(F.num(highlight)), F.ZZ(exponent));
  }

  /** The colour of surface number <code>index</code>. */
  abstract IExpr color(int index);

  /** Whether the default mesh of a solid has only the lines across the z axis. */
  boolean isMeshOfHeights() {
    return false;
  }

  /**
   * The colour of surface number <code>index</code>.
   *
   * @param highlight whether the highlight of the theme goes with it
   */
  IAST style(int index, boolean highlight) {
    return highlight ? F.Directive(specularity, color(index)) : F.Directive(color(index));
  }

  /**
   * @param option the value of the option <code>PlotTheme</code>: a name or a list of names, of
   *        which the first known one counts
   * @return <code>null</code> if the surfaces keep their default colours
   */
  static PlotTheme3D of(IExpr option) {
    if (option.isList()) {
      for (IExpr entry : (IAST) option) {
        final PlotTheme3D theme = of(entry);
        if (theme != null) {
          return theme;
        }
      }
      return null;
    }
    if (option.isString()) {
      for (PlotTheme3D theme : values()) {
        if (theme.name.equalsIgnoreCase(option.toString())) {
          return theme;
        }
      }
    }
    return null;
  }
}
