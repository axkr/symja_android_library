package org.matheclipse.core.expression.data;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.apache.commons.text.similarity.LevenshteinDistance;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.expression.DataExpr;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * The measurements of a classifier on a test set, which <code>ClassifierMeasurements(c, test)
 * </code> returns. <code>m(prop)</code> gives a property, <code>m({prop1, prop2, ...})</code> a
 * list of them:
 *
 * <ul>
 * <li><code>"Accuracy"</code> - the fraction of correctly classified test examples
 * <li><code>"Error"</code> - the fraction of misclassified test examples
 * <li><code>"ConfusionMatrix"</code> - the counts of test examples per actual class (row) and
 * decided class (column), the classes of the classifier and of the test set in canonical order; a
 * last column counts the examples left undecided, which is always zero here
 * <li><code>"ConfusionMatrixPlot"</code> - the confusion matrix as a picture, each cell shaded by
 * its count from white (none) over gold to orange (the largest), with the class counts at the
 * right and the decision counts below
 * <li><code>"Recall"</code> - per actual class the fraction classified correctly
 * <li><code>"AccuracyBaseline"</code> - the accuracy of always deciding the most common test class
 * <li><code>"GeometricMeanProbability"</code> - the geometric mean of the probabilities the
 * classifier gives the actual classes, <code>0.0</code> if one of them is impossible
 * <li><code>"MeanCrossEntropy"</code> - the mean of <code>-Log(p)</code> over those probabilities
 * <li><code>"Probabilities"</code> - those probabilities, one per test example
 * <li><code>"EvaluationTime"</code> - the seconds one call <code>c(x)</code> takes,
 * <code>"BatchEvaluationTime"</code> the seconds per example of classifying the whole test set
 * <li><code>"Examples"</code> - the test set as a list of rules <code>example -&gt; class</code>
 * <li><code>"ClassifierFunction"</code>, <code>"Properties"</code>
 * </ul>
 *
 * <p>
 * An unknown property prints <code>ClassifierMeasurementsObject::elmntavs</code> with the nearest
 * known name, or <code>ClassifierMeasurementsObject::elmntav</code>, and leaves the call
 * unevaluated.
 *
 * <p>
 * The head of the object is <code>ClassifierMeasurementsObject</code>; calls with the object as
 * head are dispatched to the evaluator of <code>ClassifierMeasurements</code>.
 */
public class ClassifierMeasurementsObjectExpr extends DataExpr<ClassifierFunctionExpr> {

  private static final long serialVersionUID = -2715932204551764081L;

  private static final String[] PROPERTIES = {"Accuracy", "AccuracyBaseline",
      "BatchEvaluationTime", "ClassifierFunction", "ConfusionMatrix", "ConfusionMatrixPlot",
      "Error", "EvaluationTime", "Examples", "GeometricMeanProbability", "MeanCrossEntropy",
      "Probabilities", "Properties", "Recall"};

  /** At most this many single calls <code>c(x)</code> are timed for the evaluation time. */
  private static final int TIMED_CALLS = 8;

  /** The test set <code>{x1 -&gt; c1, ...}</code>. */
  private final IAST testSet;

  /** The classes of the classifier and of the test set, in canonical order. */
  private final IAST classes;

  /** The class index of each test example and the index of its decided class. */
  private final int[] actual;
  private final int[] decided;

  /**
   * The probability the classifier gives the actual class of each test example; <code>0.0</code>
   * for a class the classifier doesn't know.
   */
  private final double[] actualProbability;

  /** The seconds of one call <code>c(x)</code> and of one example in the whole test set. */
  private final double evaluationTime;
  private final double batchEvaluationTime;

