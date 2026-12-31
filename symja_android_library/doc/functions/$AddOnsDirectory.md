## $AddOnsDirectory

```
$AddOnsDirectory
```

> gives the directory for add-ons of all users of the computer.

It is the same directory as `$BaseDirectory`. Without a home directory the value is an empty string, and in a sandboxed session the symbol has no value.

### Examples

```
>> $AddOnsDirectory == $BaseDirectory
True
```

### Related terms
`$BaseDirectory`, [$UserAddOnsDirectory]($UserAddOnsDirectory.md), [$BasePacletsDirectory]($BasePacletsDirectory.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of $AddOnsDirectory](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ConstantDefinitions.java#L1118)
