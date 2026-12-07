package org.matheclipse.io.servlet;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.GraphicsUtil;
import org.matheclipse.core.expression.data.ClassifierMeasurementsObjectExpr;

/**
 * The HTML panel which shows a <code>ClassifierMeasurementsObject</code> result: a title bar, a
 * table of the main measurements with their standard errors, and the confusion matrix picture.
 */
final class ClassifierMeasurementsPanel {

  /** The colour of the measurements whose value is a fraction or a time. */
  private static final String ESTIMATE_COLOR = "#8c6d4f";

  /** The colour of the standard errors after the other measurements. */
  private static final String ERROR_COLOR = "#888888";

  private ClassifierMeasurementsPanel() {}

  static String html(ClassifierMeasurementsObjectExpr m, EvalEngine engine) {
    StringBuilder buf = new StringBuilder();
    buf.append("<div class=\"symja-classifier-measurements\" style=\"display: inline-block; ")
        .append("border: 1px solid #c9c9c9; border-radius: 3px; background: #ffffff; ")
        .append("font-family: sans-serif; font-size: 14px; color: #222222;\">");
    buf.append("<div style=\"background: #f3f3f3; border-bottom: 1px solid #dddddd; ")
        .append("padding: 5px 12px; font-size: 16px; color: #555555;\">")
        .append("Classifier Measurements</div>");
    buf.append("<table style=\"border-collapse: collapse; margin: 8px 12px;\">");
    row(buf, "Classifier method", escape(m.method()));
    row(buf, "Number of test examples", Integer.toString(m.exampleNumber()));
    double accuracy = m.accuracy();
    row(buf, "Accuracy", percent(accuracy, m.fractionError(accuracy)));
    double baseline = m.accuracyBaseline();
    row(buf, "Accuracy baseline", percent(baseline, m.fractionError(baseline)));
    double entropy = m.meanCrossEntropy();
    double entropyError = m.meanCrossEntropyError();
    double mean = m.geometricMeanProbability();
    row(buf, "Geometric mean of probabilities",
        withError(mean, m.geometricMeanProbabilityError()));
    row(buf, "Mean cross entropy",
        Double.isInfinite(entropy) ? "\u221E" : withError(entropy, entropyError));
    row(buf, "Single evaluation time", estimate(time(m.evaluationTime()) + "/example"));
    double batch = m.batchEvaluationTime();
    row(buf, "Batch evaluation speed", estimate(speed(batch)));
    buf.append("</table>");
    StringBuilder svg = new StringBuilder();
    if (GraphicsUtil.renderGraphics2DSVG(svg, m.confusionMatrixPlot(), true, engine)) {
      buf.append("<div style=\"padding: 4px 12px 12px 12px;\">").append(svg).append("</div>");
    }
    buf.append("</div>");
    return buf.toString();
  }

  private static void row(StringBuilder buf, String label, String value) {
    buf.append("<tr><td style=\"text-align: right; color: #666666; padding: 4px 12px 4px 0; ")
        .append("border-right: 1px solid #cccccc; white-space: nowrap;\">").append(label)
        .append("</td><td style=\"padding: 4px 0 4px 12px; white-space: nowrap;\">")
        .append(value).append("</td></tr>");
  }

  private static String estimate(String text) {
    return "<span style=\"color: " + ESTIMATE_COLOR + ";\">" + text + "</span>";
  }

  private static String small(String text, String color) {
    return "<span style=\"font-size: 11px; color: " + color + ";\">" + text + "</span>";
  }

  /** A fraction in percent with its standard error, both rounded to the error's last digit. */
  private static String percent(double p, double error) {
    if (!(error > 0.0)) {
      return estimate(round(100.0 * p, 0) + "%");
    }
    int decimals = decimals(100.0 * error);
    return estimate("(" + round(100.0 * p, decimals) + small(" \u00B1 ", ESTIMATE_COLOR)
        + small(round(100.0 * error, decimals), ESTIMATE_COLOR) + ")%");
  }

  /** A value with three significant digits and its standard error with two. */
  private static String withError(double value, double error) {
    String text = significant(value, 3);
    if (error > 0.0 && Double.isFinite(error)) {
      text += small(" \u00B1 " + significant(error, 2), ERROR_COLOR);
    }
    return text;
  }

  /** A time in seconds with three significant digits in seconds, milliseconds or microseconds. */
  private static String time(double seconds) {
    if (seconds >= 1.0) {
      return significant(seconds, 3) + " s";
    }
    if (seconds >= 1.0e-3) {
      return significant(seconds * 1.0e3, 3) + " ms";
    }
    return significant(seconds * 1.0e6, 3) + " \u00B5s";
  }

  /**
   * The number of examples classified per second, per millisecond or per microsecond, whichever
   * keeps the number below 1000.
   *
   * @param seconds the seconds per example
   */
  private static String speed(double seconds) {
    if (!(seconds > 0.0)) {
      return "\u221E";
    }
    double perSecond = 1.0 / seconds;
    if (perSecond < 1.0e3) {
      return significant(perSecond, 3) + " examples/s";
    }
    if (perSecond < 1.0e6) {
      return significant(perSecond * 1.0e-3, 3) + " examples/ms";
    }
    return significant(perSecond * 1.0e-6, 3) + " examples/\u00B5s";
  }

  /** The number of decimals which keep two significant digits of <code>x &gt; 0</code>. */
  private static int decimals(double x) {
    int exponent = (int) Math.floor(Math.log10(x));
    return Math.max(0, 1 - exponent);
  }

  private static String round(double x, int decimals) {
    return BigDecimal.valueOf(x).setScale(decimals, RoundingMode.HALF_EVEN).toPlainString();
  }

  /**
   * <code>x</code> with <code>digits</code> significant digits; below <code>10^-5</code> as
   * <code>m&times;10^e</code>.
   */
  private static String significant(double x, int digits) {
    if (x == 0.0 || !Double.isFinite(x)) {
      return x == 0.0 ? "0" : Double.toString(x);
    }
    if (Math.abs(x) < 1.0e-5) {
      int exponent = (int) Math.floor(Math.log10(Math.abs(x)));
      String mantissa = significant(x / Math.pow(10.0, exponent), digits);
      if (mantissa.startsWith("10")) {
        // the mantissa rounded up to the next power of ten
        exponent++;
        mantissa = significant(x / Math.pow(10.0, exponent), digits);
      }
      return mantissa + "\u00D710<sup>" + exponent + "</sup>";
    }
    BigDecimal value = new BigDecimal(x).round(new MathContext(digits, RoundingMode.HALF_EVEN));
    // 0.08 with two significant digits is written 0.080
    int scale = Math.max(0, digits - 1 - (int) Math.floor(Math.log10(Math.abs(value.doubleValue()))));
    return value.setScale(scale, RoundingMode.HALF_EVEN).toPlainString();
  }

  /** The page translates no named character entities, so only the markup characters are escaped. */
  private static String escape(String text) {
    return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
  }
}
