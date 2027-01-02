package org.matheclipse.core.graphics.svg;

import java.awt.Color;
import java.util.Locale;
import org.matheclipse.core.convert.RGBColor;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.INumber;

/**
 * The single authority for turning a colour expression into a {@link Color} and a {@link Color}
 * into SVG attribute values.
 *
 * <p>
 * Symja normally evaluates the named colours to {@code RGBColor(...)} before a graphic reaches the
 * converter, but several ({@code Transparent}, {@code DarkGray}) stay symbolic, and held or
 * hand-built expressions can carry any of them, so the named table is still consulted.
 *
 * <p>
 * Every method returns {@code null} rather than throwing when the expression is not a colour, so a
 * malformed directive degrades to "no change" instead of losing the whole picture.
 */
public final class ColorUtil {

  private ColorUtil() {}

  /** Fully transparent, used for {@code Transparent} and {@code FaceForm[None]}. */
  public static final Color TRANSPARENT = new Color(0, 0, 0, 0);

  /**
   * Named colours, with the component values used. Kept here rather than duplicated across the
   * collector and the option parser.
   */
  public static Color named(IBuiltInSymbol symbol) {
    switch (symbol.ordinal()) {
      case ID.Red:
        return rgb(1, 0, 0);
      case ID.Green:
        return rgb(0, 1, 0);
      case ID.Blue:
        return rgb(0, 0, 1);
      case ID.Black:
        return rgb(0, 0, 0);
      case ID.White:
        return rgb(1, 1, 1);
      case ID.Gray:
        return rgb(0.5, 0.5, 0.5);
      case ID.Yellow:
        return rgb(1, 1, 0);
      case ID.Cyan:
        return rgb(0, 1, 1);
      case ID.Magenta:
        return rgb(1, 0, 1);
      case ID.Orange:
        return rgb(1, 0.5, 0);
      case ID.Pink:
        return rgb(1, 0.5, 0.5);
      case ID.Purple:
        return rgb(0.5, 0, 0.5);
      case ID.Brown:
        return rgb(0.6, 0.4, 0.2);
      case ID.LightRed:
        return rgb(1, 0.85, 0.85);
      case ID.LightGreen:
        return rgb(0.88, 1, 0.88);
      case ID.LightBlue:
        return rgb(0.87, 0.94, 1);
      case ID.LightYellow:
        return rgb(1, 1, 0.85);
      case ID.LightCyan:
        return rgb(0.9, 1, 1);
      case ID.LightMagenta:
        return rgb(1, 0.9, 1);
      case ID.LightOrange:
        return rgb(1, 0.9, 0.8);
      case ID.LightPink:
        return rgb(1, 0.925, 0.925);
      case ID.LightPurple:
        return rgb(0.94, 0.88, 0.94);
      case ID.LightBrown:
        return rgb(0.94, 0.91, 0.88);
      case ID.LightGray:
        return rgb(0.85, 0.85, 0.85);
      // the Standard* family, which reads on both light and dark backgrounds
      case ID.StandardRed:
        return rgb(0.93, 0.27, 0.27);
      case ID.StandardGreen:
        return rgb(0.14, 0.8, 0.14);
      case ID.StandardBlue:
        return rgb(0.4, 0.6, 1);
      case ID.StandardGray:
        return rgb(0.62, 0.62, 0.62);
      case ID.StandardCyan:
        return rgb(0, 0.74, 0.74);
      case ID.StandardMagenta:
        return rgb(0.95, 0.43, 0.96);
      case ID.StandardYellow:
        return rgb(1, 0.75, 0);
      case ID.StandardBrown:
        return rgb(0.67, 0.54, 0.42);
      case ID.StandardOrange:
        return rgb(0.98, 0.56, 0.17);
      case ID.StandardPink:
        return rgb(1, 0.51, 0.51);
      case ID.StandardPurple:
        return rgb(0.8, 0.3, 0.8);
      case ID.DarkGray:
        return rgb(0.25, 0.25, 0.25);
      case ID.Transparent:
        return TRANSPARENT;
      default:
        return null;
    }
  }

