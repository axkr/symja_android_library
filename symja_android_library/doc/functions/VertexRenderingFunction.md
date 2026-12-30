## VertexRenderingFunction

```
VertexRenderingFunction -> f
```

> is an option of `GraphPlot`: `f(point, vertex, label)` gives the graphics for every vertex.

`VertexRenderingFunction` has no evaluation of its own. The newer option is `VertexShapeFunction`.

### Examples

```
>> Cases(GraphPlot({1 -> 2, 2 -> 3}, VertexRenderingFunction -> (v(#2) &)), _v, Infinity)
{v(1),v(2),v(3)}
```

### Related terms
[EdgeRenderingFunction](EdgeRenderingFunction.md), `VertexShapeFunction`, `GraphPlot`
