## N

```
N(expr)
```

> gives the numerical value of `expr`. A number with a precision of its own becomes a machine number, too.  


```
N(expr, precision)
```

> evaluates `expr` numerically with a precision of `prec` digits.  


An exact `expr` is evaluated with more digits than `precision`, where its evaluation loses digits: the difference of nearly equal numbers, or a periodic function of a large argument. At most 50 digits are added; if they are not enough, the message `N::meprec` is printed. An inexact number in `expr` keeps the digits it has.

**Note**: the upper case identifier `N` is different from the lower case identifier `n`.
 
### Examples 

``` 
>> N(Pi)
3.14159

>> N(Pi, 50)
3.1415926535897932384626433832795028841971693993751

>> N(1/7)
0.142857

>> N(1/7, 5)
0.14286

>> N(Exp(Pi*Sqrt(163))-262537412640768744, 30)
-0.000000000000749927402801814311120646143663
```
 
### Related terms 
[EvalF](EvalF.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of N](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/N.java#L85)