  /**
   * Parse any colour expression: a named symbol, one of the colour-space heads, or one of the
   * derived forms ({@code Lighter}, {@code Darker}, {@code Blend}, {@code Opacity[o, colour]}).
   *
   * @return the colour, or {@code null} when the expression does not denote one
   */
  public static Color parse(IExpr expr) {
    if (expr == null) {
      return null;
    }
    if (expr.isBuiltInSymbol()) {
      return named((IBuiltInSymbol) expr);
    }
    if (!expr.isAST()) {
      return null;
    }
    IAST ast = (IAST) expr;
    IExpr head = ast.head();
    if (!head.isBuiltInSymbol()) {
      return null;
    }
    switch (((IBuiltInSymbol) head).ordinal()) {
      case ID.RGBColor:
        return parseRGB(unpackChannels(ast));
      case ID.Hue:
        return parseHue(unpackChannels(ast));
      case ID.GrayLevel:
        return parseGrayLevel(unpackChannels(ast));
      case ID.CMYKColor:
        return parseCMYK(unpackChannels(ast));
      case ID.Lighter:
        return lighterDarker(ast, true);
      case ID.Darker:
        return lighterDarker(ast, false);
      case ID.Blend:
        return blend(ast);
      case ID.XYZColor:
        return parseXYZ(unpackChannels(ast));
      case ID.LABColor:
        return parseLAB(unpackChannels(ast));
      case ID.LCHColor:
        return parseLCH(unpackChannels(ast));
      case ID.Opacity:
        // Opacity[o, colour] denotes a colour; plain Opacity[o] is a directive, not a colour
        if (ast.argSize() >= 2) {
          Color base = parse(ast.arg2());
          if (base != null) {
            return withAlpha(base, clamp01(dbl(ast.arg1(), 1.0)));
          }
        }
        return null;
      case ID.LightDarkSwitched:
      case ID.ThemeColor:
      case ID.SystemColor:
        // a static picture shows the colour for a light background
        return ThemeColors.resolve(ast);
      default:
        return null;
    }
  }

  /**
   * A colour whose channels are packed into one list - {@code Hue[{h, s, b}]}, the form
   * {@code Table[RGBColor[RandomReal[1, 3]], ...]} produces - as the same colour with its channels
   * spread out as arguments, so that every parser reads only that one shape.
   */
  private static IAST unpackChannels(IAST ast) {
    if (ast.argSize() == 1 && ast.arg1().isList()) {
      return ((IAST) ast.arg1()).apply(ast.head());
    }
    return ast;
  }

  /**
   * {@code RGBColor[r, g, b]}, {@code RGBColor[r, g, b, a]} and the hex string form
   * {@code RGBColor["#ff0000"]}.
   */
  private static Color parseRGB(IAST ast) {
    if (ast.argSize() == 1) {
      IExpr arg = ast.arg1();
      if (arg.isString()) {
        return parseHex(arg.toString());
      }
      return null;
    }
    if (ast.argSize() < 3) {
      return null;
    }
    double a = ast.argSize() >= 4 ? clamp01(dbl(ast.arg4(), 1.0)) : 1.0;
    return new Color(fclamp(dbl(ast.arg1(), 0)), fclamp(dbl(ast.arg2(), 0)),
        fclamp(dbl(ast.arg3(), 0)), (float) a);
  }

