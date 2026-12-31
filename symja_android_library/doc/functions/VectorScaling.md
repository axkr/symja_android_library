## VectorScaling

```
VectorScaling -> s
```

> is an option of vector plots such as `VectorPlot`: with `Automatic` the length of an arrow shows the strength of the field, with `None` all arrows have the same length.

`VectorScaling` has no evaluation of its own.

See
* [Wikipedia - Vector field](https://en.wikipedia.org/wiki/Vector_field)

### Examples

```
>> VectorPlot({y, -x}, {x, -1, 1}, {y, -1, 1}, VectorScaling -> Automatic)
```

### Related terms
`VectorPlot`, `ListVectorPlot`