  /**
   * Classify the test set.
   *
   * @param classifier the classifier
   * @param testSet a non-empty list of rules <code>example -&gt; class</code>
   * @return <code>null</code> if an example can't be classified
   */
  public static ClassifierMeasurementsObjectExpr newInstance(ClassifierFunctionExpr classifier,
      IAST testSet, EvalEngine engine) {
    ClassifierModel model = classifier.toData();
    IAST modelClasses = model.classes();
    List<IExpr> all = new ArrayList<IExpr>();
    modelClasses.forEach(c -> all.add(c));
    for (int i = 1; i < testSet.size(); i++) {
      IExpr c = testSet.get(i).second();
      if (!all.contains(c)) {
        all.add(c);
      }
    }
    IExpr[] sorted = all.toArray(new IExpr[all.size()]);
    Arrays.sort(sorted);
    IAST classes = F.List(sorted);
    int n = testSet.argSize();
    int[] actual = new int[n];
    int[] decided = new int[n];
    double[] actualProbability = new double[n];
    long start = System.nanoTime();
    for (int i = 0; i < n; i++) {
      IAST rule = (IAST) testSet.get(i + 1);
      double[] p = model.probabilities(rule.first(), engine);
      if (p == null) {
        return null;
      }
      int index = ClassifierModel.decision(p);
      actual[i] = classes.indexOf(rule.second()) - 1;
      decided[i] = classes.indexOf(modelClasses.get(index + 1)) - 1;
      int known = modelClasses.indexOf(rule.second());
      actualProbability[i] = known > 0 ? p[known - 1] : 0.0;
    }
    double batchEvaluationTime = (System.nanoTime() - start) * 1.0e-9 / n;
    // a single call goes through the evaluator, as c(x) does
    int calls = Math.min(n, TIMED_CALLS);
    start = System.nanoTime();
    for (int i = 1; i <= calls; i++) {
      engine.evaluate(F.unaryAST1(classifier, testSet.get(i).first()));
    }
    double evaluationTime = (System.nanoTime() - start) * 1.0e-9 / calls;
    return new ClassifierMeasurementsObjectExpr(classifier, testSet, classes, actual, decided,
        actualProbability, evaluationTime, batchEvaluationTime);
  }

  private ClassifierMeasurementsObjectExpr(ClassifierFunctionExpr classifier, IAST testSet,
      IAST classes, int[] actual, int[] decided, double[] actualProbability,
      double evaluationTime, double batchEvaluationTime) {
    super(S.ClassifierMeasurements, classifier);
    this.testSet = testSet;
    this.classes = classes;
    this.actual = actual;
    this.decided = decided;
    this.actualProbability = actualProbability;
    this.evaluationTime = evaluationTime;
    this.batchEvaluationTime = batchEvaluationTime;
  }

  /**
   * Evaluate <code>m(prop)</code> or <code>m({prop1, prop2, ...})</code>.
   *
   * @return {@link F#NIL} if a property isn't known
   */
  public IExpr evaluate(IAST ast, EvalEngine engine) {
    if (ast.argSize() != 1) {
      return F.NIL;
    }
    return property(ast.arg1(), engine);
  }

  /**
   * The value of a property or of a list of properties; a message names the first unknown one.
   *
   * @return {@link F#NIL} if a property isn't known
   */
  public IExpr property(IExpr name, EvalEngine engine) {
    IExpr value = property(name);
    if (value.isPresent()) {
      return value;
    }
    if (name.isString()) {
      String nearest = nearestProperty(name.toString());
      if (nearest != null) {
        // "`1`" is not an available property. Did you mean "`2`" instead?
        return Errors.printMessage(S.ClassifierMeasurementsObject, "elmntavs",
            F.list(name, F.stringx(nearest)), engine);
      }
      // "`1`" is not an available property.
      return Errors.printMessage(S.ClassifierMeasurementsObject, "elmntav", F.list(name), engine);
    }
    if (name.isList()) {
      for (IExpr element : (IAST) name) {
        if (element.isString() && property(element).isNIL()) {
          // "`1`" is not an available property.
          return Errors.printMessage(S.ClassifierMeasurementsObject, "elmntav",
              F.list(element), engine);
        }
      }
    }
    return F.NIL;
  }

