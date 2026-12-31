## InterpolatingFunctionCoordinates

```
InterpolatingFunctionCoordinates(f)
```

> gives the list of the grid points along each axis of the `InterpolatingFunction` `f`: `{{x1, x2, ...}}` for a function of one variable, `{{x1, x2, ...}, {y1, y2, ...}}` for one of two. For the solution of a differential equation these are the steps of the integrator. Exact data give an exact grid; data with a machine number give machine numbers.

### Examples

```
>> ipf = Interpolation({2, 7, 1, 8}); InterpolatingFunctionCoordinates(ipf)
{{1,2,3,4}}

>> InterpolatingFunctionCoordinates(ListInterpolation({{2, 4, 5}, {7, 6, 1}}, {{0, 1}, {0, 1}}))
{{0,1},{0,1/2,1}}

>> InterpolatingFunctionCoordinates(Interpolation({{5, 1}, {2, 6}, {3, 3}}, InterpolationOrder -> 1))
{{2,3,5}}
```

### Related terms 
[InterpolatingFunctionGrid](InterpolatingFunctionGrid.md), [InterpolatingFunctionValuesOnGrid](InterpolatingFunctionValuesOnGrid.md), [Interpolation](Interpolation.md), [InterpolatingFunction](InterpolatingFunction.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of InterpolatingFunctionCoordinates](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/InterpolatingFunctionGridProperty.java#L22)
