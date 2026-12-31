## Ceiling

```
Ceiling(expr)
```

> rounds `expr` up to an integer. 

```
Ceiling(expr, a)
```

> rounds `expr` up to a multiple of the positive number `a`. 


See:  
* [Wikipedia - Floor and ceiling functions](https://en.wikipedia.org/wiki/Floor_and_ceiling_functions)


### Examples

```
>> Ceiling(1/3)
1
 
>> Ceiling(-1/3)
0

>> Ceiling(1.2)    
2    
 
>> Ceiling(3/2)    
2    
```

For complex `expr`, take the ceiling of real and imaginary parts.  
 
```
>> Ceiling(1.3 + 0.7*I)    
2+I    

>> Ceiling(10.4, -1)    
10    
  
>> Ceiling(-10.4, -1)    
-11
```

The halves of the square numbers, rounded up: [OEIS - A000982](https://oeis.org/A000982)

```
>> Table(Ceiling(n^2/2), {n, 0, 20})
{0,1,2,5,8,13,18,25,32,41,50,61,72,85,98,113,128,145,162,181,200}
```

### Related terms 
[IntegerPart](IntegerPart.md), [Floor](Floor.md), [FractionalPart](FractionalPart.md), [Round](Round.md)






### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Ceiling](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/IntegerFunctions.java#L693) 
