## BitAnd

```
BitAnd(int1, int2, int3, ...)
```

> returns the bitwise `AND` of the integer numbers `int1, int2, int3, ...`
 
### Examples

```
>> Table(BitAnd(n,3), {n,-10,10})
{2,3,0,1,2,3,0,1,2,3,0,1,2,3,0,1,2,3,0,1,2}
```

The numbers from `1` with their last binary one removed: [OEIS - A129760](https://oeis.org/A129760)

```
>> Table(BitAnd(n, n - 1), {n, 1, 24})
{0,0,2,0,4,4,6,0,8,8,10,8,12,12,14,0,16,16,18,16,20,20,22,16}
```

The numbers without two adjacent ones in their binary digits: [OEIS - A003714](https://oeis.org/A003714)

```
>> Select(Range(0, 70), BitAnd(#, 2*#) == 0 &)
{0,1,2,4,5,8,9,10,16,17,18,20,21,32,33,34,36,37,40,41,42,64,65,66,68,69}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of BitAnd](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/IntegerFunctions.java#L346) 
