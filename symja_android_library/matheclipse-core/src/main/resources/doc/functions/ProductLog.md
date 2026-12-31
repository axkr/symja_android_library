## ProductLog

```
ProductLog(z)
```

> returns the value of the Lambert W function at `z`.
 
See
* [Wikipedia - Lambert W function](https://en.wikipedia.org/wiki/Lambert_W_function)
* [Wikipedia - Omega constant](https://en.wikipedia.org/wiki/Omega_constant)
* [Fungrim - Lambert W function](http://fungrim.org/topic/Lambert_W-function/)

### Examples

The defining equation:

```
>> z == ProductLog(z) * E ^ ProductLog(z)
True
```

Some special values:  
  
```
>> ProductLog(0)
0

>> ProductLog(E)
1
```

The decimal digits of the solution of `x*E^x == 1`: [OEIS - A030178](https://oeis.org/A030178)

```
>> First(RealDigits(ProductLog(1), 10, 30))
{5,6,7,1,4,3,2,9,0,4,0,9,7,8,3,8,7,2,9,9,9,9,6,8,6,6,2,2,1,0}
```

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ProductLog](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/SpecialFunctions.java#L3683) 

* [Rule definitions of ProductLog](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/rules/ProductLogRules.m) 
