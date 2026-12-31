## GetEnvironment

```
GetEnvironment()
GetEnvironment("var")
GetEnvironment({"var1", "var2", ...})
```

> gives the environment variables of the process as rules `"var" -> "value"`. A variable which is not set gives `"var" -> None`. The changes made with `SetEnvironment` in this session are included.

### Examples

```
>> SetEnvironment("SYMJA_IO_TEST" -> "on");

>> GetEnvironment({"SYMJA_IO_TEST", "SYMJA_IO_UNSET"})
{SYMJA_IO_TEST->on,SYMJA_IO_UNSET->None}
```

### Related terms 
[SetEnvironment](SetEnvironment.md), `Environment`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of GetEnvironment](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/FileSystemFunctions.java#L658)