  /** The known property nearest to <code>name</code>, or <code>null</code> if none is near. */
  private static String nearestProperty(String name) {
    LevenshteinDistance distance = LevenshteinDistance.getDefaultInstance();
    String nearest = null;
    int best = Integer.MAX_VALUE;
    for (String candidate : PROPERTIES) {
      int d = distance.apply(name, candidate);
      if (d < best) {
        best = d;
        nearest = candidate;
      }
    }
    return 3 * best <= name.length() ? nearest : null;
  }

  /** The value of a property or of a list of properties, or {@link F#NIL} if one isn't known. */
  public IExpr property(IExpr name) {
    if (name.isList()) {
      IAST names = (IAST) name;
      IASTAppendable result = F.ListAlloc(names.argSize());
      for (int i = 1; i < names.size(); i++) {
        IExpr value = property(names.get(i));
        if (value.isNIL()) {
          return F.NIL;
        }
        result.append(value);
      }
      return result;
    }
    if (!name.isString()) {
      return F.NIL;
    }
    final int k = classes.argSize();
    switch (name.toString()) {
      case "Accuracy":
        return F.num(accuracy());
      case "Error":
        return F.num(1.0 - accuracy());
      case "ConfusionMatrix": {
        int[][] counts = confusion();
        // the last column counts the undecided examples
        return F.mapRange(0, k, i -> F.mapRange(0, k + 1, j -> F.ZZ(j < k ? counts[i][j] : 0)));
      }
      case "ConfusionMatrixPlot":
        return confusionMatrixPlot();
      case "Recall": {
        int[][] counts = confusion();
        IASTAppendable rules = F.ListAlloc(k);
        for (int i = 0; i < k; i++) {
          int total = 0;
          for (int j = 0; j < k; j++) {
            total += counts[i][j];
          }
          if (total > 0) {
            rules.append(F.Rule(classes.get(i + 1), F.num((double) counts[i][i] / total)));
          }
        }
        return F.assoc(rules);
      }
      case "AccuracyBaseline":
        return F.num(accuracyBaseline());
      case "GeometricMeanProbability":
        return F.num(geometricMeanProbability());
      case "MeanCrossEntropy": {
        double entropy = meanCrossEntropy();
        return Double.isInfinite(entropy) ? F.CInfinity : F.num(entropy);
      }
      case "EvaluationTime":
        return F.num(evaluationTime);
      case "BatchEvaluationTime":
        return F.num(batchEvaluationTime);
      case "ClassifierFunction":
        return fData;
      case "Examples":
        return testSet;
      case "Probabilities":
        return F.mapRange(0, actualProbability.length, i -> F.num(actualProbability[i]));
      case "Properties":
        return F.mapRange(0, PROPERTIES.length, i -> F.stringx(PROPERTIES[i]));
      default:
        return F.NIL;
    }
  }

  /** The method of the classifier, such as <code>"LogisticRegression"</code>. */
  public String method() {
    return fData.toData().method();
  }

  /** The number of test examples. */
  public int exampleNumber() {
    return actual.length;
  }

  /** The fraction of correctly classified test examples. */
  public double accuracy() {
    int count = 0;
    for (int i = 0; i < actual.length; i++) {
      if (actual[i] == decided[i]) {
        count++;
      }
    }
    return (double) count / actual.length;
  }

  /** The accuracy of always deciding the most common test class. */
  public double accuracyBaseline() {
    int[] frequency = new int[classes.argSize()];
    int most = 0;
    for (int i = 0; i < actual.length; i++) {
      most = Math.max(most, ++frequency[actual[i]]);
    }
    return (double) most / actual.length;
  }

  /**
   * The standard error of a fraction <code>p</code> measured on the test set,
   * <code>Sqrt(p (1-p) / (n-1))</code>; <code>NaN</code> for a single test example.
   */
  public double fractionError(double p) {
    int n = actual.length;
    return n > 1 ? Math.sqrt(p * (1.0 - p) / (n - 1)) : Double.NaN;
  }

