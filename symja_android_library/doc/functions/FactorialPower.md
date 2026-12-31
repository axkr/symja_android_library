## FactorialPower

```
FactorialPower(v, n)
```

> The `FactorialPower` implements the falling factorial. The falling factorial (sometimes called the descending factorial, falling sequential product, or lower factorial) is defined as the polynomial `v*(v-1)*(v-2)*...*(v-n+1)`.

See 
* [Wikipedia - Falling and rising factorials](https://en.wikipedia.org/wiki/Falling_and_rising_factorials)
 
### Examples

```
>> FactorialPower(v,4) // FunctionExpand 
(-3+v)*(-2+v)*(-1+v)*v
```

The number of ways to arrange `k` of `n` objects in a row, for `k` from `0` to `n`: [OEIS - A008279](https://oeis.org/A008279)

```
>> Flatten(Table(FactorialPower(n, k), {n, 0, 6}, {k, 0, n}))
{1,1,1,1,2,2,1,3,6,6,1,4,12,24,24,1,5,20,60,120,120,1,6,30,120,360,720,720}
```

### Implementation status

* &#x1F9EA; - experimental

### Github

* [Implementation of FactorialPower](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberTheory.java#L3400) 
