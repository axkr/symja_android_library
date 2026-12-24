package org.matheclipse.core.reflection.system;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.builtin.SlotSymmetryProjection;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.LinearAlgebraUtil;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ITensorAccess;
import org.matheclipse.external.fastutil.ints.IntList;

public class Symmetrize extends AbstractFunctionEvaluator {

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    if (ast.isAST1() || ast.isAST2()) {
      IExpr tensor = ast.arg1();
      IExpr sym = ast.isAST2() ? ast.arg2() : S.Symmetric;

      if (sym.isList() || sym.isAST(S.Hermitian) || sym.isAST(S.Antihermitian)
          || sym.isAST(S.ZeroSymmetric) || (sym.isAST1() && sym.first() == S.All)) {
        return project(tensor.normal(false), sym, engine);
      }

      try {
        // Find the rank (depth) of the tensor
        final IntList dims = LinearAlgebraUtil.dimensions(tensor, S.List, Integer.MAX_VALUE, true);
        if (dims == null) {
          if (tensor.isList() || tensor.isSparseArray()) {
            return F.NIL;
          }
          // TODO add generic TensorTranspose formula
          return F.NIL;
        }

        IExpr dimensionsExpr = engine.evaluate(F.Dimensions(tensor));
        if (dimensionsExpr.isList()) {
          IAST dimensions = (IAST) dimensionsExpr;
          int rank = dimensions.argSize();

          // Scalars and vectors are totally symmetric by default
          if (rank <= 1 && ast.isAST1()) {
            return tensor;
          }
          if (rank == 0) {
            return tensor;
          }

          IAST indicesList = null;
          boolean isAnti = false;

          // Parse the symmetry specification
          if (sym == S.Symmetric) {
            indicesList = (IAST) engine.evaluate(F.Range(F.C1, F.ZZ(rank)));
          } else if (sym == S.Antisymmetric) {
            indicesList = (IAST) engine.evaluate(F.Range(F.C1, F.ZZ(rank)));
            isAnti = true;
          } else if (sym.isAST(S.Symmetric, 2) && ((IAST) sym).arg1().isList()) {
            indicesList = (IAST) ((IAST) sym).arg1();
          } else if (sym.isAST(S.Antisymmetric, 2) && ((IAST) sym).arg1().isList()) {
            indicesList = (IAST) ((IAST) sym).arg1();
            isAnti = true;
          } else {
            return F.NIL;
          }

          int numIndices = indicesList.argSize();
          if (numIndices <= 1) {
            return tensor; // Nothing to permute
          }

          // Generate permutations of the target subset of indices
          IExpr permutationsExpr = engine.evaluate(F.Permutations(indicesList));
          if (permutationsExpr.isList()) {
            IAST permutations = (IAST) permutationsExpr;
            int numPerms = permutations.argSize();

            // Accumulate the sum of transposed tensors
            IASTAppendable sum = F.PlusAlloc(numPerms);

            for (int i = 1; i <= numPerms; i++) {
              IAST perm = (IAST) permutations.get(i);

              // Build the full transposition list {1, 2, ... rank}
              IASTAppendable fullPerm = F.ListAlloc(rank);
              for (int j = 1; j <= rank; j++) {
                fullPerm.append(F.ZZ(j));
              }

              // Replace the targeted indices with the active permutation mapping
              for (int j = 1; j <= numIndices; j++) {
                int originalIndex = indicesList.get(j).toMachineInt();
                if (originalIndex < 1 || originalIndex > rank) {
                  return F.NIL;
                }
                fullPerm.set(originalIndex, perm.get(j));
              }

              // Transpose(tensor, fullPerm) shifts the dimensions to match the given permutation
              IExpr transposed = F.Transpose(tensor, fullPerm);

              if (isAnti) {
                // For Antisymmetric, multiply by the Signature of the permutation
                IExpr sign = engine.evaluate(F.Signature(fullPerm));
                transposed = F.Times(sign, transposed);
              }

              sum.append(transposed);
            }

            // S(T) = Sum(Transpose(T, p)) / numIndices!
            IExpr factorial = engine.evaluate(F.Factorial(F.ZZ(numIndices)));

            // F.Divide inherently threads across the sum of nested lists
            return engine.evaluate(F.Simplify(F.Divide(sum, factorial)));
          }
        }
      } catch (IllegalArgumentException iae) {
        // Nonrectangular tensor encountered
        return Errors.printMessage(S.Symmetric, "rect", F.List(ast), engine);
      }
    }
    return F.NIL;

  }

  /** The projection of a dense array on the arrays with a symmetry which can be a list. */
  private static @AllowNIL IExpr project(IExpr tensor, IExpr sym, EvalEngine engine) {
    if (!tensor.isList()) {
      return F.NIL;
    }
    IntList dims = LinearAlgebraUtil.dimensions((IAST) tensor);
    if (dims.isEmpty()) {
      return F.NIL;
    }
    SlotSymmetryProjection projection = SlotSymmetryProjection.of(dims.toIntArray(), sym);
    if (projection == null || !projection.putArray(tensor)) {
      return F.NIL;
    }
    IExpr result = projection.dense(engine);
    if (result instanceof ITensorAccess && ((ITensorAccess) result).isZeroTensor()
        && !((ITensorAccess) tensor).isZeroTensor()) {
      // Symmetry specification `1` is only compatible with the zero tensor.
      Errors.printMessage(S.Symmetrize, "symm0", F.List(sym), engine);
    }
    return result;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    // Allows 1 or 2 arguments
    return ARGS_1_2;
  }
}
