## DeBruijnGraph

```
DeBruijnGraph(m, n)
```

> generates a De Bruijn graph with `m` symbols and `n` dimensions. Its vertices are all words of length `n`. Vertex `v` stands for the word of the `n` base `m` digits of `v-1`; an edge leads from each word to the `m` words which drop its first digit and append another one.

See:
* [Wikipedia - De Bruijn graph](https://en.wikipedia.org/wiki/De_Bruijn_graph)

### Examples

```
>> EdgeList(DeBruijnGraph(3,1))
{1->1,1->2,1->3,2->1,2->2,2->3,3->1,3->2,3->3}
```

### Related terms
[Graph](Graph.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of DeBruijnGraph](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-graphtheory/src/main/java/org/matheclipse/graphtheory/reflection/DeBruijnGraph.java#L18)
