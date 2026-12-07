package org.matheclipse.core.builtin;

import java.io.IOException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.ByteArrayExpr;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.io.WebFetch;

/**
 * HTTP requests as expressions: the <code>HTTPRequest</code> object, <code>URLRead</code> which
 * sends it, and the <code>HTTPResponse</code> object it answers with.
 *
 * <p>
 * An <code>HTTPRequest</code> is inert; nothing is sent before <code>URLRead</code>. Both objects
 * answer their properties, like <code>req("Method")</code> or <code>resp("StatusCode")</code>. The
 * requests go through {@link WebFetch#request}, so a kernel which is not the user's own reaches only
 * the public internet and sends only <code>GET</code> and <code>HEAD</code> requests.
 */
public final class HTTPFunctions {

  /** The content type of a body given as bytes. */
  private static final String BYTES_TYPE = "text/plain;charset=iso-8859-1";

  /** scheme, user info, domain, port, path, query, fragment */
  private static final Pattern URL_PATTERN = Pattern
      .compile("\\A(?:([A-Za-z][A-Za-z0-9+.-]*):)?(?://(?:([^@/?#]*)@)?([^:/?#]*)(?::([0-9]+))?)?"
          + "([^?#]*)(?:\\?([^#]*))?(?:#(.*))?\\z");

  /** The properties <code>req("Properties")</code> lists; <code>Method</code> follows as a symbol. */
  private static final String[] REQUEST_PROPERTIES = {"AbsoluteDomain", "AbsolutePath", "Body",
      "BodyByteArray", "BodyBytes", "ContentType", "Cookies", "Domain", "FormRules", "Fragment",
      "Headers", "Password", "Path", "PathString", "Port", "Query", "QueryString", "Scheme", "URL",
      "User", "UserAgent", "Username"};

  /** The properties <code>resp("Properties")</code> lists; <code>"Cookies"</code> is answered too. */
  private static final String[] RESPONSE_PROPERTIES = {"Body", "BodyByteArray", "BodyBytes",
      "CharacterEncoding", "ContentType", "Headers", "StatusCode", "StatusCodeDescription",
      "Version"};

  private static class Initializer {

    private static void init() {
      S.HTTPRequest.setEvaluator(new HTTPRequestObject());
      S.HTTPResponse.setEvaluator(new HTTPResponseObject());
      S.URLRead.setEvaluator(new URLRead());
    }
  }

  /**
   * <code>HTTPRequest(url)</code>, <code>HTTPRequest(url, assoc)</code>,
   * <code>HTTPRequest(assoc)</code>: the description of a request, and its properties
   * <code>req("prop")</code> and <code>req({"prop1", ...})</code>.
   *
   * <p>
   * The form with one argument, a string, a <code>URL("...")</code> or an association of URL parts,
   * gets an empty association as second argument.
   */
  private static final class HTTPRequestObject extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr head = ast.head();
      if (head.isAST(S.HTTPRequest)) {
        Request request = Request.of((IAST) head);
        if (request == null || !ast.isAST1()) {
          return F.NIL;
        }
        return properties(head, ast.arg1(), HTTPFunctions::requestPropertyList,
            name -> request.property(name), engine);
      }
      if (ast.isAST1() && isAddress(ast.arg1())) {
        return F.binaryAST2(S.HTTPRequest, ast.arg1(), F.assoc());
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   * <code>HTTPResponse(body, assoc, options)</code>: what a server answered, and its properties
   * <code>resp("prop")</code> and <code>resp({"prop1", ...})</code>. The body is a string or a
   * <code>ByteArray</code>; the association may carry <code>"StatusCode"</code>,
   * <code>"Headers"</code> and <code>"Cookies"</code>.
   */
  private static final class HTTPResponseObject extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr head = ast.head();
      if (head.isAST(S.HTTPResponse)) {
        if (ast.isAST1() && isResponse((IAST) head)) {
          return properties(head, ast.arg1(), () -> stringList(RESPONSE_PROPERTIES),
              name -> responseProperty((IAST) head, name), engine);
        }
        return F.NIL;
      }
      if (ast.argSize() >= 1 && ast.arg1().isString() && isResponse(ast)) {
        return withByteArrayBody(ast);
      }
      return F.NIL;
    }

