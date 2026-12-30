## MachineNumberQ

```
MachineNumberQ(expr)
```

> tests whether `expr` is an inexact number, real or complex, which is stored in machine precision.

### Examples

```
>> MachineNumberQ(3.14159265358979324)
False
 
>> MachineNumberQ(1.5 + 2.3*I)
True
 
>> MachineNumberQ(2.71828182845904524 + 3.14159265358979324*I)
False
 
>> MachineNumberQ(1.5 + 3.14159265358979324*I)    
True

>> MachineNumberQ(1.5 + 5 *I)
True    
```

### Github

* [Implementation of MachineNumberQ](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/expression/BuiltInSymbol.java#L3521) 
