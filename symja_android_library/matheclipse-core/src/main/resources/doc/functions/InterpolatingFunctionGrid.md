## InterpolatingFunctionGrid

```
InterpolatingFunctionGrid(f)
```

> gives the array of the grid points `{x1, x2, ...}` of the `InterpolatingFunction` `f`.

### Examples

```
>> InterpolatingFunctionGrid(Interpolation({2, 7, 1, 8}))
{{1},{2},{3},{4}}

>> ipf = Interpolation({{{0, 0}, 2}, {{0, 1}, 4}, {{1, 0}, 7}, {{1, 1}, 6}}, InterpolationOrder -> 1); InterpolatingFunctionGrid(ipf)
{{{0,0},{0,1}},{{1,0},{1,1}}}
```

### Related terms 
[InterpolatingFunctionCoordinates](InterpolatingFunctionCoordinates.md), [InterpolatingFunctionValuesOnGrid](InterpolatingFunctionValuesOnGrid.md), [Interpolation](Interpolation.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of InterpolatingFunctionGrid](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/InterpolatingFunctionGridProperty.java#L22)