    /**
     * A response with a string body as one with the bytes of the string, encoded in the character
     * encoding the option names, else in UTF-8, and the option set to that encoding.
     */
    private static IAST withByteArrayBody(IAST ast) {
      Charset charset = StandardCharsets.UTF_8;
      String name = "UTF-8";
      int option = -1;
      for (int i = 2; i < ast.size(); i++) {
        IExpr arg = ast.get(i);
        if (arg.isRuleAST() && arg.first() == S.CharacterEncoding) {
          option = i;
          if (arg.second().isString()) {
            try {
              charset = Charset.forName(arg.second().toString());
              name = arg.second().toString();
            } catch (IllegalArgumentException iae) {
              // an unknown name: encode in UTF-8
            }
          }
        }
      }
      IASTAppendable result = F.ast(S.HTTPResponse, ast.argSize() + 2);
      result.append(ByteArrayExpr.newInstance(ast.arg1().toString().getBytes(charset)));
      result.append(ast.argSize() >= 2 && ast.arg2().isAssociation() ? ast.arg2() : F.assoc());
      for (int i = ast.argSize() >= 2 && ast.arg2().isAssociation() ? 3 : 2; i < ast
          .size(); i++) {
        result.append(i == option ? F.Rule(S.CharacterEncoding, F.stringx(name)) : ast.get(i));
      }
      if (option < 0) {
        result.append(F.Rule(S.CharacterEncoding, F.stringx(name)));
      }
      return result;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   * <code>URLRead(url)</code>, <code>URLRead(HTTPRequest(...))</code>,
   * <code>URLRead({req1, req2, ...})</code> and <code>URLRead(req, prop)</code>: send the request
   * and answer the <code>HTTPResponse</code>, or the property of it.
   *
   * <p>
   * A status like 404 is an answer too. A request that cannot be sent or answered prints
   * <code>URLRead::invhttp</code> and gives a <code>Failure("ConnectionFailure", ...)</code>.
   */
  private static final class URLRead extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr property = ast.isAST2() ? ast.arg2() : F.NIL;
      IExpr arg1 = ast.arg1();
      if (arg1.isList()) {
        IAST list = (IAST) arg1;
        IASTAppendable result = F.ListAlloc(list.argSize());
        for (int i = 1; i < list.size(); i++) {
          IExpr read = read(list.get(i), property, engine);
          if (read.isNIL()) {
            return F.NIL;
          }
          result.append(read);
        }
        return result;
      }
      return read(arg1, property, engine);
    }

