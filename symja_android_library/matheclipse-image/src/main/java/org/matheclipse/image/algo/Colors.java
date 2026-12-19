package org.matheclipse.image.algo;

import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.graphics.svg.ColorUtil;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;

/**
 * Colours as the image functions need them: four floats <code>{r, g, b, a}</code> in
 * <code>0.0 ... 1.0</code>, whatever directive they were written as.
 *
 * <p>
 * The colour space conversions here all round trip through RGB, because that is the only thing an
 * <code>ImageExpr</code> can store. <code>"LAB"</code>, <code>"XYZ"</code> and <code>"LUV"</code>
 * have channels that do not fit in <code>0.0 ... 1.0</code>, so they appear here only as a
 * measurement - {@link #distance} - and as the spaces a single colour directive is converted from
 * or into ({@link #toXyzaDouble}), not as colour spaces an image can be converted into.
 */
public final class Colors {

  private Colors() {}

  /**
   * The colour <code>expr</code> denotes.
   *
   * @return <code>{r, g, b, a}</code> in <code>0.0 ... 1.0</code>, or <code>null</code> if
   *         <code>expr</code> is not a colour
   */
  public static float[] toRgba(IExpr expr) {
    if (expr.isAST()) {
      IAST ast = (IAST) expr;
      IExpr head = ast.head();
      if (head == S.RGBColor) {
        return withAlpha(components(ast, 3), ast, 4);
      }
      if (head == S.GrayLevel) {
        float[] gray = components(ast, 1);
        if (gray == null) {
          return null;
        }
        return withAlpha(new float[] {gray[0], gray[0], gray[0]}, ast, 2);
      }
      if (head == S.Hue) {
        float[] hsb = ast.argSize() == 1 //
            ? new float[] {(float) ast.arg1().evalfNaN(), 1.0f, 1.0f}
            : components(ast, 3);
        if (hsb == null || Float.isNaN(hsb[0])) {
          return null;
        }
        return withAlpha(hsbToRgb(hsb), ast, 4);
      }
      if (head == S.CMYKColor) {
        double[] rgba = toRgbaDouble(ast);
        return rgba == null ? null
            : new float[] {(float) rgba[0], (float) rgba[1], (float) rgba[2], (float) rgba[3]};
      }
      if (head == S.XYZColor || head == S.LABColor || head == S.LCHColor
          || head == S.LUVColor) {
        double[] rgba = toRgbaDouble(ast);
        return rgba == null ? null
            : new float[] {(float) rgba[0], (float) rgba[1], (float) rgba[2], (float) rgba[3]};
      }
      if (ast.isList()) {
        if (ast.argSize() == 1) {
          float[] gray = components(ast, 1);
          return gray == null ? null : new float[] {gray[0], gray[0], gray[0], 1.0f};
        }
        if (ast.argSize() == 3) {
          return withAlpha(components(ast, 3), ast, 4);
        }
        if (ast.argSize() == 4) {
          float[] rgb = components(ast, 3);
          return rgb == null ? null : withAlpha(rgb, ast, 4);
        }
        return null;
      }
      return null;
    }
    double gray = expr.evalfNaN();
    if (Double.isNaN(gray)) {
      return null;
    }
    return new float[] {(float) gray, (float) gray, (float) gray, 1.0f};
  }

