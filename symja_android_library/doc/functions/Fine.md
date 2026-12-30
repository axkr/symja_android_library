## Fine

```
StreamPoints -> Fine
```

> is a value of the option `StreamPoints`, which asks for more streamlines than the default.

```
VectorPoints -> Fine
```

> asks for more arrows than the default in a plot of a vector field.

`Fine` has no evaluation of its own.

### Examples

```
>> StreamPlot({-y, x}, {x, -2, 2}, {y, -2, 2}, StreamPoints -> Fine)
```

The number of arrows with `Coarse`, by default, and with `Fine`:

```
>> Table(Length(Cases(VectorPlot({-y, x}, {x, -2, 2}, {y, -2, 2}, VectorPoints -> s), _Arrow, Infinity)), {s, {Coarse, Automatic, Fine}})
{114,294,710}
```

### Related terms
[Coarse](Coarse.md), `StreamPoints`, `StreamPlot`, `VectorPlot`, `VectorPoints`
