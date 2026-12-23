package org.matheclipse.core.builtin;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * The projection of a dense array on the arrays with a given slot symmetry.
 *
 * <p>
 * A symmetry is given by generators. A generator permutes the slots of the array and multiplies the
 * element with a sign; for <code>Hermitian</code> and <code>Antihermitian</code> it conjugates the
 * element too. The positions which the generators map to each other form an orbit. All elements of
 * an orbit follow from the element at its first position, which is the mean value of the given
 * elements of the orbit.
 */
public final class SlotSymmetryProjection {
  private static final int MAX_SIZE = 1_000_000;

  /**
   * @param slot the 0-based slot of the image for every slot of the position
   * @param negate the element changes its sign
   * @param conjugate the element is conjugated
   */
  private record Generator(int[] slot, boolean negate, boolean conjugate) {
  }

  /** A position of an orbit and how its element follows from the first element of the orbit. */
  private record Image(int offset, boolean negate, boolean conjugate) {
  }

  /** The condition for an element which the symmetry maps to itself, like a diagonal element. */
  private enum SelfRelation {
    NONE, REAL, IMAGINARY, ZERO;

    SelfRelation and(boolean negated, boolean conjugated) {
      if (!negated && !conjugated) {
        return this;
      }
      SelfRelation other = !conjugated ? ZERO : negated ? IMAGINARY : REAL;
      return this == NONE || this == other ? other : ZERO;
    }
  }

  private final int[] dims;
  private final List<Generator> generators = new ArrayList<>();
  private boolean zeroSymmetric = false;

  /** The sum and the number of the values which are given for each position. */
  private final IASTAppendable[] given;

  private SlotSymmetryProjection(int[] dims, int size) {
    this.dims = dims;
    this.given = new IASTAppendable[size];
  }

  /**
   * @param dims the dimensions of the array
   * @param symmetry the symmetry specification, for example <code>Symmetric({1,2})</code>,
   *        <code>Hermitian(All)</code>, <code>{{Cycles({{1,2}}),-1}}</code> or a list of
   *        specifications; an empty list for an array without a symmetry
   * @return <code>null</code> if the symmetry isn't valid for the dimensions or the array is too
   *         large
   */
  public static SlotSymmetryProjection of(int[] dims, IExpr symmetry) {
    long size = 1;
    for (int d : dims) {
      size *= d;
      if (d <= 0 || size > MAX_SIZE) {
        return null;
      }
    }
    SlotSymmetryProjection result = new SlotSymmetryProjection(dims, (int) size);
    return result.addSymmetry(symmetry) ? result : null;
  }

  private boolean addSymmetry(IExpr symmetry) {
    if (symmetry.isList()) {
      IAST list = (IAST) symmetry;
      if (list.isList2() && list.arg1().isAST(S.Cycles, 2)) {
        return addCycles((IAST) list.arg1(), list.arg2());
      }
      for (IExpr element : list) {
        if (!addSymmetry(element)) {
          return false;
        }
      }
      return true;
    }
    if (symmetry.isAST(S.ZeroSymmetric, 2)) {
      zeroSymmetric = true;
      return true;
    }
    IExpr head = symmetry.isSymbol() ? symmetry : symmetry.head();
    boolean negate = head == S.Antisymmetric || head == S.Antihermitian;
    boolean conjugate = head == S.Hermitian || head == S.Antihermitian;
    if (!negate && !conjugate && head != S.Symmetric) {
      return false;
    }
    int[] slots;
    if (symmetry.isSymbol() || (symmetry.isAST1() && symmetry.first() == S.All)) {
      slots = new int[dims.length];
      Arrays.setAll(slots, i -> i);
    } else if (symmetry.isAST1() && symmetry.first().isList()) {
      slots = slots((IAST) symmetry.first());
    } else {
      return false;
    }
    if (slots == null) {
      return false;
    }
    for (int i = 1; i < slots.length; i++) {
      int[] slot = new int[dims.length];
      Arrays.setAll(slot, k -> k);
      slot[slots[i - 1]] = slots[i];
      slot[slots[i]] = slots[i - 1];
      if (!addGenerator(new Generator(slot, negate, conjugate))) {
        return false;
      }
    }
    return true;
  }

