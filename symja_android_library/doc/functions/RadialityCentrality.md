## RadialityCentrality

```
RadialityCentrality(g)
```

> gives for each vertex `u` of the graph `g` the sum of `D + 1 - d(u, v)` over the vertices `v` which can be reached from `u`, divided by `(n - 1) D`, where `D` is the largest finite distance in the graph and `n` the number of vertices.

See:
* [Wikipedia - Centrality](https://en.wikipedia.org/wiki/Centrality)

### Examples

```
>> RadialityCentrality(StarGraph(5))
{1.0,0.625,0.625,0.625,0.625}
```

### Related terms
[ClosenessCentrality](ClosenessCentrality.md), `GraphDistance`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of RadialityCentrality](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-graphtheory/src/main/java/org/matheclipse/graphtheory/reflection/RadialityCentrality.java#L18)
