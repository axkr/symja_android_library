## HilbertMatrix

```
HilbertMatrix(n)
```

> gives the hilbert matrix with `n` rows and columns. 

```
HilbertMatrix({n,m})
```

> gives the hilbert matrix with `n` rows and `m` columns. 

See
* [Wikipedia - Hilbert matrix](http://en.wikipedia.org/wiki/Hilbert_matrix) 

### Examples

```
>> HilbertMatrix(2)
{{1,1/2},
 {1/2,1/3}}
```

The reciprocals of the determinants are integers: [OEIS - A005249](https://oeis.org/A005249)

```
>> Table(1/Det(HilbertMatrix(n)), {n, 1, 6})
{1,12,2160,6048000,266716800000,186313420339200000}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of HilbertMatrix](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/LinearAlgebra.java#L5600) 
