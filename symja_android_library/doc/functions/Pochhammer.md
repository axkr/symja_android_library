## Pochhammer

```
Pochhammer(a, n)
```

> returns the pochhammer symbol for a rational number `a` and an integer number `n`.

See
* [Wikipedia - Falling and rising factorials](https://en.wikipedia.org/wiki/Falling_and_rising_factorials)

### Examples

```
>> Pochhammer(4, 8)
6652800
```

The products of the `n` numbers from `n` to `2*n - 1`: [OEIS - A000407](https://oeis.org/A000407)

```
>> Table(Pochhammer(n, n), {n, 1, 10})
{1,6,60,840,15120,332640,8648640,259459200,8821612800,335221286400}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Pochhammer](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/Arithmetic.java#L4031) 
