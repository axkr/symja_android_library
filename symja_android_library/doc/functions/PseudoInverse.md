## PseudoInverse

```
PseudoInverse(matrix)
```

> computes the Moore-Penrose pseudoinverse of the `matrix`. If `matrix` is invertible, the pseudoinverse equals the inverse.

See
* [Wikipedia - Moore-Penrose pseudoinverse](https://en.wikipedia.org/wiki/Moore%E2%80%93Penrose_pseudoinverse)
 
### Examples

```
>> PseudoInverse({{1, 2}, {2, 3}, {3, 4}})
{{-11/6,-1/3,7/6},
 {4/3,1/3,-2/3}}
>> PseudoInverse({{1, 2, 0}, {2, 3, 0}, {3, 4, 1}})
{{-3,2,0},
 {2,-1,0},
 {1,-2,1}}
>> PseudoInverse({{1.0, 2.5}, {2.5, 1.0}}) 
{{-0.190476,0.47619},
 {0.47619,-0.190476}}
```

The option `Tolerance->t` treats the singular values below `t` times the largest one as zero:

```
>> PseudoInverse({{1.0, 0.0}, {0.0, 0.001}}, Tolerance->0.01)
{{1.0,0.0},
 {0.0,0.0}}
```

Argument {1, {2}} at position 1 is not a non-empty rectangular matrix.

``` 
>> PseudoInverse({1, {2}})
PseudoInverse({1, {2}})
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of PseudoInverse](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/LinearAlgebra.java#L9518)
