## DeclarePackage

```
DeclarePackage("context`", {"name1", "name2", ...})
```

> puts the context on `$ContextPath` and loads its package with `Needs` when one of the symbols `name1, name2, ...` is used for the first time. If the package can't be loaded, the next input which uses one of the symbols tries it again.

### Examples

```
>> DeclarePackage("mypackage`", {"f", "g"})
mypackage`
```

### Related terms

[BeginPackage](BeginPackage.md), [Get](Get.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of DeclarePackage](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/FileFunctions.java#L227)
