package org.matheclipse.io.servlet;

import java.io.IOException;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.BuiltinUsage;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.form.Documentation;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * The result of <code>?symbol</code> (<code>Information(symbol, LongForm-&gt;False)</code>) and
 * <code>??symbol</code> (<code>Information(symbol)</code>) as an HTML box for the notebook:
 *
 * <ul>
 * <li>a header <i>Symbol</i>, with a link to the documentation page of a built-in function,
 * <li>the usage of the symbol, or its full name if it has none,
 * <li>a part which opens and closes: the documentation link, the attributes and the definitions of
 * the symbol, and its full name. It is open for <code>??symbol</code> and for a symbol of the
 * user, closed for <code>?builtin</code>.
 * </ul>
 *
 * The box is plain HTML with a <code>&lt;details&gt;</code> element, so it needs no script.
 */
public final class InformationBox {

  /** The base URL of the documentation pages of the built-in functions. */
  static final String FUNCTIONS_DOC_URL = Documentation.GITHUB
      + "axkr/symja_android_library/blob/master/symja_android_library/doc/functions/";

  private InformationBox() {}

  /**
   * The <code>Information</code> call whose result a cell shows, as a box: the expression itself or
   * the last expression of a <code>CompoundExpression</code>, as in <code>f(x_):=x^2; ?f</code>.
   *
   * @return <code>null</code> if the cell doesn't end with <code>Information</code> of one symbol
   */
  static IAST informationCall(IExpr inExpr) {
    IExpr last = inExpr.isAST(S.CompoundExpression) && inExpr.argSize() > 0 //
        ? ((IAST) inExpr).last()
        : inExpr;
    if (!last.isAST(S.Information) || (last.argSize() != 1 && last.argSize() != 2)) {
      return null;
    }
    IAST information = (IAST) last;
    if (!information.arg1().isSymbol() && !information.arg1().isString()) {
      return null;
    }
    if (information.argSize() == 2 && !isLongFormFalse(information.arg2())) {
      return null;
    }
    return information;
  }

  private static boolean isLongFormFalse(IExpr option) {
    return option.isRuleAST() && option.first() == S.LongForm && option.second().isFalse();
  }

  /**
   * The HTML box of <code>information</code>, see {@link #informationCall(IExpr)}.
   *
   * @return <code>null</code> if the argument doesn't name a symbol
   */
  static String toHTML(IAST information, EvalEngine engine) {
    IExpr arg1 = information.arg1();
    ISymbol symbol;
    if (arg1.isSymbol()) {
      symbol = (ISymbol) arg1;
    } else {
      String name = arg1.toString();
      if (name.isEmpty() || name.indexOf('*') >= 0 || name.indexOf('@') >= 0) {
        return null;
      }
      symbol = F.symbol(name, engine);
    }
    boolean longForm = information.argSize() == 1;
    boolean builtin = symbol instanceof IBuiltInSymbol;
    // the internal name of a built-in symbol is lower case in relaxed syntax: Cos is cos
    String name = builtin ? symbol.toString() : symbol.getSymbolName();
    String fullName = symbol.getContext().completeContextName() + name;
    String docURL = builtin ? documentationURL(name) : null;

    StringBuilder html = new StringBuilder(512);
    html.append("<div class=\"symja-information\">");
    html.append("<div class=\"symja-information-header\"><span>Symbol</span>");
    if (docURL != null) {
      html.append("<a class=\"symja-information-icon\" target=\"_blank\" rel=\"noopener\" href=\"")
          .append(escape(docURL)).append("\" title=\"Documentation\">i</a>");
    }
    html.append("</div>");

    // a variable of a usage hint is written $expr$
    html.append("<div class=\"symja-information-usage\">")
        .append(escape(usage(symbol, name, fullName)).replaceAll("\\$([^$\\s]+)\\$", "<i>$1</i>"))
        .append("</div>");

    html.append(longForm || !builtin ? "<details open>" : "<details>");
    html.append("<summary></summary><table class=\"symja-information-details\">");
    if (docURL != null) {
      row(html, "Documentation", "<a target=\"_blank\" rel=\"noopener\" href=\"" + escape(docURL)
          + "\">Web »</a>");
    }
    IExpr attributes = engine.evaluate(F.Attributes(symbol));
    if (attributes.isList() && attributes.argSize() > 0) {
      row(html, "Attributes", escape(attributes.toString()));
    }
    String definitions = builtin ? "" : definitions(symbol);
    if (!definitions.isEmpty()) {
      html.append("<tr><td colspan=\"2\" class=\"symja-information-definitions\">")
          .append("<div class=\"symja-information-label\">Definitions</div><pre>")
          .append(escape(definitions)).append("</pre></td></tr>");
    }
    row(html, "Full Name", escape(fullName));
    html.append("</table></details></div>");
    return html.toString();
  }

  /**
   * The usage message of the symbol, the short hint of a built-in function from
   * {@link BuiltinUsage}, or the full name.
   */
  private static String usage(ISymbol symbol, String name, String fullName) {
    IExpr usage = symbol.evalMessage("usage");
    if (usage.isPresent()) {
      return usage.toString();
    }
    if (symbol instanceof IBuiltInSymbol) {
      String summary = BuiltinUsage.summaryText((IBuiltInSymbol) symbol);
      if (!summary.isEmpty()) {
        return name + " - " + summary;
      }
    }
    return fullName;
  }

  private static String definitions(ISymbol symbol) {
    try {
      String definitions = symbol.definitionToString();
      return definitions == null ? "" : definitions.trim();
    } catch (IOException ioe) {
      return "";
    }
  }

  /** The documentation page of the built-in function, or <code>null</code> if there is none. */
  private static String documentationURL(String name) {
    ClassLoader classLoader = Documentation.class.getClassLoader();
    if (classLoader.getResource(Documentation.buildFunctionFilename(name)) == null) {
      return null;
    }
    return FUNCTIONS_DOC_URL + name + ".md";
  }

  private static void row(StringBuilder html, String label, String valueHTML) {
    html.append("<tr><th>").append(label).append("</th><td>").append(valueHTML)
        .append("</td></tr>");
  }

  static String escape(String text) {
    StringBuilder buf = new StringBuilder(text.length() + 16);
    for (int i = 0; i < text.length(); i++) {
      char c = text.charAt(i);
      switch (c) {
        case '<':
          buf.append("&lt;");
          break;
        case '>':
          buf.append("&gt;");
          break;
        case '&':
          buf.append("&amp;");
          break;
        case '"':
          buf.append("&quot;");
          break;
        case '\'':
          buf.append("&#39;");
          break;
        default:
          buf.append(c);
      }
    }
    return buf.toString();
  }
}
