package org.matheclipse.core.eval;

import java.util.ArrayDeque;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.exception.ASTElementLimitExceeded;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;

/**
 * The memory limits of <code>MemoryConstrained(expr, bytes)</code>: the evaluation of
 * <code>expr</code> is stopped once the memory it holds would need more than <code>bytes</code>
 * bytes.
 *
 * <p>
 * The memory an evaluation holds is estimated with {@link #BYTES_PER_ELEMENT} bytes for each
 * element of a list:
 * <ul>
 * <li>a list which is about to be filled in, as the allocation checks of
 * {@link ASTElementLimitExceeded} see it - <code>Range</code>, <code>Table</code>,
 * <code>ConstantArray</code>, <code>Array</code> and the other constructors of large lists - holds
 * its elements while it is built. A list which doesn't fit into the budget is refused before it is
 * filled in, and ends the evaluation;
 * <li>the values the evaluation stores in definitions - <code>x = value</code>,
 * <code>f(1) = value</code> - stay held until they are replaced. A value which replaces another
 * one gives back the memory of the old one, the local variables of <code>Module</code> hold
 * nothing.
 * </ul>
 * A list which is dropped again doesn't count after it is built, so a loop which makes and drops
 * lists keeps within the budget. A heap which runs out ends the evaluation as well.
 *
 * <p>
 * The temporary objects of the Java code are not counted: how many there are depends on the code
 * which happened to run before, for example the initialization of the classes a function needs on
 * its first call, so a budget for them would give different answers for the same input.
 */
public final class MemoryLimits {

  private MemoryLimits() {}

  /** The bytes of one element of a list: one reference, or one machine number of a vector. */
  public static final long BYTES_PER_ELEMENT = 8L;

  /**
   * The number of limits which are active on any thread. Storing a value is frequent, and costs
   * nothing more while there are none.
   */
  private static volatile int active;

  /** Thrown when a request exceeds the budget of a limit; carries no stack trace. */
  private static final class Exceeded extends RuntimeException {
    private static final long serialVersionUID = 1L;

    /** The limit whose budget was exceeded. */
    final transient Frame frame;

    Exceeded(Frame frame) {
      super(null, null, false, false);
      this.frame = frame;
    }
  }

  /** One limit on the stack of an engine. */
  static final class Frame {
    final long budget;
    /**
     * The bytes of the values stored in definitions since the frame began, less those of the values
     * they replaced.
     */
    long held;
    /**
     * The budget was exceeded. The flag stays set when a built-in function catches the exception
     * which ends the evaluation and goes on, so that the limit still answers its fail value.
     */
    boolean exceeded;
    final Thread thread;
    /** The enclosing frame of the same thread, or <code>null</code>. */
    final Frame parent;
    final int modeFlags;
    final int conditionDepth;
    final long precision;
    final int significantFigures;

    Frame(long budget, Frame parent, EvalEngine engine) {
      this.thread = Thread.currentThread();
      this.budget = budget;
      this.parent = parent;
      this.modeFlags = engine.modeFlags();
      this.conditionDepth = engine.conditionDepth();
      this.precision = engine.getNumericPrecision();
      this.significantFigures = engine.getSignificantFigures();
    }
  }

  /**
   * Evaluate <code>expr</code> under a limit of <code>bytes</code> bytes, as
   * <code>MemoryConstrained(expr, bytes)</code> does.
   *
   * @param bytes the budget, greater than 0
   * @return {@link F#NIL} if the budget was exceeded
   */
  public static @AllowNIL IExpr evaluateOrNil(IExpr expr, long bytes, EvalEngine engine) {
    final Frame top = engine.fMemoryLimitFrame;
    final Frame frame = new Frame(bytes,
        top != null && top.thread == Thread.currentThread() ? top : null, engine);
    engine.fMemoryLimitFrame = frame;
    synchronized (MemoryLimits.class) {
      active++;
    }
    try {
      IExpr result = engine.evaluate(expr);
      return frame.exceeded ? exceeded(engine, frame) : result;
    } catch (Exceeded exceeded) {
      if (exceeded.frame != frame) {
        // the budget of an enclosing limit
        throw exceeded;
      }
      return exceeded(engine, frame);
    } catch (OutOfMemoryError oome) {
      // the heap ran out before the budget did
      return exceeded(engine, frame);
    } finally {
      synchronized (MemoryLimits.class) {
        active--;
      }
      if (engine.fMemoryLimitFrame == frame) {
        engine.fMemoryLimitFrame = frame.parent;
      }
    }
  }

