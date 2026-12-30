## TreeMap

```
TreeMap(f, tree)
```

> applies `f` to the data of every node of `tree`.

```
TreeMap(f, tree, levelspec)
```

> applies `f` only on the given levels.

```
TreeMap(f)
```

> is the operator form.

A level specification `n` means the levels `1` to `n`, `{n}` the level `n` only, and `{n1, n2}` the levels `n1` to `n2`. The root is on level `0`; a negative level counts from the bottom, the leaves are on level `-1`.

### Examples

```
>> TreeMap(f, Tree(r, {u, Tree(v, {w})}))
Tree(f(r),{Tree(f(u),None),Tree(f(v),{Tree(f(w),None)})})

>> TreeMap(f, Tree(r, {u, Tree(v, {w})}), {1})
Tree(r,{Tree(f(u),None),Tree(f(v),{Tree(w,None)})})
```

### Related terms 
[Tree](Tree.md), [TreeQ](TreeQ.md), [TreeData](TreeData.md), [TreeChildren](TreeChildren.md), [TreeLevel](TreeLevel.md), [ExpressionTree](ExpressionTree.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of TreeMap](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/TreeFunctions.java#L572)
