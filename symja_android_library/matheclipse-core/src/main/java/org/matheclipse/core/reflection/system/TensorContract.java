package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.LinearAlgebraUtil;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.ArraySymbolExpr;
import org.matheclipse.core.expression.data.MatrixSymbolExpr;
import org.matheclipse.core.expression.data.VectorSymbolExpr;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISparseArray;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.parser.trie.TrieNode;

public class TensorContract extends AbstractEvaluator {

  public TensorContract() {}

  @Override
  public IExpr evaluate(final IAST ast, final EvalEngine engine) {
    if (ast.argSize() != 2) {
      return F.NIL;
    }

    IExpr tensor = ast.arg1();
    IExpr slots = ast.arg2();

    // Handle MatrixSymbol
    if (tensor instanceof MatrixSymbolExpr) {
      if (isTraceContraction(slots)) {
        return F.Tr(tensor);
      }
    }

    // Handle ArraySymbol
    if (tensor instanceof ArraySymbolExpr) {
      return evaluateArraySymbol(ast, (ArraySymbolExpr) tensor, slots, engine);
    }

    // 3. Handle VectorSymbol (Vectors cannot be contracted)
    if (tensor instanceof VectorSymbolExpr) {
      return F.NIL;
    }

    // Handle explicit arrays (Calculation)
    if (tensor.isList() || tensor.isSparseArray()) {
      return contractArray(ast, tensor, slots, engine);
    }

    return F.NIL;
  }

  /**
   * logic for ArraySymbolExpr. Checks validity and simplifies to Tr if applicable.
   */
  private IExpr evaluateArraySymbol(final IAST ast, ArraySymbolExpr array, IExpr slots,
      EvalEngine engine) {
    // Dimensions are stored as an IAST: {d1, d2, ...}
    IAST dimensions = array.getDimensions();
    int rank = dimensions.argSize();

    // Parse slots to check validity
    List<int[]> contractions = parseSlots(slots);
    if (contractions == null) {
      return F.NIL; // Malformed slots
    }

    // Validate indices against rank and positivity
    for (int[] pair : contractions) {
      if (nonPositiveSlot(ast, pair, engine)) {
        return F.NIL;
      }
      int u = pair[0];
      int v = pair[1];

      if (u > rank || v > rank || u == v) {
        // Invalid index for this symbol -> likely return NIL or error
        // returning NIL leaves it unevaluated, which is standard for symbolic errors
        return F.NIL;
      }
    }

    // Special Simplification:
    // If it is a Rank 2 array and we are contracting {1, 2}, convert to Tr.
    if (rank == 2 && contractions.size() == 1) {
      int[] pair = contractions.get(0);
      if ((pair[0] == 1 && pair[1] == 2) || (pair[0] == 2 && pair[1] == 1)) {
        return F.Tr(array);
      }
    }

    // For higher ranks or other indices, no standard simplification exists
    // (unless we implement partial trace logic or TensorReduce).
    // We return NIL to keep it as TensorContract[ArraySymbol[...], ...]
    return F.NIL;
  }

  /**
   * Prints the <code>pcontr</code> message for the first slot of the contraction
   * <code>pair</code> which is not positive.
   *
   * @return <code>true</code> if a slot is not positive
   */
  private static boolean nonPositiveSlot(final IAST ast, int[] pair, EvalEngine engine) {
    for (int slot : pair) {
      if (slot <= 0) {
        Errors.printMessage(ast.topHead(), "pcontr", F.List(F.ZZ(slot)), engine);
        return true;
      }
    }
    return false;
  }