  /**
   * The red, green and blue channels of a <code>Hue</code>, <code>CMYKColor</code>,
   * <code>XYZColor</code>, <code>LABColor</code> or <code>LCHColor</code> with the precision of its
   * arguments, where a {@link Color} keeps 8 bits. The opacity follows if the colour has one.
   *
   * @return <code>null</code> if <code>colour</code> is no such colour with real arguments
   */
  public static double[] rgbChannels(IExpr colour) {
    if (!colour.isAST() || !colour.head().isBuiltInSymbol()) {
      return null;
    }
    final IAST ast = unpackChannels((IAST) colour);
    final int n = ast.argSize();
    if (n == 0 || !ast.forAll(x -> x.isReal())) {
      return null;
    }
    final double[] c = new double[n];
    for (int i = 0; i < n; i++) {
      c[i] = ast.get(i + 1).evalf();
    }
    final double[] rgb;
    final int alpha;
    switch (((IBuiltInSymbol) ast.head()).ordinal()) {
      case ID.Hue:
        rgb = hsbToRgb(c[0], n > 1 ? clamp01(c[1]) : 1.0, n > 2 ? clamp01(c[2]) : 1.0);
        alpha = 3;
        break;
      case ID.CMYKColor:
        if (n < 3) {
          return null;
        }
        rgb = cmykToRgb(c[0], c[1], c[2], n > 3 ? c[3] : 0.0);
        alpha = 4;
        break;
      case ID.XYZColor:
        if (n < 3) {
          return null;
        }
        rgb = xyzToRgb(c[0], c[1], c[2]);
        alpha = 3;
        break;
      case ID.LABColor:
      case ID.LCHColor:
        if (n < 3) {
          return null;
        }
        final double[] lab = ast.isAST(S.LCHColor) ? lchToLab(c[0], c[1], c[2]) : c;
        final double[] xyz = labToXyz(lab[0], lab[1], lab[2]);
        rgb = xyzToRgb(xyz[0], xyz[1], xyz[2]);
        alpha = 3;
        break;
      default:
        return null;
    }
    return n > alpha ? new double[] {rgb[0], rgb[1], rgb[2], clamp01(c[alpha])} : rgb;
  }

  /** Hue in turns, saturation and brightness to red, green and blue. */
  private static double[] hsbToRgb(double h, double s, double b) {
    final double sector = (h - Math.floor(h)) * 6.0;
    final double[] rgb = new double[3];
    for (int i = 0; i < 3; i++) {
      // red is full around the sector 0, green around 2, blue around 4
      final double distance = Math.abs(sector - 2.0 * i);
      final double away = Math.min(distance, 6.0 - distance);
      rgb[i] = b * (1.0 - s * clamp01(away - 1.0));
    }
    return rgb;
  }

  private static double[] cmykToRgb(double c, double m, double y, double k) {
    return new double[] {clamp01((1 - c) * (1 - k)), clamp01((1 - m) * (1 - k)),
        clamp01((1 - y) * (1 - k))};
  }

  private static Color parseHue(IAST ast) {
    if (ast.argSize() < 1) {
      return null;
    }
    float h = (float) dbl(ast.arg1(), 0);
    float s = ast.argSize() >= 2 ? fclamp(dbl(ast.arg2(), 1)) : 1.0f;
    float b = ast.argSize() >= 3 ? fclamp(dbl(ast.arg3(), 1)) : 1.0f;
    double a = ast.argSize() >= 4 ? clamp01(dbl(ast.arg4(), 1.0)) : 1.0;
    Color c = new Color(RGBColor.HSBtoRGB(h, s, b));
    return new Color(c.getRed(), c.getGreen(), c.getBlue(), (int) Math.round(a * 255));
  }

  private static Color parseGrayLevel(IAST ast) {
    if (ast.argSize() < 1) {
      return null;
    }
    float g = fclamp(dbl(ast.arg1(), 0));
    float a = ast.argSize() >= 2 ? fclamp(dbl(ast.arg2(), 1)) : 1.0f;
    return new Color(g, g, g, a);
  }

  private static Color parseCMYK(IAST ast) {
    if (ast.argSize() < 3) {
      return null;
    }
    double c = dbl(ast.arg1(), 0);
    double m = dbl(ast.arg2(), 0);
    double y = dbl(ast.arg3(), 0);
    // CMYKColor(c, m, y) has no black
    double k = ast.argSize() >= 4 ? dbl(ast.arg4(), 0) : 0.0;
    float a = ast.argSize() >= 5 ? fclamp(dbl(ast.get(5), 1)) : 1.0f;
    return rgbColor(cmykToRgb(c, m, y, k), a);
  }