  private boolean addCycles(IAST cycles, IExpr phase) {
    if (!(phase.isOne() || phase.isMinusOne()) || !cycles.arg1().isList()) {
      return false;
    }
    int[] slot = new int[dims.length];
    Arrays.setAll(slot, k -> k);
    for (IExpr cycle : (IAST) cycles.arg1()) {
      int[] slots = cycle.isList() ? slots((IAST) cycle) : null;
      if (slots == null) {
        return false;
      }
      for (int i = 0; i < slots.length; i++) {
        slot[slots[i]] = slots[(i + 1) % slots.length];
      }
    }
    return addGenerator(new Generator(slot, phase.isMinusOne(), false));
  }

  private boolean addGenerator(Generator generator) {
    for (int k = 0; k < dims.length; k++) {
      if (dims[k] != dims[generator.slot[k]]) {
        // only slots of the same dimension can be exchanged
        return false;
      }
    }
    return generators.add(generator);
  }

  /** The 0-based different slots of a list of slot numbers or <code>null</code>. */
  private int[] slots(IAST list) {
    int[] slots = new int[list.argSize()];
    boolean[] used = new boolean[dims.length];
    for (int i = 0; i < slots.length; i++) {
      int slot = list.get(i + 1).toIntDefault() - 1;
      if (slot < 0 || slot >= dims.length || used[slot]) {
        return null;
      }
      used[slot] = true;
      slots[i] = slot;
    }
    Arrays.sort(slots);
    return slots;
  }

  /** The number of positions of the array. */
  public int size() {
    return given.length;
  }

  /** The 1-based position with the 0-based number <code>offset</code> in the flattened array. */
  public IAST position(int offset) {
    int[] index = index(offset);
    IASTAppendable position = F.ListAlloc(index.length);
    for (int i : index) {
      position.append(F.ZZ(i + 1));
    }
    return position;
  }

  private int[] index(int offset) {
    int[] index = new int[dims.length];
    for (int k = dims.length - 1; k >= 0; k--) {
      index[k] = offset % dims[k];
      offset /= dims[k];
    }
    return index;
  }

  private int offset(int[] index) {
    int offset = 0;
    for (int k = 0; k < dims.length; k++) {
      offset = offset * dims[k] + index[k];
    }
    return offset;
  }

  /** Give a value for the position with the 0-based number <code>offset</code>. */
  public void put(int offset, IExpr value) {
    if (given[offset] == null) {
      given[offset] = F.PlusAlloc(2);
    }
    given[offset].append(value);
  }

  /**
   * Give a value for the 1-based <code>position</code>.
   *
   * @return <code>false</code> if the position lies outside of the array
   */
  public boolean put(IExpr position, IExpr value) {
    if (position.isVector() != dims.length) {
      return false;
    }
    int[] index = new int[dims.length];
    for (int k = 0; k < dims.length; k++) {
      index[k] = position.getAt(k + 1).toIntDefault() - 1;
      if (index[k] < 0 || index[k] >= dims[k]) {
        return false;
      }
    }
    put(offset(index), value);
    return true;
  }

  /** Whether the symmetry maps the element at a 1-based position of the array to its negative. */
  public boolean isZeroPosition(IExpr position) {
    int[] index = new int[dims.length];
    for (int k = 0; k < dims.length; k++) {
      index[k] = position.getAt(k + 1).toIntDefault() - 1;
    }
    return zeroSymmetric
        || collectOrbit(offset(index), new ArrayList<>()) == SelfRelation.ZERO;
  }

  /**
   * Give the elements of a dense array, which may be smaller than the dimensions.
   *
   * @return <code>false</code> if an element lies outside of the array
   */
  public boolean putArray(IExpr array) {
    return putArray(array, new int[dims.length], 0);
  }

