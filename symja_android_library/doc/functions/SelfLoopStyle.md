## SelfLoopStyle

```
SelfLoopStyle -> None
```

> is an option of `GraphPlot` and `Graph` which leaves out the edges from a vertex to itself.

```
SelfLoopStyle -> s
```

> draws a self-loop `s` times as high as the smallest distance between two vertices.

`SelfLoopStyle` has no evaluation of its own.

### Examples

```
>> Length(Cases(GraphPlot({a -> a, a -> b}, SelfLoopStyle -> None), _Arrow, Infinity))
1
```

### Related terms 
`GraphPlot`, [Graph](Graph.md)
