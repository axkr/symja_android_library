package org.matheclipse.core.reflection.system;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.LinearAlgebraUtil;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.SparseArrayExpr;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.external.fastutil.ints.IntArrayList;

public class Ratios extends AbstractFunctionEvaluator {

  @Override
  public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
    if (ast.arg1().isSparseArray()) {
      return SparseArrayExpr.evalNormal(ast, false, engine);
    }
    IExpr arg1 = ast.arg1();

    if (!arg1.isList()) {
      return F.NIL;
    }
    IAST list = (IAST) arg1;

    if (ast.isAST1()) {
      // Standard usage Ratios[list] (Default order 1)
      return calculateRepeatedRatios(list, 1);
    }
    IExpr arg2 = ast.arg2();
    if (ast.isAST3()) {
      // Ratios(list, n, s): the ratios of elements s apart
      return steppedOperation(ast, ast.arg2(), ast.arg3(), list,
          (later, earlier) -> F.Divide(later, earlier), engine);
    }

    if (arg2.isList()) {
      // Tensor usage Ratios(array, {n1, n2, ...})
      // Example: Ratios(matrix, {0, 1}) -> Identity on rows, Ratios on columns.
      IntArrayList dimensions = LinearAlgebraUtil.dimensions(list);
      if (dimensions.size() < arg2.argSize()) {
        // Requested ratios `1` exceeds the array depth `2`, of the input.
        return Errors.printMessage(S.Ratios, "depthratios", F.List(arg2, F.ZZ(dimensions.size())),
            engine);
      }
      return evaluateTensorRatios(list, (IAST) arg2, engine);
    }