  private boolean putArray(IExpr array, int[] index, int level) {
    if (level == dims.length) {
      put(offset(index), array);
      return true;
    }
    if (!array.isList() || array.argSize() > dims[level]) {
      return false;
    }
    IAST list = (IAST) array;
    for (int i = 1; i < list.size(); i++) {
      index[level] = i - 1;
      if (!putArray(list.get(i), index, level + 1)) {
        return false;
      }
    }
    return true;
  }

  /** The dense array with the symmetry. */
  public IExpr dense(EvalEngine engine) {
    IExpr[] entries = new IExpr[given.length];
    if (zeroSymmetric) {
      Arrays.fill(entries, F.C0);
    }
    for (int i = 0; i < entries.length; i++) {
      if (entries[i] == null) {
        engine.checkTimeLimit();
        fillOrbit(i, entries, engine);
      }
    }
    return nested(entries, 0, 0, entries.length);
  }

  private void fillOrbit(int first, IExpr[] entries, EvalEngine engine) {
    List<Image> orbit = new ArrayList<>();
    SelfRelation self = collectOrbit(first, orbit);
    IExpr value = F.C0;
    if (self != SelfRelation.ZERO) {
      IASTAppendable sum = F.PlusAlloc(orbit.size());
      int count = 0;
      for (Image image : orbit) {
        IASTAppendable values = given[image.offset];
        if (values != null) {
          // the relation between two elements of an orbit is its own inverse
          sum.append(related(values.oneIdentity0(), image));
          count += values.argSize();
        }
      }
      if (count == 1) {
        value = engine.evaluate(sum.oneIdentity0());
      } else if (count > 1) {
        value = engine.evaluate(F.Simplify(F.Times(F.QQ(1, count), sum)));
      }
      if (self != SelfRelation.NONE) {
        // the part which is equal to its own (negative) conjugate
        IExpr conjugate = F.Conjugate(value);
        IExpr part = engine.evaluate(F.Times(F.C1D2,
            F.Plus(value, self == SelfRelation.REAL ? conjugate : F.Negate(conjugate))));
        value = part.isZero() || part.equals(value) ? part : engine.evaluate(F.Simplify(part));
      }
    }
    for (Image image : orbit) {
      IExpr entry = related(value, image);
      entries[image.offset] = entry == value ? value : engine.evaluate(entry);
    }
  }

  private static IExpr related(IExpr value, Image image) {
    IExpr result = image.conjugate ? F.Conjugate(value) : value;
    return image.negate ? F.Negate(result) : result;
  }

  /**
   * Collect the orbit of the position <code>first</code>.
   *
   * @return the condition for the first element, if the generators map a position to itself
   */
  private SelfRelation collectOrbit(int first, List<Image> orbit) {
    SelfRelation self = SelfRelation.NONE;
    java.util.Map<Integer, Image> images = new java.util.HashMap<>();
    ArrayDeque<Image> open = new ArrayDeque<>();
    Image start = new Image(first, false, false);
    images.put(first, start);
    orbit.add(start);
    open.add(start);
    while (!open.isEmpty()) {
      Image image = open.remove();
      int[] index = index(image.offset);
      for (Generator generator : generators) {
        int[] mapped = new int[index.length];
        for (int k = 0; k < index.length; k++) {
          mapped[generator.slot[k]] = index[k];
        }
        Image next = new Image(offset(mapped), image.negate ^ generator.negate,
            image.conjugate ^ generator.conjugate);
        Image known = images.putIfAbsent(next.offset, next);
        if (known == null) {
          orbit.add(next);
          open.add(next);
        } else {
          self = self.and(known.negate != next.negate, known.conjugate != next.conjugate);
        }
      }
    }
    return self;
  }

  private IAST nested(IExpr[] entries, int level, int from, int to) {
    int step = (to - from) / dims[level];
    IASTAppendable list = F.ListAlloc(dims[level]);
    for (int i = from; i < to; i += step) {
      list.append(level == dims.length - 1 ? entries[i] : nested(entries, level + 1, i, i + step));
    }
    return list;
  }
}
