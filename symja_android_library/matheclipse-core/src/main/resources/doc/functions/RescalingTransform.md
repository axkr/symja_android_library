## RescalingTransform

```
RescalingTransform({{xmin, xmax}, {ymin, ymax}, ...})
```

> gives the affine `TransformationFunction` that maps the box onto the unit cube.

```
RescalingTransform(box, target)
```

> maps the box onto the box `target`.

### Examples

```
>> RescalingTransform({{0, 4}, {2, 6}})[{2, 3}]
{1/2,1/4}

>> RescalingTransform({{0, 1}, {0, 1}}, {{10, 20}, {-1, 1}})[{1/2, 1/4}]
{15,-1/2}

>> TransformationMatrix(RescalingTransform({{-1, 1}}))
{{1/2,1/2},{0,1}}
```

### Related terms 
[Rescale](Rescale.md), [ScalingTransform](ScalingTransform.md), [TransformationFunction](TransformationFunction.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of RescalingTransform](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/MatrixConstructionFunctions.java#L484)
