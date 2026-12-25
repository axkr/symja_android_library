package org.matheclipse.compile;

import org.matheclipse.core.interfaces.IExpr;

/**
 * An argument of a compiled function: its symbol, the type of its elements and its number of
 * dimensions.
 */
public class CompiledFunctionArg {
  public enum Rank {
    SCALAR, VECTOR, MATRIX
  }

  IExpr argument;
  IExpr type;

  /** <code>null</code> if the argument has more than two dimensions, see {@link #depth()}. */
  public Rank rank;

  private final int depth;

  public IExpr argument() {
    return argument;
  }

  public IExpr type() {
    return type;
  }

  public Rank rank() {
    return rank;
  }

  public CompiledFunctionArg(IExpr argument, IExpr type) {
    this.argument = argument;
    this.type = type;
    this.rank = Rank.SCALAR;
    this.depth = 0;
  }

  /** @param depth the number of dimensions */
  public CompiledFunctionArg(IExpr argument, IExpr type, int depth) {
    this.argument = argument;
    this.type = type;
    this.rank = getRank(depth);
    this.depth = depth;
  }

  public CompiledFunctionArg(IExpr argument, IExpr type, Rank rank) {
    this.argument = argument;
    this.type = type;
    this.rank = rank;
    this.depth = rank.ordinal();
  }

  /** The number of dimensions, 0 for a single value. */
  public int depth() {
    return depth;
  }

  public static Rank getRank(int rank) {
    if (rank == 0) {
      return Rank.SCALAR;
    } else if (rank == 1) {
      return Rank.VECTOR;
    } else if (rank == 2) {
      return Rank.MATRIX;
    }
    return null;
  }
}