  /**
   * The colour <code>expr</code> denotes, in machine doubles: an <code>RGBColor</code> or a
   * <code>GrayLevel</code> keeps the digits it was written with, where {@link #toRgba(IExpr)}
   * rounds them to floats. The other directives are converted through {@link #toRgba(IExpr)}.
   *
   * @return <code>{r, g, b, a}</code>, or <code>null</code> if <code>expr</code> is not a colour
   */
  public static double[] toRgbaDouble(IExpr expr) {
    if (expr.isAST(S.RGBColor) || expr.isAST(S.GrayLevel)) {
      IAST ast = (IAST) expr;
      boolean gray = ast.isAST(S.GrayLevel);
      int count = gray ? 1 : 3;
      if (ast.argSize() < count) {
        return null;
      }
      double[] result = new double[] {0.0, 0.0, 0.0, 1.0};
      for (int i = 0; i < count; i++) {
        result[i] = ast.get(i + 1).evalfNaN();
        if (Double.isNaN(result[i])) {
          return null;
        }
      }
      if (gray) {
        result[1] = result[0];
        result[2] = result[0];
      }
      if (ast.argSize() > count) {
        double alpha = ast.get(count + 1).evalfNaN();
        if (!Double.isNaN(alpha)) {
          result[3] = alpha;
        }
      }
      return result;
    }
    if (expr.isAST(S.Hue) && expr.argSize() != 2 && expr.argSize() <= 4) {
      // Hue(h) or Hue(h, s, b) with an optional alpha
      IAST ast = (IAST) expr;
      double[] hsba = {0.0, 1.0, 1.0, 1.0};
      for (int i = 1; i <= ast.argSize(); i++) {
        hsba[i - 1] = ast.get(i).evalfNaN();
        if (Double.isNaN(hsba[i - 1])) {
          return null;
        }
      }
      double[] rgb = hsbToRgb(hsba[0], hsba[1], hsba[2]);
      return new double[] {rgb[0], rgb[1], rgb[2], hsba[3]};
    }
    if (expr.isAST(S.CMYKColor)) {
      // CMYKColor(c, m, y) has no black; a fifth channel is the alpha
      IAST ast = (IAST) expr;
      int n = ast.argSize();
      if (n < 3 || n > 5) {
        return null;
      }
      double[] cmyka = {0.0, 0.0, 0.0, 0.0, 1.0};
      for (int i = 1; i <= n; i++) {
        cmyka[i - 1] = ast.get(i).evalfNaN();
        if (Double.isNaN(cmyka[i - 1])) {
          return null;
        }
      }
      double k = cmyka[3];
      return new double[] {(1.0 - cmyka[0]) * (1.0 - k), (1.0 - cmyka[1]) * (1.0 - k),
          (1.0 - cmyka[2]) * (1.0 - k), cmyka[4]};
    }
    if (expr.isAST(S.XYZColor) || expr.isAST(S.LABColor) || expr.isAST(S.LCHColor)
        || expr.isAST(S.LUVColor)) {
      double[] xyza = toXyzaDouble(expr);
      if (xyza == null) {
        return null;
      }
      double[] rgb = ColorUtil.xyzToRgb(xyza[0], xyza[1], xyza[2]);
      return new double[] {rgb[0], rgb[1], rgb[2], xyza[3]};
    }
    float[] rgba = toRgba(expr);
    if (rgba == null) {
      return null;
    }
    return new double[] {rgba[0], rgba[1], rgba[2], rgba[3]};
  }

  /**
   * The grey level of an RGB colour, weighting the channels by how bright they look:
   * <code>0.299 r + 0.587 g + 0.114 b</code>.
   */
  public static double grayLevel(double r, double g, double b) {
    return 0.299 * r + 0.587 * g + 0.114 * b;
  }

  /**
   * sRGB to CIE XYZ, relative to the D50 white point, see
   * {@link ColorUtil#rgbToXyz(double, double, double)}.
   */
  public static double[] rgbToXyz(double r, double g, double b) {
    return ColorUtil.rgbToXyz(r, g, b);
  }

  /**
   * The CIE XYZ coordinates, relative to D50, of a colour directive: an <code>XYZColor</code> or a
   * <code>LABColor</code> is converted without going through the clipped RGB channels.
   *
   * @return <code>{x, y, z, alpha}</code>, or <code>null</code> if <code>expr</code> is not a
   *         colour
   */
  public static double[] toXyzaDouble(IExpr expr) {
    if (expr.isAST(S.XYZColor) || expr.isAST(S.LABColor) || expr.isAST(S.LCHColor)
        || expr.isAST(S.LUVColor)) {
      double[] channels = channelsWithAlpha((IAST) expr);
      if (channels == null) {
        return null;
      }
      double[] xyz = channels;
      if (expr.isAST(S.LCHColor)) {
        double[] lab = ColorUtil.lchToLab(channels[0], channels[1], channels[2]);
        xyz = ColorUtil.labToXyz(lab[0], lab[1], lab[2]);
      } else if (expr.isAST(S.LABColor)) {
        xyz = ColorUtil.labToXyz(channels[0], channels[1], channels[2]);
      } else if (expr.isAST(S.LUVColor)) {
        xyz = luvToXyz(channels[0], channels[1], channels[2]);
      }
      return new double[] {xyz[0], xyz[1], xyz[2], channels[3]};
    }
    double[] rgba = toRgbaDouble(expr);
    if (rgba == null) {
      return null;
    }
    double[] xyz = ColorUtil.rgbToXyz(rgba[0], rgba[1], rgba[2]);
    return new double[] {xyz[0], xyz[1], xyz[2], rgba[3]};
  }

