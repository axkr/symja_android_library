## $LaunchDirectory

```
$LaunchDirectory
```

> gives the directory Symja was launched from.

In a sandboxed session the symbol has no value.

### Examples

```
>> StringQ($LaunchDirectory)
True
```

### Related terms
[$InitialDirectory]($InitialDirectory.md), `$InstallationDirectory`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of $LaunchDirectory](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ConstantDefinitions.java#L1118)
