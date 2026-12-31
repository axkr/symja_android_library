## GraphReciprocity

```
GraphReciprocity(g)
```

> gives the fraction of the edges of the directed graph `g` whose reverse edge is in the graph too; a self-loop is its own reverse. An undirected graph gives `1`.

See:
* [Wikipedia - Reciprocity (network science)](https://en.wikipedia.org/wiki/Reciprocity_(network_science))

### Examples

```
>> GraphReciprocity(Graph({a->b,b->a,b->c,c->b,c->a}))
4/5
```

### Related terms
`GraphDensity`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of GraphReciprocity](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-graphtheory/src/main/java/org/matheclipse/graphtheory/reflection/GraphReciprocity.java#L19)
