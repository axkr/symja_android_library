## LayerSizeFunction

```
LayerSizeFunction -> f
```

> is an option of `TreePlot`: `f(n)` gives the relative height of the layer `n` of the tree.

`LayerSizeFunction` has no evaluation of its own.

### Examples

```
>> TreePlot({1 -> 2, 1 -> 3, 3 -> 4}, LayerSizeFunction -> (2^# &))
```

### Related terms
[TreePlot](TreePlot.md), `GraphPlot`
