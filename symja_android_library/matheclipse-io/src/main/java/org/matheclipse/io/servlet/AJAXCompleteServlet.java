package org.matheclipse.io.servlet;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;
import org.matheclipse.core.convert.AST2Expr;
import org.matheclipse.core.expression.BuiltinUsage;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Completes the name a notebook cell is typing to the names of the built-in symbols, the values of
 * {@link AST2Expr#PREDEFINED_SYMBOLS_MAP}. <code>GET /ajax/complete/?prefix=Integ</code> answers
 *
 * <pre>
 * {"prefix":"Integ","completions":[{"name":"Integer","usage":"..."},{"name":"IntegerDigits",...},...]}
 * </pre>
 *
 * The prefix is matched ignoring case, since relaxed syntax reads <code>integrate</code> as
 * <code>Integrate</code>; a name which starts with the prefix as written comes first. The usage is
 * the short hint of {@link BuiltinUsage}, empty if there is none.
 */
public class AJAXCompleteServlet extends HttpServlet {

  private static final long serialVersionUID = 3502163917650834729L;

  /** The most names one answer lists. */
  static final int MAX_COMPLETIONS = 25;

  /** The longest prefix which is looked up. */
  private static final int MAX_PREFIX_LENGTH = 64;

  /** The lower case names in ascending order, and the names they stand for, at the same index. */
  private static volatile String[][] sortedNames;

  @Override
  public void doGet(HttpServletRequest req, HttpServletResponse res) throws IOException {
    doPost(req, res);
  }

  @Override
  protected void doPost(HttpServletRequest req, HttpServletResponse res) throws IOException {
    res.setContentType("application/json; charset=UTF-8");
    res.setCharacterEncoding("UTF-8");
    res.setHeader("Cache-Control", "no-cache");
    String prefix = req.getParameter("prefix");
    res.getWriter().print(toJSON(prefix == null ? "" : prefix));
  }

  /** The JSON answer for <code>prefix</code>. */
  static String toJSON(String prefix) {
    ObjectNode json = JSONBuilder.JSON_OBJECT_MAPPER.createObjectNode();
    json.put("prefix", prefix);
    ArrayNode completions = json.putArray("completions");
    for (String name : complete(prefix, MAX_COMPLETIONS)) {
      ObjectNode completion = completions.addObject();
      completion.put("name", name);
      completion.put("usage", BuiltinUsage.summaryText(name));
    }
    return json.toString();
  }

  /**
   * The names of built-in symbols which start with <code>prefix</code>, ignoring case. Those which
   * start with it as written come first, each group in alphabetical order.
   *
   * @param prefix the start of a name: letters, digits and <code>$</code>
   * @param max the most names to return
   * @return an empty list if <code>prefix</code> is empty or no start of a symbol name
   */
  static List<String> complete(String prefix, int max) {
    List<String> result = new ArrayList<String>();
    if (prefix.isEmpty() || prefix.length() > MAX_PREFIX_LENGTH
        || !prefix.matches("[$A-Za-z][$A-Za-z0-9]*")) {
      return result;
    }
    String[][] names = sortedNames();
    String lowerPrefix = prefix.toLowerCase(Locale.ENGLISH);
    int start = Arrays.binarySearch(names[0], lowerPrefix);
    if (start < 0) {
      start = -start - 1;
    }
    List<String> otherCase = new ArrayList<String>();
    for (int i = start; i < names[0].length && names[0][i].startsWith(lowerPrefix); i++) {
      String name = names[1][i];
      (name.startsWith(prefix) ? result : otherCase).add(name);
    }
    result.addAll(otherCase);
    return result.size() > max ? new ArrayList<String>(result.subList(0, max)) : result;
  }

  private static String[][] sortedNames() {
    String[][] names = sortedNames;
    if (names == null) {
      synchronized (AJAXCompleteServlet.class) {
        names = sortedNames;
        if (names == null) {
          // a lower case key of the map may stand for an alias; the names are its values
          TreeMap<String, String> byLowerCase = new TreeMap<String, String>();
          for (String name : AST2Expr.PREDEFINED_SYMBOLS_MAP.values()) {
            byLowerCase.putIfAbsent(name.toLowerCase(Locale.ENGLISH), name);
          }
          names = new String[][] {byLowerCase.keySet().toArray(new String[0]),
              byLowerCase.values().toArray(new String[0])};
          if (names[0].length > 0) {
            sortedNames = names;
          }
        }
      }
    }
    return names;
  }
}
