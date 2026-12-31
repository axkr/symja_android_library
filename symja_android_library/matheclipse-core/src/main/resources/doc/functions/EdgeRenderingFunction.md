## EdgeRenderingFunction

```
EdgeRenderingFunction -> f
```

> is an option of `GraphPlot`: `f(points, edge, label)` gives the graphics for every edge.

`EdgeRenderingFunction` has no evaluation of its own. The newer option is `EdgeShapeFunction`.

### Examples

```
>> Cases(GraphPlot({1 -> 2, 2 -> 3}, EdgeRenderingFunction -> (e(#2) &)), _e, Infinity)
{e(1<->2),e(2<->3)}
```

### Related terms
[VertexRenderingFunction](VertexRenderingFunction.md), `EdgeShapeFunction`, `GraphPlot`
