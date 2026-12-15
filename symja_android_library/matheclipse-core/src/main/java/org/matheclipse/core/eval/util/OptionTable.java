package org.matheclipse.core.eval.util;

import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.parser.client.ParserConfig;

/**
 * The names of the options which a built-in function declares in its <code>setUp</code> method, in
 * the declared order. The table holds the names only: the default values are the rules of
 * <code>Options(symbol)</code>, which <code>SetOptions</code> changes.
 *
 * <p>
 * The tables of all built-in functions are kept in one array indexed by the id of the function
 * ({@link ISymbol#ordinal()}). Inside a table the ids of the option names are sorted, so that a
 * name is found by comparing <code>int</code> values. A function or an option name without an id
 * (a symbol of another context, a string) is looked up by identity or by its name.
 */
public final class OptionTable {

  /** A name is searched linearly in tables up to this size. */
  private static final int LINEAR_SIZE = 8;

  /** The tables of the functions with an id, indexed by the id. */
  private static volatile OptionTable[] tables = new OptionTable[ID.Zeta + 256];

  /** The tables of the functions without an id. */
  private static final Map<ISymbol, OptionTable> OTHER_TABLES =
      Collections.synchronizedMap(new IdentityHashMap<>());

  /** The option names in the declared order. */
  private final IExpr[] names;

  /** The ids of the names which have one, sorted. */
  private final int[] ids;

  /** <code>positions[i]</code> is the position in {@link #names} of the name <code>ids[i]</code>. */
  private final int[] positions;

  /** The positions in {@link #names} of the names without an id. */
  private final int[] otherPositions;

  private OptionTable(IExpr[] names) {
    this.names = names;
    int withId = 0;
    for (IExpr name : names) {
      if (id(name) >= 0) {
        withId++;
      }
    }
    // the id in the upper half and the position in the lower half sort by the id
    long[] keys = new long[withId];
    otherPositions = new int[names.length - withId];
    int k = 0;
    int other = 0;
    for (int i = 0; i < names.length; i++) {
      int id = id(names[i]);
      if (id >= 0) {
        keys[k++] = ((long) id << 32) | i;
      } else {
        otherPositions[other++] = i;
      }
    }
    Arrays.sort(keys);
    ids = new int[withId];
    positions = new int[withId];
    for (int i = 0; i < withId; i++) {
      ids[i] = (int) (keys[i] >>> 32);
      positions[i] = (int) keys[i];
    }
  }

  private static int id(IExpr name) {
    return name.isSymbol() ? ((ISymbol) name).ordinal() : ID.UNKNOWN;
  }

  /**
   * Store the option names of <code>listOfRules</code> as the table of <code>head</code>.
   *
   * @param head the function which declares the options
   * @param listOfRules the default options <code>{name1 -&gt; value1, name2 :&gt; value2, ...}</code>
   */
  public static void register(ISymbol head, IAST listOfRules) {
    IExpr[] names = new IExpr[listOfRules.argSize()];
    int size = 0;
    for (int i = 1; i < listOfRules.size(); i++) {
      IExpr rule = listOfRules.get(i);
      if (rule.isRuleAST()) {
        names[size++] = rule.first();
      }
    }
    OptionTable table = new OptionTable(size == names.length ? names : Arrays.copyOf(names, size));
    int id = head.ordinal();
    if (id < 0) {
      OTHER_TABLES.put(head, table);
      return;
    }
    synchronized (OptionTable.class) {
      OptionTable[] current = tables;
      if (id >= current.length) {
        current = Arrays.copyOf(current, id + 256);
      }
      current[id] = table;
      tables = current;
    }
  }

  /**
   * The table of the options which the built-in function <code>head</code> declares.
   *
   * @return <code>null</code> if <code>head</code> declares no options in its <code>setUp</code>
   *         method
   */
  public static OptionTable of(ISymbol head) {
    int id = head.ordinal();
    if (id < 0) {
      return OTHER_TABLES.get(head);
    }
    OptionTable[] current = tables;
    return id < current.length ? current[id] : null;
  }

