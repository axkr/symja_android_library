## CandlestickChart

```
CandlestickChart({{open1, high1, low1, close1}, ...})
```

> draws a candle per entry at the positions `1, 2, ...`: a body from open to close, green where the price rose and red where it fell, and the wicks from the body to the high and the low.

```
CandlestickChart({{date1, {open1, high1, low1, close1}}, ...})
```

> labels the candles with their dates: the day when all fall into one month, the month and day within one year, else the month and year.

The candles keep the order of the data, one unit apart. A bottom axis carries the labels (the numbers of the candles for data without dates), the left axis the prices, with horizontal grid lines. `ChartStyle -> {rising, falling}` sets the two colours, a single colour (or a list of one) both.

### Examples

```
>> CandlestickChart({{10, 12, 9, 11}, {11, 13, 10, 12.5}, {12.5, 13, 9.5, 10}, {10, 11, 8, 8.5}})
```

### Related terms 
[DateListPlot](DateListPlot.md), [BarChart](BarChart.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of CandlestickChart](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/graphics/ChartExtras.java#L77)