    private static @AllowNIL IExpr read(IExpr arg, IExpr property, EvalEngine engine) {
      IAST requestExpr;
      if (isAddress(arg) && !arg.isAssociation()) {
        requestExpr = F.binaryAST2(S.HTTPRequest, arg, F.assoc());
      } else if (arg.isAST(S.HTTPRequest)) {
        requestExpr = (IAST) arg;
      } else {
        return F.NIL;
      }
      Request request = Request.of(requestExpr);
      if (request == null) {
        // `1` is not a valid URL or HTTPRequest object.
        return Errors.printMessage(S.URLRead, "invreq", F.list(arg), engine);
      }
      String url = request.url();
      if (!request.isWellFormed()) {
        return connectionFailure(url, requestExpr);
      }
      String method = request.method.toUpperCase(Locale.ROOT);
      WebFetch.Exchange exchange;
      try {
        exchange = WebFetch.request(method, request.urlToSend(), request.headersToSend(),
            request.body, engine);
      } catch (java.net.ProtocolException pe) {
        // The request method `1` cannot be sent.
        Errors.printMessage(S.URLRead, "invmeth", F.list(F.stringx(request.method)), engine);
        return connectionFailure(url, requestExpr);
      } catch (IOException | IllegalArgumentException ex) {
        Errors.printMessage(S.URLRead, "invhttp", F.list(F.stringx(describe(ex))), engine);
        return connectionFailure(url, requestExpr);
      }
      IAST response = response(exchange);
      if (property.isPresent()) {
        IAST call = F.unaryAST1(response, property);
        return properties(response, property, () -> stringList(RESPONSE_PROPERTIES),
            name -> responseProperty(response, name), engine).orElse(call);
      }
      return response;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  /** A sentence about why a request failed, ending with a period. */
  private static String describe(Exception ex) {
    String text = ex.getMessage();
    if (ex instanceof java.net.UnknownHostException) {
      text = "Could not resolve host" + (text == null ? "" : " " + text);
    } else if (text == null || text.isEmpty()) {
      text = ex.getClass().getSimpleName();
    }
    return text.endsWith(".") ? text : text + ".";
  }

  /**
   * The object a request that could not be sent gives; its message is
   * <code>URLRead::iurl</code>, "Could not connect to url."
   */
  private static IAST connectionFailure(String url, IAST request) {
    IASTAppendable rules = F.ListAlloc(5);
    rules.append(F.RuleDelayed(F.stringx("MessageTemplate"),
        F.binaryAST2(S.MessageName, S.URLRead, F.stringx("iurl"))));
    rules.append(F.Rule(F.stringx("MessageParameters"), F.list(F.stringx(url))));
    rules.append(F.Rule(F.stringx("URL"), F.stringx(url)));
    rules.append(F.Rule(F.stringx("HTTPRequest"), request));
    rules.append(F.Rule(F.stringx("Counter"), F.C1));
    return F.binaryAST2(S.Failure, F.stringx("ConnectionFailure"), F.assoc(rules));
  }

  /**
   * The <code>HTTPResponse(ByteArray(...), &lt;|"Headers" -&gt; ..., "StatusCode" -&gt; ...,
   * "Cookies" -&gt; ...|&gt;, CharacterEncoding -&gt; Automatic)</code>. Header names are in lower
   * case.
   */
  private static IAST response(WebFetch.Exchange exchange) {
    IASTAppendable headers = F.ListAlloc(exchange.headers.size());
    IASTAppendable cookies = F.ListAlloc();
    for (String[] header : exchange.headers) {
      String name = header[0].toLowerCase(Locale.ROOT);
      headers.append(F.list(F.stringx(name), F.stringx(header[1])));
      if (name.equals("set-cookie")) {
        appendCookies(cookies, header[1]);
      }
    }
    IAST meta = F.list(F.Rule(F.stringx("Headers"), headers),
        F.Rule(F.stringx("StatusCode"), F.ZZ(exchange.status)),
        F.Rule(F.stringx("Cookies"), cookies));
    return F.ternaryAST3(S.HTTPResponse, ByteArrayExpr.newInstance(exchange.body), F.assoc(meta),
        F.Rule(S.CharacterEncoding, S.Automatic));
  }

  /**
   * Append the cookies of a <code>Set-Cookie</code> header as associations of their name, value,
   * domain and path; a part the header doesn't give is <code>None</code>.
   */
  private static void appendCookies(IASTAppendable cookies, String header) {
    List<java.net.HttpCookie> parsed;
    try {
      parsed = java.net.HttpCookie.parse("set-cookie: " + header);
    } catch (IllegalArgumentException iae) {
      return;
    }
    for (java.net.HttpCookie cookie : parsed) {
      IASTAppendable rules = F.ListAlloc(4);
      rules.append(F.Rule(F.stringx("Name"), F.stringx(cookie.getName())));
      rules.append(F.Rule(F.stringx("Value"), F.stringx(cookie.getValue())));
      rules.append(F.Rule(F.stringx("Domain"), stringOrNone(cookie.getDomain())));
      rules.append(F.Rule(F.stringx("Path"), stringOrNone(cookie.getPath())));
      cookies.append(F.assoc(rules));
    }
  }

  /**
   * Whether the expression names what a request goes to: a string, a <code>URL("...")</code>, or an
   * association of the parts of a URL.
   */
  private static boolean isAddress(IExpr expr) {
    return expr.isString() || (expr.isAST(S.URL, 2) && expr.first().isString())
        || expr.isAssociation();
  }

  private static IAST stringList(String[] names) {
    IASTAppendable list = F.ListAlloc(names.length);
    for (String n : names) {
      list.append(F.stringx(n));
    }
    return list;
  }

  /** The names <code>HTTPRequest(...)("Properties")</code> lists. */
  private static IAST requestPropertyList() {
    IASTAppendable list = F.ListAlloc(REQUEST_PROPERTIES.length + 1);
    for (String n : REQUEST_PROPERTIES) {
      list.append(F.stringx(n));
    }
    list.append(S.Method);
    return list;
  }

  /**
   * One property, or an association of several, of an object.
   *
   * @param object the object, to report an unknown property against
   * @param spec a property name, or a list of them
   * @param names the property names <code>"Properties"</code> lists
   * @param lookup a property's value by its name, <code>F.NIL</code> for an unknown one
   * @return <code>F.NIL</code> if <code>spec</code> is a single unknown property
   */
  private static @AllowNIL IExpr properties(IExpr object, IExpr spec,
      java.util.function.Supplier<IAST> names,
      java.util.function.Function<String, IExpr> lookup, EvalEngine engine) {
    if (spec.isList()) {
      IAST list = (IAST) spec;
      IASTAppendable rules = F.ListAlloc(list.argSize());
      for (int i = 1; i < list.size(); i++) {
        IExpr value = property(object, list.get(i), names, lookup, engine);
        rules.append(F.Rule(list.get(i), value.isPresent() ? value : S.$Failed));
      }
      return F.assoc(rules);
    }
    return property(object, spec, names, lookup, engine);
  }

  private static @AllowNIL IExpr property(IExpr object, IExpr spec,
      java.util.function.Supplier<IAST> names,
      java.util.function.Function<String, IExpr> lookup, EvalEngine engine) {
    String name = null;
    if (spec.isString()) {
      name = spec.toString();
    } else if (spec == S.Method) {
      name = "Method";
    }
    IExpr value = F.NIL;
    if ("Properties".equals(name)) {
      return names.get();
    }
    if (name != null) {
      value = lookup.apply(name);
    }
    if (value.isNIL()) {
      // `1` is not a known property or size specification for `2`. Use `2`("Properties") for a
      // list of properties.
      Errors.printMessage(object.topHead(), "notprop", F.list(spec, object), engine);
    }
    return value;
  }

  /** The value of a key given as a string, or as a symbol of that name. */
  private static @AllowNIL IExpr value(IAssociation assoc, String key) {
    for (int i = 1; i < assoc.size(); i++) {
      IAST rule = assoc.getRule(i);
      IExpr k = rule.first();
      if (k.isString(key) || (k.isSymbol() && symbolName(k).equals(key))) {
        return rule.second();
      }
    }
    return F.NIL;
  }

  /**
   * The name of a key symbol as it is written in the system context, like <code>Method</code>,
   * whatever case the input used.
   */
  private static String symbolName(IExpr symbol) {
    if (symbol == S.Method) {
      return "Method";
    }
    return ((ISymbol) symbol).getSymbolName();
  }

  /** A string, or the expression in the form it prints in. */
  private static String text(IExpr expr) {
    return expr.toString();
  }

  private static IExpr stringOrNone(String s) {
    return s == null ? S.None : F.stringx(s);
  }

  /**
   * A key or value of a query or form in <code>application/x-www-form-urlencoded</code> form: a
   * space becomes <code>+</code>, unreserved characters are kept.
   */
  private static String encode(String s) {
    return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("%7E", "~");
  }

  /**
   * Undo the <code>%xx</code> escapes of a URL part; unlike {@link #decode(String)} a + stays. A
   * percent which does not introduce two hex digits leaves the text as it is.
   */
  private static String percentDecode(String s) {
    try {
      return URLDecoder.decode(s.replace("+", "%2B"), StandardCharsets.UTF_8);
    } catch (IllegalArgumentException iae) {
      return s;
    }
  }

  /**
   * Escape a user name or password for the user info of a URL: everything but the unreserved
   * characters becomes <code>%xx</code>, so that <code>:</code>, <code>@</code> and
   * <code>/</code> cannot end the part.
   */
  private static String percentEncode(String s) {
    return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20").replace("%7E", "~");
  }

  private static String decode(String s) {
    try {
      return URLDecoder.decode(s, StandardCharsets.UTF_8);
    } catch (IllegalArgumentException iae) {
      // a percent which does not introduce two hex digits is not an escape
      return s;
    }
  }

  /** The rules <code>{key -&gt; value, ...}</code> of a list, an association or a single rule. */
  private static @AllowNIL IAST rulesOf(IExpr expr) {
    if (expr.isAssociation()) {
      return ((IAssociation) expr).normal(false);
    }
    if (expr.isRuleAST()) {
      return F.list(expr);
    }
    if (expr.isList() && ((IAST) expr).forAll(x -> x.isRuleAST())) {
      return (IAST) expr;
    }
    return F.NIL;
  }

  /** A request taken apart into what is sent. */
  private static final class Request {
    String scheme;
    String user;
    String password;
    /** whether {@link #user} and {@link #password} are percent-encoded, as written in a URL */
    boolean userEncoded;
    boolean passwordEncoded;
    String domain;
    IExpr port = S.None;
    String path = "";
    /** the query as written in the URL, until the association replaces it */
    String rawQuery;
    /** decoded keys and values; a value is <code>null</code> for a key written without one */
    List<String[]> query = new ArrayList<String[]>();
    String fragment;
    String method = "GET";
    /** header names in lower case, and their values */
    List<String[]> headers = new ArrayList<String[]>();
    /** the body to send, <code>null</code> if there is none */
    byte[] body;
    /** the body as it was given */
    IExpr bodyExpr = F.NIL;
    /** the content type the kind of body implies */
    String bodyType;
    /** the rules of a form body, with their values as strings; empty for other bodies */
    IAST formRules = F.CEmptyList;

    /**
     * The request an <code>HTTPRequest</code> object describes.
     *
     * @return <code>null</code> if it isn't a valid object
     */
    static Request of(IAST object) {
      if (object.argSize() < 1 || object.argSize() > 2 || !isAddress(object.arg1())
          || (object.argSize() == 2 && !object.arg2().isAssociation())) {
        return null;
      }
      Request request = new Request();
      IExpr address = object.arg1();
      if (address.isAssociation()) {
        if (!request.apply((IAssociation) address)) {
          return null;
        }
      } else {
        request.parse(address.isString() ? address.toString() : address.first().toString());
      }
      if (object.argSize() == 2 && !request.apply((IAssociation) object.arg2())) {
        return null;
      }
      return request;
    }

    /** Take a URL apart; one without <code>scheme://</code> is read as an <code>http</code> URL. */
    private void parse(String url) {
      if (!url.contains("://")) {
        url = "http://" + url;
      }
      Matcher matcher = URL_PATTERN.matcher(url);
      if (!matcher.matches()) {
        path = url;
        return;
      }
      scheme = matcher.group(1);
      String userInfo = matcher.group(2);
      if (userInfo != null) {
        int colon = userInfo.indexOf(':');
        user = colon < 0 ? userInfo : userInfo.substring(0, colon);
        password = colon < 0 ? null : userInfo.substring(colon + 1);
        userEncoded = true;
        passwordEncoded = true;
      }
      domain = matcher.group(3);
      if (domain != null && domain.isEmpty()) {
        domain = null;
      }
      if (matcher.group(4) != null) {
        port = F.ZZ(new java.math.BigInteger(matcher.group(4)));
      }
      path = matcher.group(5);
      if (matcher.group(6) != null) {
        rawQuery = matcher.group(6);
        query = parseQuery(rawQuery);
      }
      fragment = matcher.group(7);
    }

    private static List<String[]> parseQuery(String text) {
      List<String[]> pairs = new ArrayList<String[]>();
      for (String pair : text.split("&")) {
        if (pair.isEmpty()) {
          continue;
        }
        int equals = pair.indexOf('=');
        pairs.add(equals < 0 ? new String[] {decode(pair), null}
            : new String[] {decode(pair.substring(0, equals)), decode(pair.substring(equals + 1))});
      }
      return pairs;
    }

    /**
     * Take the parts of the request the association names.
     *
     * @return <code>false</code> if a part has a value it can't have
     */
    private boolean apply(IAssociation assoc) {
      for (int i = 1; i < assoc.size(); i++) {
        IAST rule = assoc.getRule(i);
        IExpr key = rule.first();
        String name = key.isString() ? key.toString() : key.isSymbol() ? symbolName(key) : "";
        IExpr value = rule.second();
        switch (name) {
          case "Scheme":
            scheme = stringOrNull(value);
            break;
          case "User":
          case "Username":
          case "UserName":
            user = stringOrNull(value);
            userEncoded = false;
            break;
          case "Password":
            password = stringOrNull(value);
            passwordEncoded = false;
            break;
          case "Domain":
            domain = stringOrNull(value);
            break;
          case "Port":
            if (!value.isInteger() && value != S.None) {
              return false;
            }
            port = value;
            break;
          case "Path":
            if (value.isString()) {
              path = value.toString();
            } else if (value.isList()) {
              StringBuilder joined = new StringBuilder();
              IAST segments = (IAST) value;
              for (int j = 1; j < segments.size(); j++) {
                if (j > 1) {
                  joined.append('/');
                }
                joined.append(text(segments.get(j)));
              }
              path = joined.toString();
            } else {
              return false;
            }
            break;
          case "Query":
            if (value.isString()) {
              rawQuery = value.toString();
              query = parseQuery(rawQuery);
            } else {
              IAST rules = rulesOf(value);
              if (rules.isNIL()) {
                return false;
              }
              rawQuery = null;
              query = new ArrayList<String[]>();
              for (int j = 1; j < rules.size(); j++) {
                query.add(new String[] {text(rules.get(j).first()), text(rules.get(j).second())});
              }
            }
            break;
          case "Fragment":
            fragment = stringOrNull(value);
            break;
          case "Method":
            if (!value.isString()) {
              return false;
            }
            method = value.toString();
            break;
          case "Headers": {
            IAST rules = rulesOf(value);
            if (rules.isNIL()) {
              return false;
            }
            for (int j = 1; j < rules.size(); j++) {
              setHeader(text(rules.get(j).first()), text(rules.get(j).second()));
            }
            break;
          }
          case "ContentType":
            setHeader("content-type", text(value));
            break;
          case "UserAgent":
            setHeader("user-agent", text(value));
            break;
          case "Body":
            if (!body(value)) {
              return false;
            }
            break;
          default:
            // other keys, like "Cookies" or "URL", are not parts of the request
            break;
        }
      }
      return true;
    }

    private static String stringOrNull(IExpr value) {
      return value.isString() ? value.toString() : null;
    }

    /** Set a header, replacing one of the same name. */
    private void setHeader(String name, String value) {
      String lower = name.toLowerCase(Locale.ROOT);
      headers.removeIf(h -> h[0].equals(lower));
      headers.add(new String[] {lower, value});
    }

    private String header(String name) {
      for (String[] header : headers) {
        if (header[0].equals(name)) {
          return header[1];
        }
      }
      return null;
    }

    /**
     * Take the body: a string, a <code>ByteArray</code>, a list of bytes, or rules that are sent
     * as a form.
     */
    private boolean body(IExpr value) {
      bodyExpr = value;
      if (value.isString()) {
        body = value.toString().getBytes(StandardCharsets.UTF_8);
        bodyType = "text/plain;charset=utf-8";
        return true;
      }
      if (value instanceof ByteArrayExpr) {
        body = ((ByteArrayExpr) value).toData();
        bodyType = BYTES_TYPE;
        return true;
      }
      IAST rules = rulesOf(value);
      if (rules.isPresent() && (rules.argSize() > 0 || value.isAssociation())) {
        StringBuilder form = new StringBuilder();
        IASTAppendable stringRules = F.ListAlloc(rules.argSize());
        for (int j = 1; j < rules.size(); j++) {
          String k = text(rules.get(j).first());
          String v = text(rules.get(j).second());
          if (j > 1) {
            form.append('&');
          }
          form.append(encode(k)).append('=').append(encode(v));
          stringRules.append(F.Rule(F.stringx(k), F.stringx(v)));
        }
        body = form.toString().getBytes(StandardCharsets.UTF_8);
        bodyType = "application/x-www-form-urlencoded";
        formRules = stringRules;
        return true;
      }
      if (value.isList()) {
        IAST list = (IAST) value;
        byte[] bytes = new byte[list.argSize()];
        for (int j = 1; j < list.size(); j++) {
          int b = list.get(j).toIntDefault();
          if (b < 0 || b > 255) {
            return false;
          }
          bytes[j - 1] = (byte) b;
        }
        body = bytes;
        bodyType = BYTES_TYPE;
        return true;
      }
      return false;
    }

    private String userInfo() {
      if (user == null) {
        return null;
      }
      return password == null ? user : user + ":" + password;
    }

    /**
     * The user info as it is written in a URL: values given in the association are escaped, those
     * taken from a URL already are.
     */
    private String urlUserInfo() {
      if (user == null) {
        return null;
      }
      String name = userEncoded ? user : percentEncode(user);
      if (password == null) {
        return name;
      }
      return name + ":" + (passwordEncoded ? password : percentEncode(password));
    }

    /** The scheme; a request which names none is an <code>http</code> request. */
    String scheme() {
      return scheme == null ? "http" : scheme;
    }

    /** <code>scheme://user:password@domain:port</code> */
    String absoluteDomain() {
      return authority(true);
    }

    /** <code>scheme://domain:port</code>, with the user and password if <code>withUser</code> */
    private String authority(boolean withUser) {
      StringBuilder url = new StringBuilder(scheme()).append("://");
      if (withUser && user != null) {
        url.append(urlUserInfo()).append('@');
      }
      if (domain != null) {
        url.append(domain);
      }
      if (port.isInteger()) {
        url.append(':').append(port.toString());
      }
      return url.toString();
    }

    String pathString() {
      if (domain != null && !path.isEmpty() && !path.startsWith("/")) {
        return "/" + path;
      }
      return path;
    }

    String queryString() {
      if (rawQuery != null) {
        return rawQuery;
      }
      StringBuilder text = new StringBuilder();
      for (String[] pair : query) {
        if (text.length() > 0) {
          text.append('&');
        }
        text.append(encode(pair[0]));
        if (pair[1] != null) {
          text.append('=').append(encode(pair[1]));
        }
      }
      return text.toString();
    }

    /** The URL without the user and password, which are sent in a header. */
    String url() {
      StringBuilder url = new StringBuilder(authority(false));
      url.append(pathString());
      String q = queryString();
      if (!q.isEmpty() || rawQuery != null) {
        url.append('?').append(q);
      }
      if (fragment != null) {
        url.append('#').append(fragment);
      }
      return url.toString();
    }

    /** The URL which is sent: {@link #url()} without the fragment. */
    String urlToSend() {
      String url = url();
      int hash = url.indexOf('#');
      return hash < 0 ? url : url.substring(0, hash);
    }

    /** Whether the URL has a valid syntax and names a host. */
    boolean isWellFormed() {
      try {
        java.net.URI uri = new java.net.URI(urlToSend());
        return uri.getHost() != null;
      } catch (java.net.URISyntaxException use) {
        return false;
      }
    }

    String contentType() {
      String given = header("content-type");
      return given != null ? given : bodyType;
    }

    /** The headers as they are sent, with the content type the body implies. */
    List<String[]> headersToSend() {
      List<String[]> sent = new ArrayList<String[]>(headers);
      if (header("content-type") == null && bodyType != null) {
        sent.add(new String[] {"content-type", bodyType});
      }
      if (header("authorization") == null && user != null) {
        // URL user info is percent-encoded, but a + in it is a plus sign; values given in the
        // association are sent as they are
        String credentials = (userEncoded ? percentDecode(user) : user) + ":"
            + (password == null ? "" : passwordEncoded ? percentDecode(password) : password);
        sent.add(new String[] {"authorization", "Basic " + java.util.Base64.getEncoder()
            .encodeToString(credentials.getBytes(StandardCharsets.UTF_8))});
      }
      return sent;
    }

    /** The headers as the object lists them, with the user agent that is sent. */
    private IAST headerRules() {
      IASTAppendable rules = F.ListAlloc(headers.size() + 1);
      for (String[] header : headers) {
        rules.append(F.Rule(F.stringx(header[0]), F.stringx(header[1])));
      }
      if (header("user-agent") == null) {
        rules.append(F.Rule(F.stringx("user-agent"), F.stringx(WebFetch.defaultUserAgent())));
      }
      return rules;
    }

    private IAST pathSegments() {
      String p = pathString();
      if (p.isEmpty()) {
        return F.CEmptyList;
      }
      String[] segments = p.split("/", -1);
      IASTAppendable list = F.ListAlloc(segments.length);
      for (String segment : segments) {
        list.append(F.stringx(decode(segment)));
      }
      return list;
    }

    private IAST queryRules() {
      IASTAppendable rules = F.ListAlloc(query.size());
      for (String[] pair : query) {
        rules.append(F.Rule(F.stringx(pair[0]), stringOrNone(pair[1])));
      }
      return rules;
    }

    private byte[] bodyBytes() {
      return body == null ? new byte[0] : body;
    }

    /** A property by name, <code>F.NIL</code> for an unknown one. */
    @AllowNIL
    IExpr property(String name) {
      switch (name) {
        case "URL":
          return F.stringx(url());
        case "Scheme":
          return F.stringx(scheme());
        case "User":
          return stringOrNone(userInfo());
        case "Username":
          return stringOrNone(user);
        case "Password":
          return stringOrNone(password);
        case "Domain":
          return stringOrNone(domain);
        case "Port":
          return port;
        case "AbsoluteDomain":
          return F.stringx(absoluteDomain());
        case "AbsolutePath":
          return F.stringx(absoluteDomain() + pathString());
        case "Path":
          return pathSegments();
        case "PathString":
          return F.stringx(pathString());
        case "Query":
          return queryRules();
        case "QueryString": {
          String q = queryString();
          return q.isEmpty() && rawQuery == null ? S.None : F.stringx(q);
        }
        case "Fragment":
          return stringOrNone(fragment);
        case "Method":
          return F.stringx(method);
        case "Headers":
          return headerRules();
        case "UserAgent": {
          String agent = header("user-agent");
          return F.stringx(agent != null ? agent : WebFetch.defaultUserAgent());
        }
        case "ContentType":
          return stringOrNone(contentType());
        case "Body":
          if (bodyExpr.isString()) {
            return bodyExpr;
          }
          return F.stringx(new String(bodyBytes(), StandardCharsets.UTF_8));
        case "BodyBytes":
          return bytesList(bodyBytes());
        case "BodyByteArray":
          return ByteArrayExpr.newInstance(bodyBytes());
        case "FormRules":
          return formRules;
        case "Cookies":
          return S.Automatic;
        default:
          return F.NIL;
      }
    }
  }

  private static IAST bytesList(byte[] bytes) {
    IASTAppendable list = F.ListAlloc(bytes.length);
    for (byte b : bytes) {
      list.append(F.ZZ(b & 0xff));
    }
    return list;
  }

  /** Whether the expression is an <code>HTTPResponse(body)</code>, with association and options. */
  private static boolean isResponse(IAST response) {
    if (response.argSize() < 1) {
      return false;
    }
    IExpr body = response.arg1();
    if (!body.isString() && !(body instanceof ByteArrayExpr)) {
      return false;
    }
    for (int i = 2; i < response.size(); i++) {
      IExpr arg = response.get(i);
      if (!(i == 2 && arg.isAssociation()) && !arg.isRuleAST()) {
        return false;
      }
    }
    return true;
  }

  private static IAssociation meta(IAST response) {
    if (response.argSize() >= 2 && response.arg2().isAssociation()) {
      return (IAssociation) response.arg2();
    }
    return F.assoc();
  }

  /**
   * The header fields of a response as rules, from pairs, rules or an association; the names are
   * in lower case.
   */
  private static IAST responseHeaders(IAST response) {
    IExpr headers = value(meta(response), "Headers");
    IASTAppendable rules = F.ListAlloc();
    IAST list = headers.isAssociation() ? ((IAssociation) headers).normal(false)
        : headers.isList() ? (IAST) headers : F.CEmptyList;
    for (int i = 1; i < list.size(); i++) {
      IExpr header = list.get(i);
      if ((header.isList() && header.argSize() == 2) || header.isRuleAST()) {
        IExpr name = header.first();
        if (name.isString()) {
          name = F.stringx(name.toString().toLowerCase(Locale.ROOT));
        }
        rules.append(F.Rule(name, header.second()));
      }
    }
    return rules;
  }

  private static String responseHeader(IAST response, String name) {
    IAST rules = responseHeaders(response);
    for (int i = 1; i < rules.size(); i++) {
      IExpr key = rules.get(i).first();
      if (key.isString() && key.toString().equalsIgnoreCase(name)) {
        return text(rules.get(i).second());
      }
    }
    return null;
  }

  /** The <code>charset</code> parameter of a content type, <code>null</code> if it has none. */
  private static String charsetParameter(String contentType) {
    if (contentType == null) {
      return null;
    }
    for (String parameter : contentType.split(";")) {
      int equals = parameter.indexOf('=');
      if (equals > 0 && parameter.substring(0, equals).trim().equalsIgnoreCase("charset")) {
        return parameter.substring(equals + 1).trim().replace("\"", "");
      }
    }
    return null;
  }

  /**
   * The character encoding of the body in lower case: the one the option names, else the one of
   * the content type, else <code>utf-8</code>.
   */
  private static String characterEncoding(IAST response) {
    String encoding = null;
    for (int i = 2; i < response.size(); i++) {
      IExpr arg = response.get(i);
      if (arg.isRuleAST() && arg.first() == S.CharacterEncoding && arg.second().isString()) {
        encoding = arg.second().toString();
      }
    }
    if (encoding == null) {
      encoding = charsetParameter(responseHeader(response, "content-type"));
    }
    return encoding == null ? "utf-8" : encoding.toLowerCase(Locale.ROOT);
  }

  private static byte[] responseBytes(IAST response) {
    IExpr body = response.arg1();
    if (body instanceof ByteArrayExpr) {
      return ((ByteArrayExpr) body).toData();
    }
    return body.toString().getBytes(StandardCharsets.UTF_8);
  }

  /** A property of a response by name, <code>F.NIL</code> for an unknown one. */
  private static @AllowNIL IExpr responseProperty(IAST response, String name) {
    switch (name) {
      case "Body": {
        if (response.arg1().isString()) {
          return response.arg1();
        }
        Charset charset = StandardCharsets.UTF_8;
        try {
          charset = Charset.forName(characterEncoding(response));
        } catch (IllegalArgumentException iae) {
          // an unknown or malformed name: read it as UTF-8
        }
        return F.stringx(new String(responseBytes(response), charset));
      }
      case "BodyBytes":
        return bytesList(responseBytes(response));
      case "BodyByteArray":
        return ByteArrayExpr.newInstance(responseBytes(response));
      case "StatusCode": {
        IExpr code = value(meta(response), "StatusCode");
        return code.isPresent() ? code : F.ZZ(200);
      }
      case "StatusCodeDescription": {
        IExpr code = value(meta(response), "StatusCode");
        int status = code.isPresent() ? code.toIntDefault() : 200;
        String reason = reasonPhrase(status);
        return reason == null ? F.Missing(S.NotAvailable) : F.stringx(reason);
      }
      case "Headers":
        return responseHeaders(response);
      case "ContentType":
        return stringOrNone(responseHeader(response, "content-type"));
      case "CharacterEncoding":
        return F.stringx(characterEncoding(response));
      case "Cookies": {
        IExpr cookies = value(meta(response), "Cookies");
        return cookies.isPresent() ? cookies : F.CEmptyList;
      }
      case "Version": {
        IExpr version = value(meta(response), "Version");
        return version.isPresent() ? version : F.Missing(S.NotAvailable);
      }
      default:
        return F.NIL;
    }
  }

  /** The reason phrase of the common status codes, <code>null</code> for the others. */
  private static String reasonPhrase(int status) {
    switch (status) {
      case 100:
        return "Continue";
      case 200:
        return "OK";
      case 201:
        return "Created";
      case 202:
        return "Accepted";
      case 204:
        return "No Content";
      case 206:
        return "Partial Content";
      case 301:
        return "Moved Permanently";
      case 302:
        return "Found";
      case 303:
        return "See Other";
      case 304:
        return "Not Modified";
      case 307:
        return "Temporary Redirect";
      case 308:
        return "Permanent Redirect";
      case 400:
        return "Bad Request";
      case 401:
        return "Unauthorized";
      case 403:
        return "Forbidden";
      case 404:
        return "Not Found";
      case 405:
        return "Method Not Allowed";
      case 406:
        return "Not Acceptable";
      case 408:
        return "Request Timeout";
      case 409:
        return "Conflict";
      case 410:
        return "Gone";
      case 413:
        return "Payload Too Large";
      case 415:
        return "Unsupported Media Type";
      case 429:
        return "Too Many Requests";
      case 500:
        return "Internal Server Error";
      case 501:
        return "Not Implemented";
      case 502:
        return "Bad Gateway";
      case 503:
        return "Service Unavailable";
      case 504:
        return "Gateway Timeout";
      default:
        return null;
    }
  }

  public static void initialize() {
    Initializer.init();
  }

  private HTTPFunctions() {}
}