  /** The mean of <code>-Log(p)</code> over the probabilities of the actual classes. */
  public double meanCrossEntropy() {
    double sum = 0.0;
    for (double p : actualProbability) {
      sum -= Math.log(p);
    }
    return sum / actualProbability.length;
  }

  /**
   * The standard error of {@link #meanCrossEntropy()}: the standard deviation of the
   * <code>-Log(p)</code> values over <code>Sqrt(n)</code>; <code>NaN</code> for a single test
   * example or an impossible actual class.
   */
  public double meanCrossEntropyError() {
    int n = actualProbability.length;
    double mean = meanCrossEntropy();
    if (n < 2 || !Double.isFinite(mean)) {
      return Double.NaN;
    }
    double sum = 0.0;
    for (double p : actualProbability) {
      double d = -Math.log(p) - mean;
      sum += d * d;
    }
    return Math.sqrt(sum / (n - 1) / n);
  }

  /** The geometric mean of the probabilities of the actual classes. */
  public double geometricMeanProbability() {
    return Math.exp(-meanCrossEntropy());
  }

  /**
   * The standard error of {@link #geometricMeanProbability()}: half the distance of
   * <code>Exp(-(h-e))</code> and <code>Exp(-(h+e))</code> for the mean cross entropy <code>h</code>
   * and its error <code>e</code>, which is <code>Exp(-h) Sinh(e)</code>.
   */
  public double geometricMeanProbabilityError() {
    return geometricMeanProbability() * Math.sinh(meanCrossEntropyError());
  }

  /** The seconds one call <code>c(x)</code> takes. */
  public double evaluationTime() {
    return evaluationTime;
  }

  /** The seconds per example of classifying the whole test set. */
  public double batchEvaluationTime() {
    return batchEvaluationTime;
  }

  private int[][] confusion() {
    int k = classes.argSize();
    int[][] counts = new int[k][k];
    for (int i = 0; i < actual.length; i++) {
      counts[actual[i]][decided[i]]++;
    }
    return counts;
  }

  /**
   * The cell colours at <code>0, 1/3, 2/3, 1</code> of the scale, from a pale yellow over gold to
   * orange; the colours in between are interpolated linearly. A cell without examples is white.
   */
  private static final double[][] SHADES = {{0.9573502646, 0.9572819998, 0.8962716006},
      {0.9132520882, 0.7906463333, 0.4628378669}, {0.8602432795, 0.5588307223, 0.0069580961},
      {1.0, 0.42, 0.0}};

  /**
   * The shade of a cell at <code>f</code> on the scale from 0 to 1.
   *
   * @see #scaleOf(int, int[])
   */
  private static IExpr shade(double f) {
    double scaled = Math.max(0.0, Math.min(1.0, f)) * (SHADES.length - 1);
    int i = Math.min((int) scaled, SHADES.length - 2);
    double t = scaled - i;
    double[] from = SHADES[i];
    double[] to = SHADES[i + 1];
    return F.RGBColor(F.num(from[0] + t * (to[0] - from[0])),
        F.num(from[1] + t * (to[1] - from[1])), F.num(from[2] + t * (to[2] - from[2])));
  }

  /**
   * The place of a positive count on the colour scale: the mean of its fraction of the largest
   * count and of its rank among the distinct positive counts over their number. Counts
   * <code>1, 2, ..., n</code> are spread evenly; a few large counts don't push the smaller ones to
   * the pale end.
   *
   * @param count a positive count of the matrix
   * @param distinct the distinct positive counts of the matrix, ascending
   */
  private static double scaleOf(int count, int[] distinct) {
    int rank = Arrays.binarySearch(distinct, count) + 1;
    int largest = distinct[distinct.length - 1];
    return 0.5 * ((double) rank / distinct.length + (double) count / largest);
  }

