package org.matheclipse.core.reflection.system;

import java.util.Arrays;
import java.util.List;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.DimensionReducerFunctionExpr;
import org.matheclipse.core.expression.data.DimensionReducerModel;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.patternmatching.IPatternMatcher;

/**
 * <code>DimensionReduction(data, n)</code> - the <code>DimensionReducerFunction</code> which gives
 * vectors of the dimension <code>n</code> for vectors like the rows of the matrix
 * <code>data</code>; without <code>n</code> the least dimension which keeps 95 percent of the
 * variance. <code>DimensionReduction(data, n, prop)</code> gives <code>"ReducerFunction"</code>,
 * <code>"ReducedVectors"</code>, <code>"ReconstructedData"</code> or a list of them.
 * <code>DimensionReduce(data, n)</code> gives the reduced vectors.
 *
 * <p>
 * The methods are <code>"PrincipalComponentsAnalysis"</code>, also as <code>"Linear"</code> and as
 * the automatic method, for the data with the standard deviation 1 in each column,
 * <code>"LatentSemanticAnalysis"</code>, which doesn't change the data, and
 * <code>"MultidimensionalScaling"</code>, which for the distances of vectors gives the principal
 * components of the data with their own scale.
 */
public class DimensionReduction extends AbstractEvaluator {

  private static final List<String> KNOWN_METHODS = TrainingMethod.names("Autoencoder", "Hadamard",
      "Isomap", "LLE", "LatentSemanticAnalysis", "Linear", "MultidimensionalScaling",
      "PrincipalComponentsAnalysis", "TSNE", "UMAP");

  private static final List<String> METHODS =
      TrainingMethod.names(DimensionReducerModel.LATENT_SEMANTIC_ANALYSIS, DimensionReducerModel.LINEAR,
          DimensionReducerModel.MULTIDIMENSIONAL_SCALING,
          DimensionReducerModel.PRINCIPAL_COMPONENTS);

  /** The largest dimension above the one of the data. */
  private static final int MAX_DIMENSION = 1000;

  private final IBuiltInSymbol head;

  /** @param head <code>DimensionReduction</code> or <code>DimensionReduce</code> */
  public DimensionReduction(IBuiltInSymbol head) {
    this.head = head;
  }

