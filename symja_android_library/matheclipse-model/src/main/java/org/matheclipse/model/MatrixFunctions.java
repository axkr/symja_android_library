package org.matheclipse.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import org.hipparchus.linear.Array2DRowRealMatrix;
import org.hipparchus.linear.RealMatrix;
import org.hipparchus.linear.SingularValueDecomposition;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * The functions of the package <code>Modelica.Math.Matrices</code> which use the Fortran library
 * LAPACK there. The matrix has to be known; the right sides of linear equations may contain
 * variables.
 */
final class MatrixFunctions {

  private static final String PACKAGE = "Modelica.Math.Matrices.";

  /** The names of the functions with the names of their arguments. */
  static final Map<String, List<String>> ARGUMENTS = Map.of( //
      PACKAGE + "solve", List.of("A", "b"), //
      PACKAGE + "solve2", List.of("A", "B"), //
      PACKAGE + "leastSquares", List.of("A", "b", "rcond"), //
      PACKAGE + "inv", List.of("A"), //
      PACKAGE + "det", List.of("A"), //
      PACKAGE + "rank", List.of("A", "eps"), //
      PACKAGE + "eigenValues", List.of("A"), //
      PACKAGE + "singularValues", List.of("A"));

  private MatrixFunctions() {}

  /** The values of the outputs of a function. */
  static List<IExpr> call(String name, Map<String, IExpr> values, UnaryOperator<IExpr> known,
      EvalEngine engine) {
    IAST a = matrix(ExternalFunctions.argument(values, "A", name), name, known);
    int rows = a.argSize();
    int columns = a.arg1().argSize();
    String function = name.substring(PACKAGE.length());
    if (rows != columns && List.of("solve", "solve2", "inv", "det", "eigenValues")
        .contains(function)) {
      throw FlatModel.unsupported("not a square matrix as the argument of " + name);
    }
    return switch (function) {
      case "solve", "solve2" -> {
        String id = function.equals("solve") ? "b" : "B";
        yield List.of(times(inverse(a, name, engine),
            ExternalFunctions.argument(values, id, name), engine));
      }
      case "inv" -> List.of(inverse(a, name, engine));
      case "det" -> List.of(engine.evaluate(F.unaryAST1(S.Det, a)));
      case "leastSquares" -> {
        SingularValueDecomposition svd = decomposition(a, engine);
        double limit = values.containsKey("rcond")
            ? engine.evalDouble(known.apply(values.get("rcond")))
            : 100 * Math.ulp(1.0);
        yield leastSquares(svd, limit, ExternalFunctions.argument(values, "b", name), engine);
      }
      case "rank" -> {
        double[] sigma = decomposition(a, engine).getSingularValues();
        double eps = values.containsKey("eps") ? engine.evalDouble(known.apply(values.get("eps")))
            : 0.0;
        yield List.of(F.ZZ(rank(sigma,
            eps > 0.0 ? eps : Math.max(rows, columns) * sigma[0] * Math.ulp(1.0))));
      }
      case "singularValues" -> singularValues(a, engine);
      default -> eigenvalues(a, name, engine);
    };
  }

  private static IAST matrix(IExpr value, String name, UnaryOperator<IExpr> known) {
    IExpr a;
    try {
      a = ModelicaArrays.map(value, known);
    } catch (ArgumentTypeException changing) {
      // the function around the call may be evaluated with numbers
      throw new Procedure.NotSymbolicException(
          "the matrix of " + name + " isn't known before the simulation");
    }
    int[] dimensions = ModelicaArrays.dimensions(a);
    if (dimensions == null || dimensions.length != 2 || dimensions[0] == 0 || dimensions[1] == 0) {
      throw FlatModel.unsupported("not a matrix as the argument of " + name + ": " + a);
    }
    return (IAST) a;
  }

  private static IExpr times(IExpr a, IExpr b, EvalEngine engine) {
    return engine.evaluate(F.Dot(a, b));
  }

  private static IExpr inverse(IAST a, String name, EvalEngine engine) {
    IExpr inverse = engine.evaluateNIL(F.unaryAST1(S.Inverse, a));
    if (!inverse.isList()) {
      throw FlatModel.unsupported("the matrix of " + name + " has no inverse");
    }
    return inverse;
  }