  /**
   * {@code XYZColor[x, y, z]} and {@code XYZColor[x, y, z, a]}, in the CIE 1931 space relative to
   * the D50 white point, converted through linear sRGB.
   */
  private static Color parseXYZ(IAST ast) {
    if (ast.argSize() < 3) {
      return null;
    }
    float a = ast.argSize() >= 4 ? fclamp(dbl(ast.get(4), 1)) : 1.0f;
    return rgbColor(xyzToRgb(dbl(ast.arg1(), 0), dbl(ast.arg2(), 0), dbl(ast.arg3(), 0)), a);
  }

  /**
   * {@code LABColor[l, a, b]} and {@code LABColor[l, a, b, alpha]}, in CIE L*a*b* relative to the
   * D50 white point. The lightness runs 0..1 here and a, b are scaled alike, rather than the 0..100
   * of the underlying space.
   */
  private static Color parseLAB(IAST ast) {
    if (ast.argSize() < 3) {
      return null;
    }
    float alpha = ast.argSize() >= 4 ? fclamp(dbl(ast.get(4), 1)) : 1.0f;
    double[] xyz = labToXyz(dbl(ast.arg1(), 0), dbl(ast.arg2(), 0), dbl(ast.arg3(), 0));
    return rgbColor(xyzToRgb(xyz[0], xyz[1], xyz[2]), alpha);
  }

  /**
   * {@code LCHColor[l, c, h]} and {@code LCHColor[l, c, h, alpha]}: the L*a*b* colour in polar
   * coordinates, the chroma {@code c} scaled like a and b and the hue {@code h} in turns.
   */
  private static Color parseLCH(IAST ast) {
    if (ast.argSize() < 3) {
      return null;
    }
    float alpha = ast.argSize() >= 4 ? fclamp(dbl(ast.get(4), 1)) : 1.0f;
    double[] lab = lchToLab(dbl(ast.arg1(), 0), dbl(ast.arg2(), 0), dbl(ast.arg3(), 0));
    double[] xyz = labToXyz(lab[0], lab[1], lab[2]);
    return rgbColor(xyzToRgb(xyz[0], xyz[1], xyz[2]), alpha);
  }

  /**
   * Lightness, chroma and hue to L*a*b*: <code>a = c Cos(2 Pi h)</code> and
   * <code>b = c Sin(2 Pi h)</code>, the hue <code>h</code> in turns.
   */
  public static double[] lchToLab(double l, double c, double h) {
    double angle = 2.0 * Math.PI * h;
    return new double[] {l, c * Math.cos(angle), c * Math.sin(angle)};
  }

  /** L*a*b* to lightness, chroma and hue, the hue in turns from 0 up to 1. */
  public static double[] labToLch(double l, double a, double b) {
    double h = Math.atan2(b, a) / (2.0 * Math.PI);
    if (h < 0.0) {
      h += 1.0;
    }
    return new double[] {l, Math.hypot(a, b), h};
  }

  private static Color rgbColor(double[] rgb, float alpha) {
    return new Color((float) rgb[0], (float) rgb[1], (float) rgb[2], alpha);
  }

  /**
   * The sRGB primaries in CIE XYZ, adapted to D50 with the Bradford transform from the white
   * points <code>x = 0.31271, y = 0.32902</code> (D65) and <code>x = 0.34567, y = 0.35850</code>
   * (D50). One column per primary.
   */
  private static final double[][] SRGB_TO_XYZ_D50 = {//
      {0.43602191242669813, 0.38510884137388846, 0.14308124062061284}, //
      {0.22247517260243593, 0.7169066111623497, 0.06061821623521407}, //
      {0.013928134067434789, 0.09710156693979348, 0.7141585835116004}};

  /** The inverse of {@link #SRGB_TO_XYZ_D50}. */
  private static final double[][] XYZ_D50_TO_SRGB = inverse(SRGB_TO_XYZ_D50);

