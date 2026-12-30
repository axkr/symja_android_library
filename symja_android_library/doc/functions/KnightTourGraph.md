## KnightTourGraph

```
KnightTourGraph(m, n)
```

> gives the graph of the moves of a knight on a chessboard with `m` rows and `n` columns.

The vertices are the squares, numbered row by row from `1` to `m*n`. Two squares are joined if a knight can jump from one to the other. A Hamiltonian path of the graph is a knight's tour.

See
* [Wikipedia - Knight's graph](https://en.wikipedia.org/wiki/Knight's_graph)
* [Wikipedia - Knight's tour](https://en.wikipedia.org/wiki/Knight's_tour)

### Examples

```
>> EdgeList(KnightTourGraph(3, 3))
{1<->6,1<->8,2<->7,2<->9,3<->4,3<->8,4<->9,6<->7}

>> EdgeCount(KnightTourGraph(8, 8))
168

>> FindHamiltonianPath(KnightTourGraph(3, 4))
{1,7,9,2,8,10,3,5,11,4,6,12}

>> HamiltonianGraphQ(KnightTourGraph(3, 3))
False
```

The number of pairs of squares joined by a knight's move on a board of `n` rows and `n` columns, for `n = 2, 3, 4, ...`; they are 8 times the triangular numbers: [OEIS - A033996](https://oeis.org/A033996)

```
>> Table(EdgeCount(KnightTourGraph(n, n)), {n, 2, 9})
{0,8,24,48,80,120,168,224}
```

### Related terms
[GridGraph](GridGraph.md), `FindHamiltonianPath`, [HamiltonianGraphQ](HamiltonianGraphQ.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of KnightTourGraph](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-graphtheory/src/main/java/org/matheclipse/graphtheory/reflection/KnightTourGraph.java#L21)
