## Floor

```
Floor(expr)
```

> rounds `expr` down to an integer. 

```
Floor(expr, a)
```

> rounds `expr` down to a multiple of the positive number `a`. 

See
* [Wikipedia - Floor and ceiling functions](https://en.wikipedia.org/wiki/Floor_and_ceiling_functions)

### Examples

```
>> Floor(1/3)
0

>> Floor(-1/3)
-1

>> Floor(10.4)    
10    
 
>> Floor(10/3)    
3    
 
>> Floor(10)    
10    
 
>> Floor(21, 2)    
20    
 
>> Floor(2.6, 0.5)    
2.5    
 
>> Floor(-10.4)    
-11    
```

For complex `expr`, take the floor of real an imaginary parts.

```
>> Floor(1.5 + 2.7*I)    
1+I*2   
```

For negative `a`, the smallest multiple of `a` greater than or equal to `expr` is returned.
   
```
>> Floor(10.4, -1)    
11    
 
>> Floor(-10.4, -1)    
-10    
```

The value of an exact expression is computed with as many digits as its integer part needs. `$MaxExtraPrecision` limits the additional digits if terms cancel.

```
>> Mod(Floor(10^400*Pi), 10^20)
13841469519415116094
```

The integer parts of the multiples of the golden ratio: [OEIS - A000201](https://oeis.org/A000201)

```
>> Table(Floor(n*GoldenRatio), {n, 1, 20})
{1,3,4,6,8,9,11,12,14,16,17,19,21,22,24,25,27,29,30,32}
```

The integer parts of the multiples of `Sqrt(2)`: [OEIS - A001951](https://oeis.org/A001951)

```
>> Table(Floor(n*Sqrt(2)), {n, 0, 20})
{0,1,2,4,5,7,8,9,11,12,14,15,16,18,19,21,22,24,25,26,28}
```

### Related terms 
[IntegerPart](IntegerPart.md), [Ceiling](Ceiling.md), [FractionalPart](FractionalPart.md), [Round](Round.md)






### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Floor](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/IntegerFunctions.java#L1235) 