  /**
   * The position of the option <code>name</code> in the declared order.
   *
   * @param name a symbol, or a string which is the name of a declared symbol
   * @return <code>-1</code> if the function declares no such option
   */
  public int indexOf(IExpr name) {
    if (name.isSymbol()) {
      int id = ((ISymbol) name).ordinal();
      if (id >= 0) {
        if (ids.length <= LINEAR_SIZE) {
          for (int i = 0; i < ids.length; i++) {
            if (ids[i] == id) {
              return positions[i];
            }
          }
          return -1;
        }
        int found = Arrays.binarySearch(ids, id);
        return found >= 0 ? positions[found] : -1;
      }
    } else if (name.isString()) {
      String optionName = name.toString();
      for (int i = 0; i < names.length; i++) {
        // the stored name of a built-in symbol is in lower case where names ignore the case
        if (names[i].isSymbol()
            ? (ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS
                ? ((ISymbol) names[i]).getSymbolName().equalsIgnoreCase(optionName)
                : ((ISymbol) names[i]).getSymbolName().equals(optionName))
            : names[i].equals(name)) {
          return i;
        }
      }
      return -1;
    }
    for (int position : otherPositions) {
      if (names[position].equals(name)) {
        return position;
      }
    }
    return -1;
  }

  /** Whether the function declares the option <code>name</code>, a symbol or a string. */
  /**
   * Whether <code>name</code> names the option <code>optionSymbol</code>: the symbol itself, or a
   * string with the name of the symbol.
   */
  public static boolean isName(ISymbol optionSymbol, IExpr name) {
    if (optionSymbol.equals(name)) {
      return true;
    }
    if (name.isString()) {
      String symbolName = optionSymbol.getSymbolName();
      return ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS
          ? symbolName.equalsIgnoreCase(name.toString())
          : symbolName.equals(name.toString());
    }
    return false;
  }

  public boolean contains(IExpr name) {
    return indexOf(name) >= 0;
  }

  /**
   * Print the message for an unknown option for the first rule in the arguments of
   * <code>ast</code> from <code>from</code> on whose name is none of the options which the head of
   * <code>ast</code> declares. A rule may stand in a list of rules. An argument which is no option
   * is left to the caller.
   *
   * @return <code>true</code> if the message was printed; <code>false</code> also if the head
   *         declares no options
   */
  public static boolean reportUnknownOption(IAST ast, int from, EvalEngine engine) {
    final ISymbol head = ast.topHead();
    final OptionTable table = of(head);
    if (table == null) {
      return false;
    }
    for (int i = from; i < ast.size(); i++) {
      IExpr arg = ast.get(i);
      IExpr unknown = null;
      if (arg.isRuleAST()) {
        unknown = table.contains(arg.first()) ? null : arg;
      } else if (arg.isList()) {
        for (IExpr rule : (IAST) arg) {
          if (rule.isRuleAST() && !table.contains(rule.first())) {
            unknown = rule;
            break;
          }
        }
      }
      if (unknown != null) {
        Errors.printUnknownOption(head, unknown, ast, engine);
        return true;
      }
    }
    return false;
  }

  /**
   * Check that the arguments of <code>ast</code> from <code>from</code> on are options which the
   * head of <code>ast</code> declares: rules or lists of rules. The first argument which is no
   * option, or else the first option with an unknown name, is reported with a message.
   *
   * @return <code>false</code> if a message was printed
   */
  public static boolean checkOptions(IAST ast, int from, EvalEngine engine) {
    for (int i = from; i < ast.size(); i++) {
      IExpr arg = ast.get(i);
      if (!arg.isRuleAST() && !(arg.isList() && ((IAST) arg).forAll(x -> x.isRuleAST()))) {
        Errors.printNonOption(ast.topHead(), ast, i, from - 1, engine);
        return false;
      }
    }
    return !reportUnknownOption(ast, from, engine);
  }

  /** The name of the option at <code>position</code> of the declared order, from 0. */
  public IExpr name(int position) {
    return names[position];
  }

  /** The number of declared options. */
  public int size() {
    return names.length;
  }
}
