## BubbleSizes

```
BubbleSizes -> {smin, smax}
```

> is an option of `BubbleChart`: the sizes of the smallest and the largest bubble as fractions of the width of the plot.

`BubbleSizes` has no evaluation of its own.

### Examples

```
>> Options(BubbleChart, BubbleSizes)
{BubbleSizes->Automatic}

>> BubbleChart({{1, 1, 1}, {2, 3, 4}}, BubbleSizes -> {0.05, 0.2})
```

### Related terms
[BubbleChart](BubbleChart.md), [BubbleChart3D](BubbleChart3D.md)
