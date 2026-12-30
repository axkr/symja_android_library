## Total

```
Total(list)
```

> adds all values in `list`.
 
```
Total(list, n)
```

> adds all values up to level `n`.

```
Total(list, {n})
```

> totals only the values at level `{n}`.

Machine numbers are added with compensated summation, which carries the rounding error of every addition along; real and imaginary parts are summed separately. Exact numbers are added exactly before they meet the machine sum. So `Total` can be more accurate than `Plus @@ list`, which adds the numbers one after the other: `Total({10^20, 0.5, -10^20})` is `0.5`, while `Plus @@ {10^20, 0.5, -10^20}` is `0.0`.
  

### Examples

```
>> Total({1, 2, 3})
6

>> Total({{1, 2, 3}, {4, 5, 6}, {7, 8 ,9}})
{12,15,18}

>> Total({{1, 2, 3}, {4, 5, 6}, {7, 8 ,9}}, 2)
45

>> Total({{1, 2, 3}, {4, 5, 6}, {7, 8 ,9}}, {2})
{6,15,24}

>> Total(Table(0.1, 10))
1.0

>> Total({10^20, 0.5, -10^20})
0.5
```

The sums of the values of Euler's totient function up to `n`: [OEIS - A002088](https://oeis.org/A002088)

```
>> Table(Total(EulerPhi(Range(n))), {n, 1, 14})
{1,2,4,6,10,12,18,22,28,32,42,46,58,64}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Total](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ListFunctions.java#L11062)