  /** The font sizes of the class names and counts, of the cell counts and of the axis titles. */
  private static final int LABEL_FONT = 15;
  private static final int CELL_FONT = 12;
  private static final int TITLE_FONT = 12;

  /**
   * The confusion matrix as a picture: a row per actual class and a column per decided class, the
   * class names above and left of it, the class counts right of it and the decision counts below.
   */
  public IAST confusionMatrixPlot() {
    final int k = classes.argSize();
    int[][] counts = confusion();
    int[] rowTotal = new int[k];
    int[] columnTotal = new int[k];
    java.util.TreeSet<Integer> nonZero = new java.util.TreeSet<Integer>();
    for (int i = 0; i < k; i++) {
      for (int j = 0; j < k; j++) {
        rowTotal[i] += counts[i][j];
        columnTotal[j] += counts[i][j];
        if (counts[i][j] > 0) {
          nonZero.add(counts[i][j]);
        }
      }
    }
    final int[] distinct = nonZero.stream().mapToInt(Integer::intValue).toArray();
    // the size of a cell in pixels; lengths below are in cells
    double cell = k <= 3 ? 96.0 : Math.max(26.0, 300.0 / k);
    double charWidth = 0.6 * LABEL_FONT / cell;
    double gap = 6.0 / cell;
    double tick = 4.0 / cell;
    double titleHeight = 1.4 * TITLE_FONT / cell;
    int nameLength = 1;
    int rowTotalLength = 1;
    int columnTotalLength = 1;
    for (int i = 0; i < k; i++) {
      nameLength = Math.max(nameLength, classes.get(i + 1).toString().length());
      rowTotalLength = Math.max(rowTotalLength, Integer.toString(rowTotal[i]).length());
      columnTotalLength = Math.max(columnTotalLength, Integer.toString(columnTotal[i]).length());
    }
    double nameWidth = gap + tick + nameLength * charWidth;
    double rightWidth = gap + tick + rowTotalLength * charWidth;
    double bottomHeight = gap + tick + columnTotalLength * charWidth;

    IASTAppendable primitives = F.ListAlloc();
    IASTAppendable cells = F.ListAlloc();
    cells.append(F.EdgeForm(S.None));
    IASTAppendable texts = F.ListAlloc();
    IASTAppendable ticks = F.ListAlloc();
    for (int i = 0; i < k; i++) {
      // row i of the matrix lies between y = k-1-i and y = k-i
      double y = k - i - 0.5;
      for (int j = 0; j < k; j++) {
        // a cell without examples is white
        cells.append(counts[i][j] > 0 ? shade(scaleOf(counts[i][j], distinct))
            : F.RGBColor(F.num(1.0), F.num(1.0), F.num(1.0)));
        cells.append(F.Rectangle(F.list(F.ZZ(j), F.ZZ(k - 1 - i)), F.list(F.ZZ(j + 1), F.ZZ(k - i))));
        texts.append(text(F.ZZ(counts[i][j]), CELL_FONT, j + 0.5, y, 0, 0, false));
      }
      IExpr name = classes.get(i + 1);
      // the class names left of the rows and above the columns
      texts.append(text(name, LABEL_FONT, -tick - gap, y, 1, 0, false));
      texts.append(text(name, LABEL_FONT, i + 0.5, k + tick + gap, -1, 0, true));
      texts.append(text(F.ZZ(rowTotal[i]), LABEL_FONT, k + tick + gap, y, -1, 0, false));
      texts.append(text(F.ZZ(columnTotal[i]), LABEL_FONT, i + 0.5, -tick - gap, 1, 0, true));
      ticks.append(F.Line(F.list(point(-tick, y), point(0, y))));
      ticks.append(F.Line(F.list(point(k, y), point(k + tick, y))));
      ticks.append(F.Line(F.list(point(i + 0.5, k), point(i + 0.5, k + tick))));
      ticks.append(F.Line(F.list(point(i + 0.5, -tick), point(i + 0.5, 0))));
    }
    double left = -nameWidth - gap - titleHeight;
    double bottom = -bottomHeight - gap - titleHeight;
    texts.append(F.ast(new IExpr[] {
        F.Style(F.stringx("actual class"), F.ZZ(TITLE_FONT), F.GrayLevel(0.3)),
        point(-nameWidth - gap, k / 2.0), F.List(F.C0, F.CN1), F.List(F.C0, F.C1)}, S.Text));
    texts.append(F.Text(F.Style(F.stringx("predicted class"), F.ZZ(TITLE_FONT), F.GrayLevel(0.3)),
        point(k / 2.0, -bottomHeight - gap), F.List(F.C0, F.C1)));
    primitives.append(cells);
    primitives.append(F.list(F.GrayLevel(0.4), F.Line(F.List(point(0, 0), point(k, 0),
        point(k, k), point(0, k), point(0, 0))), ticks));
    primitives.append(texts);

    double right = k + rightWidth + gap;
    double top = k + nameWidth + gap;
    double width = right - left;
    double height = top - bottom;
    return F.Graphics(primitives,
        F.List(F.Rule(S.PlotRange, F.list(F.list(F.num(left), F.num(right)),
            F.list(F.num(bottom), F.num(top)))), F.Rule(S.PlotRangePadding, S.None),
            F.Rule(S.ImagePadding, F.C0), F.Rule(S.AspectRatio, F.num(height / width)),
            F.Rule(S.ImageSize, F.ZZ((int) Math.round(width * cell)))));
  }

