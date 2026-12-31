## Until

```
Until(test, body)
```

> evaluates `body` and then `test`, repeatedly, until `test` gives `True`. `body` is evaluated at least once.
 
```
Until(test)
```

> evaluates `test` until it gives `True`.

### Examples

```
>> i = 0; Until(i > 3, i++); i
4

>> i = 10; Until(i > 3, i++); i
11

>> n = 100; Until(n == 1, n = If(EvenQ(n), n/2, 3*n + 1)); n
1
```

### Related terms 
[Break](Break.md), [Continue](Continue.md), [Do](Do.md), [For](For.md), [While](While.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Until](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/Programming.java#L4355)
