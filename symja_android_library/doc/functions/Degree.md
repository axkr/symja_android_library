## Degree constant

```
Degree
```

> the constant `Degree` converts angles from degree to `Pi/180` radians.
 
See:
* [Wikipedia - Degree (angle)](http://en.wikipedia.org/wiki/Degree_(angle)) 
 
### Examples

```
>> Sin(30*Degree)
1/2
```

Degree has the value of Pi / 180
```
>> Degree == Pi / 180
True

>> Cos(Degree(x))
Cos(Degree(x))
 
>> N(Degree)    
0.017453292519943295   
```

The decimal digits of the constant, without the leading zero: [OEIS - A019685](https://oeis.org/A019685)

```
>> First(RealDigits(Degree, 10, 30))
{1,7,4,5,3,2,9,2,5,1,9,9,4,3,2,9,5,7,6,9,2,3,6,9,0,7,6,8,4,8}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Degree](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ConstantDefinitions.java#L1533) 