  /**
   * The three channels and the alpha of <code>LABColor(c1, c2, c3)</code> or
   * <code>XYZColor(c1, c2, c3, alpha)</code>, or of the same with the channels in one list.
   *
   * @return <code>null</code> if a channel is no real number
   */
  private static double[] channelsWithAlpha(IAST ast) {
    if (ast.argSize() == 1 && ast.arg1().isList()) {
      ast = ((IAST) ast.arg1()).apply(ast.head());
    }
    if (ast.argSize() < 3 || ast.argSize() > 4) {
      return null;
    }
    double[] result = new double[] {0.0, 0.0, 0.0, 1.0};
    for (int i = 1; i <= ast.argSize(); i++) {
      result[i - 1] = ast.get(i).evalfNaN();
      if (Double.isNaN(result[i - 1])) {
        return null;
      }
    }
    return result;
  }

  /** An <code>RGBColor</code> expression, with the alpha argument only when it is not opaque. */
  public static IAST toRGBColor(float[] rgba) {
    if (rgba.length >= 4 && rgba[3] < 1.0f) {
      return F.RGBColor(F.num(rgba[0]), F.num(rgba[1]), F.num(rgba[2]), F.num(rgba[3]));
    }
    return F.RGBColor(F.num(rgba[0]), F.num(rgba[1]), F.num(rgba[2]));
  }

  // ---------------------------------------------------------------- colour spaces

  /** RGB to hue, saturation, brightness, all in <code>0.0 ... 1.0</code>. */
  public static float[] rgbToHsb(float[] rgb) {
    float[] hsb = new float[3];
    java.awt.Color.RGBtoHSB(to255(rgb[0]), to255(rgb[1]), to255(rgb[2]), hsb);
    return hsb;
  }

  /** Hue, saturation, brightness to RGB. */
  public static float[] hsbToRgb(float[] hsb) {
    double[] rgb = hsbToRgb(hsb[0], hsb[1], hsb[2]);
    return new float[] {(float) rgb[0], (float) rgb[1], (float) rgb[2]};
  }

  /**
   * Hue, saturation and brightness of a colour, each in <code>0.0 ... 1.0</code>, from the
   * channels in machine doubles, not rounded to bytes.
   */
  public static double[] rgbToHsb(double r, double g, double b) {
    double max = Math.max(r, Math.max(g, b));
    double min = Math.min(r, Math.min(g, b));
    double range = max - min;
    double saturation = max > 0.0 ? range / max : 0.0;
    double hue = 0.0;
    if (range > 0.0) {
      if (r == max) {
        hue = (g - b) / range;
      } else if (g == max) {
        hue = 2.0 + (b - r) / range;
      } else {
        hue = 4.0 + (r - g) / range;
      }
      hue /= 6.0;
      if (hue < 0.0) {
        hue += 1.0;
      }
    }
    return new double[] {hue, saturation, max};
  }

  /**
   * The red, green and blue of a hue, saturation and brightness, the channels as they are, not
   * rounded to bytes: <code>Hue(0.75)</code> is <code>RGBColor(0.5, 0, 1)</code>.
   */
  public static double[] hsbToRgb(double hue, double saturation, double brightness) {
    double h6 = (hue - Math.floor(hue)) * 6.0;
    int sector = (int) Math.floor(h6);
    double f = h6 - sector;
    double p = brightness * (1.0 - saturation);
    double q = brightness * (1.0 - saturation * f);
    double t = brightness * (1.0 - saturation * (1.0 - f));
    switch (sector % 6) {
      case 0:
        return new double[] {brightness, t, p};
      case 1:
        return new double[] {q, brightness, p};
      case 2:
        return new double[] {p, brightness, t};
      case 3:
        return new double[] {p, q, brightness};
      case 4:
        return new double[] {t, p, brightness};
      default:
        return new double[] {brightness, p, q};
    }
  }

  /** The white point of the XYZ coordinates: the XYZ coordinates of RGB white, D50. */
  private static final double[] WHITE = ColorUtil.rgbToXyz(1.0, 1.0, 1.0);

  /**
   * CIE XYZ to CIE L*u*v*, both relative to the white point D50, with the lightness in
   * <code>0.0 ... 1.0</code> and u*, v* divided by 100 alike, as for <code>LABColor</code>.
   */
  public static double[] xyzToLuv(double x, double y, double z) {
    double yr = y / WHITE[1];
    double l = yr > 216.0 / 24389.0 ? 116.0 * Math.cbrt(yr) - 16.0 : 24389.0 / 27.0 * yr;
    double d = x + 15.0 * y + 3.0 * z;
    if (d == 0.0 || l == 0.0) {
      return new double[] {l / 100.0, 0.0, 0.0};
    }
    double dw = WHITE[0] + 15.0 * WHITE[1] + 3.0 * WHITE[2];
    double u = 13.0 * l * (4.0 * x / d - 4.0 * WHITE[0] / dw);
    double v = 13.0 * l * (9.0 * y / d - 9.0 * WHITE[1] / dw);
    return new double[] {l / 100.0, u / 100.0, v / 100.0};
  }