  /**
   * Contracts the pairs of slots of a nested list or a sparse array. The contracted slots must be
   * different from each other, and the two slots of a pair must have the same dimension.
   */
  @AllowNIL
  private static IExpr contractArray(final IAST ast, IExpr tensor, IExpr slots,
      EvalEngine engine) {
    List<int[]> contractions = parseSlots(slots);
    if (contractions == null) {
      return F.NIL;
    }
    int[] dimension = tensor.isSparseArray() ? ((ISparseArray) tensor).getDimension()
        : LinearAlgebraUtil.dimensions((IAST) tensor, S.List).toIntArray();
    int rank = dimension.length;
    boolean[] used = new boolean[rank + 1];
    for (int[] pair : contractions) {
      if (nonPositiveSlot(ast, pair, engine)) {
        return F.NIL;
      }
      if (pair[0] == pair[1]) {
        // Contraction `1` contains repeated levels.
        return Errors.printMessage(S.TensorContract, "lvrep", F.List(F.List(pair)), engine);
      }
      for (int slot : pair) {
        if (slot > rank) {
          // Cannot contract level `1` because rank is `2`.
          return Errors.printMessage(S.TensorContract, "lvrank", F.List(F.ZZ(slot), F.ZZ(rank)),
              engine);
        }
        if (used[slot]) {
          // Contractions `1` contain repeated levels.
          return Errors.printMessage(S.TensorContract, "lvreps", F.List(slots), engine);
        }
        used[slot] = true;
      }
      int dimension1 = dimension[pair[0] - 1];
      int dimension2 = dimension[pair[1] - 1];
      if (dimension1 != dimension2) {
        // Contraction levels `1` have different dimensions `2`.
        return Errors.printMessage(S.TensorContract, "ctdims",
            F.List(F.List(pair), F.List(dimension1, dimension2)), engine);
      }
    }
    if (contractions.isEmpty()) {
      return tensor;
    }
    if (tensor.isSparseArray()) {
      ISparseArray array = (ISparseArray) tensor;
      if (array.getDefaultValue().isZero()) {
        return contractSparse(array, contractions, used);
      }
      tensor = array.normal(false);
    }

    // move the pairs to the front; the k-th slot becomes the slot permutation[k]
    int[] permutation = new int[rank];
    int position = 1;
    for (int[] pair : contractions) {
      permutation[pair[0] - 1] = position++;
      permutation[pair[1] - 1] = position++;
    }
    for (int k = 0; k < rank; k++) {
      if (!used[k + 1]) {
        permutation[k] = position++;
      }
    }
    IExpr result = engine.evaluate(F.Transpose(tensor, F.List(permutation)));
    for (int i = 0; i < contractions.size(); i++) {
      if (!result.isList()) {
        return F.NIL;
      }
      result = engine.evaluate(F.ternaryAST3(S.Tr, result, S.Plus, F.C2));
    }
    return result;
  }

  /** Contracts a sparse array with the default value 0, using only the stored elements. */
  private static IExpr contractSparse(ISparseArray array, List<int[]> contractions,
      boolean[] used) {
    int[] dimension = array.getDimension();
    int restRank = dimension.length - 2 * contractions.size();
    int[] rest = new int[restRank];
    int[] restDimension = new int[restRank];
    for (int k = 0, j = 0; k < dimension.length; k++) {
      if (!used[k + 1]) {
        rest[j] = k;
        restDimension[j++] = dimension[k];
      }
    }
    Map<IAST, IASTAppendable> sums = new LinkedHashMap<>();
    for (TrieNode<int[], IExpr> entry : array.toData().nodeSet()) {
      int[] key = entry.getKey();
      if (contractions.stream().allMatch(pair -> key[pair[0] - 1] == key[pair[1] - 1])) {
        IAST index = F.mapRange(0, restRank, j -> F.ZZ(key[rest[j]]));
        sums.computeIfAbsent(index, k -> F.PlusAlloc(8)).append(entry.getValue());
      }
    }
    if (restRank == 0) {
      return sums.isEmpty() ? F.C0 : sums.values().iterator().next();
    }
    IASTAppendable rules = F.ListAlloc(sums.size());
    sums.forEach((index, sum) -> rules.append(F.Rule(index, sum)));
    return F.binaryAST2(S.SparseArray, rules, F.List(restDimension));
  }

  private static List<int[]> parseSlots(IExpr slots) {
    List<int[]> list = new ArrayList<>();
    if (!slots.isList())
      return null;

    IAST slotList = (IAST) slots;

    // Case A: {1, 2}
    if (slotList.argSize() == 2 && slotList.arg1().isInteger() && slotList.arg2().isInteger()) {
      list.add(new int[] {slotList.arg1().toIntDefault(), slotList.arg2().toIntDefault()});
      return list;
    }

    // Case B: {{1, 2}, {3, 4}}
    for (IExpr arg : slotList) {
      if (arg.isList()) {
        IAST pair = (IAST) arg;
        if (pair.argSize() == 2 && pair.arg1().isInteger() && pair.arg2().isInteger()) {
          list.add(new int[] {pair.arg1().toIntDefault(), pair.arg2().toIntDefault()});
        } else {
          return null;
        }
      } else {
        return null;
      }
    }
    return list;
  }

  private boolean isTraceContraction(IExpr slots) {
    if (!slots.isList())
      return false;
    IAST slotList = (IAST) slots;
    if (slotList.argSize() == 1 && slotList.arg1().isList()) {
      IAST inner = (IAST) slotList.arg1();
      return inner.argSize() == 2 && inner.arg1().isOne() && inner.arg2().toMachineInt() == 2;
    }
    if (slotList.argSize() == 2) {
      return slotList.arg1().isOne() && slotList.arg2().toMachineInt() == 2;
    }
    return false;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    newSymbol.setAttributes(Attribute.PROTECTED);
  }
}
