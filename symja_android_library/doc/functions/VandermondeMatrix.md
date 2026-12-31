## VandermondeMatrix

```
VandermondeMatrix(n)
```

> gives the Vandermonde matrix with `n` rows and columns.

See  
* [Wikipedia - Vandermonde matrix](https://en.wikipedia.org/wiki/Vandermonde_matrix)

### Examples
 
```
>> VandermondeMatrix({a,b,c})
{{1,a,a^2},
 {1,b,b^2},
 {1,c,c^2}}
```

The determinants for the values `1, 2, ..., n` are the products of the first factorials: [OEIS - A000178](https://oeis.org/A000178)

```
>> Table(Det(VandermondeMatrix(Range(n))), {n, 1, 8})
{1,1,2,12,288,34560,24883200,125411328000}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of VandermondeMatrix](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/LinearAlgebra.java#L11742) 