  private static SingularValueDecomposition decomposition(IAST a, EvalEngine engine) {
    double[][] values = new double[a.argSize()][];
    for (int i = 0; i < values.length; i++) {
      IAST row = (IAST) a.get(i + 1);
      values[i] = new double[row.argSize()];
      for (int k = 0; k < values[i].length; k++) {
        values[i][k] = engine.evalDouble(row.get(k + 1));
      }
    }
    return new SingularValueDecomposition(new Array2DRowRealMatrix(values, false));
  }

  private static int rank(double[] sigma, double limit) {
    int rank = 0;
    while (rank < sigma.length && sigma[rank] > limit) {
      rank++;
    }
    return rank;
  }

  /** The shortest solution, for which the singular values below the limit count as zero. */
  private static List<IExpr> leastSquares(SingularValueDecomposition svd, double limit, IExpr b,
      EvalEngine engine) {
    double[] sigma = svd.getSingularValues();
    int rank = rank(sigma, limit * sigma[0]);
    RealMatrix v = svd.getV();
    RealMatrix ut = svd.getUT();
    double[][] inverse = new double[v.getRowDimension()][ut.getColumnDimension()];
    for (int i = 0; i < inverse.length; i++) {
      for (int k = 0; k < inverse[i].length; k++) {
        for (int j = 0; j < rank; j++) {
          inverse[i][k] += v.getEntry(i, j) * ut.getEntry(j, k) / sigma[j];
        }
      }
    }
    return List.of(times(list(inverse), b, engine), F.ZZ(rank));
  }

  private static IAST list(double[][] values) {
    return F.mapRange(0, values.length,
        i -> F.mapRange(0, values[i].length, k -> F.num(values[i][k])));
  }

  /** The singular values, and the matrices <code>U</code> and <code>V^T</code>. */
  private static List<IExpr> singularValues(IAST a, EvalEngine engine) {
    IExpr result = engine.evaluate(F.unaryAST1(S.SingularValueDecomposition, F.N(a)));
    if (!result.isList3()) {
      throw FlatModel.unsupported("no singular values of " + a);
    }
    IAST sigma = (IAST) result.second();
    int count = Math.min(sigma.argSize(), sigma.arg1().argSize());
    return List.of(F.mapRange(1, count + 1, i -> sigma.getPart(i, i)), result.first(),
        engine.evaluate(F.Transpose(((IAST) result).arg3())));
  }

  /**
   * The real and imaginary parts of the eigenvalues, and the matrix of the eigenvectors. Two columns
   * are the real and the imaginary part of the vectors of a pair of complex eigenvalues.
   */
  private static List<IExpr> eigenvalues(IAST a, String name, EvalEngine engine) {
    IExpr system = engine.evaluate(F.unaryAST1(S.Eigensystem, F.N(a)));
    if (!system.isList2() || !system.first().isList() || !system.second().isList()) {
      throw FlatModel.unsupported("no eigenvalues in " + name);
    }
    IAST eigenvalues = (IAST) system.first();
    IASTAppendable parts = F.ListAlloc();
    List<IExpr> columns = new ArrayList<>();
    for (int i = 1; i < eigenvalues.size(); i++) {
      IExpr value = eigenvalues.get(i);
      IExpr vector = engine.evaluate(F.Normalize(((IAST) system.second()).get(i)));
      double imaginary = engine.evalDouble(F.Im(value));
      if (imaginary < 0.0) {
        // it belongs to the one with a positive imaginary part
        continue;
      }
      IExpr real = engine.evaluate(F.Re(value));
      parts.append(F.List(real, F.num(imaginary)));
      columns.add(engine.evaluate(F.Re(vector)));
      if (imaginary > 0.0) {
        parts.append(F.List(real, F.num(-imaginary)));
        columns.add(engine.evaluate(F.Im(vector)));
      }
    }
    return List.of(parts, engine.evaluate(F.Transpose(F.ListAlloc(columns))));
  }
}
