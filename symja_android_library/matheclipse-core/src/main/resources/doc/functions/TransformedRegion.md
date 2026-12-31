## TransformedRegion

```
TransformedRegion(reg, f)
```

> represents the image of the region `reg` under the transformation `f`.

For an affine `TransformationFunction` the image is computed when it is a region of the same kind: point based regions map their points, boxes become boxes (for axis scalings, axis permutations and reflections) or parallelograms, half-spaces are written with a boundary point, disks and balls become disks and balls (for a similarity) or axis aligned ellipses and ellipsoids (for an axis scaling). Two nested affine transformations are combined. Otherwise the expression stays unevaluated; `RegionMember` then tests the preimage of the point, and `RegionMeasure` of a full dimensional region is its measure times the absolute value of the determinant.

### Examples

```
>> TransformedRegion(Disk({0,0},1), ScalingTransform({3,2}))
Disk({0,0},{3,2})

>> TransformedRegion(Disk({1,0},1), RotationTransform(Pi/2))
Disk({0,1},1)

>> TransformedRegion(Rectangle({0,0},{2,1}), RotationTransform(Pi/2))
Rectangle({-1,0},{0,2})

>> TransformedRegion(HalfSpace({1,0}, 2), TranslationTransform({3,0}))
HalfSpace({1,0},{5,0})

>> TransformedRegion(Disk({0,0},1), ShearingTransform(Pi/4,{1,0},{0,1}))
Ellipsoid({0,0},{{2,1},
 {1,1}})

>> RegionMeasure(TransformedRegion(Disk({0,0},1), ShearingTransform(Pi/4,{1,0},{0,1})))
Pi
```

### Related terms 
[TransformationFunction](TransformationFunction.md), `AffineTransform`, [RegionMember](RegionMember.md), `RegionMeasure`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of TransformedRegion](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/GeometricRegionFunctions.java#L953)
