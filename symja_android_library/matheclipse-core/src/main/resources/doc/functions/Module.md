## Module

```
Module({list_of_local_variables}, expr )
```

> evaluates `expr` for the `list_of_local_variables` by renaming local variables.

### Examples

Print `11` to the console and return `10`:

```
>> xm=10;Module({xm=xm}, xm=xm+1;Print(xm));xm
10
```

A local variable defined with `:=` evaluates its value each time it is read:

```
>> c=0;Module({m := ++c}, {m, m})
{1,2}
```

The Lucas-Lehmer sequence, which is used to test Mersenne numbers for primality, computed with a local variable: [OEIS - A003010](https://oeis.org/A003010)

```
>> Module({s = 4}, Prepend(Table(s = s^2 - 2, {5}), 4))
{4,14,194,37634,1416317954,2005956546822746114}
```

### Related terms 
[Block](Block.md), [With](With.md) 

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Module](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/Programming.java#L2026)
