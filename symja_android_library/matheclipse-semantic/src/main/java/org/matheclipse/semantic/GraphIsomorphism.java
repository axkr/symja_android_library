package org.matheclipse.semantic;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.eclipse.rdf4j.model.BNode;
import org.eclipse.rdf4j.model.Statement;
import org.eclipse.rdf4j.model.Value;
import org.matheclipse.core.eval.EvalEngine;

/**
 * Compares graphs apart from the names of their blank nodes.
 *
 * <p>
 * The nodes get colours, which are refined by the statements a node occurs in. Where nodes with the
 * same colour are left, one of the first graph is tried with each of the second. The comparison
 * stops at the time limit of the engine, which {@code Models.isomorphic} of the library does not:
 * it needs seconds for eight nodes which are all connected with each other.
 */
final class GraphIsomorphism {

  /** The part of a graph whose blank nodes are connected by statements. */
  private record Part(List<Statement> statements, Set<BNode> nodes) {
  }

  private final EvalEngine engine;

  private int newColour = 0;

  private GraphIsomorphism(EvalEngine engine) {
    this.engine = engine;
  }

  static boolean isIsomorphic(Collection<Statement> a, Collection<Statement> b,
      EvalEngine engine) {
    return a.size() == b.size() && new GraphIsomorphism(engine).compare(a, b);
  }

  private static Value[] values(Statement s) {
    return new Value[] {s.getSubject(), s.getPredicate(), s.getObject(), s.getContext()};
  }

  private boolean compare(Collection<Statement> a, Collection<Statement> b) {
    if (!withoutBlankNodes(a).equals(withoutBlankNodes(b))) {
      return false;
    }
    List<Part> partsA = parts(a);
    List<Part> partsB = parts(b);
    if (partsA.size() != partsB.size()) {
      return false;
    }
    Map<BNode, Integer> coloursA = initial(partsA);
    Map<BNode, Integer> coloursB = initial(partsB);
    if (!refine(a, coloursA, b, coloursB)) {
      return false;
    }
    // equal parts are interchangeable, so the first one which fits can be taken
    Map<List<Integer>, List<Part>> candidates = new HashMap<>();
    for (Part part : partsB) {
      candidates.computeIfAbsent(key(part, coloursB), k -> new ArrayList<>()).add(part);
    }
    for (Part part : partsA) {
      List<Part> sameColours = candidates.getOrDefault(key(part, coloursA), List.of());
      int i = sameColours.size() - 1;
      while (i >= 0 && !search(part, restrict(coloursA, part), sameColours.get(i),
          restrict(coloursB, sameColours.get(i)))) {
        i--;
      }
      if (i < 0) {
        return false;
      }
      sameColours.remove(i);
    }
    return true;
  }

  private static boolean hasBlankNode(Statement s) {
    return s.getSubject() instanceof BNode || s.getObject() instanceof BNode
        || s.getContext() instanceof BNode;
  }

  private static Set<List<Value>> withoutBlankNodes(Collection<Statement> statements) {
    Set<List<Value>> result = new HashSet<>();
    for (Statement s : statements) {
      if (!hasBlankNode(s)) {
        result.add(Arrays.asList(values(s)));
      }
    }
    return result;
  }

  private static List<Part> parts(Collection<Statement> statements) {
    Map<BNode, List<Statement>> byNode = new HashMap<>();
    for (Statement s : statements) {
      for (Value value : values(s)) {
        if (value instanceof BNode) {
          byNode.computeIfAbsent((BNode) value, n -> new ArrayList<>()).add(s);
        }
      }
    }
    List<Part> parts = new ArrayList<>();
    Set<BNode> seen = new HashSet<>();
    for (BNode start : byNode.keySet()) {
      if (!seen.add(start)) {
        continue;
      }
      Set<BNode> nodes = new HashSet<>(Set.of(start));
      Set<Statement> own = new LinkedHashSet<>();
      Deque<BNode> open = new ArrayDeque<>(List.of(start));
      while (!open.isEmpty()) {
        for (Statement s : byNode.get(open.pop())) {
          if (own.add(s)) {
            for (Value value : values(s)) {
              if (value instanceof BNode && seen.add((BNode) value)) {
                nodes.add((BNode) value);
                open.push((BNode) value);
              }
            }
          }
        }
      }
      parts.add(new Part(List.copyOf(own), nodes));
    }
    return parts;
  }

  private static Map<BNode, Integer> initial(List<Part> parts) {
    Map<BNode, Integer> colours = new HashMap<>();
    parts.forEach(part -> part.nodes.forEach(node -> colours.put(node, 0)));
    return colours;
  }

