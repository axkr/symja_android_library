## DeleteDirectory

```
DeleteDirectory(dir)
DeleteDirectory(dir, DeleteContents -> True)
```

> deletes the empty directory `dir`; with the option `DeleteContents -> True` the directory is deleted with all its contents. A directory which is not empty gives `$Failed` and the message `DeleteDirectory::dirne` without that option.

### Examples

```
>> CreateDirectory("full");Put(1, FileNameJoin({"full", "x.m"}));DeleteDirectory("full", DeleteContents -> True);DirectoryQ("full")
False
```

### Related terms 
`CreateDirectory`, [RenameDirectory](RenameDirectory.md), `DeleteFile`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of DeleteDirectory](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/FileSystemFunctions.java#L265)
