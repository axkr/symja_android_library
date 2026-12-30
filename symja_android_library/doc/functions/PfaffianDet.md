## PfaffianDet

```
PfaffianDet(m)
```

> gives the Pfaffian of the antisymmetric matrix `m`.

The square of the Pfaffian is the determinant. An antisymmetric matrix of odd dimension has the Pfaffian `0`.

### Examples

```
>> PfaffianDet({{0, a, b, c}, {-a, 0, d, e}, {-b, -d, 0, f}, {-c, -e, -f, 0}})
c*d-b*e+a*f

>> PfaffianDet({{0, 2, -1, 4}, {-2, 0, 3, 1}, {1, -3, 0, 5}, {-4, -1, -5, 0}})
23

>> Module({m = {{0, 2, -1, 4}, {-2, 0, 3, 1}, {1, -3, 0, 5}, {-4, -1, -5, 0}}}, PfaffianDet(m)^2 == Det(m))
True
```

### Related terms 
[Det](Det.md), [AntisymmetricMatrixQ](AntisymmetricMatrixQ.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of PfaffianDet](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/MatrixDecompositionFunctions.java#L557)