  private static Map<BNode, Integer> restrict(Map<BNode, Integer> colours, Part part) {
    Map<BNode, Integer> result = new HashMap<>();
    part.nodes.forEach(node -> result.put(node, colours.get(node)));
    return result;
  }

  private static List<Integer> key(Part part, Map<BNode, Integer> colours) {
    return part.nodes.stream().map(colours::get).sorted().toList();
  }

  /**
   * Split the colours until the statements don't tell nodes of the same colour apart.
   *
   * @return <code>false</code> if a colour has not the same number of nodes in both graphs
   */
  private boolean refine(Collection<Statement> a, Map<BNode, Integer> coloursA,
      Collection<Statement> b, Map<BNode, Integer> coloursB) {
    int count = new HashSet<>(coloursA.values()).size();
    while (true) {
      Map<Object, Integer> names = new HashMap<>();
      recolour(a, coloursA, names);
      recolour(b, coloursB, names);
      if (!histogram(coloursA).equals(histogram(coloursB))) {
        return false;
      }
      int refined = new HashSet<>(coloursA.values()).size();
      if (refined == count) {
        return true;
      }
      count = refined;
    }
  }

  private void recolour(Collection<Statement> statements, Map<BNode, Integer> colours,
      Map<Object, Integer> names) {
    Map<BNode, Map<List<Object>, Integer>> occurrences = new HashMap<>();
    for (Statement s : statements) {
      engine.checkTimeLimit();
      Value[] values = values(s);
      for (Value node : values.clone()) {
        if (node instanceof BNode) {
          Object[] seen = new Object[values.length];
          for (int i = 0; i < values.length; i++) {
            seen[i] = values[i] instanceof BNode
                ? (values[i].equals(node) ? Integer.valueOf(-1) : colours.get(values[i]))
                : values[i];
          }
          occurrences.computeIfAbsent((BNode) node, n -> new HashMap<>())
              .merge(Arrays.asList(seen), 1, Integer::sum);
        }
      }
    }
    occurrences.forEach((node, seen) -> colours.put(node,
        names.computeIfAbsent(List.of(colours.get(node), seen), k -> ++newColour)));
  }

  private static Map<Integer, Integer> histogram(Map<BNode, Integer> colours) {
    Map<Integer, Integer> histogram = new HashMap<>();
    colours.values().forEach(colour -> histogram.merge(colour, 1, Integer::sum));
    return histogram;
  }

  /** Is there a mapping of the nodes which respects the colours? */
  private boolean search(Part a, Map<BNode, Integer> coloursA, Part b,
      Map<BNode, Integer> coloursB) {
    int chosen = 0;
    int size = Integer.MAX_VALUE;
    for (Map.Entry<Integer, Integer> entry : histogram(coloursA).entrySet()) {
      if (entry.getValue() > 1 && entry.getValue() < size) {
        chosen = entry.getKey();
        size = entry.getValue();
      }
    }
    if (size == Integer.MAX_VALUE) {
      return colourStatements(a, coloursA).equals(colourStatements(b, coloursB));
    }
    BNode node = nodes(coloursA, chosen).get(0);
    for (BNode other : nodes(coloursB, chosen)) {
      Map<BNode, Integer> nextA = new HashMap<>(coloursA);
      Map<BNode, Integer> nextB = new HashMap<>(coloursB);
      int colour = ++newColour;
      nextA.put(node, colour);
      nextB.put(other, colour);
      if (refine(a.statements, nextA, b.statements, nextB) && search(a, nextA, b, nextB)) {
        return true;
      }
    }
    return false;
  }

  private static List<BNode> nodes(Map<BNode, Integer> colours, int colour) {
    List<BNode> nodes = new ArrayList<>();
    colours.forEach((node, c) -> {
      if (c == colour) {
        nodes.add(node);
      }
    });
    return nodes;
  }

  /** The statements with the colours, which are different for all nodes, instead of the nodes. */
  private static Set<List<Object>> colourStatements(Part part, Map<BNode, Integer> colours) {
    Set<List<Object>> result = new HashSet<>();
    for (Statement s : part.statements) {
      Object[] row = values(s);
      Object[] coloured = new Object[row.length];
      for (int i = 0; i < row.length; i++) {
        coloured[i] = row[i] instanceof BNode ? colours.get(row[i]) : row[i];
      }
      result.add(Arrays.asList(coloured));
    }
    return result;
  }
}
