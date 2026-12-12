package org.matheclipse.core.io;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URL;
import java.net.URLConnection;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;

/**
 * Opens a web address that the user of a kernel named.
 *
 * <p>
 * A kernel that is the user's own - see {@link FileSandbox#isHostVisible(EvalEngine)} - reads
 * whatever address it is given, as the machine it runs on is the user's too. Any other kernel
 * answers for somebody who is not on that machine: a browser session, a request to a server. Seen
 * from there, the kernel is a way to make the server send requests, so there it reaches only what
 * anybody could reach without it:
 * <ul>
 * <li><code>http</code> and <code>https</code>, nothing else;
 * <li>hosts on the public internet - not the server itself, not the private network it stands in,
 * not the link local addresses a cloud host keeps its metadata under;
 * <li>redirects are followed by hand, a few of them, each checked the same way;
 * <li>with time limits, and no more than {@link #MAX_BYTES}.
 * </ul>
 *
 * <p>
 * The host is looked up once to be checked and again by the connection, and a name can be made to
 * answer the two differently. Over <code>https</code> that gains nothing: the machine reached has
 * to hold a certificate for the name, which a machine of somebody else's private network does not.
 * Over <code>http</code> the JVM's own cache of addresses is what makes the second lookup give the
 * answer that was checked - so where that cache is switched off, <code>http</code> is not read.
 */
public final class WebFetch {

  /** The most a kernel that is not the user's own reads from one address, in bytes. */
  public static final long MAX_BYTES = Long.getLong("symja.fetch.maxBytes", 16L * 1024 * 1024);

  private static final int CONNECT_TIMEOUT_MILLIS = 10_000;

  private static final int READ_TIMEOUT_MILLIS = 30_000;

  private static final int MAX_REDIRECTS = 5;

  /**
   * Who is asking. Without it the JVM sends <code>Java/&lt;version&gt;</code>, which some servers
   * refuse - the Wikipedia API answers it with 403 Forbidden.
   */
  private static final String USER_AGENT = userAgent();

  private WebFetch() {}

  /** The <code>User-Agent</code> sent when a request names none. */
  public static String defaultUserAgent() {
    return USER_AGENT;
  }

  /**
   * @param address the address as the user wrote it
   * @throws IOException if the address cannot be read, or may not be read from this kernel
   */
  public static InputStream open(String address, EvalEngine engine) throws IOException {
    return connect(address, engine).in;
  }

