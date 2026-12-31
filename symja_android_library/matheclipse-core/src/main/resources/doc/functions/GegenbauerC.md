## GegenbauerC

```
GegenbauerC(n, a, x)
```

> returns the GegenbauerC polynomial.


See:  
* [Wikipedia - Gegenbauer polynomials](https://en.wikipedia.org/wiki/Gegenbauer_polynomials)

### Examples

```   
>> GegenbauerC(2,a,z) 
-a+2*a*(1+a)*z^2
				
>> GegenbauerC(8, z)    
1/4-8*z^2+40*z^4-64*z^6+32*z^8
 
>> GegenbauerC(3, 1 + I)
-22/3+I*10/3
```

The values for the parameter `2` at `1` are the tetrahedral numbers: [OEIS - A000292](https://oeis.org/A000292)

```
>> Table(GegenbauerC(n, 2, 1), {n, 0, 14})
{1,4,10,20,35,56,84,120,165,220,286,364,455,560,680}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of GegenbauerC](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/HypergeometricFunctions.java#L811) 