    int n = arg2.toMachineInt();
    if (n != Integer.MIN_VALUE) {
      // Repeated usage Ratios(list, n)
      return calculateRepeatedRatios(list, n);
    }
    // Single or list of non-negative machine-sized integers expected at position `1` of `2`.
    return Errors.printMessage(S.Ratios, "ilmsn", F.List(F.C2, ast), engine);
  }

  /**
   * Applies Ratios recursively along dimensions specified in dimList. dimList = {orderDim1,
   * orderDim2, ...}
   */
  private static IAST evaluateTensorRatios(IAST currentExpr, IAST dimOrders, EvalEngine engine) {
    // Iterate through the orders for each dimension
    // i=1 corresponds to Dimension 1, i=2 to Dimension 2, etc.
    int maxDim = dimOrders.argSize();

    for (int i = 1; i <= maxDim; i++) {
      int order = dimOrders.get(i).toMachineInt();

      if (!F.isPresent(order)) {
        return F.NIL;
      }

      if (order == 0) {
        // If order is 0, we do nothing for this dimension (Identity)
        continue;
      }

      if (!currentExpr.isAST()) {
        return F.NIL;
      }

      if (i == 1) {
        // Dimension 1: Direct application
        currentExpr = calculateRepeatedRatios(currentExpr, order);
      } else {
        // Dimension > 1: Map the operation to the deeper level

        // We need to construct a Map command:
        // Map(Function(x, Ratios(x, order)), currentExpr, {levelSpec})
        // where levelSpec is {i-1} to target exactly the nested lists at that depth.
        IExpr functionToMap = order == 1 ? //
            S.Ratios : //
            F.Function(F.binaryAST2(S.Ratios, F.Slot1, F.ZZ(order)));
        // Map at level {i-1}
        IExpr temp = engine.evaluate(F.Map(functionToMap, currentExpr, F.List(F.ZZ(i - 1))));
        if (!temp.isAST()) {
          return F.NIL;
        }
        currentExpr = (IAST) temp;
      }
    }

    return currentExpr;
  }

  /**
   * Helper: Calculates the n-th repeated ratios on a simple list (1D).
   */
  private static IAST calculateRepeatedRatios(IAST list, int n) {
    if (n == 0) {
      return list;
    }
    if (n < 0) {
      return F.NIL;
    }

    IAST currentExpr = list;
    for (int k = 0; k < n; k++) {
      if (!currentExpr.isAST()) {
        return F.NIL;
      }
      IAST currentList = currentExpr;
      int size = currentList.argSize();

      if (size < 2) {
        return F.CEmptyList;
      }

      IASTAppendable nextList = F.ListAlloc(size - 1);
      for (int i = 1; i < size; i++) {
        IExpr numerator = currentList.get(i + 1);
        IExpr denominator = currentList.get(i);
        if (denominator.isZero()) {
          // Infinite expression `1` encountered.
          return Errors.printMessage(S.Power, "infy", F.list(F.List(F.Divide(F.C1, F.C0))),
              EvalEngine.get());
        }
        nextList.append(numerator.times(denominator.inverse()));
      }
      currentExpr = nextList;
    }
    return currentExpr;
  }

  /**
   * <code>Differences(list, n, s)</code> or <code>Ratios(list, n, s)</code>: <code>n</code> times
   * the operation on the elements <code>s</code> apart. <code>n</code> and <code>s</code> may be
   * lists, one entry for each level.
   *
   * @param ast the call as given, for the messages
   * @param orderSpec the order, or the list of orders for the levels
   * @param stepSpec the step, or the list of steps for the levels
   * @param list the array
   * @param operation the operation of the later and the earlier element
   * @return {@link F#NIL} if the orders or steps are invalid or the array isn't deep enough
   */
  public static @AllowNIL IExpr steppedOperation(IAST ast, IExpr orderSpec, IExpr stepSpec,
      IAST list, java.util.function.BinaryOperator<IExpr> operation, EvalEngine engine) {
    int[] orders = levelIntegers(orderSpec, 0);
    if (orders == null) {
      // Single or list of non-negative machine-sized integers expected at position `1` of `2`.
      return Errors.printPositionMessage(ast.topHead(), "ilsmn", ast, 2, engine);
    }
    int[] steps = levelIntegers(stepSpec, Integer.MIN_VALUE);
    if (steps == null) {
      // Single or list of machine-sized integers expected at position `1` of `2`.
      return Errors.printPositionMessage(ast.topHead(), "ilsmp2", ast, 3, engine);
    }
    int depth = Math.max(orders.length, steps.length);
    int arrayDepth = LinearAlgebraUtil.dimensions(list).size();
    if (depth > arrayDepth) {
      // Requested differences `1` exceeds the array depth, `2`, of the input.
      return Errors.printMessage(ast.topHead(),
          ast.topHead() == S.Ratios ? "depthratios" : "depthdiff",
          F.List(orders.length >= steps.length ? orderSpec : stepSpec, F.ZZ(arrayDepth)), engine);
    }
    IExpr result = steppedAtLevel(list, orders, steps, 0, depth, operation, engine);
    return result == null ? F.NIL : result;
  }

  /**
   * The integers of a single integer or a list of integers not less than <code>min</code>, or
   * <code>null</code>.
   */
  private static int[] levelIntegers(IExpr spec, int min) {
    IAST list = spec.isList() ? (IAST) spec : F.list(spec);
    int[] result = new int[list.argSize()];
    for (int i = 1; i <= list.argSize(); i++) {
      int value = list.get(i).toMachineInt();
      if (value == Integer.MIN_VALUE || value < min) {
        return null;
      }
      result[i - 1] = value;
    }
    return result;
  }

  private static IExpr steppedAtLevel(IExpr expr, int[] orders, int[] steps, int level, int depth,
      java.util.function.BinaryOperator<IExpr> operation, EvalEngine engine) {
    if (level == depth) {
      return expr;
    }
    if (!expr.isList()) {
      return null;
    }
    // a single order or step is the one of every level
    int order = orders.length == 1 ? orders[0] : level < orders.length ? orders[level] : 0;
    int step = steps.length == 1 ? steps[0] : level < steps.length ? steps[level] : 1;
    IAST current = (IAST) expr;
    for (int k = 0; k < order; k++) {
      engine.checkTimeLimit();
      int n = current.argSize();
      IASTAppendable next = F.ListAlloc(n);
      for (int j = Math.max(1, 1 - step); j <= Math.min(n, n - step); j++) {
        next.append(engine.evaluate(operation.apply(current.get(j + step), current.get(j))));
      }
      if (next.equals(current)) {
        // a fixed point, like the empty list or the zeros of step 0: further passes change nothing
        break;
      }
      current = next;
    }
    if (level + 1 == depth) {
      return current;
    }
    IASTAppendable result = F.ListAlloc(current.argSize());
    for (int i = 1; i <= current.argSize(); i++) {
      IExpr element =
          steppedAtLevel(current.get(i), orders, steps, level + 1, depth, operation, engine);
      if (element == null) {
        return null;
      }
      result.append(element);
    }
    return result;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_3;
  }
}