  /** The D50 white point, from its chromaticity <code>x = 0.34567, y = 0.35850</code>. */
  private static final double[] D50_WHITE =
      {0.34567 / 0.35850, 1.0, (1.0 - 0.34567 - 0.35850) / 0.35850};

  /**
   * sRGB to CIE XYZ, relative to the D50 white point: the channels are linearised by the sRGB
   * transfer function and then multiplied by the sRGB primaries adapted from D65 to D50. Pure red,
   * green and blue give the three columns of the matrix.
   */
  public static double[] rgbToXyz(double r, double g, double b) {
    return times(SRGB_TO_XYZ_D50, linearSRGB(r), linearSRGB(g), linearSRGB(b));
  }

  /**
   * CIE XYZ relative to D50 to sRGB, each channel clipped to <code>0.0 ... 1.0</code> before the
   * sRGB transfer curve is applied.
   */
  public static double[] xyzToRgb(double x, double y, double z) {
    double[] linear = times(XYZ_D50_TO_SRGB, x, y, z);
    for (int i = 0; i < 3; i++) {
      linear[i] = gamma(Math.max(0.0, Math.min(1.0, linear[i])));
    }
    return linear;
  }

  /**
   * CIE XYZ to L*a*b*, both relative to D50, with the lightness in <code>0.0 ... 1.0</code> and
   * a*, b* divided by 100 alike.
   */
  public static double[] xyzToLab(double x, double y, double z) {
    double fx = labForward(x / D50_WHITE[0]);
    double fy = labForward(y / D50_WHITE[1]);
    double fz = labForward(z / D50_WHITE[2]);
    return new double[] {(116.0 * fy - 16.0) / 100.0, 5.0 * (fx - fy), 2.0 * (fy - fz)};
  }

  /** The inverse of {@link #xyzToLab(double, double, double)}. */
  public static double[] labToXyz(double l, double a, double b) {
    double fy = (l * 100.0 + 16.0) / 116.0;
    double fx = fy + a / 5.0;
    double fz = fy - b / 2.0;
    return new double[] {D50_WHITE[0] * labInverse(fx), D50_WHITE[1] * labInverse(fy),
        D50_WHITE[2] * labInverse(fz)};
  }

  private static double labForward(double t) {
    // the linear segment near black keeps the transform invertible where the cube root flattens
    return t > 216.0 / 24389.0 ? Math.cbrt(t) : t * (24389.0 / 27.0) / 116.0 + 16.0 / 116.0;
  }

  private static double labInverse(double t) {
    return t > 6.0 / 29.0 ? t * t * t : 3.0 * (6.0 / 29.0) * (6.0 / 29.0) * (t - 4.0 / 29.0);
  }

  private static double[] times(double[][] m, double x, double y, double z) {
    return new double[] {m[0][0] * x + m[0][1] * y + m[0][2] * z,
        m[1][0] * x + m[1][1] * y + m[1][2] * z, m[2][0] * x + m[2][1] * y + m[2][2] * z};
  }

  /** The inverse of a regular 3 x 3 matrix, by its adjugate. */
  private static double[][] inverse(double[][] m) {
    double[][] adj = new double[3][3];
    for (int i = 0; i < 3; i++) {
      for (int j = 0; j < 3; j++) {
        int r1 = (j + 1) % 3, r2 = (j + 2) % 3, c1 = (i + 1) % 3, c2 = (i + 2) % 3;
        adj[i][j] = m[r1][c1] * m[r2][c2] - m[r1][c2] * m[r2][c1];
      }
    }
    double det = m[0][0] * adj[0][0] + m[0][1] * adj[1][0] + m[0][2] * adj[2][0];
    for (double[] row : adj) {
      for (int j = 0; j < 3; j++) {
        row[j] /= det;
      }
    }
    return adj;
  }

  /** The sRGB transfer function undone: a channel value in proportion to the light it stands for. */
  private static double linearSRGB(double c) {
    if (c <= 0.04045) {
      return c / 12.92;
    }
    return Math.pow((c + 0.055) / 1.055, 2.4);
  }

