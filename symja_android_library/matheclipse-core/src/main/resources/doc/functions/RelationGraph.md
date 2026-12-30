## RelationGraph

```
RelationGraph(f, {v1, v2, ...})
```

> gives the graph with an edge from `vi` to `vj` where `f(vi, vj)` is `True`. A symmetric relation gives an undirected graph, any other a directed one.

See:
* [Wikipedia - Binary relation](https://en.wikipedia.org/wiki/Binary_relation)

### Examples

```
>> EdgeList(RelationGraph(Greater,{4,9,6}))
{9->4,9->6,6->4}

>> EdgeList(RelationGraph(CoprimeQ,{2,3,4,5}))
{2<->3,2<->5,3<->4,3<->5,4<->5}
```

The number of pairs of different numbers up to `n` of which one divides the other: [OEIS - A002541](https://oeis.org/A002541)

```
>> Table(EdgeCount(RelationGraph(#1 < #2 && Divisible(#2, #1) &, Range(n))), {n, 1, 14})
{0,1,2,4,5,8,9,12,14,17,18,23,24,27}
```

### Related terms
[Graph](Graph.md), [AdjacencyGraph](AdjacencyGraph.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of RelationGraph](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-graphtheory/src/main/java/org/matheclipse/graphtheory/reflection/RelationGraph.java#L17)
