## TreeCases

```
TreeCases(tree, pattern)
```

> gives the subtrees whose data matches `pattern`.

```
TreeCases(tree, pattern, levelspec)
```

> looks only on the given levels.

The subtrees are visited in post-order: the children from left to right before their parent.

A level specification `n` means the levels `1` to `n`, `{n}` the level `n` only, and `{n1, n2}` the levels `n1` to `n2`. The root is on level `0`; a negative level counts from the bottom, the leaves are on level `-1`.

### Examples

```
>> TreeCases(Tree(1, {x, Tree(2, {y})}), _Integer)
{Tree(2,{Tree(y,None)}),Tree(1,{Tree(x,None),Tree(2,{Tree(y,None)})})}
```

### Related terms 
[Tree](Tree.md), [TreeQ](TreeQ.md), [TreeData](TreeData.md), [TreeChildren](TreeChildren.md), [TreeLevel](TreeLevel.md), [TreeMap](TreeMap.md), [ExpressionTree](ExpressionTree.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of TreeCases](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/TreeFunctions.java#L532)
