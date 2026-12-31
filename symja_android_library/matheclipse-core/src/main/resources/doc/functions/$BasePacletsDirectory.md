## $BasePacletsDirectory

```
$BasePacletsDirectory
```

> gives the directory for paclets of all users: the directory `Paclets` in `$BaseDirectory`.

In a sandboxed session the symbol has no value.

### Examples

```
>> FileNameTake($BasePacletsDirectory)
Paclets
```

### Related terms
`$BaseDirectory`, [$UserBasePacletsDirectory]($UserBasePacletsDirectory.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of $BasePacletsDirectory](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ConstantDefinitions.java#L1118)
