## $InitialDirectory

```
$InitialDirectory
```

> gives the working directory at the time Symja was started.

A later `SetDirectory` changes `Directory()`, but not `$InitialDirectory`. In a sandboxed session the symbol has no value.

### Examples

```
>> $InitialDirectory == Directory()
True
```

### Related terms
`Directory`, `SetDirectory`, [$LaunchDirectory]($LaunchDirectory.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of $InitialDirectory](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ConstantDefinitions.java#L1118)