  /** The inverse of {@link #xyzToLuv(double, double, double)}. */
  public static double[] luvToXyz(double l, double u, double v) {
    double lightness = 100.0 * l;
    if (lightness <= 0.0) {
      return new double[] {0.0, 0.0, 0.0};
    }
    double dw = WHITE[0] + 15.0 * WHITE[1] + 3.0 * WHITE[2];
    double up = 100.0 * u / (13.0 * lightness) + 4.0 * WHITE[0] / dw;
    double vp = 100.0 * v / (13.0 * lightness) + 9.0 * WHITE[1] / dw;
    double y = WHITE[1] * (lightness > 8.0 //
        ? Math.pow((lightness + 16.0) / 116.0, 3) : lightness * 27.0 / 24389.0);
    if (vp == 0.0) {
      return new double[] {0.0, y, 0.0};
    }
    return new double[] {y * 9.0 * up / (4.0 * vp), y,
        y * (12.0 - 3.0 * up - 20.0 * vp) / (4.0 * vp)};
  }

  /** RGB to cyan, magenta, yellow, black. */
  public static float[] rgbToCmyk(float[] rgb) {
    float black = 1.0f - Math.max(rgb[0], Math.max(rgb[1], rgb[2]));
    if (black >= 1.0f) {
      return new float[] {0.0f, 0.0f, 0.0f, 1.0f};
    }
    float scale = 1.0f - black;
    return new float[] {(1.0f - rgb[0] - black) / scale, (1.0f - rgb[1] - black) / scale,
        (1.0f - rgb[2] - black) / scale, black};
  }

  /** Cyan, magenta, yellow, black to RGB. */
  public static float[] cmykToRgb(float[] cmyk) {
    float scale = 1.0f - cmyk[3];
    return new float[] {(1.0f - cmyk[0]) * scale, (1.0f - cmyk[1]) * scale,
        (1.0f - cmyk[2]) * scale};
  }

  /**
   * The CIE L*a*b* coordinates, relative to D50, of a colour directive, with the lightness in
   * <code>0 ... 100</code>.
   *
   * @return <code>{L, a, b}</code> or <code>null</code> if <code>expr</code> is not a colour
   */
  public static double[] lab100(IExpr expr) {
    double[] xyza = toXyzaDouble(expr);
    if (xyza == null) {
      return null;
    }
    double[] lab = ColorUtil.xyzToLab(xyza[0], xyza[1], xyza[2]);
    return new double[] {100.0 * lab[0], 100.0 * lab[1], 100.0 * lab[2]};
  }

  /**
   * The CIE L*a*b* coordinates, relative to D50, of the sRGB channels <code>0 ... 1</code>, with
   * the lightness in <code>0 ... 100</code>.
   */
  public static double[] lab100(float[] rgb) {
    double[] xyz = ColorUtil.rgbToXyz(rgb[0], rgb[1], rgb[2]);
    double[] lab = ColorUtil.xyzToLab(xyz[0], xyz[1], xyz[2]);
    return new double[] {100.0 * lab[0], 100.0 * lab[1], 100.0 * lab[2]};
  }

  /**
   * The colour difference of two L*a*b* colours (lightness <code>0 ... 100</code>), divided by
   * 100, so that black and white are <code>1.0</code> apart in CIE76.
   *
   * @param method <code>"CIE76"</code> (the Euclidean distance), <code>"CIE94"</code> or
   *        <code>"CIE2000"</code>
   * @return the distance or <code>NaN</code> for an unknown method
   */
  public static double labDistance(double[] lab1, double[] lab2, String method) {
    switch (method) {
      case "CIE76":
        return Math.sqrt(square(lab1[0] - lab2[0]) + square(lab1[1] - lab2[1])
            + square(lab1[2] - lab2[2])) / 100.0;
      case "CIE94":
        return cie94(lab1, lab2) / 100.0;
      case "CIE2000":
        return ciede2000(lab1, lab2) / 100.0;
      default:
        return Double.NaN;
    }
  }

  private static double square(double x) {
    return x * x;
  }

  /** CIE94 with the graphic arts weights <code>kL = 1, K1 = 0.045, K2 = 0.015</code>. */
  private static double cie94(double[] lab1, double[] lab2) {
    double c1 = Math.hypot(lab1[1], lab1[2]);
    double c2 = Math.hypot(lab2[1], lab2[2]);
    double dL = lab1[0] - lab2[0];
    double dC = c1 - c2;
    double dH2 = square(lab1[1] - lab2[1]) + square(lab1[2] - lab2[2]) - dC * dC;
    double sC = 1.0 + 0.045 * c1;
    double sH = 1.0 + 0.015 * c1;
    return Math.sqrt(dL * dL + square(dC / sC) + Math.max(dH2, 0.0) / (sH * sH));
  }

