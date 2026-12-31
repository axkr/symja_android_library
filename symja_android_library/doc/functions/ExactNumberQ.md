## ExactNumberQ
```
ExactNumberQ(expr)
```
> tests if an expression is an exact number, for example an integer or a fraction.

### Examples

```
>> ExactNumberQ(10)
True
 
>> ExactNumberQ(4.0)
False
 
>> ExactNumberQ(n)
False
 
>> ExactNumberQ(1+I)    
True

>> ExactNumberQ(1 + 1. * I)
False    
```

### Github

* [Implementation of ExactNumberQ](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/expression/BuiltInSymbol.java#L139) 
