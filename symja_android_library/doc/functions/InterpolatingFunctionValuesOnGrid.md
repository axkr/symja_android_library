## InterpolatingFunctionValuesOnGrid

```
InterpolatingFunctionValuesOnGrid(f)
```

> gives the array of the values of the `InterpolatingFunction` `f` at its grid points. For a function of two variables through scattered points `{x, y, f}` these are the values `f`, and `InterpolatingFunctionGrid` gives the points `{x, y}`.

### Examples

```
>> InterpolatingFunctionValuesOnGrid(Interpolation({2, 7, 1, 8}))
{2,7,1,8}

>> ipf = Interpolation({{{0, 0}, 2}, {{0, 1}, 4}, {{1, 0}, 7}, {{1, 1}, 6}}, InterpolationOrder -> 1); InterpolatingFunctionValuesOnGrid(ipf)
{{2,4},{7,6}}
```

### Related terms 
[InterpolatingFunctionCoordinates](InterpolatingFunctionCoordinates.md), [InterpolatingFunctionGrid](InterpolatingFunctionGrid.md), [Interpolation](Interpolation.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of InterpolatingFunctionValuesOnGrid](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/InterpolatingFunctionGridProperty.java#L22)
