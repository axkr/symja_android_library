## FindFile

```
FindFile("name")
```

> gives the absolute name of the file `name`, searched in the current directory and then in the directories of `$Path`. A context name `"ctx`"` is looked up as `Needs` looks it up. A file which is not found gives `$Failed`.

### Examples

```
>> FindFile("missing.m")
$Failed
```

### Related terms 
[Get](Get.md), `Needs`, [FileNames](FileNames.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of FindFile](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/FileSystemFunctions.java#L589)
