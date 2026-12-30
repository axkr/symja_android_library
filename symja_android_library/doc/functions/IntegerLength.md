## IntegerLength

```
IntegerLength(x)
```

> returns the number of decimal digits in an integer. The sign is not counted.

```
IntegerLength(x, b)
```

> counts the digits of `x` when it is written in base `b`.

See
* [Wikipedia - Radix](https://en.wikipedia.org/wiki/Radix)

### Examples

```
>> IntegerLength(123456)
6
 
>> IntegerLength(10^10000)
10001
 
>> IntegerLength(-10^1000)
1001
```

`IntegerLength` with base `2`:

```
>> IntegerLength(8, 2)
4
```

Check that `IntegerLength` is correct for the first 100 powers of 10:

```
>> IntegerLength /@ (10 ^ Range(100)) == Range(2, 101)
True
```

The base must be greater than `1`:

```
>> IntegerLength(3, -2)
IntegerLength(3, -2)
```
 
'0' is a special case:

```
>> IntegerLength(0)
0
 
>> IntegerLength /@ (10 ^ Range(100) - 1) == Range(1, 100)
True
```






### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of IntegerLength](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/IntegerFunctions.java#L1297) 
