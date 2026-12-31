## BitXor

```
BitXor(int1, int2, int3, ...)
```

> returns the bitwise `XOR` of the integer numbers `int1, int2, int3, ...`.


### Examples

```
>> Table(BitXor(n,3), {n,-10,10})
{-11,-12,-5,-6,-7,-8,-1,-2,-3,-4,3,2,1,0,7,6,5,4,11,10,9}
```

The Gray code of `n = 0, 1, 2, ...`: [OEIS - A003188](https://oeis.org/A003188)

```
>> Table(BitXor(n, Quotient(n, 2)), {n, 0, 20})
{0,1,3,2,6,7,5,4,12,13,15,14,10,11,9,8,24,25,27,26,30}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of BitXor](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/IntegerFunctions.java#L400) 