  /** CIEDE2000 with <code>kL = kC = kH = 1</code>. */
  private static double ciede2000(double[] lab1, double[] lab2) {
    double l1 = lab1[0], a1 = lab1[1], b1 = lab1[2];
    double l2 = lab2[0], a2 = lab2[1], b2 = lab2[2];
    double cBar = (Math.hypot(a1, b1) + Math.hypot(a2, b2)) / 2.0;
    double cBar7 = Math.pow(cBar, 7.0);
    double g = 0.5 * (1.0 - Math.sqrt(cBar7 / (cBar7 + Math.pow(25.0, 7.0))));
    double a1p = (1.0 + g) * a1;
    double a2p = (1.0 + g) * a2;
    double c1p = Math.hypot(a1p, b1);
    double c2p = Math.hypot(a2p, b2);
    double h1p = hueDegrees(b1, a1p);
    double h2p = hueDegrees(b2, a2p);
    double dLp = l2 - l1;
    double dCp = c2p - c1p;
    double dhp = 0.0;
    if (c1p * c2p != 0.0) {
      dhp = h2p - h1p;
      if (dhp > 180.0) {
        dhp -= 360.0;
      } else if (dhp < -180.0) {
        dhp += 360.0;
      }
    }
    double dHp = 2.0 * Math.sqrt(c1p * c2p) * Math.sin(Math.toRadians(dhp / 2.0));
    double lBarp = (l1 + l2) / 2.0;
    double cBarp = (c1p + c2p) / 2.0;
    double hBarp = h1p + h2p;
    if (c1p * c2p != 0.0) {
      if (Math.abs(h1p - h2p) <= 180.0) {
        hBarp /= 2.0;
      } else {
        hBarp = hBarp < 360.0 ? (hBarp + 360.0) / 2.0 : (hBarp - 360.0) / 2.0;
      }
    }
    double t = 1.0 - 0.17 * Math.cos(Math.toRadians(hBarp - 30.0))
        + 0.24 * Math.cos(Math.toRadians(2.0 * hBarp))
        + 0.32 * Math.cos(Math.toRadians(3.0 * hBarp + 6.0))
        - 0.20 * Math.cos(Math.toRadians(4.0 * hBarp - 63.0));
    double dTheta = 30.0 * Math.exp(-square((hBarp - 275.0) / 25.0));
    double cBarp7 = Math.pow(cBarp, 7.0);
    double rC = 2.0 * Math.sqrt(cBarp7 / (cBarp7 + Math.pow(25.0, 7.0)));
    double sL = 1.0 + 0.015 * square(lBarp - 50.0) / Math.sqrt(20.0 + square(lBarp - 50.0));
    double sC = 1.0 + 0.045 * cBarp;
    double sH = 1.0 + 0.015 * cBarp * t;
    double rT = -Math.sin(Math.toRadians(2.0 * dTheta)) * rC;
    return Math.sqrt(square(dLp / sL) + square(dCp / sC) + square(dHp / sH)
        + rT * (dCp / sC) * (dHp / sH));
  }

  private static double hueDegrees(double b, double a) {
    if (a == 0.0 && b == 0.0) {
      return 0.0;
    }
    double h = Math.toDegrees(Math.atan2(b, a));
    return h < 0.0 ? h + 360.0 : h;
  }

  // ------------------------------------------------------------------- internals

  private static float[] components(IAST ast, int count) {
    if (ast.argSize() < count) {
      return null;
    }
    float[] values = new float[count];
    for (int i = 0; i < count; i++) {
      double value = ast.get(i + 1).evalfNaN();
      if (Double.isNaN(value)) {
        return null;
      }
      values[i] = (float) value;
    }
    return values;
  }

  private static float[] withAlpha(float[] rgb, IAST ast, int alphaPosition) {
    if (rgb == null) {
      return null;
    }
    float alpha = 1.0f;
    if (ast.size() > alphaPosition) {
      double value = ast.get(alphaPosition).evalfNaN();
      if (!Double.isNaN(value)) {
        alpha = (float) value;
      }
    }
    return new float[] {rgb[0], rgb[1], rgb[2], alpha};
  }

  private static int to255(float value) {
    int scaled = Math.round(value * 255.0f);
    if (scaled < 0) {
      return 0;
    }
    return scaled > 255 ? 255 : scaled;
  }
}
