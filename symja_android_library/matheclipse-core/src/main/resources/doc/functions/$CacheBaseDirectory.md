## $CacheBaseDirectory

```
$CacheBaseDirectory
```

> gives the directory for cached data of the current user: the directory `Caches` in `$UserBaseDirectory`.

In a sandboxed session the symbol has no value.

### Examples

```
>> FileNameTake($CacheBaseDirectory)
Caches
```

### Related terms
`$UserBaseDirectory`, `$BaseDirectory`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of $CacheBaseDirectory](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ConstantDefinitions.java#L1118)