  /** Whether a limit is active on any thread; if not, nothing needs to be counted. */
  public static boolean isActive() {
    return active != 0;
  }

  /** The innermost limit of this thread, or <code>null</code>. */
  private static Frame top() {
    if (active == 0) {
      return null;
    }
    final Frame top = EvalEngine.get().fMemoryLimitFrame;
    return top == null || top.thread != Thread.currentThread() ? null : top;
  }

  /**
   * Check a list of <code>count</code> elements, which is about to be filled in, against the limits
   * of this thread. A list which doesn't fit into the budget left by one of them ends the
   * evaluation up to the outermost such limit, which answers its fail value.
   *
   * @param count the number of elements of the list
   */
  public static void checkElements(long count) {
    final Frame top = top();
    if (top == null) {
      return;
    }
    final long bytes =
        count > Long.MAX_VALUE / BYTES_PER_ELEMENT ? Long.MAX_VALUE : count * BYTES_PER_ELEMENT;
    Frame outermostExceeded = null;
    for (Frame frame = top; frame != null; frame = frame.parent) {
      if (bytes > frame.budget - frame.held) {
        outermostExceeded = frame;
      }
    }
    if (outermostExceeded != null) {
      throw exceed(outermostExceeded);
    }
  }

  /**
   * A definition stores <code>value</code> in place of <code>oldValue</code>: count the difference
   * of their memory against the limits of this thread. A value which doesn't fit into the budget
   * left by one of them ends the evaluation up to the outermost such limit before it is stored.
   *
   * @param value the new value, or <code>null</code> when the value is cleared
   * @param oldValue the value it replaces, or <code>null</code>
   */
  public static void store(IExpr value, IExpr oldValue) {
    final Frame top = top();
    if (top == null) {
      return;
    }
    long cap = 0L;
    for (Frame frame = top; frame != null; frame = frame.parent) {
      cap = Math.max(cap, frame.budget);
    }
    final long delta = bytes(value, cap) - bytes(oldValue, cap);
    if (delta == 0L) {
      return;
    }
    Frame outermostExceeded = null;
    for (Frame frame = top; frame != null; frame = frame.parent) {
      if (delta > frame.budget - frame.held) {
        outermostExceeded = frame;
      }
    }
    if (outermostExceeded != null) {
      throw exceed(outermostExceeded);
    }
    for (Frame frame = top; frame != null; frame = frame.parent) {
      // a value held before the frame began gives its memory back when it is replaced: restoring
      // it, as Block does at its end, then takes back exactly that and never exceeds the budget
      frame.held += delta;
    }
  }

  /**
   * The bytes of the lists in <code>expr</code>, {@link #BYTES_PER_ELEMENT} for each element and
   * the head; atoms are shared and count nothing, and so does no value, <code>null</code>. The
   * count stops above <code>cap</code>.
   */
  private static long bytes(IExpr expr, long cap) {
    if (expr == null || !expr.isAST()) {
      return 0L;
    }
    long bytes = 0L;
    final ArrayDeque<IAST> stack = new ArrayDeque<>();
    stack.push((IAST) expr);
    while (!stack.isEmpty()) {
      final IAST ast = stack.pop();
      bytes += ast.size() * BYTES_PER_ELEMENT;
      if (bytes > cap) {
        return bytes;
      }
      for (int i = 0; i < ast.size(); i++) {
        final IExpr arg = ast.get(i);
        if (arg.isAST()) {
          stack.push((IAST) arg);
        }
      }
    }
    return bytes;
  }

  private static Exceeded exceed(Frame frame) {
    frame.exceeded = true;
    return new Exceeded(frame);
  }

  /** Whether <code>e</code> ends an evaluation whose memory limit was exceeded. */
  public static boolean isExceeded(Exception e) {
    return e instanceof Exceeded;
  }

  /** This frame's budget was exceeded: restore the modes and answer {@link F#NIL}. */
  private static IExpr exceeded(EvalEngine engine, Frame frame) {
    engine.restoreModes(frame.modeFlags, frame.conditionDepth, frame.precision,
        frame.significantFigures);
    return F.NIL;
  }
}
