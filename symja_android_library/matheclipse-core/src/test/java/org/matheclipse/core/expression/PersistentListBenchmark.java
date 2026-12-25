package org.matheclipse.core.expression;

import java.util.Arrays;
import java.util.Locale;
import java.util.Random;
import java.util.function.IntBinaryOperator;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * Measures at which size an {@link ASTRRBTree} becomes cheaper than an array backed {@link AST} on
 * the machine it runs on, which is what
 * {@link org.matheclipse.core.basic.Config#MIN_LIMIT_PERSISTENT_LIST} should be set to. This is a
 * program with a <code>main</code> method, not a test; it takes about half a minute.
 *
 * <p>
 * A copy of an array costs time in proportion to its size, a copy of a tree doesn't; every other
 * operation is cheaper on the array. The last column combines both: it is the number of elements
 * which may be read for each copy before the array is the better choice at this size.
 */
public class PersistentListBenchmark {

  private static final int[] SIZES =
      {16, 32, 64, 128, 256, 512, 1024, 2048, 4096, 8192, 16384, 65536};

  private static final int WARM_UP = 12;

  private static final int ROUNDS = 15;

  private static final long ROUND_NANOS = 2_000_000L;

  /** Keeps the JIT compiler from removing the measured code. */
  public static volatile int sink;

  public static void main(String[] args) {
    // copyAppendable() of an array must stay an array at every size; set before Config is loaded
    System.setProperty("symja.minPersistentList", Integer.toString(Integer.MAX_VALUE));
    Locale.setDefault(Locale.ROOT);
    F.initSymja();
    System.out.println(System.getProperty("os.arch") + ", " + System.getProperty("os.name")
        + ", Java " + System.getProperty("java.version") + " " + System.getProperty("java.vm.name")
        + ", " + Runtime.getRuntime().availableProcessors() + " processors");
    System.out.println("nanoseconds per operation, array / tree");
    System.out.printf("%7s %17s %17s %17s %17s %17s %19s %10s%n", "size", "get", "append", "set",
        "forEach/element", "copy+append", "equals seq/parallel", "reads/copy");
    // two passes over the sizes: the first one compiles every path for both classes
    measure(false);
    measure(true);
  }

  private static void measure(boolean print) {
    for (int size : SIZES) {
      IExpr[] elements = new IExpr[size - 1];
      IExpr[] others = new IExpr[size - 1];
      int[] order = new int[size - 1];
      for (int i = 0; i < elements.length; i++) {
        elements[i] = F.ZZ(1000 + i);
        others[i] = F.ZZ(1000 + i);
        order[i] = i + 1;
      }
      Random random = new Random(42);
      for (int i = order.length - 1; i > 0; i--) {
        int j = random.nextInt(i + 1);
        int temp = order[i];
        order[i] = order[j];
        order[j] = temp;
      }
      AST array = new AST(S.List, elements);
      AST other = new AST(S.List, others);
      ASTRRBTree tree = new ASTRRBTree(array);

      double[] get = pair((v, n) -> get(v == 0 ? array : tree, order, n));
      double[] append = pair((v, n) -> append(v == 0, elements, n));
      double[] set = pair((v, n) -> set(v == 0 ? array : tree, order, elements, n));
      double[] forEach = pair((v, n) -> forEach(v == 0 ? array : tree, n));
      double[] copy = pair((v, n) -> copy(v == 0 ? array : tree, n));
      double[] equals = pair((v, n) -> equal(v == 0, array, other, n));
      if (print) {
        double reads = (copy[0] - copy[1]) / (get[1] - get[0]);
        System.out.printf("%7d %8.2f/%8.2f %8.2f/%8.2f %8.2f/%8.2f %8.2f/%8.2f %8.1f/%8.1f"
            + " %9.0f/%9.0f %10s%n", size, get[0], get[1], append[0], append[1], set[0], set[1],
            forEach[0], forEach[1], copy[0], copy[1], equals[0], equals[1],
            reads <= 0 ? "-" : String.format("%.0f", reads));
      }
    }
  }

  /** The medians for variant 0 and 1, whose rounds alternate. */
  private static double[] pair(IntBinaryOperator operation) {
    int[] n = {64, 64};
    double[][] times = new double[2][ROUNDS];
    for (int round = -WARM_UP; round < ROUNDS; round++) {
      for (int v = 0; v < 2; v++) {
        long start = System.nanoTime();
        int done = operation.applyAsInt(v, n[v]);
        long nanos = System.nanoTime() - start;
        if (round >= 0) {
          times[v][round] = (double) nanos / done;
        } else {
          n[v] = (int) Math.max(1, Math.min(1 << 24, (double) ROUND_NANOS / nanos * n[v]));
        }
      }
    }
    Arrays.sort(times[0]);
    Arrays.sort(times[1]);
    return new double[] {times[0][ROUNDS / 2], times[1][ROUNDS / 2]};
  }

  private static int get(IAST list, int[] order, int n) {
    int result = 0;
    for (int i = 0, j = 0; i < n; i++) {
      result += list.get(order[j]) == S.Null ? 1 : 0;
      if (++j == order.length) {
        j = 0;
      }
    }
    sink = result;
    return n;
  }

  private static int append(boolean array, IExpr[] elements, int n) {
    int done = 0;
    while (done < n) {
      IASTAppendable list =
          array ? AST.newInstance(7, S.List) : ASTRRBTree.newInstance(7, S.List);
      for (IExpr element : elements) {
        list.append(element);
      }
      done += elements.length;
      sink = list.size();
    }
    return done;
  }

  private static int set(IASTAppendable list, int[] order, IExpr[] elements, int n) {
    for (int i = 0, j = 0; i < n; i++) {
      int position = order[j];
      list.set(position, elements[position - 1]);
      if (++j == order.length) {
        j = 0;
      }
    }
    return n;
  }

  private static int forEach(IAST list, int n) {
    int[] count = new int[1];
    int done = 0;
    while (done < n) {
      list.forEach(1, list.size(), x -> count[0] += x == S.Null ? 1 : 0);
      done += list.argSize();
    }
    sink = count[0];
    return done;
  }

  private static int copy(IAST list, int n) {
    for (int i = 0; i < n; i++) {
      IASTAppendable copy = list.copyAppendable(1);
      copy.append(F.C1);
      sink = copy.size();
    }
    return n;
  }

  private static int equal(boolean sequential, IAST list, IAST other, int n) {
    int size = list.size();
    int result = 0;
    for (int i = 0; i < n; i++) {
      boolean equal = sequential //
          ? java.util.stream.IntStream.range(1, size)
              .allMatch(j -> list.getRule(j).equals(other.getRule(j)))
          : java.util.stream.IntStream.range(1, size).parallel()
              .allMatch(j -> list.getRule(j).equals(other.getRule(j)));
      result += equal ? 1 : 0;
    }
    sink = result;
    return n;
  }
}
