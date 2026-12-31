## $UserAddOnsDirectory

```
$UserAddOnsDirectory
```

> gives the directory for add-ons of the current user.

It is the same directory as `$UserBaseDirectory`. In a sandboxed session the symbol has no value.

### Examples

```
>> $UserAddOnsDirectory == $UserBaseDirectory
True
```

### Related terms
`$UserBaseDirectory`, [$AddOnsDirectory]($AddOnsDirectory.md), [$UserBasePacletsDirectory]($UserBasePacletsDirectory.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of $UserAddOnsDirectory](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ConstantDefinitions.java#L1118)