  /**
   * Like {@link #open(String, EvalEngine)}, and also tells what the server said it answered with.
   *
   * @param address the address as the user wrote it
   * @throws IOException if the address cannot be read, or may not be read from this kernel
   */
  public static Response connect(String address, EvalEngine engine) throws IOException {
    URL url = new URL(address);
    if (FileSandbox.isHostVisible(engine)) {
      URLConnection connection = url.openConnection();
      connection.setRequestProperty("User-Agent", USER_AGENT);
      // without them a server that stops answering blocks the kernel for good
      connection.setConnectTimeout(CONNECT_TIMEOUT_MILLIS);
      connection.setReadTimeout(READ_TIMEOUT_MILLIS);
      return new Response(connection.getInputStream(), connection.getContentType());
    }
    for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
      String protocol = url.getProtocol();
      if (!"http".equalsIgnoreCase(protocol) && !"https".equalsIgnoreCase(protocol)) {
        throw new IOException("Only http and https addresses can be read here.");
      }
      if ("http".equalsIgnoreCase(protocol) && !addressesAreCached()) {
        throw new IOException("Only https addresses can be read here.");
      }
      checkPublic(url.getHost());
      URLConnection opened = url.openConnection();
      if (!(opened instanceof HttpURLConnection)) {
        throw new IOException("Only http and https addresses can be read here.");
      }
      HttpURLConnection connection = (HttpURLConnection) opened;
      connection.setRequestProperty("User-Agent", USER_AGENT);
      connection.setInstanceFollowRedirects(false);
      connection.setConnectTimeout(CONNECT_TIMEOUT_MILLIS);
      connection.setReadTimeout(READ_TIMEOUT_MILLIS);
      int status = connection.getResponseCode();
      if (status == 301 || status == 302 || status == 303 || status == 307 || status == 308) {
        String location = connection.getHeaderField("Location");
        connection.disconnect();
        if (location == null) {
          throw new IOException("A redirect that does not say where to.");
        }
        url = new URL(url, location);
        continue;
      }
      if (status >= 400) {
        connection.disconnect();
        throw new IOException("The server answered " + status + ".");
      }
      return new Response(new Limited(connection.getInputStream(), MAX_BYTES),
          connection.getContentType());
    }
    throw new IOException("Too many redirects.");
  }

  /** Whether two addresses have the same scheme, host and port. */
  private static boolean sameOrigin(URL a, URL b) {
    int portA = a.getPort() < 0 ? a.getDefaultPort() : a.getPort();
    int portB = b.getPort() < 0 ? b.getDefaultPort() : b.getPort();
    return a.getProtocol().equalsIgnoreCase(b.getProtocol())
        && a.getHost().equalsIgnoreCase(b.getHost()) && portA == portB;
  }

  /** The header fields without those that carry credentials or cookies. */
  private static java.util.List<String[]> withoutCredentials(java.util.List<String[]> headers) {
    java.util.List<String[]> result = new java.util.ArrayList<String[]>(headers.size());
    for (String[] header : headers) {
      String name = header[0];
      if (!name.equalsIgnoreCase("Authorization") && !name.equalsIgnoreCase("Proxy-Authorization")
          && !name.equalsIgnoreCase("Cookie")) {
        result.add(header);
      }
    }
    return result;
  }

  /**
   * Send a request and read its answer whole, whatever status the server answers with.
   *
   * <p>
   * The same rules as for {@link #connect(String, EvalEngine)} hold, and a kernel that is not the
   * user's own sends only <code>GET</code> and <code>HEAD</code> requests: anything else would let
   * a visitor of a server post to other hosts in the server's name. Redirects are followed by hand
   * on every kernel; a <code>303</code>, and a <code>301</code> or <code>302</code> answering a
   * <code>POST</code>, continue as a <code>GET</code> without the body, but a <code>HEAD</code>
   * stays a <code>HEAD</code>. A <code>GET</code> or <code>HEAD</code> request is sent without a
   * body. A redirect to another scheme, host or port drops the
   * <code>Authorization</code>, <code>Proxy-Authorization</code> and <code>Cookie</code> fields.
   *
   * @param method the request method, like <code>GET</code> or <code>POST</code>
   * @param address the address as the user wrote it
   * @param headers the header fields to send, each a name and a value; without a
   *        <code>User-Agent</code> Symja's own is sent
   * @param body the body to send, or <code>null</code> for none
   * @throws IOException if the request cannot be sent or its answer cannot be read, or may not be
   *         sent from this kernel
   */
  public static Exchange request(String method, String address, java.util.List<String[]> headers,
      byte[] body, EvalEngine engine) throws IOException {
    boolean hostVisible = FileSandbox.isHostVisible(engine);
    if (!hostVisible && !method.equals("GET") && !method.equals("HEAD")) {
      throw new IOException("Only GET and HEAD requests can be sent here.");
    }
    URL url = new URL(address);
    for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
      String protocol = url.getProtocol();
      if (!"http".equalsIgnoreCase(protocol) && !"https".equalsIgnoreCase(protocol)) {
        throw new IOException("Only http and https addresses can be read.");
      }
      if (!hostVisible) {
        if ("http".equalsIgnoreCase(protocol) && !addressesAreCached()) {
          throw new IOException("Only https addresses can be read here.");
        }
        checkPublic(url.getHost());
      }
      URLConnection opened = url.openConnection();
      if (!(opened instanceof HttpURLConnection)) {
        throw new IOException("Only http and https addresses can be read.");
      }
      HttpURLConnection connection = (HttpURLConnection) opened;
      connection.setRequestMethod(method);
      connection.setInstanceFollowRedirects(false);
      connection.setConnectTimeout(CONNECT_TIMEOUT_MILLIS);
      connection.setReadTimeout(READ_TIMEOUT_MILLIS);
      boolean userAgent = false;
      for (String[] header : headers) {
        connection.setRequestProperty(header[0], header[1]);
        userAgent |= header[0].equalsIgnoreCase("User-Agent");
      }
      if (!userAgent) {
        connection.setRequestProperty("User-Agent", USER_AGENT);
      }
      // a GET or HEAD request goes without its body: writing one would make the connection send
      // a POST in its place, which a kernel that is not the user's own must not send
      if (body != null && body.length > 0 && !method.equals("GET") && !method.equals("HEAD")) {
        connection.setDoOutput(true);
        connection.setFixedLengthStreamingMode(body.length);
        try (java.io.OutputStream out = connection.getOutputStream()) {
          out.write(body);
        }
      }
      int status = connection.getResponseCode();
      if (status == 301 || status == 302 || status == 303 || status == 307 || status == 308) {
        String location = connection.getHeaderField("Location");
        if (location != null) {
          connection.disconnect();
          if (!method.equals("HEAD")
              && (status == 303 || (status != 307 && status != 308 && method.equals("POST")))) {
            method = "GET";
            body = null;
          }
          URL target = new URL(url, location);
          if (!sameOrigin(url, target)) {
            // the credentials and cookies belong to the first server only
            headers = withoutCredentials(headers);
          }
          url = target;
          continue;
        }
      }
      java.util.List<String[]> received = new java.util.ArrayList<String[]>();
      for (int i = 0;; i++) {
        String value = connection.getHeaderField(i);
        String name = connection.getHeaderFieldKey(i);
        if (value == null && name == null) {
          // the status line has a value and no name, so only both missing ends the list
          if (i > 0) {
            break;
          }
          continue;
        }
        if (name != null) {
          received.add(new String[] {name, value == null ? "" : value});
        }
      }
      InputStream in = status >= 400 ? connection.getErrorStream() : connection.getInputStream();
      byte[] answer = new byte[0];
      if (in != null) {
        try (InputStream stream = in) {
          answer = readAll(stream, engine);
        }
      }
      return new Exchange(status, received, answer);
    }
    throw new IOException("Too many redirects.");
  }

  /** What a request sent with {@link #request} answered. */
  public static final class Exchange {
    /** The status code, like 200 or 404. */
    public final int status;

    /** The header fields, each a name and a value, in the order they came. */
    public final java.util.List<String[]> headers;

    /** The body of the answer, empty if there was none. */
    public final byte[] body;

    Exchange(int status, java.util.List<String[]> headers, byte[] body) {
      this.status = status;
      this.headers = headers;
      this.body = body;
    }
  }

  /** What an address answered with. */
  public static final class Response {
    /** The body of the answer; the caller closes it. */
    public final InputStream in;

    /**
     * The <code>Content-Type</code> the server gave, like <code>application/json; charset=utf-8
     * </code>, or <code>null</code> if it gave none.
     */
    public final String contentType;

    Response(InputStream in, String contentType) {
      this.in = in;
      this.contentType = contentType;
    }
  }

  /**
   * Read an answer whole, as an answer that is kept in memory: at most {@link #MAX_BYTES} on any
   * kernel, and between two reads the engine's time limits are checked, so that
   * <code>TimeConstrained</code> can stop a server that sends slowly.
   *
   * @throws IOException if the answer cannot be read or is longer than {@link #MAX_BYTES}
   */
  public static byte[] readAll(InputStream in, EvalEngine engine) throws IOException {
    InputStream limited = new Limited(in, MAX_BYTES);
    java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
    byte[] buffer = new byte[8192];
    int n;
    while ((n = limited.read(buffer, 0, buffer.length)) >= 0) {
      bytes.write(buffer, 0, n);
      engine.checkTimeLimit();
    }
    return bytes.toByteArray();
  }

  private static String userAgent() {
    String version = Config.getVersion();
    return (version == null ? "Symja" : "Symja/" + version)
        + " (+https://github.com/axkr/symja_android_library)";
  }

  /**
   * Whether the JVM keeps the addresses a name was looked up to, which is what it does unless it
   * was told not to: <code>networkaddress.cache.ttl</code> in the security properties, or the
   * older system property <code>sun.net.inetaddr.ttl</code>, set to zero.
   */
  static boolean addressesAreCached() {
    return !isZero(java.security.Security.getProperty("networkaddress.cache.ttl"))
        && !isZero(System.getProperty("sun.net.inetaddr.ttl"));
  }

  private static boolean isZero(String setting) {
    try {
      return setting != null && Integer.parseInt(setting.trim()) == 0;
    } catch (NumberFormatException nfe) {
      return false;
    }
  }

  /** @throws IOException if the host is not, with every address it has, on the public internet */
  static void checkPublic(String host) throws IOException {
    if (host == null || host.isEmpty()) {
      throw new IOException("An address without a host.");
    }
    for (InetAddress address : InetAddress.getAllByName(host)) {
      if (!isPublic(address)) {
        throw new IOException("This address is not on the public internet.");
      }
    }
  }

  /** Whether an address belongs to the public internet rather than to a machine or its network. */
  static boolean isPublic(InetAddress address) {
    if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
        || address.isSiteLocalAddress() || address.isMulticastAddress()) {
      return false;
    }
    byte[] bytes = address.getAddress();
    if (bytes.length == 4) {
      int first = bytes[0] & 0xff;
      int second = bytes[1] & 0xff;
      // "this network", the addresses a provider shares between its customers, and the reserved
      // block at the top, the broadcast address included
      return first != 0 && !(first == 100 && (second & 0xc0) == 64) && first < 240;
    }
    // the unique local addresses of IPv6, its counterpart to the private IPv4 ranges
    return (bytes[0] & 0xfe) != 0xfc;
  }

  /** A stream that fails rather than hand out more than it was told to. */
  private static final class Limited extends FilterInputStream {
    private long remaining;

    Limited(InputStream in, long limit) {
      super(in);
      this.remaining = limit;
    }

    private void count(long n) throws IOException {
      if (n > 0) {
        remaining -= n;
        if (remaining < 0) {
          throw new IOException("More than " + MAX_BYTES + " bytes; the rest is not read.");
        }
      }
    }

    @Override
    public int read() throws IOException {
      int b = super.read();
      count(b < 0 ? 0 : 1);
      return b;
    }

    @Override
    public int read(byte[] buffer, int offset, int length) throws IOException {
      int n = super.read(buffer, offset, length);
      count(n);
      return n;
    }
  }
}