  private static double gamma(double linear) {
    if (linear <= 0.0031308) {
      return 12.92 * linear;
    }
    return 1.055 * Math.pow(linear, 1.0 / 2.4) - 0.055;
  }

  private static Color parseHex(String raw) {
    String s = raw.replace("\"", "").trim();
    if (s.startsWith("#")) {
      s = s.substring(1);
    }
    try {
      if (s.length() == 3) {
        int r = Integer.parseInt(s.substring(0, 1).repeat(2), 16);
        int g = Integer.parseInt(s.substring(1, 2).repeat(2), 16);
        int b = Integer.parseInt(s.substring(2, 3).repeat(2), 16);
        return new Color(r, g, b);
      }
      if (s.length() == 6) {
        return new Color(Integer.parseInt(s.substring(0, 2), 16),
            Integer.parseInt(s.substring(2, 4), 16), Integer.parseInt(s.substring(4, 6), 16));
      }
      if (s.length() == 8) {
        return new Color(Integer.parseInt(s.substring(0, 2), 16),
            Integer.parseInt(s.substring(2, 4), 16), Integer.parseInt(s.substring(4, 6), 16),
            Integer.parseInt(s.substring(6, 8), 16));
      }
    } catch (NumberFormatException nfe) {
      return null;
    }
    return null;
  }

  private static Color lighterDarker(IAST ast, boolean lighter) {
    if (ast.argSize() < 1) {
      return null;
    }
    Color base = parse(ast.arg1());
    if (base == null) {
      return null;
    }
    double fraction = ast.argSize() >= 2 ? clamp01(dbl(ast.arg2(), 1.0 / 3.0)) : 1.0 / 3.0;
    float r = base.getRed() / 255.0f;
    float g = base.getGreen() / 255.0f;
    float b = base.getBlue() / 255.0f;
    float a = base.getAlpha() / 255.0f;
    if (lighter) {
      return new Color(fclamp(r * (1 - fraction) + fraction), fclamp(g * (1 - fraction) + fraction),
          fclamp(b * (1 - fraction) + fraction), a);
    }
    return new Color(fclamp(r * (1 - fraction)), fclamp(g * (1 - fraction)),
        fclamp(b * (1 - fraction)), a);
  }

  /** {@code Blend[{c1, c2, ...}]} and {@code Blend[{c1, c2, ...}, x]}. */
  private static Color blend(IAST ast) {
    if (ast.argSize() < 1 || !ast.arg1().isList()) {
      return null;
    }
    IAST list = (IAST) ast.arg1();
    int n = list.argSize();
    if (n == 0) {
      return null;
    }
    if (n == 1) {
      return parse(list.arg1());
    }
    double x = ast.argSize() >= 2 ? clamp01(dbl(ast.arg2(), 0.5)) : 0.5;
    // x runs across the whole list: 0 is the first colour, 1 the last
    double scaled = x * (n - 1);
    int lo = (int) Math.floor(scaled);
    if (lo >= n - 1) {
      lo = n - 2;
    }
    double t = scaled - lo;
    Color a = parse(list.get(lo + 1));
    Color b = parse(list.get(lo + 2));
    if (a == null || b == null) {
      return a != null ? a : b;
    }
    return new Color(fclamp(mix(a.getRed(), b.getRed(), t) / 255.0),
        fclamp(mix(a.getGreen(), b.getGreen(), t) / 255.0),
        fclamp(mix(a.getBlue(), b.getBlue(), t) / 255.0),
        fclamp(mix(a.getAlpha(), b.getAlpha(), t) / 255.0));
  }

  private static double mix(int a, int b, double t) {
    return a * (1 - t) + b * t;
  }

