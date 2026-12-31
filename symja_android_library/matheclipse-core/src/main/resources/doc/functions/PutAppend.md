## PutAppend

```
PutAppend(expr1, expr2, ..., "file")
```

> appends the expressions to the end of the file `file`, one per line. `Get("file")` reads them back and returns the last one.

### Examples

```
>> Put(a+b, "put.m");PutAppend(c^3, "put.m");PutAppend({7}, "put.m");

>> ReadString("put.m")
a+b
c^3
{7}
```

### Related terms 
`Put`, [Get](Get.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of PutAppend](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/FileFunctions.java#L1502)