  @Override
  public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
    if (ast.head() != head || ast.argSize() < 1) {
      return F.NIL;
    }
    ast = ast.setAtCopy(1, TrainingMethod.dense(ast.arg1()));
    final TrainingMethod method = TrainingMethod.of(ast, KNOWN_METHODS, METHODS, engine);
    if (method == null || method.argSize > (head == S.DimensionReduce ? 2 : 3)
        || method.positiveInteger(head, "", engine) != 0) {
      return F.NIL;
    }
    final double[][] x = TrainingMethod.rows(ast.arg1());
    if (x == null) {
      // A matrix of real numbers is expected instead of `1`.
      return Errors.printMessage(head, "rmat", F.list(ast.arg1()), engine);
    }
    int dimension = 0;
    if (method.argSize >= 2 && ast.arg2() != S.Automatic) {
      dimension = ast.arg2().toIntDefault(-1);
      final int limit = Math.max(MAX_DIMENSION, x[0].length);
      if (dimension < 1 || dimension > limit) {
        // The dimension `1` should be an integer between 1 and `2`.
        return Errors.printMessage(head, "dim", F.list(ast.arg2(), F.ZZ(limit)), engine);
      }
    }
    final String name = method.name == null ? DimensionReducerModel.LINEAR : method.name;
    final DimensionReducerModel model = DimensionReducerModel.train(name, x, dimension,
        !ast.arg1().first().isList(), engine);
    if (head == S.DimensionReduce) {
      return property(model, x, F.stringx("ReducedVectors"));
    }
    return method.argSize == 3 ? property(model, x, ast.arg3())
        : DimensionReducerFunctionExpr.newInstance(model);
  }

  /** @return {@link F#NIL} if there is no such property */
  static @AllowNIL IExpr property(DimensionReducerModel model, double[][] x, IExpr property) {
    if (property.isList()) {
      final IASTAppendable result = F.ListAlloc(property.argSize());
      for (IExpr name : (IAST) property) {
        final IExpr value = name.isList() ? F.NIL : property(model, x, name);
        if (value.isNIL()) {
          return F.NIL;
        }
        result.append(value);
      }
      return result;
    }
    switch (property.isString() ? property.toString() : "") {
      case "ReducerFunction":
        return DimensionReducerFunctionExpr.newInstance(model);
      case "ReducedVectors":
        return F.mapRange(0, x.length, i -> TrainingMethod.vector(model.reduce(x[i])));
      case "ReconstructedData":
      case "ReconstructedVectors":
        return F.mapRange(0, x.length, i -> {
          final double[] vector = model.reconstruct(x[i]);
          return model.isScalar() ? F.num(vector[0]) : TrainingMethod.vector(vector);
        });
      default:
        return F.NIL;
    }
  }

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    TrainingMethod.putMessages(newSymbol);
    newSymbol.putMessage(IPatternMatcher.SET, "rmat",
        F.stringx("A matrix of real numbers is expected instead of `1`."));
    newSymbol.putMessage(IPatternMatcher.SET, "dim",
        F.stringx("The dimension `1` should be an integer between 1 and `2`."));
  }

  /** <code>DimensionReducerFunction</code>, see {@link DimensionReducerFunctionExpr}. */
  public static final class DimensionReducerFunction extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.head() instanceof DimensionReducerFunctionExpr) {
        final DimensionReducerModel model =
            ((DimensionReducerFunctionExpr) ast.head()).model();
        if (ast.argSize() < 1 || ast.argSize() > 2) {
          return F.NIL;
        }
        final IExpr x = TrainingMethod.dense(ast.arg1());
        final boolean matrix = x.isList() && !x.isEmptyList() && x.first().isList();
        final boolean vector = model.isScalar() ? !x.isList() : !matrix;
        final double[][] rows = (model.isScalar() ? matrix : !x.isList()) ? null
            : TrainingMethod.rows(vector ? F.list(x) : x);
        if (rows == null || rows[0].length != model.inputDimension()) {
          // The data being evaluated is not formatted correctly.
          return Errors.printMessage(S.DimensionReducerFunction, "mlbddataev", F.CEmptyList,
              engine);
        }
        final IExpr property = ast.isAST2() ? ast.arg2() : F.stringx("ReducedVectors");
        if (!vector) {
          return property(model, rows, property);
        }
        if (property.isList()) {
          return ((IAST) property).map(name -> F.binaryAST2(ast.head(), x, name), 1);
        }
        final IExpr result = property(model, rows, property);
        return result.isList() ? result.first() : result;
      }
      if (ast.head() == S.DimensionReducerFunction && ast.isAST1()
          && ast.arg1().isAssociation()) {
        final IAssociation definition = (IAssociation) ast.arg1();
        final IExpr method = definition.getValue(F.stringx("Method"));
        final double[] center = TrainingMethod.row(definition.getValue(F.stringx("Center")));
        final double[][] matrix =
            TrainingMethod.rows(definition.getValue(F.stringx("Matrix")));
        final IExpr divisors = definition.getValue(F.stringx("Scale"));
        final double[] scale = divisors.isAST(S.Missing)
            ? TrainingMethod.row(F.constantArray(F.CD1, center == null ? 1 : center.length))
            : TrainingMethod.row(divisors);
        final boolean scalar = definition.getValue(F.stringx("Scalar")).isTrue();
        if (method.isString() && center != null && matrix != null && scale != null
            && matrix.length == center.length && scale.length == center.length
            && Arrays.stream(scale).allMatch(s -> s > 0.0) && !(scalar && center.length > 1)) {
          return DimensionReducerFunctionExpr.newInstance(
              new DimensionReducerModel(method.toString(), center, scale, matrix, scalar));
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return null;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.putMessage(IPatternMatcher.SET, "mlbddataev",
          F.stringx("The data being evaluated is not formatted correctly."));
    }
  }
}
