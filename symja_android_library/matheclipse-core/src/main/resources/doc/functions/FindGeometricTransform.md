## FindGeometricTransform

```
FindGeometricTransform(pts1, pts2)
```

> gives `{error, TransformationFunction(m)}` with the transformation that maps the points `pts2` onto `pts1` as closely as possible, and the mean distance `error` of the mapped points from `pts1`.

The option `TransformationClass` is `"Translation"`, `"Rigid"`, `"Similarity"`, `"Affine"`, `"Perspective"` (plane points only) or `Automatic`. `Automatic` takes the most general class the number of points determines: a translation for one point, a similarity for fewer than `dim + 1` points, a perspective map for four or more plane points and an affine map otherwise. The fit is computed in machine precision; rigid and similarity maps come from the orthogonal Procrustes problem, the other classes from linear least squares.

### Examples

```
>> FindGeometricTransform({{2, 3}, {4, 5}, {6, 7}}, {{0, 0}, {2, 2}, {4, 4}}, TransformationClass -> "Translation")
{0,TransformationFunction({{1.0,0.0,2.0},{0.0,1.0,3.0},{0.0,0.0,1.0}})}

>> FindGeometricTransform({{0, 1}, {-1, 0}, {0, -1}}, {{1, 0}, {0, 1}, {-1, 0}}, TransformationClass -> "Rigid")
{0,TransformationFunction({{0.0,-1.0,0.0},{1.0,0.0,0.0},{0.0,0.0,1.0}})}

>> FindGeometricTransform({{1, 1}, {3, 1}, {1, 3}}, {{0, 0}, {1, 0}, {0, 1}})
{0,TransformationFunction({{2.0,0.0,1.0},{0.0,2.0,1.0},{0.0,0.0,1.0}})}
```

### Related terms 
[TransformationFunction](TransformationFunction.md), `AffineTransform`, [LinearFractionalTransform](LinearFractionalTransform.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of FindGeometricTransform](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/MatrixConstructionFunctions.java#L594)
