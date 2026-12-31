## Catalan 

```
Catalan
```

> Catalan's constant

See:
* [Wikipedia - Catalan's constant](http://en.wikipedia.org/wiki/Catalan%27s_constant)
* [Fungrim - Catalan's constant](http://fungrim.org/topic/Catalan's_constant/)

### Examples

```
>> N(Catalan)
0.915965594177219

>> PolyGamma(1,1/4)
8*Catalan+Pi^2
```

The decimal digits of the constant: [OEIS - A006752](https://oeis.org/A006752)

```
>> First(RealDigits(Catalan, 10, 30))
{9,1,5,9,6,5,5,9,4,1,7,7,2,1,9,0,1,5,0,5,4,6,0,3,5,1,4,9,3,2}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Catalan](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ConstantDefinitions.java#L1408) 
