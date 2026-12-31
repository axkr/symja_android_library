package org.matheclipse.model;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/** The parts of a directed graph whose vertices all reach each other. */
final class StronglyConnected {

  private final List<int[]> next;
  private final int[] number;
  private final int[] low;
  private final boolean[] isOpen;
  private final Deque<Integer> stack = new ArrayDeque<>();
  private final List<List<Integer>> components = new ArrayList<>();
  private int counter = 0;

  private StronglyConnected(List<int[]> next) {
    this.next = next;
    this.number = new int[next.size()];
    this.low = new int[next.size()];
    this.isOpen = new boolean[next.size()];
  }

  /**
   * The parts, each one after the ones which its vertices lead to.
   *
   * @param next the vertices at the ends of the edges of each vertex
   */
  static List<List<Integer>> components(List<int[]> next) {
    StronglyConnected search = new StronglyConnected(next);
    for (int i = 0; i < next.size(); i++) {
      if (search.number[i] == 0) {
        search.connect(i);
      }
    }
    return search.components;
  }

  private void connect(int i) {
    number[i] = low[i] = ++counter;
    stack.push(i);
    isOpen[i] = true;
    for (int j : next.get(i)) {
      if (number[j] == 0) {
        connect(j);
        low[i] = Math.min(low[i], low[j]);
      } else if (isOpen[j]) {
        low[i] = Math.min(low[i], number[j]);
      }
    }
    if (low[i] == number[i]) {
      List<Integer> component = new ArrayList<>();
      int j;
      do {
        j = stack.pop();
        isOpen[j] = false;
        component.add(j);
      } while (j != i);
      components.add(component);
    }
  }
}
