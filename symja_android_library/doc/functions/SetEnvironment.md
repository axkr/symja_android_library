## SetEnvironment

```
SetEnvironment("var" -> "value")
SetEnvironment({"var1" -> "value1", ...})
```

> sets environment variables for this session; the value `None` removes a variable. A Java process cannot change its own environment, so the changes are seen by `Environment` and `GetEnvironment` of this session only.

### Examples

```
>> SetEnvironment("SYMJA_IO_TEST" -> "on");Environment("SYMJA_IO_TEST")
on

>> SetEnvironment("SYMJA_IO_TEST" -> None);GetEnvironment("SYMJA_IO_TEST")
SYMJA_IO_TEST->None
```

### Related terms 
[GetEnvironment](GetEnvironment.md), `Environment`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of SetEnvironment](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/FileSystemFunctions.java#L709)
