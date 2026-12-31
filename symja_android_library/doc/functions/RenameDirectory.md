## RenameDirectory

```
RenameDirectory(dir1, dir2)
```

> moves the directory `dir1` with its contents to `dir2` and returns the new name. If `dir2` exists already, or `dir1` does not exist, the result is `$Failed` with a message.

### Examples

```
>> CreateDirectory("one");FileNameTake(RenameDirectory("one", "two"))
two
```

### Related terms 
`RenameFile`, `CreateDirectory`, [DeleteDirectory](DeleteDirectory.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of RenameDirectory](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/FileSystemFunctions.java#L742)
