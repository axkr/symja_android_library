## TreeScan

```
TreeScan(f, tree)
```

> applies `f` to the data of every node of `tree` and returns `Null`.

```
TreeScan(f, tree, levelspec)
```

> applies `f` only on the given levels.

The subtrees are visited in post-order: the children from left to right before their parent.

A level specification `n` means the levels `1` to `n`, `{n}` the level `n` only, and `{n1, n2}` the levels `n1` to `n2`. The root is on level `0`; a negative level counts from the bottom, the leaves are on level `-1`.

### Examples

```
>> Module({s = {}}, TreeScan(AppendTo(s, #) &, Tree(r, {u, Tree(v, {w})})); s)
{u,w,v,r}
```

### Related terms 
[Tree](Tree.md), [TreeQ](TreeQ.md), [TreeData](TreeData.md), [TreeChildren](TreeChildren.md), [TreeLevel](TreeLevel.md), [TreeMap](TreeMap.md), [ExpressionTree](ExpressionTree.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of TreeScan](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/TreeFunctions.java#L616)
