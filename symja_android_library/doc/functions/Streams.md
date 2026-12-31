## Streams

```
Streams()
Streams("name")
```

> gives the standard output stream, the message stream `"stderr"` and every stream opened in this session which is not closed yet; `Streams("name")` gives those with the name `name`.

### Examples

```
>> Streams("stdout") // Length
1
```

### Related terms 
`OpenRead`, [OpenWrite](OpenWrite.md), [StringToStream](StringToStream.md), [Close](Close.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Streams](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/FileFunctions.java#L2362)
