package org.matheclipse.compile.runtime;

/** Which items a <code>Part</code>, <code>Take</code> or <code>Drop</code> picks in one dimension. */
public final class PartSpec {

  private enum Kind {
    INDEX, ALL, SPAN, LIST, TAKE, DROP, DROP_RANGE
  }

  public static final PartSpec ALL = new PartSpec(Kind.ALL, 0, 0, 1, false, null);

  private final Kind kind;
  private final long from;
  private final long to;
  private final long step;
  /** The span ends with the last item. */
  private final boolean open;
  private final long[] list;

  private PartSpec(Kind kind, long from, long to, long step, boolean open, long[] list) {
    this.kind = kind;
    this.from = from;
    this.to = to;
    this.step = step;
    this.open = open;
    this.list = list;
  }

  /** One item; the dimension is dropped. */
  public static PartSpec index(long i) {
    return new PartSpec(Kind.INDEX, i, i, 1, false, null);
  }

  /** <code>from ;; to ;; step</code> */
  public static PartSpec span(long from, long to, long step) {
    return new PartSpec(Kind.SPAN, from, to, step, false, null);
  }

  /** <code>from ;; All ;; step</code> */
  public static PartSpec spanToEnd(long from, long step) {
    return new PartSpec(Kind.SPAN, from, 0, step, true, null);
  }

  /** The items with the given indices. */
  public static PartSpec list(IntegerTensor indices) {
    return new PartSpec(Kind.LIST, 0, 0, 1, false, indices.data);
  }

  /** The first <code>n</code> items, or the last <code>-n</code>. */
  public static PartSpec take(long n) {
    return new PartSpec(Kind.TAKE, n, 0, 1, false, null);
  }

  /** All but the first <code>n</code> items, or all but the last <code>-n</code>. */
  public static PartSpec drop(long n) {
    return new PartSpec(Kind.DROP, n, 0, 1, false, null);
  }

  /** All items but the ones of <code>from ;; to ;; step</code>. */
  public static PartSpec drop(long from, long to, long step) {
    return new PartSpec(Kind.DROP_RANGE, from, to, step, false, null);
  }

  /** Whether the dimension is dropped. */
  boolean isIndex() {
    return kind == Kind.INDEX;
  }

  /**
   * The zero-based positions of the items.
   *
   * @throws IndexOutOfBoundsException if there is no such item
   */
  int[] positions(int length) {
    switch (kind) {
      case INDEX:
        return new int[] {Tensor.position(from, length)};
      case ALL:
        return range(0, 1, length);
      case SPAN:
        return span(length);
      case LIST: {
        int[] result = new int[list.length];
        for (int i = 0; i < result.length; i++) {
          result[i] = Tensor.position(list[i], length);
        }
        return result;
      }
      case TAKE: {
        int n = count(length);
        return range(from >= 0 ? 0 : length - n, 1, n);
      }
      case DROP: {
        int n = count(length);
        return range(from >= 0 ? n : 0, 1, length - n);
      }
      default: {
        boolean[] dropped = new boolean[length];
        int count = length;
        for (int position : span(length)) {
          dropped[position] = true;
          count--;
        }
        int[] result = new int[count];
        int k = 0;
        for (int i = 0; i < length; i++) {
          if (!dropped[i]) {
            result[k++] = i;
          }
        }
        return result;
      }
    }
  }

  private int count(int length) {
    if (Math.abs(from) > length) {
      throw new IndexOutOfBoundsException(
          "Cannot take or drop " + from + " items of a list of length " + length);
    }
    return (int) Math.abs(from);
  }

  private int[] span(int length) {
    if (step == 0) {
      throw new IndexOutOfBoundsException("A span needs a nonzero step");
    }
    long first = from < 0 ? length + from + 1 : from;
    long last = open ? (step > 0 ? length : 1) : to < 0 ? length + to + 1 : to;
    // a span may be empty: 1 ;; 0, and length + 1 ;; length
    long count = Math.max(Math.floorDiv(last - first, step) + 1, 0);
    if (count == 0) {
      if (first < 1 || first > length + 1L || last < 0 || last > length) {
        throw noSuchSpan(length);
      }
      return new int[0];
    }
    long end = first + (count - 1) * step;
    if (first < 1 || first > length || last < 1 || last > length || end < 1 || end > length) {
      throw noSuchSpan(length);
    }
    return range((int) first - 1, (int) step, (int) count);
  }

  private IndexOutOfBoundsException noSuchSpan(int length) {
    return new IndexOutOfBoundsException("Items " + from + " through " + (open ? "All" : to)
        + " do not exist in a list of length " + length);
  }

  private static int[] range(int start, int step, int count) {
    int[] result = new int[count];
    for (int i = 0; i < count; i++) {
      result[i] = start + i * step;
    }
    return result;
  }
}
