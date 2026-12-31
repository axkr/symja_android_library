package org.matheclipse.model;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The graph of the overdetermined records in connectors, such as the reference angles of an
 * alternating current. The equations of a closed loop of connections would be more than the unknowns,
 * so that some connections have to be left out: the others are trees with one root each.
 */
final class ConnectionGraph {

  /** A branch in a component, or a connection. */
  private record Edge(String first, String second) {
  }

  /** The priority of a potential root which doesn't give one. */
  private static final int DEFAULT_PRIORITY = 0;

  /** The next record in the same tree, for the ones which aren't its last. */
  private final Map<String, String> next = new HashMap<>();
  private final Set<String> nodes = new LinkedHashSet<>();
  private final Set<Edge> branches = new LinkedHashSet<>();
  private final Set<Edge> connections = new LinkedHashSet<>();
  private final Set<String> definite = new LinkedHashSet<>();
  private final Map<String, Integer> potential = new LinkedHashMap<>();
  private final Set<String> roots = new LinkedHashSet<>();
  /** The number of the edges up to the root. */
  private final Map<String, Integer> distances = new HashMap<>();

  void addNode(String record) {
    nodes.add(record);
  }

  /** The record which contains a variable, or <code>null</code>. */
  String recordOf(String variable) {
    for (int dot = nodes.isEmpty() ? -1 : variable.lastIndexOf('.'); dot > 0; dot =
        variable.lastIndexOf('.', dot - 1)) {
      if (nodes.contains(variable.substring(0, dot))) {
        return variable.substring(0, dot);
      }
    }
    return null;
  }

  private void check(String record) {
    if (!nodes.contains(record)) {
      throw FlatModel.unsupported("not an overdetermined record of a connector: " + record);
    }
  }

  /** The components need this edge. */
  void branch(String first, String second) {
    check(first);
    check(second);
    branches.add(new Edge(first, second));
  }

  void root(String record) {
    check(record);
    definite.add(record);
  }

  /** @param priority the smallest one is chosen first, <code>null</code> for the default */
  void potentialRoot(String record, Integer priority) {
    check(record);
    potential.put(record, priority == null ? DEFAULT_PRIORITY : priority);
  }

  void connect(String first, String second) {
    connections.add(new Edge(first, second));
  }

  private String last(String record) {
    String result = record;
    while (next.containsKey(result)) {
      result = next.get(result);
    }
    return result;
  }

  /** @return whether they weren't in the same tree */
  private boolean join(String first, String second) {
    String a = last(first);
    String b = last(second);
    if (a.equals(b)) {
      return false;
    }
    next.put(a, b);
    return true;
  }

  /**
   * Choose the roots and the connections which are left out.
   *
   * @return the connections with <code>true</code> for the ones which belong to a tree
   */
  Map<List<String>, Boolean> build() {
    Map<List<String>, Boolean> result = new LinkedHashMap<>();
    Map<String, List<String>> neighbours = new HashMap<>();
    for (Edge edge : branches) {
      if (!join(edge.first, edge.second)) {
        throw FlatModel.unsupported("the branches between overdetermined records are a loop: "
            + edge.first + " and " + edge.second);
      }
      addNeighbours(neighbours, edge);
    }
    String firstRoot = null;
    for (String root : definite) {
      if (firstRoot != null && !join(root, firstRoot)) {
        throw FlatModel
            .unsupported("two roots are in the same component: " + root + " and " + firstRoot);
      }
      firstRoot = firstRoot == null ? root : firstRoot;
      roots.add(root);
    }
    for (Edge edge : connections) {
      boolean isInTree = join(edge.first, edge.second);
      result.put(List.of(edge.first, edge.second), isInTree);
      if (isInTree) {
        addNeighbours(neighbours, edge);
      }
    }
    Map<String, String> chosen = new LinkedHashMap<>();
    String rooted = firstRoot == null ? null : last(firstRoot);
    potential.forEach((record, priority) -> {
      String tree = last(record);
      String other = chosen.get(tree);
      if (!tree.equals(rooted) && (other == null || priority < potential.get(other))) {
        chosen.put(tree, record);
      }
    });
    roots.addAll(chosen.values());
    Set<String> known = new LinkedHashSet<>(chosen.keySet());
    known.add(rooted);
    for (String record : nodes) {
      if (known.add(last(record)) && neighbours.containsKey(record)) {
        // nothing in this tree can be a root, so its angle is given by other equations
        roots.add(record);
      }
    }
    distances(neighbours);
    return result;
  }

  private static void addNeighbours(Map<String, List<String>> neighbours, Edge edge) {
    neighbours.computeIfAbsent(edge.first, x -> new ArrayList<>()).add(edge.second);
    neighbours.computeIfAbsent(edge.second, x -> new ArrayList<>()).add(edge.first);
  }

  private void distances(Map<String, List<String>> neighbours) {
    Deque<String> open = new ArrayDeque<>(roots);
    roots.forEach(root -> distances.put(root, 0));
    while (!open.isEmpty()) {
      String record = open.poll();
      for (String other : neighbours.getOrDefault(record, List.of())) {
        if (distances.putIfAbsent(other, distances.get(record) + 1) == null) {
          open.add(other);
        }
      }
    }
  }

  boolean isRoot(String record) {
    check(record);
    return roots.contains(record);
  }

  /** Whether a record is nearer to the root than the other end of its branch. */
  boolean isRooted(String record) {
    check(record);
    for (Edge edge : branches) {
      if (edge.first.equals(record) || edge.second.equals(record)) {
        String other = edge.first.equals(record) ? edge.second : edge.first;
        return distances.getOrDefault(record, 0) < distances.getOrDefault(other, 0);
      }
    }
    return roots.contains(record);
  }
}
