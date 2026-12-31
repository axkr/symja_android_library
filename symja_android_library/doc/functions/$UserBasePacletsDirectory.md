## $UserBasePacletsDirectory

```
$UserBasePacletsDirectory
```

> gives the directory for paclets of the current user: the directory `Paclets` in `$UserBaseDirectory`.

In a sandboxed session the symbol has no value.

### Examples

```
>> FileNameTake($UserBasePacletsDirectory)
Paclets
```

### Related terms
`$UserBaseDirectory`, [$BasePacletsDirectory]($BasePacletsDirectory.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of $UserBasePacletsDirectory](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ConstantDefinitions.java#L1118)