  private static IAST point(double x, double y) {
    return F.list(F.num(x), F.num(y));
  }

  /**
   * A label at <code>(x, y)</code>, the point at <code>(ox, oy)</code> of its box; a vertical label
   * reads from bottom to top.
   */
  private static IAST text(IExpr label, int fontSize, double x, double y, int ox, int oy,
      boolean vertical) {
    IAST style = F.Style(label, F.ZZ(fontSize));
    if (vertical) {
      return F.ast(new IExpr[] {style, point(x, y), F.List(F.ZZ(ox), F.ZZ(oy)),
          F.List(F.C0, F.C1)}, S.Text);
    }
    return F.Text(style, point(x, y), F.list(F.ZZ(ox), F.ZZ(oy)));
  }

  @Override
  public IExpr copy() {
    return new ClassifierMeasurementsObjectExpr(fData, testSet, classes, actual, decided,
        actualProbability, evaluationTime, batchEvaluationTime);
  }

  @Override
  public boolean equals(final Object obj) {
    if (this == obj) {
      return true;
    }
    if (obj instanceof ClassifierMeasurementsObjectExpr) {
      ClassifierMeasurementsObjectExpr other = (ClassifierMeasurementsObjectExpr) obj;
      return fData.equals(other.fData) && testSet.equals(other.testSet);
    }
    return false;
  }

  @Override
  public int hashCode() {
    return 613 + 31 * fData.hashCode() + testSet.hashCode();
  }

  @Override
  public ISymbol head() {
    return S.ClassifierMeasurementsObject;
  }

  @Override
  public ISymbol topHead() {
    // calls m(prop) are evaluated by ClassifierMeasurements
    return S.ClassifierMeasurements;
  }

  @Override
  public IAST normal(boolean nilIfUnevaluated) {
    return F.unaryAST1(S.ClassifierMeasurementsObject, summary());
  }

  private IExpr summary() {
    return F.assoc(F.list(F.Rule(F.stringx("Method"), F.stringx(method())),
        F.Rule(F.stringx("ExampleNumber"), F.ZZ(actual.length))));
  }

  /** A summary: the method of the classifier and the number of test examples. */
  @Override
  public String toString() {
    boolean relaxed = EvalEngine.get().isRelaxedSyntax();
    return (relaxed ? "ClassifierMeasurementsObject(" : "ClassifierMeasurementsObject[")
        + summary().toString() + (relaxed ? ")" : "]");
  }
}
