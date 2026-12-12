package org.matheclipse.graphtheory.expression.data;

import org.jgrapht.graph.DefaultWeightedEdge;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IExpr;

/**
 * DefaultWeightedEdge implementation for use with the JGraphT library that represents a weighted
 * edge connecting two {@link IExpr} vertices.
 *
 * <p>
 * This class adapts {@link DefaultWeightedEdge} to the project's expression types by providing
 * typed accessors {@link #lhs()} and {@link #rhs()} which return the source and target vertices
 * cast to {@link IExpr}. The {@link #weight()} accessor exposes the edge weight from
 * {@link DefaultWeightedEdge}.
 * </p>
 *
 * <p>
 * The {@link #equals(Object)} implementation compares both endpoints and the edge weight using a
 * fuzzy double equality test (see {@link Config#DOUBLE_TOLERANCE}), and the {@link #id()} and
 * {@link #tag()} which tell the parallel edges of a weighted multigraph apart.
 * </p>
 */
public class ExprWeightedEdge extends DefaultWeightedEdge implements IExprEdge {
  /** */
  private static final long serialVersionUID = -2672050124122743886L;

  /**
   * The weight as given by the user (for example <code>3</code> or <code>1/3</code>) and the double
   * weight it was set together with. JGraphT's algorithms only see the double.
   */
  private IExpr exactWeight = null;

  private double exactWeightDouble = Double.NaN;

  /** Distinguishes parallel edges of a weighted multigraph. {@code 0} for a simple graph. */
  private final int id;

  /** The tag of an edge of an edge-tagged graph, or {@code null} for an edge without a tag. */
  private final IExpr tag;

  public ExprWeightedEdge() {
    this(0, null);
  }

  /**
   * @param id distinguishes parallel edges of a weighted multigraph
   * @param tag the tag of the edge, or {@code null} for an edge without a tag
   */
  public ExprWeightedEdge(int id, IExpr tag) {
    super();
    this.id = id;
    this.tag = tag;
  }

  /** The tag of this edge, or {@code null} if it has none. */
  public IExpr tag() {
    return tag;
  }

  /** The number which distinguishes parallel edges of a weighted multigraph. */
  public int id() {
    return id;
  }

  /**
   * Compare this edge with another object for equality.
   *
   * <p>
   * Two {@code ExprWeightedEdge} instances are considered equal when their left-hand side (source)
   * and right-hand side (target) expressions are equal and their weights are equal within the
   * configured fuzzy tolerance. A reference equality check is performed first.
   * </p>
   *
   * @param obj the object to compare with
   * @return {@code true} if {@code obj} is an {@code ExprWeightedEdge} with equal endpoints and
   *         weight
   */
  @Override
  public boolean equals(Object obj) {
    if (this == obj) {
      return true;
    }
    if (obj instanceof ExprWeightedEdge) {
      ExprWeightedEdge edge = (ExprWeightedEdge) obj;
      return id == edge.id && lhs().equals(edge.lhs()) && rhs().equals(edge.rhs())
          && F.isFuzzyEquals(weight(), edge.weight(), Config.DOUBLE_TOLERANCE)
          && (tag == null ? edge.tag == null : tag.equals(edge.tag));
    }
    return false;
  }

  @Override
  public int hashCode() {
    return lhs().hashCode() ^ rhs().hashCode() ^ (id * 31);
  }

  @Override
  public IExpr lhs() {
    return (IExpr) getSource();
  }

  @Override
  public IExpr rhs() {
    return (IExpr) getTarget();
  }


  /**
   * Return the numeric weight associated with this edge.
   *
   * @return the edge weight as a {@code double}
   */
  public double weight() {
    return getWeight();
  }

  /**
   * Remember the weight as given by the user; call this after the double weight has been set.
   *
   * @param weight the exact weight
   */
  public void setExactWeight(IExpr weight) {
    exactWeight = weight;
    exactWeightDouble = getWeight();
  }

  /**
   * The edge weight as an expression: the exact weight given by the user, unless the double weight
   * has been changed since.
   *
   * @return the edge weight
   */
  public IExpr weightExpr() {
    if (exactWeight != null && exactWeightDouble == getWeight()) {
      return exactWeight;
    }
    return F.num(getWeight());
  }

  /**
   * Copy the exact weight of <code>from</code> to <code>to</code>, if both are weighted edges.
   */
  public static void copyExactWeight(Object from, Object to) {
    if (from instanceof ExprWeightedEdge && to instanceof ExprWeightedEdge) {
      ExprWeightedEdge source = (ExprWeightedEdge) from;
      if (source.exactWeight != null && source.exactWeightDouble == source.getWeight()) {
        ((ExprWeightedEdge) to).setExactWeight(source.exactWeight);
      }
    }
  }
}