  /** A copy of {@code c} whose alpha is multiplied by {@code factor}. */
  /**
   * A colour that may be wrapped in a {@code Directive}, or written as a bare list of directives.
   *
   * <p>
   * {@code Background -> Directive({Opacity(0.5), Orange})} is the documented way to let an
   * {@code Overlay} layer show the one beneath it, so the opacity has to survive into the colour. A
   * plain {@code Opacity(o)} is a factor rather than a colour, which is why {@link #parse} cannot
   * read it on its own; here it multiplies whichever colour the directive also carries.
   *
   * @return the colour, or {@code null} when the expression does not denote one
   */
  public static Color parseDirective(IExpr expr) {
    Color direct = parse(expr);
    if (direct != null) {
      return direct;
    }
    IAST parts;
    if (expr.isList()) {
      parts = (IAST) expr;
    } else if (expr.isAST(S.Directive)) {
      IAST directive = (IAST) expr;
      // Directive({a, b}) and Directive(a, b) mean the same thing
      parts = directive.argSize() == 1 && directive.arg1().isList() ? (IAST) directive.arg1()
          : directive;
    } else {
      return null;
    }
    Color color = null;
    double opacity = 1.0;
    for (int i = 1; i <= parts.argSize(); i++) {
      IExpr part = parts.get(i);
      if (part.isAST(S.Opacity, 2)) {
        opacity = clamp01(dbl(((IAST) part).arg1(), 1.0));
        continue;
      }
      Color c = parseDirective(part);
      if (c != null) {
        // the last colour wins, as it would when the directives are applied in order
        color = c;
      }
    }
    return color == null ? null : withAlpha(color, opacity);
  }

  public static Color withAlpha(Color c, double factor) {
    int alpha = (int) Math.round(clamp01(c.getAlpha() / 255.0 * factor) * 255);
    return new Color(c.getRed(), c.getGreen(), c.getBlue(), alpha);
  }

  /**
   * The SVG paint value for a colour: {@code "none"} when it is fully transparent, otherwise an
   * {@code rgb(...)} triple. The alpha channel is emitted separately by {@link #alphaOf}, because
   * SVG carries opacity in its own attribute.
   */
  public static String css(Color c) {
    if (c == null || c.getAlpha() == 0) {
      return "none";
    }
    return String.format(Locale.US, "rgb(%d,%d,%d)", c.getRed(), c.getGreen(), c.getBlue());
  }

  /** The opacity of a colour combined with an {@code Opacity} directive, in 0..1. */
  public static double alphaOf(Color c, double directiveOpacity) {
    if (c == null) {
      return 0.0;
    }
    return clamp01(c.getAlpha() / 255.0 * directiveOpacity);
  }

  private static Color rgb(double r, double g, double b) {
    return new Color(fclamp(r), fclamp(g), fclamp(b), 1.0f);
  }

  private static float fclamp(double v) {
    return (float) Math.max(0.0, Math.min(1.0, v));
  }

  private static double clamp01(double v) {
    if (Double.isNaN(v)) {
      return 1.0;
    }
    return Math.max(0.0, Math.min(1.0, v));
  }

  /** Numeric value of an expression, or {@code def} when it is not numeric. */
  public static double dbl(IExpr expr, double def) {
    if (expr == null) {
      return def;
    }
    if (expr instanceof INumber) {
      return ((INumber) expr).reDoubleValue();
    }
    double d = expr.evalfNaN();
    return Double.isNaN(d) ? def : d;
  }

  /**
   * The four sides <code>{left, right, bottom, top}</code> of a margin or padding: one number for
   * all sides or <code>{{left, right}, {bottom, top}}</code>; {@code null} for any other form.
   */
  static double[] sideValues(IExpr value) {
    double all = dbl(value, Double.NaN);
    if (!Double.isNaN(all)) {
      return new double[] {all, all, all, all};
    // CPD-OFF side specs parsed to doubles and to frame flags
    }
    if (value.isList() && ((IAST) value).argSize() >= 2) {
      IAST list = (IAST) value;
      if (list.arg1().isList() && list.arg2().isList()) {
        IAST lr = (IAST) list.arg1();
        IAST bt = (IAST) list.arg2();
        // CPD-ON
        return new double[] {dbl(lr.arg1(), 0), dbl(lr.arg2(), 0), dbl(bt.arg1(), 0),
            dbl(bt.arg2(), 0)};
      }
    }
    return null;
  }
}
