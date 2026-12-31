## CommunityGraphPlot

```
CommunityGraphPlot(g)
```

> draws the graph `g` with its communities: the vertices of a community lie together, have the same color and an outline round them.

```
CommunityGraphPlot(g, {c1, c2, ...})
```

> takes the communities `ci`, which are lists of vertices.

Without a second argument the communities are the ones `FindGraphCommunities(g)` gives. The option `CommunityBoundaryStyle` styles the outline and `CommunityRegionStyle` its inside; the other options go to `GraphPlot`.

See
* [Wikipedia - Community structure](https://en.wikipedia.org/wiki/Community_structure)

### Examples

```
>> CommunityGraphPlot(Graph({1 <-> 2, 2 <-> 3, 3 <-> 1, 3 <-> 4, 4 <-> 5, 5 <-> 6, 6 <-> 4}))

>> CommunityGraphPlot(Graph({1 <-> 2, 2 <-> 3, 3 <-> 4}), {{1, 2}, {3, 4}})
```

### Related terms
`FindGraphCommunities`, `GraphPlot`, [Graph](Graph.md)

### Implementation status

* &#x1F9EA; - experimental

### Github

* [Implementation of CommunityGraphPlot](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-graphtheory/src/main/java/org/matheclipse/graphtheory/reflection/CommunityGraphPlot.java#L38)
