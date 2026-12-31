## Maximize

```
Maximize(unary-function, variable) 
```

> returns the maximum of the unary function for the given `variable`.
	
See
* [Wikipedia - Derivative test](https://en.wikipedia.org/wiki/Derivative_test)
	
### Examples
 
```
>> Maximize(-x^4-7*x^3+2*x^2 - 42,x) 
{1/512*(57947+3535*Sqrt(505)),{x->1/8*(-21-Sqrt(505))}}
```
				
The maximum of `x^2/(1+E^x)` between its ends:

```
>> Maximize({x^2/(1+E^x), x>0}, x)
{(2+ProductLog(2/E^2))^2/(1+E^(2+ProductLog(2/E^2))),{x->2+ProductLog(2/E^2)}}
```

Print a message if no maximum can be found

```
>> Maximize(x^4+7*x^3-2*x^2 + 42, x) 
{Infinity,{x->-Infinity}}
```

A polynomial in `Sin(n*x)` and `Cos(n*x)`:

```
>> Maximize(Cos(2*x)-Cos(x), x)
{2,{x->Pi}}

>> MaxValue(Sin(x)+Cos(3*x), x)
Root(-64+2944*#1^2-3402*#1^4+729*#1^6&,6,0)
```

### Option

```
Maximize(..., Method -> "ORTools")
```

> solves a linear problem with the Glop simplex solver of OR-Tools, over the `Integers` with its branch and bound. It needs the module `matheclipse-or-tools`; without it the default method is used.

### Related terms 
[Minimize](Minimize.md) 

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of Maximize](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/Maximize.java#L83)
